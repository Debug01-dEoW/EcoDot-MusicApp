package com.example.ecodot.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import android.content.ComponentName
import com.example.ecodot.data.local.database.EcoDotDatabase
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.local.entities.UserProfile
import com.example.ecodot.data.local.entities.PlaybackHistoryWithTrack
import com.example.ecodot.data.local.entities.RecentSearchItem
import com.example.ecodot.data.local.entities.FollowedArtist
import com.example.ecodot.data.repository.MusicRepository
import com.example.ecodot.playback.EcoDotSessionService
import com.example.ecodot.data.local.prefs.VideoQuality
import android.net.Uri
import android.app.DownloadManager
import android.content.Context
import android.os.Environment
import android.os.Build
import android.provider.MediaStore
import android.content.ContentValues
import java.io.File
import androidx.core.net.toUri
import androidx.media3.common.C
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import androidx.room.Room
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import android.widget.Toast
import android.util.Log
import androidx.media3.common.MediaMetadata
import com.example.ecodot.data.remote.LrcLibResponse
import com.example.ecodot.data.remote.NetworkOptimization
import com.example.ecodot.data.remote.VideoInfo
import com.example.ecodot.playback.PlaybackStability
import androidx.compose.ui.graphics.Color
import android.os.Bundle
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.palette.graphics.Palette
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C as MediaC
import com.example.ecodot.util.NetworkMonitor
import com.example.ecodot.util.NetworkState

data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val startChar: Int = 0,
    val endChar: Int = text.length
)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList()
)

typealias Artist = com.example.ecodot.domain.model.Artist
typealias Album = com.example.ecodot.domain.model.Album
typealias Genre = com.example.ecodot.domain.model.Genre

enum class HomeTab {
    Home, Library, Search
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MusicViewModel(application: Application) : AndroidViewModel(application) {
    private val TAG = "MusicViewModel"

    private val database = EcoDotDatabase.getInstance(application)

    private val repository = MusicRepository(
        application, 
        database.trackDao(), 
        database.historyDao(),
        database.profileDao(),
        database.playlistDao(),
        database.recentSearchDao(),
        database.followedArtistDao()
    )
    
    private val lyricsRepository = com.example.ecodot.data.remote.LyricsRepository()

    // ── App In-App Updater ──
    val appUpdateManager = com.example.ecodot.util.AppUpdateManager(application)
    val updateStatus: StateFlow<com.example.ecodot.util.UpdateStatus> = appUpdateManager.status

    fun checkForUpdates(force: Boolean = true, startDownloadImmediately: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val found = appUpdateManager.checkForUpdates(force = force)
            _lastUpdateCheckTime.value = prefsManager.lastUpdateCheckTime
            if (startDownloadImmediately && found != null) {
                appUpdateManager.downloadUpdate(found)
            }
        }
    }

