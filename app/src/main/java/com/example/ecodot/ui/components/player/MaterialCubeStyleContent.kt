package com.example.ecodot.ui.components.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.HapticFeedbackConstants
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.remote.YouTubeParser
import com.example.ecodot.ui.components.ecoMarquee
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.FavoriteBorder
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.OpenInFull
import com.example.ecodot.ui.theme.Repeat
import com.example.ecodot.ui.theme.RepeatOne
import com.example.ecodot.ui.theme.Shuffle
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.LyricLine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val CubeCanvasBg = Color(0xFFF1EFEC)
private val CubeSoftSurface = Color(0xFFE8E6E2)
private val CubeHeaderButtonBg = Color(0xFFECE9E5)
private val CubeInkPrimary = Color(0xFF141414)
private val CubeInkSecondary = Color(0xFF75736F)
private val CubeInkDivider = Color(0xFFABA8A3)
private val CubeRingInactive = Color(0xFFD1CFCB)
private val CubeRingActive = Color(0xFF8C8A85)
private val CubePlayBlack = Color(0xFF0C0C0C)
private val CubePlayIconWhite = Color(0xFFF7F6F4)

/**
 * Pure geometry math for Material Cube's 8-lobed scalloped artwork mask and orbital seek ring.
 */
object MaterialCubeMath {
    const val SCALLOP_LOBES = 8
    const val SCALLOP_AMPLITUDE = 0.064f

    /**
     * Polar radius of the 8-lobed Material Cube cookie contour at normalized clockwise angle [progress01]
     * starting from 12 o'clock (`0f` = top peak, `0.25f` = right peak, `0.5f` = bottom peak, `0.75f` = left peak).
     */
    fun scallopRadiusAt(
        baseRadius: Float,
        progress01: Float,
        amplitude: Float = SCALLOP_AMPLITUDE,
        lobes: Int = SCALLOP_LOBES
    ): Float {
        val theta = -PI / 2.0 + progress01 * 2.0 * PI
        return (baseRadius * (1.0 + amplitude * cos(lobes * (theta + PI / 2.0)))).toFloat()
    }

    /**
     * Cartesian point along the scalloped curve at clockwise [progress01] starting at 12 o'clock.
     */
    fun scallopPointAt(
        cx: Float,
        cy: Float,
        baseRadius: Float,
        progress01: Float,
        amplitude: Float = SCALLOP_AMPLITUDE,
        lobes: Int = SCALLOP_LOBES
    ): Pair<Float, Float> {
        val theta = -PI / 2.0 + progress01 * 2.0 * PI
        val r = scallopRadiusAt(baseRadius, progress01, amplitude, lobes)
        return (cx + (r * cos(theta)).toFloat()) to (cy + (r * sin(theta)).toFloat())
    }

    /**
     * Maps a touch offset `(dx, dy)` from ring center into clockwise progress `0f..1f` starting at 12 o'clock.
     */
    fun touchOffsetToProgress01(dx: Float, dy: Float): Float {
        var angle = atan2(dy.toDouble(), dx.toDouble()) + PI / 2.0
        if (angle < 0.0) angle += 2.0 * PI
        return (angle / (2.0 * PI)).toFloat().coerceIn(0f, 1f)
    }

    /**
     * True when a pointer at `(dx, dy)` lands inside the interactive ring band around the scallop contour.
     */
    fun isTouchOnScallopRing(
        dx: Float,
        dy: Float,
        ringBaseRadius: Float,
        hitSlopPx: Float
    ): Boolean {
        val distance = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val progress = touchOffsetToProgress01(dx, dy)
        val expectedRadius = scallopRadiusAt(ringBaseRadius, progress)
        return abs(distance - expectedRadius) <= hitSlopPx
    }

