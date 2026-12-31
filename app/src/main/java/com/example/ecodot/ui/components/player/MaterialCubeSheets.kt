package com.example.ecodot.ui.components.player

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.media3.session.MediaController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.local.prefs.PlayerStyle
import com.example.ecodot.data.local.prefs.VideoQuality
import com.example.ecodot.data.remote.YouTubeParser
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.ExplicitBadge
import com.example.ecodot.ui.components.LocalLiquidGlassEnabled
import com.example.ecodot.ui.components.ecoMarquee
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.poppinsFamily
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

private val SoftCoralInk = Color(0xFFFF9A93)

/**
 * Container-free **Android 17 / Google Pixel Material 3 Expressive** Queue overlay strictly for
 * **Material Cube** (preserves drag-to-reorder, swipe-to-remove, Endless toggle, and recommendations).
 */
@Composable
fun MaterialCubeQueueOverlay(
    currentTrack: Track?,
    upcomingTracks: List<Track>,
    historyRecommendations: List<Track>,
    currentQueueIndex: Int,
    controller: MediaController?,
    dominantColor: Color,
    accentColor: Color,
    isPlaying: Boolean,
    isTrackAVideo: Boolean,
    endlessMode: Boolean,
    onToggleEndless: () -> Unit,
    onSkipToQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveFromQueue: (Int, Track) -> Unit,
    onAddRecommendationToQueue: (Track) -> Unit,
    onOpenTrackOptions: (Track, Int?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val view = LocalView.current
    val listState = rememberLazyListState()
    val glassEnabled = LocalLiquidGlassEnabled.current
    val queueLayer = rememberLayerBackdrop()
    val queueBackdrop: Backdrop? = if (glassEnabled) queueLayer else null

    val resolvedAccent = if (accentColor == Color.Black || accentColor == Color.Unspecified) {
        Color(0xFFC4B5FD)
    } else {
        accentColor
    }

    DisposableEffect(view) {
        val window = context.findCubeActivity()?.window
        val insets = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevStatus = insets?.isAppearanceLightStatusBars ?: false
        val prevNav = insets?.isAppearanceLightNavigationBars ?: false
        insets?.isAppearanceLightStatusBars = false
        insets?.isAppearanceLightNavigationBars = false
        onDispose {
            insets?.isAppearanceLightStatusBars = prevStatus
            insets?.isAppearanceLightNavigationBars = prevNav
        }
    }

    val dragState = rememberQueueDragReorderState(itemCount = upcomingTracks.size) { fromRel, toRel ->
        onMoveQueueItem(currentQueueIndex + 1 + fromRel, currentQueueIndex + 1 + toRel)
    }

    val infinite = rememberInfiniteTransition(label = "cubeQueueMotion")
    val markerMorph by infinite.animateFloat(
        initialValue = 0f,
        targetValue = MaterialCubeMath.EXPRESSIVE_SHAPES.size.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cubeQueueMorph"
    )
    val eqPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cubeQueueEq"
    )
    val activeCoverShape = remember(markerMorph) { ExpressiveCubeShape(markerMorph, 0f) }

    Box(modifier = modifier.fillMaxSize()) {
        if (currentTrack != null) {
            MaterialCubeAmbientCanvasBackdrop(
                track = currentTrack,
                dominantColor = dominantColor,
                accentColor = resolvedAccent,
                isPlaying = isPlaying,
                isTrackAVideo = isTrackAVideo,
                controller = controller,
                scrimAlpha = 0.72f,
                renderLiveVideoCanvas = false,
                modifier = if (glassEnabled) Modifier.layerBackdrop(queueLayer) else Modifier
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0E0E12))
                    .then(if (glassEnabled) Modifier.layerBackdrop(queueLayer) else Modifier)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AdaptiveCenteredBox(maxWidth = 720.dp, modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: Soft Liquid Glass close circle + Queue title + Pixel pill Endless switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CubeHeaderCircleButton(
                        backdrop = queueBackdrop,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onDismiss()
                        }
                    ) {
                        PixelIconChevronDown(tint = CubeInkOnBackdrop, size = 22.dp)
                    }
                    Text(
                        text = "Queue",
                        fontFamily = poppinsFamily,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeInkOnBackdrop
                    )
                }

                // Minimal Android 17 Pixel pill switch (alabaster active — no harsh red toggle!)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onToggleEndless()
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Endless",
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = CubeInkOnBackdrop.copy(alpha = if (endlessMode) 1f else 0.62f)
                    )
                    PixelMinimalSwitch(checked = endlessMode)
                }
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 6.dp,
                    bottom = 48.dp
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                // Now Playing — completely frameless with morphing scalloped artwork
                currentTrack?.let { track ->
                    item(key = "cube_queue_now_playing") {
                        Text(
                            text = "NOW PLAYING",
                            fontFamily = InterFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.6.sp,
                            color = CubeInkMuted,
                            modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 26.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val artUrl = remember(track.id, track.albumArtUri) {
                                YouTubeParser.getHighResUrl(track.albumArtUri, isWide = false) ?: track.albumArtUri
                            }
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(artUrl).size(160, 160).crossfade(true).build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(activeCoverShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title.uppercase(),
                                    fontFamily = poppinsFamily,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.3.sp,
                                    color = CubePlaySurface,
                                    maxLines = 1,
                                    modifier = Modifier.fillMaxWidth().ecoMarquee()
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (track.isExplicit || track.title.contains("explicit", true) || track.album.contains("explicit", true)) {
                                        ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                                    }
                                    Text(
                                        text = track.artist,
                                        fontFamily = InterFontFamily,
                                        fontSize = 13.sp,
                                        color = CubeInkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            // Subtle animated playing wave bars
                            Canvas(modifier = Modifier.size(width = 18.dp, height = 16.dp)) {
                                val barW = 2.6.dp.toPx()
                                val gap = (size.width - barW * 3f) / 2f
                                for (b in 0..2) {
                                    val hFrac = if (isPlaying) {
                                        (0.35f + 0.65f * ((sin(eqPhase + b * 1.4f) + 1f) / 2f))
                                    } else 0.25f
                                    val barH = size.height * hFrac
                                    drawRoundRect(
                                        color = CubePlaySurface,
                                        topLeft = Offset(b * (barW + gap), (size.height - barH) / 2f),
                                        size = Size(barW, barH),
                                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onOpenTrackOptions(track, null)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                PixelIconMoreDots(tint = CubeInkOnBackdrop.copy(alpha = 0.85f), size = 19.dp)
                            }
                        }
                    }
                }

                // Up Next — container-free rows with drag-to-reorder & swipe-to-remove
                if (upcomingTracks.isNotEmpty()) {
                    item(key = "cube_queue_up_next_label") {
                        Text(
                            text = "UP NEXT",
                            fontFamily = InterFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.6.sp,
                            color = CubeInkMuted,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    val displayCount = if (endlessMode) 2000 else upcomingTracks.size
                    items(
                        count = displayCount,
                        key = { i ->
                            val rel = i % upcomingTracks.size
                            val occ = i / upcomingTracks.size
                            "cube_q_${upcomingTracks[rel].id}_${rel}_${occ}"
                        }
                    ) { i ->
                        val rel = i % upcomingTracks.size
                        val track = upcomingTracks[rel]
                        val isEndlessRepeat = (i / upcomingTracks.size) > 0
                        val absIdx = currentQueueIndex + 1 + rel
                        val isDragged = !isEndlessRepeat && dragState.isDragged(rel)
                        val animatedShift by animateFloatAsState(
                            targetValue = if (isEndlessRepeat) 0f else dragState.shiftAmountPx(rel),
                            animationSpec = tween(durationMillis = 180),
                            label = "cubeShift_$rel"
                        )

                        QueueSwipeRemoveBox(
                            enabled = !isEndlessRepeat,
                            isDragged = isDragged,
                            onRemove = { onRemoveFromQueue(absIdx, track) },
                            modifier = Modifier.animateItem()
                        ) {
                            CubeBareQueueRow(
                                track = track,
                                isDragged = isDragged,
                                animatedShiftPx = animatedShift,
                                dragOffsetPx = if (isDragged) dragState.dragAccumPx else 0f,
                                onClick = {
                                    if (!isEndlessRepeat) {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onSkipToQueueIndex(absIdx)
                                    }
                                },
                                onMoreClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    onOpenTrackOptions(track, if (!isEndlessRepeat) absIdx else null)
                                },
                                onItemHeightMeasured = { dragState.updateItemHeight(it) },
                                onDragStart = { if (!isEndlessRepeat) dragState.onDragStart(rel) },
                                onDrag = { dy -> dragState.onDrag(dy) },
                                onDragEnd = { dragState.onDragEnd() }
                            )
                        }
                    }
                }

                // Recommendations — container-free rows with Pixel rounded + button
                if (historyRecommendations.isNotEmpty()) {
                    item(key = "cube_queue_recs_header") {
                        Text(
                            text = "SUGGESTED FOR YOU",
                            fontFamily = InterFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.6.sp,
                            color = CubeInkMuted,
                            modifier = Modifier.padding(top = 26.dp, bottom = 10.dp)
                        )
                    }
                    items(historyRecommendations, key = { "cube_rec_${it.id}" }) { rec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    onAddRecommendationToQueue(rec)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(rec.albumArtUri).size(140, 140).crossfade(true).build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.10f))
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.title,
                                    fontFamily = poppinsFamily,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = CubeInkOnBackdrop,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = rec.artist,
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.5.sp,
                                    color = CubeInkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onAddRecommendationToQueue(rec)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                PixelIconAddCircle(tint = CubeInkOnBackdrop.copy(alpha = 0.88f), size = 21.dp)
                            }
                        }
                    }
                }
            }
                }
            }
        }
    }
}

