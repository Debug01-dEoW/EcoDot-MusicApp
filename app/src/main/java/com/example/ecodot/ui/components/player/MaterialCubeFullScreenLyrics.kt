package com.example.ecodot.ui.components.player

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.media3.session.MediaController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.remote.YouTubeParser
import com.example.ecodot.ui.components.ecoMarquee
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.KeyboardArrowDown
import com.example.ecodot.ui.theme.Share
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Tune
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.LyricLine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dedicated Material 3 Expressive Full-Screen Lyrics view strictly for the **Material Cube** theme
 * (leaves [FullScreenLyricsView] completely untouched for Apple Music, Spotify, and EcoDot Classic).
 *
 * Features:
 * - Same live blurred album-art & looping ambient video/bokeh canvas backdrop as Material Cube
 * - Expressive frosted pill header with mini thumbnail, Share action, and Sync Offset bar
 * - Sculpted tonal Material 3 active lyric card with scalloped dot marker & spring scale
 * - Smooth manual scrolling with floating "Follow" pill to re-center on live lyrics
 * - Floating Material 3 Expressive bottom dock with pill scrubber & morphing Play/Pause squircle
 */
@Composable
fun MaterialCubeFullScreenLyrics(
    track: Track?,
    controller: MediaController?,
    dominantColor: Color,
    accentColor: Color,
    syncedLyrics: List<LyricLine>,
    plainLyrics: String?,
    isLyricsLoading: Boolean,
    isPlaying: Boolean,
    isTrackAVideo: Boolean,
    duration: Long,
    positionProvider: () -> Long,
    formatDuration: (Long) -> String,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenShareLyrics: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val lyricsConfig = LocalLyricsDisplayConfig.current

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

    var livePositionMs by remember { mutableLongStateOf(positionProvider().coerceAtLeast(0L)) }
    LaunchedEffect(track?.id, isPlaying) {
        livePositionMs = positionProvider().coerceAtLeast(0L)
        while (isPlaying) {
            livePositionMs = positionProvider().coerceAtLeast(0L)
            delay(100L)
        }
    }

    val effectivePosMs = (livePositionMs + lyricsConfig.offsetMs).coerceAtLeast(0L)
    val activeIndex = remember(syncedLyrics, effectivePosMs) {
        if (syncedLyrics.isEmpty()) -1
        else {
            var idx = -1
            for (i in syncedLyrics.indices) {
                if (syncedLyrics[i].timeMs <= effectivePosMs + 140L) idx = i else break
            }
            idx
        }
    }

    var userDetachedScroll by remember { mutableStateOf(false) }
    var showOffsetControls by remember { mutableStateOf(false) }

    val scrollDetector = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && kotlin.math.abs(available.y) > 2f) {
                    userDetachedScroll = true
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(activeIndex, userDetachedScroll, syncedLyrics.size) {
        if (!userDetachedScroll && activeIndex >= 0 && activeIndex < syncedLyrics.size) {
            runCatching {
                listState.animateScrollToItem(
                    index = (activeIndex - 2).coerceAtLeast(0),
                    scrollOffset = 0
                )
            }
        }
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val safeDuration = duration.coerceAtLeast(1L)
    val shownPosMs = if (isScrubbing) (scrubFraction * safeDuration).toLong() else livePositionMs
    val progress = if (isScrubbing) scrubFraction else (livePositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Box(modifier = modifier.fillMaxSize()) {
        // Shared live blurred album art & looping video/bokeh canvas backdrop
        if (track != null) {
            MaterialCubeAmbientCanvasBackdrop(
                track = track,
                dominantColor = dominantColor,
                accentColor = resolvedAccent,
                isPlaying = isPlaying,
                isTrackAVideo = isTrackAVideo,
                controller = controller,
                scrimAlpha = 0.64f,
                renderLiveVideoCanvas = false
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0E0E12))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
        ) {
            // ── 1. Expressive Top Pill Header ───────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CubeHeaderCircleButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onClose()
                    }
                ) {
                    Icon(
                        imageVector = SimpIcons.KeyboardArrowDown,
                        contentDescription = "Close lyrics",
                        tint = CubeInkOnBackdrop,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Centered Frosted Track Pill
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(CircleShape)
                        .background(CubeTonalFill)
                        .border(0.8.dp, CubeTonalBorder, CircleShape)
                        .padding(start = 6.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val thumbUrl = remember(track?.id, track?.albumArtUri) {
                        track?.albumArtUri?.let { YouTubeParser.getHighResUrl(it, isWide = false) ?: it }
                    }
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(thumbUrl)
                            .size(120, 120)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track?.title ?: "Lyrics",
                            fontFamily = poppinsFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CubeInkOnBackdrop,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                        )
                        Text(
                            text = track?.artist ?: "",
                            fontFamily = InterFontFamily,
                            fontSize = 11.sp,
                            color = CubeInkMuted,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                        )
                    }
                }

                CubeHeaderCircleButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        showOffsetControls = !showOffsetControls
                    }
                ) {
                    Icon(
                        imageVector = SimpIcons.Tune,
                        contentDescription = "Lyrics sync offset",
                        tint = if (showOffsetControls || lyricsConfig.offsetMs != 0) resolvedAccent else CubeInkOnBackdrop,
                        modifier = Modifier.size(19.dp)
                    )
                }

                CubeHeaderCircleButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onOpenShareLyrics()
                    }
                ) {
                    Icon(
                        imageVector = SimpIcons.Share,
                        contentDescription = "Share lyrics",
                        tint = CubeInkOnBackdrop,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Optional Material 3 Expressive Sync Offset Pill Bar
            AnimatedVisibility(
                visible = showOffsetControls,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 4.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.34f))
                        .border(0.8.dp, CubeTonalBorder, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OffsetStepChip("-0.2s") { lyricsConfig.onAdjustOffset(-200) }
                    Text(
                        text = if (lyricsConfig.offsetMs == 0) "Sync: 0.0s"
                        else "Sync: ${if (lyricsConfig.offsetMs > 0) "+" else ""}${"%.1f".format(lyricsConfig.offsetMs / 1000f)}s",
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CubeInkOnBackdrop,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { lyricsConfig.onResetOffset() }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                    OffsetStepChip("+0.2s") { lyricsConfig.onAdjustOffset(200) }
                }
            }

            // ── 2. Sculpted Material 3 Expressive Lyrics List ───────────────
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val plainLines = remember(plainLyrics) {
                    plainLyrics?.lineSequence()?.map { it.trim() }?.filter { it.isNotEmpty() }?.toList().orEmpty()
                }
                when {
                    syncedLyrics.isNotEmpty() -> {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                start = 20.dp,
                                end = 20.dp,
                                top = 72.dp,
                                bottom = 140.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(scrollDetector)
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0f to Color.Transparent,
                                            0.09f to Color.Black,
                                            0.88f to Color.Black,
                                            1f to Color.Transparent
                                        ),
                                        blendMode = BlendMode.DstIn
                                    )
                                }
                        ) {
                            itemsIndexed(syncedLyrics) { idx, line ->
                                val isActive = idx == activeIndex
                                val distance = if (activeIndex >= 0) kotlin.math.abs(idx - activeIndex) else 1
                                val lineAlpha by animateFloatAsState(
                                    targetValue = when {
                                        isActive -> 1f
                                        distance == 1 -> 0.62f
                                        distance == 2 -> 0.42f
                                        else -> 0.28f
                                    },
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 280f),
                                    label = "cubeLyricAlpha"
                                )
                                val lineScale by animateFloatAsState(
                                    targetValue = if (isActive) 1.02f else 0.985f,
                                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 340f),
                                    label = "cubeLyricScale"
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = lineScale
                                            scaleY = lineScale
                                            alpha = lineAlpha
                                        }
                                        .clip(RoundedCornerShape(24.dp))
                                        .then(
                                            if (isActive) {
                                                Modifier
                                                    .background(resolvedAccent.copy(alpha = 0.20f))
                                                    .border(0.9.dp, resolvedAccent.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            userDetachedScroll = false
                                            onSeekTo((line.timeMs - lyricsConfig.offsetMs).coerceAtLeast(0L))
                                        }
                                        .padding(
                                            horizontal = if (isActive) 18.dp else 10.dp,
                                            vertical = if (isActive) 14.dp else 6.dp
                                        )
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (isActive) {
                                            // Mini scalloped Material 3 Expressive active marker
                                            Canvas(modifier = Modifier.size(12.dp)) {
                                                val p = MaterialCubeMath.buildScallopPath(
                                                    cx = size.width / 2f,
                                                    cy = size.height / 2f,
                                                    baseRadius = size.minDimension * 0.44f,
                                                    amplitude = 0.14f,
                                                    lobes = 6,
                                                    steps = 48
                                                )
                                                drawPath(p, color = resolvedAccent)
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                        }
                                        Text(
                                            text = line.text,
                                            fontFamily = poppinsFamily,
                                            fontSize = if (isActive) 23.sp else 19.sp,
                                            lineHeight = if (isActive) 31.sp else 27.sp,
                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                            color = CubeInkOnBackdrop
                                        )
                                    }
                                }
                            }
                        }
                    }

                    plainLines.isNotEmpty() -> {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 40.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(plainLines) { _, line ->
                                Text(
                                    text = line,
                                    fontFamily = poppinsFamily,
                                    fontSize = 19.sp,
                                    lineHeight = 28.sp,
                                    color = CubeInkOnBackdrop.copy(alpha = 0.88f)
                                )
                            }
                        }
                    }

                    else -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (isLyricsLoading) "Loading synced lyrics…" else "No lyrics found for this track",
                                fontFamily = InterFontFamily,
                                fontSize = 15.sp,
                                color = CubeInkMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Floating Material 3 "Follow" pill when scrolled away from live lyrics
                androidx.compose.animation.AnimatedVisibility(
                    visible = userDetachedScroll && syncedLyrics.isNotEmpty() && activeIndex >= 0,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(CubePlaySurface)
                            .clickable {
                                userDetachedScroll = false
                                coroutineScope.launch {
                                    listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Follow live lyrics",
                            fontFamily = poppinsFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CubePlayInk
                        )
                    }
                }
            }

            // ── 3. Floating Material 3 Expressive Control Dock ──────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 16.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color.Black.copy(alpha = 0.36f))
                    .border(0.9.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(32.dp))
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                // Interactive pill progress scrubber
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .pointerInput(duration) {
                            detectTapGestures { offset ->
                                if (duration > 0L) {
                                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    onSeekTo((frac * duration).toLong())
                                }
                            }
                        }
                        .pointerInput(duration) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    if (duration > 0L) {
                                        isScrubbing = true
                                        scrubFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    }
                                },
                                onHorizontalDrag = { change, _ ->
                                    if (duration > 0L) {
                                        change.consume()
                                        scrubFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    }
                                },
                                onDragEnd = {
                                    if (isScrubbing && duration > 0L) {
                                        onSeekTo((scrubFraction * duration).toLong())
                                    }
                                    isScrubbing = false
                                },
                                onDragCancel = { isScrubbing = false }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(6.dp)) {
                        val r = CornerRadius(size.height / 2f, size.height / 2f)
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.22f),
                            cornerRadius = r
                        )
                        val fillW = (size.width * progress.coerceIn(0f, 1f)).coerceAtLeast(0f)
                        if (fillW > 0f) {
                            drawRoundRect(
                                color = resolvedAccent,
                                size = Size(fillW, size.height),
                                cornerRadius = r
                            )
                        }
                        drawCircle(
                            color = CubePlaySurface,
                            radius = if (isScrubbing) 8.dp.toPx() else 5.5.dp.toPx(),
                            center = Offset(fillW.coerceIn(0f, size.width), size.height / 2f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatDuration(shownPosMs),
                        fontFamily = InterFontFamily,
                        fontSize = 11.5.sp,
                        color = CubeInkMuted,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CubeDockTriangleButton(pointingRight = false, onClick = onPrevious)
                        CubeCenterPlayButton(
                            isPlaying = isPlaying,
                            onClick = onPlayPause,
                            buttonSize = 54.dp
                        )
                        CubeDockTriangleButton(pointingRight = true, onClick = onNext)
                    }

                    Text(
                        text = if (duration > 0L) formatDuration(duration) else "00:00",
                        fontFamily = InterFontFamily,
                        fontSize = 11.5.sp,
                        color = CubeInkMuted,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

@Composable
private fun OffsetStepChip(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        fontFamily = InterFontFamily,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = CubeInkOnBackdrop,
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    )
}

@Composable
private fun CubeDockTriangleButton(
    pointingRight: Boolean,
    onClick: () -> Unit
) {
    val view = LocalView.current
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(17.dp)) {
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
            drawPath(path = path, color = CubeInkOnBackdrop)
            drawPath(
                path = path,
                color = CubeInkOnBackdrop,
                style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
            )
        }
    }
}
