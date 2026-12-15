package com.example.ecodot.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class CrossfadeFilterAudioProcessorTest {

    private fun generateSinePcm16Stereo(freqHz: Double, sampleRate: Int, frames: Int, amplitude: Double = 16000.0): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val sample = (sin(2.0 * PI * freqHz * i / sampleRate) * amplitude).toInt().coerceIn(-32768, 32767).toShort()
            buf.putShort(sample)
            buf.putShort(sample)
        }
        buf.flip()
        return buf
    }

    private fun measureRmsTail(buffer: ByteBuffer, skipInitialFrames: Int = 200): Double {
        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val totalFrames = dup.remaining() / 4
        var sumSq = 0.0
        var count = 0
        for (f in 0 until totalFrames) {
            val left = dup.short.toDouble()
            dup.short // right
            if (f >= skipInitialFrames) {
                sumSq += left * left
                count++
            }
        }
        return if (count > 0) sqrt(sumSq / count) else 0.0
    }

    @Test
    fun passthroughPreservesSignalAndTracksRms() {
        val processor = CrossfadeFilterAudioProcessor()
        val format = AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.flush()

        assertTrue(processor.isActive())

        val input = generateSinePcm16Stereo(freqHz = 440.0, sampleRate = 44100, frames = 2048, amplitude = 12000.0)
        val original = input.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        processor.queueInput(input)
        val output = processor.getOutput().order(ByteOrder.LITTLE_ENDIAN)

        assertEquals(original.remaining(), output.remaining())
        assertEquals(measureRmsTail(original, 0), measureRmsTail(output, 0), 1e-3)
        assertTrue("Expected smoothedRms to rise on signal", processor.smoothedRms > 0.05f)
    }

    @Test
    fun lowPassFilterAttenuatesHighFrequenciesWhileKeepingBass() {
        val processor = CrossfadeFilterAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.setFilter(CrossfadeFilterAudioProcessor.FilterMode.LOW_PASS, 400f)

        val bassIn = generateSinePcm16Stereo(freqHz = 100.0, sampleRate = 44100, frames = 2048)
        val bassInRms = measureRmsTail(bassIn)
        processor.queueInput(bassIn)
        val bassOutRms = measureRmsTail(processor.getOutput())

        processor.flush()
        processor.setFilter(CrossfadeFilterAudioProcessor.FilterMode.LOW_PASS, 400f)
        val trebleIn = generateSinePcm16Stereo(freqHz = 6000.0, sampleRate = 44100, frames = 2048)
        val trebleInRms = measureRmsTail(trebleIn)
        processor.queueInput(trebleIn)
        val trebleOutRms = measureRmsTail(processor.getOutput())

        assertTrue("Low-pass should preserve >80% of 100Hz bass", bassOutRms > bassInRms * 0.80)
        assertTrue("Low-pass at 400Hz should attenuate 6kHz below 5%", trebleOutRms < trebleInRms * 0.05)
    }

    @Test
    fun highPassFilterAttenuatesBassWhileKeepingTreble() {
        val processor = CrossfadeFilterAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.setFilter(CrossfadeFilterAudioProcessor.FilterMode.HIGH_PASS, 900f)

        val bassIn = generateSinePcm16Stereo(freqHz = 90.0, sampleRate = 44100, frames = 2048)
        val bassInRms = measureRmsTail(bassIn)
        processor.queueInput(bassIn)
        val bassOutRms = measureRmsTail(processor.getOutput())

        processor.flush()
        processor.setFilter(CrossfadeFilterAudioProcessor.FilterMode.HIGH_PASS, 900f)
        val trebleIn = generateSinePcm16Stereo(freqHz = 6000.0, sampleRate = 44100, frames = 2048)
        val trebleInRms = measureRmsTail(trebleIn)
        processor.queueInput(trebleIn)
        val trebleOutRms = measureRmsTail(processor.getOutput())

        assertTrue("High-pass at 900Hz should attenuate 90Hz bass below 5%", bassOutRms < bassInRms * 0.05)
        assertTrue("High-pass should preserve >85% of 6kHz treble", trebleOutRms > trebleInRms * 0.85)
    }

    @Test
    fun floatPcmEncodingSupportedAndNonPrimaryFlushDoesNotResetTelemetry() {
        PlaybackAudioTelemetry.reset()

        val primary = CrossfadeFilterAudioProcessor().apply { setTelemetryPrimary(true) }
        primary.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        primary.flush()
        primary.queueInput(generateSinePcm16Stereo(freqHz = 220.0, sampleRate = 48000, frames = 1024))
        assertTrue("Primary deck should update PlaybackAudioTelemetry", PlaybackAudioTelemetry.rmsLevel > 0.05f)

        val standby = CrossfadeFilterAudioProcessor().apply { setTelemetryPrimary(false) }
        standby.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT))
        standby.flush()
        assertTrue("Standby deck flush must not reset primary telemetry", PlaybackAudioTelemetry.rmsLevel > 0.05f)

        // Verify float PCM high-pass filters low bass cleanly
        standby.setFilter(CrossfadeFilterAudioProcessor.FilterMode.HIGH_PASS, 900f)
        val frames = 2048
        val floatIn = ByteBuffer.allocateDirect(frames * 8).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 90.0 * i / 48000.0) * 0.5).toFloat()
            floatIn.putFloat(s)
            floatIn.putFloat(s)
        }
        floatIn.flip()
        standby.queueInput(floatIn)
        val floatOut = standby.getOutput().order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(frames * 8, floatOut.remaining())
        var sumSq = 0.0
        var count = 0
        for (f in 0 until frames) {
            val l = floatOut.float.toDouble()
            floatOut.float
            if (f >= 300) {
                sumSq += l * l
                count++
            }
        }
        val outRms = sqrt(sumSq / count)
        assertTrue("Float HP at 900Hz should strongly attenuate 90Hz sine (rms=$outRms)", outRms < 0.025)
    }

    @Test
    fun autoMixTailProducesAudibleSustainEchoAfterImpulseAndClearsOnReset() {
        val processor = CrossfadeFilterAudioProcessor()
        val format = AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.flush()
        processor.setAutoMixTail(0.40f)

        // Feed initial burst (2048 frames) followed by 10,240 frames (~232ms) of silence so tap1 (135ms) & tap2 (215ms) ring out
        processor.queueInput(generateSinePcm16Stereo(freqHz = 880.0, sampleRate = 44100, frames = 2048, amplitude = 20000.0))
        processor.getOutput()

        val silentFrames = 10240
        val silentIn = ByteBuffer.allocateDirect(silentFrames * 4).order(ByteOrder.LITTLE_ENDIAN)
        silentIn.position(silentFrames * 4)
        silentIn.flip()
        processor.queueInput(silentIn)
        val tailOut = processor.getOutput().order(ByteOrder.LITTLE_ENDIAN)

        // Verify delayed energy appears past 135ms (~5953 frames)
        val tailRms = measureRmsTail(tailOut, skipInitialFrames = 5_500)
        assertTrue("Expected audible AutoMix outro echo tail in delay window, got rms=$tailRms", tailRms > 120.0)

        // Verify resetFilter() clears tail mix & delay line history cleanly
        processor.resetFilter()
        processor.flush()
        val silentInAfter = ByteBuffer.allocateDirect(4096 * 4).order(ByteOrder.LITTLE_ENDIAN)
        silentInAfter.position(4096 * 4)
        silentInAfter.flip()
        processor.queueInput(silentInAfter)
        val cleanOut = processor.getOutput().order(ByteOrder.LITTLE_ENDIAN)
        val cleanRms = measureRmsTail(cleanOut, skipInitialFrames = 0)
        assertEquals(0.0, cleanRms, 1e-3)
    }
}
