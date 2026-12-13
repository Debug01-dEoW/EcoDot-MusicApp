package com.example.ecodot.ui.components.player

import com.example.ecodot.util.AppLogEntry
import com.example.ecodot.util.LogCategory
import com.example.ecodot.util.LogSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTimingAndLoggerTest {

    @Test
    fun lyricsTimingMath_positiveOffsetDelaysLyricsAndRoundTripsSeek() {
        // +500ms delays lyrics relative to audio: at audio 2500ms, lyric clock is 2000ms
        assertEquals(2000L, LyricsTimingMath.effectiveLyricsPositionMs(2500L, 500))
        // Negative offset advances lyrics: at audio 2500ms, lyric clock is 3000ms
        assertEquals(3000L, LyricsTimingMath.effectiveLyricsPositionMs(2500L, -500))
        // Clamps at zero rather than returning negative timestamps
        assertEquals(0L, LyricsTimingMath.effectiveLyricsPositionMs(200L, 500))

        val seekMs = LyricsTimingMath.seekPositionForLyricLineMs(lineTimeMs = 15_000L, offsetMs = 400)
        assertEquals(15_400L, seekMs)
        assertEquals(15_000L, LyricsTimingMath.effectiveLyricsPositionMs(seekMs, 400))
    }

    @Test
    fun lyricsTimingMath_clampsAndFormatsValuesPredictably() {
        assertEquals("+200 ms", LyricsTimingMath.formatSignedOffsetMs(200))
        assertEquals("0 ms", LyricsTimingMath.formatSignedOffsetMs(0))
        assertEquals("-300 ms", LyricsTimingMath.formatSignedOffsetMs(-300))

        assertEquals(LyricsTimingMath.MAX_OFFSET_MS, LyricsTimingMath.clampOffsetMs(25_000))
        assertEquals(LyricsTimingMath.MIN_OFFSET_MS, LyricsTimingMath.clampOffsetMs(-25_000))
        assertEquals(0.5f, LyricsTimingMath.clampPlaybackSpeed(0.1f), 0.001f)
        assertEquals(2.0f, LyricsTimingMath.clampPlaybackPitch(3.0f), 0.001f)
        assertEquals(1.25f, LyricsTimingMath.snapToHundredth(1.24f), 0.001f)
    }

    @Test
    fun logSanitizer_redactsSensitiveQueryParamsWhileKeepingDiagnosticsReadable() {
        val rawUrl = "https://example.googlevideo.com/videoplayback?itag=251&sig=SECRET_SIG_123&token=TOK99&ip=203.0.113.10&mime=audio/webm"
        val clean = LogSanitizer.sanitize(rawUrl)

        assertTrue(clean.contains("itag=251"))
        assertTrue(clean.contains("mime=audio/webm"))
        assertFalse(clean.contains("SECRET_SIG_123"))
        assertFalse(clean.contains("TOK99"))
        assertFalse(clean.contains("203.0.113.10"))
        assertTrue(clean.contains("sig=[REDACTED]"))
        assertTrue(clean.contains("token=[REDACTED]"))

        val formatted = LogSanitizer.formatLine(
            AppLogEntry(
                timestampMs = 1_700_000_000_000L,
                level = "E",
                category = LogCategory.STREAM,
                tag = "StreamResolver",
                message = rawUrl
            )
        )
        assertTrue(formatted.contains("[E/STREAM] StreamResolver:"))
        assertFalse(formatted.contains("SECRET_SIG_123"))
    }
}
