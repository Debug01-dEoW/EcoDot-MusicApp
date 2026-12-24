package com.example.ecodot.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.AddToPlaylistDialog
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.components.LocalWindowInfo
import com.example.ecodot.ui.components.PlayerLayoutMode
import com.example.ecodot.ui.components.PlayingIndicator
import com.example.ecodot.ui.components.SwipeToQueueBox
import com.example.ecodot.ui.components.TrackOptionsBottomSheet
import com.example.ecodot.ui.components.ecoMarquee
import com.example.ecodot.ui.theme.AddToQueue
import com.example.ecodot.ui.theme.Album
import com.example.ecodot.ui.theme.ArtistBack
import com.example.ecodot.ui.theme.ArtistMoreHoriz
import com.example.ecodot.ui.theme.ArtistShare
import com.example.ecodot.ui.theme.Bookmark
import com.example.ecodot.ui.theme.BookmarkBorder
import com.example.ecodot.ui.theme.ChevronRight
import com.example.ecodot.ui.theme.DeleteOutline
import com.example.ecodot.ui.theme.DownloadDone
import com.example.ecodot.ui.theme.DownloadForOffline
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.Pause
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.PlaylistAdd
import com.example.ecodot.ui.theme.QueuePlayNext
import com.example.ecodot.ui.theme.Shuffle
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.AlbumViewModel
import com.example.ecodot.ui.viewmodel.MusicViewModel

