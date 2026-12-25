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
import com.example.ecodot.ui.components.LiquidGlassCapsule
import com.example.ecodot.ui.components.LiquidGlassPlaybackButton
import com.example.ecodot.ui.components.LocalLiquidGlassEnabled
import com.example.ecodot.ui.components.ecoMarquee
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.FavoriteBorder
import com.example.ecodot.ui.theme.Headphones
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.MoreVert
import com.example.ecodot.ui.theme.OpenInFull
import com.example.ecodot.ui.theme.QueueMusic
import com.example.ecodot.ui.theme.Repeat
import com.example.ecodot.ui.theme.RepeatOne
import com.example.ecodot.ui.theme.Shuffle
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Tune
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
internal val CubeTonalFill = Color.White.copy(alpha = 0.14f)
internal val CubeTonalBorder = Color.White.copy(alpha = 0.19f)
internal val CubeSurfaceCard = Color.White.copy(alpha = 0.12f)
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

    /**
     * Iconic Material 3 Expressive silhouette cycle:
     * 0: 8-Lobe Cookie -> 1: 4-Corner Soft Clover -> 2: 12-Lobe Sunburst -> 3: 6-Lobe Blossom.
     */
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

    /**
     * Smoothly morphs the polar contour radius between adjacent Material 3 Expressive shapes
     * using cosine-blended [morphPhase] (wraps continuously over `0..EXPRESSIVE_SHAPES.size`).
     */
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
        val t = rawT * rawT * (3f - 2f * rawT) // smoothstep blend

        val shapeA = EXPRESSIVE_SHAPES[idxA]
        val shapeB = EXPRESSIVE_SHAPES[idxB]
        val relAngle = progress01 * 2.0 * PI - rotationRad.toDouble()
        val rA = 1.0 + shapeA.amplitude * cos(shapeA.lobes * relAngle)
        val rB = 1.0 + shapeB.amplitude * cos(shapeB.lobes * relAngle)
        return (baseRadius * (rA + (rB - rA) * t)).toFloat()
    }

    /**
     * Cartesian point along the morphing Material 3 contour at clockwise [progress01] from 12 o'clock.
     */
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
 * Optical Kyant Liquid Glass surface modifier tailored for Material Cube chrome (circles,
 * sculpted lyrics cards, and floating docks), automatically degrading to clean tonal matte
 * when Liquid Glass is disabled in Settings.
 */
