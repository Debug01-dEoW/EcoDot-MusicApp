package com.example.ecodot.data.remote

import android.util.Log
import com.example.ecodot.data.local.prefs.AudioQuality
import com.example.ecodot.data.local.prefs.VideoQuality
import com.example.ecodot.ui.components.player.PlayerStyleMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.VideoStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

enum class StreamContainer {
    HLS,
    DASH,
    PROGRESSIVE,
    MERGED_ADAPTIVE
}

data class ResolvedStreamSpec(
    val videoId: String,
    val isVideo: Boolean,
    val url: String,
    val audioUrl: String? = null,
    val container: StreamContainer,
    val sourceClient: String,
    val mimeType: String? = null,
    val codec: String? = null,
    val itag: Int? = null,
    val height: Int = 0,
    val expiresAtMs: Long = 0L,
    val audioQuality: AudioQuality? = null
)

data class ResolvedAudioTelemetry(
    val bitrateBps: Int,
    val sampleRateHz: Int,
    val codec: String?,
    val mimeType: String? = null,
    val itag: Int? = null
)

class YouTubeStreamResolver(private val client: OkHttpClient) {

    data class VideoCandidate<T>(
        val item: T,
        val height: Int,
        val mimeType: String?,
        val codec: String?,
        val bitrate: Long,
        val fps: Int = 30
    )

