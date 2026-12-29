package com.example.ecodot.playback

import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.repository.RangeResumeMode
import com.example.ecodot.data.repository.resolveRangeResumeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundDownloadTest {

    @Test
    fun `resolveRangeResumeMode handles partial, restart, 416, retryable and abort codes`() {
        assertEquals(RangeResumeMode.APPEND_PARTIAL, resolveRangeResumeMode(206, 1024L))
        assertEquals(RangeResumeMode.RESTART_FROM_ZERO, resolveRangeResumeMode(206, 0L))
        assertEquals(RangeResumeMode.RESTART_FROM_ZERO, resolveRangeResumeMode(200, 1024L))
        assertEquals(RangeResumeMode.RANGE_NOT_SATISFIABLE, resolveRangeResumeMode(416, 4096L))
        assertEquals(RangeResumeMode.RETRY_WITH_FRESH_URL, resolveRangeResumeMode(403, 512L))
        assertEquals(RangeResumeMode.RETRY_WITH_FRESH_URL, resolveRangeResumeMode(410, 0L))
        assertEquals(RangeResumeMode.RETRY_WITH_FRESH_URL, resolveRangeResumeMode(503, 512L))
        assertEquals(RangeResumeMode.ABORT, resolveRangeResumeMode(404, 0L))
    }

    @Test
    fun `mergePendingQueue preserves order and deduplicates track ids`() {
        val a = Track(id = "t1", title = "One", artist = "A", album = "Al", duration = 1000, path = "yt://t1")
        val b = Track(id = "t2", title = "Two", artist = "A", album = "Al", duration = 2000, path = "yt://t2")
        val c = Track(id = "t3", title = "Three", artist = "B", album = "Al", duration = 3000, path = "yt://t3")
        val merged = EcoDotDownloadService.mergePendingQueue(listOf(a, b), listOf(b, c, a))
        assertEquals(listOf("t1", "t2", "t3"), merged.map { it.id })
    }

    @Test
    fun `computeBatchProgressPercent calculates combined completed and active progress`() {
        assertEquals(0, EcoDotDownloadService.computeBatchProgressPercent(0, 4, emptyList()))
        assertEquals(50, EcoDotDownloadService.computeBatchProgressPercent(1, 4, listOf(0.5f, 0.5f)))
        assertEquals(100, EcoDotDownloadService.computeBatchProgressPercent(4, 4, listOf(0.2f)))
    }

    @Test
    fun `queue JSON persistence round trips tracks cleanly`() {
        val tracks = listOf(
            Track(
                id = "yt_abc123",
                title = "Night Drive",
                artist = "EcoDot Artist",
                album = "Midnight",
                duration = 215_000L,
                path = "https://www.youtube.com/watch?v=yt_abc123",
                albumArtUri = "https://i.ytimg.com/vi/yt_abc123/hqdefault.jpg",
                isYouTube = true
            ),
            Track(
                id = "yt_def456",
                title = "Morning Dew",
                artist = "Indie Band",
                album = "",
                duration = 180_000L,
                path = "yt://yt_def456",
                albumArtUri = null,
                isYouTube = true
            )
        )
        val encoded = EcoDotDownloadService.encodeTracksJson(tracks)
        val decoded = EcoDotDownloadService.decodeTracksJson(encoded)
        assertEquals(2, decoded.size)
        assertEquals(tracks[0].id, decoded[0].id)
        assertEquals(tracks[0].title, decoded[0].title)
        assertEquals(tracks[0].albumArtUri, decoded[0].albumArtUri)
        assertEquals(tracks[1].id, decoded[1].id)
        assertEquals(null, decoded[1].albumArtUri)
        assertTrue(EcoDotDownloadService.decodeTracksJson("bad json").isEmpty())
    }
}
