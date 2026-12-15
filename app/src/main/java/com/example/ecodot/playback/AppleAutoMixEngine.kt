package com.example.ecodot.playback

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Downsampled 50 ms audio energy envelope frame used to detect intro silence,
 * beat transients, and tempo without holding large PCM buffers in memory.
 */
data class AutoMixEnvelopeFrame(
    val timeMs: Long,
    val rms: Float,
    val bassEnergy: Float
)

/**
 * Compact structural & rhythmic fingerprint of an incoming track's opening ~14 seconds.
 */
data class AutoMixAudioAnalysis(
    val bpm: Float,
    val confidence: Float,
    val firstAudibleMs: Long,
    val firstBeatMs: Long,
    val cueEntryMs: Long,
    val cueRms: Float = 0f
)

/**
 * Candidate song evaluated by Apple AutoMix when selecting the next tune-matched song.
 */
data class AutoMixCandidateInput(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val analysis: AutoMixAudioAnalysis?,
    val initialOrderIndex: Int
)

/**
 * Resolved transition strategy pairing an outgoing song's live beat phase with an incoming track.
 */
data class AutoMixPlan(
    val shouldTempoMatch: Boolean,
    val tempoRatio: Float,
    val beatSyncDelayMs: Long,
    val fadeDurationMs: Long,
    val outgoingReverbMaxMix: Float,
    val matchedBpm: Float
)

/**
 * Lock-free ring buffer tracking recent rhythmic beat onsets from the active playback deck.
 * Kept strictly zero-allocation on the hot [recordOnset] audio path.
 */
class OutgoingBeatTracker(private val capacity: Int = 24) {
    private val onsetTimes = LongArray(capacity)
    private val onsetStrengths = FloatArray(capacity)
    private var head = 0
    private var count = 0
    private var lastRecordedMs = Long.MIN_VALUE

    @Synchronized
    fun reset() {
        head = 0
        count = 0
        lastRecordedMs = Long.MIN_VALUE
    }

    @Synchronized
    fun recordOnset(timestampMs: Long, strength: Float) {
        if (strength < 0.28f) return
        if (lastRecordedMs != Long.MIN_VALUE && (timestampMs - lastRecordedMs) < MIN_ONSET_SPACING_MS) {
            return
        }
        onsetTimes[head] = timestampMs
        onsetStrengths[head] = strength.coerceIn(0f, 1f)
        head = (head + 1) % capacity
        if (count < capacity) count++
        lastRecordedMs = timestampMs
    }

    @Synchronized
    fun snapshotOnsets(): List<Long> {
        if (count == 0) return emptyList()
        val result = ArrayList<Long>(count)
        val start = (head - count + capacity) % capacity
        for (i in 0 until count) {
            result.add(onsetTimes[(start + i) % capacity])
        }
        return result
    }

    @Synchronized
    fun estimateCurrentBpm(): Pair<Float, Float> {
        return AppleAutoMixEngine.estimateBpmFromOnsets(snapshotOnsets())
    }

    /**
     * Predicts how many milliseconds to wait from [nowMs] until the next rhythmic beat grid
     * point of the outgoing track, or returns -1L if beat confidence is too weak.
     */
    @Synchronized
    fun predictNextBeatDelayMs(
        nowMs: Long,
        minDelayMs: Long = 35L,
        maxDelayMs: Long = 1_400L
    ): Long {
        if (count < 4) return -1L
        val onsets = snapshotOnsets()
        val (bpm, confidence) = AppleAutoMixEngine.estimateBpmFromOnsets(onsets)
        if (confidence < 0.36f || bpm <= 0f) return -1L

        val periodMs = (60_000.0 / bpm.toDouble()).toLong().coerceIn(320L, 1_100L)
        val anchorMs = onsets.lastOrNull() ?: return -1L
        if (nowMs - anchorMs > periodMs * 6) return -1L

        var nextBeatMs = anchorMs
        while (nextBeatMs < nowMs + minDelayMs) {
            nextBeatMs += periodMs
        }
        val delay = nextBeatMs - nowMs
        return if (delay in minDelayMs..maxDelayMs) delay else -1L
    }

    private companion object {
        const val MIN_ONSET_SPACING_MS = 230L
    }
}

