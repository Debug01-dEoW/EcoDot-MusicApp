package com.example.ecodot.ui.screens

import android.content.pm.ActivityInfo
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.AdaptiveMath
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
private fun NowPlayingAmbientBreathingBackdrop(
    dominantColor: Color,
    accentColor: Color,
    isPlaying: Boolean = true,
    ambientGlowAlpha: Float = 1f
) {
    val tokens = LocalEcoDotThemeTokens.current
    val playbackGainState = animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "np_ambient_gain"
    )
    val shouldAnimate by remember(isPlaying) {
        derivedStateOf { isPlaying || playbackGainState.value > 0.01f }
    }
    val driftState: State<Float>
    val pulseState: State<Float>
    if (shouldAnimate) {
        val ambientTransition = rememberInfiniteTransition(label = "ambient_drift")
        driftState = ambientTransition.animateFloat(
            initialValue = -0.10f,
            targetValue = 0.10f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ambient_drift_x"
        )
        pulseState = ambientTransition.animateFloat(
            initialValue = 0.80f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ambient_alpha"
        )
    } else {
        driftState = remember { mutableFloatStateOf(0f) }
        pulseState = remember { mutableFloatStateOf(0.82f) }
    }

    val coolTone = remember(dominantColor, tokens.coolGradient) {
        androidx.compose.ui.graphics.lerp(dominantColor, tokens.coolGradient, 0.34f)
    }
    val warmTone = remember(accentColor, tokens.warmGradient) {
        androidx.compose.ui.graphics.lerp(accentColor, tokens.warmGradient, 0.38f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .drawBehind {
                // Read animated states strictly inside drawBehind to avoid 120Hz recompositions.
                val playbackGain = playbackGainState.value
                val driftProgress = driftState.value * playbackGain
                val pulseProgress = pulseState.value
                val alphaMul = if (isPlaying) pulseProgress else 0.72f
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to coolTone.copy(alpha = 0.74f * alphaMul),
                        0.38f to coolTone.copy(alpha = 0.36f * alphaMul),
                        0.74f to tokens.surface.copy(alpha = 0.86f),
                        1.0f to tokens.background
                    )
                )
                if (ambientGlowAlpha > 0.01f) {
                    val primaryCenter = Offset(
                        x = size.width * (0.48f + driftProgress),
                        y = size.height * 0.24f
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                warmTone.copy(alpha = (0.28f + 0.14f * playbackGain) * alphaMul * ambientGlowAlpha),
                                coolTone.copy(alpha = 0.22f * alphaMul * ambientGlowAlpha),
                                Color.Transparent
                            ),
                            center = primaryCenter,
                            radius = size.maxDimension * 0.68f
                        )
                    )
                }
            }
    )
}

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

    // Watchdog strictly for Classic EcoDot LazyColumn nested scroll pulling
    LaunchedEffect(listState.isScrollInProgress, playerStyle) {
        if (playerStyle == com.example.ecodot.data.local.prefs.PlayerStyle.ECODOT &&
            !listState.isScrollInProgress &&
            screenOffsetY.value > 0f
        ) {
            dismissOrReset(screenOffsetY.value, 0f)
        }
    }

    val latestPlayerStyle by rememberUpdatedState(playerStyle)
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (latestPlayerStyle != com.example.ecodot.data.local.prefs.PlayerStyle.ECODOT) return Offset.Zero
                if (available.y < 0 && screenOffsetY.value > 0f) {
                    val newOffset = (screenOffsetY.value + available.y).coerceAtLeast(0f)
                    val consumed = screenOffsetY.value - newOffset
                    coroutineScope.launch { screenOffsetY.snapTo(newOffset) }
                    return Offset(0f, -consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (latestPlayerStyle != com.example.ecodot.data.local.prefs.PlayerStyle.ECODOT) return Offset.Zero
                val isUserPull = source == NestedScrollSource.UserInput
                val verticalCone = available.y >= kotlin.math.abs(available.x) * 1.85f
                val pastDeadzone = screenOffsetY.value > 0f || available.y > 10f * currentDensity
                if (isUserPull && verticalCone && pastDeadzone && available.y > 0f && listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                    onPrecisionSwipeDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (latestPlayerStyle != com.example.ecodot.data.local.prefs.PlayerStyle.ECODOT) return Velocity.Zero
                if (screenOffsetY.value > 0f) {
                    dismissOrReset(screenOffsetY.value, available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (latestPlayerStyle != com.example.ecodot.data.local.prefs.PlayerStyle.ECODOT) return Velocity.Zero
                if (screenOffsetY.value > 0f) {
                    dismissOrReset(screenOffsetY.value, available.y)
                }
                return super.onPostFling(consumed, available)
            }
        }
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
            .nestedScroll(nestedScrollConnection)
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
        } else if (activeTrackForStyle != null && playerStyle == com.example.ecodot.data.local.prefs.PlayerStyle.SPOTIFY) {
            val artistStatsSummary = remember(artistUiState.subscribers) {
                artistUiState.subscribers?.trim().orEmpty()
            }
            SpotifyStyleContent(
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
                accentColor = accentColor,
                syncedLyrics = syncedLyrics,
                plainLyrics = rawLyrics?.plainLyrics,
                isLyricsLoading = isLyricsLoading,
                isCrossfading = isCrossfading,
                isTrackAVideo = isTrackAVideo,
                autoMixState = autoMixVisualState,
                videoAspectRatio = videoAspectRatio,
                videoResizeMode = videoResizeMode,
                streamBadgeLabel = resolvedStreamBadge,
                artistHeaderImageUrl = artistUiState.headerImageUrl,
                artistFollowersText = artistStatsSummary,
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
                onOpenEqualizer = onEqualizerClick,
                onOpenPlaylistPicker = { showPlaylistPicker = activeTrackForStyle },
                onOpenQueueSheet = { showQueueSheet = true },
                onOpenFullLyrics = { showFullScreenLyrics = true },
                onOpenShareLyrics = { showShareStorySheet = true },
                onOpenTrackInfo = { showInfoSheet = true },
                onOpenStylePicker = { showPlayerStyleSheet = true },
                onOpenOptionsMenu = { optionsMenuTrack = it },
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
        val npGlassEnabled = LocalLiquidGlassEnabled.current
        val classicLayer = rememberLayerBackdrop()
        val classicBackdrop = if (npGlassEnabled) classicLayer else null

        // Background layers
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (npGlassEnabled) Modifier.layerBackdrop(classicLayer) else Modifier)
        ) {
        when (playerStyle) {
            com.example.ecodot.data.local.prefs.PlayerStyle.APPLE_MUSIC -> {
                // Smooth fallback Apple gradient (uses 18dp lightweight blur instead of 90dp full-screen stall)
                val blurMod = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    Modifier.blur(18.dp)
                } else Modifier
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.sweepGradient(
                                colors = listOf(
                                    dominantColor.copy(alpha = 0.85f),
                                    resolvedAccent.copy(alpha = 0.65f),
                                    androidx.compose.ui.graphics.lerp(dominantColor, tokens.warmGradient, 0.45f),
                                    resolvedAccent.copy(alpha = 0.65f),
                                    dominantColor.copy(alpha = 0.85f)
                                )
                            )
                        )
                        .then(blurMod)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tokens.background.copy(alpha = 0.48f))
                )
            }
            com.example.ecodot.data.local.prefs.PlayerStyle.SPOTIFY -> {
                // Minimal Spotify dark with top theme tint
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tokens.background)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    dominantColor.copy(alpha = 0.45f),
                                    tokens.warmGradient.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
            com.example.ecodot.data.local.prefs.PlayerStyle.ECODOT,
            com.example.ecodot.data.local.prefs.PlayerStyle.MATERIAL_CUBE -> {
                // Isolated drawBehind ambient breathing glow (0 parent recompositions at 120Hz)
                NowPlayingAmbientBreathingBackdrop(
                    dominantColor = dominantColor,
                    accentColor = resolvedAccent,
                    isPlaying = isPlaying
                )
            }
        }
        }

        val isScrolledPastArtwork by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }

        CompositionLocalProvider(com.example.ecodot.ui.components.LocalBackdrop provides null) {
            Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                val topBarBgColor by animateColorAsState(
                        targetValue = if (isScrolledPastArtwork) tokens.surface.copy(alpha = 0.94f) else Color.Transparent,
                        animationSpec = tween(300),
                        label = "topBarBg"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(topBarBgColor)
                            .statusBarsPadding()
                            .padding(
                                horizontal = 16.dp,
                                vertical = if (LocalWindowInfo.current.isCompactHeight) 2.dp else 4.dp
                            )
                            .precisionSwipeDownToDismiss(
                                enabled = true,
                                isTopHandleZone = true,
                                onDragDelta = onPrecisionSwipeDelta,
                                onDragEnd = onPrecisionSwipeEnd,
                                onDragCancel = onPrecisionSwipeCancel
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            coroutineScope.launch { screenOffsetY.snapTo(0f) }
                            onBackClick()
                        }) {
                            Icon(
                                SimpIcons.KeyboardArrowDown,
                                contentDescription = "Minimize",
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = "NOW PLAYING",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 1.2.sp
                                ),
                                color = tokens.textSecondary,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val topBarSubtitle = remember(currentTrack, isTrackAVideo) {
                                when {
                                    isTrackAVideo -> "Music Video"
                                    else -> {
                                        val album = currentTrack?.album.orEmpty()
                                        val isViewCount = album.contains("view", ignoreCase = true)
                                        val isLikeCount = Regex("""\b\d[\d.,]*\s*[kmb]?\s*likes?\b""", RegexOption.IGNORE_CASE).containsMatchIn(album)
                                        val isGenericVideo = album.equals("YouTube Video", ignoreCase = true) ||
                                            album.equals("Video", ignoreCase = true) ||
                                            album.equals("Music Video", ignoreCase = true) ||
                                            album.equals("Video Chart", ignoreCase = true)
                                        val isGeneric = album.startsWith("Search", ignoreCase = true) ||
                                            album.equals("Top Result", ignoreCase = true) ||
                                            album.equals("Unknown", ignoreCase = true) ||
                                            album.equals("Up Next", ignoreCase = true) ||
                                            album.equals("Cached", ignoreCase = true) ||
                                            album.equals("Cache", ignoreCase = true) ||
                                            album.equals("YouTube Music", ignoreCase = true) ||
                                            album.isBlank()

                                        if (!isViewCount && !isLikeCount && !isGenericVideo && !isGeneric) album
                                        else currentTrack?.artist?.takeIf { it.isNotBlank() && it != "Unknown" }
                                            ?: "EcoDot Music"
                                    }
                                }
                            }
                            Text(
                                text = topBarSubtitle,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = poppinsFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                ),
                                color = tokens.textPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .basicMarquee()
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.animation.AnimatedVisibility(visible = isScrolledPastArtwork, enter = fadeIn(), exit = fadeOut()) {
                                IconButton(onClick = { viewModel.togglePlayback() }) {
                                    Icon(
                                        imageVector = if (isPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                                        contentDescription = "Play/Pause",
                                        tint = tokens.textPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            IconButton(onClick = { showPlayerStyleSheet = true }) {
                                Icon(
                                    SimpIcons.Style,
                                    contentDescription = "Switch player style",
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(onClick = { currentTrack?.let { optionsMenuTrack = it } }) {
                                Icon(
                                    SimpIcons.MoreVert,
                                    contentDescription = "Options",
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
            }
        ) { padding ->
            val windowInfo = LocalWindowInfo.current
            currentTrack?.let { track ->
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .displayCutoutPadding()
                ) {
                    val containerWidthDp = maxWidth.value
                    val containerHeightDp = maxHeight.value

                    val renderArtworkStage: @Composable (Float, Float) -> Unit = { stageW, stageH ->
                        // 1. Artwork Squircle with horizontal swipe to skip & drag down to minimize
                        val view = androidx.compose.ui.platform.LocalView.current
                            val coroutineScope = rememberCoroutineScope()
                            val isVideo = isTrackAVideo
                            val isTwoPane = windowInfo.playerLayoutMode != PlayerLayoutMode.STACKED
                            val stageFrameWidth: Dp
                            val stageFrameHeight: Dp
                            if (isVideo) {
                                val vBounds = PlayerStyleMath.computeResponsiveVideoFrame(
                                    maxWidthDp = (stageW * 0.94f).coerceAtLeast(160f),
                                    maxHeightDp = (stageH * 0.90f).coerceAtLeast(110f),
                                    topChromeDp = 0f,
                                    bottomGapDp = 0f,
                                    aspectRatio = 16f / 9f
                                )
                                stageFrameWidth = vBounds.widthDp.dp
                                stageFrameHeight = vBounds.heightDp.dp
                            } else {
                                val sideDp = AdaptiveMath.computeAdaptiveArtworkSizeDp(
                                    paneWidthDp = stageW,
                                    paneHeightDp = stageH,
                                    isTwoPane = isTwoPane
                                )
                                stageFrameWidth = sideDp.dp
                                stageFrameHeight = sideDp.dp
                            }
                            val cornerRadius = if (isVideo) 16.dp else 12.dp
                            val cardShape = RoundedCornerShape(cornerRadius)

                            val artworkScale by animateFloatAsState(
                                targetValue = if (isPlaying) 1.0f else 0.94f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessLow
                                ),
                                label = "artwork_scale"
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = if (isVideo || isTwoPane) 2.dp else 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isVideo) {
                                    Box(
                                        modifier = Modifier
                                            .width(stageFrameWidth + 24.dp)
                                            .height(stageFrameHeight + 36.dp)
                                            .offset { IntOffset(artworkOffsetX.value.roundToInt(), 0) }
                                            .drawBehind {
                                                drawRoundRect(
                                                    brush = Brush.radialGradient(
                                                        colors = listOf(
                                                            dominantColor.copy(alpha = 0.42f),
                                                            androidx.compose.ui.graphics.lerp(resolvedAccent, tokens.warmGradient, 0.35f).copy(alpha = 0.22f),
                                                            Color.Transparent
                                                        )
                                                    ),
                                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(32.dp.toPx(), 32.dp.toPx())
                                                )
                                            }
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(width = stageFrameWidth, height = stageFrameHeight)
                                        .offset { IntOffset(artworkOffsetX.value.roundToInt(), 0) }
                                        .graphicsLayer {
                                            scaleX = artworkScale * (1f - (kotlin.math.abs(artworkOffsetX.value) / 3000f)).coerceIn(0.92f, 1f)
                                            scaleY = artworkScale * (1f - (kotlin.math.abs(artworkOffsetX.value) / 3000f)).coerceIn(0.92f, 1f)
                                            alpha = (1f - (kotlin.math.abs(artworkOffsetX.value) / 900f) * 0.40f).coerceIn(0.60f, 1f)
                                        }
                                        .shadow(
                                            elevation = 16.dp,
                                            shape = cardShape,
                                            spotColor = Color.Black.copy(alpha = 0.65f),
                                            ambientColor = Color.Transparent
                                        )
                                        .clip(cardShape)
                                        .background(tokens.surface)
                                        .then(
                                            if (!isVideo) {
                                                Modifier.pointerInput(Unit) {
                                                    awaitEachGesture {
                                                        val down = awaitFirstDown(requireUnconsumed = false)
                                                        val velocityTracker = VelocityTracker()
                                                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                                                        var isHorizontalDrag: Boolean? = null
                                                        var accumulatedX = 0f
                                                        var accumulatedY = 0f

                                                        drag(down.id) { change ->
                                                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                                                            val dragDelta = change.position - change.previousPosition
                                                            accumulatedX += dragDelta.x
                                                            accumulatedY += dragDelta.y

                                                            if (isHorizontalDrag == null) {
                                                                val absX = kotlin.math.abs(accumulatedX)
                                                                val absY = kotlin.math.abs(accumulatedY)
                                                                if (absX > 10f || absY > 10f) {
                                                                    isHorizontalDrag = absX >= absY
                                                                }
                                                            }

                                                            if (isHorizontalDrag == true) {
                                                                change.consume()
                                                                val damping = (1f - (kotlin.math.abs(artworkOffsetX.value) / 2200f)).coerceIn(0.45f, 0.95f)
                                                                coroutineScope.launch {
                                                                    artworkOffsetX.snapTo(artworkOffsetX.value + dragDelta.x * damping)
                                                                }
                                                            } else if (isHorizontalDrag == false) {
                                                                if (accumulatedY > 0f || screenOffsetY.value > 0f) {
                                                                    change.consume()
                                                                    val damping = (1f - (screenOffsetY.value / 3200f)).coerceIn(0.4f, 0.9f)
                                                                    coroutineScope.launch {
                                                                        screenOffsetY.snapTo((screenOffsetY.value + dragDelta.y * damping).coerceAtLeast(0f))
                                                                    }
                                                                }
                                                            }
                                                        }

                                                        val totalDist = kotlin.math.sqrt(accumulatedX * accumulatedX + accumulatedY * accumulatedY)
                                                        if (totalDist < 12f) {
                                                            // Tap on artwork
                                                        } else if (isHorizontalDrag == true) {
                                                            val velocityX = velocityTracker.calculateVelocity().x
                                                            val curX = artworkOffsetX.value
                                                            coroutineScope.launch {
                                                                if (curX < -90f || velocityX < -750f) {
                                                                    view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                                                                    artworkOffsetX.animateTo(-600f, tween(130, easing = FastOutLinearInEasing))
                                                                    viewModel.skipNext()
                                                                    artworkOffsetX.snapTo(600f)
                                                                    artworkOffsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow))
                                                                } else if (curX > 90f || velocityX > 750f) {
                                                                    view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                                                                    artworkOffsetX.animateTo(600f, tween(130, easing = FastOutLinearInEasing))
                                                                    viewModel.skipPrevious()
                                                                    artworkOffsetX.snapTo(-600f)
                                                                    artworkOffsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow))
                                                                } else {
                                                                    artworkOffsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow))
                                                                }
                                                            }
                                                        } else if (isHorizontalDrag == false) {
                                                            val velocityY = velocityTracker.calculateVelocity().y
                                                            val curY = screenOffsetY.value
                                                            if (curY > 120f || velocityY > 700f) {
                                                                view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                                                            }
                                                            dismissOrReset(curY, velocityY)
                                                        }
                                                    }
                                                }
                                            } else {
                                                Modifier.clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    showVideoControls = !showVideoControls
                                                }
                                            }
                                        )
                                ) {
                                    var currentArtworkUrl by remember(track.id, track.albumArtUri) {
                                        mutableStateOf(
                                            com.example.ecodot.data.remote.YouTubeParser.getHighResUrl(
                                                track.albumArtUri,
                                                isWide = isVideo
                                            ) ?: track.albumArtUri
                                        )
                                    }
                                    val inlineStageLayer = rememberLayerBackdrop()
                                    val inlineVideoBackdrop = if (npGlassEnabled) inlineStageLayer else null
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(if (npGlassEnabled && isVideo) Modifier.layerBackdrop(inlineStageLayer) else Modifier)
                                    ) {
                                        com.example.ecodot.ui.components.PlaybackPauseBlurBox(
                                            isPlaying = isPlaying,
                                            pausedBlurDp = 28.dp,
                                            pausedScale = 1.05f,
                                            pausedDimAlpha = 0.22f,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            com.example.ecodot.ui.components.player.AutoMixCoverTransitionStage(
                                                autoMixState = autoMixVisualState,
                                                isTrackAVideo = isVideo || isTrackAVideo,
                                                isPlaying = isPlaying,
                                                accentColor = resolvedAccent,
                                                modifier = Modifier.fillMaxSize()
                                            ) {
                                                AsyncImage(
                                                    model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                                        .data(currentArtworkUrl)
                                                        .size(960, 960)
                                                        .crossfade(true)
                                                        .build(),
                                                    contentDescription = track.title,
                                                    placeholder = androidx.compose.ui.graphics.vector.rememberVectorPainter(SimpIcons.MusicNote),
                                                    error = androidx.compose.ui.graphics.vector.rememberVectorPainter(SimpIcons.MusicNote),
                                                    onError = {
                                                        com.example.ecodot.data.remote.YouTubeParser.getFallbackThumbUrl(currentArtworkUrl)?.let { fallback ->
                                                            currentArtworkUrl = fallback
                                                        }
                                                    },
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            }
                                            if (isVideo && controller != null) {
                                                androidx.compose.ui.viewinterop.AndroidView(
                                                    factory = { ctx ->
                                                        (android.view.LayoutInflater.from(ctx).inflate(
                                                            com.example.ecodot.R.layout.responsive_player_video_view,
                                                            null
                                                        ) as androidx.media3.ui.PlayerView).apply {
                                                            useController = false
                                                            resizeMode = videoResizeMode
                                                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                                            setKeepContentOnPlayerReset(true)
                                                            keepScreenOn = true
                                                        }
                                                    },
                                                    update = { playerView ->
                                                        playerView.player = controller
                                                        playerView.resizeMode = videoResizeMode
                                                    },
                                                    onRelease = { playerView ->
                                                        playerView.player = null
                                                    },
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                    }
                                    if (isVideo && controller != null) {

                                        // In-video Controls Overlay (Crystal Liquid Glass Blur controls)
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = showVideoControls,
                                            enter = androidx.compose.animation.fadeIn(tween(180)),
                                            exit = androidx.compose.animation.fadeOut(tween(220)),
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = 0.28f))
                                            ) {
                                                // Top-Right: Fullscreen orientation toggle
                                                IconButton(
                                                    onClick = {
                                                        isVideoFullscreen = !isVideoFullscreen
                                                    },
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(6.dp)
                                                        .size(42.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = SimpIcons.Fullscreen,
                                                        contentDescription = "Fullscreen",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                }

                                                // Center: Rewind 5s, Play/Pause, Forward 5s in Crystal Blur circles
                                                Row(
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .fillMaxWidth(0.82f),
                                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    LiquidGlassPlaybackButton(
                                                        icon = SimpIcons.Replay5,
                                                        contentDescription = "Rewind 5s",
                                                        backdrop = inlineVideoBackdrop,
                                                        size = 52.dp,
                                                        iconSize = 28.dp,
                                                        onClick = {
                                                            controller?.let { c ->
                                                                val target = (c.currentPosition - 5000L).coerceAtLeast(0L)
                                                                c.seekTo(target)
                                                            }
                                                        }
                                                    )

                                                    LiquidGlassPlaybackButton(
                                                        icon = if (isPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                                        backdrop = inlineVideoBackdrop,
                                                        size = 68.dp,
                                                        iconSize = 32.dp,
                                                        iconOffsetX = if (!isPlaying) 1.5.dp else 0.dp,
                                                        onClick = { viewModel.togglePlayback() }
                                                    )

                                                    LiquidGlassPlaybackButton(
                                                        icon = SimpIcons.Forward5,
                                                        contentDescription = "Forward 5s",
                                                        backdrop = inlineVideoBackdrop,
                                                        size = 52.dp,
                                                        iconSize = 28.dp,
                                                        onClick = {
                                                            controller?.let { c ->
                                                                val dur = if (c.duration > 0) c.duration else Long.MAX_VALUE
                                                                val target = (c.currentPosition + 5000L).coerceAtMost(dur)
                                                                c.seekTo(target)
                                                            }
                                                        }
                                                    )
                                                }

                                                // Bottom-Right: Subtitles toggle
                                                IconButton(
                                                    onClick = {
                                                        showCaptions = !showCaptions
                                                    },
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(6.dp)
                                                        .size(42.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (showCaptions) SimpIcons.SubtitlesOff else SimpIcons.Subtitles,
                                                        contentDescription = "Subtitles",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                        }

                                        // Live Synced Subtitles/Captions pill on video when enabled
                                        if (showCaptions) {
                                            val currentCapLine by remember(syncedLyrics, positionProvider, lyricsDisplayConfig.offsetMs) {
                                                derivedStateOf {
                                                    val pos = LyricsTimingMath.effectiveLyricsPositionMs(
                                                        positionProvider(),
                                                        lyricsDisplayConfig.offsetMs
                                                    )
                                                    syncedLyrics.lastOrNull { it.timeMs <= pos }?.text.orEmpty()
                                                }
                                            }
                                            if (currentCapLine.isNotBlank()) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .padding(bottom = 12.dp, start = 14.dp, end = 14.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color.Black.copy(alpha = 0.65f))
                                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                                ) {
                                                    Text(
                                                        text = currentCapLine,
                                                        color = tokens.textPrimary,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        fontFamily = InterFontFamily,
                                                        textAlign = TextAlign.Center,
                                                        maxLines = 2
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                } // Closes outer centering Box for ambient halo & video card
                        }

                        val renderControlsDeck: @Composable () -> Unit = {
                            val compact = windowInfo.isCompactHeight
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // 2. Inline Lyric Line (SimpMusic: Only when NOT in video mode)
                                if (!isTrackAVideo) {
                                    val readEffectiveLyricPosition: () -> Long = remember(positionProvider, lyricsDisplayConfig.offsetMs) {
                                        {
                                            LyricsTimingMath.effectiveLyricsPositionMs(
                                                positionProvider(),
                                                lyricsDisplayConfig.offsetMs
                                            )
                                        }
                                    }
                                    val activeLyricIdx by remember(syncedLyrics, readEffectiveLyricPosition) {
                                        derivedStateOf {
                                            val pos = readEffectiveLyricPosition()
                                            syncedLyrics.indexOfLast { it.timeMs <= pos }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(if (compact) 2.dp else 10.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(if (compact) 24.dp else 34.dp)
                                            .padding(horizontal = 24.dp)
                                            .clickable { showFullScreenLyrics = true },
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Crossfade(
                                            targetState = activeLyricIdx,
                                            animationSpec = tween(durationMillis = 280),
                                            label = "inline_lyric_crossfade"
                                        ) { idx ->
                                            val line = syncedLyrics.getOrNull(idx)
                                            if (line != null && line.text.isNotBlank()) {
                                                com.example.ecodot.ui.components.player.LetterSyncedActiveLyricText(
                                                    line = line,
                                                    nextLineTimeMs = syncedLyrics.getOrNull(idx + 1)?.timeMs,
                                                    readPosition = readEffectiveLyricPosition,
                                                    isPlaying = isPlaying,
                                                    accentColor = resolvedAccent,
                                                    style = MaterialTheme.typography.bodyLarge.copy(
                                                        fontFamily = InterFontFamily,
                                                        fontSize = if (compact) 13.sp else 14.5.sp,
                                                        fontWeight = FontWeight.Medium
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    inactiveAlpha = 0.50f,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .basicMarquee()
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.height(if (compact) 4.dp else 20.dp))
                                }

                                // 3. Track Info Row & Like Button (SimpMusic Exact)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .padding(top = if (compact) 2.dp else 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title.ifEmpty { "Unknown Title" },
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = poppinsFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = if (compact) 18.5.sp else 21.sp
                                        ),
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        modifier = Modifier.basicMarquee()
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (track.isExplicit || track.title.contains("explicit", true) || track.album.contains("explicit", true)) {
                                            ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                                        }
                                        Text(
                                            text = track.artist.ifEmpty { "Unknown Artist" },
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = InterFontFamily,
                                                fontWeight = FontWeight.Normal,
                                                fontSize = if (compact) 13.sp else 14.sp
                                            ),
                                            color = tokens.textSecondary,
                                            maxLines = 1,
                                            modifier = Modifier
                                                .basicMarquee()
                                                .clickable(enabled = !track.artistId.isNullOrEmpty()) {
                                                    track.artistId?.let { artistId ->
                                                        onBackClick()
                                                        navController?.navigate("artist/$artistId")
                                                    }
                                                }
                                        )
                                    }
                                }
                                    IconButton(onClick = { viewModel.likeCurrentTrack() }) {
                                        val heartScale by animateFloatAsState(
                                            targetValue = if (isLiked) 1.2f else 1f,
                                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                            label = "heart_scale"
                                        )
                                        Icon(
                                            imageVector = if (isLiked) SimpIcons.Favorite else SimpIcons.FavoriteBorder,
                                            contentDescription = "Like",
                                            tint = if (isLiked) resolvedAccent else tokens.textPrimary,
                                            modifier = Modifier
                                                .size(if (compact) 24.dp else 28.dp)
                                                .scale(heartScale)
                                        )
                                    }
                                }

                                // 4. Progress Seek Bar (SimpMusic Continuous Slider)
                                Spacer(modifier = Modifier.height(if (compact) 4.dp else 18.dp))
                                ContinuousSeekBar(
                                    position = 0L,
                                    positionProvider = positionProvider,
                                    duration = duration,
                                    accentColor = resolvedAccent,
                                    onSeek = { viewModel.seekTo(it) },
                                    formatDuration = { viewModel.formatDuration(it) },
                                    isCrossfading = isCrossfading,
                                    crossfadeLabel = com.example.ecodot.ui.components.player.resolveMixStatusLabel(
                                        autoMixVisualState,
                                        isTrackAVideo
                                    ),
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                )

                                // 5. Playback Controls Row (SimpMusic Layout: Shuffle, Previous, Large Play Button, Next, Repeat)
                                Spacer(modifier = Modifier.height(if (compact) 4.dp else 14.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Shuffle
                                AnimatedControlIcon(
                                    icon = SimpIcons.Shuffle,
                                    active = shuffleMode,
                                    activeColor = resolvedAccent,
                                    size = if (compact) 20 else 24,
                                    onClick = { viewModel.toggleShuffle() }
                                )

                                // Previous (Crystal Blur Circle)
                                LiquidGlassPlaybackButton(
                                    icon = SimpIcons.SkipPrevious,
                                    contentDescription = "Previous",
                                    backdrop = classicBackdrop,
                                    size = if (compact) 46.dp else 54.dp,
                                    iconSize = if (compact) 22.dp else 26.dp,
                                    onClick = { viewModel.skipPrevious() }
                                )

                                // Center Crystal Blur Play/Pause Button
                                LiquidGlassPlaybackButton(
                                    icon = if (isPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    backdrop = classicBackdrop,
                                    size = if (compact) 58.dp else 76.dp,
                                    iconSize = if (compact) 28.dp else 34.dp,
                                    iconOffsetX = if (!isPlaying) 1.5.dp else 0.dp,
                                    onClick = { viewModel.togglePlayback() }
                                )

                                // Next (Crystal Blur Circle)
                                LiquidGlassPlaybackButton(
                                    icon = SimpIcons.SkipNext,
                                    contentDescription = "Next",
                                    backdrop = classicBackdrop,
                                    size = if (compact) 46.dp else 54.dp,
                                    iconSize = if (compact) 22.dp else 26.dp,
                                    onClick = { viewModel.skipNext() }
                                )

                                // Repeat
                                AnimatedControlIcon(
                                    icon = if (repeatMode == Player.REPEAT_MODE_ONE)
                                        SimpIcons.RepeatOne
                                    else SimpIcons.Repeat,
                                    active = repeatMode != Player.REPEAT_MODE_OFF,
                                    activeColor = resolvedAccent,
                                    size = if (compact) 20 else 24,
                                    onClick = { viewModel.cycleRepeatMode() }
                                )
                            }

                            // 6. Bottom Action Quick Row (SimpMusic Exact: Info, Headphones, Lyrics on Left | PlaylistAdd, Queue on Right)
                            Spacer(modifier = Modifier.height(if (compact) 4.dp else 14.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .height(if (compact) 30.dp else 36.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Left cluster: Info + Audio Output/Equalizer + Lyrics
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { showInfoSheet = true },
                                        modifier = Modifier.size(if (compact) 28.dp else 32.dp)
                                    ) {
                                        Icon(
                                            imageVector = SimpIcons.Info,
                                            contentDescription = "Track Info",
                                            tint = tokens.textPrimary,
                                            modifier = Modifier.size(if (compact) 20.dp else 24.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = onEqualizerClick,
                                        modifier = Modifier.size(if (compact) 28.dp else 32.dp)
                                    ) {
                                        Icon(
                                            imageVector = SimpIcons.Headphones,
                                            contentDescription = "Audio Output / Equalizer",
                                            tint = tokens.textPrimary,
                                            modifier = Modifier.size(if (compact) 20.dp else 24.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { showFullScreenLyrics = true },
                                        modifier = Modifier.size(if (compact) 28.dp else 32.dp)
                                    ) {
                                        Icon(
                                            imageVector = SimpIcons.CommentOutline,
                                            contentDescription = "Lyrics / Subtitles",
                                            tint = tokens.textPrimary,
                                            modifier = Modifier.size(if (compact) 20.dp else 24.dp)
                                        )
                                    }
                                }

                                // Right cluster: PlaylistAdd + Queue
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { showPlaylistPicker = track },
                                        modifier = Modifier.size(if (compact) 28.dp else 32.dp)
                                    ) {
                                        Icon(
                                            imageVector = SimpIcons.PlaylistAdd,
                                            contentDescription = "Add to Playlist",
                                            tint = tokens.textPrimary,
                                            modifier = Modifier.size(if (compact) 20.dp else 24.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { showQueueSheet = true },
                                        modifier = Modifier.size(if (compact) 28.dp else 32.dp)
                                    ) {
                                        Icon(
                                            imageVector = SimpIcons.QueueMusic,
                                            contentDescription = "Queue",
                                            tint = tokens.textPrimary,
                                            modifier = Modifier.size(if (compact) 20.dp else 24.dp)
                                        )
                                    }
                                }
                            }
                            } // end controls Column
                        }

                        val renderDetailsItems: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
                            // 7. SimpMusic-Style Synced Lyrics Card
                            item {
                                Spacer(modifier = Modifier.height(if (windowInfo.isCompactHeight) 20.dp else 36.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                                    .background(tokens.surfaceElevated)
                                    .border(0.8.dp, tokens.borderSubtle, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                                    .clickable { showFullScreenLyrics = true }
                            ) {
                                com.example.ecodot.ui.components.player.AnimatedLyricsGradientBackground(
                                    color = dominantColor,
                                    warmColor = tokens.warmGradient,
                                    artUrl = track.albumArtUri,
                                    isPlaying = isPlaying,
                                    modifier = Modifier.matchParentSize()
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 20.dp, vertical = 14.dp)
                                ) {
                                    // Subtle SimpMusic pill drag handle
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterHorizontally)
                                            .width(36.dp)
                                            .height(4.dp)
                                            .background(tokens.borderStrong, CircleShape)
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))

                                    // Header: Lyrics, Share, and "SHOW" button
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Lyrics",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = poppinsFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 16.sp
                                            ),
                                            color = tokens.textPrimary
                                        )

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            com.example.ecodot.ui.components.LiquidGlassPlaybackButton(
                                                icon = SimpIcons.Share,
                                                contentDescription = "Share",
                                                backdrop = classicBackdrop,
                                                size = 34.dp,
                                                iconSize = 16.dp,
                                                surfaceAlpha = 0.16f,
                                                blurDp = 12.dp,
                                                onClick = { showShareStorySheet = true }
                                            )

                                            com.example.ecodot.ui.components.LiquidGlassCapsule(
                                                backdrop = classicBackdrop,
                                                onClick = { showFullScreenLyrics = true },
                                                surfaceAlpha = 0.16f,
                                                blurDp = 12.dp,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        SimpIcons.Fullscreen,
                                                        contentDescription = "Expand",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Text(
                                                        text = "EXPAND",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = InterFontFamily,
                                                            fontWeight = FontWeight.Medium,
                                                            fontSize = 11.sp,
                                                            letterSpacing = 0.8.sp
                                                        ),
                                                        color = Color.White
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    // Lyrics Content
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(310.dp)
                                    ) {
                                        LyricsPanel(
                                            syncedLyrics = syncedLyrics,
                                            currentPosition = 0L,
                                            positionProvider = positionProvider,
                                            plainLyrics = rawLyrics?.plainLyrics,
                                            isLyricsLoading = isLyricsLoading,
                                            onSeek = { viewModel.seekTo(it) },
                                            isFullScreen = false,
                                            backgroundColor = Color.Transparent,
                                            accentColor = resolvedAccent,
                                            isPlaying = isPlaying,
                                            backdrop = classicBackdrop
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Card Footer: Line Synced • Synced by LRCLIB
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        com.example.ecodot.ui.components.LiquidGlassCapsule(
                                            backdrop = classicBackdrop,
                                            surfaceAlpha = 0.14f,
                                            blurDp = 12.dp,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = if (syncedLyrics.isNotEmpty()) "Line synced · Tap any line to seek" else "Lyrics provided by LRCLIB",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = InterFontFamily,
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 11.sp
                                                ),
                                                color = Color.White.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                    // 7. About the Artist Card
                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                        val subscriberBadge = artistUiState.subscribers
                            ?.takeIf { it.isNotBlank() }
                            ?.uppercase()
                            ?: if (track.isYouTube) "YOUTUBE MUSIC ARTIST" else "LOCAL ARTIST"
                        val artistSubline = artistUiState.subscribers
                            ?.takeIf { it.isNotBlank() }
                            ?: track.album.takeIf { it.isNotBlank() && !it.equals("Unknown Album", true) }
                            ?: "EcoDot Library"

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .height(280.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .border(0.8.dp, tokens.borderSubtle, RoundedCornerShape(24.dp))
                                .clickable {
                                    track.artistId?.let { aid ->
                                        onBackClick()
                                        navController?.navigate("artist/$aid")
                                    }
                                }
                        ) {
                            // Background profile photo or dark placeholder fallback
                            val imageUrl = artistUiState.headerImageUrl
                            if (!imageUrl.isNullOrEmpty()) {
                                AsyncImage(
                                    model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                        .data(imageUrl).crossfade(true).build(),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(tokens.surface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.Person,
                                        contentDescription = null,
                                        tint = tokens.textMuted.copy(alpha = 0.25f),
                                        modifier = Modifier.size(100.dp)
                                    )
                                }
                            }

                            // Dark gradient overlay
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Black.copy(alpha = 0.3f),
                                                Color.Transparent,
                                                tokens.background.copy(alpha = 0.90f)
                                            )
                                        )
                                    )
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(percent = 50))
                                            .background(tokens.surfaceElevated.copy(alpha = 0.72f))
                                            .border(0.5.dp, tokens.borderStrong, RoundedCornerShape(percent = 50))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = subscriberBadge,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = InterFontFamily,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 9.5.sp,
                                                letterSpacing = 0.8.sp
                                            ),
                                            color = tokens.textPrimary
                                        )
                                    }

                                    Text(
                                        text = "ABOUT THE ARTIST",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 9.sp,
                                            letterSpacing = 0.8.sp
                                        ),
                                        color = tokens.textMuted
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = poppinsFamily
                                        ),
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = artistSubline,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = InterFontFamily
                                        ),
                                        color = tokens.textSecondary,
                                        fontWeight = FontWeight.Normal
                                    )
                                    if (artistUiState.bio.isNotEmpty()) {
                                        Text(
                                            text = artistUiState.bio,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = InterFontFamily
                                            ),
                                            color = tokens.textMuted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 8. Credits Card (synced from video metadata & description)
                    item {
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = "CREDITS",
                            fontSize = 11.sp,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            color = tokens.textMuted,
                            letterSpacing = 1.2.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 8.dp)
                        )

                        val syncedInfo = videoInfo?.takeIf { it.videoId == track.id }
                        val parsedDescriptionCredits = remember(syncedInfo?.description) {
                            syncedInfo?.description
                                ?.takeIf { it.isNotBlank() }
                                ?.let { com.example.ecodot.ui.components.player.parseYouTubeDescription(it).first }
                                .orEmpty()
                        }
                        val songCredits = remember(track.id, syncedInfo, parsedDescriptionCredits) {
                            if (parsedDescriptionCredits.isNotEmpty()) {
                                parsedDescriptionCredits
                            } else {
                                buildList {
                                    add("Performing Artist" to track.artist)
                                    syncedInfo?.channelName
                                        ?.takeIf { it.isNotBlank() && !it.equals(track.artist, ignoreCase = true) }
                                        ?.let { add("Channel" to it) }
                                    track.album
                                        .takeIf { it.isNotBlank() && !it.equals("Unknown Album", true) }
                                        ?.let { add("Album" to it) }
                                    add("Source" to if (track.isYouTube) "YouTube Music" else "Local Storage")
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(tokens.surface)
                                .border(0.8.dp, tokens.borderSubtle, RoundedCornerShape(20.dp))
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            songCredits.forEach { (label, name) ->
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        color = tokens.textMuted
                                    )
                                    Text(
                                        text = name,
                                        fontSize = 14.sp,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Normal,
                                        color = tokens.textPrimary
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(64.dp))
                    }
                } // end renderDetailsItems

                when (windowInfo.playerLayoutMode) {
                    PlayerLayoutMode.SIDE_BY_SIDE -> {
                        val hingeGapDp = if (windowInfo.foldPosture == FoldPosture.BOOK && windowInfo.hingeBoundsDp != null) {
                            windowInfo.hingeBoundsDp.widthDp.coerceAtLeast(16f)
                        } else {
                            12f
                        }
                        val paneWidthDp = ((containerWidthDp - hingeGapDp - 24f) / 2f).coerceAtLeast(200f)
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.Center
                            ) {
                                renderArtworkStage(paneWidthDp, containerHeightDp)
                            }
                            Spacer(modifier = Modifier.width(hingeGapDp.dp))
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                item {
                                    if (!windowInfo.isCompactHeight) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                    renderControlsDeck()
                                }
                                renderDetailsItems()
                            }
                        }
                    }

                    PlayerLayoutMode.TOP_BOTTOM_HINGE -> {
                        val topPaneH = ((windowInfo.hingeBoundsDp?.topDp ?: (containerHeightDp * 0.48f)) - 56f)
                            .coerceIn(130f, containerHeightDp * 0.55f)
                        val hingeH = (windowInfo.hingeBoundsDp?.heightDp ?: 16f).coerceAtLeast(12f)
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(topPaneH.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                renderArtworkStage(minOf(containerWidthDp, 540f), topPaneH)
                            }
                            Spacer(modifier = Modifier.height(hingeH.dp))
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .widthIn(max = 600.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                item {
                                    renderControlsDeck()
                                }
                                renderDetailsItems()
                            }
                        }
                    }

                    PlayerLayoutMode.STACKED -> {
                        val stageMaxWidthDp = minOf(containerWidthDp, 600f)
                        val stageMaxHeightDp = (containerHeightDp * 0.48f).coerceAtLeast(150f)
                        AdaptiveCenteredBox(
                            maxWidth = 600.dp,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                item {
                                    renderArtworkStage(stageMaxWidthDp, stageMaxHeightDp)
                                }
                                item {
                                    renderControlsDeck()
                                }
                                renderDetailsItems()
                            }
                        }
                    }
                }
                } // end BoxWithConstraints
            } ?: run {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = tokens.accent)
                }
            }
        }

        } // end else (EcoDot Classic player)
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
