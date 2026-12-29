package com.example.ecodot.ui.components

import com.example.ecodot.data.local.entities.PlaybackHistory
import com.example.ecodot.data.local.entities.PlaybackHistoryWithTrack
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.domain.model.ListeningRecapCalculator
import com.example.ecodot.ui.screens.deduplicateRecentsHistory
import com.example.ecodot.ui.screens.groupRecentsByDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class MiniVideoAndRecentsTest {

    @Test
    fun mini_video_width_scales_responsively_across_form_factors() {
        val flipWidth = MiniVideoBoundsMath.computeMiniWidthDp(320f, 360f)
        val phoneWidth = MiniVideoBoundsMath.computeMiniWidthDp(412f, 915f)
        val tabletWidth = MiniVideoBoundsMath.computeMiniWidthDp(1080f, 800f)

        assertTrue(flipWidth in 156f..200f)
        assertTrue(phoneWidth in 176f..232f)
        assertTrue(tabletWidth in 220f..300f)
        assertTrue(tabletWidth > phoneWidth)
        assertTrue(phoneWidth >= flipWidth)
    }

    @Test
    fun mini_video_clamp_and_edge_snap_keep_window_in_bounds() {
        val (clampedX, clampedY) = MiniVideoBoundsMath.clampOffset(
            x = 900f,
            y = -40f,
            maxX = 500f,
            maxY = 700f,
            minX = 12f,
            minY = 78f
        )
        assertEquals(500f, clampedX, 0.01f)
        assertEquals(78f, clampedY, 0.01f)

        val (collapsedX, collapsedY) = MiniVideoBoundsMath.clampOffset(
            x = 200f,
            y = 300f,
            maxX = 5f,
            maxY = 10f,
            minX = 12f,
            minY = 78f
        )
        assertEquals(12f, collapsedX, 0.01f)
        assertEquals(78f, collapsedY, 0.01f)

        assertEquals(500f, MiniVideoBoundsMath.snapHorizontalEdge(320f, 12f, 500f), 0.01f)
        assertEquals(12f, MiniVideoBoundsMath.snapHorizontalEdge(180f, 12f, 500f), 0.01f)
    }

    @Test
    fun deduplicate_recents_keeps_each_track_once_in_newest_order() {
        fun entry(id: Int, trackId: String, timestamp: Long) = PlaybackHistoryWithTrack(
            history = PlaybackHistory(id = id, trackId = trackId, timestamp = timestamp),
            track = Track(
                id = trackId,
                title = "Song $trackId",
                artist = "Artist",
                album = "Album",
                duration = 180_000L,
                path = "yt://$trackId",
                isYouTube = true
            )
        )

        val input = listOf(
            entry(1, "a", 100L),
            entry(2, "b", 200L),
            entry(3, "a", 300L),
            entry(4, "c", 150L),
            entry(5, "b", 250L)
        )

        val result = deduplicateRecentsHistory(input)
        assertEquals(listOf("a", "b", "c"), result.map { it.track.id })
        assertEquals(listOf(300L, 250L, 150L), result.map { it.history.timestamp })
    }

    @Test
    fun group_recents_by_day_orders_newest_first_with_labels_and_daily_dedupe() {
        val zone = ZoneOffset.UTC
        val today = LocalDate.of(2026, 12, 30)
        val yesterday = today.minusDays(1)
        val older = today.minusDays(3)

        fun at(date: LocalDate, hour: Int, id: Int, trackId: String) = PlaybackHistoryWithTrack(
            history = PlaybackHistory(
                id = id,
                trackId = trackId,
                timestamp = date.atTime(hour, 15).toInstant(zone).toEpochMilli()
            ),
            track = Track(
                id = trackId,
                title = "Song $trackId",
                artist = "Artist",
                album = "Album",
                duration = 180_000L,
                path = "yt://$trackId",
                isYouTube = true
            )
        )

        val groups = groupRecentsByDay(
            items = listOf(
                at(today, 10, 1, "t1"),
                at(today, 14, 2, "t1"), // duplicate on same day -> keep latest
                at(today, 12, 3, "t2"),
                at(yesterday, 20, 4, "t1"),
                at(older, 9, 5, "t3")
            ),
            zoneId = zone,
            today = today
        )

        assertEquals(3, groups.size)
        assertTrue(groups[0].headerLabel.startsWith("Today ·"))
        assertEquals(listOf("t1", "t2"), groups[0].songs.map { it.track.id })
        assertTrue(groups[1].headerLabel.startsWith("Yesterday ·"))
        assertEquals(1, groups[1].songs.size)
        assertEquals(older, groups[2].date)
    }

    @Test
    fun count_real_plays_collapses_rapid_duplicate_bursts() {
        fun atMs(id: Int, trackId: String, ts: Long) = PlaybackHistoryWithTrack(
            history = PlaybackHistory(id = id, trackId = trackId, timestamp = ts),
            track = Track(
                id = trackId,
                title = "Song $trackId",
                artist = "Artist",
                album = "Album",
                duration = 200_000L,
                path = "yt://$trackId",
                isYouTube = true
            )
        )

        val counts = ListeningRecapCalculator.countRealPlaysByTrack(
            listOf(
                atMs(1, "x", 1_000L),
                atMs(2, "x", 4_000L),   // duplicate burst within 15s
                atMs(3, "x", 9_000L),   // duplicate burst within 15s
                atMs(4, "x", 60_000L),  // genuine second play
                atMs(5, "y", 5_000L)
            )
        )

        assertEquals(2, counts["x"])
        assertEquals(1, counts["y"])
    }
}
