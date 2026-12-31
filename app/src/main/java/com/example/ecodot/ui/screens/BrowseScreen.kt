@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.example.ecodot.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.remote.HomeMediaItem
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.AddToPlaylistDialog
import com.example.ecodot.ui.components.EcoDotLoadingIndicator
import com.example.ecodot.ui.components.ExplicitBadge
import com.example.ecodot.ui.components.HomeLiveBadge
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.components.LocalWindowInfo
import com.example.ecodot.ui.components.PlayingIndicator
import com.example.ecodot.ui.components.ResilientHomeImage
import com.example.ecodot.ui.components.SwipeToQueueBox
import com.example.ecodot.ui.components.TrackOptionsBottomSheet
import com.example.ecodot.ui.theme.ArrowBack
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.MoreVert
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.Refresh
import com.example.ecodot.ui.theme.Shuffle
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.Album
import com.example.ecodot.ui.viewmodel.Artist
import com.example.ecodot.ui.viewmodel.MusicViewModel

private enum class BrowseFilterTab(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists"),
    VIDEOS("Videos")
}

/**
 * Editorial, container-free "More" / Category Browse page displaying Songs, Albums,
 * Playlists, Music Videos, and Artists for any Home shelf or Mood/Genre card.
 */
@Composable
fun BrowseScreen(
    viewModel: MusicViewModel,
    navController: NavController,
    onWatchVideo: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.browsePageState.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val downloadedTrackIds by viewModel.downloadedTrackIds.collectAsState()
    val likedTrackIds by viewModel.likedTrackIds.collectAsState()
    val downloadProgressMap by viewModel.downloadProgress.collectAsState()

    var selectedTab by remember(state.title) { mutableStateOf(BrowseFilterTab.ALL) }
    var longPressedTrack by remember { mutableStateOf<Track?>(null) }
    var showPlaylistPicker by remember { mutableStateOf<Track?>(null) }

    val availableTabs = remember(state) {
        buildList {
            add(BrowseFilterTab.ALL)
            if (state.songs.isNotEmpty()) add(BrowseFilterTab.SONGS)
            if (state.albums.isNotEmpty()) add(BrowseFilterTab.ALBUMS)
            if (state.playlists.isNotEmpty()) add(BrowseFilterTab.PLAYLISTS)
            if (state.videos.isNotEmpty()) add(BrowseFilterTab.VIDEOS)
        }
    }

    val tokens = LocalEcoDotThemeTokens.current
    val view = LocalView.current
    val bottomPad = LocalBottomContentPadding.current
    val listState = rememberLazyListState()

    val showCollapsedTitle by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120
        }
    }

    LaunchedEffect(state.title, state.browseId, state.moodFilterName, selectedTab) {
        listState.scrollToItem(0)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        EcoDotAmbientBackdrop(
            isPlaying = tokens.isPlaying,
            drawBaseBackground = false,
            topIntensity = 0.85f,
            modifier = Modifier.fillMaxSize()
        )

        AdaptiveCenteredBox(
            maxWidth = 920.dp,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .displayCutoutPadding()
                    .statusBarsPadding()
            ) {
                // Minimal uncluttered top bar (title fades in smoothly once hero scrolls off)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BrowseCircleIconButton(
                        onClick = { navController.popBackStack() }
                    ) {
                        Icon(
                            imageVector = SimpIcons.ArrowBack,
                            contentDescription = "Back",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showCollapsedTitle,
                            enter = fadeIn(tween(180)),
                            exit = fadeOut(tween(120))
                        ) {
                            Text(
                                text = state.title.ifBlank { "Explore" },
                                fontFamily = poppinsFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    BrowseCircleIconButton(
                        onClick = { viewModel.refreshBrowsePage() }
                    ) {
                        Icon(
                            imageVector = SimpIcons.Refresh,
                            contentDescription = "Refresh",
                            tint = tokens.textPrimary.copy(alpha = 0.90f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                val hasAnyContent = state.songs.isNotEmpty() ||
                    state.albums.isNotEmpty() ||
                    state.playlists.isNotEmpty() ||
                    state.videos.isNotEmpty() ||
                    state.artists.isNotEmpty()

                if (state.isLoading && hasAnyContent) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = tokens.accent,
                        trackColor = Color.Transparent
                    )
                }

                if (state.isLoading && !hasAnyContent) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        EcoDotLoadingIndicator(
                            color = tokens.accent,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = bottomPad + 28.dp)
                    ) {
                        // Editorial Hero Header
                        item(key = "browse_hero") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .padding(top = 6.dp, bottom = 14.dp)
                            ) {
                                Text(
                                    text = state.title.ifBlank { "Explore" },
                                    fontFamily = poppinsFamily,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.5).sp,
                                    lineHeight = 33.sp,
                                    color = tokens.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (!state.strapline.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = state.strapline!!
                                            .trim()
                                            .lowercase()
                                            .replaceFirstChar { it.uppercase() },
                                        fontFamily = InterFontFamily,
                                        fontSize = 13.5.sp,
                                        color = tokens.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (state.songs.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        BrowseActionPill(
                                            label = "Play all",
                                            containerColor = tokens.accent,
                                            contentColor = tokens.onAccent,
                                            icon = {
                                                Icon(
                                                    imageVector = SimpIcons.PlayArrow,
                                                    contentDescription = null,
                                                    tint = tokens.onAccent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                viewModel.playQueue(state.songs, startIndex = 0)
                                            }
                                        )
                                        BrowseActionPill(
                                            label = "Shuffle",
                                            containerColor = tokens.textPrimary.copy(alpha = 0.09f),
                                            contentColor = tokens.textPrimary,
                                            icon = {
                                                Icon(
                                                    imageVector = SimpIcons.Shuffle,
                                                    contentDescription = null,
                                                    tint = tokens.textPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            onClick = {
                                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                viewModel.playQueue(state.songs.shuffled(), startIndex = 0)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Borderless tonal filter pills
                        if (availableTabs.size > 1) {
                            item(key = "browse_filter_tabs") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 20.dp)
                                        .padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    availableTabs.forEach { tab ->
                                        val isSelected = selectedTab == tab
                                        val bgColor by animateColorAsState(
                                            targetValue = if (isSelected) tokens.textPrimary else tokens.textPrimary.copy(alpha = 0.08f),
                                            animationSpec = tween(180),
                                            label = "browseChipBg"
                                        )
                                        val fgColor by animateColorAsState(
                                            targetValue = if (isSelected) tokens.background else tokens.textSecondary,
                                            animationSpec = tween(180),
                                            label = "browseChipFg"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(bgColor)
                                                .clickable {
                                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                    selectedTab = tab
                                                }
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = tab.label,
                                                fontFamily = InterFontFamily,
                                                color = fgColor,
                                                fontSize = 13.sp,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 1. Songs (container-free rows, static ellipsis, single More icon)
                        val showSongs = selectedTab == BrowseFilterTab.ALL || selectedTab == BrowseFilterTab.SONGS
                        if (showSongs && state.songs.isNotEmpty()) {
                            item(key = "browse_songs_header") {
                                BrowseSectionHeader(
                                    title = "Songs",
                                    actionLabel = if (selectedTab == BrowseFilterTab.ALL && state.songs.size > 8) {
                                        "See all"
                                    } else null,
                                    onActionClick = { selectedTab = BrowseFilterTab.SONGS }
                                )
                            }
                            val songLimit = if (selectedTab == BrowseFilterTab.ALL) 8 else state.songs.size
                            itemsIndexed(
                                items = state.songs.take(songLimit),
                                key = { idx, track -> "bsong_${idx}_${track.id}" }
                            ) { _, track ->
                                SwipeToQueueBox(
                                    onAddToQueue = { viewModel.addToQueue(track) }
                                ) {
                                    BrowseTrackRow(
                                        track = track,
                                        isPlaying = isPlaying && currentTrack?.id == track.id,
                                        isCurrentTrack = currentTrack?.id == track.id,
                                        onClick = { viewModel.playTrack(track) },
                                        onMoreClick = { longPressedTrack = track }
                                    )
                                }
                            }
                            if (selectedTab == BrowseFilterTab.ALL && state.songs.size > 8) {
                                item(key = "browse_see_all_songs") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = "Show all ${state.songs.size} songs",
                                            fontFamily = InterFontFamily,
                                            color = tokens.textPrimary,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(tokens.textPrimary.copy(alpha = 0.08f))
                                                .clickable { selectedTab = BrowseFilterTab.SONGS }
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // 2. Albums
                        val showAlbums = selectedTab == BrowseFilterTab.ALL || selectedTab == BrowseFilterTab.ALBUMS
                        if (showAlbums && state.albums.isNotEmpty()) {
                            item(key = "browse_albums_section") {
                                BrowseSectionHeader(title = "Albums")
                                SimpLazyRow {
                                    itemsIndexed(
                                        items = state.albums,
                                        key = { idx, album -> "balbum_${idx}_${album.id ?: album.title}" }
                                    ) { _, album ->
                                        BrowseAlbumTile(
                                            album = album,
                                            onClick = { album.id?.let { id -> navController.navigate("album/$id") } }
                                        )
                                    }
                                }
                            }
                        }

                        // 3. Playlists
                        val showPlaylists = selectedTab == BrowseFilterTab.ALL || selectedTab == BrowseFilterTab.PLAYLISTS
                        if (showPlaylists && state.playlists.isNotEmpty()) {
                            item(key = "browse_playlists_section") {
                                BrowseSectionHeader(title = "Playlists")
                                SimpLazyRow {
                                    itemsIndexed(
                                        items = state.playlists,
                                        key = { idx, pl -> "bpl_${idx}_${pl.id}" }
                                    ) { _, pl ->
                                        BrowsePlaylistTile(
                                            item = pl,
                                            onClick = { navController.navigate("album/${pl.id}") }
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Music Videos
                        val showVideos = selectedTab == BrowseFilterTab.ALL || selectedTab == BrowseFilterTab.VIDEOS
                        if (showVideos && state.videos.isNotEmpty()) {
                            item(key = "browse_videos_section") {
                                BrowseSectionHeader(title = "Videos")
                                SimpLazyRow {
                                    itemsIndexed(
                                        items = state.videos,
                                        key = { idx, vid -> "bvid_${idx}_${vid.id}" }
                                    ) { _, vid ->
                                        BrowseVideoTile(
                                            video = vid,
                                            onClick = {
                                                val videoTrack = Track(
                                                    id = vid.id,
                                                    title = vid.title,
                                                    artist = vid.subtitle.ifBlank { "YouTube Video" },
                                                    album = "YouTube Video",
                                                    albumArtUri = vid.thumbnailUrl,
                                                    duration = 0,
                                                    path = "ytvideo://${vid.id}",
                                                    isYouTube = true
                                                )
                                                viewModel.playTrack(videoTrack, isVideo = true)
                                                onWatchVideo()
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // 5. Artists
                        if (selectedTab == BrowseFilterTab.ALL && state.artists.isNotEmpty()) {
                            item(key = "browse_artists_section") {
                                BrowseSectionHeader(title = "Artists")
                                SimpLazyRow {
                                    itemsIndexed(
                                        items = state.artists,
                                        key = { idx, a -> "bart_${idx}_${a.id.ifBlank { a.name }}" }
                                    ) { _, artist ->
                                        BrowseArtistCircle(
                                            artist = artist,
                                            onClick = {
                                                if (artist.id.startsWith("UC")) {
                                                    navController.navigate("artist/${artist.id}")
                                                } else {
                                                    viewModel.performSearch(artist.name, type = "Artists")
                                                    navController.navigate("search")
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (!state.isLoading && !hasAnyContent) {
                            item(key = "browse_empty") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 72.dp, horizontal = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Nothing loaded yet",
                                        fontFamily = poppinsFamily,
                                        color = tokens.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 17.sp
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Check your connection and try refreshing.",
                                        fontFamily = InterFontFamily,
                                        color = tokens.textSecondary,
                                        textAlign = TextAlign.Center,
                                        fontSize = 13.5.sp
                                    )
                                    Spacer(modifier = Modifier.height(18.dp))
                                    BrowseActionPill(
                                        label = "Refresh",
                                        containerColor = tokens.textPrimary.copy(alpha = 0.10f),
                                        contentColor = tokens.textPrimary,
                                        onClick = { viewModel.refreshBrowsePage() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        longPressedTrack?.let { track ->
            val isDownloaded = track.id in downloadedTrackIds
            val downloadProgress = downloadProgressMap[track.id]
            val isLiked = track.id in likedTrackIds
            val isInQueue = viewModel.playbackQueue.collectAsState().value.any { it.id == track.id }

            TrackOptionsBottomSheet(
                track = track,
                onDismiss = { longPressedTrack = null },
                onPlayNext = { viewModel.playNext(track) },
                onAddToQueue = { viewModel.addToQueue(track) },
                onRemoveFromQueue = if (isInQueue) { { viewModel.removeTrackFromQueue(track) } } else null,
                onGoToAlbum = {
                    longPressedTrack = null
                    if (!track.albumId.isNullOrEmpty()) navController.navigate("album/${track.albumId}")
                },
                onGoToArtist = {
                    longPressedTrack = null
                    if (!track.artistId.isNullOrEmpty()) navController.navigate("artist/${track.artistId}")
                },
                isDownloaded = isDownloaded,
                downloadProgress = downloadProgress,
                onDownload = { viewModel.downloadTrack(track) },
                onDeleteDownload = { viewModel.deleteDownload(track) },
                isLiked = isLiked,
                onLikeToggle = { viewModel.toggleTrackLike(track) },
                onAddToPlaylist = {
                    longPressedTrack = null
                    showPlaylistPicker = track
                }
            )
        }

        showPlaylistPicker?.let { track ->
            val playlists by viewModel.allPlaylists.collectAsState()
            AddToPlaylistDialog(
                track = track,
                playlists = playlists,
                onDismiss = { showPlaylistPicker = null },
                onPlaylistSelected = { playlist ->
                    viewModel.addTrackToPlaylist(playlist.id, track)
                    showPlaylistPicker = null
                },
                onCreatePlaylist = { name -> viewModel.createPlaylist(name) }
            )
        }
    }
}

@Composable
private fun BrowseCircleIconButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "browseIconScale"
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(tokens.textPrimary.copy(alpha = 0.08f))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun BrowseActionPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
        label = "browsePillScale"
    )
    Row(
        modifier = Modifier
            .height(40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(containerColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = if (icon != null) 18.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon?.invoke()
        Text(
            text = label,
            fontFamily = InterFontFamily,
            color = contentColor,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun BrowseSectionHeader(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontFamily = poppinsFamily,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.25).sp,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            Text(
                text = actionLabel,
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = tokens.textSecondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun BrowseTrackRow(
    track: Track,
    isPlaying: Boolean,
    isCurrentTrack: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "browseRowScale"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                },
                onLongClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onMoreClick()
                }
            )
            .padding(start = 20.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.textPrimary.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center
        ) {
            ResilientHomeImage(
                url = track.albumArtUri,
                contentDescription = track.title,
                fallbackLabel = track.title,
                requestWidth = 200,
                requestHeight = 200,
                modifier = Modifier.fillMaxSize()
            )
            if (isCurrentTrack) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.46f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPlaying) {
                        PlayingIndicator(color = tokens.accent)
                    } else {
                        Icon(
                            imageVector = SimpIcons.PlayArrow,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = track.title,
                fontFamily = poppinsFamily,
                fontSize = 15.sp,
                fontWeight = if (isCurrentTrack) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isCurrentTrack) tokens.accent else tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.isExplicit || track.title.contains("explicit", true)) {
                    ExplicitBadge(
                        modifier = Modifier.padding(end = 5.dp),
                        tint = tokens.textMuted
                    )
                }
                Text(
                    text = track.artist.ifBlank { "Unknown Artist" },
                    fontFamily = InterFontFamily,
                    fontSize = 12.5.sp,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onMoreClick()
            },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = SimpIcons.MoreVert,
                contentDescription = "Track options",
                tint = tokens.textMuted,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun BrowseAlbumTile(
    album: Album,
    onClick: () -> Unit
) {
    val tileSize = if (LocalWindowInfo.current.isCompactHeight) 120.dp else 148.dp
    val tokens = LocalEcoDotThemeTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 480f),
        label = "browseAlbumScale"
    )
    Column(
        modifier = Modifier
            .width(tileSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        ResilientHomeImage(
            url = album.artUri,
            contentDescription = album.title,
            fallbackLabel = album.title,
            requestWidth = 420,
            requestHeight = 420,
            modifier = Modifier
                .size(tileSize)
                .clip(RoundedCornerShape(14.dp))
                .background(tokens.textPrimary.copy(alpha = 0.06f))
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = album.title,
            fontFamily = poppinsFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 18.sp,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (album.artist.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = album.artist,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BrowsePlaylistTile(
    item: HomeMediaItem,
    onClick: () -> Unit
) {
    val tileSize = if (LocalWindowInfo.current.isCompactHeight) 120.dp else 148.dp
    val tokens = LocalEcoDotThemeTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 480f),
        label = "browsePlaylistScale"
    )
    Column(
        modifier = Modifier
            .width(tileSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        ResilientHomeImage(
            url = item.thumbnailUrl,
            contentDescription = item.title,
            fallbackLabel = item.title,
            requestWidth = 420,
            requestHeight = 420,
            modifier = Modifier
                .size(tileSize)
                .clip(RoundedCornerShape(14.dp))
                .background(tokens.textPrimary.copy(alpha = 0.06f))
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.title,
            fontFamily = poppinsFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 18.sp,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (item.subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.subtitle,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BrowseVideoTile(
    video: HomeMediaItem,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 480f),
        label = "browseVideoScale"
    )
    Column(
        modifier = Modifier
            .width(248.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(139.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(tokens.textPrimary.copy(alpha = 0.06f))
        ) {
            ResilientHomeImage(
                url = video.thumbnailUrl,
                contentDescription = video.title,
                fallbackLabel = video.title,
                requestWidth = 640,
                requestHeight = 360,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f))
                        )
                    )
            )
            if (video.isLive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    HomeLiveBadge()
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = SimpIcons.PlayArrow,
                    contentDescription = "Play video",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = video.title,
            fontFamily = poppinsFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 18.sp,
            color = tokens.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (video.subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = video.subtitle,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BrowseArtistCircle(
    artist: Artist,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 480f),
        label = "browseArtistScale"
    )
    Column(
        modifier = Modifier
            .width(112.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ResilientHomeImage(
            url = artist.imageUrl,
            contentDescription = artist.name,
            fallbackLabel = artist.name,
            requestWidth = 300,
            requestHeight = 300,
            modifier = Modifier
                .size(104.dp)
                .clip(CircleShape)
                .background(tokens.textPrimary.copy(alpha = 0.06f))
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = artist.name,
            fontFamily = poppinsFamily,
            color = tokens.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