    companion object {
        private const val TAG = "YouTubeStreamResolver"
        private const val DEFAULT_STREAM_TTL_MS = 1_500_000L
        private val expireParamRegex = Regex("(?:^|[?&])expire=(\\d+)")
        private val isInitialized = AtomicBoolean(false)

        val resolvedAudioTelemetry = ConcurrentHashMap<String, ResolvedAudioTelemetry>()
        val resolvedStreamSpecs = ConcurrentHashMap<String, ResolvedStreamSpec>()
        val resolvedSpecsByUrl = ConcurrentHashMap<String, ResolvedStreamSpec>()

        fun specCacheKey(videoId: String, isVideo: Boolean): String =
            "${if (isVideo) "vid" else "aud"}:$videoId"

        fun putResolvedSpec(spec: ResolvedStreamSpec) {
            resolvedStreamSpecs[specCacheKey(spec.videoId, spec.isVideo)] = spec
            resolvedSpecsByUrl[spec.url] = spec
            spec.audioUrl?.let { resolvedSpecsByUrl[it] = spec }
        }

        fun getResolvedSpec(videoId: String, isVideo: Boolean): ResolvedStreamSpec? {
            val spec = resolvedStreamSpecs[specCacheKey(videoId, isVideo)] ?: return null
            if (spec.expiresAtMs > 0L && System.currentTimeMillis() >= spec.expiresAtMs) {
                resolvedStreamSpecs.remove(specCacheKey(videoId, isVideo), spec)
                resolvedSpecsByUrl.remove(spec.url, spec)
                return null
            }
            return spec
        }

        fun getResolvedAudioSpecMatchingQuality(
            videoId: String,
            quality: AudioQuality
        ): ResolvedStreamSpec? {
            val spec = getResolvedSpec(videoId, isVideo = false) ?: return null
            if (spec.audioQuality == quality) return spec
            return null
        }

        fun getResolvedSpecByUrl(url: String?): ResolvedStreamSpec? {
            if (url.isNullOrBlank()) return null
            val spec = resolvedSpecsByUrl[url] ?: return null
            if (spec.expiresAtMs > 0L && System.currentTimeMillis() >= spec.expiresAtMs) {
                resolvedSpecsByUrl.remove(url, spec)
                return null
            }
            return spec
        }

        fun invalidateResolvedSpec(videoId: String, isVideo: Boolean? = null) {
            val keys = when (isVideo) {
                true -> listOf(specCacheKey(videoId, true))
                false -> listOf(specCacheKey(videoId, false))
                null -> listOf(specCacheKey(videoId, true), specCacheKey(videoId, false))
            }
            keys.forEach { key ->
                val removed = resolvedStreamSpecs.remove(key)
                if (removed != null) {
                    resolvedSpecsByUrl.remove(removed.url, removed)
                    removed.audioUrl?.let { resolvedSpecsByUrl.remove(it, removed) }
                }
            }
        }

        fun parseExpiresAtMs(url: String?, nowMs: Long = System.currentTimeMillis()): Long {
            val expireSec = url?.let { expireParamRegex.find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }
            return if (expireSec != null && expireSec > 0L) {
                // Refresh 60 seconds ahead of YouTube's CDN expiration window.
                (expireSec * 1000L - 60_000L).coerceAtLeast(nowMs + 30_000L)
            } else {
                nowMs + DEFAULT_STREAM_TTL_MS
            }
        }

        fun maxHeightForQuality(quality: VideoQuality): Int = when (quality) {
            VideoQuality.HIGH -> 1080
            VideoQuality.NORMAL -> 720
            VideoQuality.LOW -> 480
        }

        fun targetHeightForQuality(quality: VideoQuality): Int = when (quality) {
            VideoQuality.HIGH -> 1080
            VideoQuality.NORMAL -> 720
            VideoQuality.LOW -> 360
        }

        fun isHdrOrUnsupportedProfile(codec: String?, mimeType: String?): Boolean {
            val c = codec?.lowercase().orEmpty()
            val m = mimeType?.lowercase().orEmpty()
            return c.contains("hev1") ||
                c.contains("hvc1") ||
                c.contains("dvh1") ||
                c.contains("dvhe") ||
                c.contains("vp09.02") ||
                c.contains("vp09.03") ||
                c.contains(".10.") ||
                m.contains("dolby")
        }

        fun videoCodecCompatibilityScore(
            mimeType: String?,
            codec: String?,
            preferCompatH264: Boolean = true
        ): Int {
            val c = codec?.lowercase().orEmpty()
            val m = mimeType?.lowercase().orEmpty()
            if (isHdrOrUnsupportedProfile(c, m)) return -200
            return when {
                c.contains("avc1") || c.contains("h264") -> if (preferCompatH264) 300 else 240
                c.contains("vp9") || c.contains("vp09") || m.contains("webm") -> if (preferCompatH264) 220 else 280
                c.contains("av01") -> 40 // Many mid/low-tier Android chipsets lack hardware AV1 decoding
                m.contains("mp4") && c.isBlank() -> if (preferCompatH264) 260 else 220
                else -> 100
            }
        }

        fun isAudioCodecSafeForDevice(mimeType: String?, codec: String?): Boolean {
            val joined = "${codec.orEmpty()} ${mimeType.orEmpty()}".lowercase()
            return !joined.contains("ec-3") &&
                !joined.contains("ac-3") &&
                !joined.contains("dtsc") &&
                !joined.contains("dtsh") &&
                !joined.contains("mlpa")
        }

        /**
         * Scores an audio stream for `AudioQuality.HIGH` using real effective fidelity:
         * - 256 kbps Opus (itag 774) and 256 kbps AAC (itag 141) always beat 128-160 kbps streams.
         * - At comparable bitrates (~128-160 kbps), Opus (itag 251) beats AAC (itag 140) on psychoacoustic clarity.
         * - Low-bitrate streams (48-64 kbps: itags 139/249/250) are strongly penalized when better streams exist.
         */
        fun scoreHighFidelityAudioStream(bitrateBps: Int, isOpus: Boolean, itag: Int?): Int {
            val normalizedBps = PlayerStyleMath.normalizeBitrateBps(bitrateBps)
            val kbps = normalizedBps / 1000
            val codecBonus = when {
                itag == 774 -> 180 // 256k Opus
                itag == 141 -> 170 // 256k AAC
                isOpus && kbps >= 115 -> 45 // Opus 251 transparency bonus over AAC 140
                isOpus -> 15
                else -> 0
            }
            val lowBitratePenalty = if (kbps in 1..85) -150 else 0
            return kbps + codecBonus + lowBitratePenalty
        }

        fun <T> selectBestVideoCandidate(
            candidates: List<VideoCandidate<T>>,
            quality: VideoQuality,
            preferCompatH264: Boolean = true
        ): VideoCandidate<T>? {
            if (candidates.isEmpty()) return null
            val maxHeight = maxHeightForQuality(quality)
            val targetHeight = targetHeightForQuality(quality)

            val capped = candidates.filter { it.height in 1..maxHeight }
            val resolutionPool = when {
                capped.isNotEmpty() -> capped
                candidates.any { it.height > 0 } -> listOfNotNull(candidates.filter { it.height > 0 }.minByOrNull { it.height })
                else -> candidates
            }

            val standardFpsPool = resolutionPool.filter { it.fps in 1..60 }.ifEmpty { resolutionPool }
            val sdrPool = standardFpsPool.filter { !isHdrOrUnsupportedProfile(it.codec, it.mimeType) }
                .ifEmpty { standardFpsPool }

            return sdrPool.maxWithOrNull(
                compareBy<VideoCandidate<T>>(
                    // Primary: pick height closest to desired quality tier without jumping wildly above cap
                    { -(kotlin.math.abs((if (it.height > 0) it.height else targetHeight) - targetHeight) / 120) },
                    // Secondary: prefer universally supported hardware codecs (H.264 / VP9 > AV1)
                    { videoCodecCompatibilityScore(it.mimeType, it.codec, preferCompatH264) },
                    // Tertiary: prefer closer exact height match then moderate fps/bitrate
                    { -kotlin.math.abs((if (it.height > 0) it.height else targetHeight) - targetHeight) },
                    { if (it.fps in 24..35) 1 else 0 },
                    { it.bitrate }
                )
            )
        }
    }

