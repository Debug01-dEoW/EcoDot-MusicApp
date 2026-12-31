package com.example.ecodot.ui.screens

import android.content.pm.ActivityInfo
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.AdaptiveMath
import com.example.ecodot.ui.components.EcoDotLoadingIndicator
import com.example.ecodot.ui.components.FoldPosture
import com.example.ecodot.ui.components.LocalWindowInfo
import com.example.ecodot.ui.components.PlayerLayoutMode
import com.example.ecodot.ui.components.player.*
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Shuffle
import com.example.ecodot.ui.theme.SkipPrevious
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.Pause
import com.example.ecodot.ui.theme.SkipNext
import com.example.ecodot.ui.theme.Repeat
import com.example.ecodot.ui.theme.RepeatOne
import com.example.ecodot.ui.theme.Tune
import com.example.ecodot.ui.theme.Info
import com.example.ecodot.ui.theme.PictureInPictureAlt
import com.example.ecodot.ui.theme.PlaylistAdd
import com.example.ecodot.ui.theme.AccessAlarm
import com.example.ecodot.ui.theme.QueueMusic
import com.example.ecodot.ui.theme.Replay5
import com.example.ecodot.ui.theme.Forward5
import com.example.ecodot.ui.theme.Fullscreen
import com.example.ecodot.ui.theme.Subtitles
import com.example.ecodot.ui.theme.SubtitlesOff
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.ecodot.ui.viewmodel.MusicViewModel
import com.example.ecodot.ui.viewmodel.ArtistViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ecodot.ui.theme.*
import com.example.ecodot.ui.components.*
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag

@OptIn(ExperimentalMaterial3Api::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun NowPlayingScreen(
    viewModel: MusicViewModel,
    navController: NavController? = null,
    onBackClick: () -> Unit,
    onEqualizerClick: () -> Unit,
    onWatchVideoClick: () -> Unit = {},
    isFullScreenVisible: Boolean = false,
    modifier: Modifier = Modifier
) {
    val currentTrack by viewModel.currentTrack.collectAsState()
    val lyricsDisplayConfig = LocalLyricsDisplayConfig.current
    val playbackSpeed by viewModel.playbackSpeed.collectAsState()
    val playbackPitch by viewModel.playbackPitch.collectAsState()
    var showSpeedPitchSheet by remember { mutableStateOf(false) }
    val isPlaying by viewModel.isPlaying.collectAsState()
    val positionState = viewModel.position.collectAsState()
    val positionProvider: () -> Long = remember(positionState) { { positionState.value } }
    val duration by viewModel.duration.collectAsState()
    val shuffleMode by viewModel.shuffleMode.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val syncedLyrics by viewModel.syncedLyrics.collectAsState()
    val rawLyrics by viewModel.lyrics.collectAsState()
    val dominantColor by viewModel.dominantColor.collectAsState()
    val accentColor by viewModel.accentColor.collectAsState()
    val isLiked by viewModel.isCurrentTrackLiked.collectAsState()
    val playbackQueue by viewModel.playbackQueue.collectAsState()
    val currentQueueIndex by viewModel.currentQueueIndex.collectAsState()
    val isLyricsLoading by viewModel.isLyricsLoading.collectAsState()
    val historyRecommendations by viewModel.historyRecommendations.collectAsState()
    val endlessMode by viewModel.endlessMode.collectAsState()
    val isCrossfading by viewModel.isCrossfading.collectAsState()
    val autoMixVisualState by viewModel.autoMixVisualState.collectAsState()
    val videoInfo by viewModel.videoInfo.collectAsState()
    val isVideoInfoLoading by viewModel.isVideoInfoLoading.collectAsState()
    val sleepTimerRemaining by viewModel.sleepTimerRemaining.collectAsState()
    val downloadedTrackIds by viewModel.downloadedTrackIds.collectAsState()
    val downloadProgressMap by viewModel.downloadProgress.collectAsState()
    val controller by viewModel.controller.collectAsState()
    val isVideoMode by viewModel.isVideoMode.collectAsState()
    val videoAspectRatio by viewModel.videoAspectRatio.collectAsState()
    val activeStreamLabel by viewModel.activeStreamLabel.collectAsState()
    val playbackSource by viewModel.playbackSource.collectAsState()
    val audioQuality by viewModel.audioQuality.collectAsState()
    val videoQuality by viewModel.videoQuality.collectAsState()
    val playerStyle by viewModel.playerStyle.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val tokens = LocalEcoDotThemeTokens.current
    val resolvedAccent = if (accentColor == Color.Black) tokens.accent else accentColor

    LaunchedEffect(currentTrack?.id) {
        currentTrack?.takeIf { it.isYouTube }?.let { viewModel.ensureVideoInfoLoaded(it.id) }
    }

    var showPlayerStyleSheet by remember { mutableStateOf(false) }
    var showAudioOutputSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showInfoSheet  by remember { mutableStateOf(false) }
    var showFullScreenLyrics by remember { mutableStateOf(false) }
    var showShareStorySheet by remember { mutableStateOf(false) }
    var optionsMenuTrack by remember { mutableStateOf<com.example.ecodot.data.local.entities.Track?>(null) }
    var optionsMenuQueueIndex by remember { mutableStateOf<Int?>(null) }
    var showPlaylistPicker by remember { mutableStateOf<com.example.ecodot.data.local.entities.Track?>(null) }
    var showRingtoneClipper by remember { mutableStateOf<com.example.ecodot.data.local.entities.Track?>(null) }
    var showVideoControls by remember { mutableStateOf(false) }
    var showCaptions by remember { mutableStateOf(true) }
    var isVideoFullscreen by remember { mutableStateOf(false) }
    var videoResizeMode by remember { mutableIntStateOf(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    val screenOffsetY = remember { androidx.compose.animation.core.Animatable(0f) }
    val artworkOffsetX = remember { androidx.compose.animation.core.Animatable(0f) }
    var playerContainerHeightPx by remember { mutableFloatStateOf(0f) }
    var dismissThresholdHapticFired by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val currentDensity = LocalDensity.current.density
    val playerView = androidx.compose.ui.platform.LocalView.current

    val dismissOrReset: (Float, Float) -> Unit = { currentY, velocityY ->
        dismissThresholdHapticFired = false
        val shouldDismiss = PrecisionSwipeDownMath.shouldDismissOnRelease(
            offsetYPx = currentY,
            velocityYPxPerSec = velocityY,
            containerHeightPx = playerContainerHeightPx,
            density = currentDensity
        )
        if (shouldDismiss) {
            // Keep screenOffsetY at the curved dragged position while MainActivity slides the opaque card out
            onBackClick()
        } else {
            coroutineScope.launch {
                screenOffsetY.animateTo(
                    0f,
                    spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)
                )
            }
        }
    }

    val onPrecisionSwipeDelta: (Float) -> Unit = { deltaY ->
        val nextOffset = PrecisionSwipeDownMath.applyPullResistance(
            currentOffsetPx = screenOffsetY.value,
            deltaY = deltaY,
            containerHeightPx = playerContainerHeightPx
        )
        val dismissThresholdPx = maxOf(128f * currentDensity, playerContainerHeightPx * 0.18f)
        if (!dismissThresholdHapticFired && nextOffset >= dismissThresholdPx) {
            dismissThresholdHapticFired = true
            playerView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        } else if (dismissThresholdHapticFired && nextOffset < dismissThresholdPx * 0.85f) {
            dismissThresholdHapticFired = false
        }
        coroutineScope.launch { screenOffsetY.snapTo(nextOffset) }
    }

    val onPrecisionSwipeEnd: (Float) -> Unit = { velocityY ->
        dismissOrReset(screenOffsetY.value, velocityY)
    }

    val onPrecisionSwipeCancel: () -> Unit = {
        dismissThresholdHapticFired = false
        coroutineScope.launch {
            screenOffsetY.animateTo(
                0f,
                spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    // Clean reset on screen appear
    LaunchedEffect(Unit) {
        screenOffsetY.snapTo(0f)
        artworkOffsetX.snapTo(0f)
        dismissThresholdHapticFired = false
    }

    val artistViewModel: ArtistViewModel = viewModel()
    val artistUiState by artistViewModel.uiState.collectAsState()

    val currentArtistId = currentTrack?.artistId
    val currentArtistName = currentTrack?.artist
    LaunchedEffect(currentArtistId, currentArtistName) {
        if (!currentArtistId.isNullOrEmpty()) {
            artistViewModel.loadArtist(currentArtistId)
        } else if (!currentArtistName.isNullOrEmpty()) {
            artistViewModel.loadArtistByName(currentArtistName)
        }
    }

    val activity = remember(context) { context.findActivity() }

    LaunchedEffect(currentTrack, isVideoMode) {
        if (currentTrack != null && !viewModel.isTrackVideo(currentTrack) && !isVideoMode) {
            isVideoFullscreen = false
        }
    }

    LaunchedEffect(isVideoFullscreen) {
        if (activity != null) {
            if (isVideoFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(activity.window, false)
                androidx.core.view.WindowInsetsControllerCompat(activity.window, activity.window.decorView).apply {
                    hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                    systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
                activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(activity.window, false)
                androidx.core.view.WindowInsetsControllerCompat(activity.window, activity.window.decorView).apply {
                    show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                }
                activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (activity != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(activity.window, false)
                androidx.core.view.WindowInsetsControllerCompat(activity.window, activity.window.decorView).apply {
                    show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                }
                activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    LaunchedEffect(showVideoControls, isPlaying, currentTrack, isVideoMode) {
        if (showVideoControls && isPlaying && currentTrack?.isYouTube == true && isVideoMode) {
            kotlinx.coroutines.delay(3500)
            showVideoControls = false
        }
    }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { true }
    )

    val screenDismissProgress by remember {
        derivedStateOf { (screenOffsetY.value / 1200f).coerceIn(0f, 1f) }
    }
    // Smoothly morph sheet edges from flat 0dp to a 34dp floating card within the first ~100px of pull
    val dragCornerFactor by remember {
        derivedStateOf { (screenOffsetY.value / 100f).coerceIn(0f, 1f) }
    }
    val cardTopCornerDp = (34f * dragCornerFactor).dp
    val cardBottomCornerDp = (22f * dragCornerFactor).dp
    val cardShape = remember(cardTopCornerDp, cardBottomCornerDp) {
        RoundedCornerShape(
            topStart = cardTopCornerDp,
            topEnd = cardTopCornerDp,
            bottomStart = cardBottomCornerDp,
            bottomEnd = cardBottomCornerDp
        )
    }

    val isTrackAVideo = isVideoMode || viewModel.isTrackVideo(currentTrack)

    if (isVideoFullscreen && isTrackAVideo && currentTrack != null) {
        FullscreenVideoPlayer(
            track = currentTrack!!,
            controller = controller,
            position = 0L,
            positionProvider = positionProvider,
            duration = duration,
            isPlaying = isPlaying,
            syncedLyrics = syncedLyrics,
            videoResizeMode = videoResizeMode,
            onToggleResizeMode = {
                videoResizeMode = if (videoResizeMode == androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM) {
                    androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                } else {
                    androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
            },
            onExitFullscreen = { isVideoFullscreen = false },
            onPrevious = { viewModel.skipPrevious() },
            onNext = { viewModel.skipNext() },
            onPlayPause = { viewModel.togglePlayback() },
            onSeek = { viewModel.seekTo(it) },
            formatDuration = { viewModel.formatDuration(it) },
            videoQuality = videoQuality,
            onSelectVideoQuality = { viewModel.setVideoQuality(it) },
            modifier = modifier
        )
    } else {
        // 100% opaque rounded floating card sliding cleanly over Home/Library with zero ghost transparency
        Box(
            modifier = modifier
            .fillMaxSize()
            .onSizeChanged { playerContainerHeightPx = it.height.toFloat() }
            .offset { IntOffset(0, screenOffsetY.value.roundToInt().coerceAtLeast(0)) }
            .graphicsLayer {
                alpha = 1f
                val cardScale = 1f - (screenDismissProgress * 0.055f)
                scaleX = cardScale
                scaleY = cardScale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.25f)
                shape = cardShape
                clip = dragCornerFactor > 0f
                shadowElevation = if (dragCornerFactor > 0f) 28.dp.toPx() * dragCornerFactor else 0f
            }
            .then(
                if (dragCornerFactor > 0f) {
                    Modifier.border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.16f * dragCornerFactor),
                        shape = cardShape
                    )
                } else {
                    Modifier
                }
            )
            .background(tokens.background, shape = cardShape)
    ) {
        val activeTrackForStyle = currentTrack
        val resolvedStreamBadge = remember(activeStreamLabel, audioQuality, activeTrackForStyle?.id, downloadedTrackIds) {
            activeStreamLabel ?: PlayerStyleMath.formatAudioStreamBadge(
                bitrateBps = 0,
                sampleRateHz = 0,
                mimeType = null,
                codecs = null,
                fallbackQuality = audioQuality,
                isLocalOrDownloaded = activeTrackForStyle?.let { t ->
                    t.path.startsWith("/") || t.id in downloadedTrackIds
                } ?: false
            )
        }
        val safeSeekBackward5s: () -> Unit = { viewModel.seekRelative(-5000L) }
        val safeSeekForward5s: () -> Unit = { viewModel.seekRelative(5000L) }
        val toggleVideoResizeMode: () -> Unit = {
            videoResizeMode = if (videoResizeMode == androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM) {
                androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
            } else {
                androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            }
        }
        val navigateArtistFromPlayer: () -> Unit = {
            currentTrack?.artistId?.let { aid ->
                onBackClick()
                navController?.navigate("artist/$aid")
            }
        }

        if (activeTrackForStyle != null && playerStyle == com.example.ecodot.data.local.prefs.PlayerStyle.APPLE_MUSIC) {
            AppleMusicStyleContent(
                track = activeTrackForStyle,
                queue = playbackQueue,
                currentQueueIndex = currentQueueIndex,
                queueSourceTitle = playbackSource,
                controller = controller,
                isPlaying = isPlaying,
                isLiked = isLiked,
                shuffleMode = shuffleMode,
                repeatMode = repeatMode,
                endlessMode = endlessMode,
                position = 0L,
                positionProvider = positionProvider,
                duration = duration,
                dominantColor = dominantColor,
                accentColor = accentColor,
                syncedLyrics = syncedLyrics,
                plainLyrics = rawLyrics?.plainLyrics,
                isLyricsLoading = isLyricsLoading,
                isCrossfading = isCrossfading,
                isTrackAVideo = isTrackAVideo,
                autoMixState = autoMixVisualState,
                videoAspectRatio = videoAspectRatio,
                videoResizeMode = videoResizeMode,
                streamBadgeLabel = activeStreamLabel,
                onBackClick = {
                    coroutineScope.launch { screenOffsetY.snapTo(0f) }
                    onBackClick()
                },
                onPlayPause = { viewModel.togglePlayback() },
                onPrevious = { viewModel.skipPrevious() },
                onNext = { viewModel.skipNext() },
                onSeekTo = { viewModel.seekTo(it) },
                onSelectQueueIndex = { idx -> viewModel.skipToQueueItem(idx) },
                onMoveQueueItem = { fromIdx, toIdx -> viewModel.moveQueueItem(fromIdx, toIdx) },
                onRemoveQueueItem = { absIdx, qTrack -> viewModel.removeFromQueue(absIdx, qTrack) },
                onToggleLike = { viewModel.likeCurrentTrack() },
                onToggleShuffle = { viewModel.toggleShuffle() },
                onToggleRepeat = { viewModel.cycleRepeatMode() },
                onToggleEndlessMode = { viewModel.toggleEndlessMode() },
                onToggleVideoResizeMode = toggleVideoResizeMode,
                onEnterVideoFullscreen = { isVideoFullscreen = true },
                onOpenEqualizer = onEqualizerClick,
                onOpenPlaylistPicker = { showPlaylistPicker = activeTrackForStyle },
                onOpenFullLyrics = { showFullScreenLyrics = true },
                onOpenShareLyrics = { showShareStorySheet = true },
                onOpenTrackInfo = { showInfoSheet = true },
                onOpenOptionsMenu = {
                    optionsMenuQueueIndex = null
                    optionsMenuTrack = it
                },
                onOpenQueueItemOptions = { qTrack, absIdx ->
                    optionsMenuQueueIndex = absIdx
                    optionsMenuTrack = qTrack
                },
                onOpenArtist = navigateArtistFromPlayer,
                onOpenOutputSheet = { showAudioOutputSheet = true },
                formatDuration = { viewModel.formatDuration(it) },
                modifier = Modifier.fillMaxSize(),
                onDismissDragDelta = onPrecisionSwipeDelta,
                onDismissDragEnd = onPrecisionSwipeEnd,
                onDismissDragCancel = onPrecisionSwipeCancel
            )
        } else if (activeTrackForStyle != null && playerStyle == com.example.ecodot.data.local.prefs.PlayerStyle.MATERIAL_CUBE) {
            com.example.ecodot.ui.components.player.MaterialCubeStyleContent(
                track = activeTrackForStyle,
                queue = playbackQueue,
                currentQueueIndex = currentQueueIndex,
                controller = controller,
                isPlaying = isPlaying,
                isLiked = isLiked,
                shuffleMode = shuffleMode,
                repeatMode = repeatMode,
                position = 0L,
                positionProvider = positionProvider,
                duration = duration,
                dominantColor = dominantColor,
                accentColor = resolvedAccent,
                syncedLyrics = syncedLyrics,
                plainLyrics = rawLyrics?.plainLyrics,
                isLyricsLoading = isLyricsLoading,
                isCrossfading = isCrossfading,
                isTrackAVideo = isTrackAVideo,
                autoMixState = autoMixVisualState,
                videoAspectRatio = videoAspectRatio,
                videoResizeMode = videoResizeMode,
                onBackClick = {
                    coroutineScope.launch { screenOffsetY.snapTo(0f) }
                    onBackClick()
                },
                onPlayPause = { viewModel.togglePlayback() },
                onPrevious = { viewModel.skipPrevious() },
                onNext = { viewModel.skipNext() },
                onSeekTo = { viewModel.seekTo(it) },
                onSelectQueueIndex = { idx -> viewModel.skipToQueueItem(idx) },
                onToggleLike = { viewModel.likeCurrentTrack() },
                onToggleShuffle = { viewModel.toggleShuffle() },
                onToggleRepeat = { viewModel.cycleRepeatMode() },
                onToggleVideoResizeMode = toggleVideoResizeMode,
                onEnterVideoFullscreen = { isVideoFullscreen = true },
                onOpenQueueSheet = { showQueueSheet = true },
                onOpenFullLyrics = { showFullScreenLyrics = true },
                onOpenOptionsMenu = { optionsMenuTrack = it },
                onOpenEqualizer = onEqualizerClick,
                onOpenOutputSheet = { showAudioOutputSheet = true },
                formatDuration = { viewModel.formatDuration(it) },
                modifier = Modifier.fillMaxSize(),
                onDismissDragDelta = onPrecisionSwipeDelta,
                onDismissDragEnd = onPrecisionSwipeEnd,
                onDismissDragCancel = onPrecisionSwipeCancel
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EcoDotLoadingIndicator(
                    color = tokens.accent,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

    // FULL SCREEN INFO OVERLAY
    AnimatedVisibility(
        visible = showInfoSheet,
        enter = slideInVertically(initialOffsetY = { it }),
        exit = slideOutVertically(targetOffsetY = { it })
    ) {
        FullScreenInfoView(
            viewModel = viewModel,
            currentTrack = currentTrack,
            onClose = { showInfoSheet = false }
        )
    }

    // QUEUE OVERLAY / BOTTOM SHEET (Material Cube gets its own container-free Pixel M3 overlay)
    if (playerStyle == com.example.ecodot.data.local.prefs.PlayerStyle.MATERIAL_CUBE) {
        AnimatedVisibility(
            visible = showQueueSheet,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            val upcomingBase = playbackQueue.drop(currentQueueIndex + 1)
            com.example.ecodot.ui.components.player.MaterialCubeQueueOverlay(
                currentTrack = currentTrack,
                upcomingTracks = upcomingBase,
                historyRecommendations = historyRecommendations,
                currentQueueIndex = currentQueueIndex,
                controller = controller,
                dominantColor = dominantColor,
                accentColor = resolvedAccent,
                isPlaying = isPlaying,
                isTrackAVideo = isTrackAVideo,
                endlessMode = endlessMode,
                onToggleEndless = { viewModel.toggleEndlessMode() },
                onSkipToQueueIndex = { idx -> viewModel.skipToQueueItem(idx) },
                onMoveQueueItem = { fromIdx, toIdx -> viewModel.moveQueueItem(fromIdx, toIdx) },
                onRemoveFromQueue = { absIdx, qTrack -> viewModel.removeFromQueue(absIdx, qTrack) },
                onAddRecommendationToQueue = { rec -> viewModel.addToQueue(rec) },
                onOpenTrackOptions = { qTrack, absIdx ->
                    optionsMenuQueueIndex = absIdx
                    optionsMenuTrack = qTrack
                },
                onDismiss = { showQueueSheet = false }
            )
        }
    } else if (showQueueSheet) {
        val upcomingBase = playbackQueue.drop(currentQueueIndex + 1)
        val dragState = rememberQueueDragReorderState(itemCount = upcomingBase.size) { fromRel, toRel ->
            viewModel.moveQueueItem(currentQueueIndex + 1 + fromRel, currentQueueIndex + 1 + toRel)
        }
        val queueListState = rememberLazyListState()
        val coroutineScope = rememberCoroutineScope()

        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = sheetState,
            containerColor = tokens.surface,
            scrimColor = Color.Black.copy(alpha = 0.7f),
            dragHandle = { BottomSheetDefaults.DragHandle(color = tokens.borderStrong) },
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = { WindowInsets(0) }
        ) {
            AdaptiveCenteredBox(
                maxWidth = 600.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .displayCutoutPadding()
                    .navigationBarsPadding()
            ) {
                LazyColumn(
                    state = queueListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                item {
                    Text(
                        "Now Playing",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = poppinsFamily),
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    
                    // Current track
                    currentTrack?.let { track ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current).data(track.albumArtUri).crossfade(true).build(),
                                contentDescription = null,
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    track.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = poppinsFamily),
                                    fontWeight = FontWeight.SemiBold,
                                    color = resolvedAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (track.isExplicit || track.title.contains("explicit", true) || track.album.contains("explicit", true)) {
                                        ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                                    }
                                    Text(
                                        track.artist,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                                        color = tokens.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = { optionsMenuTrack = track }) {
                                Icon(SimpIcons.MoreVert, contentDescription = null, tint = tokens.textMuted)
                            }
                        }
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Queue",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = poppinsFamily),
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Endless queue",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                                color = tokens.textSecondary,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Switch(
                                checked = endlessMode,
                                onCheckedChange = { viewModel.toggleEndlessMode() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = tokens.onAccent,
                                    checkedTrackColor = resolvedAccent,
                                    uncheckedThumbColor = tokens.textMuted,
                                    uncheckedTrackColor = tokens.surfaceHighest
                                )
                            )
                        }
                    }
                }
                
                // Queue Items
                if (upcomingBase.isNotEmpty()) {
                    val displayCount = if (endlessMode) 2000 else upcomingBase.size
                    items(
                        count = displayCount,
                        key = { i ->
                            val relativeIndex = i % upcomingBase.size
                            val occurrence = i / upcomingBase.size
                            "${upcomingBase[relativeIndex].id}_${relativeIndex}_${occurrence}"
                        }
                    ) { i ->
                        val relativeIndex = i % upcomingBase.size
                        val track = upcomingBase[relativeIndex]
                        val isEndlessRepeat = (i / upcomingBase.size) > 0
                        val absoluteIndex = currentQueueIndex + 1 + relativeIndex
                        val isDragged = !isEndlessRepeat && dragState.isDragged(relativeIndex)
                        val animatedShift by animateFloatAsState(
                            targetValue = if (isEndlessRepeat) 0f else dragState.shiftAmountPx(relativeIndex),
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            label = "shift_anim_$relativeIndex"
                        )

                        val uniqueItemKey = "${track.id}_${relativeIndex}_${i / upcomingBase.size}"
                        key(uniqueItemKey) {
                            QueueSwipeRemoveBox(
                                enabled = !isEndlessRepeat,
                                isDragged = isDragged,
                                onRemove = { viewModel.removeFromQueue(absoluteIndex, track) },
                                modifier = Modifier.animateItem()
                            ) {
                                QueueTrackRow(
                                    track = track,
                                    isDragged = isDragged,
                                    animatedShiftPx = animatedShift,
                                    dragOffsetPx = if (isDragged) dragState.dragAccumPx else 0f,
                                    accentColor = resolvedAccent,
                                    onTrackClick = { if (!isEndlessRepeat) viewModel.skipToQueueItem(absoluteIndex) },
                                    onOptionsClick = {
                                        optionsMenuQueueIndex = if (!isEndlessRepeat) absoluteIndex else null
                                        optionsMenuTrack = track
                                    },
                                    onItemHeightMeasured = { dragState.updateItemHeight(it) },
                                    onDragStart = { if (!isEndlessRepeat) dragState.onDragStart(relativeIndex) },
                                    onDrag = { dy -> dragState.onDrag(dy) },
                                    onDragEnd = { dragState.onDragEnd() }
                                )
                            }
                        }
                    }
                }

                // Taste-matched Recommendations in the Queue
                if (historyRecommendations.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "Recommended for You",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = poppinsFamily),
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                    }
                    
                    items(historyRecommendations, key = { "q_rec_${it.id}" }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.addToQueue(track) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                    .data(track.albumArtUri)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = InterFontFamily),
                                    fontWeight = FontWeight.Medium,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (track.isExplicit || track.title.contains("explicit", true) || track.album.contains("explicit", true)) {
                                        ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                                    }
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                                        color = tokens.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.addToQueue(track) }) {
                                Icon(
                                    SimpIcons.AddCircleOutline,
                                    contentDescription = "Add to Queue",
                                    tint = resolvedAccent
                                )
                            }
                        }
                    }
                }
                
                item {
                    Spacer(modifier = Modifier.height(100.dp))
                }
            }
            }
        }
    }

    // FULL SCREEN LYRICS OVERLAY (Material Cube gets its own dedicated M3 Expressive lyrics view)
    AnimatedVisibility(
        visible = showFullScreenLyrics,
        enter = slideInVertically(initialOffsetY = { it }),
        exit = slideOutVertically(targetOffsetY = { it })
    ) {
        if (playerStyle == com.example.ecodot.data.local.prefs.PlayerStyle.MATERIAL_CUBE) {
            com.example.ecodot.ui.components.player.MaterialCubeFullScreenLyrics(
                track = currentTrack,
                controller = controller,
                dominantColor = dominantColor,
                accentColor = resolvedAccent,
                syncedLyrics = syncedLyrics,
                plainLyrics = rawLyrics?.plainLyrics,
                isLyricsLoading = isLyricsLoading,
                isPlaying = isPlaying,
                isTrackAVideo = isTrackAVideo,
                duration = duration,
                positionProvider = positionProvider,
                formatDuration = { viewModel.formatDuration(it) },
                onPlayPause = { viewModel.togglePlayback() },
                onPrevious = { viewModel.skipPrevious() },
                onNext = { viewModel.skipNext() },
                onSeekTo = { viewModel.seekTo(it) },
                onOpenShareLyrics = {
                    showFullScreenLyrics = false
                    showShareStorySheet = true
                },
                onClose = { showFullScreenLyrics = false }
            )
        } else {
            FullScreenLyricsView(
                viewModel = viewModel,
                currentTrack = currentTrack,
                dominantColor = dominantColor,
                syncedLyrics = syncedLyrics,
                plainLyrics = rawLyrics?.plainLyrics,
                isLyricsLoading = isLyricsLoading,
                currentPosition = 0L,
                positionProvider = positionProvider,
                onClose = { showFullScreenLyrics = false }
            )
        }
    }

    optionsMenuTrack?.let { track ->
        val isDownloaded = track.id in downloadedTrackIds
        val downloadProgress = downloadProgressMap[track.id]
        val isLikedTrack by viewModel.isTrackLiked(track.id).collectAsState(initial = false)
        val queueIdx = optionsMenuQueueIndex
        val isInQueue = queueIdx != null || viewModel.playbackQueue.collectAsState().value.any { it.id == track.id }

        if (playerStyle == com.example.ecodot.data.local.prefs.PlayerStyle.MATERIAL_CUBE) {
            com.example.ecodot.ui.components.player.MaterialCubeTrackOptionsOverlay(
                track = track,
                currentPlayingTrack = currentTrack,
                controller = controller,
                dominantColor = dominantColor,
                accentColor = resolvedAccent,
                isPlaying = isPlaying,
                isLiked = isLikedTrack,
                isDownloaded = isDownloaded,
                downloadProgress = downloadProgress,
                isInQueue = isInQueue,
                isVideoMode = isTrackAVideo,
                videoQuality = videoQuality,
                playbackSpeed = playbackSpeed,
                sleepTimerRemaining = sleepTimerRemaining,
                onDismiss = {
                    optionsMenuTrack = null
                    optionsMenuQueueIndex = null
                },
                onPlayNext = { viewModel.playNext(track) },
                onAddToQueue = { viewModel.addToQueue(track) },
                onRemoveFromQueue = if (isInQueue) {
                    {
                        if (queueIdx != null) viewModel.removeFromQueue(queueIdx, track)
                        else viewModel.removeTrackFromQueue(track)
                    }
                } else null,
                onLikeToggle = { viewModel.toggleTrackLike(track) },
                onAddToPlaylist = { showPlaylistPicker = track },
                onDownload = { viewModel.downloadTrack(track) },
                onDeleteDownload = { viewModel.deleteDownload(track) },
                onSetSleepTimer = { viewModel.setSleepTimer(it) },
                onSetSleepTimerAtEndOfTrack = { viewModel.setSleepTimerAtEndOfTrack() },
                onCancelSleepTimer = { viewModel.cancelSleepTimer() },
                onSwitchPlayerStyle = { showPlayerStyleSheet = true },
                onSpeedPitchClick = { showSpeedPitchSheet = true },
                onEqualizerClick = onEqualizerClick,
                onSelectVideoQuality = { viewModel.setVideoQuality(it) },
                onGoToAlbum = {
                    if (track.album != "Unknown Album" && !track.albumId.isNullOrEmpty()) {
                        onBackClick()
                        navController?.navigate("album/${track.albumId}")
                    }
                },
                onGoToArtist = {
                    if (!track.artistId.isNullOrEmpty()) {
                        onBackClick()
                        navController?.navigate("artist/${track.artistId}")
                    }
                },
                onSetAsRingtone = { showRingtoneClipper = track }
            )
        } else {
        TrackOptionsBottomSheet(
            track = track,
            onDismiss = {
                optionsMenuTrack = null
                optionsMenuQueueIndex = null
            },
            onPlayNext = { viewModel.playNext(track) },
            onAddToQueue = { viewModel.addToQueue(track) },
            onRemoveFromQueue = if (isInQueue) {
                {
                    if (queueIdx != null) {
                        viewModel.removeFromQueue(queueIdx, track)
                    } else {
                        viewModel.removeTrackFromQueue(track)
                    }
                }
            } else null,
            onGoToAlbum = { 
                optionsMenuTrack = null
                if (track.album != "Unknown Album" && !track.albumId.isNullOrEmpty()) {
                    onBackClick()
                    navController?.navigate("album/${track.albumId}") 
                }
            },
            onGoToArtist = { 
                optionsMenuTrack = null
                if (!track.artistId.isNullOrEmpty()) {
                    onBackClick()
                    navController?.navigate("artist/${track.artistId}") 
                }
            },
            isDownloaded = isDownloaded,
            downloadProgress = downloadProgress,
            onDownload = { viewModel.downloadTrack(track) },
            onDeleteDownload = { viewModel.deleteDownload(track) },
            isLiked = isLikedTrack,
            onLikeToggle = { viewModel.toggleTrackLike(track) },
            onAddToPlaylist = {
                optionsMenuTrack = null
                showPlaylistPicker = track
            },
            onEqualizerClick = onEqualizerClick,
            playbackSpeed = playbackSpeed,
            playbackPitch = playbackPitch,
            onSpeedPitchClick = {
                optionsMenuTrack = null
                showSpeedPitchSheet = true
            },
            onSetSleepTimer = { viewModel.setSleepTimer(it) },
            onSetSleepTimerAtEndOfTrack = { viewModel.setSleepTimerAtEndOfTrack() },
            onCancelSleepTimer = { viewModel.cancelSleepTimer() },
            sleepTimerRemaining = sleepTimerRemaining,
            onSetAsRingtone = {
                showRingtoneClipper = track
            },
            isVideoMode = isTrackAVideo,
            videoQuality = videoQuality,
            onSelectVideoQuality = { viewModel.setVideoQuality(it) },
            onSwitchPlayerStyle = { showPlayerStyleSheet = true }
        )
        }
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
            onCreatePlaylist = { name ->
                viewModel.createPlaylist(name)
            }
        )
    }

    showRingtoneClipper?.let { track ->
        com.example.ecodot.ui.components.RingtoneClipperBottomSheet(
            track = track,
            viewModel = viewModel,
            onDismiss = { showRingtoneClipper = null }
        )
    }

    if (showPlayerStyleSheet) {
        if (playerStyle == com.example.ecodot.data.local.prefs.PlayerStyle.MATERIAL_CUBE) {
            com.example.ecodot.ui.components.player.MaterialCubeStylePickerOverlay(
                currentStyle = playerStyle,
                currentTrack = currentTrack,
                controller = controller,
                dominantColor = dominantColor,
                accentColor = resolvedAccent,
                isPlaying = isPlaying,
                isTrackAVideo = isTrackAVideo,
                onStyleSelected = { viewModel.setPlayerStyle(it) },
                onDismiss = { showPlayerStyleSheet = false }
            )
        } else {
            PlayerStyleBottomSheet(
                currentStyle = playerStyle,
                accentColor = resolvedAccent,
                onStyleSelected = { viewModel.setPlayerStyle(it) },
                onDismiss = { showPlayerStyleSheet = false }
            )
        }
    }

    if (showAudioOutputSheet) {
        QuickAudioOutputSheet(
            currentDeviceName = queryActiveAudioOutputLabel(context),
            accentColor = resolvedAccent,
            onOpenEqualizer = onEqualizerClick,
            onOpenSystemBluetooth = {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            },
            onDismiss = { showAudioOutputSheet = false }
        )
    }

    if (showSpeedPitchSheet) {
        SpeedPitchBottomSheet(
            speed = playbackSpeed,
            pitch = playbackPitch,
            onUpdateParameters = { s, p -> viewModel.setPlaybackSpeedAndPitch(s, p) },
            onReset = { viewModel.resetPlaybackSpeedAndPitch() },
            onDismiss = { showSpeedPitchSheet = false }
        )
    }

    if (showSleepTimerSheet) {
        SleepTimerBottomSheet(
            sleepTimerRemaining = sleepTimerRemaining,
            onDismiss = { showSleepTimerSheet = false },
            onSetSleepTimer = { minutes ->
                viewModel.setSleepTimer(minutes)
                showSleepTimerSheet = false
            },
            onSetSleepTimerAtEndOfTrack = {
                viewModel.setSleepTimerAtEndOfTrack()
                showSleepTimerSheet = false
            },
            onCancelSleepTimer = {
                viewModel.cancelSleepTimer()
                showSleepTimerSheet = false
            }
        )
    }

    if (showShareStorySheet) {
        currentTrack?.let { track ->
            ShareStoryCardBottomSheet(
                track = track,
                syncedLyrics = syncedLyrics,
                plainLyrics = rawLyrics?.plainLyrics,
                activeLineIndex = remember(syncedLyrics, showShareStorySheet, lyricsDisplayConfig.offsetMs) {
                    val curPos = LyricsTimingMath.effectiveLyricsPositionMs(
                        positionProvider(),
                        lyricsDisplayConfig.offsetMs
                    )
                    syncedLyrics.indexOfLast { it.timeMs <= curPos + 150L }.coerceAtLeast(0)
                },
                dominantColor = dominantColor,
                accentColor = resolvedAccent,
                onDismiss = { showShareStorySheet = false }
            )
        }
    }
        }
    }
}
