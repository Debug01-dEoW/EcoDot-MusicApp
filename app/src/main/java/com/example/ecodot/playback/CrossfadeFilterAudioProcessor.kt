package com.example.ecodot.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lock-free audio/beat telemetry updated directly from ExoPlayer's PCM buffer.
 * Zero per-buffer heap allocations; works identically for audio and music video streams
 * without requiring runtime microphone permissions.
 */
object PlaybackAudioTelemetry {
    val beatTracker = OutgoingBeatTracker()

    @Volatile
    var rmsLevel: Float = 0f
        private set

    @Volatile
    var bassEnergy: Float = 0f
        private set

    @Volatile
    var beatPulse: Float = 0f
        private set

    @Volatile
    var updatedAtNanos: Long = 0L
        private set

    internal fun pushSampleFrame(rms: Float, bassRms: Float) {
        val nextRms = (rmsLevel * 0.68f + (rms * 1.9f).coerceIn(0f, 1f) * 0.32f).coerceIn(0f, 1f)
        rmsLevel = nextRms

        val normalizedBass = (bassRms * 2.5f).coerceIn(0f, 1f)
        val prevBass = bassEnergy
        val nextBass = prevBass * 0.72f + normalizedBass * 0.28f
        bassEnergy = nextBass

        // Transient onset spikes sharply on kicks/snares/vocals and decays smoothly
        val onset = ((normalizedBass - nextRms * 0.82f) * 2.8f).coerceAtLeast(0f)
        val combinedPulse = (onset + nextBass * 0.48f).coerceIn(0f, 1f)
        beatPulse = maxOf(beatPulse * 0.80f, combinedPulse)
        if (onset > 0.26f) {
            beatTracker.recordOnset(
                timestampMs = System.nanoTime() / 1_000_000L,
                strength = combinedPulse
            )
        }
        updatedAtNanos = System.nanoTime()
    }

    internal fun reset() {
        rmsLevel = 0f
        bassEnergy = 0f
        beatPulse = 0f
        updatedAtNanos = 0L
        beatTracker.reset()
    }
}

/**
 * Media3 PCM AudioProcessor that powers two SimpMusic AutoMix / Crossfade features with
 * zero per-buffer heap allocations:
 * 1. DJ-Style Transition: smooth real-time 24 dB/oct (cascaded 4th-order biquad)
 *    low-pass / high-pass sweeps during crossfade.
 * 2. Live RMS & beat envelope tracking: lets Auto crossfade detect quiet outros and UI lyrics react to beat.
 */
@UnstableApi
class CrossfadeFilterAudioProcessor : BaseAudioProcessor() {

    enum class FilterMode {
        NONE,
        LOW_PASS,
        HIGH_PASS
    }

    @Volatile
    private var filterMode: FilterMode = FilterMode.NONE

    @Volatile
    private var targetCutoffHz: Float = 18_000f

    @Volatile
    private var useSteepSlope: Boolean = true

    @Volatile
    private var isTelemetryPrimary: Boolean = true

    // Incremented on the control thread whenever filter history must be cleared on the audio thread.
    @Volatile
    private var pendingResetGeneration: Int = 0
    private var appliedResetGeneration: Int = 0

    @Volatile
    var smoothedRms: Float = 0.5f
        private set

    // Biquad history per channel (up to 8 channels, two cascaded stages = 24 dB/oct DJ slope)
    private val maxChannels = 8
    private val x1 = DoubleArray(maxChannels)
    private val x2 = DoubleArray(maxChannels)
    private val y1 = DoubleArray(maxChannels)
    private val y2 = DoubleArray(maxChannels)
    private val s2x1 = DoubleArray(maxChannels)
    private val s2x2 = DoubleArray(maxChannels)
    private val s2y1 = DoubleArray(maxChannels)
    private val s2y2 = DoubleArray(maxChannels)

    private var bassLp: Double = 0.0
    private var cachedMode: FilterMode = FilterMode.NONE
    private var cachedCutoffHz: Float = -1f
    private var cachedSampleRate: Int = 0
    private var filterBlend: Double = 0.0

