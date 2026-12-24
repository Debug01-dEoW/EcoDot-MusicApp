package com.example.ecodot.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.rememberLazyListState
import com.example.ecodot.data.backup.RestoreMode
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.FollowedArtist
import com.example.ecodot.data.local.entities.Playlist
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.components.*
import com.example.ecodot.ui.theme.*
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import com.example.ecodot.ui.viewmodel.MusicViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    viewModel: MusicViewModel,
    navController: NavController,
    onEqualizerClick: () -> Unit = {},
    onWatchVideo: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ── Active Filter Chip ──────────────────────────────────────────────
    // Matches SimpMusic's exact filter categories:
    val filterTabs = remember {
        listOf(
            "Your library",
            "Saved Albums",
            "Your Local Playlists",
            "Favorite Playlists",
            "Downloaded Playlists"
        )
    }
    var selectedFilter by remember { mutableStateOf("Your library") }

    // ── Data from ViewModel ─────────────────────────────────────────────
    val allPlaylists by viewModel.allPlaylists.collectAsState()
    val downloadedTracks by viewModel.downloadedTracks.collectAsState()
    val downloadedTrackIds by viewModel.downloadedTrackIds.collectAsState()
    val likedTrackIds by viewModel.likedTrackIds.collectAsState()
    val followedArtists by viewModel.followedArtists.collectAsState()
    val savedAlbums by viewModel.allAlbums.collectAsState()
    val mostPlayed by viewModel.mostPlayed.collectAsState()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsState()
    val allTracks by viewModel.tracks.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val isVideoMode by viewModel.isVideoMode.collectAsState()
    val sleepTimerRemaining by viewModel.sleepTimerRemaining.collectAsState()
    val playerStyle by viewModel.playerStyle.collectAsState()
    val downloadProgressMap by viewModel.downloadProgress.collectAsState()
    val pinnedPlaylistIds by viewModel.pinnedPlaylistIds.collectAsState()
    val cachedTracks by viewModel.cachedTracks.collectAsState()
    val cachedTrackIds by viewModel.cachedTrackIds.collectAsState()

    // Liked Songs playlist resolution
    val likedPlaylist = allPlaylists.find { it.name == "Liked Songs" }
    val likedTracksFlow = remember(likedPlaylist?.id) {
        if (likedPlaylist != null) viewModel.getTracksInPlaylistFlow(likedPlaylist.id)
        else kotlinx.coroutines.flow.flowOf(emptyList())
    }
    val likedTracks by likedTracksFlow.collectAsState(initial = emptyList())
    val likedCount = likedTracks.size

    // Downloads playlist resolution
    val downloadsPlaylist = allPlaylists.find { it.name == "Downloads" }

    // User's custom playlists (excluding system ones)
    val userPlaylists = remember(allPlaylists, pinnedPlaylistIds) {
        val filtered = allPlaylists.filter { it.name != "Liked Songs" && it.name != "Downloads" }
        filtered.sortedByDescending { pinnedPlaylistIds.contains(it.id.toString()) }
    }

    // Favorite / Pinned playlists
    val favoritePlaylists = remember(userPlaylists, pinnedPlaylistIds) {
        userPlaylists.filter { pinnedPlaylistIds.contains(it.id.toString()) }
    }

    // Downloaded playlists
    val downloadedPlaylists = remember(allPlaylists, downloadedTracks) {
        allPlaylists.filter { it.name == "Downloads" || it.id in downloadedTracks.mapNotNull { t -> t.albumId?.toLongOrNull() } }
    }

    // Recently added songs list for "Your library"
    val recentlyAddedSongs = remember(recentlyPlayed, allTracks) {
        val base = if (recentlyPlayed.isNotEmpty()) recentlyPlayed else allTracks
        base.distinctBy { it.id }.take(35)
    }

    // ── Navigation & Sheet Overlays ──────────────────────────────────────
    var openPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var showCachedSongsScreen by remember { mutableStateOf(false) }
    var showMostPlayedScreen by remember { mutableStateOf(false) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showListenTogetherSheet by remember { mutableStateOf(false) }
    var playlistForOptions by remember { mutableStateOf<Pair<Playlist, List<Track>>?>(null) }
    var playlistToEdit by remember { mutableStateOf<Playlist?>(null) }
    var trackForOptions by remember { mutableStateOf<Track?>(null) }
    var trackForAddToPlaylist by remember { mutableStateOf<Track?>(null) }
    var ringtoneClipperTrack by remember { mutableStateOf<Track?>(null) }
    var showPlayerStyleSheet by remember { mutableStateOf(false) }

    // Open newly imported/targeted playlist automatically when requested (e.g. from Spotify Importer)
    val pendingOpenPlaylistId by viewModel.pendingOpenPlaylistId.collectAsState()
    LaunchedEffect(pendingOpenPlaylistId, allPlaylists) {
        val targetId = pendingOpenPlaylistId ?: return@LaunchedEffect
        val matchedPlaylist = allPlaylists.find { it.id == targetId }
        if (matchedPlaylist != null) {
            openPlaylist = matchedPlaylist
            viewModel.consumePendingOpenPlaylistId()
        }
    }

    // Listen for bottom-bar tab reset when user taps "Library" while already on Library
    LaunchedEffect(Unit) {
        viewModel.libraryResetEvent.collect {
            if (openPlaylist != null) {
                openPlaylist = null
            } else if (showCachedSongsScreen) {
                showCachedSongsScreen = false
            } else if (showMostPlayedScreen) {
                showMostPlayedScreen = false
            } else {
                selectedFilter = "Your library"
            }
        }
    }

    // Intercept back navigation hierarchically for sheets, dialogs, and detail screen
    BackHandler(
        enabled = openPlaylist != null || showCachedSongsScreen || showMostPlayedScreen || showCreateSheet || showListenTogetherSheet ||
                  playlistForOptions != null || playlistToEdit != null ||
                  trackForOptions != null || trackForAddToPlaylist != null
    ) {
        when {
            showListenTogetherSheet -> showListenTogetherSheet = false
            showCreateSheet -> showCreateSheet = false
            playlistToEdit != null -> playlistToEdit = null
            playlistForOptions != null -> playlistForOptions = null
            trackForAddToPlaylist != null -> trackForAddToPlaylist = null
            trackForOptions != null -> trackForOptions = null
            showCachedSongsScreen -> showCachedSongsScreen = false
            showMostPlayedScreen -> showMostPlayedScreen = false
            openPlaylist != null -> openPlaylist = null
        }
    }

    // ── Cached Songs Screen Overlay ─────────────────────────────────────
    if (showCachedSongsScreen) {
        CachedSongsScreen(
            tracks = cachedTracks,
            viewModel = viewModel,
            onBack = { showCachedSongsScreen = false },
            onOptionsClick = { trackForOptions = it },
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    // ── Detail Screen Overlay ───────────────────────────────────────────
    openPlaylist?.let { playlist ->
        PlaylistDetailScreen(
            playlist = playlist,
            viewModel = viewModel,
            onBack = { openPlaylist = null },
            modifier = Modifier.fillMaxSize(),
            onGoToAlbum = { track ->
                openPlaylist = null
                if (track.album.isNotBlank() && !track.albumId.isNullOrEmpty()) {
                    navController.navigate("album/${track.albumId}")
                } else if (track.album.isNotBlank()) {
                    viewModel.performSearch(track.album)
                    navController.navigate("search")
                }
            },
            onGoToArtist = { track ->
                openPlaylist = null
                if (!track.artistId.isNullOrEmpty()) {
                    navController.navigate("artist/${track.artistId}")
                } else if (track.artist.isNotBlank()) {
                    viewModel.performSearch(track.artist)
                    navController.navigate("search")
                }
            },
            onEqualizerClick = onEqualizerClick,
            onWatchVideo = { onWatchVideo() }
        )
        return
    }

    // ── Create Playlist Bottom Sheet ────────────────────────────────────
    if (showCreateSheet) {
        CreatePlaylistBottomSheet(
            onDismiss = { showCreateSheet = false },
            onCreate = { name, description, customCoverJson ->
                viewModel.createPlaylistCustom(name, description, customCoverJson)
                Toast.makeText(context, "Created playlist \"$name\"", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // ── Edit Playlist Bottom Sheet ──────────────────────────────────────
    playlistToEdit?.let { playlist ->
        EditPlaylistBottomSheet(
            playlist = playlist,
            onDismiss = { playlistToEdit = null },
            onSave = { newName, newDesc, newCoverJson ->
                viewModel.updatePlaylistDetails(playlist, newName, newDesc, newCoverJson)
                Toast.makeText(context, "Playlist updated", Toast.LENGTH_SHORT).show()
                playlistToEdit = null
            }
        )
    }

    // ── Playlist Contextual Options Bottom Sheet ────────────────────────
    playlistForOptions?.let { (playlist, tracks) ->
        val isPinned = pinnedPlaylistIds.contains(playlist.id.toString())
        LibraryPlaylistOptionsBottomSheet(
            playlist = playlist,
            tracks = tracks,
            isPinned = isPinned,
            onDismiss = { playlistForOptions = null },
            onPlay = { viewModel.playPlaylist(playlist) },
            onPlayNext = { viewModel.playPlaylistNext(playlist) },
            onAddToQueue = { viewModel.addPlaylistToQueue(playlist) },
            onTogglePin = {
                val pinned = viewModel.togglePinPlaylist(playlist.id)
                Toast.makeText(context, if (pinned) "Pinned to top" else "Unpinned", Toast.LENGTH_SHORT).show()
            },
            onEdit = {
                playlistToEdit = playlist
            },
            onDelete = {
                viewModel.deletePlaylist(playlist)
                Toast.makeText(context, "Deleted \"${playlist.name}\"", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // ── Track Options Bottom Sheet ──────────────────────────────────────
    trackForOptions?.let { track ->
        val isDownloaded = track.id in downloadedTrackIds
        val downloadProgress = downloadProgressMap[track.id]
        val isLiked = track.id in likedTrackIds
        val isActiveTrack = currentTrack?.id == track.id
        val trackInVideoMode = isActiveTrack && (isVideoMode || viewModel.isTrackVideo(track))
        val isInQueue = viewModel.playbackQueue.collectAsState().value.any { it.id == track.id }

        TrackOptionsBottomSheet(
            track = track,
            onDismiss = { trackForOptions = null },
            onPlayNow = { viewModel.playTrack(track) },
            onPlayNext = { viewModel.playNext(track) },
            onAddToQueue = { viewModel.addToQueue(track) },
            onRemoveFromQueue = if (isInQueue) { { viewModel.removeTrackFromQueue(track) } } else null,
            onGoToAlbum = {
                trackForOptions = null
                if (track.album.isNotBlank() && !track.albumId.isNullOrEmpty()) {
                    navController.navigate("album/${track.albumId}")
                } else if (track.album.isNotBlank()) {
                    viewModel.performSearch(track.album)
                    navController.navigate("search")
                }
            },
            onGoToArtist = {
                trackForOptions = null
                if (!track.artistId.isNullOrEmpty()) {
                    navController.navigate("artist/${track.artistId}")
                } else if (track.artist.isNotBlank()) {
                    viewModel.performSearch(track.artist)
                    navController.navigate("search")
                }
            },
            isDownloaded = isDownloaded,
            downloadProgress = downloadProgress,
            onDownload = { viewModel.downloadTrack(track) },
            onDeleteDownload = { viewModel.deleteDownload(track) },
            isLiked = isLiked,
            onLikeToggle = { viewModel.toggleTrackLike(track) },
            onAddToPlaylist = {
                trackForOptions = null
                trackForAddToPlaylist = track
            },
            onSetSleepTimer = { viewModel.setSleepTimer(it) },
            onSetSleepTimerAtEndOfTrack = { viewModel.setSleepTimerAtEndOfTrack() },
            onCancelSleepTimer = { viewModel.cancelSleepTimer() },
            sleepTimerRemaining = sleepTimerRemaining,
            isVideoMode = trackInVideoMode,
            onSwitchPlayerStyle = { showPlayerStyleSheet = true },
            onEqualizerClick = onEqualizerClick,
            onSetAsRingtone = { ringtoneClipperTrack = track }
        )
    }

    ringtoneClipperTrack?.let { track ->
        com.example.ecodot.ui.components.RingtoneClipperBottomSheet(
            track = track,
            viewModel = viewModel,
            onDismiss = { ringtoneClipperTrack = null }
        )
    }

    val tokens = LocalEcoDotThemeTokens.current
    if (showPlayerStyleSheet) {
        com.example.ecodot.ui.components.player.PlayerStyleBottomSheet(
            currentStyle = playerStyle,
            accentColor = tokens.accent,
            onStyleSelected = { viewModel.setPlayerStyle(it) },
            onDismiss = { showPlayerStyleSheet = false }
        )
    }

    // ── Add To Playlist Bottom Sheet ────────────────────────────────────
    trackForAddToPlaylist?.let { track ->
        AddToPlaylistBottomSheet(
            track = track,
            viewModel = viewModel,
            onDismiss = { trackForAddToPlaylist = null }
        )
    }

    // ── Listen Together Bottom Sheet ────────────────────────────────────
    if (showListenTogetherSheet) {
        ModalBottomSheet(
            onDismissRequest = { showListenTogetherSheet = false },
            containerColor = tokens.surface,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(vertical = 12.dp)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(tokens.borderStrong)
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(tokens.accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        SimpIcons.Groups,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Listen Together",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Stream and discover songs together with friends in real-time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.borderSubtle, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "ROOM CODE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = tokens.textMuted,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = "ECO-8821",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                    }
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Room Code", "ECO-8821")
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "Room code copied!", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Copy", color = tokens.onAccent, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        Toast.makeText(context, "Session started! Share the room code to invite.", Toast.LENGTH_SHORT).show()
                        showListenTogetherSheet = false
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Start Host Session", color = tokens.onAccent, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }
        }
    }

    // ── Main Screen Surface ─────────────────────────────────────────────
    val bottomPad = LocalBottomContentPadding.current
    val isCompactHeight = LocalWindowInfo.current.isCompactHeight

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        if (showMostPlayedScreen) {
            MostPlayedScreen(
                viewModel = viewModel,
                onBack = { showMostPlayedScreen = false },
                onOptionsClick = { trackForOptions = it },
                onArtistClick = { artist ->
                    showMostPlayedScreen = false
                    if (!artist.artistId.isNullOrBlank()) {
                        navController.navigate("artist/${artist.artistId}")
                    } else {
                        viewModel.performSearch(artist.name)
                        navController.navigate("search")
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
        val liquidGlassEnabled = LocalLiquidGlassEnabled.current
        val libraryChipLayer = rememberLayerBackdrop()
        val libraryChipBackdrop: com.kyant.backdrop.Backdrop? = if (liquidGlassEnabled) libraryChipLayer else null
        val libraryHeaderHazeState = remember { HazeState() }
        val density = LocalDensity.current
        var topHeaderHeightPx by remember { mutableIntStateOf(0) }
        val topHeaderHeight = with(density) { topHeaderHeightPx.toDp() }.coerceAtLeast(
            if (isCompactHeight) 96.dp else 112.dp
        )

        val libraryListState = rememberLazyListState()
        val savedAlbumsGridState = rememberLazyGridState()
        val localPlaylistsGridState = rememberLazyGridState()
        val favPlaylistsGridState = rememberLazyGridState()
        val downloadedPlaylistsGridState = rememberLazyGridState()

        val isLibraryScrolled by remember(selectedFilter) {
            derivedStateOf {
                when (selectedFilter) {
                    "Your library" -> libraryListState.firstVisibleItemIndex > 0 || libraryListState.firstVisibleItemScrollOffset > 10
                    "Saved Albums" -> savedAlbumsGridState.firstVisibleItemIndex > 0 || savedAlbumsGridState.firstVisibleItemScrollOffset > 10
                    "Your Local Playlists" -> localPlaylistsGridState.firstVisibleItemIndex > 0 || localPlaylistsGridState.firstVisibleItemScrollOffset > 10
                    "Favorite Playlists" -> favPlaylistsGridState.firstVisibleItemIndex > 0 || favPlaylistsGridState.firstVisibleItemScrollOffset > 10
                    "Downloaded Playlists" -> downloadedPlaylistsGridState.firstVisibleItemIndex > 0 || downloadedPlaylistsGridState.firstVisibleItemScrollOffset > 10
                    else -> false
                }
            }
        }

        // Sibling backdrop source: scrolling Library content refracts cleanly through the glass chips & header blur
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (liquidGlassEnabled) Modifier.hazeSource(libraryHeaderHazeState) else Modifier)
                .then(if (liquidGlassEnabled) Modifier.layerBackdrop(libraryChipLayer) else Modifier)
        ) {
            EcoDotAmbientBackdrop(
                isPlaying = tokens.isPlaying,
                drawBaseBackground = false,
                topIntensity = 0.85f,
                modifier = Modifier.fillMaxSize()
            )
            AdaptiveCenteredBox(
                maxWidth = 960.dp,
                modifier = Modifier.fillMaxSize()
            ) {
            // ── Main Content Area (scrolls right underneath floating glass header + filter chips) ──
            AnimatedContent(
                targetState = selectedFilter,
                transitionSpec = {
                    fadeIn(animationSpec = tween(150)) togetherWith fadeOut(animationSpec = tween(120))
                },
                label = "library_filter_transition",
                modifier = Modifier
                    .fillMaxSize()
                    .displayCutoutPadding()
                    .background(Color.Transparent)
            ) { filter ->
                when (filter) {
                    // ── 1. Your library (The default SimpMusic Home tab) ──────
                    "Your library" -> {
                        var pendingLibraryRestoreUri by remember { mutableStateOf<Uri?>(null) }
                        var hideEmptyRestoreCard by remember { mutableStateOf(false) }
                        val libraryRestoreLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.OpenDocument()
                        ) { uri ->
                            if (uri != null) pendingLibraryRestoreUri = uri
                        }

                        LazyColumn(
                            state = libraryListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = topHeaderHeight + 6.dp, bottom = bottomPad)
                        ) {
                            // Hero Tiling Box (Favorite wide card + 2x2 grid cards)
                            item {
                                LibraryTilingBox(
                                    favoriteCount = likedCount,
                                    favoriteThumbnails = likedTracks.mapNotNull { it.albumArtUri }.take(3),
                                    onFavoriteClick = {
                                        likedPlaylist?.let { openPlaylist = it } ?: scope.launch {
                                            val p = viewModel.getPlaylistByName("Liked Songs")
                                            if (p != null) openPlaylist = p
                                        }
                                    },
                                    followedCount = followedArtists.size,
                                    followedThumbnails = followedArtists.mapNotNull { it.imageUrl }.take(2),
                                    onFollowedClick = {
                                        if (followedArtists.isNotEmpty()) {
                                            scope.launch {
                                                libraryListState.animateScrollToItem(1)
                                            }
                                        } else {
                                            Toast.makeText(context, "No artists followed yet", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    mostPlayedCount = mostPlayed.size,
                                    mostPlayedThumbnails = mostPlayed.mapNotNull { it.albumArtUri }.take(2),
                                    onMostPlayedClick = {
                                        showMostPlayedScreen = true
                                    },
                                    downloadedCount = downloadedTracks.size,
                                    downloadedThumbnails = downloadedTracks.mapNotNull { it.albumArtUri }.take(2),
                                    onDownloadedClick = {
                                        downloadsPlaylist?.let { openPlaylist = it } ?: scope.launch {
                                            val p = viewModel.getPlaylistByName("Downloads")
                                            if (p != null) openPlaylist = p
                                        }
                                    },
                                    cachedCount = if (cachedTracks.isNotEmpty()) cachedTracks.size else cachedTrackIds.size,
                                    cachedThumbnails = cachedTracks.mapNotNull { it.albumArtUri }.take(2),
                                    onCachedClick = { showCachedSongsScreen = true }
                                )
                            }

                            // ── Followed Artists Single Horizontal Row ──────────────
                            if (followedArtists.isNotEmpty()) {
                                item(key = "followed_artists_row") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Followed Artists",
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontSize = 19.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = (-0.25).sp
                                            ),
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Surface(
                                            color = tokens.surfaceElevated,
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(0.6.dp, tokens.borderSubtle)
                                        ) {
                                            Text(
                                                text = "${followedArtists.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = tokens.accent,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 18.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(followedArtists, key = { "followed_${it.artistId}" }) { artist ->
                                            FollowedArtistRowItem(
                                                artist = artist,
                                                onClick = { navController.navigate("artist/${artist.artistId}") },
                                                onLongClick = {
                                                    viewModel.toggleFollowArtist(
                                                        artistId = artist.artistId,
                                                        name = artist.artistName,
                                                        imageUrl = artist.imageUrl
                                                    )
                                                    Toast.makeText(
                                                        context,
                                                        "Unfollowed ${artist.artistName}",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            )
                                        }
                                    }
                                }
                            } else if (!hideEmptyRestoreCard && likedCount == 0 && userPlaylists.isEmpty()) {
                                item(key = "restore_backup_hint") {
                                    Surface(
                                        color = tokens.surface,
                                        shape = RoundedCornerShape(18.dp),
                                        border = BorderStroke(0.75.dp, tokens.borderSubtle),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 14.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = SimpIcons.Restore,
                                                contentDescription = null,
                                                tint = tokens.accent,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Restore your library?",
                                                    color = tokens.textPrimary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 14.sp
                                                )
                                                Text(
                                                    text = "Import .ecodot backup from Downloads or folder",
                                                    color = tokens.textSecondary,
                                                    fontSize = 12.sp
                                                )
                                            }
                                            TextButton(
                                                onClick = { libraryRestoreLauncher.launch(arrayOf("*/*")) }
                                            ) {
                                                Text(
                                                    text = "Restore",
                                                    color = tokens.accent,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            IconButton(
                                                onClick = { hideEmptyRestoreCard = true },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = SimpIcons.Close,
                                                    contentDescription = "Dismiss",
                                                    tint = Color.White.copy(alpha = 0.45f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // ── Playlists Carousel Section ──────────────────────────────
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "Playlists",
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = (-0.25).sp
                                            ),
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(percent = 50))
                                                .background(tokens.surfaceElevated)
                                                .padding(horizontal = 10.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = "${userPlaylists.size}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                                fontWeight = FontWeight.Medium,
                                                color = tokens.accent
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "+ New",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                            fontWeight = FontWeight.Medium,
                                            color = tokens.accent,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { showCreateSheet = true }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                        Text(
                                            text = "See all",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                            fontWeight = FontWeight.Normal,
                                            color = tokens.textSecondary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { selectedFilter = "Your Local Playlists" }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            item {
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    // "+ Create New" Tile Card
                                    item {
                                        CreatePlaylistOverviewCard(
                                            onClick = { showCreateSheet = true }
                                        )
                                    }

                                    // User Playlists
                                    items(userPlaylists, key = { "overview_p_${it.id}" }) { playlist ->
                                        val tracksFlow = remember(playlist.id) {
                                            viewModel.getTracksInPlaylistFlow(playlist.id)
                                        }
                                        val tracks by tracksFlow.collectAsState(initial = emptyList())
                                        val isPinned = pinnedPlaylistIds.contains(playlist.id.toString())

                                        PlaylistOverviewCard(
                                            playlist = playlist,
                                            tracks = tracks,
                                            isPinned = isPinned,
                                            onClick = { openPlaylist = playlist },
                                            onLongClick = { playlistForOptions = Pair(playlist, tracks) }
                                        )
                                    }
                                }
                            }

                            // Section Title: "Recently Added" with track count chip
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Recently Added",
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = (-0.25).sp
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    if (recentlyAddedSongs.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(percent = 50))
                                                .background(tokens.surfaceElevated)
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "${recentlyAddedSongs.size} tracks",
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                                fontWeight = FontWeight.Normal,
                                                color = tokens.textSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            // List of Recently Added Songs
                            items(recentlyAddedSongs, key = { "recent_${it.id}" }) { track ->
                                val isThisPlaying = isPlaying && currentTrack?.id == track.id
                                RecentTrackRow(
                                    track = track,
                                    isPlaying = isThisPlaying,
                                    onClick = { viewModel.playTrack(track) },
                                    onOptionsClick = { trackForOptions = track },
                                    onAddToQueue = { viewModel.addToQueue(track) }
                                )
                            }
                        }

                        pendingLibraryRestoreUri?.let { uriToRestore ->
                            AlertDialog(
                                onDismissRequest = { pendingLibraryRestoreUri = null },
                                containerColor = tokens.surfaceElevated,
                                titleContentColor = tokens.textPrimary,
                                textContentColor = tokens.textSecondary,
                                title = { Text("Restore Backup", fontWeight = FontWeight.SemiBold) },
                                text = {
                                    Text("Restore playlists, Liked Songs, followed artists, history, EQ presets & preferences from this backup file?")
                                },
                                confirmButton = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(
                                            onClick = {
                                                pendingLibraryRestoreUri = null
                                                viewModel.restoreFromUri(uriToRestore, RestoreMode.REPLACE)
                                            }
                                        ) {
                                            Text("Replace", color = Color(0xFFFF6B6B))
                                        }
                                        Button(
                                            onClick = {
                                                pendingLibraryRestoreUri = null
                                                viewModel.restoreFromUri(uriToRestore, RestoreMode.MERGE)
                                            }
                                        ) {
                                            Text("Merge")
                                        }
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { pendingLibraryRestoreUri = null }) {
                                        Text("Cancel", color = Color.White.copy(alpha = 0.65f))
                                    }
                                }
                            )
                        }
                    }

                    // ── 2. Saved Albums (Dedicated Clean Grid Section) ────────
                    "Saved Albums" -> {
                        var albumForOptions by remember { mutableStateOf<com.example.ecodot.domain.model.Album?>(null) }

                        if (savedAlbums.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 24.dp, end = 24.dp, top = topHeaderHeight + 36.dp, bottom = 48.dp),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Surface(
                                    color = tokens.surface,
                                    shape = RoundedCornerShape(20.dp),
                                    border = BorderStroke(0.75.dp, tokens.borderSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(CircleShape)
                                                .background(tokens.surfaceElevated)
                                                .border(0.75.dp, tokens.borderSubtle, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = SimpIcons.Album,
                                                contentDescription = null,
                                                tint = tokens.accent,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Text(
                                            text = "No saved albums yet",
                                            color = tokens.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Tap Save on any album page to keep it organized right here.",
                                            color = tokens.textSecondary,
                                            fontSize = 13.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                state = savedAlbumsGridState,
                                columns = GridCells.Adaptive(minSize = 148.dp),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topHeaderHeight + 10.dp, bottom = bottomPad),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                items(savedAlbums, key = { "tab_saved_album_${it.id ?: it.title}" }) { album ->
                                    val albumNavId = album.id ?: album.title
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    val encoded = Uri.encode(albumNavId)
                                                    navController.navigate("album/$encoded")
                                                },
                                                onLongClick = { albumForOptions = album }
                                            )
                                            .padding(bottom = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(tokens.surfaceElevated)
                                                .border(0.75.dp, tokens.borderSubtle, RoundedCornerShape(14.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!album.artUri.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = album.artUri,
                                                    contentDescription = album.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = SimpIcons.Album,
                                                    contentDescription = null,
                                                    tint = tokens.textMuted,
                                                    modifier = Modifier.size(38.dp)
                                                )
                                            }
                                            Surface(
                                                onClick = {
                                                    viewModel.unsaveAlbum(
                                                        tracks = album.tracks,
                                                        albumId = album.id,
                                                        title = album.title
                                                    )
                                                    Toast.makeText(
                                                        context,
                                                        "Removed \"${album.title}\" from Saved Albums",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                },
                                                shape = CircleShape,
                                                color = Color.Black.copy(alpha = 0.58f),
                                                border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.2f)),
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(8.dp)
                                                    .size(32.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = SimpIcons.Bookmark,
                                                        contentDescription = "Unsave album",
                                                        tint = tokens.accent,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = album.title,
                                            color = tokens.textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = album.artist,
                                            color = tokens.textSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                                        )
                                    }
                                }
                            }
                        }

                        albumForOptions?.let { selected ->
                            AlbumOptionsBottomSheet(
                                albumTitle = selected.title,
                                albumArtist = selected.artist,
                                albumArtUri = selected.artUri,
                                isSaved = true,
                                onDismiss = { albumForOptions = null },
                                onPlayAlbum = {
                                    if (selected.tracks.isNotEmpty()) {
                                        viewModel.playQueue(selected.tracks, startIndex = 0)
                                    } else {
                                        val encoded = Uri.encode(selected.id ?: selected.title)
                                        navController.navigate("album/$encoded")
                                    }
                                },
                                onSaveToggle = {
                                    viewModel.unsaveAlbum(
                                        tracks = selected.tracks,
                                        albumId = selected.id,
                                        title = selected.title
                                    )
                                    Toast.makeText(
                                        context,
                                        "Removed \"${selected.title}\" from Saved Albums",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onGoToArtist = {
                                    albumForOptions = null
                                    val artistId = selected.tracks.firstOrNull { !it.artistId.isNullOrBlank() }?.artistId
                                    if (!artistId.isNullOrBlank()) {
                                        navController.navigate("artist/$artistId")
                                    } else {
                                        viewModel.performSearch(selected.artist)
                                        navController.navigate("search")
                                    }
                                }
                            )
                        }
                    }

                    // ── 3. Your Local Playlists (SimpMusic Grid with + Create) ──
                    "Your Local Playlists" -> {
                        LazyVerticalGrid(
                            state = localPlaylistsGridState,
                            columns = GridCells.Adaptive(minSize = 114.dp),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = topHeaderHeight + 8.dp, bottom = bottomPad),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // First tile: + Create Card (45° angled gradient + large add icon)
                            item {
                                Box(
                                    modifier = Modifier
                                        .clickable { showCreateSheet = true }
                                        .padding(2.dp)
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(tokens.surfaceElevated)
                                                .border(0.75.dp, tokens.borderSubtle, RoundedCornerShape(12.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = SimpIcons.Add,
                                                contentDescription = "Create",
                                                tint = tokens.textPrimary,
                                                modifier = Modifier.size(48.dp)
                                            )
                                        }
                                        Text(
                                            text = "Create",
                                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                                            fontWeight = FontWeight.Medium,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp)
                                        )
                                    }
                                }
                            }

                            // Followed by user local playlists
                            items(userPlaylists, key = { "local_p_${it.id}" }) { playlist ->
                                val tracksFlow = remember(playlist.id) {
                                    viewModel.getTracksInPlaylistFlow(playlist.id)
                                }
                                val tracks by tracksFlow.collectAsState(initial = emptyList())
                                val isPinned = pinnedPlaylistIds.contains(playlist.id.toString())

                                PlaylistGridCell(
                                    playlist = playlist,
                                    tracks = tracks,
                                    isPinned = isPinned,
                                    onClick = { openPlaylist = playlist },
                                    onLongClick = { playlistForOptions = Pair(playlist, tracks) }
                                )
                            }
                        }
                    }

                    // ── 4. Favorite Playlists ────────────────────────────────
                    "Favorite Playlists" -> {
                        LazyVerticalGrid(
                            state = favPlaylistsGridState,
                            columns = GridCells.Adaptive(minSize = 114.dp),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = topHeaderHeight + 8.dp, bottom = bottomPad),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .clickable { showCreateSheet = true }
                                        .padding(2.dp)
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(tokens.surfaceElevated)
                                                .border(0.75.dp, tokens.borderSubtle, RoundedCornerShape(12.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = SimpIcons.Add,
                                                contentDescription = "Create",
                                                tint = tokens.textPrimary,
                                                modifier = Modifier.size(48.dp)
                                            )
                                        }
                                        Text(
                                            text = "Create",
                                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                                            fontWeight = FontWeight.Medium,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                                        )
                                    }
                                }
                            }

                            items(favoritePlaylists, key = { "fav_p_${it.id}" }) { playlist ->
                                val tracksFlow = remember(playlist.id) {
                                    viewModel.getTracksInPlaylistFlow(playlist.id)
                                }
                                val tracks by tracksFlow.collectAsState(initial = emptyList())

                                PlaylistGridCell(
                                    playlist = playlist,
                                    tracks = tracks,
                                    isPinned = true,
                                    onClick = { openPlaylist = playlist },
                                    onLongClick = { playlistForOptions = Pair(playlist, tracks) }
                                )
                            }
                        }
                    }

                    // ── 5. Downloaded Playlists ──────────────────────────────
                    "Downloaded Playlists" -> {
                        LazyVerticalGrid(
                            state = downloadedPlaylistsGridState,
                            columns = GridCells.Adaptive(minSize = 114.dp),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = topHeaderHeight + 8.dp, bottom = bottomPad),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(downloadedPlaylists, key = { "dl_p_${it.id}" }) { playlist ->
                                val tracksFlow = remember(playlist.id) {
                                    viewModel.getTracksInPlaylistFlow(playlist.id)
                                }
                                val tracks by tracksFlow.collectAsState(initial = emptyList())

                                PlaylistGridCell(
                                    playlist = playlist,
                                    tracks = tracks,
                                    isPinned = false,
                                    onClick = { openPlaylist = playlist },
                                    onLongClick = { playlistForOptions = Pair(playlist, tracks) }
                                )
                            }
                        }
                    }
                }
            }
        }
        } // end libraryChipLayer backdrop source

        // ── Floating M3 TopAppBar + Frosted Glass Header Container on Scroll + Filter Chips ──
        AdaptiveCenteredBox(
            maxWidth = 960.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        topHeaderHeightPx = coords.size.height
                    }
            ) {
                val libraryBlurProgress by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (isLibraryScrolled) 1f else 0f,
                    animationSpec = tween(220),
                    label = "library_header_blur_progress"
                )
                if (libraryBlurProgress > 0.01f) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .scrolledGlassHeader(
                                backdrop = libraryChipBackdrop,
                                hazeState = libraryHeaderHazeState,
                                progress = libraryBlurProgress
                            )
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .displayCutoutPadding()
                ) {
                    TopAppBar(
                        title = {
                            Text(
                                text = "Library",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = if (isCompactHeight) 22.sp else 25.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.4).sp
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    ),
                    actions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .homeLiquidGlass(
                                        backdrop = libraryChipBackdrop,
                                        shape = CircleShape,
                                        surfaceTint = Color(0xFF1ED760),
                                        surfaceAlpha = 0.14f,
                                        specularAlpha = 0.85f,
                                        frostSheenAlpha = 0.0f,
                                        blurDp = 5.dp
                                    )
                                    .clickable { navController.navigate("import_spotify") }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = SimpIcons.UploadFile,
                                        contentDescription = "Import Spotify",
                                        tint = Color(0xFF1ED760),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Spotify",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = RobotoFontFamily,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .homeLiquidGlass(
                                        backdrop = libraryChipBackdrop,
                                        shape = CircleShape,
                                        surfaceTint = Color.Black,
                                        surfaceAlpha = 0.14f,
                                        specularAlpha = 0.88f,
                                        frostSheenAlpha = 0.0f,
                                        blurDp = 5.dp
                                    )
                                    .clickable { showListenTogetherSheet = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = SimpIcons.Groups,
                                    contentDescription = "Listen Together",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filterTabs.forEach { tab ->
                        SimpChip(
                            isSelected = selectedFilter == tab,
                            text = tab,
                            backdrop = libraryChipBackdrop,
                            onClick = { selectedFilter = tab }
                        )
                    }
                }
                }
            }
        }
        }
    }
}

/**
 * Single song row in the "Recently Added" section, exactly matching SimpMusic.
 */
@Composable
private fun RecentTrackRow(
    track: Track,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onOptionsClick: () -> Unit,
    onAddToQueue: () -> Unit = {}
) {
    val tokens = LocalEcoDotThemeTokens.current
    SwipeToQueueBox(onAddToQueue = onAddToQueue) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 52dp square album cover with crisp 10dp rounded corners matching SimpMusic
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .then(
                        if (isPlaying) Modifier.border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(10.dp)
                        ) else Modifier
                    )
            ) {
                if (!track.albumArtUri.isNullOrEmpty()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(track.albumArtUri)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            SimpIcons.MusicNote,
                            contentDescription = null,
                            tint = tokens.textMuted,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayingIndicator(color = tokens.accent)
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Title and Subtitle (Roboto Medium — lighter than bold headings)
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = PoppinsFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth().ecoMarquee()
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (track.isExplicit) {
                        ExplicitBadge(modifier = Modifier.padding(end = 5.dp))
                    }
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = PoppinsFontFamily,
                            fontSize = 12.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().ecoMarquee()
                    )
                }
            }

            // 3-dots option menu button
            IconButton(
                onClick = onOptionsClick,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = SimpIcons.MoreVert,
                    contentDescription = "Options",
                    tint = tokens.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Playlist cell in 3-column GridLibraryPlaylist layout.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistGridCell(
    playlist: Playlist,
    tracks: List<Track>,
    isPinned: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(2.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .border(0.75.dp, tokens.borderSubtle, RoundedCornerShape(14.dp))
            ) {
                PlaylistMosaicThumbnail(
                    playlist = playlist,
                    tracks = tracks,
                    modifier = Modifier.fillMaxSize()
                )

                if (isPinned) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.7f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            SimpIcons.PushPin,
                            contentDescription = "Pinned",
                            tint = tokens.accent,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                fontWeight = FontWeight.Medium,
                color = tokens.textPrimary,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).ecoMarquee()
            )

            Text(
                text = "${tracks.size} songs",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = tokens.textSecondary,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().ecoMarquee()
            )
        }
    }
}

