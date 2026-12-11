package com.example.ecodot.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ecodot.ui.components.LiquidGlassCard
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.components.LocalLiquidGlassEnabled
import com.example.ecodot.ui.components.LocalWindowInfo
import com.example.ecodot.ui.components.PlayerLayoutMode
import com.example.ecodot.ui.components.PlayingIndicator
import com.example.ecodot.ui.components.SwipeToQueueBox
import com.example.ecodot.ui.components.TrackOptionsBottomSheet
import com.example.ecodot.ui.components.liquidGlass
import com.example.ecodot.ui.theme.Add
import com.example.ecodot.ui.theme.AddToQueue
import com.example.ecodot.ui.theme.ArrowBack
import com.example.ecodot.ui.theme.CameraAlt
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.ChevronRight
import com.example.ecodot.ui.theme.DownloadDone
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.Language
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.MoreVert
import com.example.ecodot.ui.theme.Pause
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.Radio
import com.example.ecodot.ui.theme.Share
import com.example.ecodot.ui.theme.Shuffle
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Verified
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.ArtistCollection
import com.example.ecodot.ui.viewmodel.ArtistViewModel
import com.example.ecodot.ui.viewmodel.MusicViewModel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.net.URLEncoder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistProfileScreen(
    artistId: String,
    musicViewModel: MusicViewModel,
    navController: NavController,
    viewModel: ArtistViewModel = viewModel()
) {
    val downloadProgressMap by musicViewModel.downloadProgress.collectAsState()
    val downloadedTracks by musicViewModel.downloadedTracks.collectAsState()
    val downloadedFileIds by musicViewModel.downloadedTrackIds.collectAsState()
    val likedTrackIds by musicViewModel.likedTrackIds.collectAsState()
    val allPlaylists by musicViewModel.allPlaylists.collectAsState()
    val currentTrack by musicViewModel.currentTrack.collectAsState()
    val isPlayingQueue by musicViewModel.isPlaying.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val context = LocalContext.current

    val scrollState = rememberLazyListState()
    val artistHazeState = remember { HazeState() }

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

    val downloadedIds = remember(downloadedTracks, downloadedFileIds) {
        downloadedTracks.mapTo(HashSet()) { it.id }.apply { addAll(downloadedFileIds) }
    }

    val showStickyTopBar by remember {
        derivedStateOf { scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 440 }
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

    val isThisArtistPlaying = isPlayingQueue && uiState.topTracks.any { it.id == currentTrack?.id }
    val windowInfo = LocalWindowInfo.current
    val isTwoPane = windowInfo.playerLayoutMode == PlayerLayoutMode.SIDE_BY_SIDE
    val bottomPad = LocalBottomContentPadding.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        EcoDotAmbientBackdrop(
            isPlaying = tokens.isPlaying,
            drawBaseBackground = false,
            topIntensity = 0.82f
        )
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .displayCutoutPadding()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(modifier = Modifier.widthIn(max = if (isTwoPane) 1120.dp else 920.dp).fillMaxWidth()) {
                if (isTwoPane || showStickyTopBar) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(tokens.surfaceElevated.copy(alpha = 0.94f))
                            .border(0.75.dp, tokens.borderSubtle, RoundedCornerShape(22.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { navController.popBackStack() },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(SimpIcons.ArrowBack, "Back", tint = tokens.textPrimary)
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = uiState.artistName,
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = poppinsFamily),
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = shareArtist, modifier = Modifier.size(36.dp)) {
                                Icon(SimpIcons.Share, "Share", tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
                            }
                            if (uiState.topTracks.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = {
                                        if (isThisArtistPlaying) musicViewModel.controller.value?.pause()
                                        else musicViewModel.playQueue(uiState.topTracks, 0)
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                ) {
                                    Icon(
                                        imageVector = if (isThisArtistPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                                        contentDescription = "Play",
                                        tint = tokens.onAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { navController.popBackStack() },
                            color = Color.Black.copy(alpha = 0.44f),
                            shape = CircleShape,
                            border = BorderStroke(0.8.dp, tokens.borderStrong),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(SimpIcons.ArrowBack, "Back", tint = tokens.textPrimary, modifier = Modifier.size(20.dp))
                            }
                        }

                        Surface(
                            onClick = shareArtist,
                            color = Color.Black.copy(alpha = 0.44f),
                            shape = CircleShape,
                            border = BorderStroke(0.8.dp, tokens.borderStrong),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(SimpIcons.Share, "Share", tint = tokens.textPrimary, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
                }
            }
        }
    ) { padding ->
        if (uiState.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = accentColor)
            }
        } else {
            val renderArtistHeroBanner: @Composable (Dp) -> Unit = { bannerHeight ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bannerHeight)
                        .then(
                            if (isTwoPane) {
                                Modifier
                                    .clip(RoundedCornerShape(22.dp))
                                    .border(0.8.dp, tokens.borderSubtle, RoundedCornerShape(22.dp))
                            } else Modifier
                        )
                ) {
                    if (uiState.headerImageUrl != null) {
                        AsyncImage(
                            model = uiState.headerImageUrl,
                            contentDescription = uiState.artistName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(accentColor.copy(alpha = 0.40f), tokens.surfaceElevated)
                                    )
                                )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Black.copy(alpha = 0.42f),
                                        0.45f to Color.Transparent,
                                        0.8f to tokens.background.copy(alpha = 0.78f),
                                        1.0f to tokens.background
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = if (isTwoPane) 16.dp else 22.dp, vertical = if (isTwoPane) 12.dp else 16.dp)
                    ) {
                        Surface(
                            color = accentColor.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(0.6.dp, accentColor.copy(alpha = 0.45f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    SimpIcons.Verified,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "OFFICIAL ARTIST",
                                    color = tokens.textPrimary.copy(alpha = 0.9f),
                                    fontFamily = InterFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 1.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(if (isTwoPane) 4.dp else 6.dp))

                        Text(
                            text = uiState.artistName,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.6).sp,
                                fontSize = if (isTwoPane) 24.sp else 34.sp,
                                lineHeight = if (isTwoPane) 28.sp else 38.sp
                            ),
                            color = tokens.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        val metaParts = buildList {
                            listenersText?.let { add(it) }
                            viewsText?.let { add(it) }
                            if (uiState.topTracks.isNotEmpty()) add("${uiState.topTracks.size} top songs")
                        }
                        if (metaParts.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(if (isTwoPane) 3.dp else 6.dp))
                            Text(
                                text = metaParts.joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                                fontSize = if (isTwoPane) 12.sp else 14.sp,
                                color = tokens.textSecondary,
                                fontWeight = FontWeight.Normal
                            )
                        }
                    }
                }
            }

            val renderArtistActionCard: @Composable () -> Unit = {
                val isFollowed by musicViewModel.isArtistFollowed(artistId).collectAsState(initial = false)
                LiquidGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isTwoPane) 4.dp else 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(22.dp),
                    tintColor = tokens.surfaceElevated,
                    specularAlpha = 0.24f,
                    hazeState = null
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Shuffle button
                        Surface(
                            onClick = {
                                if (uiState.topTracks.isNotEmpty()) {
                                    musicViewModel.playQueue(uiState.topTracks.shuffled(), 0)
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = accentColor,
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(SimpIcons.Shuffle, null, tint = tokens.onAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Shuffle", color = tokens.onAccent, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                            }
                        }

                        // Radio button
                        Surface(
                            onClick = {
                                if (uiState.topTracks.isNotEmpty()) {
                                    musicViewModel.startArtistRadio(uiState.topTracks)
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(0.7.dp, tokens.borderStrong),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(SimpIcons.Radio, null, tint = accentColor, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Radio", color = tokens.textPrimary, fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 12.5.sp)
                            }
                        }

                        // Follow / Following button
                        Surface(
                            onClick = {
                                musicViewModel.toggleFollowArtist(
                                    artistId = artistId,
                                    name = uiState.artistName,
                                    imageUrl = uiState.headerImageUrl
                                )
                            },
                            shape = RoundedCornerShape(50),
                            color = if (isFollowed) Color.White else Color.White.copy(alpha = 0.06f),
                            border = if (isFollowed) null else BorderStroke(0.8.dp, tokens.borderStrong),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isFollowed) SimpIcons.Check else SimpIcons.Add,
                                    contentDescription = null,
                                    tint = if (isFollowed) Color.Black else tokens.textPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (isFollowed) "Following" else "Follow",
                                    color = if (isFollowed) Color.Black else tokens.textPrimary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.5.sp
                                )
                            }
                        }

                        if (uiState.topTracks.isNotEmpty()) {
                            Surface(
                                onClick = { musicViewModel.addTracksToQueue(uiState.topTracks) },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(0.7.dp, tokens.borderStrong),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = SimpIcons.AddToQueue,
                                        contentDescription = "Queue Top Songs",
                                        tint = tokens.textPrimary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val renderArtistFeedItems: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
                // ── 3. Latest Release Card ────────────────────────────────────
                uiState.latestRelease?.let { release ->
                    item {
                        ArtistSectionTitle("Latest Release")
                        LiquidGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(20.dp),
                            tintColor = tokens.surfaceElevated,
                            specularAlpha = 0.22f,
                            // Inside LazyColumn.hazeSource — keep null to prevent HWUI RenderNode cycle
                            hazeState = null,
                            onClick = { navController.navigate("album/${release.id}") }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = release.thumbnailUrl,
                                    contentDescription = release.title,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(0.6.dp, tokens.borderStrong, RoundedCornerShape(14.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        color = accentColor.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "NEW RELEASE",
                                            color = accentColor,
                                            fontFamily = InterFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = release.title,
                                        color = tokens.textPrimary,
                                        fontFamily = poppinsFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = listOfNotNull(release.type, release.year).joinToString(" · "),
                                        color = tokens.textSecondary,
                                        fontFamily = InterFontFamily,
                                        fontSize = 12.5.sp
                                    )
                                }
                                Icon(
                                    imageVector = SimpIcons.ChevronRight,
                                    contentDescription = "Open Release",
                                    tint = tokens.textMuted,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                // ── 4. Popular Tracks ─────────────────────────────────────────
                if (uiState.topTracks.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Popular Tracks",
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = poppinsFamily),
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (uiState.topTracks.size > 5) {
                                    Surface(
                                        onClick = { showAllPopular = !showAllPopular },
                                        color = tokens.surfaceElevated,
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(0.5.dp, tokens.borderSubtle)
                                    ) {
                                        Text(
                                            text = if (showAllPopular) "Show Top 5" else "See all (${uiState.topTracks.size})",
                                            color = tokens.textPrimary.copy(alpha = 0.85f),
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        val visibleTracks = if (showAllPopular) uiState.topTracks else uiState.topTracks.take(5)
                        visibleTracks.forEachIndexed { index, track ->
                            val isDownloaded = track.id in downloadedIds
                            val progress = downloadProgressMap[track.id]
                            ArtistTrackRow(
                                index = index + 1,
                                track = track,
                                isDownloaded = isDownloaded,
                                downloadProgress = progress,
                                isPlaying = currentTrack?.id == track.id,
                                activeColor = accentColor,
                                onSwipeToAdd = { musicViewModel.addToQueue(track) },
                                onOptionsClick = { optionsMenuTrack = track },
                                onClick = { musicViewModel.playQueue(uiState.topTracks, index) }
                            )
                        }
                    }
                }

                // ── 5. Discography Carousels ──────────────────────────────────
                val discography = uiState.albums.groupBy { it.type }
                discography.forEach { (type, itemsList) ->
                    if (itemsList.isNotEmpty()) {
                        item {
                            ArtistSectionTitle(type)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(itemsList, key = { it.id }) { item ->
                                    ArtistCollectionCard(item) {
                                        navController.navigate("album/${item.id}")
                                    }
                                }
                            }
                        }
                    }
                }

                // ── 6. About Artist ──────────────────────────────────────────
                if (uiState.bio.isNotEmpty() || listenersText != null || viewsText != null) {
                    item {
                        ArtistSectionTitle("About")
                        LiquidGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(22.dp),
                            tintColor = tokens.surfaceElevated,
                            specularAlpha = 0.22f,
                            // Inside LazyColumn.hazeSource — keep null to prevent HWUI RenderNode cycle
                            hazeState = null,
                            onClick = if (uiState.bio.isNotEmpty()) { { showBioDialog = true } } else null
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    uiState.headerImageUrl?.let { imageUrl ->
                                        AsyncImage(
                                            model = imageUrl,
                                            contentDescription = uiState.artistName,
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(CircleShape)
                                                .border(1.dp, accentColor.copy(alpha = 0.45f), CircleShape),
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
                                                fontSize = 17.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                SimpIcons.Verified,
                                                contentDescription = "Verified",
                                                tint = accentColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        val statsSummary = listOfNotNull(listenersText, viewsText).joinToString(" · ")
                                        if (statsSummary.isNotEmpty()) {
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                text = statsSummary,
                                                color = accentColor,
                                                fontFamily = InterFontFamily,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 13.sp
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
                                        fontWeight = FontWeight.Normal,
                                        fontSize = 13.5.sp,
                                        lineHeight = 20.sp,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "Read full biography →",
                                        color = accentColor,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp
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
                            .hazeSource(artistHazeState)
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
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                renderArtistHeroBanner(bannerH)
                                renderArtistActionCard()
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
                        modifier = Modifier
                            .fillMaxSize()
                            .hazeSource(artistHazeState),
                        contentPadding = PaddingValues(bottom = bottomPad)
                    ) {
                        item {
                            renderArtistHeroBanner(if (windowInfo.isCompactHeight) 280.dp else 390.dp)
                        }
                        item {
                            renderArtistActionCard()
                        }
                        renderArtistFeedItems()
                    }
                }
            }
        }

        // Track Options Bottom Sheet
        optionsMenuTrack?.let { track ->
            val isLiked = track.id in likedTrackIds
            val isInQueue = musicViewModel.playbackQueue.collectAsState().value.any { it.id == track.id }
            val sleepTimerRemaining by musicViewModel.sleepTimerRemaining.collectAsState()
            val equalizerEnabled by musicViewModel.eqEnabled.collectAsState()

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
                        .padding(horizontal = 24.dp, vertical = 16.dp)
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
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = "Explore Online",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = InterFontFamily),
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        val uriHandler = LocalUriHandler.current
                        val encodedName = URLEncoder.encode(uiState.artistName, "UTF-8")
                        val socials = listOf(
                            SimpIcons.CameraAlt to "https://www.google.com/search?q=$encodedName+instagram",
                            SimpIcons.Language to "https://www.google.com/search?q=$encodedName+official"
                        )
                        socials.forEach { (icon, url) ->
                            Surface(
                                onClick = { runCatching { uriHandler.openUri(url) } },
                                color = tokens.surfaceHighest,
                                shape = CircleShape,
                                border = BorderStroke(0.8.dp, tokens.borderSubtle),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(icon, null, tint = tokens.textPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }
    }
}

@Composable
fun ArtistSectionTitle(title: String) {
    val tokens = LocalEcoDotThemeTokens.current
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.copy(fontFamily = poppinsFamily),
        fontWeight = FontWeight.SemiBold,
        color = tokens.textPrimary,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp)
    )
}

@Composable
fun ArtistTrackRow(
    index: Int,
    track: Track,
    isDownloaded: Boolean = false,
    downloadProgress: Float? = null,
    isPlaying: Boolean = false,
    activeColor: Color,
    onSwipeToAdd: () -> Unit,
    onOptionsClick: () -> Unit,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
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
        Surface(
            color = if (isPlaying) activeColor.copy(alpha = 0.14f) else tokens.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(
                width = 0.65.dp,
                color = if (isPlaying) activeColor.copy(alpha = 0.4f) else tokens.borderSubtle
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .scale(scale)
                .clip(RoundedCornerShape(16.dp))
                .clickable(
                    onClick = onClick,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.width(26.dp), contentAlignment = Alignment.Center) {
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
                AsyncImage(
                    model = track.albumArtUri,
                    contentDescription = null,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(0.6.dp, tokens.borderSubtle, RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = if (isPlaying) activeColor else tokens.textPrimary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (track.isExplicit) {
                            Surface(
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                Text(
                                    text = "E",
                                    color = tokens.textPrimary.copy(alpha = 0.85f),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (isDownloaded) {
                            Icon(
                                imageVector = SimpIcons.DownloadDone,
                                contentDescription = "Downloaded",
                                tint = activeColor,
                                modifier = Modifier
                                    .size(13.dp)
                                    .padding(end = 4.dp)
                            )
                        } else if (downloadProgress != null) {
                            CircularProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier
                                    .size(12.dp)
                                    .padding(end = 4.dp),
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
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (durationText.isNotEmpty()) {
                    Text(
                        text = durationText,
                        color = tokens.textMuted,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 6.dp),
                        fontWeight = FontWeight.Normal
                    )
                }
                IconButton(
                    onClick = onOptionsClick,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = SimpIcons.MoreVert,
                        contentDescription = "Options",
                        tint = tokens.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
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
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "card_scale"
    )

    Column(
        modifier = Modifier
            .width(146.dp)
            .scale(scale)
            .clip(RoundedCornerShape(18.dp))
            .background(tokens.surface)
            .border(0.7.dp, tokens.borderSubtle, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick, interactionSource = interactionSource, indication = LocalIndication.current)
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(130.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(0.6.dp, tokens.borderSubtle, RoundedCornerShape(12.dp))
        ) {
            AsyncImage(
                model = item.thumbnailUrl,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            color = tokens.textPrimary,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = listOfNotNull(item.year, item.type).joinToString(" · "),
            color = tokens.textSecondary,
            fontFamily = InterFontFamily,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
