package com.example.ecodot.ui.components.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.remote.YouTubeParser
import com.example.ecodot.ui.components.FoldPosture
import com.example.ecodot.ui.components.LocalLiquidGlassEnabled
import com.example.ecodot.ui.components.LocalWindowInfo
import com.example.ecodot.ui.components.PlayerLayoutMode
import com.example.ecodot.ui.components.ecoMarquee
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.LyricLine
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

internal val CubeInkOnBackdrop = Color(0xFFF6F4F0)
internal val CubeInkMuted = Color(0xFFC8C5BF)
internal val CubePlaySurface = Color(0xFFF4F2EE)
internal val CubePlayInk = Color(0xFF141414)

private val ExpressiveMorphEasing = CubicBezierEasing(0.38f, 0.0f, 0.22f, 1.0f)

/**
 * Pure geometry math for Material Cube's morphing Material 3 Expressive artwork silhouettes
 * and concentric orbital progress seek ring.
 */
object MaterialCubeMath {
    const val SCALLOP_LOBES = 8
    const val SCALLOP_AMPLITUDE = 0.064f

    data class ExpressiveShapeSpec(val lobes: Int, val amplitude: Float)

    val EXPRESSIVE_SHAPES: List<ExpressiveShapeSpec> = listOf(
        ExpressiveShapeSpec(lobes = 8, amplitude = 0.068f),
        ExpressiveShapeSpec(lobes = 4, amplitude = 0.088f),
        ExpressiveShapeSpec(lobes = 12, amplitude = 0.044f),
        ExpressiveShapeSpec(lobes = 6, amplitude = 0.076f)
    )

    fun scallopRadiusAt(
        baseRadius: Float,
        progress01: Float,
        amplitude: Float = SCALLOP_AMPLITUDE,
        lobes: Int = SCALLOP_LOBES
    ): Float {
        val theta = -PI / 2.0 + progress01 * 2.0 * PI
        return (baseRadius * (1.0 + amplitude * cos(lobes * (theta + PI / 2.0)))).toFloat()
    }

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

    fun expressiveRadiusAt(
        baseRadius: Float,
        progress01: Float,
        morphPhase: Float,
        rotationRad: Float = 0f
    ): Float {
        val count = EXPRESSIVE_SHAPES.size
        val wrapped = ((morphPhase % count) + count) % count
        val idxA = floor(wrapped).toInt().coerceIn(0, count - 1)
        val idxB = (idxA + 1) % count
        val rawT = (wrapped - idxA).coerceIn(0f, 1f)
        val t = rawT * rawT * (3f - 2f * rawT)

        val shapeA = EXPRESSIVE_SHAPES[idxA]
        val shapeB = EXPRESSIVE_SHAPES[idxB]
        val relAngle = progress01 * 2.0 * PI - rotationRad.toDouble()
        val rA = 1.0 + shapeA.amplitude * cos(shapeA.lobes * relAngle)
        val rB = 1.0 + shapeB.amplitude * cos(shapeB.lobes * relAngle)
        return (baseRadius * (rA + (rB - rA) * t)).toFloat()
    }

    fun expressivePointAt(
        cx: Float,
        cy: Float,
        baseRadius: Float,
        progress01: Float,
        morphPhase: Float,
        rotationRad: Float = 0f
    ): Pair<Float, Float> {
        val theta = -PI / 2.0 + progress01 * 2.0 * PI
        val r = expressiveRadiusAt(baseRadius, progress01, morphPhase, rotationRad)
        return (cx + (r * cos(theta)).toFloat()) to (cy + (r * sin(theta)).toFloat())
    }

    fun touchOffsetToProgress01(dx: Float, dy: Float): Float {
        var angle = atan2(dy.toDouble(), dx.toDouble()) + PI / 2.0
        if (angle < 0.0) angle += 2.0 * PI
        return (angle / (2.0 * PI)).toFloat().coerceIn(0f, 1f)
    }

    fun isTouchOnScallopRing(
        dx: Float,
        dy: Float,
        ringBaseRadius: Float,
        hitSlopPx: Float,
        morphPhase: Float = 0f,
        rotationRad: Float = 0f
    ): Boolean {
        val distance = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val progress = touchOffsetToProgress01(dx, dy)
        val expectedRadius = expressiveRadiusAt(ringBaseRadius, progress, morphPhase, rotationRad)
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

    fun buildExpressivePath(
        cx: Float,
        cy: Float,
        baseRadius: Float,
        morphPhase: Float,
        rotationRad: Float = 0f,
        progressLimit: Float = 1f,
        steps: Int = 180
    ): Path {
        val path = Path()
        val clampedLimit = progressLimit.coerceIn(0f, 1f)
        if (clampedLimit <= 0f) return path
        val isClosed = clampedLimit >= 0.9999f
        val count = if (isClosed) steps else maxOf(2, (steps * clampedLimit).toInt())
        for (i in 0..count) {
            val t = if (isClosed && i == count) 0f else (i.toFloat() / count.toFloat()) * clampedLimit
            val (px, py) = expressivePointAt(cx, cy, baseRadius, t, morphPhase, rotationRad)
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        if (isClosed) path.close()
        return path
    }
}

internal class ExpressiveCubeShape(
    private val morphPhase: Float,
    private val rotationRad: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseRadius = (minOf(size.width, size.height) / 2f) / 1.095f
        return Outline.Generic(
            MaterialCubeMath.buildExpressivePath(
                cx = cx,
                cy = cy,
                baseRadius = baseRadius,
                morphPhase = morphPhase,
                rotationRad = rotationRad,
                progressLimit = 1f,
                steps = 160
            )
        )
    }
}

/**
 * Refined, whisper-soft Liquid Glass lens used strictly for Material Cube's header circles
 * (`<` Back and `♡` Like), avoiding heavy harsh white outlines.
 */
@Composable
internal fun Modifier.cubeSoftGlassLens(
    backdrop: Backdrop?,
    shape: Shape = CircleShape,
    surfaceAlpha: Float = 0.11f,
    blurDp: Dp = 18.dp,
    highlightAlpha: Float = 0.36f
): Modifier {
    val glassEnabled = LocalLiquidGlassEnabled.current
    return if (glassEnabled && backdrop != null) {
        this
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                highlight = {
                    Highlight(
                        style = HighlightStyle.Default(angle = 45f, falloff = 1.25f),
                        width = 0.75.dp,
                        alpha = highlightAlpha
                    )
                },
                effects = {
                    vibrancy()
                    blur(blurDp.toPx())
                    if (size.minDimension > 4f) {
                        lens(
                            refractionHeight = (size.minDimension * 0.18f).coerceAtMost(10.dp.toPx()),
                            refractionAmount = (size.minDimension * 0.34f).coerceAtMost(16.dp.toPx()),
                            depthEffect = true
                        )
                    }
                },
                onDrawSurface = {
                    drawRect(color = Color.White.copy(alpha = surfaceAlpha))
                }
            )
            .border(
                width = 0.6.dp,
                color = Color.White.copy(alpha = 0.14f),
                shape = shape
            )
    } else {
        this
            .clip(shape)
            .background(Color.White.copy(alpha = surfaceAlpha.coerceAtLeast(0.10f)), shape)
    }
}