@Composable
private fun CubeBareQueueRow(
    track: Track,
    isDragged: Boolean,
    animatedShiftPx: Float,
    dragOffsetPx: Float,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    onItemHeightMeasured: (Float) -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scale by animateFloatAsState(
        targetValue = if (isDragged) 1.02f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 400f),
        label = "cubeRowScale"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragged) 10f else 0f)
            .onGloballyPositioned { onItemHeightMeasured(it.size.height.toFloat()) }
            .graphicsLayer {
                translationY = if (isDragged) dragOffsetPx else animatedShiftPx
                scaleX = scale
                scaleY = scale
                alpha = if (isDragged) 0.94f else 1f
            }
            .clip(RoundedCornerShape(16.dp))
            .background(if (isDragged) Color.White.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(track.albumArtUri).size(140, 140).crossfade(true).build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.10f))
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                fontFamily = poppinsFamily,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                color = CubeInkOnBackdrop,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.isExplicit || track.title.contains("explicit", true) || track.album.contains("explicit", true)) {
                    ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                }
                Text(
                    text = track.artist,
                    fontFamily = InterFontFamily,
                    fontSize = 12.5.sp,
                    color = CubeInkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(onClick = onMoreClick),
            contentAlignment = Alignment.Center
        ) {
            PixelIconMoreDots(tint = CubeInkOnBackdrop.copy(alpha = 0.70f), size = 18.dp)
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .pointerInput(track.id) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            onDragStart()
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount)
                        },
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragEnd
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            PixelIconDragLines(tint = CubeInkMuted.copy(alpha = 0.85f), size = 18.dp)
        }
    }
}

