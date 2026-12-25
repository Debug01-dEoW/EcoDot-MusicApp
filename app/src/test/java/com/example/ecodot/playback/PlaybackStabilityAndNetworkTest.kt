package com.example.ecodot.playback

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.example.ecodot.data.local.prefs.AudioQuality
import com.example.ecodot.data.local.prefs.VideoQuality
import com.example.ecodot.data.remote.NetworkOptimization
import com.example.ecodot.data.remote.YouTubeStreamResolver
import com.example.ecodot.ui.viewmodel.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class PlaybackStabilityAndNetworkTest {

    @Test
    fun decideErrorRecovery_retriesSameTrackThreeTimesWithIncreasingBackoff() {
        val firstAttempt = PlaybackStability.decideErrorRecovery(
            isNetworkConnected = true,
            offlineMode = false,
            sameTrackRetryCount = 0,
            consecutiveTrackFailures = 0,
            hasNextTrack = true,
            hasEndlessFallback = true
        )
        assertEquals(
            PlaybackRecoveryAction.RetrySameTrack(delayMs = 350L, forceFreshUrl = true),
            firstAttempt
        )

        val secondAttempt = PlaybackStability.decideErrorRecovery(
            isNetworkConnected = true,
            offlineMode = false,
            sameTrackRetryCount = 1,
            consecutiveTrackFailures = 0,
            hasNextTrack = true,
            hasEndlessFallback = true
        )
        assertEquals(
            PlaybackRecoveryAction.RetrySameTrack(delayMs = 900L, forceFreshUrl = true),
            secondAttempt
        )

        val thirdAttempt = PlaybackStability.decideErrorRecovery(
            isNetworkConnected = true,
            offlineMode = false,
            sameTrackRetryCount = 2,
            consecutiveTrackFailures = 0,
            hasNextTrack = true,
            hasEndlessFallback = true
        )
        assertEquals(
            PlaybackRecoveryAction.RetrySameTrack(delayMs = 1800L, forceFreshUrl = true),
            thirdAttempt
        )
    }

    @Test
    fun decideErrorRecovery_skipsToNextOrEndlessAfterRetriesExhausted() {
        val skipWhenQueued = PlaybackStability.decideErrorRecovery(
            isNetworkConnected = true,
            offlineMode = false,
            sameTrackRetryCount = PlaybackStability.MAX_SAME_TRACK_RETRIES,
            consecutiveTrackFailures = 1,
            hasNextTrack = true,
            hasEndlessFallback = false
        )
        assertEquals(PlaybackRecoveryAction.SkipToNextTrack(delayMs = 350L), skipWhenQueued)

        val skipToEndless = PlaybackStability.decideErrorRecovery(
            isNetworkConnected = true,
            offlineMode = false,
            sameTrackRetryCount = PlaybackStability.MAX_SAME_TRACK_RETRIES,
            consecutiveTrackFailures = 1,
            hasNextTrack = false,
            hasEndlessFallback = true
        )
        assertEquals(PlaybackRecoveryAction.SkipToNextTrack(delayMs = 350L), skipToEndless)
    }

    @Test
    fun decideErrorRecovery_stopsGracefullyAfterConsecutiveFailureCap() {
        val action = PlaybackStability.decideErrorRecovery(
            isNetworkConnected = true,
            offlineMode = false,
            sameTrackRetryCount = PlaybackStability.MAX_SAME_TRACK_RETRIES,
            consecutiveTrackFailures = PlaybackStability.MAX_CONSECUTIVE_TRACK_FAILURES,
            hasNextTrack = true,
            hasEndlessFallback = true
        )
        assertEquals(PlaybackRecoveryAction.StopGracefully, action)
    }

    @Test
    fun decideErrorRecovery_pausesWaitingForNetworkWhenOffline() {
        val action = PlaybackStability.decideErrorRecovery(
            isNetworkConnected = false,
            offlineMode = false,
            sameTrackRetryCount = 0,
            consecutiveTrackFailures = 0,
            hasNextTrack = true,
            hasEndlessFallback = true
        )
        assertEquals(PlaybackRecoveryAction.PauseWaitingForNetwork, action)
    }

    @Test
    fun decideErrorRecovery_offlineModeImmediatelySkipsInsteadOfWaiting() {
        val skipAction = PlaybackStability.decideErrorRecovery(
            isNetworkConnected = false,
            offlineMode = true,
            sameTrackRetryCount = 0,
            consecutiveTrackFailures = 0,
            hasNextTrack = true,
            hasEndlessFallback = true
        )
        assertEquals(PlaybackRecoveryAction.SkipToNextTrack(delayMs = 180L), skipAction)

        val stopAction = PlaybackStability.decideErrorRecovery(
            isNetworkConnected = false,
            offlineMode = true,
            sameTrackRetryCount = 0,
            consecutiveTrackFailures = 0,
            hasNextTrack = false,
            hasEndlessFallback = true
        )
        assertEquals(PlaybackRecoveryAction.StopGracefully, stopAction)
    }

    @Test
    fun resolvePreCacheBytes_disablesOnDataSaverOrLowQuality() {
        assertEquals(0L, PlaybackStability.resolvePreCacheBytes(dataSaver = true, effectiveQuality = AudioQuality.HIGH))
        assertEquals(0L, PlaybackStability.resolvePreCacheBytes(dataSaver = true, effectiveQuality = AudioQuality.LOW))
        assertEquals(0L, PlaybackStability.resolvePreCacheBytes(dataSaver = false, effectiveQuality = AudioQuality.LOW))
        assertEquals(512L * 1024L, PlaybackStability.resolvePreCacheBytes(dataSaver = false, effectiveQuality = AudioQuality.NORMAL))
        assertEquals(512L * 1024L, PlaybackStability.resolvePreCacheBytes(dataSaver = false, effectiveQuality = AudioQuality.HIGH))
    }

    @Test
    fun shouldServiceTriggerEndless_handlesQueueTailAndEndedSafely() {
        assertTrue(
            PlaybackStability.shouldServiceTriggerEndless(
                currentIndex = 7,
                totalCount = 10,
                repeatMode = Player.REPEAT_MODE_OFF,
                offlineMode = false,
                endlessEnabled = true,
                endedUnexpectedly = false
            )
        )
        assertFalse(
            PlaybackStability.shouldServiceTriggerEndless(
                currentIndex = 6,
                totalCount = 10,
                repeatMode = Player.REPEAT_MODE_OFF,
                offlineMode = false,
                endlessEnabled = true,
                endedUnexpectedly = false
            )
        )
        assertTrue(
            PlaybackStability.shouldServiceTriggerEndless(
                currentIndex = 0,
                totalCount = 10,
                repeatMode = Player.REPEAT_MODE_OFF,
                offlineMode = false,
                endlessEnabled = true,
                endedUnexpectedly = true
            )
        )
        assertFalse(
            PlaybackStability.shouldServiceTriggerEndless(
                currentIndex = 9,
                totalCount = 10,
                repeatMode = Player.REPEAT_MODE_ONE,
                offlineMode = false,
                endlessEnabled = true,
                endedUnexpectedly = true
            )
        )
        assertFalse(
            PlaybackStability.shouldServiceTriggerEndless(
                currentIndex = 9,
                totalCount = 10,
                repeatMode = Player.REPEAT_MODE_OFF,
                offlineMode = true,
                endlessEnabled = true,
                endedUnexpectedly = true
            )
        )
        assertFalse(
            PlaybackStability.shouldServiceTriggerEndless(
                currentIndex = 9,
                totalCount = 10,
                repeatMode = Player.REPEAT_MODE_OFF,
                offlineMode = false,
                endlessEnabled = false,
                endedUnexpectedly = true
            )
        )
    }

    @Test
    fun extractUnsyncedTailIds_deduplicatesIncomingAndOutgoingDuplicates() {
        val outgoing = listOf("a", "b", "c", "c", "d")
        val incoming = listOf("a", "b")
        val missing = PlaybackStability.extractUnsyncedTailIds(
            outgoingIds = outgoing,
            incomingIds = incoming,
            outgoingLookup = { idx -> "$idx:${outgoing[idx]}" }
        )
        assertEquals(listOf("2:c", "4:d"), missing)
    }

    @Test
    fun networkOptimization_capsQualityAndArtworkUnderDataSaver() {
        assertEquals(AudioQuality.LOW, NetworkOptimization.resolveEffectiveAudioQuality(AudioQuality.HIGH, dataSaver = true))
        assertEquals(AudioQuality.LOW, NetworkOptimization.resolveEffectiveAudioQuality(AudioQuality.NORMAL, dataSaver = true))
        assertEquals(AudioQuality.LOW, NetworkOptimization.resolveEffectiveAudioQuality(AudioQuality.HIGH_AAC, dataSaver = true))
        assertEquals(AudioQuality.HIGH, NetworkOptimization.resolveEffectiveAudioQuality(AudioQuality.HIGH, dataSaver = false))

        assertEquals(
            "https://lh3.googleusercontent.com/abc=w240-h240",
            NetworkOptimization.optimizeArtworkUrl("https://lh3.googleusercontent.com/abc=w544-h544", dataSaver = true)
        )
        assertEquals(
            "https://lh3.googleusercontent.com/abc=s240",
            NetworkOptimization.optimizeArtworkUrl("https://lh3.googleusercontent.com/abc=s1200", dataSaver = true)
        )
        assertEquals(
            "https://lh3.googleusercontent.com/abc=s544",
            NetworkOptimization.optimizeArtworkUrl("https://lh3.googleusercontent.com/abc=s1200", dataSaver = false, normalSizePx = 544)
        )
        assertNull(NetworkOptimization.optimizeArtworkUrl(null, dataSaver = true))
    }

    @Test
    fun findActiveLyricIndex_binarySearchHandlesBoundaries() {
        assertEquals(-1, PlaybackStability.findActiveLyricIndex(emptyList(), 5000L))
        val lyrics = listOf(
            LyricLine(2000L, "Line 1"),
            LyricLine(5000L, "Line 2"),
            LyricLine(5000L, "Line 2 dup"),
            LyricLine(12000L, "Line 3")
        )
        assertEquals(-1, PlaybackStability.findActiveLyricIndex(lyrics, 1000L))
        assertEquals(0, PlaybackStability.findActiveLyricIndex(lyrics, 2000L))
        assertEquals(0, PlaybackStability.findActiveLyricIndex(lyrics, 4999L))
        assertEquals(2, PlaybackStability.findActiveLyricIndex(lyrics, 5000L))
        assertEquals(2, PlaybackStability.findActiveLyricIndex(lyrics, 11999L))
        assertEquals(3, PlaybackStability.findActiveLyricIndex(lyrics, 30000L))
    }

    @Test
    fun resolveVideoConstraints_capsResolutionAndFrameRatePerQuality() {
        assertEquals(VideoTrackConstraints(1920, 1080, 60), PlaybackStability.resolveVideoConstraints(VideoQuality.HIGH))
        assertEquals(VideoTrackConstraints(1280, 720, 60), PlaybackStability.resolveVideoConstraints(VideoQuality.NORMAL))
        assertEquals(VideoTrackConstraints(854, 480, 30), PlaybackStability.resolveVideoConstraints(VideoQuality.LOW))
    }

    @Test
    fun errorClassifiers_detectCacheCorruptionAndManifestDecoderFallback() {
        assertTrue(PlaybackStability.isCacheInvalidationError(403, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
        assertTrue(PlaybackStability.isCacheInvalidationError(null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, isEofOrTruncated = true))
        assertTrue(PlaybackStability.isCacheInvalidationError(null, PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED))
        assertFalse(PlaybackStability.isCacheInvalidationError(null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT))

        assertTrue(PlaybackStability.isManifestFallbackError(410, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
        assertTrue(PlaybackStability.isManifestFallbackError(null, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED))
        assertTrue(PlaybackStability.isManifestFallbackError(null, PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES))
        assertFalse(PlaybackStability.isManifestFallbackError(503, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
    }

    @Test
    fun sortAddressesPreferringIpv4_placesIpv4AheadOfIpv6() {
        val v6 = InetAddress.getByAddress(ByteArray(16).also { it[0] = 0x20; it[1] = 0x01; it[15] = 0x01 })
        val v4 = InetAddress.getByAddress(byteArrayOf(142.toByte(), 250.toByte(), 1, 1))
        val sorted = NetworkOptimization.sortAddressesPreferringIpv4(listOf(v6, v4))
        assertEquals(listOf(v4, v6), sorted)
    }

    @Test
    fun resolveUserAgentForUrl_matchesClientParamToAuthenticAgent() {
        val fallback = "Mozilla/5.0 Fallback"
        assertTrue(
            PooledOkHttpDataSource.resolveUserAgentForUrl(
                "https://rr1---sn.googlevideo.com/videoplayback?c=IOS&itag=140",
                fallback
            ).contains("com.google.ios.youtube")
        )
        assertTrue(
            PooledOkHttpDataSource.resolveUserAgentForUrl(
                "https://rr1---sn.googlevideo.com/videoplayback?c=ANDROID_VR&itag=251",
                fallback
            ).contains("vr.oculus")
        )
        assertTrue(
            PooledOkHttpDataSource.resolveUserAgentForUrl(
                "https://rr1---sn.googlevideo.com/videoplayback?c=TVHTML5&itag=22",
                fallback
            ).contains("SmartTV")
        )
        assertEquals(
            fallback,
            PooledOkHttpDataSource.resolveUserAgentForUrl(
                "https://rr1---sn.googlevideo.com/videoplayback?c=WEB&itag=251",
                fallback
            )
        )
    }

    @Test
    fun selectBestVideoCandidate_prefersSdrH264WithinQualityCapOverAv1AndHdr() {
        val av1_1080 = YouTubeStreamResolver.VideoCandidate("av1_1080", 1080, "video/mp4", "av01.0.08M.08", 2_200_000L, 30)
        val hdr_1080 = YouTubeStreamResolver.VideoCandidate("hdr_1080", 1080, "video/webm", "vp09.02.10.10", 3_500_000L, 60)
        val h264_1080 = YouTubeStreamResolver.VideoCandidate("h264_1080", 1080, "video/mp4", "avc1.640028", 2_000_000L, 30)
        val h264_2160 = YouTubeStreamResolver.VideoCandidate("h264_4k", 2160, "video/mp4", "avc1.640033", 8_000_000L, 60)
        val h264_720 = YouTubeStreamResolver.VideoCandidate("h264_720", 720, "video/mp4", "avc1.4d401f", 1_100_000L, 30)

        val highPick = YouTubeStreamResolver.selectBestVideoCandidate(
            listOf(av1_1080, hdr_1080, h264_1080, h264_2160, h264_720),
            VideoQuality.HIGH,
            preferCompatH264 = true
        )
        assertEquals("h264_1080", highPick?.item)

        val normalPick = YouTubeStreamResolver.selectBestVideoCandidate(
            listOf(av1_1080, h264_1080, h264_720),
            VideoQuality.NORMAL,
            preferCompatH264 = true
        )
        assertEquals("h264_720", normalPick?.item)
    }

    @Test
    fun parseExpiresAtMs_leavesSafetyMarginBeforeCdnExpiry() {
        val nowMs = 1_700_000_000_000L
        val expireSec = 1_700_003_600L // +1 hour from nowMs
        val expiresAt = YouTubeStreamResolver.parseExpiresAtMs(
            "https://rr1---sn.googlevideo.com/videoplayback?expire=$expireSec&itag=251",
            nowMs = nowMs
        )
        assertEquals(expireSec * 1000L - 60_000L, expiresAt)
    }

    @Test
    fun shouldSkipCrossfadeForTracks_allowsMusicVideosAndFiltersPlaceholderAlbums() {
        // Music videos must be allowed to crossfade with placeholders ("YouTube Video", "5.2M views")
        assertFalse(
            PlaybackStability.shouldSkipCrossfadeForTracks(
                currentMediaId = "vid_1",
                nextMediaId = "vid_2",
                currentAlbum = "YouTube Video",
                nextAlbum = "YouTube Video",
                trackDurationMs = 180_000L,
                repeatMode = Player.REPEAT_MODE_OFF,
                skipSameAlbum = true
            )
        )
        assertFalse(
            PlaybackStability.shouldSkipCrossfadeForTracks(
                currentMediaId = "song_1",
                nextMediaId = "song_2",
                currentAlbum = "Top Result",
                nextAlbum = "Top Result",
                trackDurationMs = 180_000L,
                repeatMode = Player.REPEAT_MODE_OFF,
                skipSameAlbum = true
            )
        )
        assertFalse(
            PlaybackStability.shouldSkipCrossfadeForTracks(
                currentMediaId = "song_1",
                nextMediaId = "song_2",
                currentAlbum = "5.2M views",
                nextAlbum = "5.2M views",
                trackDurationMs = 180_000L,
                repeatMode = Player.REPEAT_MODE_OFF,
                skipSameAlbum = true
            )
        )
        // Real matching album tracks still stay gapless when skipSameAlbum is enabled
        assertTrue(
            PlaybackStability.shouldSkipCrossfadeForTracks(
                currentMediaId = "track_a",
                nextMediaId = "track_b",
                currentAlbum = "After Hours",
                nextAlbum = "After Hours",
                trackDurationMs = 180_000L,
                repeatMode = Player.REPEAT_MODE_OFF,
                skipSameAlbum = true
            )
        )
        assertFalse(
            PlaybackStability.shouldSkipCrossfadeForTracks(
                currentMediaId = "track_a",
                nextMediaId = "track_b",
                currentAlbum = "After Hours",
                nextAlbum = "After Hours",
                trackDurationMs = 180_000L,
                repeatMode = Player.REPEAT_MODE_OFF,
                skipSameAlbum = false
            )
        )
        // Repeat One skips crossfade
        assertTrue(
            PlaybackStability.shouldSkipCrossfadeForTracks(
                currentMediaId = "track_a",
                nextMediaId = "track_a",
                currentAlbum = "Starboy",
                nextAlbum = "Starboy",
                trackDurationMs = 180_000L,
                repeatMode = Player.REPEAT_MODE_ONE,
                skipSameAlbum = false
            )
        )
    }

    @Test
    fun computeCrossfadeMixStep_generatesEqualPowerAndAudibleDjBassSwap() {
        val standardMid = PlaybackStability.computeCrossfadeMixStep(0.5f, djMode = false)
        assertEquals(0.7071f, standardMid.outgoingVolume, 0.02f)
        assertEquals(0.7071f, standardMid.incomingVolume, 0.02f)
        assertNull(standardMid.outgoingLowPassHz)
        assertNull(standardMid.incomingHighPassHz)

        val djStart = PlaybackStability.computeCrossfadeMixStep(0f, djMode = true)
        assertTrue((djStart.outgoingLowPassHz ?: 0f) in 9_400f..9_600f)
        assertTrue((djStart.incomingHighPassHz ?: 0f) in 1_100f..1_200f)

        val djQuarter = PlaybackStability.computeCrossfadeMixStep(0.25f, djMode = true)
        assertTrue("Incoming track should be audibly high-passed at 25%", (djQuarter.incomingHighPassHz ?: 0f) > 500f)
        assertTrue("Incoming track volume should enter noticeably under HPF", djQuarter.incomingVolume > 0.45f)
        assertTrue("Outgoing LPF should already roll off treble smoothly", (djQuarter.outgoingLowPassHz ?: 10_000f) < 3_000f)

        val djMid = PlaybackStability.computeCrossfadeMixStep(0.55f, djMode = true)
        assertTrue("Bass swap should transition incoming HPF toward sub frequencies", (djMid.incomingHighPassHz ?: 999f) < 350f)

        val djEnd = PlaybackStability.computeCrossfadeMixStep(1.0f, djMode = true)
        assertNull("Incoming HPF should open completely near finish", djEnd.incomingHighPassHz)
        assertEquals(1.0f, djEnd.incomingVolume, 0.001f)
        assertEquals(0.0f, djEnd.outgoingVolume, 0.001f)
    }

    @Test
    fun shouldCrossfadeInsteadOfSponsorSkip_protectsTailCrossfadeWindow() {
        assertTrue(
            PlaybackStability.shouldCrossfadeInsteadOfSponsorSkip(
                segmentEndMs = 200_000L,
                segmentStartMs = 188_000L,
                trackDurationMs = 200_000L,
                crossfadeEnabled = true,
                crossfadeMs = 5_000L,
                hasNextTrack = true
            )
        )
        assertFalse(
            PlaybackStability.shouldCrossfadeInsteadOfSponsorSkip(
                segmentEndMs = 20_000L,
                segmentStartMs = 5_000L,
                trackDurationMs = 200_000L,
                crossfadeEnabled = true,
                crossfadeMs = 5_000L,
                hasNextTrack = true
            )
        )
    }

    @Test
    fun appleAutoMixEligibility_allowsMusicAudioAndStrictlyBlocksMusicVideos() {
        assertTrue(
            PlaybackStability.isTrackPairEligibleForAppleAutoMix(
                appleAutoMixEnabled = true,
                isCurrentVideo = false,
                isNextVideo = false,
                currentMediaId = "song_1",
                nextMediaId = "song_2",
                currentAlbum = "Single",
                nextAlbum = "Up Next",
                trackDurationMs = 195_000L,
                repeatMode = Player.REPEAT_MODE_OFF,
                respectSameAlbum = false
            )
        )
        assertFalse(
            PlaybackStability.isTrackPairEligibleForAppleAutoMix(
                appleAutoMixEnabled = false,
                isCurrentVideo = false,
                isNextVideo = false,
                currentMediaId = "song_1",
                nextMediaId = "song_2",
                currentAlbum = null,
                nextAlbum = null,
                trackDurationMs = 195_000L,
                repeatMode = Player.REPEAT_MODE_OFF,
                respectSameAlbum = false
            )
        )
        // Strict video guard: outgoing video -> false
        assertFalse(
            PlaybackStability.isTrackPairEligibleForAppleAutoMix(
                appleAutoMixEnabled = true,
                isCurrentVideo = true,
                isNextVideo = false,
                currentMediaId = "vid_1",
                nextMediaId = "song_2",
                currentAlbum = null,
                nextAlbum = null,
                trackDurationMs = 195_000L,
                repeatMode = Player.REPEAT_MODE_OFF,
                respectSameAlbum = false
            )
        )
        // Strict video guard: incoming video -> false
        assertFalse(
            PlaybackStability.isTrackPairEligibleForAppleAutoMix(
                appleAutoMixEnabled = true,
                isCurrentVideo = false,
                isNextVideo = true,
                currentMediaId = "song_1",
                nextMediaId = "vid_2",
                currentAlbum = null,
                nextAlbum = null,
                trackDurationMs = 195_000L,
                repeatMode = Player.REPEAT_MODE_OFF,
                respectSameAlbum = false
            )
        )

        // Queue-independent source check: single music track is eligible even with no passive queue successor
        assertTrue(
            PlaybackStability.isSourceTrackEligibleForAppleAutoMix(
                appleAutoMixEnabled = true,
                isCurrentVideo = false,
                currentMediaId = "solo_song",
                trackDurationMs = 180_000L,
                repeatMode = Player.REPEAT_MODE_OFF
            )
        )
        assertFalse(
            PlaybackStability.isSourceTrackEligibleForAppleAutoMix(
                appleAutoMixEnabled = true,
                isCurrentVideo = true,
                currentMediaId = "video_song",
                trackDurationMs = 180_000L,
                repeatMode = Player.REPEAT_MODE_OFF
            )
        )
        assertFalse(
            PlaybackStability.isSourceTrackEligibleForAppleAutoMix(
                appleAutoMixEnabled = true,
                isCurrentVideo = false,
                currentMediaId = "solo_song",
                trackDurationMs = 180_000L,
                repeatMode = Player.REPEAT_MODE_ONE
            )
        )
    }

    @Test
    fun chunkedRangeHelpers_targetOnlyUnboundedProgressiveGoogleVideoRequests() {
        val progressiveAudio = "https://rr1---sn-abcd.googlevideo.com/videoplayback?itag=251&c=ANDROID_VR"
        val hlsManifest = "https://manifest.googlevideo.com/api/manifest/hls_variant/playlist/index.m3u8"
        val nonGoogle = "https://example.com/audio.mp3"

        assertTrue(
            PooledOkHttpDataSource.shouldUseChunkedRange(
                url = progressiveAudio,
                httpMethod = androidx.media3.datasource.DataSpec.HTTP_METHOD_GET,
                length = androidx.media3.common.C.LENGTH_UNSET.toLong()
            )
        )
        assertFalse(
            PooledOkHttpDataSource.shouldUseChunkedRange(
                url = progressiveAudio,
                httpMethod = androidx.media3.datasource.DataSpec.HTTP_METHOD_GET,
                length = 512L * 1024L
            )
        )
        assertFalse(
            PooledOkHttpDataSource.shouldUseChunkedRange(
                url = hlsManifest,
                httpMethod = androidx.media3.datasource.DataSpec.HTTP_METHOD_GET,
                length = androidx.media3.common.C.LENGTH_UNSET.toLong()
            )
        )
        assertFalse(
            PooledOkHttpDataSource.shouldUseChunkedRange(
                url = nonGoogle,
                httpMethod = androidx.media3.datasource.DataSpec.HTTP_METHOD_GET,
                length = androidx.media3.common.C.LENGTH_UNSET.toLong()
            )
        )
        assertEquals(
            5_242_880L,
            PooledOkHttpDataSource.parseContentRangeTotalBytes("bytes 0-2097151/5242880")
        )
        assertEquals(
            androidx.media3.common.C.LENGTH_UNSET.toLong(),
            PooledOkHttpDataSource.parseContentRangeTotalBytes("bytes 0-2097151/*")
        )
        assertEquals(
            androidx.media3.common.C.LENGTH_UNSET.toLong(),
            PooledOkHttpDataSource.parseContentRangeTotalBytes(null)
        )
    }

    @Test
    fun audioDiskCacheKey_scopesByQualityAndItagAndPreventsPrefixCollisions() {
        val opusKey = PlaybackStability.audioDiskCacheKey("abc123", AudioQuality.HIGH, itag = 251)
        val aacKey = PlaybackStability.audioDiskCacheKey("abc123", AudioQuality.HIGH, itag = 140)
        val unknownItagKey = PlaybackStability.audioDiskCacheKey("abc123", AudioQuality.HIGH, itag = null)

        assertEquals("yt_abc123_high_i251", opusKey)
        assertEquals("yt_abc123_high_i140", aacKey)
        assertEquals("yt_abc123_high_u", unknownItagKey)

        // Only strictly itag-scoped keys qualify for online zero-network instant cache hits
        assertTrue(PlaybackStability.isItagScopedCacheKeyForTrack(opusKey, "abc123", AudioQuality.HIGH))
        assertTrue(PlaybackStability.isItagScopedCacheKeyForTrack(aacKey, "abc123", AudioQuality.HIGH))
        assertFalse(PlaybackStability.isItagScopedCacheKeyForTrack(unknownItagKey, "abc123", AudioQuality.HIGH))
        assertFalse(PlaybackStability.isItagScopedCacheKeyForTrack("yt_abc123", "abc123", AudioQuality.HIGH))
        assertFalse(PlaybackStability.isItagScopedCacheKeyForTrack(opusKey, "abc123", AudioQuality.LOW))

        // Prefix collision safety ("abc" must never match "abc123")
        assertTrue(PlaybackStability.matchesTrackCacheKey("yt_abc123_high_i251", "abc123"))
        assertTrue(PlaybackStability.matchesTrackCacheKey("yt_abc123", "abc123"))
        assertFalse(PlaybackStability.matchesTrackCacheKey("yt_abc123_high_i251", "abc"))
        assertFalse(PlaybackStability.matchesTrackCacheKey("yt_abc123", "abc"))
        assertFalse(PlaybackStability.matchesTrackCacheKey("yt_other_abc123", "abc123"))
    }

    @Test
    fun isDiskCacheCorruptionError_preservesCachedBytesOnExpiredUrlsAndTransientIo() {
        // Real container/cache corruption -> delete cached resource
        assertTrue(PlaybackStability.isDiskCacheCorruptionError(416, PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE))
        assertTrue(PlaybackStability.isDiskCacheCorruptionError(null, PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED))
        assertTrue(PlaybackStability.isDiskCacheCorruptionError(null, PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED))
        assertTrue(PlaybackStability.isDiskCacheCorruptionError(null, PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE))

        // Expired CDN URLs and transient IO/timeouts -> refresh URL only, DO NOT wipe disk cache
        assertFalse(PlaybackStability.isDiskCacheCorruptionError(403, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
        assertFalse(PlaybackStability.isDiskCacheCorruptionError(404, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
        assertFalse(PlaybackStability.isDiskCacheCorruptionError(410, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
        assertFalse(PlaybackStability.isDiskCacheCorruptionError(null, PlaybackException.ERROR_CODE_IO_UNSPECIFIED))
        assertFalse(PlaybackStability.isDiskCacheCorruptionError(null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT))
    }

    @Test
    fun albumContinuity_blocksAppleAutoMixOnSameRealAlbumOnly() {
        assertTrue(PlaybackStability.isSameAlbumPair("t1", "t2", "Hurry Up Tomorrow", "Hurry Up Tomorrow"))
        assertFalse(PlaybackStability.isSameAlbumPair("t1", "t1", "Hurry Up Tomorrow", "Hurry Up Tomorrow"))
        assertFalse(PlaybackStability.isSameAlbumPair("t1", "t2", "Hurry Up Tomorrow", "After Hours"))
        assertFalse(PlaybackStability.isSameAlbumPair("t1", "t2", "YouTube Video", "YouTube Video"))
        assertFalse(PlaybackStability.isSameAlbumPair("t1", "t2", "Cached", "Cached"))

        // When next track is on the same album, AutoMix must yield to gapless album playback
        assertFalse(
            PlaybackStability.isSourceTrackEligibleForAppleAutoMix(
                appleAutoMixEnabled = true,
                isCurrentVideo = false,
                currentMediaId = "t1",
                trackDurationMs = 210_000L,
                repeatMode = Player.REPEAT_MODE_OFF,
                isSameAlbumNextTrack = true
            )
        )
        assertTrue(
            PlaybackStability.isSourceTrackEligibleForAppleAutoMix(
                appleAutoMixEnabled = true,
                isCurrentVideo = false,
                currentMediaId = "t1",
                trackDurationMs = 210_000L,
                repeatMode = Player.REPEAT_MODE_OFF,
                isSameAlbumNextTrack = false
            )
        )
    }

    @Test
    fun shouldAllowBoundedRangeRetry_coversBoundedGoogleVideoRequestsOnly() {
        val progressiveAudio = "https://rr1---sn-abcd.googlevideo.com/videoplayback?itag=251&c=ANDROID_VR"
        val hlsManifest = "https://manifest.googlevideo.com/api/manifest/hls_variant/playlist/index.m3u8"
        assertTrue(
            PooledOkHttpDataSource.shouldAllowBoundedRangeRetry(
                url = progressiveAudio,
                httpMethod = androidx.media3.datasource.DataSpec.HTTP_METHOD_GET,
                length = 512L * 1024L
            )
        )
        assertFalse(
            PooledOkHttpDataSource.shouldAllowBoundedRangeRetry(
                url = progressiveAudio,
                httpMethod = androidx.media3.datasource.DataSpec.HTTP_METHOD_GET,
                length = androidx.media3.common.C.LENGTH_UNSET.toLong()
            )
        )
        assertFalse(
            PooledOkHttpDataSource.shouldAllowBoundedRangeRetry(
                url = hlsManifest,
                httpMethod = androidx.media3.datasource.DataSpec.HTTP_METHOD_GET,
                length = 512L * 1024L
            )
        )
    }

    @Test
    fun cachedSongsVerification_extractsIdsAndRequiresCompleteValidAudio() {
        assertEquals("abc123", PlaybackStability.extractItagScopedVideoId("yt_abc123_high_i251"))
        assertEquals("abc_def-9", PlaybackStability.extractItagScopedVideoId("yt_abc_def-9_high_aac_i140"))
        assertEquals("xyz", PlaybackStability.extractItagScopedVideoId("yt_xyz_normal_i250"))
        assertEquals("xyz", PlaybackStability.extractItagScopedVideoId("yt_xyz_low_i249"))
        assertNull(PlaybackStability.extractItagScopedVideoId("yt_abc123"))
        assertNull(PlaybackStability.extractItagScopedVideoId("yt_abc123_high_u"))
        assertNull(PlaybackStability.extractItagScopedVideoId("ytvideo_abc123"))
        assertNull(PlaybackStability.extractItagScopedVideoId("abc123"))

        assertTrue(PlaybackStability.isItagScopedCacheKeyForAnyQuality("yt_abc123_high_aac_i140", "abc123"))
        assertTrue(PlaybackStability.isItagScopedCacheKeyForAnyQuality("yt_abc123_low_i249", "abc123"))
        assertFalse(PlaybackStability.isItagScopedCacheKeyForAnyQuality("yt_abc123_high_i251", "abc"))
        assertFalse(PlaybackStability.isItagScopedCacheKeyForAnyQuality("yt_abc123", "abc123"))

        // Reject 0-byte, tiny error stubs (<128 KB), and partial pre-cached tracks (e.g. 512 KB of 3 MB)
        assertFalse(PlaybackStability.isKeyValidForCachedListing(cachedBytes = 0L, contentLength = 3_000_000L))
        assertFalse(PlaybackStability.isKeyValidForCachedListing(cachedBytes = 10_000L, contentLength = 10_000L))
        assertFalse(PlaybackStability.isKeyValidForCachedListing(cachedBytes = 512L * 1024L, contentLength = 3_000_000L))
        assertFalse(PlaybackStability.isKeyValidForCachedListing(cachedBytes = 2_999_999L, contentLength = 3_000_000L))
        assertFalse(PlaybackStability.isKeyValidForCachedListing(cachedBytes = 500_000L, contentLength = -1L))

        // Accept only complete real audio files (>=128 KB with cachedBytes >= contentLength)
        assertTrue(PlaybackStability.isKeyValidForCachedListing(cachedBytes = 3_000_000L, contentLength = 3_000_000L))
        assertTrue(PlaybackStability.isKeyValidForCachedListing(cachedBytes = 128L * 1024L, contentLength = 128L * 1024L))
    }
}