internal fun Context.findCubeActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Shared live blurred album-art & looping ambient bokeh canvas backdrop for Material Cube
 * and its dedicated Material 3 Expressive Full-Screen Lyrics view.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun MaterialCubeAmbientCanvasBackdrop(
    track: Track,
    dominantColor: Color,
    accentColor: Color,
    isPlaying: Boolean,
    isTrackAVideo: Boolean,
    controller: MediaController?,
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0.56f,
    renderLiveVideoCanvas: Boolean = false
) {
    val context = LocalContext.current
    val baseDominant = if (dominantColor == Color.Black || dominantColor == Color.Unspecified) {
        Color(0xFF3E3558)
    } else {
        dominantColor
    }
    val baseAccent = if (accentColor == Color.Black || accentColor == Color.Unspecified) {
        lerp(baseDominant, Color(0xFFB39DDB), 0.45f)
    } else {
        accentColor
    }
    val warmPartner = remember(baseDominant, baseAccent) {
        lerp(baseDominant, Color(0xFF281E30), 0.35f)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "cubeCanvasLoop")
    val driftPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cubeDriftPhase"
    )
    val breatheScale by infiniteTransition.animateFloat(
        initialValue = 1.14f,
        targetValue = 1.26f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9_500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cubeBreatheScale"
    )

    val artUrl = remember(track.id, track.albumArtUri, isTrackAVideo) {
        YouTubeParser.getHighResUrl(track.albumArtUri, isWide = isTrackAVideo) ?: track.albumArtUri
    }
    val baseCanvasColor = remember(baseDominant) {
        lerp(baseDominant, Color(0xFF0A0A0E), 0.68f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseCanvasColor)
    ) {
        if (!artUrl.isNullOrBlank()) {
            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur(48.dp)
            } else {
                Modifier
            }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(artUrl)
                    .size(280, 280)
                    .crossfade(700)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = if (isPlaying) breatheScale else 1.16f
                        scaleX = s
                        scaleY = s
                        translationX = if (isPlaying) sin(driftPhase) * 26f else 0f
                        translationY = if (isPlaying) cos(driftPhase * 0.8f) * 20f else 0f
                        alpha = 0.82f
                    }
                    .then(blurModifier)
            )
        }

        if (renderLiveVideoCanvas && isTrackAVideo && controller != null) {
            val videoBlurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur(30.dp)
            } else {
                Modifier
            }
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        keepScreenOn = false
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        player = controller
                    }
                },
                update = { view ->
                    if (view.player !== controller) view.player = controller
                },
                onRelease = { view -> view.player = null },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = 1.16f; scaleY = 1.16f; alpha = 0.65f }
                    .then(videoBlurMod)
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (isPlaying) 0.72f else 0.42f }
        ) {
            val w = size.width
            val h = size.height
            val orb1 = Offset(w * (0.28f + 0.24f * sin(driftPhase)), h * (0.24f + 0.14f * cos(driftPhase * 1.1f)))
            val orb2 = Offset(w * (0.74f + 0.20f * cos(driftPhase * 0.9f)), h * (0.58f + 0.20f * sin(driftPhase * 1.2f)))
            val orb3 = Offset(w * (0.48f + 0.26f * sin(driftPhase * 0.7f + 1.4f)), h * (0.82f + 0.12f * cos(driftPhase * 1.3f)))
            val r1 = maxOf(w, h) * 0.56f
            val r2 = maxOf(w, h) * 0.50f
            val r3 = maxOf(w, h) * 0.48f

            drawCircle(
                brush = Brush.radialGradient(listOf(baseDominant.copy(alpha = 0.55f), Color.Transparent), orb1, r1),
                radius = r1,
                center = orb1
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(baseAccent.copy(alpha = 0.44f), Color.Transparent), orb2, r2),
                radius = r2,
                center = orb2
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(warmPartner.copy(alpha = 0.48f), Color.Transparent), orb3, r3),
                radius = r3,
                center = orb3
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to baseCanvasColor.copy(alpha = (scrimAlpha * 0.82f).coerceIn(0.28f, 0.72f)),
                        0.50f to baseCanvasColor.copy(alpha = (scrimAlpha * 0.65f).coerceIn(0.22f, 0.65f)),
                        1f to Color(0xFF07070A).copy(alpha = (scrimAlpha * 1.18f).coerceIn(0.46f, 0.84f))
                    )
                )
        )
    }
}

/**
 * Shared Google Pixel / Android 17 Material 3 Expressive wavy active seek indicator
 * (smooth animated sine wave while playing, flattening cleanly into a rounded pill when paused).
 */
