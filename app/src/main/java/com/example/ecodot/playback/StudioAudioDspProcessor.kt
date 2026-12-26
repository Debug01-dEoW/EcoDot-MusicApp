package com.example.ecodot.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Pure, unit-testable snapshot of the in-app DSP settings.
 */
data class StudioDspSettings(
    val eqEnabled: Boolean = false,
    val centerFreqsHz: List<Int> = listOf(60, 230, 910, 3600, 14000),
    val bandLevelsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val bassBoostStrength: Int = 0, // 0..1000
    val virtualizerStrength: Int = 0, // 0..1000
    val normalizeVolume: Boolean = false
)

/**
 * Studio-grade 64-bit internal PCM AudioProcessor running directly inside ExoPlayer's
 * DefaultAudioSink — guarantees Equalizer, Bass Boost, Spatial Surround, and Dynamic
 * Volume Normalization work 100% identically across phone speakers, wired headphones,
 * USB-C DACs, and Bluetooth earphones on every Android ROM without OEM DSP hijack.
 */
@UnstableApi
class StudioAudioDspProcessor : BaseAudioProcessor() {

    private class BiquadState {
        var b0 = 1.0
        var b1 = 0.0
        var b2 = 0.0
        var a1 = 0.0
        var a2 = 0.0
        val x1 = DoubleArray(MAX_CHANNELS)
        val x2 = DoubleArray(MAX_CHANNELS)
        val y1 = DoubleArray(MAX_CHANNELS)
        val y2 = DoubleArray(MAX_CHANNELS)

        fun clearHistory() {
            x1.fill(0.0)
            x2.fill(0.0)
            y1.fill(0.0)
            y2.fill(0.0)
        }

        fun process(input: Double, ch: Int): Double {
            val out = b0 * input + b1 * x1[ch] + b2 * x2[ch] - a1 * y1[ch] - a2 * y2[ch]
            x2[ch] = x1[ch]
            x1[ch] = input
            y2[ch] = y1[ch]
            y1[ch] = out
            return out
        }
    }

    @Volatile
    private var desiredSettings: StudioDspSettings = StudioDspSettings()

    @Volatile
    private var settingsRevision: Int = 0
    private var appliedRevision: Int = -1
    private var configuredSampleRate: Int = 0

    // Pre-allocated filter banks (up to 12 EQ bands + 1 dedicated sub-bass shelf + 1 spatial air shelf)
    private val eqFilters = Array(MAX_EQ_BANDS) { BiquadState() }
    private var activeEqBandCount = 0
    private val bassShelfFilter = BiquadState()
    private var bassShelfActive = false
    private val spatialAirFilter = BiquadState()
    private var spatialAirActive = false
    private var stereoWidth = 1.0
    private var preampLinear = 1.0

    // Dynamic ReplayGain-style RMS AGC state (target -14 dBFS)
    private var rmsEnvelope = TARGET_RMS
    private var currentNormGain = 1.0
    private var targetNormGain = 1.0

    fun updateSettings(settings: StudioDspSettings) {
        desiredSettings = settings
        settingsRevision++
    }

