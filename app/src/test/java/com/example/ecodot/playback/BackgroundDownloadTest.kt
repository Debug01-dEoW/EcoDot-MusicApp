package com.example.ecodot.playback

import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.local.prefs.AudioQuality
import com.example.ecodot.data.remote.ResolvedStreamSpec
import com.example.ecodot.data.remote.StreamContainer
import com.example.ecodot.data.remote.YouTubeStreamResolver
import com.example.ecodot.data.repository.RangeResumeMode
import com.example.ecodot.data.repository.buildChunkRangeHeader
import com.example.ecodot.data.repository.detectAudioDownloadExtension
import com.example.ecodot.data.repository.detectVideoDownloadExtension
import com.example.ecodot.data.repository.resolveRangeResumeMode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun `buildChunkRangeHeader clamps range to known total bytes`() {
        val chunk = 2L * 1024L * 1024L
        assertEquals("bytes=0-2097151", buildChunkRangeHeader(0L, chunk, -1L))
        assertEquals("bytes=2097152-4194303", buildChunkRangeHeader(chunk, chunk, 5_000_000L))
        assertEquals("bytes=4194304-4999999", buildChunkRangeHeader(4_194_304L, chunk, 5_000_000L))
    }

    @Test
    fun `detectAudioDownloadExtension identifies webm, m4a, opus, mp3 magic bytes and mime fallbacks`() {
        val webm = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x9F.toByte(), 0x42, 0x86.toByte(), 0x81.toByte())
        val m4a = byteArrayOf(0x00, 0x00, 0x00, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
        val opus = "OggS____".toByteArray()
        val mp3 = "ID3\u0003\u0000\u0000".toByteArray()
        assertEquals("webm", detectAudioDownloadExtension(webm, "audio/mp4"))
        assertEquals("m4a", detectAudioDownloadExtension(m4a, "audio/webm"))
        assertEquals("opus", detectAudioDownloadExtension(opus, null))
        assertEquals("mp3", detectAudioDownloadExtension(mp3, null))
        assertEquals("webm", detectAudioDownloadExtension(ByteArray(0), "audio/webm"))
        assertEquals("m4a", detectAudioDownloadExtension(ByteArray(0), "audio/mp4"))
    }

    @Test
    fun `extractTrackIdFromFile handles supported extensions and prefixes`() {
        val dir = java.nio.file.Files.createTempDirectory("ecodot_dl_test").toFile()
        try {
            val webm = File(dir, "abc123.webm").apply { writeBytes(byteArrayOf(1)) }
            val prefixed = File(dir, "ecodot_download_xyz789.m4a").apply { writeBytes(byteArrayOf(1)) }
            val muxedVideo = File(dir, "mv123.video.mp4").apply { writeBytes(byteArrayOf(1)) }
            val pairedVideo = File(dir, "mv456.vid.webm").apply { writeBytes(byteArrayOf(1)) }
            val partial = File(dir, "abc123.download.part").apply { writeBytes(byteArrayOf(1)) }
            val subDir = File(dir, "folder.m4a").apply { mkdirs() }
            assertEquals("abc123", EcoDotDownloadService.extractTrackIdFromFile(webm))
            assertEquals("xyz789", EcoDotDownloadService.extractTrackIdFromFile(prefixed, "ecodot_download_"))
            assertEquals("mv123", EcoDotDownloadService.extractTrackIdFromFile(muxedVideo))
            assertEquals("mv456", EcoDotDownloadService.extractTrackIdFromFile(pairedVideo))
            assertNull(EcoDotDownloadService.extractTrackIdFromFile(partial))
            assertNull(EcoDotDownloadService.extractTrackIdFromFile(subDir))
            assertTrue(EcoDotDownloadService.isDownloadedFilePath("/storage/emulated/0/Music/abc123.webm"))
            assertTrue(EcoDotDownloadService.isDownloadedFilePath("ytvideo-local://mv456"))
            assertTrue(EcoDotDownloadService.isTrackVideoIntent(Track(id = "mv1", title = "V", artist = "A", album = "Pl", duration = 0, path = "ytvideo://mv1")))
            assertTrue(EcoDotDownloadService.isTrackVideoIntent(Track(id = "mv2", title = "V", artist = "A", album = "Pl", duration = 0, path = "/sdcard/Music/mv2.video.mp4")))
            val mp4Header = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
            val webmHeader = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())
            assertEquals("mp4", detectVideoDownloadExtension(mp4Header, "video/webm"))
            assertEquals("webm", detectVideoDownloadExtension(webmHeader, "video/mp4"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `getResolvedAudioSpecMatchingQuality returns spec only when quality matches`() {
        YouTubeStreamResolver.invalidateResolvedSpec("qtest1", isVideo = false)
        val spec = ResolvedStreamSpec(
            videoId = "qtest1",
            isVideo = false,
            url = "https://example.com/audio",
            container = StreamContainer.PROGRESSIVE,
            sourceClient = "ANDROID_VR",
            mimeType = "audio/webm",
            codec = "opus",
            itag = 251,
            expiresAtMs = System.currentTimeMillis() + 600_000L,
            audioQuality = AudioQuality.HIGH
        )
        YouTubeStreamResolver.putResolvedSpec(spec)
        assertEquals("https://example.com/audio", YouTubeStreamResolver.getResolvedAudioSpecMatchingQuality("qtest1", AudioQuality.HIGH)?.url)
        assertNull(YouTubeStreamResolver.getResolvedAudioSpecMatchingQuality("qtest1", AudioQuality.LOW))
        assertNull(YouTubeStreamResolver.getResolvedAudioSpecMatchingQuality("qtest1", AudioQuality.HIGH_AAC))
        YouTubeStreamResolver.invalidateResolvedSpec("qtest1", isVideo = false)
    }
}
