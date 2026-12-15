package com.example.ecodot.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AppleAutoMixEngineTest {

    @Test
    fun estimateBpmFromOnsets_recoversTempoAndFoldsHalfTime() {
        // Steady 120 BPM = 500 ms beat spacing
        val onsets120 = (0 until 12).map { 1_000L + it * 500L }
        val (bpm120, conf120) = AppleAutoMixEngine.estimateBpmFromOnsets(onsets120)
        assertEquals(120f, bpm120, 1.5f)
        assertTrue("Expected solid beat confidence at 120 BPM", conf120 >= 0.7f)

        // Half-time kicks spaced 967 ms (~62 BPM) should fold into 124 BPM
        val onsetsHalfTime = (0 until 10).map { 500L + it * 968L }
        val (bpmFolded, confFolded) = AppleAutoMixEngine.estimateBpmFromOnsets(onsetsHalfTime)
        assertEquals(124f, bpmFolded, 2.5f)
        assertTrue(confFolded >= 0.6f)
    }

    @Test
    fun outgoingBeatTracker_predictsNextBeatGridWithinBounds() {
        val tracker = OutgoingBeatTracker()
        // 100 BPM = 600 ms interval
        for (i in 0 until 8) {
            tracker.recordOnset(1_000L + i * 600L, strength = 0.72f)
        }
        val (bpm, conf) = tracker.estimateCurrentBpm()
        assertEquals(100f, bpm, 1.5f)
        assertTrue("Expected beat tracker confidence >= 0.6, got $conf (bpm=$bpm)", conf >= 0.6f)

        // Last beat recorded at 5_200 ms -> next beat grid points are 5_800 ms, 6_400 ms...
        val delayMs = tracker.predictNextBeatDelayMs(nowMs = 5_550L, minDelayMs = 20L, maxDelayMs = 1_200L)
        assertTrue("Predicted delay $delayMs should land near 250ms", delayMs in 220L..280L)
    }

    @Test
    fun analyzeEnvelopeFrames_trimsDeadIntroSilenceAndProtectsColdVocals() {
        // Track A: 2.0 seconds of silent/ambient intro followed by punchy 120 BPM beats
        val silentIntroFrames = (0 until 240).map { idx ->
            val timeMs = idx * 50L
            val isKick = timeMs >= 2_000L && ((timeMs - 2_000L) % 500L == 0L)
            val isPostKick = timeMs >= 2_000L && ((timeMs - 2_000L) % 500L == 50L)
            when {
                timeMs < 1_950L -> AutoMixEnvelopeFrame(timeMs, rms = 0.008f, bassEnergy = 0.004f)
                isKick -> AutoMixEnvelopeFrame(timeMs, rms = 0.34f, bassEnergy = 0.42f)
                isPostKick -> AutoMixEnvelopeFrame(timeMs, rms = 0.16f, bassEnergy = 0.14f)
                else -> AutoMixEnvelopeFrame(timeMs, rms = 0.08f, bassEnergy = 0.06f)
            }
        }
        val silentAnalysis = AppleAutoMixEngine.analyzeEnvelopeFrames(silentIntroFrames, totalDurationMs = 180_000L)
        assertTrue("Expected dead intro trim > 1500ms, got ${silentAnalysis.cueEntryMs}", silentAnalysis.cueEntryMs >= 1_500L)
        assertEquals(120f, silentAnalysis.bpm, 2.0f)

        // Track B: opens immediately at t=0 with full vocals / energy
        val coldStartFrames = (0 until 120).map { idx ->
            val timeMs = idx * 50L
            AutoMixEnvelopeFrame(
                timeMs = timeMs,
                rms = if (timeMs < 300L) 0.22f else 0.14f,
                bassEnergy = 0.12f
            )
        }
        val coldAnalysis = AppleAutoMixEngine.analyzeEnvelopeFrames(coldStartFrames, totalDurationMs = 180_000L)
        assertEquals(0L, coldAnalysis.cueEntryMs)
    }

    @Test
    fun computeAutoMixPlan_matchesWithinSafeBoundsAndRejectsExtremeTempos() {
        val nearAnalysis = AutoMixAudioAnalysis(
            bpm = 124f,
            confidence = 0.85f,
            firstAudibleMs = 0L,
            firstBeatMs = 0L,
            cueEntryMs = 0L
        )
        val matchedPlan = AppleAutoMixEngine.computeAutoMixPlan(
            outgoingBpm = 120f,
            outgoingConfidence = 0.82f,
            incomingAnalysis = nearAnalysis,
            userDurationSec = 0,
            nextBeatDelayMs = 180L,
            baseCrossfadeDurationMs = 6_500L
        )
        assertTrue(matchedPlan.shouldTempoMatch)
        assertTrue("Tempo ratio ${matchedPlan.tempoRatio} must stay within 0.92..1.08", matchedPlan.tempoRatio in 0.92f..1.08f)
        assertEquals(120f / 124f, matchedPlan.tempoRatio, 0.01f)
        assertTrue(matchedPlan.fadeDurationMs in 5_200L..9_600L)

        // Too far apart (90 BPM vs 128 BPM) -> never force unnatural chipmunk speed shift
        val farAnalysis = nearAnalysis.copy(bpm = 90f)
        val unmatchedPlan = AppleAutoMixEngine.computeAutoMixPlan(
            outgoingBpm = 128f,
            outgoingConfidence = 0.85f,
            incomingAnalysis = farAnalysis,
            userDurationSec = 0,
            nextBeatDelayMs = 0L,
            baseCrossfadeDurationMs = 6_500L
        )
        assertFalse(unmatchedPlan.shouldTempoMatch)
        assertEquals(1.0f, unmatchedPlan.tempoRatio, 0.001f)
    }

    @Test
    fun tempoGlideAndOutroReverb_followSmoothContinuousCurves() {
        // Tempo glide holds startSpeed for first 55%, then settles smoothly to targetSpeed
        assertEquals(0.95f, AppleAutoMixEngine.computeTempoGlideSpeed(0.25f, 0.95f, 1.0f), 0.001f)
        assertEquals(0.95f, AppleAutoMixEngine.computeTempoGlideSpeed(0.55f, 0.95f, 1.0f), 0.001f)
        val midGlide = AppleAutoMixEngine.computeTempoGlideSpeed(0.775f, 0.95f, 1.0f)
        assertTrue("Expected smooth intermediate speed, got $midGlide", midGlide in 0.96f..0.99f)
        assertEquals(1.0f, AppleAutoMixEngine.computeTempoGlideSpeed(1.0f, 0.95f, 1.0f), 0.001f)

        // Outro reverb starts at 0, peaks mid-transition, and tapers to 0 by end
        assertEquals(0f, AppleAutoMixEngine.computeOutroReverbMix(0f, 0.36f), 0.001f)
        assertTrue(AppleAutoMixEngine.computeOutroReverbMix(0.65f, 0.36f) > 0.34f)
        assertTrue(abs(AppleAutoMixEngine.computeOutroReverbMix(1.0f, 0.36f)) < 0.001f)
    }

    @Test
    fun selectBestTuneMatchCandidate_prefersMatchingBpmAndSonicEnergyOverIndexOrder() {
        val mismatchedEarly = AutoMixCandidateInput(
            id = "cand_mismatch",
            title = "Official Music Video Live",
            artist = "Other Artist",
            durationMs = 200_000L,
            analysis = AutoMixAudioAnalysis(
                bpm = 85f,
                confidence = 0.85f,
                firstAudibleMs = 0L,
                firstBeatMs = 0L,
                cueEntryMs = 0L,
                cueRms = 0.05f
            ),
            initialOrderIndex = 0
        )
        val tuneMatched = AutoMixCandidateInput(
            id = "cand_matched",
            title = "Midnight Groove",
            artist = "The Weeknd",
            durationMs = 210_000L,
            analysis = AutoMixAudioAnalysis(
                bpm = 122f,
                confidence = 0.90f,
                firstAudibleMs = 0L,
                firstBeatMs = 500L,
                cueEntryMs = 400L,
                cueRms = 0.24f
            ),
            initialOrderIndex = 2
        )
        val picked = AppleAutoMixEngine.selectBestTuneMatchCandidate(
            seedArtist = "The Weeknd",
            outgoingBpm = 120f,
            outgoingConfidence = 0.85f,
            outgoingRms = 0.25f,
            candidates = listOf(mismatchedEarly, tuneMatched)
        )
        assertEquals("cand_matched", picked?.id)
        assertTrue(AppleAutoMixEngine.isLikelyMusicAudioTrack("Midnight Groove", "The Weeknd", 210_000L))
        assertFalse(AppleAutoMixEngine.isLikelyMusicAudioTrack("Artist Full Album (1 Hour)", "Various", 3_600_000L))
    }
}
