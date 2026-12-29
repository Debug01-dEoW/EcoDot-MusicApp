package com.example.ecodot.playback

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.CompositeMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ForwardingTimeline
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.*
import com.example.ecodot.R
import com.example.ecodot.data.local.database.EcoDotDatabase
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.remote.EcoDotHttp
import com.example.ecodot.data.remote.LyricsRepository
import com.example.ecodot.data.remote.NetworkOptimization
import com.example.ecodot.data.remote.ResolvedStreamSpec
import com.example.ecodot.data.remote.StreamContainer
import com.example.ecodot.data.remote.YouTubeStreamResolver
import com.example.ecodot.data.repository.MusicRepository
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.*
import android.os.Environment
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

import org.koin.android.ext.android.inject

class EcoDotSessionService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var effectManager: AudioEffectManager? = null
    private val repository: MusicRepository by inject()
    private val prefsManager: com.example.ecodot.data.local.prefs.UserPreferencesManager by inject()
    private val getSponsorSegmentsUseCase: com.example.ecodot.domain.usecase.GetSponsorSegmentsUseCase by inject()

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(
        Dispatchers.Main + serviceJob +
        CoroutineExceptionHandler { _, e ->
            Log.e(TAG, "Coroutine error: ${e.message}", e)
        }
    )

    private var activePlayerIndex = 0
    private val players = arrayOfNulls<ExoPlayer>(2)
    private val deckWrappers = arrayOfNulls<SessionDeckPlayer>(2)
    @Volatile
    private var attachedVideoSurface: android.view.Surface? = null
    private val filterProcessors = arrayOfNulls<CrossfadeFilterAudioProcessor>(2)
    private val dspProcessors = arrayOfNulls<StudioAudioDspProcessor>(2)
    private var crossfadeMonitorJob: Job? = null
    private var crossfadeJob: Job? = null
    private var stagingJob: Job? = null
    private var stagedDeckIndex: Int? = null
    private var stagedTargetMediaId: String? = null
    private var stagedAutoMixSourceMediaId: String? = null
    @Volatile
    private var stagedAutoMixMediaItem: MediaItem? = null
    private val recentAutoMixIds = ArrayDeque<String>()
    private val preFetchedAutoMixTracks = ConcurrentHashMap<String, List<Track>>()
    private val autoMixPrefetchJobs = ConcurrentHashMap<String, Job>()
    @Volatile
    private var stagedIncomingAnalysis: AutoMixAudioAnalysis? = null
    private var activeCrossfadeIncomingId: String? = null
    private var activeCrossfadeOutgoingId: String? = null
    private var activeCrossfadeOutgoingArtUrl: String? = null
    private var activeCrossfadeIncomingArtUrl: String? = null
    @Volatile
    private var isCrossfading = false
    @Volatile
    private var isAutoMixTransitionActive = false
    @Volatile
    private var isAutoMixBeatMatched = false
    @Volatile
    private var activeAutoMixBpm = 0f

    private val musicAudioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()
    }

    // ── SponsorBlock State ──
    private var sponsorBlockJob: Job? = null
    private var currentSponsorSegments: List<com.example.ecodot.domain.model.SponsorSegment> = emptyList()
    private var lastSkippedSegmentStart: Long? = null

    // ── URL Cache: Prevents runBlocking from hitting network on every buffer refill ──
    private data class CachedUrl(val spec: ResolvedStreamSpec, val timestamp: Long, val expiresAtMs: Long) {
        val url: String get() = spec.url
        fun isValid(nowMs: Long, ttlMs: Long): Boolean =
            nowMs < minOf(expiresAtMs, timestamp + ttlMs)
    }
    private val urlCache = ConcurrentHashMap<String, CachedUrl>()
    private val URL_CACHE_TTL_MS = 1_500_000L // 25 minutes upper bound; also capped by CDN expire=

    // ── Resilience, Pre-Cache Coordination & Endless Radio State ──
    private val lyricsRepository by lazy { LyricsRepository() }
    private val inFlightPreCacheJobs = ConcurrentHashMap<String, Job>()
    @OptIn(UnstableApi::class)
    private val inFlightCacheWriters = ConcurrentHashMap<String, androidx.media3.datasource.cache.CacheWriter>()
    private val sameTrackRetryCounts = ConcurrentHashMap<String, Int>()
    private val preferDirectFallbackIds = ConcurrentHashMap.newKeySet<String>()
    private val failedClientsByMediaId = ConcurrentHashMap<String, MutableSet<String>>()
    private val disableManifestsForVideoIds = ConcurrentHashMap.newKeySet<String>()
    private val trackSelectors = arrayOfNulls<androidx.media3.exoplayer.trackselection.DefaultTrackSelector>(2)
    @Volatile private var currentTrackReadyAtMs = 0L
    private var recoveryJob: Job? = null
    private var serviceEndlessJob: Job? = null
    @Volatile private var consecutiveTrackFailures = 0
    @Volatile private var pendingResumeOnNetworkRestore = false
    @Volatile private var pendingResumePositionMs = 0L
    @Volatile private var isNetworkConnected = true
    @Volatile private var isScreenInteractive = true
    private var wifiLock: WifiManager.WifiLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private lateinit var pooledHttpFactory: PooledOkHttpDataSource.Factory
    private lateinit var baseVideoDataSourceFactory: DefaultDataSource.Factory
    private lateinit var videoLoadErrorPolicy: LoadErrorHandlingPolicy
    private lateinit var hlsVideoSourceFactory: HlsMediaSource.Factory
    private lateinit var dashVideoSourceFactory: DashMediaSource.Factory
    private lateinit var progressiveVideoSourceFactory: ProgressiveMediaSource.Factory

    // ── Sleep Timer State ──
    private var sleepTimerJob: Job? = null
    private var isSleepTimerAtEndOfTrack = false

    // ── Homescreen Widget Progress Ticker ──
    private var widgetTickerJob: Job? = null

    // ── Synced Lyrics Notification Updater State ──
    private var currentPlayingTrackId: String? = null
    private var originalArtistName: String = ""
    private var originalTitle: String = ""
    private var lyricsLoadJob: Job? = null
    private var lyricsUpdaterJob: Job? = null
    @Volatile private var currentLyricsList: List<com.example.ecodot.ui.viewmodel.LyricLine> = emptyList()
    private var lastLyricLineText: String = ""
    private var lastNotificationLyricUpdateMs: Long = 0L

    companion object {
        private const val TAG = "EcoDotSessionService"
        @Volatile var activeInstance: EcoDotSessionService? = null
        private val LRC_TIME_REGEX = Regex("\\[(\\d+):(\\d{2})(?:[.:](\\d{2,3}))?\\]")

        const val ACTION_TOGGLE_LIKE     = "ACTION_TOGGLE_LIKE"
        const val ACTION_TOGGLE_SHUFFLE  = "ACTION_TOGGLE_SHUFFLE"
        const val ACTION_CYCLE_REPEAT    = "ACTION_CYCLE_REPEAT"
        const val ACTION_FORWARD_10      = "ACTION_FORWARD_10"
        const val ACTION_SET_EQ_BAND     = "SET_EQ_BAND"
        const val ACTION_SET_EQ_PREAMP   = "SET_EQ_PREAMP"
        const val ACTION_SET_EQ_Q        = "SET_EQ_Q"
        const val ACTION_SET_VIRTUALIZER = "SET_VIRTUALIZER"
        const val ACTION_SET_BASS_BOOST  = "SET_BASS_BOOST"
        const val ACTION_SET_EQ_ENABLED  = "SET_EQ_ENABLED"
        const val ACTION_SET_SKIP_SILENCE = "SET_SKIP_SILENCE"
        const val ACTION_SET_NORMALIZE_VOLUME = "SET_NORMALIZE_VOLUME"
        const val ACTION_SET_PLAYBACK_PARAMETERS = "SET_PLAYBACK_PARAMETERS"
        const val ACTION_REFRESH_SPONSOR_SEGMENTS = "REFRESH_SPONSOR_SEGMENTS"
        const val ACTION_CLEAR_URL_CACHE = "CLEAR_URL_CACHE"
        const val ACTION_UPDATE_QUEUE    = "UPDATE_QUEUE"
        const val ACTION_UPDATE_INDEX    = "UPDATE_INDEX"
        const val ACTION_INVALIDATE_STAGED_NEXT = "INVALIDATE_STAGED_NEXT"
        const val ACTION_UPDATE_CROSSFADE_SETTINGS = "UPDATE_CROSSFADE_SETTINGS"
        const val ACTION_SET_SLEEP_TIMER = "SET_SLEEP_TIMER"
        const val ACTION_CANCEL_SLEEP_TIMER = "CANCEL_SLEEP_TIMER"
        const val EXTRA_BYPASS_DISK_CACHE = "ecodot_bypass_disk_cache"
        const val EXTRA_IS_CROSSFADING = "is_crossfading"
        const val EXTRA_CROSSFADE_DURATION_MS = "crossfade_duration_ms"
        const val EXTRA_IS_AUTOMIX = "is_automix"
        const val EXTRA_IS_AUTOMIX_BEAT_MATCHED = "is_automix_beat_matched"
        const val EXTRA_AUTOMIX_BPM = "automix_bpm"
        const val EXTRA_CROSSFADE_OUTGOING_ID = "crossfade_outgoing_id"
        const val EXTRA_CROSSFADE_INCOMING_ID = "crossfade_incoming_id"
        const val EXTRA_CROSSFADE_OUTGOING_ART = "crossfade_outgoing_art"
        const val EXTRA_CROSSFADE_INCOMING_ART = "crossfade_incoming_art"
        const val EXTRA_STREAM_BITRATE_BPS = "stream_bitrate_bps"
        const val EXTRA_STREAM_SAMPLE_RATE_HZ = "stream_sample_rate_hz"
        const val EXTRA_STREAM_MIME_TYPE = "stream_mime_type"
        const val EXTRA_STREAM_CODECS = "stream_codecs"
    }

    @Volatile private var lastCrossfadeDurationMs: Long = 0L
    @Volatile private var lastStreamBitrateBps: Int = 0
    @Volatile private var lastStreamSampleRateHz: Int = 0
    @Volatile private var lastStreamMimeType: String? = null
    @Volatile private var lastStreamCodecs: String? = null

    override fun onCreate() {
        com.example.ecodot.EcoDotApplication.ensureKoinStarted(applicationContext)
        super.onCreate()
        activeInstance = this

        val streamUserAgent =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36"
        pooledHttpFactory = PooledOkHttpDataSource.Factory(
            callFactory = EcoDotHttp.getStreamingClient(this),
            userAgent = streamUserAgent
        )

        initWifiAndNetworkMonitors()

        val baseDataSourceFactory = DefaultDataSource.Factory(this, pooledHttpFactory)
        baseVideoDataSourceFactory = baseDataSourceFactory

        @OptIn(UnstableApi::class)
        val smartLoadErrorPolicy = object : DefaultLoadErrorHandlingPolicy(4) {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val exc = loadErrorInfo.exception
                val httpCode = extractHttpResponseCode(exc)
                val hasEof = hasCauseInChain<EOFException>(exc)
                val isParseError = hasCauseInChain<androidx.media3.common.ParserException>(exc)
                val uriStr = loadErrorInfo.loadEventInfo.uri.toString()

                if (httpCode in setOf(403, 404, 410, 416) || hasEof || isParseError) {
                    val matchedSpec = YouTubeStreamResolver.getResolvedSpecByUrl(uriStr)
                    if (matchedSpec != null) {
                        failedClientsByMediaId
                            .getOrPut(matchedSpec.videoId) { ConcurrentHashMap.newKeySet() }
                            .add(matchedSpec.sourceClient)
                        evictUrlCacheFor(matchedSpec.videoId)
                        if (matchedSpec.isVideo && isParseError) {
                            disableManifestsForVideoIds.add(matchedSpec.videoId)
                        }
                    } else if (uriStr.startsWith("yt://") || uriStr.startsWith("ytvideo://")) {
                        val parsedUri = android.net.Uri.parse(uriStr)
                        val vid = parsedUri.host
                        if (!vid.isNullOrBlank()) {
                            val isVid = parsedUri.scheme.equals("ytvideo", ignoreCase = true)
                            YouTubeStreamResolver.getResolvedSpec(vid, isVid)?.let { spec ->
                                failedClientsByMediaId
                                    .getOrPut(vid) { ConcurrentHashMap.newKeySet() }
                                    .add(spec.sourceClient)
                            }
                            evictUrlCacheFor(vid)
                        }
                    }
                    // For direct remote HTTP 403/410/404, surface fast to onPlayerError so we switch client instead of hammering a blocked CDN URL.
                    if (httpCode in setOf(403, 404, 410, 416) && !uriStr.startsWith("yt")) {
                        return C.TIME_UNSET
                    }
                }
                if (isParseError) {
                    return C.TIME_UNSET
                }
                // After 1 quick retry on mid-stream EOF, surface fast to handleActivePlayerError to switch client/URL.
                if (hasEof && loadErrorInfo.errorCount >= 2) {
                    return C.TIME_UNSET
                }
                return minOf(350L * loadErrorInfo.errorCount, 1200L)
            }
        }
        videoLoadErrorPolicy = smartLoadErrorPolicy

        @OptIn(UnstableApi::class)
        val appCache = CacheManager.getCache(this)

        @OptIn(UnstableApi::class)
        val smartAudioDataSourceFactory = DataSource.Factory {
            SmartAudioDataSource(
                cache = appCache,
                localDataSourceFactory = baseDataSourceFactory,
                httpFactory = pooledHttpFactory,
                enableCache = true
            )
        }

        @OptIn(UnstableApi::class)
        val noCacheAudioDataSourceFactory = DataSource.Factory {
            SmartAudioDataSource(
                cache = appCache,
                localDataSourceFactory = baseDataSourceFactory,
                httpFactory = pooledHttpFactory,
                enableCache = false
            )
        }

        @OptIn(UnstableApi::class)
        val defaultAudioMediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(smartAudioDataSourceFactory)
            .setLoadErrorHandlingPolicy(smartLoadErrorPolicy)

        @OptIn(UnstableApi::class)
        val noCacheAudioMediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(noCacheAudioDataSourceFactory)
            .setLoadErrorHandlingPolicy(smartLoadErrorPolicy)

        hlsVideoSourceFactory = HlsMediaSource.Factory(baseDataSourceFactory)
            .setLoadErrorHandlingPolicy(smartLoadErrorPolicy)
            .setAllowChunklessPreparation(true)
        dashVideoSourceFactory = DashMediaSource.Factory(baseDataSourceFactory)
            .setLoadErrorHandlingPolicy(smartLoadErrorPolicy)
        progressiveVideoSourceFactory = ProgressiveMediaSource.Factory(baseDataSourceFactory)
            .setLoadErrorHandlingPolicy(smartLoadErrorPolicy)

        @OptIn(UnstableApi::class)
        val mediaSourceFactory: MediaSourceFactory = object : MediaSourceFactory {
            override fun setDrmSessionManagerProvider(
                drmSessionManagerProvider: androidx.media3.exoplayer.drm.DrmSessionManagerProvider
            ): MediaSource.Factory {
                defaultAudioMediaSourceFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
                noCacheAudioMediaSourceFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
                return this
            }

            override fun setLoadErrorHandlingPolicy(
                loadErrorHandlingPolicy: LoadErrorHandlingPolicy
            ): MediaSource.Factory {
                defaultAudioMediaSourceFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                noCacheAudioMediaSourceFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                return this
            }

            override fun getSupportedTypes(): IntArray = defaultAudioMediaSourceFactory.supportedTypes

            override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                val uri = mediaItem.localConfiguration?.uri
                val bypassCache = mediaItem.mediaMetadata.extras?.getBoolean(EXTRA_BYPASS_DISK_CACHE, false) == true
                return when {
                    uri?.scheme.equals("ytvideo-local", ignoreCase = true) && !uri?.host.isNullOrBlank() -> {
                        val vid = uri!!.host!!
                        val videoFile = EcoDotDownloadService.findPairedVideoFile(this@EcoDotSessionService, vid)
                            ?: EcoDotDownloadService.findDownloadedVideoFile(this@EcoDotSessionService, vid)
                        val audioFile = EcoDotDownloadService.findDownloadedAudioOnlyFile(this@EcoDotSessionService, vid)
                        when {
                            videoFile != null && audioFile != null -> {
                                val vSrc = noCacheAudioMediaSourceFactory.createMediaSource(
                                    MediaItem.fromUri(android.net.Uri.fromFile(videoFile))
                                )
                                val aSrc = noCacheAudioMediaSourceFactory.createMediaSource(
                                    MediaItem.fromUri(android.net.Uri.fromFile(audioFile))
                                )
                                MergingMediaSource(false, true, vSrc, aSrc)
                            }
                            videoFile != null -> noCacheAudioMediaSourceFactory.createMediaSource(
                                MediaItem.fromUri(android.net.Uri.fromFile(videoFile))
                            )
                            audioFile != null -> noCacheAudioMediaSourceFactory.createMediaSource(
                                MediaItem.fromUri(android.net.Uri.fromFile(audioFile))
                            )
                            else -> DeferredYouTubeVideoMediaSource(
                                mediaItem.buildUpon().setUri("ytvideo://$vid").build()
                            )
                        }
                    }
                    uri?.scheme.equals("ytvideo", ignoreCase = true) && !uri?.host.isNullOrBlank() -> {
                        DeferredYouTubeVideoMediaSource(mediaItem)
                    }
                    bypassCache -> {
                        noCacheAudioMediaSourceFactory.createMediaSource(mediaItem)
                    }
                    else -> {
                        defaultAudioMediaSourceFactory.createMediaSource(mediaItem)
                    }
                }
            }
        }

        val sharedSessionId = C.generateAudioSessionIdV21(this)
        val fp0 = CrossfadeFilterAudioProcessor().apply { setTelemetryPrimary(true) }
        val fp1 = CrossfadeFilterAudioProcessor().apply { setTelemetryPrimary(false) }
        val dsp0 = StudioAudioDspProcessor()
        val dsp1 = StudioAudioDspProcessor()
        filterProcessors[0] = fp0
        filterProcessors[1] = fp1
        dspProcessors[0] = dsp0
        dspProcessors[1] = dsp1
        players[0] = buildPlayer(mediaSourceFactory, sharedSessionId, fp0, dsp0, handleAudioFocus = false, deckIndex = 0)
        players[1] = buildPlayer(mediaSourceFactory, sharedSessionId, fp1, dsp1, handleAudioFocus = false, deckIndex = 1)
        deckWrappers[0] = SessionDeckPlayer(players[0]!!, deckIndex = 0)
        deckWrappers[1] = SessionDeckPlayer(players[1]!!, deckIndex = 1)

        effectManager = AudioEffectManager(this, players[0]!!.audioSessionId).apply {
            attachDspProcessors(listOf(dsp0, dsp1))
            setEnabled(prefsManager.equalizerEnabled)
            setNormalizeVolume(prefsManager.normalizeVolume)
            setPreampDb(prefsManager.eqPreampDb)
            setVirtualizerStrength(prefsManager.virtualizerStrength.toShort())
            setBassBoostStrength(prefsManager.bassBoostStrength.toShort())
            val bandCount = AudioEffectManager.deviceEqSpec.value.bandCount
            val savedRaw = prefsManager.customEqBandsRaw
            if (savedRaw.isNotBlank()) {
                val restored = com.example.ecodot.domain.model.decodeEqBands(savedRaw, bandCount)
                restored.forEach { (idx, level) ->
                    setBandLevel(idx.toShort(), level.toShort())
                }
            } else {
                val allPresets = com.example.ecodot.domain.model.DEFAULT_EQ_PRESETS +
                    com.example.ecodot.domain.model.decodeCustomEqPresets(prefsManager.customEqPresetsRaw)
                val savedPreset = allPresets.find { it.name == prefsManager.selectedEqPreset }
                savedPreset?.bands?.forEachIndexed { idx, level ->
                    setBandLevel(idx.toShort(), level.toShort())
                }
            }
        }

        setMediaNotificationProvider(
            androidx.media3.session.DefaultMediaNotificationProvider.Builder(this)
                .build()
                .apply {
                    setSmallIcon(com.example.ecodot.R.drawable.ic_ecodot_notification)
                }
        )

        mediaSession = MediaSession.Builder(this, deckWrappers[0]!!)
            .setCallback(CommandCallback())
            .setBitmapLoader(CoilBitmapLoader(this, serviceScope, prefsManager))
            .build()

        // Always keep ExoPlayer global shuffle disabled; queue shuffling is scoped per active queue
        players[0]?.apply {
            shuffleModeEnabled = false
            repeatMode = prefsManager.repeatMode
        }

        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = powerManager?.isInteractive ?: true

        updateNotification()
        startCrossfadeMonitor()

        val filter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_SCREEN_OFF)
            addAction(android.content.Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(screenStateReceiver, filter)
    }

    @OptIn(UnstableApi::class)
    private inner class DeferredYouTubeVideoMediaSource(
        initialMediaItem: MediaItem
    ) : CompositeMediaSource<Int>() {

        @Volatile
        private var currentMediaItem: MediaItem = initialMediaItem
        @Volatile
        private var released = false
        @Volatile
        private var childSource: MediaSource? = null
        @Volatile
        private var prepareException: IOException? = null
        private var resolveJob: Job? = null

        override fun getMediaItem(): MediaItem = currentMediaItem

        override fun canUpdateMediaItem(mediaItem: MediaItem): Boolean = true

        override fun updateMediaItem(mediaItem: MediaItem) {
            currentMediaItem = mediaItem
        }

        override fun prepareSourceInternal(mediaTransferListener: TransferListener?) {
            super.prepareSourceInternal(mediaTransferListener)
            released = false
            prepareException = null
            val playbackHandler = androidx.media3.common.util.Util.createHandlerForCurrentLooper()
            val videoId = currentMediaItem.localConfiguration?.uri?.host
                ?: currentMediaItem.mediaId
            if (videoId.isBlank()) {
                prepareException = IOException("Missing YouTube video ID")
                return
            }

            resolveJob?.cancel()
            resolveJob = serviceScope.launch(Dispatchers.IO) {
                if (prefsManager.offlineMode) {
                    prepareException = IOException("Offline mode enabled; video playback unavailable")
                    return@launch
                }

                val activeQuality = NetworkOptimization.resolveEffectiveAudioQuality(
                    prefsManager.audioQuality,
                    prefsManager.dataSaver
                )
                val videoQuality = prefsManager.videoQuality
                val allowManifests = videoId !in disableManifestsForVideoIds
                val cacheKey = "${videoId}_true_${videoQuality.name}"
                val nowMs = System.currentTimeMillis()
                val cached = urlCache[cacheKey]
                val reusableCachedSpec = cached?.takeIf {
                    it.isValid(nowMs, URL_CACHE_TTL_MS) &&
                        (allowManifests || it.spec.container !in setOf(StreamContainer.HLS, StreamContainer.DASH))
                }?.spec

                val preferDirect = prefsManager.dataSaver || preferDirectFallbackIds.contains(videoId)
                val excludedClients = failedClientsByMediaId[videoId]?.toSet().orEmpty()

                val spec = reusableCachedSpec ?: withTimeoutOrNull(18_000L) {
                    repository.resolveYouTubeStreamSpec(
                        videoId = videoId,
                        quality = activeQuality,
                        videoQuality = videoQuality,
                        isVideo = true,
                        preferDirectFirst = preferDirect,
                        excludeClients = excludedClients,
                        allowManifests = allowManifests,
                        preferCompatH264 = true
                    )
                }

                if (released || !isActive) return@launch

                if (spec == null) {
                    prepareException = IOException("Could not resolve playable video stream for $videoId")
                    return@launch
                }

                val resolvedNow = System.currentTimeMillis()
                urlCache[cacheKey] = CachedUrl(spec, resolvedNow, spec.expiresAtMs)
                YouTubeStreamResolver.putResolvedSpec(spec)

                playbackHandler.post {
                    if (released) return@post
                    applyVideoQualityTrackConstraints(videoQuality)
                    val builtChild: MediaSource = when (spec.container) {
                        StreamContainer.HLS -> hlsVideoSourceFactory.createMediaSource(
                            MediaItem.Builder()
                                .setUri(spec.url)
                                .setMimeType(MimeTypes.APPLICATION_M3U8)
                                .build()
                        )
                        StreamContainer.DASH -> dashVideoSourceFactory.createMediaSource(
                            MediaItem.Builder()
                                .setUri(spec.url)
                                .setMimeType(MimeTypes.APPLICATION_MPD)
                                .build()
                        )
                        StreamContainer.MERGED_ADAPTIVE -> {
                            val vSource = progressiveVideoSourceFactory.createMediaSource(
                                MediaItem.Builder().setUri(spec.url).build()
                            )
                            val pairedAudioUrl = spec.audioUrl
                            if (!pairedAudioUrl.isNullOrBlank()) {
                                val aSource = progressiveVideoSourceFactory.createMediaSource(
                                    MediaItem.Builder().setUri(pairedAudioUrl).build()
                                )
                                MergingMediaSource(false, true, vSource, aSource)
                            } else {
                                vSource
                            }
                        }
                        StreamContainer.PROGRESSIVE -> progressiveVideoSourceFactory.createMediaSource(
                            MediaItem.Builder().setUri(spec.url).build()
                        )
                    }
                    childSource = builtChild
                    prepareChildSource(0, builtChild)
                }
            }
        }

        override fun maybeThrowSourceInfoRefreshError() {
            prepareException?.let { throw it }
            super.maybeThrowSourceInfoRefreshError()
        }

        override fun onChildSourceInfoRefreshed(
            childSourceId: Int,
            mediaSource: MediaSource,
            newTimeline: Timeline
        ) {
            val outerItem = currentMediaItem
            val wrapped = object : ForwardingTimeline(newTimeline) {
                override fun getWindow(
                    windowIndex: Int,
                    window: Window,
                    defaultPositionProjectionUs: Long
                ): Window {
                    super.getWindow(windowIndex, window, defaultPositionProjectionUs)
                    window.mediaItem = outerItem
                    return window
                }
            }
            refreshSourceInfo(wrapped)
        }

        override fun createPeriod(
            id: MediaSource.MediaPeriodId,
            allocator: Allocator,
            startPositionUs: Long
        ): MediaPeriod {
            return checkNotNull(childSource).createPeriod(id, allocator, startPositionUs)
        }

        override fun releasePeriod(mediaPeriod: MediaPeriod) {
            childSource?.releasePeriod(mediaPeriod)
        }

        override fun releaseSourceInternal() {
            released = true
            resolveJob?.cancel()
            resolveJob = null
            childSource = null
            prepareException = null
            super.releaseSourceInternal()
        }
    }

    @OptIn(UnstableApi::class)
    private fun applyVideoQualityTrackConstraints(videoQuality: com.example.ecodot.data.local.prefs.VideoQuality) {
        val constraints = PlaybackStability.resolveVideoConstraints(videoQuality)
        val allowPortrait1080 = if (videoQuality == com.example.ecodot.data.local.prefs.VideoQuality.HIGH) {
            maxOf(constraints.maxWidth, constraints.maxHeight)
        } else {
            constraints.maxHeight
        }
        val preferHighestWithinCap = videoQuality == com.example.ecodot.data.local.prefs.VideoQuality.HIGH && !prefsManager.dataSaver
        trackSelectors.forEach { selector ->
            selector?.setParameters(
                selector.buildUponParameters()
                    .setMaxVideoSize(constraints.maxWidth, allowPortrait1080)
                    .setMaxVideoFrameRate(constraints.maxFps)
                    .setMaxVideoBitrate(Int.MAX_VALUE)
                    .setForceHighestSupportedBitrate(preferHighestWithinCap)
                    .setPreferredVideoMimeTypes(MimeTypes.VIDEO_H264, MimeTypes.VIDEO_VP9)
                    .setPreferredAudioMimeTypes(MimeTypes.AUDIO_AAC, MimeTypes.AUDIO_OPUS)
                    .setExceedRendererCapabilitiesIfNecessary(false)
            )
        }
    }

    /**
     * Resolves `yt://` audio streams BEFORE opening [CacheDataSource] so that:
     * 1. SimpleCache reads/writes always use the exact `itag`-scoped key (zero Opus/AAC corruption).
     * 2. Playback directly hits bytes written by [preCacheTrack].
     * 3. Fully-cached clean entries and Offline Mode serve straight from SimpleCache with zero DNS/network calls.
     * 4. Local downloads bypass SimpleCache entirely.
     * 5. Media3 error listeners see the real CDN URL for immediate client rotation on HTTP 403/410/404.
     */
    @OptIn(UnstableApi::class)
    private inner class SmartAudioDataSource(
        private val cache: androidx.media3.datasource.cache.SimpleCache,
        private val localDataSourceFactory: DataSource.Factory,
        private val httpFactory: PooledOkHttpDataSource.Factory,
        private val enableCache: Boolean
    ) : DataSource {

        private val transferListeners = mutableListOf<TransferListener>()
        private var activeDelegate: DataSource? = null
        private var lastOpenedUri: android.net.Uri? = null
        private var openedVideoId: String? = null
        private var openedDiskKey: String? = null
        private var wroteToCache: Boolean = false

        private val offlineRejectingFactory = DataSource.Factory { OfflineRejectingDataSource }

        private fun attachListeners(ds: DataSource): DataSource {
            transferListeners.forEach { ds.addTransferListener(it) }
            return ds
        }

        override fun addTransferListener(transferListener: TransferListener) {
            transferListeners.add(transferListener)
            activeDelegate?.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val uri = dataSpec.uri
            lastOpenedUri = uri
            openedVideoId = null
            openedDiskKey = null
            wroteToCache = false

            if (uri.scheme != "yt") {
                val delegate = attachListeners(localDataSourceFactory.createDataSource())
                activeDelegate = delegate
                return delegate.open(dataSpec)
            }

            val videoId = uri.host ?: throw HttpDataSource.HttpDataSourceException(
                "Missing YouTube video ID in URI: $uri",
                dataSpec,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )

            // Stop any speculative CacheWriter for this track before reading/writing its SimpleCache span
            cancelPreCacheFor(videoId)

            // 1. Prefer local downloaded file directly (no cache lookup or network)
            val localFile = findLocalDownloadedFile(videoId)
            if (localFile != null) {
                val localUri = android.net.Uri.fromFile(localFile)
                lastOpenedUri = localUri
                val delegate = attachListeners(localDataSourceFactory.createDataSource())
                activeDelegate = delegate
                return delegate.open(dataSpec.buildUpon().setUri(localUri).setKey(null).build())
            }

            val activeQuality = NetworkOptimization.resolveEffectiveAudioQuality(
                prefsManager.audioQuality,
                prefsManager.dataSaver
            )

            // 2. Strict Offline Mode: serve cached bytes straight from SimpleCache without touching network/DNS
            if (prefsManager.offlineMode) {
                val matchedOfflineKey = CacheManager.findBestCachedKeyForTrack(
                    cache = cache,
                    videoId = videoId,
                    quality = activeQuality,
                    strictItagOnly = false,
                    minPosition = dataSpec.position,
                    requireFull = false
                )
                if (matchedOfflineKey != null) {
                    val offlineUri = android.net.Uri.parse("https://ecodot.offline.cache/$videoId")
                    lastOpenedUri = offlineUri
                    val offlineCacheDs = attachListeners(
                        CacheDataSource.Factory()
                            .setCache(cache)
                            .setUpstreamDataSourceFactory(offlineRejectingFactory)
                            .setCacheWriteDataSinkFactory(null)
                            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                            .createDataSource()
                    )
                    activeDelegate = offlineCacheDs
                    return offlineCacheDs.open(
                        dataSpec.buildUpon()
                            .setUri(offlineUri)
                            .setKey(matchedOfflineKey)
                            .build()
                    )
                }
                throw HttpDataSource.HttpDataSourceException(
                    "Offline mode active and track not cached: $videoId",
                    dataSpec,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    HttpDataSource.HttpDataSourceException.TYPE_OPEN
                )
            }

            // 3. Online instant fast-path: if ANY clean itag-scoped entry is 100% cached (preferring
            // current quality first), play straight from disk with zero network, zero buffering, and gapless transitions.
            if (enableCache) {
                val fullKey = CacheManager.findBestCachedKeyForTrack(
                    cache = cache,
                    videoId = videoId,
                    quality = activeQuality,
                    strictItagOnly = true,
                    minPosition = dataSpec.position,
                    requireFull = true,
                    allowAnyQualityItag = true
                )
                if (fullKey != null) {
                    val offlineUri = android.net.Uri.parse("https://ecodot.offline.cache/$videoId")
                    val offlineCacheDs = attachListeners(
                        CacheDataSource.Factory()
                            .setCache(cache)
                            .setUpstreamDataSourceFactory(offlineRejectingFactory)
                            .setCacheWriteDataSinkFactory(null)
                            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                            .createDataSource()
                    )
                    try {
                        val openedLen = offlineCacheDs.open(
                            dataSpec.buildUpon()
                                .setUri(offlineUri)
                                .setKey(fullKey)
                                .build()
                        )
                        activeDelegate = offlineCacheDs
                        lastOpenedUri = offlineUri
                        prefsManager.addCachedTrackId(videoId)
                        return openedLen
                    } catch (_: IOException) {
                        runCatching { offlineCacheDs.close() }
                        CacheManager.removeCachedResource(cache, fullKey)
                    }
                }
            }

            // 4. Resolve stream URL + exact itag-scoped disk key FIRST, then open CacheDataSource
            val cacheKey = "${videoId}_false_${activeQuality.name}"
            val nowMs = System.currentTimeMillis()
            val cached = urlCache[cacheKey]
            val spec = if (cached != null && cached.isValid(nowMs, URL_CACHE_TTL_MS)) {
                cached.spec
            } else {
                val preferDirect = prefsManager.dataSaver || preferDirectFallbackIds.contains(videoId)
                val excludedClients = failedClientsByMediaId[videoId]?.toSet().orEmpty()
                val fetched = try {
                    runBlocking(Dispatchers.IO) {
                        withTimeoutOrNull(16_000L) {
                            repository.resolveYouTubeStreamSpec(
                                videoId = videoId,
                                quality = activeQuality,
                                videoQuality = prefsManager.videoQuality,
                                isVideo = false,
                                preferDirectFirst = preferDirect,
                                excludeClients = excludedClients,
                                allowManifests = true,
                                preferCompatH264 = true
                            )
                        }
                    }
                } catch (ce: CancellationException) {
                    throw java.io.InterruptedIOException("Stream resolution cancelled for $videoId").apply {
                        initCause(ce)
                    }
                }
                if (fetched != null) {
                    urlCache[cacheKey] = CachedUrl(fetched, System.currentTimeMillis(), fetched.expiresAtMs)
                    YouTubeStreamResolver.putResolvedSpec(fetched)
                }
                fetched
            } ?: throw HttpDataSource.HttpDataSourceException(
                "Could not resolve playable stream for $videoId",
                dataSpec,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )

            val remoteUri = android.net.Uri.parse(spec.url)
            val diskKey = diskCacheKeyFor(videoId, isVideo = false, quality = activeQuality, itag = spec.itag)
            val resolvedDataSpec = dataSpec.buildUpon()
                .setUri(remoteUri)
                .setKey(diskKey)
                .build()

            lastOpenedUri = remoteUri
            openedVideoId = videoId
            openedDiskKey = diskKey
            wroteToCache = enableCache

            val delegate: DataSource = if (enableCache) {
                attachListeners(
                    CacheDataSource.Factory()
                        .setCache(cache)
                        .setUpstreamDataSourceFactory(httpFactory)
                        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                        .createDataSource()
                )
            } else {
                attachListeners(httpFactory.createDataSource())
            }
            activeDelegate = delegate
            return delegate.open(resolvedDataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return activeDelegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
        }

        override fun getUri(): android.net.Uri? = activeDelegate?.uri ?: lastOpenedUri

        override fun getResponseHeaders(): Map<String, List<String>> =
            activeDelegate?.responseHeaders ?: emptyMap()

        override fun close() {
            val vid = openedVideoId
            val dKey = openedDiskKey
            val shouldRecordCached = wroteToCache && vid != null && dKey != null
            try {
                activeDelegate?.close()
            } finally {
                activeDelegate = null
                openedVideoId = null
                openedDiskKey = null
                wroteToCache = false
                if (shouldRecordCached && vid != null && dKey != null) {
                    // Only list a track in Cached Songs once 100% of its clean itag-scoped file is on disk
                    if (CacheManager.isKeyFullyCached(cache, dKey)) {
                        prefsManager.addCachedTrackId(vid)
                    }
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private object OfflineRejectingDataSource : DataSource {
        override fun addTransferListener(transferListener: TransferListener) {}

        override fun open(dataSpec: DataSpec): Long {
            throw HttpDataSource.HttpDataSourceException(
                "Offline cache miss for ${dataSpec.uri}",
                dataSpec,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = C.RESULT_END_OF_INPUT

        override fun getUri(): android.net.Uri? = null

        override fun close() {}
    }

    @OptIn(UnstableApi::class)
    private fun buildPlayer(
        mediaSourceFactory: MediaSourceFactory,
        sessionId: Int,
        filterProcessor: CrossfadeFilterAudioProcessor,
        dspProcessor: StudioAudioDspProcessor,
        handleAudioFocus: Boolean,
        deckIndex: Int
    ): ExoPlayer {
        // Generous audio buffer (up to 6 min ~7-11 MB) lets ExoPlayer buffer complete songs straight into
        // SimpleCache with zero lock contention, while targetBufferBytes safely caps 1080p video RAM usage.
        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                if (prefsManager.dataSaver) 15_000 else 30_000,
                if (prefsManager.dataSaver) 45_000 else 360_000,
                1_500,
                2_500
            )
            .setTargetBufferBytes(
                if (prefsManager.dataSaver) 8 * 1024 * 1024 else 24 * 1024 * 1024
            )
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(
                if (prefsManager.dataSaver) 15_000 else 30_000,
                false
            )
            .build()

        val renderersFactory = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): androidx.media3.exoplayer.audio.AudioSink {
                return androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    // Keep 16-bit PCM AudioTrack output so OEM System Equalizers (MusicFX, Dolby, SoundAlive,
                    // Wavelet, Poweramp EQ) hook cleanly onto audioSessionId; StudioAudioDspProcessor still runs
                    // all internal EQ/Bass/Spatial/Normalize/Limiter math in 64-bit Double precision.
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(filterProcessor, dspProcessor))
                    .build()
            }
        }.apply {
            // Fall back cleanly if primary hardware MediaCodec rejects a stream profile on an OEM chipset.
            setEnableDecoderFallback(true)
        }

        val activeVideoQuality = prefsManager.videoQuality
        val constraints = PlaybackStability.resolveVideoConstraints(activeVideoQuality)
        val allowPortrait1080 = if (activeVideoQuality == com.example.ecodot.data.local.prefs.VideoQuality.HIGH) {
            maxOf(constraints.maxWidth, constraints.maxHeight)
        } else {
            constraints.maxHeight
        }
        val preferHighestWithinCap = activeVideoQuality == com.example.ecodot.data.local.prefs.VideoQuality.HIGH && !prefsManager.dataSaver
        val preferAac = prefsManager.audioQuality == com.example.ecodot.data.local.prefs.AudioQuality.HIGH_AAC
        val preferredAudioMimes = if (preferAac) {
            arrayOf(MimeTypes.AUDIO_AAC, MimeTypes.AUDIO_OPUS)
        } else {
            arrayOf(MimeTypes.AUDIO_OPUS, MimeTypes.AUDIO_AAC)
        }
        val trackSelector = androidx.media3.exoplayer.trackselection.DefaultTrackSelector(this).apply {
            setParameters(
                buildUponParameters()
                    .setMaxVideoSize(constraints.maxWidth, allowPortrait1080)
                    .setMaxVideoFrameRate(constraints.maxFps)
                    .setMaxVideoBitrate(Int.MAX_VALUE)
                    .setForceHighestSupportedBitrate(preferHighestWithinCap)
                    .setPreferredVideoMimeTypes(MimeTypes.VIDEO_H264, MimeTypes.VIDEO_VP9)
                    .setPreferredAudioMimeTypes(*preferredAudioMimes)
                    .setExceedRendererCapabilitiesIfNecessary(false)
            )
        }
        trackSelectors[deckIndex] = trackSelector

        return ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setWakeMode(C.WAKE_MODE_NETWORK) // Prevent CPU/WiFi sleep in background
            .setAudioAttributes(musicAudioAttributes, handleAudioFocus)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                setAudioSessionId(sessionId)
                skipSilenceEnabled = prefsManager.skipSilent
                playbackParameters = androidx.media3.common.PlaybackParameters(
                    prefsManager.playbackSpeed,
                    prefsManager.playbackPitch
                )
                addListener(object : Player.Listener {
                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        if (players[activePlayerIndex] == null || players[activePlayerIndex] == this@apply) {
                            effectManager?.updateAudioSessionId(audioSessionId)
                        }
                    }
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        if (players[activePlayerIndex] == this@apply) {
                            val incomingId = mediaItem?.mediaId
                            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                                incomingId != null &&
                                incomingId == currentPlayingTrackId
                            ) {
                                return
                            }
                            onTrackActivated(this@apply, mediaItem)
                        }
                    }
                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        if (players[activePlayerIndex] == this@apply && playWhenReady) {
                            ensureServiceAudioFocus()
                        }
                    }
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (players[activePlayerIndex] == this@apply) {
                            updateWifiLock(isPlaying)
                            updateNotification()
                            if (isPlaying) {
                                ensureServiceAudioFocus()
                                consecutiveTrackFailures = 0
                                pendingResumeOnNetworkRestore = false
                                maybeClearRetryTrackingIfSustained(currentPlayingTrackId)
                                publishAudioTelemetryFor(this@apply)
                            } else {
                                lyricsUpdaterJob?.cancel()
                                lyricsUpdaterJob = null
                                widgetTickerJob?.cancel()
                                widgetTickerJob = null
                            }
                        }
                    }
                    override fun onPositionDiscontinuity(
                        oldPosition: Player.PositionInfo,
                        newPosition: Player.PositionInfo,
                        reason: Int
                    ) {
                        if (players[activePlayerIndex] == this@apply && reason == Player.DISCONTINUITY_REASON_SEEK) {
                            updateNotification()
                        }
                    }
                    override fun onPlaybackStateChanged(state: Int) {
                        if (players[activePlayerIndex] == this@apply) {
                            updateNotification()
                            if (state == Player.STATE_READY) {
                                consecutiveTrackFailures = 0
                                pendingResumeOnNetworkRestore = false
                                currentTrackReadyAtMs = android.os.SystemClock.elapsedRealtime()
                                publishAudioTelemetryFor(this@apply)
                            } else if (state == Player.STATE_ENDED && this@apply.playWhenReady && !isCrossfading) {
                                // Queue finished while playback was intended to keep playing — trigger service-side Endless fallback
                                ensureServiceEndlessQueue(this@apply, endedUnexpectedly = true)
                            }
                        }
                    }
                    override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                        if (players[activePlayerIndex] == this@apply) {
                            publishAudioTelemetryFor(this@apply)
                        }
                    }
                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "Player error (${error.errorCodeName}): ${error.message}")
                        com.example.ecodot.util.EcoDotAppLogger.error(
                            com.example.ecodot.util.LogCategory.PLAYBACK,
                            "Player",
                            "Playback error (${error.errorCodeName}) on track=${currentPlayingTrackId ?: "none"}",
                            error
                        )
                        val failedId = this@apply.currentMediaItem?.mediaId
                        val isStagedDeck = stagedDeckIndex != null && players[stagedDeckIndex!!] == this@apply
                        val isNonActiveDeck = players[activePlayerIndex] != this@apply
                        if (isStagedDeck || isNonActiveDeck) {
                            if (!failedId.isNullOrBlank()) {
                                val failedIsVideo = this@apply.currentMediaItem?.localConfiguration?.uri?.scheme
                                    .equals("ytvideo", ignoreCase = true)
                                YouTubeStreamResolver.getResolvedSpec(failedId, failedIsVideo)?.let { spec ->
                                    failedClientsByMediaId
                                        .getOrPut(failedId) { ConcurrentHashMap.newKeySet() }
                                        .add(spec.sourceClient)
                                }
                                evictUrlCacheFor(failedId)
                            }
                            if (isStagedDeck) {
                                clearStagedCrossfade()
                            }
                            return
                        }
                        if (players[activePlayerIndex] == this@apply) {
                            handleActivePlayerError(this@apply, error)
                        }
                    }
                    override fun onShuffleModeEnabledChanged(enabled: Boolean) {
                        if (enabled) {
                            this@apply.shuffleModeEnabled = false
                        }
                        prefsManager.shuffleModeEnabled = false
                        updateNotification()
                    }
                    override fun onRepeatModeChanged(mode: Int) {
                        prefsManager.repeatMode = mode
                        updateNotification()
                    }
                })
            }
    }

    private fun onTrackActivated(player: ExoPlayer, mediaItem: MediaItem?) {
        val trackId = mediaItem?.mediaId ?: return
        if (trackId == currentPlayingTrackId) return

        // Cancel any speculative CacheWriter targeting the newly playing track so SimpleCache spans never contend.
        cancelPreCacheFor(trackId)
        currentPlayingTrackId = trackId
        val isVideoItem = mediaItem.localConfiguration?.uri?.scheme == "ytvideo"
        val title = mediaItem.mediaMetadata.title?.toString() ?: ""
        val artist = mediaItem.mediaMetadata.artist?.toString() ?: ""
        val artUri = mediaItem.mediaMetadata.artworkUri?.toString()

        serviceScope.launch(Dispatchers.IO) {
            try {
                if (CacheManager.isTrackFullyCached(this@EcoDotSessionService, trackId)) {
                    prefsManager.addCachedTrackId(trackId)
                }
                val db = EcoDotDatabase.getInstance(this@EcoDotSessionService)
                if (db.trackDao().getTrackById(trackId) == null) {
                    db.trackDao().insertTracks(
                        listOf(
                            Track(
                                id = trackId,
                                title = title.ifBlank { "Unknown Title" },
                                artist = artist.ifBlank { "Unknown Artist" },
                                album = if (isVideoItem) "YouTube Video" else "Cached",
                                duration = 0L,
                                path = if (isVideoItem) "ytvideo://$trackId" else "yt://$trackId",
                                albumArtUri = artUri,
                                isYouTube = true
                            )
                        )
                    )
                }
            } catch (_: Exception) {
            }
        }

        // If user manually switched tracks mid-crossfade, abort the blend cleanly
        if (isCrossfading && trackId != activeCrossfadeIncomingId) {
            abortCrossfade(keepActivePlayer = true)
        } else if (!isCrossfading && stagedTargetMediaId != trackId) {
            clearStagedCrossfade()
        }
        updateNotification()

        // Load lyrics and reset state for notification updater (artwork is loaded via CoilBitmapLoader)
        originalArtistName = artist
        originalTitle = title
        loadLyricsForUpdater(
            trackId = trackId,
            title = title,
            artist = artist,
            duration = player.duration
        )
        loadSponsorSegments(trackId)

        // Prefetch up to 2 upcoming tracks cleanly so skips & transitions never block on cold resolves
        if (!prefsManager.offlineMode) {
            val upcomingIdx1 = player.nextMediaItemIndex
            if (upcomingIdx1 != C.INDEX_UNSET && upcomingIdx1 in 0 until player.mediaItemCount) {
                val item1 = player.getMediaItemAt(upcomingIdx1)
                preFetchStreamUrl(item1.mediaId, item1.localConfiguration?.uri?.scheme == "ytvideo")
                val upcomingIdx2 = upcomingIdx1 + 1
                if (!prefsManager.dataSaver && upcomingIdx2 in 0 until player.mediaItemCount) {
                    val item2 = player.getMediaItemAt(upcomingIdx2)
                    preFetchStreamUrl(item2.mediaId, item2.localConfiguration?.uri?.scheme == "ytvideo")
                }
            }
        }

        // Ensure background service appends Endless/Radio tracks automatically even if UI isn't active
        ensureServiceEndlessQueue(player, endedUnexpectedly = false)

        // Pre-warm related candidates + #1 audio stream early when Apple AutoMix is active on music audio
        if (!isVideoItem && prefsManager.appleAutoMixEnabled && !prefsManager.offlineMode) {
            preFetchAutoMixPoolFor(trackId = trackId, title = title, artist = artist)
        }

        // Check and handle sleep timer end of track transition
        if (isSleepTimerAtEndOfTrack) {
            player.pause()
            isSleepTimerAtEndOfTrack = false
            val prefs = getSharedPreferences("sleep_timer_prefs", android.content.Context.MODE_PRIVATE)
            prefs.edit().clear().apply()
            Log.d(TAG, "Sleep Timer: Paused playback at the end of track.")
        }
    }

    private fun diskCacheKeyFor(
        videoId: String,
        isVideo: Boolean,
        quality: com.example.ecodot.data.local.prefs.AudioQuality,
        itag: Int? = null
    ): String = if (isVideo) {
        "ytvideo_$videoId"
    } else {
        PlaybackStability.audioDiskCacheKey(videoId, quality, itag)
    }

    private fun preFetchStreamUrl(videoId: String, isVideo: Boolean = false) {
        if (prefsManager.offlineMode) return
        if (findLocalDownloadedFile(videoId) != null) return
        val activeQuality = NetworkOptimization.resolveEffectiveAudioQuality(
            prefsManager.audioQuality,
            prefsManager.dataSaver
        )
        val cacheKey = if (isVideo) "${videoId}_true_${prefsManager.videoQuality.name}" else "${videoId}_false_${activeQuality.name}"
        val existing = urlCache[cacheKey]
        if (existing != null && existing.isValid(System.currentTimeMillis(), URL_CACHE_TTL_MS)) return

        serviceScope.launch(Dispatchers.IO) {
            try {
                val spec = repository.resolveYouTubeStreamSpec(
                    videoId = videoId,
                    quality = activeQuality,
                    videoQuality = prefsManager.videoQuality,
                    isVideo = isVideo,
                    preferDirectFirst = prefsManager.dataSaver || preferDirectFallbackIds.contains(videoId)
                )
                if (spec != null) {
                    urlCache[cacheKey] = CachedUrl(spec, System.currentTimeMillis(), spec.expiresAtMs)
                    Log.d(TAG, "Pre-fetched stream spec for next track: $videoId (isVideo=$isVideo, kind=${spec.container})")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to pre-fetch stream URL for: $videoId", e)
            }
        }
    }

    private var lastPreCachedTrackId: String? = null

    private fun cancelPreCacheFor(videoId: String) {
        inFlightCacheWriters.remove(videoId)?.cancel()
        inFlightPreCacheJobs.remove(videoId)?.cancel()
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun preCacheTrack(videoId: String, isVideo: Boolean = false) {
        if (isVideo || prefsManager.offlineMode) return
        if (findLocalDownloadedFile(videoId) != null) return
        val activeQuality = NetworkOptimization.resolveEffectiveAudioQuality(
            prefsManager.audioQuality,
            prefsManager.dataSaver
        )
        val preCacheBytes = PlaybackStability.resolvePreCacheBytes(prefsManager.dataSaver, activeQuality)
        if (preCacheBytes <= 0L) {
            // In Data Saver / LOW quality mode, only lightweight-resolve stream URL with 0 speculative byte transfer
            preFetchStreamUrl(videoId, isVideo = false)
            return
        }
        val preCacheToken = "${videoId}_${activeQuality.name}"
        if (lastPreCachedTrackId == preCacheToken) return
        lastPreCachedTrackId = preCacheToken

        cancelPreCacheFor(videoId)
        val job = serviceScope.launch(Dispatchers.IO) {
            try {
                val cacheKey = "${videoId}_false_${activeQuality.name}"
                val nowMs = System.currentTimeMillis()
                val cached = urlCache[cacheKey]
                var resolvedSpec = cached?.takeIf { it.isValid(nowMs, URL_CACHE_TTL_MS) }?.spec
                if (resolvedSpec == null) {
                    val spec = repository.resolveYouTubeStreamSpec(
                        videoId = videoId,
                        quality = activeQuality,
                        videoQuality = prefsManager.videoQuality,
                        isVideo = false,
                        preferDirectFirst = prefsManager.dataSaver || preferDirectFallbackIds.contains(videoId)
                    )
                    if (spec != null) {
                        urlCache[cacheKey] = CachedUrl(spec, System.currentTimeMillis(), spec.expiresAtMs)
                        resolvedSpec = spec
                    }
                }

                if (resolvedSpec != null && isActive) {
                    val cache = CacheManager.getCache(this@EcoDotSessionService)
                    val diskKey = diskCacheKeyFor(videoId, isVideo = false, quality = activeQuality, itag = resolvedSpec.itag)
                    if (CacheManager.isKeyFullyCached(cache, diskKey)) {
                        prefsManager.addCachedTrackId(videoId)
                        return@launch
                    }
                    if (cache.isCached(diskKey, 0L, preCacheBytes / 2)) {
                        return@launch
                    }

                    val upstream = pooledHttpFactory.createDataSource()
                    val cacheDataSource = androidx.media3.datasource.cache.CacheDataSource(
                        cache,
                        upstream,
                        androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
                    )

                    val dataSpec = DataSpec.Builder()
                        .setUri(android.net.Uri.parse(resolvedSpec.url))
                        .setKey(diskKey)
                        .setLength(preCacheBytes)
                        .build()

                    val cacheWriter = androidx.media3.datasource.cache.CacheWriter(
                        cacheDataSource,
                        dataSpec,
                        null,
                        null
                    )
                    inFlightCacheWriters[videoId] = cacheWriter
                    try {
                        cacheWriter.cache()
                    } finally {
                        inFlightCacheWriters.remove(videoId, cacheWriter)
                    }
                    // Pre-caching 512 KB is only startup headroom — promote to Cached Songs strictly when 100% complete
                    if (CacheManager.isKeyFullyCached(cache, diskKey)) {
                        prefsManager.addCachedTrackId(videoId)
                    }
                    Log.d(TAG, "Finished pre-caching ${preCacheBytes / 1024}KB for track: $videoId")
                }
            } catch (_: CancellationException) {
                // Expected when crossfade deck takes over SimpleCache span cleanly
            } catch (e: Exception) {
                Log.w(TAG, "Failed to pre-cache track: $videoId", e)
            } finally {
                inFlightPreCacheJobs.remove(videoId)
            }
        }
        inFlightPreCacheJobs[videoId] = job
    }

    /**
     * Captures active [Surface] bindings sent by [MediaController] / [PlayerView] through [MediaSession]
     * so seamless dual-deck music video crossfades can hand off the rendering surface cleanly to the
     * incoming deck without black frames or producer conflicts.
     */
    @OptIn(UnstableApi::class)
    private inner class SessionDeckPlayer(
        val delegate: ExoPlayer,
        private val deckIndex: Int
    ) : androidx.media3.common.ForwardingPlayer(delegate) {

        override fun setVideoSurface(surface: android.view.Surface?) {
            if (deckIndex == activePlayerIndex) {
                attachedVideoSurface = surface
            }
            super.setVideoSurface(surface)
        }

        override fun clearVideoSurface() {
            if (deckIndex == activePlayerIndex) {
                attachedVideoSurface = null
            }
            super.clearVideoSurface()
        }

        override fun clearVideoSurface(surface: android.view.Surface?) {
            if (deckIndex == activePlayerIndex && attachedVideoSurface === surface) {
                attachedVideoSurface = null
            }
            super.clearVideoSurface(surface)
        }

        override fun setVideoSurfaceHolder(surfaceHolder: android.view.SurfaceHolder?) {
            if (deckIndex == activePlayerIndex) {
                attachedVideoSurface = surfaceHolder?.surface
            }
            super.setVideoSurfaceHolder(surfaceHolder)
        }

        override fun clearVideoSurfaceHolder(surfaceHolder: android.view.SurfaceHolder?) {
            if (deckIndex == activePlayerIndex && attachedVideoSurface === surfaceHolder?.surface) {
                attachedVideoSurface = null
            }
            super.clearVideoSurfaceHolder(surfaceHolder)
        }

        override fun setVideoSurfaceView(surfaceView: android.view.SurfaceView?) {
            if (deckIndex == activePlayerIndex) {
                attachedVideoSurface = surfaceView?.holder?.surface
            }
            super.setVideoSurfaceView(surfaceView)
        }

        override fun clearVideoSurfaceView(surfaceView: android.view.SurfaceView?) {
            if (deckIndex == activePlayerIndex && attachedVideoSurface === surfaceView?.holder?.surface) {
                attachedVideoSurface = null
            }
            super.clearVideoSurfaceView(surfaceView)
        }
    }

    private val audioManager: android.media.AudioManager by lazy {
        getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
    }
    @Volatile
    private var hasServiceAudioFocus = false
    @Volatile
    private var resumeOnAudioFocusGain = false
    @Volatile
    private var duckedByAudioFocus = false
    private var serviceFocusRequest: android.media.AudioFocusRequest? = null

    private val serviceAudioFocusListener = android.media.AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            android.media.AudioManager.AUDIOFOCUS_GAIN -> {
                com.example.ecodot.util.EcoDotAppLogger.log(
                    com.example.ecodot.util.LogCategory.PLAYBACK,
                    "AudioFocus",
                    "AUDIOFOCUS_GAIN (resume=$resumeOnAudioFocusGain, ducked=$duckedByAudioFocus)"
                )
                hasServiceAudioFocus = true
                if (duckedByAudioFocus) {
                    duckedByAudioFocus = false
                    if (!isCrossfading) {
                        players[activePlayerIndex]?.volume = 1f
                    }
                }
                if (resumeOnAudioFocusGain) {
                    resumeOnAudioFocusGain = false
                    players[activePlayerIndex]?.apply {
                        playWhenReady = true
                        play()
                    }
                }
            }
            android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                com.example.ecodot.util.EcoDotAppLogger.log(
                    com.example.ecodot.util.LogCategory.PLAYBACK,
                    "AudioFocus",
                    "AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK"
                )
                duckedByAudioFocus = true
                if (!isCrossfading) {
                    players[activePlayerIndex]?.volume = 0.28f
                }
            }
            android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val active = players[activePlayerIndex]
                val wasPlaying = active?.playWhenReady == true
                hasServiceAudioFocus = false
                resumeOnAudioFocusGain = wasPlaying
                com.example.ecodot.util.EcoDotAppLogger.log(
                    com.example.ecodot.util.LogCategory.PLAYBACK,
                    "AudioFocus",
                    "AUDIOFOCUS_LOSS_TRANSIENT (wasPlaying=$wasPlaying, track=${currentPlayingTrackId ?: "none"})",
                    level = "W"
                )
                players.forEach { it?.pause() }
            }
            android.media.AudioManager.AUDIOFOCUS_LOSS -> {
                com.example.ecodot.util.EcoDotAppLogger.log(
                    com.example.ecodot.util.LogCategory.PLAYBACK,
                    "AudioFocus",
                    "AUDIOFOCUS_LOSS (track=${currentPlayingTrackId ?: "none"})",
                    level = "W"
                )
                hasServiceAudioFocus = false
                resumeOnAudioFocusGain = false
                duckedByAudioFocus = false
                players.forEach { it?.pause() }
            }
        }
    }

    private fun ensureServiceAudioFocus(): Boolean {
        if (hasServiceAudioFocus) return true
        val result = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val nativeAttrs = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val req = serviceFocusRequest ?: android.media.AudioFocusRequest.Builder(
                android.media.AudioManager.AUDIOFOCUS_GAIN
            )
                .setAudioAttributes(nativeAttrs)
                .setOnAudioFocusChangeListener(
                    serviceAudioFocusListener,
                    android.os.Handler(android.os.Looper.getMainLooper())
                )
                .build()
                .also { serviceFocusRequest = it }
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                serviceAudioFocusListener,
                android.media.AudioManager.STREAM_MUSIC,
                android.media.AudioManager.AUDIOFOCUS_GAIN
            )
        }
        hasServiceAudioFocus = (result == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        return hasServiceAudioFocus
    }

    private fun abandonServiceAudioFocus() {
        hasServiceAudioFocus = false
        resumeOnAudioFocusGain = false
        duckedByAudioFocus = false
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            serviceFocusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        } else {
            @Suppress("DEPRECATION")
            runCatching { audioManager.abandonAudioFocus(serviceAudioFocusListener) }
        }
    }

    private fun assignAudioFocusTo(targetIndex: Int) {
        // Unified service-level focus ensures seamless deck handoffs without AudioManager focus drops
        ensureServiceAudioFocus()
        players[targetIndex]?.volume = if (duckedByAudioFocus && !isCrossfading) 0.28f else players[targetIndex]?.volume ?: 1f
    }

    /**
     * Switches the active session deck cleanly on [mediaSession] and transfers any active video
     * [android.view.Surface] from the outgoing decoder to the incoming decoder first so video
     * playback continues seamlessly during & after dual-deck crossfades.
     */
    private fun switchSessionToDeck(targetIndex: Int) {
        val oldIdx = 1 - targetIndex
        val oldRaw = players[oldIdx]
        val newRaw = players[targetIndex] ?: return
        val surface = attachedVideoSurface
        val targetIsVideo = newRaw.currentMediaItem?.localConfiguration?.uri?.scheme
            .equals("ytvideo", ignoreCase = true)

        activePlayerIndex = targetIndex
        PlaybackAudioTelemetry.beatTracker.reset()
        filterProcessors[targetIndex]?.setTelemetryPrimary(true)
        filterProcessors[oldIdx]?.setTelemetryPrimary(false)

        if (surface != null) {
            // ExoPlayer.clearVideoSurface releases the outgoing MediaCodec producer synchronously.
            oldRaw?.clearVideoSurface(surface)
            if (targetIsVideo) {
                newRaw.setVideoSurface(surface)
            }
        }

        mediaSession?.player = deckWrappers[targetIndex] ?: newRaw
    }

    private fun publishCrossfadeState(
        active: Boolean,
        durationMs: Long = 0L,
        autoMix: Boolean = false,
        beatMatched: Boolean = false,
        matchedBpm: Float = 0f,
        outgoingTrackId: String? = null,
        incomingTrackId: String? = activeCrossfadeIncomingId,
        outgoingArtUrl: String? = null,
        incomingArtUrl: String? = null
    ) {
        isCrossfading = active
        lastCrossfadeDurationMs = durationMs
        if (!active) {
            activeCrossfadeIncomingId = null
            activeCrossfadeOutgoingId = null
            activeCrossfadeOutgoingArtUrl = null
            activeCrossfadeIncomingArtUrl = null
            isAutoMixTransitionActive = false
            isAutoMixBeatMatched = false
            activeAutoMixBpm = 0f
        } else {
            isAutoMixTransitionActive = autoMix
            isAutoMixBeatMatched = autoMix && beatMatched
            activeAutoMixBpm = if (autoMix) matchedBpm else 0f
            activeCrossfadeOutgoingId = outgoingTrackId
            activeCrossfadeIncomingId = incomingTrackId
            activeCrossfadeOutgoingArtUrl = outgoingArtUrl
            activeCrossfadeIncomingArtUrl = incomingArtUrl
        }
        emitSessionExtras()
    }

    @OptIn(UnstableApi::class)
    private fun publishAudioTelemetryFor(player: ExoPlayer) {
        val mediaId = player.currentMediaItem?.mediaId
        val selectedTrackFormat = player.currentTracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            ?.let { group ->
                (0 until group.length)
                    .firstOrNull { group.isTrackSelected(it) }
                    ?.let { group.getTrackFormat(it) }
            }
        val decoderAudioFormat = player.audioFormat
        val resolverMeta = mediaId?.let {
            com.example.ecodot.data.remote.YouTubeStreamResolver.resolvedAudioTelemetry[it]
        }

        val rawSampleRate = selectedTrackFormat?.sampleRate?.takeIf { it > 0 }
            ?: decoderAudioFormat?.sampleRate?.takeIf { it > 0 }
            ?: resolverMeta?.sampleRateHz
            ?: 0
        // HE-AAC decoders report half-rate core sampling (22.05/24 kHz); prefer full SBR rate from container/resolver when known.
        val sampleRate = if (rawSampleRate in 1..24_000 && (resolverMeta?.sampleRateHz ?: 0) >= 44_100) {
            resolverMeta?.sampleRateHz ?: rawSampleRate
        } else if (rawSampleRate <= 0) {
            resolverMeta?.sampleRateHz ?: 0
        } else {
            rawSampleRate
        }

        val rawBitrate = selectedTrackFormat?.bitrate?.takeIf { it > 0 }
            ?: selectedTrackFormat?.averageBitrate?.takeIf { it > 0 }
            ?: decoderAudioFormat?.bitrate?.takeIf { it > 0 }
            ?: resolverMeta?.bitrateBps
            ?: 0
        var bitrate = com.example.ecodot.ui.components.player.PlayerStyleMath.normalizeBitrateBps(rawBitrate)

        lastStreamBitrateBps = bitrate
        lastStreamSampleRateHz = sampleRate
        lastStreamMimeType = selectedTrackFormat?.sampleMimeType ?: decoderAudioFormat?.sampleMimeType
        lastStreamCodecs = selectedTrackFormat?.codecs ?: decoderAudioFormat?.codecs ?: resolverMeta?.codec
        emitSessionExtras()

        if (bitrate <= 0 && mediaId != null && player.duration > 0) {
            val uriStr = player.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
            val durationMs = player.duration
            serviceScope.launch(Dispatchers.IO) {
                val resolvedLocal = findLocalDownloadedFile(mediaId)
                val localPath = when {
                    uriStr.startsWith("file://") -> android.net.Uri.parse(uriStr).path
                    uriStr.startsWith("/") -> uriStr
                    else -> resolvedLocal?.absolutePath
                }
                if (localPath != null) {
                    val f = File(localPath)
                    if (f.exists() && f.length() > 0L) {
                        val computed = ((f.length() * 8L * 1000L) / durationMs).toInt()
                        if (computed > 0 && currentPlayingTrackId == mediaId) {
                            lastStreamBitrateBps = com.example.ecodot.ui.components.player.PlayerStyleMath.normalizeBitrateBps(computed)
                            withContext(Dispatchers.Main) {
                                emitSessionExtras()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun emitSessionExtras() {
        val extras = Bundle().apply {
            putBoolean(EXTRA_IS_CROSSFADING, isCrossfading)
            putLong(EXTRA_CROSSFADE_DURATION_MS, lastCrossfadeDurationMs)
            putBoolean(EXTRA_IS_AUTOMIX, isAutoMixTransitionActive)
            putBoolean(EXTRA_IS_AUTOMIX_BEAT_MATCHED, isAutoMixBeatMatched)
            putFloat(EXTRA_AUTOMIX_BPM, activeAutoMixBpm)
            putString(EXTRA_CROSSFADE_OUTGOING_ID, activeCrossfadeOutgoingId)
            putString(EXTRA_CROSSFADE_INCOMING_ID, activeCrossfadeIncomingId)
            putString(EXTRA_CROSSFADE_OUTGOING_ART, activeCrossfadeOutgoingArtUrl)
            putString(EXTRA_CROSSFADE_INCOMING_ART, activeCrossfadeIncomingArtUrl)
            putInt(EXTRA_STREAM_BITRATE_BPS, lastStreamBitrateBps)
            putInt(EXTRA_STREAM_SAMPLE_RATE_HZ, lastStreamSampleRateHz)
            putString(EXTRA_STREAM_MIME_TYPE, lastStreamMimeType)
            putString(EXTRA_STREAM_CODECS, lastStreamCodecs)
        }
        mediaSession?.setSessionExtras(extras)
    }

    private fun getNextCrossfadeIndex(player: ExoPlayer): Int? {
        if (player.repeatMode == Player.REPEAT_MODE_ONE) return null
        val next = player.nextMediaItemIndex
        return if (next != C.INDEX_UNSET && next in 0 until player.mediaItemCount) next else null
    }

    private fun shouldSkipCrossfade(activePlayer: ExoPlayer, nextIndex: Int, durationMs: Long): Boolean {
        val currentItem = activePlayer.currentMediaItem ?: return true
        val nextItem = if (nextIndex in 0 until activePlayer.mediaItemCount) {
            activePlayer.getMediaItemAt(nextIndex)
        } else {
            return true
        }
        return PlaybackStability.shouldSkipCrossfadeForTracks(
            currentMediaId = currentItem.mediaId,
            nextMediaId = nextItem.mediaId,
            currentAlbum = currentItem.mediaMetadata.albumTitle?.toString(),
            nextAlbum = nextItem.mediaMetadata.albumTitle?.toString(),
            trackDurationMs = durationMs,
            repeatMode = activePlayer.repeatMode,
            skipSameAlbum = prefsManager.crossfadeSkipAlbum
        )
    }

    private fun resolveEffectiveCrossfadeMs(trackDurationMs: Long): Long {
        val outgoingRms = filterProcessors[activePlayerIndex]?.smoothedRms ?: 0.5f
        return PlaybackStability.resolveCrossfadeDurationMs(
            crossfadeEnabled = prefsManager.crossfadeEnabled,
            configuredSeconds = prefsManager.crossfadeDuration,
            trackDurationMs = trackDurationMs,
            outgoingRms = outgoingRms,
            djMode = prefsManager.crossfadeDjMode
        )
    }

    private data class TransitionPolicy(
        val shouldTransition: Boolean,
        val useAppleAutoMix: Boolean,
        val fadeMs: Long
    )

    private fun buildAudioMediaItemFromTrack(track: com.example.ecodot.data.local.entities.Track): MediaItem {
        val localFile = findLocalDownloadedFile(track.id)
        val uri = when {
            localFile != null -> android.net.Uri.fromFile(localFile)
            track.isYouTube || track.path.startsWith("yt://", ignoreCase = true) ||
                track.path.startsWith("ytvideo://", ignoreCase = true) ->
                android.net.Uri.parse("yt://${track.id}")
            track.path.startsWith("/") -> android.net.Uri.fromFile(File(track.path))
            else -> android.net.Uri.parse(track.path)
        }
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.albumArtUri?.let(android.net.Uri::parse))
                    .build()
            )
            .build()
    }

    private fun recordAutoMixIds(vararg ids: String?) {
        for (id in ids) {
            val clean = id?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            recentAutoMixIds.remove(clean)
            recentAutoMixIds.addLast(clean)
            while (recentAutoMixIds.size > 14) {
                recentAutoMixIds.removeFirst()
            }
        }
    }

    private fun preFetchAutoMixPoolFor(trackId: String, title: String, artist: String) {
        if (trackId.isBlank() || trackId.startsWith("/") || trackId.startsWith("content://")) return
        if (preFetchedAutoMixTracks.containsKey(trackId) || autoMixPrefetchJobs[trackId]?.isActive == true) return
        autoMixPrefetchJobs[trackId] = serviceScope.launch(Dispatchers.IO) {
            try {
                var related = runCatching { repository.getYouTubeRelatedTracks(trackId) }.getOrDefault(emptyList())
                if (related.isEmpty()) {
                    val query = "$title $artist".trim()
                    if (query.isNotBlank()) {
                        related = runCatching { repository.searchYouTube(query) }.getOrDefault(emptyList())
                    }
                }
                val cleanPool = related
                    .distinctBy { it.id }
                    .filter { it.id != trackId && !it.path.startsWith("ytvideo://", ignoreCase = true) }
                    .take(12)
                if (cleanPool.isNotEmpty()) {
                    runCatching { repository.saveTracks(cleanPool) }
                    preFetchedAutoMixTracks[trackId] = cleanPool
                    // Keep map compact
                    if (preFetchedAutoMixTracks.size > 16) {
                        val staleKey = preFetchedAutoMixTracks.keys.firstOrNull { it != trackId }
                        if (staleKey != null) preFetchedAutoMixTracks.remove(staleKey)
                    }
                    // Pre-warm top clean candidate's URL immediately so staging & readiness stay sub-second
                    val warmCandidate = cleanPool
                        .sortedByDescending { AppleAutoMixEngine.isLikelyMusicAudioTrack(it.title, it.artist, it.duration) }
                        .firstOrNull { it.id !in recentAutoMixIds } ?: cleanPool.firstOrNull()
                    if (warmCandidate != null) {
                        preFetchStreamUrl(warmCandidate.id, isVideo = false)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AutoMix prefetch failed for $trackId: ${e.message}")
            } finally {
                autoMixPrefetchJobs.remove(trackId)
            }
        }
    }

    private fun resolveTransitionPolicy(
        activePlayer: ExoPlayer,
        nextIndex: Int?,
        durationMs: Long
    ): TransitionPolicy {
        val curItem = activePlayer.currentMediaItem ?: return TransitionPolicy(false, false, 0L)
        val curIsVideo = curItem.localConfiguration?.uri?.scheme.equals("ytvideo", ignoreCase = true)
        val nextItem = nextIndex?.takeIf { it in 0 until activePlayer.mediaItemCount }
            ?.let { activePlayer.getMediaItemAt(it) }
        val nextIsVideo = nextItem?.localConfiguration?.uri?.scheme.equals("ytvideo", ignoreCase = true)
        val sameAlbumNext = prefsManager.crossfadeSkipAlbum &&
            !curIsVideo &&
            !nextIsVideo &&
            nextItem != null &&
            PlaybackStability.isSameAlbumPair(
                currentMediaId = curItem.mediaId,
                nextMediaId = nextItem.mediaId,
                currentAlbum = curItem.mediaMetadata.albumTitle?.toString(),
                nextAlbum = nextItem.mediaMetadata.albumTitle?.toString()
            )

        // Preserve continuous gapless album playback when "Skip same album" is enabled;
        // otherwise Apple AutoMix transitions music audio into a tune-matched track.
        val sourceAutoMixEligible = PlaybackStability.isSourceTrackEligibleForAppleAutoMix(
            appleAutoMixEnabled = prefsManager.appleAutoMixEnabled,
            isCurrentVideo = curIsVideo,
            currentMediaId = curItem.mediaId,
            trackDurationMs = durationMs,
            repeatMode = activePlayer.repeatMode,
            isSameAlbumNextTrack = sameAlbumNext
        )

        if (sourceAutoMixEligible) {
            val userDurSec = if (prefsManager.crossfadeEnabled) prefsManager.crossfadeDuration else 0
            val baseMs = PlaybackStability.resolveCrossfadeDurationMs(
                crossfadeEnabled = true,
                configuredSeconds = userDurSec,
                trackDurationMs = durationMs,
                outgoingRms = filterProcessors[activePlayerIndex]?.smoothedRms ?: 0.5f,
                djMode = true
            )
            val stagedAnalysis = if (stagedAutoMixSourceMediaId == curItem.mediaId) stagedIncomingAnalysis else null
            val (outBpm, outConf) = PlaybackAudioTelemetry.beatTracker.estimateCurrentBpm()
            val plan = AppleAutoMixEngine.computeAutoMixPlan(
                outgoingBpm = outBpm,
                outgoingConfidence = outConf,
                incomingAnalysis = stagedAnalysis,
                userDurationSec = userDurSec,
                nextBeatDelayMs = 0L,
                baseCrossfadeDurationMs = baseMs
            )
            val maxSafeFade = (durationMs * 0.45).toLong().coerceAtLeast(1_500L)
            return TransitionPolicy(
                shouldTransition = true,
                useAppleAutoMix = true,
                fadeMs = plan.fadeDurationMs.coerceIn(1_500L, maxSafeFade)
            )
        }

        val regularCrossfade = nextIndex != null &&
            nextIndex in 0 until activePlayer.mediaItemCount &&
            prefsManager.crossfadeEnabled &&
            !shouldSkipCrossfade(activePlayer, nextIndex, durationMs)
        if (regularCrossfade) {
            val fadeMs = resolveEffectiveCrossfadeMs(durationMs)
            if (fadeMs > 0L) {
                return TransitionPolicy(shouldTransition = true, useAppleAutoMix = false, fadeMs = fadeMs)
            }
        }
        return TransitionPolicy(shouldTransition = false, useAppleAutoMix = false, fadeMs = 0L)
    }

    private fun clearStagedCrossfade() {
        stagingJob?.cancel()
        stagingJob = null
        stagedIncomingAnalysis = null
        stagedAutoMixSourceMediaId = null
        stagedAutoMixMediaItem = null
        val userParams = androidx.media3.common.PlaybackParameters(
            prefsManager.playbackSpeed,
            prefsManager.playbackPitch
        )
        stagedDeckIndex?.let { idx ->
            if (idx != activePlayerIndex && !isCrossfading) {
                players[idx]?.apply {
                    playWhenReady = false
                    stop()
                    clearMediaItems()
                    volume = 1f
                    playbackParameters = userParams
                }
                filterProcessors[idx]?.resetFilter()
            }
        }
        stagedDeckIndex = null
        stagedTargetMediaId = null
    }

    private fun abortCrossfade(keepActivePlayer: Boolean = true) {
        crossfadeJob?.cancel()
        crossfadeJob = null
        val activeIdx = activePlayerIndex
        val otherIdx = 1 - activeIdx
        val userParams = androidx.media3.common.PlaybackParameters(
            prefsManager.playbackSpeed,
            prefsManager.playbackPitch
        )
        players[activeIdx]?.volume = 1f
        players[activeIdx]?.playbackParameters = userParams
        players[activeIdx]?.skipSilenceEnabled = prefsManager.skipSilent
        filterProcessors[activeIdx]?.setTelemetryPrimary(true)
        filterProcessors[activeIdx]?.resetFilter()
        if (keepActivePlayer) {
            players[otherIdx]?.apply {
                playWhenReady = false
                stop()
                clearMediaItems()
                volume = 1f
                playbackParameters = userParams
                skipSilenceEnabled = prefsManager.skipSilent
            }
            filterProcessors[otherIdx]?.setTelemetryPrimary(false)
            filterProcessors[otherIdx]?.resetFilter()
            assignAudioFocusTo(activeIdx)
        }
        publishCrossfadeState(false)
    }

    private fun prepareStandbyQueueForIncoming(
        oldPlayer: ExoPlayer,
        standbyPlayer: ExoPlayer,
        nextIndex: Int,
        incomingItem: MediaItem,
        startPositionMs: Long = 0L,
        initialPlaybackParameters: androidx.media3.common.PlaybackParameters? = null,
        insertIntoQueue: Boolean = false
    ) {
        val rawQueue = MutableList(oldPlayer.mediaItemCount) { idx -> oldPlayer.getMediaItemAt(idx) }
        val fullQueue = if (insertIntoQueue) {
            val curIdx = oldPlayer.currentMediaItemIndex.coerceIn(0, (rawQueue.size - 1).coerceAtLeast(0))
            val insertAt = if (rawQueue.isEmpty()) 0 else (curIdx + 1).coerceIn(0, rawQueue.size)
            val rebuilt = mutableListOf<MediaItem>()
            for (i in rawQueue.indices) {
                if (i == insertAt) rebuilt.add(incomingItem)
                val item = rawQueue[i]
                if (i <= curIdx || item.mediaId != incomingItem.mediaId) {
                    rebuilt.add(item)
                }
            }
            if (insertAt >= rawQueue.size) rebuilt.add(incomingItem)
            rebuilt
        } else {
            rawQueue
        }
        val targetPlayIdx = if (insertIntoQueue) {
            val curIdx = oldPlayer.currentMediaItemIndex.coerceIn(0, (rawQueue.size - 1).coerceAtLeast(0))
            if (rawQueue.isEmpty()) 0 else (curIdx + 1).coerceIn(0, fullQueue.lastIndex)
        } else {
            nextIndex
        }
        val sameAsOutgoing = incomingItem.mediaId.isNotBlank() &&
            incomingItem.mediaId == oldPlayer.currentMediaItem?.mediaId
        if (sameAsOutgoing && targetPlayIdx in fullQueue.indices) {
            val extras = Bundle(incomingItem.mediaMetadata.extras ?: Bundle.EMPTY).apply {
                putBoolean(EXTRA_BYPASS_DISK_CACHE, true)
            }
            fullQueue[targetPlayIdx] = incomingItem.buildUpon()
                .setCustomCacheKey(null)
                .setMediaMetadata(
                    incomingItem.mediaMetadata.buildUpon()
                        .setExtras(extras)
                        .build()
                )
                .build()
        }
        standbyPlayer.apply {
            setAudioAttributes(musicAudioAttributes, false)
            repeatMode = oldPlayer.repeatMode
            shuffleModeEnabled = false
            playbackParameters = initialPlaybackParameters ?: oldPlayer.playbackParameters
            skipSilenceEnabled = prefsManager.skipSilent
            volume = 0f
            playWhenReady = false
            setMediaItems(fullQueue, targetPlayIdx, startPositionMs.coerceAtLeast(0L))
            prepare()
        }
    }

    private fun startCrossfadeMonitor() {
        crossfadeMonitorJob?.cancel()
        crossfadeMonitorJob = serviceScope.launch {
            var nextDelayMs = 60L
            var bufferingStallStartMs = 0L
            var lastBufferingPosMs = -1L
            var lastBufferingBufPosMs = -1L
            var lastBufferingMediaId: String? = null
            var stallRecoveryAttempts = 0

            while (isActive) {
                delay(nextDelayMs)
                nextDelayMs = 450L

                val activePlayer = players[activePlayerIndex] ?: continue

                // Stuck-buffer watchdog: detects silent mid-song stalls (playWhenReady=true, STATE_BUFFERING
                // with zero position or buffer progress for >=8.5s) and forces fresh URL recovery automatically.
                val liveState = activePlayer.playbackState
                val liveMediaId = activePlayer.currentMediaItem?.mediaId
                val liveScheme = activePlayer.currentMediaItem?.localConfiguration?.uri?.scheme
                val isLocalPlayback = liveScheme.equals("file", ignoreCase = true) ||
                    liveScheme.equals("content", ignoreCase = true) ||
                    (!liveMediaId.isNullOrBlank() && !liveScheme.equals("ytvideo", ignoreCase = true) && findLocalDownloadedFile(liveMediaId) != null)
                if (!isCrossfading &&
                    !isLocalPlayback &&
                    activePlayer.playWhenReady &&
                    liveState == Player.STATE_BUFFERING &&
                    !prefsManager.offlineMode &&
                    !liveMediaId.isNullOrBlank()
                ) {
                    val nowMs = android.os.SystemClock.elapsedRealtime()
                    val posNow = activePlayer.currentPosition.coerceAtLeast(0L)
                    val bufNow = activePlayer.bufferedPosition.coerceAtLeast(0L)
                    val progressed = liveMediaId != lastBufferingMediaId ||
                        posNow > lastBufferingPosMs + 150L ||
                        bufNow > lastBufferingBufPosMs + 250L
                    if (progressed || bufferingStallStartMs == 0L) {
                        if (liveMediaId != lastBufferingMediaId) {
                            stallRecoveryAttempts = 0
                        }
                        bufferingStallStartMs = nowMs
                        lastBufferingPosMs = posNow
                        lastBufferingBufPosMs = bufNow
                        lastBufferingMediaId = liveMediaId
                    } else if (nowMs - bufferingStallStartMs >= 8_500L && isNetworkCurrentlyConnected()) {
                        val isVideo = activePlayer.currentMediaItem?.localConfiguration?.uri?.scheme
                            .equals("ytvideo", ignoreCase = true)
                        bufferingStallStartMs = nowMs
                        if (stallRecoveryAttempts < 2) {
                            stallRecoveryAttempts++
                            YouTubeStreamResolver.getResolvedSpec(liveMediaId, isVideo)?.let { stalledSpec ->
                                failedClientsByMediaId
                                    .getOrPut(liveMediaId) { ConcurrentHashMap.newKeySet() }
                                    .add(stalledSpec.sourceClient)
                            }
                            evictUrlCacheFor(liveMediaId)
                            val curIdx = activePlayer.currentMediaItemIndex
                            com.example.ecodot.util.EcoDotAppLogger.log(
                                com.example.ecodot.util.LogCategory.PLAYBACK,
                                "StallWatchdog",
                                "Recovering stuck buffer on $liveMediaId @ ${posNow}ms (attempt #$stallRecoveryAttempts)",
                                level = "W"
                            )
                            if (curIdx != C.INDEX_UNSET) {
                                activePlayer.seekTo(curIdx, posNow)
                                activePlayer.playWhenReady = true
                                activePlayer.prepare()
                                activePlayer.play()
                            }
                        } else {
                            stallRecoveryAttempts = 0
                            val stallErr = PlaybackException(
                                "Stream buffering stalled on $liveMediaId @ ${posNow}ms",
                                null,
                                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                            )
                            handleActivePlayerError(activePlayer, stallErr)
                        }
                    }
                    nextDelayMs = 600L
                    continue
                } else {
                    bufferingStallStartMs = 0L
                    lastBufferingPosMs = -1L
                    lastBufferingBufPosMs = -1L
                    if (liveState == Player.STATE_READY) {
                        stallRecoveryAttempts = 0
                    }
                }

                if (!activePlayer.playWhenReady || liveState != Player.STATE_READY) {
                    nextDelayMs = 600L
                    continue
                }

                val duration = activePlayer.duration
                val currentPos = activePlayer.currentPosition
                if (duration != C.TIME_UNSET && currentPos != C.TIME_UNSET && duration > 0L) {
                    val remaining = duration - currentPos
                    val nextIndex = getNextCrossfadeIndex(activePlayer)
                    val policy = resolveTransitionPolicy(activePlayer, nextIndex, duration)

                    // 0. SponsorBlock auto-skip (crossfades smoothly instead of seeking past EOF if tail outro overlaps)
                    val enabledCategories = prefsManager.sponsorBlockCategories
                    val hasSponsorSegments = prefsManager.sponsorBlockEnabled &&
                        enabledCategories.isNotEmpty() &&
                        currentSponsorSegments.isNotEmpty()
                    if (hasSponsorSegments) {
                        nextDelayMs = 150L
                        val segment = currentSponsorSegments.firstOrNull { seg ->
                            seg.category in enabledCategories && currentPos in seg.start until seg.end
                        }
                        if (segment != null) {
                            if (nextIndex != null && !isCrossfading &&
                                PlaybackStability.shouldCrossfadeInsteadOfSponsorSkip(
                                    segmentEndMs = segment.end,
                                    segmentStartMs = segment.start,
                                    trackDurationMs = duration,
                                    crossfadeEnabled = policy.shouldTransition,
                                    crossfadeMs = policy.fadeMs,
                                    hasNextTrack = true
                                )
                            ) {
                                val fadeMs = policy.fadeMs.coerceIn(1_000L, remaining.coerceAtLeast(1_000L))
                                triggerCrossfade(
                                    oldPlayer = activePlayer,
                                    nextIndex = nextIndex,
                                    durationMs = fadeMs,
                                    useAppleAutoMix = policy.useAppleAutoMix
                                )
                                continue
                            } else if (lastSkippedSegmentStart != segment.start) {
                                lastSkippedSegmentStart = segment.start
                                Log.i(TAG, "SponsorBlock: auto-skipping [${segment.category}] from ${segment.start}ms to ${segment.end}ms")
                                activePlayer.seekTo((segment.end + 50L).coerceAtMost((duration - 100L).coerceAtLeast(0L)))
                            }
                        } else if (lastSkippedSegmentStart != null) {
                            val inAny = currentSponsorSegments.any { it.category in enabledCategories && currentPos in it.start until it.end }
                            if (!inAny) lastSkippedSegmentStart = null
                        }
                    }

                    if (nextIndex != null && !policy.shouldTransition && remaining in 1_500L..45_000L) {
                        val nextItem = activePlayer.getMediaItemAt(nextIndex)
                        val nextIsVideo = nextItem.localConfiguration?.uri?.scheme.equals("ytvideo", ignoreCase = true)
                        preCacheTrack(nextItem.mediaId, nextIsVideo)
                    }

                    // 2. Dual-Deck Pre-Staging + Equal-Power / DJ Crossfade / Apple AutoMix (Audio-Only)
                    if (!prefsManager.crossfadeEnabled && !prefsManager.appleAutoMixEnabled) {
                        if (stagedDeckIndex != null) clearStagedCrossfade()
                        if (isCrossfading) abortCrossfade(keepActivePlayer = true)
                        if (activePlayer.skipSilenceEnabled != prefsManager.skipSilent) {
                            activePlayer.skipSilenceEnabled = prefsManager.skipSilent
                        }
                    } else if (!isCrossfading) {
                        val currentItem = activePlayer.currentMediaItem
                        if (!policy.shouldTransition || policy.fadeMs <= 0L || currentItem == null) {
                            if (stagedDeckIndex != null) clearStagedCrossfade()
                            if (activePlayer.skipSilenceEnabled != prefsManager.skipSilent) {
                                activePlayer.skipSilenceEnabled = prefsManager.skipSilent
                            }
                        } else {
                            // Give video & AutoMix related candidate analysis generous staging headroom
                            val nextItemIsVideo = nextIndex?.let { idx ->
                                activePlayer.getMediaItemAt(idx).localConfiguration?.uri?.scheme
                                    .equals("ytvideo", ignoreCase = true)
                            } == true
                            val leadWindowMs = when {
                                policy.useAppleAutoMix -> 26_000L
                                nextItemIsVideo -> 20_000L
                                else -> 16_000L
                            }
                            val stagingThresholdMs = (policy.fadeMs + leadWindowMs)
                                .coerceAtMost((duration * 0.78).toLong().coerceAtLeast(policy.fadeMs + 2_000L))

                            if (remaining <= policy.fadeMs + 2_500L && policy.useAppleAutoMix) {
                                nextDelayMs = 55L
                            } else if (remaining <= stagingThresholdMs + 4_000L) {
                                nextDelayMs = 100L
                            }

                            // Prevent Skip Silence from eating a quiet song outro before crossfade / AutoMix can trigger
                            if (remaining <= policy.fadeMs + 5_000L && activePlayer.skipSilenceEnabled) {
                                activePlayer.skipSilenceEnabled = false
                            }

                            val alreadyStagedForActiveTrack = if (policy.useAppleAutoMix) {
                                stagedAutoMixSourceMediaId == currentItem.mediaId
                            } else {
                                nextIndex != null && stagedTargetMediaId == activePlayer.getMediaItemAt(nextIndex).mediaId
                            }

                            if (remaining > stagingThresholdMs + 4_000L && stagedDeckIndex != null) {
                                // User scrubbed backward before staging window
                                clearStagedCrossfade()
                            } else if (remaining in 700L..stagingThresholdMs &&
                                !alreadyStagedForActiveTrack &&
                                currentPos > 600L
                            ) {
                                if (policy.useAppleAutoMix) {
                                    stageNextDeckForAutoMix(activePlayer, currentItem)
                                } else if (nextIndex != null) {
                                    stageNextDeckForCrossfade(
                                        oldPlayer = activePlayer,
                                        nextIndex = nextIndex,
                                        targetItem = activePlayer.getMediaItemAt(nextIndex)
                                    )
                                }
                            }

                            if (remaining in 50L..policy.fadeMs &&
                                currentPos > 1_200L &&
                                remaining <= (duration * 0.65).toLong()
                            ) {
                                val beatAlignedToTrigger = if (policy.useAppleAutoMix) {
                                    val beatDelay = PlaybackAudioTelemetry.beatTracker.predictNextBeatDelayMs(
                                        nowMs = System.nanoTime() / 1_000_000L,
                                        minDelayMs = 20L,
                                        maxDelayMs = 950L
                                    )
                                    val headroomFloorMs = (policy.fadeMs - 950L).coerceAtLeast(1_500L)
                                    beatDelay < 0L || beatDelay <= 85L || remaining <= headroomFloorMs
                                } else {
                                    true
                                }
                                if (beatAlignedToTrigger) {
                                    val clampedDuration = remaining.coerceIn(500L, policy.fadeMs)
                                    triggerCrossfade(
                                        oldPlayer = activePlayer,
                                        nextIndex = nextIndex ?: C.INDEX_UNSET,
                                        durationMs = clampedDuration,
                                        useAppleAutoMix = policy.useAppleAutoMix
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun resolveAndAnalyzeTrackForStaging(
        mediaId: String,
        targetIsVideo: Boolean,
        localUri: android.net.Uri?,
        analyzeIntro: Boolean,
        timeoutMs: Long = 3_200L
    ): AutoMixAudioAnalysis? {
        val activeQuality = NetworkOptimization.resolveEffectiveAudioQuality(
            prefsManager.audioQuality,
            prefsManager.dataSaver
        )
        val cacheKey = if (targetIsVideo) {
            "${mediaId}_true_${prefsManager.videoQuality.name}"
        } else {
            "${mediaId}_false_${activeQuality.name}"
        }
        val localDownloadedFile = if (!targetIsVideo) findLocalDownloadedFile(mediaId) else null
        val nowMs = System.currentTimeMillis()
        val cached = urlCache[cacheKey]
        val needResolve = !prefsManager.offlineMode &&
            (targetIsVideo || localDownloadedFile == null) &&
            (cached == null || !cached.isValid(nowMs, URL_CACHE_TTL_MS))

        if (needResolve) {
            withContext(Dispatchers.IO) {
                val allowManifests = !targetIsVideo || mediaId !in disableManifestsForVideoIds
                val spec = repository.resolveYouTubeStreamSpec(
                    videoId = mediaId,
                    quality = activeQuality,
                    videoQuality = prefsManager.videoQuality,
                    isVideo = targetIsVideo,
                    preferDirectFirst = prefsManager.dataSaver || preferDirectFallbackIds.contains(mediaId),
                    excludeClients = failedClientsByMediaId[mediaId]?.toSet().orEmpty(),
                    allowManifests = allowManifests,
                    preferCompatH264 = true
                )
                if (spec != null) {
                    urlCache[cacheKey] = CachedUrl(spec, System.currentTimeMillis(), spec.expiresAtMs)
                    YouTubeStreamResolver.putResolvedSpec(spec)
                }
            }
        }
        if (!analyzeIntro || targetIsVideo) return null

        val resolvedSpec = urlCache[cacheKey]?.spec
        val introSource: String? = when {
            localDownloadedFile != null -> localDownloadedFile.absolutePath
            prefsManager.dataSaver -> null
            resolvedSpec != null &&
                (resolvedSpec.container == StreamContainer.PROGRESSIVE ||
                    resolvedSpec.container == StreamContainer.MERGED_ADAPTIVE) ->
                resolvedSpec.audioUrl ?: resolvedSpec.url
            else -> {
                val rawUri = localUri?.toString().orEmpty()
                rawUri.takeIf { it.startsWith("file://") || it.startsWith("/") }
                    ?.let { android.net.Uri.parse(it).path ?: it }
            }
        }
        if (introSource == null) return null

        val scanHeaders = if (introSource.startsWith("http", ignoreCase = true)) {
            mapOf(
                "User-Agent" to PooledOkHttpDataSource.resolveUserAgentForUrl(
                    introSource,
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36"
                )
            )
        } else {
            emptyMap()
        }
        return AppleAutoMixEngine.analyzeTrackIntroSafe(
            dataSource = introSource,
            headers = scanHeaders,
            totalDurationMs = 0L,
            maxScanMs = 14_000L,
            timeoutMs = timeoutMs,
            httpClient = EcoDotHttp.getStreamingClient(this),
            cacheDir = cacheDir
        )
    }

    /**
     * Searches similar / related music tracks for [sourceItem] (ignoring any passive queue order),
     * analyzes intro beats + sonic energy for the top 2 candidates via fast cancellable OkHttp ranges,
     * and returns the best tune-matched track.
     */
    private suspend fun discoverAndAnalyzeBestAutoMixMatch(
        sourceItem: MediaItem,
        analysisBudgetMs: Long = 2_400L
    ): Pair<MediaItem, AutoMixAudioAnalysis?>? = withContext(Dispatchers.IO) {
        val seedId = sourceItem.mediaId
        if (seedId.isBlank()) return@withContext null

        val seedTitle = sourceItem.mediaMetadata.title?.toString().orEmpty()
        val seedArtist = sourceItem.mediaMetadata.artist?.toString().orEmpty()
        val excluded = recentAutoMixIds.toHashSet().apply { add(seedId) }

        val preWarmed = preFetchedAutoMixTracks[seedId].orEmpty()
        val onlineCandidates = if (preWarmed.isNotEmpty()) {
            preWarmed
        } else if (!prefsManager.offlineMode && !seedId.startsWith("/") && !seedId.startsWith("content://")) {
            var related = runCatching { repository.getYouTubeRelatedTracks(seedId) }.getOrDefault(emptyList())
            if (related.isEmpty()) {
                val query = "$seedTitle $seedArtist".trim()
                if (query.isNotBlank()) {
                    related = runCatching { repository.searchYouTube(query) }.getOrDefault(emptyList())
                }
            }
            if (related.isNotEmpty()) {
                preFetchedAutoMixTracks[seedId] = related
            }
            related
        } else {
            emptyList()
        }

        val libraryFallback = if (onlineCandidates.isEmpty() || prefsManager.offlineMode) {
            runCatching { repository.getAllLibraryTracksSnapshot() }
                .getOrDefault(emptyList())
                .filter { !it.path.startsWith("ytvideo://", ignoreCase = true) }
        } else {
            emptyList()
        }

        val combinedPool = (onlineCandidates + libraryFallback).distinctBy { it.id }
        val nonRepeated = combinedPool.filter { it.id !in excluded }
        val pool = if (nonRepeated.isNotEmpty()) nonRepeated else combinedPool.filter { it.id != seedId }
        if (pool.isEmpty()) {
            Log.w(TAG, "AutoMix: no candidate pool found for $seedId")
            return@withContext null
        }

        val candidates = pool
            .sortedByDescending { AppleAutoMixEngine.isLikelyMusicAudioTrack(it.title, it.artist, it.duration) }
            .take(3)

        val analyzedList = withTimeoutOrNull(analysisBudgetMs) {
            coroutineScope {
                candidates.take(2).mapIndexed { idx, cand ->
                    async {
                        val analysis = runCatching {
                            val localPath = findLocalDownloadedFile(cand.id)?.absolutePath
                                ?: cand.path.takeIf { it.startsWith("/") }
                            val uri = localPath?.let { android.net.Uri.fromFile(File(it)) }
                            resolveAndAnalyzeTrackForStaging(
                                mediaId = cand.id,
                                targetIsVideo = false,
                                localUri = uri,
                                analyzeIntro = !prefsManager.dataSaver,
                                timeoutMs = 2_000L
                            )
                        }.getOrNull()
                        Triple(cand, idx, analysis)
                    }
                }.awaitAll()
            }
        } ?: candidates.take(2).mapIndexed { idx, cand -> Triple(cand, idx, null) }

        val (outBpm, outConf) = PlaybackAudioTelemetry.beatTracker.estimateCurrentBpm()
        val outRms = filterProcessors[activePlayerIndex]?.smoothedRms ?: PlaybackAudioTelemetry.rmsLevel
        val candidateInputs = analyzedList.map { (track, idx, analysis) ->
            AutoMixCandidateInput(
                id = track.id,
                title = track.title,
                artist = track.artist,
                durationMs = track.duration,
                analysis = analysis,
                initialOrderIndex = idx
            )
        }
        val winnerInput = AppleAutoMixEngine.selectBestTuneMatchCandidate(
            seedArtist = seedArtist,
            outgoingBpm = outBpm,
            outgoingConfidence = outConf,
            outgoingRms = outRms,
            candidates = candidateInputs
        ) ?: return@withContext null

        val winnerTriple = analyzedList.firstOrNull { it.first.id == winnerInput.id } ?: return@withContext null
        val winnerTrack = winnerTriple.first
        runCatching { repository.saveTracks(listOf(winnerTrack)) }
        Log.i(
            TAG,
            "AutoMix: matched $seedId (outBpm=$outBpm) -> ${winnerTrack.id} [${winnerTrack.title}] (inBpm=${winnerTriple.third?.bpm ?: 0f}, cue=${winnerTriple.third?.cueEntryMs ?: 0L}ms)"
        )
        buildAudioMediaItemFromTrack(winnerTrack) to winnerTriple.third
    }

    @OptIn(UnstableApi::class)
    private fun stageNextDeckForAutoMix(oldPlayer: ExoPlayer, sourceItem: MediaItem) {
        val nextDeck = 1 - activePlayerIndex
        val standbyPlayer = players[nextDeck] ?: return
        val sourceId = sourceItem.mediaId
        if (sourceId.isBlank()) return

        clearStagedCrossfade()
        stagedDeckIndex = nextDeck
        stagedAutoMixSourceMediaId = sourceId

        stagingJob = serviceScope.launch {
            try {
                val match = discoverAndAnalyzeBestAutoMixMatch(sourceItem, analysisBudgetMs = 3_800L)
                    ?: return@launch
                if (stagedAutoMixSourceMediaId != sourceId || isCrossfading) return@launch

                val (matchedItem, analysis) = match
                cancelPreCacheFor(matchedItem.mediaId)
                stagedTargetMediaId = matchedItem.mediaId
                stagedAutoMixMediaItem = matchedItem
                stagedIncomingAnalysis = analysis

                val userSpeed = prefsManager.playbackSpeed
                val userPitch = prefsManager.playbackPitch
                val initParams = if (analysis != null) {
                    val (outBpm, outConf) = PlaybackAudioTelemetry.beatTracker.estimateCurrentBpm()
                    val plan = AppleAutoMixEngine.computeAutoMixPlan(
                        outgoingBpm = outBpm,
                        outgoingConfidence = outConf,
                        incomingAnalysis = analysis,
                        userDurationSec = if (prefsManager.crossfadeEnabled) prefsManager.crossfadeDuration else 0,
                        nextBeatDelayMs = 0L,
                        baseCrossfadeDurationMs = 6_500L
                    )
                    val matchedSpeed = if (plan.shouldTempoMatch) {
                        (userSpeed * plan.tempoRatio).coerceIn(0.5f, 2.0f)
                    } else {
                        userSpeed
                    }
                    androidx.media3.common.PlaybackParameters(matchedSpeed, userPitch)
                } else {
                    androidx.media3.common.PlaybackParameters(userSpeed, userPitch)
                }

                filterProcessors[nextDeck]?.setFilter(
                    CrossfadeFilterAudioProcessor.FilterMode.HIGH_PASS,
                    PlaybackStability.DJ_HIGH_PASS_START_HZ
                )
                filterProcessors[nextDeck]?.setAutoMixTail(0f)
                filterProcessors[nextDeck]?.setTelemetryPrimary(false)

                prepareStandbyQueueForIncoming(
                    oldPlayer = oldPlayer,
                    standbyPlayer = standbyPlayer,
                    nextIndex = 0,
                    incomingItem = matchedItem,
                    startPositionMs = analysis?.cueEntryMs ?: 0L,
                    initialPlaybackParameters = initParams,
                    insertIntoQueue = true
                )
            } catch (_: CancellationException) {
                // Expected if song changed or AutoMix transitioned early
            } catch (e: Exception) {
                Log.w(TAG, "Apple AutoMix pre-stage failed for $sourceId", e)
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun stageNextDeckForCrossfade(
        oldPlayer: ExoPlayer,
        nextIndex: Int,
        targetItem: MediaItem
    ) {
        val nextDeck = 1 - activePlayerIndex
        val standbyPlayer = players[nextDeck] ?: return
        val targetMediaId = targetItem.mediaId
        clearStagedCrossfade()
        stagedDeckIndex = nextDeck
        stagedTargetMediaId = targetMediaId

        val fullQueueSize = oldPlayer.mediaItemCount
        if (nextIndex !in 0 until fullQueueSize) {
            clearStagedCrossfade()
            return
        }

        stagingJob = serviceScope.launch {
            try {
                // Cancel any active CacheWriter on targetMediaId so SimpleCache never stalls standbyPlayer.prepare()
                cancelPreCacheFor(targetMediaId)
                val targetIsVideo = targetItem.localConfiguration?.uri?.scheme
                    .equals("ytvideo", ignoreCase = true)
                resolveAndAnalyzeTrackForStaging(
                    mediaId = targetMediaId,
                    targetIsVideo = targetIsVideo,
                    localUri = targetItem.localConfiguration?.uri,
                    analyzeIntro = false
                )
                if (stagedTargetMediaId != targetMediaId || isCrossfading) return@launch
                stagedIncomingAnalysis = null

                val userSpeed = prefsManager.playbackSpeed
                val userPitch = prefsManager.playbackPitch
                val initParams = androidx.media3.common.PlaybackParameters(userSpeed, userPitch)

                // Pre-arm DJ high-pass BEFORE standbyPlayer.prepare() so pre-decoded initial PCM frames are already filtered
                if (prefsManager.crossfadeDjMode) {
                    filterProcessors[nextDeck]?.setFilter(
                        CrossfadeFilterAudioProcessor.FilterMode.HIGH_PASS,
                        PlaybackStability.DJ_HIGH_PASS_START_HZ
                    )
                } else {
                    filterProcessors[nextDeck]?.resetFilter()
                }
                filterProcessors[nextDeck]?.setAutoMixTail(0f)
                filterProcessors[nextDeck]?.setTelemetryPrimary(false)

                prepareStandbyQueueForIncoming(
                    oldPlayer = oldPlayer,
                    standbyPlayer = standbyPlayer,
                    nextIndex = nextIndex,
                    incomingItem = targetItem,
                    startPositionMs = 0L,
                    initialPlaybackParameters = initParams,
                    insertIntoQueue = false
                )
            } catch (_: CancellationException) {
                // Expected if playback stopped or crossfade took over staging
            } catch (e: Exception) {
                Log.w(TAG, "Crossfade pre-stage failed for $targetMediaId", e)
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun triggerCrossfade(
        oldPlayer: ExoPlayer,
        nextIndex: Int,
        durationMs: Long,
        useAppleAutoMix: Boolean = false
    ) {
        if (isCrossfading) return
        isCrossfading = true
        val oldIndex = activePlayerIndex
        val nextIndexDeck = 1 - oldIndex
        val newPlayer = players[nextIndexDeck] ?: run {
            publishCrossfadeState(false)
            return
        }

        val outgoingItem = oldPlayer.currentMediaItem
        val outgoingId = outgoingItem?.mediaId
        val outgoingArtUrl = outgoingItem?.mediaMetadata?.artworkUri?.toString()
        val curIsVideo = outgoingItem?.localConfiguration?.uri?.scheme.equals("ytvideo", ignoreCase = true)
        val wantAutoMix = useAppleAutoMix && prefsManager.appleAutoMixEnabled && !curIsVideo

        if (!wantAutoMix && nextIndex !in 0 until oldPlayer.mediaItemCount) {
            publishCrossfadeState(false)
            return
        }

        val matchingStaging = if (wantAutoMix) {
            stagedDeckIndex == nextIndexDeck && stagedAutoMixSourceMediaId == outgoingId
        } else {
            val itemAtNext = oldPlayer.getMediaItemAt(nextIndex)
            stagedDeckIndex == nextIndexDeck && stagedTargetMediaId == itemAtNext.mediaId
        }
        val activeStagingJob = if (matchingStaging) stagingJob else null
        val capturedStagedAutoMixItem = if (matchingStaging && wantAutoMix) stagedAutoMixMediaItem else null
        val capturedStagedAnalysis = if (matchingStaging) stagedIncomingAnalysis else null
        if (!matchingStaging) {
            stagingJob?.cancel()
            stagedIncomingAnalysis = null
            stagedAutoMixMediaItem = null
        }
        stagingJob = null
        stagedDeckIndex = null
        stagedTargetMediaId = null
        stagedAutoMixSourceMediaId = null

        val outProcessor = filterProcessors[oldIndex]
        val inProcessor = filterProcessors[nextIndexDeck]

        crossfadeJob?.cancel()
        crossfadeJob = serviceScope.launch {
            if (activeStagingJob != null && activeStagingJob.isActive) {
                withTimeoutOrNull(2_800L) {
                    activeStagingJob.join()
                }
            }

            val incomingPair: Pair<MediaItem, AutoMixAudioAnalysis?>? = if (wantAutoMix && outgoingItem != null) {
                val preResolved = stagedAutoMixMediaItem ?: capturedStagedAutoMixItem
                val preAnalysis = stagedIncomingAnalysis ?: capturedStagedAnalysis
                if (preResolved != null) {
                    preResolved to preAnalysis
                } else {
                    val quickWarmTrack = preFetchedAutoMixTracks[outgoingId]?.firstOrNull {
                        it.id != outgoingId && it.id !in recentAutoMixIds
                    } ?: preFetchedAutoMixTracks[outgoingId]?.firstOrNull { it.id != outgoingId }
                    if (quickWarmTrack != null) {
                        buildAudioMediaItemFromTrack(quickWarmTrack) to null
                    } else {
                        discoverAndAnalyzeBestAutoMixMatch(outgoingItem, analysisBudgetMs = 2_000L)
                    }
                }
            } else if (nextIndex in 0 until oldPlayer.mediaItemCount) {
                oldPlayer.getMediaItemAt(nextIndex) to null
            } else {
                null
            }

            stagedAutoMixMediaItem = null
            stagedIncomingAnalysis = null

            val chosenIncoming = incomingPair?.first ?: if (
                wantAutoMix && nextIndex in 0 until oldPlayer.mediaItemCount
            ) {
                oldPlayer.getMediaItemAt(nextIndex).takeIf {
                    !it.localConfiguration?.uri?.scheme.equals("ytvideo", ignoreCase = true)
                }
            } else null

            if (chosenIncoming == null) {
                abortCrossfade(keepActivePlayer = true)
                return@launch
            }

            val incomingItem = chosenIncoming
            val finalAnalysis = incomingPair?.second
            val incomingArtUrl = incomingItem.mediaMetadata.artworkUri?.toString()
            val nextIsVideo = incomingItem.localConfiguration?.uri?.scheme.equals("ytvideo", ignoreCase = true)
            val effectiveAutoMix = wantAutoMix && !nextIsVideo
            activeCrossfadeIncomingId = incomingItem.mediaId
            cancelPreCacheFor(incomingItem.mediaId)

            if (effectiveAutoMix) {
                recordAutoMixIds(outgoingId, incomingItem.mediaId)
            }

            val mixEnabled = prefsManager.crossfadeEnabled || (effectiveAutoMix && prefsManager.appleAutoMixEnabled)
            if (!oldPlayer.playWhenReady || !mixEnabled) {
                abortCrossfade(keepActivePlayer = true)
                return@launch
            }

            val userSpeed = prefsManager.playbackSpeed
            val userPitch = prefsManager.playbackPitch
            val (outBpm, outConf) = if (effectiveAutoMix) {
                PlaybackAudioTelemetry.beatTracker.estimateCurrentBpm()
            } else {
                0f to 0f
            }
            val autoMixPlan = if (effectiveAutoMix) {
                AppleAutoMixEngine.computeAutoMixPlan(
                    outgoingBpm = outBpm,
                    outgoingConfidence = outConf,
                    incomingAnalysis = finalAnalysis,
                    userDurationSec = if (prefsManager.crossfadeEnabled) prefsManager.crossfadeDuration else 0,
                    nextBeatDelayMs = 0L,
                    baseCrossfadeDurationMs = durationMs
                )
            } else null

            val matchedStartSpeed = if (effectiveAutoMix && autoMixPlan?.shouldTempoMatch == true) {
                (userSpeed * autoMixPlan.tempoRatio).coerceIn(0.5f, 2.0f)
            } else userSpeed
            val initialParams = androidx.media3.common.PlaybackParameters(matchedStartSpeed, userPitch)
            val userParams = androidx.media3.common.PlaybackParameters(userSpeed, userPitch)
            val useDjSweeps = effectiveAutoMix || prefsManager.crossfadeDjMode

            val alreadyPreparedForIncoming = newPlayer.currentMediaItem?.mediaId == incomingItem.mediaId &&
                newPlayer.playbackState != Player.STATE_IDLE &&
                newPlayer.playerError == null

            if (!alreadyPreparedForIncoming) {
                if (useDjSweeps) {
                    inProcessor?.setFilter(
                        CrossfadeFilterAudioProcessor.FilterMode.HIGH_PASS,
                        PlaybackStability.DJ_HIGH_PASS_START_HZ
                    )
                } else {
                    inProcessor?.resetFilter()
                }
                inProcessor?.setAutoMixTail(0f)
                prepareStandbyQueueForIncoming(
                    oldPlayer = oldPlayer,
                    standbyPlayer = newPlayer,
                    nextIndex = nextIndex.coerceAtLeast(0),
                    incomingItem = incomingItem,
                    startPositionMs = if (effectiveAutoMix) (finalAnalysis?.cueEntryMs ?: 0L) else 0L,
                    initialPlaybackParameters = initialParams,
                    insertIntoQueue = effectiveAutoMix
                )
            } else {
                newPlayer.playbackParameters = initialParams
            }

            val waitStart = android.os.SystemClock.elapsedRealtime()
            while (newPlayer.playbackState != Player.STATE_READY) {
                val stillMixEnabled = prefsManager.crossfadeEnabled ||
                    (effectiveAutoMix && prefsManager.appleAutoMixEnabled)
                if (!oldPlayer.playWhenReady || !stillMixEnabled) {
                    abortCrossfade(keepActivePlayer = true)
                    return@launch
                }
                if (newPlayer.playerError != null ||
                    oldPlayer.playbackState == Player.STATE_ENDED ||
                    android.os.SystemClock.elapsedRealtime() - waitStart > 6000L
                ) {
                    if (newPlayer.playerError == null) {
                        newPlayer.volume = 1f
                        newPlayer.playbackParameters = userParams
                        newPlayer.skipSilenceEnabled = prefsManager.skipSilent
                        outProcessor?.resetFilter()
                        inProcessor?.resetFilter()
                        switchSessionToDeck(nextIndexDeck)
                        newPlayer.playWhenReady = true
                        newPlayer.play()
                        assignAudioFocusTo(nextIndexDeck)
                        effectManager?.updateAudioSessionId(newPlayer.audioSessionId)
                        onTrackActivated(newPlayer, incomingItem)
                        startLyricsNotificationUpdater()
                        updateNotification()
                        oldPlayer.playWhenReady = false
                        oldPlayer.stop()
                        oldPlayer.clearMediaItems()
                        oldPlayer.volume = 1f
                        oldPlayer.playbackParameters = userParams
                        oldPlayer.skipSilenceEnabled = prefsManager.skipSilent
                        publishCrossfadeState(false)
                    } else {
                        abortCrossfade(keepActivePlayer = true)
                        if (oldPlayer.playbackState == Player.STATE_ENDED &&
                            nextIndex in 0 until oldPlayer.mediaItemCount
                        ) {
                            oldPlayer.seekToDefaultPosition(nextIndex)
                            oldPlayer.playWhenReady = true
                            oldPlayer.prepare()
                            oldPlayer.play()
                        }
                    }
                    return@launch
                }
                delay(25)
            }

            // Ensure standby player has comfortable pre-buffered headroom before fade opens so AudioTrack never stalls mid-mix
            val bufferWaitStart = android.os.SystemClock.elapsedRealtime()
            while (true) {
                val stillMixEnabled = prefsManager.crossfadeEnabled ||
                    (effectiveAutoMix && prefsManager.appleAutoMixEnabled)
                if (!oldPlayer.playWhenReady || !stillMixEnabled) {
                    abortCrossfade(keepActivePlayer = true)
                    return@launch
                }
                val outRem = if (oldPlayer.duration != C.TIME_UNSET && oldPlayer.currentPosition != C.TIME_UNSET) {
                    oldPlayer.duration - oldPlayer.currentPosition
                } else 5_000L
                val bufferedAheadMs = (newPlayer.bufferedPosition - newPlayer.currentPosition).coerceAtLeast(0L)
                if (bufferedAheadMs >= 3_800L ||
                    newPlayer.bufferedPercentage >= 92 ||
                    outRem <= 2_600L ||
                    android.os.SystemClock.elapsedRealtime() - bufferWaitStart >= 1_400L ||
                    oldPlayer.playbackState == Player.STATE_ENDED
                ) {
                    break
                }
                delay(35)
            }

            val stillMixEnabled = prefsManager.crossfadeEnabled ||
                (effectiveAutoMix && prefsManager.appleAutoMixEnabled)
            if (!oldPlayer.playWhenReady || !stillMixEnabled) {
                abortCrossfade(keepActivePlayer = true)
                return@launch
            }
            if (oldPlayer.playbackState == Player.STATE_ENDED) {
                newPlayer.volume = 1f
                newPlayer.playbackParameters = userParams
                newPlayer.skipSilenceEnabled = prefsManager.skipSilent
                outProcessor?.resetFilter()
                inProcessor?.resetFilter()
                switchSessionToDeck(nextIndexDeck)
                newPlayer.playWhenReady = true
                newPlayer.play()
                assignAudioFocusTo(nextIndexDeck)
                effectManager?.updateAudioSessionId(newPlayer.audioSessionId)
                onTrackActivated(newPlayer, incomingItem)
                startLyricsNotificationUpdater()
                updateNotification()
                oldPlayer.playWhenReady = false
                oldPlayer.stop()
                oldPlayer.clearMediaItems()
                oldPlayer.volume = 1f
                oldPlayer.playbackParameters = userParams
                oldPlayer.skipSilenceEnabled = prefsManager.skipSilent
                publishCrossfadeState(false)
                return@launch
            }

            // Use exact remaining tail if pre-buffering ate part of the window
            val liveRemaining = (oldPlayer.duration - oldPlayer.currentPosition).takeIf {
                oldPlayer.duration != C.TIME_UNSET && oldPlayer.currentPosition != C.TIME_UNSET && it > 350L
            } ?: durationMs
            val targetFadeMax = if (effectiveAutoMix && autoMixPlan != null) autoMixPlan.fadeDurationMs else durationMs
            val actualFadeMs = liveRemaining.coerceIn(500L, targetFadeMax.coerceAtLeast(durationMs))

            // Keep AudioFocus on oldPlayer until fade ends so AudioManager never sends a focus blip
            // mid-mix; swap MediaSession + VideoSurface cleanly to newPlayer right before starting it.
            val initialStep = PlaybackStability.computeCrossfadeMixStep(0f, useDjSweeps)
            newPlayer.volume = 0f
            newPlayer.playbackParameters = initialParams
            newPlayer.skipSilenceEnabled = prefsManager.skipSilent
            if (initialStep.outgoingLowPassHz != null && initialStep.incomingHighPassHz != null) {
                outProcessor?.setFilter(
                    CrossfadeFilterAudioProcessor.FilterMode.LOW_PASS,
                    initialStep.outgoingLowPassHz
                )
                inProcessor?.setFilter(
                    CrossfadeFilterAudioProcessor.FilterMode.HIGH_PASS,
                    initialStep.incomingHighPassHz
                )
            } else {
                outProcessor?.resetFilter()
                inProcessor?.resetFilter()
            }
            outProcessor?.setAutoMixTail(0f)
            inProcessor?.setAutoMixTail(0f)

            switchSessionToDeck(nextIndexDeck)
            newPlayer.playWhenReady = true
            newPlayer.play()
            publishCrossfadeState(
                active = true,
                durationMs = actualFadeMs,
                autoMix = effectiveAutoMix,
                beatMatched = autoMixPlan?.shouldTempoMatch == true,
                matchedBpm = autoMixPlan?.matchedBpm ?: 0f,
                outgoingTrackId = outgoingId,
                incomingTrackId = incomingItem.mediaId,
                outgoingArtUrl = outgoingArtUrl,
                incomingArtUrl = incomingArtUrl
            )
            Log.i(
                TAG,
                "Mix started: autoMix=$effectiveAutoMix fadeMs=$actualFadeMs out=$outgoingId in=${incomingItem.mediaId} beatMatched=${autoMixPlan?.shouldTempoMatch}"
            )
            onTrackActivated(newPlayer, incomingItem)
            startLyricsNotificationUpdater()
            updateNotification()

            var elapsedFadeMs = 0L
            var lastTickMs = android.os.SystemClock.elapsedRealtime()
            var lastTempoStepMs = 0L
            var appliedSpeed = matchedStartSpeed
            var wasFilterActive = useDjSweeps
            var fadeBufferingSinceMs = 0L

            while (isActive && elapsedFadeMs < actualFadeMs) {
                val nowMs = android.os.SystemClock.elapsedRealtime()
                val deltaMs = (nowMs - lastTickMs).coerceIn(0L, 120L)
                lastTickMs = nowMs

                // Pause/resume both decks in lockstep whether triggered by UI controls or focus loss
                if (!newPlayer.playWhenReady && oldPlayer.playWhenReady) {
                    oldPlayer.pause()
                } else if (newPlayer.playWhenReady && !oldPlayer.playWhenReady && oldPlayer.playbackState != Player.STATE_ENDED) {
                    oldPlayer.play()
                }

                if (newPlayer.playWhenReady) {
                    // Hold mix progression briefly if decoder/CDN hits rare BUFFERING, but never trap the loop indefinitely.
                    if (newPlayer.playbackState == Player.STATE_BUFFERING) {
                        if (fadeBufferingSinceMs == 0L) fadeBufferingSinceMs = nowMs
                        val stalledForMs = nowMs - fadeBufferingSinceMs
                        val stallLimitMs = if (oldPlayer.playbackState == Player.STATE_ENDED) 2_500L else 4_500L
                        if (stalledForMs >= stallLimitMs) {
                            com.example.ecodot.util.EcoDotAppLogger.log(
                                com.example.ecodot.util.LogCategory.PLAYBACK,
                                "Crossfade",
                                "Incoming deck buffered too long (${stalledForMs}ms) during mix; forcing handoff",
                                level = "W"
                            )
                            break
                        }
                    } else {
                        fadeBufferingSinceMs = 0L
                        elapsedFadeMs += deltaMs
                    }
                    val progress = (elapsedFadeMs.toFloat() / actualFadeMs.toFloat()).coerceIn(0f, 1f)
                    val djNow = effectiveAutoMix || prefsManager.crossfadeDjMode
                    val step = PlaybackStability.computeCrossfadeMixStep(progress, djNow)
                    val duckScale = if (duckedByAudioFocus) 0.28f else 1f

                    if (oldPlayer.playbackState != Player.STATE_ENDED) {
                        oldPlayer.volume = step.outgoingVolume * duckScale
                    }
                    newPlayer.volume = step.incomingVolume * duckScale

                    if (djNow) {
                        val lp = step.outgoingLowPassHz
                        if (lp != null) {
                            outProcessor?.setFilter(CrossfadeFilterAudioProcessor.FilterMode.LOW_PASS, lp)
                        }
                        val hp = step.incomingHighPassHz
                        if (hp != null) {
                            inProcessor?.setFilter(CrossfadeFilterAudioProcessor.FilterMode.HIGH_PASS, hp)
                        } else {
                            inProcessor?.setFilter(CrossfadeFilterAudioProcessor.FilterMode.NONE, 20f)
                        }
                    } else if (wasFilterActive) {
                        outProcessor?.resetFilter()
                        inProcessor?.resetFilter()
                    }
                    wasFilterActive = djNow

                    if (effectiveAutoMix && autoMixPlan != null) {
                        outProcessor?.setAutoMixTail(
                            AppleAutoMixEngine.computeOutroReverbMix(
                                progress = progress,
                                maxWetMix = autoMixPlan.outgoingReverbMaxMix
                            )
                        )
                        // Limit Sonic tempo-glide writes to 3 smooth macro steps (>=750ms) so AudioTrack never stutters
                        if (autoMixPlan.shouldTempoMatch &&
                            kotlin.math.abs(matchedStartSpeed - userSpeed) >= 0.018f &&
                            (elapsedFadeMs - lastTempoStepMs >= 750L || progress >= 0.96f)
                        ) {
                            lastTempoStepMs = elapsedFadeMs
                            val desiredSpeed = AppleAutoMixEngine.computeTempoGlideSpeed(
                                progress = progress,
                                startSpeed = matchedStartSpeed,
                                targetSpeed = userSpeed
                            )
                            if (kotlin.math.abs(desiredSpeed - appliedSpeed) >= 0.015f) {
                                appliedSpeed = desiredSpeed
                                newPlayer.playbackParameters =
                                    androidx.media3.common.PlaybackParameters(desiredSpeed, userPitch)
                            }
                        }
                    }
                }
                delay(25)
            }

            newPlayer.volume = 1f
            newPlayer.playbackParameters = userParams
            newPlayer.skipSilenceEnabled = prefsManager.skipSilent
            inProcessor?.resetFilter()
            outProcessor?.resetFilter()
            // Preserve any endless-queue items appended to oldPlayer after staging began without duplicating
            val oldIds = List(oldPlayer.mediaItemCount) { idx -> oldPlayer.getMediaItemAt(idx).mediaId }
            val newIds = List(newPlayer.mediaItemCount) { idx -> newPlayer.getMediaItemAt(idx).mediaId }
            val unsyncedTailItems = PlaybackStability.extractUnsyncedTailIds(oldIds, newIds) { idx ->
                oldPlayer.getMediaItemAt(idx)
            }
            if (unsyncedTailItems.isNotEmpty()) {
                newPlayer.addMediaItems(unsyncedTailItems)
            }
            oldPlayer.playWhenReady = false
            oldPlayer.stop()
            oldPlayer.clearMediaItems()
            oldPlayer.volume = 1f
            oldPlayer.playbackParameters = userParams
            oldPlayer.skipSilenceEnabled = prefsManager.skipSilent
            assignAudioFocusTo(nextIndexDeck)
            effectManager?.updateAudioSessionId(newPlayer.audioSessionId)
            publishCrossfadeState(false)
        }
    }

    override fun onGetSession(info: MediaSession.ControllerInfo) = mediaSession

    override fun onDestroy() {
        try {
            unregisterReceiver(screenStateReceiver)
        } catch (e: Exception) {
            // Ignore
        }
        cleanupWifiAndNetworkMonitors()
        crossfadeJob?.cancel()
        stagingJob?.cancel()
        recoveryJob?.cancel()
        serviceEndlessJob?.cancel()
        lyricsLoadJob?.cancel()
        lyricsUpdaterJob?.cancel()
        widgetTickerJob?.cancel()
        widgetTickerJob = null
        activeInstance = null
        inFlightPreCacheJobs.values.forEach { it.cancel() }
        inFlightPreCacheJobs.clear()
        filterProcessors.forEach { it?.resetFilter() }
        serviceJob.cancel()
        players.forEach { it?.run { release() } }
        attachedVideoSurface = null
        mediaSession?.release()
        effectManager?.release()
        abandonServiceAudioFocus()
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = mediaSession?.player
        if (prefsManager.killServiceOnExit) {
            p?.pause()
            p?.stop()
            stopSelf()
        } else if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    private fun updateNotification() {
        val session = mediaSession ?: return
        val player  = session.player
        val mediaId = player.currentMediaItem?.mediaId

        serviceScope.launch {
            val liked = mediaId?.let { repository.isTrackLikedSuspended(it) } ?: false
            session.setCustomLayout(buildLayout(player, liked, mediaId != null))
            updateWidget(player, liked)
        }
    }

    fun handleWidgetAction(action: String) {
        serviceScope.launch(Dispatchers.Main) {
            val player = mediaSession?.player ?: return@launch
            when (action) {
                com.example.ecodot.widget.EcoDotPlayerWidgetProvider.ACTION_PLAY_PAUSE -> {
                    if (player.isPlaying) {
                        player.pause()
                    } else {
                        if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) {
                            player.prepare()
                        }
                        player.play()
                    }
                    updateNotification()
                }
                com.example.ecodot.widget.EcoDotPlayerWidgetProvider.ACTION_NEXT -> {
                    if (player.hasNextMediaItem()) {
                        player.seekToNextMediaItem()
                    }
                }
                com.example.ecodot.widget.EcoDotPlayerWidgetProvider.ACTION_PREV -> {
                    if (player.currentPosition > 3000L) {
                        player.seekTo(0L)
                    } else if (player.hasPreviousMediaItem()) {
                        player.seekToPreviousMediaItem()
                    } else {
                        player.seekTo(0L)
                    }
                }
                com.example.ecodot.widget.EcoDotPlayerWidgetProvider.ACTION_TOGGLE_LIKE -> {
                    toggleLike(player)
                }
            }
        }
    }

    private fun updateWidget(player: Player, liked: Boolean) {
        val item = player.currentMediaItem
        val state = com.example.ecodot.widget.EcoDotWidgetState(
            trackId = item?.mediaId,
            title = originalTitle.ifBlank { item?.mediaMetadata?.title?.toString().orEmpty() },
            artist = originalArtistName.ifBlank { item?.mediaMetadata?.artist?.toString().orEmpty() },
            album = item?.mediaMetadata?.albumTitle?.toString().orEmpty(),
            artworkUri = item?.mediaMetadata?.artworkUri?.toString(),
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = player.duration.coerceAtLeast(0L),
            isPlaying = player.isPlaying,
            isLiked = liked
        )
        com.example.ecodot.widget.EcoDotPlayerWidgetProvider.updateAll(this, state, progressOnly = false)
        syncWidgetTicker(player.isPlaying)
    }

    private fun syncWidgetTicker(isPlaying: Boolean) {
        if (!isPlaying || !isScreenInteractive || !com.example.ecodot.widget.EcoDotPlayerWidgetProvider.hasPlacedWidgets(this)) {
            widgetTickerJob?.cancel()
            widgetTickerJob = null
            return
        }
        if (widgetTickerJob?.isActive == true) return
        widgetTickerJob = serviceScope.launch(Dispatchers.Main) {
            while (isScreenInteractive) {
                val player = mediaSession?.player ?: break
                if (!player.isPlaying || !com.example.ecodot.widget.EcoDotPlayerWidgetProvider.hasPlacedWidgets(this@EcoDotSessionService)) {
                    break
                }
                val item = player.currentMediaItem
                val state = com.example.ecodot.widget.EcoDotWidgetState(
                    trackId = item?.mediaId,
                    title = originalTitle.ifBlank { item?.mediaMetadata?.title?.toString().orEmpty() },
                    artist = originalArtistName.ifBlank { item?.mediaMetadata?.artist?.toString().orEmpty() },
                    album = item?.mediaMetadata?.albumTitle?.toString().orEmpty(),
                    artworkUri = item?.mediaMetadata?.artworkUri?.toString(),
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = player.duration.coerceAtLeast(0L),
                    isPlaying = true,
                    isLiked = false
                )
                com.example.ecodot.widget.EcoDotPlayerWidgetProvider.updateAll(
                    this@EcoDotSessionService,
                    state,
                    progressOnly = true
                )
                kotlinx.coroutines.delay(1000L)
            }
            widgetTickerJob = null
        }
    }

    private fun buildLayout(player: Player, liked: Boolean, hasMedia: Boolean) =
        listOf(
            CommandButton.Builder()
                .setSessionCommand(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
                .setIconResId(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart)
                .setDisplayName("Like").setEnabled(hasMedia).build(),

            CommandButton.Builder()
                .setSessionCommand(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
                .setIconResId(R.drawable.ic_shuffle)
                .setDisplayName("Shuffle").setEnabled(true).build(),

            CommandButton.Builder()
                .setSessionCommand(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
                .setIconResId(
                    if (player.repeatMode == Player.REPEAT_MODE_ONE)
                        R.drawable.ic_repeat_one else R.drawable.ic_repeat
                )
                .setDisplayName("Repeat").setEnabled(true).build(),

            CommandButton.Builder()
                .setSessionCommand(SessionCommand(ACTION_FORWARD_10, Bundle.EMPTY))
                .setIconResId(R.drawable.ic_forward_10)
                .setDisplayName("Forward 10s").setEnabled(hasMedia).build()
        )

    private fun isTrustedExternalMediaController(
        session: MediaSession,
        controller: MediaSession.ControllerInfo
    ): Boolean {
        val pkg = controller.packageName
        if (pkg == packageName) return true
        if (session.isMediaNotificationController(controller) ||
            session.isAutomotiveController(controller) ||
            session.isAutoCompanionController(controller)
        ) {
            return true
        }
        if (pkg == "com.android.systemui" ||
            pkg == "android" ||
            pkg == "com.android.bluetooth" ||
            pkg == "com.google.android.projection.gearhead" ||
            pkg == "com.google.android.googlequicksearchbox" ||
            pkg == "com.google.android.wearable.app"
        ) {
            return true
        }
        return runCatching {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 ||
                (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        }.getOrDefault(false)
    }

    private inner class CommandCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val isInternalClient = controller.packageName == packageName
            if (!isTrustedExternalMediaController(session, controller)) {
                Log.w(TAG, "Rejected untrusted MediaSession client: ${controller.packageName}")
                return MediaSession.ConnectionResult.reject()
            }

            val sessionCmdBuilder = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
                .add(SessionCommand(ACTION_FORWARD_10, Bundle.EMPTY))

            if (isInternalClient) {
                sessionCmdBuilder
                    .add(SessionCommand(ACTION_SET_EQ_BAND, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_SET_EQ_PREAMP, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_SET_EQ_Q, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_SET_VIRTUALIZER, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_SET_BASS_BOOST, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_SET_EQ_ENABLED, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_SET_SKIP_SILENCE, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_SET_NORMALIZE_VOLUME, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_REFRESH_SPONSOR_SEGMENTS, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_CLEAR_URL_CACHE, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_UPDATE_QUEUE, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_UPDATE_INDEX, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_INVALIDATE_STAGED_NEXT, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_UPDATE_CROSSFADE_SETTINGS, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_SET_SLEEP_TIMER, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_CANCEL_SLEEP_TIMER, Bundle.EMPTY))
            }

            val playerCmds = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                .add(Player.COMMAND_SEEK_TO_NEXT)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SEEK_FORWARD)
                .add(Player.COMMAND_SEEK_BACK)
                .add(Player.COMMAND_SET_SHUFFLE_MODE)
                .add(Player.COMMAND_SET_REPEAT_MODE)
                .build()

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCmdBuilder.build())
                .setAvailablePlayerCommands(playerCmds)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            command: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            Log.d(TAG, "onCustomCommand: action=${command.customAction}")
            when (command.customAction) {
                ACTION_TOGGLE_LIKE    -> serviceScope.launch { toggleLike(session.player) }
                ACTION_TOGGLE_SHUFFLE -> session.player.let { player ->
                    // Shuffle upcoming items only; keep global shuffleModeEnabled OFF so it never leaks to other queues.
                    player.shuffleModeEnabled = false
                    prefsManager.shuffleModeEnabled = false
                    val startIdx = player.currentMediaItemIndex + 1
                    val endIdx = player.mediaItemCount
                    if (startIdx in 0 until endIdx && endIdx - startIdx > 1) {
                        val upcoming = (startIdx until endIdx).map { player.getMediaItemAt(it) }.shuffled()
                        player.removeMediaItems(startIdx, endIdx)
                        player.addMediaItems(upcoming)
                    }
                    updateNotification()
                }
                ACTION_CYCLE_REPEAT   -> session.player.let {
                    it.repeatMode = when (it.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else                   -> Player.REPEAT_MODE_OFF
                    }; updateNotification()
                }
                ACTION_FORWARD_10     -> session.player.let {
                    Log.d(TAG, "ACTION_FORWARD_10 received, pos=${it.currentPosition}")
                    val target = it.currentPosition + 10_000L
                    it.seekTo(if (it.duration != C.TIME_UNSET) target.coerceAtMost(it.duration) else target)
                }
                ACTION_SET_EQ_BAND    -> effectManager?.setBandLevel(
                    args.getInt("band").toShort(), args.getInt("level").toShort())
                ACTION_SET_EQ_PREAMP  -> effectManager?.setPreampDb(args.getFloat("preampDb", 0f))
                ACTION_SET_EQ_Q       -> effectManager?.setBandQ(
                    args.getInt("band"), args.getDouble("q", 1.41))
                ACTION_SET_VIRTUALIZER -> effectManager?.setVirtualizerStrength(
                    args.getInt("strength").toShort())
                ACTION_SET_BASS_BOOST  -> effectManager?.setBassBoostStrength(
                    args.getInt("strength").toShort())
                ACTION_SET_EQ_ENABLED  -> effectManager?.setEnabled(args.getBoolean("enabled"))
                ACTION_SET_SKIP_SILENCE -> {
                    val enabled = args.getBoolean("enabled", false)
                    players.forEach { it?.skipSilenceEnabled = enabled }
                }
                ACTION_SET_NORMALIZE_VOLUME -> effectManager?.setNormalizeVolume(args.getBoolean("enabled", false))
                ACTION_SET_PLAYBACK_PARAMETERS -> {
                    val speed = args.getFloat("speed", 1.0f).coerceIn(0.5f, 2.0f)
                    val pitch = args.getFloat("pitch", 1.0f).coerceIn(0.5f, 2.0f)
                    val params = androidx.media3.common.PlaybackParameters(speed, pitch)
                    players.forEach { it?.playbackParameters = params }
                    com.example.ecodot.util.EcoDotAppLogger.log(
                        com.example.ecodot.util.LogCategory.PLAYBACK,
                        "SpeedPitch",
                        "Applied playback parameters speed=$speed pitch=$pitch"
                    )
                }
                ACTION_REFRESH_SPONSOR_SEGMENTS -> {
                    currentPlayingTrackId?.let { loadSponsorSegments(it) }
                }
                ACTION_CLEAR_URL_CACHE -> {
                    urlCache.clear()
                    YouTubeStreamResolver.resolvedStreamSpecs.clear()
                    YouTubeStreamResolver.resolvedSpecsByUrl.clear()
                    failedClientsByMediaId.clear()
                    disableManifestsForVideoIds.clear()
                    applyVideoQualityTrackConstraints(prefsManager.videoQuality)
                    val preferAac = prefsManager.audioQuality == com.example.ecodot.data.local.prefs.AudioQuality.HIGH_AAC
                    val preferredAudioMimes = if (preferAac) {
                        arrayOf(MimeTypes.AUDIO_AAC, MimeTypes.AUDIO_OPUS)
                    } else {
                        arrayOf(MimeTypes.AUDIO_OPUS, MimeTypes.AUDIO_AAC)
                    }
                    trackSelectors.forEach { selector ->
                        selector?.setParameters(
                            selector.buildUponParameters()
                                .setPreferredAudioMimeTypes(*preferredAudioMimes)
                        )
                    }
                    lastPreCachedTrackId = null
                    clearStagedCrossfade()
                }
                ACTION_INVALIDATE_STAGED_NEXT -> {
                    clearStagedCrossfade()
                }
                ACTION_UPDATE_CROSSFADE_SETTINGS -> {
                    if (args.containsKey("enabled")) {
                        prefsManager.crossfadeEnabled = args.getBoolean("enabled")
                    }
                    if (args.containsKey("duration")) {
                        prefsManager.crossfadeDuration = args.getInt("duration")
                    }
                    if (args.containsKey("dj_mode")) {
                        prefsManager.crossfadeDjMode = args.getBoolean("dj_mode")
                    }
                    if (args.containsKey("skip_album")) {
                        prefsManager.crossfadeSkipAlbum = args.getBoolean("skip_album")
                    }
                    if (args.containsKey("apple_automix")) {
                        prefsManager.appleAutoMixEnabled = args.getBoolean("apple_automix")
                    }
                    val anyMixEnabled = prefsManager.crossfadeEnabled || prefsManager.appleAutoMixEnabled
                    if (!anyMixEnabled || (isAutoMixTransitionActive && !prefsManager.appleAutoMixEnabled)) {
                        clearStagedCrossfade()
                        if (isCrossfading) abortCrossfade(keepActivePlayer = true)
                        players.forEach { it?.skipSilenceEnabled = prefsManager.skipSilent }
                    } else if (!isCrossfading) {
                        clearStagedCrossfade()
                        startCrossfadeMonitor()
                    }
                }
                ACTION_UPDATE_QUEUE, ACTION_UPDATE_INDEX -> { /* no-op */ }
                ACTION_SET_SLEEP_TIMER -> {
                    val minutes = args.getInt("minutes", 0)
                    val endOfTrack = args.getBoolean("endOfTrack", false)
                    if (endOfTrack) {
                        enableSleepTimerEndOfTrack()
                    } else if (minutes > 0) {
                        startSleepTimer(minutes)
                    }
                }
                ACTION_CANCEL_SLEEP_TIMER -> {
                    cancelSleepTimer()
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    private suspend fun toggleLike(player: Player) {
        val trackId = player.currentMediaItem?.mediaId ?: return
        val item = player.currentMediaItem ?: return
        withContext(Dispatchers.IO) {
            val db = EcoDotDatabase.getInstance(this@EcoDotSessionService)
            var track = db.trackDao().getTrackById(trackId)
            if (track == null) {
                track = Track(
                    id = trackId,
                    title = originalTitle.ifEmpty { item.mediaMetadata.title?.toString() ?: "Unknown" },
                    artist = originalArtistName.ifEmpty { item.mediaMetadata.artist?.toString() ?: "Unknown" },
                    album = item.mediaMetadata.albumTitle?.toString() ?: "",
                    albumArtUri = item.mediaMetadata.artworkUri?.toString(),
                    duration = player.duration.coerceAtLeast(0L),
                    path = "",
                    isYouTube = item.localConfiguration?.uri?.scheme == "yt" || 
                                item.localConfiguration?.uri?.scheme == "ytvideo" || 
                                item.localConfiguration?.uri?.toString()?.contains("youtube") == true
                )
            }
            repository.toggleTrackLike(track)
        }
        
        withContext(Dispatchers.Main) {
            val currentIndex = player.currentMediaItemIndex
            if (currentIndex != androidx.media3.common.C.INDEX_UNSET) {
                val currentMediaItem = player.currentMediaItem
                if (currentMediaItem != null) {
                    val extras = currentMediaItem.mediaMetadata.extras ?: Bundle.EMPTY
                    val newExtras = Bundle(extras)
                    newExtras.putLong("like_toggle_ts", System.currentTimeMillis())
                    
                    val updatedMetadata = currentMediaItem.mediaMetadata.buildUpon()
                        .setExtras(newExtras)
                        .build()
                    val updatedMediaItem = currentMediaItem.buildUpon()
                        .setMediaMetadata(updatedMetadata)
                        .build()
                    player.replaceMediaItem(currentIndex, updatedMediaItem)
                }
            }
            updateNotification()
        }
    }

    private fun startSleepTimer(minutes: Int) {
        cancelSleepTimer() // Stop any previous timer
        
        val durationMs = minutes * 60 * 1000L
        val endTimestamp = System.currentTimeMillis() + durationMs

        // Store end time in shared preferences for UI syncing
        val prefs = getSharedPreferences("sleep_timer_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit()
            .putLong("sleep_timer_end_timestamp", endTimestamp)
            .putBoolean("sleep_timer_end_of_track", false)
            .apply()

        Log.d(TAG, "Sleep Timer: Started for $minutes minutes (ends at $endTimestamp)")

        sleepTimerJob = serviceScope.launch {
            // Wait until 10 seconds before the target end time
            val fadeStart = endTimestamp - 10_000L
            while (System.currentTimeMillis() < fadeStart) {
                delay(1000)
            }

            // Smooth fade-out over 10 seconds
            val activePlayer = players[activePlayerIndex]
            val initialVolume = activePlayer?.volume ?: 1f
            val steps = 20
            for (i in 1..steps) {
                if (!isActive) break
                val progress = i.toFloat() / steps
                activePlayer?.volume = initialVolume * (1f - progress)
                delay(500)
            }

            // Pause playback and restore volume state for next playback
            activePlayer?.pause()
            activePlayer?.volume = 1f
            
            // Clean up states
            prefs.edit().clear().apply()
            sleepTimerJob = null
            Log.d(TAG, "Sleep Timer: Timer expired, playback paused.")
        }
    }

    private fun enableSleepTimerEndOfTrack() {
        cancelSleepTimer() // Stop any standard timer
        isSleepTimerAtEndOfTrack = true
        
        val prefs = getSharedPreferences("sleep_timer_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit()
            .putLong("sleep_timer_end_timestamp", 0L)
            .putBoolean("sleep_timer_end_of_track", true)
            .apply()
            
        Log.d(TAG, "Sleep Timer: Set to end of track.")
    }

    private fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        isSleepTimerAtEndOfTrack = false

        // Clear shared preferences
        val prefs = getSharedPreferences("sleep_timer_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().apply()

        // Restore volume just in case it was fading out
        players.forEach { it?.volume = 1f }
        Log.d(TAG, "Sleep Timer: Timer cancelled.")
    }

    private val screenStateReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
            if (intent.action == android.content.Intent.ACTION_SCREEN_OFF) {
                isScreenInteractive = false
                widgetTickerJob?.cancel()
                widgetTickerJob = null
            } else if (intent.action == android.content.Intent.ACTION_SCREEN_ON) {
                isScreenInteractive = true
                mediaSession?.player?.let { player ->
                    if (player.isPlaying) {
                        updateNotification()
                    }
                }
            }
        }
    }

    private fun findLocalDownloadedFile(videoId: String): File? {
        return EcoDotDownloadService.findDownloadedFile(this, videoId)
    }

    private fun evictUrlCacheFor(videoId: String) {
        val keys = urlCache.keys.filter { it.startsWith("${videoId}_") }
        keys.forEach { urlCache.remove(it) }
        YouTubeStreamResolver.invalidateResolvedSpec(videoId)
    }

    private fun maybeClearRetryTrackingIfSustained(trackId: String?) {
        val id = trackId ?: return
        val readyAt = currentTrackReadyAtMs
        if (readyAt > 0L && android.os.SystemClock.elapsedRealtime() - readyAt >= 12_000L) {
            sameTrackRetryCounts.remove(id)
            failedClientsByMediaId.remove(id)
        }
    }

    private fun isNetworkCurrentlyConnected(): Boolean {
        return try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return isNetworkConnected
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            isNetworkConnected = connected
            connected
        } catch (_: Exception) {
            isNetworkConnected
        }
    }

    private fun tryResumePendingNetworkPlayback(reason: String) {
        serviceScope.launch {
            val activePlayer = players[activePlayerIndex] ?: return@launch
            if (pendingResumeOnNetworkRestore && !prefsManager.offlineMode) {
                pendingResumeOnNetworkRestore = false
                val currentIdx = activePlayer.currentMediaItemIndex
                val mediaId = activePlayer.currentMediaItem?.mediaId
                if (mediaId != null && currentIdx != C.INDEX_UNSET) {
                    evictUrlCacheFor(mediaId)
                    val resumePos = pendingResumePositionMs.coerceAtLeast(activePlayer.currentPosition.coerceAtLeast(0L))
                    activePlayer.seekTo(currentIdx, resumePos)
                    activePlayer.playWhenReady = true
                    activePlayer.prepare()
                    activePlayer.play()
                    Log.i(TAG, "Resumed playback automatically ($reason): $mediaId @ ${resumePos}ms")
                    com.example.ecodot.util.EcoDotAppLogger.log(
                        com.example.ecodot.util.LogCategory.PLAYBACK,
                        "Network",
                        "Auto-resumed $mediaId @ ${resumePos}ms ($reason)"
                    )
                }
            } else if (activePlayer.playbackState == Player.STATE_ENDED && activePlayer.playWhenReady) {
                ensureServiceEndlessQueue(activePlayer, endedUnexpectedly = true)
            }
        }
    }

    private fun initWifiAndNetworkMonitors() {
        try {
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wifiManager?.createWifiLock(lockMode, "EcoDot:StreamLock")?.apply {
                setReferenceCounted(false)
            }
        } catch (e: Exception) {
            Log.w(TAG, "WifiLock setup unavailable: ${e.message}")
        }

        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            isNetworkCurrentlyConnected()

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    isNetworkConnected = true
                    tryResumePendingNetworkPlayback("onAvailable")
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    val hasNet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    if (hasNet) {
                        isNetworkConnected = true
                        if (pendingResumeOnNetworkRestore) {
                            tryResumePendingNetworkPlayback("onCapabilitiesChanged")
                        }
                    }
                }

                override fun onLost(network: Network) {
                    val stillOnline = isNetworkCurrentlyConnected()
                    com.example.ecodot.util.EcoDotAppLogger.log(
                        com.example.ecodot.util.LogCategory.PLAYBACK,
                        "Network",
                        "Network lost (stillOnline=$stillOnline)",
                        level = "W"
                    )
                }
            }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
            networkCallback = callback
        } catch (e: Exception) {
            Log.w(TAG, "NetworkCallback setup failed: ${e.message}")
        }
    }

    private fun updateWifiLock(isPlaying: Boolean) {
        try {
            val lock = wifiLock ?: return
            if (isPlaying && !prefsManager.offlineMode) {
                if (!lock.isHeld) lock.acquire()
            } else {
                if (lock.isHeld) lock.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun cleanupWifiAndNetworkMonitors() {
        try {
            wifiLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        wifiLock = null
        try {
            val cb = networkCallback
            if (cb != null) {
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        } catch (_: Exception) {
        }
        networkCallback = null
    }

    @OptIn(UnstableApi::class)
    private fun extractHttpResponseCode(throwable: Throwable?): Int? {
        var cur: Throwable? = throwable
        var depth = 0
        while (cur != null && depth < 10) {
            if (cur is HttpDataSource.InvalidResponseCodeException) return cur.responseCode
            cur = cur.cause
            depth++
        }
        return null
    }

    private inline fun <reified T : Throwable> hasCauseInChain(throwable: Throwable?): Boolean {
        var cur: Throwable? = throwable
        var depth = 0
        while (cur != null && depth < 10) {
            if (cur is T) return true
            cur = cur.cause
            depth++
        }
        return false
    }

    @OptIn(UnstableApi::class)
    private fun handleActivePlayerError(player: ExoPlayer, error: PlaybackException) {
        val currentIdx = player.currentMediaItemIndex
        val mediaItem = player.currentMediaItem
        val mediaId = mediaItem?.mediaId ?: return
        val isVideo = mediaItem.localConfiguration?.uri?.scheme.equals("ytvideo", ignoreCase = true)
        val savedPos = player.currentPosition.coerceAtLeast(0L)
        val httpCode = extractHttpResponseCode(error)
        val hasEofCause = hasCauseInChain<EOFException>(error)

        // Track which extraction client failed so retries immediately try a different client/format.
        YouTubeStreamResolver.getResolvedSpec(mediaId, isVideo)?.let { failedSpec ->
            failedClientsByMediaId
                .getOrPut(mediaId) { ConcurrentHashMap.newKeySet() }
                .add(failedSpec.sourceClient)
        }

        evictUrlCacheFor(mediaId)
        val shouldDeleteDiskCache = !isVideo && (
            PlaybackStability.isDiskCacheCorruptionError(httpCode, error.errorCode) ||
                hasCauseInChain<Cache.CacheException>(error) ||
                hasCauseInChain<java.io.FileNotFoundException>(error)
            )
        if (PlaybackStability.isCacheInvalidationError(httpCode, error.errorCode, hasEofCause)) {
            if (preferDirectFallbackIds.contains(mediaId)) {
                MusicRepository.markStreamSourceFailed("INNERTUBE_DIRECT")
                preferDirectFallbackIds.remove(mediaId)
            } else {
                preferDirectFallbackIds.add(mediaId)
            }
        }
        // Only delete cached bytes on real container/cache corruption; never wipe valid spans on expired URLs or transient EOFs.
        if (shouldDeleteDiskCache) {
            CacheManager.removeCachedSong(this, mediaId)
        }
        if (isVideo && PlaybackStability.isManifestFallbackError(httpCode, error.errorCode)) {
            // Bypass HLS/DASH on this device/video and use H.264/AAC MERGED_ADAPTIVE or PROGRESSIVE MP4.
            disableManifestsForVideoIds.add(mediaId)
        }

        val retryAttempt = sameTrackRetryCounts[mediaId] ?: 0
        val nextIdx = player.nextMediaItemIndex
        val hasNext = nextIdx != C.INDEX_UNSET && nextIdx in 0 until player.mediaItemCount
        val hasEndless = prefsManager.endlessModeEnabled && !prefsManager.offlineMode
        val liveConnected = isNetworkCurrentlyConnected()

        val action = PlaybackStability.decideErrorRecovery(
            isNetworkConnected = liveConnected,
            offlineMode = prefsManager.offlineMode,
            sameTrackRetryCount = retryAttempt,
            consecutiveTrackFailures = consecutiveTrackFailures,
            hasNextTrack = hasNext,
            hasEndlessFallback = hasEndless
        )

        recoveryJob?.cancel()
        recoveryJob = serviceScope.launch {
            when (action) {
                is PlaybackRecoveryAction.RetrySameTrack -> {
                    sameTrackRetryCounts[mediaId] = retryAttempt + 1
                    currentTrackReadyAtMs = 0L
                    Log.w(
                        TAG,
                        "Recovering ${if (isVideo) "video" else "audio"} $mediaId (retry #${retryAttempt + 1}, code=$httpCode, err=${error.errorCodeName}) in ${action.delayMs}ms"
                    )
                    delay(action.delayMs)
                    if (players[activePlayerIndex] == player && player.currentMediaItem?.mediaId == mediaId) {
                        player.seekTo(currentIdx, savedPos)
                        player.playWhenReady = true
                        player.prepare()
                        player.play()
                    }
                }
                PlaybackRecoveryAction.PauseWaitingForNetwork -> {
                    pendingResumeOnNetworkRestore = true
                    pendingResumePositionMs = savedPos
                    Log.w(TAG, "Playback paused waiting for network recovery ($mediaId @ ${savedPos}ms)")
                }
                is PlaybackRecoveryAction.SkipToNextTrack -> {
                    consecutiveTrackFailures++
                    sameTrackRetryCounts.remove(mediaId)
                    failedClientsByMediaId.remove(mediaId)
                    disableManifestsForVideoIds.remove(mediaId)
                    delay(action.delayMs)
                    if (players[activePlayerIndex] != player) return@launch
                    val liveNext = player.nextMediaItemIndex
                    if (liveNext != C.INDEX_UNSET && liveNext in 0 until player.mediaItemCount) {
                        Log.w(TAG, "Skipping broken track $mediaId to next index=$liveNext")
                        player.seekToDefaultPosition(liveNext)
                        player.playWhenReady = true
                        player.prepare()
                        player.play()
                    } else if (hasEndless) {
                        ensureServiceEndlessQueue(player, endedUnexpectedly = true)
                    }
                }
                PlaybackRecoveryAction.StopGracefully -> {
                    Log.w(TAG, "Playback stopped after consecutive failures ($consecutiveTrackFailures)")
                    consecutiveTrackFailures = 0
                    player.playWhenReady = false
                }
            }
        }
    }

    private fun ensureServiceEndlessQueue(player: ExoPlayer, endedUnexpectedly: Boolean) {
        val currentIdx = player.currentMediaItemIndex
        if (!PlaybackStability.shouldServiceTriggerEndless(
                currentIndex = currentIdx,
                totalCount = player.mediaItemCount,
                repeatMode = player.repeatMode,
                offlineMode = prefsManager.offlineMode,
                endlessEnabled = prefsManager.endlessModeEnabled,
                endedUnexpectedly = endedUnexpectedly
            )
        ) {
            return
        }
        val seedItem = player.currentMediaItem ?: return
        val seedId = seedItem.mediaId
        if (seedId.startsWith("/") || seedId.startsWith("content://")) return

        if (serviceEndlessJob?.isActive == true) return
        serviceEndlessJob = serviceScope.launch(Dispatchers.IO) {
            try {
                var related = runCatching { repository.getYouTubeRelatedTracks(seedId) }.getOrDefault(emptyList())
                if (related.isEmpty()) {
                    val title = seedItem.mediaMetadata.title?.toString().orEmpty()
                    val artist = seedItem.mediaMetadata.artist?.toString().orEmpty()
                    val query = "$title $artist".trim()
                    if (query.isNotBlank()) {
                        related = runCatching { repository.searchYouTube(query) }.getOrDefault(emptyList())
                    }
                }
                val existingIds = withContext(Dispatchers.Main) {
                    List(player.mediaItemCount) { i -> player.getMediaItemAt(i).mediaId }.toHashSet()
                }
                val freshTracks = related.distinctBy { it.id }.filter { it.id !in existingIds && it.id != seedId }.take(15)
                if (freshTracks.isEmpty()) return@launch

                repository.saveTracks(freshTracks)
                // Endless related tracks are audio songs — never inherit ytvideo:// from a video seed
                val newMediaItems = freshTracks.map { t ->
                    MediaItem.Builder()
                        .setMediaId(t.id)
                        .setUri(android.net.Uri.parse("yt://${t.id}"))
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(t.title)
                                .setArtist(t.artist)
                                .setAlbumTitle(t.album)
                                .setArtworkUri(t.albumArtUri?.let(android.net.Uri::parse))
                                .build()
                        )
                        .build()
                }

                withContext(Dispatchers.Main) {
                    val active = players[activePlayerIndex] ?: return@withContext
                    val startAppendIdx = active.mediaItemCount
                    active.addMediaItems(newMediaItems)
                    Log.i(TAG, "Service Endless Radio appended ${newMediaItems.size} tracks (ended=$endedUnexpectedly)")
                    if (endedUnexpectedly && active.playbackState == Player.STATE_ENDED && startAppendIdx < active.mediaItemCount) {
                        active.seekToDefaultPosition(startAppendIdx)
                        active.playWhenReady = true
                        active.prepare()
                        active.play()
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Service Endless Radio fetch failed: ${e.message}")
            }
        }
    }

    private fun loadLyricsForUpdater(trackId: String, title: String, artist: String, duration: Long) {
        lyricsLoadJob?.cancel()
        lyricsUpdaterJob?.cancel()
        lyricsUpdaterJob = null
        currentLyricsList = emptyList()
        lastLyricLineText = ""
        lastNotificationLyricUpdateMs = 0L
        // Avoid periodic player.replaceMediaItem() mutations on Media3 notification metadata;
        // replacing MediaItems every ~1.5s triggers timeline rebuilds, binder thrash, and playback hiccups.
    }

    private fun startLyricsNotificationUpdater() {
        // Intentionally disabled: live notification lyric ticker previously called replaceMediaItem()
        // every ~1.5s, causing mid-stream audio stutters and Compose recomposition storms.
    }

    private fun updateNotificationLyrics(player: Player, mediaItem: MediaItem, lyricText: String) {
        // No-op: preserve active MediaItem cleanly during playback.
    }

    private fun loadSponsorSegments(videoId: String) {
        sponsorBlockJob?.cancel()
        currentSponsorSegments = emptyList()
        lastSkippedSegmentStart = null

        // Skip local file paths
        if (videoId.startsWith("/") || videoId.startsWith("content://") || videoId.contains(File.separator)) {
            return
        }

        sponsorBlockJob = serviceScope.launch(Dispatchers.IO) {
            try {
                val categories = prefsManager.sponsorBlockCategories
                if (!prefsManager.sponsorBlockEnabled || categories.isEmpty()) return@launch
                val segments = getSponsorSegmentsUseCase(videoId, categories)
                currentSponsorSegments = segments.sortedBy { it.start }
                if (segments.isNotEmpty()) {
                    Log.d(TAG, "Loaded ${segments.size} SponsorBlock segments for $videoId: ${segments.map { "${it.category}(${it.start}..${it.end})" }}")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load SponsorBlock segments for $videoId: ${e.message}")
            }
        }
    }
}
