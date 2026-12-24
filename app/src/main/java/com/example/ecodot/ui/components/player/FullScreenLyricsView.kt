package com.example.ecodot.ui.components.player
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.Info
import com.example.ecodot.ui.theme.KeyboardArrowDown
import com.example.ecodot.ui.theme.Timer
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.MoreVert
import com.example.ecodot.ui.theme.Pause
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.Share
import com.example.ecodot.ui.theme.SkipNext
import com.example.ecodot.ui.theme.SkipPrevious

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import com.example.ecodot.ui.components.LiquidGlassCapsule
import com.example.ecodot.ui.components.LiquidGlassPlaybackButton
import com.example.ecodot.ui.components.EcoDotSymbolLoader
import com.example.ecodot.ui.components.LocalLiquidGlassEnabled
import com.example.ecodot.ui.components.TrackOptionsBottomSheet
import com.example.ecodot.playback.PlaybackAudioTelemetry
import com.example.ecodot.data.remote.YouTubeParser
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.poppinsFamily
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.ecodot.util.LyricSeekFormatter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.ui.components.LocalWindowInfo
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.viewmodel.LyricLine
import com.example.ecodot.ui.viewmodel.MusicViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Apple Music & Classic Lyrics design constants
val AppleMusicLyricFontSize = 28.sp
val AppleMusicLyricLineHeight = 34.sp
val AppleMusicLyricGap = 20.dp
val ClassicLyricFontSize = 22.sp
val ClassicLyricLineHeight = 29.sp
val ClassicLyricGap = 10.dp
val AppleMusicInactiveLineColor = Color.White.copy(alpha = 0.62f)
val ClassicPastLineColor = Color.White.copy(alpha = 0.40f)
val ClassicUpcomingLineColor = Color.White.copy(alpha = 0.60f)

private const val BLUR_PER_LINE_EM = 0.068f
private const val BLUR_MAX_EM = 0.28f
private const val ACTIVE_LINE_ALPHA = 1f
private const val ALPHA_FALLOFF_PER_LINE = 0.20f
private const val MIN_LINE_ALPHA = 0.26f
private const val PRE_ROLL_LINE_ALPHA = 0.62f
private const val INTERLUDE_MIN_GAP_MS = 4_500L
private const val CLUSTER_AUTO_HIDE_MS = 8000L

/**
 * Clean unblurred Classic focus treatment: separates active line by scale and contrast only.
 */
@Composable
fun Modifier.classicLyricFocus(
    distanceFromCurrent: Int,
    hasActiveLine: Boolean = true
): Modifier {
    val targetAlpha = when {
        !hasActiveLine -> 0.68f
        distanceFromCurrent == 0 -> 1f
        distanceFromCurrent < 0 -> (0.46f - (abs(distanceFromCurrent) - 1) * 0.08f).coerceAtLeast(0.24f)
        else -> (0.62f - (distanceFromCurrent - 1) * 0.08f).coerceAtLeast(0.32f)
    }
    val targetScale = if (hasActiveLine && distanceFromCurrent == 0) 1.0f else 0.945f
    val lineAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "classicLyricAlpha"
    )
    val lineScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(280, easing = FastOutSlowInEasing),
        label = "classicLyricScale"
    )
    return this
        .graphicsLayer {
            alpha = lineAlpha
            scaleX = lineScale
            scaleY = lineScale
            transformOrigin = TransformOrigin(0f, 0.5f)
        }
}

@Composable
private fun InstrumentalInterludeDots(
    gapStartMs: Long,
    gapEndMs: Long,
    readPosition: () -> Long,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val durationMs = (gapEndMs - gapStartMs).coerceAtLeast(1L)
    var nowMs by remember(gapStartMs, gapEndMs) { mutableLongStateOf(readPosition()) }
    LaunchedEffect(gapStartMs, gapEndMs, isPlaying) {
        nowMs = readPosition()
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            withFrameNanos {
                nowMs = readPosition()
            }
            if (nowMs >= gapEndMs) break
        }
    }
    val progress = ((nowMs - gapStartMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val pulseScale = 1f + if (isPlaying) PlaybackAudioTelemetry.beatPulse * 0.14f else 0f
    Row(
        modifier = modifier.padding(top = 12.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { dotIdx ->
            val segStart = dotIdx / 3f
            val segEnd = (dotIdx + 1) / 3f
            val dotFill = ((progress - segStart) / (segEnd - segStart)).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .graphicsLayer {
                        val s = (0.82f + dotFill * 0.22f) * (if (dotFill in 0.05f..0.95f) pulseScale else 1f)
                        scaleX = s
                        scaleY = s
                        alpha = 0.24f + dotFill * 0.72f
                    }
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

/**
 * Depth-of-Field focus treatment for one lyric line.
 * When dragging or scrolling, blur temporarily drops to 0.dp so text is immediately sharp.
 */
@Composable
fun Modifier.appleMusicLyricFocus(
    distanceFromCurrent: Int,
    isDragging: Boolean,
    hasActiveLine: Boolean = true,
    fontSize: TextUnit = AppleMusicLyricFontSize
): Modifier {
    val distance = when {
        distanceFromCurrent < 0 -> abs(distanceFromCurrent) + 1
        else -> distanceFromCurrent
    }
    val fontSizeDp = with(LocalDensity.current) { fontSize.toDp() }
    val targetBlur: Dp = if (isDragging || !hasActiveLine || distanceFromCurrent == 0) {
        0.dp
    } else {
        fontSizeDp * (distance * BLUR_PER_LINE_EM).coerceAtMost(BLUR_MAX_EM)
    }
    val targetAlpha = when {
        !hasActiveLine -> PRE_ROLL_LINE_ALPHA
        distanceFromCurrent == 0 -> ACTIVE_LINE_ALPHA
        else -> (1f - distance * ALPHA_FALLOFF_PER_LINE).coerceAtLeast(MIN_LINE_ALPHA)
    }

    val blurRadius by animateDpAsState(
        targetValue = targetBlur,
        animationSpec = tween(350),
        label = "appleMusicLyricBlur"
    )
    val lineAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(350),
        label = "appleMusicLyricAlpha"
    )

    return this
        .alpha(lineAlpha)
        .then(
            if (blurRadius > 0.dp) {
                Modifier.blur(blurRadius, BlurredEdgeTreatment.Unbounded)
            } else {
                Modifier
            }
        )
}

/**
 * Smooth top and bottom dissolve edges so lyrics seamlessly blend into ambient background.
 */
fun Modifier.appleMusicVerticalFadeEdges(
    topFade: Dp = 32.dp,
    bottomFade: Dp = 24.dp
): Modifier = this
    .graphicsLayer(alpha = 0.99f)
    .drawWithContent {
        drawContent()
        val topPx = topFade.toPx()
        val bottomPx = bottomFade.toPx()
        if (topPx > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startY = 0f,
                    endY = topPx
                ),
                blendMode = BlendMode.DstIn
            )
        }
        if (bottomPx > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black, Color.Transparent),
                    startY = size.height - bottomPx,
                    endY = size.height
                ),
                blendMode = BlendMode.DstIn
            )
        }
    }

