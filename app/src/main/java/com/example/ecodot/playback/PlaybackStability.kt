package com.example.ecodot.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.ecodot.data.local.prefs.AudioQuality
import com.example.ecodot.data.local.prefs.UserPreferencesManager
import com.example.ecodot.data.local.prefs.VideoQuality
import com.example.ecodot.data.remote.NetworkOptimization
import com.example.ecodot.ui.viewmodel.LyricLine
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

sealed interface PlaybackRecoveryAction {
    data class RetrySameTrack(val delayMs: Long, val forceFreshUrl: Boolean) : PlaybackRecoveryAction
    data object PauseWaitingForNetwork : PlaybackRecoveryAction
    data class SkipToNextTrack(val delayMs: Long) : PlaybackRecoveryAction
    data object StopGracefully : PlaybackRecoveryAction
}

data class VideoTrackConstraints(
    val maxWidth: Int,
    val maxHeight: Int,
    val maxFps: Int
)

data class CrossfadeMixStep(
    val outgoingVolume: Float,
    val incomingVolume: Float,
    val outgoingLowPassHz: Float?,
    val incomingHighPassHz: Float?
)

/**
 * Pure decision policies for continuous background playback stability, crossfade recovery,
 * video device capability safety, and Data Saver / pre-caching bandwidth budgeting.
 */
object PlaybackStability {

    const val MAX_SAME_TRACK_RETRIES = 3
    const val MAX_CONSECUTIVE_TRACK_FAILURES = 4

    fun resolveVideoConstraints(videoQuality: VideoQuality): VideoTrackConstraints = when (videoQuality) {
        VideoQuality.HIGH -> VideoTrackConstraints(maxWidth = 1920, maxHeight = 1080, maxFps = 60)
        VideoQuality.NORMAL -> VideoTrackConstraints(maxWidth = 1280, maxHeight = 720, maxFps = 60)
        VideoQuality.LOW -> VideoTrackConstraints(maxWidth = 854, maxHeight = 480, maxFps = 30)
    }

    fun isCacheInvalidationError(
        httpCode: Int?,
        errorCode: Int,
        isEofOrTruncated: Boolean = false
    ): Boolean {
        if (httpCode in setOf(403, 404, 410, 416) || isEofOrTruncated) return true
        return errorCode in setOf(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED
        )
    }

    fun isDiskCacheCorruptionError(
        httpCode: Int?,
        errorCode: Int
    ): Boolean {
        if (httpCode == 416) return true
        return errorCode in setOf(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE
        )
    }

    fun isManifestFallbackError(httpCode: Int?, errorCode: Int): Boolean {
        if (httpCode in setOf(403, 404, 410, 416)) return true
        return errorCode in setOf(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
        )
    }

    fun decideErrorRecovery(
        isNetworkConnected: Boolean,
        offlineMode: Boolean,
        sameTrackRetryCount: Int,
        consecutiveTrackFailures: Int,
        hasNextTrack: Boolean,
        hasEndlessFallback: Boolean
    ): PlaybackRecoveryAction {
        // In strict Offline Mode, never wait for internet — immediately skip uncached tracks cleanly
        if (offlineMode) {
            return if (hasNextTrack && consecutiveTrackFailures < MAX_CONSECUTIVE_TRACK_FAILURES) {
                PlaybackRecoveryAction.SkipToNextTrack(delayMs = 180L)
            } else {
                PlaybackRecoveryAction.StopGracefully
            }
        }

        if (!isNetworkConnected) {
            return PlaybackRecoveryAction.PauseWaitingForNetwork
        }

        if (sameTrackRetryCount < MAX_SAME_TRACK_RETRIES) {
            val backoff = when (sameTrackRetryCount) {
                0 -> 350L
                1 -> 900L
                else -> 1800L
            }
            return PlaybackRecoveryAction.RetrySameTrack(delayMs = backoff, forceFreshUrl = true)
        }

        if ((hasNextTrack || hasEndlessFallback) && consecutiveTrackFailures < MAX_CONSECUTIVE_TRACK_FAILURES) {
            return PlaybackRecoveryAction.SkipToNextTrack(delayMs = 350L)
        }

        return PlaybackRecoveryAction.StopGracefully
    }

