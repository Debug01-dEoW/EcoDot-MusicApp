package com.example.ecodot.ui.components.player

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.LocalLiquidGlassEnabled
import com.example.ecodot.ui.components.ecoMarquee
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.LyricLine
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Container-free, airy **Android 17 / Google Pixel Material 3 Expressive** Full-Screen Lyrics
 * strictly for the **Material Cube** theme (leaves [FullScreenLyricsView] untouched for all other themes).
 * - Soft Liquid Glass `<` close circle matching Material Cube's header
 * - Frameless editorial track header (mini morphing scalloped cover + title/artist, zero bulky pill border)
 * - Clean Pixel Material Symbols Rounded `Sync` & `Share` buttons
 * - Borderless sculpted typography with live morphing alabaster cookie indicator beside the active line
 * - Container-free floating Pixel wavy seek bar + rounded skip icons + morphing Play/Pause squircle.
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
    val glassEnabled = LocalLiquidGlassEnabled.current
    val cubeLyricsLayer = rememberLayerBackdrop()
    val cubeLyricsBackdrop: Backdrop? = if (glassEnabled) cubeLyricsLayer else null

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

    val infiniteTransition = rememberInfiniteTransition(label = "cubeLyricsMotion")
    val markerMorph by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = MaterialCubeMath.EXPRESSIVE_SHAPES.size.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cubeMarkerMorph"
    )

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
    val miniThumbShape = remember(markerMorph) { ExpressiveCubeShape(markerMorph, 0f) }

    Box(modifier = modifier.fillMaxSize()) {
        if (track != null) {
            MaterialCubeAmbientCanvasBackdrop(
                track = track,
                dominantColor = dominantColor,
                accentColor = resolvedAccent,
                isPlaying = isPlaying,
                isTrackAVideo = isTrackAVideo,
                controller = controller,
                scrimAlpha = 0.64f,
                renderLiveVideoCanvas = false,
                modifier = if (glassEnabled) Modifier.layerBackdrop(cubeLyricsLayer) else Modifier
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0E0E12))
                    .then(if (glassEnabled) Modifier.layerBackdrop(cubeLyricsLayer) else Modifier)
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
            // ── 1. Airy Header: Soft Glass [<]   Frameless Track Info   Sync   Share ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CubeHeaderCircleButton(
                    backdrop = cubeLyricsBackdrop,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onClose()
                    }
                ) {
                    PixelIconChevronDown(tint = CubeInkOnBackdrop, size = 22.dp)
                }

                // Frameless editorial cover + title/artist (zero heavy bordered pill!)
                Row(
                    modifier = Modifier.weight(1f),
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
                            .size(38.dp)
                            .clip(miniThumbShape)
                            .background(Color.White.copy(alpha = 0.12f))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = (track?.title ?: "LYRICS").uppercase(),
                            fontFamily = poppinsFamily,
                            fontSize = 13.sp,
                            letterSpacing = 0.4.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CubeInkOnBackdrop,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                        )
                        Text(
                            text = track?.artist ?: "",
                            fontFamily = InterFontFamily,
                            fontSize = 11.5.sp,
                            color = CubeInkMuted,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                        )
                    }
                }

                // Bare Pixel rounded action icons (no bulky glass containers!)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            showOffsetControls = !showOffsetControls
                        },
                    contentAlignment = Alignment.Center
                ) {
                    PixelIconSyncClock(
                        tint = if (showOffsetControls || lyricsConfig.offsetMs != 0) CubePlaySurface else CubeInkOnBackdrop.copy(alpha = 0.78f),
                        size = 21.dp
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onOpenShareLyrics()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    PixelIconShare(tint = CubeInkOnBackdrop.copy(alpha = 0.86f), size = 20.dp)
                }
            }

            // Optional compact Sync Offset controls (minimal translucent tint, zero wire border)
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
                        .background(Color.Black.copy(alpha = 0.28f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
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

            // ── 2. Borderless Sculptural Lyrics Feed ────────────────────────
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
                                start = 24.dp,
                                end = 24.dp,
                                top = 56.dp,
                                bottom = 96.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(scrollDetector)
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0f to Color.Transparent,
                                            0.08f to Color.Black,
                                            0.84f to Color.Black,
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
                                        distance == 1 -> 0.56f
                                        distance == 2 -> 0.36f
                                        else -> 0.22f
                                    },
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 280f),
                                    label = "cubeLyricAlpha"
                                )
                                val lineScale by animateFloatAsState(
                                    targetValue = if (isActive) 1.02f else 0.96f,
                                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 340f),
                                    label = "cubeLyricScale"
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = lineScale
                                            scaleY = lineScale
                                            alpha = lineAlpha
                                        }
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            userDetachedScroll = false
                                            onSeekTo((line.timeMs - lyricsConfig.offsetMs).coerceAtLeast(0L))
                                        }
                                        .padding(vertical = 4.dp)
                                ) {
                                    if (isActive) {
                                        Canvas(modifier = Modifier.size(12.dp)) {
                                            val p = MaterialCubeMath.buildExpressivePath(
                                                cx = size.width / 2f,
                                                cy = size.height / 2f,
                                                baseRadius = size.minDimension * 0.45f,
                                                morphPhase = markerMorph,
                                                rotationRad = 0f,
                                                steps = 44
                                            )
                                            drawPath(p, color = CubePlaySurface)
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                    }
                                    Text(
                                        text = line.text,
                                        fontFamily = poppinsFamily,
                                        fontSize = if (isActive) 26.sp else 19.5.sp,
                                        lineHeight = if (isActive) 34.sp else 27.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                        color = CubeInkOnBackdrop
                                    )
                                }
                            }
                        }
                    }

                    plainLines.isNotEmpty() -> {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 40.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(plainLines) { _, line ->
                                Text(
                                    text = line,
                                    fontFamily = poppinsFamily,
                                    fontSize = 20.sp,
                                    lineHeight = 29.sp,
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

                // Clean elevated Follow pill anchored cleanly inside the fade margin above controls
                androidx.compose.animation.AnimatedVisibility(
                    visible = userDetachedScroll && syncedLyrics.isNotEmpty() && activeIndex >= 0,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.4f))
                            .clip(CircleShape)
                            .background(CubePlaySurface)
                            .clickable {
                                userDetachedScroll = false
                                coroutineScope.launch {
                                    listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 8.dp),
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

            // ── 3. Container-Free Bottom Controls (Pixel Wavy Scrubber + Transport) ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 6.dp, bottom = 20.dp)
            ) {
                PixelWavyProgressBar(
                    progress = progress,
                    durationMs = duration,
                    isPlaying = isPlaying,
                    isScrubbing = isScrubbing,
                    onScrubStart = { frac ->
                        isScrubbing = true
                        scrubFraction = frac
                    },
                    onScrubChange = { frac -> scrubFraction = frac },
                    onScrubEnd = {
                        if (isScrubbing && duration > 0L) {
                            onSeekTo((scrubFraction * duration).toLong())
                        }
                        isScrubbing = false
                    },
                    onScrubCancel = { isScrubbing = false },
                    onTapSeek = { frac ->
                        onSeekTo((frac * duration).toLong())
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatDuration(shownPosMs),
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        color = CubeInkMuted,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CubePixelSkipButton(
                            pointingRight = false,
                            iconSize = 22.dp,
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
                            },
                            buttonSize = 58.dp
                        )
                        CubePixelSkipButton(
                            pointingRight = true,
                            iconSize = 22.dp,
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                onNext()
                            }
                        )
                    }

                    Text(
                        text = if (duration > 0L) formatDuration(duration) else "00:00",
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        color = CubeInkMuted,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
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