/**
 * SimpMusic animated ambient gradient background:
 * Drifts and rotates continuously across multiple angles and coordinates.
 */
@Composable
fun AnimatedLyricsGradientBackground(
    color: Color,
    modifier: Modifier = Modifier,
    warmColor: Color? = null,
    artUrl: String? = null,
    isPlaying: Boolean = LocalEcoDotThemeTokens.current.isPlaying
) {
    val context = LocalContext.current
    val tokens = LocalEcoDotThemeTokens.current
    val resolvedCool = remember(color, tokens.coolGradient) {
        if (color == Color.Black || color == Color.Unspecified) tokens.coolGradient
        else lerp(color, tokens.coolGradient, 0.25f)
    }
    val resolvedWarm = remember(warmColor, tokens.warmGradient) {
        warmColor ?: tokens.warmGradient
    }
    val startColor = remember { Animatable(resolvedCool) }
    val midColor1 = remember { Animatable(lerp(resolvedCool, resolvedWarm, 0.28f).copy(alpha = 0.72f)) }
    val midColor2 = remember { Animatable(resolvedWarm.copy(alpha = 0.42f)) }

    val playbackGainState = animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.30f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "lyricsPlayGain"
    )

    // Continuous non-wrapping monotonic clock -> never snaps or feels like a repeating loop
    val elapsedSecState = remember { mutableFloatStateOf(0f) }
    val beatState = remember { mutableFloatStateOf(0f) }
    val energyState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        var lastFrameNs = 0L
        while (true) {
            withFrameNanos { frameNs ->
                if (lastFrameNs != 0L) {
                    val dt = ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val targetBeat = if (isPlaying) PlaybackAudioTelemetry.beatPulse else 0f
                    val targetEnergy = if (isPlaying) PlaybackAudioTelemetry.rmsLevel else 0f
                    beatState.floatValue = beatState.floatValue * 0.80f + targetBeat * 0.20f
                    energyState.floatValue = energyState.floatValue * 0.86f + targetEnergy * 0.14f
                    if (isPlaying) {
                        val speed = 0.42f + energyState.floatValue * 0.26f + beatState.floatValue * 0.12f
                        elapsedSecState.floatValue += dt * speed
                    }
                }
                lastFrameNs = frameNs
            }
            if (!isPlaying && beatState.floatValue < 0.01f && energyState.floatValue < 0.01f) {
                break
            }
        }
    }

    LaunchedEffect(resolvedCool, resolvedWarm) {
        launch {
            startColor.animateTo(
                targetValue = resolvedCool,
                animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing)
            )
        }
        launch {
            midColor1.animateTo(
                targetValue = lerp(resolvedCool, resolvedWarm, 0.28f).copy(alpha = 0.72f),
                animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing)
            )
        }
        launch {
            midColor2.animateTo(
                targetValue = resolvedWarm.copy(alpha = 0.40f),
                animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing)
            )
        }
    }

    val saturationFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.38f) })
    }
    var activeArtUrl by remember(artUrl) {
        mutableStateOf(YouTubeParser.getHighResUrl(artUrl, isWide = false) ?: artUrl)
    }
    val baseBlurMod = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        Modifier.blur(38.dp, BlurredEdgeTreatment.Rectangle)
    } else {
        Modifier
    }
    val cloudBlurMod = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        Modifier.blur(26.dp, BlurredEdgeTreatment.Rectangle)
    } else {
        Modifier
    }
    val radialFeatherMod = remember {
        Modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black,
                            0.38f to Color.Black,
                            0.74f to Color.Black.copy(alpha = 0.35f),
                            1.0f to Color.Transparent
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.minDimension * 0.48f
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(lerp(Color(0xFF0A0A10), resolvedCool, 0.22f))
    ) {
        val maxDim = maxOf(maxWidth, maxHeight).coerceAtLeast(320.dp)
        if (!activeArtUrl.isNullOrBlank()) {
            val request = remember(activeArtUrl) {
                ImageRequest.Builder(context)
                    .data(activeArtUrl)
                    .size(256, 256)
                    .crossfade(500)
                    .build()
            }

            // Anchored full-bleed blurred base cover: permanently spans beyond all 4 viewport corners
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = saturationFilter,
                onError = {
                    YouTubeParser.getFallbackThumbUrl(activeArtUrl)?.let { fb -> activeArtUrl = fb }
                },
                modifier = Modifier
                    .align(Alignment.Center)
                    .requiredSize(maxDim * 1.40f)
                    .graphicsLayer {
                        val t = elapsedSecState.floatValue
                        val energy = energyState.floatValue
                        val gentleScale = 1.08f + 0.04f * sin(t * 0.19f) + 0.04f * energy
                        scaleX = gentleScale
                        scaleY = gentleScale
                        alpha = 0.72f
                    }
                    .then(baseBlurMod)
            )

            // Cloud 1: Radially feathered circular artwork cloud (zero corners or diagonal seams)
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .requiredSize(maxDim * 1.18f)
                    .graphicsLayer {
                        val t = elapsedSecState.floatValue
                        val beat = beatState.floatValue
                        val gain = playbackGainState.value
                        val pulseScale = 1.0f + 0.08f * sin(t * 0.29f) + 0.10f * beat
                        scaleX = pulseScale
                        scaleY = pulseScale
                        rotationZ = t * 5.8f + sin(t * 0.23f) * 11f
                        translationX = size.width * (0.20f * sin(t * 0.37f) + 0.08f * cos(t * 0.17f)) * gain
                        translationY = size.height * (0.18f * cos(t * 0.29f) + 0.07f * sin(t * 0.13f)) * gain
                        alpha = 0.56f + 0.14f * energyState.floatValue
                    }
                    .then(radialFeatherMod)
            ) {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = saturationFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(cloudBlurMod)
                )
            }

            // Cloud 2: Counter-drifting incommensurate orbit cloud (organic non-looping depth)
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .requiredSize(maxDim * 1.12f)
                    .graphicsLayer {
                        val t = elapsedSecState.floatValue
                        val beat = beatState.floatValue
                        val gain = playbackGainState.value
                        val pulseScale = 1.04f + 0.09f * cos(t * 0.23f) + 0.08f * beat
                        scaleX = pulseScale
                        scaleY = pulseScale
                        rotationZ = -t * 4.4f + cos(t * 0.19f) * 13f
                        translationX = size.width * (-0.22f * cos(t * 0.31f) + 0.07f * sin(t * 0.19f)) * gain
                        translationY = size.height * (-0.19f * sin(t * 0.41f) + 0.08f * cos(t * 0.11f)) * gain
                        alpha = 0.48f + 0.16f * beat
                    }
                    .then(radialFeatherMod)
            ) {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = saturationFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(cloudBlurMod)
                )
            }
        }

        // Dynamic radial color wash & contrast veil (pure drawBehind for zero recomposition)
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@drawBehind
                    val gain = playbackGainState.value
                    val t = elapsedSecState.floatValue
                    val beat = beatState.floatValue
                    val ox = w * (0.20f * cos(t * 0.31f)) * gain
                    val oy = h * (0.16f * sin(t * 0.23f)) * gain

                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                startColor.value.copy(alpha = 0.38f),
                                midColor1.value.copy(alpha = 0.28f),
                                midColor2.value.copy(alpha = 0.24f),
                                Color.Black.copy(alpha = 0.44f)
                            ),
                            start = Offset(w * 0.20f + ox, oy),
                            end = Offset(w * 0.80f - ox, h - oy)
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                resolvedWarm.copy(alpha = (0.22f + 0.16f * beat) * gain),
                                Color.Transparent
                            ),
                            center = Offset(w * 0.76f - ox * 0.7f, h * 0.28f + oy * 0.7f),
                            radius = size.maxDimension * (0.64f + 0.08f * beat)
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                resolvedCool.copy(alpha = (0.24f + 0.14f * energyState.floatValue) * gain),
                                Color.Transparent
                            ),
                            center = Offset(w * 0.25f + ox * 0.6f, h * 0.66f - oy * 0.6f),
                            radius = size.maxDimension * 0.70f
                        )
                    )
                    drawRect(Color.Black.copy(alpha = 0.24f))
                }
        )
    }
}