/**
 * Container-free **Android 17 / Google Pixel Material 3 Expressive** More Options overlay strictly
 * for **Material Cube** (zero flat black card groups, zero harsh outlines, all options preserved).
 */
@Composable
fun MaterialCubeTrackOptionsOverlay(
    track: Track,
    currentPlayingTrack: Track?,
    controller: MediaController?,
    dominantColor: Color,
    accentColor: Color,
    isPlaying: Boolean,
    isLiked: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    isInQueue: Boolean,
    isVideoMode: Boolean,
    videoQuality: VideoQuality,
    playbackSpeed: Float,
    sleepTimerRemaining: Long?,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onRemoveFromQueue: (() -> Unit)?,
    onLikeToggle: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownload: () -> Unit,
    onDeleteDownload: () -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onSetSleepTimerAtEndOfTrack: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onSwitchPlayerStyle: () -> Unit,
    onSpeedPitchClick: () -> Unit,
    onEqualizerClick: () -> Unit,
    onSelectVideoQuality: (VideoQuality) -> Unit,
    onGoToAlbum: () -> Unit,
    onGoToArtist: () -> Unit,
    onSetAsRingtone: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val view = LocalView.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val optLayer = rememberLayerBackdrop()
    val optBackdrop: Backdrop? = if (glassEnabled) optLayer else null

    var showSleepOptions by remember { mutableStateOf(false) }
    var showVideoOptions by remember { mutableStateOf(false) }

    val resolvedAccent = if (accentColor == Color.Black || accentColor == Color.Unspecified) {
        Color(0xFFC4B5FD)
    } else {
        accentColor
    }

    DisposableEffect(view) {
        val window = context.findCubeActivity()?.window
        val insets = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevStatus = insets?.isAppearanceLightStatusBars ?: false
        val prevNav = insets?.isAppearanceLightNavigationBars ?: false
        insets?.isAppearanceLightStatusBars = false
        insets?.isAppearanceLightNavigationBars = false
        onDispose {
            insets?.isAppearanceLightStatusBars = prevStatus
            insets?.isAppearanceLightNavigationBars = prevNav
        }
    }

    val timerText = remember(sleepTimerRemaining) {
        when (sleepTimerRemaining) {
            null -> "Off"
            0L -> "End of track"
            else -> String.format("%02d:%02d", sleepTimerRemaining / 60, sleepTimerRemaining % 60)
        }
    }
    val speedLabel = remember(playbackSpeed) {
        if (kotlin.math.abs(playbackSpeed - 1f) < 0.01f) "1.0×" else String.format("%.2g×", playbackSpeed)
    }

    Box(modifier = modifier.fillMaxSize()) {
        val bgTrack = currentPlayingTrack ?: track
        MaterialCubeAmbientCanvasBackdrop(
            track = bgTrack,
            dominantColor = dominantColor,
            accentColor = resolvedAccent,
            isPlaying = isPlaying,
            isTrackAVideo = isVideoMode,
            controller = controller,
            scrimAlpha = 0.78f,
            renderLiveVideoCanvas = false,
            modifier = if (glassEnabled) Modifier.layerBackdrop(optLayer) else Modifier
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AdaptiveCenteredBox(maxWidth = 720.dp, modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
            // Top bar with soft Liquid Glass close circle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CubeHeaderCircleButton(
                    backdrop = optBackdrop,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onDismiss()
                    }
                ) {
                    PixelIconChevronDown(tint = CubeInkOnBackdrop, size = 22.dp)
                }
                Text(
                    text = "More",
                    fontFamily = poppinsFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.2.sp,
                    color = CubeInkMuted
                )
                CubeHeaderCircleButton(
                    backdrop = optBackdrop,
                    surfaceAlpha = if (isLiked) 0.20f else 0.11f,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onLikeToggle()
                    }
                ) {
                    PixelIconHeart(
                        filled = isLiked,
                        tint = if (isLiked) CubePlaySurface else CubeInkOnBackdrop,
                        size = 21.dp
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 36.dp)
            ) {
                // Frameless track hero header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(YouTubeParser.getHighResUrl(track.albumArtUri, isWide = false) ?: track.albumArtUri)
                            .size(220, 220)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            fontFamily = poppinsFamily,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.2).sp,
                            color = CubeInkOnBackdrop,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val sub = buildString {
                            append(track.artist.ifBlank { "Unknown Artist" })
                            if (track.album.isNotBlank() && !track.album.equals("Unknown Album", true) && !track.album.equals("Cached", true)) {
                                append(" · ")
                                append(track.album)
                            }
                        }
                        Text(
                            text = sub,
                            fontFamily = InterFontFamily,
                            fontSize = 13.5.sp,
                            color = CubeInkMuted,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                        )
                        if (isDownloaded || downloadProgress != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                PixelIconDownload(
                                    tint = resolvedAccent,
                                    completed = isDownloaded && downloadProgress == null,
                                    size = 12.dp
                                )
                                Text(
                                    text = if (downloadProgress != null) {
                                        "Saving ${(downloadProgress * 100).toInt()}%"
                                    } else {
                                        "Saved offline"
                                    },
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = resolvedAccent
                                )
                            }
                        }
                    }
                }

                // Balanced circular tonal quick actions row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 26.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Top
                ) {
                    CubeBareQuickAction(
                        label = "Play next",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onPlayNext()
                            onDismiss()
                        }
                    ) { PixelIconPlayNext(CubeInkOnBackdrop, 21.dp) }

                    CubeBareQuickAction(
                        label = "Queue",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onAddToQueue()
                            onDismiss()
                        }
                    ) { PixelIconQueue(CubeInkOnBackdrop, 21.dp) }

                    CubeBareQuickAction(
                        label = "Playlist",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onAddToPlaylist()
                            onDismiss()
                        }
                    ) { PixelIconPlaylistAdd(CubeInkOnBackdrop, 21.dp) }

                    val dlActive = downloadProgress != null
                    val dlAccent = if (isDownloaded || dlActive) resolvedAccent else CubeInkOnBackdrop
                    CubeBareQuickAction(
                        label = when {
                            dlActive -> "${((downloadProgress ?: 0f) * 100).toInt()}%"
                            isDownloaded -> "Saved"
                            else -> "Download"
                        },
                        tint = dlAccent,
                        circleColor = if (isDownloaded || dlActive) {
                            resolvedAccent.copy(alpha = 0.18f)
                        } else {
                            Color.White.copy(alpha = 0.10f)
                        },
                        enabled = !dlActive,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (isDownloaded) onDeleteDownload() else onDownload()
                            onDismiss()
                        }
                    ) {
                        if (dlActive) {
                            CircularProgressIndicator(
                                progress = { (downloadProgress ?: 0f).coerceIn(0f, 1f) },
                                modifier = Modifier.size(20.dp),
                                color = resolvedAccent,
                                strokeWidth = 2.dp,
                                trackColor = Color.White.copy(alpha = 0.16f)
                            )
                        } else {
                            PixelIconDownload(tint = dlAccent, completed = isDownloaded, size = 21.dp)
                        }
                    }
                }

                // Playback controls group
                CubeOptionsSectionHeader("Playback")

                CubeBareOptionRow(
                    title = "Sleep timer",
                    trailingText = timerText,
                    trailingColor = if (sleepTimerRemaining != null) resolvedAccent else CubeInkMuted,
                    showChevron = true,
                    icon = {
                        PixelIconSyncClock(
                            tint = if (sleepTimerRemaining != null) resolvedAccent else CubeInkOnBackdrop,
                            size = 21.dp
                        )
                    },
                    onClick = { showSleepOptions = !showSleepOptions }
                )
                AnimatedVisibility(
                    visible = showSleepOptions,
                    enter = expandVertically(animationSpec = spring(dampingRatio = 0.82f, stiffness = 400f)) + fadeIn(),
                    exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(140))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 46.dp, top = 2.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Off" to -1, "End" to 0, "15m" to 15, "30m" to 30, "60m" to 60).forEach { (label, mins) ->
                            val isSelected = when (mins) {
                                -1 -> sleepTimerRemaining == null
                                0 -> sleepTimerRemaining == 0L
                                else -> false
                            }
                            Text(
                                text = label,
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) CubePlayInk else CubeInkOnBackdrop,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isSelected) CubePlaySurface else Color.White.copy(alpha = 0.11f))
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        when (mins) {
                                            -1 -> onCancelSleepTimer()
                                            0 -> onSetSleepTimerAtEndOfTrack()
                                            else -> onSetSleepTimer(mins)
                                        }
                                        showSleepOptions = false
                                    }
                                    .padding(horizontal = 13.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                val isSpeedModified = kotlin.math.abs(playbackSpeed - 1f) >= 0.01f
                CubeBareOptionRow(
                    title = "Speed & pitch",
                    subtitle = "Tempo and presets",
                    trailingText = speedLabel,
                    trailingColor = if (isSpeedModified) resolvedAccent else CubeInkMuted,
                    showChevron = true,
                    icon = {
                        PixelIconSpeedWave(
                            tint = if (isSpeedModified) resolvedAccent else CubeInkOnBackdrop,
                            size = 21.dp
                        )
                    },
                    onClick = {
                        onDismiss()
                        onSpeedPitchClick()
                    }
                )

                CubeBareOptionRow(
                    title = "Equalizer",
                    subtitle = "Headphone profiles & tuning",
                    showChevron = true,
                    icon = { PixelIconSliders(tint = CubeInkOnBackdrop, size = 21.dp) },
                    onClick = {
                        onDismiss()
                        onEqualizerClick()
                    }
                )

                CubeBareOptionRow(
                    title = "Player style",
                    subtitle = "Material Cube & Apple Music",
                    showChevron = true,
                    icon = { PixelIconStyleCards(tint = CubeInkOnBackdrop, size = 21.dp) },
                    onClick = {
                        onDismiss()
                        onSwitchPlayerStyle()
                    }
                )

                if (isVideoMode) {
                    val vLabel = when (videoQuality) {
                        VideoQuality.HIGH -> "1080p"
                        VideoQuality.NORMAL -> "720p"
                        VideoQuality.LOW -> "360p"
                    }
                    CubeBareOptionRow(
                        title = "Video quality",
                        trailingText = vLabel,
                        trailingColor = resolvedAccent,
                        showChevron = true,
                        icon = { PixelIconVideoFrame(tint = resolvedAccent, size = 21.dp) },
                        onClick = { showVideoOptions = !showVideoOptions }
                    )
                    AnimatedVisibility(
                        visible = showVideoOptions,
                        enter = expandVertically(animationSpec = spring(dampingRatio = 0.82f, stiffness = 400f)) + fadeIn(),
                        exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(140))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 46.dp, top = 2.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VideoQuality.entries.forEach { q ->
                                val selected = q == videoQuality
                                Text(
                                    text = when (q) {
                                        VideoQuality.HIGH -> "1080p"
                                        VideoQuality.NORMAL -> "720p"
                                        VideoQuality.LOW -> "360p"
                                    },
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) CubePlayInk else CubeInkOnBackdrop,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) CubePlaySurface else Color.White.copy(alpha = 0.11f))
                                        .clickable {
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            onSelectVideoQuality(q)
                                            showVideoOptions = false
                                        }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Track navigation & utilities group
                CubeOptionsSectionHeader("Track")

                if (track.album.isNotBlank() && !track.album.equals("Unknown Album", true) && !track.albumId.isNullOrEmpty()) {
                    CubeBareOptionRow(
                        title = "Go to album",
                        subtitle = track.album,
                        showChevron = true,
                        icon = { PixelIconDisc(tint = CubeInkOnBackdrop, size = 21.dp) },
                        onClick = {
                            onDismiss()
                            onGoToAlbum()
                        }
                    )
                }

                if (!track.artistId.isNullOrEmpty()) {
                    CubeBareOptionRow(
                        title = "Go to artist",
                        subtitle = track.artist,
                        showChevron = true,
                        icon = { PixelIconPerson(tint = CubeInkOnBackdrop, size = 21.dp) },
                        onClick = {
                            onDismiss()
                            onGoToArtist()
                        }
                    )
                }

                CubeBareOptionRow(
                    title = "Set as ringtone",
                    icon = { PixelIconCut(tint = CubeInkOnBackdrop, size = 21.dp) },
                    onClick = {
                        onDismiss()
                        onSetAsRingtone()
                    }
                )

                if (isInQueue && onRemoveFromQueue != null) {
                    CubeBareOptionRow(
                        title = "Remove from queue",
                        titleColor = SoftCoralInk,
                        icon = { PixelIconMinusCircle(tint = SoftCoralInk, size = 21.dp) },
                        onClick = {
                            onRemoveFromQueue()
                            onDismiss()
                        }
                    )
                }
            }
                }
            }
        }
    }
}