    // Normalized Butterworth biquad coefficients (Q = 0.7071 per stage)
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    // Pre-allocated warm dual-tap stereo echo tail for Apple AutoMix outro sustain (zero queueInput allocs)
    @Volatile
    private var targetAutoMixTailMix: Float = 0f
    private var appliedAutoMixTailMix: Double = 0.0
    private var tailDelayLines: Array<DoubleArray> = emptyArray()
    private var tailDelaySize: Int = 0
    private var tailTap1Frames: Int = 0
    private var tailTap2Frames: Int = 0
    private var tailWritePos: Int = 0
    private val tailDampLp = DoubleArray(maxChannels)
    private var tailWarmAlpha: Double = 0.25

    fun setTelemetryPrimary(primary: Boolean) {
        isTelemetryPrimary = primary
    }

    fun setAutoMixTail(wetMix: Float) {
        targetAutoMixTailMix = wetMix.coerceIn(0f, 0.55f)
    }

    fun setFilter(mode: FilterMode, cutoffHz: Float, steepSlope: Boolean = true) {
        if (mode == FilterMode.NONE && filterMode != FilterMode.NONE) {
            pendingResetGeneration++
        }
        useSteepSlope = steepSlope
        filterMode = mode
        targetCutoffHz = cutoffHz
    }

    fun resetFilter() {
        filterMode = FilterMode.NONE
        targetAutoMixTailMix = 0f
        smoothedRms = 0.5f
        pendingResetGeneration++
    }

    private fun clearFilterHistory() {
        x1.fill(0.0)
        x2.fill(0.0)
        y1.fill(0.0)
        y2.fill(0.0)
        s2x1.fill(0.0)
        s2x2.fill(0.0)
        s2y1.fill(0.0)
        s2y2.fill(0.0)
        cachedMode = FilterMode.NONE
        cachedCutoffHz = -1f
        filterBlend = 0.0
        appliedAutoMixTailMix = 0.0
        tailWritePos = 0
        tailDampLp.fill(0.0)
        for (line in tailDelayLines) {
            line.fill(0.0)
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding == AudioProcessor.AudioFormat.NOT_SET.encoding) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        val safeRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        val channels = inputAudioFormat.channelCount.coerceIn(1, maxChannels)
        val requiredDelaySize = (safeRate * 0.24).toInt().coerceIn(2_048, 48_000)
        if (tailDelayLines.size != channels || tailDelaySize != requiredDelaySize) {
            tailDelaySize = requiredDelaySize
            tailDelayLines = Array(channels) { DoubleArray(requiredDelaySize) }
        }
        tailTap1Frames = (safeRate * 0.135).toInt().coerceIn(64, requiredDelaySize - 2)
        tailTap2Frames = (safeRate * 0.215).toInt().coerceIn(tailTap1Frames + 1, requiredDelaySize - 1)
        val dt = 1.0 / safeRate.toDouble()
        val rc = 1.0 / (2.0 * PI * 3_100.0)
        tailWarmAlpha = (dt / (rc + dt)).coerceIn(0.02, 0.90)

        clearFilterHistory()
        appliedResetGeneration = pendingResetGeneration
        return inputAudioFormat
    }

    override fun isActive(): Boolean {
        return outputAudioFormat != AudioProcessor.AudioFormat.NOT_SET
    }