@Composable
internal fun Modifier.cubeLiquidGlassSurface(
    backdrop: Backdrop?,
    shape: Shape,
    surfaceAlpha: Float = 0.14f,
    blurDp: androidx.compose.ui.unit.Dp = 14.dp,
    refractionHeightDp: androidx.compose.ui.unit.Dp = 10.dp,
    refractionAmountDp: androidx.compose.ui.unit.Dp = 18.dp,
    highlightAlpha: Float = 0.88f,
    borderAlpha: Float = 0.24f
): Modifier {
    val glassEnabled = LocalLiquidGlassEnabled.current
    return if (glassEnabled && backdrop != null) {
        this
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                highlight = {
                    Highlight(
                        style = HighlightStyle.Default(angle = 45f, falloff = 1.0f),
                        width = 1.dp,
                        alpha = highlightAlpha
                    )
                },
                effects = {
                    vibrancy()
                    blur(blurDp.toPx())
                    if (size.minDimension > 4f) {
                        lens(
                            refractionHeight = refractionHeightDp.toPx(),
                            refractionAmount = refractionAmountDp.toPx(),
                            depthEffect = true
                        )
                    }
                },
                onDrawSurface = {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (surfaceAlpha + 0.06f).coerceAtMost(0.32f)),
                                Color.White.copy(alpha = surfaceAlpha.coerceIn(0.05f, 0.24f)),
                                Color.Black.copy(alpha = 0.08f)
                            )
                        )
                    )
                }
            )
            .border(
                width = 0.85.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (borderAlpha * 1.45f).coerceAtMost(0.55f)),
                        Color.White.copy(alpha = borderAlpha * 0.45f),
                        Color.White.copy(alpha = 0.06f)
                    )
                ),
                shape = shape
            )
    } else {
        this
            .clip(shape)
            .background(Color.White.copy(alpha = surfaceAlpha.coerceAtLeast(0.11f)), shape)
            .border(0.8.dp, Color.White.copy(alpha = borderAlpha * 0.7f), shape)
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
 * Shared live blurred album-art & looping ambient video canvas backdrop for Material Cube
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
    renderLiveVideoCanvas: Boolean = true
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
        // 1. Looping blurred album-art motion backdrop (smooth Ken Burns drift)
        if (!artUrl.isNullOrBlank()) {
            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur(46.dp)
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

        // 2. Live blurred looping video canvas when a music video is playing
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
                    view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                },
                onRelease = { view ->
                    view.player = null
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.16f
                        scaleY = 1.16f
                        alpha = 0.65f
                    }
                    .then(videoBlurMod)
            )
        }

        // 3. Looping GPU ambient bokeh canvas (3 color orbs orbiting along smooth Lissajous paths)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (isPlaying) 0.72f else 0.42f }
        ) {
            val w = size.width
            val h = size.height
            val orb1 = Offset(
                x = w * (0.28f + 0.24f * sin(driftPhase)),
                y = h * (0.24f + 0.14f * cos(driftPhase * 1.1f))
            )
            val orb2 = Offset(
                x = w * (0.74f + 0.20f * cos(driftPhase * 0.9f)),
                y = h * (0.58f + 0.20f * sin(driftPhase * 1.2f))
            )
            val orb3 = Offset(
                x = w * (0.48f + 0.26f * sin(driftPhase * 0.7f + 1.4f)),
                y = h * (0.82f + 0.12f * cos(driftPhase * 1.3f))
            )
            val r1 = maxOf(w, h) * 0.56f
            val r2 = maxOf(w, h) * 0.50f
            val r3 = maxOf(w, h) * 0.48f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(baseDominant.copy(alpha = 0.55f), Color.Transparent),
                    center = orb1,
                    radius = r1
                ),
                radius = r1,
                center = orb1
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(baseAccent.copy(alpha = 0.44f), Color.Transparent),
                    center = orb2,
                    radius = r2
                ),
                radius = r2,
                center = orb2
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(warmPartner.copy(alpha = 0.48f), Color.Transparent),
                    center = orb3,
                    radius = r3
                ),
                radius = r3,
                center = orb3
            )
        }

        // 4. Adaptive dark tonal readability scrim so crisp off-white UI stays razor legible
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to baseCanvasColor.copy(alpha = (scrimAlpha * 0.85f).coerceIn(0.28f, 0.72f)),
                        0.50f to baseCanvasColor.copy(alpha = (scrimAlpha * 0.68f).coerceIn(0.22f, 0.65f)),
                        1f to Color(0xFF07070A).copy(alpha = (scrimAlpha * 1.15f).coerceIn(0.44f, 0.82f))
                    )
                )
        )
    }
}

