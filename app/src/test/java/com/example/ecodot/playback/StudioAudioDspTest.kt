package com.example.ecodot.playback

import androidx.media3.common.util.UnstableApi
import com.example.ecodot.data.remote.YouTubeStreamResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(UnstableApi::class)
class StudioAudioDspTest {

    private fun sineWave(freqHz: Double, amplitude: Float, sampleRate: Int, frames: Int): FloatArray {
        return FloatArray(frames) { i ->
            (amplitude * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat()
        }
    }

    private fun rms(samples: FloatArray, startIdx: Int = samples.size / 2): Double {
        var sum = 0.0
        var count = 0
        for (i in startIdx until samples.size) {
            sum += samples[i] * samples[i]
            count++
        }
        return if (count > 0) sqrt(sum / count) else 0.0
    }

    @Test
    fun bassBoost_increasesLowFrequencyEnergyWithoutClipping() {
        val sr = 48_000
        val frames = 16_000
        val flatL = sineWave(65.0, 0.2f, sr, frames)
        val flatR = flatL.copyOf()
        val boostL = flatL.copyOf()
        val boostR = flatR.copyOf()

        val dsp = StudioAudioDspProcessor()
        dsp.processStereoBlockForTest(
            boostL, boostR, sr,
            StudioDspSettings(
                eqEnabled = true,
                bandLevelsMb = listOf(800, 900, 300, 0, 0, 0, 0, 0, 0, 0),
                bassBoostStrength = 700
            )
        )

        val flatRms = rms(flatL)
        val boostRms = rms(boostL)
        assertTrue("Expected boosted low-end RMS ($boostRms) > flat RMS ($flatRms)", boostRms > flatRms * 1.15)
        assertTrue("Limiter must keep samples safe", boostL.all { abs(it) <= 0.97f && it.isFinite() })
    }

    @Test
    fun normalizeVolume_liftsQuietTrackAndTamesHotTrack() {
        val sr = 48_000
        val frames = 48_000 // 1s so AGC envelope adapts

        val quietL = sineWave(440.0, 0.04f, sr, frames) // ~ -31 dBFS RMS
        val quietR = quietL.copyOf()
        val quietOrigRms = rms(quietL)

        val hotL = sineWave(440.0, 0.92f, sr, frames) // ~ -3.7 dBFS RMS
        val hotR = hotL.copyOf()
        val hotOrigRms = rms(hotL)

        val dspQuiet = StudioAudioDspProcessor()
        dspQuiet.processStereoBlockForTest(quietL, quietR, sr, StudioDspSettings(normalizeVolume = true))
        val quietOutRms = rms(quietL, frames * 3 / 4)

        val dspHot = StudioAudioDspProcessor()
        dspHot.processStereoBlockForTest(hotL, hotR, sr, StudioDspSettings(normalizeVolume = true))
        val hotOutRms = rms(hotL, frames * 3 / 4)

        assertTrue("Quiet track should be boosted ($quietOutRms vs $quietOrigRms)", quietOutRms > quietOrigRms * 1.25)
        assertTrue("Hot track should be attenuated ($hotOutRms vs $hotOrigRms)", hotOutRms < hotOrigRms * 0.92)
    }

    @Test
    fun spatialSurround_widensStereoDifference() {
        val sr = 48_000
        val frames = 8_000
        val left = sineWave(1_000.0, 0.35f, sr, frames)
        val right = sineWave(1_000.0, 0.12f, sr, frames)
        val origSideDiff = rms(FloatArray(frames) { left[it] - right[it] })

        val dsp = StudioAudioDspProcessor()
        dsp.processStereoBlockForTest(
            left, right, sr,
            StudioDspSettings(eqEnabled = true, virtualizerStrength = 900)
        )
        val wideSideDiff = rms(FloatArray(frames) { left[it] - right[it] })
        assertTrue("Spatial surround should widen L-R side ($wideSideDiff vs $origSideDiff)", wideSideDiff > origSideDiff * 1.3)
    }

    @Test
    fun softLimiter_guaranteesBoundedCeiling() {
        assertEquals(0.4, StudioAudioDspProcessor.softLimit(0.4), 1e-6)
        assertTrue(StudioAudioDspProcessor.softLimit(5.0) < 0.97)
        assertTrue(StudioAudioDspProcessor.softLimit(-5.0) > -0.97)
    }

    @Test
    fun highFidelityScoring_prefers256kMastersAndOpus251OverLowBitrate() {
        val opus256 = YouTubeStreamResolver.scoreHighFidelityAudioStream(256_000, isOpus = true, itag = 774)
        val aac256 = YouTubeStreamResolver.scoreHighFidelityAudioStream(256_000, isOpus = false, itag = 141)
        val opus160 = YouTubeStreamResolver.scoreHighFidelityAudioStream(155_000, isOpus = true, itag = 251)
        val aac128 = YouTubeStreamResolver.scoreHighFidelityAudioStream(128_000, isOpus = false, itag = 140)
        val opus48 = YouTubeStreamResolver.scoreHighFidelityAudioStream(48_000, isOpus = true, itag = 249)

        assertTrue(opus256 > aac256)
        assertTrue(aac256 > opus160)
        assertTrue(opus160 > aac128)
        assertTrue(aac128 > opus48)
    }
}