@Composable
private fun PixelMinimalSwitch(checked: Boolean) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "cubeSwitchThumb"
    )
    val thumbSize by animateDpAsState(
        targetValue = if (checked) 18.dp else 14.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "cubeSwitchSize"
    )
    Box(
        modifier = Modifier
            .width(40.dp)
            .height(24.dp)
            .clip(CircleShape)
            .background(if (checked) CubePlaySurface else Color.White.copy(alpha = 0.18f)),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(thumbSize)
                .clip(CircleShape)
                .background(if (checked) CubePlayInk else CubeInkOnBackdrop.copy(alpha = 0.80f))
        )
    }
}

@Composable
private fun CubeOptionsSectionHeader(title: String) {
    Text(
        text = title,
        fontFamily = InterFontFamily,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        color = CubeInkMuted.copy(alpha = 0.72f),
        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
    )
}

@Composable
private fun CubeBareQuickAction(
    label: String,
    tint: Color = CubeInkOnBackdrop,
    circleColor: Color = Color.White.copy(alpha = 0.10f),
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "cubeQuickScale"
    )
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                }
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(circleColor),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = tint.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CubeBareOptionRow(
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    trailingColor: Color = CubeInkMuted,
    showChevron: Boolean = false,
    titleColor: Color = CubeInkOnBackdrop,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "cubeRowScale"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                }
            )
            .padding(vertical = 12.5.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            icon()
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = poppinsFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = CubeInkMuted.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                fontFamily = InterFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = trailingColor,
                modifier = Modifier.padding(end = if (showChevron) 6.dp else 0.dp)
            )
        }
        if (showChevron) {
            PixelIconChevronRight(tint = CubeInkMuted.copy(alpha = 0.72f), size = 16.dp)
        }
    }
}