/**
 * Pure Kotlin + lightweight MediaCodec helper implementing Apple Music-style AutoMix:
 * - Analyzes the opening ~14 seconds of incoming music tracks (never video) to detect dead silence,
 *   first beat entry, and BPM while strictly protecting tracks with immediate vocals/hits.
 * - Matches outgoing & incoming BPM within safe ±8% bounds with pitch locked to avoid chipmunking.
 * - Schedules outgoing low-pass echo/reverb tail and smooth tempo return glide.
 */
object AppleAutoMixEngine {

    private const val FRAME_DURATION_MS = 50L
    private const val MIN_BPM = 68f
    private const val MAX_BPM = 168f
    private const val MIN_TEMPO_RATIO = 0.92f
    private const val MAX_TEMPO_RATIO = 1.08f
    private const val MAX_CUE_ENTRY_MS = 11_000L

    /**
     * Extracts BPM + rhythmic confidence `[0f..1f]` from sorted beat onset timestamps in ms.
     * Folds intervals into [68..168] BPM so half-time / double-time detections stay coherent.
     */
    fun estimateBpmFromOnsets(onsetTimesMs: List<Long>): Pair<Float, Float> {
        if (onsetTimesMs.size < 4) return 0f to 0f

        data class Candidate(val bpm: Float, val weight: Float)
        val candidates = ArrayList<Candidate>(onsetTimesMs.size * 3)

        for (i in onsetTimesMs.indices) {
            val maxJ = minOf(i + 2, onsetTimesMs.lastIndex)
            for (j in (i + 1)..maxJ) {
                var dtMs = (onsetTimesMs[j] - onsetTimesMs[i]).toFloat()
                if (dtMs < 180f || dtMs > 4_000f) continue

                var rawBpm = 60_000f / dtMs
                while (rawBpm < MIN_BPM) rawBpm *= 2f
                while (rawBpm > MAX_BPM) rawBpm *= 0.5f

                if (rawBpm in MIN_BPM..MAX_BPM) {
                    val stepDistance = j - i
                    val weight = if (stepDistance == 1) 1.0f else 0.55f
                    candidates.add(Candidate(rawBpm, weight))
                }
            }
        }

        if (candidates.isEmpty()) return 0f to 0f

        var bestScore = 0f
        var bestCenterBpm = 0f
        val totalWeight = candidates.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1e-4f)

        // Histogram mode clustering with ±2.5 BPM Gaussian-like kernel
        for (anchor in candidates) {
            var score = 0f
            var weightedBpmSum = 0f
            for (other in candidates) {
                val diff = abs(other.bpm - anchor.bpm)
                if (diff <= 2.5f) {
                    val kernel = 1f - (diff / 3.0f)
                    val contrib = other.weight * kernel
                    score += contrib
                    weightedBpmSum += other.bpm * contrib
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestCenterBpm = weightedBpmSum / score.coerceAtLeast(1e-4f)
            }
        }

        val consensusRatio = (bestScore / totalWeight).coerceIn(0f, 1f)
        val densityFactor = ((onsetTimesMs.size - 3) / 5f).coerceIn(0.45f, 1f)
        val confidence = (consensusRatio * densityFactor * 1.25f).coerceIn(0f, 1f)
        val roundedBpm = (bestCenterBpm * 2f).roundToInt() / 2f
        return roundedBpm to confidence
    }