/**
 * Upgraded "Material Cube" player theme:
 * - Adaptive blurred album art + looping ambient video canvas backdrop (replaces flat white)
 * - Morphing Material 3 Expressive artwork silhouette (Cookie -> Clover -> Sunburst -> Blossom)
 *   synchronized with a concentric interactive scalloped orbital seek bar & dot thumb
 * - Live AutoMix / Crossfade artwork iris-bloom transition + glowing mix status pill
 * - Minimalist frosted tonal header buttons, uppercase marquee title, morphing Play/Pause squircle,
 *   and soft frosted live lyrics preview card opening Material Cube's dedicated M3 lyrics view.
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
    onOpenEqualizer: () -> Unit = {},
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

    // Keep system status/nav bar icons crisp white over the blurred adaptive canvas backdrop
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

    // Living Material 3 Expressive shape morphing + gentle contour rotation while playing
    var morphPhase by remember { mutableFloatStateOf(0f) }
    var contourRotationRad by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, isCrossfading, autoMixState.isActive) {
        if (!isPlaying) return@LaunchedEffect
        var lastNs = 0L
        while (isActive) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dtSec = ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val speedMul = if (isCrossfading || autoMixState.isActive) 2.4f else 1f
                    // Smooth 4-shape cycle (~16s per silhouette transition when calm, quicker during crossfade)
                    morphPhase = (morphPhase + dtSec * 0.095f * speedMul) % MaterialCubeMath.EXPRESSIVE_SHAPES.size
                    contourRotationRad = (contourRotationRad + dtSec * 0.14f * speedMul) % (2.0 * PI).toFloat()
                }
                lastNs = ns
            }
        }
    }
    // Kick into a fresh Material 3 silhouette whenever track changes
    var trackShapeSeed by remember { mutableIntStateOf(0) }
    LaunchedEffect(track.id) {
        trackShapeSeed++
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
    val dynamicArcColor = lerp(Color.White.copy(alpha = 0.88f), resolvedAccent, ringActiveColor * 0.72f)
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .precisionSwipeDownToDismiss(
                enabled = true,
                isTopHandleZone = false,
                excludeBottomHeightPx = { bottomSectionHeightPx },
                onDragDelta = onDismissDragDelta,
                onDragEnd = onDismissDragEnd,
                onDragCancel = onDismissDragCancel
            )
    ) {
        // ── Live Blurred Album Art + Looping Video/Bokeh Canvas Backdrop ────
        MaterialCubeAmbientCanvasBackdrop(
            track = track,
            dominantColor = dominantColor,
            accentColor = resolvedAccent,
            isPlaying = isPlaying,
            isTrackAVideo = isTrackAVideo,
            controller = controller,
            scrimAlpha = 0.54f,
            // Keep MediaController's single video surface bound cleanly to ResponsivePlayerVideoSurface
            renderLiveVideoCanvas = false,
            modifier = if (glassEnabled) Modifier.layerBackdrop(cubeLayer) else Modifier
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ── 1. Top Header Row: [Glass <]   Current Track   [Glass ♡] ────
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
                    backdrop = cubeBackdrop,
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
                            color = CubeInkOnBackdrop,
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
                    fontSize = 17.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = CubeInkOnBackdrop,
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
                    targetValue = if (isLiked) 1.14f else 1f,
                    animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
                    label = "cubeHeartScale"
                )
                LiquidGlassPlaybackButton(
                    icon = if (isLiked) SimpIcons.Favorite else SimpIcons.FavoriteBorder,
                    contentDescription = if (isLiked) "Unlike" else "Like",
                    backdrop = cubeBackdrop,
                    size = 46.dp,
                    iconSize = 21.dp,
                    iconTint = if (isLiked) CubePlaySurface else CubeInkOnBackdrop,
                    surfaceAlpha = if (isLiked) 0.24f else 0.14f,
                    blurDp = 14.dp,
                    selected = false,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onToggleLike()
                    },
                    modifier = Modifier.graphicsLayer {
                        scaleX = heartScale
                        scaleY = heartScale
                    }
                )
            }

            Spacer(modifier = Modifier.weight(0.40f))

            // ── 2. Centered Time Indicator + Live Crossfade / AutoMix Pill ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = formatDuration(displayPositionMs),
                    fontFamily = InterFontFamily,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = CubeInkOnBackdrop,
                    letterSpacing = 0.2.sp,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = "  |  ",
                    fontFamily = InterFontFamily,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Light,
                    color = Color.White.copy(alpha = 0.36f)
                )
                Text(
                    text = if (duration > 0L) formatDuration(duration) else "00:00",
                    fontFamily = InterFontFamily,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = CubeInkMuted,
                    letterSpacing = 0.2.sp,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
            }

            AnimatedVisibility(
                visible = activeMix,
                enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.88f),
                exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.88f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clip(CircleShape)
                        .background(resolvedAccent.copy(alpha = 0.24f))
                        .border(0.8.dp, resolvedAccent.copy(alpha = 0.55f), CircleShape)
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
                        color = CubeInkOnBackdrop,
                        letterSpacing = 0.3.sp
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.45f))

            // ── 3. Morphing Material 3 Artwork + Orbital Seek Bar + Crossfade ──
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val outerStageSize = minOf(maxWidth, 344.dp).coerceAtLeast(240.dp)
                val ringGapDp = 15.dp
                val ringPaddingDp = 14.dp
                val artStageSize = outerStageSize - (ringGapDp + ringPaddingDp) * 2f

                val outerSizePx = with(density) { outerStageSize.toPx() }
                val ringBaseRadiusPx = (outerSizePx / 2f - with(density) { ringPaddingDp.toPx() }) / 1.095f
                val hitSlopPx = with(density) { 26.dp.toPx() }

                val dotRadiusDp by animateDpAsState(
                    targetValue = if (isScrubbing) 10.5.dp else if (activeMix) 9.dp else 7.8.dp,
                    animationSpec = spring(dampingRatio = 0.58f, stiffness = 420f),
                    label = "cubeThumbRadius"
                )

                val latestDuration by rememberUpdatedState(duration)
                val latestOnSeekTo by rememberUpdatedState(onSeekTo)
                val latestMorphPhase by rememberUpdatedState(morphPhase)
                val latestRotation by rememberUpdatedState(contourRotationRad)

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
                                        ringBaseRadius = ringBaseRadiusPx,
                                        hitSlopPx = hitSlopPx,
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
                    // Inner artwork pager (or video surface) clipped cleanly to the morphing Material 3 shape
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
                                AutoMixCoverTransitionStage(
                                    autoMixState = if (page == safeIndex) autoMixState else AutoMixVisualState(),
                                    isTrackAVideo = isTrackAVideo,
                                    isPlaying = isPlaying,
                                    accentColor = resolvedAccent,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    // Smooth crossfade animation between tracks inside the morphing Material shape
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
                    }

                    // Outer concentric morphing orbital track + progress arc + dot thumb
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
                                color = resolvedAccent.copy(alpha = 0.40f),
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

            Spacer(modifier = Modifier.weight(0.50f))

            // ── 4. Title & Artist (Centered, Uppercase Title, Smooth Crossfade) ──
            Crossfade(
                targetState = track.id to (track.title to track.artist),
                animationSpec = tween(360),
                label = "cubeMetaCrossfade"
            ) { (_, meta) ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = meta.first.uppercase(),
                        fontFamily = poppinsFamily,
                        fontSize = 21.5.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.5.sp,
                        color = CubeInkOnBackdrop,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .ecoMarquee()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = meta.second,
                        fontFamily = InterFontFamily,
                        fontSize = 15.5.sp,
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

            Spacer(modifier = Modifier.weight(0.70f))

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
                        dotColor = resolvedAccent,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onToggleRepeat()
                        }
                    ) {
                        Icon(
                            imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) SimpIcons.RepeatOne else SimpIcons.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repeatActive) resolvedAccent else CubeInkOnBackdrop.copy(alpha = 0.80f),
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
                        dotColor = resolvedAccent,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onToggleShuffle()
                        }
                    ) {
                        Icon(
                            imageVector = SimpIcons.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (shuffleMode) resolvedAccent else CubeInkOnBackdrop.copy(alpha = 0.80f),
                            modifier = Modifier.size(25.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Visible Liquid Glass Utility Capsule: Queue · Output · EQ · More
                LiquidGlassCapsule(
                    backdrop = cubeBackdrop,
                    surfaceAlpha = 0.13f,
                    blurDp = 14.dp,
                    refractionHeightDp = 8.dp,
                    refractionAmountDp = 16.dp,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CubeUtilityActionItem(
                        icon = SimpIcons.QueueMusic,
                        label = "Queue",
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onOpenQueueSheet()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    CubeCapsuleDivider()
                    CubeUtilityActionItem(
                        icon = SimpIcons.Headphones,
                        label = "Output",
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onOpenOutputSheet()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    CubeCapsuleDivider()
                    CubeUtilityActionItem(
                        icon = SimpIcons.Tune,
                        label = "EQ",
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onOpenEqualizer()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    CubeCapsuleDivider()
                    CubeUtilityActionItem(
                        icon = SimpIcons.MoreVert,
                        label = "More",
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onOpenOptionsMenu(track)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Sculpted Material Cube Optical Liquid Glass Lyrics Card
                val lyricsCardShape = RoundedCornerShape(28.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .cubeLiquidGlassSurface(
                            backdrop = cubeBackdrop,
                            shape = lyricsCardShape,
                            surfaceAlpha = 0.12f,
                            blurDp = 16.dp,
                            refractionHeightDp = 9.dp,
                            refractionAmountDp = 16.dp,
                            highlightAlpha = 0.72f,
                            borderAlpha = 0.22f
                        )
                        .clip(lyricsCardShape)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onOpenFullLyrics()
                        }
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Canvas(modifier = Modifier.size(10.dp)) {
                                val p = MaterialCubeMath.buildExpressivePath(
                                    cx = size.width / 2f,
                                    cy = size.height / 2f,
                                    baseRadius = size.minDimension * 0.43f,
                                    morphPhase = morphPhase,
                                    rotationRad = contourRotationRad,
                                    steps = 40
                                )
                                drawPath(p, color = CubePlaySurface)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "LYRICS",
                                fontFamily = InterFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.4.sp,
                                color = CubeInkMuted
                            )
                        }
                        Icon(
                            imageVector = SimpIcons.OpenInFull,
                            contentDescription = "Open full lyrics",
                            tint = CubeInkOnBackdrop.copy(alpha = 0.86f),
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Crossfade(
                        targetState = lyricLinesPair,
                        animationSpec = tween(220),
                        label = "cubeLyricSnippet"
                    ) { (activeLine, nextLine) ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = activeLine,
                                fontFamily = poppinsFamily,
                                fontSize = 14.5.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CubeInkOnBackdrop,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (nextLine.isNotEmpty()) {
                                Text(
                                    text = nextLine,
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = CubeInkOnBackdrop.copy(alpha = 0.56f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CubeUtilityActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = CubeInkOnBackdrop,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = CubeInkOnBackdrop.copy(alpha = 0.78f),
            maxLines = 1
        )
    }
}

@Composable
private fun CubeCapsuleDivider() {
    Box(
        modifier = Modifier
            .width(0.8.dp)
            .height(22.dp)
            .background(Color.White.copy(alpha = 0.16f))
    )
}

@Composable
internal fun CubeHeaderCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .size(46.dp)
            .cubeLiquidGlassSurface(
                backdrop = backdrop,
                shape = CircleShape,
                surfaceAlpha = 0.14f,
                blurDp = 14.dp,
                refractionHeightDp = 9.dp,
                refractionAmountDp = 18.dp,
                highlightAlpha = 0.92f,
                borderAlpha = 0.28f
            )
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun CubeIconControlButton(
    active: Boolean,
    dotColor: Color,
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
                        .size(4.5.dp)
                        .clip(CircleShape)
                        .background(dotColor)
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
                indication = androidx.compose.material3.ripple(bounded = true, color = Color.White.copy(alpha = 0.2f)),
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
            drawPath(path = path, color = CubeInkOnBackdrop)
            drawPath(
                path = path,
                color = CubeInkOnBackdrop,
                style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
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
    buttonSize: androidx.compose.ui.unit.Dp = 78.dp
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
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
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
        Canvas(modifier = Modifier.size(buttonSize * 0.31f)) {
            if (isPlaying) {
                val barW = size.width * 0.24f
                val barH = size.height * 0.72f
                val top = (size.height - barH) / 2f
                val gap = size.width * 0.22f
                val left1 = (size.width - barW * 2f - gap) / 2f
                val left2 = left1 + barW + gap
                val radius = CornerRadius(barW * 0.38f, barW * 0.38f)
                drawRoundRect(
                    color = CubePlayInk,
                    topLeft = Offset(left1, top),
                    size = Size(barW, barH),
                    cornerRadius = radius
                )
                drawRoundRect(
                    color = CubePlayInk,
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
                drawPath(path = path, color = CubePlayInk)
                drawPath(
                    path = path,
                    color = CubePlayInk,
                    style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
                )
            }
        }
    }
}