// ── Additional Android 17 / Google Pixel Material Symbols Rounded Icons ─────

@Composable
private fun PixelIconChevronRight(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val path = Path().apply {
            moveTo(this@Canvas.size.width * 0.36f, this@Canvas.size.height * 0.22f)
            lineTo(this@Canvas.size.width * 0.66f, this@Canvas.size.height * 0.50f)
            lineTo(this@Canvas.size.width * 0.36f, this@Canvas.size.height * 0.78f)
        }
        drawPath(path, tint, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun PixelIconDragLines(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.dp.toPx()
        drawLine(tint, Offset(w * 0.22f, h * 0.38f), Offset(w * 0.78f, h * 0.38f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.22f, h * 0.62f), Offset(w * 0.78f, h * 0.62f), sw, StrokeCap.Round)
    }
}

@Composable
private fun PixelIconAddCircle(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.dp.toPx()
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension * 0.40f
        drawCircle(tint, r, c, style = Stroke(sw))
        drawLine(tint, Offset(c.x - r * 0.46f, c.y), Offset(c.x + r * 0.46f, c.y), sw, StrokeCap.Round)
        drawLine(tint, Offset(c.x, c.y - r * 0.46f), Offset(c.x, c.y + r * 0.46f), sw, StrokeCap.Round)
    }
}

