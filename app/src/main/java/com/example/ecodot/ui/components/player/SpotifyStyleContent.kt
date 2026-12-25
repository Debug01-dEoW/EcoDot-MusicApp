package com.example.ecodot.ui.components.player
import com.example.ecodot.ui.theme.AddCircleOutline
import com.example.ecodot.ui.theme.CheckCircle
import com.example.ecodot.ui.theme.KeyboardArrowDown
import com.example.ecodot.ui.theme.MoreVert
import com.example.ecodot.ui.theme.OpenInFull
import com.example.ecodot.ui.theme.Person
import com.example.ecodot.ui.theme.Share
import com.example.ecodot.ui.theme.Style

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.AdaptiveMath
import com.example.ecodot.ui.components.FoldPosture
import com.example.ecodot.ui.components.LiquidGlassPlaybackButton
import com.example.ecodot.ui.components.LocalLiquidGlassEnabled
import com.example.ecodot.ui.components.LocalWindowInfo
import com.example.ecodot.ui.components.PlayerLayoutMode
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.remote.YouTubeParser
import com.example.ecodot.ui.components.ExplicitBadge
import com.example.ecodot.ui.components.LiquidGlassCapsule
import com.example.ecodot.ui.components.LiquidGlassPlaybackButton
import com.example.ecodot.ui.components.PlaybackPauseBlurBox
import com.example.ecodot.ui.components.heartBurst
import com.example.ecodot.ui.components.rememberHeartBurstState
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.Headphones
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.Pause
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.PlaylistAdd
import com.example.ecodot.ui.theme.QueueMusic
import com.example.ecodot.ui.theme.Repeat
import com.example.ecodot.ui.theme.RepeatOne
import com.example.ecodot.ui.theme.Shuffle
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.SkipNext
import com.example.ecodot.ui.theme.SkipPrevious
import com.example.ecodot.ui.theme.Timer
import com.example.ecodot.ui.theme.Tune
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.LyricLine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * SimpMusic-inspired Spotify Now Playing Style:
 * - Signature palette-tinted gradient dissolving into #0A0B0D obsidian canvas
 * - "PLAYING FROM" context bar + instant Song/Video & Style switchers
 * - Swipeable sharp-corner album card (HorizontalPager) or responsive 16:9 / adaptive Video card
 * - Crisp emerald CheckCircle favorite toggle, white Play disc, continuous scrubber,
 *   output device indicator bar, plus vibrant Lyrics Card, Track Credits Card & Artist Card below.
 */
