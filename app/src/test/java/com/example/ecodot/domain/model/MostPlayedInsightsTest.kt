package com.example.ecodot.domain.model

import com.example.ecodot.data.local.entities.PlaybackHistory
import com.example.ecodot.data.local.entities.PlaybackHistoryWithTrack
import com.example.ecodot.data.local.entities.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MostPlayedInsightsTest {

    private fun track(
        id: String,
        title: String,
        artist: String,
        durationMs: Long,
        playCount: Int,
        lastPlayedAt: Long? = null
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        duration = durationMs,
        path = "yt://$id",
        playCount = playCount,
        lastPlayedAt = lastPlayedAt
    )

    @Test
    fun calculateMostPlayedInsights_emptyInputs_returnsZeroedSummary() {
        val zeroTrack = track("z1", "Unused", "Artist", 180_000L, playCount = 0)
        val result = ListeningRecapCalculator.calculateMostPlayedInsights(
            mostPlayedTracks = listOf(zeroTrack),
            playbackHistory = emptyList(),
            lastSevenDaysOnly = false,
            nowMs = 10_000_000_000L
        )

        assertEquals(0, result.totalPlays)
        assertEquals(0, result.totalMinutesListened)
        assertEquals("0m", result.formattedTotalTime)
        assertTrue(result.tracks.isEmpty())
        assertTrue(result.artists.isEmpty())
    }

    @Test
    fun calculateMostPlayedInsights_allTime_aggregatesTracksArtistsAndMinutesCorrectly() {
        val now = 20_000_000_000L
        val t1 = track("t1", "Song A", "Arijit Singh", 240_000L, playCount = 10) // 40m
        val t2 = track("t2", "Song B", "Arijit Singh", 180_000L, playCount = 4)  // 12m
        val t3 = track("t3", "Song C", "Weeknd", 300_000L, playCount = 0)       // 2 from history -> 10m
        val t4 = track("t4", "Song D", "Unknown Artist", 120_000L, playCount = 2) // 4m (excluded from artists)

        val history = listOf(
            PlaybackHistoryWithTrack(PlaybackHistory(1, "t1", now - 1_000L), t1),
            PlaybackHistoryWithTrack(PlaybackHistory(2, "t3", now - 2_000L), t3),
            PlaybackHistoryWithTrack(PlaybackHistory(3, "t3", now - 3_000L), t3)
        )

        val result = ListeningRecapCalculator.calculateMostPlayedInsights(
            mostPlayedTracks = listOf(t1, t2, t4),
            playbackHistory = history,
            lastSevenDaysOnly = false,
            nowMs = now
        )

        assertEquals(18, result.totalPlays)
        assertEquals(66, result.totalMinutesListened)
        assertEquals("1h 6m", result.formattedTotalTime)
        assertEquals(listOf("t1", "t2", "t3", "t4"), result.tracks.map { it.track.id })
        assertEquals(40, result.tracks[0].minutesListened)

        assertEquals(2, result.artists.size)
        val topArtist = result.artists[0]
        assertEquals("Arijit Singh", topArtist.name)
        assertEquals(14, topArtist.playCount)
        assertEquals(2, topArtist.uniqueTracks)
        assertEquals(52, topArtist.minutesListened)
    }

    @Test
    fun calculateMostPlayedInsights_lastSevenDays_filtersOutOlderPlays() {
        val now = 20_000_000_000L
        val oneDayMs = 24L * 60L * 60L * 1000L

        val recent = track("recent", "Fresh Hit", "Artist One", 180_000L, playCount = 50)
        val stale = track("stale", "Old Hit", "Artist Two", 180_000L, playCount = 99)

        val history = listOf(
            PlaybackHistoryWithTrack(PlaybackHistory(1, "recent", now - 1 * oneDayMs), recent),
            PlaybackHistoryWithTrack(PlaybackHistory(2, "recent", now - 3 * oneDayMs), recent),
            PlaybackHistoryWithTrack(PlaybackHistory(3, "stale", now - 10 * oneDayMs), stale)
        )

        val weekly = ListeningRecapCalculator.calculateMostPlayedInsights(
            mostPlayedTracks = listOf(recent, stale),
            playbackHistory = history,
            lastSevenDaysOnly = true,
            nowMs = now
        )

        assertEquals(1, weekly.tracks.size)
        assertEquals("recent", weekly.tracks[0].track.id)
        assertEquals(2, weekly.tracks[0].playCount)
        assertEquals(6, weekly.totalMinutesListened)
        assertEquals("Artist One", weekly.artists.single().name)
    }
}