@Composable
private fun PixelIconMinusCircle(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.dp.toPx()
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension * 0.40f
        drawCircle(tint, r, c, style = Stroke(sw))
        drawLine(tint, Offset(c.x - r * 0.46f, c.y), Offset(c.x + r * 0.46f, c.y), sw, StrokeCap.Round)
    }
}

@Composable
private fun PixelIconPlayNext(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.dp.toPx()
        drawLine(tint, Offset(w * 0.16f, h * 0.28f), Offset(w * 0.76f, h * 0.28f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, h * 0.54f), Offset(w * 0.54f, h * 0.54f), sw, StrokeCap.Round)
        val tri = Path().apply {
            moveTo(w * 0.60f, h * 0.52f)
            lineTo(w * 0.86f, h * 0.68f)
            lineTo(w * 0.60f, h * 0.84f)
            close()
        }
        drawPath(tri, tint)
        drawPath(tri, tint, style = Stroke(1.6.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
        drawLine(tint, Offset(w * 0.16f, h * 0.78f), Offset(w * 0.44f, h * 0.78f), sw, StrokeCap.Round)
    }
}

@Composable
private fun PixelIconPlaylistAdd(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.dp.toPx()
        drawLine(tint, Offset(w * 0.16f, h * 0.28f), Offset(w * 0.72f, h * 0.28f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, h * 0.54f), Offset(w * 0.72f, h * 0.54f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, h * 0.78f), Offset(w * 0.46f, h * 0.78f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.72f, h * 0.60f), Offset(w * 0.72f, h * 0.88f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.58f, h * 0.74f), Offset(w * 0.86f, h * 0.74f), sw, StrokeCap.Round)
    }
}