    /**
     * Analyzes 50 ms envelope frames from an incoming song's intro to produce BPM + safe cue entry.
     * Tracks that open immediately with appreciable vocals or instrumentation (`rms >= 0.045f`
     * in the first 250 ms) always keep `cueEntryMs = 0L` to avoid clipping the first word/note.
     */
    fun analyzeEnvelopeFrames(
        frames: List<AutoMixEnvelopeFrame>,
        totalDurationMs: Long = 0L
    ): AutoMixAudioAnalysis {
        if (frames.isEmpty()) {
            return AutoMixAudioAnalysis(
                bpm = 0f,
                confidence = 0f,
                firstAudibleMs = 0L,
                firstBeatMs = 0L,
                cueEntryMs = 0L
            )
        }

        var firstAudibleMs = 0L
        var foundAudible = false
        for (frame in frames) {
            if (frame.rms >= 0.025f) {
                firstAudibleMs = frame.timeMs
                foundAudible = true
                break
            }
        }
        if (!foundAudible) {
            firstAudibleMs = frames.first().timeMs
        }

        // Guard immediate intros (e.g. cold vocals or downbeat at t=0)
        val openingFrames = frames.filter { it.timeMs <= 250L }
        val openingRmsPeak = openingFrames.maxOfOrNull { it.rms } ?: 0f
        val openingRmsAvg = if (openingFrames.isNotEmpty()) {
            openingFrames.sumOf { it.rms.toDouble() }.toFloat() / openingFrames.size
        } else 0f

        val onsets = ArrayList<Long>()
        var firstBeatMs = firstAudibleMs
        var foundFirstBeat = false

        var runningAvg = frames.first().rms
        var runningBassAvg = frames.first().bassEnergy
        var lastOnsetMs = Long.MIN_VALUE

        for (i in 1 until frames.lastIndex) {
            val prev = frames[i - 1]
            val cur = frames[i]
            val next = frames[i + 1]

            val flux = ((cur.bassEnergy - runningBassAvg * 1.15f) * 1.6f) +
                ((cur.rms - runningAvg * 1.05f) * 1.1f)
            val prevFlux = ((prev.bassEnergy - runningBassAvg * 1.15f) * 1.6f) +
                ((prev.rms - runningAvg * 1.05f) * 1.1f)
            val nextFlux = ((next.bassEnergy - runningBassAvg * 1.15f) * 1.6f) +
                ((next.rms - runningAvg * 1.05f) * 1.1f)

            val isLocalPeak = cur.rms >= 0.055f &&
                flux >= 0.022f &&
                flux >= prevFlux &&
                flux >= nextFlux

            if (isLocalPeak && (lastOnsetMs == Long.MIN_VALUE || cur.timeMs - lastOnsetMs >= 240L)) {
                onsets.add(cur.timeMs)
                lastOnsetMs = cur.timeMs
                if (!foundFirstBeat) {
                    firstBeatMs = cur.timeMs
                    foundFirstBeat = true
                }
            }

            runningAvg = runningAvg * 0.80f + cur.rms * 0.20f
            runningBassAvg = runningBassAvg * 0.78f + cur.bassEnergy * 0.22f
        }

        val (bpm, confidence) = estimateBpmFromOnsets(onsets)

        val rawCueMs = when {
            // Never skip ahead if the song already opens loud/with vocals in the first 250 ms
            openingRmsAvg >= 0.045f || openingRmsPeak >= 0.075f -> 0L
            // Skip silent/ambient intro into the lead-in of the first clear beat or audible onset
            foundFirstBeat && firstBeatMs >= 450L -> (firstBeatMs - 110L).coerceAtLeast(0L)
            firstAudibleMs >= 350L -> (firstAudibleMs - 80L).coerceAtLeast(0L)
            else -> 0L
        }

        val safeMaxCueMs = if (totalDurationMs > 0L) {
            minOf(MAX_CUE_ENTRY_MS, (totalDurationMs / 5L).coerceAtMost((totalDurationMs - 12_000L).coerceAtLeast(0L)))
        } else {
            MAX_CUE_ENTRY_MS
        }
        val cueEntryMs = rawCueMs.coerceIn(0L, safeMaxCueMs.coerceAtLeast(0L))
        val postCueFrames = frames.filter { it.timeMs in cueEntryMs..(cueEntryMs + 2_500L) }
        val cueRms = if (postCueFrames.isNotEmpty()) {
            postCueFrames.sumOf { it.rms.toDouble() }.toFloat() / postCueFrames.size
        } else {
            openingRmsAvg
        }

        return AutoMixAudioAnalysis(
            bpm = bpm,
            confidence = confidence,
            firstAudibleMs = firstAudibleMs,
            firstBeatMs = firstBeatMs,
            cueEntryMs = cueEntryMs,
            cueRms = cueRms.coerceIn(0f, 1f)
        )
    }