/**
 * LyricsPanel for inline now playing card and fallback lyrics display.
 * Renders with SimpMusic's Apple Music blurred line focus and tap-to-seek.
 */
@Composable
fun LyricsPanel(
    syncedLyrics: List<LyricLine>,
    currentPosition: Long,
    plainLyrics: String?,
    isLyricsLoading: Boolean,
    onSeek: (Long) -> Unit,
    isFullScreen: Boolean = false,
    backgroundColor: Color = Color.Transparent,
    accentColor: Color = Color(0xFF79DA9F),
    positionProvider: (() -> Long)? = null,
    useExpandedTypography: Boolean = isFullScreen,
    showAttributionFooter: Boolean = isFullScreen,
    isSelectionMode: Boolean = false,
    selectedLines: Set<Int> = emptySet(),
    onToggleSelectLine: ((Int) -> Unit)? = null,
    onInteraction: (() -> Unit)? = null,
    verticalContentPadding: PaddingValues? = null,
    horizontalLinePadding: Dp = if (useExpandedTypography) 28.dp else 20.dp,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    isPlaying: Boolean = LocalEcoDotThemeTokens.current.isPlaying,
    backdrop: Backdrop? = null,
    providerName: String? = null,
    isWordSynced: Boolean = false
) {
    val isDragging by listState.interactionSource.collectIsDraggedAsState()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val tokens = LocalEcoDotThemeTokens.current
    val resolvedAccent = if (accentColor == Color.Unspecified || accentColor == Color.Black) tokens.accent else accentColor
    var seekVersion by remember { mutableIntStateOf(0) }
    var isUserBrowsing by remember { mutableStateOf(false) }
    var manualScrollTick by remember { mutableIntStateOf(0) }
    var autoScrollActive by remember { mutableStateOf(false) }
    val currentPositionState = rememberUpdatedState(currentPosition)
    val lyricsDisplayConfig = LocalLyricsDisplayConfig.current
    val readEffectivePosition: () -> Long = remember(positionProvider, lyricsDisplayConfig.offsetMs) {
        {
            val rawPos = positionProvider?.invoke() ?: currentPositionState.value
            LyricsTimingMath.effectiveLyricsPositionMs(rawPos, lyricsDisplayConfig.offsetMs)
        }
    }
    val currentLineIndex by remember(syncedLyrics, readEffectivePosition) {
        derivedStateOf {
            val pos = readEffectivePosition()
            syncedLyrics.indexOfLast { it.timeMs <= pos }
        }
    }
    val isActivelyScrolling = isDragging || isUserBrowsing
    val showJumpToCurrentPill by remember(isSelectionMode) {
        derivedStateOf {
            if (isSelectionMode || currentLineIndex < 0) false
            else isUserBrowsing || LyricSeekFormatter.shouldShowJumpToCurrentPill(
                currentLineIndex = currentLineIndex,
                visibleItemIndices = listState.layoutInfo.visibleItemsInfo.map { it.index },
                isSelectionMode = isSelectionMode
            )
        }
    }

    // Track user drags/flings cleanly so auto-follow never fights the user or kills fling momentum.
    val userScrollGuard = remember(isFullScreen) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && abs(available.y) > 0.5f) {
                    isUserBrowsing = true
                    manualScrollTick++
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Prevent overscrolling full-screen lyrics from pulling down the parent NowPlaying sheet.
                return if (isFullScreen && source == NestedScrollSource.UserInput && abs(available.y) > 0f) {
                    Offset(0f, available.y)
                } else {
                    Offset.Zero
                }
            }
        }
    }

    LaunchedEffect(isDragging) {
        if (isDragging) {
            isUserBrowsing = true
            manualScrollTick++
        }
    }

    LaunchedEffect(manualScrollTick, isDragging, listState.isScrollInProgress) {
        if (!isUserBrowsing) return@LaunchedEffect
        if (isDragging || listState.isScrollInProgress) return@LaunchedEffect
        if (autoScrollActive) return@LaunchedEffect
        delay(4_500L)
        isUserBrowsing = false
    }

    val isClassicStyle = lyricsDisplayConfig.style == com.example.ecodot.data.local.prefs.LyricsStyle.CLASSIC
    val anchorFraction = if (isClassicStyle) 0.44f else 0.34f

    LaunchedEffect(currentLineIndex, seekVersion, isUserBrowsing, isDragging, isSelectionMode, isClassicStyle) {
        if (currentLineIndex >= 0 && !isDragging && !isUserBrowsing && !isSelectionMode) {
            delay(24)
            val layoutInfo = listState.layoutInfo
            val viewportH = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(1)
            val anchorY = (viewportH * anchorFraction).toInt()
            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == currentLineIndex }
            autoScrollActive = true
            try {
                if (itemInfo != null) {
                    val targetTop = anchorY - itemInfo.size / 2
                    val scrollDelta = (itemInfo.offset - targetTop).toFloat()
                    if (abs(scrollDelta) > 2f) {
                        listState.animateScrollBy(scrollDelta, tween(if (isClassicStyle) 340 else 460, easing = FastOutSlowInEasing))
                    }
                } else {
                    listState.scrollToItem(index = currentLineIndex, scrollOffset = -anchorY.coerceAtLeast(0))
                }
            } finally {
                autoScrollActive = false
            }
        }
    }

    val fontSize = when {
        isClassicStyle && useExpandedTypography -> ClassicLyricFontSize
        isClassicStyle -> 19.sp
        useExpandedTypography -> AppleMusicLyricFontSize
        else -> 22.sp
    }
    val lineHeight = when {
        isClassicStyle && useExpandedTypography -> ClassicLyricLineHeight
        isClassicStyle -> 25.sp
        useExpandedTypography -> AppleMusicLyricLineHeight
        else -> 28.sp
    }
    val gap = when {
        isClassicStyle && useExpandedTypography -> ClassicLyricGap
        isClassicStyle -> 8.dp
        useExpandedTypography -> AppleMusicLyricGap
        else -> 12.dp
    }
    val resolvedContentPadding = verticalContentPadding ?: PaddingValues(
        top = if (isFullScreen) 80.dp else if (useExpandedTypography) 64.dp else 28.dp,
        bottom = if (isFullScreen) 180.dp else if (useExpandedTypography) 110.dp else 44.dp
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .appleMusicVerticalFadeEdges(
                topFade = if (useExpandedTypography) 32.dp else 24.dp,
                bottomFade = 24.dp
            )
    ) {
        if (isLyricsLoading && syncedLyrics.isEmpty() && plainLyrics.isNullOrEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EcoDotSymbolLoader(
                    size = if (useExpandedTypography) 62.dp else 48.dp,
                    accentColor = Color.White,
                    secondaryColor = Color.White.copy(alpha = 0.16f)
                )
            }
        } else if (syncedLyrics.isEmpty()) {
            val scrollState = rememberScrollState()
            val plainRows = remember(plainLyrics) {
                plainLyrics?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = horizontalLinePadding, vertical = if (useExpandedTypography) 40.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(if (useExpandedTypography) 14.dp else 10.dp)
            ) {
                if (plainRows.isNotEmpty()) {
                    plainRows.forEach { rawLine ->
                        val romanized = remember(
                            rawLine,
                            lyricsDisplayConfig.romanizationEnabled,
                            lyricsDisplayConfig.romanizationLanguages
                        ) {
                            com.example.ecodot.util.LyricsTransliterator.romanizeOrNull(
                                rawLine,
                                enabled = lyricsDisplayConfig.romanizationEnabled,
                                allowedLanguages = lyricsDisplayConfig.romanizationLanguages
                            )
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = rawLine,
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = poppinsFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = fontSize,
                                    lineHeight = lineHeight
                                ),
                                color = Color.White.copy(alpha = 0.86f),
                                textAlign = TextAlign.Start
                            )
                            if (romanized != null) {
                                Spacer(modifier = Modifier.height(if (useExpandedTypography) 3.dp else 2.dp))
                                Text(
                                    text = romanized,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Normal,
                                        fontSize = if (useExpandedTypography) 14.5.sp else 12.sp,
                                        lineHeight = if (useExpandedTypography) 19.sp else 16.sp
                                    ),
                                    color = Color.White.copy(alpha = 0.52f),
                                    textAlign = TextAlign.Start
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = if (isLyricsLoading) "Searching for lyrics..."
                        else "No lyrics available.",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = fontSize,
                            lineHeight = lineHeight
                        ),
                        color = Color.White.copy(alpha = 0.7f),
                        textAlign = TextAlign.Start
                    )
                }
                if (showAttributionFooter && !plainLyrics.isNullOrEmpty()) {
                    LyricsAttributionFooter(synced = false, providerName = providerName, isWordSynced = false)
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(userScrollGuard),
                contentPadding = resolvedContentPadding,
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                itemsIndexed(syncedLyrics, key = { index, _ -> "lyric_$index" }) { index, line ->
                    val isCurrent = index == currentLineIndex
                    val isSelected = isSelectionMode && index in selectedLines
                    val distanceFromCurrent = if (currentLineIndex >= 0) index - currentLineIndex else 0

                    val focusMod = if (isClassicStyle) {
                        Modifier.classicLyricFocus(
                            distanceFromCurrent = distanceFromCurrent,
                            hasActiveLine = currentLineIndex >= 0
                        )
                    } else {
                        Modifier.appleMusicLyricFocus(
                            distanceFromCurrent = distanceFromCurrent,
                            isDragging = isActivelyScrolling,
                            hasActiveLine = currentLineIndex >= 0,
                            fontSize = fontSize
                        )
                    }
                    val nextLineTimeMs = syncedLyrics.getOrNull(index + 1)?.timeMs
                    val lineEndMs = line.words.lastOrNull()?.endMs
                    val showInterludeDots = !isClassicStyle &&
                        useExpandedTypography &&
                        isCurrent &&
                        !isSelectionMode &&
                        nextLineTimeMs != null &&
                        (
                            (lineEndMs != null && nextLineTimeMs - lineEndMs >= INTERLUDE_MIN_GAP_MS) ||
                                (lineEndMs == null && nextLineTimeMs - line.timeMs >= 9_000L)
                            )
                    val gapStartMs = lineEndMs ?: (line.timeMs + 3_500L)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(focusMod)
                            .clip(RoundedCornerShape(if (useExpandedTypography) 12.dp else 8.dp))
                            .background(if (isSelected) resolvedAccent.copy(alpha = 0.16f) else Color.Transparent)
                            .then(
                                if (isSelected) Modifier.border(1.dp, resolvedAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                else Modifier
                            )
                            .clickable(
                                onClickLabel = if (isSelectionMode && onToggleSelectLine != null) {
                                    "Toggle lyric line selection"
                                } else {
                                    "Seek to ${LyricSeekFormatter.formatTimestampMs(line.timeMs)}"
                                }
                            ) {
                                onInteraction?.invoke()
                                if (isSelectionMode && onToggleSelectLine != null) {
                                    onToggleSelectLine(index)
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isUserBrowsing = false
                                    seekVersion++
                                    onSeek(
                                        LyricsTimingMath.seekPositionForLyricLineMs(
                                            line.timeMs,
                                            lyricsDisplayConfig.offsetMs
                                        )
                                    )
                                }
                            }
                            .padding(
                                vertical = when {
                                    isClassicStyle && useExpandedTypography -> 6.dp
                                    useExpandedTypography -> 7.dp
                                    else -> 4.dp
                                },
                                horizontal = horizontalLinePadding
                            ),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val baseStyle = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = poppinsFamily,
                                fontWeight = when {
                                    isClassicStyle && (isCurrent || isSelected) -> FontWeight.Bold
                                    isCurrent || isSelected -> FontWeight.SemiBold
                                    else -> FontWeight.Medium
                                },
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                letterSpacing = if (isClassicStyle) (-0.1).sp else (-0.25).sp
                            )
                            val inactiveColor = when {
                                isSelected -> resolvedAccent
                                isClassicStyle && distanceFromCurrent < 0 -> ClassicPastLineColor
                                isClassicStyle -> ClassicUpcomingLineColor
                                else -> AppleMusicInactiveLineColor
                            }
                            val romanizedLine = remember(
                                line.text,
                                lyricsDisplayConfig.romanizationEnabled,
                                lyricsDisplayConfig.romanizationLanguages
                            ) {
                                com.example.ecodot.util.LyricsTransliterator.romanizeOrNull(
                                    line.text,
                                    enabled = lyricsDisplayConfig.romanizationEnabled,
                                    allowedLanguages = lyricsDisplayConfig.romanizationLanguages
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                if (isCurrent && !isSelected) {
                                    LetterSyncedActiveLyricText(
                                        line = line,
                                        nextLineTimeMs = nextLineTimeMs,
                                        readPosition = readEffectivePosition,
                                        isPlaying = isPlaying,
                                        accentColor = resolvedAccent,
                                        style = baseStyle,
                                        inactiveAlpha = if (isClassicStyle) 0.56f else 0.44f,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    Text(
                                        text = line.text,
                                        style = baseStyle,
                                        color = inactiveColor,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Start
                                    )
                                }
                                if (romanizedLine != null) {
                                    Spacer(modifier = Modifier.height(if (useExpandedTypography) 3.dp else 2.dp))
                                    Text(
                                        text = romanizedLine,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = InterFontFamily,
                                            fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal,
                                            fontSize = if (useExpandedTypography) 14.sp else 12.sp,
                                            lineHeight = if (useExpandedTypography) 18.sp else 16.sp
                                        ),
                                        color = when {
                                            isSelected -> resolvedAccent.copy(alpha = 0.85f)
                                            isCurrent -> Color.White.copy(alpha = 0.70f)
                                            else -> inactiveColor.copy(alpha = 0.78f)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Start
                                    )
                                }
                                if (showInterludeDots && gapStartMs < nextLineTimeMs - 1_200L) {
                                    InstrumentalInterludeDots(
                                        gapStartMs = gapStartMs,
                                        gapEndMs = nextLineTimeMs,
                                        readPosition = readEffectivePosition,
                                        isPlaying = isPlaying
                                    )
                                }
                            }
                            AnimatedVisibility(
                                visible = isActivelyScrolling && !isSelectionMode,
                                enter = fadeIn(tween(150)),
                                exit = fadeOut(tween(180))
                            ) {
                                Text(
                                    text = LyricSeekFormatter.formatTimestampMs(line.timeMs),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = InterFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = if (isCurrent) resolvedAccent else Color.White.copy(alpha = 0.45f),
                                    modifier = Modifier.padding(start = 10.dp)
                                )
                            }
                            if (isSelectionMode && isSelected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(resolvedAccent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        SimpIcons.Check,
                                        contentDescription = null,
                                        tint = tokens.onAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (showAttributionFooter) {
                    item(key = "lyrics_attribution_footer") {
                        val wordSyncedNow = isWordSynced || syncedLyrics.any { it.words.isNotEmpty() }
                        LyricsAttributionFooter(
                            synced = true,
                            providerName = providerName,
                            isWordSynced = wordSyncedNow
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showJumpToCurrentPill,
                enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (isFullScreen) 18.dp else 10.dp)
            ) {
                LiquidGlassCapsule(
                    backdrop = backdrop,
                    surfaceAlpha = 0.18f,
                    blurDp = 12.dp,
                    keepMatteWhenGlassOff = true,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    onClick = {
                        onInteraction?.invoke()
                        if (currentLineIndex >= 0) {
                            isUserBrowsing = false
                            seekVersion++
                        }
                    }
                ) {
                    Text(
                        text = "Sync to current",
                        fontFamily = InterFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
            }
        }
    }
}

/**
 * Isolated frame-driven letter-by-letter karaoke highlight synced to playback position,
 * enhanced word timings (when available), beat transient pulse, and audio energy.
 */
@Composable
fun LetterSyncedActiveLyricText(
    line: LyricLine,
    nextLineTimeMs: Long?,
    readPosition: () -> Long,
    isPlaying: Boolean,
    accentColor: Color,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
    overflow: androidx.compose.ui.text.style.TextOverflow = androidx.compose.ui.text.style.TextOverflow.Clip,
    inactiveAlpha: Float = 0.44f
) {
    var framePosMs by remember(line) { mutableLongStateOf(readPosition()) }
    var liveBeat by remember { mutableFloatStateOf(0f) }
    var liveEnergy by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(line, isPlaying) {
        framePosMs = readPosition()
        liveBeat = if (isPlaying) PlaybackAudioTelemetry.beatPulse else 0f
        liveEnergy = if (isPlaying) PlaybackAudioTelemetry.rmsLevel else 0f
        if (!isPlaying) return@LaunchedEffect

        while (true) {
            withFrameNanos {
                framePosMs = readPosition()
                liveBeat = liveBeat * 0.72f + PlaybackAudioTelemetry.beatPulse * 0.28f
                liveEnergy = liveEnergy * 0.80f + PlaybackAudioTelemetry.rmsLevel * 0.20f
            }
        }
    }

    val cursor = remember(line, framePosMs, nextLineTimeMs, liveBeat, liveEnergy) {
        LyricSeekFormatter.computeLetterRevealCursor(
            line = line,
            positionMs = framePosMs,
            nextLineTimeMs = nextLineTimeMs,
            beatPulse = liveBeat,
            rmsEnergy = liveEnergy
        )
    }
    val progressFraction = (cursor / line.text.length.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val shapedStyle = remember(style) {
        style.copy(fontWeight = FontWeight.SemiBold)
    }

    if (maxLines == 1) {
        // Single-line compact marquee strip: paint unbroken HarfBuzz paragraph with sweeping gradient shader
        var stripLayoutWidth by remember(line) { mutableFloatStateOf(0f) }
        val litTint = lerp(Color.White, accentColor, (0.14f + liveBeat * 0.16f).coerceIn(0f, 0.35f))
        val unlitTint = Color.White.copy(alpha = inactiveAlpha)
        val sweepBrush = remember(stripLayoutWidth, progressFraction, litTint, unlitTint) {
            val w = stripLayoutWidth.coerceAtLeast(1f)
            val sweepX = (w * progressFraction).coerceIn(0f, w)
            val feather = (w * 0.12f).coerceIn(18f, 64f)
            when {
                progressFraction >= 0.995f -> Brush.horizontalGradient(listOf(Color.White, Color.White))
                progressFraction <= 0.005f -> Brush.horizontalGradient(listOf(unlitTint, unlitTint))
                else -> {
                    val stopMid = ((sweepX - feather * 0.5f) / w).coerceIn(0.001f, 0.997f)
                    val stopEnd = ((sweepX + feather * 0.5f) / w).coerceIn(stopMid + 0.001f, 0.999f)
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0f to Color.White,
                            stopMid to litTint,
                            stopEnd to unlitTint,
                            1f to unlitTint
                        ),
                        startX = 0f,
                        endX = w
                    )
                }
            }
        }
        Text(
            text = line.text,
            style = shapedStyle.copy(brush = sweepBrush),
            textAlign = textAlign,
            maxLines = 1,
            overflow = overflow,
            onTextLayout = { layout -> stripLayoutWidth = layout.size.width.toFloat() },
            modifier = modifier.graphicsLayer {
                val beatScale = 1f + (liveBeat * 0.012f + liveEnergy * 0.006f)
                scaleX = beatScale
                scaleY = beatScale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
        )
        return
    }

    // Multi-line unbroken shaping + per-visual-line Offscreen DstIn/DstOut mask sweep (zero broken Indic matras)
    var multiLineLayout by remember(line) { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }

    Box(
        modifier = modifier.graphicsLayer {
            val beatScale = 1f + (liveBeat * 0.014f + liveEnergy * 0.008f)
            scaleX = beatScale
            scaleY = beatScale
            transformOrigin = TransformOrigin(0f, 0.5f)
        }
    ) {
        Text(
            text = line.text,
            style = shapedStyle,
            color = Color.White.copy(alpha = inactiveAlpha),
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { multiLineLayout = it },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = line.text,
            style = shapedStyle.copy(
                shadow = androidx.compose.ui.graphics.Shadow(
                    color = lerp(Color.White, accentColor, 0.35f).copy(
                        alpha = (0.24f + liveBeat * 0.32f).coerceIn(0.18f, 0.58f)
                    ),
                    offset = Offset.Zero,
                    blurRadius = 10f
                )
            ),
            color = Color.White,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    val layout = multiLineLayout ?: return@drawWithContent
                    val lineCount = layout.lineCount
                    if (lineCount <= 0) return@drawWithContent

                    var totalWidth = 0f
                    for (i in 0 until lineCount) {
                        totalWidth += (layout.getLineRight(i) - layout.getLineLeft(i)).coerceAtLeast(1f)
                    }
                    val targetPx = totalWidth * progressFraction
                    val featherPx = 22.dp.toPx()
                    var consumed = 0f

                    for (i in 0 until lineCount) {
                        val rowTop = if (i == 0) 0f else (layout.getLineTop(i) + layout.getLineBottom(i - 1)) * 0.5f
                        val rowBottom = if (i == lineCount - 1) size.height else (layout.getLineBottom(i) + layout.getLineTop(i + 1)) * 0.5f
                        val rowHeight = (rowBottom - rowTop).coerceAtLeast(1f)
                        val lineLeft = layout.getLineLeft(i)
                        val lineRight = layout.getLineRight(i)
                        val lw = (lineRight - lineLeft).coerceAtLeast(1f)

                        when {
                            targetPx <= consumed -> {
                                drawRect(
                                    color = Color.Black,
                                    topLeft = Offset(0f, rowTop),
                                    size = Size(size.width, rowHeight),
                                    blendMode = BlendMode.DstOut
                                )
                            }
                            targetPx < consumed + lw -> {
                                val sweepX = lineLeft + (targetPx - consumed)
                                val gradStart = (sweepX - featherPx * 0.45f).coerceAtLeast(0f)
                                val gradEnd = (sweepX + featherPx * 0.55f).coerceAtMost(size.width)
                                val w = size.width.coerceAtLeast(1f)
                                val s1 = (gradStart / w).coerceIn(0f, 0.997f)
                                val s2 = (gradEnd / w).coerceIn(s1 + 0.001f, 0.999f)
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colorStops = arrayOf(
                                            0f to Color.Black,
                                            s1 to Color.Black,
                                            s2 to Color.Transparent,
                                            1f to Color.Transparent
                                        ),
                                        startX = 0f,
                                        endX = w
                                    ),
                                    topLeft = Offset(0f, rowTop),
                                    size = Size(w, rowHeight),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                            else -> Unit
                        }
                        consumed += lw
                    }
                }
        )
    }
}

@Composable
private fun LyricsAttributionFooter(
    synced: Boolean,
    providerName: String? = null,
    isWordSynced: Boolean = false
) {
    val label = providerName?.takeIf { it.isNotBlank() } ?: "LyricsPlus & LRCLIB"
    val activeStyleLabel = LocalLyricsDisplayConfig.current.style.label
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = when {
                synced && isWordSynced -> "Word & beat synced · Tap any line to seek"
                synced -> "Line synced · Tap any line to seek"
                else -> "Unsynced lyrics"
            },
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = InterFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = Color.White.copy(alpha = 0.50f),
            textAlign = TextAlign.Start
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = "$label · $activeStyleLabel style",
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = InterFontFamily,
                fontSize = 11.sp
            ),
            color = Color.White.copy(alpha = 0.34f),
            textAlign = TextAlign.Start
        )
    }
}

/**
 * SimpMusic Audio Waveform Seekbar matching Image 2:
 * Dynamic vertical rounded bars with glowing thumb, real-time scrubbing, and crisp responsive feedback.
 */
@Composable
fun AudioWaveformSeekBar(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    barCount: Int = 48,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.28f),
    seed: Int = 42
) {
    val barHeights = remember(seed, barCount) {
        val random = kotlin.random.Random(seed)
        FloatArray(barCount) { i ->
            val pos = i.toFloat() / barCount
            val envelope = kotlin.math.sin(pos * kotlin.math.PI.toFloat()).coerceIn(0.35f, 1.0f)
            val noise = (0.35f + random.nextFloat() * 0.65f)
            (envelope * noise).coerceIn(0.20f, 1.0f)
        }
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    val displayProgress = if (isDragging) dragProgress else progress

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val newProgress = (offset.x / size.width).coerceIn(0f, 1f)
                    onSeek(newProgress)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragProgress = (offset.x / size.width).coerceIn(0f, 1f)
                        onSeek(dragProgress)
                    },
                    onDragEnd = {
                        isDragging = false
                        onSeek(dragProgress)
                    },
                    onDragCancel = {
                        isDragging = false
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragProgress = (change.position.x / size.width).coerceIn(0f, 1f)
                        onSeek(dragProgress)
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
            val totalBars = barHeights.size
            val barSpacingPx = 3.dp.toPx()
            val totalSpacing = barSpacingPx * (totalBars - 1)
            val barWidthPx = ((size.width - totalSpacing) / totalBars).coerceAtLeast(2.dp.toPx())

            for (i in 0 until totalBars) {
                val x = i * (barWidthPx + barSpacingPx) + barWidthPx / 2f
                val barFraction = i.toFloat() / (totalBars - 1)
                val barH = (barHeights[i] * size.height * 0.85f).coerceAtLeast(4.dp.toPx())
                val topY = (size.height - barH) / 2f
                val bottomY = topY + barH

                val isPlayed = barFraction <= displayProgress
                val color = if (isPlayed) activeColor else inactiveColor

                drawLine(
                    color = color,
                    start = Offset(x, topY),
                    end = Offset(x, bottomY),
                    strokeWidth = barWidthPx,
                    cap = StrokeCap.Round
                )
            }

            // Draw glowing thumb at the current playhead
            val thumbXPx = (displayProgress * size.width).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx())
            val thumbYPx = size.height / 2f

            // Outer soft glow halo
            drawCircle(
                color = Color.White.copy(alpha = 0.28f),
                radius = 14.dp.toPx(),
                center = Offset(thumbXPx, thumbYPx)
            )
            // Inner crisp white core
            drawCircle(
                color = Color.White,
                radius = 6.5.dp.toPx(),
                center = Offset(thumbXPx, thumbYPx)
            )
        }
    }
}