    init {
        ensureInitialized()
    }

    private fun ensureInitialized() {
        if (isInitialized.compareAndSet(false, true)) {
            try {
                NewPipe.init(NewPipeDownloader(client))
                Log.d(TAG, "NewPipeExtractor initialized successfully with OkHttpDownloader")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize NewPipeExtractor", e)
                com.example.ecodot.util.EcoDotAppLogger.error(
                    com.example.ecodot.util.LogCategory.STREAM,
                    TAG,
                    "NewPipeExtractor init failed",
                    e
                )
                isInitialized.set(false)
            }
        }
    }

    private fun getStreamBitrateBps(stream: AudioStream): Int {
        val rawAvg = stream.averageBitrate
        val raw = if (rawAvg > 0) rawAvg else stream.bitrate
        val fallbackItagBitrate = stream.itagItem?.avgBitrate ?: 0
        return PlayerStyleMath.normalizeBitrateBps(if (raw > 0) raw else fallbackItagBitrate)
    }

    private fun getStreamSampleRateHz(stream: AudioStream): Int {
        val itagRate = stream.itagItem?.sampleRate?.takeIf { it > 0 }
        return itagRate ?: if (isOpusStream(stream)) 48_000 else 44_100
    }

    private fun selectBestAudioStream(
        audioStreams: List<AudioStream>,
        quality: AudioQuality
    ): AudioStream? = when (quality) {
        AudioQuality.HIGH -> {
            audioStreams.maxByOrNull { stream ->
                scoreHighFidelityAudioStream(
                    bitrateBps = getStreamBitrateBps(stream),
                    isOpus = isOpusStream(stream),
                    itag = stream.itag.takeIf { it > 0 }
                )
            }
        }
        AudioQuality.HIGH_AAC -> {
            audioStreams.filter(::isAacStream).maxByOrNull { getStreamBitrateBps(it) }
                ?: audioStreams.maxByOrNull { getStreamBitrateBps(it) }
        }
        AudioQuality.NORMAL -> {
            audioStreams.minByOrNull {
                kotlin.math.abs(getStreamBitrateBps(it) - 128_000)
            } ?: audioStreams.firstOrNull()
        }
        AudioQuality.LOW -> {
            audioStreams.minByOrNull { getStreamBitrateBps(it) }
        }
    }

    private fun isAacStream(stream: AudioStream): Boolean {
        return stream.format == org.schabi.newpipe.extractor.MediaFormat.M4A ||
            stream.codec?.contains("mp4a", ignoreCase = true) == true ||
            stream.itag in setOf(139, 140, 141)
    }

    private fun isOpusStream(stream: AudioStream): Boolean {
        return stream.format == org.schabi.newpipe.extractor.MediaFormat.WEBMA_OPUS ||
            stream.format == org.schabi.newpipe.extractor.MediaFormat.WEBMA ||
            stream.format == org.schabi.newpipe.extractor.MediaFormat.OPUS ||
            stream.codec?.contains("opus", ignoreCase = true) == true
    }

