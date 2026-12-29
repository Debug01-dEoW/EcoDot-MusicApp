package com.example.ecodot.playback

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.ecodot.EcoDotApplication
import com.example.ecodot.MainActivity
import com.example.ecodot.R
import com.example.ecodot.data.local.database.EcoDotDatabase
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.local.prefs.UserPreferencesManager
import com.example.ecodot.data.repository.MusicRepository
import com.example.ecodot.data.remote.NetworkOptimization
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import org.koin.core.context.GlobalContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Foreground `dataSync` Service keeping single-track, album, and playlist downloads running reliably
 * even when the user closes/backgrounds EcoDot, swipes it from Recents, or turns the screen off.
 *
 * - Holds bounded PARTIAL_WAKE_LOCK + WifiLock while active so Doze mode does not sever sockets.
 * - Persists pending tracks in SharedPreferences so process kills resume automatically via START_STICKY.
 * - Shows silent real-time foreground progress notification with a Cancel action button.
 * - Registers completed tracks straight into Room + the "Downloads" playlist even with no Activity open.
 */
class EcoDotDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueSemaphore = Semaphore(5)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val batchCompletedCount = AtomicInteger(0)
    private val batchFailedCount = AtomicInteger(0)
    private val batchTotalCount = AtomicInteger(0)
    private var lastNotifUpdateMs = 0L

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var isForegroundActive = false

    private lateinit var repository: MusicRepository
    private lateinit var database: EcoDotDatabase
    private lateinit var prefsManager: UserPreferencesManager

    override fun onCreate() {
        super.onCreate()
        EcoDotApplication.ensureKoinStarted(this)
        val koin = GlobalContext.get()
        repository = koin.get()
        database = koin.get()
        prefsManager = koin.get()
        ensureChannel(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL_ALL -> {
                cancelAllDownloads()
                return START_NOT_STICKY
            }
            ACTION_RESUME_PENDING -> {
                val pending = loadPersistedQueue(this)
                if (pending.isEmpty()) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                promoteToForeground(buildProgressNotification("Resuming ${pending.size} downloads...", 0, 100, true))
                scheduleTracks(pending)
                return START_STICKY
            }
            else -> {
                val pending = loadPersistedQueue(this)
                if (pending.isEmpty() && activeJobs.isEmpty()) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                val title = pending.firstOrNull()?.title?.takeIf { it.isNotBlank() } ?: "audio"
                promoteToForeground(
                    buildProgressNotification(
                        subtitle = if (pending.size <= 1) "Downloading $title" else "Preparing ${pending.size} tracks...",
                        progress = 0,
                        max = 100,
                        indeterminate = true
                    )
                )
                scheduleTracks(pending)
                return START_STICKY
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Deliberately keep downloading when user swipes EcoDot away from Recents.
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        releaseLocks()
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun scheduleTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) {
            maybeFinishService()
            return
        }
        acquireLocks()
        val toLaunch = tracks.filter { !activeJobs.containsKey(it.id) }
        if (toLaunch.isEmpty()) return

        batchTotalCount.addAndGet(toLaunch.size)
        toLaunch.forEach { track ->
            _progress.update { current -> if (current.containsKey(track.id)) current else current + (track.id to 0f) }
            val job = serviceScope.launch {
                try {
                    queueSemaphore.withPermit {
                        runSingleDownload(track)
                    }
                } finally {
                    activeJobs.remove(track.id)
                    maybeFinishService()
                }
            }
            activeJobs[track.id] = job
        }
        updateProgressNotification(force = true, currentTitle = toLaunch.first().title)
    }

    private suspend fun runSingleDownload(track: Track) {
        val appContext = applicationContext
        val musicDir = appContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: appContext.filesDir
        val wantsVideo = prefsManager.downloadMusicVideos && isTrackVideoIntent(track)
        try {
            val existingLocal = if (wantsVideo) {
                findDownloadedVideoFile(appContext, track.id) ?: findPairedVideoFile(appContext, track.id)
            } else {
                findDownloadedFile(appContext, track.id)
            }
            if (existingLocal != null) {
                removeFromPersistedQueue(appContext, track.id)
                _progress.update { it - track.id }
                _completedEvents.tryEmit(track.id to existingLocal.absolutePath)
                batchCompletedCount.incrementAndGet()
                return
            }

            val audioDownloadQuality = prefsManager.audioDownloadQuality
            val videoDownloadQuality = prefsManager.videoDownloadQuality
            val savedFile = if (wantsVideo) {
                repository.streamDownloadVideoSmart(
                    context = appContext,
                    trackId = track.id,
                    audioQuality = audioDownloadQuality,
                    videoQuality = videoDownloadQuality,
                    destDir = musicDir
                ) { pct ->
                    _progress.update { it + (track.id to pct) }
                    updateProgressNotification(force = false, currentTitle = "${track.title} (Video)")
                }
            } else {
                repository.streamDownloadTrackSmart(
                    context = appContext,
                    trackId = track.id,
                    quality = audioDownloadQuality,
                    destDir = musicDir
                ) { pct ->
                    _progress.update { it + (track.id to pct) }
                    updateProgressNotification(force = false, currentTitle = track.title)
                }
            }

            if (savedFile == null || !savedFile.exists() || savedFile.length() <= 0L) {
                savedFile?.let { runCatching { it.delete() } }
                removeFromPersistedQueue(appContext, track.id)
                _progress.update { it - track.id }
                batchFailedCount.incrementAndGet()
                _failedEvents.tryEmit(track.id to track.title)
                updateProgressNotification(force = true, currentTitle = track.title)
                return
            }

            // If we saved a single muxed `.video.mp4`, remove any older audio-only file for the same track.
            if (savedFile.name.contains(".video.", ignoreCase = true)) {
                SUPPORTED_AUDIO_EXTENSIONS.forEach { ext ->
                    runCatching { File(musicDir, "${track.id}.$ext").takeIf { it.exists() }?.delete() }
                    runCatching { File(appContext.filesDir, "ecodot_download_${track.id}.$ext").takeIf { it.exists() }?.delete() }
                }
            }

            val existingDbTrack = database.trackDao().getTrackById(track.id)
            val savedTrack = (existingDbTrack ?: track).copy(
                title = existingDbTrack?.title?.ifBlank { track.title } ?: track.title,
                artist = existingDbTrack?.artist?.ifBlank { track.artist } ?: track.artist,
                album = existingDbTrack?.album?.ifBlank { track.album } ?: track.album,
                albumArtUri = existingDbTrack?.albumArtUri ?: track.albumArtUri,
                path = savedFile.absolutePath,
                isYouTube = track.isYouTube || (existingDbTrack?.isYouTube == true)
            )
            repository.saveTrack(savedTrack)

            var downloadsPlaylist = repository.allPlaylists.firstOrNull()?.find { it.name == "Downloads" }
            if (downloadsPlaylist == null) {
                val id = repository.createPlaylist("Downloads", "Offline tracks")
                downloadsPlaylist = repository.allPlaylists.firstOrNull()?.find { it.id == id }
            }
            downloadsPlaylist?.let { playlist ->
                repository.addTrackToPlaylist(playlist.id, savedTrack)
            }

            removeFromPersistedQueue(appContext, track.id)
            _progress.update { it - track.id }
            batchCompletedCount.incrementAndGet()
            _completedEvents.tryEmit(track.id to savedFile.absolutePath)
            updateProgressNotification(force = true, currentTitle = track.title)
        } catch (ce: CancellationException) {
            // Keep persisted entry on system restart; cancelAllDownloads clears queue explicitly.
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Background download failed for ${track.id}", e)
            removeFromPersistedQueue(appContext, track.id)
            _progress.update { it - track.id }
            batchFailedCount.incrementAndGet()
            _failedEvents.tryEmit(track.id to track.title)
            updateProgressNotification(force = true, currentTitle = track.title)
        }
    }

    private fun cancelAllDownloads() {
        val queued = loadPersistedQueue(this)
        val musicDir = getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        queued.forEach { track ->
            deletePartialFiles(musicDir, track.id)
        }
        savePersistedQueue(this, emptyList())
        _progress.value = emptyMap()
        batchCompletedCount.set(0)
        batchFailedCount.set(0)
        batchTotalCount.set(0)
        stopSelfSafely()
    }

    private fun maybeFinishService() {
        if (activeJobs.isNotEmpty()) return
        val remaining = loadPersistedQueue(this)
        if (remaining.isNotEmpty()) {
            scheduleTracks(remaining)
            return
        }
        val done = batchCompletedCount.getAndSet(0)
        val failed = batchFailedCount.getAndSet(0)
        batchTotalCount.set(0)
        _progress.value = emptyMap()

        if (done > 0 || failed > 0) {
            val summaryTitle = when {
                failed == 0 && done == 1 -> "Download complete"
                failed == 0 -> "$done downloads complete"
                done == 0 -> "Download failed"
                else -> "$done downloaded · $failed failed"
            }
            val summaryBody = when {
                failed == 0 -> "Available offline in your Downloads playlist."
                done == 0 -> "Tap EcoDot to retry when connected."
                else -> "Tap EcoDot to check failed tracks."
            }
            postSummaryNotification(summaryTitle, summaryBody)
        }
        stopSelfSafely()
    }

    private fun stopSelfSafely() {
        releaseLocks()
        if (isForegroundActive) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForegroundActive = false
        }
        stopSelf()
    }

    private fun promoteToForeground(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID_PROGRESS,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIF_ID_PROGRESS, notification)
            }
            isForegroundActive = true
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                Log.w(TAG, "Foreground start deferred by OS: ${e.message}")
            } else {
                Log.w(TAG, "startForeground failed: ${e.message}")
            }
        }
    }

    private fun updateProgressNotification(force: Boolean, currentTitle: String) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotifUpdateMs < 450L) return
        lastNotifUpdateMs = now

        val total = batchTotalCount.get().coerceAtLeast(1)
        val finished = batchCompletedCount.get() + batchFailedCount.get()
        val overallPct = computeBatchProgressPercent(
            completedCount = finished,
            totalCount = total,
            inFlightProgress = _progress.value.values.toList()
        )
        val label = if (total == 1) {
            "Downloading $currentTitle"
        } else {
            "Downloading ${(finished + 1).coerceAtMost(total)}/$total • $currentTitle"
        }
        val notif = buildProgressNotification(
            subtitle = label,
            progress = overallPct,
            max = 100,
            indeterminate = overallPct <= 0
        )
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIF_ID_PROGRESS, notif)
        }
    }

    private fun buildProgressNotification(
        subtitle: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            NOTIF_ID_PROGRESS,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cancelIntent = PendingIntent.getService(
            this,
            NOTIF_ID_PROGRESS + 1,
            Intent(this, EcoDotDownloadService::class.java).apply { action = ACTION_CANCEL_ALL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_ecodot_notification)
            .setContentTitle("EcoDot Offline Downloads")
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(max, progress, indeterminate)
            .setContentIntent(openIntent)
            .addAction(0, "Cancel", cancelIntent)
            .build()
    }

    private fun postSummaryNotification(title: String, body: String) {
        val openIntent = PendingIntent.getActivity(
            this,
            NOTIF_ID_SUMMARY,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_ecodot_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openIntent)
            .build()
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIF_ID_SUMMARY, notif)
        }
    }

    private fun acquireLocks() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "EcoDot:DownloadWakeLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                // Bounded 45-minute wake lock per active download batch so battery cannot leak if stuck
                wakeLock?.acquire(45L * 60L * 1000L)
            }
        }
        runCatching {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "EcoDot:DownloadWifiLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching { wakeLock?.let { if (it.isHeld) it.release() } }
        wakeLock = null
        runCatching { wifiLock?.let { if (it.isHeld) it.release() } }
        wifiLock = null
    }

    companion object {
        private const val TAG = "EcoDotDownloadSvc"
        private const val PREFS_NAME = "ecodot_download_queue"
        private const val KEY_QUEUE = "pending_tracks_json"

        const val CHANNEL_DOWNLOADS = "ecodot_offline_downloads"
        const val NOTIF_ID_PROGRESS = 45001
        const val NOTIF_ID_SUMMARY = 45002

        private const val ACTION_ENQUEUE = "com.example.ecodot.action.DOWNLOAD_ENQUEUE"
        private const val ACTION_RESUME_PENDING = "com.example.ecodot.action.DOWNLOAD_RESUME"
        private const val ACTION_CANCEL_ALL = "com.example.ecodot.action.DOWNLOAD_CANCEL_ALL"

        val SUPPORTED_AUDIO_EXTENSIONS = listOf("m4a", "webm", "opus", "mp3")
        val SUPPORTED_VIDEO_EXTENSIONS = listOf("mp4", "webm")

        fun isTrackVideoIntent(track: Track): Boolean {
            val path = track.path.lowercase()
            if (path.startsWith("ytvideo://") || path.startsWith("ytvideo-local://")) return true
            if (path.contains(".video.") || path.contains(".vid.")) return true
            val album = track.album.trim().lowercase()
            return album == "youtube video" ||
                album == "video" ||
                album == "music video" ||
                album == "video chart"
        }

        fun findDownloadedVideoFile(context: Context, trackId: String): File? {
            val musicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: return null
            SUPPORTED_VIDEO_EXTENSIONS.forEach { ext ->
                val f = File(musicDir, "$trackId.video.$ext")
                if (f.exists() && f.length() > 0L) return f
            }
            return null
        }

        fun findPairedVideoFile(context: Context, trackId: String): File? {
            val musicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: return null
            SUPPORTED_VIDEO_EXTENSIONS.forEach { ext ->
                val f = File(musicDir, "$trackId.vid.$ext")
                if (f.exists() && f.length() > 0L) return f
            }
            return null
        }

        fun hasDownloadedVideo(context: Context, trackId: String): Boolean {
            if (findDownloadedVideoFile(context, trackId) != null) return true
            return findPairedVideoFile(context, trackId) != null &&
                findDownloadedAudioOnlyFile(context, trackId) != null
        }

        fun findDownloadedAudioOnlyFile(context: Context, trackId: String): File? {
            val musicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            if (musicDir != null) {
                SUPPORTED_AUDIO_EXTENSIONS.forEach { ext ->
                    val f = File(musicDir, "$trackId.$ext")
                    if (f.exists() && f.length() > 0L) return f
                }
            }
            SUPPORTED_AUDIO_EXTENSIONS.forEach { ext ->
                val f = File(context.filesDir, "ecodot_download_$trackId.$ext")
                if (f.exists() && f.length() > 0L) return f
            }
            return null
        }

        fun findDownloadedFile(context: Context, trackId: String): File? {
            findDownloadedVideoFile(context, trackId)?.let { return it }
            return findDownloadedAudioOnlyFile(context, trackId)
        }

        fun findAllDownloadedFiles(context: Context): Map<String, String> {
            val discovered = HashMap<String, String>()
            context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)?.listFiles()?.forEach { f ->
                val id = extractTrackIdFromFile(f) ?: return@forEach
                if (f.length() > 0L) {
                    val isMuxedVideo = f.name.contains(".video.", ignoreCase = true)
                    if (isMuxedVideo || !discovered.containsKey(id)) {
                        discovered[id] = f.absolutePath
                    }
                } else {
                    runCatching { f.delete() }
                }
            }
            context.filesDir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.startsWith("ecodot_download_")) {
                    val id = extractTrackIdFromFile(f, prefix = "ecodot_download_") ?: return@forEach
                    if (f.length() > 0L) {
                        discovered.putIfAbsent(id, f.absolutePath)
                    } else {
                        runCatching { f.delete() }
                    }
                }
            }
            return discovered
        }

        fun deleteDownloadedFiles(context: Context, trackId: String): Boolean {
            var removed = false
            val musicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            if (musicDir != null) {
                SUPPORTED_VIDEO_EXTENSIONS.forEach { ext ->
                    if (File(musicDir, "$trackId.video.$ext").takeIf { it.exists() }?.delete() == true) removed = true
                    if (File(musicDir, "$trackId.vid.$ext").takeIf { it.exists() }?.delete() == true) removed = true
                }
            }
            SUPPORTED_AUDIO_EXTENSIONS.forEach { ext ->
                if (musicDir != null && File(musicDir, "$trackId.$ext").takeIf { it.exists() }?.delete() == true) {
                    removed = true
                }
                if (File(context.filesDir, "ecodot_download_$trackId.$ext").takeIf { it.exists() }?.delete() == true) {
                    removed = true
                }
            }
            if (musicDir != null) deletePartialFiles(musicDir, trackId)
            return removed
        }

        fun deletePartialFiles(musicDir: File, trackId: String) {
            runCatching { File(musicDir, "$trackId.download.part").delete() }
            SUPPORTED_AUDIO_EXTENSIONS.forEach { ext ->
                runCatching { File(musicDir, "$trackId.$ext.part").delete() }
                runCatching { File(musicDir, "$trackId.aud.$ext.part").delete() }
            }
            SUPPORTED_VIDEO_EXTENSIONS.forEach { ext ->
                runCatching { File(musicDir, "$trackId.video.$ext.part").delete() }
                runCatching { File(musicDir, "$trackId.vid.$ext.part").delete() }
            }
        }

        fun isDownloadedFilePath(path: String): Boolean {
            val lower = path.lowercase()
            return path.startsWith("/") ||
                path.startsWith("ytvideo-local://", ignoreCase = true) ||
                SUPPORTED_AUDIO_EXTENSIONS.any { lower.endsWith(".$it") } ||
                SUPPORTED_VIDEO_EXTENSIONS.any { lower.endsWith(".video.$it") || lower.endsWith(".vid.$it") }
        }

        fun extractTrackIdFromFile(file: File, prefix: String = ""): String? {
            if (!file.isFile) return null
            val name = file.name
            if (prefix.isNotEmpty() && !name.startsWith(prefix)) return null
            val stripped = name.removePrefix(prefix)
            SUPPORTED_VIDEO_EXTENSIONS.forEach { ext ->
                if (stripped.endsWith(".video.$ext", ignoreCase = true)) {
                    return stripped.dropLast(".video.$ext".length).takeIf { it.isNotBlank() }
                }
                if (stripped.endsWith(".vid.$ext", ignoreCase = true)) {
                    return stripped.dropLast(".vid.$ext".length).takeIf { it.isNotBlank() }
                }
            }
            val ext = SUPPORTED_AUDIO_EXTENSIONS.firstOrNull { stripped.endsWith(".$it", ignoreCase = true) } ?: return null
            return stripped.dropLast(ext.length + 1).takeIf { it.isNotBlank() }
        }

        fun pendingTrackIds(context: Context): Set<String> =
            loadPersistedQueue(context.applicationContext).mapTo(HashSet()) { it.id }

        private val queueLock = Any()

        private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
        val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

        private val _completedEvents = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 64)
        val completedEvents: SharedFlow<Pair<String, String>> = _completedEvents.asSharedFlow()

        private val _failedEvents = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 64)
        val failedEvents: SharedFlow<Pair<String, String>> = _failedEvents.asSharedFlow()

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (mgr.getNotificationChannel(CHANNEL_DOWNLOADS) == null) {
                val ch = NotificationChannel(
                    CHANNEL_DOWNLOADS,
                    "Offline downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows background progress when saving songs, albums, or playlists offline"
                    setShowBadge(false)
                }
                mgr.createNotificationChannel(ch)
            }
        }

        fun enqueue(context: Context, tracks: List<Track>) {
            if (tracks.isEmpty()) return
            val app = context.applicationContext
            ensureChannel(app)
            synchronized(queueLock) {
                val existing = loadPersistedQueue(app)
                val merged = mergePendingQueue(existing, tracks)
                savePersistedQueue(app, merged)
            }
            tracks.forEach { t ->
                _progress.update { current -> if (current.containsKey(t.id)) current else current + (t.id to 0f) }
            }
            val intent = Intent(app, EcoDotDownloadService::class.java).apply { action = ACTION_ENQUEUE }
            runCatching {
                ContextCompat.startForegroundService(app, intent)
            }.onFailure { err ->
                Log.w(TAG, "Unable to start download foreground service: ${err.message}")
            }
        }

        fun resumeIfPending(context: Context) {
            val app = context.applicationContext
            if (loadPersistedQueue(app).isEmpty()) return
            ensureChannel(app)
            val intent = Intent(app, EcoDotDownloadService::class.java).apply { action = ACTION_RESUME_PENDING }
            runCatching {
                ContextCompat.startForegroundService(app, intent)
            }
        }

        fun cancelAll(context: Context) {
            val app = context.applicationContext
            val intent = Intent(app, EcoDotDownloadService::class.java).apply { action = ACTION_CANCEL_ALL }
            runCatching { app.startService(intent) }
        }

        fun hasPendingQueue(context: Context): Boolean = loadPersistedQueue(context.applicationContext).isNotEmpty()

        internal fun mergePendingQueue(existing: List<Track>, incoming: List<Track>): List<Track> {
            val seen = existing.map { it.id }.toMutableSet()
            return existing + incoming.filter { it.id.isNotBlank() && seen.add(it.id) }
        }

        internal fun computeBatchProgressPercent(
            completedCount: Int,
            totalCount: Int,
            inFlightProgress: List<Float>
        ): Int {
            val safeTotal = totalCount.coerceAtLeast(1)
            val partial = inFlightProgress.sumOf { it.coerceIn(0f, 1f).toDouble() }.toFloat()
            val overall = ((completedCount + partial) / safeTotal.toFloat()).coerceIn(0f, 1f)
            return (overall * 100f).toInt()
        }

        private fun removeFromPersistedQueue(context: Context, trackId: String) {
            synchronized(queueLock) {
                val next = loadPersistedQueue(context).filterNot { it.id == trackId }
                savePersistedQueue(context, next)
            }
        }

        internal fun encodeTracksJson(tracks: List<Track>): String {
            val arr = JSONArray()
            tracks.forEach { t ->
                arr.put(
                    JSONObject()
                        .put("id", t.id)
                        .put("title", t.title)
                        .put("artist", t.artist)
                        .put("album", t.album)
                        .put("duration", t.duration)
                        .put("path", t.path)
                        .put("albumArtUri", t.albumArtUri ?: "")
                        .put("isYouTube", t.isYouTube)
                )
            }
            return arr.toString()
        }

        internal fun decodeTracksJson(raw: String?): List<Track> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                        add(
                            Track(
                                id = id,
                                title = o.optString("title"),
                                artist = o.optString("artist"),
                                album = o.optString("album"),
                                duration = o.optLong("duration", 0L),
                                path = o.optString("path"),
                                albumArtUri = o.optString("albumArtUri").takeIf { it.isNotBlank() },
                                isYouTube = o.optBoolean("isYouTube", true)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        private fun loadPersistedQueue(context: Context): List<Track> {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_QUEUE, null)
            return decodeTracksJson(raw)
        }

        private fun savePersistedQueue(context: Context, tracks: List<Track>) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_QUEUE, encodeTracksJson(tracks))
                .commit()
        }
    }
}
