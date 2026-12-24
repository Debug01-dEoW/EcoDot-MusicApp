package com.example.ecodot.data.remote

import com.example.ecodot.ui.components.player.PlayerStyleMath
import com.example.ecodot.ui.viewmodel.LyricLine
import com.example.ecodot.ui.viewmodel.LyricWord
import com.example.ecodot.util.CustomCover
import com.example.ecodot.util.LyricSeekFormatter
import com.example.ecodot.util.LyricsTransliterator
import com.example.ecodot.util.PlaylistCustomizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsAndTelemetryTest {

    @Test
    fun `normalizeBitrateBps converts NewPipe kbps to bps while preserving bps`() {
        assertEquals(0, PlayerStyleMath.normalizeBitrateBps(0))
        assertEquals(0, PlayerStyleMath.normalizeBitrateBps(-120))
        assertEquals(132_000, PlayerStyleMath.normalizeBitrateBps(132))
        assertEquals(256_000, PlayerStyleMath.normalizeBitrateBps(256))
        assertEquals(134_215, PlayerStyleMath.normalizeBitrateBps(134_215))
    }

    @Test
    fun `formatBitrateKbpsLabel formats both kbps and bps cleanly`() {
        assertNull(PlayerStyleMath.formatBitrateKbpsLabel(0))
        assertEquals("132 kbps", PlayerStyleMath.formatBitrateKbpsLabel(132))
        assertEquals("256 kbps", PlayerStyleMath.formatBitrateKbpsLabel(256_000))
    }

    @Test
    fun `formatRealTimeAudioDetail never emits 1 kbps for NewPipe kbps values`() {
        assertEquals(
            "132 kbps · 48 kHz",
            PlayerStyleMath.formatRealTimeAudioDetail(bitrateBps = 132, sampleRateHz = 48_000)
        )
        assertEquals(
            "134 kbps · 44.1 kHz",
            PlayerStyleMath.formatRealTimeAudioDetail(bitrateBps = 134_000, sampleRateHz = 44_100)
        )
        assertEquals(
            "48 kHz",
            PlayerStyleMath.formatRealTimeAudioDetail(bitrateBps = 0, sampleRateHz = 48_000)
        )
    }

    @Test
    fun `parseLrcLines skips metadata tags and deduplicates accidental tight timestamps`() {
        val raw = """
            [ti:Die With A Smile]
            [ar:Lady Gaga & Bruno Mars]
            [al:MAYHEM]
            [length:04:11]
            [00:10.00][01:02.50]Repeated line
            [01:02.60]Repeated line
            [03:38.00]If the world was ending
            [03:44.00]If the world was ending
        """.trimIndent()

        val parsed = LyricsRepository.parseLrcLines(raw)
        assertEquals(4, parsed.size)
        assertEquals(10_000L, parsed[0].timeMs)
        assertEquals("Repeated line", parsed[0].text)
        assertEquals(62_500L, parsed[1].timeMs)
        assertEquals(218_000L, parsed[2].timeMs)
        assertEquals(224_000L, parsed[3].timeMs)
    }

    @Test
    fun `PlaylistCustomizer round-trips CustomCover via Moshi without Gson`() {
        val original = CustomCover(
            startColor = "#FF1DB954",
            endColor = "#FF070708",
            isPrivate = true,
            tags = listOf("daily", "chill")
        )
        val json = PlaylistCustomizer.serializeCustomCover(original)
        val restored = PlaylistCustomizer.parseCustomCover(json)
        assertNotNull(restored)
        assertEquals(original, restored)
    }

    @Test
    fun `parseLrcLines extracts enhanced word timestamps without leaking tags`() {
        val enhanced = "[00:12.00]<00:12.00>Let's <00:12.40>take <00:12.80>it <00:13.20>fast"
        val parsed = LyricsRepository.parseLrcLines(enhanced)
        assertEquals(1, parsed.size)
        val line = parsed.first()
        assertEquals("Let's take it fast", line.text)
        assertEquals(4, line.words.size)
        assertEquals(12_000L, line.words[0].startMs)
        assertEquals(12_400L, line.words[1].startMs)
        assertEquals("Let's ", line.text.substring(line.words[0].startChar, line.words[0].endChar))
    }

    @Test
    fun `computeLetterRevealCursor advances smoothly across characters for word and line sync`() {
        val wordSynced = LyricLine(
            timeMs = 1000L,
            text = "Hello world",
            words = listOf(
                LyricWord(1000L, 1500L, "Hello ", 0, 6),
                LyricWord(1500L, 2000L, "world", 6, 11)
            )
        )
        assertEquals(0f, LyricSeekFormatter.computeLetterRevealCursor(wordSynced, 1000L, 2200L), 0.01f)
        val midFirstWord = LyricSeekFormatter.computeLetterRevealCursor(wordSynced, 1250L, 2200L)
        assertTrue(midFirstWord in 2.5f..3.5f)
        val midSecondWord = LyricSeekFormatter.computeLetterRevealCursor(wordSynced, 1750L, 2200L)
        assertTrue(midSecondWord in 8.0f..9.0f)
        assertEquals(11f, LyricSeekFormatter.computeLetterRevealCursor(wordSynced, 2100L, 2200L), 0.01f)

        val lineSynced = LyricLine(timeMs = 2000L, text = "Take it fast")
        val early = LyricSeekFormatter.computeLetterRevealCursor(lineSynced, 2200L, 4000L, beatPulse = 0.4f)
        val late = LyricSeekFormatter.computeLetterRevealCursor(lineSynced, 3500L, 4000L, beatPulse = 0.4f)
        assertTrue(early > 0f && late > early && late <= lineSynced.text.length.toFloat())
    }

    @Test
    fun `LyricsTransliterator romanizes Hindi Devanagari and skips plain English lines`() {
        assertNull(LyricsTransliterator.romanizeOrNull("Just protect her and keep her safe"))
        assertNull(LyricsTransliterator.romanizeOrNull("..."))

        assertEquals(
            "behada aura beshumaara aayaa hai",
            LyricsTransliterator.romanizeOrNull("बेहद और बेशुमार आया है")
        )
        assertEquals(
            "tujha ko main kara loon haasila",
            LyricsTransliterator.romanizeOrNull("तुझ को मैं कर लूँ हासिल")
        )
        assertEquals(
            "baby tujha ko",
            LyricsTransliterator.romanizeOrNull("baby तुझ को")
        )
        assertNotNull(LyricsTransliterator.romanizeOrNull("ਤੇਰੇ ਬਿਨਾ ਜੀਣਾ ਨਹੀਓਂ"))
    }

    @Test
    fun `LyricsRepository cleans YouTube music video titles and rejects wrong song matches`() {
        val videoParsed = LyricsRepository.extractCleanTitleAndArtists(
            rawTitle = "Aaj Ki Raat | Stree 2 | Tamannaah Bhatia | Sachin-Jigar | Madhubanti",
            rawArtist = "Saregama Music"
        )
        assertTrue(videoParsed.isLabelChannel)
        assertEquals("Aaj Ki Raat", videoParsed.primaryTitle)
        assertTrue("Sachin-Jigar" in videoParsed.artistCandidates)
        assertTrue("Madhubanti" in videoParsed.artistCandidates)

        val lrcSample = "[00:12.00]Line one\n[00:16.00]Line two\n[00:20.00]Line three"
        val johnLennonWoman = LrcLibResponse(
            id = 1L,
            trackName = "Woman",
            artistName = "John Lennon",
            albumName = null,
            duration = 212.0,
            instrumental = false,
            plainLyrics = null,
            syncedLyrics = lrcSample
        )
        val unrelatedSong = LrcLibResponse(
            id = 2L,
            trackName = "Womanizer",
            artistName = "Britney Spears",
            albumName = null,
            duration = 172.0,
            instrumental = false,
            plainLyrics = null,
            syncedLyrics = lrcSample
        )
        val dojaWoman = LrcLibResponse(
            id = 3L,
            trackName = "Woman",
            artistName = "Doja Cat",
            albumName = null,
            duration = 172.0,
            instrumental = false,
            plainLyrics = null,
            syncedLyrics = lrcSample
        )

        // Strict rejection when wrong artist/title is returned
        assertNull(
            LyricsRepository.selectBestMatch(
                results = listOf(johnLennonWoman, unrelatedSong),
                queryTitle = "Woman",
                artistCandidates = listOf("Doja Cat"),
                durSec = 172
            )
        )
        // Selects right artist when present
        val matched = LyricsRepository.selectBestMatch(
            results = listOf(johnLennonWoman, unrelatedSong, dojaWoman),
            queryTitle = "Woman",
            artistCandidates = listOf("Doja Cat"),
            durSec = 172
        )
        assertEquals(3L, matched?.id)

        // Tolerates music video intro/outro duration offset (+35s) when title & artist match
        val studioVersion = LrcLibResponse(
            id = 4L,
            trackName = "Aaj Ki Raat",
            artistName = "Sachin-Jigar, Madhubanti Bagchi",
            albumName = "Stree 2",
            duration = 228.0,
            instrumental = false,
            plainLyrics = null,
            syncedLyrics = lrcSample
        )
        val instrumentalWrong = LrcLibResponse(
            id = 5L,
            trackName = "Aaj Ki Raat",
            artistName = "Sachin-Jigar",
            albumName = "Karaoke",
            duration = 263.0,
            instrumental = true,
            plainLyrics = null,
            syncedLyrics = lrcSample
        )
        val videoMatch = LyricsRepository.selectBestMatch(
            results = listOf(instrumentalWrong, studioVersion),
            queryTitle = videoParsed.primaryTitle,
            artistCandidates = videoParsed.artistCandidates,
            durSec = 263
        )
        assertEquals(4L, videoMatch?.id)
    }

    @Test
    fun `lyricsPlusToLrc converts syllable-synced JSON with intact words and held end timestamps`() {
        val sample = LyricsPlusResponse(
            type = "Word",
            metadata = LyricsPlusMetadata(source = "Apple", title = "Blinding Lights", artist = "The Weeknd"),
            lyrics = listOf(
                LyricsPlusLine(
                    time = 27_395L,
                    duration = 1_565L,
                    text = "I been tryna call",
                    syllabus = listOf(
                        LyricsPlusSyllable(27_395L, 154L, "I "),
                        LyricsPlusSyllable(27_549L, 191L, "been "),
                        LyricsPlusSyllable(27_740L, 337L, "tryna "),
                        LyricsPlusSyllable(28_077L, 883L, "call")
                    )
                ),
                LyricsPlusLine(
                    time = 30_189L,
                    duration = 1_000L,
                    text = "long enough",
                    syllabus = listOf(
                        LyricsPlusSyllable(30_189L, 250L, "long "),
                        LyricsPlusSyllable(30_439L, 150L, "e"),
                        LyricsPlusSyllable(30_589L, 600L, "nough")
                    )
                )
            )
        )
        val converted = LyricsRepository.lyricsPlusToLrc(sample)
        assertNotNull(converted)
        val (lrc, isWordSynced) = converted!!
        assertTrue(isWordSynced)
        val parsed = LyricsRepository.parseLrcLines(lrc)
        assertEquals(2, parsed.size)
        assertEquals("I been tryna call", parsed[0].text)
        assertEquals(4, parsed[0].words.size)
        assertEquals(28_960L, parsed[0].words.last().endMs)
        assertEquals("long enough", parsed[1].text)
        assertEquals("enough", parsed[1].words[1].text + parsed[1].words[2].text)
    }

    @Test
    fun `parseTtmlToLrc handles seconds-only Apple Music timestamps without dropping lines`() {
        val ttml = """
            <body dur="3:21.570">
              <p begin="27.395" end="28.960"><span begin="27.395" end="27.549">I</span> <span begin="27.549" end="28.960">call</span></p>
              <p begin="01:02.50" end="01:05.00">Second <span ttm:role="x-translation">ignored</span> line</p>
            </body>
        """.trimIndent()
        val lrc = LyricsRepository.parseTtmlToLrc(ttml)
        val parsed = LyricsRepository.parseLrcLines(lrc)
        assertEquals(2, parsed.size)
        assertEquals(27_395L, parsed[0].timeMs)
        assertEquals("I call", parsed[0].text)
        assertEquals(2, parsed[0].words.size)
        assertEquals(28_960L, parsed[0].words.last().endMs)
        assertEquals(62_500L, parsed[1].timeMs)
        assertEquals("Second line", parsed[1].text)
    }

    @Test
    fun `provider selection and completeness scoring reject truncated matches in Auto mode`() {
        assertEquals(
            listOf(LyricsProvider.LYRICS_PLUS, LyricsProvider.BETTER_LYRICS, LyricsProvider.LRCLIB, LyricsProvider.KUGOU),
            LyricsRepository.resolveProviderOrder(LyricsProvider.AUTO)
        )
        assertEquals(
            LyricsProvider.LRCLIB,
            LyricsRepository.resolveProviderOrder(LyricsProvider.LRCLIB).first()
        )
        val shortLrc = (1..4).joinToString("\n") { "[00:0$it.00]Line $it" }
        val fullLrc = (1..18).joinToString("\n") { "[00:${it.toString().padStart(2, '0')}.00]Line $it" }
        val shortWord = LrcLibResponse(null, "Song", "Artist", null, 210.0, false, null, shortLrc, "LyricsPlus", isWordSynced = true)
        val fullLine = LrcLibResponse(null, "Song", "Artist", null, 210.0, false, null, fullLrc, "LRCLIB", isWordSynced = false)
        assertTrue(
            LyricsRepository.scoreSyncedCompleteness(fullLine, 210) >
                LyricsRepository.scoreSyncedCompleteness(shortWord, 210)
        )
    }
}