    private fun getVideoResolution(stream: VideoStream): Int {
        val res = stream.resolution ?: return 0
        return res.filter { it.isDigit() }.toIntOrNull() ?: 0
    }

    /**
     * Resolves an unthrottled, signature-deciphered audio streaming URL.
     * NewPipeExtractor handles the JavaScript `n`-parameter transform and signature deciphering on-the-fly.
     */
    suspend fun resolveAudioStream(videoId: String, quality: AudioQuality): String? = withContext(Dispatchers.IO) {
        try {
            ensureInitialized()
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
            val audioStreams = streamInfo.audioStreams

            if (audioStreams.isNullOrEmpty()) {
                Log.w(TAG, "No audio streams found by NewPipe for $videoId")
                com.example.ecodot.util.EcoDotAppLogger.log(
                    com.example.ecodot.util.LogCategory.STREAM,
                    TAG,
                    "No audio streams found by NewPipe for $videoId",
                    level = "W"
                )
                return@withContext null
            }

            val chosenStream = selectBestAudioStream(audioStreams, quality)

            val url = chosenStream?.content
            if (!url.isNullOrEmpty()) {
                val resolvedBitrate = getStreamBitrateBps(chosenStream)
                val resolvedRate = getStreamSampleRateHz(chosenStream)
                if (resolvedBitrate > 0 || chosenStream.itag > 0) {
                    resolvedAudioTelemetry[videoId] = ResolvedAudioTelemetry(
                        bitrateBps = resolvedBitrate,
                        sampleRateHz = resolvedRate,
                        codec = chosenStream.codec,
                        mimeType = chosenStream.format?.mimeType,
                        itag = chosenStream.itag.takeIf { it > 0 }
                    )
                }
                Log.d(TAG, "Resolved unthrottled audio stream for $videoId: rawAvg=${chosenStream.averageBitrate}, bps=$resolvedBitrate, rate=$resolvedRate, itag=${chosenStream.itag}")
                putResolvedSpec(
                    ResolvedStreamSpec(
                        videoId = videoId,
                        isVideo = false,
                        url = url,
                        container = StreamContainer.PROGRESSIVE,
                        sourceClient = "NEWPIPE",
                        mimeType = chosenStream.format?.mimeType,
                        codec = chosenStream.codec,
                        itag = chosenStream.itag.takeIf { it > 0 },
                        expiresAtMs = parseExpiresAtMs(url),
                        audioQuality = quality
                    )
                )
                return@withContext url
            }
            null
        } catch (e: Exception) {
            Log.e(TAG, "NewPipeExtractor failed to resolve stream for $videoId: ${e.message}", e)
            com.example.ecodot.util.EcoDotAppLogger.error(
                com.example.ecodot.util.LogCategory.STREAM,
                TAG,
                "Audio stream resolution failed for $videoId",
                e
            )
            null
        }
    }