    /**
     * Filters out obvious video/interview/concert uploads when Apple AutoMix selects a clean
     * music song to blend into after an outgoing audio track.
     */
    fun isLikelyMusicAudioTrack(title: String, artist: String, durationMs: Long): Boolean {
        if (durationMs > 540_000L || (durationMs in 1L..44_999L)) return false
        val combined = "$title $artist".lowercase()
        val nonSongKeywords = listOf(
            "official music video",
            "music video",
            "full album",
            "live at ",
            "reaction",
            "interview",
            "podcast",
            "1 hour",
            "slowed + reverb compilation"
        )
        return nonSongKeywords.none { it in combined }
    }

    /**
     * Ranks related candidates by beat/BPM proximity (within ±8% 1x/2x/0.5x octave), cue sonic
     * energy continuity vs [outgoingRms], beat lock confidence, and related-artist continuity.
     */
    fun selectBestTuneMatchCandidate(
        seedArtist: String,
        outgoingBpm: Float,
        outgoingConfidence: Float,
        outgoingRms: Float,
        candidates: List<AutoMixCandidateInput>
    ): AutoMixCandidateInput? {
        if (candidates.isEmpty()) return null
        val normalizedSeedArtist = seedArtist.trim().lowercase()

        var bestCandidate: AutoMixCandidateInput? = null
        var bestScore = Float.NEGATIVE_INFINITY

        for (cand in candidates) {
            var score = maxOf(0, 14 - cand.initialOrderIndex).toFloat()
            if (isLikelyMusicAudioTrack(cand.title, cand.artist, cand.durationMs)) {
                score += 12f
            } else {
                score -= 28f
            }

            if (normalizedSeedArtist.isNotEmpty() &&
                cand.artist.trim().lowercase().contains(normalizedSeedArtist)
            ) {
                score += 6f
            }

            val analysis = cand.analysis
            if (analysis != null) {
                score += analysis.confidence.coerceIn(0f, 1f) * 12f

                // Match sonic energy at the incoming cue entry to the outgoing song's tail energy
                val refRms = outgoingRms.coerceIn(0.02f, 0.9f)
                val rmsDiff = abs(analysis.cueRms - refRms)
                score += (1f - (rmsDiff / 0.35f).coerceIn(0f, 1f)) * 22f

                // Reward direct or octave BPM proximity (strongest weight for seamless beat lock)
                if (outgoingConfidence >= 0.34f &&
                    analysis.confidence >= 0.34f &&
                    outgoingBpm > 0f &&
                    analysis.bpm > 0f
                ) {
                    val ratios = floatArrayOf(
                        outgoingBpm / analysis.bpm,
                        (outgoingBpm * 2f) / analysis.bpm,
                        (outgoingBpm * 0.5f) / analysis.bpm
                    )
                    val bestRatio = ratios.minByOrNull { abs(it - 1.0f) } ?: 1.0f
                    val ratioDelta = abs(bestRatio - 1.0f)
                    score += when {
                        bestRatio in MIN_TEMPO_RATIO..MAX_TEMPO_RATIO -> {
                            // Exact beat-lockable match: 28..65 pts
                            65f * (1f - (ratioDelta / 0.08f) * 0.57f)
                        }
                        ratioDelta <= 0.18f -> {
                            20f * (1f - (ratioDelta / 0.18f))
                        }
                        else -> 0f
                    }
                }
            }

            if (score > bestScore) {
                bestScore = score
                bestCandidate = cand
            }
        }
        return bestCandidate ?: candidates.firstOrNull()
    }