@Composable
internal fun PixelWavyProgressBar(
    progress: Float,
    durationMs: Long,
    isPlaying: Boolean,
    isScrubbing: Boolean,
    onScrubStart: (Float) -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    onScrubCancel: () -> Unit,
    onTapSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = CubePlaySurface,
    trackColor: Color = Color.White.copy(alpha = 0.24f)
) {
    val infinite = rememberInfiniteTransition(label = "pixelWave")
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pixelWavePhase"
    )
    val ampFactor by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(320),
        label = "pixelWaveAmp"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0L) {
                        onTapSeek((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (durationMs > 0L) {
                            onScrubStart((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        if (durationMs > 0L) {
                            change.consume()
                            onScrubChange((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                        }
                    },
                    onDragEnd = onScrubEnd,
                    onDragCancel = onScrubCancel
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(14.dp)) {
            val midY = size.height / 2f
            val endX = (size.width * progress.coerceIn(0f, 1f)).coerceIn(0f, size.width)
            val strokeW = 3.4.dp.toPx()

            if (endX < size.width) {
                drawLine(
                    color = trackColor,
                    start = Offset(endX, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            if (endX > 2f) {
                val ampPx = 3.5.dp.toPx() * ampFactor
                val wavelengthPx = 22.dp.toPx()
                val path = Path()
                var x = 0f
                var first = true
                while (x <= endX) {
                    val y = midY + sin((x / wavelengthPx) * 2f * PI.toFloat() - wavePhase) * ampPx
                    if (first) {
                        path.moveTo(x, y)
                        first = false
                    } else {
                        path.lineTo(x, y)
                    }
                    x += 3f
                }
                drawPath(
                    path = path,
                    color = activeColor,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Iconic Pixel vertical pill scrubber thumb (widens gently when dragging)
            val thumbW = if (isScrubbing) 5.5.dp.toPx() else 4.dp.toPx()
            val thumbH = if (isScrubbing) 18.dp.toPx() else 14.dp.toPx()
            drawRoundRect(
                color = activeColor,
                topLeft = Offset((endX - thumbW / 2f).coerceIn(0f, size.width - thumbW), midY - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f)
            )
        }
    }
}

/**
 * Refined **Material Cube** player theme (Android 17 / Google Pixel Material 3 Expressive):
 * - Zero heavy bordered boxes/containers around utility actions, lyrics preview, or lyrics dock
 * - Whisper-soft optical Liquid Glass strictly on `<` Back and `♡` Like header circles
 * - Custom thick rounded Pixel Material 3 Expressive icons throughout
 * - **Audio songs:** Morphing Material 3 cookie/clover/sunburst/blossom + concentric orbital seek ring
 * - **Music videos:** Bespoke sleek rounded cinema viewport (`28.dp`, true aspect ratio) +
 *   signature Google Pixel wavy linear scrubber (never forced into a scalloped shape!)
 * - Clean borderless floating `Queue · Output · More` actions (EQ removed)
 * - Frameless editorial live 2-line lyrics opening Material Cube's cohesive M3 Expressive lyrics view.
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
    @Suppress("UNUSED_PARAMETER") onOpenEqualizer: () -> Unit = {},
    onOpenOutputSheet: () -> Unit = {},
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

    DisposableEffect(view) {
        val window = context.findCubeActivity()?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = insetsController?.isAppearanceLightStatusBars ?: false
        val prevLightNav = insetsController?.isAppearanceLightNavigationBars ?: false
        insetsController?.isAppearanceLightStatusBars = false
        insetsController?.isAppearanceLightNavigationBars = false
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

    var morphPhase by remember { mutableFloatStateOf(0f) }
    var contourRotationRad by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, isCrossfading, autoMixState.isActive, isTrackAVideo) {
        if (!isPlaying || isTrackAVideo) return@LaunchedEffect
        var lastNs = 0L
        while (isActive) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dtSec = ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val speedMul = if (isCrossfading || autoMixState.isActive) 2.4f else 1f
                    morphPhase = (morphPhase + dtSec * 0.095f * speedMul) % MaterialCubeMath.EXPRESSIVE_SHAPES.size
                    contourRotationRad = (contourRotationRad + dtSec * 0.14f * speedMul) % (2.0 * PI).toFloat()
                }
                lastNs = ns
            }
        }
    }
    LaunchedEffect(track.id) {
        morphPhase = (morphPhase + 0.55f) % MaterialCubeMath.EXPRESSIVE_SHAPES.size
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
    val activeMix = isCrossfading || (!isTrackAVideo && autoMixState.isActive)
    val resolvedAccent = if (accentColor == Color.Black || accentColor == Color.Unspecified) {
        Color(0xFFC4B5FD)
    } else {
        accentColor
    }
    val ringActiveColor by animateFloatAsState(
        targetValue = if (activeMix) 1f else 0f,
        animationSpec = tween(320),
        label = "cubeRingMixTint"
    )
    val dynamicArcColor = lerp(Color.White.copy(alpha = 0.90f), resolvedAccent, ringActiveColor * 0.65f)
    val dynamicShape = remember(morphPhase, contourRotationRad) {
        ExpressiveCubeShape(morphPhase, contourRotationRad)
    }
    val artScaleOnCrossfade by animateFloatAsState(
        targetValue = if (activeMix) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 220f),
        label = "cubeCrossfadeScale"
    )

    val lyricLinesPair = remember(syncedLyrics, plainLyrics, isLyricsLoading, displayPositionMs) {
        when {
            syncedLyrics.isNotEmpty() -> {
                var activeIdx = 0
                for (i in syncedLyrics.indices) {
                    if (syncedLyrics[i].timeMs <= displayPositionMs + 150L) activeIdx = i else break
                }
                val line1 = syncedLyrics.getOrNull(activeIdx)?.text?.trim().orEmpty()
                val line2 = syncedLyrics.getOrNull(activeIdx + 1)?.text?.trim().orEmpty()
                (line1.ifEmpty { syncedLyrics.first().text.trim() }) to line2
            }
            !plainLyrics.isNullOrBlank() -> {
                val lines = plainLyrics.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(2).toList()
                (lines.getOrNull(0).orEmpty()) to (lines.getOrNull(1).orEmpty())
            }
            isLyricsLoading -> "Loading synced lyrics…" to ""
            else -> "No lyrics available yet" to "Tap to open lyrics view"
        }
    }

    val glassEnabled = LocalLiquidGlassEnabled.current
    val cubeLayer = rememberLayerBackdrop()
    val cubeBackdrop: Backdrop? = if (glassEnabled) cubeLayer else null
    val windowInfo = LocalWindowInfo.current
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding().value

    val heartScale by animateFloatAsState(
        targetValue = if (isLiked) 1.15f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
        label = "cubeHeartScale"
    )

    val renderHeader: @Composable (Dp, Boolean) -> Unit = { topPadding, compact ->
        val headerBtnSize = if (compact) 40.dp else 46.dp
        val headerIconSize = if (compact) 20.dp else 22.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topPadding)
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
                backdrop = cubeBackdrop,
                modifier = Modifier.size(headerBtnSize),
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onBackClick()
                }
            ) {
                PixelIconChevronLeft(tint = CubeInkOnBackdrop, size = headerIconSize)
            }

            Text(
                text = if (isTrackAVideo) "Now Playing · Video" else "Current Track",
                fontFamily = poppinsFamily,
                fontSize = if (compact) 15.sp else 16.5.sp,
                fontWeight = FontWeight.Medium,
                color = CubeInkOnBackdrop.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOpenQueueSheet,
                        onLongClick = { onOpenOptionsMenu(track) }
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )

            CubeHeaderCircleButton(
                backdrop = cubeBackdrop,
                surfaceAlpha = if (isLiked) 0.18f else 0.11f,
                modifier = Modifier.size(headerBtnSize),
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onToggleLike()
                }
            ) {
                PixelIconHeart(
                    filled = isLiked,
                    tint = if (isLiked) CubePlaySurface else CubeInkOnBackdrop,
                    size = headerIconSize,
                    modifier = Modifier.graphicsLayer {
                        scaleX = heartScale
                        scaleY = heartScale
                    }
                )
            }
        }
    }

    val renderTimestampAndMixBadge: @Composable (Boolean, Boolean) -> Unit = { showTimestamp, compact ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (showTimestamp) {
                val tsSize = if (compact) 13.5.sp else 16.sp
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = formatDuration(displayPositionMs),
                        fontFamily = InterFontFamily,
                        fontSize = tsSize,
                        fontWeight = FontWeight.Medium,
                        color = CubeInkOnBackdrop,
                        letterSpacing = 0.2.sp,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "  |  ",
                        fontFamily = InterFontFamily,
                        fontSize = tsSize,
                        fontWeight = FontWeight.Light,
                        color = Color.White.copy(alpha = 0.34f)
                    )
                    Text(
                        text = if (duration > 0L) formatDuration(duration) else "00:00",
                        fontFamily = InterFontFamily,
                        fontSize = tsSize,
                        fontWeight = FontWeight.Normal,
                        color = CubeInkMuted,
                        letterSpacing = 0.2.sp,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            AnimatedVisibility(
                visible = activeMix,
                enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.88f),
                exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.88f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = if (showTimestamp) 8.dp else 0.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(resolvedAccent)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = resolveMixStatusLabel(autoMixState, isTrackAVideo),
                        fontFamily = InterFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeInkOnBackdrop
                    )
                }
            }
        }
    }

    val renderVideoScrubber: @Composable (Boolean) -> Unit = { compact ->
        Column(modifier = Modifier.fillMaxWidth()) {
            PixelWavyProgressBar(
                progress = displayProgress,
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
                        val target = (scrubFraction * duration).toLong()
                        livePositionMs = target
                        onSeekTo(target)
                    }
                    isScrubbing = false
                },
                onScrubCancel = { isScrubbing = false },
                onTapSeek = { frac ->
                    val target = (frac * duration).toLong()
                    livePositionMs = target
                    onSeekTo(target)
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(displayPositionMs),
                    fontFamily = InterFontFamily,
                    fontSize = if (compact) 10.5.sp else 11.5.sp,
                    color = CubeInkMuted,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = if (duration > 0L) formatDuration(duration) else "00:00",
                    fontFamily = InterFontFamily,
                    fontSize = if (compact) 10.5.sp else 11.5.sp,
                    color = CubeInkMuted,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }

    val renderStage: @Composable (Dp, Float, Boolean, Boolean) -> Unit = { maxAudioStageDp, maxVideoHeightDp, showVideoScrubber, compact ->
        Crossfade(
            targetState = isTrackAVideo,
            animationSpec = tween(320),
            label = "cubeStageMode"
        ) { videoActive ->
            if (videoActive) {
                // Bespoke Cinema Music Video Mode — NO cookie shape! True aspect-ratio rounded viewport + wavy scrubber
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        val vBounds = PlayerStyleMath.computeResponsiveVideoFrame(
                            maxWidthDp = maxWidth.value,
                            maxHeightDp = maxVideoHeightDp.coerceAtLeast(110f),
                            topChromeDp = 0f,
                            bottomGapDp = 0f,
                            aspectRatio = videoAspectRatio.coerceIn(0.65f, 2.0f)
                        )
                        val videoShape = RoundedCornerShape(if (compact) 20.dp else 28.dp)
                        Box(
                            modifier = Modifier
                                .size(width = vBounds.widthDp.dp, height = vBounds.heightDp.dp)
                                .shadow(
                                    elevation = 24.dp,
                                    shape = videoShape,
                                    ambientColor = Color.Black.copy(alpha = 0.40f),
                                    spotColor = Color.Black.copy(alpha = 0.55f)
                                )
                                .clip(videoShape)
                                .background(Color.Black)
                                .border(0.8.dp, Color.White.copy(alpha = 0.14f), videoShape)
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

                    if (showVideoScrubber) {
                        Spacer(modifier = Modifier.height(if (compact) 12.dp else 20.dp))
                        renderVideoScrubber(compact)
                    }
                }
            } else {
                // Audio Mode — Iconic morphing Material 3 Expressive cookie + concentric orbital seek ring
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val outerStageSize = minOf(maxWidth, maxAudioStageDp).coerceAtLeast(148.dp)
                    val ringGapDp = if (outerStageSize < 220.dp) 10.dp else 15.dp
                    val ringPaddingDp = if (outerStageSize < 220.dp) 10.dp else 14.dp
                    val artStageSize = (outerStageSize - (ringGapDp + ringPaddingDp) * 2f).coerceAtLeast(88.dp)

                    val outerSizePx = with(density) { outerStageSize.toPx() }
                    val ringBaseRadiusPx = (outerSizePx / 2f - with(density) { ringPaddingDp.toPx() }) / 1.095f
                    val hitSlopPx = with(density) { (if (outerStageSize < 220.dp) 20.dp else 26.dp).toPx() }

                    val dotRadiusDp by animateDpAsState(
                        targetValue = when {
                            isScrubbing -> if (outerStageSize < 220.dp) 8.5.dp else 10.5.dp
                            activeMix -> if (outerStageSize < 220.dp) 7.2.dp else 9.dp
                            else -> if (outerStageSize < 220.dp) 6.2.dp else 7.8.dp
                        },
                        animationSpec = spring(dampingRatio = 0.58f, stiffness = 420f),
                        label = "cubeThumbRadius"
                    )

                    val latestDuration by rememberUpdatedState(duration)
                    val latestOnSeekTo by rememberUpdatedState(onSeekTo)
                    val latestMorphPhase by rememberUpdatedState(morphPhase)
                    val latestRotation by rememberUpdatedState(contourRotationRad)
                    val latestRingBaseRadiusPx by rememberUpdatedState(ringBaseRadiusPx)
                    val latestHitSlopPx by rememberUpdatedState(hitSlopPx)

                    Box(
                        modifier = Modifier
                            .size(outerStageSize)
                            .graphicsLayer {
                                scaleX = artScaleOnCrossfade
                                scaleY = artScaleOnCrossfade
                            }
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val dx = down.position.x - cx
                                    val dy = down.position.y - cy
                                    if (!MaterialCubeMath.isTouchOnScallopRing(
                                            dx = dx,
                                            dy = dy,
                                            ringBaseRadius = latestRingBaseRadiusPx,
                                            hitSlopPx = latestHitSlopPx,
                                            morphPhase = latestMorphPhase,
                                            rotationRad = latestRotation
                                        )
                                    ) {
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
                        Box(
                            modifier = Modifier
                                .size(artStageSize)
                                .shadow(
                                    elevation = 18.dp,
                                    shape = dynamicShape,
                                    ambientColor = resolvedAccent.copy(alpha = 0.25f),
                                    spotColor = Color.Black.copy(alpha = 0.45f)
                                )
                                .clip(dynamicShape)
                                .background(Color.White.copy(alpha = 0.08f))
                        ) {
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
                                AutoMixCoverTransitionStage(
                                    autoMixState = if (page == safeIndex) autoMixState else AutoMixVisualState(),
                                    isTrackAVideo = false,
                                    isPlaying = isPlaying,
                                    accentColor = resolvedAccent,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Crossfade(
                                        targetState = pageUrl,
                                        animationSpec = tween(
                                            durationMillis = if (isCrossfading) 750 else 380,
                                            easing = ExpressiveMorphEasing
                                        ),
                                        label = "cubeArtworkCrossfade"
                                    ) { url ->
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(url)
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
                        }

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val fullRing = MaterialCubeMath.buildExpressivePath(
                                cx = cx,
                                cy = cy,
                                baseRadius = ringBaseRadiusPx,
                                morphPhase = morphPhase,
                                rotationRad = contourRotationRad,
                                progressLimit = 1f,
                                steps = 180
                            )
                            drawPath(
                                path = fullRing,
                                color = Color.White.copy(alpha = if (activeMix) 0.30f else 0.22f),
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )

                            if (displayProgress > 0.002f) {
                                val activeArc = MaterialCubeMath.buildExpressivePath(
                                    cx = cx,
                                    cy = cy,
                                    baseRadius = ringBaseRadiusPx,
                                    morphPhase = morphPhase,
                                    rotationRad = contourRotationRad,
                                    progressLimit = displayProgress,
                                    steps = 180
                                )
                                drawPath(
                                    path = activeArc,
                                    color = dynamicArcColor,
                                    style = Stroke(
                                        width = if (activeMix) 3.6.dp.toPx() else 2.8.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }

                            val (tx, ty) = MaterialCubeMath.expressivePointAt(
                                cx = cx,
                                cy = cy,
                                baseRadius = ringBaseRadiusPx,
                                progress01 = displayProgress,
                                morphPhase = morphPhase,
                                rotationRad = contourRotationRad
                            )
                            if (activeMix) {
                                drawCircle(
                                    color = resolvedAccent.copy(alpha = 0.38f),
                                    radius = (dotRadiusDp + 5.dp).toPx(),
                                    center = Offset(tx, ty)
                                )
                            }
                            drawCircle(
                                color = CubePlaySurface,
                                radius = dotRadiusDp.toPx(),
                                center = Offset(tx, ty)
                            )
                        }
                    }
                }
            }
        }
    }

    val renderTitleAndArtist: @Composable (Float, Float) -> Unit = { titleSp, artistSp ->
        Crossfade(
            targetState = track.id to (track.title to track.artist),
            animationSpec = tween(360),
            label = "cubeMetaCrossfade"
        ) { (_, meta) ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = meta.first.uppercase(),
                    fontFamily = poppinsFamily,
                    fontSize = titleSp.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.5.sp,
                    color = CubeInkOnBackdrop,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .ecoMarquee()
                )
                Spacer(modifier = Modifier.height(if (titleSp < 18.5f) 3.dp else 5.dp))
                Text(
                    text = meta.second,
                    fontFamily = InterFontFamily,
                    fontSize = artistSp.sp,
                    fontWeight = FontWeight.Normal,
                    color = CubeInkMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .ecoMarquee()
                )
            }
        }
    }

    val renderTransportRow: @Composable (Dp, Dp) -> Unit = { playBtnSize, skipIconSize ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val repeatActive = repeatMode != Player.REPEAT_MODE_OFF
            CubePixelActionIconButton(
                active = repeatActive,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onToggleRepeat()
                }
            ) {
                PixelIconRepeat(
                    repeatOne = repeatMode == Player.REPEAT_MODE_ONE,
                    tint = if (repeatActive) CubePlaySurface else CubeInkOnBackdrop.copy(alpha = 0.72f),
                    size = skipIconSize
                )
            }

            CubePixelSkipButton(
                pointingRight = false,
                iconSize = skipIconSize,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onPrevious()
                }
            )

            CubeCenterPlayButton(
                isPlaying = isPlaying,
                buttonSize = playBtnSize,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onPlayPause()
                }
            )

            CubePixelSkipButton(
                pointingRight = true,
                iconSize = skipIconSize,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onNext()
                }
            )

            CubePixelActionIconButton(
                active = shuffleMode,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onToggleShuffle()
                }
            ) {
                PixelIconShuffle(
                    tint = if (shuffleMode) CubePlaySurface else CubeInkOnBackdrop.copy(alpha = 0.72f),
                    size = skipIconSize
                )
            }
        }
    }

    val renderUtilityRow: @Composable (Boolean) -> Unit = { compact ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 8.dp else 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CubeBareUtilityButton(
                label = "Queue",
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onOpenQueueSheet()
                }
            ) {
                PixelIconQueue(tint = CubeInkOnBackdrop, size = if (compact) 19.dp else 21.dp)
            }

            CubeBareUtilityButton(
                label = "Output",
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onOpenOutputSheet()
                }
            ) {
                PixelIconHeadphones(tint = CubeInkOnBackdrop, size = if (compact) 19.dp else 21.dp)
            }

            CubeBareUtilityButton(
                label = "More",
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onOpenOptionsMenu(track)
                }
            ) {
                PixelIconMoreDots(tint = CubeInkOnBackdrop, size = if (compact) 19.dp else 21.dp)
            }
        }
    }

    val renderLyricsPreview: @Composable (Boolean) -> Unit = { compact ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onOpenFullLyrics()
                }
                .padding(horizontal = 8.dp, vertical = if (compact) 4.dp else 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(modifier = Modifier.size(9.dp)) {
                        val p = MaterialCubeMath.buildExpressivePath(
                            cx = size.width / 2f,
                            cy = size.height / 2f,
                            baseRadius = size.minDimension * 0.44f,
                            morphPhase = morphPhase,
                            rotationRad = contourRotationRad,
                            steps = 36
                        )
                        drawPath(p, color = CubePlaySurface)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "LYRICS",
                        fontFamily = InterFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.6.sp,
                        color = CubeInkMuted
                    )
                }
                PixelIconExpandCorners(tint = CubeInkOnBackdrop.copy(alpha = 0.80f), size = 16.dp)
            }

            Spacer(modifier = Modifier.height(if (compact) 4.dp else 6.dp))

            Crossfade(
                targetState = lyricLinesPair,
                animationSpec = tween(220),
                label = "cubeLyricSnippet"
            ) { (activeLine, nextLine) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = activeLine,
                        fontFamily = poppinsFamily,
                        fontSize = if (compact) 13.5.sp else 15.sp,
                        lineHeight = if (compact) 18.sp else 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeInkOnBackdrop,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (nextLine.isNotEmpty() && !compact) {
                        Text(
                            text = nextLine,
                            fontFamily = InterFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Normal,
                            color = CubeInkOnBackdrop.copy(alpha = 0.52f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .precisionSwipeDownToDismiss(
                enabled = true,
                isTopHandleZone = false,
                excludeBottomHeightPx = {
                    if (windowInfo.playerLayoutMode == PlayerLayoutMode.STACKED) bottomSectionHeightPx else 0f
                },
                onDragDelta = onDismissDragDelta,
                onDragEnd = onDismissDragEnd,
                onDragCancel = onDismissDragCancel
            )
    ) {
        MaterialCubeAmbientCanvasBackdrop(
            track = track,
            dominantColor = dominantColor,
            accentColor = resolvedAccent,
            isPlaying = isPlaying,
            isTrackAVideo = isTrackAVideo,
            controller = controller,
            scrimAlpha = 0.56f,
            renderLiveVideoCanvas = false,
            modifier = if (glassEnabled) Modifier.layerBackdrop(cubeLayer) else Modifier
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
        ) {
            val totalW = maxWidth
            val totalH = maxHeight
            val isCompactH = totalH < 650.dp
            val isVeryCompactH = totalH < 500.dp

            when (windowInfo.playerLayoutMode) {
                PlayerLayoutMode.SIDE_BY_SIDE -> {
                    // Book Foldable, Tablet Landscape, and Landscape Phones
                    val outerHPad = if (totalW >= 900.dp) 36.dp else 20.dp
                    val outerVPad = if (isVeryCompactH) 6.dp else if (isCompactH) 10.dp else 18.dp
                    val isBookHinge = windowInfo.foldPosture == FoldPosture.BOOK && windowInfo.hingeBoundsDp != null
                    val hingeGap = if (isBookHinge) {
                        windowInfo.hingeBoundsDp!!.widthDp.coerceAtLeast(16f).dp
                    } else {
                        if (totalW >= 900.dp) 36.dp else 24.dp
                    }
                    val usableW = (totalW - outerHPad * 2f - hingeGap).coerceAtLeast(240.dp)
                    val leftWeight: Float
                    val rightWeight: Float
                    if (isBookHinge) {
                        val hLeft = (windowInfo.hingeBoundsDp!!.leftDp - outerHPad.value).coerceAtLeast(120f)
                        val hRight = (usableW.value - hLeft).coerceAtLeast(120f)
                        leftWeight = hLeft
                        rightWeight = hRight
                    } else {
                        leftWeight = 1f
                        rightWeight = 1f
                    }
                    val paneW = usableW * (leftWeight / (leftWeight + rightWeight))
                    val paneH = (totalH - outerVPad * 2f).coerceAtLeast(160.dp)
                    val sideAudioMax = minOf(paneW - 12.dp, paneH - (if (isTrackAVideo) 68.dp else 12.dp), 440.dp)
                        .coerceAtLeast(148.dp)
                    val sideVideoMaxH = (paneH.value - (if (isVeryCompactH) 60f else 84f)).coerceIn(110f, 400f)

                    val rightCompact = totalH < 560.dp
                    val playBtnSize = if (isVeryCompactH) 56.dp else if (rightCompact) 66.dp else 76.dp
                    val skipIconSize = if (isVeryCompactH) 21.dp else 24.dp
                    val titleSp = if (isVeryCompactH) 17.5f else if (rightCompact) 19.5f else 22f
                    val artistSp = if (isVeryCompactH) 13f else 15f

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = outerHPad, vertical = outerVPad),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left Pane: Centered morphing cookie (audio) or rounded cinema frame + wavy bar (video)
                        Box(
                            modifier = Modifier
                                .weight(leftWeight)
                                .fillMaxHeight()
                                .precisionSwipeDownToDismiss(
                                    enabled = true,
                                    isTopHandleZone = false,
                                    onDragDelta = onDismissDragDelta,
                                    onDragEnd = onDismissDragEnd,
                                    onDragCancel = onDismissDragCancel
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            renderStage(sideAudioMax, sideVideoMaxH, true, isVeryCompactH)
                        }

                        Spacer(modifier = Modifier.width(hingeGap))

                        // Right Pane: Soft Liquid Glass header + controls deck + frameless Lyrics
                        Column(
                            modifier = Modifier
                                .weight(rightWeight)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            renderHeader(0.dp, isVeryCompactH)

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .widthIn(max = 460.dp)
                                    .let { mod ->
                                        if (rightCompact) mod.verticalScroll(rememberScrollState()) else mod
                                    }
                                    .padding(horizontal = 4.dp, vertical = if (isVeryCompactH) 6.dp else 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = if (rightCompact) Arrangement.spacedBy(10.dp, Alignment.CenterVertically) else Arrangement.Center
                            ) {
                                renderTimestampAndMixBadge(!isTrackAVideo, isVeryCompactH)
                                if (!rightCompact) Spacer(modifier = Modifier.height(18.dp))

                                renderTitleAndArtist(titleSp, artistSp)
                                if (!rightCompact) Spacer(modifier = Modifier.height(28.dp))

                                renderTransportRow(playBtnSize, skipIconSize)
                                if (!rightCompact) Spacer(modifier = Modifier.height(24.dp))

                                renderUtilityRow(isVeryCompactH)
                                if (!rightCompact) Spacer(modifier = Modifier.height(20.dp))

                                renderLyricsPreview(isVeryCompactH)
                            }
                        }
                    }
                }

                PlayerLayoutMode.TOP_BOTTOM_HINGE -> {
                    // Half-folded Tabletop / Flex Foldable
                    val hPad = if (totalW < 360.dp) 16.dp else 24.dp
                    val rawHingeTop = windowInfo.hingeBoundsDp?.topDp?.minus(statusBarTopDp)
                        ?: (totalH.value * 0.48f)
                    val topPaneH = rawHingeTop.coerceIn(160f, (totalH.value - 200f).coerceAtLeast(160f)).dp
                    val hingeGapDp = (windowInfo.hingeBoundsDp?.heightDp?.coerceAtLeast(12f) ?: 16f).dp
                    val topAudioMax = minOf(totalW - hPad * 2f - 16.dp, topPaneH - 64.dp, 360.dp)
                        .coerceAtLeast(148.dp)
                    val topVideoMaxH = (topPaneH.value - 74f).coerceIn(110f, 340f)
                    val bottomPaneH = (totalH - topPaneH - hingeGapDp).coerceAtLeast(160.dp)
                    val deckCompact = bottomPaneH < 340.dp

                    Column(modifier = Modifier.fillMaxSize()) {
                        // Upper Half above horizontal crease
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(topPaneH)
                                .padding(horizontal = hPad, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            renderHeader(4.dp, true)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .precisionSwipeDownToDismiss(
                                        enabled = true,
                                        isTopHandleZone = false,
                                        onDragDelta = onDismissDragDelta,
                                        onDragEnd = onDismissDragEnd,
                                        onDragCancel = onDismissDragCancel
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                renderStage(topAudioMax, topVideoMaxH, false, true)
                            }
                        }

                        // Clear Hinge Zone
                        Spacer(modifier = Modifier.height(hingeGapDp))

                        // Lower Deck below crease (scrollable if short)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 560.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = hPad, vertical = if (deckCompact) 8.dp else 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(if (deckCompact) 12.dp else 18.dp)
                            ) {
                                if (isTrackAVideo) {
                                    renderVideoScrubber(deckCompact)
                                    renderTimestampAndMixBadge(false, deckCompact)
                                } else {
                                    renderTimestampAndMixBadge(true, deckCompact)
                                }

                                renderTitleAndArtist(if (deckCompact) 18.5f else 21f, if (deckCompact) 13.5f else 15f)
                                renderTransportRow(if (deckCompact) 62.dp else 72.dp, if (deckCompact) 22.dp else 24.dp)
                                renderUtilityRow(deckCompact)
                                renderLyricsPreview(deckCompact)
                            }
                        }
                    }
                }

                PlayerLayoutMode.STACKED -> {
                    // Phones (standard, tall, narrow, Flip cover, split-screen) & Portrait Tablets
                    val hPad = if (totalW < 360.dp) 16.dp else 24.dp
                    val contentMaxWidth = 560.dp
                    val isTabletPortrait = totalW >= 600.dp
                    val headerTopPad = if (isCompactH) 6.dp else 12.dp
                    val maxAudioCap = if (isTabletPortrait) 440.dp else 372.dp
                    val audioStageMax = minOf(
                        totalW - hPad * 2f - (if (totalW < 360.dp) 4.dp else 12.dp),
                        totalH * (if (isCompactH) 0.40f else 0.43f),
                        maxAudioCap
                    ).coerceAtLeast(156.dp)
                    val videoMaxH = (totalH.value * (if (isCompactH) 0.34f else 0.40f)).coerceIn(120f, 360f)
                    val playBtnSize = when {
                        isVeryCompactH -> 58.dp
                        isCompactH -> 64.dp
                        else -> 78.dp
                    }
                    val skipIconSize = if (isVeryCompactH) 21.dp else 24.dp
                    val titleSp = when {
                        isVeryCompactH -> 17.5f
                        isCompactH -> 19f
                        isTabletPortrait -> 24f
                        else -> 21.5f
                    }
                    val artistSp = if (isCompactH) 13.5f else if (isTabletPortrait) 16f else 15f
                    val useScrollFallback = totalH < 560.dp

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = hPad),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = contentMaxWidth),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            renderHeader(headerTopPad, isCompactH)

                            if (useScrollFallback) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    renderTimestampAndMixBadge(!isTrackAVideo, true)
                                    renderStage(audioStageMax, videoMaxH, true, true)
                                    renderTitleAndArtist(titleSp, artistSp)
                                    renderTransportRow(playBtnSize, skipIconSize)
                                    renderUtilityRow(true)
                                    renderLyricsPreview(true)
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(0.45f))

                                renderTimestampAndMixBadge(!isTrackAVideo, isCompactH)

                                Spacer(modifier = Modifier.weight(0.45f))

                                renderStage(audioStageMax, videoMaxH, true, isCompactH)

                                Spacer(modifier = Modifier.weight(0.55f))

                                renderTitleAndArtist(titleSp, artistSp)

                                Spacer(modifier = Modifier.weight(0.65f))

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { coords ->
                                            bottomSectionHeightPx = coords.size.height.toFloat() + with(density) { 12.dp.toPx() }
                                        }
                                        .padding(bottom = if (isCompactH) 12.dp else 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    renderTransportRow(playBtnSize, skipIconSize)
                                    Spacer(modifier = Modifier.height(if (isCompactH) 14.dp else 26.dp))
                                    renderUtilityRow(isCompactH)
                                    Spacer(modifier = Modifier.height(if (isCompactH) 10.dp else 22.dp))
                                    renderLyricsPreview(isCompactH)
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
private fun CubeBareUtilityButton(
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        icon()
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = CubeInkOnBackdrop.copy(alpha = 0.72f),
            maxLines = 1
        )
    }
}

@Composable
internal fun CubeHeaderCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    surfaceAlpha: Float = 0.11f,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .size(46.dp)
            .cubeSoftGlassLens(
                backdrop = backdrop,
                shape = CircleShape,
                surfaceAlpha = surfaceAlpha,
                blurDp = 18.dp,
                highlightAlpha = 0.36f
            )
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun CubePixelActionIconButton(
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
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(4.5.dp)
                        .clip(CircleShape)
                        .background(CubePlaySurface)
                )
            }
        }
    }
}

@Composable
internal fun CubePixelSkipButton(
    pointingRight: Boolean,
    onClick: () -> Unit,
    iconSize: Dp = 24.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "cubeSkipScale"
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = Color.White.copy(alpha = 0.2f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Android 17 / Pixel Media3 rounded skip icon: soft rounded pill bar + rounded triangle
        Canvas(modifier = Modifier.size(iconSize)) {
            val barW = size.width * 0.13f
            val barH = size.height * 0.62f
            val top = (size.height - barH) / 2f
            val triPath = Path().apply {
                if (pointingRight) {
                    moveTo(size.width * 0.16f, size.height * 0.20f)
                    lineTo(size.width * 0.64f, size.height * 0.50f)
                    lineTo(size.width * 0.16f, size.height * 0.80f)
                    close()
                    drawRoundRect(
                        color = CubeInkOnBackdrop,
                        topLeft = Offset(size.width * 0.72f, top),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                } else {
                    moveTo(size.width * 0.84f, size.height * 0.20f)
                    lineTo(size.width * 0.36f, size.height * 0.50f)
                    lineTo(size.width * 0.84f, size.height * 0.80f)
                    close()
                    drawRoundRect(
                        color = CubeInkOnBackdrop,
                        topLeft = Offset(size.width * 0.15f, top),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }
            drawPath(triPath, color = CubeInkOnBackdrop)
            drawPath(
                triPath,
                color = CubeInkOnBackdrop,
                style = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
            )
        }
    }
}

/**
 * Iconic Material 3 Expressive morphing Play/Pause control:
 * glides smoothly between a full Circle when paused and a soft rounded Squircle when playing.
 */
@Composable
internal fun CubeCenterPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    buttonSize: Dp = 78.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
        label = "cubePlayScale"
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (isPlaying) buttonSize * 0.30f else buttonSize * 0.5f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 360f),
        label = "cubePlayMorphCorner"
    )
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = Modifier
            .size(buttonSize)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.25f),
                spotColor = Color.Black.copy(alpha = 0.35f)
            )
            .clip(shape)
            .background(CubePlaySurface)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = Color.Black.copy(alpha = 0.14f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(buttonSize * 0.32f)) {
            if (isPlaying) {
                val barW = size.width * 0.26f
                val barH = size.height * 0.72f
                val top = (size.height - barH) / 2f
                val gap = size.width * 0.20f
                val left1 = (size.width - barW * 2f - gap) / 2f
                val left2 = left1 + barW + gap
                val radius = CornerRadius(barW / 2f, barW / 2f)
                drawRoundRect(CubePlayInk, Offset(left1, top), Size(barW, barH), radius)
                drawRoundRect(CubePlayInk, Offset(left2, top), Size(barW, barH), radius)
            } else {
                val path = Path().apply {
                    moveTo(size.width * 0.24f, size.height * 0.15f)
                    lineTo(size.width * 0.84f, size.height * 0.50f)
                    lineTo(size.width * 0.24f, size.height * 0.85f)
                    close()
                }
                drawPath(path, color = CubePlayInk)
                drawPath(
                    path,
                    color = CubePlayInk,
                    style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
                )
            }
        }
    }
}

// ── Android 17 / Google Pixel Material Symbols Rounded Icon Suite (Material Cube only) ──

@Composable
internal fun PixelIconChevronLeft(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val path = Path().apply {
            moveTo(this@Canvas.size.width * 0.62f, this@Canvas.size.height * 0.20f)
            lineTo(this@Canvas.size.width * 0.32f, this@Canvas.size.height * 0.50f)
            lineTo(this@Canvas.size.width * 0.62f, this@Canvas.size.height * 0.80f)
        }
        drawPath(path, tint, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun PixelIconChevronDown(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val path = Path().apply {
            moveTo(this@Canvas.size.width * 0.22f, this@Canvas.size.height * 0.36f)
            lineTo(this@Canvas.size.width * 0.50f, this@Canvas.size.height * 0.66f)
            lineTo(this@Canvas.size.width * 0.78f, this@Canvas.size.height * 0.36f)
        }
        drawPath(path, tint, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun PixelIconHeart(filled: Boolean, tint: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.50f, h * 0.84f)
            cubicTo(w * 0.14f, h * 0.60f, w * 0.08f, h * 0.30f, w * 0.28f, h * 0.18f)
            cubicTo(w * 0.40f, h * 0.11f, w * 0.50f, h * 0.22f, w * 0.50f, h * 0.28f)
            cubicTo(w * 0.50f, h * 0.22f, w * 0.60f, h * 0.11f, w * 0.72f, h * 0.18f)
            cubicTo(w * 0.92f, h * 0.30f, w * 0.86f, h * 0.60f, w * 0.50f, h * 0.84f)
            close()
        }
        if (filled) {
            drawPath(path, color = tint)
        } else {
            drawPath(path, color = tint, style = Stroke(2.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun PixelIconRepeat(repeatOne: Boolean, tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.1.dp.toPx()
        val topPath = Path().apply {
            moveTo(w * 0.20f, h * 0.44f)
            lineTo(w * 0.20f, h * 0.30f)
            quadraticTo(w * 0.20f, h * 0.22f, w * 0.28f, h * 0.22f)
            lineTo(w * 0.78f, h * 0.22f)
        }
        val topArrow = Path().apply {
            moveTo(w * 0.66f, h * 0.10f)
            lineTo(w * 0.80f, h * 0.22f)
            lineTo(w * 0.66f, h * 0.34f)
        }
        val botPath = Path().apply {
            moveTo(w * 0.80f, h * 0.56f)
            lineTo(w * 0.80f, h * 0.70f)
            quadraticTo(w * 0.80f, h * 0.78f, w * 0.72f, h * 0.78f)
            lineTo(w * 0.22f, h * 0.78f)
        }
        val botArrow = Path().apply {
            moveTo(w * 0.34f, h * 0.66f)
            lineTo(w * 0.20f, h * 0.78f)
            lineTo(w * 0.34f, h * 0.90f)
        }
        drawPath(topPath, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(topArrow, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(botPath, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(botArrow, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (repeatOne) {
            drawLine(tint, Offset(w * 0.50f, h * 0.38f), Offset(w * 0.50f, h * 0.62f), sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.44f, h * 0.43f), Offset(w * 0.50f, h * 0.38f), sw, cap = StrokeCap.Round)
        }
    }
}

@Composable
internal fun PixelIconShuffle(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.1.dp.toPx()
        val p1 = Path().apply {
            moveTo(w * 0.16f, h * 0.28f)
            cubicTo(w * 0.46f, h * 0.28f, w * 0.54f, h * 0.72f, w * 0.80f, h * 0.72f)
        }
        val p2 = Path().apply {
            moveTo(w * 0.16f, h * 0.72f)
            cubicTo(w * 0.46f, h * 0.72f, w * 0.54f, h * 0.28f, w * 0.80f, h * 0.28f)
        }
        val a1 = Path().apply {
            moveTo(w * 0.68f, h * 0.16f)
            lineTo(w * 0.82f, h * 0.28f)
            lineTo(w * 0.68f, h * 0.40f)
        }
        val a2 = Path().apply {
            moveTo(w * 0.68f, h * 0.60f)
            lineTo(w * 0.82f, h * 0.72f)
            lineTo(w * 0.68f, h * 0.84f)
        }
        drawPath(p1, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p2, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(a1, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(a2, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun PixelIconQueue(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.1.dp.toPx()
        drawLine(tint, Offset(w * 0.16f, h * 0.26f), Offset(w * 0.84f, h * 0.26f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, h * 0.52f), Offset(w * 0.64f, h * 0.52f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, h * 0.78f), Offset(w * 0.52f, h * 0.78f), sw, StrokeCap.Round)
        drawCircle(tint, radius = 2.2.dp.toPx(), center = Offset(w * 0.72f, h * 0.76f))
        drawLine(tint, Offset(w * 0.79f, h * 0.75f), Offset(w * 0.79f, h * 0.48f), 1.9.dp.toPx(), StrokeCap.Round)
        drawLine(tint, Offset(w * 0.79f, h * 0.48f), Offset(w * 0.88f, h * 0.51f), 1.9.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
internal fun PixelIconHeadphones(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.1.dp.toPx()
        val arcPath = Path().apply {
            moveTo(w * 0.18f, h * 0.58f)
            lineTo(w * 0.18f, h * 0.46f)
            cubicTo(w * 0.18f, h * 0.14f, w * 0.82f, h * 0.14f, w * 0.82f, h * 0.46f)
            lineTo(w * 0.82f, h * 0.58f)
        }
        drawPath(arcPath, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawRoundRect(tint, Offset(w * 0.13f, h * 0.52f), Size(w * 0.17f, h * 0.30f), CornerRadius(w * 0.08f, w * 0.08f))
        drawRoundRect(tint, Offset(w * 0.70f, h * 0.52f), Size(w * 0.17f, h * 0.30f), CornerRadius(w * 0.08f, w * 0.08f))
    }
}

@Composable
internal fun PixelIconMoreDots(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val r = 2.1.dp.toPx()
        drawCircle(tint, r, Offset(w * 0.24f, h * 0.50f))
        drawCircle(tint, r, Offset(w * 0.50f, h * 0.50f))
        drawCircle(tint, r, Offset(w * 0.76f, h * 0.50f))
    }
}

@Composable
internal fun PixelIconExpandCorners(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.dp.toPx()
        val p1 = Path().apply {
            moveTo(w * 0.18f, h * 0.42f)
            lineTo(w * 0.18f, h * 0.22f)
            quadraticTo(w * 0.18f, h * 0.18f, w * 0.22f, h * 0.18f)
            lineTo(w * 0.42f, h * 0.18f)
        }
        val p2 = Path().apply {
            moveTo(w * 0.58f, h * 0.82f)
            lineTo(w * 0.78f, h * 0.82f)
            quadraticTo(w * 0.82f, h * 0.82f, w * 0.82f, h * 0.78f)
            lineTo(w * 0.82f, h * 0.58f)
        }
        drawPath(p1, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p2, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun PixelIconShare(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.dp.toPx()
        val left = Offset(w * 0.24f, h * 0.50f)
        val top = Offset(w * 0.74f, h * 0.22f)
        val bot = Offset(w * 0.74f, h * 0.78f)
        drawLine(tint, left, top, sw, StrokeCap.Round)
        drawLine(tint, left, bot, sw, StrokeCap.Round)
        drawCircle(tint, 2.7.dp.toPx(), left)
        drawCircle(tint, 2.7.dp.toPx(), top)
        drawCircle(tint, 2.7.dp.toPx(), bot)
    }
}

@Composable
internal fun PixelIconSyncClock(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.dp.toPx()
        drawCircle(tint, radius = size.toPx() * 0.36f, center = Offset(w / 2f, h / 2f), style = Stroke(sw))
        drawLine(tint, Offset(w * 0.50f, h * 0.30f), Offset(w * 0.50f, h * 0.52f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.50f, h * 0.52f), Offset(w * 0.65f, h * 0.58f), sw, StrokeCap.Round)
    }
}