private val AlbumHorizontalMargin = 20.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailScreen(
    albumId: String,
    musicViewModel: MusicViewModel,
    navController: NavController,
    viewModel: AlbumViewModel = viewModel()
) {
    val downloadProgressMap by musicViewModel.downloadProgress.collectAsState()
    val downloadedFileIds by musicViewModel.downloadedTrackIds.collectAsState()
    val likedTrackIds by musicViewModel.likedTrackIds.collectAsState()
    val savedAlbums by musicViewModel.allAlbums.collectAsState()
    val currentTrack by musicViewModel.currentTrack.collectAsState()
    val isPlayingQueue by musicViewModel.isPlaying.collectAsState()
    val allPlaylists by musicViewModel.allPlaylists.collectAsState()
    val playbackQueue by musicViewModel.playbackQueue.collectAsState()
    val sleepTimerRemaining by musicViewModel.sleepTimerRemaining.collectAsState()
    val equalizerEnabled by musicViewModel.eqEnabled.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val tokens = LocalEcoDotThemeTokens.current
    val accentColor = tokens.accent
    val context = LocalContext.current

    val listState = rememberLazyListState()

    var optionsMenuTrack by remember { mutableStateOf<Track?>(null) }
    var showPlaylistPickerTrack by remember { mutableStateOf<Track?>(null) }
    var showAlbumMoreSheet by remember { mutableStateOf(false) }
    var showAddAllPlaylistDialog by remember { mutableStateOf(false) }
    var newAllPlaylistName by remember { mutableStateOf("") }

    LaunchedEffect(albumId) {
        viewModel.loadAlbum(albumId)
    }

    val downloadedIds = downloadedFileIds
    val allTracksDownloaded = remember(uiState.tracks, downloadedIds) {
        uiState.tracks.isNotEmpty() && uiState.tracks.all { it.id in downloadedIds }
    }
    val activeDownloadProgress = remember(uiState.tracks, downloadProgressMap) {
        val active = uiState.tracks.mapNotNull { downloadProgressMap[it.id] }
        if (active.isEmpty()) null else active.average().toFloat()
    }
    val downloadedCount = remember(uiState.tracks, downloadedIds) {
        uiState.tracks.count { it.id in downloadedIds }
    }
    val totalDurationFormatted = remember(uiState.tracks) {
        formatTotalAlbumDuration(uiState.tracks)
    }
    val effectiveAlbumId = uiState.albumId.ifBlank { albumId }
    val isAlbumSaved = remember(effectiveAlbumId, uiState.title, savedAlbums) {
        savedAlbums.any { saved ->
            (!saved.id.isNullOrBlank() && effectiveAlbumId.isNotBlank() && saved.id.equals(effectiveAlbumId, ignoreCase = true)) ||
                (uiState.title.isNotBlank() && saved.title.equals(uiState.title, ignoreCase = true))
        }
    }
    val isThisAlbumPlaying = isPlayingQueue && uiState.tracks.any { it.id == currentTrack?.id }

    val shareAlbum: () -> Unit = {
        val shareUrl = when {
            effectiveAlbumId.startsWith("MPREb") -> "https://music.youtube.com/browse/$effectiveAlbumId"
            effectiveAlbumId.startsWith("OLAK5") || effectiveAlbumId.startsWith("PL") || effectiveAlbumId.startsWith("RD") -> {
                "https://music.youtube.com/playlist?list=$effectiveAlbumId"
            }
            effectiveAlbumId.startsWith("VL") -> {
                "https://music.youtube.com/playlist?list=${effectiveAlbumId.removePrefix("VL")}"
            }
            else -> uiState.title
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${uiState.title} by ${uiState.artistName}")
            putExtra(Intent.EXTRA_TEXT, "Listen to ${uiState.title} by ${uiState.artistName} on EcoDot\n$shareUrl")
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "Share Album")) }
    }

    val toggleSaveAlbum: () -> Unit = {
        if (uiState.title.isBlank() && uiState.tracks.isEmpty()) {
            Toast.makeText(context, "Album is still loading", Toast.LENGTH_SHORT).show()
        } else if (isAlbumSaved) {
            musicViewModel.unsaveAlbum(
                tracks = uiState.tracks,
                albumId = effectiveAlbumId,
                title = uiState.title
            )
            Toast.makeText(context, "Removed from Library", Toast.LENGTH_SHORT).show()
        } else {
            musicViewModel.saveAlbum(
                tracks = uiState.tracks,
                albumId = effectiveAlbumId,
                title = uiState.title,
                artist = uiState.artistName,
                artUri = uiState.thumbnailUrl
            )
            Toast.makeText(context, "Saved to Library", Toast.LENGTH_SHORT).show()
        }
    }

    val triggerAlbumDownload: () -> Unit = {
        when {
            uiState.tracks.isEmpty() -> Toast.makeText(context, "No songs available to download", Toast.LENGTH_SHORT).show()
            allTracksDownloaded -> musicViewModel.deleteTracksDownloads(uiState.tracks)
            else -> musicViewModel.downloadTracks(uiState.tracks)
        }
    }

    val bottomPad = LocalBottomContentPadding.current
    val windowInfo = LocalWindowInfo.current
    val isTwoPane = windowInfo.playerLayoutMode == PlayerLayoutMode.SIDE_BY_SIDE

    val showStickyTopBar by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 260 }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        EcoDotAmbientBackdrop(
            isPlaying = tokens.isPlaying,
            drawBaseBackground = false,
            topIntensity = 0.72f
        )

        // Seamless blurred ambient artwork glow melting directly into open canvas
        if (!uiState.thumbnailUrl.isNullOrEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(540.dp)
            ) {
                AsyncImage(
                    model = uiState.thumbnailUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(90.dp)
                        .alpha(0.40f),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to accentColor.copy(alpha = 0.16f),
                                    0.38f to tokens.background.copy(alpha = 0.34f),
                                    0.72f to tokens.background.copy(alpha = 0.80f),
                                    1.0f to tokens.background
                                )
                            )
                        )
                )
            }
        }

        if (uiState.isLoading) {
            AlbumLoadingSkeleton()
        } else if (uiState.error != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .displayCutoutPadding()
                    .padding(horizontal = AlbumHorizontalMargin, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = SimpIcons.Album,
                    contentDescription = null,
                    tint = tokens.textMuted,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = uiState.error ?: "Failed to load album",
                    color = tokens.textSecondary,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                TextButton(onClick = { viewModel.loadAlbum(albumId) }) {
                    Text(
                        text = "Retry",
                        color = accentColor,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp
                    )
                }
            }
        } else {
            val hasTracks = uiState.tracks.isNotEmpty()

            val renderAlbumHeroBlock: @Composable (Dp) -> Unit = { coverSize ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isTwoPane) 8.dp else AlbumHorizontalMargin),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(coverSize)
                            .shadow(
                                elevation = 24.dp,
                                shape = RoundedCornerShape(14.dp),
                                ambientColor = accentColor.copy(alpha = 0.36f),
                                spotColor = Color.Black.copy(alpha = 0.72f)
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.surfaceElevated)
                    ) {
                        AsyncImage(
                            model = uiState.thumbnailUrl,
                            contentDescription = uiState.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }

                    Spacer(modifier = Modifier.height(if (isTwoPane) 14.dp else 20.dp))

                    Text(
                        text = uiState.title,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = poppinsFamily,
                            fontSize = if (isTwoPane) 19.sp else 24.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                            lineHeight = if (isTwoPane) 24.sp else 30.sp
                        ),
                        color = tokens.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().ecoMarquee()
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Plain clickable artist line — no pill container or outline
                    val hasArtistLink = !uiState.artistId.isNullOrBlank()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = hasArtistLink) {
                                uiState.artistId?.let { navController.navigate("artist/$it") }
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = uiState.artistName.ifBlank { "Artist" },
                            color = tokens.textPrimary.copy(alpha = 0.90f),
                            fontFamily = InterFontFamily,
                            fontSize = if (isTwoPane) 13.sp else 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.weight(1f, fill = false).ecoMarquee()
                        )
                        if (hasArtistLink) {
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = SimpIcons.ChevronRight,
                                contentDescription = "View artist",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val songWord = if (uiState.tracks.size == 1) "song" else "songs"
                    val metaText = buildList {
                        uiState.albumType?.takeIf { it.isNotBlank() }?.let { add(it) }
                        uiState.year?.takeIf { it.isNotBlank() }?.let { add(it) }
                        add("${uiState.tracks.size} $songWord")
                        if (totalDurationFormatted.isNotEmpty()) add(totalDurationFormatted)
                    }.joinToString(" · ")

                    Text(
                        text = metaText,
                        color = tokens.textSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = if (isTwoPane) 11.5.sp else 12.5.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().ecoMarquee()
                    )

                    Spacer(modifier = Modifier.height(if (isTwoPane) 12.dp else 16.dp))
                }
            }

            // Open-canvas action bar matching ArtistProfileScreen (no box, no 2D borders)
            val renderAlbumActionBar: @Composable () -> Unit = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isTwoPane) 8.dp else AlbumHorizontalMargin,
                            vertical = 10.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isTwoPane) 12.dp else 14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        AlbumInlineAction(
                            icon = if (isAlbumSaved) SimpIcons.Bookmark else SimpIcons.BookmarkBorder,
                            label = if (isAlbumSaved) "Saved" else "Save",
                            tint = if (isAlbumSaved) accentColor else tokens.textPrimary.copy(alpha = 0.88f),
                            onClick = toggleSaveAlbum
                        )

                        AlbumDownloadInlineAction(
                            isAllDownloaded = allTracksDownloaded,
                            downloadedCount = downloadedCount,
                            totalCount = uiState.tracks.size,
                            activeProgress = activeDownloadProgress,
                            hasTracks = hasTracks,
                            accentColor = accentColor,
                            onClick = triggerAlbumDownload
                        )

                        AlbumInlineAction(
                            icon = SimpIcons.AddToQueue,
                            label = "Queue",
                            tint = if (hasTracks) tokens.textPrimary.copy(alpha = 0.88f) else tokens.textMuted,
                            onClick = {
                                if (hasTracks) {
                                    musicViewModel.addTracksToQueue(uiState.tracks)
                                } else {
                                    Toast.makeText(context, "No songs available to queue", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )

                        AlbumInlineAction(
                            icon = SimpIcons.PlaylistAdd,
                            label = "Playlist",
                            tint = if (hasTracks) tokens.textPrimary.copy(alpha = 0.88f) else tokens.textMuted,
                            onClick = {
                                if (hasTracks) {
                                    showAddAllPlaylistDialog = true
                                } else {
                                    Toast.makeText(context, "No songs available to add", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    AlbumPressIconButton(
                        icon = SimpIcons.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (hasTracks) tokens.textPrimary.copy(alpha = 0.86f) else tokens.textMuted,
                        size = 40.dp,
                        iconSize = 22.dp,
                        onClick = {
                            if (hasTracks) {
                                musicViewModel.playQueue(
                                    tracks = uiState.tracks.shuffled(),
                                    startIndex = 0,
                                    isShuffledQueue = true,
                                    originalOrder = uiState.tracks
                                )
                            } else {
                                Toast.makeText(context, "No songs available in this album", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    // Single elevated play focal disc with soft ambient glow
                    val playInteraction = remember { MutableInteractionSource() }
                    val playPressed by playInteraction.collectIsPressedAsState()
                    val playScale by animateFloatAsState(
                        targetValue = if (playPressed) 0.92f else 1f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 480f),
                        label = "album_play_scale"
                    )
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .scale(playScale)
                            .then(
                                if (hasTracks) {
                                    Modifier.shadow(
                                        elevation = 14.dp,
                                        shape = CircleShape,
                                        ambientColor = accentColor.copy(alpha = 0.45f),
                                        spotColor = accentColor.copy(alpha = 0.35f)
                                    )
                                } else Modifier
                            )
                            .clip(CircleShape)
                            .background(
                                if (hasTracks) {
                                    Brush.linearGradient(
                                        listOf(accentColor, accentColor.copy(alpha = 0.82f))
                                    )
                                } else {
                                    Brush.linearGradient(
                                        listOf(
                                            tokens.textMuted.copy(alpha = 0.25f),
                                            tokens.textMuted.copy(alpha = 0.18f)
                                        )
                                    )
                                }
                            )
                            .clickable(
                                interactionSource = playInteraction,
                                indication = LocalIndication.current
                            ) {
                                if (!hasTracks) {
                                    Toast.makeText(context, "No songs available in this album", Toast.LENGTH_SHORT).show()
                                } else if (isThisAlbumPlaying) {
                                    musicViewModel.controller.value?.pause()
                                } else {
                                    musicViewModel.playQueue(uiState.tracks, startIndex = 0)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isThisAlbumPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                            contentDescription = if (isThisAlbumPlaying) "Pause" else "Play",
                            tint = if (hasTracks) tokens.onAccent else tokens.textMuted,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            val renderAlbumTrackRows: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
                item(key = "album_tracks_header") {
                    if (!isTwoPane) {
                        HorizontalDivider(
                            color = tokens.borderSubtle.copy(alpha = 0.45f),
                            thickness = 0.6.dp,
                            modifier = Modifier.padding(horizontal = AlbumHorizontalMargin, vertical = 6.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = AlbumHorizontalMargin,
                                end = AlbumHorizontalMargin,
                                top = if (isTwoPane) 8.dp else 16.dp,
                                bottom = 8.dp
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tracks",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = poppinsFamily,
                                fontSize = 20.sp,
                                letterSpacing = (-0.3).sp
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        if (downloadedCount > 0) {
                            Text(
                                text = "$downloadedCount/${uiState.tracks.size} offline",
                                color = accentColor,
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (uiState.tracks.isEmpty()) {
                    item(key = "album_empty_state") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AlbumHorizontalMargin + 8.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = SimpIcons.Album,
                                contentDescription = null,
                                tint = accentColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No songs loaded for this album",
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.5.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "YouTube may have temporarily limited this response. Tap retry to reload the full tracklist.",
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 19.sp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            TextButton(onClick = { viewModel.loadAlbum(albumId) }) {
                                Text(
                                    text = "Retry",
                                    color = accentColor,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(uiState.tracks, key = { index, track -> "${track.id}_$index" }) { index, track ->
                        AlbumTrackRow(
                            index = index + 1,
                            track = track,
                            durationLabel = if (track.duration > 0L) musicViewModel.formatDuration(track.duration) else "",
                            isDownloaded = track.id in downloadedIds,
                            downloadProgress = downloadProgressMap[track.id],
                            isPlaying = currentTrack?.id == track.id,
                            showDivider = index < uiState.tracks.lastIndex,
                            activeColor = accentColor,
                            onSwipeToAdd = { musicViewModel.addToQueue(track) },
                            onOptionsClick = { optionsMenuTrack = track },
                            onClick = { musicViewModel.playQueue(uiState.tracks, startIndex = index) }
                        )
                    }
                }
            }

            if (isTwoPane) {
                AdaptiveCenteredBox(
                    maxWidth = 1120.dp,
                    modifier = Modifier.fillMaxSize()
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .displayCutoutPadding()
                    ) {
                        val coverSize = minOf(
                            (maxHeight.value - 210f).coerceAtLeast(88f),
                            maxWidth.value * 0.22f,
                            184f
                        ).coerceIn(88f, 184f).dp

                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .padding(top = 56.dp, start = 12.dp, end = 12.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(0.43f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = bottomPad)
                            ) {
                                renderAlbumHeroBlock(coverSize)
                                renderAlbumActionBar()
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .weight(0.57f)
                                    .fillMaxHeight(),
                                contentPadding = PaddingValues(top = 4.dp, bottom = bottomPad),
                                content = renderAlbumTrackRows
                            )
                        }
                    }
                }
            } else {
                AdaptiveCenteredBox(
                    maxWidth = 920.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .displayCutoutPadding()
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding(),
                        contentPadding = PaddingValues(top = 64.dp, bottom = bottomPad)
                    ) {
                        item(key = "album_hero") {
                            renderAlbumHeroBlock(if (windowInfo.isCompactHeight) 168.dp else 224.dp)
                        }
                        item(key = "album_actions") {
                            renderAlbumActionBar()
                        }
                        renderAlbumTrackRows()
                    }
                }
            }
        }

        // ── Seamless Floating Header (Matches ArtistProfileScreen) ───────────
        val showSolidBar = isTwoPane || showStickyTopBar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    if (showSolidBar) tokens.background.copy(alpha = 0.90f) else Color.Transparent
                )
                .displayCutoutPadding()
                .statusBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .widthIn(max = if (isTwoPane) 1120.dp else 920.dp)
                        .fillMaxWidth()
                        .align(Alignment.CenterHorizontally)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (showSolidBar) Color.Transparent else Color.Black.copy(alpha = 0.34f))
                            .clickable { navController.popBackStack() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = SimpIcons.ArtistBack,
                            contentDescription = "Back",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = showSolidBar,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = uiState.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = poppinsFamily,
                                fontSize = 16.sp
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp).ecoMarquee()
                        )
                    }
                    if (!showSolidBar) {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (showSolidBar) Color.Transparent else Color.Black.copy(alpha = 0.34f))
                            .clickable(onClick = shareAlbum),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = SimpIcons.ArtistShare,
                            contentDescription = "Share Album",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (showSolidBar) Color.Transparent else Color.Black.copy(alpha = 0.34f))
                            .clickable { showAlbumMoreSheet = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = SimpIcons.ArtistMoreHoriz,
                            contentDescription = "Album Options",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (showSolidBar && uiState.tracks.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                                .clickable {
                                    if (isThisAlbumPlaying) {
                                        musicViewModel.controller.value?.pause()
                                    } else {
                                        musicViewModel.playQueue(uiState.tracks, startIndex = 0)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isThisAlbumPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                                contentDescription = if (isThisAlbumPlaying) "Pause" else "Play",
                                tint = tokens.onAccent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
                if (showSolidBar) {
                    HorizontalDivider(
                        color = tokens.borderSubtle.copy(alpha = 0.35f),
                        thickness = 0.5.dp
                    )
                }
            }
        }

        // ── Album More Options Modal Bottom Sheet ────────────────────────────
        if (showAlbumMoreSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAlbumMoreSheet = false },
                containerColor = tokens.surfaceElevated,
                contentColor = tokens.textPrimary
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = AlbumHorizontalMargin, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = uiState.thumbnailUrl,
                            contentDescription = null,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.surface),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.title,
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth().ecoMarquee()
                            )
                            Text(
                                text = "${uiState.artistName} · ${uiState.tracks.size} tracks",
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth().ecoMarquee()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.45f), thickness = 0.6.dp)
                    Spacer(modifier = Modifier.height(6.dp))

                    AlbumSheetActionRow(
                        icon = SimpIcons.QueuePlayNext,
                        label = "Play Album Next",
                        tint = tokens.textPrimary,
                        onClick = {
                            showAlbumMoreSheet = false
                            if (uiState.tracks.isNotEmpty()) {
                                musicViewModel.playTracksNext(uiState.tracks)
                            } else {
                                Toast.makeText(context, "No songs available in this album", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    AlbumSheetActionRow(
                        icon = SimpIcons.AddToQueue,
                        label = "Add Album to Queue",
                        tint = tokens.textPrimary,
                        onClick = {
                            showAlbumMoreSheet = false
                            if (uiState.tracks.isNotEmpty()) {
                                musicViewModel.addTracksToQueue(uiState.tracks)
                            } else {
                                Toast.makeText(context, "No songs available to queue", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    AlbumSheetActionRow(
                        icon = if (allTracksDownloaded) SimpIcons.DeleteOutline else SimpIcons.DownloadForOffline,
                        label = if (allTracksDownloaded) "Remove Downloaded Tracks" else "Download Entire Album",
                        tint = if (allTracksDownloaded) Color(0xFFFF6B6B) else accentColor,
                        onClick = {
                            showAlbumMoreSheet = false
                            triggerAlbumDownload()
                        }
                    )
                    AlbumSheetActionRow(
                        icon = SimpIcons.PlaylistAdd,
                        label = "Add All Tracks to Playlist",
                        tint = tokens.textPrimary,
                        onClick = {
                            showAlbumMoreSheet = false
                            if (uiState.tracks.isNotEmpty()) {
                                showAddAllPlaylistDialog = true
                            } else {
                                Toast.makeText(context, "No songs available to add", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    AlbumSheetActionRow(
                        icon = if (isAlbumSaved) SimpIcons.Bookmark else SimpIcons.BookmarkBorder,
                        label = if (isAlbumSaved) "Remove from Saved Library" else "Save Album to Library",
                        tint = if (isAlbumSaved) accentColor else tokens.textPrimary,
                        onClick = {
                            showAlbumMoreSheet = false
                            toggleSaveAlbum()
                        }
                    )
                    AlbumSheetActionRow(
                        icon = SimpIcons.ArtistShare,
                        label = "Share Album",
                        tint = tokens.textPrimary,
                        onClick = {
                            showAlbumMoreSheet = false
                            shareAlbum()
                        }
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }

        // ── Add All Album Tracks to Playlist Dialog ──────────────────────────
        if (showAddAllPlaylistDialog) {
            AlertDialog(
                onDismissRequest = { showAddAllPlaylistDialog = false },
                containerColor = tokens.surfaceElevated,
                titleContentColor = tokens.textPrimary,
                title = {
                    Text(
                        "Add Album to Playlist",
                        fontFamily = poppinsFamily,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        allPlaylists.forEachIndexed { idx, playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showAddAllPlaylistDialog = false
                                        musicViewModel.addTracksToPlaylist(playlist.id, uiState.tracks, playlist.name)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = playlist.name,
                                    color = tokens.textPrimary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.5.sp,
                                    maxLines = 1,
                                    modifier = Modifier.fillMaxWidth().ecoMarquee()
                                )
                            }
                            if (idx < allPlaylists.lastIndex) {
                                HorizontalDivider(
                                    color = tokens.borderSubtle.copy(alpha = 0.30f),
                                    thickness = 0.5.dp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = newAllPlaylistName,
                            onValueChange = { newAllPlaylistName = it },
                            singleLine = true,
                            placeholder = { Text("Or new playlist name...", color = tokens.textMuted) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = tokens.textPrimary,
                                unfocusedTextColor = tokens.textPrimary,
                                focusedBorderColor = accentColor,
                                unfocusedBorderColor = tokens.borderSubtle
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    if (newAllPlaylistName.trim().isNotEmpty()) {
                        TextButton(
                            onClick = {
                                val title = newAllPlaylistName.trim()
                                musicViewModel.createPlaylistAndAddTracks(title, uiState.tracks)
                                newAllPlaylistName = ""
                                showAddAllPlaylistDialog = false
                            }
                        ) {
                            Text("Create & Add", color = accentColor, fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAddAllPlaylistDialog = false }) {
                        Text("Close", color = tokens.textSecondary)
                    }
                }
            )
        }

        // ── Track Options Bottom Sheet ───────────────────────────────────────
        optionsMenuTrack?.let { track ->
            val isLiked = track.id in likedTrackIds
            val isInQueue = playbackQueue.any { it.id == track.id }

            TrackOptionsBottomSheet(
                track = track,
                onDismiss = { optionsMenuTrack = null },
                onPlayNow = { musicViewModel.playTrack(track) },
                onPlayNext = { musicViewModel.playNext(track) },
                onAddToQueue = { musicViewModel.addToQueue(track) },
                onRemoveFromQueue = if (isInQueue) { { musicViewModel.removeTrackFromQueue(track) } } else null,
                onGoToAlbum = { },
                onGoToArtist = {
                    uiState.artistId?.let { id ->
                        optionsMenuTrack = null
                        navController.navigate("artist/$id")
                    }
                },
                isDownloaded = track.id in downloadedIds,
                downloadProgress = downloadProgressMap[track.id],
                onDownload = { musicViewModel.downloadTrack(track) },
                onDeleteDownload = { musicViewModel.deleteDownload(track) },
                isLiked = isLiked,
                onLikeToggle = { musicViewModel.toggleTrackLike(track) },
                onAddToPlaylist = { showPlaylistPickerTrack = track },
                onSetSleepTimer = { musicViewModel.setSleepTimer(it) },
                onSetSleepTimerAtEndOfTrack = { musicViewModel.setSleepTimerAtEndOfTrack() },
                onCancelSleepTimer = { musicViewModel.cancelSleepTimer() },
                sleepTimerRemaining = sleepTimerRemaining,
                onEqualizerClick = if (equalizerEnabled) { {} } else null
            )
        }

        showPlaylistPickerTrack?.let { track ->
            AddToPlaylistDialog(
                track = track,
                playlists = allPlaylists,
                onDismiss = { showPlaylistPickerTrack = null },
                onPlaylistSelected = { playlist ->
                    musicViewModel.addTrackToPlaylist(playlist.id, track)
                    showPlaylistPickerTrack = null
                },
                onCreatePlaylist = { name ->
                    musicViewModel.createPlaylist(name)
                }
            )
        }
    }
}

@Composable
private fun AlbumInlineAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "album_inline_action"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .scale(scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = tint.copy(alpha = 0.92f),
            fontFamily = InterFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AlbumDownloadInlineAction(
    isAllDownloaded: Boolean,
    downloadedCount: Int,
    totalCount: Int,
    activeProgress: Float?,
    hasTracks: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "album_download_action"
    )
    val tint = when {
        isAllDownloaded || activeProgress != null -> accentColor
        !hasTracks -> tokens.textMuted
        else -> tokens.textPrimary.copy(alpha = 0.88f)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .scale(scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier.size(22.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                activeProgress != null -> CircularProgressIndicator(
                    progress = { activeProgress },
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = accentColor
                )
                isAllDownloaded -> Icon(
                    imageVector = SimpIcons.DownloadDone,
                    contentDescription = "Downloaded",
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
                else -> Icon(
                    imageVector = SimpIcons.DownloadForOffline,
                    contentDescription = "Download Album",
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = when {
                activeProgress != null -> "${(activeProgress * 100).toInt()}%"
                isAllDownloaded -> "Offline"
                downloadedCount > 0 -> "$downloadedCount/$totalCount"
                else -> "Download"
            },
            color = tint.copy(alpha = 0.92f),
            fontFamily = InterFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AlbumPressIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    size: Dp,
    iconSize: Dp,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "album_icon_press"
    )
    Box(
        modifier = Modifier
            .size(size)
            .scale(scale)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun AlbumTrackRow(
    index: Int,
    track: Track,
    durationLabel: String,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    isPlaying: Boolean,
    showDivider: Boolean,
    activeColor: Color,
    onSwipeToAdd: () -> Unit,
    onOptionsClick: () -> Unit,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "album_track_scale"
    )

    SwipeToQueueBox(onAddToQueue = onSwipeToAdd) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .scale(scale)
                .background(if (isPlaying) activeColor.copy(alpha = 0.08f) else Color.Transparent)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = onClick
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AlbumHorizontalMargin, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.width(24.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (isPlaying) {
                        PlayingIndicator(color = activeColor)
                    } else {
                        Text(
                            text = index.toString(),
                            color = tokens.textMuted,
                            fontFamily = InterFontFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = if (isPlaying) activeColor else tokens.textPrimary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.5.sp,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().ecoMarquee()
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (track.isExplicit) {
                            Text(
                                text = "E",
                                color = tokens.textMuted,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .padding(end = 5.dp)
                                    .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(3.dp))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                        if (isDownloaded) {
                            Icon(
                                imageVector = SimpIcons.DownloadDone,
                                contentDescription = "Downloaded",
                                tint = activeColor,
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .size(13.dp)
                            )
                        } else if (downloadProgress != null) {
                            CircularProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .size(11.dp),
                                strokeWidth = 1.5.dp,
                                color = activeColor
                            )
                        }
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = InterFontFamily),
                            color = tokens.textSecondary,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                        )
                    }
                }

                if (durationLabel.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = durationLabel,
                        color = tokens.textMuted,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(
                    onClick = onOptionsClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = SimpIcons.ArtistMoreHoriz,
                        contentDescription = "Track options",
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (showDivider) {
                HorizontalDivider(
                    color = tokens.borderSubtle.copy(alpha = 0.30f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(start = 52.dp, end = AlbumHorizontalMargin)
                )
            }
        }
    }
}

@Composable
private fun AlbumSheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            color = tokens.textPrimary,
            fontFamily = InterFontFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatTotalAlbumDuration(tracks: List<Track>): String {
    val totalSec = tracks.sumOf { d ->
        if (d.duration > 0L) d.duration / 1000L else 0L
    }
    if (totalSec <= 0L) return ""
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        hours > 0 -> "${hours}h ${mins}m"
        mins > 0 -> "${mins}m ${secs}s"
        else -> "${secs}s"
    }
}

@Composable
private fun AlbumLoadingSkeleton() {
    val tokens = LocalEcoDotThemeTokens.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 64.dp, start = AlbumHorizontalMargin, end = AlbumHorizontalMargin),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(224.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(tokens.surfaceHighest)
        )
        Spacer(modifier = Modifier.height(20.dp))
        Box(
            modifier = Modifier
                .width(200.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(tokens.surfaceHighest)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(tokens.surfaceElevated)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(160.dp)
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(tokens.surface)
        )
        Spacer(modifier = Modifier.height(28.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(4) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(end = 18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(tokens.surfaceElevated)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(9.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(tokens.surface)
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(tokens.surfaceHighest)
            )
        }
        Spacer(modifier = Modifier.height(22.dp))
        HorizontalDivider(
            color = tokens.borderSubtle.copy(alpha = 0.45f),
            thickness = 0.6.dp
        )
        Spacer(modifier = Modifier.height(16.dp))
        repeat(5) { idx ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(tokens.surfaceElevated)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(tokens.surfaceHighest)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.38f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(tokens.surface)
                    )
                }
            }
            if (idx < 4) {
                HorizontalDivider(
                    color = tokens.borderSubtle.copy(alpha = 0.30f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(start = 32.dp)
                )
            }
        }
    }
}