    fun buildScallopPath(
        cx: Float,
        cy: Float,
        baseRadius: Float,
        amplitude: Float = SCALLOP_AMPLITUDE,
        lobes: Int = SCALLOP_LOBES,
        progressLimit: Float = 1f,
        steps: Int = 240
    ): Path {
        val path = Path()
        val clampedLimit = progressLimit.coerceIn(0f, 1f)
        if (clampedLimit <= 0f) return path
        val isClosed = clampedLimit >= 0.9999f
        val count = if (isClosed) steps else maxOf(2, (steps * clampedLimit).toInt())
        for (i in 0..count) {
            val t = if (isClosed && i == count) 0f else (i.toFloat() / count.toFloat()) * clampedLimit
            val (px, py) = scallopPointAt(cx, cy, baseRadius, t, amplitude, lobes)
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        if (isClosed) path.close()
        return path
    }
}

private class MaterialCubeScallopShape(
    private val amplitude: Float = MaterialCubeMath.SCALLOP_AMPLITUDE,
    private val lobes: Int = MaterialCubeMath.SCALLOP_LOBES
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseRadius = (minOf(size.width, size.height) / 2f) / (1f + amplitude)
        return Outline.Generic(
            MaterialCubeMath.buildScallopPath(
                cx = cx,
                cy = cy,
                baseRadius = baseRadius,
                amplitude = amplitude,
                lobes = lobes,
                progressLimit = 1f,
                steps = 220
            )
        )
    }
}