    fun downloadUpdate(info: com.example.ecodot.util.AppUpdateInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            appUpdateManager.downloadUpdate(info)
        }
    }

    fun installUpdate(apkFile: java.io.File): Boolean {
        return appUpdateManager.installApk(apkFile)
    }

    fun dismissUpdate() {
        appUpdateManager.dismissUpdate()
    }

    private val prefsManager = com.example.ecodot.data.local.prefs.UserPreferencesManager(application)

    // ── Backup & Restore Manager ──
    private val backupManager = com.example.ecodot.data.backup.EcoDotBackupManager(
        application,
        database,
        prefsManager
    )

    private val _autoBackupSchedule = MutableStateFlow(
        com.example.ecodot.data.backup.BackupSchedule.fromKey(prefsManager.autoBackupFrequency)
    )
    val autoBackupSchedule: StateFlow<com.example.ecodot.data.backup.BackupSchedule> =
        _autoBackupSchedule.asStateFlow()

    private val _lastBackupTimestamp = MutableStateFlow(prefsManager.lastBackupTimestamp)
    val lastBackupTimestamp: StateFlow<Long> = _lastBackupTimestamp.asStateFlow()

    private val _lastBackupSummary = MutableStateFlow(prefsManager.lastBackupSummary)
    val lastBackupSummary: StateFlow<String> = _lastBackupSummary.asStateFlow()

    private val _autoBackupFolderLabel = MutableStateFlow(
        backupManager.getSafFolderDisplayName(prefsManager.autoBackupTreeUri)
    )
    val autoBackupFolderLabel: StateFlow<String?> = _autoBackupFolderLabel.asStateFlow()

    private val _isBackupInProgress = MutableStateFlow(false)
    val isBackupInProgress: StateFlow<Boolean> = _isBackupInProgress.asStateFlow()

    private val _discoveredSafBackupUri = MutableSharedFlow<Uri>(extraBufferCapacity = 1)
    val discoveredSafBackupUri: SharedFlow<Uri> = _discoveredSafBackupUri.asSharedFlow()

    // ── Sleep Timer State ──
    private val _sleepTimerRemaining = MutableStateFlow<Long?>(null) // in seconds, or 0 for End of Track, or null for none
    val sleepTimerRemaining: StateFlow<Long?> = _sleepTimerRemaining.asStateFlow()
    private var sleepTimerSyncJob: Job? = null

    private val downloadedFilePaths = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val _downloadedFileTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedTrackIds: StateFlow<Set<String>> = _downloadedFileTrackIds.asStateFlow()

    private val sleepTimerSignal = MutableStateFlow(0L)
    private var sleepTimerPrefsListener: android.content.SharedPreferences.OnSharedPreferenceChangeListener? = null

    init {
        com.example.ecodot.notifications.NotificationInboxStore.ensureLoaded(getApplication())
        refreshDownloadedFilesAsync()
        startSleepTimerSync()
        checkScheduledAutoBackup()
        syncCloudLibraryOnStartupIfSignedIn()
        startFriendPresenceHeartbeat()
    }

    fun refreshDownloadedFilesAsync() {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>().applicationContext
            val discovered = HashMap<String, String>()
            context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)?.listFiles()?.forEach { f ->
                if (f.isFile && f.name.endsWith(".m4a")) {
                    if (f.length() > 0L) {
                        discovered[f.name.removeSuffix(".m4a")] = f.absolutePath
                    } else {
                        runCatching { f.delete() }
                    }
                }
            }
            context.filesDir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.startsWith("ecodot_download_") && f.name.endsWith(".m4a")) {
                    if (f.length() > 0L) {
                        val id = f.name.removePrefix("ecodot_download_").removeSuffix(".m4a")
                        discovered.putIfAbsent(id, f.absolutePath)
                    } else {
                        runCatching { f.delete() }
                    }
                }
            }
            downloadedFilePaths.clear()
            downloadedFilePaths.putAll(discovered)
            _downloadedFileTrackIds.value = discovered.keys.toSet()
            reconcileDownloadsPlaylistWithDisk(discovered)
        }
    }

    /**
     * Keeps the "Downloads" Room playlist strictly synchronized with actual non-empty `.m4a` files
     * on disk: removes phantom DB rows without a file, repairs `isYouTube` if previously wiped,
     * and restores any verified downloaded track missing from the Downloads folder.
     */
    private suspend fun reconcileDownloadsPlaylistWithDisk(discovered: Map<String, String>) {
        try {
            val playlists = repository.allPlaylists.firstOrNull().orEmpty()
            var downloadsPlaylist = playlists.find { it.name == "Downloads" }
            val allDbTracks = database.trackDao().getAllTracksOnce().associateBy { it.id }

            // Repair downloaded EcoDot tracks whose isYouTube flag was previously cleared
            discovered.forEach { (trackId, localPath) ->
                val dbTrack = allDbTracks[trackId]
                if (dbTrack != null && !dbTrack.isYouTube && localPath.contains("ecodot", ignoreCase = true)) {
                    repository.saveTrack(dbTrack.copy(path = localPath, isYouTube = true))
                }
            }

            if (downloadsPlaylist != null) {
                val existingRows = repository.getTracksInPlaylist(downloadsPlaylist.id).firstOrNull().orEmpty()
                val existingIds = existingRows.map { it.id }.toSet()
                existingRows.forEach { t ->
                    if (!discovered.containsKey(t.id)) {
                        repository.removeTrackFromPlaylist(downloadsPlaylist!!.id, t.id)
                    }
                }
                discovered.keys.forEach { diskId ->
                    if (diskId !in existingIds) {
                        allDbTracks[diskId]?.let { dbTrack ->
                            repository.addTrackToPlaylist(downloadsPlaylist!!.id, dbTrack)
                        }
                    }
                }
            } else if (discovered.isNotEmpty()) {
                val newId = repository.createPlaylist("Downloads", "Offline tracks")
                downloadsPlaylist = repository.allPlaylists.firstOrNull()?.find { it.id == newId }
                if (downloadsPlaylist != null) {
                    discovered.keys.forEach { diskId ->
                        allDbTracks[diskId]?.let { dbTrack ->
                            repository.addTrackToPlaylist(downloadsPlaylist.id, dbTrack)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "reconcileDownloadsPlaylistWithDisk skipped: ${e.message}")
        }
    }

    private fun checkScheduledAutoBackup() {
        viewModelScope.launch(Dispatchers.IO) {
            val migrationRes = backupManager.runPreMigrationAutoBackupAndWipeLegacyProfile(
                appVersionName = appUpdateManager.currentVersionName,
                appVersionCode = appUpdateManager.currentVersionCode
            )
            if (migrationRes?.success == true) {
                _lastBackupTimestamp.value = prefsManager.lastBackupTimestamp
                _lastBackupSummary.value = prefsManager.lastBackupSummary
            }
            val result = backupManager.runAutoBackupIfDue(appUpdateManager.currentVersionName)
            if (result?.success == true) {
                _lastBackupTimestamp.value = prefsManager.lastBackupTimestamp
                _lastBackupSummary.value = prefsManager.lastBackupSummary
                com.example.ecodot.notifications.EcoDotNotificationManager
                    .postAutoBackupNotification(getApplication(), result)
            }
        }
    }

    fun setAutoBackupSchedule(schedule: com.example.ecodot.data.backup.BackupSchedule) {
        prefsManager.autoBackupFrequency = schedule.key
        _autoBackupSchedule.value = schedule
        if (schedule != com.example.ecodot.data.backup.BackupSchedule.OFF) {
            checkScheduledAutoBackup()
        }
    }

    fun setAutoBackupFolderUri(uri: Uri?) {
        val context = getApplication<Application>()
        if (uri == null) {
            prefsManager.autoBackupTreeUri = null
            _autoBackupFolderLabel.value = null
            return
        }
        runCatching {
            val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        prefsManager.autoBackupTreeUri = uri.toString()
        _autoBackupFolderLabel.value = backupManager.getSafFolderDisplayName(uri.toString())

        viewModelScope.launch(Dispatchers.IO) {
            val existingBackup = backupManager.findLatestBackupInSafTree(uri)
            if (existingBackup != null) {
                _discoveredSafBackupUri.tryEmit(existingBackup)
            }
        }
    }

    fun backupNow(onComplete: ((com.example.ecodot.data.backup.BackupOperationResult) -> Unit)? = null) {
        if (_isBackupInProgress.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isBackupInProgress.value = true
            try {
                val result = backupManager.exportAutoBackup(appUpdateManager.currentVersionName)
                if (result.success) {
                    _lastBackupTimestamp.value = prefsManager.lastBackupTimestamp
                    _lastBackupSummary.value = prefsManager.lastBackupSummary
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(getApplication(), result.message, Toast.LENGTH_SHORT).show()
                    onComplete?.invoke(result)
                }
            } finally {
                _isBackupInProgress.value = false
            }
        }
    }

    fun backupToUri(uri: Uri, onComplete: ((com.example.ecodot.data.backup.BackupOperationResult) -> Unit)? = null) {
        if (_isBackupInProgress.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isBackupInProgress.value = true
            try {
                val result = backupManager.exportToUri(uri, appUpdateManager.currentVersionName)
                if (result.success) {
                    _lastBackupTimestamp.value = prefsManager.lastBackupTimestamp
                    _lastBackupSummary.value = prefsManager.lastBackupSummary
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(getApplication(), result.message, Toast.LENGTH_LONG).show()
                    onComplete?.invoke(result)
                }
            } finally {
                _isBackupInProgress.value = false
            }
        }
    }

    fun restoreFromUri(
        uri: Uri,
        mode: com.example.ecodot.data.backup.RestoreMode,
        onComplete: ((com.example.ecodot.data.backup.BackupOperationResult) -> Unit)? = null
    ) {
        if (_isBackupInProgress.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isBackupInProgress.value = true
            try {
                val result = backupManager.restoreFromUri(uri, mode)
                if (result.success) {
                    withContext(Dispatchers.Main) {
                        refreshPreferencesStateAfterRestore()
                    }
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(getApplication(), result.message, Toast.LENGTH_LONG).show()
                    onComplete?.invoke(result)
                }
            } finally {
                _isBackupInProgress.value = false
            }
        }
    }

    private fun refreshPreferencesStateAfterRestore() {
        _audioQuality.value = prefsManager.audioQuality
        _videoQuality.value = prefsManager.videoQuality
        _offlineMode.value = prefsManager.offlineMode
        _killServiceOnExit.value = prefsManager.killServiceOnExit
        _crossfadeEnabled.value = prefsManager.crossfadeEnabled
        _crossfadeDuration.value = prefsManager.crossfadeDuration
        _crossfadeSkipAlbum.value = prefsManager.crossfadeSkipAlbum
        _crossfadeDjMode.value = prefsManager.crossfadeDjMode
        _appleAutoMixEnabled.value = prefsManager.appleAutoMixEnabled
        _normalizeVolume.value = prefsManager.normalizeVolume
        _skipSilent.value = prefsManager.skipSilent
        _sponsorBlockEnabled.value = prefsManager.sponsorBlockEnabled
        _sponsorBlockCategories.value = prefsManager.sponsorBlockCategories
        _themeMode.value = prefsManager.themeMode
        _themeColorSource.value = prefsManager.themeColorSource
        _customThemeColorHex.value = prefsManager.customThemeColorHex
        _liquidGlassEnabled.value = prefsManager.liquidGlassEnabled
        _liquidGlassTint.value = prefsManager.liquidGlassTint
        _winterSnowEnabled.value = prefsManager.winterSnowEnabled
        _appLogoStyle.value = prefsManager.appLogoStyle
        com.example.ecodot.util.AppIconManager.syncLauncherIconState(getApplication(), prefsManager)
        _autoCheckUpdates.value = prefsManager.autoCheckUpdates
        _updateNotificationsEnabled.value = prefsManager.updateNotificationsEnabled
        _dailyEngagementNotificationsEnabled.value = prefsManager.dailyEngagementNotificationsEnabled
        _lyricsOffsetMs.value = prefsManager.lyricsOffsetMs
        _lyricsStyle.value = prefsManager.lyricsStyle
        _lyricsProvider.value = prefsManager.lyricsProvider
        _lyricsRomanizationEnabled.value = prefsManager.lyricsRomanizationEnabled
        _lyricsRomanizationLanguages.value = prefsManager.lyricsRomanizationLanguages
        _playbackSpeed.value = prefsManager.playbackSpeed
        _playbackPitch.value = prefsManager.playbackPitch
        _savedAlbums.value = loadSavedAlbumsFromPrefs()
        _cacheLimitMb.value = prefsManager.cacheLimitMb
        _dataSaver.value = prefsManager.dataSaver
        _playerStyle.value = prefsManager.playerStyle
        _eqEnabled.value = prefsManager.equalizerEnabled
        _eqPreampDb.value = prefsManager.eqPreampDb
        _selectedAutoEqName.value = prefsManager.selectedAutoEqName
        _selectedAutoEqSource.value = prefsManager.selectedAutoEqSource
        _virtualizerStrength.value = prefsManager.virtualizerStrength
        _bassBoostStrength.value = prefsManager.bassBoostStrength
        _selectedEqPreset.value = prefsManager.selectedEqPreset
        _customEqPresets.value = com.example.ecodot.domain.model.decodeCustomEqPresets(prefsManager.customEqPresetsRaw)

        val bandCount = deviceEqSpec.value.bandCount
        val decodedBands = if (prefsManager.customEqBandsRaw.isNotBlank()) {
            com.example.ecodot.domain.model.decodeEqBands(prefsManager.customEqBandsRaw, bandCount)
        } else {
            val allPresets = com.example.ecodot.domain.model.DEFAULT_EQ_PRESETS + _customEqPresets.value
            val p = allPresets.find { it.name == prefsManager.selectedEqPreset }
            (0 until bandCount).associateWith { idx -> p?.bands?.getOrElse(idx) { 0 } ?: 0 }
        }
        _eqBands.value = decodedBands
        decodedBands.forEach { (idx, level) ->
            sendCustomCommand(EcoDotSessionService.ACTION_SET_EQ_BAND, Bundle().apply {
                putInt("band", idx)
                putInt("level", level)
            })
        }
        sendCustomCommand(EcoDotSessionService.ACTION_SET_EQ_PREAMP, Bundle().apply {
            putFloat("preampDb", prefsManager.eqPreampDb)
        })
        sendCustomCommand(EcoDotSessionService.ACTION_SET_VIRTUALIZER, Bundle().apply {
            putInt("strength", prefsManager.virtualizerStrength)
        })
        sendCustomCommand(EcoDotSessionService.ACTION_SET_BASS_BOOST, Bundle().apply {
            putInt("strength", prefsManager.bassBoostStrength)
        })
        sendCustomCommand(EcoDotSessionService.ACTION_SET_EQ_ENABLED, Bundle().apply {
            putBoolean("enabled", prefsManager.equalizerEnabled)
        })
        sendCustomCommand(EcoDotSessionService.ACTION_SET_NORMALIZE_VOLUME, Bundle().apply {
            putBoolean("enabled", prefsManager.normalizeVolume)
        })

        _autoBackupSchedule.value = com.example.ecodot.data.backup.BackupSchedule.fromKey(prefsManager.autoBackupFrequency)
        _autoBackupFolderLabel.value = backupManager.getSafFolderDisplayName(prefsManager.autoBackupTreeUri)
        _selectedHomeCountry.value = prefsManager.selectedHomeCountry
        refreshDynamicFeedContext(prefsManager.selectedHomeCountry)
        hydrateAuthSessionState()
        _endlessMode.value = prefsManager.endlessModeEnabled
        prefsManager.shuffleModeEnabled = false
        _shuffleMode.value = false
        _repeatMode.value = prefsManager.repeatMode
    }

    // ── Spotify Playlist & Liked Songs Importer ─────────────────────────────
    private val spotifyImportService = com.example.ecodot.data.importer.SpotifyImportService(repository)
    private val _spotifyImportState = MutableStateFlow(SpotifyImportUiState())
    val spotifyImportState: StateFlow<SpotifyImportUiState> = _spotifyImportState.asStateFlow()
    private val _pendingOpenPlaylistId = MutableStateFlow<Long?>(null)
    val pendingOpenPlaylistId: StateFlow<Long?> = _pendingOpenPlaylistId.asStateFlow()
    private var spotifyMatchJob: Job? = null
    private val spotifyMatchMutex = Mutex()

    fun requestOpenPlaylistInLibrary(playlistId: Long) {
        _pendingOpenPlaylistId.value = playlistId
    }

    fun consumePendingOpenPlaylistId() {
        _pendingOpenPlaylistId.value = null
    }

    fun resolveUniquePlaylistName(desiredName: String): String =
        com.example.ecodot.data.importer.SpotifyImportSafety.resolveUniquePlaylistName(
            desiredName = desiredName,
            existingPlaylistNames = allPlaylists.value.map { it.name }
        )

    fun fetchSpotifyFromUrl(rawUrl: String) {
        spotifyMatchJob?.cancel()
        val trimmed = rawUrl.trim()
        viewModelScope.launch {
            _spotifyImportState.value = _spotifyImportState.value.copy(
                lastInputUrl = trimmed,
                collections = emptyList(),
                matchedItems = emptyList(),
                isLoadingSource = true,
                isMatching = false,
                errorMessage = null,
                importDoneMessage = null,
                lastSavedPlaylistId = null,
                lastSavedPlaylistName = null
            )
            val res = spotifyImportService.fetchFromSpotifyUrl(trimmed)
            res.onSuccess { collection ->
                applyLoadedSpotifyCollections(listOf(collection))
            }.onFailure { err ->
                _spotifyImportState.value = _spotifyImportState.value.copy(
                    isLoadingSource = false,
                    errorMessage = err.message ?: "Failed to read Spotify link"
                )
            }
        }
    }

    fun loadSpotifyFromFile(uri: Uri) {
        spotifyMatchJob?.cancel()
        viewModelScope.launch {
            _spotifyImportState.value = _spotifyImportState.value.copy(
                collections = emptyList(),
                matchedItems = emptyList(),
                isLoadingSource = true,
                isMatching = false,
                errorMessage = null,
                importDoneMessage = null,
                lastSavedPlaylistId = null,
                lastSavedPlaylistName = null
            )
            val res = spotifyImportService.parseFromFile(getApplication(), uri)
            res.onSuccess { collections ->
                applyLoadedSpotifyCollections(collections)
            }.onFailure { err ->
                _spotifyImportState.value = _spotifyImportState.value.copy(
                    isLoadingSource = false,
                    errorMessage = err.message ?: "Could not parse imported file"
                )
            }
        }
    }

    fun returnToSpotifySourceStep() {
        spotifyMatchJob?.cancel()
        _spotifyImportState.value = _spotifyImportState.value.copy(
            collections = emptyList(),
            selectedCollectionIndex = 0,
            matchedItems = emptyList(),
            isLoadingSource = false,
            isMatching = false,
            matchedCompletedCount = 0,
            errorMessage = null,
            importDoneMessage = null,
            lastImportedTracks = emptyList(),
            lastSavedPlaylistId = null,
            lastSavedPlaylistName = null,
            destinationExistingTrackIds = emptySet()
        )
    }

    fun selectSpotifyCollection(index: Int) {
        val current = _spotifyImportState.value
        val collection = current.collections.getOrNull(index) ?: return
        spotifyMatchJob?.cancel()
        val defaultDest = if (collection.isLikedLibrary) {
            com.example.ecodot.data.importer.SpotifyImportDestination.LIKED_SONGS
        } else {
            com.example.ecodot.data.importer.SpotifyImportDestination.NEW_PLAYLIST
        }
        val initialItems = collection.tracks.mapIndexed { idx, spec ->
            com.example.ecodot.data.importer.MatchedSpotifyItem(
                index = idx,
                source = spec,
                isSelected = true,
                confidence = com.example.ecodot.data.importer.MatchConfidence.SEARCHING
            )
        }
        val existingCustom = allPlaylists.value.firstOrNull {
            it.name != "Liked Songs" && it.name != "Downloads"
        }?.id
        _spotifyImportState.value = current.copy(
            selectedCollectionIndex = index,
            matchedItems = initialItems,
            isLoadingSource = false,
            isMatching = initialItems.isNotEmpty(),
            matchedCompletedCount = 0,
            errorMessage = null,
            destination = defaultDest,
            customPlaylistName = if (collection.isLikedLibrary) "Spotify Liked Songs" else collection.name,
            selectedExistingPlaylistId = current.selectedExistingPlaylistId ?: existingCustom,
            importDoneMessage = null,
            lastImportedTracks = emptyList(),
            lastSavedPlaylistId = null,
            lastSavedPlaylistName = null
        )
        refreshDestinationExistingIds()
        startMatchingSpotifyItems(collection.tracks)
    }

    private fun applyLoadedSpotifyCollections(collections: List<com.example.ecodot.data.importer.SpotifyCollectionSource>) {
        if (collections.isEmpty()) {
            _spotifyImportState.value = _spotifyImportState.value.copy(
                collections = emptyList(),
                isLoadingSource = false,
                errorMessage = "No tracks found in source"
            )
            return
        }
        _spotifyImportState.value = _spotifyImportState.value.copy(
            collections = collections,
            isLoadingSource = false
        )
        selectSpotifyCollection(0)
    }

    private fun startMatchingSpotifyItems(tracks: List<com.example.ecodot.data.importer.SpotifyTrackSpec>) {
        if (tracks.isEmpty()) return
        spotifyMatchJob = viewModelScope.launch(Dispatchers.IO) {
            val semaphore = kotlinx.coroutines.sync.Semaphore(3)
            val working = _spotifyImportState.value.matchedItems.toMutableList()
            var completed = 0

            val jobs = tracks.mapIndexed { idx, spec ->
                async {
                    semaphore.acquire()
                    try {
                        val matched = spotifyImportService.matchTrack(idx, spec)
                        spotifyMatchMutex.withLock {
                            if (idx in working.indices) {
                                working[idx] = matched
                            }
                            completed++
                            _spotifyImportState.value = _spotifyImportState.value.copy(
                                matchedItems = working.toList(),
                                matchedCompletedCount = completed
                            )
                        }
                    } finally {
                        semaphore.release()
                    }
                }
            }
            jobs.forEach { it.await() }
            _spotifyImportState.value = _spotifyImportState.value.copy(isMatching = false)
        }
    }

    fun cancelSpotifyMatching() {
        spotifyMatchJob?.cancel()
        val updated = _spotifyImportState.value.matchedItems.map { item ->
            if (item.confidence == com.example.ecodot.data.importer.MatchConfidence.SEARCHING) {
                item.copy(
                    isSelected = false,
                    confidence = com.example.ecodot.data.importer.MatchConfidence.NOT_FOUND,
                    errorNote = "Cancelled"
                )
            } else item
        }
        _spotifyImportState.value = _spotifyImportState.value.copy(
            isMatching = false,
            matchedItems = updated
        )
    }

    fun retryUnmatchedSpotifyTracks() {
        val current = _spotifyImportState.value
        val indicesToRetry = current.matchedItems.mapIndexedNotNull { idx, item ->
            if (item.selectedTrack == null) idx else null
        }
        if (indicesToRetry.isEmpty()) return
        spotifyMatchJob?.cancel()
        val reset = current.matchedItems.toMutableList()
        indicesToRetry.forEach { idx ->
            reset[idx] = reset[idx].copy(
                confidence = com.example.ecodot.data.importer.MatchConfidence.SEARCHING,
                errorNote = null
            )
        }
        _spotifyImportState.value = current.copy(
            matchedItems = reset,
            isMatching = true
        )
        spotifyMatchJob = viewModelScope.launch(Dispatchers.IO) {
            val semaphore = kotlinx.coroutines.sync.Semaphore(3)
            val working = _spotifyImportState.value.matchedItems.toMutableList()
            val jobs = indicesToRetry.map { idx ->
                async {
                    semaphore.acquire()
                    try {
                        val matched = spotifyImportService.matchTrack(idx, working[idx].source)
                        spotifyMatchMutex.withLock {
                            working[idx] = matched
                            _spotifyImportState.value = _spotifyImportState.value.copy(
                                matchedItems = working.toList()
                            )
                        }
                    } finally {
                        semaphore.release()
                    }
                }
            }
            jobs.forEach { it.await() }
            _spotifyImportState.value = _spotifyImportState.value.copy(isMatching = false)
        }
    }

    fun toggleSpotifyItemSelected(index: Int) {
        val current = _spotifyImportState.value
        val item = current.matchedItems.getOrNull(index) ?: return
        if (item.selectedTrack == null) return
        val updated = current.matchedItems.toMutableList()
        updated[index] = item.copy(isSelected = !item.isSelected)
        _spotifyImportState.value = current.copy(matchedItems = updated)
    }

    fun setAllSpotifyItemsSelected(selected: Boolean) {
        val current = _spotifyImportState.value
        val updated = current.matchedItems.map { item ->
            if (item.selectedTrack != null) item.copy(isSelected = selected) else item.copy(isSelected = false)
        }
        _spotifyImportState.value = current.copy(matchedItems = updated)
    }

    fun selectSpotifyCandidateForItem(itemIndex: Int, candidateIndex: Int) {
        val current = _spotifyImportState.value
        val item = current.matchedItems.getOrNull(itemIndex) ?: return
        if (candidateIndex !in item.candidates.indices) return
        val updated = current.matchedItems.toMutableList()
        updated[itemIndex] = item.copy(
            selectedCandidateIndex = candidateIndex,
            isSelected = true,
            confidence = com.example.ecodot.data.importer.MatchConfidence.MANUAL
        )
        _spotifyImportState.value = current.copy(matchedItems = updated)
    }

    fun searchCustomMatchForItem(query: String, onResults: (List<Track>) -> Unit) {
        if (query.isBlank()) {
            onResults(emptyList())
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val results = runCatching { repository.searchTracksForMatching(query.trim()) }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) {
                onResults(results)
            }
        }
    }

    fun applyCustomMatchToItem(itemIndex: Int, track: Track) {
        val current = _spotifyImportState.value
        val item = current.matchedItems.getOrNull(itemIndex) ?: return
        val updatedCandidates = listOf(track) + item.candidates.filterNot { it.id == track.id }
        val updated = current.matchedItems.toMutableList()
        updated[itemIndex] = item.copy(
            candidates = updatedCandidates.take(6),
            selectedCandidateIndex = 0,
            isSelected = true,
            confidence = com.example.ecodot.data.importer.MatchConfidence.MANUAL,
            errorNote = null
        )
        _spotifyImportState.value = current.copy(matchedItems = updated)
    }

    fun setSpotifyDestination(destination: com.example.ecodot.data.importer.SpotifyImportDestination) {
        _spotifyImportState.value = _spotifyImportState.value.copy(destination = destination)
        refreshDestinationExistingIds()
    }

    fun setSpotifyCustomPlaylistName(name: String) {
        _spotifyImportState.value = _spotifyImportState.value.copy(customPlaylistName = name)
    }

    fun setSpotifyExistingPlaylistId(playlistId: Long) {
        _spotifyImportState.value = _spotifyImportState.value.copy(selectedExistingPlaylistId = playlistId)
        refreshDestinationExistingIds()
    }

    fun setSpotifyDownloadAfterImport(enabled: Boolean) {
        _spotifyImportState.value = _spotifyImportState.value.copy(downloadAfterImport = enabled)
    }

    fun setSpotifySkipDuplicates(enabled: Boolean) {
        _spotifyImportState.value = _spotifyImportState.value.copy(skipDuplicates = enabled)
    }

    private fun refreshDestinationExistingIds() {
        val state = _spotifyImportState.value
        val targetId = when (state.destination) {
            com.example.ecodot.data.importer.SpotifyImportDestination.LIKED_SONGS ->
                allPlaylists.value.find { it.name == "Liked Songs" }?.id
            com.example.ecodot.data.importer.SpotifyImportDestination.EXISTING_PLAYLIST ->
                state.selectedExistingPlaylistId
            com.example.ecodot.data.importer.SpotifyImportDestination.NEW_PLAYLIST -> null
        }
        if (targetId == null) {
            _spotifyImportState.value = _spotifyImportState.value.copy(destinationExistingTrackIds = emptySet())
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ids = runCatching { repository.getPlaylistTrackIdsOnce(targetId) }.getOrDefault(emptySet())
            _spotifyImportState.value = _spotifyImportState.value.copy(destinationExistingTrackIds = ids)
        }
    }

    fun saveImportedSpotifyTracks() {
        val state = _spotifyImportState.value
        if (state.isSavingImport) return
        val chosenTracks = state.matchedItems
            .filter { it.isSelected }
            .mapNotNull { it.selectedTrack }
            .distinctBy { it.id }
        if (chosenTracks.isEmpty()) {
            Toast.makeText(getApplication(), "No matched tracks selected to import", Toast.LENGTH_SHORT).show()
            return
        }

        val activeCollection = state.collections.getOrNull(state.selectedCollectionIndex)
        viewModelScope.launch(Dispatchers.IO) {
            _spotifyImportState.value = _spotifyImportState.value.copy(isSavingImport = true, errorMessage = null)
            try {
                var targetPlaylistId: Long? = null
                var targetName = "Liked Songs"

                when (state.destination) {
                    com.example.ecodot.data.importer.SpotifyImportDestination.LIKED_SONGS -> {
                        repository.initDefaultPlaylists()
                        val liked = repository.getPlaylistByName("Liked Songs")
                        targetPlaylistId = liked?.id
                        targetName = "Liked Songs"
                    }
                    com.example.ecodot.data.importer.SpotifyImportDestination.NEW_PLAYLIST -> {
                        val desiredName = state.customPlaylistName.trim()
                            .ifBlank { activeCollection?.name ?: "Spotify Import" }
                        // Prevent overwriting or silently merging into an existing playlist when "New Playlist" is selected
                        val uniqueName = resolveUniquePlaylistName(desiredName)
                        targetName = uniqueName
                        targetPlaylistId = repository.createPlaylist(
                            name = uniqueName,
                            description = "Imported from Spotify"
                        )
                    }
                    com.example.ecodot.data.importer.SpotifyImportDestination.EXISTING_PLAYLIST -> {
                        val existingId = state.selectedExistingPlaylistId
                        val pl = allPlaylists.value.find { it.id == existingId }
                        if (pl != null) {
                            targetPlaylistId = pl.id
                            targetName = pl.name
                        }
                    }
                }

                val finalId = targetPlaylistId
                if (finalId == null) {
                    _spotifyImportState.value = _spotifyImportState.value.copy(
                        isSavingImport = false,
                        errorMessage = "Please select or name a destination playlist."
                    )
                    return@launch
                }

                val (addedCount, skippedCount) = repository.addTracksToPlaylistInOrder(
                    playlistId = finalId,
                    tracks = chosenTracks,
                    overrideCoverArtUri = if (state.destination == com.example.ecodot.data.importer.SpotifyImportDestination.NEW_PLAYLIST) {
                        activeCollection?.coverUrl
                    } else null,
                    skipExisting = state.skipDuplicates
                )

                val summaryMsg = when {
                    addedCount == 0 && skippedCount > 0 ->
                        "All $skippedCount selected songs were already in $targetName — skipped to prevent duplicates"
                    skippedCount > 0 ->
                        "Added $addedCount new songs to $targetName ($skippedCount already saved, skipped)"
                    else ->
                        "Added $addedCount songs to $targetName"
                }

                val updatedDestIds = runCatching { repository.getPlaylistTrackIdsOnce(finalId) }.getOrDefault(emptySet())
                _spotifyImportState.value = _spotifyImportState.value.copy(
                    isSavingImport = false,
                    importDoneMessage = summaryMsg,
                    lastImportedTracks = chosenTracks,
                    lastSavedPlaylistId = finalId,
                    lastSavedPlaylistName = targetName,
                    destinationExistingTrackIds = updatedDestIds
                )

                withContext(Dispatchers.Main) {
                    Toast.makeText(getApplication(), summaryMsg, Toast.LENGTH_LONG).show()
                    if (state.downloadAfterImport && chosenTracks.isNotEmpty()) {
                        downloadTracks(chosenTracks)
                    }
                }
                scheduleCloudLibraryUpload()
            } catch (e: Exception) {
                Log.e("SpotifyImport", "Failed to save imported tracks", e)
                _spotifyImportState.value = _spotifyImportState.value.copy(
                    isSavingImport = false,
                    errorMessage = e.message ?: "Import save failed"
                )
            }
        }
    }

    fun resetSpotifyImport() {
        spotifyMatchJob?.cancel()
        _spotifyImportState.value = SpotifyImportUiState()
    }

    private fun startSleepTimerSync() {
        sleepTimerSyncJob?.cancel()
        sleepTimerSyncJob = viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val prefs = context.getSharedPreferences("sleep_timer_prefs", Context.MODE_PRIVATE)
            if (sleepTimerPrefsListener == null) {
                val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                    sleepTimerSignal.value = System.nanoTime()
                }
                sleepTimerPrefsListener = listener
                prefs.registerOnSharedPreferenceChangeListener(listener)
            }
            sleepTimerSignal.collectLatest {
                while (isActive) {
                    val isEndOfTrack = prefs.getBoolean("sleep_timer_end_of_track", false)
                    if (isEndOfTrack) {
                        _sleepTimerRemaining.value = 0L
                        break
                    }
                    val endTimestamp = prefs.getLong("sleep_timer_end_timestamp", 0L)
                    val now = System.currentTimeMillis()
                    if (endTimestamp > now) {
                        _sleepTimerRemaining.value = (endTimestamp - now) / 1000
                        delay(1000)
                    } else {
                        _sleepTimerRemaining.value = null
                        break
                    }
                }
            }
        }
    }

    fun setSleepTimer(minutes: Int) {
        val controller = _controller.value ?: return
        val args = android.os.Bundle().apply {
            putInt("minutes", minutes)
            putBoolean("endOfTrack", false)
        }
        controller.sendCustomCommand(
            androidx.media3.session.SessionCommand("SET_SLEEP_TIMER", android.os.Bundle.EMPTY),
            args
        )
    }

    fun setSleepTimerAtEndOfTrack() {
        val controller = _controller.value ?: return
        val args = android.os.Bundle().apply {
            putBoolean("endOfTrack", true)
        }
        controller.sendCustomCommand(
            androidx.media3.session.SessionCommand("SET_SLEEP_TIMER", android.os.Bundle.EMPTY),
            args
        )
    }

    fun cancelSleepTimer() {
        val controller = _controller.value ?: return
        controller.sendCustomCommand(
            androidx.media3.session.SessionCommand("CANCEL_SLEEP_TIMER", android.os.Bundle.EMPTY),
            android.os.Bundle.EMPTY
        )
    }

    private val _audioQuality = MutableStateFlow(prefsManager.audioQuality)
    val audioQuality: StateFlow<com.example.ecodot.data.local.prefs.AudioQuality> = _audioQuality.asStateFlow()

    fun setAudioQuality(quality: com.example.ecodot.data.local.prefs.AudioQuality) {
        prefsManager.audioQuality = quality
        _audioQuality.value = quality
        sendCustomCommand(
            EcoDotSessionService.ACTION_CLEAR_URL_CACHE,
            Bundle.EMPTY
        )
        if (!_isVideoMode.value) {
            reloadCurrentTrack()
        }
    }

    private val _videoQuality = MutableStateFlow(prefsManager.videoQuality)
    val videoQuality: StateFlow<com.example.ecodot.data.local.prefs.VideoQuality> = _videoQuality.asStateFlow()

    fun setVideoQuality(quality: com.example.ecodot.data.local.prefs.VideoQuality) {
        prefsManager.videoQuality = quality
        _videoQuality.value = quality
        sendCustomCommand(
            EcoDotSessionService.ACTION_CLEAR_URL_CACHE,
            Bundle.EMPTY
        )
        if (_isVideoMode.value) {
            reloadCurrentTrack()
        }
    }

    fun reloadCurrentTrack() {
        val track = _currentTrack.value ?: return
        val controller = _controller.value ?: return
        val currentPosition = controller.currentPosition
        val currentPlayWhenReady = controller.playWhenReady
        
        if (track.isYouTube && !isDownloaded(track.id)) {
            val mediaItem = buildMediaItem(track)
            val currentIndex = controller.currentMediaItemIndex
            if (currentIndex != androidx.media3.common.C.INDEX_UNSET) {
                controller.replaceMediaItem(currentIndex, mediaItem)
                controller.seekTo(currentIndex, currentPosition)
                controller.playWhenReady = currentPlayWhenReady
            }
        }
    }

    private val downloadQueueSemaphore = Semaphore(2)

    private fun findDownloadedFilePath(trackId: String): String? {
        return downloadedFilePaths[trackId]
    }

    fun downloadTrack(track: Track) {
        if (isDownloaded(track.id) || _downloadProgress.value.containsKey(track.id)) return
        _downloadProgress.update { it + (track.id to 0f) }
        viewModelScope.launch(Dispatchers.IO) {
            downloadQueueSemaphore.withPermit {
                downloadTrackInternal(track, showQueuedToast = true)
            }
        }
    }

    private suspend fun downloadTrackInternal(track: Track, showQueuedToast: Boolean) {
        val context = getApplication<Application>().applicationContext
        try {
            val effectiveQuality = NetworkOptimization.resolveEffectiveAudioQuality(
                preferred = prefsManager.audioQuality,
                dataSaver = prefsManager.dataSaver
            )
            if (showQueuedToast) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Downloading ${track.title}...", Toast.LENGTH_SHORT).show()
                }
            }

            val musicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
            val localFile = File(musicDir, "${track.id}.m4a")
            val success = repository.streamDownloadTrackToFile(
                trackId = track.id,
                quality = effectiveQuality,
                destFile = localFile
            ) { progress ->
                _downloadProgress.update { it + (track.id to progress) }
            }

            if (!success || !localFile.exists() || localFile.length() <= 0L) {
                runCatching { localFile.delete() }
                _downloadProgress.update { it - track.id }
                if (showQueuedToast) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Download failed for ${track.title}", Toast.LENGTH_SHORT).show()
                    }
                }
                return
            }

            val existingDbTrack = database.trackDao().getTrackById(track.id)
            val savedTrack = (existingDbTrack ?: track).copy(
                title = existingDbTrack?.title?.ifBlank { track.title } ?: track.title,
                artist = existingDbTrack?.artist?.ifBlank { track.artist } ?: track.artist,
                albumArtUri = existingDbTrack?.albumArtUri ?: track.albumArtUri,
                path = localFile.absolutePath,
                isYouTube = track.isYouTube || (existingDbTrack?.isYouTube == true)
            )
            repository.saveTrack(savedTrack)

            // Register in "Downloads" playlist ONLY after verified completion on disk
            var downloadsPlaylist = repository.allPlaylists.firstOrNull()?.find { it.name == "Downloads" }
            if (downloadsPlaylist == null) {
                val id = repository.createPlaylist("Downloads", "Offline tracks")
                downloadsPlaylist = repository.allPlaylists.firstOrNull()?.find { it.id == id }
            }
            downloadsPlaylist?.let { playlist ->
                repository.addTrackToPlaylist(playlist.id, savedTrack)
            }

            downloadedFilePaths[track.id] = localFile.absolutePath
            _downloadedFileTrackIds.update { it + track.id }
            _downloadProgress.update { it - track.id }
            updateCacheSize()

            if (showQueuedToast) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Downloaded ${track.title}", Toast.LENGTH_SHORT).show()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Download error for ${track.id}", e)
            _downloadProgress.update { it - track.id }
            if (showQueuedToast) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Download failed for ${track.title}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    
    private val _offlineMode = MutableStateFlow(prefsManager.offlineMode)
    val offlineMode: StateFlow<Boolean> = _offlineMode.asStateFlow()

    fun setOfflineMode(enabled: Boolean) {
        prefsManager.offlineMode = enabled
        _offlineMode.value = enabled
    }
    
    private val _killServiceOnExit = MutableStateFlow(prefsManager.killServiceOnExit)
    val killServiceOnExit: StateFlow<Boolean> = _killServiceOnExit.asStateFlow()
    
    fun setKillServiceOnExit(enabled: Boolean) {
        prefsManager.killServiceOnExit = enabled
        _killServiceOnExit.value = enabled
    }
    
    private val _crossfadeEnabled = MutableStateFlow(prefsManager.crossfadeEnabled)
    val crossfadeEnabled: StateFlow<Boolean> = _crossfadeEnabled.asStateFlow()
    
    fun setCrossfadeEnabled(enabled: Boolean) {
        prefsManager.crossfadeEnabled = enabled
        _crossfadeEnabled.value = enabled
        syncCrossfadeSettingsToService()
    }
    
    private val _crossfadeDuration = MutableStateFlow(prefsManager.crossfadeDuration)
    val crossfadeDuration: StateFlow<Int> = _crossfadeDuration.asStateFlow()

    fun setCrossfadeDuration(duration: Int) {
        prefsManager.crossfadeDuration = duration
        _crossfadeDuration.value = duration
        syncCrossfadeSettingsToService()
    }

    private val _crossfadeSkipAlbum = MutableStateFlow(prefsManager.crossfadeSkipAlbum)
    val crossfadeSkipAlbum: StateFlow<Boolean> = _crossfadeSkipAlbum.asStateFlow()

    fun setCrossfadeSkipAlbum(enabled: Boolean) {
        prefsManager.crossfadeSkipAlbum = enabled
        _crossfadeSkipAlbum.value = enabled
        syncCrossfadeSettingsToService()
    }

    private val _crossfadeDjMode = MutableStateFlow(prefsManager.crossfadeDjMode)
    val crossfadeDjMode: StateFlow<Boolean> = _crossfadeDjMode.asStateFlow()

    fun setCrossfadeDjMode(enabled: Boolean) {
        prefsManager.crossfadeDjMode = enabled
        _crossfadeDjMode.value = enabled
        syncCrossfadeSettingsToService()
    }

    private val _appleAutoMixEnabled = MutableStateFlow(prefsManager.appleAutoMixEnabled)
    val appleAutoMixEnabled: StateFlow<Boolean> = _appleAutoMixEnabled.asStateFlow()

    fun setAppleAutoMixEnabled(enabled: Boolean) {
        prefsManager.appleAutoMixEnabled = enabled
        _appleAutoMixEnabled.value = enabled
        if (!enabled) {
            _autoMixVisualState.value = com.example.ecodot.ui.components.player.AutoMixVisualState()
        }
        syncCrossfadeSettingsToService()
    }

    private fun syncCrossfadeSettingsToService() {
        sendCustomCommand(
            EcoDotSessionService.ACTION_UPDATE_CROSSFADE_SETTINGS,
            Bundle().apply {
                putBoolean("enabled", _crossfadeEnabled.value)
                putInt("duration", _crossfadeDuration.value)
                putBoolean("dj_mode", _crossfadeDjMode.value)
                putBoolean("skip_album", _crossfadeSkipAlbum.value)
                putBoolean("apple_automix", _appleAutoMixEnabled.value)
            }
        )
    }

    private val _isCrossfading = MutableStateFlow(false)
    val isCrossfading: StateFlow<Boolean> = _isCrossfading.asStateFlow()

    private val _autoMixVisualState = MutableStateFlow(
        com.example.ecodot.ui.components.player.AutoMixVisualState()
    )
    val autoMixVisualState: StateFlow<com.example.ecodot.ui.components.player.AutoMixVisualState> =
        _autoMixVisualState.asStateFlow()

    private fun applyCrossfadeAndAutoMixExtras(extras: Bundle) {
        val crossfading = extras.getBoolean(EcoDotSessionService.EXTRA_IS_CROSSFADING, false)
        _isCrossfading.value = crossfading
        val rawAutoMix = crossfading &&
            extras.getBoolean(EcoDotSessionService.EXTRA_IS_AUTOMIX, false) &&
            !_isVideoMode.value
        _autoMixVisualState.value = if (rawAutoMix) {
            com.example.ecodot.ui.components.player.AutoMixVisualState(
                isActive = true,
                isBeatMatched = extras.getBoolean(EcoDotSessionService.EXTRA_IS_AUTOMIX_BEAT_MATCHED, false),
                durationMs = extras.getLong(EcoDotSessionService.EXTRA_CROSSFADE_DURATION_MS, 0L),
                matchedBpm = extras.getFloat(EcoDotSessionService.EXTRA_AUTOMIX_BPM, 0f),
                outgoingTrackId = extras.getString(EcoDotSessionService.EXTRA_CROSSFADE_OUTGOING_ID),
                incomingTrackId = extras.getString(EcoDotSessionService.EXTRA_CROSSFADE_INCOMING_ID),
                outgoingArtUrl = extras.getString(EcoDotSessionService.EXTRA_CROSSFADE_OUTGOING_ART),
                incomingArtUrl = extras.getString(EcoDotSessionService.EXTRA_CROSSFADE_INCOMING_ART)
            )
        } else {
            com.example.ecodot.ui.components.player.AutoMixVisualState()
        }
    }

    private val _normalizeVolume = MutableStateFlow(prefsManager.normalizeVolume)
    val normalizeVolume: StateFlow<Boolean> = _normalizeVolume.asStateFlow()

    fun setNormalizeVolume(enabled: Boolean) {
        prefsManager.normalizeVolume = enabled
        _normalizeVolume.value = enabled
        sendCustomCommand(
            EcoDotSessionService.ACTION_SET_NORMALIZE_VOLUME,
            Bundle().apply { putBoolean("enabled", enabled) }
        )
    }

    private val _skipSilent = MutableStateFlow(prefsManager.skipSilent)
    val skipSilent: StateFlow<Boolean> = _skipSilent.asStateFlow()

    fun setSkipSilent(enabled: Boolean) {
        prefsManager.skipSilent = enabled
        _skipSilent.value = enabled
        sendCustomCommand(
            EcoDotSessionService.ACTION_SET_SKIP_SILENCE,
            Bundle().apply { putBoolean("enabled", enabled) }
        )
    }

    private val _sponsorBlockEnabled = MutableStateFlow(prefsManager.sponsorBlockEnabled)
    val sponsorBlockEnabled: StateFlow<Boolean> = _sponsorBlockEnabled.asStateFlow()

    fun setSponsorBlockEnabled(enabled: Boolean) {
        prefsManager.sponsorBlockEnabled = enabled
        _sponsorBlockEnabled.value = enabled
        sendCustomCommand(EcoDotSessionService.ACTION_REFRESH_SPONSOR_SEGMENTS, Bundle.EMPTY)
    }

    private val _sponsorBlockCategories = MutableStateFlow(prefsManager.sponsorBlockCategories)
    val sponsorBlockCategories: StateFlow<Set<String>> = _sponsorBlockCategories.asStateFlow()

    fun setSponsorBlockCategories(categories: Set<String>) {
        prefsManager.sponsorBlockCategories = categories
        _sponsorBlockCategories.value = categories
        sendCustomCommand(EcoDotSessionService.ACTION_REFRESH_SPONSOR_SEGMENTS, Bundle.EMPTY)
    }

    private val _themeMode = MutableStateFlow(prefsManager.themeMode)
    val themeMode: StateFlow<com.example.ecodot.data.local.prefs.ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: com.example.ecodot.data.local.prefs.ThemeMode) {
        prefsManager.themeMode = mode
        _themeMode.value = mode
    }

    private val _themeColorSource = MutableStateFlow(prefsManager.themeColorSource)
    val themeColorSource: StateFlow<com.example.ecodot.data.local.prefs.ThemeColorSource> = _themeColorSource.asStateFlow()

    fun setThemeColorSource(source: com.example.ecodot.data.local.prefs.ThemeColorSource) {
        prefsManager.themeColorSource = source
        _themeColorSource.value = source
        if (source == com.example.ecodot.data.local.prefs.ThemeColorSource.ALBUM_ART) {
            val art = pendingThemeArtUri ?: _currentTrack.value?.albumArtUri
            if (!art.isNullOrBlank()) {
                updateThemeFromArt(art)
            }
        }
    }

    private val _customThemeColorHex = MutableStateFlow(prefsManager.customThemeColorHex)
    val customThemeColorHex: StateFlow<String> = _customThemeColorHex.asStateFlow()

    fun setCustomThemeColorHex(hex: String) {
        val cleaned = hex.removePrefix("#").uppercase()
        val argb = if (cleaned.length == 6) "FF$cleaned" else cleaned.padStart(8, 'F').take(8)
        prefsManager.customThemeColorHex = argb
        _customThemeColorHex.value = argb
    }

    private val _liquidGlassEnabled = MutableStateFlow(prefsManager.liquidGlassEnabled)
    val liquidGlassEnabled: StateFlow<Boolean> = _liquidGlassEnabled.asStateFlow()

    fun setLiquidGlassEnabled(enabled: Boolean) {
        prefsManager.liquidGlassEnabled = enabled
        _liquidGlassEnabled.value = enabled
    }

    private val _liquidGlassTint = MutableStateFlow(prefsManager.liquidGlassTint)
    val liquidGlassTint: StateFlow<Float> = _liquidGlassTint.asStateFlow()

    fun setLiquidGlassTint(tint: Float) {
        val clamped = tint.coerceIn(0f, 1f)
        prefsManager.liquidGlassTint = clamped
        _liquidGlassTint.value = clamped
    }

    private val _winterSnowEnabled = MutableStateFlow(prefsManager.winterSnowEnabled)
    val winterSnowEnabled: StateFlow<Boolean> = _winterSnowEnabled.asStateFlow()

    fun setWinterSnowEnabled(enabled: Boolean) {
        prefsManager.winterSnowEnabled = enabled
        _winterSnowEnabled.value = enabled
    }

    private val _appLogoStyle = MutableStateFlow(prefsManager.appLogoStyle)
    val appLogoStyle: StateFlow<com.example.ecodot.data.local.prefs.AppLogoStyle> = _appLogoStyle.asStateFlow()

    fun setAppLogoStyle(style: com.example.ecodot.data.local.prefs.AppLogoStyle) {
        prefsManager.appLogoStyle = style
        _appLogoStyle.value = style
        com.example.ecodot.util.AppIconManager.applyLauncherIcon(getApplication(), style)
    }

    private val _autoCheckUpdates = MutableStateFlow(prefsManager.autoCheckUpdates)
    val autoCheckUpdates: StateFlow<Boolean> = _autoCheckUpdates.asStateFlow()

    fun setAutoCheckUpdates(enabled: Boolean) {
        prefsManager.autoCheckUpdates = enabled
        _autoCheckUpdates.value = enabled
        com.example.ecodot.notifications.EcoDotNotificationScheduler.syncUpdatePolling(getApplication())
    }

    private val _updateNotificationsEnabled = MutableStateFlow(prefsManager.updateNotificationsEnabled)
    val updateNotificationsEnabled: StateFlow<Boolean> = _updateNotificationsEnabled.asStateFlow()

    fun setUpdateNotificationsEnabled(enabled: Boolean) {
        prefsManager.updateNotificationsEnabled = enabled
        _updateNotificationsEnabled.value = enabled
        com.example.ecodot.notifications.EcoDotNotificationScheduler.syncUpdatePolling(getApplication())
    }

    private val _dailyEngagementNotificationsEnabled = MutableStateFlow(prefsManager.dailyEngagementNotificationsEnabled)
    val dailyEngagementNotificationsEnabled: StateFlow<Boolean> = _dailyEngagementNotificationsEnabled.asStateFlow()

    fun setDailyEngagementNotificationsEnabled(enabled: Boolean) {
        prefsManager.dailyEngagementNotificationsEnabled = enabled
        _dailyEngagementNotificationsEnabled.value = enabled
        com.example.ecodot.notifications.EcoDotNotificationScheduler.syncDailyEngagement(getApplication())
    }

    // ── Developer Profile & 5-Star GitHub Review Prompt State ───────────────
    private val _hasCompletedAppReview = MutableStateFlow(prefsManager.hasCompletedAppReview)
    val hasCompletedAppReview: StateFlow<Boolean> = _hasCompletedAppReview.asStateFlow()

    private val _appReviewRating = MutableStateFlow(prefsManager.appReviewRating)
    val appReviewRating: StateFlow<Int> = _appReviewRating.asStateFlow()

    private val _showAppReviewPrompt = MutableStateFlow(false)
    val showAppReviewPrompt: StateFlow<Boolean> = _showAppReviewPrompt.asStateFlow()

    fun evaluateAppReviewPromptOnLaunch() {
        val due = com.example.ecodot.util.AppReviewManager.shouldShowReviewPrompt(
            hasCompletedReview = prefsManager.hasCompletedAppReview,
            nextPromptAtMs = prefsManager.appReviewNextPromptAtMs,
            nowMs = System.currentTimeMillis()
        )
        if (due) {
            _showAppReviewPrompt.value = true
        }
    }

    fun openReviewPromptManually() {
        _showAppReviewPrompt.value = true
    }

    fun submitAppReview(stars: Int) {
        val clamped = stars.coerceIn(1, 5)
        prefsManager.appReviewRating = clamped
        prefsManager.hasCompletedAppReview = true
        _appReviewRating.value = clamped
        _hasCompletedAppReview.value = true
        _showAppReviewPrompt.value = false
    }

    fun deferAppReviewLater() {
        prefsManager.appReviewNextPromptAtMs =
            com.example.ecodot.util.AppReviewManager.computeLaterPromptTimestampMs(System.currentTimeMillis())
        _showAppReviewPrompt.value = false
    }

    // ── Lyrics Timing Offset & Romanization Languages ──────────────────────
    private val _lyricsStyle = MutableStateFlow(prefsManager.lyricsStyle)
    val lyricsStyle: StateFlow<com.example.ecodot.data.local.prefs.LyricsStyle> = _lyricsStyle.asStateFlow()

    fun setLyricsStyle(style: com.example.ecodot.data.local.prefs.LyricsStyle) {
        if (_lyricsStyle.value == style) return
        prefsManager.lyricsStyle = style
        _lyricsStyle.value = style
    }

    private val _lyricsProvider = MutableStateFlow(prefsManager.lyricsProvider)
    val lyricsProvider: StateFlow<com.example.ecodot.data.remote.LyricsProvider> = _lyricsProvider.asStateFlow()

    fun setLyricsProvider(provider: com.example.ecodot.data.remote.LyricsProvider) {
        if (_lyricsProvider.value == provider) return
        prefsManager.lyricsProvider = provider
        _lyricsProvider.value = provider
        lyricsMemoryCache.clear()
        com.example.ecodot.util.EcoDotAppLogger.log(
            com.example.ecodot.util.LogCategory.LYRICS,
            "LyricsProvider",
            "Switched lyrics provider to ${provider.label}"
        )
        _currentTrack.value?.let { fetchLyrics(it, forceRefresh = true) }
    }

    private val _lyricsOffsetMs = MutableStateFlow(prefsManager.lyricsOffsetMs)
    val lyricsOffsetMs: StateFlow<Int> = _lyricsOffsetMs.asStateFlow()

    fun setLyricsOffsetMs(offsetMs: Int) {
        val clamped = com.example.ecodot.ui.components.player.LyricsTimingMath.clampOffsetMs(offsetMs)
        prefsManager.lyricsOffsetMs = clamped
        _lyricsOffsetMs.value = clamped
    }

    fun adjustLyricsOffsetMs(deltaMs: Int) {
        setLyricsOffsetMs(_lyricsOffsetMs.value + deltaMs)
    }

    fun resetLyricsOffsetMs() {
        setLyricsOffsetMs(0)
    }

    private val _lyricsRomanizationEnabled = MutableStateFlow(prefsManager.lyricsRomanizationEnabled)
    val lyricsRomanizationEnabled: StateFlow<Boolean> = _lyricsRomanizationEnabled.asStateFlow()

    fun setLyricsRomanizationEnabled(enabled: Boolean) {
        prefsManager.lyricsRomanizationEnabled = enabled
        _lyricsRomanizationEnabled.value = enabled
    }

    private val _lyricsRomanizationLanguages = MutableStateFlow(prefsManager.lyricsRomanizationLanguages)
    val lyricsRomanizationLanguages: StateFlow<Set<String>> = _lyricsRomanizationLanguages.asStateFlow()

    fun toggleLyricsRomanizationLanguage(langKey: String) {
        val next = _lyricsRomanizationLanguages.value.toMutableSet()
        if (langKey in next) next.remove(langKey) else next.add(langKey)
        prefsManager.lyricsRomanizationLanguages = next
        _lyricsRomanizationLanguages.value = next.toSet()
    }

    fun clearLyricsRomanizationLanguages() {
        prefsManager.lyricsRomanizationLanguages = emptySet()
        _lyricsRomanizationLanguages.value = emptySet()
    }

    fun setLyricsRomanizationLanguages(languages: Set<String>) {
        val next = languages.toSet()
        prefsManager.lyricsRomanizationLanguages = next
        _lyricsRomanizationLanguages.value = next
    }

    // ── Playback Speed & Pitch ─────────────────────────────────────────────
    private val _playbackSpeed = MutableStateFlow(prefsManager.playbackSpeed)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _playbackPitch = MutableStateFlow(prefsManager.playbackPitch)
    val playbackPitch: StateFlow<Float> = _playbackPitch.asStateFlow()

    fun setPlaybackSpeedAndPitch(speed: Float, pitch: Float) {
        val safeSpeed = com.example.ecodot.ui.components.player.LyricsTimingMath.clampPlaybackSpeed(speed)
        val safePitch = com.example.ecodot.ui.components.player.LyricsTimingMath.clampPlaybackPitch(pitch)
        prefsManager.playbackSpeed = safeSpeed
        prefsManager.playbackPitch = safePitch
        _playbackSpeed.value = safeSpeed
        _playbackPitch.value = safePitch
        _controller.value?.playbackParameters = androidx.media3.common.PlaybackParameters(safeSpeed, safePitch)
        sendCustomCommand(
            EcoDotSessionService.ACTION_SET_PLAYBACK_PARAMETERS,
            Bundle().apply {
                putFloat("speed", safeSpeed)
                putFloat("pitch", safePitch)
            }
        )
    }

    fun resetPlaybackSpeedAndPitch() {
        setPlaybackSpeedAndPitch(1.0f, 1.0f)
    }

    private val _lastUpdateCheckTime = MutableStateFlow(prefsManager.lastUpdateCheckTime)
    val lastUpdateCheckTime: StateFlow<Long> = _lastUpdateCheckTime.asStateFlow()

    private val _cacheLimitMb = MutableStateFlow(prefsManager.cacheLimitMb)
    val cacheLimitMb: StateFlow<Long> = _cacheLimitMb.asStateFlow()

    fun setCacheLimitMb(limitMb: Long) {
        prefsManager.cacheLimitMb = limitMb
        _cacheLimitMb.value = limitMb
    }

    private val _storageStats = MutableStateFlow(com.example.ecodot.playback.StorageStats())
    val storageStats: StateFlow<com.example.ecodot.playback.StorageStats> = _storageStats.asStateFlow()

    private val _dataSaver = MutableStateFlow(prefsManager.dataSaver)
    val dataSaver: StateFlow<Boolean> = _dataSaver.asStateFlow()

    fun setDataSaver(enabled: Boolean) {
        prefsManager.dataSaver = enabled
        _dataSaver.value = enabled
        sendCustomCommand(
            EcoDotSessionService.ACTION_CLEAR_URL_CACHE,
            Bundle.EMPTY
        )
    }

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _cacheSize = MutableStateFlow(0L)
    val cacheSize: StateFlow<Long> = _cacheSize.asStateFlow()

    val cachedTrackIds: StateFlow<Set<String>> = prefsManager.cachedTrackIdsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, prefsManager.cachedTrackIds)

    val cachedTracks: StateFlow<List<Track>> = combine(repository.allTracks, cachedTrackIds) { all, ids ->
        val trackMap = all.associateBy { it.id }
        // Never fabricate placeholder "Cached Track" rows for stale/orphaned IDs
        ids.mapNotNull { id ->
            trackMap[id]
                ?: _currentTrack.value?.takeIf { it.id == id }
                ?: _playbackQueue.value.find { it.id == id }
                ?: _suggestedTracks.value.find { it.id == id }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun reconcileCachedTracks() {
        val context = getApplication<Application>().applicationContext
        val realCachedIds = com.example.ecodot.playback.CacheManager.getFullyCachedTrackIds(context)
        if (realCachedIds != prefsManager.cachedTrackIds) {
            prefsManager.cachedTrackIds = realCachedIds
        }
    }

    fun updateCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>().applicationContext
            reconcileCachedTracks()
            val stats = com.example.ecodot.playback.CacheManager.getStorageStats(context)
            _storageStats.value = stats
            _cacheSize.value = com.example.ecodot.playback.CacheManager.getFullyCachedBytes(context)
        }
    }

    fun markTrackAsCached(trackId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>().applicationContext
            if (com.example.ecodot.playback.CacheManager.isTrackFullyCached(context, trackId)) {
                prefsManager.addCachedTrackId(trackId)
            } else {
                prefsManager.removeCachedTrackId(trackId)
            }
            _cacheSize.value = com.example.ecodot.playback.CacheManager.getFullyCachedBytes(context)
        }
    }

    fun removeTrackFromCache(trackId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>().applicationContext
            com.example.ecodot.playback.CacheManager.removeCachedSong(context, trackId)
            prefsManager.removeCachedTrackId(trackId)
            _cacheSize.value = com.example.ecodot.playback.CacheManager.getFullyCachedBytes(context)
        }
    }

    fun clearCache() {
        viewModelScope.launch(Dispatchers.IO) {
            com.example.ecodot.playback.CacheManager.clearCache(getApplication())
            prefsManager.clearCachedTrackIds()
            updateCacheSize()
        }
    }

    fun clearThumbnailCache() {
        viewModelScope.launch(Dispatchers.IO) {
            com.example.ecodot.playback.CacheManager.clearThumbnailCache(getApplication())
            updateCacheSize()
        }
    }

    fun clearDownloadsCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>().applicationContext
            val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            downloadsDir?.listFiles()?.forEach { file ->
                if (file.isFile) file.delete()
            }
            context.filesDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith("ecodot_download_")) file.delete()
            }
            downloadedFilePaths.clear()
            _downloadedFileTrackIds.value = emptySet()
            val downloadsPlaylist = repository.allPlaylists.firstOrNull()?.find { it.name == "Downloads" }
            if (downloadsPlaylist != null) {
                val tracks = repository.getTracksInPlaylist(downloadsPlaylist.id).firstOrNull().orEmpty()
                tracks.forEach { t ->
                    repository.removeTrackFromPlaylist(downloadsPlaylist.id, t.id)
                }
            }
            updateCacheSize()
        }
    }

    private val _searchResults = MutableStateFlow<List<Track>>(emptyList())
    val searchResults: StateFlow<List<Track>> = _searchResults.asStateFlow()

    private val rawDownloadsPlaylistTracks = repository.allPlaylists
        .map { playlists -> playlists.find { it.name == "Downloads" } }
        .flatMapLatest { playlist ->
            if (playlist != null) repository.getTracksInPlaylist(playlist.id)
            else flowOf(emptyList<Track>())
        }

    // Strict source of truth: ONLY tracks backed by a verified non-empty `.m4a` file on disk
    val downloadedTracks: StateFlow<List<Track>> = combine(
        rawDownloadsPlaylistTracks,
        repository.allTracks,
        _downloadedFileTrackIds
    ) { playlistTracks, allDbTracks, diskIds ->
        if (diskIds.isEmpty()) {
            emptyList()
        } else {
            val verifiedFromPlaylist = playlistTracks.filter { it.id in diskIds }
            val seenIds = verifiedFromPlaylist.mapTo(HashSet()) { it.id }
            val missingFromPlaylist = allDbTracks.filter { it.id in diskIds && it.id !in seenIds }
            verifiedFromPlaylist + missingFromPlaylist
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val followedArtists: StateFlow<List<FollowedArtist>> = repository.followedArtists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun toggleFollowArtist(artistId: String, name: String, imageUrl: String?) {
        viewModelScope.launch {
            val isFollowed = repository.isArtistFollowed(artistId).first()
            if (isFollowed) {
                repository.unfollowArtist(artistId)
            } else {
                repository.followArtist(artistId, name, imageUrl)
            }
            scheduleCloudLibraryUpload()
        }
    }

    fun isArtistFollowed(artistId: String): kotlinx.coroutines.flow.Flow<Boolean> {
        return repository.isArtistFollowed(artistId)
    }

    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    fun isDownloaded(trackId: String): Boolean {
        return downloadedFilePaths.containsKey(trackId) || _downloadedFileTrackIds.value.contains(trackId)
    }

    fun deleteDownload(track: Track) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>().applicationContext
            File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "${track.id}.m4a").takeIf { it.exists() }?.delete()
            File(context.filesDir, "ecodot_download_${track.id}.m4a").takeIf { it.exists() }?.delete()
            downloadedFilePaths.remove(track.id)
            _downloadedFileTrackIds.update { it - track.id }
            val existingDb = database.trackDao().getTrackById(track.id)
            if (existingDb != null && (existingDb.path.endsWith(".m4a") || existingDb.path.startsWith("/"))) {
                repository.saveTrack(existingDb.copy(path = "yt://${track.id}", isYouTube = true))
            }
            val downloadsPlaylist = repository.allPlaylists.firstOrNull()?.find { it.name == "Downloads" }
            if (downloadsPlaylist != null) {
                repository.removeTrackFromPlaylist(downloadsPlaylist.id, track.id)
            }
            updateCacheSize()
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Removed from Downloads", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun downloadTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val pending = tracks.filter { !isDownloaded(it.id) && _downloadProgress.value[it.id] == null }
        if (pending.isEmpty()) {
            Toast.makeText(getApplication(), "All tracks already downloaded", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(
            getApplication(),
            "Downloading ${pending.size} ${if (pending.size == 1) "track" else "tracks"}...",
            Toast.LENGTH_SHORT
        ).show()
        pending.forEach { track -> _downloadProgress.update { it + (track.id to 0f) } }
        viewModelScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.coroutineScope {
                pending.forEach { track ->
                    launch {
                        downloadQueueSemaphore.withPermit {
                            downloadTrackInternal(track, showQueuedToast = false)
                        }
                    }
                }
            }
        }
    }

    fun deleteTracksDownloads(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>().applicationContext
            val musicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            val downloadsPlaylist = repository.allPlaylists.firstOrNull()?.find { it.name == "Downloads" }
            var removedCount = 0
            val removedIds = mutableSetOf<String>()
            tracks.forEach { track ->
                val extRemoved = File(musicDir, "${track.id}.m4a").takeIf { it.exists() }?.delete() == true
                val intRemoved = File(context.filesDir, "ecodot_download_${track.id}.m4a").takeIf { it.exists() }?.delete() == true
                if (extRemoved || intRemoved) {
                    removedCount++
                    downloadedFilePaths.remove(track.id)
                    removedIds.add(track.id)
                }
                val existingDb = database.trackDao().getTrackById(track.id)
                if (existingDb != null && (existingDb.path.endsWith(".m4a") || existingDb.path.startsWith("/"))) {
                    repository.saveTrack(existingDb.copy(path = "yt://${track.id}", isYouTube = true))
                }
                if (downloadsPlaylist != null) {
                    repository.removeTrackFromPlaylist(downloadsPlaylist.id, track.id)
                }
            }
            if (removedIds.isNotEmpty()) {
                _downloadedFileTrackIds.update { it - removedIds }
            }
            updateCacheSize()
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    if (removedCount > 0) "Removed $removedCount downloaded tracks" else "No downloads to remove",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>, playlistName: String = "playlist") {
        if (tracks.isEmpty()) {
            Toast.makeText(getApplication(), "No tracks available to add", Toast.LENGTH_SHORT).show()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val (added, skipped) = repository.addTracksToPlaylistInOrder(
                playlistId = playlistId,
                tracks = tracks,
                overrideCoverArtUri = tracks.firstOrNull { !it.albumArtUri.isNullOrBlank() }?.albumArtUri,
                skipExisting = true
            )
            withContext(Dispatchers.Main) {
                val message = when {
                    added > 0 && skipped > 0 -> "Added $added tracks to $playlistName ($skipped already added)"
                    added > 0 -> "Added $added ${if (added == 1) "track" else "tracks"} to $playlistName"
                    else -> "All tracks are already in $playlistName"
                }
                Toast.makeText(getApplication(), message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Currently active YouTube queue (so we don't mix local and YT tracks randomly)
    private val _youtubeQueue = MutableStateFlow<List<Track>>(emptyList())
    private val _searchVideos = MutableStateFlow<List<Track>>(emptyList())
    val searchVideos: StateFlow<List<Track>> = _searchVideos.asStateFlow()

    private val _searchAlbums = MutableStateFlow<List<Album>>(emptyList())
    val searchAlbums: StateFlow<List<Album>> = _searchAlbums.asStateFlow()

    private val _searchArtists = MutableStateFlow<List<Artist>>(emptyList())
    val searchArtists: StateFlow<List<Artist>> = _searchArtists.asStateFlow()

    private val _searchPlaylists = MutableStateFlow<List<com.example.ecodot.data.remote.HomeMediaItem>>(emptyList())
    val searchPlaylists: StateFlow<List<com.example.ecodot.data.remote.HomeMediaItem>> = _searchPlaylists.asStateFlow()

    private val _searchFeaturedPlaylists = MutableStateFlow<List<com.example.ecodot.data.remote.HomeMediaItem>>(emptyList())
    val searchFeaturedPlaylists: StateFlow<List<com.example.ecodot.data.remote.HomeMediaItem>> = _searchFeaturedPlaylists.asStateFlow()

    private val _searchPodcasts = MutableStateFlow<List<com.example.ecodot.data.remote.HomeMediaItem>>(emptyList())
    val searchPodcasts: StateFlow<List<com.example.ecodot.data.remote.HomeMediaItem>> = _searchPodcasts.asStateFlow()

    private val _moodCategoryArtwork = MutableStateFlow<Map<String, String>>(emptyMap())
    val moodCategoryArtwork: StateFlow<Map<String, String>> = _moodCategoryArtwork.asStateFlow()

    private val requestedMoodArtwork = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    val searchHistory: StateFlow<List<RecentSearchItem>> = repository.recentSearches
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()

    private val _instantSearchItems = MutableStateFlow<List<InstantSearchItem>>(emptyList())
    val instantSearchItems: StateFlow<List<InstantSearchItem>> = _instantSearchItems.asStateFlow()

    private val _videoInfo = MutableStateFlow<VideoInfo?>(null)
    val videoInfo: StateFlow<VideoInfo?> = _videoInfo.asStateFlow()

    private val _isVideoInfoLoading = MutableStateFlow(false)
    val isVideoInfoLoading: StateFlow<Boolean> = _isVideoInfoLoading.asStateFlow()

    private val _homeSections = MutableStateFlow<List<com.example.ecodot.data.remote.HomeSection>>(emptyList())
    val homeSections: StateFlow<List<com.example.ecodot.data.remote.HomeSection>> = _homeSections.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchFocusEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val searchFocusEvent: SharedFlow<Unit> = _searchFocusEvent.asSharedFlow()

    fun triggerSearchFocus() {
        _searchFocusEvent.tryEmit(Unit)
    }

    private val _homeResetEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val homeResetEvent: SharedFlow<Unit> = _homeResetEvent.asSharedFlow()

    fun triggerHomeReset() {
        _homeResetEvent.tryEmit(Unit)
    }

    private val _libraryResetEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val libraryResetEvent: SharedFlow<Unit> = _libraryResetEvent.asSharedFlow()

    fun triggerLibraryReset() {
        _libraryResetEvent.tryEmit(Unit)
    }

    private val _currentTab = MutableStateFlow(HomeTab.Home)
    val currentTab: StateFlow<HomeTab> = _currentTab.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val _controller = MutableStateFlow<MediaController?>(null)
    val controller: StateFlow<MediaController?> = _controller.asStateFlow()

    private var loadTrackJob: Job? = null
    private var fetchRelatedJob: Job? = null
    private var activePlaylistJob: Job? = null
    private var positionUpdaterJob: Job? = null

    private val _currentTrack = MutableStateFlow<Track?>(null)
    val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isVideoMode = MutableStateFlow(false)
    val isVideoMode: StateFlow<Boolean> = _isVideoMode.asStateFlow()

    private val _videoAspectRatio = MutableStateFlow(16f / 9f)
    val videoAspectRatio: StateFlow<Float> = _videoAspectRatio.asStateFlow()

    data class ActiveStreamTelemetry(
        val bitrateBps: Int = 0,
        val sampleRateHz: Int = 0,
        val codec: String? = null,
        val mimeType: String? = null,
        val itag: String? = null
    )

    private val _activeStreamLabel = MutableStateFlow<String?>(null)
    val activeStreamLabel: StateFlow<String?> = _activeStreamLabel.asStateFlow()

    private val _activeStreamTelemetry = MutableStateFlow(ActiveStreamTelemetry())
    val activeStreamTelemetry: StateFlow<ActiveStreamTelemetry> = _activeStreamTelemetry.asStateFlow()

    /** IDs appended automatically by Endless/Radio mode so explicit Add Queue inserts ahead of them. */
    private val autoGeneratedTrackIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val queueMutationMutex = kotlinx.coroutines.sync.Mutex()

    private fun invalidateStagedNextCrossfade() {
        sendCustomCommand(EcoDotSessionService.ACTION_INVALIDATE_STAGED_NEXT, Bundle.EMPTY)
    }

    private fun resolveActiveQueueIndex(queueSize: Int, controller: MediaController?): Int {
        if (queueSize <= 0) return -1
        val ctrlIdx = controller?.currentMediaItemIndex ?: C.INDEX_UNSET
        val vmIdx = _currentQueueIndex.value
        val resolved = when {
            ctrlIdx != C.INDEX_UNSET && ctrlIdx in 0 until queueSize -> ctrlIdx
            vmIdx in 0 until queueSize -> vmIdx
            else -> -1
        }
        if (resolved >= 0 && resolved != vmIdx) {
            setIndex(resolved)
        }
        return resolved
    }

    /**
     * Inserts user-queued tracks after any explicitly queued upcoming tracks,
     * right before auto-generated Endless/Radio tracks.
     */
    private fun findUserQueueInsertionIndex(queue: List<Track>, activeIdx: Int): Int {
        if (queue.isEmpty()) return 0
        var idx = (activeIdx + 1).coerceIn(0, queue.size)
        while (idx < queue.size && queue[idx].id !in autoGeneratedTrackIds) {
            idx++
        }
        return idx
    }

    fun findRemovableQueueIndex(trackId: String): Int {
        val queue = _playbackQueue.value
        if (queue.isEmpty()) return -1
        val activeIdx = resolveActiveQueueIndex(queue.size, _controller.value)
        if (activeIdx in queue.indices) {
            val upcomingIdx = ((activeIdx + 1) until queue.size).firstOrNull { queue[it].id == trackId }
            if (upcomingIdx != null) return upcomingIdx
            if (queue[activeIdx].id == trackId) return activeIdx
        }
        return queue.indexOfFirst { it.id == trackId }
    }

    fun isTrackInQueue(trackId: String): Boolean = _playbackQueue.value.any { it.id == trackId }

    private fun resolveOriginalActiveIndex(
        originalQueue: List<Track>,
        activeIdx: Int,
        activeQueue: List<Track>
    ): Int {
        val currentId = activeQueue.getOrNull(activeIdx)?.id ?: _currentTrack.value?.id
        if (currentId != null) {
            val found = originalQueue.indexOfFirst { it.id == currentId }
            if (found >= 0) return found
        }
        return activeIdx.coerceIn(-1, originalQueue.size - 1)
    }

    fun removeTrackFromQueue(track: Track) {
        val idx = findRemovableQueueIndex(track.id)
        if (idx >= 0) {
            val targetTrack = _playbackQueue.value.getOrNull(idx) ?: track
            removeFromQueue(idx, targetTrack)
        } else {
            Toast.makeText(getApplication(), "Track is not in the queue", Toast.LENGTH_SHORT).show()
        }
    }

    fun ensureVideoInfoLoaded(videoId: String, forceRefresh: Boolean = false) {
        if (videoId.isBlank()) return
        if (forceRefresh || _videoInfo.value?.videoId != videoId) {
            fetchVideoInfo(videoId)
        }
    }

    @Volatile private var lastTransitionedMediaId: String? = null
    @Volatile private var pendingExplicitPlayTrackId: String? = null

    private fun isSquareAlbumArtUrl(artUri: String?): Boolean {
        val url = artUri?.lowercase().orEmpty()
        return url.contains("googleusercontent.com")
    }

    private fun isGenericOrVideoPlaceholderAlbum(album: String): Boolean {
        val a = album.trim().lowercase()
        return a.isEmpty() ||
            a == "youtube video" ||
            a == "video" ||
            a == "music video" ||
            a == "video chart" ||
            a == "up next" ||
            a == "unknown" ||
            a == "cached" ||
            a == "cache" ||
            a == "youtube music" ||
            a == "top result" ||
            a.contains("view") ||
            Regex("""^[\d.,]+\s*[kmb]?\s*likes?$""").matches(a)
    }

    fun isTrackVideo(track: Track?): Boolean {
        if (track == null) return false
        val path = track.path.lowercase()
        if (path.startsWith("ytvideo://")) return true

        val album = track.album.trim().lowercase()
        return album == "youtube video" ||
            album == "video" ||
            album == "music video" ||
            album == "video chart"
    }

    /**
     * Resolves an incoming track against any persisted Room DB track and caller video intent.
     * Ensures explicit video launches upgrade stale DB placeholders and persist `ytvideo://`,
     * while library/recents/cached/history launches inherit the persisted video status.
     */
    private fun resolveTrackForPlayback(
        incoming: Track,
        dbTrack: Track?,
        explicitIsVideo: Boolean
    ): Pair<Track, Boolean> {
        val callerExplicitlyVideo = explicitIsVideo ||
            incoming.path.startsWith("ytvideo://", ignoreCase = true) ||
            incoming.album.equals("YouTube Video", ignoreCase = true) ||
            incoming.album.equals("Music Video", ignoreCase = true) ||
            incoming.album.equals("Video Chart", ignoreCase = true) ||
            incoming.album.equals("Video", ignoreCase = true)

        val callerIsExplicitSong = !explicitIsVideo &&
            incoming.isYouTube &&
            !incoming.path.startsWith("ytvideo://", ignoreCase = true) &&
            !isGenericOrVideoPlaceholderAlbum(incoming.album) &&
            isSquareAlbumArtUrl(incoming.albumArtUri)

        val base = when {
            dbTrack == null -> incoming
            callerExplicitlyVideo -> {
                val upgradedAlbum = when {
                    !isGenericOrVideoPlaceholderAlbum(dbTrack.album) -> dbTrack.album
                    !isGenericOrVideoPlaceholderAlbum(incoming.album) -> incoming.album
                    else -> "YouTube Video"
                }
                dbTrack.copy(
                    title = incoming.title.ifBlank { dbTrack.title },
                    artist = incoming.artist.takeIf { it.isNotBlank() && it != "Unknown" && it != "Unknown Artist" } ?: dbTrack.artist,
                    album = upgradedAlbum,
                    path = if (incoming.isYouTube) "ytvideo://${incoming.id}" else dbTrack.path,
                    albumArtUri = incoming.albumArtUri ?: dbTrack.albumArtUri,
                    duration = if (dbTrack.duration > 0) dbTrack.duration else incoming.duration,
                    isExplicit = dbTrack.isExplicit || incoming.isExplicit
                )
            }
            isGenericOrVideoPlaceholderAlbum(dbTrack.album) && !isGenericOrVideoPlaceholderAlbum(incoming.album) -> {
                dbTrack.copy(
                    title = incoming.title.ifBlank { dbTrack.title },
                    artist = incoming.artist.takeIf { it.isNotBlank() && it != "Unknown" && it != "Unknown Artist" } ?: dbTrack.artist,
                    album = incoming.album,
                    albumArtUri = incoming.albumArtUri ?: dbTrack.albumArtUri,
                    path = if (incoming.path.isNotBlank()) incoming.path else dbTrack.path
                )
            }
            else -> dbTrack
        }

        val shouldBeVideo = when {
            callerExplicitlyVideo -> true
            callerIsExplicitSong -> false
            else -> isTrackVideo(base)
        }

        val upgradedArt = com.example.ecodot.data.remote.YouTubeParser.getHighResUrl(
            base.albumArtUri ?: incoming.albumArtUri,
            isWide = shouldBeVideo
        )
        val finalTrack = if (shouldBeVideo && base.isYouTube && !base.path.startsWith("ytvideo://", ignoreCase = true)) {
            val cleanAlbum = if (isGenericOrVideoPlaceholderAlbum(base.album)) "YouTube Video" else base.album
            base.copy(path = "ytvideo://${base.id}", album = cleanAlbum, albumArtUri = upgradedArt ?: base.albumArtUri)
        } else if (upgradedArt != null && upgradedArt != base.albumArtUri) {
            base.copy(albumArtUri = upgradedArt)
        } else {
            base
        }

        return Pair(finalTrack, shouldBeVideo)
    }

    private val networkMonitor = NetworkMonitor(application)

    val networkState: StateFlow<NetworkState> = networkMonitor.networkState.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NetworkState(isConnected = true, isPoorConnection = false)
    )

    private val _isNowPlayingVisible = MutableStateFlow(false)
    @Volatile private var pendingThemeArtUri: String? = null

    fun setNowPlayingVisible(visible: Boolean) {
        _isNowPlayingVisible.value = visible
        if (visible) {
            val art = pendingThemeArtUri ?: _currentTrack.value?.albumArtUri
            if (!art.isNullOrBlank()) {
                updateThemeFromArt(art)
            }
        }
    }

    // Tracks whether any track has been loaded (for mini player visibility)
    private val _hasTrackLoaded = MutableStateFlow(false)
    val hasTrackLoaded: StateFlow<Boolean> = _hasTrackLoaded.asStateFlow()

    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()

    private val _shuffleMode = MutableStateFlow(false)
    val shuffleMode: StateFlow<Boolean> = _shuffleMode.asStateFlow()

    private val _repeatMode = MutableStateFlow(prefsManager.repeatMode)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _playbackQueue = MutableStateFlow<List<Track>>(emptyList())
    val playbackQueue: StateFlow<List<Track>> = _playbackQueue.asStateFlow()

    private val _originalPlaybackQueue = MutableStateFlow<List<Track>>(emptyList())

    // Internal queue index — mirrors to SharedPlaybackQueue so the service can read it directly
    private val _currentQueueIndex = MutableStateFlow(-1)
    val currentQueueIndex: StateFlow<Int> = _currentQueueIndex.asStateFlow()

    private val queueJsonAdapter by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
            .adapter<List<Track>>(Types.newParameterizedType(List::class.java, Track::class.java))
    }

    private var persistQueueJob: Job? = null
    private var lastQueuePositionSavedMs: Long = 0L

    private fun persistQueueSnapshotToPrefs(queue: List<Track>, index: Int, positionMs: Long) {
        if (queue.isEmpty()) return
        runCatching {
            val safeIdx = index.coerceIn(0, queue.lastIndex)
            val windowStart = (safeIdx - 20).coerceAtLeast(0)
            val windowEnd = (windowStart + 100).coerceAtMost(queue.size)
            val window = queue.subList(windowStart, windowEnd)
            val adjustedIdx = (safeIdx - windowStart).coerceIn(0, window.lastIndex)
            prefsManager.savedQueueJson = queueJsonAdapter.toJson(window)
            prefsManager.savedQueueIndex = adjustedIdx
            prefsManager.savedQueuePositionMs = positionMs.coerceAtLeast(0L)
        }
    }

    private fun persistSavedQueueAsync(immediate: Boolean = false) {
        val queueSnapshot = _playbackQueue.value
        if (queueSnapshot.isEmpty()) return
        val indexSnapshot = _currentQueueIndex.value.coerceIn(0, queueSnapshot.lastIndex)
        val positionSnapshot = _position.value.coerceAtLeast(0L)
        persistQueueJob?.cancel()
        persistQueueJob = viewModelScope.launch(Dispatchers.IO) {
            if (!immediate) delay(350)
            persistQueueSnapshotToPrefs(queueSnapshot, indexSnapshot, positionSnapshot)
        }
    }

    /** Write queue */
    private fun setQueue(list: List<Track>) {
        _playbackQueue.value = list
        if (list.isNotEmpty()) persistSavedQueueAsync()
    }

    /** Write index */
    private fun setIndex(idx: Int) {
        _currentQueueIndex.value = idx
        if (_playbackQueue.value.isNotEmpty() && idx >= 0) persistSavedQueueAsync()
    }

    private val _endlessMode = MutableStateFlow(prefsManager.endlessModeEnabled)
    val endlessMode: StateFlow<Boolean> = _endlessMode.asStateFlow()

    private val _lyrics = MutableStateFlow<LrcLibResponse?>(null)
    val lyrics: StateFlow<LrcLibResponse?> = _lyrics.asStateFlow()

    private val _syncedLyrics = MutableStateFlow<List<LyricLine>>(emptyList())
    val syncedLyrics: StateFlow<List<LyricLine>> = _syncedLyrics.asStateFlow()

    private val _isLyricsLoading = MutableStateFlow(false)
    val isLyricsLoading: StateFlow<Boolean> = _isLyricsLoading.asStateFlow()

    private val _dominantColor = MutableStateFlow(Color(0xFF191C19)) // Default background
    val dominantColor: StateFlow<Color> = _dominantColor.asStateFlow()

    private val _accentColor = MutableStateFlow(Color(0xFF79DA9F)) // Default primary
    val accentColor: StateFlow<Color> = _accentColor.asStateFlow()

    private val _savedAlbums = MutableStateFlow<List<Album>>(loadSavedAlbumsFromPrefs())

    private fun loadSavedAlbumsFromPrefs(): List<Album> {
        val raw = prefsManager.savedAlbumsJson ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val id = obj.optString("id").trim().ifBlank { title }
                    if (title.isBlank() && id.isBlank()) continue
                    add(
                        Album(
                            id = id,
                            title = title.ifBlank { id },
                            artist = obj.optString("artist").ifBlank { "Various Artists" },
                            artUri = obj.optString("artUri").takeIf { it.isNotBlank() },
                            tracks = emptyList()
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistSavedAlbumsToPrefs(albums: List<Album>) {
        val arr = org.json.JSONArray()
        albums.forEach { album ->
            arr.put(
                org.json.JSONObject().apply {
                    put("id", album.id ?: album.title)
                    put("title", album.title)
                    put("artist", album.artist)
                    album.artUri?.let { put("artUri", it) }
                }
            )
        }
        prefsManager.savedAlbumsJson = if (arr.length() == 0) null else arr.toString()
    }

    val allAlbums: StateFlow<List<Album>> = combine(
        _tracks,
        _savedAlbums
    ) { tracks, explicitSaved ->
        if (explicitSaved.isEmpty()) return@combine emptyList()
        val tracksByAlbumId = tracks.filter { !it.albumId.isNullOrBlank() }.groupBy { it.albumId!!.lowercase() }
        val tracksByAlbumTitle = tracks.filter { it.album.isNotBlank() }.groupBy { it.album.lowercase() }

        explicitSaved.map { saved ->
            val matchingTracks = (saved.id?.lowercase()?.let { tracksByAlbumId[it] } ?: emptyList())
                .ifEmpty { tracksByAlbumTitle[saved.title.lowercase()].orEmpty() }
            saved.copy(
                artUri = saved.artUri ?: matchingTracks.firstOrNull { !it.albumArtUri.isNullOrBlank() }?.albumArtUri,
                tracks = matchingTracks
            )
        }.sortedBy { it.title.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val allArtists: StateFlow<List<Artist>> = combine(
        _tracks,
        repository.getAllPlaylistTrackIds()
    ) { tracks, playlistTrackIds ->
        val savedTrackIds = playlistTrackIds.toSet()
        val savedTracks = tracks.filter { it.id in savedTrackIds }
        savedTracks.filter { it.artist.isNotBlank() }.groupBy { it.artist }.map { (name, artistTracks) ->
            val firstTrack = artistTracks.first()
            Artist(
                id = firstTrack.artistId.takeIf { !it.isNullOrBlank() } ?: name,
                name = name,
                imageUrl = firstTrack.albumArtUri
            )
        }.sortedBy { it.name }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val allGenres: StateFlow<List<Genre>> = _tracks.map { tracks ->
        tracks.groupBy { it.genre ?: "Unknown" }.map { (name, genreTracks) ->
            Genre(name = name, tracks = genreTracks)
        }.sortedBy { it.name }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // Track loading state to prevent double-tap issues
    private val _isLoadingTrack = MutableStateFlow(false)
    val isLoadingTrack: StateFlow<Boolean> = _isLoadingTrack.asStateFlow()

    private val _playbackSource = MutableStateFlow("Library")
    val playbackSource: StateFlow<String> = _playbackSource.asStateFlow()

    // Glassmorphism and Theme settings
    private val _blurIntensity = MutableStateFlow(60f)
    val blurIntensity: StateFlow<Float> = _blurIntensity.asStateFlow()

// Equalizer & FX state
    private val _eqEnabled = MutableStateFlow(prefsManager.equalizerEnabled)
    val eqEnabled: StateFlow<Boolean> = _eqEnabled.asStateFlow()

    val deviceEqSpec: StateFlow<com.example.ecodot.playback.DeviceEqSpec> =
        com.example.ecodot.playback.AudioEffectManager.deviceEqSpec

    private val _customEqPresets = MutableStateFlow(
        com.example.ecodot.domain.model.decodeCustomEqPresets(prefsManager.customEqPresetsRaw)
    )
    val customEqPresets: StateFlow<List<com.example.ecodot.domain.model.EqPreset>> =
        _customEqPresets.asStateFlow()

    private val initialEqBands: Map<Int, Int> = run {
        val bandCount = deviceEqSpec.value.bandCount
        val customRaw = prefsManager.customEqBandsRaw
        if (customRaw.isNotBlank()) {
            com.example.ecodot.domain.model.decodeEqBands(customRaw, bandCount)
        } else {
            val allPresets = com.example.ecodot.domain.model.DEFAULT_EQ_PRESETS +
                com.example.ecodot.domain.model.decodeCustomEqPresets(prefsManager.customEqPresetsRaw)
            val savedPreset = allPresets.find { it.name == prefsManager.selectedEqPreset }
            if (savedPreset != null) {
                (0 until bandCount).associateWith { idx -> savedPreset.bands.getOrElse(idx) { 0 } }
            } else {
                (0 until bandCount).associateWith { 0 }
            }
        }
    }
    private val _eqBands = MutableStateFlow(initialEqBands)
    val eqBands: StateFlow<Map<Int, Int>> = _eqBands.asStateFlow()

    private val _selectedEqPreset = MutableStateFlow(prefsManager.selectedEqPreset)
    val selectedEqPreset: StateFlow<String> = _selectedEqPreset.asStateFlow()

    private val _eqPreampDb = MutableStateFlow(prefsManager.eqPreampDb)
    val eqPreampDb: StateFlow<Float> = _eqPreampDb.asStateFlow()

    private val _selectedAutoEqName = MutableStateFlow(prefsManager.selectedAutoEqName)
    val selectedAutoEqName: StateFlow<String> = _selectedAutoEqName.asStateFlow()

    private val _selectedAutoEqSource = MutableStateFlow(prefsManager.selectedAutoEqSource)
    val selectedAutoEqSource: StateFlow<String> = _selectedAutoEqSource.asStateFlow()

    private val _playerStyle = MutableStateFlow(prefsManager.playerStyle)
    val playerStyle: StateFlow<com.example.ecodot.data.local.prefs.PlayerStyle> = _playerStyle.asStateFlow()

    private val _virtualizerStrength = MutableStateFlow(prefsManager.virtualizerStrength)
    val virtualizerStrength: StateFlow<Int> = _virtualizerStrength.asStateFlow()

    private val _bassBoostStrength = MutableStateFlow(prefsManager.bassBoostStrength)
    val bassBoostStrength: StateFlow<Int> = _bassBoostStrength.asStateFlow()


    // History and Profile state
    val recentlyPlayed: StateFlow<List<Track>> = repository.recentlyPlayed.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val playbackHistory: StateFlow<List<PlaybackHistoryWithTrack>> = repository.playbackHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val mostPlayed: StateFlow<List<Track>> = repository.mostPlayed.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val userProfile: StateFlow<UserProfile?> = repository.userProfile.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Playlists state
    val allPlaylists: StateFlow<List<com.example.ecodot.data.local.entities.Playlist>> =
        repository.allPlaylists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activePlaylistTracks = MutableStateFlow<List<Track>>(emptyList())
    val activePlaylistTracks: StateFlow<List<Track>> = _activePlaylistTracks.asStateFlow()

    private val _activePlaylist = MutableStateFlow<com.example.ecodot.data.local.entities.Playlist?>(null)
    val activePlaylist: StateFlow<com.example.ecodot.data.local.entities.Playlist?> = _activePlaylist.asStateFlow()


    // Derived stats for Profile
    val totalMinutesListened: StateFlow<Int> = mostPlayed.combine(userProfile) { tracks, _ ->
        tracks.sumOf { (it.playCount * (it.duration / 60000.0)).toInt() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val topGenre: StateFlow<String> = userProfile.combine(mostPlayed) { profile, tracks ->
        profile?.favoriteGenres?.split(",")?.firstOrNull()?.trim() 
            ?: tracks.firstOrNull()?.artist // Fallback to top artist if no genre
            ?: "Discovery"
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Discovery")

    val onRepeatTracks: StateFlow<List<Track>> = repository.getOnRepeatTracks(
        System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
    ).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _moodGreeting = MutableStateFlow("Time-of-Day Mix")
    val moodGreeting: StateFlow<String> = _moodGreeting.asStateFlow()

    private val _dynamicFeedContext = MutableStateFlow(
        run {
            val resolved = com.example.ecodot.data.remote.ChartCountryCatalog.resolve(prefsManager.selectedHomeCountry)
            com.example.ecodot.domain.model.DynamicFeedEngine.resolve(
                countryName = resolved.name,
                countryGlCode = resolved.glCode,
                flagEmoji = resolved.flagEmoji
            )
        }
    )
    val dynamicFeedContext: StateFlow<com.example.ecodot.domain.model.DynamicFeedContext> = _dynamicFeedContext.asStateFlow()

    private var remoteFestivalEventsCache: List<com.example.ecodot.domain.model.DynamicFeedEvent> = emptyList()

    private val _authSessionState = MutableStateFlow(
        com.example.ecodot.domain.model.AuthSessionState(
            mode = prefsManager.authMode,
            email = prefsManager.authEmail,
            displayName = prefsManager.authDisplayName,
            username = prefsManager.authUsername,
            usernameLastChangedAtMs = prefsManager.authUsernameLastChangedMs,
            needsUsernameSetup = prefsManager.authNeedsUsernameSetup,
            avatarUrl = prefsManager.authAvatarUrl,
            twoFactorEmailEnabled = prefsManager.authTwoFactorEmailEnabled,
            isDeviceTrusted = prefsManager.authDeviceTrusted,
            lastSignInAtMs = prefsManager.authLastSignInAtMs,
            lastCloudSyncMs = prefsManager.authLastCloudSyncMs,
            privacyConsentAccepted = prefsManager.authPrivacyConsentAccepted,
            isBackendConfigured = com.example.ecodot.data.remote.FirebaseBackendManager.isConfigured(getApplication())
        )
    )
    val authSessionState: StateFlow<com.example.ecodot.domain.model.AuthSessionState> = _authSessionState.asStateFlow()

    private val _showAuthGate = MutableStateFlow(false)
    val showAuthGate: StateFlow<Boolean> = _showAuthGate.asStateFlow()

    private val _pendingNewDeviceOtp = MutableStateFlow(false)
    val pendingNewDeviceOtp: StateFlow<Boolean> = _pendingNewDeviceOtp.asStateFlow()

    private val _pendingUsernameSetup = MutableStateFlow(prefsManager.authNeedsUsernameSetup && prefsManager.authMode.isGoogleAccount)
    val pendingUsernameSetup: StateFlow<Boolean> = _pendingUsernameSetup.asStateFlow()

    private var cloudSyncDebounceJob: Job? = null
    private val cloudSyncMutex = Mutex()
    private val _isCloudSyncing = MutableStateFlow(false)
    private val _cloudSyncMessage = MutableStateFlow("")
    private var pendingOtpAuthUid: String? = null
    private var pendingOtpNeedsUsername: Boolean = false

    fun scheduleCloudLibraryUpload(delayMs: Long = 3_500L) {
        if (!prefsManager.authMode.isGoogleAccount) return
        val user = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser ?: return
        if (user.isAnonymous) return
        prefsManager.authCloudSyncDirty = true
        cloudSyncDebounceJob?.cancel()
        cloudSyncDebounceJob = viewModelScope.launch(Dispatchers.IO) {
            delay(delayMs)
            performCloudLibraryUpload()
        }
    }

    private suspend fun performCloudLibraryUpload(): Result<Long> = cloudSyncMutex.withLock {
        val user = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser
            ?: return@withLock Result.failure(IllegalStateException("Not signed in."))
        if (user.isAnonymous) {
            return@withLock Result.failure(IllegalStateException("Guest accounts do not sync to cloud."))
        }
        _isCloudSyncing.value = true
        hydrateAuthSessionState()
        try {
            val archive = backupManager.createCloudBackupArchive(appUpdateManager.currentVersionName)
            val isArchiveEmpty = archive.tracks.isEmpty() &&
                archive.playlists.isEmpty() &&
                archive.followedArtists.isEmpty()
            // Safety guard: never let an un-synced empty device overwrite an existing cloud library.
            if (isArchiveEmpty && prefsManager.authLastSyncedUid != user.uid) {
                _cloudSyncMessage.value = "Sync ready"
                return@withLock Result.failure(IllegalStateException("Local library not yet synced."))
            }
            val compactJson = com.example.ecodot.data.backup.EcoDotBackupManager.encodeArchiveToCompactJson(archive)
            val uploadRes = com.example.ecodot.data.remote.FirebaseBackendManager.uploadCloudBackup(
                backupJson = compactJson,
                schemaVersion = 2
            )
            uploadRes.onSuccess { updatedAtMs ->
                prefsManager.authLastSyncedUid = user.uid
                prefsManager.authLastCloudSyncMs = updatedAtMs
                prefsManager.authCloudSyncDirty = false
                _cloudSyncMessage.value = "Synced"
            }.onFailure {
                prefsManager.authCloudSyncDirty = true
                _cloudSyncMessage.value = "Sync pending"
            }
            uploadRes
        } finally {
            _isCloudSyncing.value = false
            hydrateAuthSessionState()
        }
    }

    private fun syncCloudLibraryOnStartupIfSignedIn() {
        viewModelScope.launch(Dispatchers.IO) {
            delay(2_500L)
            if (!prefsManager.authMode.isGoogleAccount) return@launch
            val user = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser ?: return@launch
            if (user.isAnonymous) return@launch

            // Keep username + 14-day cooldown timestamp synced from Firestore (without exposing real name).
            val remoteProfile = com.example.ecodot.data.remote.FirebaseBackendManager.fetchUserProfileFields(user)
            val remoteUsername = remoteProfile?.username
                ?.takeIf { com.example.ecodot.domain.model.AuthValidation.isValidUsername(it) }
                ?.let { com.example.ecodot.domain.model.AuthValidation.normalizeUsername(it) }
            if (remoteUsername != null) {
                prefsManager.authUsername = remoteUsername
                prefsManager.authUsernameLastChangedMs = remoteProfile.usernameUpdatedAtMs
                hydrateAuthSessionState()
                // Ensure existing users are registered in the zero-PII global username directory.
                com.example.ecodot.data.remote.SocialBackendManager.claimPublicProfile(
                    username = remoteUsername,
                    avatarUrl = remoteProfile.avatarUrl ?: user.photoUrl?.toString()
                )
            } else if (prefsManager.authUsername.isBlank()) {
                // Auto-fix legacy signed-in accounts that upgraded from 1.35v with blank authUsername.
                val fallbackHandle = com.example.ecodot.domain.model.AuthValidation.generateDefaultUsername(user.uid)
                prefsManager.authUsername = fallbackHandle
                prefsManager.authUsernameLastChangedMs = 0L
                hydrateAuthSessionState()
                com.example.ecodot.data.remote.SocialBackendManager.claimPublicProfile(
                    username = fallbackHandle,
                    avatarUrl = user.photoUrl?.toString()
                )
            } else {
                com.example.ecodot.data.remote.SocialBackendManager.claimPublicProfile(
                    username = prefsManager.authUsername,
                    avatarUrl = prefsManager.authAvatarUrl ?: user.photoUrl?.toString()
                )
            }

            if (prefsManager.authCloudSyncDirty) {
                performCloudLibraryUpload()
                return@launch
            }
            val remoteBackup = com.example.ecodot.data.remote.FirebaseBackendManager.downloadCloudBackup().getOrNull()
            if (remoteBackup != null && remoteBackup.updatedAtMs > prefsManager.authLastCloudSyncMs + 1_000L) {
                cloudSyncMutex.withLock {
                    _isCloudSyncing.value = true
                    hydrateAuthSessionState()
                    try {
                        val res = backupManager.restoreCloudBackupJson(
                            rawJson = remoteBackup.json,
                            mode = com.example.ecodot.data.backup.RestoreMode.MERGE
                        )
                        if (res.success) {
                            prefsManager.authLastSyncedUid = user.uid
                            prefsManager.authLastCloudSyncMs = maxOf(remoteBackup.updatedAtMs, System.currentTimeMillis())
                            _cloudSyncMessage.value = "Synced ${res.playlistCount} playlists · ${res.trackCount} songs"
                            withContext(Dispatchers.Main) { refreshPreferencesStateAfterRestore() }
                        }
                    } finally {
                        _isCloudSyncing.value = false
                        hydrateAuthSessionState()
                    }
                }
            }
        }
    }

    private suspend fun syncLibraryAfterSignIn(uid: String) = cloudSyncMutex.withLock {
        val previousOwnerUid = prefsManager.authLastSyncedUid
        val isSwitchingAccounts = previousOwnerUid.isNotBlank() && previousOwnerUid != uid

        _isCloudSyncing.value = true
        _cloudSyncMessage.value = "Restoring your library..."
        hydrateAuthSessionState()
        try {
            val downloadRes = com.example.ecodot.data.remote.FirebaseBackendManager.downloadCloudBackup()
            if (downloadRes.isFailure) {
                _cloudSyncMessage.value = "Offline — tap Sync now later"
                return@withLock
            }
            val snapshot = downloadRes.getOrNull()
            val hasLocalData = database.trackDao().getAllTracksOnce().isNotEmpty() ||
                database.playlistDao().getAllPlaylistsOnce().isNotEmpty() ||
                database.followedArtistDao().getFollowedArtistsOnce().isNotEmpty()

            if (snapshot != null) {
                val restoreMode = if (isSwitchingAccounts || !hasLocalData) {
                    com.example.ecodot.data.backup.RestoreMode.REPLACE
                } else {
                    com.example.ecodot.data.backup.RestoreMode.MERGE
                }
                val res = backupManager.restoreCloudBackupJson(snapshot.json, restoreMode)
                if (res.success) {
                    withContext(Dispatchers.Main) {
                        refreshPreferencesStateAfterRestore()
                        Toast.makeText(
                            getApplication(),
                            "Library synced: ${res.playlistCount} playlists, ${res.trackCount} songs",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    prefsManager.authLastSyncedUid = uid
                    prefsManager.authLastCloudSyncMs = maxOf(snapshot.updatedAtMs, System.currentTimeMillis())
                    prefsManager.authCloudSyncDirty = false
                    _cloudSyncMessage.value = "Synced ${res.playlistCount} playlists · ${res.trackCount} songs"

                    if (restoreMode == com.example.ecodot.data.backup.RestoreMode.MERGE && hasLocalData) {
                        val merged = backupManager.createCloudBackupArchive(appUpdateManager.currentVersionName)
                        val json = com.example.ecodot.data.backup.EcoDotBackupManager.encodeArchiveToCompactJson(merged)
                        com.example.ecodot.data.remote.FirebaseBackendManager.uploadCloudBackup(json, schemaVersion = 2)
                            .onSuccess { ts -> prefsManager.authLastCloudSyncMs = ts }
                    }
                } else {
                    _cloudSyncMessage.value = "Restore failed — tap Sync now"
                }
            } else {
                // No cloud backup yet for this account.
                if (isSwitchingAccounts) {
                    backupManager.clearAccountLibraryForSwitch()
                    withContext(Dispatchers.Main) { refreshPreferencesStateAfterRestore() }
                    prefsManager.authLastSyncedUid = uid
                    prefsManager.authLastCloudSyncMs = 0L
                    prefsManager.authCloudSyncDirty = false
                    _cloudSyncMessage.value = "Ready — new account library"
                } else {
                    prefsManager.authLastSyncedUid = uid
                    if (hasLocalData) {
                        val localArchive = backupManager.createCloudBackupArchive(appUpdateManager.currentVersionName)
                        val json = com.example.ecodot.data.backup.EcoDotBackupManager.encodeArchiveToCompactJson(localArchive)
                        com.example.ecodot.data.remote.FirebaseBackendManager.uploadCloudBackup(json, schemaVersion = 2)
                            .onSuccess { ts ->
                                prefsManager.authLastCloudSyncMs = ts
                                prefsManager.authCloudSyncDirty = false
                                _cloudSyncMessage.value = "Backed up to cloud"
                            }
                    } else {
                        _cloudSyncMessage.value = "Cloud sync ready"
                    }
                }
            }
        } finally {
            _isCloudSyncing.value = false
            hydrateAuthSessionState()
        }
    }

    fun syncCloudLibraryNow(onComplete: ((String) -> Unit)? = null) {
        if (!prefsManager.authMode.isGoogleAccount) {
            val msg = "Sign in with Google or email to sync across devices."
            onComplete?.invoke(msg)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val user = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser
            if (user == null || user.isAnonymous) {
                val msg = "Please sign in to sync your library."
                withContext(Dispatchers.Main) { onComplete?.invoke(msg) }
                return@launch
            }
            var statusMessage = "Cloud sync complete"
            cloudSyncMutex.withLock {
                _isCloudSyncing.value = true
                _cloudSyncMessage.value = "Syncing..."
                hydrateAuthSessionState()
                try {
                    val remoteProfile = com.example.ecodot.data.remote.FirebaseBackendManager.fetchUserProfileFields(user)
                    val remoteUsername = remoteProfile?.username
                        ?.takeIf { com.example.ecodot.domain.model.AuthValidation.isValidUsername(it) }
                        ?.let { com.example.ecodot.domain.model.AuthValidation.normalizeUsername(it) }
                    if (remoteUsername != null && remoteUsername != prefsManager.authUsername) {
                        prefsManager.authUsername = remoteUsername
                    }

                    val remoteBackup = com.example.ecodot.data.remote.FirebaseBackendManager.downloadCloudBackup().getOrNull()
                    if (remoteBackup != null && remoteBackup.updatedAtMs > prefsManager.authLastCloudSyncMs) {
                        backupManager.restoreCloudBackupJson(
                            rawJson = remoteBackup.json,
                            mode = com.example.ecodot.data.backup.RestoreMode.MERGE
                        ).let { restoreRes ->
                            if (restoreRes.success) {
                                withContext(Dispatchers.Main) { refreshPreferencesStateAfterRestore() }
                            }
                        }
                    }

                    val archive = backupManager.createCloudBackupArchive(appUpdateManager.currentVersionName)
                    val json = com.example.ecodot.data.backup.EcoDotBackupManager.encodeArchiveToCompactJson(archive)
                    val uploadRes = com.example.ecodot.data.remote.FirebaseBackendManager.uploadCloudBackup(json, schemaVersion = 2)
                    uploadRes.onSuccess { ts ->
                        prefsManager.authLastSyncedUid = user.uid
                        prefsManager.authLastCloudSyncMs = ts
                        prefsManager.authCloudSyncDirty = false
                        statusMessage = "Synced ${archive.playlists.size} playlists · ${archive.tracks.size} songs"
                        _cloudSyncMessage.value = statusMessage
                    }.onFailure { err ->
                        statusMessage = err.localizedMessage ?: "Sync failed. Check connection."
                        _cloudSyncMessage.value = "Sync pending"
                    }
                } finally {
                    _isCloudSyncing.value = false
                    hydrateAuthSessionState()
                }
            }
            withContext(Dispatchers.Main) {
                onComplete?.invoke(statusMessage)
            }
        }
    }

    // ── Advanced Profile (Private First/Last/Country/City/Pincode) ────────────
    private val _advancedUserProfile = MutableStateFlow(
        com.example.ecodot.domain.model.AdvancedUserProfile(
            firstName = prefsManager.advFirstName,
            lastName = prefsManager.advLastName,
            country = prefsManager.advCountry,
            countryCode = prefsManager.advCountryCode,
            city = prefsManager.advCity,
            pincode = prefsManager.advPincode
        )
    )
    val advancedUserProfile: StateFlow<com.example.ecodot.domain.model.AdvancedUserProfile> =
        _advancedUserProfile.asStateFlow()

    fun loadAdvancedProfile() {
        if (!prefsManager.authMode.isGoogleAccount) return
        viewModelScope.launch(Dispatchers.IO) {
            val remote = com.example.ecodot.data.remote.SocialBackendManager.fetchAdvancedProfile().getOrNull()
            if (remote != null) {
                prefsManager.advFirstName = remote.firstName
                prefsManager.advLastName = remote.lastName
                prefsManager.advCountry = remote.country
                prefsManager.advCountryCode = remote.countryCode
                prefsManager.advCity = remote.city
                prefsManager.advPincode = remote.pincode
                _advancedUserProfile.value = remote
            }
        }
    }

    fun saveAdvancedProfile(
        profile: com.example.ecodot.domain.model.AdvancedUserProfile,
        onComplete: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = com.example.ecodot.data.remote.SocialBackendManager.saveAdvancedProfile(profile)
            res.onSuccess { updatedAt ->
                val saved = profile.copy(updatedAtMs = updatedAt)
                prefsManager.advFirstName = saved.firstName
                prefsManager.advLastName = saved.lastName
                prefsManager.advCountry = saved.country
                prefsManager.advCountryCode = saved.countryCode
                prefsManager.advCity = saved.city
                prefsManager.advPincode = saved.pincode
                _advancedUserProfile.value = saved
                onComplete(Result.success(Unit))
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    // ── Global Friends, Username Search & Secure Listen Together / Jam ────────
    private val _friendships = MutableStateFlow<List<com.example.ecodot.domain.model.FriendshipRecord>>(emptyList())
    val friendships: StateFlow<List<com.example.ecodot.domain.model.FriendshipRecord>> = _friendships.asStateFlow()

    private val _userSearchResults = MutableStateFlow<List<com.example.ecodot.domain.model.PublicUserProfile>>(emptyList())
    val userSearchResults: StateFlow<List<com.example.ecodot.domain.model.PublicUserProfile>> = _userSearchResults.asStateFlow()

    private val _isSearchingUsers = MutableStateFlow(false)
    val isSearchingUsers: StateFlow<Boolean> = _isSearchingUsers.asStateFlow()

    private val _activeJamSession = MutableStateFlow<com.example.ecodot.domain.model.JamSessionState?>(null)
    val activeJamSession: StateFlow<com.example.ecodot.domain.model.JamSessionState?> = _activeJamSession.asStateFlow()

    private val _incomingJamInvites = MutableStateFlow<List<com.example.ecodot.domain.model.JamSessionState>>(emptyList())
    val incomingJamInvites: StateFlow<List<com.example.ecodot.domain.model.JamSessionState>> = _incomingJamInvites.asStateFlow()

    private val _jamQueue = MutableStateFlow<List<com.example.ecodot.domain.model.JamQueueItem>>(emptyList())
    val jamQueue: StateFlow<List<com.example.ecodot.domain.model.JamQueueItem>> = _jamQueue.asStateFlow()

    private val _jamOnlineUids = MutableStateFlow<Set<String>>(emptySet())
    val jamOnlineUids: StateFlow<Set<String>> = _jamOnlineUids.asStateFlow()

    private val _jamConnectionMode = MutableStateFlow(com.example.ecodot.domain.model.JamConnectionMode.DISCONNECTED)
    val jamConnectionMode: StateFlow<com.example.ecodot.domain.model.JamConnectionMode> = _jamConnectionMode.asStateFlow()

    private val _isSocialLoading = MutableStateFlow(false)
    val isSocialLoading: StateFlow<Boolean> = _isSocialLoading.asStateFlow()

    val totalUnreadNotificationsCount: StateFlow<Int> = combine(
        com.example.ecodot.notifications.NotificationInboxStore.entries,
        _friendships,
        _incomingJamInvites
    ) { inbox, fList, jams ->
        val myUid = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser?.uid.orEmpty()
        val unreadInbox = inbox.count { !it.isRead }
        val pendingIncoming = if (myUid.isNotBlank()) fList.count { it.isIncomingFor(myUid) } else 0
        unreadInbox + pendingIncoming + jams.size
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private var userSearchJob: Job? = null
    private var jamPollingJob: Job? = null
    private var jamRealtimeEventJob: Job? = null
    private var jamPresenceJob: Job? = null
    private var jamLastWsSyncMs: Long = 0L
    private var presenceHeartbeatJob: Job? = null
    private var lastAppliedJamTrackId: String = ""
    private var lastAppliedJamUpdateMs: Long = 0L

    private fun startFriendPresenceHeartbeat() {
        presenceHeartbeatJob?.cancel()
        presenceHeartbeatJob = viewModelScope.launch(Dispatchers.IO) {
            delay(4_500L)
            while (true) {
                if (prefsManager.authMode.isGoogleAccount) {
                    val user = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser
                    val uname = prefsManager.authUsername
                    if (user != null && !user.isAnonymous && com.example.ecodot.domain.model.AuthValidation.isValidUsername(uname)) {
                        val genres = currentFavoriteGenreList().take(5)
                        val vibe = _dynamicFeedContext.value.heroTitle.take(40)
                        com.example.ecodot.data.remote.PushNotificationClient.syncCurrentTokenToCloud()
                        com.example.ecodot.data.remote.SocialBackendManager.updateMyPresence(
                            username = uname,
                            avatarUrl = prefsManager.authAvatarUrl ?: user.photoUrl?.toString(),
                            isOnline = true,
                            topVibe = vibe,
                            currentGenres = genres
                        )
                        checkFriendsOnlinePresenceAndNotify()
                        // Alert accepted friends who match our vibe/taste via server FCM push (6h throttled in Worker KV).
                        val accepted = _friendships.value.filter { it.status == com.example.ecodot.domain.model.FriendshipStatus.ACCEPTED }.take(8)
                        accepted.forEach { rec ->
                            val fUid = rec.friendUid(user.uid)
                            val summary = com.example.ecodot.domain.model.FriendPresenceMatcher.describeSharedVibe(
                                myGenres = genres,
                                friendGenres = emptyList(),
                                myVibe = vibe,
                                friendVibe = ""
                            )
                            com.example.ecodot.data.remote.PushNotificationClient.sendSocialPush(
                                kind = "friend_online",
                                targetUid = fUid,
                                senderUsername = uname,
                                vibeText = summary
                            )
                        }
                    }
                }
                delay(4L * 60L * 1000L)
            }
        }
    }

    fun checkFriendsOnlinePresenceAndNotify() {
        if (!prefsManager.authMode.isGoogleAccount) return
        viewModelScope.launch(Dispatchers.IO) {
            val user = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser ?: return@launch
            if (user.isAnonymous) return@launch
            val myUid = user.uid
            val myGenres = currentFavoriteGenreList()
            val myVibe = _dynamicFeedContext.value.heroTitle

            val fList = com.example.ecodot.data.remote.SocialBackendManager.listMyFriendships().getOrDefault(emptyList())
            _friendships.value = fList

            // 1. Notify for any newly arrived incoming friend requests.
            val prevNotified = prefsManager.notifiedFriendRequestIds.toMutableSet()
            var notifiedChanged = false
            fList.filter { it.isIncomingFor(myUid) }.forEach { req ->
                if (req.pairId !in prevNotified) {
                    com.example.ecodot.notifications.EcoDotNotificationManager.postFriendRequestNotification(
                        context = getApplication(),
                        senderUsername = req.senderUsername,
                        pairId = req.pairId
                    )
                    prevNotified += req.pairId
                    notifiedChanged = true
                }
            }
            if (notifiedChanged) {
                prefsManager.notifiedFriendRequestIds = prevNotified
            }

            // 2. Check accepted friends' presence & remind with shared tastes/vibes (6h cooldown per friend).
            val nowMs = System.currentTimeMillis()
            val sixHoursMs = 6L * 60L * 60L * 1000L
            fList.filter { it.status == com.example.ecodot.domain.model.FriendshipStatus.ACCEPTED }
                .take(15)
                .forEach { rec ->
                    val fUid = rec.friendUid(myUid)
                    val lastAlert = prefsManager.getFriendOnlineNotifiedAtMs(fUid)
                    if (nowMs - lastAlert < sixHoursMs) return@forEach
                    val fName = rec.friendUsername(myUid)
                    val profile = com.example.ecodot.data.remote.SocialBackendManager.fetchPublicProfile(fName)
                        ?: return@forEach
                    if (!profile.isCurrentlyOnline(nowMs)) return@forEach
                    val summary = com.example.ecodot.domain.model.FriendPresenceMatcher.describeSharedVibe(
                        myGenres = myGenres,
                        friendGenres = profile.currentGenres,
                        myVibe = myVibe,
                        friendVibe = profile.topVibe
                    )
                    com.example.ecodot.notifications.EcoDotNotificationManager.postFriendOnlineNotification(
                        context = getApplication(),
                        friendUsername = profile.username,
                        sharedTasteSummary = summary,
                        friendUid = fUid
                    )
                    prefsManager.setFriendOnlineNotifiedAtMs(fUid, nowMs)
                }
        }
    }

    fun refreshFriendsAndJams() {
        if (!prefsManager.authMode.isGoogleAccount) return
        viewModelScope.launch(Dispatchers.IO) {
            _isSocialLoading.value = true
            try {
                val user = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser
                if (user != null && !user.isAnonymous && prefsManager.authUsername.isBlank()) {
                    val remoteProfile = com.example.ecodot.data.remote.FirebaseBackendManager.fetchUserProfileFields(user)
                    val uname = remoteProfile?.username
                        ?.takeIf { com.example.ecodot.domain.model.AuthValidation.isValidUsername(it) }
                        ?.let { com.example.ecodot.domain.model.AuthValidation.normalizeUsername(it) }
                        ?: com.example.ecodot.domain.model.AuthValidation.generateDefaultUsername(user.uid)
                    prefsManager.authUsername = uname
                    prefsManager.authUsernameLastChangedMs = remoteProfile?.usernameUpdatedAtMs ?: 0L
                    hydrateAuthSessionState()
                    com.example.ecodot.data.remote.SocialBackendManager.claimPublicProfile(
                        username = uname,
                        avatarUrl = prefsManager.authAvatarUrl ?: user.photoUrl?.toString()
                    )
                }
                val fList = com.example.ecodot.data.remote.SocialBackendManager.listMyFriendships().getOrDefault(emptyList())
                _friendships.value = fList
                val jams = com.example.ecodot.data.remote.SocialBackendManager.listMyAndInvitedJams().getOrDefault(emptyList())
                val myUid = user?.uid.orEmpty()
                _incomingJamInvites.value = jams.filter { it.isInvitedOnly(myUid) }
                val currentActive = _activeJamSession.value
                if (currentActive == null) {
                    val existingJoined = jams.firstOrNull { it.isMember(myUid) }
                    if (existingJoined != null) {
                        _activeJamSession.value = existingJoined
                        attachRealtimeJam(existingJoined)
                    }
                }
            } finally {
                _isSocialLoading.value = false
            }
        }
    }

    fun searchUsersByUsername(rawQuery: String) {
        userSearchJob?.cancel()
        val trimmed = rawQuery.trim().removePrefix("@")
        if (trimmed.length < 2) {
            _userSearchResults.value = emptyList()
            _isSearchingUsers.value = false
            return
        }
        userSearchJob = viewModelScope.launch(Dispatchers.IO) {
            _isSearchingUsers.value = true
            try {
                delay(250L)
                _userSearchResults.value = com.example.ecodot.data.remote.SocialBackendManager
                    .searchUsersByUsername(trimmed)
                    .getOrDefault(emptyList())
            } finally {
                _isSearchingUsers.value = false
            }
        }
    }

    fun sendFriendRequest(
        target: com.example.ecodot.domain.model.PublicUserProfile,
        onComplete: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val myHandle = prefsManager.authUsername.ifBlank {
                val uid = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser?.uid.orEmpty()
                com.example.ecodot.domain.model.AuthValidation.generateDefaultUsername(uid).also {
                    prefsManager.authUsername = it
                    hydrateAuthSessionState()
                }
            }
            val res = com.example.ecodot.data.remote.SocialBackendManager.sendFriendRequest(
                myUsername = myHandle,
                myAvatarUrl = prefsManager.authAvatarUrl,
                target = target
            )
            res.onSuccess { rec ->
                _friendships.value = listOf(rec) + _friendships.value.filterNot { it.pairId == rec.pairId }
                viewModelScope.launch(Dispatchers.IO) {
                    com.example.ecodot.data.remote.PushNotificationClient.sendSocialPush(
                        kind = "friend_request",
                        targetUid = target.uid,
                        senderUsername = myHandle
                    )
                }
                onComplete(Result.success(Unit))
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    fun respondToFriendRequest(pairId: String, accept: Boolean, onComplete: (String) -> Unit) {
        viewModelScope.launch {
            val res = com.example.ecodot.data.remote.SocialBackendManager.respondToFriendRequest(pairId, accept)
            res.onSuccess { status ->
                _friendships.value = _friendships.value.map {
                    if (it.pairId == pairId) it.copy(status = status) else it
                }.filterNot { it.status == com.example.ecodot.domain.model.FriendshipStatus.DECLINED }
                onComplete(if (accept) "Friend request accepted!" else "Request declined")
            }.onFailure { err ->
                onComplete(err.localizedMessage ?: "Could not update request.")
            }
        }
    }

    fun removeFriend(pairId: String, onComplete: (String) -> Unit) {
        viewModelScope.launch {
            val res = com.example.ecodot.data.remote.SocialBackendManager.removeFriendship(pairId)
            res.onSuccess {
                _friendships.value = _friendships.value.filterNot { it.pairId == pairId }
                onComplete("Removed")
            }.onFailure { err ->
                onComplete(err.localizedMessage ?: "Could not remove right now.")
            }
        }
    }

    fun startJamSession(
        inviteFriendUid: String? = null,
        onComplete: (Result<com.example.ecodot.domain.model.JamSessionState>) -> Unit
    ) {
        viewModelScope.launch {
            val myHandle = prefsManager.authUsername.ifBlank {
                val uid = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser?.uid.orEmpty()
                com.example.ecodot.domain.model.AuthValidation.generateDefaultUsername(uid).also {
                    prefsManager.authUsername = it
                    hydrateAuthSessionState()
                }
            }
            val track = _currentTrack.value
            val createdRes = com.example.ecodot.data.remote.SocialBackendManager.createJamSession(
                hostUsername = myHandle,
                trackId = track?.id.orEmpty(),
                trackTitle = track?.title.orEmpty(),
                trackArtist = track?.artist.orEmpty(),
                trackAlbum = track?.album.orEmpty(),
                trackArtUrl = track?.albumArtUri,
                durationMs = track?.duration ?: 0L,
                positionMs = _controller.value?.currentPosition ?: _position.value,
                isPlaying = _isPlaying.value
            )
            createdRes.onSuccess { created ->
                var finalSession = created
                if (!inviteFriendUid.isNullOrBlank()) {
                    finalSession = com.example.ecodot.data.remote.SocialBackendManager
                        .inviteFriendToJam(created, inviteFriendUid)
                        .getOrDefault(created)
                    viewModelScope.launch(Dispatchers.IO) {
                        com.example.ecodot.data.remote.PushNotificationClient.sendSocialPush(
                            kind = "jam_invite",
                            targetUid = inviteFriendUid,
                            senderUsername = myHandle,
                            roomCode = finalSession.code,
                            trackTitle = finalSession.currentTrackTitle
                        )
                    }
                }
                lastAppliedJamTrackId = finalSession.currentTrackId
                lastAppliedJamUpdateMs = finalSession.updatedAtMs
                _activeJamSession.value = finalSession
                attachRealtimeJam(finalSession)
                onComplete(Result.success(finalSession))
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    fun joinJamByCode(
        rawCode: String,
        onComplete: (Result<com.example.ecodot.domain.model.JamSessionState>) -> Unit
    ) {
        viewModelScope.launch {
            val myHandle = prefsManager.authUsername.ifBlank {
                val uid = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser?.uid.orEmpty()
                com.example.ecodot.domain.model.AuthValidation.generateDefaultUsername(uid).also {
                    prefsManager.authUsername = it
                    hydrateAuthSessionState()
                }
            }
            val res = com.example.ecodot.data.remote.SocialBackendManager.joinJamSession(rawCode, myHandle)
            res.onSuccess { joined ->
                _activeJamSession.value = joined
                _incomingJamInvites.value = _incomingJamInvites.value.filterNot { it.code == joined.code }
                lastAppliedJamUpdateMs = 0L
                applyRemoteJamPlayback(joined)
                attachRealtimeJam(joined)
                com.example.ecodot.data.remote.JamRealtimeClient.sendRoomRefresh()
            }
            onComplete(res)
        }
    }

    fun inviteFriendToActiveJam(friendUid: String, onComplete: (String) -> Unit) {
        val current = _activeJamSession.value ?: return onComplete("Start a Jam first.")
        viewModelScope.launch {
            val res = com.example.ecodot.data.remote.SocialBackendManager.inviteFriendToJam(current, friendUid)
            res.onSuccess { updated ->
                _activeJamSession.value = updated
                val myHandle = prefsManager.authUsername.ifBlank { updated.hostUsername }
                viewModelScope.launch(Dispatchers.IO) {
                    com.example.ecodot.data.remote.PushNotificationClient.sendSocialPush(
                        kind = "jam_invite",
                        targetUid = friendUid,
                        senderUsername = myHandle,
                        roomCode = updated.code,
                        trackTitle = updated.currentTrackTitle
                    )
                }
                onComplete("Jam invite sent!")
            }.onFailure { err ->
                onComplete(err.localizedMessage ?: "Couldn't send Jam invite.")
            }
        }
    }

    fun pushCurrentTrackToJam() {
        val current = _activeJamSession.value ?: return
        val track = _currentTrack.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val pos = withContext(Dispatchers.Main) { _controller.value?.currentPosition ?: _position.value }
            val playing = _isPlaying.value
            // Instant <50ms WebSocket broadcast to connected listeners
            com.example.ecodot.data.remote.JamRealtimeClient.sendPlayback(
                trackId = track.id,
                trackTitle = track.title,
                trackArtist = track.artist,
                trackAlbum = track.album,
                trackArtUrl = track.albumArtUri,
                durationMs = track.duration,
                positionMs = pos,
                isPlaying = playing
            )
            jamLastWsSyncMs = System.currentTimeMillis()
            com.example.ecodot.data.remote.SocialBackendManager.updateJamPlayback(
                code = current.code,
                trackId = track.id,
                trackTitle = track.title,
                trackArtist = track.artist,
                trackAlbum = track.album,
                trackArtUrl = track.albumArtUri,
                durationMs = track.duration,
                positionMs = pos,
                isPlaying = playing
            ).onSuccess { ts ->
                lastAppliedJamTrackId = track.id
                lastAppliedJamUpdateMs = ts
                _activeJamSession.value = current.copy(
                    currentTrackId = track.id,
                    currentTrackTitle = track.title,
                    currentTrackArtist = track.artist,
                    currentTrackAlbum = track.album,
                    currentTrackArtUrl = track.albumArtUri,
                    currentTrackDurationMs = track.duration,
                    positionMs = pos,
                    isPlaying = playing,
                    updatedAtMs = ts
                )
            }
        }
    }

    fun leaveOrEndActiveJam(onComplete: (String) -> Unit) {
        val current = _activeJamSession.value ?: return
        val myUid = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser?.uid.orEmpty()
        val wasHost = current.isHost(myUid)
        if (wasHost) {
            com.example.ecodot.data.remote.JamRealtimeClient.sendJamEnded()
        } else {
            com.example.ecodot.data.remote.JamRealtimeClient.sendRoomRefresh()
        }
        detachRealtimeJam()
        viewModelScope.launch {
            com.example.ecodot.data.remote.SocialBackendManager.leaveOrEndJamSession(current)
            _activeJamSession.value = null
            _jamQueue.value = emptyList()
            _jamOnlineUids.value = emptySet()
            lastAppliedJamTrackId = ""
            lastAppliedJamUpdateMs = 0L
            onComplete(if (wasHost) "Jam ended" else "Left Jam")
        }
    }

    private fun attachRealtimeJam(session: com.example.ecodot.domain.model.JamSessionState) {
        val myHandle = prefsManager.authUsername.ifBlank { session.hostUsername }
        com.example.ecodot.data.remote.JamRealtimeClient.connect(session.code, myHandle)
        jamRealtimeEventJob?.cancel()
        jamRealtimeEventJob = viewModelScope.launch(Dispatchers.IO) {
            launch {
                com.example.ecodot.data.remote.JamRealtimeClient.connectionMode.collect { mode ->
                    _jamConnectionMode.value = mode
                }
            }
            launch {
                com.example.ecodot.data.remote.JamRealtimeClient.onlineUids.collect { wsOnline ->
                    if (wsOnline.isNotEmpty()) {
                        _jamOnlineUids.value = wsOnline
                    }
                }
            }
            com.example.ecodot.data.remote.JamRealtimeClient.events.collect { event ->
                val active = _activeJamSession.value ?: return@collect
                val myUid = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser?.uid.orEmpty()
                when (event) {
                    is com.example.ecodot.data.remote.JamRealtimeEvent.Presence -> {
                        if (event.onlineUids.isNotEmpty()) _jamOnlineUids.value = event.onlineUids
                    }
                    is com.example.ecodot.data.remote.JamRealtimeEvent.Playback -> {
                        if (!active.isHost(myUid)) {
                            val updated = active.copy(
                                currentTrackId = event.trackId,
                                currentTrackTitle = event.trackTitle,
                                currentTrackArtist = event.trackArtist,
                                currentTrackAlbum = event.trackAlbum,
                                currentTrackArtUrl = event.trackArtUrl,
                                currentTrackDurationMs = event.durationMs,
                                positionMs = event.positionMs,
                                isPlaying = event.isPlaying,
                                updatedAtMs = event.updatedAtMs
                            )
                            _activeJamSession.value = updated
                            applyRemoteJamPlayback(updated)
                        }
                    }
                    com.example.ecodot.data.remote.JamRealtimeEvent.QueueSync -> {
                        refreshJamQueue()
                    }
                    is com.example.ecodot.data.remote.JamRealtimeEvent.SkipVote -> {
                        val updated = active.copy(skipVoteUids = event.skipVoteUids)
                        _activeJamSession.value = updated
                        val onlineCount = _jamOnlineUids.value.size.coerceAtLeast(1)
                        if (updated.isHost(myUid) && updated.shouldAdvanceBySkipVote(onlineCount)) {
                            advanceJamToNextQueuedTrack()
                        }
                    }
                    is com.example.ecodot.data.remote.JamRealtimeEvent.RoomRefresh -> {
                        if (event.onlineUids.isNotEmpty()) _jamOnlineUids.value = event.onlineUids
                        com.example.ecodot.data.remote.SocialBackendManager.fetchJamSession(active.code)
                            .getOrNull()?.let { remote -> _activeJamSession.value = remote }
                    }
                    is com.example.ecodot.data.remote.JamRealtimeEvent.MemberKicked -> {
                        if (event.targetUid == myUid) {
                            detachRealtimeJam()
                            _activeJamSession.value = null
                            _jamQueue.value = emptyList()
                            withContext(Dispatchers.Main) {
                                Toast.makeText(getApplication(), "You were removed from the Jam by the host.", Toast.LENGTH_LONG).show()
                            }
                        } else {
                            com.example.ecodot.data.remote.SocialBackendManager.fetchJamSession(active.code)
                                .getOrNull()?.let { remote -> _activeJamSession.value = remote }
                        }
                    }
                    is com.example.ecodot.data.remote.JamRealtimeEvent.HostTransferred -> {
                        com.example.ecodot.data.remote.SocialBackendManager.fetchJamSession(active.code)
                            .getOrNull()?.let { remote -> _activeJamSession.value = remote }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(getApplication(), "@${event.newHostUsername} is now the Jam host.", Toast.LENGTH_SHORT).show()
                        }
                    }
                    com.example.ecodot.data.remote.JamRealtimeEvent.JamEnded -> {
                        detachRealtimeJam()
                        _activeJamSession.value = null
                        _jamQueue.value = emptyList()
                        withContext(Dispatchers.Main) {
                            Toast.makeText(getApplication(), "Jam session ended by host", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }

        // Initial queue fetch + lightweight fallback room-presence heartbeat (every 18s)
        refreshJamQueue()
        jamPresenceJob?.cancel()
        jamPresenceJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                val active = _activeJamSession.value ?: break
                val uname = prefsManager.authUsername.ifBlank { active.hostUsername }
                com.example.ecodot.data.remote.SocialBackendManager.writeJamPresence(active.code, uname, true)
                if (_jamConnectionMode.value != com.example.ecodot.domain.model.JamConnectionMode.LIVE_WS) {
                    val online = com.example.ecodot.data.remote.SocialBackendManager.fetchJamOnlineUids(active.code)
                    if (online.isNotEmpty()) _jamOnlineUids.value = online
                }
                delay(18_000L)
            }
        }

        startJamPollingLoop()
    }

    private fun detachRealtimeJam() {
        jamPollingJob?.cancel()
        jamPollingJob = null
        jamRealtimeEventJob?.cancel()
        jamRealtimeEventJob = null
        jamPresenceJob?.cancel()
        jamPresenceJob = null
        com.example.ecodot.data.remote.JamRealtimeClient.disconnect()
        _jamConnectionMode.value = com.example.ecodot.domain.model.JamConnectionMode.DISCONNECTED
    }

    fun refreshJamQueue() {
        val code = _activeJamSession.value?.code ?: return
        viewModelScope.launch(Dispatchers.IO) {
            com.example.ecodot.data.remote.SocialBackendManager.fetchJamQueue(code).onSuccess { items ->
                _jamQueue.value = items
            }
        }
    }

    fun addTrackToJamQueue(track: Track, onComplete: (String) -> Unit) {
        val session = _activeJamSession.value ?: return onComplete("Join or start a Jam first.")
        val myHandle = prefsManager.authUsername.ifBlank {
            val uid = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser?.uid.orEmpty()
            com.example.ecodot.domain.model.AuthValidation.generateDefaultUsername(uid)
        }
        viewModelScope.launch {
            com.example.ecodot.data.remote.SocialBackendManager.addTrackToJamQueue(
                code = session.code,
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                artUrl = track.albumArtUri,
                durationMs = track.duration,
                addedByUsername = myHandle
            ).onSuccess { added ->
                _jamQueue.value = (_jamQueue.value + added)
                    .sortedWith(compareByDescending<com.example.ecodot.domain.model.JamQueueItem> { it.voteCount }.thenBy { it.addedAtMs })
                com.example.ecodot.data.remote.JamRealtimeClient.sendQueueSync()
                onComplete("Added \"${track.title}\" to Jam queue!")
            }.onFailure { err ->
                onComplete(err.localizedMessage ?: "Couldn't add song to queue.")
            }
        }
    }

    fun toggleJamQueueVote(item: com.example.ecodot.domain.model.JamQueueItem) {
        val code = _activeJamSession.value?.code ?: return
        viewModelScope.launch {
            com.example.ecodot.data.remote.SocialBackendManager.toggleJamQueueVote(code, item)
                .onSuccess { nextVotes ->
                    _jamQueue.value = _jamQueue.value.map {
                        if (it.id == item.id) it.copy(votes = nextVotes) else it
                    }.sortedWith(compareByDescending<com.example.ecodot.domain.model.JamQueueItem> { it.voteCount }.thenBy { it.addedAtMs })
                    com.example.ecodot.data.remote.JamRealtimeClient.sendQueueSync()
                }
        }
    }

    fun removeJamQueueItem(itemId: String, onComplete: (String) -> Unit) {
        val code = _activeJamSession.value?.code ?: return
        viewModelScope.launch {
            com.example.ecodot.data.remote.SocialBackendManager.removeJamQueueItem(code, itemId)
                .onSuccess {
                    _jamQueue.value = _jamQueue.value.filterNot { it.id == itemId }
                    com.example.ecodot.data.remote.JamRealtimeClient.sendQueueSync()
                    onComplete("Removed from queue")
                }.onFailure { err ->
                    onComplete(err.localizedMessage ?: "Couldn't remove song.")
                }
        }
    }

    fun skipOrVoteSkipJam(onComplete: (String) -> Unit) {
        val session = _activeJamSession.value ?: return
        val myUid = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser?.uid.orEmpty()
        if (session.isHost(myUid)) {
            advanceJamToNextQueuedTrack(onComplete)
            return
        }
        viewModelScope.launch {
            com.example.ecodot.data.remote.SocialBackendManager.toggleJamSkipVote(session)
                .onSuccess { nextVotes ->
                    val updated = session.copy(skipVoteUids = nextVotes)
                    _activeJamSession.value = updated
                    com.example.ecodot.data.remote.JamRealtimeClient.sendSkipVote(nextVotes)
                    val needed = updated.skipVotesNeeded(_jamOnlineUids.value.size.coerceAtLeast(1))
                    onComplete(
                        if (myUid in nextVotes) "Skip vote added (${nextVotes.size}/$needed)"
                        else "Skip vote removed"
                    )
                }.onFailure { err ->
                    onComplete(err.localizedMessage ?: "Couldn't vote to skip.")
                }
        }
    }

    private fun advanceJamToNextQueuedTrack(onComplete: ((String) -> Unit)? = null) {
        val session = _activeJamSession.value ?: return
        val nextItem = _jamQueue.value
            .sortedWith(compareByDescending<com.example.ecodot.domain.model.JamQueueItem> { it.voteCount }.thenBy { it.addedAtMs })
            .firstOrNull()
        viewModelScope.launch(Dispatchers.IO) {
            com.example.ecodot.data.remote.SocialBackendManager.clearJamSkipVotes(session.code)
            _activeJamSession.value = session.copy(skipVoteUids = emptyList())
            com.example.ecodot.data.remote.JamRealtimeClient.sendSkipVote(emptyList())
            if (nextItem != null) {
                com.example.ecodot.data.remote.SocialBackendManager.removeJamQueueItem(session.code, nextItem.id)
                _jamQueue.value = _jamQueue.value.filterNot { it.id == nextItem.id }
                com.example.ecodot.data.remote.JamRealtimeClient.sendQueueSync()
                withContext(Dispatchers.Main) {
                    playTrack(
                        Track(
                            id = nextItem.trackId,
                            title = nextItem.title,
                            artist = nextItem.artist.ifBlank { "Queued by @${nextItem.addedByUsername}" },
                            album = nextItem.album.ifBlank { "EcoDot Jam" },
                            duration = nextItem.durationMs,
                            path = "https://www.youtube.com/watch?v=${nextItem.trackId}",
                            albumArtUri = nextItem.artUrl,
                            isYouTube = true
                        )
                    )
                }
                com.example.ecodot.data.remote.JamRealtimeClient.sendPlayback(
                    trackId = nextItem.trackId,
                    trackTitle = nextItem.title,
                    trackArtist = nextItem.artist,
                    trackAlbum = nextItem.album,
                    trackArtUrl = nextItem.artUrl,
                    durationMs = nextItem.durationMs,
                    positionMs = 0L,
                    isPlaying = true
                )
                com.example.ecodot.data.remote.SocialBackendManager.updateJamPlayback(
                    code = session.code,
                    trackId = nextItem.trackId,
                    trackTitle = nextItem.title,
                    trackArtist = nextItem.artist,
                    trackAlbum = nextItem.album,
                    trackArtUrl = nextItem.artUrl,
                    durationMs = nextItem.durationMs,
                    positionMs = 0L,
                    isPlaying = true
                )
                onComplete?.let { cb -> withContext(Dispatchers.Main) { cb("Skipped to \"${nextItem.title}\"") } }
            } else {
                withContext(Dispatchers.Main) {
                    _controller.value?.seekToNextMediaItem()
                }
                onComplete?.let { cb -> withContext(Dispatchers.Main) { cb("Skipped to next track") } }
            }
        }
    }

    fun kickJamMember(targetUid: String, targetUsername: String, onComplete: (String) -> Unit) {
        val session = _activeJamSession.value ?: return
        viewModelScope.launch {
            com.example.ecodot.data.remote.SocialBackendManager.kickJamMember(session, targetUid)
                .onSuccess { updated ->
                    _activeJamSession.value = updated
                    com.example.ecodot.data.remote.JamRealtimeClient.sendMemberKicked(targetUid)
                    onComplete("Removed @$targetUsername from Jam")
                }.onFailure { err ->
                    onComplete(err.localizedMessage ?: "Couldn't remove member.")
                }
        }
    }

    fun transferJamHost(newHostUid: String, newHostUsername: String, onComplete: (String) -> Unit) {
        val session = _activeJamSession.value ?: return
        viewModelScope.launch {
            com.example.ecodot.data.remote.SocialBackendManager.transferJamHost(session, newHostUid, newHostUsername)
                .onSuccess { updated ->
                    _activeJamSession.value = updated
                    val idToken = runCatching {
                        com.example.ecodot.data.remote.FirebaseBackendManager.currentUser?.getIdToken(false)?.await()?.token
                    }.getOrNull()
                    com.example.ecodot.data.remote.JamRealtimeClient.sendHostTransferred(newHostUid, newHostUsername, idToken)
                    onComplete("@$newHostUsername is now host")
                }.onFailure { err ->
                    onComplete(err.localizedMessage ?: "Couldn't transfer host.")
                }
        }
    }

    private fun startJamPollingLoop() {
        jamPollingJob?.cancel()
        jamPollingJob = viewModelScope.launch(Dispatchers.IO) {
            var consecutiveErrors = 0
            while (true) {
                val liveWs = _jamConnectionMode.value == com.example.ecodot.domain.model.JamConnectionMode.LIVE_WS
                val active = _activeJamSession.value ?: break
                val myUid = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser?.uid.orEmpty()

                if (liveWs) {
                    // Instant WebSocket is active: ZERO Firestore polling reads for listeners.
                    // Host only checks local playback drift every 2s to emit instant WS frames + persist lazily.
                    if (active.isHost(myUid)) {
                        val track = _currentTrack.value
                        if (track != null) {
                            val pos = withContext(Dispatchers.Main) { _controller.value?.currentPosition ?: _position.value }
                            val playing = _isPlaying.value
                            val trackChanged = track.id != active.currentTrackId
                            val playChanged = playing != active.isPlaying
                            val posDrifted = kotlin.math.abs(pos - active.positionMs) > 2_500L
                            if (trackChanged || playChanged || posDrifted) {
                                com.example.ecodot.data.remote.JamRealtimeClient.sendPlayback(
                                    trackId = track.id,
                                    trackTitle = track.title,
                                    trackArtist = track.artist,
                                    trackAlbum = track.album,
                                    trackArtUrl = track.albumArtUri,
                                    durationMs = track.duration,
                                    positionMs = pos,
                                    isPlaying = playing
                                )
                                val nowMs = System.currentTimeMillis()
                                if (trackChanged || playChanged || nowMs - jamLastWsSyncMs > 10_000L) {
                                    jamLastWsSyncMs = nowMs
                                    com.example.ecodot.data.remote.SocialBackendManager.updateJamPlayback(
                                        code = active.code,
                                        trackId = track.id,
                                        trackTitle = track.title,
                                        trackArtist = track.artist,
                                        trackAlbum = track.album,
                                        trackArtUrl = track.albumArtUri,
                                        durationMs = track.duration,
                                        positionMs = pos,
                                        isPlaying = playing
                                    )
                                }
                                _activeJamSession.value = active.copy(
                                    currentTrackId = track.id,
                                    currentTrackTitle = track.title,
                                    currentTrackArtist = track.artist,
                                    currentTrackAlbum = track.album,
                                    currentTrackArtUrl = track.albumArtUri,
                                    currentTrackDurationMs = track.duration,
                                    positionMs = pos,
                                    isPlaying = playing,
                                    updatedAtMs = nowMs
                                )
                            }
                        }
                    }
                    delay(2_000L)
                    continue
                }

                // Fallback REST polling with backoff when WebSocket is disconnected / unavailable
                val pollDelay = (5_000L * (1L shl consecutiveErrors.coerceAtMost(3))).coerceAtMost(30_000L)
                delay(pollDelay)
                val current = _activeJamSession.value ?: break
                val remote = com.example.ecodot.data.remote.SocialBackendManager
                    .fetchJamSession(current.code)
                    .getOrNull()
                if (remote == null) {
                    consecutiveErrors++
                    continue
                }
                consecutiveErrors = 0
                if (!remote.active || remote.isKicked(myUid)) {
                    val kicked = remote.isKicked(myUid)
                    detachRealtimeJam()
                    _activeJamSession.value = null
                    _jamQueue.value = emptyList()
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            getApplication(),
                            if (kicked) "You were removed from the Jam by the host." else "Jam session ended by host",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    break
                }
                _activeJamSession.value = remote
                refreshJamQueue()
                if (remote.isHost(myUid)) {
                    if (remote.shouldAdvanceBySkipVote(_jamOnlineUids.value.size.coerceAtLeast(1))) {
                        advanceJamToNextQueuedTrack()
                        continue
                    }
                    val track = _currentTrack.value
                    if (track != null) {
                        val pos = withContext(Dispatchers.Main) { _controller.value?.currentPosition ?: _position.value }
                        val playing = _isPlaying.value
                        val trackChanged = track.id != remote.currentTrackId
                        val playChanged = playing != remote.isPlaying
                        val posDrifted = kotlin.math.abs(pos - remote.positionMs) > 2_500L
                        if (trackChanged || playChanged || posDrifted) {
                            com.example.ecodot.data.remote.SocialBackendManager.updateJamPlayback(
                                code = remote.code,
                                trackId = track.id,
                                trackTitle = track.title,
                                trackArtist = track.artist,
                                trackAlbum = track.album,
                                trackArtUrl = track.albumArtUri,
                                durationMs = track.duration,
                                positionMs = pos,
                                isPlaying = playing
                            ).onSuccess { ts ->
                                lastAppliedJamTrackId = track.id
                                lastAppliedJamUpdateMs = ts
                            }
                        }
                    }
                } else {
                    applyRemoteJamPlayback(remote)
                }
            }
        }
    }

    private suspend fun applyRemoteJamPlayback(remote: com.example.ecodot.domain.model.JamSessionState) {
        if (remote.currentTrackId.isBlank()) return
        if (remote.updatedAtMs <= lastAppliedJamUpdateMs && remote.currentTrackId == lastAppliedJamTrackId) return
        val localTrackId = _currentTrack.value?.id
        withContext(Dispatchers.Main) {
            val ctrl = _controller.value
            if (remote.currentTrackId != localTrackId && remote.currentTrackId != lastAppliedJamTrackId) {
                playTrack(
                    Track(
                        id = remote.currentTrackId,
                        title = remote.currentTrackTitle.ifBlank { "Jam Track" },
                        artist = remote.currentTrackArtist.ifBlank { "Shared via Jam" },
                        album = remote.currentTrackAlbum.ifBlank { "EcoDot Jam" },
                        duration = remote.currentTrackDurationMs,
                        path = "https://www.youtube.com/watch?v=${remote.currentTrackId}",
                        albumArtUri = remote.currentTrackArtUrl,
                        isYouTube = true
                    )
                )
            }
            if (ctrl != null) {
                val ageMs = (System.currentTimeMillis() - remote.updatedAtMs).coerceIn(0L, 12_000L)
                val targetPos = if (remote.isPlaying) remote.positionMs + ageMs else remote.positionMs
                if (remote.currentTrackId == localTrackId && kotlin.math.abs(ctrl.currentPosition - targetPos) > 2_500L) {
                    ctrl.seekTo(targetPos.coerceAtLeast(0L))
                }
                if (remote.isPlaying && !ctrl.isPlaying) ctrl.play()
                else if (!remote.isPlaying && ctrl.isPlaying) ctrl.pause()
            }
        }
        lastAppliedJamTrackId = remote.currentTrackId
        lastAppliedJamUpdateMs = remote.updatedAtMs
    }

    fun saveUsername(rawUsername: String, onComplete: (Result<String>) -> Unit) {
        val normalized = com.example.ecodot.domain.model.AuthValidation.normalizeUsername(rawUsername)
        if (!com.example.ecodot.domain.model.AuthValidation.isValidUsername(normalized)) {
            onComplete(Result.failure(IllegalArgumentException("Username: 3–24 letters, numbers & '_' (no symbols or trailing '_').")))
            return
        }
        viewModelScope.launch {
            val res = com.example.ecodot.data.remote.FirebaseBackendManager.updateUserUsername(
                rawUsername = normalized,
                previousUsername = prefsManager.authUsername,
                avatarUrl = prefsManager.authAvatarUrl
            )
            res.onSuccess { (saved, changedAtMs) ->
                prefsManager.authUsername = saved
                prefsManager.authUsernameLastChangedMs = changedAtMs
                prefsManager.authNeedsUsernameSetup = false
                _pendingUsernameSetup.value = false
                hydrateAuthSessionState()
                _showAuthGate.value = false
                onComplete(Result.success(saved))
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    fun skipUsernameSetup() {
        prefsManager.authNeedsUsernameSetup = false
        _pendingUsernameSetup.value = false
        hydrateAuthSessionState()
        _showAuthGate.value = false
    }

    fun resendVerificationEmail(onComplete: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val res = com.example.ecodot.data.remote.FirebaseBackendManager.resendVerificationEmail()
            res.onSuccess {
                onComplete(Result.success("Verification email sent. Check your inbox and spam folder."))
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    fun refreshEmailVerificationStatus(onComplete: (Result<Boolean>) -> Unit) {
        viewModelScope.launch {
            val res = com.example.ecodot.data.remote.FirebaseBackendManager.reloadAndIsEmailVerified()
            res.onSuccess { verified ->
                if (verified) {
                    prefsManager.authMode = com.example.ecodot.domain.model.AuthMode.GOOGLE_VERIFIED
                    hydrateAuthSessionState()
                }
                onComplete(Result.success(verified))
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    private suspend fun runNewDeviceSecurityCheck(): Result<com.example.ecodot.data.remote.DeviceCheckOutcome> {
        if (!com.example.ecodot.data.remote.SecurityWorkerClient.isConfigured) {
            return Result.success(
                com.example.ecodot.data.remote.DeviceCheckOutcome(
                    trusted = true,
                    otpRequired = false,
                    workerConfigured = false
                )
            )
        }
        val idToken = com.example.ecodot.data.remote.FirebaseBackendManager.fetchCurrentIdToken(false)
            ?: return Result.failure(IllegalStateException("Session expired. Sign in again."))
        return com.example.ecodot.data.remote.SecurityWorkerClient.checkAndAlertNewDevice(
            idToken = idToken,
            installToken = prefsManager.getOrCreateInstallToken()
        )
    }

    fun verifyNewDeviceOtp(code: String, onComplete: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val idToken = com.example.ecodot.data.remote.FirebaseBackendManager.fetchCurrentIdToken(false)
                ?: return@launch onComplete(Result.failure(IllegalStateException("Session expired. Sign in again.")))
            val res = com.example.ecodot.data.remote.SecurityWorkerClient.verifyNewDeviceOtp(
                idToken = idToken,
                installToken = prefsManager.getOrCreateInstallToken(),
                code = code
            )
            res.onSuccess {
                prefsManager.authDeviceTrusted = true
                _pendingNewDeviceOtp.value = false
                val uid = pendingOtpAuthUid ?: com.example.ecodot.data.remote.FirebaseBackendManager.currentUser?.uid
                val needsUser = pendingOtpNeedsUsername
                pendingOtpAuthUid = null
                pendingOtpNeedsUsername = false
                if (needsUser) {
                    _pendingUsernameSetup.value = true
                } else {
                    _showAuthGate.value = false
                }
                hydrateAuthSessionState()
                if (!uid.isNullOrBlank()) {
                    viewModelScope.launch(Dispatchers.IO) { syncLibraryAfterSignIn(uid) }
                }
            }
            onComplete(res)
        }
    }

    fun resendNewDeviceOtp(onComplete: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = runNewDeviceSecurityCheck()
            res.onSuccess {
                if (it.revoked) {
                    signOutToAuthGate()
                    onComplete(Result.failure(IllegalStateException("This device was blocked by the account owner.")))
                } else {
                    onComplete(Result.success(Unit))
                }
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    private fun hydrateAuthSessionState() {
        _authSessionState.value = com.example.ecodot.domain.model.AuthSessionState(
            mode = prefsManager.authMode,
            email = prefsManager.authEmail,
            displayName = prefsManager.authDisplayName,
            username = prefsManager.authUsername,
            usernameLastChangedAtMs = prefsManager.authUsernameLastChangedMs,
            needsUsernameSetup = prefsManager.authNeedsUsernameSetup,
            avatarUrl = prefsManager.authAvatarUrl,
            twoFactorEmailEnabled = prefsManager.authTwoFactorEmailEnabled,
            isDeviceTrusted = prefsManager.authDeviceTrusted,
            lastSignInAtMs = prefsManager.authLastSignInAtMs,
            lastCloudSyncMs = prefsManager.authLastCloudSyncMs,
            isCloudSyncing = _isCloudSyncing.value,
            cloudSyncMessage = _cloudSyncMessage.value,
            privacyConsentAccepted = prefsManager.authPrivacyConsentAccepted,
            isBackendConfigured = com.example.ecodot.data.remote.FirebaseBackendManager.isConfigured(getApplication())
        )
    }

    fun openAuthGate() {
        _showAuthGate.value = true
    }

    fun dismissAuthGate() {
        _showAuthGate.value = false
    }

    private fun currentCountryGlCode(): String =
        com.example.ecodot.data.remote.ChartCountryCatalog.resolve(_selectedHomeCountry.value).glCode

    private suspend fun currentFavoriteGenreList(): List<String> {
        val raw = repository.userProfile.firstOrNull()?.favoriteGenres.orEmpty()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(20)
    }

    fun continueAsGuest() {
        val now = System.currentTimeMillis()
        prefsManager.authMode = com.example.ecodot.domain.model.AuthMode.GUEST
        prefsManager.authDeviceTrusted = true
        prefsManager.authTrustedDeviceLabel = ""
        prefsManager.authLastSignInAtMs = now
        prefsManager.authPrivacyConsentAccepted = true
        hydrateAuthSessionState()
        _showAuthGate.value = false
        viewModelScope.launch(Dispatchers.IO) {
            if (com.example.ecodot.data.remote.FirebaseBackendManager.isConfigured(getApplication())) {
                com.example.ecodot.data.remote.FirebaseBackendManager.signInAnonymouslyAsGuest(
                    countryCode = currentCountryGlCode(),
                    favoriteGenres = currentFavoriteGenreList()
                )
            }
        }
    }

    fun signInWithGoogleFirebase(
        activityContext: Context,
        onComplete: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val genres = withContext(Dispatchers.IO) { currentFavoriteGenreList() }
            val result = com.example.ecodot.data.remote.FirebaseBackendManager.signInWithGoogle(
                activityContext = activityContext,
                countryCode = currentCountryGlCode(),
                favoriteGenres = genres
            )
            result.onSuccess { user ->
                val now = System.currentTimeMillis()
                prefsManager.authMode = com.example.ecodot.domain.model.AuthMode.GOOGLE_VERIFIED
                // Real name stays private for verification only — UI renders authUsername.
                prefsManager.authDisplayName = user.displayName
                prefsManager.authUsername = user.username
                prefsManager.authNeedsUsernameSetup = user.needsUsernameSetup
                prefsManager.authEmail = user.email
                prefsManager.authAvatarUrl = user.photoUrl
                prefsManager.authTwoFactorEmailEnabled = true
                prefsManager.authDeviceTrusted = !com.example.ecodot.data.remote.SecurityWorkerClient.isConfigured
                prefsManager.authTrustedDeviceLabel = ""
                prefsManager.authLastSignInAtMs = now
                prefsManager.authPrivacyConsentAccepted = true
                val secCheck = runNewDeviceSecurityCheck()
                val outcome = secCheck.getOrNull()
                if (outcome?.revoked == true) {
                    signOutToAuthGate()
                    onComplete(Result.failure(IllegalStateException("This device was blocked by the account owner.")))
                    return@onSuccess
                }
                if (outcome?.otpRequired == true) {
                    pendingOtpAuthUid = user.uid
                    pendingOtpNeedsUsername = user.needsUsernameSetup
                    _pendingNewDeviceOtp.value = true
                    hydrateAuthSessionState()
                    onComplete(Result.success(Unit))
                    return@onSuccess
                }
                prefsManager.authDeviceTrusted = true
                _pendingNewDeviceOtp.value = false
                _pendingUsernameSetup.value = user.needsUsernameSetup
                hydrateAuthSessionState()
                if (!user.needsUsernameSetup) {
                    _showAuthGate.value = false
                }
                viewModelScope.launch(Dispatchers.IO) {
                    val existing = repository.userProfile.firstOrNull()
                    updateProfile(
                        name = user.displayName,
                        genres = existing?.favoriteGenres.orEmpty(),
                        avatarUrl = existing?.avatarUri ?: user.photoUrl,
                        isPro = false,
                        triggerCloudSync = false
                    )
                    syncLibraryAfterSignIn(user.uid)
                }
                onComplete(Result.success(Unit))
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    fun signInOrCreateEmailFirebase(
        displayName: String,
        username: String,
        email: String,
        password: String,
        isSignUp: Boolean,
        enableEmail2fa: Boolean,
        onComplete: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val genres = withContext(Dispatchers.IO) { currentFavoriteGenreList() }
            val result = if (isSignUp) {
                com.example.ecodot.data.remote.FirebaseBackendManager.signUpWithEmail(
                    email = email,
                    password = password,
                    displayName = displayName,
                    username = username,
                    countryCode = currentCountryGlCode(),
                    favoriteGenres = genres,
                    twoFactorEmailEnabled = enableEmail2fa
                )
            } else {
                com.example.ecodot.data.remote.FirebaseBackendManager.signInWithEmail(
                    email = email,
                    password = password,
                    countryCode = currentCountryGlCode(),
                    favoriteGenres = genres
                )
            }
            result.onSuccess { user ->
                val now = System.currentTimeMillis()
                prefsManager.authMode = if (user.isEmailVerified) {
                    com.example.ecodot.domain.model.AuthMode.GOOGLE_VERIFIED
                } else {
                    com.example.ecodot.domain.model.AuthMode.GOOGLE_PENDING_SYNC
                }
                // Real name stays private for verification only — UI renders authUsername.
                prefsManager.authDisplayName = user.displayName
                prefsManager.authUsername = user.username
                prefsManager.authNeedsUsernameSetup = user.needsUsernameSetup
                prefsManager.authEmail = user.email
                prefsManager.authAvatarUrl = user.photoUrl
                prefsManager.authTwoFactorEmailEnabled = enableEmail2fa
                prefsManager.authDeviceTrusted = true
                prefsManager.authTrustedDeviceLabel = ""
                prefsManager.authLastSignInAtMs = now
                prefsManager.authPrivacyConsentAccepted = true
                _pendingUsernameSetup.value = user.needsUsernameSetup
                hydrateAuthSessionState()
                viewModelScope.launch(Dispatchers.IO) {
                    val existing = repository.userProfile.firstOrNull()
                    updateProfile(
                        name = user.displayName,
                        genres = existing?.favoriteGenres.orEmpty(),
                        avatarUrl = existing?.avatarUri ?: user.photoUrl,
                        isPro = false,
                        triggerCloudSync = false
                    )
                    syncLibraryAfterSignIn(user.uid)
                }
                val msg = if (isSignUp) {
                    "Account created! Check your inbox (and spam) for your verification link."
                } else {
                    "Signed in! Syncing your library…"
                }
                if (!user.needsUsernameSetup) {
                    _showAuthGate.value = false
                }
                onComplete(Result.success(msg))
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    fun sendPasswordResetEmail(
        email: String,
        onComplete: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val result = com.example.ecodot.data.remote.FirebaseBackendManager.sendPasswordResetEmail(email)
            onComplete(result)
        }
    }

    fun completeGoogleLocalPending(displayName: String, email: String, enableEmail2fa: Boolean) {
        val cleanName = com.example.ecodot.domain.model.AuthValidation.sanitizeDisplayName(displayName)
            .ifBlank { "EcoDot Listener" }
        val cleanEmail = email.trim()
        val now = System.currentTimeMillis()
        prefsManager.authMode = com.example.ecodot.domain.model.AuthMode.GOOGLE_PENDING_SYNC
        prefsManager.authDisplayName = cleanName
        prefsManager.authEmail = cleanEmail
        prefsManager.authTwoFactorEmailEnabled = enableEmail2fa
        prefsManager.authDeviceTrusted = true
        prefsManager.authTrustedDeviceLabel = ""
        prefsManager.authLastSignInAtMs = now
        prefsManager.authPrivacyConsentAccepted = true
        hydrateAuthSessionState()
        _showAuthGate.value = false
        viewModelScope.launch(Dispatchers.IO) {
            val existing = repository.userProfile.firstOrNull()
            updateProfile(
                name = cleanName,
                genres = existing?.favoriteGenres.orEmpty(),
                avatarUrl = existing?.avatarUri,
                isPro = false
            )
        }
    }

    fun setTwoFactorEmailEnabled(enabled: Boolean) {
        prefsManager.authTwoFactorEmailEnabled = enabled
        hydrateAuthSessionState()
        viewModelScope.launch(Dispatchers.IO) {
            com.example.ecodot.data.remote.FirebaseBackendManager.syncProfileSettings(
                twoFactorEmailEnabled = enabled
            )
        }
    }

    fun signOutToAuthGate() {
        cloudSyncDebounceJob?.cancel()
        detachRealtimeJam()
        viewModelScope.launch {
            val activeUser = com.example.ecodot.data.remote.FirebaseBackendManager.currentUser
            val wasCloudAccount = prefsManager.authMode.isGoogleAccount && activeUser != null && !activeUser.isAnonymous
            if (wasCloudAccount) {
                kotlinx.coroutines.withTimeoutOrNull(3_000L) {
                    com.example.ecodot.data.remote.PushNotificationClient.deleteCurrentTokenFromCloud()
                }
            }
            val syncedBeforeLogout = if (wasCloudAccount) {
                kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                    performCloudLibraryUpload().isSuccess
                } ?: false
            } else {
                false
            }
            com.example.ecodot.data.remote.FirebaseBackendManager.signOut()
            pendingOtpAuthUid = null
            pendingOtpNeedsUsername = false
            _pendingNewDeviceOtp.value = false
            _pendingUsernameSetup.value = false
            _activeJamSession.value = null
            _jamQueue.value = emptyList()
            _jamOnlineUids.value = emptySet()
            _friendships.value = emptyList()
            _incomingJamInvites.value = emptyList()
            _userSearchResults.value = emptyList()
            prefsManager.authMode = com.example.ecodot.domain.model.AuthMode.UNAUTHENTICATED
            prefsManager.authEmail = ""
            prefsManager.authDisplayName = ""
            prefsManager.authUsername = ""
            prefsManager.authUsernameLastChangedMs = 0L
            prefsManager.authNeedsUsernameSetup = false
            prefsManager.authAvatarUrl = null
            prefsManager.authDeviceTrusted = false
            prefsManager.advFirstName = ""
            prefsManager.advLastName = ""
            prefsManager.advCountry = ""
            prefsManager.advCountryCode = ""
            prefsManager.advCity = ""
            prefsManager.advPincode = ""
            _advancedUserProfile.value = com.example.ecodot.domain.model.AdvancedUserProfile()
            _cloudSyncMessage.value = ""
            hydrateAuthSessionState()
            _showAuthGate.value = true
            if (wasCloudAccount) {
                val msg = if (syncedBeforeLogout) {
                    "Library synced & signed out"
                } else {
                    "Signed out — sync will resume next sign-in"
                }
                Toast.makeText(getApplication(), msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun refreshDynamicFeedContext(countryOverride: String? = null) {
        val targetCountry = countryOverride ?: _selectedHomeCountry.value
        val resolved = com.example.ecodot.data.remote.ChartCountryCatalog.resolve(targetCountry)
        val next = com.example.ecodot.domain.model.DynamicFeedEngine.resolve(
            countryName = resolved.name,
            countryGlCode = resolved.glCode,
            flagEmoji = resolved.flagEmoji,
            remoteEvents = remoteFestivalEventsCache
        )
        _dynamicFeedContext.value = next
        _moodGreeting.value = next.greetingTitle

        // Fetch live festivalEvents from Cloud Firestore in the background
        if (com.example.ecodot.data.remote.FirebaseBackendManager.isConfigured(getApplication())) {
            viewModelScope.launch(Dispatchers.IO) {
                val remote = com.example.ecodot.data.remote.FirebaseBackendManager.fetchActiveFestivalEvents()
                if (remote != remoteFestivalEventsCache) {
                    remoteFestivalEventsCache = remote
                    val updated = com.example.ecodot.domain.model.DynamicFeedEngine.resolve(
                        countryName = resolved.name,
                        countryGlCode = resolved.glCode,
                        flagEmoji = resolved.flagEmoji,
                        remoteEvents = remoteFestivalEventsCache
                    )
                    _dynamicFeedContext.value = updated
                    _moodGreeting.value = updated.greetingTitle
                }
            }
        }
    }

    private val _moodRecommendedTracks = MutableStateFlow<List<Track>>(emptyList())
    val moodRecommendedTracks: StateFlow<List<Track>> = _moodRecommendedTracks.asStateFlow()

    private val _suggestedTracks = MutableStateFlow<List<Track>>(com.example.ecodot.data.remote.RealHomeData.getRealQuickPicks())
    val suggestedTracks: StateFlow<List<Track>> = _suggestedTracks.asStateFlow()

    private val _realMusicVideos = MutableStateFlow<List<com.example.ecodot.data.remote.HomeMediaItem>>(com.example.ecodot.data.remote.RealHomeData.getRealMusicVideos())
    val realMusicVideos: StateFlow<List<com.example.ecodot.data.remote.HomeMediaItem>> = _realMusicVideos.asStateFlow()

    private val _selectedHomeCountry = MutableStateFlow(prefsManager.selectedHomeCountry)
    val selectedHomeCountry: StateFlow<String> = _selectedHomeCountry.asStateFlow()

    private val _countryVideoCharts = MutableStateFlow<List<com.example.ecodot.data.remote.HomeMediaItem>>(
        com.example.ecodot.data.remote.RealHomeData.getRealCountryCharts(prefsManager.selectedHomeCountry)
    )
    val countryVideoCharts: StateFlow<List<com.example.ecodot.data.remote.HomeMediaItem>> = _countryVideoCharts.asStateFlow()

    private val _topChartArtists = MutableStateFlow<List<Triple<String, String, String>>>(
        com.example.ecodot.data.remote.RealHomeData.getRealTopArtists(prefsManager.selectedHomeCountry)
    )
    val topChartArtists: StateFlow<List<Triple<String, String, String>>> = _topChartArtists.asStateFlow()

    private val _topArtistChannelIds = MutableStateFlow<Map<String, String>>(emptyMap())
    val topArtistChannelIds: StateFlow<Map<String, String>> = _topArtistChannelIds.asStateFlow()

    private val _chartPodcasts = MutableStateFlow<List<com.example.ecodot.data.remote.HomeChartPodcast>>(
        com.example.ecodot.data.remote.RealHomeData.getRealPodcasts().mapIndexed { idx, (t, h, img) ->
            com.example.ecodot.data.remote.HomeChartPodcast(
                rank = "${idx + 1}",
                title = t,
                host = h,
                thumbnailUrl = img,
                browseId = ""
            )
        }
    )
    val chartPodcasts: StateFlow<List<com.example.ecodot.data.remote.HomeChartPodcast>> = _chartPodcasts.asStateFlow()

    private val _isChartLoading = MutableStateFlow(false)
    val isChartLoading: StateFlow<Boolean> = _isChartLoading.asStateFlow()

    private val _homeMoodsData = MutableStateFlow(com.example.ecodot.data.remote.HomeMoodsData())
    val homeMoodsData: StateFlow<com.example.ecodot.data.remote.HomeMoodsData> = _homeMoodsData.asStateFlow()

    private val _isHomeLoading = MutableStateFlow(true)
    val isHomeLoading: StateFlow<Boolean> = _isHomeLoading.asStateFlow()

    private val _isHomeRefreshing = MutableStateFlow(false)
    val isHomeRefreshing: StateFlow<Boolean> = _isHomeRefreshing.asStateFlow()

    private val _isHomePaginating = MutableStateFlow(false)
    val isHomePaginating: StateFlow<Boolean> = _isHomePaginating.asStateFlow()

    private val _homeContinuation = MutableStateFlow<String?>(null)
    val homeContinuation: StateFlow<String?> = _homeContinuation.asStateFlow()

    private val _homeBackgroundUrl = MutableStateFlow<String?>(null)
    val homeBackgroundUrl: StateFlow<String?> = _homeBackgroundUrl.asStateFlow()

    private val _homeHeroColor = MutableStateFlow(Color(0xFFD69A32))
    val homeHeroColor: StateFlow<Color> = _homeHeroColor.asStateFlow()

    @androidx.compose.runtime.Immutable
    data class BrowseSheetUiState(
        val isVisible: Boolean = false,
        val title: String = "",
        val isLoading: Boolean = false,
        val sections: List<com.example.ecodot.data.remote.HomeSection> = emptyList(),
        val moodFilterName: String? = null
    )

    private val _browseSheetState = MutableStateFlow(BrowseSheetUiState())
    val browseSheetState: StateFlow<BrowseSheetUiState> = _browseSheetState.asStateFlow()

    @androidx.compose.runtime.Immutable
    data class BrowsePageUiState(
        val title: String = "",
        val strapline: String? = null,
        val isLoading: Boolean = false,
        val songs: List<Track> = emptyList(),
        val albums: List<Album> = emptyList(),
        val playlists: List<com.example.ecodot.data.remote.HomeMediaItem> = emptyList(),
        val videos: List<com.example.ecodot.data.remote.HomeMediaItem> = emptyList(),
        val artists: List<Artist> = emptyList(),
        val moodFilterName: String? = null,
        val browseId: String? = null,
        val params: String? = null,
        val fallbackQuery: String? = null
    )

    private val _browsePageState = MutableStateFlow(BrowsePageUiState())
    val browsePageState: StateFlow<BrowsePageUiState> = _browsePageState.asStateFlow()

    private var browsePageJob: Job? = null

    private var currentHomeParams: String? = null
    private var currentHomeMoodName: String? = null
    private var homeFeedJob: Job? = null
    private var homeRefreshCycle: Int = 0

    private var countryChartJob: Job? = null

    fun loadHomeContentForCountry(country: String, reloadFeed: Boolean = false) {
        val resolvedName = com.example.ecodot.data.remote.ChartCountryCatalog.resolve(country).name
        _selectedHomeCountry.value = resolvedName
        prefsManager.selectedHomeCountry = resolvedName
        refreshDynamicFeedContext(resolvedName)
        _countryVideoCharts.value = com.example.ecodot.data.remote.RealHomeData.getRealCountryCharts(resolvedName)
        _topChartArtists.value = com.example.ecodot.data.remote.RealHomeData.getRealTopArtists(resolvedName)
        _isChartLoading.value = true
        countryChartJob?.cancel()
        countryChartJob = viewModelScope.launch(Dispatchers.IO) {
            var fetchedCharts: com.example.ecodot.data.remote.HomeChartData? = null
            try {
                val liveCharts = repository.getChartsForCountry(resolvedName)
                fetchedCharts = liveCharts
                if (liveCharts.topArtists.isNotEmpty()) {
                    _topChartArtists.value = liveCharts.topArtists.map { Triple(it.title, it.subscribers.ifBlank { "Top Chart Artist" }, it.thumbnailUrl) }
                    _topArtistChannelIds.value = liveCharts.topArtists.filter { it.browseId.startsWith("UC") }.associate { it.title to it.browseId }
                }
                if (liveCharts.topPodcasts.isNotEmpty()) {
                    _chartPodcasts.value = liveCharts.topPodcasts
                }
                if (liveCharts.videoCharts.isNotEmpty()) {
                    _countryVideoCharts.value = liveCharts.videoCharts
                    val curVideos = if (reloadFeed) emptyList() else _realMusicVideos.value
                    _realMusicVideos.value = (liveCharts.videoCharts + curVideos).distinctBy { it.id }.take(14)
                } else {
                    val results = repository.searchYouTubeCategorized("$resolvedName Trending Music Videos", "Videos")
                    if (results.songs.isNotEmpty()) {
                        val mediaItems = results.songs.map { track ->
                            com.example.ecodot.data.remote.HomeMediaItem(
                                id = track.id,
                                title = track.title,
                                subtitle = "${track.artist} • Trending Video",
                                thumbnailUrl = track.albumArtUri ?: "https://i.ytimg.com/vi/${track.id}/hqdefault.jpg",
                                type = com.example.ecodot.data.remote.MediaType.TRACK,
                                aspectRatio = 16f / 9f
                            )
                        }
                        _countryVideoCharts.value = mediaItems.take(10)
                        _realMusicVideos.value = mediaItems
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching charts/trending videos for $resolvedName", e)
            } finally {
                _isChartLoading.value = false
            }

            if (reloadFeed && currentHomeParams == null) {
                refreshHomeContent(
                    forceFreshSeed = true,
                    isPullToRefresh = false,
                    preloadedCharts = fetchedCharts
                )
            }
        }
    }

    private val _historyRecommendations = MutableStateFlow<List<Track>>(emptyList())
    val historyRecommendations: StateFlow<List<Track>> = _historyRecommendations.asStateFlow()

    init {
        // Automatically check for updates promptly on startup (mandatory updates always surface)
        viewModelScope.launch(Dispatchers.IO) {
            delay(400)
            try {
                appUpdateManager.checkForUpdates(force = false, notifyIfFound = true)
            } catch (e: Exception) {
                Log.w(TAG, "Startup update check skipped: ${e.message}")
            }
        }

        loadHomeContentForCountry(prefsManager.selectedHomeCountry)
        viewModelScope.launch {
            repository.initDefaultPlaylists()
        }
        // One-time startup repair for existing cached/recents/history tracks in Room DB
        viewModelScope.launch(Dispatchers.IO) {
            try {
                database.trackDao().fixMisclassifiedVideoTracks()
                database.trackDao().fixMisclassifiedAudioTracks()
            } catch (e: Exception) {
                Log.w(TAG, "DB track cleanup skipped: ${e.message}")
            }
        }
        viewModelScope.launch {
            repository.allTracks.collectLatest {
                _tracks.value = it
            }           
        }
        cleanOrphanedDownloads()

        // Fetch suggestions ONCE at startup (not on every DB change)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val tracks = repository.mostPlayed.first()
                if (tracks.isNotEmpty()) {
                    fetchSuggestions(tracks.first())
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch initial suggestions", e)
            }
        }

        // Fetch taste-matched recommendations ONCE at startup
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val history = repository.recentlyPlayed.first()
                if (history.isNotEmpty()) {
                    val seed = history.first()
                    try {
                        val related = repository.getYouTubeRelatedTracks(seed.id)
                        _historyRecommendations.value = related.take(15)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to fetch taste recommendations", e)
                        try {
                            val searchResults = repository.searchYouTube("${seed.artist} ${seed.title}")
                            val firstResult = searchResults.firstOrNull()
                            if (firstResult != null) {
                                val relatedSearch = repository.getYouTubeRelatedTracks(firstResult.id)
                                _historyRecommendations.value = relatedSearch.take(15)
                            }
                        } catch (e2: Exception) {
                            Log.e(TAG, "Failed fallback search taste recommendations", e2)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load history for recommendations", e)
            }
        }
        
        val sessionToken = SessionToken(application, ComponentName(application, EcoDotSessionService::class.java))
        controllerFuture = MediaController.Builder(application, sessionToken)
            .setListener(object : MediaController.Listener {
                override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
                    applyCrossfadeAndAutoMixExtras(extras)
                    applyStreamTelemetryExtras(extras)
                }
            })
            .buildAsync()
        
        controllerFuture?.addListener({
            try {
                val mediaController = controllerFuture?.get()
                _controller.value = mediaController
                mediaController?.sessionExtras?.let {
                    applyCrossfadeAndAutoMixExtras(it)
                    applyStreamTelemetryExtras(it)
                }
                
                // Initial sync upon connect using shared queue adapter
                val json = queueJsonAdapter.toJson(_playbackQueue.value)
                _controller.value?.sendCustomCommand(
                    SessionCommand(EcoDotSessionService.ACTION_UPDATE_QUEUE, Bundle.EMPTY),
                    Bundle().apply { putString("queue_json", json) }
                )
                _controller.value?.sendCustomCommand(
                    SessionCommand(EcoDotSessionService.ACTION_UPDATE_INDEX, Bundle.EMPTY),
                    Bundle().apply { putInt("index", _currentQueueIndex.value) }
                )
                _controller.value?.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _isPlaying.value = isPlaying
                        if (isPlaying) {
                            _hasTrackLoaded.value = true
                            startPositionUpdater()
                        } else {
                            persistSavedQueueAsync(immediate = true)
                        }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val trackId = mediaItem?.mediaId
                        if (trackId != null) {
                            val isMetadataRefreshOnly =
                                reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                                trackId == lastTransitionedMediaId &&
                                pendingExplicitPlayTrackId != trackId &&
                                !_isCrossfading.value
                            if (isMetadataRefreshOnly) {
                                return
                            }
                            lastTransitionedMediaId = trackId
                            if (pendingExplicitPlayTrackId == trackId) {
                                pendingExplicitPlayTrackId = null
                            }

                            markTrackAsCached(trackId)
                            _videoAspectRatio.value = 16f / 9f
                            lastServiceBitrateBps = 0
                            lastServiceSampleRateHz = 0
                            val cachedMeta = com.example.ecodot.data.remote.YouTubeStreamResolver.resolvedAudioTelemetry[trackId]
                            publishResolvedTelemetry(
                                bitrateBps = cachedMeta?.bitrateBps ?: 0,
                                sampleRateHz = cachedMeta?.sampleRateHz ?: 0,
                                codec = cachedMeta?.codec,
                                mimeType = cachedMeta?.mimeType,
                                itag = cachedMeta?.itag?.takeIf { it > 0 }?.toString()
                            )
                            val shouldContinueVideoPlayback = _controller.value?.playWhenReady == true || _isPlaying.value
                            viewModelScope.launch {
                                val dbOrQueueTrack = withContext(Dispatchers.IO) {
                                    database.trackDao().getTrackById(trackId)
                                } ?: findTrackInQueue(trackId) ?: mediaItem.let { item ->
                                    val meta = item.mediaMetadata
                                    val uriStr = item.localConfiguration?.uri?.toString().orEmpty()
                                    val titleStr = meta.title?.toString()?.takeIf { it.isNotBlank() }
                                    if (titleStr != null) {
                                        Track(
                                            id = trackId,
                                            title = titleStr,
                                            artist = meta.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown",
                                            album = meta.albumTitle?.toString() ?: "",
                                            albumArtUri = meta.artworkUri?.toString(),
                                            duration = 0L,
                                            path = uriStr.ifBlank { "yt://$trackId" },
                                            isYouTube = uriStr.startsWith("yt://", ignoreCase = true) ||
                                                uriStr.startsWith("ytvideo://", ignoreCase = true) ||
                                                uriStr.isBlank()
                                        )
                                    } else null
                                }
                                val currentUri = mediaItem.localConfiguration?.uri?.toString() ?: ""
                                val uriIsVideo = currentUri.startsWith("ytvideo://", ignoreCase = true)
                                val (resolvedTrack, shouldBeVideo) = if (dbOrQueueTrack != null) {
                                    resolveTrackForPlayback(
                                        incoming = dbOrQueueTrack,
                                        dbTrack = dbOrQueueTrack,
                                        explicitIsVideo = uriIsVideo
                                    )
                                } else {
                                    Pair(null, uriIsVideo)
                                }

                                if (resolvedTrack != null) {
                                    _currentTrack.value = resolvedTrack
                                    _isVideoMode.value = shouldBeVideo

                                    if (resolvedTrack != dbOrQueueTrack) {
                                        withContext(Dispatchers.IO) {
                                            runCatching { repository.saveTrack(resolvedTrack) }
                                        }
                                    }

                                    // Ensure controller plays ytvideo:// if in video mode or detected as video;
                                    // never invoke replaceMediaItem() + prepare() mid-crossfade or it tears down the incoming deck.
                                    val ctrl = _controller.value
                                    val isActivelyCrossfading = _isCrossfading.value ||
                                        ctrl?.sessionExtras?.getBoolean(
                                            EcoDotSessionService.EXTRA_IS_CROSSFADING,
                                            false
                                        ) == true
                                    if (!isActivelyCrossfading &&
                                        shouldBeVideo &&
                                        resolvedTrack.isYouTube &&
                                        !isDownloaded(trackId) &&
                                        !uriIsVideo &&
                                        ctrl != null
                                    ) {
                                        val updatedMediaItem = buildMediaItem(resolvedTrack, forceVideo = true)
                                        val currentIndex = ctrl.currentMediaItemIndex
                                        if (currentIndex != androidx.media3.common.C.INDEX_UNSET) {
                                            ctrl.replaceMediaItem(currentIndex, updatedMediaItem)
                                            ctrl.prepare()
                                            if (shouldContinueVideoPlayback) {
                                                ctrl.playWhenReady = true
                                                ctrl.play()
                                            }
                                        }
                                    } else if (!isActivelyCrossfading && shouldBeVideo && shouldContinueVideoPlayback && ctrl != null) {
                                        if (ctrl.playbackState == Player.STATE_IDLE) {
                                            ctrl.prepare()
                                        }
                                        ctrl.playWhenReady = true
                                        ctrl.play()
                                    }
                                } else {
                                    _currentTrack.value = null
                                    _isVideoMode.value = shouldBeVideo
                                }

                                _hasTrackLoaded.value = true
                                updateDuration()
                                
                                // Update queue index reliably
                                val idx = _controller.value?.currentMediaItemIndex ?: _playbackQueue.value.indexOfFirst { it.id == trackId }
                                if (idx >= 0) setIndex(idx)
                                
                                // Fetch Lyrics
                                resolvedTrack?.let { fetchLyrics(it) }

                                 // Fetch rich video info for info sheet
                                if (resolvedTrack?.isYouTube == true) {
                                    fetchVideoInfo(trackId)
                                }

                                // Update colors from palette
                                resolvedTrack?.albumArtUri?.let { uri ->
                                    updateThemeFromArt(uri)
                                }

                                // Endless logic: if we are near the end, fetch more
                                if (_endlessMode.value && resolvedTrack?.isYouTube == true) {
                                    checkAndFetchRelatedTracks(trackId)
                                }

                                // Automatically log playback on transitions
                                resolvedTrack?.let { repository.logPlayback(it) }
                            }
                        }
                    }

                    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                        // Never allow ExoPlayer global shuffle to override queue-scoped ordering
                        if (shuffleModeEnabled) {
                            _controller.value?.shuffleModeEnabled = false
                        }
                        prefsManager.shuffleModeEnabled = false
                    }

                    override fun onRepeatModeChanged(repeatMode: Int) {
                        // Sync VM & persistent state when notification button changes repeat mode
                        _repeatMode.value = repeatMode
                        prefsManager.repeatMode = repeatMode
                    }

                    override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                        updateDuration()
                        _controller.value?.let { syncQueueAdditionsFromController(it) }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            val dur = _controller.value?.duration ?: 0L
                            if (dur != C.TIME_UNSET && dur > 0) {
                                _duration.value = dur
                                // Update current track duration if it was 0 (common for YouTube related tracks)
                                _currentTrack.value?.let { track ->
                                    if (track.duration == 0L) {
                                        val updatedTrack = track.copy(duration = dur)
                                        _currentTrack.value = updatedTrack
                                        // Update in queue to persist the duration
                                        val queue = _playbackQueue.value.toMutableList()
                                        val idx = queue.indexOfFirst { it.id == track.id }
                                        if (idx != -1) {
                                            queue[idx] = updatedTrack
                                            _playbackQueue.value = queue
                                        }
                                        // Retry with real duration if initial fetch ran with duration=0, had no lyrics, or mismatched >20s
                                        val cachedLyrics = lyricsMemoryCache[updatedTrack.id]
                                        val cachedDur = cachedLyrics?.first?.duration ?: 0.0
                                        val durMismatch = cachedDur > 0.0 && kotlin.math.abs(cachedDur - (dur / 1000.0)) > 20.0
                                        if (_lyrics.value == null || cachedLyrics == null || durMismatch) {
                                            fetchLyrics(updatedTrack, forceRefresh = true)
                                        }
                                    }
                                }
                            }
                        } else if (playbackState == Player.STATE_ENDED) {
                            // Service handles background STATE_ENDED recovery & endless auto-append cleanly.
                        }
                    }

                    override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                        if (videoSize.width > 0 && videoSize.height > 0) {
                            val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                            _videoAspectRatio.value = ratio.coerceIn(0.45f, 2.4f)
                        }
                    }

                    override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                        updateStreamLabelFromTracks(tracks)
                    }
                })

                // --- RESTORE STATE ON APP REOPEN ---
                // If the service is already playing (app UI restarted while service ran),
                // sync live track + service-expanded queue; if service is idle, lazily stage
                // last saved queue & position without buffering network audio until Play is pressed.
                val controller = _controller.value
                if (controller != null) {
                    val currentItem = controller.currentMediaItem
                    if (currentItem != null) {
                        _hasTrackLoaded.value = true
                        _isPlaying.value = controller.isPlaying
                        _position.value = controller.currentPosition
                        val dur = controller.duration
                        _duration.value = if (dur != C.TIME_UNSET) dur else 0L
                        _repeatMode.value = controller.repeatMode
                        prefsManager.repeatMode = controller.repeatMode
                        controller.shuffleModeEnabled = false
                        _shuffleMode.value = false
                        prefsManager.shuffleModeEnabled = false

                        viewModelScope.launch {
                            val trackId = currentItem.mediaId
                            lastTransitionedMediaId = trackId
                            val uriIsVideo = currentItem.localConfiguration?.uri?.scheme.equals("ytvideo", ignoreCase = true)
                            val track = withContext(Dispatchers.IO) {
                                database.trackDao().getTrackById(trackId)
                            } ?: findTrackInQueue(trackId)
                            if (track != null) {
                                val (resolved, shouldBeVideo) = resolveTrackForPlayback(track, track, uriIsVideo)
                                _currentTrack.value = resolved
                                _isVideoMode.value = shouldBeVideo
                                markTrackAsCached(resolved.id)
                                resolved.albumArtUri?.let { updateThemeFromArt(it) }
                                fetchLyrics(resolved)
                            } else {
                                val meta = currentItem.mediaMetadata
                                val fallbackTrack = Track(
                                    id = trackId,
                                    title = meta.title?.toString() ?: "Unknown",
                                    artist = meta.artist?.toString() ?: "Unknown",
                                    album = if (uriIsVideo) "YouTube Video" else (meta.albumTitle?.toString() ?: ""),
                                    albumArtUri = com.example.ecodot.data.remote.YouTubeParser.getHighResUrl(
                                        meta.artworkUri?.toString(),
                                        isWide = uriIsVideo
                                    ),
                                    duration = _duration.value,
                                    path = currentItem.localConfiguration?.uri?.toString() ?: "",
                                    isYouTube = true
                                )
                                _currentTrack.value = fallbackTrack
                                _isVideoMode.value = uriIsVideo || isTrackVideo(fallbackTrack)
                            }
                            syncQueueAdditionsFromController(controller)
                            val liveIdx = controller.currentMediaItemIndex
                            if (liveIdx >= 0) setIndex(liveIdx)
                            if (controller.isPlaying) startPositionUpdater()
                        }
                    } else if (_playbackQueue.value.isEmpty()) {
                        val savedJson = prefsManager.savedQueueJson
                        if (!savedJson.isNullOrBlank()) {
                            viewModelScope.launch {
                                val restoredTracks = withContext(Dispatchers.IO) {
                                    runCatching { queueJsonAdapter.fromJson(savedJson).orEmpty() }
                                        .getOrDefault(emptyList())
                                }
                                if (restoredTracks.isNotEmpty() && controller.currentMediaItem == null) {
                                    val savedIdx = prefsManager.savedQueueIndex.coerceIn(0, restoredTracks.lastIndex)
                                    val savedPos = prefsManager.savedQueuePositionMs.coerceAtLeast(0L)
                                    val track = restoredTracks[savedIdx]
                                    val (resolved, shouldBeVideo) = withContext(Dispatchers.IO) {
                                        val dbT = database.trackDao().getTrackById(track.id)
                                        resolveTrackForPlayback(track, dbT, isTrackVideo(track))
                                    }
                                    val normalizedQueue = restoredTracks.toMutableList().also { it[savedIdx] = resolved }
                                    lastTransitionedMediaId = resolved.id
                                    _currentTrack.value = resolved
                                    _isVideoMode.value = shouldBeVideo
                                    _hasTrackLoaded.value = true
                                    _isPlaying.value = false
                                    _position.value = savedPos
                                    _duration.value = resolved.duration
                                    setQueue(normalizedQueue)
                                    _originalPlaybackQueue.value = normalizedQueue
                                    setIndex(savedIdx)
                                    // Stage queue without calling prepare() so cold start uses zero bytes until Play
                                    controller.setMediaItems(normalizedQueue.map { buildMediaItem(it) }, savedIdx, savedPos)
                                    controller.repeatMode = prefsManager.repeatMode
                                    resolved.albumArtUri?.let { updateThemeFromArt(it) }
                                    fetchLyrics(resolved)
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to connect to media session", e)
            }
        }, MoreExecutors.directExecutor())

        fetchHomeContent()
    }

    /** Find a track in our internal queue by ID */
    private fun findTrackInQueue(trackId: String): Track? {
        return _playbackQueue.value.find { it.id == trackId }
    }

    fun setTab(tab: HomeTab) {
        _currentTab.value = tab
    }

    fun fetchHomeContent(params: String? = null) {
        currentHomeParams = params
        if (params == null) currentHomeMoodName = null
        refreshHomeContent(forceFreshSeed = false, isPullToRefresh = false)
    }

    fun refreshHomeContent(
        forceFreshSeed: Boolean = true,
        isPullToRefresh: Boolean = true,
        preloadedCharts: com.example.ecodot.data.remote.HomeChartData? = null
    ) {
        val params = currentHomeParams
        val mood = currentHomeMoodName
        val country = _selectedHomeCountry.value
        val resolvedCountry = com.example.ecodot.data.remote.ChartCountryCatalog.resolve(country)
        homeFeedJob?.cancel()
        if (isPullToRefresh) {
            _isHomeRefreshing.value = true
        }
        if (_homeSections.value.isEmpty() || preloadedCharts != null) {
            _isHomeLoading.value = true
        }
        homeRefreshCycle++
        val cycle = homeRefreshCycle

        homeFeedJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val page1Deferred = async {
                    repository.getHomeFeedPage(
                        params = params,
                        country = resolvedCountry.name,
                        resetVisitorData = forceFreshSeed
                    )
                }
                val moodsDeferred = if (params == null && (_homeMoodsData.value.moodsAndMoments.isEmpty() || forceFreshSeed)) {
                    async { repository.getMoodsAndGenres(resolvedCountry.name) }
                } else null
                val newReleasesDeferred = if (params == null) {
                    async { repository.getNewReleasesSections(resolvedCountry.name) }
                } else null
                val regionalFeedDeferred = if (params == null && resolvedCountry.glCode != "ZZ") {
                    async {
                        val chartsData = preloadedCharts ?: repository.getChartsForCountry(resolvedCountry.name)
                        if (chartsData.topArtists.isNotEmpty()) {
                            _topChartArtists.value = chartsData.topArtists.map { Triple(it.title, it.subscribers.ifBlank { "Top Chart Artist" }, it.thumbnailUrl) }
                            _topArtistChannelIds.value = chartsData.topArtists.filter { it.browseId.startsWith("UC") }.associate { it.title to it.browseId }
                        }
                        if (chartsData.topPodcasts.isNotEmpty()) {
                            _chartPodcasts.value = chartsData.topPodcasts
                        }
                        if (chartsData.videoCharts.isNotEmpty()) {
                            _countryVideoCharts.value = chartsData.videoCharts
                        }
                        repository.getRegionalFeedForCountry(resolvedCountry.name, chartsData)
                    }
                } else null

                var page = page1Deferred.await()
                val (regionalSections, regionalQuickPicks) = regionalFeedDeferred?.await()
                    ?: (emptyList<com.example.ecodot.data.remote.HomeSection>() to emptyList())

                val collectedSections = mutableListOf<com.example.ecodot.data.remote.HomeSection>()
                var continuationToken = page.continuation

                if (regionalSections.isNotEmpty()) {
                    collectedSections.addAll(regionalSections)
                    // Only blend global mix/trending shelves for Global/IN or if regional shelves are sparse,
                    // keeping selected country preferences prominently in charge.
                    if (resolvedCountry.glCode == "IN") {
                        val seenTitles = collectedSections.mapTo(mutableSetOf()) { it.title.lowercase() }
                        page.sections.filter { seenTitles.add(it.title.lowercase()) }.forEach {
                            collectedSections.add(it)
                        }
                    }
                } else {
                    collectedSections.addAll(page.sections)

                    // Auto-fetch 1 continuation page if initial page only returned a few shelves (so Home is rich & layered like SimpMusic)
                    if (!continuationToken.isNullOrBlank() && collectedSections.size < 4) {
                        val page2 = repository.getHomeFeedPage(
                            continuation = continuationToken,
                            country = resolvedCountry.name
                        )
                        val seenTitles = collectedSections.mapTo(mutableSetOf()) { it.title.lowercase() }
                        for (sec in page2.sections) {
                            if (seenTitles.add(sec.title.lowercase())) {
                                collectedSections.add(sec)
                            }
                        }
                        continuationToken = page2.continuation
                    }
                }

                // Append New Releases shelves cleanly in "All" mode (skip duplicate/single-card repeats)
                if (newReleasesDeferred != null && (regionalSections.isEmpty() || resolvedCountry.glCode == "IN")) {
                    val newRel = newReleasesDeferred.await()
                    val seenTitles = collectedSections.mapTo(mutableSetOf()) { it.title.lowercase() }
                    val seenItemIds = collectedSections.flatMap { it.items }.mapTo(mutableSetOf()) { it.id }
                    for (sec in newRel) {
                        val hasFreshItems = sec.items.any { it.id !in seenItemIds }
                        if (hasFreshItems && sec.items.size >= 2 && seenTitles.add(sec.title.lowercase())) {
                            collectedSections.add(sec)
                            sec.items.forEach { seenItemIds.add(it.id) }
                        }
                    }
                }

                if (collectedSections.isNotEmpty()) {
                    _homeSections.value = collectedSections
                    _homeContinuation.value = continuationToken
                    page.backgroundUrl?.let { _homeBackgroundUrl.value = it }

                    val heroThumb = collectedSections.firstOrNull { it.items.isNotEmpty() }?.items?.firstOrNull()?.thumbnailUrl
                    if (!heroThumb.isNullOrBlank()) {
                        extractHomeHeroColor(heroThumb)
                    }
                }

                if (moodsDeferred != null) {
                    val moods = moodsDeferred.await()
                    if (moods.moodsAndMoments.isNotEmpty() || moods.genres.isNotEmpty()) {
                        _homeMoodsData.value = moods
                    }
                }

                // Refresh Quick Picks + Music Videos dynamically so country switches & pull-to-refresh deliver localized hits
                if (params == null) {
                    if (regionalQuickPicks.isNotEmpty()) {
                        _suggestedTracks.value = if (forceFreshSeed && regionalQuickPicks.size > 4 && preloadedCharts == null) {
                            regionalQuickPicks.shuffled()
                        } else {
                            regionalQuickPicks
                        }
                    } else {
                        refreshQuickPicksFromHomeOrHistory(collectedSections, cycle, forceFreshSeed, resolvedCountry)
                    }
                    refreshTrendingVideosFromHomeOrCharts(collectedSections, resolvedCountry.name, cycle, forceFreshSeed)
                    fetchMoodRecommendations(mood)
                } else {
                    fetchMoodRecommendations(mood)
                }
            } catch (e: Exception) {
                Log.e(TAG, "refreshHomeContent failed", e)
            } finally {
                _isHomeLoading.value = false
                _isHomeRefreshing.value = false
            }
        }
    }

    fun loadMoreHomeContent() {
        val token = _homeContinuation.value
        if (token.isNullOrBlank() || _isHomePaginating.value || _isHomeRefreshing.value) return

        _isHomePaginating.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val nextPage = repository.getHomeFeedPage(
                    continuation = token,
                    country = _selectedHomeCountry.value
                )
                if (nextPage.sections.isNotEmpty()) {
                    val existing = _homeSections.value
                    val seenTitles = existing.mapTo(mutableSetOf()) { it.title.lowercase() }
                    val uniqueNew = nextPage.sections.filter { seenTitles.add(it.title.lowercase()) }
                    if (uniqueNew.isNotEmpty()) {
                        _homeSections.value = existing + uniqueNew
                    }
                }
                _homeContinuation.value = nextPage.continuation
            } catch (e: Exception) {
                Log.e(TAG, "loadMoreHomeContent failed", e)
            } finally {
                _isHomePaginating.value = false
            }
        }
    }

    private suspend fun refreshQuickPicksFromHomeOrHistory(
        sections: List<com.example.ecodot.data.remote.HomeSection>,
        cycle: Int,
        forceFresh: Boolean,
        resolvedCountry: com.example.ecodot.data.remote.ChartCountry = com.example.ecodot.data.remote.ChartCountryCatalog.resolve(_selectedHomeCountry.value)
    ) {
        val qpShelf = sections.firstOrNull {
            it.title.contains("Quick pick", ignoreCase = true) ||
                it.title.contains("Trending song", ignoreCase = true) ||
                (it.items.count { item -> item.type == com.example.ecodot.data.remote.MediaType.TRACK } >= 6)
        }
        val liveShelfTracks = qpShelf?.items
            ?.filter { it.type == com.example.ecodot.data.remote.MediaType.TRACK && it.aspectRatio == 1f }
            ?.map { item ->
                Track(
                    id = item.id,
                    title = item.title,
                    artist = item.subtitle.ifBlank { "YouTube Music" },
                    album = "",
                    albumArtUri = item.thumbnailUrl,
                    duration = 0,
                    path = "https://www.youtube.com/watch?v=${item.id}",
                    isYouTube = true,
                    artistId = item.artistId,
                    isExplicit = item.isExplicit
                )
            }
            .orEmpty()

        if (liveShelfTracks.size >= 8 && !forceFresh) {
            _suggestedTracks.value = liveShelfTracks.take(20)
            return
        }

        // Personalized seed rotation on refresh so Quick Picks always delivers varied YouTube Music tracks
        val recent = runCatching { repository.recentlyPlayed.first() }.getOrDefault(emptyList())
        val seedTrack = recent.takeIf { it.isNotEmpty() }?.let { list ->
            list[cycle % list.size]
        } ?: liveShelfTracks.firstOrNull() ?: _suggestedTracks.value.getOrNull(cycle % _suggestedTracks.value.size.coerceAtLeast(1))

        val relatedTracks = if (seedTrack != null) {
            runCatching { repository.getYouTubeRelatedTracks(seedTrack.id) }.getOrDefault(emptyList())
        } else emptyList()

        val refreshQueries = if (resolvedCountry.glCode == "ZZ" || resolvedCountry.glCode == "IN") {
            listOf(
                "Top Global Hits 2026",
                "Trending Viral Music Songs",
                "Today's Biggest Hits Pop R&B",
                "Bollywood & Punjabi Chartbusters"
            )
        } else {
            listOf(
                "${resolvedCountry.regionLabel} Top Hits",
                "${resolvedCountry.name} Trending Songs",
                "${resolvedCountry.regionLabel} Popular Music",
                "${resolvedCountry.name} Chart Toppers"
            )
        }
        val extraSearch = if (forceFresh || relatedTracks.size < 8) {
            runCatching { repository.searchYouTube(refreshQueries[cycle % refreshQueries.size]) }.getOrDefault(emptyList())
        } else emptyList()

        val merged = (liveShelfTracks + relatedTracks + extraSearch)
            .distinctBy { it.id }
            .let { list -> if (forceFresh && list.size > 1) list.shuffled() else list }

        if (merged.isNotEmpty()) {
            _suggestedTracks.value = merged.take(20)
        }
    }

    private suspend fun refreshTrendingVideosFromHomeOrCharts(
        sections: List<com.example.ecodot.data.remote.HomeSection>,
        country: String,
        cycle: Int,
        forceFresh: Boolean
    ) {
        val homeVideos = sections.flatMap { it.items }
            .filter { it.type == com.example.ecodot.data.remote.MediaType.TRACK && it.aspectRatio > 1.2f }
        val queries = listOf(
            "$country Trending Music Videos",
            "Top Official Music Videos 2026",
            "New Trending Music Videos"
        )
        val fetched = if (forceFresh || homeVideos.size < 4) {
            runCatching { repository.searchYouTubeCategorized(queries[cycle % queries.size], "Videos") }
                .getOrNull()?.songs?.map { track ->
                    com.example.ecodot.data.remote.HomeMediaItem(
                        id = track.id,
                        title = track.title,
                        subtitle = "${track.artist} • Music Video",
                        thumbnailUrl = track.albumArtUri ?: "https://i.ytimg.com/vi/${track.id}/hqdefault.jpg",
                        type = com.example.ecodot.data.remote.MediaType.TRACK,
                        aspectRatio = 16f / 9f,
                        isExplicit = track.isExplicit
                    )
                }.orEmpty()
        } else emptyList()

        val combined = (homeVideos + fetched + _countryVideoCharts.value)
            .distinctBy { it.id }
            .let { list -> if (forceFresh && list.size > 2) list.shuffled() else list }

        if (combined.isNotEmpty()) {
            _realMusicVideos.value = combined.take(16)
        }
    }

    private fun extractHomeHeroColor(imageUrl: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<Application>()
                val loader = coil.Coil.imageLoader(context)
                val req = coil.request.ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(128, 128)
                    .allowHardware(false)
                    .build()
                val res = loader.execute(req)
                val bitmap = (res.drawable as? BitmapDrawable)?.bitmap ?: return@launch
                val palette = Palette.from(bitmap).generate()
                val rgb = palette.getVibrantColor(0).takeIf { it != 0 }
                    ?: palette.getDarkVibrantColor(0).takeIf { it != 0 }
                    ?: palette.getMutedColor(0).takeIf { it != 0 }
                    ?: palette.getDominantColor(0)
                if (rgb != 0) {
                    _homeHeroColor.value = Color(rgb)
                }
            } catch (_: Exception) {
            }
        }
    }

    fun openBrowseCategory(
        title: String,
        browseId: String?,
        params: String?,
        fallbackQuery: String? = null,
        moodFilterName: String? = null
    ) {
        _browseSheetState.value = BrowseSheetUiState(
            isVisible = true,
            title = title,
            isLoading = true,
            sections = emptyList(),
            moodFilterName = moodFilterName
        )
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val remoteSections = if (!browseId.isNullOrBlank()) {
                    repository.browseCategorySections(browseId, params)
                } else emptyList()

                if (remoteSections.isNotEmpty()) {
                    _browseSheetState.value = _browseSheetState.value.copy(
                        isLoading = false,
                        sections = remoteSections
                    )
                } else {
                    val query = fallbackQuery ?: title
                    val res = repository.searchYouTubeCategorized(query, "All")
                    val builtSections = mutableListOf<com.example.ecodot.data.remote.HomeSection>()
                    if (res.songs.isNotEmpty()) {
                        builtSections.add(
                            com.example.ecodot.data.remote.HomeSection(
                                title = "Top Songs",
                                items = res.songs.map { t ->
                                    com.example.ecodot.data.remote.HomeMediaItem(
                                        id = t.id,
                                        title = t.title,
                                        subtitle = t.artist,
                                        thumbnailUrl = t.albumArtUri ?: "https://i.ytimg.com/vi/${t.id}/hqdefault.jpg",
                                        type = com.example.ecodot.data.remote.MediaType.TRACK,
                                        isExplicit = t.isExplicit,
                                        artistId = t.artistId
                                    )
                                }
                            )
                        )
                    }
                    if (res.albums.isNotEmpty()) {
                        builtSections.add(
                            com.example.ecodot.data.remote.HomeSection(
                                title = "Albums",
                                items = res.albums.mapNotNull { al ->
                                    val aid = al.id ?: return@mapNotNull null
                                    com.example.ecodot.data.remote.HomeMediaItem(
                                        id = aid,
                                        title = al.title,
                                        subtitle = al.artist,
                                        thumbnailUrl = al.artUri ?: "",
                                        type = com.example.ecodot.data.remote.MediaType.ALBUM
                                    )
                                }
                            )
                        )
                    }
                    if (res.videos.isNotEmpty()) {
                        builtSections.add(
                            com.example.ecodot.data.remote.HomeSection(
                                title = "Videos",
                                items = res.videos.map { v ->
                                    com.example.ecodot.data.remote.HomeMediaItem(
                                        id = v.id,
                                        title = v.title,
                                        subtitle = v.artist,
                                        thumbnailUrl = v.albumArtUri ?: "https://i.ytimg.com/vi/${v.id}/hqdefault.jpg",
                                        type = com.example.ecodot.data.remote.MediaType.TRACK,
                                        aspectRatio = 16f / 9f
                                    )
                                }
                            )
                        )
                    }
                    _browseSheetState.value = _browseSheetState.value.copy(
                        isLoading = false,
                        sections = builtSections
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "openBrowseCategory failed for $title", e)
                _browseSheetState.value = _browseSheetState.value.copy(isLoading = false)
            }
        }
    }

    fun dismissBrowseSheet() {
        _browseSheetState.value = _browseSheetState.value.copy(isVisible = false)
    }

    fun openBrowsePage(
        title: String,
        strapline: String? = null,
        browseId: String? = null,
        params: String? = null,
        initialItems: List<com.example.ecodot.data.remote.HomeMediaItem> = emptyList(),
        fallbackQuery: String? = null,
        moodFilterName: String? = null
    ) {
        val seedSongs = initialItems
            .filter { it.type == com.example.ecodot.data.remote.MediaType.TRACK && it.aspectRatio <= 1.2f }
            .map { item ->
                Track(
                    id = item.id,
                    title = item.title,
                    artist = item.subtitle.split("•").firstOrNull()?.trim().orEmpty().ifBlank { "YouTube Music" },
                    album = "",
                    albumArtUri = item.thumbnailUrl,
                    duration = 0,
                    path = "https://www.youtube.com/watch?v=${item.id}",
                    isYouTube = true,
                    artistId = item.artistId,
                    isExplicit = item.isExplicit
                )
            }
        val seedVideos = initialItems.filter {
            it.type == com.example.ecodot.data.remote.MediaType.TRACK && it.aspectRatio > 1.2f
        }
        val seedAlbums = initialItems.filter { it.type == com.example.ecodot.data.remote.MediaType.ALBUM }.map { item ->
            Album(id = item.id, title = item.title, artist = item.subtitle.ifBlank { "Album" }, artUri = item.thumbnailUrl, tracks = emptyList())
        }
        val seedPlaylists = initialItems.filter { it.type == com.example.ecodot.data.remote.MediaType.PLAYLIST }
        val seedArtists = initialItems.filter { it.type == com.example.ecodot.data.remote.MediaType.ARTIST }.map { item ->
            Artist(id = item.id, name = item.title, imageUrl = item.thumbnailUrl)
        }

        _browsePageState.value = BrowsePageUiState(
            title = title,
            strapline = strapline,
            isLoading = true,
            songs = seedSongs,
            albums = seedAlbums,
            playlists = seedPlaylists,
            videos = seedVideos,
            artists = seedArtists,
            moodFilterName = moodFilterName,
            browseId = browseId,
            params = params,
            fallbackQuery = fallbackQuery ?: title
        )

        browsePageJob?.cancel()
        browsePageJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val query = fallbackQuery ?: title
                val remoteDeferred = if (!browseId.isNullOrBlank()) {
                    async { repository.browseCategorySections(browseId, params) }
                } else null
                val searchDeferred = async { repository.searchYouTubeCategorized(query, "All") }
                val playlistsDeferred = async { repository.searchYouTubePlaylists(query) }

                val remoteItems = remoteDeferred?.await()?.flatMap { it.items }.orEmpty()
                val searchRes = searchDeferred.await()
                val fetchedPlaylists = playlistsDeferred.await()

                val remoteSongs = remoteItems
                    .filter { it.type == com.example.ecodot.data.remote.MediaType.TRACK && it.aspectRatio <= 1.2f }
                    .map { item ->
                        Track(
                            id = item.id,
                            title = item.title,
                            artist = item.subtitle.split("•").firstOrNull()?.trim().orEmpty().ifBlank { "YouTube Music" },
                            album = "",
                            albumArtUri = item.thumbnailUrl,
                            duration = 0,
                            path = "https://www.youtube.com/watch?v=${item.id}",
                            isYouTube = true,
                            artistId = item.artistId,
                            isExplicit = item.isExplicit
                        )
                    }
                val remoteVideos = remoteItems.filter {
                    it.type == com.example.ecodot.data.remote.MediaType.TRACK && it.aspectRatio > 1.2f
                }
                val remoteAlbums = remoteItems
                    .filter { it.type == com.example.ecodot.data.remote.MediaType.ALBUM }
                    .map { Album(id = it.id, title = it.title, artist = it.subtitle.ifBlank { "Album" }, artUri = it.thumbnailUrl, tracks = emptyList()) }
                val remotePlaylists = remoteItems.filter { it.type == com.example.ecodot.data.remote.MediaType.PLAYLIST }
                val remoteArtists = remoteItems
                    .filter { it.type == com.example.ecodot.data.remote.MediaType.ARTIST }
                    .map { Artist(id = it.id, name = it.title, imageUrl = it.thumbnailUrl) }

                val searchVideoItems = searchRes.videos.map { v ->
                    com.example.ecodot.data.remote.HomeMediaItem(
                        id = v.id,
                        title = v.title,
                        subtitle = v.artist,
                        thumbnailUrl = v.albumArtUri ?: "https://i.ytimg.com/vi/${v.id}/hqdefault.jpg",
                        type = com.example.ecodot.data.remote.MediaType.TRACK,
                        aspectRatio = 16f / 9f,
                        isExplicit = v.isExplicit,
                        artistId = v.artistId
                    )
                }

                _browsePageState.value = _browsePageState.value.copy(
                    isLoading = false,
                    songs = (seedSongs + remoteSongs + searchRes.songs).distinctBy { it.id }.take(25),
                    albums = (seedAlbums + remoteAlbums + searchRes.albums).distinctBy { it.id ?: it.title }.take(20),
                    playlists = (seedPlaylists + remotePlaylists + fetchedPlaylists).distinctBy { it.id }.take(20),
                    videos = (seedVideos + remoteVideos + searchVideoItems).distinctBy { it.id }.take(16),
                    artists = (seedArtists + remoteArtists + searchRes.artists).distinctBy { it.id.ifBlank { it.name } }.take(14)
                )
            } catch (e: Exception) {
                Log.e(TAG, "openBrowsePage failed for $title", e)
                _browsePageState.value = _browsePageState.value.copy(isLoading = false)
            }
        }
    }

    fun refreshBrowsePage() {
        val current = _browsePageState.value
        if (current.title.isBlank()) return
        openBrowsePage(
            title = current.title,
            strapline = current.strapline,
            browseId = current.browseId,
            params = current.params,
            fallbackQuery = current.fallbackQuery,
            moodFilterName = current.moodFilterName
        )
    }

    fun setHomeMood(mood: String?) {
        currentHomeMoodName = mood
        val params = when (mood) {
            "Relax" -> "ggM8SgQIBxADSgQIBRABSgQICRABSgQIChABSgQIDRABSgQICBABSgQIBBABSgQIDhABSgQIAxABSgQIBhAB"
            "Sleep" -> "ggM8SgQIBxABSgQIBRADSgQICRABSgQIChABSgQIDRABSgQICBABSgQIBBABSgQIDhABSgQIAxABSgQIBhAB"
            "Energize" -> "ggM8SgQIBxABSgQIBRABSgQICRADSgQIChABSgQIDRABSgQICBABSgQIBBABSgQIDhABSgQIAxABSgQIBhAB"
            "Sad" -> "ggM8SgQIBxABSgQIBRABSgQICRABSgQIChADSgQIDRABSgQICBABSgQIBBABSgQIDhABSgQIAxABSgQIBhAB"
            "Romance" -> "ggM8SgQIBxABSgQIBRABSgQICRABSgQIChABSgQIDRADSgQICBABSgQIBBABSgQIDhABSgQIAxABSgQIBhAB"
            "Feel good", "Feel Good" -> "ggM8SgQIBxABSgQIBRABSgQICRABSgQIChABSgQIDRABSgQICBADSgQIBBABSgQIDhABSgQIAxABSgQIBhAB"
            "Workout" -> "ggM8SgQIBxABSgQIBRABSgQICRABSgQIChABSgQIDRABSgQICBABSgQIBBADSgQIDhABSgQIAxABSgQIBhAB"
            "Party" -> "ggM8SgQIBxABSgQIBRABSgQICRABSgQIChABSgQIDRABSgQICBABSgQIBBABSgQIDhADSgQIAxABSgQIBhAB"
            "Commute" -> "ggM8SgQIBxABSgQIBRABSgQICRABSgQIChABSgQIDRABSgQICBABSgQIBBABSgQIDhABSgQIAxADSgQIBhAB"
            "Focus" -> "ggM8SgQIBxABSgQIBRABSgQICRABSgQIChABSgQIDRABSgQICBABSgQIBBABSgQIDhABSgQIAxABSgQIBhAD"
            else -> null
        }
        currentHomeParams = params
        refreshHomeContent(forceFreshSeed = false, isPullToRefresh = false)
    }

    fun fetchMoodRecommendations(moodOverride: String? = null) {
        viewModelScope.launch {
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val mood = moodOverride ?: when (hour) {
                in 5..10 -> "Chill"      // 5 AM to 10:59 AM
                in 11..16 -> "Upbeat"    // 11 AM to 4:59 PM
                in 17..20 -> "Focus"     // 5 PM to 8:59 PM
                else -> "Chill"          // 9 PM to 4:59 AM
            }
            val greeting = if (moodOverride != null) {
                "$moodOverride Mix"
            } else {
                refreshDynamicFeedContext()
                _dynamicFeedContext.value.greetingTitle
            }
            _moodGreeting.value = greeting

            val keywords = when (mood) {
                "Chill", "Relax", "Sleep" -> listOf("chill", "lofi", "lo-fi", "sleep", "relax", "acoustic", "calm", "slow", "ambient", "soft", "jazz", "piano", "soul")
                "Focus" -> listOf("focus", "study", "beats", "instrumental", "classical", "synthwave", "coding", "ambient", "calm", "relax")
                "Upbeat", "Workout", "Energize", "Party" -> listOf("upbeat", "dance", "rock", "pop", "workout", "energetic", "gym", "hype", "electronic", "electro", "party", "rap", "hip hop", "techno")
                "Romance", "Feel Good" -> listOf("love", "romance", "acoustic", "pop", "sweet", "feel good", "happy")
                "Sad" -> listOf("sad", "slow", "melancholy", "acoustic", "piano", "cry", "heartbreak")
                else -> listOf("chill", "lofi", "pop")
            }

            try {
                val localTracks = repository.allTracks.first()
                val localMatches = localTracks.filter { track ->
                    keywords.any { kw ->
                        track.title.contains(kw, ignoreCase = true) ||
                        track.artist.contains(kw, ignoreCase = true) ||
                        track.album.contains(kw, ignoreCase = true) ||
                        (track.genre != null && track.genre.contains(kw, ignoreCase = true))
                    }
                }
                if (localMatches.size >= 5) {
                    _moodRecommendedTracks.value = localMatches.shuffled().take(10)
                } else {
                    // Fallback/Supplement: Search YouTube for mood
                    val ytQuery = when (mood) {
                        "Chill", "Relax", "Sleep" -> "lofi chill beats"
                        "Focus" -> "synthwave focus study"
                        "Upbeat", "Workout", "Energize", "Party" -> "upbeat workout energetic pop"
                        "Romance", "Feel Good" -> "love romantic acoustic songs"
                        "Sad" -> "sad slow emotional songs"
                        else -> "chill music"
                    }
                    val ytResults = repository.searchYouTube(ytQuery)
                    val combined = (localMatches + ytResults).distinctBy { it.id }.shuffled()
                    _moodRecommendedTracks.value = combined.take(10)
                }
            } catch (e: Exception) {
                Log.e("MusicViewModel", "Failed to fetch mood recommendations", e)
            }
        }
    }

    private var syncQueueJob: Job? = null

    private fun syncQueueAdditionsFromController(controller: MediaController) {
        val controllerCount = controller.mediaItemCount
        if (controllerCount <= 0) return
        val currentQueue = _playbackQueue.value
        val currentMediaId = controller.currentMediaItem?.mediaId
        val pendingId = pendingExplicitPlayTrackId
        if (pendingId != null && pendingId != currentMediaId) {
            return
        }
        val controllerItems = (0 until controllerCount).map { idx -> controller.getMediaItemAt(idx) }
        val controllerIds = controllerItems.map { it.mediaId }
        val currentIds = currentQueue.map { it.id }
        if (controllerIds == currentIds) return
        if (controllerCount < currentQueue.size && currentMediaId != null && currentMediaId in currentIds) return

        // Update queue synchronously in exact controller order so HorizontalPager & artwork align immediately
        val existingById = currentQueue.associateBy { it.id }
        val immediateTracks = controllerItems.map { item ->
            val id = item.mediaId
            existingById[id] ?: run {
                val meta = item.mediaMetadata
                val uriStr = item.localConfiguration?.uri?.toString().orEmpty()
                Track(
                    id = id,
                    title = meta.title?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown",
                    artist = meta.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown",
                    album = meta.albumTitle?.toString() ?: "",
                    albumArtUri = meta.artworkUri?.toString(),
                    duration = 0L,
                    path = uriStr.ifBlank { "yt://$id" },
                    isYouTube = uriStr.startsWith("yt://", ignoreCase = true) ||
                        uriStr.startsWith("ytvideo://", ignoreCase = true) ||
                        uriStr.isBlank()
                )
            }
        }
        val newIds = immediateTracks.map { it.id }.filter { it !in existingById }
        if (newIds.isNotEmpty()) {
            autoGeneratedTrackIds.addAll(newIds)
        }
        setQueue(immediateTracks)
        _originalPlaybackQueue.value = immediateTracks
        val ctrlIdx = controller.currentMediaItemIndex
        if (ctrlIdx in immediateTracks.indices) {
            setIndex(ctrlIdx)
        }

        // Hydrate any missing Room metadata (albumId/artistId/duration) quietly in background
        if (newIds.isNotEmpty()) {
            syncQueueJob?.cancel()
            syncQueueJob = viewModelScope.launch {
                val dbMap = withContext(Dispatchers.IO) {
                    newIds.mapNotNull { id -> database.trackDao().getTrackById(id)?.let { id to it } }.toMap()
                }
                if (dbMap.isEmpty()) return@launch
                val current = _playbackQueue.value
                var changed = false
                val merged = current.map { track ->
                    val rich = dbMap[track.id]
                    if (rich != null && rich != track) {
                        changed = true
                        rich
                    } else track
                }
                if (changed) {
                    _playbackQueue.value = merged
                }
            }
        }
    }

    fun startPositionUpdater() {
        positionUpdaterJob?.cancel()
        positionUpdaterJob = viewModelScope.launch {
            while (_isPlaying.value) {
                _controller.value?.let { controller ->
                    _position.value = controller.currentPosition
                    val dur = controller.duration
                    _duration.value = if (dur != C.TIME_UNSET) dur else 0L
                    applyCrossfadeAndAutoMixExtras(controller.sessionExtras)
                    val now = System.currentTimeMillis()
                    if (now - lastQueuePositionSavedMs >= 5_000L && _playbackQueue.value.isNotEmpty()) {
                        lastQueuePositionSavedMs = now
                        persistSavedQueueAsync()
                    }
                }
                delay(250) // Smooth seekbar with low CPU wakeups
            }
        }
    }

    fun stopPositionUpdater() {
        positionUpdaterJob?.cancel()
        positionUpdaterJob = null
    }

    private fun checkAndFetchRelatedTracks(videoId: String) {
        if (!_endlessMode.value || prefsManager.offlineMode) return
        val queue = _playbackQueue.value
        val currentIdx = queue.indexOfFirst { it.id == videoId }
        val remaining = queue.size - currentIdx - 1
        // If we are within 7 tracks of the end, fetch more
        if (remaining <= 7) {
            fetchRelatedJob?.cancel()
            fetchRelatedJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    Log.d(TAG, "Fetching related tracks for $videoId (remaining=$remaining)")
                    val seedTrack = queue.getOrNull(currentIdx) ?: _currentTrack.value
                    val primary = runCatching { repository.getYouTubeRelatedTracks(videoId) }
                        .getOrDefault(emptyList())
                    val candidates = if (primary.isNotEmpty()) {
                        primary
                    } else {
                        val query = listOfNotNull(
                            seedTrack?.title?.takeIf { it.isNotBlank() },
                            seedTrack?.artist?.takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }
                        ).joinToString(" ").trim()
                        if (query.isNotBlank()) {
                            runCatching { repository.searchYouTube(query) }.getOrDefault(emptyList())
                        } else {
                            emptyList()
                        }
                    }

                    if (!isActive) return@launch

                    val currentQueue = _playbackQueue.value
                    val existingIds = currentQueue.map { it.id }.toSet()
                    val newTracks = candidates.filter { it.id !in existingIds }

                    if (newTracks.isNotEmpty()) {
                        repository.saveTracks(newTracks)
                        val tracksToAdd = newTracks.take(20)
                        val updatedQueue = currentQueue + tracksToAdd
                        autoGeneratedTrackIds.addAll(tracksToAdd.map { it.id })

                        withContext(Dispatchers.Main) {
                            setQueue(updatedQueue)
                            _originalPlaybackQueue.value = _originalPlaybackQueue.value + tracksToAdd
                            _controller.value?.addMediaItems(tracksToAdd.map { buildMediaItem(it, forceVideo = false) })
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to fetch related tracks", e)
                }
            }
        }
    }

    private fun runOnMain(action: () -> Unit) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Main) { action() }
    }

    fun toggleEndlessMode() {
        val next = !_endlessMode.value
        _endlessMode.value = next
        prefsManager.endlessModeEnabled = next
    }

    private fun updateDuration() {
        _controller.value?.let {
            val dur = it.duration
            _duration.value = if (dur != C.TIME_UNSET) dur else 0L
        }
    }

    fun seekTo(position: Long) {
        _controller.value?.seekTo(position)
        _position.value = position
    }

    fun seekRelative(deltaMs: Long) {
        val controller = _controller.value ?: return
        val dur = controller.duration.takeIf { it != androidx.media3.common.C.TIME_UNSET && it > 0L }
            ?: _duration.value.coerceAtLeast(1L)
        val cur = controller.currentPosition.coerceAtLeast(0L)
        val target = (cur + deltaMs).coerceIn(0L, dur)
        seekTo(target)
    }

    fun toggleShuffle() {
        val controller = _controller.value ?: return
        val newValue = !_shuffleMode.value
        _shuffleMode.value = newValue
        // Keep ExoPlayer's global shuffle OFF so we control exact queue-scoped ordering
        // and turning shuffle OFF takes effect immediately without restarting the app.
        controller.shuffleModeEnabled = false
        prefsManager.shuffleModeEnabled = false

        val queue = _playbackQueue.value.toMutableList()
        val currentIdx = _currentQueueIndex.value

        if (queue.isNotEmpty()) {
            val newQueue = mutableListOf<Track>()
            val currentTrack = if (currentIdx in 0 until queue.size) queue[currentIdx] else queue.firstOrNull() ?: return
            val safeIdx = if (currentIdx in 0 until queue.size) currentIdx else 0

            if (newValue) {
                // Shuffle: Keep history, shuffle upcoming
                val played = queue.subList(0, safeIdx + 1)
                val upcoming = queue.subList(safeIdx + 1, queue.size).toMutableList()
                upcoming.shuffle()
                newQueue.addAll(played)
                newQueue.addAll(upcoming)
            } else {
                // Restore: Keep history, restore upcoming from original
                val original = _originalPlaybackQueue.value
                val currentOriginalIdx = original.indexOfFirst { it.id == currentTrack.id }

                newQueue.addAll(queue.subList(0, safeIdx + 1))
                if (currentOriginalIdx != -1) {
                    val remainingOriginal = original.subList(currentOriginalIdx + 1, original.size)
                    val historyIds = newQueue.map { it.id }.toSet()
                    newQueue.addAll(remainingOriginal.filter { it.id !in historyIds })
                } else {
                    newQueue.addAll(queue.subList(safeIdx + 1, queue.size))
                }
            }

            if (newQueue.isNotEmpty()) {
                setQueue(newQueue)
                val nextMediaItems = newQueue.subList(safeIdx + 1, newQueue.size).map { buildMediaItem(it) }
                val totalItems = controller.mediaItemCount
                if (totalItems > safeIdx + 1) {
                    controller.removeMediaItems(safeIdx + 1, totalItems)
                }
                if (nextMediaItems.isNotEmpty()) {
                    controller.addMediaItems(nextMediaItems)
                }
                invalidateStagedNextCrossfade()
            }
        }
    }


    fun cycleRepeatMode() {
        val nextMode = when (_repeatMode.value) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        _controller.value?.repeatMode = nextMode
        _repeatMode.value = nextMode
        prefsManager.repeatMode = nextMode
    }

    val lyricsMemoryCache = java.util.concurrent.ConcurrentHashMap<String, Pair<LrcLibResponse?, List<LyricLine>>>()
    @Volatile private var currentLyricsTrackId: String? = null
    private var lyricsJob: kotlinx.coroutines.Job? = null

    fun fetchLyricsManual(track: Track) {
        fetchLyrics(track, forceRefresh = true)
    }

    private fun fetchLyrics(track: Track, forceRefresh: Boolean = false) {
        val trackId = track.id
        if (trackId.isBlank()) return

        // 1. If already active for this track and we already have a cached or loaded entry, avoid duplicate work
        if (!forceRefresh && currentLyricsTrackId == trackId && (_lyrics.value != null || lyricsMemoryCache.containsKey(trackId))) {
            val cached = lyricsMemoryCache[trackId]
            if (cached != null) {
                _lyrics.value = cached.first
                _syncedLyrics.value = cached.second
                _isLyricsLoading.value = false
            }
            return
        }

        currentLyricsTrackId = trackId

        // 2. Check instant memory cache: if present, apply synchronously without resetting or loading spinner!
        val cached = lyricsMemoryCache[trackId]
        if (cached != null && !forceRefresh) {
            _lyrics.value = cached.first
            _syncedLyrics.value = cached.second
            _isLyricsLoading.value = false
            return
        }

        // 3. For new tracks, start loading cleanly
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                _isLyricsLoading.value = true
                _lyrics.value = null
                _syncedLyrics.value = emptyList()
            }

            try {
                val effectiveDuration = if (track.duration > 0L) {
                    track.duration
                } else if (_currentTrack.value?.id == track.id && _duration.value > 0L) {
                    _duration.value
                } else {
                    track.duration
                }
                // Fetch lyrics via user's preferred provider (defaults to Auto: word-synced Apple/Spotify style first)
                val response = lyricsRepository.fetchLyrics(
                    videoId = track.id,
                    artist = track.artist,
                    title = track.title,
                    duration = effectiveDuration,
                    preferredProvider = _lyricsProvider.value
                )
                val parsedLines = response?.syncedLyrics?.let { parseLrc(it) } ?: emptyList()
                
                // Cache result (even if null, to remember this track has no lyrics)
                lyricsMemoryCache[trackId] = Pair(response, parsedLines)

                withContext(Dispatchers.Main) {
                    if (currentLyricsTrackId == trackId) {
                        _lyrics.value = response
                        _syncedLyrics.value = parsedLines
                        _isLyricsLoading.value = false
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Lyrics fetch error for ${track.title}: ${e.message}")
                lyricsMemoryCache[trackId] = Pair(null, emptyList())
                withContext(Dispatchers.Main) {
                    if (currentLyricsTrackId == trackId) {
                        _isLyricsLoading.value = false
                    }
                }
            }
        }
    }

    private fun parseLrc(lrcContent: String): List<LyricLine> =
        com.example.ecodot.data.remote.LyricsRepository.parseLrcLines(lrcContent)


    private fun cleanOrphanedDownloads() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<Application>().applicationContext
                val downloadDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                val files = downloadDir?.listFiles().orEmpty()
                val dbTracks = database.trackDao().getAllTracks().first().map { it.id }.toSet()
                files.forEach { file ->
                    if (file.isFile && (file.name.endsWith(".part") || file.length() == 0L)) {
                        runCatching { file.delete() }
                    } else if (file.isFile && file.name.endsWith(".m4a")) {
                        val trackId = file.name.substringBefore(".m4a")
                        if (trackId !in dbTracks) {
                            Log.d(TAG, "Deleting orphaned download file: ${file.name}")
                            file.delete()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error cleaning orphaned downloads", e)
            }
        }
    }

    fun clearPlaybackHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            scheduleCloudLibraryUpload()
        }
    }

    private var lastSearchQuery: String? = null
    private var lastSearchType: String? = null
    private var searchJob: Job? = null
    private var suggestionsJob: Job? = null

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    fun ensureMoodsLoaded() {
        val current = _homeMoodsData.value
        if (current.moodsAndMoments.isNotEmpty() || current.genres.isNotEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val loaded = repository.getMoodsAndGenres()
                if (loaded.moodsAndMoments.isNotEmpty() || loaded.genres.isNotEmpty()) {
                    _homeMoodsData.value = loaded
                }
            } catch (e: Exception) {
                Log.w(TAG, "ensureMoodsLoaded failed", e)
            }
        }
    }

    fun loadMoodCategoryArtwork(item: com.example.ecodot.data.remote.MoodCategoryItem) {
        if (item.params.isBlank()) return
        if (!_moodCategoryArtwork.value[item.params].isNullOrBlank()) return
        if (!requestedMoodArtwork.add(item.params)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val url = repository.getMoodCategoryArtwork(item.browseId, item.params)
                if (!url.isNullOrBlank()) {
                    _moodCategoryArtwork.value = _moodCategoryArtwork.value + (item.params to url)
                }
            } catch (e: Exception) {
                Log.w(TAG, "loadMoodCategoryArtwork failed for ${item.title}", e)
            }
        }
    }

    fun openChartBrowsePage() {
        val country = _selectedHomeCountry.value
        val existingVideos = _countryVideoCharts.value
        val existingArtists = _topChartArtists.value.map { (title, _, img) ->
            val chId = _topArtistChannelIds.value[title] ?: ""
            Artist(id = chId, name = title, imageUrl = img)
        }
        val existingPodcasts = _chartPodcasts.value.map { p ->
            com.example.ecodot.data.remote.HomeMediaItem(
                id = p.browseId,
                title = p.title,
                subtitle = p.host,
                thumbnailUrl = p.thumbnailUrl,
                type = com.example.ecodot.data.remote.MediaType.PLAYLIST
            )
        }.filter { it.id.isNotBlank() }

        _browsePageState.value = BrowsePageUiState(
            title = "$country Top Charts",
            strapline = "SIMPMUSIC & YOUTUBE MUSIC CHARTS",
            isLoading = true,
            playlists = existingPodcasts,
            videos = existingVideos,
            artists = existingArtists,
            browseId = "FEmusic_charts",
            fallbackQuery = "$country Top 100 Songs"
        )

        browsePageJob?.cancel()
        browsePageJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val chartsDeferred = async { repository.getChartsForCountry(country) }
                val songsDeferred = async { repository.searchYouTubeCategorized("$country top charts hits", "All") }
                val chartData = chartsDeferred.await()
                val searchRes = songsDeferred.await()

                val chartArtists = chartData.topArtists.map {
                    Artist(id = it.browseId, name = it.title, imageUrl = it.thumbnailUrl)
                }
                _browsePageState.value = _browsePageState.value.copy(
                    isLoading = false,
                    songs = searchRes.songs.take(25),
                    albums = searchRes.albums.take(20),
                    playlists = (chartData.chartPlaylists + searchRes.playlists).distinctBy { it.id }.take(20),
                    videos = (chartData.videoCharts + existingVideos).distinctBy { it.id }.take(20),
                    artists = (chartArtists + existingArtists + searchRes.artists).distinctBy { it.id.ifBlank { it.name } }.take(16)
                )
            } catch (e: Exception) {
                Log.e(TAG, "openChartBrowsePage failed", e)
                _browsePageState.value = _browsePageState.value.copy(isLoading = false)
            }
        }
    }

    fun performSearch(
        query: String,
        type: String? = null,
        saveToHistory: Boolean = false,
        forceRefresh: Boolean = false
    ) {
        if (query.isBlank()) {
            clearSearch()
            return
        }

        if (!forceRefresh && lastSearchQuery == query && lastSearchType == type &&
            (_searchResults.value.isNotEmpty() || _searchAlbums.value.isNotEmpty() || _searchArtists.value.isNotEmpty() ||
                _searchPlaylists.value.isNotEmpty() || _searchFeaturedPlaylists.value.isNotEmpty() ||
                _searchPodcasts.value.isNotEmpty() || _isSearching.value)) {
            // Unchanged query, skip redundant call to avoid hitting YouTube Music rate limits or cancelling active job
            return
        }
        lastSearchQuery = query
        lastSearchType = type
        
        // Add to Room history only when explicitly requested (e.g. user pressed enter or tapped chip)
        if (saveToHistory) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.addRecentSearch(query, "Query", null)
            }
        }

        _isSearching.value = true
        _searchResults.value = emptyList()
        _searchVideos.value = emptyList()
        _searchAlbums.value = emptyList()
        _searchArtists.value = emptyList()
        _searchPlaylists.value = emptyList()
        _searchFeaturedPlaylists.value = emptyList()
        _searchPodcasts.value = emptyList()
        _searchError.value = null
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            try {
                // Fetch local database matches and YouTube results in parallel
                val localDeferred = async(Dispatchers.IO) {
                    repository.searchTracksLocally("%$query%")
                }
                val remoteDeferred = async(Dispatchers.IO) {
                    repository.searchYouTubeCategorized(query, type)
                }

                val localMatches = localDeferred.await()
                val remoteResults = remoteDeferred.await()

                if (coroutineContext[Job] == searchJob) {
                    val localIds = localMatches.map { it.id }.toSet()
                    
                    // Filter out remote results that are already present in the local database
                    val uniqueRemoteSongs = remoteResults.songs.filter { it.id !in localIds }
                    
                    // Combine them, putting local matches (already liked/downloaded/played) at the top of the search results list
                    val combinedSongs = (localMatches + uniqueRemoteSongs).distinctBy { it.id }

                    _searchResults.value = combinedSongs
                    _searchVideos.value = remoteResults.videos
                    _searchAlbums.value = remoteResults.albums
                    _searchArtists.value = remoteResults.artists
                    _searchPlaylists.value = remoteResults.playlists
                    _searchFeaturedPlaylists.value = remoteResults.featuredPlaylists
                    _searchPodcasts.value = remoteResults.podcasts
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) {
                    Log.e(TAG, "Search failed for query: $query", e)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(getApplication(), "Search failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                    if (coroutineContext[Job] == searchJob) {
                        _searchError.value = "Network error or timeout. Please try again."
                    }
                }
            } finally {
                if (coroutineContext[Job] == searchJob) {
                    _isSearching.value = false
                }
            }
        }
    }

    fun updateSuggestions(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _searchSuggestions.value = emptyList()
            _instantSearchItems.value = emptyList()
            return
        }
        suggestionsJob?.cancel()
        suggestionsJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val data = repository.getSearchSuggestionsAndInstantMatches(trimmed)
                _searchSuggestions.value = data.suggestions
                if (data.instantItems.isNotEmpty()) {
                    _instantSearchItems.value = data.instantItems
                } else {
                    val local = repository.searchTracksLocally("%$trimmed%")
                    val remote = repository.searchYouTubeInstantMatches(trimmed)
                    val songs = (local + remote.songs).distinctBy { it.id }.take(5)
                    val artists = remote.artists.take(2)
                    val albums = remote.albums.take(2)

                    val items = mutableListOf<InstantSearchItem>()
                    val matchingArtist = artists.firstOrNull { it.name.startsWith(trimmed, ignoreCase = true) }
                        ?: artists.firstOrNull()
                    if (matchingArtist != null) {
                        items.add(InstantSearchItem.ArtistMatch(matchingArtist.id, matchingArtist.name, matchingArtist.imageUrl))
                    }
                    songs.forEach { track ->
                        items.add(InstantSearchItem.SongMatch(track))
                    }
                    if (items.none { it is InstantSearchItem.ArtistMatch } && albums.isNotEmpty()) {
                        val alb = albums.first()
                        items.add(InstantSearchItem.AlbumMatch(alb.id, alb.title, alb.artist, alb.artUri))
                    }
                    _instantSearchItems.value = items
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) {
                    Log.e(TAG, "Suggestions fetch failed: ${e.message}")
                }
            }
        }
    }

    fun clearSearch() {
        lastSearchQuery = null
        lastSearchType = null
        _searchResults.value = emptyList()
        _searchVideos.value = emptyList()
        _searchAlbums.value = emptyList()
        _searchArtists.value = emptyList()
        _searchPlaylists.value = emptyList()
        _searchFeaturedPlaylists.value = emptyList()
        _searchPodcasts.value = emptyList()
        _searchSuggestions.value = emptyList()
        _instantSearchItems.value = emptyList()
        _isSearching.value = false
    }

    fun selectSearchResult(query: String, type: String, itemId: String?, imageUrl: String?, subtitle: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addRecentSearch(query = query, type = type, itemId = itemId, imageUrl = imageUrl, subtitle = subtitle)
        }
    }

    fun removeSearchHistory(item: RecentSearchItem) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeRecentSearch(item)
        }
    }

    fun clearAllSearchHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearRecentSearches()
        }
    }

    fun playQueue(
        tracks: List<Track>,
        startIndex: Int = 0,
        isVideo: Boolean = false,
        preservePlaybackSource: Boolean = false,
        isShuffledQueue: Boolean = false,
        originalOrder: List<Track>? = null
    ) {
        if (tracks.isEmpty() || startIndex !in tracks.indices) return
        val controller = _controller.value ?: return

        // Reset global ExoPlayer shuffle on every new queue so playlist shuffle never leaks
        // into searched songs or other tracks outside that playlist.
        controller.shuffleModeEnabled = false
        _shuffleMode.value = isShuffledQueue
        prefsManager.shuffleModeEnabled = false

        val initial = tracks.getOrNull(startIndex)
        val initialIsVideo = isVideo || isTrackVideo(initial)
        _isVideoMode.value = initialIsVideo

        loadTrackJob?.cancel()
        loadTrackJob = viewModelScope.launch {
            _isLoadingTrack.value = true

            val resolvedPairs = withContext(Dispatchers.IO) {
                tracks.mapIndexed { idx, t ->
                    val dbT = database.trackDao().getTrackById(t.id)
                    resolveTrackForPlayback(
                        incoming = t,
                        dbTrack = dbT,
                        explicitIsVideo = (idx == startIndex && isVideo)
                    )
                }
            }
            val mappedTracks = resolvedPairs.map { it.first }
            val (track, shouldBeVideo) = resolvedPairs[startIndex]

            _currentTrack.value = track
            _isVideoMode.value = shouldBeVideo
            _hasTrackLoaded.value = true
            pendingExplicitPlayTrackId = track.id

            if (!preservePlaybackSource) {
                _playbackSource.value = when {
                    _isSearching.value -> "Search"
                    _currentTab.value == HomeTab.Home -> "Home"
                    else -> "Library"
                }
            }

            autoGeneratedTrackIds.clear()
            setQueue(mappedTracks)
            _originalPlaybackQueue.value = originalOrder ?: mappedTracks
            setIndex(startIndex)

            try {
                // Persist normalized video/metadata track BEFORE MediaController resolves URI
                withContext(Dispatchers.IO) {
                    runCatching { repository.saveTrack(track) }
                }

                val mediaItems = resolvedPairs.map { (t, vid) ->
                    buildMediaItem(t, forceVideo = vid)
                }

                controller.setMediaItems(mediaItems, startIndex, C.TIME_UNSET)
                controller.prepare()
                controller.play()

                if (_endlessMode.value && track.isYouTube) {
                    checkAndFetchRelatedTracks(track.id)
                }

                try {
                    markTrackAsCached(track.id)
                } catch (e: Exception) {
                    Log.e(TAG, "Cache mark error", e)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Playback error", e)
                if (isActive) {
                    runOnMain { Toast.makeText(getApplication(), "Playback Error: ${e.message}", Toast.LENGTH_SHORT).show() }
                }
            } finally {
                _isLoadingTrack.value = false
            }
        }
    }

    fun startArtistRadio(topTracks: List<Track>) {
        if (topTracks.isEmpty()) return
        _endlessMode.value = true
        prefsManager.endlessModeEnabled = true
        _playbackSource.value = "Artist Radio"
        playQueue(topTracks, 0)
    }

    fun playTrack(track: Track, clearQueue: Boolean = true, isVideo: Boolean = false) {
        val shouldBeVideo = isVideo || isTrackVideo(track)
        if (clearQueue) {
            playQueue(listOf(track), 0, isVideo = shouldBeVideo)
            return
        }
        _isVideoMode.value = shouldBeVideo

        val controller = _controller.value ?: return

        loadTrackJob?.cancel()
        loadTrackJob = viewModelScope.launch {
            _isLoadingTrack.value = true

            val dbTrack = withContext(Dispatchers.IO) { database.trackDao().getTrackById(track.id) }
            val (finalTrack, resolvedIsVideo) = resolveTrackForPlayback(
                incoming = track,
                dbTrack = dbTrack,
                explicitIsVideo = isVideo
            )
            _currentTrack.value = finalTrack
            _isVideoMode.value = resolvedIsVideo
            _hasTrackLoaded.value = true
            pendingExplicitPlayTrackId = finalTrack.id
            markTrackAsCached(finalTrack.id)

            // Set source based on current state
            _playbackSource.value = when {
                _isSearching.value -> "Search"
                _currentTab.value == HomeTab.Home -> "Home"
                else -> "Library"
            }

            setIndex(_playbackQueue.value.indexOfFirst { it.id == finalTrack.id })

            try {
                if (finalTrack.isYouTube) {
                    withContext(Dispatchers.IO) {
                        runCatching { repository.saveTrack(finalTrack) }
                    }
                }

                val mediaItem = buildMediaItem(finalTrack, forceVideo = resolvedIsVideo)

                // Check if already in controller queue to avoid duplicate loads
                var foundIdx = -1
                for (i in 0 until controller.mediaItemCount) {
                    if (controller.getMediaItemAt(i).mediaId == finalTrack.id) {
                        foundIdx = i
                        break
                    }
                }

                if (foundIdx != -1) {
                    val existingUri = controller.getMediaItemAt(foundIdx).localConfiguration?.uri?.toString().orEmpty()
                    val desiredIsVideoUri = resolvedIsVideo && finalTrack.isYouTube && !isDownloaded(finalTrack.id)
                    if (desiredIsVideoUri != existingUri.startsWith("ytvideo://")) {
                        controller.replaceMediaItem(foundIdx, mediaItem)
                    }
                    controller.seekToDefaultPosition(foundIdx)
                } else {
                    controller.addMediaItem(mediaItem)
                    controller.seekToDefaultPosition(controller.mediaItemCount - 1)
                }

                controller.prepare()
                controller.play()

                // Trigger endless if needed
                if (_endlessMode.value && finalTrack.isYouTube) {
                    checkAndFetchRelatedTracks(finalTrack.id)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Playback error", e)
                if (isActive) {
                    runOnMain { Toast.makeText(getApplication(), "Playback Error: ${e.message}", Toast.LENGTH_SHORT).show() }
                }
            } finally {
                _isLoadingTrack.value = false
            }
        }
    }

    fun removeFromQueue(absoluteIndex: Int, track: Track) {
        viewModelScope.launch {
            queueMutationMutex.withLock {
                val controller = _controller.value
                val updatedQueue = _playbackQueue.value.toMutableList()
                if (updatedQueue.isEmpty()) return@withLock

                val activeIdx = resolveActiveQueueIndex(updatedQueue.size, controller)
                var targetIndex = -1
                if (absoluteIndex in updatedQueue.indices && updatedQueue[absoluteIndex].id == track.id) {
                    targetIndex = absoluteIndex
                } else {
                    // Fall back to next upcoming match first, then active track, then any match in queue.
                    val searchStart = (activeIdx + 1).coerceIn(0, updatedQueue.size)
                    for (idx in searchStart until updatedQueue.size) {
                        if (updatedQueue[idx].id == track.id) {
                            targetIndex = idx
                            break
                        }
                    }
                    if (targetIndex == -1 && activeIdx in updatedQueue.indices && updatedQueue[activeIdx].id == track.id) {
                        targetIndex = activeIdx
                    }
                    if (targetIndex == -1) {
                        targetIndex = updatedQueue.indexOfFirst { it.id == track.id }
                    }
                }

                if (targetIndex != -1) {
                    updatedQueue.removeAt(targetIndex)
                    autoGeneratedTrackIds.remove(track.id)

                    val updatedOriginal = _originalPlaybackQueue.value.toMutableList()
                    val origIdx = updatedOriginal.indexOfFirst { it.id == track.id }
                    if (origIdx != -1) {
                        updatedOriginal.removeAt(origIdx)
                        _originalPlaybackQueue.value = updatedOriginal
                    }

                    if (updatedQueue.isEmpty()) {
                        setQueue(emptyList())
                        setIndex(-1)
                        _currentTrack.value = null
                        _hasTrackLoaded.value = false
                        _isPlaying.value = false
                        controller?.let { ctrl ->
                            ctrl.stop()
                            ctrl.clearMediaItems()
                        }
                        invalidateStagedNextCrossfade()
                        Toast.makeText(getApplication(), "Queue cleared", Toast.LENGTH_SHORT).show()
                        return@withLock
                    }

                    setQueue(updatedQueue)
                    if (targetIndex < activeIdx) {
                        setIndex((activeIdx - 1).coerceAtLeast(0))
                    } else if (targetIndex == activeIdx) {
                        val nextIdx = targetIndex.coerceIn(0, updatedQueue.lastIndex)
                        setIndex(nextIdx)
                        _currentTrack.value = updatedQueue[nextIdx]
                    }

                    if (controller != null && targetIndex < controller.mediaItemCount) {
                        controller.removeMediaItem(targetIndex)
                    }
                    if (targetIndex <= activeIdx + 1) {
                        invalidateStagedNextCrossfade()
                    }
                    Toast.makeText(getApplication(), "Removed from queue", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            queueMutationMutex.withLock {
                val controller = _controller.value ?: return@withLock
                val queue = _playbackQueue.value.toMutableList()
                if (fromIndex in 0 until queue.size && toIndex in 0 until queue.size) {
                    val activeIdx = resolveActiveQueueIndex(queue.size, controller)
                    val item = queue.removeAt(fromIndex)
                    queue.add(toIndex, item)
                    setQueue(queue)

                    if (fromIndex < controller.mediaItemCount && toIndex < controller.mediaItemCount) {
                        controller.moveMediaItem(fromIndex, toIndex)
                    }
                    val updatedIdx = controller.currentMediaItemIndex
                    if (updatedIdx in queue.indices) {
                        setIndex(updatedIdx)
                    } else if (activeIdx in queue.indices) {
                        // Track active item's shifted position if controller hasn't updated yet
                        val shifted = when {
                            fromIndex == activeIdx -> toIndex
                            fromIndex < activeIdx && toIndex >= activeIdx -> activeIdx - 1
                            fromIndex > activeIdx && toIndex <= activeIdx -> activeIdx + 1
                            else -> activeIdx
                        }
                        setIndex(shifted.coerceIn(0, queue.lastIndex))
                    }

                    if (!_shuffleMode.value) {
                        val original = _originalPlaybackQueue.value.toMutableList()
                        if (fromIndex in 0 until original.size && toIndex in 0 until original.size) {
                            val origItem = original.removeAt(fromIndex)
                            original.add(toIndex, origItem)
                            _originalPlaybackQueue.value = original
                        }
                    }
                    if (fromIndex == activeIdx + 1 || toIndex == activeIdx + 1) {
                        invalidateStagedNextCrossfade()
                    }
                }
            }
        }
    }

    fun addToQueue(track: Track, autoGenerated: Boolean = false) {
        addTracksToQueue(listOf(track), autoGenerated)
    }

    fun addTracksToQueue(tracks: List<Track>, autoGenerated: Boolean = false) {
        viewModelScope.launch {
            if (tracks.isEmpty()) return@launch
            var startedFreshQueue = false
            queueMutationMutex.withLock {
                val resolvedTracks = tracks.map { track ->
                    val dbTrack = if (track.isYouTube) database.trackDao().getTrackById(track.id) else null
                    resolveTrackForPlayback(track, dbTrack, isTrackVideo(track)).first
                }
                if (!autoGenerated) {
                    repository.saveTracks(resolvedTracks)
                    autoGeneratedTrackIds.removeAll(resolvedTracks.map { it.id }.toSet())
                } else {
                    autoGeneratedTrackIds.addAll(resolvedTracks.map { it.id })
                }

                val controller = _controller.value
                val currentQueue = _playbackQueue.value
                if (!autoGenerated && (currentQueue.isEmpty() || controller == null || controller.mediaItemCount == 0)) {
                    playQueue(resolvedTracks, 0)
                    startedFreshQueue = true
                    val message = if (resolvedTracks.size == 1) {
                        "Playing ${resolvedTracks.first().title}"
                    } else {
                        "Playing ${resolvedTracks.size} tracks"
                    }
                    Toast.makeText(getApplication(), message, Toast.LENGTH_SHORT).show()
                    loadTrackJob?.join()
                    return@withLock
                }

                val updatedQueue = currentQueue.toMutableList()
                val updatedOriginal = _originalPlaybackQueue.value.toMutableList()
                val activeIdx = resolveActiveQueueIndex(updatedQueue.size, controller)
                val insertIdx = if (autoGenerated) {
                    updatedQueue.size
                } else {
                    findUserQueueInsertionIndex(updatedQueue, activeIdx)
                }
                val origActiveIdx = resolveOriginalActiveIndex(updatedOriginal, activeIdx, updatedQueue)
                val origInsertIdx = if (autoGenerated) {
                    updatedOriginal.size
                } else {
                    findUserQueueInsertionIndex(updatedOriginal, origActiveIdx)
                }

                updatedQueue.addAll(insertIdx.coerceIn(0, updatedQueue.size), resolvedTracks)
                updatedOriginal.addAll(origInsertIdx.coerceIn(0, updatedOriginal.size), resolvedTracks)
                setQueue(updatedQueue)
                _originalPlaybackQueue.value = updatedOriginal

                controller?.let { ctrl ->
                    val mediaItems = resolvedTracks.map { buildMediaItem(it) }
                    val ctrlIdx = insertIdx.coerceIn(0, ctrl.mediaItemCount)
                    if (ctrlIdx >= ctrl.mediaItemCount) {
                        ctrl.addMediaItems(mediaItems)
                    } else {
                        ctrl.addMediaItems(ctrlIdx, mediaItems)
                    }
                    if (ctrl.playbackState == Player.STATE_IDLE) {
                        ctrl.prepare()
                    }
                }
                if (insertIdx == activeIdx + 1) {
                    invalidateStagedNextCrossfade()
                }
            }
            if (!autoGenerated && !startedFreshQueue) {
                val message = if (tracks.size == 1) "Added to queue" else "Added ${tracks.size} tracks to queue"
                Toast.makeText(getApplication(), message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun playNext(track: Track) {
        playTracksNext(listOf(track))
    }

    fun playTracksNext(tracks: List<Track>) {
        viewModelScope.launch {
            if (tracks.isEmpty()) return@launch
            var startedFreshQueue = false
            queueMutationMutex.withLock {
                val resolvedTracks = tracks.map { track ->
                    val dbTrack = if (track.isYouTube) database.trackDao().getTrackById(track.id) else null
                    resolveTrackForPlayback(track, dbTrack, isTrackVideo(track)).first
                }
                repository.saveTracks(resolvedTracks)
                autoGeneratedTrackIds.removeAll(resolvedTracks.map { it.id }.toSet())

                val controller = _controller.value
                val updatedQueue = _playbackQueue.value.toMutableList()
                if (updatedQueue.isEmpty() || controller == null || controller.mediaItemCount == 0) {
                    playQueue(resolvedTracks, 0)
                    startedFreshQueue = true
                    val msg = if (resolvedTracks.size == 1) {
                        "Playing ${resolvedTracks.first().title}"
                    } else {
                        "Playing ${resolvedTracks.size} tracks"
                    }
                    Toast.makeText(getApplication(), msg, Toast.LENGTH_SHORT).show()
                    loadTrackJob?.join()
                    return@withLock
                }

                val updatedOriginal = _originalPlaybackQueue.value.toMutableList()
                val activeIdx = resolveActiveQueueIndex(updatedQueue.size, controller)
                val insertIdx = (activeIdx + 1).coerceIn(0, updatedQueue.size)
                val origActiveIdx = resolveOriginalActiveIndex(updatedOriginal, activeIdx, updatedQueue)
                val origInsertIdx = (origActiveIdx + 1).coerceIn(0, updatedOriginal.size)

                updatedQueue.addAll(insertIdx, resolvedTracks)
                updatedOriginal.addAll(origInsertIdx, resolvedTracks)
                setQueue(updatedQueue)
                _originalPlaybackQueue.value = updatedOriginal

                val ctrlIdx = insertIdx.coerceIn(0, controller.mediaItemCount)
                val mediaItems = resolvedTracks.map { buildMediaItem(it) }
                if (ctrlIdx >= controller.mediaItemCount) {
                    controller.addMediaItems(mediaItems)
                } else {
                    controller.addMediaItems(ctrlIdx, mediaItems)
                }
                if (controller.playbackState == Player.STATE_IDLE) {
                    controller.prepare()
                }
                invalidateStagedNextCrossfade()
            }
            if (!startedFreshQueue) {
                val msg = if (tracks.size == 1) "Playing next" else "Playing ${tracks.size} songs next"
                Toast.makeText(getApplication(), msg, Toast.LENGTH_SHORT).show()
            }
            scheduleCloudLibraryUpload()
        }
    }

    /**
     * Skip to the next track using ExoPlayer natively while keeping each track's own audio/video mode.
     */
    fun skipNext() {
        val controller = _controller.value ?: return
        val shouldContinue = _isVideoMode.value || controller.playWhenReady || _isPlaying.value
        val nextIdx = controller.nextMediaItemIndex
        if (nextIdx != C.INDEX_UNSET) {
            controller.seekToDefaultPosition(nextIdx)
            if (shouldContinue) {
                controller.playWhenReady = true
                controller.prepare()
                controller.play()
            }
        } else if (controller.hasNextMediaItem() || _repeatMode.value == Player.REPEAT_MODE_ALL) {
            controller.seekToNextMediaItem()
            if (shouldContinue) {
                controller.playWhenReady = true
                controller.prepare()
                controller.play()
            }
        } else {
            runOnMain { Toast.makeText(getApplication(), "End of Queue", Toast.LENGTH_SHORT).show() }
        }
    }

    /**
     * Skip to the previous track using ExoPlayer natively while keeping each track's own audio/video mode.
     */
    fun skipPrevious() {
        val controller = _controller.value ?: return
        if (controller.currentPosition > 3000) {
            controller.seekTo(0)
            return
        }
        val shouldContinue = _isVideoMode.value || controller.playWhenReady || _isPlaying.value
        val prevIdx = controller.previousMediaItemIndex
        if (prevIdx != C.INDEX_UNSET) {
            controller.seekToDefaultPosition(prevIdx)
            if (shouldContinue) {
                controller.playWhenReady = true
                controller.prepare()
                controller.play()
            }
        } else {
            controller.seekToPreviousMediaItem()
            if (shouldContinue) {
                controller.playWhenReady = true
                controller.prepare()
                controller.play()
            }
        }
    }

    /**
     * Skip to a specific track using ExoPlayer natively while keeping each track's own audio/video mode.
     */
    fun skipToQueueItem(index: Int) {
        val controller = _controller.value ?: return
        if (index >= 0 && index < controller.mediaItemCount) {
            // Never disrupt an active or seamlessly transitioning track at the exact same index
            if (controller.currentMediaItemIndex == index && (controller.isPlaying || _isCrossfading.value)) {
                return
            }
            val shouldContinue = _isVideoMode.value || controller.playWhenReady || _isPlaying.value
            controller.seekToDefaultPosition(index)
            if (shouldContinue) {
                controller.playWhenReady = true
                controller.prepare()
                controller.play()
            }
        }
    }

    /** Build a MediaItem from a track, using yt:// or ytvideo:// protocol for YouTube tracks */
    private fun buildMediaItem(track: Track, forceVideo: Boolean? = null): MediaItem {
        val localPath = findDownloadedFilePath(track.id)
        val isLocal = localPath != null
        val isVid = track.isYouTube && !isLocal && (forceVideo ?: isTrackVideo(track))
        val uri = when {
            localPath != null -> localPath
            track.isYouTube -> if (isVid) "ytvideo://${track.id}" else "yt://${track.id}"
            else -> track.path
        }
        val builder = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri.toUri())
            .setMediaMetadata(MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(track.albumArtUri?.toUri())
                .build())
        return builder.build()
    }

    fun setVideoMode(isVideo: Boolean) {
        // Audio-to-video upgrade is disabled: only explicit video items enter video mode,
        // and DB tracks are never permanently rewritten to ytvideo://.
        val track = _currentTrack.value
        val effectiveVideo = isVideo && isTrackVideo(track)
        val controller = _controller.value
        val stateChanged = _isVideoMode.value != effectiveVideo
        _isVideoMode.value = effectiveVideo
        if (track == null || controller == null) return

        // Only replace media item if switching back to audio or matching an explicit video track
        if (track.isYouTube && !isDownloaded(track.id)) {
            val currentUri = controller.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
            val alreadyMatches = if (effectiveVideo) currentUri.startsWith("ytvideo://") else currentUri.startsWith("yt://")
            if (!alreadyMatches) {
                val currentPosition = controller.currentPosition
                val shouldResume = controller.playWhenReady || _isPlaying.value || effectiveVideo
                val mediaItem = buildMediaItem(track, forceVideo = effectiveVideo)
                val currentIndex = controller.currentMediaItemIndex
                if (currentIndex != androidx.media3.common.C.INDEX_UNSET) {
                    controller.replaceMediaItem(currentIndex, mediaItem)
                    controller.seekTo(currentIndex, currentPosition)
                    controller.prepare()
                    if (shouldResume) {
                        controller.playWhenReady = true
                        controller.play()
                    }
                }
            } else if (stateChanged && !controller.isPlaying) {
                controller.playWhenReady = true
                controller.play()
            }
        }
    }

    fun togglePlayback() {
        val controller = _controller.value ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                controller.prepare()
            }
            controller.play()
        }
    }

    fun updatePaletteColors(dominant: Color, accent: Color) {
        _dominantColor.value = dominant
        _accentColor.value = accent
    }

    private val themePaletteCache = object : LinkedHashMap<String, Pair<Color, Color>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Color, Color>>?): Boolean = size > 24
    }
    private var themePaletteJob: Job? = null

    /**
     * Extracts colors from the album art URI and updates the theme.
     * Uses Coil for image loading and Palette for color extraction, with an in-memory LRU cache.
     */
    private fun updateThemeFromArt(artUri: String) {
        pendingThemeArtUri = artUri
        val needsGlobalDynamicTheme = prefsManager.themeColorSource == com.example.ecodot.data.local.prefs.ThemeColorSource.ALBUM_ART
        if (!needsGlobalDynamicTheme && !_isNowPlayingVisible.value) {
            return
        }

        val cached = synchronized(themePaletteCache) { themePaletteCache[artUri] }
        if (cached != null) {
            if (_dominantColor.value != cached.first) _dominantColor.value = cached.first
            if (_accentColor.value != cached.second) _accentColor.value = cached.second
            return
        }

        themePaletteJob?.cancel()
        themePaletteJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val loader = coil.Coil.imageLoader(getApplication())
                    val request = coil.request.ImageRequest.Builder(getApplication())
                        .data(artUri)
                        .size(128, 128)
                        .allowHardware(false) // Required for Palette
                        .build()

                    val result = loader.execute(request)
                    val bitmap = (result.drawable as? BitmapDrawable)?.bitmap

                    if (bitmap != null && isActive) {
                        val palette = Palette.from(bitmap).generate()
                        val defaultDark = 0xFF191C19.toInt()
                        val dominantRgb = palette.getDarkVibrantColor(0)
                            .takeIf { it != 0 }
                            ?: palette.getVibrantColor(0).takeIf { it != 0 }
                            ?: palette.getDarkMutedColor(0).takeIf { it != 0 }
                            ?: palette.getMutedColor(0).takeIf { it != 0 }
                            ?: palette.getDominantColor(defaultDark)

                        val accentRgb = palette.vibrantSwatch?.rgb
                            ?: palette.lightVibrantSwatch?.rgb
                            ?: palette.darkVibrantSwatch?.rgb
                            ?: palette.getVibrantColor(palette.getMutedColor(0xFF79DA9F.toInt()))

                        val dom = Color(dominantRgb)
                        val acc = Color(accentRgb)
                        synchronized(themePaletteCache) {
                            themePaletteCache[artUri] = dom to acc
                        }

                        withContext(Dispatchers.Main) {
                            if (_dominantColor.value != dom) _dominantColor.value = dom
                            if (_accentColor.value != acc) _accentColor.value = acc
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to extract colors from $artUri", e)
            }
        }
    }

    fun setBlurIntensity(value: Float) {
        _blurIntensity.value = value
    }

    fun toggleCrossfade() {
        setCrossfadeEnabled(!_crossfadeEnabled.value)
    }

    private fun fetchSuggestions(seedTrack: Track) {
        viewModelScope.launch {
            try {
                val related = repository.getYouTubeRelatedTracks(seedTrack.id)
                _suggestedTracks.value = related.take(10)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch suggestions", e)
            }
        }
    }

    fun fetchVideoInfo(videoId: String) {
        if (videoId.isBlank()) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _isVideoInfoLoading.value = true
            if (_videoInfo.value?.videoId != videoId) {
                _videoInfo.value = null
            }
            try {
                val info = repository.fetchVideoInfo(videoId, prefsManager.audioQuality)
                if (info != null || _videoInfo.value?.videoId != videoId) {
                    _videoInfo.value = info
                }
            } catch (e: Exception) {
                Log.e(TAG, "fetchVideoInfo failed", e)
            } finally {
                _isVideoInfoLoading.value = false
            }
        }
    }

    fun updateProfile(
        name: String,
        genres: String,
        avatarUrl: String?,
        isPro: Boolean,
        triggerCloudSync: Boolean = true
    ) {
        viewModelScope.launch {
            val current = userProfile.value ?: UserProfile()
                        val savedAvatarUrl = if (avatarUrl != null && avatarUrl.startsWith("content://")) {
                try {
                    val context = getApplication<Application>()
                    val uri = Uri.parse(avatarUrl)
                    val inputStream = context.contentResolver.openInputStream(uri)
                    if (inputStream != null) {
                        val bytes = inputStream.readBytes()
                        inputStream.close()
                        // Remove old avatar files so storage stays bounded while Coil gets a fresh cache key
                        context.filesDir.listFiles { file ->
                            file.isFile && file.name.startsWith("user_avatar") && file.name.endsWith(".jpg")
                        }?.forEach { old -> runCatching { old.delete() } }
                        val destFile = File(context.filesDir, "user_avatar_${System.currentTimeMillis()}.jpg")
                        destFile.writeBytes(bytes)
                        Uri.fromFile(destFile).toString()
                    } else {
                        avatarUrl
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to save avatar locally", e)
                    avatarUrl
                }
            } else {
                avatarUrl
            }
            repository.updateProfile(current.copy(
                name = name, 
                favoriteGenres = genres,
                avatarUri = savedAvatarUrl,
                isPro = isPro
            ))
            if (triggerCloudSync) {
                val genreList = genres.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(20)
                com.example.ecodot.data.remote.FirebaseBackendManager.syncProfileSettings(
                    favoriteGenres = genreList
                )
                scheduleCloudLibraryUpload()
            }
        }
    }

    fun formatDuration(ms: Long): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format("%02d:%02d", minutes, seconds)
    }


    fun setPlayerStyle(style: com.example.ecodot.data.local.prefs.PlayerStyle) {
        prefsManager.playerStyle = style
        _playerStyle.value = style
    }

    fun applyEqPreset(preset: com.example.ecodot.domain.model.EqPreset) {
        _selectedEqPreset.value = preset.name
        prefsManager.selectedEqPreset = preset.name
        _selectedAutoEqName.value = ""
        _selectedAutoEqSource.value = ""
        prefsManager.selectedAutoEqName = ""
        prefsManager.selectedAutoEqSource = ""
        val bandCount = deviceEqSpec.value.bandCount.coerceAtLeast(preset.bands.size)
        val updated = (0 until bandCount).associateWith { band ->
            val level = preset.bands.getOrElse(band) { 0 }.coerceIn(-1200, 1200)
            sendCustomCommand(EcoDotSessionService.ACTION_SET_EQ_BAND, Bundle().apply {
                putInt("band", band)
                putInt("level", level)
            })
            sendCustomCommand(EcoDotSessionService.ACTION_SET_EQ_Q, Bundle().apply {
                putInt("band", band)
                putDouble("q", 1.41)
            })
            level
        }
        _eqBands.value = updated
        prefsManager.customEqBandsRaw = com.example.ecodot.domain.model.encodeEqBands(updated)
        // Auto-apply gentle safe headroom when boosting positive bands
        val maxPosDb = (updated.values.maxOrNull() ?: 0) / 100f
        if (maxPosDb > 0f) {
            setEqPreampDb((-maxPosDb * 0.7f).coerceIn(-12f, 0f))
        } else {
            setEqPreampDb(0f)
        }
    }

    fun applyAutoEqCurve(curve: com.example.ecodot.playback.AutoEqCurve) {
        if (!_eqEnabled.value) {
            prefsManager.equalizerEnabled = true
            _eqEnabled.value = true
            sendCustomCommand(EcoDotSessionService.ACTION_SET_EQ_ENABLED, Bundle().apply {
                putBoolean("enabled", true)
            })
        }
        _selectedEqPreset.value = "AutoEq"
        prefsManager.selectedEqPreset = "AutoEq"
        _selectedAutoEqName.value = curve.name
        _selectedAutoEqSource.value = curve.source
        prefsManager.selectedAutoEqName = curve.name
        prefsManager.selectedAutoEqSource = curve.source
        val updated = curve.bandsMb.mapIndexed { idx, level ->
            val clamped = level.coerceIn(-1200, 1200)
            val qVal = curve.bandQs.getOrElse(idx) { 1.41 }
            sendCustomCommand(EcoDotSessionService.ACTION_SET_EQ_BAND, Bundle().apply {
                putInt("band", idx)
                putInt("level", clamped)
            })
            sendCustomCommand(EcoDotSessionService.ACTION_SET_EQ_Q, Bundle().apply {
                putInt("band", idx)
                putDouble("q", qVal)
            })
            idx to clamped
        }.toMap()
        _eqBands.value = updated
        prefsManager.customEqBandsRaw = com.example.ecodot.domain.model.encodeEqBands(updated)
        setEqPreampDb(curve.preampDb)
    }

    fun clearAutoEqSelection() {
        _selectedAutoEqName.value = ""
        _selectedAutoEqSource.value = ""
        prefsManager.selectedAutoEqName = ""
        prefsManager.selectedAutoEqSource = ""
    }

    fun setEqPreampDb(db: Float) {
        val clamped = (kotlin.math.round(db * 2f) / 2f).coerceIn(-12f, 12f)
        _eqPreampDb.value = clamped
        prefsManager.eqPreampDb = clamped
        sendCustomCommand(EcoDotSessionService.ACTION_SET_EQ_PREAMP, Bundle().apply {
            putFloat("preampDb", clamped)
        })
    }

    fun setEqBand(band: Int, level: Int, isFromPreset: Boolean = false) {
        if (!isFromPreset && _selectedEqPreset.value != "Custom") {
            _selectedEqPreset.value = "Custom"
            prefsManager.selectedEqPreset = "Custom"
        }
        val clamped = level.coerceIn(-1200, 1200)
        val updated = _eqBands.value.toMutableMap()
        updated[band] = clamped
        _eqBands.value = updated
        prefsManager.customEqBandsRaw = com.example.ecodot.domain.model.encodeEqBands(updated)
        sendCustomCommand(EcoDotSessionService.ACTION_SET_EQ_BAND, Bundle().apply {
            putInt("band", band)
            putInt("level", clamped)
        })
    }

    fun saveCustomEqPreset(rawName: String) {
        val cleanName = rawName.replace("|", "/").trim()
        if (cleanName.isBlank()) return
        val bandCount = deviceEqSpec.value.bandCount
        val bandsList = (0 until bandCount).map { idx -> _eqBands.value[idx] ?: 0 }
        val newPreset = com.example.ecodot.domain.model.EqPreset(
            name = cleanName,
            description = "Custom user preset",
            bands = bandsList,
            isCustom = true
        )
        val updatedPresets = _customEqPresets.value.filterNot {
            it.name.equals(cleanName, ignoreCase = true)
        } + newPreset
        _customEqPresets.value = updatedPresets
        prefsManager.customEqPresetsRaw = com.example.ecodot.domain.model.encodeCustomEqPresets(updatedPresets)
        _selectedEqPreset.value = cleanName
        prefsManager.selectedEqPreset = cleanName
    }

    fun deleteCustomEqPreset(name: String) {
        val updatedPresets = _customEqPresets.value.filterNot { it.name == name }
        _customEqPresets.value = updatedPresets
        prefsManager.customEqPresetsRaw = com.example.ecodot.domain.model.encodeCustomEqPresets(updatedPresets)
        if (_selectedEqPreset.value == name) {
            _selectedEqPreset.value = "Custom"
            prefsManager.selectedEqPreset = "Custom"
        }
    }

    fun resetEqToFlat() {
        val flatPreset = com.example.ecodot.domain.model.DEFAULT_EQ_PRESETS.first()
        applyEqPreset(flatPreset)
        clearAutoEqSelection()
        setEqPreampDb(0f)
        setVirtualizerStrength(0)
        setBassBoostStrength(0)
    }

    fun toggleEq() {
        val newValue = !_eqEnabled.value
        prefsManager.equalizerEnabled = newValue
        _eqEnabled.value = newValue
        sendCustomCommand(EcoDotSessionService.ACTION_SET_EQ_ENABLED, Bundle().apply {
            putBoolean("enabled", newValue)
        })
    }

    fun setVirtualizerStrength(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        prefsManager.virtualizerStrength = clamped
        _virtualizerStrength.value = clamped
        sendCustomCommand(EcoDotSessionService.ACTION_SET_VIRTUALIZER, Bundle().apply {
            putInt("strength", clamped)
        })
    }

    fun setBassBoostStrength(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        prefsManager.bassBoostStrength = clamped
        _bassBoostStrength.value = clamped
        sendCustomCommand(EcoDotSessionService.ACTION_SET_BASS_BOOST, Bundle().apply {
            putInt("strength", clamped)
        })
    }

    private fun sendCustomCommand(action: String, args: Bundle) {
        val controller = _controller.value ?: return
        controller.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), args)
    }

    // ======================== PLAYLIST MANAGEMENT ========================

    fun createPlaylist(name: String, description: String = "") {
        createPlaylistCustom(name, description, null)
    }

    fun createPlaylistCustom(name: String, description: String = "", customJson: String? = null) {
        viewModelScope.launch {
            val id = repository.createPlaylist(name, description)
            if (customJson != null) {
                val playlists = repository.allPlaylists.first()
                val playlist = playlists.find { it.id == id }
                if (playlist != null) {
                    repository.updatePlaylistDetails(playlist, name, description, customJson)
                }
            }
            scheduleCloudLibraryUpload()
        }
    }

    fun createPlaylistAndAddTracks(name: String, tracks: List<Track>) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val id = repository.createPlaylist(cleanName, "")
            val (added, _) = if (tracks.isNotEmpty()) {
                repository.addTracksToPlaylistInOrder(
                    playlistId = id,
                    tracks = tracks,
                    overrideCoverArtUri = tracks.firstOrNull { !it.albumArtUri.isNullOrBlank() }?.albumArtUri,
                    skipExisting = true
                )
            } else {
                Pair(0, 0)
            }
            withContext(Dispatchers.Main) {
                val msg = if (added > 0) {
                    "Created \"$cleanName\" with $added ${if (added == 1) "track" else "tracks"}"
                } else {
                    "Created playlist \"$cleanName\""
                }
                Toast.makeText(getApplication(), msg, Toast.LENGTH_SHORT).show()
            }
            scheduleCloudLibraryUpload()
        }
    }

    fun generateDailyMix(
        name: String,
        mood: String,
        size: Int,
        type: String, // "Local Only", "YouTube", "Mixed"
        style: String = "Pop",
        strategy: String = "Most Listened",
        tags: String = ""
    ) {
        viewModelScope.launch {
            try {
                // 1. Create custom theme JSON based on mood
                val moodPalette = mapOf(
                    "Chill" to ("#FFF857A6" to "#FFFF5858"),
                    "Focus" to ("#FF00C9FF" to "#FF92FE9D"),
                    "Workout" to ("#FFFF007F" to "#FF3F00FF"),
                    "Party" to ("#FF7F00FF" to "#FFE100FF"),
                    "Sleep" to ("#FF0B3C5D" to "#FF328CC1"),
                    "Study" to ("#FF1D2731" to "#FF007A87"),
                    "Upbeat" to ("#FFF9D423" to "#FFFF4E50"),
                    "Romance" to ("#FFFF2658" to "#FF86002A"),
                    "Gaming" to ("#FF00F2FE" to "#FF4FACFE"),
                    "Acoustic" to ("#FFB8A9C9" to "#FF5B92E5")
                )
                val (startHex, endHex) = moodPalette[mood] ?: ("#FF1DB954" to "#FF070708")
                val coverTags = if (moodPalette.containsKey(mood)) listOf("daily", mood.lowercase()) else listOf("daily")
                val theme = com.example.ecodot.util.PlaylistCustomizer.serializeCustomCover(
                    com.example.ecodot.util.CustomCover(startHex, endHex, false, coverTags)
                )

                val playlistId = repository.createPlaylist(name, "Your personalized daily $mood mix using $strategy strategy.")
                val playlists = repository.allPlaylists.first()
                val playlist = playlists.find { it.id == playlistId }
                if (playlist != null) {
                    repository.updatePlaylistDetails(playlist, name, playlist.description, theme)
                }

                // 2. Query tracks according to Curation Strategy
                val localTracks = repository.allTracks.first()
                val baseTracks = when (strategy) {
                    "Most Listened" -> {
                        localTracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
                    }
                    "Recently Played" -> {
                        localTracks.filter { it.lastPlayedAt != null }.sortedByDescending { it.lastPlayedAt }
                    }
                    "Followed Artists" -> {
                        val followed = repository.followedArtists.first().map { it.artistName.lowercase() }
                        localTracks.filter { track -> followed.any { artist -> track.artist.lowercase().contains(artist) } }
                    }
                    "On Repeat" -> {
                        localTracks.filter { it.playCount >= 3 }.sortedByDescending { it.playCount }
                    }
                    "Taste Recommendations" -> {
                        val topGen = topGenre.value.lowercase()
                        if (topGen.isNotBlank() && topGen != "unknown") {
                            localTracks.filter { it.genre?.lowercase()?.contains(topGen) == true }
                        } else {
                            localTracks
                        }
                    }
                    else -> localTracks
                }

                // Combine strategy results with mood keywords and styles
                val keywords = when (mood) {
                    "Chill" -> listOf("chill", "lofi", "lo-fi", "sleep", "relax", "acoustic", "calm", "slow", "ambient", "soft", "jazz", "piano", "soul")
                    "Focus" -> listOf("focus", "study", "beats", "instrumental", "classical", "synthwave", "coding", "ambient", "calm", "relax")
                    "Workout" -> listOf("workout", "gym", "hype", "run", "fast", "energetic", "rock", "rap", "metal", "techno", "upbeat")
                    "Party" -> listOf("party", "dance", "club", "house", "upbeat", "electronic", "electro", "techno", "pop", "hip hop")
                    "Sleep" -> listOf("sleep", "lullaby", "relaxing", "calm", "ambient", "rain", "soft", "peaceful")
                    "Study" -> listOf("study", "piano", "focus", "instrumental", "ambient", "classical")
                    "Upbeat" -> listOf("happy", "sunshine", "upbeat", "energetic", "cheerful", "pop", "dance")
                    "Romance" -> listOf("love", "romantic", "romance", "ballad", "slow", "sweet", "r&b")
                    "Gaming" -> listOf("gaming", "synthwave", "electronic", "cyber", "action", "beat", "hype", "ost")
                    "Acoustic" -> listOf("acoustic", "guitar", "unplugged", "singer", "folk", "indie")
                    else -> emptyList()
                }

                val styleKeywords = when(style.lowercase()) {
                    "rap" -> listOf("rap", "trap", "flow", "bars", "hip hop")
                    "hip hop" -> listOf("hip hop", "hiphop", "rap", "r&b", "beat")
                    "pop" -> listOf("pop", "chart", "hits", "dance")
                    "rock" -> listOf("rock", "metal", "grunge", "indie rock", "guitar")
                    "lofi" -> listOf("lofi", "lo-fi", "relax", "chillhop", "chill")
                    "electronic" -> listOf("electronic", "electro", "edm", "house", "techno")
                    "acoustic" -> listOf("acoustic", "guitar", "singer", "unplugged")
                    "instrumental" -> listOf("instrumental", "beats", "orchestra", "piano")
                    else -> listOf(style.lowercase())
                }

                val allSearchKeywords = keywords + styleKeywords + tags.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }

                val matchedLocal = (if (baseTracks.isEmpty()) localTracks else baseTracks).filter { track ->
                    allSearchKeywords.any { kw ->
                        track.title.contains(kw, ignoreCase = true) ||
                        track.artist.contains(kw, ignoreCase = true) ||
                        track.album.contains(kw, ignoreCase = true) ||
                        (track.genre != null && track.genre.contains(kw, ignoreCase = true))
                    }
                }.shuffled()

                val finalTracks = mutableListOf<Track>()
                if (type == "Local Only") {
                    finalTracks.addAll(matchedLocal.take(size))
                    if (finalTracks.size < size) {
                        val remaining = (if (baseTracks.isEmpty()) localTracks else baseTracks).filter { !finalTracks.contains(it) }.shuffled()
                        finalTracks.addAll(remaining.take(size - finalTracks.size))
                    }
                } else if (type == "YouTube") {
                    val queryBuilder = StringBuilder()
                    if (strategy == "Taste Recommendations" && topGenre.value.isNotBlank()) {
                        queryBuilder.append("${topGenre.value} ")
                    } else if (strategy == "Followed Artists") {
                        val followed = repository.followedArtists.first()
                        if (followed.isNotEmpty()) queryBuilder.append("${followed.shuffled().first().artistName} ")
                    }
                    queryBuilder.append("$style $mood mix")
                    val ytResults = repository.searchYouTube(queryBuilder.toString()).shuffled()
                    finalTracks.addAll(ytResults.take(size))
                } else { // "Mixed"
                    val localTake = size / 2
                    finalTracks.addAll(matchedLocal.take(localTake))
                    
                    val queryBuilder = StringBuilder()
                    if (strategy == "Taste Recommendations" && topGenre.value.isNotBlank()) {
                        queryBuilder.append("${topGenre.value} ")
                    } else if (strategy == "Followed Artists") {
                        val followed = repository.followedArtists.first()
                        if (followed.isNotEmpty()) queryBuilder.append("${followed.shuffled().first().artistName} ")
                    }
                    queryBuilder.append("$style $mood mix")

                    val ytResults = repository.searchYouTube(queryBuilder.toString()).shuffled()
                    finalTracks.addAll(ytResults.take(size - finalTracks.size))

                    if (finalTracks.size < size) {
                        val remaining = (if (baseTracks.isEmpty()) localTracks else baseTracks).filter { !finalTracks.contains(it) }.shuffled()
                        finalTracks.addAll(remaining.take(size - finalTracks.size))
                    }
                }

                finalTracks.distinctBy { it.id }.forEach { track ->
                    repository.addTrackToPlaylist(playlistId, track)
                }
                scheduleCloudLibraryUpload()
            } catch (e: Exception) {
                Log.e("MusicViewModel", "Failed to generate daily mix", e)
            }
        }
    }

    // ======================== LIKED SONGS ========================
    // Single source of truth: DB query driven by currentTrack.
    // Automatically correct when track changes OR when user likes/unlikes.
    val isCurrentTrackLiked: StateFlow<Boolean> = currentTrack
        .flatMapLatest { track ->
            if (track == null) kotlinx.coroutines.flow.flowOf(false)
            else repository.isTrackLiked(track.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val likedTrackIds: StateFlow<Set<String>> = repository.getLikedTrackIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val likedTracks: StateFlow<List<Track>> = repository.allTracks
        .combine(likedTrackIds) { all, ids ->
            all.filter { it.id in ids }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var lastServiceBitrateBps: Int = 0
    private var lastServiceSampleRateHz: Int = 0
    private var lastServiceCodec: String? = null
    private var lastServiceMimeType: String? = null

    private fun normalizeSampleRate(rawHz: Int, serviceHz: Int, resolverHz: Int): Int {
        val preferredFull = serviceHz.takeIf { it >= 44_100 } ?: resolverHz.takeIf { it >= 44_100 }
        return when {
            rawHz in 1..24_000 && preferredFull != null -> preferredFull
            rawHz > 0 -> rawHz
            serviceHz > 0 -> serviceHz
            resolverHz > 0 -> resolverHz
            else -> 0
        }
    }

    private fun publishResolvedTelemetry(
        bitrateBps: Int,
        sampleRateHz: Int,
        codec: String?,
        mimeType: String?,
        itag: String?
    ) {
        val normalizedBps = com.example.ecodot.ui.components.player.PlayerStyleMath.normalizeBitrateBps(bitrateBps)
        _activeStreamTelemetry.value = ActiveStreamTelemetry(
            bitrateBps = normalizedBps,
            sampleRateHz = sampleRateHz,
            codec = codec?.takeIf { it.isNotBlank() },
            mimeType = mimeType?.substringBefore(";")?.trim()?.takeIf { it.isNotBlank() },
            itag = itag?.takeIf { it.isNotBlank() && it != "0" }
        )
        _activeStreamLabel.value =
            com.example.ecodot.ui.components.player.PlayerStyleMath.formatRealTimeAudioDetail(
                bitrateBps = normalizedBps,
                sampleRateHz = sampleRateHz
            )
    }

    private fun applyStreamTelemetryExtras(extras: Bundle) {
        val bps = com.example.ecodot.ui.components.player.PlayerStyleMath.normalizeBitrateBps(
            extras.getInt(EcoDotSessionService.EXTRA_STREAM_BITRATE_BPS, 0)
        )
        val hz = extras.getInt(EcoDotSessionService.EXTRA_STREAM_SAMPLE_RATE_HZ, 0)
        val mime = extras.getString(EcoDotSessionService.EXTRA_STREAM_MIME_TYPE)?.takeIf { it.isNotBlank() }
        val codec = extras.getString(EcoDotSessionService.EXTRA_STREAM_CODECS)?.takeIf { it.isNotBlank() }
        if (bps > 0) lastServiceBitrateBps = bps
        if (hz > 0) lastServiceSampleRateHz = hz
        if (mime != null) lastServiceMimeType = mime
        if (codec != null) lastServiceCodec = codec
        updateStreamLabelFromResolvedValues()
    }

    private fun updateStreamLabelFromTracks(tracks: androidx.media3.common.Tracks) {
        val selectedAudioFormat = tracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            ?.let { group ->
                (0 until group.length)
                    .firstOrNull { idx -> group.isTrackSelected(idx) }
                    ?.let { idx -> group.getTrackFormat(idx) }
            }
        val track = _currentTrack.value
        val resolverMeta = track?.id?.let {
            com.example.ecodot.data.remote.YouTubeStreamResolver.resolvedAudioTelemetry[it]
        }
        val rawBps = selectedAudioFormat?.bitrate?.takeIf { it > 0 }
            ?: selectedAudioFormat?.averageBitrate?.takeIf { it > 0 }
            ?: lastServiceBitrateBps.takeIf { it > 0 }
            ?: resolverMeta?.bitrateBps
            ?: 0
        val bps = com.example.ecodot.ui.components.player.PlayerStyleMath.normalizeBitrateBps(rawBps)
        val hz = normalizeSampleRate(
            rawHz = selectedAudioFormat?.sampleRate ?: 0,
            serviceHz = lastServiceSampleRateHz,
            resolverHz = resolverMeta?.sampleRateHz ?: 0
        )
        val codec = selectedAudioFormat?.codecs?.takeIf { it.isNotBlank() }
            ?: lastServiceCodec
            ?: resolverMeta?.codec
        val mime = selectedAudioFormat?.sampleMimeType?.takeIf { it.isNotBlank() }
            ?: lastServiceMimeType
            ?: resolverMeta?.mimeType
        if (bps > 0) lastServiceBitrateBps = bps
        if (hz > 0) lastServiceSampleRateHz = hz
        if (codec != null) lastServiceCodec = codec
        if (mime != null) lastServiceMimeType = mime
        publishResolvedTelemetry(
            bitrateBps = bps,
            sampleRateHz = hz,
            codec = codec,
            mimeType = mime,
            itag = resolverMeta?.itag?.takeIf { it > 0 }?.toString()
        )
    }

    private fun updateStreamLabelFromResolvedValues() {
        val track = _currentTrack.value
        val resolverMeta = track?.id?.let {
            com.example.ecodot.data.remote.YouTubeStreamResolver.resolvedAudioTelemetry[it]
        }
        val bps = com.example.ecodot.ui.components.player.PlayerStyleMath.normalizeBitrateBps(
            lastServiceBitrateBps.takeIf { it > 0 } ?: resolverMeta?.bitrateBps ?: 0
        )
        val hz = normalizeSampleRate(
            rawHz = lastServiceSampleRateHz,
            serviceHz = lastServiceSampleRateHz,
            resolverHz = resolverMeta?.sampleRateHz ?: 0
        )
        publishResolvedTelemetry(
            bitrateBps = bps,
            sampleRateHz = hz,
            codec = lastServiceCodec ?: resolverMeta?.codec,
            mimeType = lastServiceMimeType ?: resolverMeta?.mimeType,
            itag = resolverMeta?.itag?.takeIf { it > 0 }?.toString()
        )
    }

    /**
     * Likes or unlikes the current track.
     * Only writes to DB — isCurrentTrackLiked updates itself reactively.
     */
    fun likeCurrentTrack() {
        val track = _currentTrack.value ?: return
        toggleTrackLike(track)
    }

    fun toggleTrackLike(track: Track) {
        viewModelScope.launch {
            repository.toggleTrackLike(track)
            scheduleCloudLibraryUpload()
        }
    }

    suspend fun getPlaylistByName(name: String): com.example.ecodot.data.local.entities.Playlist? {
        return repository.getPlaylistByName(name)
    }

    fun deletePlaylist(playlist: com.example.ecodot.data.local.entities.Playlist) {
        viewModelScope.launch {
            repository.deletePlaylist(playlist)
            scheduleCloudLibraryUpload()
        }
    }

    fun renamePlaylist(playlist: com.example.ecodot.data.local.entities.Playlist, newName: String) {
        viewModelScope.launch {
            repository.renamePlaylist(playlist, newName)
            scheduleCloudLibraryUpload()
        }
    }

    fun updatePlaylistDetails(playlist: com.example.ecodot.data.local.entities.Playlist, name: String, description: String, coverArtUri: String?) {
        viewModelScope.launch {
            repository.updatePlaylistDetails(playlist, name, description, coverArtUri)
            scheduleCloudLibraryUpload()
        }
    }

    fun getPlaylistByIdFlow(playlistId: Long): kotlinx.coroutines.flow.Flow<com.example.ecodot.data.local.entities.Playlist?> {
        return repository.getPlaylistByIdFlow(playlistId)
    }

    fun reorderTrackInPlaylist(playlistId: Long, currentTrackIds: List<String>, fromIndex: Int, toIndex: Int) {
        val list = currentTrackIds.toMutableList()
        if (fromIndex in list.indices && toIndex in list.indices) {
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            viewModelScope.launch(Dispatchers.IO) {
                repository.reorderTracks(playlistId, list)
                scheduleCloudLibraryUpload()
            }
        }
    }

    fun savePlaylistTrackOrder(playlistId: Long, trackIds: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.reorderTracks(playlistId, trackIds)
            scheduleCloudLibraryUpload()
        }
    }

    fun updatePlaylistFolder(playlist: com.example.ecodot.data.local.entities.Playlist, folderName: String?) {
        viewModelScope.launch {
            repository.updatePlaylistFolder(playlist, folderName)
            scheduleCloudLibraryUpload()
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track)
            scheduleCloudLibraryUpload()
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
            scheduleCloudLibraryUpload()
        }
    }

    fun loadPlaylist(playlist: com.example.ecodot.data.local.entities.Playlist) {
        _activePlaylist.value = playlist
        activePlaylistJob?.cancel()
        activePlaylistJob = viewModelScope.launch {
            repository.getTracksInPlaylist(playlist.id).collect { tracks ->
                _activePlaylistTracks.value = tracks
            }
        }
    }

    /**
     * Replaces the current queue with a new list of tracks and starts playing from the specified index.
     */
    fun playTracks(tracks: List<Track>, startIndex: Int = 0, isVideo: Boolean = false) {
        if (tracks.isEmpty()) return
        playQueue(
            tracks = tracks,
            startIndex = startIndex.coerceIn(tracks.indices),
            isVideo = isVideo,
            preservePlaybackSource = true
        )
    }

    fun playPlaylist(playlist: com.example.ecodot.data.local.entities.Playlist) {
        viewModelScope.launch {
            val tracks = repository.getTracksInPlaylist(playlist.id).first()
            if (tracks.isNotEmpty()) {
                _playbackSource.value = playlist.name
                playTracks(tracks)
            } else {
                Toast.makeText(getApplication(), "Playlist is empty", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun shufflePlaylist(playlist: com.example.ecodot.data.local.entities.Playlist) {
        viewModelScope.launch {
            val tracks = repository.getTracksInPlaylist(playlist.id).first()
            if (tracks.isNotEmpty()) {
                _playbackSource.value = playlist.name
                val shuffledTracks = tracks.shuffled()
                // Shuffle ONLY this playlist's queue — never turn on ExoPlayer's global shuffle mode.
                playQueue(
                    tracks = shuffledTracks,
                    startIndex = 0,
                    preservePlaybackSource = true,
                    isShuffledQueue = true,
                    originalOrder = tracks
                )
            }
        }
    }

    fun addPlaylistToQueue(playlist: com.example.ecodot.data.local.entities.Playlist) {
        viewModelScope.launch {
            val tracks = repository.getTracksInPlaylist(playlist.id).first()
            if (tracks.isNotEmpty()) {
                addTracksToQueue(tracks)
            }
        }
    }

    private val playlistTrackFlowsCache = java.util.concurrent.ConcurrentHashMap<Long, StateFlow<List<Track>>>()

    fun getTracksInPlaylistFlow(playlistId: Long): StateFlow<List<Track>> {
        return playlistTrackFlowsCache.getOrPut(playlistId) {
            repository.getTracksInPlaylist(playlistId)
                .distinctUntilChanged()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), emptyList())
        }
    }

    fun getPlaylistsForTrackFlow(trackId: String) = repository.getPlaylistsContainingTrack(trackId)
    fun isTrackLiked(trackId: String) = repository.isTrackLiked(trackId)

    val userPrefs: com.example.ecodot.data.local.prefs.UserPreferencesManager
        get() = prefsManager
    private val _pinnedPlaylistIds = MutableStateFlow(userPrefs.pinnedPlaylistIds)
    val pinnedPlaylistIds: StateFlow<Set<String>> = _pinnedPlaylistIds.asStateFlow()

    fun isPlaylistPinned(playlistId: Long): Boolean {
        return userPrefs.isPlaylistPinned(playlistId)
    }

    fun togglePinPlaylist(playlistId: Long): Boolean {
        val pinned = userPrefs.togglePinPlaylist(playlistId)
        _pinnedPlaylistIds.value = userPrefs.pinnedPlaylistIds
        return pinned
    }

    fun playPlaylistNext(playlist: com.example.ecodot.data.local.entities.Playlist) {
        viewModelScope.launch {
            val tracks = repository.getTracksInPlaylist(playlist.id).first()
            if (tracks.isNotEmpty()) {
                tracks.reversed().forEach { playNext(it) }
                Toast.makeText(getApplication(), "Playing \"${playlist.name}\" next", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun setTrackAsRingtone(
        track: Track,
        startOffsetMs: Long,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            
            // 1. Check WRITE_SETTINGS permission
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (!android.provider.Settings.System.canWrite(context)) {
                    withContext(Dispatchers.Main) {
                        onResult(false, "PERMISSION_REQUIRED")
                    }
                    return@launch
                }
            }

            try {
                // 2. Locate local track file (downloads only)
                val localFile = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "${track.id}.m4a")
                if (!localFile.exists()) {
                    withContext(Dispatchers.Main) {
                        onResult(false, "Track must be downloaded first to set as ringtone.")
                    }
                    return@launch
                }

                // 3. Create temp output file for the clip
                val cacheDir = context.cacheDir
                val clippedTempFile = File(cacheDir, "temp_ringtone_${track.id}.m4a")
                if (clippedTempFile.exists()) clippedTempFile.delete()

                // 4. Perform clipping using MediaExtractor and MediaMuxer
                clipAudio(localFile, clippedTempFile, startOffsetMs, 30_000L)

                // 5. Insert into MediaStore and set as Ringtone
                val resolver = context.contentResolver
                val ringtoneCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }

                // Delete previous ringtone entry if exists to avoid duplication
                try {
                    resolver.delete(
                        ringtoneCollection,
                        "${MediaStore.Audio.Media.DISPLAY_NAME} = ?",
                        arrayOf("EcoDot_${track.id}.m4a")
                    )
                } catch (e: Exception) {
                    // Ignore
                }

                val contentValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, "EcoDot_${track.id}.m4a")
                    put(MediaStore.Audio.Media.TITLE, "EcoDot: ${track.title} (Clip)")
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                    put(MediaStore.Audio.Media.IS_RINGTONE, true)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
                    }
                }

                val uri = resolver.insert(ringtoneCollection, contentValues)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { outputStream ->
                        clippedTempFile.inputStream().use { inputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }

                    // Set as actual ringtone
                    android.media.RingtoneManager.setActualDefaultRingtoneUri(
                        context,
                        android.media.RingtoneManager.TYPE_RINGTONE,
                        uri
                    )

                    clippedTempFile.delete()
                    withContext(Dispatchers.Main) {
                        onResult(true, "Ringtone successfully set!")
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        onResult(false, "Failed to insert ringtone into database.")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to set ringtone", e)
                withContext(Dispatchers.Main) {
                    onResult(false, "Error: ${e.message}")
                }
            }
        }
    }

    private fun clipAudio(inputFile: File, outputFile: File, startMs: Long, durationMs: Long) {
        val extractor = android.media.MediaExtractor()
        extractor.setDataSource(inputFile.absolutePath)
        
        val trackIndex = 0
        extractor.selectTrack(trackIndex)
        val format = extractor.getTrackFormat(trackIndex)
        
        val muxer = android.media.MediaMuxer(outputFile.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val muxerTrackIndex = muxer.addTrack(format)
        muxer.start()
        
        val bufferSize = if (format.containsKey(android.media.MediaFormat.KEY_MAX_INPUT_SIZE)) {
            format.getInteger(android.media.MediaFormat.KEY_MAX_INPUT_SIZE)
        } else {
            1024 * 1024
        }
        val dstBuf = java.nio.ByteBuffer.allocate(bufferSize)
        val bufferInfo = android.media.MediaCodec.BufferInfo()
        
        extractor.seekTo(startMs * 1000L, android.media.MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        val endUs = (startMs + durationMs) * 1000L
        
        while (true) {
            bufferInfo.offset = 0
            bufferInfo.size = extractor.readSampleData(dstBuf, 0)
            if (bufferInfo.size < 0) {
                break
            }
            bufferInfo.presentationTimeUs = extractor.sampleTime
            if (bufferInfo.presentationTimeUs > endUs) {
                break
            }
            val sampleFlags = extractor.sampleFlags
            bufferInfo.flags = if (sampleFlags.and(android.media.MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME
            } else {
                0
            }
            muxer.writeSampleData(muxerTrackIndex, dstBuf, bufferInfo)
            extractor.advance()
        }
        
        muxer.stop()
        muxer.release()
        extractor.release()
    }

    fun saveAlbum(
        tracks: List<Track>,
        albumId: String? = null,
        title: String? = null,
        artist: String? = null,
        artUri: String? = null
    ) {
        val firstTrack = tracks.firstOrNull()
        val resolvedTitle = title?.trim()?.takeIf { it.isNotBlank() }
            ?: firstTrack?.album?.trim()?.takeIf { it.isNotBlank() }
            ?: ""
        val resolvedId = albumId?.trim()?.takeIf { it.isNotBlank() }
            ?: firstTrack?.albumId?.trim()?.takeIf { it.isNotBlank() }
            ?: resolvedTitle
        if (resolvedId.isBlank() && tracks.isEmpty()) {
            Toast.makeText(getApplication(), "No album data available to save", Toast.LENGTH_SHORT).show()
            return
        }
        val resolvedArtist = artist?.trim()?.takeIf { it.isNotBlank() }
            ?: firstTrack?.artist?.takeIf { it.isNotBlank() }
            ?: "Various Artists"
        val resolvedArt = artUri?.takeIf { it.isNotBlank() }
            ?: tracks.firstOrNull { !it.albumArtUri.isNullOrBlank() }?.albumArtUri

        val entry = Album(
            id = resolvedId,
            title = resolvedTitle.ifBlank { resolvedId },
            artist = resolvedArtist,
            artUri = resolvedArt,
            tracks = tracks
        )
        val updated = _savedAlbums.value.filterNot { existing ->
            (!existing.id.isNullOrBlank() && existing.id.equals(resolvedId, ignoreCase = true)) ||
                existing.title.equals(entry.title, ignoreCase = true)
        } + entry
        _savedAlbums.value = updated
        persistSavedAlbumsToPrefs(updated)

        viewModelScope.launch {
            try {
                if (tracks.isNotEmpty()) {
                    repository.saveTracks(tracks)
                }
                scheduleCloudLibraryUpload()
            } catch (e: Exception) {
                Log.e("MusicViewModel", "Failed to save album", e)
            }
        }
    }

    fun unsaveAlbum(
        tracks: List<Track>,
        albumId: String? = null,
        title: String? = null
    ) {
        val firstTrack = tracks.firstOrNull()
        val resolvedTitle = title?.trim()?.takeIf { it.isNotBlank() }
            ?: firstTrack?.album?.trim()?.takeIf { it.isNotBlank() }
        val resolvedId = albumId?.trim()?.takeIf { it.isNotBlank() }
            ?: firstTrack?.albumId?.trim()?.takeIf { it.isNotBlank() }

        val updated = _savedAlbums.value.filterNot { existing ->
            val idMatch = !resolvedId.isNullOrBlank() && existing.id.equals(resolvedId, ignoreCase = true)
            val titleMatch = !resolvedTitle.isNullOrBlank() && existing.title.equals(resolvedTitle, ignoreCase = true)
            idMatch || titleMatch
        }
        _savedAlbums.value = updated
        persistSavedAlbumsToPrefs(updated)
        scheduleCloudLibraryUpload()
    }

    override fun onCleared() {
        presenceHeartbeatJob?.cancel()
        detachRealtimeJam()
        cloudSyncDebounceJob?.cancel()
        sleepTimerPrefsListener?.let { listener ->
            getApplication<Application>()
                .getSharedPreferences("sleep_timer_prefs", Context.MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(listener)
        }
        sleepTimerPrefsListener = null
        persistQueueSnapshotToPrefs(
            queue = _playbackQueue.value,
            index = _currentQueueIndex.value,
            positionMs = _controller.value?.currentPosition ?: _position.value
        )
        super.onCleared()
        controllerFuture?.let {
            MediaController.releaseFuture(it)
        }
    }
}

sealed interface InstantSearchItem {
    data class ArtistMatch(val id: String, val name: String, val thumbnailUrl: String?) : InstantSearchItem
    data class SongMatch(val track: Track) : InstantSearchItem
    data class AlbumMatch(val id: String?, val title: String, val artist: String, val artUri: String?) : InstantSearchItem
    data class PlaylistMatch(val id: String, val title: String, val subtitle: String, val thumbnailUrl: String?) : InstantSearchItem
}

data class SpotifyImportUiState(
    val lastInputUrl: String = "",
    val collections: List<com.example.ecodot.data.importer.SpotifyCollectionSource> = emptyList(),
    val selectedCollectionIndex: Int = 0,
    val matchedItems: List<com.example.ecodot.data.importer.MatchedSpotifyItem> = emptyList(),
    val isLoadingSource: Boolean = false,
    val isMatching: Boolean = false,
    val matchedCompletedCount: Int = 0,
    val errorMessage: String? = null,
    val destination: com.example.ecodot.data.importer.SpotifyImportDestination =
        com.example.ecodot.data.importer.SpotifyImportDestination.NEW_PLAYLIST,
    val customPlaylistName: String = "",
    val selectedExistingPlaylistId: Long? = null,
    val downloadAfterImport: Boolean = false,
    val skipDuplicates: Boolean = true,
    val destinationExistingTrackIds: Set<String> = emptySet(),
    val isSavingImport: Boolean = false,
    val importDoneMessage: String? = null,
    val lastImportedTracks: List<Track> = emptyList(),
    val lastSavedPlaylistId: Long? = null,
    val lastSavedPlaylistName: String? = null
)