    private fun updateCoefficientsIfNeeded(mode: FilterMode, cutoffHz: Float, sampleRate: Int) {
        if (mode == cachedMode && cutoffHz == cachedCutoffHz && sampleRate == cachedSampleRate) {
            return
        }
        cachedMode = mode
        cachedCutoffHz = cutoffHz
        cachedSampleRate = sampleRate

        val safeRate = sampleRate.coerceAtLeast(8000).toDouble()
        val nyquistLimit = (safeRate * 0.45).toFloat()
        val clampedCutoff = cutoffHz.coerceIn(22f, nyquistLimit).toDouble()

        val omega = 2.0 * PI * clampedCutoff / safeRate
        val sinW = sin(omega)
        val cosW = cos(omega)
        val q = 0.7071067811865476 // 1 / sqrt(2) Butterworth stage
        val alpha = sinW / (2.0 * q)
        val a0 = 1.0 + alpha

        when (mode) {
            FilterMode.LOW_PASS -> {
                val c = (1.0 - cosW) / 2.0
                b0 = c / a0
                b1 = (1.0 - cosW) / a0
                b2 = c / a0
                a1 = (-2.0 * cosW) / a0
                a2 = (1.0 - alpha) / a0
            }
            FilterMode.HIGH_PASS -> {
                val c = (1.0 + cosW) / 2.0
                b0 = c / a0
                b1 = -(1.0 + cosW) / a0
                b2 = c / a0
                a1 = (-2.0 * cosW) / a0
                a2 = (1.0 - alpha) / a0
            }
            FilterMode.NONE -> {
                b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
            }
        }
    }