    /**
     * Speculative pre-cache budget for the next track:
     * - Data Saver / LOW quality -> 0 bytes (resolve lightweight stream URL only, zero wasted bytes)
     * - Standard / HIGH quality -> 512 KB (~18-24s instant start headroom vs old 1.5 MB eager fetch)
     */
    fun resolvePreCacheBytes(dataSaver: Boolean, effectiveQuality: AudioQuality): Long {
        if (dataSaver || effectiveQuality == AudioQuality.LOW) return 0L
        return 512L * 1024L
    }

    /**
     * Returns true when background service should append fresh Endless/Radio songs
     * so continuous playback never stalls at the end of a queue.
     */
    fun shouldServiceTriggerEndless(
        currentIndex: Int,
        totalCount: Int,
        repeatMode: Int,
        offlineMode: Boolean,
        endlessEnabled: Boolean,
        endedUnexpectedly: Boolean
    ): Boolean {
        if (offlineMode || !endlessEnabled) return false
        if (repeatMode != Player.REPEAT_MODE_OFF) return false
        if (totalCount <= 0 || currentIndex < 0) return false
        if (endedUnexpectedly) return true
        val remaining = totalCount - 1 - currentIndex
        return remaining <= 2
    }

    /**
     * Deduplicates tail items added to the outgoing deck during a crossfade so endless queue updates
     * are preserved cleanly without duplicates or dropped songs.
     */
    fun <T> extractUnsyncedTailIds(
        outgoingIds: List<String>,
        incomingIds: List<String>,
        outgoingLookup: (Int) -> T
    ): List<T> {
        val existingSet = incomingIds.toHashSet()
        val result = mutableListOf<T>()
        for (i in outgoingIds.indices) {
            val id = outgoingIds[i]
            if (id !in existingSet) {
                existingSet.add(id)
                result.add(outgoingLookup(i))
            }
        }
        return result
    }

    /**
     * Binary search for the active synced lyric index at [positionMs] in O(log N) time.
     * Returns -1 if [lyrics] is empty or playback is before the first timestamp.
     */
    fun findActiveLyricIndex(lyrics: List<LyricLine>, positionMs: Long): Int {
        if (lyrics.isEmpty()) return -1
        var low = 0
        var high = lyrics.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lyrics[mid].timeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    const val DJ_HIGH_PASS_START_HZ = 1_150f
    const val DJ_LOW_PASS_START_HZ = 9_500f

    private val VIEW_LIKE_REGEX = Regex("""^\d[\d.,]*\s*[kmb]?\s*(views?|likes?|plays?)$""", RegexOption.IGNORE_CASE)

    /**
     * Identifies non-album / generic container strings so "Keep albums continuous" never
     * accidentally disables crossfade between unrelated singles, search results, or videos.
     */
    fun isPlaceholderAlbumTitle(album: String?): Boolean {
        val trimmed = album?.trim().orEmpty()
        if (trimmed.isEmpty()) return true
        val lower = trimmed.lowercase()
        if (lower in setOf(
                "youtube",
                "youtube music",
                "youtube video",
                "youtube search",
                "cached",
                "cache",
                "unknown album",
                "unknown",
                "top result",
                "up next",
                "video",
                "music video",
                "video chart",
                "single",
                "ep",
                "home",
                "search",
                "playlist",
                "charts",
                "songs",
                "videos",
                "-"
            )
        ) {
            return true
        }
        return VIEW_LIKE_REGEX.matches(lower)
    }

    const val MIN_VALID_FULL_CACHE_BYTES = 128L * 1024L

    private val ITAG_CACHE_KEY_SUFFIX_REGEX = Regex("""_i\d+$""")
    private val ITAG_CACHE_KEY_EXTRACT_REGEX = Regex("""^yt_(.+)_(?:high_aac|high|normal|low)_i\d+$""")

    /**
     * Extracts the track `videoId` from a strictly valid `itag`-scoped SimpleCache key,
     * or returns `null` for legacy/unscoped/video keys that must not populate Cached Songs.
     */
    fun extractItagScopedVideoId(key: String): String? =
        ITAG_CACHE_KEY_EXTRACT_REGEX.matchEntire(key)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }

