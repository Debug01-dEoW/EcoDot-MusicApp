package com.example.ecodot.domain.model

import com.example.ecodot.data.local.entities.PlaybackHistory
import com.example.ecodot.data.local.entities.PlaybackHistoryWithTrack
import com.example.ecodot.data.local.entities.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningRecapCalculatorTest {

    private fun sampleTrack(
        id: String,
        title: String,
        artist: String,
        durationMs: Long,
        playCount: Int,
        genre: String? = null
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        duration = durationMs,
        path = "yt://$id",
        playCount = playCount,
        genre = genre
    )

    @Test
    fun formatListeningDuration_formatsZeroMinutesAndHoursCleanly() {
        assertEquals("0m", ListeningRecapCalculator.formatListeningDuration(0))
        assertEquals("0m", ListeningRecapCalculator.formatListeningDuration(-10))
        assertEquals("42m", ListeningRecapCalculator.formatListeningDuration(42))
        assertEquals("2h", ListeningRecapCalculator.formatListeningDuration(120))
        assertEquals("3h 18m", ListeningRecapCalculator.formatListeningDuration(198))
    }

    @Test
    fun calculate_emptyListeningHistory_returnsGracefulEmptyState() {
        val trackNoPlays = sampleTrack("t1", "Song 1", "Artist A", 180_000L, playCount = 0)
        val stats = ListeningRecapCalculator.calculate(
            mostPlayedTracks = listOf(trackNoPlays),
            playbackHistory = emptyList(),
            favoriteGenres = listOf("Lo-Fi", "Pop"),
            nowMs = 1_000_000_000L
        )

        assertFalse(stats.hasListeningData)
        assertEquals(0, stats.totalPlays)
        assertEquals("0m", stats.formattedListeningTime)
        assertNull(stats.topArtist)
        assertEquals("Lo-Fi", stats.topVibeLabel)
        assertTrue(stats.topTracks.isEmpty())
    }

    @Test
    fun calculate_mergesPlayCountsWithoutDoubleCountingAndComputesWeeklyStats() {
        val nowMs = 10_000_000_000L
        val oneDayMs = 24L * 60L * 60L * 1000L

        val t1 = sampleTrack("t1", "Midnight City", "M83", 240_000L, playCount = 10, genre = "Synthpop") // 10 * 4m = 40m
        val t2 = sampleTrack("t2", "Wait", "M83", 300_000L, playCount = 5, genre = "Synthpop") // 5 * 5m = 25m
        val t3 = sampleTrack("t3", "Blinding Lights", "The Weeknd", 180_000L, playCount = 0) // history gives 3 -> 3 * 3m = 9m
        val t4 = sampleTrack("t4", "Unknown Track", "Unknown Artist", 120_000L, playCount = 2) // 2 * 2m = 4m

        val history = listOf(
            PlaybackHistoryWithTrack(PlaybackHistory(1, "t1", nowMs - oneDayMs), t1),
            PlaybackHistoryWithTrack(PlaybackHistory(2, "t1", nowMs - 2 * oneDayMs), t1),
            PlaybackHistoryWithTrack(PlaybackHistory(3, "t3", nowMs - 3 * oneDayMs), t3),
            PlaybackHistoryWithTrack(PlaybackHistory(4, "t3", nowMs - 4 * oneDayMs), t3),
            PlaybackHistoryWithTrack(PlaybackHistory(5, "t3", nowMs - 9 * oneDayMs), t3) // outside 7-day window
        )

        val stats = ListeningRecapCalculator.calculate(
            mostPlayedTracks = listOf(t1, t2, t4),
            playbackHistory = history,
            favoriteGenres = emptyList(),
            nowMs = nowMs
        )

        assertTrue(stats.hasListeningData)
        // 10 + 5 + 3 + 2 = 20 plays (no double counting t1's 2 history rows!)
        assertEquals(20, stats.totalPlays)
        // 40 + 25 + 9 + 4 = 78 minutes -> 1h 18m
        assertEquals(78, stats.totalMinutesListened)
        assertEquals("1h 18m", stats.formattedListeningTime)
        // 4 entries inside 7 days (5th is 9 days ago)
        assertEquals(4, stats.playsThisWeek)
        assertEquals(4, stats.uniqueTracksCount)
        // Unknown Artist ignored -> M83 and The Weeknd
        assertEquals(2, stats.uniqueArtistsCount)
        assertEquals("M83", stats.topArtist)
        assertEquals(15, stats.topArtistPlays)
        assertEquals("Synthpop", stats.topVibeLabel)

        // Top 3 tracks sorted descending: t1(10), t2(5), t3(3)
        assertEquals(listOf("t1", "t2", "t3"), stats.topTracks.map { it.track.id })
        assertEquals(listOf(10, 5, 3), stats.topTracks.map { it.playCount })
    }
}