    /**
     * Pure helper for offline/unit testing of a single stereo sample block.
     */
    internal fun processStereoBlockForTest(
        left: FloatArray,
        right: FloatArray,
        sampleRate: Int,
        settings: StudioDspSettings
    ) {
        configuredSampleRate = sampleRate
        applySettingsNow(settings, sampleRate)
        val count = minOf(left.size, right.size)
        for (i in 0 until count) {
            val pair = processStereoFrame(left[i].toDouble(), right[i].toDouble(), settings)
            left[i] = pair.first.toFloat()
            right[i] = pair.second.toFloat()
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
        configuredSampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        clearAllHistories()
        appliedRevision = -1
        return inputAudioFormat
    }

    override fun isActive(): Boolean = outputAudioFormat != AudioProcessor.AudioFormat.NOT_SET

    private fun clearAllHistories() {
        for (f in eqFilters) f.clearHistory()
        bassShelfFilter.clearHistory()
        spatialAirFilter.clearHistory()
        rmsEnvelope = TARGET_RMS
        currentNormGain = 1.0
        targetNormGain = 1.0
    }

    private fun applySettingsNow(settings: StudioDspSettings, sampleRate: Int) {
        val sr = sampleRate.coerceAtLeast(8_000).toDouble()
        val nyquist = sr * 0.45

        if (!settings.eqEnabled) {
            activeEqBandCount = 0
            bassShelfActive = false
            spatialAirActive = false
            stereoWidth = 1.0
            preampLinear = 1.0
            return
        }

        val bandCount = minOf(settings.centerFreqsHz.size, settings.bandLevelsMb.size, MAX_EQ_BANDS)
        activeEqBandCount = bandCount
        var maxPositiveBoostDb = 0.0

        for (i in 0 until bandCount) {
            val freqHz = settings.centerFreqsHz[i].toDouble().coerceIn(25.0, nyquist)
            val gainDb = (settings.bandLevelsMb[i] / 100.0).coerceIn(-15.0, 15.0)
            if (gainDb > maxPositiveBoostDb) maxPositiveBoostDb = gainDb

            val filter = eqFilters[i]
            when {
                bandCount >= 2 && i == 0 -> configureLowShelf(filter, freqHz, gainDb, 0.7071, sr)
                bandCount >= 2 && i == bandCount - 1 -> configureHighShelf(filter, freqHz, gainDb, 0.7071, sr)
                else -> configurePeakingEq(filter, freqHz, gainDb, 1.15, sr)
            }
        }

        val bassDb = (settings.bassBoostStrength.coerceIn(0, 1000) / 1000.0) * MAX_BASS_BOOST_DB
        bassShelfActive = bassDb > 0.05
        if (bassShelfActive) {
            configureLowShelf(bassShelfFilter, 82.0, bassDb, 0.75, sr)
        }

        val spatialNorm = settings.virtualizerStrength.coerceIn(0, 1000) / 1000.0
        stereoWidth = 1.0 + spatialNorm * 0.78
        spatialAirActive = spatialNorm > 0.02
        if (spatialAirActive) {
            configureHighShelf(spatialAirFilter, 6_500.0, spatialNorm * 2.2, 0.7071, sr)
        }

        // Automatic headroom attenuation prevents ugly digital clipping when boosting EQ/bass
        val effectivePeakBoostDb = maxPositiveBoostDb + bassDb * 0.52 + spatialNorm * 1.1
        val attenuationDb = (effectivePeakBoostDb * 0.58).coerceIn(0.0, 9.5)
        preampLinear = 10.0.pow(-attenuationDb / 20.0)
    }

    private fun processSampleWithEqAndBass(sample: Double, ch: Int, settings: StudioDspSettings): Double {
        var s = sample * preampLinear
        if (settings.eqEnabled) {
            for (i in 0 until activeEqBandCount) {
                if (abs(settings.bandLevelsMb[i]) >= 10) {
                    s = eqFilters[i].process(s, ch)
                }
            }
            if (bassShelfActive) {
                s = bassShelfFilter.process(s, ch)
            }
            if (spatialAirActive) {
                s = spatialAirFilter.process(s, ch)
            }
        }
        return s
    }

    private fun processStereoFrame(
        inL: Double,
        inR: Double,
        settings: StudioDspSettings
    ): Pair<Double, Double> {
        var l = processSampleWithEqAndBass(inL, 0, settings)
        var r = processSampleWithEqAndBass(inR, 1, settings)

        if (settings.eqEnabled && stereoWidth > 1.001) {
            val mid = 0.5 * (l + r)
            val side = 0.5 * (l - r) * stereoWidth
            l = mid + side
            r = mid - side
        }

        if (settings.normalizeVolume) {
            val framePeakEnergy = 0.5 * (l * l + r * r)
            val frameRms = sqrt(framePeakEnergy)
            if (frameRms > SILENCE_GATE_RMS) {
                val coeff = if (frameRms > rmsEnvelope) ATTACK_COEFF else RELEASE_COEFF
                rmsEnvelope = rmsEnvelope * (1.0 - coeff) + frameRms * coeff
                targetNormGain = (TARGET_RMS / max(rmsEnvelope, SILENCE_GATE_RMS))
                    .coerceIn(NORM_MIN_GAIN, NORM_MAX_GAIN)
            }
            currentNormGain += (targetNormGain - currentNormGain) * GAIN_SMOOTH_COEFF
            l *= currentNormGain
            r *= currentNormGain
        } else {
            currentNormGain += (1.0 - currentNormGain) * 0.01
            l *= currentNormGain
            r *= currentNormGain
        }

        return softLimit(l) to softLimit(r)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val rev = settingsRevision
        val settings = desiredSettings
        if (rev != appliedRevision) {
            applySettingsNow(settings, configuredSampleRate)
            appliedRevision = rev
        }

        val isFloatPcm = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val sampleBytes = if (isFloatPcm) 4 else 2
        val channels = inputAudioFormat.channelCount.coerceIn(1, MAX_CHANNELS)
        val bytesPerFrame = inputAudioFormat.bytesPerFrame.coerceAtLeast(channels * sampleBytes)
        val frames = remaining / bytesPerFrame
        if (frames <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        val outBuffer = replaceOutputBuffer(frames * bytesPerFrame)
        val hasAnyActiveProcessing = settings.eqEnabled ||
            settings.normalizeVolume ||
            abs(currentNormGain - 1.0) > 0.002

        if (!hasAnyActiveProcessing) {
            val startPos = inputBuffer.position()
            val exactEnd = startPos + frames * bytesPerFrame
            val prevLimit = inputBuffer.limit()
            inputBuffer.limit(exactEnd)
            outBuffer.put(inputBuffer)
            inputBuffer.limit(prevLimit)
            if (prevLimit > exactEnd) {
                inputBuffer.position(prevLimit)
            }
            outBuffer.flip()
            return
        }

        if (channels == 2) {
            for (f in 0 until frames) {
                val rawL = if (isFloatPcm) inputBuffer.float.toDouble() else inputBuffer.short.toDouble() / 32768.0
                val rawR = if (isFloatPcm) inputBuffer.float.toDouble() else inputBuffer.short.toDouble() / 32768.0
                val (outL, outR) = processStereoFrame(rawL, rawR, settings)
                if (isFloatPcm) {
                    outBuffer.putFloat(outL.toFloat())
                    outBuffer.putFloat(outR.toFloat())
                } else {
                    outBuffer.putShort((outL * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
                    outBuffer.putShort((outR * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
        } else {
            for (f in 0 until frames) {
                var energySq = 0.0
                val startFrameOutPos = outBuffer.position()
                for (ch in 0 until channels) {
                    val raw = if (isFloatPcm) inputBuffer.float.toDouble() else inputBuffer.short.toDouble() / 32768.0
                    val shaped = processSampleWithEqAndBass(raw, ch, settings)
                    energySq += shaped * shaped
                    tempChannelSamples[ch] = shaped
                }
                if (settings.normalizeVolume) {
                    val frameRms = sqrt(energySq / channels)
                    if (frameRms > SILENCE_GATE_RMS) {
                        val coeff = if (frameRms > rmsEnvelope) ATTACK_COEFF else RELEASE_COEFF
                        rmsEnvelope = rmsEnvelope * (1.0 - coeff) + frameRms * coeff
                        targetNormGain = (TARGET_RMS / max(rmsEnvelope, SILENCE_GATE_RMS))
                            .coerceIn(NORM_MIN_GAIN, NORM_MAX_GAIN)
                    }
                    currentNormGain += (targetNormGain - currentNormGain) * GAIN_SMOOTH_COEFF
                } else {
                    currentNormGain += (1.0 - currentNormGain) * 0.01
                }
                for (ch in 0 until channels) {
                    val limited = softLimit(tempChannelSamples[ch] * currentNormGain)
                    if (isFloatPcm) {
                        outBuffer.putFloat(limited.toFloat())
                    } else {
                        outBuffer.putShort((limited * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
                    }
                }
                // Guard against unused var optimization warnings
                if (startFrameOutPos < 0) break
            }
        }

        if (inputBuffer.hasRemaining()) {
            inputBuffer.position(inputBuffer.limit())
        }
        outBuffer.flip()
    }

    private val tempChannelSamples = DoubleArray(MAX_CHANNELS)

    override fun onFlush() {
        clearAllHistories()
        appliedRevision = -1
    }

    override fun onReset() {
        clearAllHistories()
        appliedRevision = -1
        configuredSampleRate = 0
    }

    companion object {
        private const val MAX_CHANNELS = 8
        private const val MAX_EQ_BANDS = 12
        private const val MAX_BASS_BOOST_DB = 9.0

        // ReplayGain / Spotify-grade -14 dBFS RMS target with safe dynamic range
        private const val TARGET_RMS = 0.19952623149688797 // 10^(-14/20)
        private const val SILENCE_GATE_RMS = 0.0039810717 // -48 dBFS
        private const val NORM_MIN_GAIN = 0.5011872336 // -6 dB
        private const val NORM_MAX_GAIN = 2.5118864315 // +8 dB
        private const val ATTACK_COEFF = 0.00018 // ~120ms @ 48kHz
        private const val RELEASE_COEFF = 0.000018 // ~1.2s @ 48kHz
        private const val GAIN_SMOOTH_COEFF = 0.0005

        // Soft-knee transparent limiter (-0.3 dBFS hard ceiling)
        private const val KNEE_THRESHOLD = 0.85
        private const val LIMITER_HEADROOM = 0.116 // 0.85 + 0.116 = 0.966 (-0.3 dBFS)

        fun softLimit(sample: Double): Double {
            val absSample = abs(sample)
            if (absSample <= KNEE_THRESHOLD) return sample
            val sign = if (sample >= 0.0) 1.0 else -1.0
            return sign * (KNEE_THRESHOLD + LIMITER_HEADROOM * tanh((absSample - KNEE_THRESHOLD) / LIMITER_HEADROOM))
        }

        private fun configurePeakingEq(f: BiquadState, freqHz: Double, gainDb: Double, q: Double, sr: Double) {
            if (abs(gainDb) < 0.05) {
                f.b0 = 1.0; f.b1 = 0.0; f.b2 = 0.0; f.a1 = 0.0; f.a2 = 0.0; return
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz / sr
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha / a
            f.b0 = (1.0 + alpha * a) / a0
            f.b1 = (-2.0 * cosW) / a0
            f.b2 = (1.0 - alpha * a) / a0
            f.a1 = (-2.0 * cosW) / a0
            f.a2 = (1.0 - alpha / a) / a0
        }

        private fun configureLowShelf(f: BiquadState, freqHz: Double, gainDb: Double, q: Double, sr: Double) {
            if (abs(gainDb) < 0.05) {
                f.b0 = 1.0; f.b1 = 0.0; f.b2 = 0.0; f.a1 = 0.0; f.a2 = 0.0; return
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz / sr
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
            f.b0 = (a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)) / a0
            f.b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)) / a0
            f.b2 = (a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)) / a0
            f.a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW)) / a0
            f.a2 = ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha) / a0
        }

        private fun configureHighShelf(f: BiquadState, freqHz: Double, gainDb: Double, q: Double, sr: Double) {
            if (abs(gainDb) < 0.05) {
                f.b0 = 1.0; f.b1 = 0.0; f.b2 = 0.0; f.a1 = 0.0; f.a2 = 0.0; return
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz / sr
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
            f.b0 = (a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)) / a0
            f.b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)) / a0
            f.b2 = (a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)) / a0
            f.a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW)) / a0
            f.a2 = ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha) / a0
        }
    }
}
