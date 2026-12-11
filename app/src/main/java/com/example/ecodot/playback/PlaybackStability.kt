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