@Composable
private fun PixelIconDownload(tint: Color, completed: Boolean, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.dp.toPx()
        if (completed) {
            val check = Path().apply {
                moveTo(w * 0.22f, h * 0.46f)
                lineTo(w * 0.42f, h * 0.66f)
                lineTo(w * 0.78f, h * 0.28f)
            }
            drawPath(check, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            drawLine(tint, Offset(w * 0.50f, h * 0.18f), Offset(w * 0.50f, h * 0.62f), sw, StrokeCap.Round)
            val arrow = Path().apply {
                moveTo(w * 0.30f, h * 0.44f)
                lineTo(w * 0.50f, h * 0.64f)
                lineTo(w * 0.70f, h * 0.44f)
            }
            drawPath(arrow, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawLine(tint, Offset(w * 0.20f, h * 0.82f), Offset(w * 0.80f, h * 0.82f), sw, StrokeCap.Round)
    }
}

@Composable
private fun PixelIconStyleCards(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.dp.toPx()
        drawRoundRect(tint, Offset(w * 0.20f, h * 0.18f), Size(w * 0.48f, h * 0.64f), CornerRadius(w * 0.10f, w * 0.10f), style = Stroke(sw))
        drawLine(tint, Offset(w * 0.80f, h * 0.28f), Offset(w * 0.80f, h * 0.72f), sw, StrokeCap.Round)
    }
}

@Composable
private fun PixelIconSpeedWave(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.1.dp.toPx()
        drawLine(tint, Offset(w * 0.20f, h * 0.42f), Offset(w * 0.20f, h * 0.58f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.36f, h * 0.28f), Offset(w * 0.36f, h * 0.72f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.52f, h * 0.18f), Offset(w * 0.52f, h * 0.82f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.68f, h * 0.32f), Offset(w * 0.68f, h * 0.68f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.84f, h * 0.42f), Offset(w * 0.84f, h * 0.58f), sw, StrokeCap.Round)
    }
}

@Composable
private fun PixelIconSliders(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.dp.toPx()
        drawLine(tint, Offset(w * 0.16f, h * 0.28f), Offset(w * 0.84f, h * 0.28f), sw, StrokeCap.Round)
        drawCircle(tint, 2.6.dp.toPx(), Offset(w * 0.36f, h * 0.28f))
        drawLine(tint, Offset(w * 0.16f, h * 0.52f), Offset(w * 0.84f, h * 0.52f), sw, StrokeCap.Round)
        drawCircle(tint, 2.6.dp.toPx(), Offset(w * 0.66f, h * 0.52f))
        drawLine(tint, Offset(w * 0.16f, h * 0.76f), Offset(w * 0.84f, h * 0.76f), sw, StrokeCap.Round)
        drawCircle(tint, 2.6.dp.toPx(), Offset(w * 0.44f, h * 0.76f))
    }
}

@Composable
private fun PixelIconVideoFrame(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.dp.toPx()
        drawRoundRect(tint, Offset(w * 0.12f, h * 0.22f), Size(w * 0.76f, h * 0.56f), CornerRadius(w * 0.12f, w * 0.12f), style = Stroke(sw))
        val tri = Path().apply {
            moveTo(w * 0.44f, h * 0.38f)
            lineTo(w * 0.62f, h * 0.50f)
            lineTo(w * 0.44f, h * 0.62f)
            close()
        }
        drawPath(tri, tint)
    }
}

@Composable
private fun PixelIconDisc(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.dp.toPx()
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(tint, this.size.minDimension * 0.38f, c, style = Stroke(sw))
        drawCircle(tint, 2.4.dp.toPx(), c)
    }
}

@Composable
private fun PixelIconPerson(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.dp.toPx()
        drawCircle(tint, w * 0.17f, Offset(w * 0.50f, h * 0.32f), style = Stroke(sw))
        val arc = Path().apply {
            moveTo(w * 0.20f, h * 0.80f)
            cubicTo(w * 0.20f, h * 0.56f, w * 0.80f, h * 0.56f, w * 0.80f, h * 0.80f)
        }
        drawPath(arc, tint, style = Stroke(sw, cap = StrokeCap.Round))
    }
}

@Composable
private fun PixelIconCut(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.dp.toPx()
        drawCircle(tint, w * 0.12f, Offset(w * 0.28f, h * 0.30f), style = Stroke(sw))
        drawCircle(tint, w * 0.12f, Offset(w * 0.28f, h * 0.70f), style = Stroke(sw))
        drawLine(tint, Offset(w * 0.38f, h * 0.36f), Offset(w * 0.82f, h * 0.74f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.38f, h * 0.64f), Offset(w * 0.82f, h * 0.26f), sw, StrokeCap.Round)
    }
}

/**
 * Container-free **Android 17 / Google Pixel Material 3 Expressive** Now Playing Style picker
 * strictly for **Material Cube** (blurred looping canvas, zero bulky bordered cards, unique bespoke icons).
 */