    private fun processSampleBiquad(dry: Double, ch: Int, steep: Boolean): Double {
        val stage1 = b0 * dry + b1 * x1[ch] + b2 * x2[ch] - a1 * y1[ch] - a2 * y2[ch]
        x2[ch] = x1[ch]
        x1[ch] = dry
        y2[ch] = y1[ch]
        y1[ch] = stage1

        if (!steep) return stage1

        val stage2 = b0 * stage1 + b1 * s2x1[ch] + b2 * s2x2[ch] - a1 * s2y1[ch] - a2 * s2y2[ch]
        s2x2[ch] = s2x1[ch]
        s2x1[ch] = stage1
        s2y2[ch] = s2y1[ch]
        s2y1[ch] = stage2
        return stage2
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val gen = pendingResetGeneration
        if (gen != appliedResetGeneration) {
            clearFilterHistory()
            appliedResetGeneration = gen
        }

        val isFloatPcm = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val sampleBytes = if (isFloatPcm) 4 else 2
        val channels = inputAudioFormat.channelCount.coerceIn(1, maxChannels)
        val bytesPerFrame = inputAudioFormat.bytesPerFrame.coerceAtLeast(channels * sampleBytes)
        val frames = remaining / bytesPerFrame
        if (frames <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        val outBuffer = replaceOutputBuffer(frames * bytesPerFrame)
        val activeMode = filterMode
        val activeCutoff = targetCutoffHz
        val activeSteep = useSteepSlope
        val trackTelemetry = isTelemetryPrimary
        val desiredTailMix = targetAutoMixTailMix.toDouble()
        val hasTailBuffer = tailDelaySize > 0 && tailDelayLines.size >= channels
        val processSampleLoop = activeMode != FilterMode.NONE ||
            (hasTailBuffer && (desiredTailMix > 0.001 || appliedAutoMixTailMix > 0.001))

        var energySumSq = 0.0
        var bassSumSq = 0.0
        var energySamples = 0
        var localBass = bassLp

        if (!processSampleLoop) {
            val startPos = inputBuffer.position()
            var frameIdx = 0
            while (frameIdx < frames) {
                val offset = startPos + frameIdx * bytesPerFrame
                val sample = if (isFloatPcm) {
                    inputBuffer.getFloat(offset).toDouble().coerceIn(-1.0, 1.0)
                } else {
                    inputBuffer.getShort(offset).toDouble() / 32768.0
                }
                energySumSq += sample * sample
                localBass += 0.14 * (sample - localBass)
                bassSumSq += localBass * localBass
                energySamples++
                frameIdx += 8
            }
            // Limit input slice to exact integral frames before bulk transfer
            val exactEnd = startPos + frames * bytesPerFrame
            val prevLimit = inputBuffer.limit()
            inputBuffer.limit(exactEnd)
            outBuffer.put(inputBuffer)
            inputBuffer.limit(prevLimit)
            if (prevLimit > exactEnd) {
                inputBuffer.position(prevLimit)
            }
            outBuffer.flip()
        } else {
            if (activeMode != FilterMode.NONE) {
                updateCoefficientsIfNeeded(activeMode, activeCutoff, inputAudioFormat.sampleRate)
            }
            val delaySize = tailDelaySize
            val wPosInit = tailWritePos
            var localWritePos = wPosInit

            for (f in 0 until frames) {
                // Soft click-free wet engagement over ~96 frames (~2ms at 44.1/48kHz)
                if (activeMode != FilterMode.NONE && filterBlend < 1.0) {
                    filterBlend = (filterBlend + 0.011).coerceAtMost(1.0)
                }
                if (hasTailBuffer && abs(desiredTailMix - appliedAutoMixTailMix) > 1e-4) {
                    appliedAutoMixTailMix += (desiredTailMix - appliedAutoMixTailMix) * 0.012
                }
                val activeTail = appliedAutoMixTailMix
                val readPos1 = if (hasTailBuffer) (localWritePos - tailTap1Frames + delaySize) % delaySize else 0
                val readPos2 = if (hasTailBuffer) (localWritePos - tailTap2Frames + delaySize) % delaySize else 0

                for (ch in 0 until channels) {
                    val dry = if (isFloatPcm) {
                        inputBuffer.float.toDouble()
                    } else {
                        inputBuffer.short.toDouble()
                    }
                    if (ch == 0 && (f and 7) == 0) {
                        val norm = if (isFloatPcm) dry.coerceIn(-1.0, 1.0) else (dry / 32768.0)
                        energySumSq += norm * norm
                        localBass += 0.14 * (norm - localBass)
                        bassSumSq += localBass * localBass
                        energySamples++
                    }
                    val filtered = if (activeMode != FilterMode.NONE) {
                        val wet = processSampleBiquad(dry, ch, activeSteep)
                        dry + filterBlend * (wet - dry)
                    } else {
                        dry
                    }

                    val mixed = if (hasTailBuffer && activeTail > 0.0005) {
                        val chLine = tailDelayLines[ch]
                        val otherCh = if (channels >= 2) (ch xor 1).coerceAtMost(channels - 1) else ch
                        val otherLine = tailDelayLines[otherCh]
                        val tapSum = 0.58 * chLine[readPos1] + 0.42 * otherLine[readPos2]
                        val damped = tailDampLp[ch] + tailWarmAlpha * (tapSum - tailDampLp[ch])
                        tailDampLp[ch] = damped
                        chLine[localWritePos] = filtered + damped * 0.35
                        filtered * (1.0 - activeTail * 0.22) + damped * activeTail
                    } else {
                        filtered
                    }

                    if (isFloatPcm) {
                        outBuffer.putFloat(mixed.coerceIn(-1.0, 1.0).toFloat())
                    } else {
                        outBuffer.putShort(mixed.coerceIn(-32768.0, 32767.0).toInt().toShort())
                    }
                }
                if (hasTailBuffer) {
                    localWritePos = (localWritePos + 1) % delaySize
                }
            }
            if (hasTailBuffer) {
                tailWritePos = localWritePos
            }
            if (inputBuffer.hasRemaining()) {
                inputBuffer.position(inputBuffer.limit())
            }
            outBuffer.flip()
        }

        bassLp = localBass
        if (energySamples > 0) {
            val rms = sqrt(energySumSq / energySamples).toFloat().coerceIn(0f, 1f)
            val bassRms = sqrt(bassSumSq / energySamples).toFloat().coerceIn(0f, 1f)
            smoothedRms = smoothedRms * 0.85f + rms * 0.15f
            if (trackTelemetry) {
                PlaybackAudioTelemetry.pushSampleFrame(rms = rms, bassRms = bassRms)
            }
        }
    }

    override fun onFlush() {
        clearFilterHistory()
        appliedResetGeneration = pendingResetGeneration
        bassLp = 0.0
        smoothedRms = 0.5f
        if (isTelemetryPrimary) {
            PlaybackAudioTelemetry.reset()
        }
    }

    override fun onReset() {
        bassLp = 0.0
        if (isTelemetryPrimary) {
            PlaybackAudioTelemetry.reset()
        }
        clearFilterHistory()
        filterMode = FilterMode.NONE
        targetAutoMixTailMix = 0f
        cachedSampleRate = 0
        appliedResetGeneration = pendingResetGeneration
        smoothedRms = 0.5f
    }
}