    /**
     * True when [key] is a strictly `itag`-scoped SimpleCache key for [videoId] under any audio quality.
     */
    fun isItagScopedCacheKeyForAnyQuality(key: String, videoId: String): Boolean =
        videoId.isNotBlank() && extractItagScopedVideoId(key) == videoId

    /**
     * True only when [contentLength] is large enough to represent real audio (>= 128 KB)
     * and every single byte from `0..contentLength` is present on disk.
     */
    fun isKeyValidForCachedListing(cachedBytes: Long, contentLength: Long): Boolean =
        contentLength >= MIN_VALID_FULL_CACHE_BYTES && cachedBytes >= contentLength

    /**
     * Canonical SimpleCache disk key for audio streams.
     * Scopes online writes strictly by quality AND YouTube `itag` so different codecs/containers
     * (e.g. Opus itag 251 vs AAC itag 140) can never collide or corrupt one another.
     */
    fun audioDiskCacheKey(
        videoId: String,
        quality: AudioQuality,
        itag: Int? = null
    ): String = if (itag != null && itag > 0) {
        "yt_${videoId}_${quality.name.lowercase()}_i$itag"
    } else {
        "yt_${videoId}_${quality.name.lowercase()}_u"
    }

    /**
     * Matches strictly itag-scoped cache keys for [videoId] and [quality], excluding legacy
     * un-itag'd keys (`yt_<id>`) that could contain mixed-codec spans.
     */
    fun isItagScopedCacheKeyForTrack(
        key: String,
        videoId: String,
        quality: AudioQuality
    ): Boolean {
        val prefix = "yt_${videoId}_${quality.name.lowercase()}_i"
        return key.startsWith(prefix) && ITAG_CACHE_KEY_SUFFIX_REGEX.containsMatchIn(key)
    }

    /**
     * Prefix-safe matcher for [videoId] cache keys (prevents `abc` from matching `abcdef`).
     */
    fun matchesTrackCacheKey(key: String, videoId: String): Boolean {
        if (videoId.isBlank()) return false
        return key == videoId ||
            key == "yt_$videoId" ||
            key == "yt://$videoId" ||
            key.startsWith("yt_${videoId}_")
    }

    /**
     * True when two distinct tracks belong to the same non-placeholder album and should
     * play back continuously / gaplessly without crossfade or AutoMix hijacking.
     */
    fun isSameAlbumPair(
        currentMediaId: String?,
        nextMediaId: String?,
        currentAlbum: String?,
        nextAlbum: String?
    ): Boolean {
        if (currentMediaId.isNullOrBlank() || nextMediaId.isNullOrBlank()) return false
        if (currentMediaId == nextMediaId) return false
        val cur = currentAlbum?.trim().orEmpty()
        val nxt = nextAlbum?.trim().orEmpty()
        return cur.isNotEmpty() && !isPlaceholderAlbumTitle(cur) && cur.equals(nxt, ignoreCase = true)
    }

    /**
     * Decides whether crossfade should be skipped between [currentMediaId] and [nextMediaId].
     * Supports music (`yt://`), local files, AND music videos (`ytvideo://`) uniformly.
     */
    fun shouldSkipCrossfadeForTracks(
        currentMediaId: String?,
        nextMediaId: String?,
        currentAlbum: String?,
        nextAlbum: String?,
        trackDurationMs: Long,
        repeatMode: Int,
        skipSameAlbum: Boolean
    ): Boolean {
        if (repeatMode == Player.REPEAT_MODE_ONE) return true
        if (nextMediaId.isNullOrBlank()) return true
        if (trackDurationMs < 10_000L) return true
        if (skipSameAlbum && isSameAlbumPair(currentMediaId, nextMediaId, currentAlbum, nextAlbum)) {
            return true
        }
        return false
    }

    /**
     * Source-track eligibility check for Apple AutoMix independent of passive queue state:
     * any non-video audio track >= 10s (when not looping one song and not transitioning into
     * the next track of the same album) can transition into a newly discovered tune-matched song.
     */
    fun isSourceTrackEligibleForAppleAutoMix(
        appleAutoMixEnabled: Boolean,
        isCurrentVideo: Boolean,
        currentMediaId: String?,
        trackDurationMs: Long,
        repeatMode: Int,
        isSameAlbumNextTrack: Boolean = false
    ): Boolean {
        if (!appleAutoMixEnabled) return false
        if (isCurrentVideo) return false
        if (isSameAlbumNextTrack) return false
        if (currentMediaId.isNullOrBlank()) return false
        if (repeatMode == Player.REPEAT_MODE_ONE) return false
        return trackDurationMs >= 10_000L
    }