    /**
     * Fetches real YouTube metadata + matching audio stream specs via NewPipeExtractor for Song Info.
     */
    suspend fun resolveTrackMetadata(videoId: String, quality: AudioQuality): VideoInfo? = withContext(Dispatchers.IO) {
        try {
            ensureInitialized()
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
            val audioStreams = streamInfo.audioStreams.orEmpty()
            val chosenStream = selectBestAudioStream(audioStreams, quality)

            val cachedTelemetry = resolvedAudioTelemetry[videoId]
            val bitrateBps = chosenStream?.let { getStreamBitrateBps(it) }?.takeIf { it > 0 }
                ?: cachedTelemetry?.bitrateBps?.takeIf { it > 0 }
                ?: 0
            val sampleRateHz = chosenStream?.let { getStreamSampleRateHz(it) }?.takeIf { it > 0 }
                ?: cachedTelemetry?.sampleRateHz?.takeIf { it > 0 }
                ?: 48_000
            val codec = chosenStream?.codec?.takeIf { it.isNotBlank() }
                ?: cachedTelemetry?.codec?.takeIf { it.isNotBlank() }
                ?: if (quality == AudioQuality.HIGH_AAC) "mp4a.40.2" else "opus"
            val mimeType = chosenStream?.format?.mimeType?.takeIf { it.isNotBlank() }
                ?: cachedTelemetry?.mimeType?.takeIf { it.isNotBlank() }
                ?: if (codec.contains("mp4a", ignoreCase = true)) "audio/mp4" else "audio/webm"
            val itagStr = chosenStream?.itag?.takeIf { it > 0 }?.toString()
                ?: cachedTelemetry?.itag?.takeIf { it > 0 }?.toString()
                ?: "—"

            val viewCountRaw = streamInfo.viewCount
            val likeCountRaw = streamInfo.likeCount
            val durationSec = streamInfo.duration.coerceAtLeast(0L)
            val rawDesc = streamInfo.description?.content.orEmpty()
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("<[^>]+>"), "")
                .replace("&amp;", "&")
                .replace("&#39;", "'")
                .replace("&quot;", "\"")
                .trim()

            VideoInfo(
                videoId = videoId,
                title = streamInfo.name.orEmpty(),
                artist = streamInfo.uploaderName.orEmpty(),
                album = "",
                viewCount = if (viewCountRaw >= 0L) "%,d".format(viewCountRaw) else "—",
                likeCount = if (likeCountRaw > 0L) "%,d".format(likeCountRaw) else "—",
                description = rawDesc,
                mimeType = mimeType,
                codec = codec,
                bitrate = PlayerStyleMath.formatBitrateKbpsLabel(bitrateBps) ?: "—",
                itag = itagStr,
                durationSeconds = if (durationSec > 0L) "%d:%02d".format(durationSec / 60, durationSec % 60) else "—",
                sampleRate = if (sampleRateHz % 1000 == 0) "${sampleRateHz / 1000} kHz" else "${(sampleRateHz / 100) / 10.0} kHz",
                channelName = streamInfo.uploaderName.orEmpty(),
                likeCountRaw = likeCountRaw,
                viewCountRaw = viewCountRaw
            )
        } catch (e: Exception) {
            Log.w(TAG, "resolveTrackMetadata via NewPipe failed for $videoId: ${e.message}")
            null
        }
    }

    /**
     * Resolves an unthrottled, device-compatible video stream spec.
     * Supports HLS / DASH manifests, adaptive video+audio merging (when HLS/DASH unavailable or
     * incompatible on a device), and progressive muxed MP4 fallback.
     */
    suspend fun resolveVideoStreamSpec(
        videoId: String,
        quality: VideoQuality,
        allowManifests: Boolean = true,
        preferCompatH264: Boolean = true,
        preferProgressiveOnly: Boolean = false
    ): ResolvedStreamSpec? = withContext(Dispatchers.IO) {
        try {
            ensureInitialized()
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)

            if (!preferProgressiveOnly && allowManifests) {
                if (!streamInfo.hlsUrl.isNullOrEmpty()) {
                    Log.d(TAG, "Selected NewPipe HLS Master stream for $videoId")
                    return@withContext ResolvedStreamSpec(
                        videoId = videoId,
                        isVideo = true,
                        url = streamInfo.hlsUrl,
                        container = StreamContainer.HLS,
                        sourceClient = "NEWPIPE_HLS",
                        mimeType = "application/x-mpegURL",
                        expiresAtMs = parseExpiresAtMs(streamInfo.hlsUrl)
                    ).also(::putResolvedSpec)
                }

                if (!streamInfo.dashMpdUrl.isNullOrEmpty()) {
                    Log.d(TAG, "Selected NewPipe DASH Master stream for $videoId")
                    return@withContext ResolvedStreamSpec(
                        videoId = videoId,
                        isVideo = true,
                        url = streamInfo.dashMpdUrl,
                        container = StreamContainer.DASH,
                        sourceClient = "NEWPIPE_DASH",
                        mimeType = "application/dash+xml",
                        expiresAtMs = parseExpiresAtMs(streamInfo.dashMpdUrl)
                    ).also(::putResolvedSpec)
                }
            }

            if (!preferProgressiveOnly) {
                val videoOnlyCandidates = streamInfo.videoOnlyStreams.orEmpty()
                    .filter { !it.content.isNullOrEmpty() }
                    .map { vs ->
                        VideoCandidate(
                            item = vs,
                            height = getVideoResolution(vs),
                            mimeType = vs.format?.mimeType,
                            codec = vs.codec,
                            bitrate = (vs.itagItem?.avgBitrate ?: 0).toLong(),
                            fps = vs.itagItem?.fps?.takeIf { it > 0 } ?: 30
                        )
                    }
                val safeAudioStreams = streamInfo.audioStreams.orEmpty()
                    .filter { !it.content.isNullOrEmpty() && isAudioCodecSafeForDevice(it.format?.mimeType, it.codec) }
                val bestVideo = selectBestVideoCandidate(videoOnlyCandidates, quality, preferCompatH264)
                val preferAacForMp4 = bestVideo?.mimeType?.contains("mp4", ignoreCase = true) == true
                val pairedAudio = if (preferAacForMp4) {
                    safeAudioStreams.filter(::isAacStream).maxByOrNull { getStreamBitrateBps(it) }
                        ?: selectBestAudioStream(safeAudioStreams, AudioQuality.HIGH)
                } else {
                    selectBestAudioStream(safeAudioStreams, AudioQuality.HIGH)
                }

                val videoUrl = bestVideo?.item?.content
                val audioUrl = pairedAudio?.content
                if (!videoUrl.isNullOrEmpty() && !audioUrl.isNullOrEmpty()) {
                    Log.d(
                        TAG,
                        "Selected NewPipe MERGED_ADAPTIVE for $videoId: ${bestVideo.height}p (${bestVideo.codec ?: bestVideo.mimeType}) + audio itag=${pairedAudio.itag}"
                    )
                    return@withContext ResolvedStreamSpec(
                        videoId = videoId,
                        isVideo = true,
                        url = videoUrl,
                        audioUrl = audioUrl,
                        container = StreamContainer.MERGED_ADAPTIVE,
                        sourceClient = "NEWPIPE_MERGED",
                        mimeType = bestVideo.mimeType,
                        codec = bestVideo.codec,
                        itag = bestVideo.item.itag.takeIf { it > 0 },
                        height = bestVideo.height,
                        expiresAtMs = minOf(parseExpiresAtMs(videoUrl), parseExpiresAtMs(audioUrl))
                    ).also(::putResolvedSpec)
                }
            }

            val muxedCandidates = streamInfo.videoStreams.orEmpty()
                .filter { !it.content.isNullOrEmpty() }
                .map { vs ->
                    VideoCandidate(
                        item = vs,
                        height = getVideoResolution(vs),
                        mimeType = vs.format?.mimeType,
                        codec = vs.codec,
                        bitrate = (vs.itagItem?.avgBitrate ?: 0).toLong(),
                        fps = vs.itagItem?.fps?.takeIf { it > 0 } ?: 30
                    )
                }
            val chosenMuxed = selectBestVideoCandidate(muxedCandidates, quality, preferCompatH264)
            val muxedUrl = chosenMuxed?.item?.content
            if (!muxedUrl.isNullOrEmpty()) {
                Log.d(TAG, "Selected NewPipe PROGRESSIVE video for $videoId: ${chosenMuxed.height}p")
                return@withContext ResolvedStreamSpec(
                    videoId = videoId,
                    isVideo = true,
                    url = muxedUrl,
                    container = StreamContainer.PROGRESSIVE,
                    sourceClient = "NEWPIPE_PROGRESSIVE",
                    mimeType = chosenMuxed.mimeType,
                    codec = chosenMuxed.codec,
                    itag = chosenMuxed.item.itag.takeIf { it > 0 },
                    height = chosenMuxed.height,
                    expiresAtMs = parseExpiresAtMs(muxedUrl)
                ).also(::putResolvedSpec)
            }

            null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resolve video stream for $videoId: ${e.message}", e)
            com.example.ecodot.util.EcoDotAppLogger.error(
                com.example.ecodot.util.LogCategory.STREAM,
                TAG,
                "Video stream resolution failed for $videoId",
                e
            )
            null
        }
    }

    suspend fun resolveVideoStream(videoId: String, quality: VideoQuality): String? =
        resolveVideoStreamSpec(videoId, quality)?.url
}
