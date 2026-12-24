package com.example.ecodot.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PointF
import android.media.FaceDetector
import androidx.core.graphics.drawable.toBitmap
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.AddToPlaylistDialog
import com.example.ecodot.ui.components.EcoDotSymbolLoader
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.components.LocalWindowInfo
import com.example.ecodot.ui.components.PlayerLayoutMode
import com.example.ecodot.ui.components.PlayingIndicator
import com.example.ecodot.ui.components.SwipeToQueueBox
import com.example.ecodot.ui.components.TrackOptionsBottomSheet
import com.example.ecodot.ui.components.ecoMarquee
import com.example.ecodot.ui.theme.AddToQueue
import com.example.ecodot.ui.theme.ArtistBack
import com.example.ecodot.ui.theme.ArtistExternalLink
import com.example.ecodot.ui.theme.ArtistFollow
import com.example.ecodot.ui.theme.ArtistFollowing
import com.example.ecodot.ui.theme.ArtistMoreHoriz
import com.example.ecodot.ui.theme.ArtistRadio
import com.example.ecodot.ui.theme.ArtistShare
import com.example.ecodot.ui.theme.ChevronRight
import com.example.ecodot.ui.theme.DownloadDone
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.Pause
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.Shuffle
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Verified
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.ArtistCollection
import com.example.ecodot.ui.viewmodel.ArtistViewModel
import com.example.ecodot.ui.viewmodel.MusicViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder

private val ArtistHorizontalMargin = 20.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistProfileScreen(
    artistId: String,
    musicViewModel: MusicViewModel,
    navController: NavController,
    onWatchVideo: () -> Unit = {},
    viewModel: ArtistViewModel = viewModel()
) {
    val downloadProgressMap by musicViewModel.downloadProgress.collectAsState()
    val downloadedFileIds by musicViewModel.downloadedTrackIds.collectAsState()
    val likedTrackIds by musicViewModel.likedTrackIds.collectAsState()
    val allPlaylists by musicViewModel.allPlaylists.collectAsState()
    val playbackQueue by musicViewModel.playbackQueue.collectAsState()
    val sleepTimerRemaining by musicViewModel.sleepTimerRemaining.collectAsState()
    val equalizerEnabled by musicViewModel.eqEnabled.collectAsState()
    val currentTrack by musicViewModel.currentTrack.collectAsState()
    val isPlayingQueue by musicViewModel.isPlaying.collectAsState()
    val isFollowed by musicViewModel.isArtistFollowed(artistId).collectAsState(initial = false)
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    val scrollState = rememberLazyListState()

    var showAllPopular by remember { mutableStateOf(false) }
    var optionsMenuTrack by remember { mutableStateOf<Track?>(null) }
    var showPlaylistPicker by remember { mutableStateOf<Track?>(null) }
    var showBioDialog by remember { mutableStateOf(false) }

    val listenersText = remember(uiState.subscribers) {
        uiState.subscribers?.takeIf { it.isNotBlank() }?.let { raw ->
            if (raw.contains("subscriber", true) || raw.contains("listener", true)) raw else "$raw Subscribers"
        }
    }
    val viewsText = remember(uiState.views) {
        uiState.views?.takeIf { it.isNotBlank() }
    }

    val tokens = LocalEcoDotThemeTokens.current
    val accentColor = tokens.accent

    LaunchedEffect(artistId) {
        viewModel.loadArtist(artistId)
    }

    val downloadedIds = downloadedFileIds

    val showStickyTopBar by remember {
        derivedStateOf { scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 380 }
    }

    val shareArtist: () -> Unit = {
        val shareLink = if (artistId.startsWith("UC") || artistId.startsWith("FE")) {
            "https://music.youtube.com/channel/$artistId"
        } else {
            uiState.artistName
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, uiState.artistName)
            putExtra(Intent.EXTRA_TEXT, "Listen to ${uiState.artistName} on EcoDot\n$shareLink")
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "Share Artist")) }
    }

    val openArtistCollection: (ArtistCollection) -> Unit = { item ->
        val isArtistTarget = item.isArtist || item.id.startsWith("UC") || item.id.startsWith("FE")
        val isVideoTarget = item.isVideo || (!item.videoId.isNullOrBlank() && item.id.isBlank())
        when {
            isArtistTarget && item.id.isNotBlank() -> navController.navigate("artist/${item.id}")
            isVideoTarget && !item.videoId.isNullOrBlank() -> {
                val vid = item.videoId
                val videoTrack = Track(
                    id = vid,
                    title = item.title,
                    artist = uiState.artistName.ifBlank { "YouTube Video" },
                    album = "YouTube Video",
                    duration = 0L,
                    path = "ytvideo://$vid",
                    albumArtUri = item.thumbnailUrl,
                    isYouTube = true
                )
                musicViewModel.playTrack(videoTrack, isVideo = true)
                onWatchVideo()
            }
            item.id.isNotBlank() -> navController.navigate("album/${item.id}")
        }
    }

    val isThisArtistPlaying = isPlayingQueue && uiState.topTracks.any { it.id == currentTrack?.id }
    val windowInfo = LocalWindowInfo.current
    val isTwoPane = windowInfo.playerLayoutMode == PlayerLayoutMode.SIDE_BY_SIDE
    val bottomPad = LocalBottomContentPadding.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.toFloat().coerceAtLeast(320f)
    val defaultHeroHeightDp = if (windowInfo.isCompactHeight) 280f else 390f
    val heroAspectHint = if (isTwoPane) 1.75f else (screenWidthDp / defaultHeroHeightDp)
    var heroAlignment by remember(uiState.headerImageUrl) {
        mutableStateOf<Alignment>(BiasAlignment(0f, -0.35f))
    }

    LaunchedEffect(uiState.headerImageUrl, heroAspectHint) {
        val url = uiState.headerImageUrl ?: return@LaunchedEffect
        val detected = computeHeroFaceAlignment(context, url, heroAspectHint)
        if (detected != null) {
            heroAlignment = detected
        }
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

        if (uiState.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EcoDotSymbolLoader(accentColor = accentColor)
            }
        } else {
            val renderArtistHeroBanner: @Composable (Dp) -> Unit = { bannerHeight ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bannerHeight)
                        .then(
                            if (isTwoPane) Modifier.clip(RoundedCornerShape(20.dp)) else Modifier
                        )
                ) {
                    if (uiState.headerImageUrl != null) {
                        AsyncImage(
                            model = uiState.headerImageUrl,
                            contentDescription = uiState.artistName,
                            modifier = Modifier.fillMaxSize(),
                            alignment = heroAlignment,
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(accentColor.copy(alpha = 0.34f), tokens.background)
                                    )
                                )
                        )
                    }

                    // Seamless editorial scrim melting artwork directly into open canvas
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Black.copy(alpha = 0.36f),
                                        0.38f to Color.Transparent,
                                        0.72f to tokens.background.copy(alpha = 0.68f),
                                        1.0f to tokens.background
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(
                                horizontal = if (isTwoPane) 16.dp else ArtistHorizontalMargin,
                                vertical = if (isTwoPane) 14.dp else 12.dp
                            )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = SimpIcons.Verified,
                                contentDescription = "Verified artist",
                                tint = accentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "OFFICIAL ARTIST",
                                color = tokens.textPrimary.copy(alpha = 0.82f),
                                fontFamily = InterFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 1.4.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = uiState.artistName,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.8).sp,
                                fontSize = if (isTwoPane) 26.sp else 36.sp,
                                lineHeight = if (isTwoPane) 30.sp else 40.sp
                            ),
                            color = tokens.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        val metaParts = buildList {
                            listenersText?.let { add(it) }
                            viewsText?.let { add(it) }
                        }
                        if (metaParts.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = metaParts.joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                                fontSize = if (isTwoPane) 12.sp else 13.5.sp,
                                color = tokens.textSecondary,
                                fontWeight = FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Open-canvas action bar (zero container box, zero flat 2D borders)
            val renderArtistActionBar: @Composable () -> Unit = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isTwoPane) 8.dp else ArtistHorizontalMargin,
                            vertical = 12.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        ArtistInlineAction(
                            icon = if (isFollowed) SimpIcons.ArtistFollowing else SimpIcons.ArtistFollow,
                            label = if (isFollowed) "Following" else "Follow",
                            tint = if (isFollowed) accentColor else tokens.textPrimary.copy(alpha = 0.88f),
                            onClick = {
                                musicViewModel.toggleFollowArtist(
                                    artistId = artistId,
                                    name = uiState.artistName,
                                    imageUrl = uiState.headerImageUrl
                                )
                            }
                        )
                        ArtistInlineAction(
                            icon = SimpIcons.ArtistRadio,
                            label = "Radio",
                            tint = if (uiState.topTracks.isNotEmpty()) tokens.textPrimary.copy(alpha = 0.88f) else tokens.textMuted,
                            onClick = {
                                if (uiState.topTracks.isNotEmpty()) {
                                    musicViewModel.startArtistRadio(uiState.topTracks)
                                }
                            }
                        )
                        if (uiState.topTracks.isNotEmpty()) {
                            ArtistInlineAction(
                                icon = SimpIcons.AddToQueue,
                                label = "Queue",
                                tint = tokens.textPrimary.copy(alpha = 0.88f),
                                onClick = { musicViewModel.addTracksToQueue(uiState.topTracks) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (uiState.topTracks.isNotEmpty()) {
                        ArtistPressIconButton(
                            icon = SimpIcons.Shuffle,
                            contentDescription = "Shuffle",
                            tint = tokens.textPrimary.copy(alpha = 0.86f),
                            size = 42.dp,
                            iconSize = 22.dp,
                            onClick = {
                                musicViewModel.playQueue(
                                    tracks = uiState.topTracks.shuffled(),
                                    startIndex = 0,
                                    isShuffledQueue = true,
                                    originalOrder = uiState.topTracks
                                )
                            }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        // Single elevated play focal point with soft ambient depth
                        val playInteraction = remember { MutableInteractionSource() }
                        val playPressed by playInteraction.collectIsPressedAsState()
                        val playScale by animateFloatAsState(
                            targetValue = if (playPressed) 0.92f else 1f,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 480f),
                            label = "artist_play_scale"
                        )
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .scale(playScale)
                                .shadow(
                                    elevation = 14.dp,
                                    shape = CircleShape,
                                    ambientColor = accentColor.copy(alpha = 0.45f),
                                    spotColor = accentColor.copy(alpha = 0.35f)
                                )
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(accentColor, accentColor.copy(alpha = 0.82f))
                                    )
                                )
                                .clickable(
                                    interactionSource = playInteraction,
                                    indication = LocalIndication.current
                                ) {
                                    if (isThisArtistPlaying) {
                                        musicViewModel.controller.value?.pause()
                                    } else {
                                        musicViewModel.playQueue(uiState.topTracks, 0)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isThisArtistPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                                contentDescription = if (isThisArtistPlaying) "Pause" else "Play",
                                tint = tokens.onAccent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }

            val renderArtistFeedItems: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
                // ── Latest Release (Frameless editorial row) ──────────────────
                uiState.latestRelease?.let { release ->
                    item(key = "artist_latest_release") {
                        HorizontalDivider(
                            color = tokens.borderSubtle.copy(alpha = 0.45f),
                            thickness = 0.6.dp,
                            modifier = Modifier.padding(horizontal = ArtistHorizontalMargin, vertical = 4.dp)
                        )
                        ArtistSectionTitle("Latest Release")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openArtistCollection(release) }
                                .padding(horizontal = ArtistHorizontalMargin, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = release.thumbnailUrl,
                                contentDescription = release.title,
                                modifier = Modifier
                                    .size(74.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = listOfNotNull("NEW", release.type?.uppercase(), release.year).joinToString(" · "),
                                    color = accentColor,
                                    fontFamily = InterFontFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = release.title,
                                    color = tokens.textPrimary,
                                    fontFamily = poppinsFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    modifier = Modifier.fillMaxWidth().ecoMarquee()
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = SimpIcons.ChevronRight,
                                contentDescription = "Open release",
                                tint = tokens.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // ── Popular Tracks (Borderless aligned rows + subtle hairlines) ─
                if (uiState.topTracks.isNotEmpty()) {
                    item(key = "artist_popular_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = ArtistHorizontalMargin,
                                    end = ArtistHorizontalMargin,
                                    top = 24.dp,
                                    bottom = 8.dp
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Popular",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = poppinsFamily,
                                    fontSize = 20.sp,
                                    letterSpacing = (-0.3).sp
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary
                            )
                            if (uiState.topTracks.size > 5) {
                                Text(
                                    text = if (showAllPopular) "Show less" else "See all",
                                    color = accentColor,
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showAllPopular = !showAllPopular }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    val visibleTracks = if (showAllPopular) uiState.topTracks else uiState.topTracks.take(5)
                    items(
                        count = visibleTracks.size,
                        key = { idx -> "artist_track_${visibleTracks[idx].id}_$idx" }
                    ) { index ->
                        val track = visibleTracks[index]
                        ArtistTrackRow(
                            index = index + 1,
                            track = track,
                            isDownloaded = track.id in downloadedIds,
                            downloadProgress = downloadProgressMap[track.id],
                            isPlaying = currentTrack?.id == track.id,
                            showDivider = index < visibleTracks.lastIndex,
                            activeColor = accentColor,
                            onSwipeToAdd = { musicViewModel.addToQueue(track) },
                            onOptionsClick = { optionsMenuTrack = track },
                            onClick = { musicViewModel.playQueue(uiState.topTracks, index) }
                        )
                    }
                }

                // ── Discography Carousels (Frameless open-canvas cards) ───────
                val discography = uiState.albums.groupBy { it.type }
                discography.forEach { (type, itemsList) ->
                    if (itemsList.isNotEmpty()) {
                        item(key = "artist_disco_$type") {
                            ArtistSectionTitle(type, topPadding = 26.dp)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = ArtistHorizontalMargin),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(itemsList, key = { it.id.ifBlank { it.videoId.orEmpty() } }) { item ->
                                    ArtistCollectionCard(item) {
                                        openArtistCollection(item)
                                    }
                                }
                            }
                        }
                    }
                }

                // ── About (Open editorial section, zero card box) ─────────────
                if (uiState.bio.isNotEmpty() || listenersText != null || viewsText != null) {
                    item(key = "artist_about") {
                        Spacer(Modifier.height(28.dp))
                        HorizontalDivider(
                            color = tokens.borderSubtle.copy(alpha = 0.45f),
                            thickness = 0.6.dp,
                            modifier = Modifier.padding(horizontal = ArtistHorizontalMargin)
                        )
                        ArtistSectionTitle("About", topPadding = 20.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (uiState.bio.isNotEmpty()) {
                                        Modifier.clickable { showBioDialog = true }
                                    } else Modifier
                                )
                                .padding(horizontal = ArtistHorizontalMargin)
                                .padding(bottom = 12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                uiState.headerImageUrl?.let { imageUrl ->
                                    AsyncImage(
                                        model = imageUrl,
                                        contentDescription = uiState.artistName,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                    Spacer(Modifier.width(14.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = uiState.artistName,
                                            color = tokens.textPrimary,
                                            fontFamily = poppinsFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp,
                                            maxLines = 1,
                                            modifier = Modifier.weight(1f, fill = false).ecoMarquee()
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Icon(
                                            imageVector = SimpIcons.Verified,
                                            contentDescription = "Verified",
                                            tint = accentColor,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    val statsSummary = listOfNotNull(listenersText, viewsText).joinToString(" · ")
                                    if (statsSummary.isNotEmpty()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = statsSummary,
                                            color = tokens.textSecondary,
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (uiState.bio.isNotEmpty()) {
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = uiState.bio,
                                    color = tokens.textSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.5.sp,
                                    lineHeight = 21.sp,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = "Full biography",
                                        color = accentColor,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp
                                    )
                                    Icon(
                                        imageVector = SimpIcons.ArtistExternalLink,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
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
                        val bannerH = (maxHeight.value * 0.48f).coerceIn(135f, 220f).dp
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .padding(top = 56.dp, start = 12.dp, end = 12.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(0.40f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = bottomPad),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                renderArtistHeroBanner(bannerH)
                                renderArtistActionBar()
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            LazyColumn(
                                state = scrollState,
                                modifier = Modifier
                                    .weight(0.60f)
                                    .fillMaxHeight(),
                                contentPadding = PaddingValues(top = 4.dp, bottom = bottomPad),
                                content = renderArtistFeedItems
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
                        state = scrollState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomPad)
                    ) {
                        item(key = "artist_hero") {
                            renderArtistHeroBanner(if (windowInfo.isCompactHeight) 280.dp else 400.dp)
                        }
                        item(key = "artist_actions") {
                            renderArtistActionBar()
                        }
                        renderArtistFeedItems()
                    }
                }
            }
        }

        // ── Seamless Floating Header (No boxy rounded pill bar or 2D outlines) ─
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
                            text = uiState.artistName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = poppinsFamily,
                                fontSize = 16.sp
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp)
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
                            .clickable(onClick = shareArtist),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = SimpIcons.ArtistShare,
                            contentDescription = "Share Artist",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    if (showSolidBar && uiState.topTracks.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                                .clickable {
                                    if (isThisArtistPlaying) musicViewModel.controller.value?.pause()
                                    else musicViewModel.playQueue(uiState.topTracks, 0)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isThisArtistPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                                contentDescription = if (isThisArtistPlaying) "Pause" else "Play",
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

        // Track Options Bottom Sheet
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
                onGoToAlbum = { track.albumId?.let { id -> navController.navigate("album/$id") } },
                onGoToArtist = {},
                isDownloaded = track.id in downloadedIds,
                downloadProgress = downloadProgressMap[track.id],
                onDownload = { musicViewModel.downloadTrack(track) },
                onDeleteDownload = { musicViewModel.deleteDownload(track) },
                isLiked = isLiked,
                onLikeToggle = { musicViewModel.toggleTrackLike(track) },
                onAddToPlaylist = { showPlaylistPicker = track },
                onSetSleepTimer = { musicViewModel.setSleepTimer(it) },
                onSetSleepTimerAtEndOfTrack = { musicViewModel.setSleepTimerAtEndOfTrack() },
                onCancelSleepTimer = { musicViewModel.cancelSleepTimer() },
                sleepTimerRemaining = sleepTimerRemaining,
                onEqualizerClick = if (equalizerEnabled) { {} } else null
            )
        }

        showPlaylistPicker?.let { track ->
            AddToPlaylistDialog(
                track = track,
                playlists = allPlaylists,
                onDismiss = { showPlaylistPicker = null },
                onPlaylistSelected = { playlist ->
                    musicViewModel.addTrackToPlaylist(playlist.id, track)
                    showPlaylistPicker = null
                },
                onCreatePlaylist = { name -> musicViewModel.createPlaylist(name) }
            )
        }

        // Full Biography Modal Sheet
        if (showBioDialog) {
            ModalBottomSheet(
                onDismissRequest = { showBioDialog = false },
                containerColor = tokens.surfaceElevated,
                contentColor = tokens.textPrimary
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                ) {
                    Text(
                        text = "About ${uiState.artistName}",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = poppinsFamily),
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = uiState.bio,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                        color = tokens.textSecondary,
                        lineHeight = 23.sp
                    )
                    Spacer(Modifier.height(22.dp))
                    HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.45f), thickness = 0.6.dp)
                    Spacer(Modifier.height(14.dp))
                    val uriHandler = LocalUriHandler.current
                    val encodedName = URLEncoder.encode(uiState.artistName, "UTF-8")
                    val links = listOf(
                        "Search Instagram" to "https://www.google.com/search?q=$encodedName+instagram",
                        "Official Website" to "https://www.google.com/search?q=$encodedName+official"
                    )
                    links.forEach { (label, url) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { runCatching { uriHandler.openUri(url) } }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                color = tokens.textPrimary,
                                fontFamily = InterFontFamily,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Icon(
                                imageVector = SimpIcons.ArtistExternalLink,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun ArtistInlineAction(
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
        label = "artist_inline_action"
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
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ArtistPressIconButton(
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
        label = "artist_icon_press"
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
fun ArtistSectionTitle(title: String, topPadding: Dp = 18.dp) {
    val tokens = LocalEcoDotThemeTokens.current
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.copy(
            fontFamily = poppinsFamily,
            fontSize = 20.sp,
            letterSpacing = (-0.3).sp
        ),
        fontWeight = FontWeight.SemiBold,
        color = tokens.textPrimary,
        modifier = Modifier.padding(
            start = ArtistHorizontalMargin,
            end = ArtistHorizontalMargin,
            top = topPadding,
            bottom = 12.dp
        )
    )
}

@Composable
fun ArtistTrackRow(
    index: Int,
    track: Track,
    isDownloaded: Boolean = false,
    downloadProgress: Float? = null,
    isPlaying: Boolean = false,
    showDivider: Boolean = true,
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
        label = "artist_track_press"
    )

    val durationText = remember(track.duration) {
        val rawSec = when {
            track.duration > 10_000L -> track.duration / 1000L
            track.duration > 0L -> track.duration
            else -> 0L
        }
        if (rawSec <= 0L) "" else String.format("%d:%02d", rawSec / 60, rawSec % 60)
    }

    SwipeToQueueBox(onAddToQueue = onSwipeToAdd) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .scale(scale)
                .background(if (isPlaying) activeColor.copy(alpha = 0.08f) else Color.Transparent)
                .clickable(
                    onClick = onClick,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ArtistHorizontalMargin, vertical = 10.dp),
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
                Spacer(Modifier.width(8.dp))
                AsyncImage(
                    model = track.albumArtUri,
                    contentDescription = null,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.width(12.dp))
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
                    Spacer(Modifier.height(2.dp))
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
                        val sub = track.album.takeIf { it.isNotBlank() && it != "Unknown" } ?: track.artist
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = InterFontFamily),
                            color = tokens.textSecondary,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                        )
                    }
                }
                if (durationText.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = durationText,
                        color = tokens.textMuted,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(4.dp))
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
                    modifier = Modifier.padding(start = 112.dp, end = ArtistHorizontalMargin)
                )
            }
        }
    }
}

@Composable
fun ArtistCollectionCard(item: ArtistCollection, onClick: () -> Unit) {
    val tokens = LocalEcoDotThemeTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 460f),
        label = "card_scale"
    )
    val cardWidth = if (item.isVideo) 220.dp else 142.dp
    val imageHeight = if (item.isVideo) 124.dp else 142.dp

    // Frameless artwork/portrait/video card
    Column(
        horizontalAlignment = if (item.isArtist) Alignment.CenterHorizontally else Alignment.Start,
        modifier = Modifier
            .width(cardWidth)
            .scale(scale)
            .clickable(
                onClick = onClick,
                interactionSource = interactionSource,
                indication = null
            )
            .padding(bottom = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = cardWidth, height = imageHeight)
                .clip(if (item.isArtist) CircleShape else RoundedCornerShape(12.dp))
                .background(tokens.surfaceElevated)
        ) {
            AsyncImage(
                model = item.thumbnailUrl,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            if (item.isVideo) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.58f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = SimpIcons.PlayArrow,
                        contentDescription = "Play video",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            color = tokens.textPrimary,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            maxLines = 1,
            textAlign = if (item.isArtist) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.fillMaxWidth().ecoMarquee()
        )
        val meta = if (item.isArtist || item.isVideo) {
            item.year.orEmpty()
        } else {
            listOfNotNull(item.year, item.type).joinToString(" · ")
        }
        if (meta.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = meta,
                color = tokens.textSecondary,
                fontFamily = InterFontFamily,
                fontSize = 11.5.sp,
                maxLines = 1,
                textAlign = if (item.isArtist) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.fillMaxWidth().ecoMarquee()
            )
        }
    }
}

private suspend fun computeHeroFaceAlignment(
    context: Context,
    url: String,
    containerAspect: Float
): Alignment? = withContext(Dispatchers.Default) {
    var src: Bitmap? = null
    var rgb565: Bitmap? = null
    try {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(320)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request)
        val drawable = (result as? SuccessResult)?.drawable ?: return@withContext null
        val loaded = drawable.toBitmap()
        src = loaded
        val evenW = if (loaded.width % 2 == 0) loaded.width else (loaded.width - 1).coerceAtLeast(2)
        val h = loaded.height.coerceAtLeast(2)
        val prepared = if (loaded.config == Bitmap.Config.RGB_565 && loaded.width == evenW) {
            loaded
        } else {
            val scaled = if (loaded.width != evenW) Bitmap.createScaledBitmap(loaded, evenW, h, true) else loaded
            val copy = scaled.copy(Bitmap.Config.RGB_565, false)
            if (scaled !== loaded) scaled.recycle()
            rgb565 = copy
            copy
        }
        val detector = FaceDetector(prepared.width, prepared.height, 2)
        val faces = arrayOfNulls<FaceDetector.Face>(2)
        val count = detector.findFaces(prepared, faces)
        val best = faces.take(count).filterNotNull().maxByOrNull { it.confidence() }
            ?: return@withContext null
        if (best.confidence() < 0.35f) return@withContext null

        val mid = PointF()
        best.getMidPoint(mid)
        val fx = (mid.x / prepared.width.toFloat()).coerceIn(0f, 1f)
        val fy = (mid.y / prepared.height.toFloat()).coerceIn(0f, 1f)
        val imgAspect = prepared.width.toFloat() / prepared.height.toFloat()
        val safeContainer = containerAspect.coerceAtLeast(0.4f)
        val targetX = 0.5f
        val targetY = 0.38f

        var biasX = 0f
        var biasY = -0.35f
        if (imgAspect > safeContainer + 0.02f) {
            val visibleW = (safeContainer / imgAspect).coerceIn(0.05f, 1f)
            val slackW = (1f - visibleW).coerceAtLeast(0.001f)
            val leftFrac = (fx - targetX * visibleW).coerceIn(0f, slackW)
            biasX = ((2f * leftFrac / slackW) - 1f).coerceIn(-1f, 1f)
            biasY = 0f
        } else if (safeContainer > imgAspect + 0.02f) {
            val visibleH = (imgAspect / safeContainer).coerceIn(0.05f, 1f)
            val slackH = (1f - visibleH).coerceAtLeast(0.001f)
            val topFrac = (fy - targetY * visibleH).coerceIn(0f, slackH)
            biasY = ((2f * topFrac / slackH) - 1f).coerceIn(-1f, 1f)
            biasX = 0f
        }
        BiasAlignment(biasX, biasY)
    } catch (_: Throwable) {
        null
    } finally {
        if (rgb565 != null && rgb565 !== src && !rgb565.isRecycled) {
            runCatching { rgb565.recycle() }
        }
    }
}
