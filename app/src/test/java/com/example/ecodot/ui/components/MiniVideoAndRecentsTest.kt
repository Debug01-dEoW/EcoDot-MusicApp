package com.example.ecodot.ui.components

import com.example.ecodot.data.local.entities.PlaybackHistory
import com.example.ecodot.data.local.entities.PlaybackHistoryWithTrack
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.screens.deduplicateRecentsHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