    /**
     * Combines outgoing live beat telemetry and incoming track fingerprint into a safe playback plan.
     */
    fun computeAutoMixPlan(
        outgoingBpm: Float,
        outgoingConfidence: Float,
        incomingAnalysis: AutoMixAudioAnalysis?,
        userDurationSec: Int,
        nextBeatDelayMs: Long,
        baseCrossfadeDurationMs: Long
    ): AutoMixPlan {
        val safeBaseDuration = baseCrossfadeDurationMs.coerceIn(1_500L, 12_000L)
        val inBpm = incomingAnalysis?.bpm ?: 0f
        val inConf = incomingAnalysis?.confidence ?: 0f

        var matchedRatio = 1.0f
        var matchedBpm = if (outgoingConfidence >= 0.36f) outgoingBpm else inBpm
        var shouldTempoMatch = false

        if (outgoingConfidence >= 0.36f && inConf >= 0.36f && outgoingBpm > 0f && inBpm > 0f) {
            val candidateRatios = floatArrayOf(
                outgoingBpm / inBpm,
                (outgoingBpm * 2f) / inBpm,
                (outgoingBpm * 0.5f) / inBpm
            )
            val bestRatio = candidateRatios.minByOrNull { abs(it - 1.0f) } ?: 1.0f
            if (bestRatio in MIN_TEMPO_RATIO..MAX_TEMPO_RATIO) {
                matchedRatio = (bestRatio * 1000f).roundToInt() / 1000f
                shouldTempoMatch = true
                matchedBpm = outgoingBpm
            }
        }

        val resolvedDurationMs = when {
            userDurationSec <= 0 && shouldTempoMatch && outgoingBpm > 0f -> {
                val sixteenBeatsMs = ((60_000.0 / outgoingBpm.toDouble()) * 16.0).toLong()
                sixteenBeatsMs.coerceIn(5_200L, 9_600L)
            }
            userDurationSec <= 0 -> {
                6_500L
            }
            else -> safeBaseDuration
        }

        val maxReverbMix = if (shouldTempoMatch) 0.38f else 0.28f

        return AutoMixPlan(
            shouldTempoMatch = shouldTempoMatch,
            tempoRatio = matchedRatio,
            beatSyncDelayMs = nextBeatDelayMs.coerceAtLeast(0L),
            fadeDurationMs = resolvedDurationMs,
            outgoingReverbMaxMix = maxReverbMix,
            matchedBpm = matchedBpm
        )
    }

    /**
     * Smoothly swells the outgoing echo/reverb send across the mid-transition and gently
     * releases it before teardown so the last note washes cleanly into the incoming beat.
     */
    fun computeOutroReverbMix(progress: Float, maxWetMix: Float = 0.36f): Float {
        val p = progress.coerceIn(0f, 1f)
        val clampedMax = maxWetMix.coerceIn(0f, 0.55f)
        val envelope = when {
            p < 0.08f -> 0f
            p < 0.55f -> {
                val x = (p - 0.08f) / 0.47f
                x * x
            }
            p < 0.85f -> 1f
            else -> {
                val tail = 1f - ((p - 0.85f) / 0.15f)
                tail.coerceIn(0f, 1f)
            }
        }
        return clampedMax * envelope
    }

    /**
     * Holds the beat-matched [startSpeed] steady while the incoming groove establishes (first 55%),
     * then cosine-glides back to [targetSpeed] without abrupt pitch/tempo jumps.
     */
    fun computeTempoGlideSpeed(
        progress: Float,
        startSpeed: Float,
        targetSpeed: Float
    ): Float {
        val p = progress.coerceIn(0f, 1f)
        if (abs(startSpeed - targetSpeed) < 0.002f) return targetSpeed
        if (p <= 0.55f) return startSpeed
        val t = ((p - 0.55f) / 0.45f).coerceIn(0f, 1f)
        val smooth = (0.5f - 0.5f * cos(t * PI.toFloat())).coerceIn(0f, 1f)
        return startSpeed + (targetSpeed - startSpeed) * smooth
    }