    /**
     * Enforces strict audio-only gating for Apple AutoMix: music videos (`isCurrentVideo` or
     * `isNextVideo`) must never trigger Apple AutoMix beat-matching or cover transitions.
     */
    fun isTrackPairEligibleForAppleAutoMix(
        appleAutoMixEnabled: Boolean,
        isCurrentVideo: Boolean,
        isNextVideo: Boolean,
        currentMediaId: String?,
        nextMediaId: String?,
        currentAlbum: String?,
        nextAlbum: String?,
        trackDurationMs: Long,
        repeatMode: Int,
        respectSameAlbum: Boolean
    ): Boolean {
        if (!appleAutoMixEnabled) return false
        if (isCurrentVideo || isNextVideo) return false
        return !shouldSkipCrossfadeForTracks(
            currentMediaId = currentMediaId,
            nextMediaId = nextMediaId,
            currentAlbum = currentAlbum,
            nextAlbum = nextAlbum,
            trackDurationMs = trackDurationMs,
            repeatMode = repeatMode,
            skipSameAlbum = respectSameAlbum
        )
    }

    /**
     * Resolves an effective crossfade duration in milliseconds given user settings,
     * track length, and outgoing RMS tail (for Auto / AutoMix).
     */
    fun resolveCrossfadeDurationMs(
        crossfadeEnabled: Boolean,
        configuredSeconds: Int,
        trackDurationMs: Long,
        outgoingRms: Float,
        djMode: Boolean
    ): Long {
        if (!crossfadeEnabled || trackDurationMs < 10_000L) return 0L
        if (configuredSeconds > 0) {
            val capMs = (trackDurationMs * 0.45).toLong().coerceAtLeast(1_200L)
            return (configuredSeconds * 1000L).coerceIn(800L, capMs)
        }
        val baseAutoMs = when {
            trackDurationMs >= 210_000L -> if (djMode) 8_500L else 7_500L
            trackDurationMs >= 120_000L -> if (djMode) 6_500L else 5_500L
            trackDurationMs >= 60_000L -> if (djMode) 5_000L else 4_000L
            else -> 2_800L
        }
        val outroBonusMs = if (outgoingRms < 0.08f) 1_500L else 0L
        val maxCap = (trackDurationMs * 0.35).toLong().coerceAtLeast(2_000L)
        return (baseAutoMs + outroBonusMs).coerceIn(2_000L, maxCap)
    }

    /**
     * Computes sample-aligned volume & DJ biquad filter cutoffs for progress `0f..1f`.
     * Standard mode applies equal-power cosine/sine gains.
     * DJ mode blends an audible warm low-pass sweep on the outgoing track (`9.5kHz -> 220Hz`)
     * with a bass-swap high-pass sweep on the incoming track (`1.15kHz -> 420Hz -> 28Hz -> off`).
     */
    fun computeCrossfadeMixStep(progress: Float, djMode: Boolean): CrossfadeMixStep {
        val p = progress.coerceIn(0f, 1f)
        if (!djMode) {
            val angle = p * (PI / 2.0)
            return CrossfadeMixStep(
                outgoingVolume = cos(angle).toFloat().coerceIn(0f, 1f),
                incomingVolume = sin(angle).toFloat().coerceIn(0f, 1f),
                outgoingLowPassHz = null,
                incomingHighPassHz = null
            )
        }

        // DJ AutoMix gain curve: incoming enters clearly under high-pass, outgoing holds body cleanly into bass-swap
        val outAngle = (p.toDouble().pow(1.08)).coerceIn(0.0, 1.0) * (PI / 2.0)
        val inAngle = (p.toDouble().pow(0.78)).coerceIn(0.0, 1.0) * (PI / 2.0)
        val outVol = cos(outAngle).toFloat().coerceIn(0f, 1f)
        val inVol = sin(inAngle).toFloat().coerceIn(0f, 1f)

        // Front-loaded Low-Pass sweep: 9,500 Hz -> 220 Hz
        val lpProgress = p.toDouble().pow(0.68).coerceIn(0.0, 1.0)
        val outLpHz = (DJ_LOW_PASS_START_HZ.toDouble() * (220.0 / DJ_LOW_PASS_START_HZ.toDouble()).pow(lpProgress)).toFloat()

        // Two-stage High-Pass Bass Swap: 1,150 Hz -> 420 Hz (first 45%), then 420 Hz -> 28 Hz (45%..88%), then open
        val inHpHz: Float? = when {
            p < 0.45f -> {
                val t = (p / 0.45f).toDouble().coerceIn(0.0, 1.0)
                (DJ_HIGH_PASS_START_HZ.toDouble() * (420.0 / DJ_HIGH_PASS_START_HZ.toDouble()).pow(t)).toFloat()
            }
            p < 0.88f -> {
                val t = ((p - 0.45f) / 0.43f).toDouble().coerceIn(0.0, 1.0)
                (420.0 * (28.0 / 420.0).pow(t)).toFloat()
            }
            else -> null
        }

        return CrossfadeMixStep(
            outgoingVolume = outVol,
            incomingVolume = inVol,
            outgoingLowPassHz = outLpHz,
            incomingHighPassHz = inHpHz
        )
    }