private fun Context.findCubeActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Exact "Material Cube" minimalist warm-alabaster player theme:
 * - Matte off-white canvas (`#F1EFEC`) with dark status bar icons
 * - Soft circular Back chevron & Heart buttons flanking "Current Track"
 * - Centered `01:23 | 03:40` tabular timestamp readout
 * - 8-lobed scalloped Material cookie album artwork (`HorizontalPager` swipe to switch tracks)
 *   surrounded by a concentric interactive scalloped orbital seek bar with solid black dot thumb
 * - Uppercase track title, muted artist subtitle
 * - `[Repeat] [◄] (● Play/Pause) [►] [Shuffle]` minimal monochrome transport row
 * - Bottom `"Lyrics"` header with expand corners icon and soft rounded live lyric preview card
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MaterialCubeStyleContent(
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
    syncedLyrics: List<LyricLine>,
    plainLyrics: String?,
    isLyricsLoading: Boolean,
    isTrackAVideo: Boolean,
    videoAspectRatio: Float,
    videoResizeMode: Int,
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
    onOpenQueueSheet: () -> Unit,
    onOpenFullLyrics: () -> Unit,
    onOpenOptionsMenu: (Track) -> Unit,
    formatDuration: (Long) -> String,
    modifier: Modifier = Modifier,
    positionProvider: (() -> Long)? = null,
    onDismissDragDelta: (Float) -> Unit = {},
    onDismissDragEnd: (Float) -> Unit = {},
    onDismissDragCancel: () -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val readPosition = positionProvider ?: { position }

    // Switch system status/nav bar icons to dark while the light Material Cube canvas is active
    DisposableEffect(view) {
        val window = context.findCubeActivity()?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = insetsController?.isAppearanceLightStatusBars ?: false
        val prevLightNav = insetsController?.isAppearanceLightNavigationBars ?: false
        insetsController?.isAppearanceLightStatusBars = true
        insetsController?.isAppearanceLightNavigationBars = true
        onDispose {
            insetsController?.isAppearanceLightStatusBars = prevLightStatus
            insetsController?.isAppearanceLightNavigationBars = prevLightNav
        }
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var livePositionMs by remember { mutableLongStateOf(readPosition().coerceAtLeast(0L)) }

    LaunchedEffect(track.id, isPlaying, duration) {
        livePositionMs = readPosition().coerceAtLeast(0L)
        while (isPlaying) {
            livePositionMs = readPosition().coerceAtLeast(0L)
            delay(100L)
        }
    }

    val safeDuration = duration.coerceAtLeast(1L)
    val displayPositionMs = if (isScrubbing) {
        (scrubFraction * safeDuration).toLong().coerceIn(0L, duration.coerceAtLeast(0L))
    } else {
        livePositionMs.coerceIn(0L, duration.coerceAtLeast(0L))
    }
    val displayProgress = if (isScrubbing) {
        scrubFraction.coerceIn(0f, 1f)
    } else {
        if (duration > 0L) (livePositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f) else 0f
    }

    var showVideoOverlay by rememberSaveable { mutableStateOf(false) }
    var showCaptions by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(showVideoOverlay, isPlaying, isTrackAVideo) {
        if (showVideoOverlay && isPlaying && isTrackAVideo) {
            delay(3000)
            showVideoOverlay = false
        }
    }

    var bottomSectionHeightPx by remember { mutableFloatStateOf(0f) }
    val scallopShape = remember { MaterialCubeScallopShape() }

    val lyricSnippet = remember(syncedLyrics, plainLyrics, isLyricsLoading, displayPositionMs) {
        when {
            syncedLyrics.isNotEmpty() -> {
                var activeIdx = 0
                for (i in syncedLyrics.indices) {
                    if (syncedLyrics[i].timeMs <= displayPositionMs + 150L) activeIdx = i else break
                }
                val line1 = syncedLyrics.getOrNull(activeIdx)?.text?.trim().orEmpty()
                val line2 = syncedLyrics.getOrNull(activeIdx + 1)?.text?.trim().orEmpty()
                when {
                    line1.isNotEmpty() && line2.isNotEmpty() -> "$line1  $line2"
                    line1.isNotEmpty() -> line1
                    else -> syncedLyrics.first().text.trim()
                }
            }
            !plainLyrics.isNullOrBlank() -> plainLyrics
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(2)
                .joinToString("  ")
            isLyricsLoading -> "Loading lyrics…"
            else -> "No lyrics available — tap to check full view"
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CubeCanvasBg)
            .precisionSwipeDownToDismiss(
                enabled = true,
                isTopHandleZone = false,
                excludeBottomHeightPx = { bottomSectionHeightPx },
                onDragDelta = onDismissDragDelta,
                onDragEnd = onDismissDragEnd,
                onDragCancel = onDismissDragCancel
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ── 1. Top Header Row: [<]   Current Track   [♡] ────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .precisionSwipeDownToDismiss(
                        enabled = true,
                        isTopHandleZone = true,
                        onDragDelta = onDismissDragDelta,
                        onDragEnd = onDismissDragEnd,
                        onDragCancel = onDismissDragCancel
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CubeHeaderCircleButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onBackClick()
                    }
                ) {
                    Canvas(modifier = Modifier.size(20.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.62f, size.height * 0.20f)
                            lineTo(size.width * 0.32f, size.height * 0.50f)
                            lineTo(size.width * 0.62f, size.height * 0.80f)
                        }
                        drawPath(
                            path = path,
                            color = CubeInkPrimary,
                            style = Stroke(
                                width = 2.1.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }

                Text(
                    text = "Current Track",
                    fontFamily = poppinsFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = CubeInkPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenQueueSheet,
                            onLongClick = { onOpenOptionsMenu(track) }
                        )
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )

                val heartScale by animateFloatAsState(
                    targetValue = if (isLiked) 1.12f else 1f,
                    animationSpec = spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMedium),
                    label = "cubeHeartScale"
                )
                CubeHeaderCircleButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onToggleLike()
                    }
                ) {
                    Icon(
                        imageVector = if (isLiked) SimpIcons.Favorite else SimpIcons.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike" else "Like",
                        tint = CubeInkPrimary,
                        modifier = Modifier
                            .size(21.dp)
                            .graphicsLayer {
                                scaleX = heartScale
                                scaleY = heartScale
                            }
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.45f))

            // ── 2. Centered Time Indicator: 01:23 | 03:40 ───────────────────
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = formatDuration(displayPositionMs),
                    fontFamily = InterFontFamily,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = CubeInkPrimary,
                    letterSpacing = 0.2.sp,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = "  |  ",
                    fontFamily = InterFontFamily,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Light,
                    color = CubeInkDivider
                )
                Text(
                    text = if (duration > 0L) formatDuration(duration) else "00:00",
                    fontFamily = InterFontFamily,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = CubeInkSecondary,
                    letterSpacing = 0.2.sp,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
            }

            Spacer(modifier = Modifier.weight(0.45f))

            // ── 3. Scalloped 8-Lobed Artwork + Orbital Scalloped Seek Bar ────
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val outerStageSize = minOf(maxWidth, 340.dp).coerceAtLeast(240.dp)
                val ringGapDp = 15.dp
                val ringPaddingDp = 14.dp
                val artStageSize = outerStageSize - (ringGapDp + ringPaddingDp) * 2f

                val outerSizePx = with(density) { outerStageSize.toPx() }
                val ringBaseRadiusPx = (outerSizePx / 2f - with(density) { ringPaddingDp.toPx() }) /
                    (1f + MaterialCubeMath.SCALLOP_AMPLITUDE)
                val hitSlopPx = with(density) { 26.dp.toPx() }

                val dotRadiusDp by animateDpAsState(
                    targetValue = if (isScrubbing) 10.dp else 7.8.dp,
                    animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
                    label = "cubeThumbRadius"
                )

                val latestDuration by rememberUpdatedState(duration)
                val latestOnSeekTo by rememberUpdatedState(onSeekTo)

                Box(
                    modifier = Modifier
                        .size(outerStageSize)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val dx = down.position.x - cx
                                val dy = down.position.y - cy
                                if (!MaterialCubeMath.isTouchOnScallopRing(dx, dy, ringBaseRadiusPx, hitSlopPx)) {
                                    return@awaitEachGesture
                                }
                                if (latestDuration <= 0L) return@awaitEachGesture

                                down.consume()
                                isScrubbing = true
                                scrubFraction = MaterialCubeMath.touchOffsetToProgress01(dx, dy)
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        val targetMs = (scrubFraction * latestDuration).toLong()
                                            .coerceIn(0L, latestDuration)
                                        isScrubbing = false
                                        livePositionMs = targetMs
                                        latestOnSeekTo(targetMs)
                                        return@awaitEachGesture
                                    }
                                    change.consume()
                                    scrubFraction = MaterialCubeMath.touchOffsetToProgress01(
                                        change.position.x - cx,
                                        change.position.y - cy
                                    )
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Inner artwork pager (or video surface) clipped cleanly to the 8-lobed scallop
                    Box(
                        modifier = Modifier
                            .size(artStageSize)
                            .clip(scallopShape)
                            .background(CubeSoftSurface)
                    ) {
                        if (isTrackAVideo) {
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

                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {},
                                        onLongClick = { onOpenOptionsMenu(track) }
                                    ),
                                beyondViewportPageCount = 1,
                                key = { idx -> "${safeQueue.getOrNull(idx)?.id.orEmpty()}_$idx" }
                            ) { page ->
                                val pageTrack = safeQueue.getOrNull(page) ?: track
                                val pageUrl = remember(pageTrack.id, pageTrack.albumArtUri) {
                                    YouTubeParser.getHighResUrl(pageTrack.albumArtUri, isWide = false) ?: pageTrack.albumArtUri
                                }
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(pageUrl)
                                        .size(720, 720)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = pageTrack.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    // Outer concentric scalloped track + progress arc + solid jet-black dot thumb
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val fullRing = MaterialCubeMath.buildScallopPath(
                            cx = cx,
                            cy = cy,
                            baseRadius = ringBaseRadiusPx,
                            progressLimit = 1f,
                            steps = 240
                        )
                        drawPath(
                            path = fullRing,
                            color = CubeRingInactive,
                            style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )

                        if (displayProgress > 0.002f) {
                            val activeArc = MaterialCubeMath.buildScallopPath(
                                cx = cx,
                                cy = cy,
                                baseRadius = ringBaseRadiusPx,
                                progressLimit = displayProgress,
                                steps = 240
                            )
                            drawPath(
                                path = activeArc,
                                color = CubeRingActive,
                                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }

                        val (tx, ty) = MaterialCubeMath.scallopPointAt(
                            cx = cx,
                            cy = cy,
                            baseRadius = ringBaseRadiusPx,
                            progress01 = displayProgress
                        )
                        drawCircle(
                            color = CubePlayBlack,
                            radius = dotRadiusDp.toPx(),
                            center = Offset(tx, ty)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.55f))

            // ── 4. Title & Artist (Centered, Uppercase Title) ───────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = track.title.uppercase(),
                    fontFamily = poppinsFamily,
                    fontSize = 21.5.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.5.sp,
                    color = CubeInkPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .ecoMarquee()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = track.artist,
                    fontFamily = InterFontFamily,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = CubeInkSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .ecoMarquee()
                )
            }

            Spacer(modifier = Modifier.weight(0.75f))

            // ── 5. Bottom Controls + Lyrics Section (protected from swipe-down) ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        bottomSectionHeightPx = coords.size.height.toFloat() + with(density) { 12.dp.toPx() }
                    }
                    .padding(bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Transport Row: [Repeat] [◄] (▌▌) [►] [Shuffle]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val repeatActive = repeatMode != Player.REPEAT_MODE_OFF
                    CubeIconControlButton(
                        active = repeatActive,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onToggleRepeat()
                        }
                    ) {
                        Icon(
                            imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) SimpIcons.RepeatOne else SimpIcons.Repeat,
                            contentDescription = "Repeat",
                            tint = CubeInkPrimary.copy(alpha = if (repeatActive) 1f else 0.78f),
                            modifier = Modifier.size(25.dp)
                        )
                    }

                    CubeTriangleControlButton(
                        pointingRight = false,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onPrevious()
                        }
                    )

                    CubeCenterPlayButton(
                        isPlaying = isPlaying,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onPlayPause()
                        }
                    )

                    CubeTriangleControlButton(
                        pointingRight = true,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onNext()
                        }
                    )

                    CubeIconControlButton(
                        active = shuffleMode,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onToggleShuffle()
                        }
                    ) {
                        Icon(
                            imageVector = SimpIcons.Shuffle,
                            contentDescription = "Shuffle",
                            tint = CubeInkPrimary.copy(alpha = if (shuffleMode) 1f else 0.78f),
                            modifier = Modifier.size(25.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(34.dp))

                // Lyrics Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Lyrics",
                        fontFamily = poppinsFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = CubeInkPrimary
                    )
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                onOpenFullLyrics()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = SimpIcons.OpenInFull,
                            contentDescription = "Open full lyrics",
                            tint = CubeInkPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Rounded Soft Lyrics Preview Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(CubeSoftSurface)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onOpenFullLyrics()
                        }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Crossfade(
                        targetState = lyricSnippet,
                        animationSpec = tween(220),
                        label = "cubeLyricSnippet"
                    ) { text ->
                        Text(
                            text = text,
                            fontFamily = InterFontFamily,
                            fontSize = 13.5.sp,
                            lineHeight = 19.5.sp,
                            fontWeight = FontWeight.Normal,
                            color = CubeInkSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CubeHeaderCircleButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .shadow(elevation = 4.dp, shape = CircleShape, ambientColor = Color.Black.copy(alpha = 0.08f), spotColor = Color.Black.copy(alpha = 0.08f))
            .clip(CircleShape)
            .background(CubeHeaderButtonBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun CubeIconControlButton(
    active: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            content()
            if (active) {
                Spacer(modifier = Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(CubeInkPrimary)
                )
            }
        }
    }
}

@Composable
private fun CubeTriangleControlButton(
    pointingRight: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "cubeTriangleScale"
    )
    Box(
        modifier = Modifier
            .size(46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = CubeInkPrimary.copy(alpha = 0.14f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(19.dp)) {
            val path = Path().apply {
                if (pointingRight) {
                    moveTo(size.width * 0.22f, size.height * 0.12f)
                    lineTo(size.width * 0.86f, size.height * 0.50f)
                    lineTo(size.width * 0.22f, size.height * 0.88f)
                } else {
                    moveTo(size.width * 0.78f, size.height * 0.12f)
                    lineTo(size.width * 0.14f, size.height * 0.50f)
                    lineTo(size.width * 0.78f, size.height * 0.88f)
                }
                close()
            }
            drawPath(path = path, color = CubeInkPrimary)
            drawPath(
                path = path,
                color = CubeInkPrimary,
                style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
private fun CubeCenterPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
        label = "cubePlayScale"
    )
    Box(
        modifier = Modifier
            .size(78.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 8.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.18f),
                spotColor = Color.Black.copy(alpha = 0.22f)
            )
            .clip(CircleShape)
            .background(CubePlayBlack)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = Color.White.copy(alpha = 0.2f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            if (isPlaying) {
                val barW = size.width * 0.23f
                val barH = size.height * 0.72f
                val top = (size.height - barH) / 2f
                val gap = size.width * 0.22f
                val left1 = (size.width - barW * 2f - gap) / 2f
                val left2 = left1 + barW + gap
                val radius = CornerRadius(barW * 0.35f, barW * 0.35f)
                drawRoundRect(
                    color = CubePlayIconWhite,
                    topLeft = Offset(left1, top),
                    size = Size(barW, barH),
                    cornerRadius = radius
                )
                drawRoundRect(
                    color = CubePlayIconWhite,
                    topLeft = Offset(left2, top),
                    size = Size(barW, barH),
                    cornerRadius = radius
                )
            } else {
                val path = Path().apply {
                    moveTo(size.width * 0.26f, size.height * 0.14f)
                    lineTo(size.width * 0.86f, size.height * 0.50f)
                    lineTo(size.width * 0.26f, size.height * 0.86f)
                    close()
                }
                drawPath(path = path, color = CubePlayIconWhite)
                drawPath(
                    path = path,
                    color = CubePlayIconWhite,
                    style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
                )
            }
        }
    }
}