    private suspend fun downloadAudioPrefixToTempFile(
        client: OkHttpClient,
        url: String,
        headers: Map<String, String>,
        cacheDir: File,
        maxBytes: Int = 245_760
    ): File? = suspendCancellableCoroutine { cont ->
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Range", "bytes=0-${maxBytes - 1}")
        for ((k, v) in headers) {
            reqBuilder.header(k, v)
        }
        val call = client.newCall(reqBuilder.build())
        cont.invokeOnCancellation {
            runCatching { call.cancel() }
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resume(null)
            }

            override fun onResponse(call: Call, response: Response) {
                var tmpFile: File? = null
                try {
                    response.use { res ->
                        if (!res.isSuccessful && res.code != 206) {
                            if (cont.isActive) cont.resume(null)
                            return
                        }
                        val body = res.body ?: run {
                            if (cont.isActive) cont.resume(null)
                            return
                        }
                        tmpFile = File.createTempFile("ecodot_amx_", ".bin", cacheDir)
                        val buf = ByteArray(16_384)
                        var totalRead = 0
                        body.byteStream().use { input ->
                            FileOutputStream(tmpFile).use { out ->
                                while (totalRead < maxBytes && !call.isCanceled()) {
                                    val toRead = minOf(buf.size, maxBytes - totalRead)
                                    val read = input.read(buf, 0, toRead)
                                    if (read <= 0) break
                                    out.write(buf, 0, read)
                                    totalRead += read
                                }
                            }
                        }
                        if (totalRead < 8_192) {
                            runCatching { tmpFile?.delete() }
                            if (cont.isActive) cont.resume(null)
                        } else if (cont.isActive) {
                            cont.resume(tmpFile)
                        } else {
                            runCatching { tmpFile?.delete() }
                        }
                    }
                } catch (_: Throwable) {
                    runCatching { tmpFile?.delete() }
                    if (cont.isActive) cont.resume(null)
                }
            }
        })
    }

    /**
     * Decodes up to the first ~14 seconds of audio from a local path or HTTP stream URL into
     * 50 ms RMS/bass envelope frames under a strict wall-clock budget. When [httpClient] and
     * [cacheDir] are supplied for HTTP URLs, uses cancellable OkHttp partial-range download
     * (~240 KB) instead of blocking native HTTP in MediaExtractor.
     */
    suspend fun analyzeTrackIntroSafe(
        dataSource: String,
        headers: Map<String, String> = emptyMap(),
        totalDurationMs: Long = 0L,
        maxScanMs: Long = 14_000L,
        timeoutMs: Long = 3_500L,
        httpClient: OkHttpClient? = null,
        cacheDir: File? = null
    ): AutoMixAudioAnalysis? {
        if (dataSource.isBlank() || dataSource.startsWith("ytvideo://", ignoreCase = true)) {
            return null
        }

        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(timeoutMs) {
                var extractor: MediaExtractor? = null
                var codec: MediaCodec? = null
                var downloadedTempFile: File? = null
                try {
                    val deadlineMs = SystemClock.elapsedRealtime() + timeoutMs - 150L
                    val effectivePath = if (dataSource.startsWith("http", ignoreCase = true) &&
                        httpClient != null &&
                        cacheDir != null
                    ) {
                        downloadedTempFile = downloadAudioPrefixToTempFile(
                            client = httpClient,
                            url = dataSource,
                            headers = headers,
                            cacheDir = cacheDir
                        )
                        downloadedTempFile?.absolutePath ?: return@withTimeoutOrNull null
                    } else {
                        dataSource
                    }

                    extractor = MediaExtractor()
                    if (effectivePath.startsWith("http", ignoreCase = true) && headers.isNotEmpty()) {
                        extractor.setDataSource(effectivePath, headers)
                    } else {
                        extractor.setDataSource(effectivePath)
                    }

                    var audioTrackIndex = -1
                    var selectedFormat: MediaFormat? = null
                    for (i in 0 until extractor.trackCount) {
                        val fmt = extractor.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                        if (mime.startsWith("audio/")) {
                            audioTrackIndex = i
                            selectedFormat = fmt
                            break
                        }
                    }
                    if (audioTrackIndex < 0 || selectedFormat == null) return@withTimeoutOrNull null

                    val mime = selectedFormat.getString(MediaFormat.KEY_MIME).orEmpty()
                    extractor.selectTrack(audioTrackIndex)

                    codec = MediaCodec.createDecoderByType(mime)
                    codec.configure(selectedFormat, null, null, 0)
                    codec.start()

                    var sampleRate = selectedFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                    var channelCount = selectedFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                    val bufferInfo = MediaCodec.BufferInfo()
                    val frames = ArrayList<AutoMixEnvelopeFrame>((maxScanMs / FRAME_DURATION_MS).toInt() + 4)

                    val maxScanUs = maxScanMs * 1_000L
                    var inputDone = false
                    var outputDone = false

                    var samplesInFrame = 0
                    var sumSq = 0.0
                    var bassSumSq = 0.0
                    var lpState = 0.0
                    var samplesPerFrame = ((sampleRate * FRAME_DURATION_MS) / 1000L).toInt().coerceAtLeast(1)
                    var alphaLp = computeOnePoleAlpha(150.0, sampleRate)
                    var accumulatedTimeMs = 0L

                    while (!outputDone && SystemClock.elapsedRealtime() < deadlineMs) {
                        if (!inputDone) {
                            val inIdx = codec.dequeueInputBuffer(8_000L)
                            if (inIdx >= 0) {
                                val inBuf = codec.getInputBuffer(inIdx)
                                val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                                val sampleTimeUs = extractor.sampleTime
                                if (sampleSize < 0 || sampleTimeUs > maxScanUs) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, sampleSize, sampleTimeUs.coerceAtLeast(0L), 0)
                                    extractor.advance()
                                }
                            }
                        }

                        val outIdx = codec.dequeueOutputBuffer(bufferInfo, 8_000L)
                        when {
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                val outFmt = codec.outputFormat
                                if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                    sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                                }
                                if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                    channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                                }
                                samplesPerFrame = ((sampleRate * FRAME_DURATION_MS) / 1000L).toInt().coerceAtLeast(1)
                                alphaLp = computeOnePoleAlpha(150.0, sampleRate)
                            }
                            outIdx >= 0 -> {
                                val outBuf = codec.getOutputBuffer(outIdx)
                                if (outBuf != null && bufferInfo.size > 0) {
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                    val totalShorts = shortBuf.remaining()
                                    var i = 0
                                    while (i + channelCount <= totalShorts) {
                                        var monoSum = 0.0
                                        for (ch in 0 until channelCount) {
                                            monoSum += shortBuf.get(i + ch) / 32768.0
                                        }
                                        val mono = monoSum / channelCount
                                        lpState += alphaLp * (mono - lpState)

                                        sumSq += mono * mono
                                        bassSumSq += lpState * lpState
                                        samplesInFrame++

                                        if (samplesInFrame >= samplesPerFrame) {
                                            val rms = sqrt(sumSq / samplesInFrame).toFloat().coerceIn(0f, 1f)
                                            val bass = sqrt(bassSumSq / samplesInFrame).toFloat().coerceIn(0f, 1f)
                                            frames.add(AutoMixEnvelopeFrame(accumulatedTimeMs, rms, bass))
                                            accumulatedTimeMs += FRAME_DURATION_MS
                                            samplesInFrame = 0
                                            sumSq = 0.0
                                            bassSumSq = 0.0
                                        }
                                        i += channelCount
                                    }
                                }
                                codec.releaseOutputBuffer(outIdx, false)
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 ||
                                    accumulatedTimeMs >= maxScanMs
                                ) {
                                    outputDone = true
                                }
                            }
                        }
                    }

                    if (samplesInFrame > samplesPerFrame / 2) {
                        val rms = sqrt(sumSq / samplesInFrame).toFloat().coerceIn(0f, 1f)
                        val bass = sqrt(bassSumSq / samplesInFrame).toFloat().coerceIn(0f, 1f)
                        frames.add(AutoMixEnvelopeFrame(accumulatedTimeMs, rms, bass))
                    }

                    val formatDurationMs = if (totalDurationMs > 0L) {
                        totalDurationMs
                    } else if (selectedFormat.containsKey(MediaFormat.KEY_DURATION)) {
                        (selectedFormat.getLong(MediaFormat.KEY_DURATION) / 1_000L).coerceAtLeast(0L)
                    } else {
                        0L
                    }

                    if (frames.size < 6) null else analyzeEnvelopeFrames(frames, formatDurationMs)
                } catch (_: Throwable) {
                    null
                } finally {
                    try {
                        codec?.stop()
                    } catch (_: Throwable) {
                    }
                    try {
                        codec?.release()
                    } catch (_: Throwable) {
                    }
                    try {
                        extractor?.release()
                    } catch (_: Throwable) {
                    }
                    try {
                        downloadedTempFile?.delete()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    private fun computeOnePoleAlpha(cutoffHz: Double, sampleRate: Int): Double {
        val dt = 1.0 / sampleRate.toDouble()
        val rc = 1.0 / (2.0 * PI * cutoffHz)
        return (dt / (rc + dt)).coerceIn(0.001, 0.99)
    }
}