    /**
     * When SponsorBlock encounters a tail/outro segment during active crossfade mode,
     * triggering the crossfade immediately prevents SponsorBlock from seeking past EOF and skipping the mix.
     */
    fun shouldCrossfadeInsteadOfSponsorSkip(
        segmentEndMs: Long,
        segmentStartMs: Long,
        trackDurationMs: Long,
        crossfadeEnabled: Boolean,
        crossfadeMs: Long,
        hasNextTrack: Boolean
    ): Boolean {
        if (!crossfadeEnabled || !hasNextTrack || crossfadeMs <= 0L || trackDurationMs < 10_000L) return false
        return (trackDurationMs - segmentEndMs) <= 3_500L || segmentStartMs >= (trackDurationMs - crossfadeMs - 4_000L)
    }
}

/**
 * Coil-backed Media3 [BitmapLoader] that loads lockscreen/notification artwork directly from Coil's
 * shared memory/disk cache sized sensibly, avoiding active `replaceMediaItem` calls during playback.
 */
@UnstableApi
class CoilBitmapLoader(
    private val context: Context,
    private val scope: CoroutineScope,
    private val prefsManager: UserPreferencesManager
) : BitmapLoader {

    override fun supportsMimeType(mimeType: String): Boolean {
        return mimeType.startsWith("image/", ignoreCase = true)
    }

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        scope.launch(Dispatchers.IO) {
            try {
                val bmp = BitmapFactory.decodeByteArray(data, 0, data.size)
                if (bmp != null) future.set(bmp)
                else future.setException(IllegalStateException("Could not decode artwork bytes"))
            } catch (e: Throwable) {
                future.setException(e)
            }
        }
        return future
    }

    private val bitmapCache = object : LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 4
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val optimized = NetworkOptimization.optimizeArtworkUrl(
            url = uri.toString(),
            dataSaver = prefsManager.dataSaver,
            normalSizePx = 384
        ) ?: uri.toString()
        val sizePx = if (prefsManager.dataSaver) 240 else 384
        val cacheKey = "${sizePx}_$optimized"
        synchronized(bitmapCache) {
            val cached = bitmapCache[cacheKey]
            if (cached != null && !cached.isRecycled) {
                return Futures.immediateFuture(cached)
            }
        }

        val future = SettableFuture.create<Bitmap>()
        scope.launch(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context.applicationContext)
                    .data(optimized)
                    .size(sizePx, sizePx)
                    .allowHardware(false)
                    .build()
                val result = context.applicationContext.imageLoader.execute(request)
                val bitmap = (result as? SuccessResult)?.drawable?.let { d ->
                    (d as? BitmapDrawable)?.bitmap
                }
                if (bitmap != null) {
                    synchronized(bitmapCache) {
                        bitmapCache[cacheKey] = bitmap
                    }
                    future.set(bitmap)
                } else {
                    future.setException(IllegalStateException("Artwork load returned no bitmap for $uri"))
                }
            } catch (e: Throwable) {
                future.setException(e)
            }
        }
        return future
    }
}
