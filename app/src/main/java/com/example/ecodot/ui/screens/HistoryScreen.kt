package com.example.ecodot.ui.screens
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.ArrowBack
import com.example.ecodot.ui.theme.DeleteSweep
import com.example.ecodot.ui.theme.DownloadDone
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.FavoriteBorder
import com.example.ecodot.ui.theme.History
import com.example.ecodot.ui.theme.MoreVert
import com.example.ecodot.ui.theme.PlaylistAdd
import com.example.ecodot.ui.theme.QueueMusic
import com.example.ecodot.ui.theme.QueuePlayNext
import com.example.ecodot.ui.theme.Schedule

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ecodot.data.local.entities.PlaybackHistoryWithTrack
import com.example.ecodot.data.local.entities.Playlist
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.animatedClickable
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.components.*
import com.example.ecodot.ui.viewmodel.MusicViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    viewModel: MusicViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val historyItems by viewModel.playbackHistory.collectAsState()
    val allPlaylists by viewModel.allPlaylists.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()
    val downloadProgressMap by viewModel.downloadProgress.collectAsState()
    val downloadedTracks by viewModel.downloadedTracks.collectAsState()
    var showClearDialog by remember { mutableStateOf(false) }

    val dateFormat = remember { SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()) }
    val timeFormat = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val tokens = LocalEcoDotThemeTokens.current

    // Clear confirmation dialog
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = tokens.surfaceElevated,
            title = {
                Text("Clear Playback History", color = tokens.textPrimary, fontFamily = poppinsFamily, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Text("Are you sure you want to clear your entire playback history? This action cannot be undone.",
                    color = tokens.textSecondary,
                    fontFamily = InterFontFamily,
                    style = MaterialTheme.typography.bodyMedium)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearPlaybackHistory()
                        showClearDialog = false
                    }
                ) { Text("Clear All", color = Color(0xFFFF6B6B), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        )
    }

    val bottomPad = LocalBottomContentPadding.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
    EcoDotAmbientBackdrop(
        isPlaying = tokens.isPlaying,
        drawBaseBackground = false,
        modifier = Modifier.fillMaxSize()
    )
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Playback History",
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(SimpIcons.ArrowBack, contentDescription = "Back", tint = tokens.textPrimary)
                    }
                },
                actions = {
                    if (historyItems.isNotEmpty()) {
                        IconButton(onClick = { showClearDialog = true }) {
                            Icon(SimpIcons.DeleteSweep, contentDescription = "Clear History", tint = Color(0xFFFF6B6B))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = tokens.background.copy(alpha = 0.88f),
                    titleContentColor = tokens.textPrimary
                ),
                modifier = Modifier.displayCutoutPadding()
            )
        }
    ) { padding ->
        AdaptiveCenteredBox(
            maxWidth = 860.dp,
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
        ) {
        if (historyItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = SimpIcons.History,
                        contentDescription = null,
                        tint = tokens.textMuted,
                        modifier = Modifier.size(96.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "No Playback History",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Songs you play will show up here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }
        } else {
            val groupedHistory = remember(historyItems) {
                historyItems.groupBy { item ->
                    dateFormat.format(Date(item.history.timestamp))
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(bottom = bottomPad)
            ) {
                groupedHistory.forEach { (dateStr, itemsForDate) ->
                    stickyHeader {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(tokens.background.copy(alpha = 0.92f))
                                .padding(horizontal = 24.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = dateStr,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.accent
                            )
                        }
                    }

                    items(
                        items = itemsForDate,
                        key = { "history_${it.history.id}" }
                    ) { item ->
                        val isPlaying = currentTrack?.id == item.track.id
                        val downloadProgress = downloadProgressMap[item.track.id]
                        val isDownloaded = downloadedTracks.any { it.id == item.track.id }
                        HistoryTrackItem(
                            item = item,
                            isPlaying = isPlaying,
                            downloadProgress = downloadProgress,
                            isDownloaded = isDownloaded,
                            viewModel = viewModel,
                            allPlaylists = allPlaylists,
                            timeFormatted = timeFormat.format(Date(item.history.timestamp)),
                            onClick = {
                                viewModel.playTrack(item.track)
                            }
                        )
                    }
                }
            }
        }
        }
    }
    }
}