@Composable
fun SpotifyStyleContent(
    track: Track,
    queue: List<Track>,
    currentQueueIndex: Int,
    controller: MediaController?,
    isPlaying: Boolean,
    isLiked: Boolean,
    shuffleMode: Boolean,
    repeatMode: Int,
    position: Long,
    duration: Long,
    dominantColor: Color,
    accentColor: Color,
    syncedLyrics: List<LyricLine>,
    plainLyrics: String?,
    isLyricsLoading: Boolean,
    isCrossfading: Boolean,
    isTrackAVideo: Boolean,
    autoMixState: AutoMixVisualState = AutoMixVisualState(),
    videoAspectRatio: Float,
    videoResizeMode: Int,
    streamBadgeLabel: String?,
    artistHeaderImageUrl: String?,
    artistFollowersText: String,
    onBackClick: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onToggleLike: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleVideoResizeMode: () -> Unit,
    onEnterVideoFullscreen: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenPlaylistPicker: () -> Unit,
    onOpenQueueSheet: () -> Unit,
    onOpenFullLyrics: () -> Unit,
    onOpenShareLyrics: () -> Unit,
    onOpenTrackInfo: () -> Unit,
    onOpenStylePicker: () -> Unit,
    onOpenOptionsMenu: (Track) -> Unit,
    onOpenArtist: () -> Unit,
    onOpenOutputSheet: () -> Unit,
    formatDuration: (Long) -> String,
    modifier: Modifier = Modifier,
    positionProvider: (() -> Long)? = null,
    onDismissDragDelta: (Float) -> Unit = {},
    onDismissDragEnd: (Float) -> Unit = {},
    onDismissDragCancel: () -> Unit = {}
) {
    val readPosition = positionProvider ?: { position }
    val context = LocalContext.current
    val view = LocalView.current
    val tokens = LocalEcoDotThemeTokens.current
    val resolvedAccent = tokens.accent
    val topPalette = if (dominantColor == Color.Black) tokens.coolGradient else dominantColor
    val cardTint = if (dominantColor == Color.Black) tokens.surfaceElevated else dominantColor
    val outputDeviceName by rememberActiveAudioOutputName()

    var showVideoOverlay by rememberSaveable { mutableStateOf(false) }
    var showCaptions by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(showVideoOverlay, isPlaying, isTrackAVideo) {
        if (showVideoOverlay && isPlaying && isTrackAVideo) {
            delay(3000)
            showVideoOverlay = false
        }
    }

    val glassEnabled = LocalLiquidGlassEnabled.current
    val spotifyLayer = rememberLayerBackdrop()
    val spotifyBackdrop = if (glassEnabled) spotifyLayer else null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        // Signature cool + warm ambient gradient fading cleanly into theme canvas
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (glassEnabled) Modifier.layerBackdrop(spotifyLayer) else Modifier)
        ) {
            EcoDotAmbientBackdrop(
                isPlaying = isPlaying,
                coolColorOverride = topPalette,
                warmColorOverride = tokens.warmGradient,
                topIntensity = 0.85f,
                drawBaseBackground = false
            )
        }

        val windowInfo = LocalWindowInfo.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
        ) {
            val containerW = maxWidth.value
            val containerH = maxHeight.value

            val renderHeaderRow: @Composable () -> Unit = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .precisionSwipeDownToDismiss(
                            enabled = true,
                            isTopHandleZone = true,
                            onDragDelta = onDismissDragDelta,
                            onDragEnd = onDismissDragEnd,
                            onDragCancel = onDismissDragCancel
                        )
                        .padding(horizontal = 12.dp, vertical = if (windowInfo.isCompactHeight) 2.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = SimpIcons.KeyboardArrowDown,
                            contentDescription = "Minimize",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (isTrackAVideo) "PLAYING VIDEO" else "PLAYING FROM ALBUM",
                            fontFamily = InterFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.1.sp,
                            color = tokens.textSecondary
                        )
                        Text(
                            text = track.album.takeIf { it.isNotBlank() && it != "Unknown" } ?: track.artist,
                            fontFamily = poppinsFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onOpenStylePicker) {
                            Icon(
                                imageVector = SimpIcons.Style,
                                contentDescription = "Switch player style",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = { onOpenOptionsMenu(track) }) {
                            Icon(
                                imageVector = SimpIcons.MoreVert,
                                contentDescription = "Options",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            val renderSpotifyStage: @Composable (Float, Float) -> Unit = { stageW, stageH ->
                val isTwoPane = windowInfo.playerLayoutMode != PlayerLayoutMode.STACKED
                Crossfade(
                    targetState = isTrackAVideo,
                    animationSpec = tween(280),
                    label = "spotifyStage"
                ) { videoActive ->
                    if (videoActive) {
                        val vBounds = PlayerStyleMath.computeResponsiveVideoFrame(
                            maxWidthDp = (stageW - 24f).coerceAtLeast(160f),
                            maxHeightDp = (stageH - 8f).coerceAtLeast(100f),
                            topChromeDp = 0f,
                            bottomGapDp = 0f,
                            aspectRatio = videoAspectRatio.coerceIn(0.6f, 2.0f)
                        )
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = vBounds.widthDp.dp, height = vBounds.heightDp.dp)
                                    .shadow(18.dp, RoundedCornerShape(14.dp))
                                    .clip(RoundedCornerShape(14.dp))
                            ) {
                                ResponsivePlayerVideoSurface(
                                    controller = controller,
                                    trackId = track.id,
                                    videoResizeMode = videoResizeMode,
                                    showControls = showVideoOverlay,
                                    showCaptions = showCaptions,
                                    syncedLyrics = syncedLyrics,
                                    positionMs = position,
                                    positionProvider = readPosition,
                                    onToggleControls = { showVideoOverlay = !showVideoOverlay },
                                    onToggleCaptions = { showCaptions = !showCaptions },
                                    onToggleResizeMode = onToggleVideoResizeMode,
                                    onEnterFullscreen = onEnterVideoFullscreen,
                                    onSeekBackward5s = { onSeekTo((readPosition() - 5000L).coerceAtLeast(0L)) },
                                    onSeekForward5s = { onSeekTo((readPosition() + 5000L).coerceAtMost(duration.coerceAtLeast(1L))) },
                                    fallbackArtUrl = track.albumArtUri,
                                    isPlaying = isPlaying,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    } else {
                        val safeQueue = remember(queue, track) { if (queue.isNotEmpty()) queue else listOf(track) }
                        val safeIndex = remember(safeQueue, currentQueueIndex) {
                            currentQueueIndex.coerceIn(0, (safeQueue.size - 1).coerceAtLeast(0))
                        }
                        val pagerState = rememberPagerState(initialPage = safeIndex) { safeQueue.size }
                        val latestSafeIndex by rememberUpdatedState(safeIndex)
                        val latestSafeQueue by rememberUpdatedState(safeQueue)
                        var programmaticTargetPage by remember { mutableIntStateOf(-1) }

                        LaunchedEffect(safeIndex, safeQueue.size) {
                            if (safeQueue.isNotEmpty() && pagerState.currentPage != safeIndex && !pagerState.isScrollInProgress) {
                                programmaticTargetPage = safeIndex
                                pagerState.scrollToPage(safeIndex)
                            }
                        }
                        LaunchedEffect(pagerState) {
                            snapshotFlow { pagerState.settledPage }
                                .distinctUntilChanged()
                                .collect { settled ->
                                    if (settled == programmaticTargetPage) {
                                        programmaticTargetPage = -1
                                        return@collect
                                    }
                                    if (settled != latestSafeIndex && settled in latestSafeQueue.indices) {
                                        onSelectQueueIndex(settled)
                                    }
                                }
                        }

                        val artSideDp = AdaptiveMath.computeAdaptiveArtworkSizeDp(
                            paneWidthDp = stageW,
                            paneHeightDp = stageH,
                            isTwoPane = isTwoPane
                        ).dp

                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            modifier = Modifier.fillMaxWidth()
                        ) { page ->
                            val pageTrack = safeQueue.getOrNull(page) ?: track
                            val artUrl = remember(pageTrack.id, pageTrack.albumArtUri) {
                                YouTubeParser.getHighResUrl(pageTrack.albumArtUri, isWide = false) ?: pageTrack.albumArtUri
                            }
                            var activeUrl by remember(artUrl) { mutableStateOf(artUrl) }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                PlaybackPauseBlurBox(
                                    isPlaying = isPlaying,
                                    pausedBlurDp = 26.dp,
                                    pausedScale = 1.05f,
                                    pausedDimAlpha = 0.22f,
                                    modifier = Modifier
                                        .size(artSideDp)
                                        .shadow(20.dp, RoundedCornerShape(12.dp))
                                        .clip(RoundedCornerShape(12.dp))
                                ) {
                                    AutoMixCoverTransitionStage(
                                        autoMixState = if (page == safeIndex) autoMixState else AutoMixVisualState(),
                                        isTrackAVideo = isTrackAVideo,
                                        isPlaying = isPlaying,
                                        accentColor = resolvedAccent,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(activeUrl)
                                                .size(720, 720)
                                                .crossfade(350)
                                                .build(),
                                            contentDescription = pageTrack.title,
                                            contentScale = ContentScale.Crop,
                                            onError = {
                                                val fallback = YouTubeParser.getFallbackThumbUrl(activeUrl)
                                                if (fallback != null && fallback != activeUrl) activeUrl = fallback
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val renderSpotifyControlsAndCards: LazyListScope.() -> Unit = {
                // ── 4. Track Metadata & Emerald Like Toggle ───────────────────────
                item {
                    Spacer(modifier = Modifier.height(if (windowInfo.isCompactHeight) 10.dp else 20.dp))
                    val likeBurst = rememberHeartBurstState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                fontFamily = poppinsFamily,
                                fontSize = if (windowInfo.isCompactHeight) 19.sp else 21.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                modifier = Modifier.basicMarquee()
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (track.isExplicit) {
                                    ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                                }
                                Text(
                                    text = track.artist,
                                    fontFamily = InterFontFamily,
                                    fontSize = 14.5.sp,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable(onClick = onOpenArtist)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .heartBurst(likeBurst)
                                .clip(CircleShape)
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    if (!isLiked) likeBurst.fire()
                                    onToggleLike()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isLiked) SimpIcons.CheckCircle else SimpIcons.AddCircleOutline,
                                contentDescription = "Save to Liked Songs",
                                tint = if (isLiked) resolvedAccent else tokens.textPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                // ── 5. Seekbar + Spotify White Circle Transport ───────────────────
                item {
                    Spacer(modifier = Modifier.height(if (windowInfo.isCompactHeight) 10.dp else 16.dp))
                    ContinuousSeekBar(
                        position = position,
                        duration = duration,
                        accentColor = resolvedAccent,
                        onSeek = onSeekTo,
                        formatDuration = formatDuration,
                        isCrossfading = isCrossfading,
                        crossfadeLabel = resolveMixStatusLabel(autoMixState, isTrackAVideo),
                        positionProvider = readPosition,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )

                    Spacer(modifier = Modifier.height(if (windowInfo.isCompactHeight) 8.dp else 14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedControlIcon(
                            icon = SimpIcons.Shuffle,
                            active = shuffleMode,
                            activeColor = resolvedAccent,
                            size = 24,
                            onClick = onToggleShuffle
                        )
                        val sideSize = if (windowInfo.isCompactHeight) 48.dp else 54.dp
                        val centerSize = if (windowInfo.isCompactHeight) 62.dp else 74.dp

                        LiquidGlassPlaybackButton(
                            icon = SimpIcons.SkipPrevious,
                            contentDescription = "Previous",
                            backdrop = spotifyBackdrop,
                            size = sideSize,
                            iconSize = if (windowInfo.isCompactHeight) 24.dp else 28.dp,
                            onClick = onPrevious
                        )

                        LiquidGlassPlaybackButton(
                            icon = if (isPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            backdrop = spotifyBackdrop,
                            size = centerSize,
                            iconSize = if (windowInfo.isCompactHeight) 28.dp else 34.dp,
                            iconOffsetX = if (!isPlaying) 1.5.dp else 0.dp,
                            onClick = onPlayPause
                        )

                        LiquidGlassPlaybackButton(
                            icon = SimpIcons.SkipNext,
                            contentDescription = "Next",
                            backdrop = spotifyBackdrop,
                            size = sideSize,
                            iconSize = if (windowInfo.isCompactHeight) 24.dp else 28.dp,
                            onClick = onNext
                        )
                        AnimatedControlIcon(
                            icon = if (repeatMode == Player.REPEAT_MODE_ONE) SimpIcons.RepeatOne else SimpIcons.Repeat,
                            active = repeatMode != Player.REPEAT_MODE_OFF,
                            activeColor = resolvedAccent,
                            size = 24,
                            onClick = onToggleRepeat
                        )
                    }
                }

                // ── 6. Bottom Utility Bar: Active Device Pill + EQ / Playlist / Queue ─
                item {
                    Spacer(modifier = Modifier.height(if (windowInfo.isCompactHeight) 10.dp else 16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onOpenOutputSheet)
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                        ) {
                            Icon(
                                imageVector = SimpIcons.Headphones,
                                contentDescription = "Audio output",
                                tint = resolvedAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = outputDeviceName,
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = resolvedAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(onClick = onOpenEqualizer, modifier = Modifier.size(36.dp)) {
                                Icon(SimpIcons.Tune, contentDescription = "Equalizer", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = onOpenPlaylistPicker, modifier = Modifier.size(36.dp)) {
                                Icon(SimpIcons.PlaylistAdd, contentDescription = "Add to playlist", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = onOpenQueueSheet, modifier = Modifier.size(36.dp)) {
                                Icon(SimpIcons.QueueMusic, contentDescription = "Queue", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                // ── 7. Spotify Vibrant Lyrics Card ──────────────────────────────
                item {
                    Spacer(modifier = Modifier.height(20.dp))
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = cardTint.copy(alpha = 0.72f),
                        border = BorderStroke(0.75.dp, tokens.borderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            val lyricsDisplayConfig = LocalLyricsDisplayConfig.current
                            val glassEnabled = LocalLiquidGlassEnabled.current
                            var showSyncControls by remember { mutableStateOf(false) }

                            AnimatedLyricsGradientBackground(
                                color = topPalette,
                                warmColor = tokens.warmGradient,
                                artUrl = track.albumArtUri,
                                isPlaying = isPlaying,
                                modifier = Modifier.matchParentSize()
                            )
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Lyrics",
                                        fontFamily = poppinsFamily,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (syncedLyrics.isNotEmpty()) {
                                            LiquidGlassCapsule(
                                                backdrop = spotifyBackdrop,
                                                surfaceAlpha = if (showSyncControls || lyricsDisplayConfig.offsetMs != 0) 0.28f else 0.16f,
                                                blurDp = 12.dp,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                onClick = { showSyncControls = !showSyncControls }
                                            ) {
                                                Icon(
                                                    SimpIcons.Timer,
                                                    contentDescription = "Lyrics sync offset",
                                                    tint = if (lyricsDisplayConfig.offsetMs != 0) tokens.accent else Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                if (lyricsDisplayConfig.offsetMs != 0) {
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = LyricsTimingMath.formatSignedOffsetMs(lyricsDisplayConfig.offsetMs),
                                                        fontFamily = InterFontFamily,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Color.White
                                                    )
                                                }
                                            }
                                        }
                                        LiquidGlassPlaybackButton(
                                            icon = SimpIcons.Share,
                                            contentDescription = "Share lyrics",
                                            backdrop = spotifyBackdrop,
                                            size = 34.dp,
                                            iconSize = 16.dp,
                                            surfaceAlpha = 0.16f,
                                            blurDp = 12.dp,
                                            onClick = onOpenShareLyrics
                                        )
                                        LiquidGlassCapsule(
                                            backdrop = spotifyBackdrop,
                                            onClick = onOpenFullLyrics,
                                            surfaceAlpha = 0.16f,
                                            blurDp = 12.dp,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(SimpIcons.OpenInFull, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "EXPAND",
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }
                                }

                                AnimatedVisibility(
                                    visible = syncedLyrics.isNotEmpty() && showSyncControls,
                                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                    exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        LyricsOffsetControlBar(
                                            offsetMs = lyricsDisplayConfig.offsetMs,
                                            backdrop = if (glassEnabled) spotifyBackdrop else null,
                                            onAdjustOffset = lyricsDisplayConfig.onAdjustOffset,
                                            onResetOffset = lyricsDisplayConfig.onResetOffset
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(290.dp)
                                ) {
                                    LyricsPanel(
                                        syncedLyrics = syncedLyrics,
                                        currentPosition = position,
                                        plainLyrics = plainLyrics,
                                        isLyricsLoading = isLyricsLoading,
                                        onSeek = onSeekTo,
                                        isFullScreen = false,
                                        backgroundColor = Color.Transparent,
                                        accentColor = resolvedAccent,
                                        positionProvider = readPosition,
                                        isPlaying = isPlaying,
                                        backdrop = spotifyBackdrop
                                    )
                                }
                            }
                        }
                    }
                }

                // ── 8. Credits & Audio Stream Info Card ───────────────────────────
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = tokens.surface,
                        border = BorderStroke(0.75.dp, tokens.borderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clickable(onClick = onOpenTrackInfo)
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Credits & Audio Format",
                                    fontFamily = poppinsFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.textPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "${track.artist} • Main Artist",
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.sp,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!streamBadgeLabel.isNullOrBlank()) {
                                    Text(
                                        text = "Stream: $streamBadgeLabel",
                                        fontFamily = InterFontFamily,
                                        fontSize = 12.sp,
                                        color = resolvedAccent
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, tokens.borderStrong),
                                color = Color.Transparent
                            ) {
                                Text(
                                    text = "Inspect",
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tokens.textPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // ── 9. About the Artist Card ──────────────────────────────────────
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(220.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .border(0.75.dp, tokens.borderSubtle, RoundedCornerShape(20.dp))
                            .clickable(onClick = onOpenArtist)
                    ) {
                        if (!artistHeaderImageUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(artistHeaderImageUrl)
                                    .size(640, 420)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = track.artist,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(tokens.surfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = SimpIcons.Person,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.1f),
                                    modifier = Modifier.size(84.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.35f),
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.88f)
                                        )
                                    )
                                )
                        )

                        Text(
                            text = "About the artist",
                            fontFamily = InterFontFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(16.dp)
                        )

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp)
                        ) {
                            Text(
                                text = track.artist,
                                fontFamily = poppinsFamily,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            if (artistFollowersText.isNotBlank()) {
                                Text(
                                    text = artistFollowersText,
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.5.sp,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }
                }
            }

            when (windowInfo.playerLayoutMode) {
                PlayerLayoutMode.SIDE_BY_SIDE -> {
                    val hingeGapDp = if (windowInfo.foldPosture == FoldPosture.BOOK && windowInfo.hingeBoundsDp != null) {
                        windowInfo.hingeBoundsDp.widthDp.coerceAtLeast(16f)
                    } else {
                        12f
                    }
                    val paneW = ((containerW - hingeGapDp - 24f) / 2f).coerceAtLeast(180f)
                    Column(modifier = Modifier.fillMaxSize()) {
                        renderHeaderRow()
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            renderSpotifyStage(paneW, (containerH - if (windowInfo.isCompactHeight) 48f else 64f).coerceAtLeast(140f))
                        }
                            Spacer(modifier = Modifier.width(hingeGapDp.dp))
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                contentPadding = PaddingValues(bottom = 28.dp),
                                content = renderSpotifyControlsAndCards
                            )
                        }
                    }
                }

                PlayerLayoutMode.TOP_BOTTOM_HINGE -> {
                    val topHalfH = ((windowInfo.hingeBoundsDp?.topDp ?: (containerH * 0.48f)) - 56f)
                        .coerceIn(130f, containerH * 0.56f)
                    val hingeH = (windowInfo.hingeBoundsDp?.heightDp ?: 16f).coerceAtLeast(12f)
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        renderHeaderRow()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((topHalfH - 52f).coerceAtLeast(110f).dp),
                            contentAlignment = Alignment.Center
                        ) {
                            renderSpotifyStage(minOf(containerW, 540f), (topHalfH - 56f).coerceAtLeast(100f))
                        }
                        Spacer(modifier = Modifier.height(hingeH.dp))
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .widthIn(max = 600.dp),
                            contentPadding = PaddingValues(bottom = 28.dp),
                            content = renderSpotifyControlsAndCards
                        )
                    }
                }

                PlayerLayoutMode.STACKED -> {
                    AdaptiveCenteredBox(maxWidth = 600.dp, modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 40.dp)
                        ) {
                            item { renderHeaderRow() }
                            item {
                                Spacer(modifier = Modifier.height(8.dp))
                                renderSpotifyStage(minOf(containerW, 600f), (containerH * 0.48f).coerceAtLeast(150f))
                            }
                            renderSpotifyControlsAndCards()
                        }
                    }
                }
            }
        }
    }
}