@Composable
fun MaterialCubeStylePickerOverlay(
    currentStyle: PlayerStyle,
    currentTrack: Track?,
    controller: MediaController?,
    dominantColor: Color,
    accentColor: Color,
    isPlaying: Boolean,
    isTrackAVideo: Boolean,
    onStyleSelected: (PlayerStyle) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val view = LocalView.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val pickerLayer = rememberLayerBackdrop()
    val pickerBackdrop: Backdrop? = if (glassEnabled) pickerLayer else null

    val resolvedAccent = if (accentColor == Color.Black || accentColor == Color.Unspecified) {
        Color(0xFFC4B5FD)
    } else {
        accentColor
    }

    DisposableEffect(view) {
        val window = context.findCubeActivity()?.window
        val insets = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevStatus = insets?.isAppearanceLightStatusBars ?: false
        val prevNav = insets?.isAppearanceLightNavigationBars ?: false
        insets?.isAppearanceLightStatusBars = false
        insets?.isAppearanceLightNavigationBars = false
        onDispose {
            insets?.isAppearanceLightStatusBars = prevStatus
            insets?.isAppearanceLightNavigationBars = prevNav
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (currentTrack != null) {
            MaterialCubeAmbientCanvasBackdrop(
                track = currentTrack,
                dominantColor = dominantColor,
                accentColor = resolvedAccent,
                isPlaying = isPlaying,
                isTrackAVideo = isTrackAVideo,
                controller = controller,
                scrimAlpha = 0.78f,
                renderLiveVideoCanvas = false,
                modifier = if (glassEnabled) Modifier.layerBackdrop(pickerLayer) else Modifier
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0E0E12))
                    .then(if (glassEnabled) Modifier.layerBackdrop(pickerLayer) else Modifier)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AdaptiveCenteredBox(maxWidth = 680.dp, modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
            // Top bar with soft Liquid Glass close circle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CubeHeaderCircleButton(
                    backdrop = pickerBackdrop,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onDismiss()
                    }
                ) {
                    PixelIconChevronDown(tint = CubeInkOnBackdrop, size = 22.dp)
                }
                Column {
                    Text(
                        text = "Now Playing Style",
                        fontFamily = poppinsFamily,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeInkOnBackdrop
                    )
                    Text(
                        text = "Switch layouts · Supports audio & video",
                        fontFamily = InterFontFamily,
                        fontSize = 12.5.sp,
                        color = CubeInkMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val styles = remember {
                listOf(
                    Triple(PlayerStyle.MATERIAL_CUBE, "Material Cube", "Default · Morphing M3 cookie, blur canvas & wavy video"),
                    Triple(PlayerStyle.APPLE_MUSIC, "Apple Music", "Artwork mesh, frosted blur & lyric dock")
                )
            }

            styles.forEach { (style, title, desc) ->
                val isSelected = currentStyle == style
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (isSelected) Color.White.copy(alpha = 0.09f) else Color.Transparent)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onStyleSelected(style)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerStylePixelGlyph(style = style, size = 34.dp)
                    Spacer(modifier = Modifier.width(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontFamily = poppinsFamily,
                            fontSize = 16.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = CubeInkOnBackdrop
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = desc,
                            fontFamily = InterFontFamily,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            color = CubeInkMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    if (isSelected) {
                        PixelIconSelectedCheck(size = 24.dp)
                    }
                }
            }
                }
            }
        }
    }
}

/**
 * Distinct bespoke **Android 17 / Google Pixel Material Symbols Rounded** glyphs
 * shared between [MaterialCubeStylePickerOverlay] and [PlayerStyleBottomSheet].
 */
@Composable
fun PlayerStylePixelGlyph(
    style: PlayerStyle,
    size: Dp = 28.dp,
    tintOverride: Color? = null
) {
    when (style) {
        PlayerStyle.APPLE_MUSIC -> {
            val tint = tintOverride ?: Color(0xFFFF6B8A)
            Canvas(modifier = Modifier.size(size)) {
                val w = this.size.width
                val h = this.size.height
                val sw = (size.toPx() * 0.088f).coerceAtLeast(2f)
                // Sleek double beamed rounded music notes
                drawCircle(tint, w * 0.135f, Offset(w * 0.28f, h * 0.74f))
                drawCircle(tint, w * 0.135f, Offset(w * 0.72f, h * 0.66f))
                drawLine(tint, Offset(w * 0.38f, h * 0.72f), Offset(w * 0.38f, h * 0.26f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.82f, h * 0.64f), Offset(w * 0.82f, h * 0.18f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.38f, h * 0.26f), Offset(w * 0.82f, h * 0.18f), sw * 1.35f, StrokeCap.Round)
            }
        }
        PlayerStyle.MATERIAL_CUBE -> {
            val tint = tintOverride ?: CubePlaySurface
            Canvas(modifier = Modifier.size(size)) {
                val cx = this.size.width / 2f
                val cy = this.size.height / 2f
                val baseR = this.size.minDimension * 0.39f
                val cookie = MaterialCubeMath.buildScallopPath(
                    cx = cx,
                    cy = cy,
                    baseRadius = baseR,
                    amplitude = 0.095f,
                    lobes = 8,
                    steps = 96
                )
                drawPath(cookie, tint, style = Stroke((size.toPx() * 0.085f).coerceAtLeast(2f), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(tint, radius = this.size.minDimension * 0.13f, center = Offset(cx, cy))
            }
        }
    }
}

@Composable
private fun PixelIconSelectedCheck(size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w / 2f, h / 2f)
        val r = this.size.minDimension * 0.45f
        drawCircle(CubePlaySurface, r, c)
        val check = Path().apply {
            moveTo(w * 0.30f, h * 0.51f)
            lineTo(w * 0.44f, h * 0.65f)
            lineTo(w * 0.71f, h * 0.37f)
        }
        drawPath(check, CubePlayInk, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