@Composable
fun HistoryTrackItem(
    item: PlaybackHistoryWithTrack,
    isPlaying: Boolean,
    downloadProgress: Float?,
    isDownloaded: Boolean,
    viewModel: MusicViewModel,
    allPlaylists: List<Playlist>,
    timeFormatted: String,
    onClick: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    val track = item.track
    val tokens = LocalEcoDotThemeTokens.current

    // Sub-menu for "Add to playlist"
    if (showAddToPlaylist) {
        AlertDialog(
            onDismissRequest = { showAddToPlaylist = false },
            containerColor = tokens.surfaceElevated,
            title = { Text("Add to Playlist", color = tokens.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    if (allPlaylists.isEmpty()) {
                        Text("No playlists yet.\nCreate one from the Library.",
                            color = tokens.textSecondary,
                            style = MaterialTheme.typography.bodyMedium)
                    } else {
                        allPlaylists.forEach { playlist ->
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .animatedClickable(onClick = {
                                        viewModel.addTrackToPlaylist(playlist.id, track)
                                        showAddToPlaylist = false
                                    })
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    if (playlist.name == "Liked Songs") SimpIcons.Favorite
                                    else SimpIcons.QueueMusic,
                                    contentDescription = null,
                                    tint = if (playlist.name == "Liked Songs") tokens.accent else tokens.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(playlist.name, color = tokens.textPrimary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium)
                            }
                            HorizontalDivider(color = tokens.borderSubtle)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAddToPlaylist = false }) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        )
    }

    SwipeToQueueBox(
        onAddToQueue = { viewModel.addToQueue(track) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .animatedClickable(onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        AsyncImage(
            model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                .data(track.albumArtUri)
                .crossfade(true)
                .build(),
            contentDescription = null,
            modifier = Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)).background(tokens.surface),
            contentScale = ContentScale.Crop
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isPlaying) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (isPlaying) tokens.accent else tokens.textPrimary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (track.isExplicit || track.title.contains("explicit", true) || track.album.contains("explicit", true)) {
                    ExplicitBadge(modifier = Modifier.padding(end = 2.dp))
                }
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .size(3.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(tokens.textMuted)
                )
                Icon(
                    imageVector = SimpIcons.Schedule,
                    contentDescription = null,
                    tint = tokens.textMuted,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = timeFormatted,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textMuted
                )
            }
        }

        val progress = downloadProgress

        if (isPlaying) {
            com.example.ecodot.ui.components.PlayingIndicator(
                color = tokens.accent,
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        if (progress != null) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(20.dp), color = tokens.accent, strokeWidth = 2.dp, trackColor = tokens.borderSubtle)
                Text("${(progress * 100).toInt()}%", fontSize = 8.sp, color = tokens.textPrimary, fontWeight = FontWeight.Medium)
            }
        } else if (isDownloaded) {
            Icon(SimpIcons.DownloadDone, contentDescription = "Downloaded", tint = Color(0xFF4CAF50), modifier = Modifier.size(20.dp))
        }

        IconButton(onClick = { showMenu = true }) {
            Icon(SimpIcons.MoreVert, contentDescription = "More",
                tint = tokens.textMuted, modifier = Modifier.size(24.dp))
        }

        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false },
            modifier = Modifier.background(tokens.surfaceElevated)) {
            DropdownMenuItem(
                text = { Text("Play Next", color = tokens.textPrimary) },
                onClick = { viewModel.playNext(track); showMenu = false },
                leadingIcon = { Icon(SimpIcons.QueuePlayNext, "Play Next", tint = tokens.textPrimary) }
            )
            DropdownMenuItem(
                text = { Text("Add to Queue", color = tokens.textPrimary) },
                onClick = { viewModel.addToQueue(track); showMenu = false },
                leadingIcon = { Icon(SimpIcons.QueueMusic, "Add to Queue", tint = tokens.textPrimary) }
            )
            DropdownMenuItem(
                text = { Text("Add to Playlist", color = tokens.textPrimary) },
                onClick = { showAddToPlaylist = true; showMenu = false },
                leadingIcon = { Icon(SimpIcons.PlaylistAdd, "Playlist", tint = tokens.textPrimary) }
            )
            DropdownMenuItem(
                text = { Text("Like", color = tokens.textPrimary) },
                onClick = {
                    viewModel.toggleTrackLike(track)
                    showMenu = false
                },
                leadingIcon = { Icon(SimpIcons.FavoriteBorder, "Like", tint = tokens.accent) }
            )
        }
    }
    }
}