/**
 * Fullscreen lyrics content matching SimpMusic:
 * - Animated ambient gradient background mesh based on track dominant color
 * - Apple Music header (45dp artwork + marquee title & artist + like button + share + close)
 * - Apple Music lyrics list (depth-of-field blur, bold white active, grey inactive, tap to seek)
 * - Auto-centering smoothly follows active line
 * - Audio Waveform progress seekbar with glowing thumb and elapsed & remaining timestamps (Image 2 exact)
 * - Transport controls (Share, Previous, 56dp Play/Pause Circle, Next, More options) with auto-hide
 *   after 8s of inactivity and waking on scroll or touch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenLyricsView(
    viewModel: MusicViewModel,
    currentTrack: Track?,
    dominantColor: Color,
    syncedLyrics: List<LyricLine>,
    plainLyrics: String?,
    isLyricsLoading: Boolean,
    currentPosition: Long,
    onClose: () -> Unit,
    positionProvider: (() -> Long)? = null
) {
    val accentColor by viewModel.accentColor.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val duration by viewModel.duration.collectAsState()
    val shuffleMode by viewModel.shuffleMode.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val isLiked by viewModel.isCurrentTrackLiked.collectAsState()
    val isCrossfading by viewModel.isCrossfading.collectAsState()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val tokens = LocalEcoDotThemeTokens.current
    val resolvedAccent = tokens.accent

    val lyricsDisplayConfig = LocalLyricsDisplayConfig.current
    val resolvedLyricsMeta by viewModel.lyrics.collectAsState()
    val playbackSpeed by viewModel.playbackSpeed.collectAsState()
    val playbackPitch by viewModel.playbackPitch.collectAsState()
    var showShareSheet by remember { mutableStateOf(false) }
    var showTrackOptions by remember { mutableStateOf(false) }
    var showSpeedPitchSheet by remember { mutableStateOf(false) }

    // Auto-hide controls state: 8 seconds timer
    var showControlButtons by rememberSaveable { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(showControlButtons, interactionTick) {
        if (showControlButtons) {
            delay(CLUSTER_AUTO_HIDE_MS)
            showControlButtons = false
        }
    }

    // Scroll waking controls
    val scrollWakesControls = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y != 0f) {
                    showControlButtons = true
                    interactionTick++
                }
                return Offset.Zero
            }
        }
    }

    val listState = rememberLazyListState()
    val currentPositionState = rememberUpdatedState(currentPosition)
    val readPosition: () -> Long = positionProvider ?: { currentPositionState.value }

    // Effective ambient color: ensure songs with dark covers still get a rich ambient hue
    val effectiveBgColor = remember(dominantColor, accentColor) {
        val lum = 0.2126f * dominantColor.red + 0.7152f * dominantColor.green + 0.0722f * dominantColor.blue
        if (lum < 0.12f) {
            if (accentColor != Color.Unspecified && accentColor != Color.Transparent) {
                accentColor.copy(alpha = 0.75f)
            } else {
                Color(0xFF332244)
            }
        } else {
            dominantColor
        }
    }

    val glassEnabled = LocalLiquidGlassEnabled.current
    val lyricsLayer = rememberLayerBackdrop()
    val lyricsBackdrop = if (glassEnabled) lyricsLayer else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        val windowInfo = LocalWindowInfo.current
        val isCompactHeight = windowInfo.isCompactHeight

        // Animated artwork + beat reactive ambient mesh background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (glassEnabled) Modifier.layerBackdrop(lyricsLayer) else Modifier)
        ) {
            AnimatedLyricsGradientBackground(
                color = effectiveBgColor,
                warmColor = tokens.warmGradient,
                artUrl = currentTrack?.albumArtUri,
                isPlaying = isPlaying
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxHeight()
                .widthIn(max = 780.dp)
                .fillMaxWidth()
                .displayCutoutPadding()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // ── Top Header (Apple Music style) ─────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = if (isCompactHeight) 6.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Song Poster (Small 45dp)
                currentTrack?.let { track ->
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(track.albumArtUri)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(45.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Song Title & Artist marquee
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentTrack?.title.orEmpty(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = poppinsFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        ),
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                animationMode = MarqueeAnimationMode.Immediately
                            )
                            .focusable()
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = currentTrack?.artist.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 12.sp
                        ),
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        modifier = Modifier
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                animationMode = MarqueeAnimationMode.Immediately
                            )
                            .focusable()
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Close button (downward chevron)
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = SimpIcons.KeyboardArrowDown,
                        contentDescription = "Close",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // Center Lyrics Body (shared with inline Apple Music / Classic Lyrics)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .nestedScroll(scrollWakesControls)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) {
                        showControlButtons = !showControlButtons
                        interactionTick++
                    }
            ) {
                LyricsPanel(
                    syncedLyrics = syncedLyrics,
                    currentPosition = currentPosition,
                    plainLyrics = plainLyrics,
                    isLyricsLoading = isLyricsLoading,
                    onSeek = { viewModel.seekTo(it) },
                    isFullScreen = true,
                    backgroundColor = Color.Transparent,
                    accentColor = resolvedAccent,
                    positionProvider = readPosition,
                    useExpandedTypography = true,
                    showAttributionFooter = true,
                    isSelectionMode = false,
                    selectedLines = emptySet(),
                    onToggleSelectLine = {},
                    onInteraction = {
                        interactionTick++
                        showControlButtons = true
                    },
                    verticalContentPadding = if (isCompactHeight) {
                        PaddingValues(top = 44.dp, bottom = 72.dp)
                    } else {
                        PaddingValues(top = 72.dp, bottom = 180.dp)
                    },
                    horizontalLinePadding = 28.dp,
                    listState = listState,
                    isPlaying = isPlaying,
                    backdrop = lyricsBackdrop,
                    providerName = resolvedLyricsMeta?.providerName,
                    isWordSynced = resolvedLyricsMeta?.isWordSynced == true
                )
            }

            // ── Bottom Section: Sleek Seekbar & Auto-Hiding Controls ───────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) {
                        showControlButtons = true
                        interactionTick++
                    }
                    .padding(bottom = if (isCompactHeight) 4.dp else 12.dp)
            ) {
                // SimpMusic Audio Waveform Seekbar with Rainbow Crossfade Glow
                val (waveActiveColor, lyricsShimmerSweep) = rememberCrossfadeVisuals(isCrossfading)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                ) {
                    val liveProgress by remember(duration, readPosition) {
                        derivedStateOf {
                            if (duration > 0L) (readPosition().toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
                        }
                    }
                    AudioWaveformSeekBar(
                        progress = liveProgress,
                        onSeek = { fraction ->
                            interactionTick++
                            showControlButtons = true
                            viewModel.seekTo((fraction * duration).toLong())
                        },
                        activeColor = waveActiveColor,
                        seed = currentTrack?.id?.hashCode() ?: 42,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Time labels: Left elapsed ("02:03"), Center "Crossfading" shimmer, Right duration ("04:02")
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val elapsedSec by remember(readPosition) {
                            derivedStateOf { (readPosition().coerceAtLeast(0L) / 1000L) * 1000L }
                        }
                        Text(
                            text = viewModel.formatDuration(elapsedSec),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp
                            ),
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Text(
                            text = viewModel.formatDuration(duration),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp
                            ),
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                    CrossfadingShimmerLabel(
                        isCrossfading = isCrossfading,
                        shimmerSweep = lyricsShimmerSweep,
                        fontSize = 12.sp
                    )
                }

                // Transport controls row: Share, Prev, 56dp Play/Pause Circle, Next, More (Image 2 exact)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(
                            top = if (isCompactHeight) 4.dp else 10.dp,
                            bottom = if (isCompactHeight) 8.dp else 20.dp
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Far Left: Share button opens SimpMusic/Spotify ShareLyricsSheet
                    IconButton(
                        onClick = {
                            interactionTick++
                            showShareSheet = true
                        },
                        modifier = Modifier.size(if (isCompactHeight) 38.dp else 44.dp)
                    ) {
                        Icon(
                            imageVector = SimpIcons.Share,
                            contentDescription = "Share",
                            tint = if (showShareSheet) resolvedAccent else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(if (isCompactHeight) 22.dp else 24.dp)
                        )
                    }

                    val sideCircle = if (isCompactHeight) 44.dp else 50.dp
                    val centerCircle = if (isCompactHeight) 56.dp else 66.dp

                    LiquidGlassPlaybackButton(
                        icon = SimpIcons.SkipPrevious,
                        contentDescription = "Previous",
                        backdrop = lyricsBackdrop,
                        size = sideCircle,
                        iconSize = if (isCompactHeight) 22.dp else 26.dp,
                        onClick = { viewModel.skipPrevious() }
                    )

                    LiquidGlassPlaybackButton(
                        icon = if (isPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        backdrop = lyricsBackdrop,
                        size = centerCircle,
                        iconSize = if (isCompactHeight) 26.dp else 30.dp,
                        iconOffsetX = if (!isPlaying) 1.dp else 0.dp,
                        onClick = { viewModel.togglePlayback() }
                    )

                    LiquidGlassPlaybackButton(
                        icon = SimpIcons.SkipNext,
                        contentDescription = "Next",
                        backdrop = lyricsBackdrop,
                        size = sideCircle,
                        iconSize = if (isCompactHeight) 22.dp else 26.dp,
                        onClick = { viewModel.skipNext() }
                    )

                    // Far Right: More options 3-dots button (Image 2 exact)
                    IconButton(
                        onClick = { showTrackOptions = true },
                        modifier = Modifier.size(if (isCompactHeight) 38.dp else 44.dp)
                    ) {
                        Icon(
                            imageVector = SimpIcons.MoreVert,
                            contentDescription = "More",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(if (isCompactHeight) 22.dp else 26.dp)
                        )
                    }
                }
            }
        }

        if (showShareSheet && currentTrack != null) {
            val activeIdx = remember(syncedLyrics, showShareSheet, lyricsDisplayConfig.offsetMs) {
                val curPos = LyricsTimingMath.effectiveLyricsPositionMs(
                    readPosition(),
                    lyricsDisplayConfig.offsetMs
                )
                syncedLyrics.indexOfLast { it.timeMs <= curPos + 150L }.coerceAtLeast(0)
            }
            ShareStoryCardBottomSheet(
                track = currentTrack,
                syncedLyrics = syncedLyrics,
                plainLyrics = plainLyrics,
                activeLineIndex = activeIdx,
                dominantColor = effectiveBgColor,
                accentColor = resolvedAccent,
                onDismiss = { showShareSheet = false }
            )
        }

        // Track Options Bottom Sheet
        if (showTrackOptions && currentTrack != null) {
            val isInQueue = viewModel.playbackQueue.collectAsState().value.any { it.id == currentTrack.id }
            val downloadedTrackIds by viewModel.downloadedTrackIds.collectAsState()
            val downloadProgressMap by viewModel.downloadProgress.collectAsState()
            TrackOptionsBottomSheet(
                track = currentTrack,
                onDismiss = { showTrackOptions = false },
                onPlayNext = {
                    viewModel.playNext(currentTrack)
                    showTrackOptions = false
                },
                onAddToQueue = {
                    viewModel.addToQueue(currentTrack)
                    showTrackOptions = false
                },
                onRemoveFromQueue = if (isInQueue) {
                    {
                        viewModel.removeTrackFromQueue(currentTrack)
                        showTrackOptions = false
                    }
                } else null,
                onGoToAlbum = {
                    showTrackOptions = false
                },
                onGoToArtist = {
                    showTrackOptions = false
                },
                isDownloaded = currentTrack.id in downloadedTrackIds,
                downloadProgress = downloadProgressMap[currentTrack.id],
                onDownload = {
                    viewModel.downloadTrack(currentTrack)
                    showTrackOptions = false
                },
                onDeleteDownload = {
                    viewModel.deleteDownload(currentTrack)
                    showTrackOptions = false
                },
                playbackSpeed = playbackSpeed,
                playbackPitch = playbackPitch,
                onSpeedPitchClick = {
                    showTrackOptions = false
                    showSpeedPitchSheet = true
                },
                onLikeToggle = {
                    viewModel.toggleTrackLike(currentTrack)
                },
                isLiked = isLiked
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
    }
}