/**
 * Aesthetic Playlist Card in the Library overview matching Favorite, Cached, and Downloaded cards.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistOverviewCard(
    playlist: Playlist,
    tracks: List<Track>,
    isPinned: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Card(
        modifier = modifier
            .width(180.dp)
            .height(120.dp),
        shape = AestheticCardShape,
        border = BorderStroke(0.75.dp, tokens.borderSubtle),
        colors = CardDefaults.cardColors(containerColor = tokens.surface)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
        ) {
            val validThumbs = remember(tracks) {
                tracks.mapNotNull { it.albumArtUri?.takeIf { u -> u.isNotBlank() } }.distinct().take(2)
            }

            SleeveFan(
                thumbnails = validThumbs,
                slots = 2,
                sleeve = 42.dp,
                spread = 20.dp,
                tilt = 9f,
                round = false,
                ring = tokens.surface,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 12.dp)
                    .size(width = 66.dp, height = 50.dp)
            )

            if (isPinned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        SimpIcons.PushPin,
                        contentDescription = "Pinned",
                        tint = tokens.accent,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                    fontWeight = FontWeight.Medium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth().ecoMarquee()
                )
                Text(
                    text = "${tracks.size} songs",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = tokens.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth().ecoMarquee()
                )
            }
        }
    }
}

/**
 * "+ Create New" card matching the exact same aesthetic card styling.
 */
@Composable
private fun CreatePlaylistOverviewCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Card(
        modifier = modifier
            .width(155.dp)
            .height(120.dp),
        shape = AestheticCardShape,
        border = BorderStroke(0.75.dp, tokens.borderSubtle),
        colors = CardDefaults.cardColors(containerColor = tokens.surface)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onClick)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 14.dp)
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.borderSubtle, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = SimpIcons.Add,
                    contentDescription = "Create",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "New Playlist",
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp),
                    fontWeight = FontWeight.Medium,
                    color = tokens.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = "Create mix",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = tokens.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FollowedArtistRowItem(
    artist: FollowedArtist,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(86.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 4.dp, horizontal = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(tokens.surfaceElevated)
                .border(
                    width = 0.85.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            tokens.coolGradient.copy(alpha = 0.55f),
                            tokens.warmGradient.copy(alpha = 0.45f)
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (!artist.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artist.imageUrl,
                    contentDescription = artist.artistName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = SimpIcons.Person,
                    contentDescription = artist.artistName,
                    tint = tokens.textSecondary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = artist.artistName,
            color = tokens.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().ecoMarquee()
        )
    }
}
