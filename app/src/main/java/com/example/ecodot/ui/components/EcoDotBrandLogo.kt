package com.example.ecodot.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.R
import com.example.ecodot.data.local.prefs.AppLogoStyle
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.util.AppIconManager
import kotlin.math.PI
import kotlin.math.sin

/**
 * Displays the user's selected EcoDot app logo emblem for Settings & auth headers.
 */
@Composable
fun EcoDotBrandMark(
    modifier: Modifier = Modifier,
    style: AppLogoStyle = AppLogoStyle.AURA_GRADIENT,
    size: Dp = 64.dp,
    showBadge: Boolean = true,
    showAmbientGlow: Boolean = true
) {
    val shape = RoundedCornerShape(percent = 24)
    Image(
        painter = painterResource(id = AppIconManager.previewDrawableFor(style)),
        contentDescription = "EcoDot Logo",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(shape)
            .then(
                if (showBadge) {
                    Modifier.border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.14f),
                        shape = shape
                    )
                } else {
                    Modifier
                }
            )
    )
}

@Immutable
internal data class WrappedSplashPalette(
    val backdrop: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val inkOnAccent: Color,
    val foregroundLogoRes: Int
)

/**
 * Pure palette & timing curve helpers for the Spotify-Wrapped-inspired kinetic Compose splash.
 */
internal object WrappedSplashMath {
    const val TOTAL_DURATION_MS = 2350

    fun paletteFor(style: AppLogoStyle): WrappedSplashPalette = when (style) {
        AppLogoStyle.PRISM_GOLD -> WrappedSplashPalette(
            backdrop = Color(0xFF070605),
            primary = Color(0xFFE6C67A),
            secondary = Color(0xFFB3842E),
            tertiary = Color(0xFFFFF2C6),
            inkOnAccent = Color(0xFF0D0A04),
            foregroundLogoRes = R.drawable.ic_logo_prism_gold_fg
        )
        AppLogoStyle.AURA_GRADIENT -> WrappedSplashPalette(
            backdrop = Color(0xFF06060B),
            primary = Color(0xFF9B5CFF),
            secondary = Color(0xFF28D7F5),
            tertiary = Color(0xFFFF4D8D),
            inkOnAccent = Color(0xFF07060B),
            foregroundLogoRes = R.drawable.ic_logo_prism_fg
        )
        AppLogoStyle.LIQUID_CRYSTAL -> WrappedSplashPalette(
            backdrop = Color(0xFF04080F),
            primary = Color(0xFF6CE5FF),
            secondary = Color(0xFF3E7BFA),
            tertiary = Color(0xFFE8F6FF),
            inkOnAccent = Color(0xFF04080F),
            foregroundLogoRes = R.drawable.ic_logo_prism_fg
        )
        AppLogoStyle.MONOCHROME_SATIN -> WrappedSplashPalette(
            backdrop = Color(0xFF050505),
            primary = Color(0xFFF4F4F5),
            secondary = Color(0xFF71717A),
            tertiary = Color(0xFFD4D4D8),
            inkOnAccent = Color(0xFF09090B),
            foregroundLogoRes = R.drawable.ic_logo_prism_fg
        )
        AppLogoStyle.CHROMATIC_GLASS -> WrappedSplashPalette(
            backdrop = Color(0xFF050508),
            primary = Color(0xFF00E5A0),
            secondary = Color(0xFFFF4D6D),
            tertiary = Color(0xFF4CC9F0),
            inkOnAccent = Color(0xFF050508),
            foregroundLogoRes = R.drawable.ic_logo_prism_fg
        )
    }

    fun smoothStep(value: Float, edge0: Float, edge1: Float): Float {
        if (edge1 <= edge0) return if (value >= edge1) 1f else 0f
        val x = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    fun easeOutBack(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val p = x - 1f
        return 1f + c3 * p * p * p + c1 * p * p
    }
}

/**
 * High-energy, pure-Compose kinetic splash screen inspired by bold poster-editorial
 * color-blocked music recaps — adapted cleanly to EcoDot's frameless Prism identity.
 * Runs at native refresh rate (up to 120Hz) with zero video decoder lag and scales
 * cleanly across phones, flip cover screens, foldables, tablets, and landscape layouts.
 */
@Composable
fun EcoDotSplashOverlay(
    logoStyle: AppLogoStyle = AppLogoStyle.CHROMATIC_GLASS,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = remember(logoStyle) { WrappedSplashMath.paletteFor(logoStyle) }
    val showYearTag = remember {
        val phase = NewYearCelebrationMath.resolvePhase(System.currentTimeMillis())
        phase != NewYearPhase.HIDDEN
    }
    val progressMs = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        progressMs.animateTo(
            targetValue = WrappedSplashMath.TOTAL_DURATION_MS.toFloat(),
            animationSpec = tween(
                durationMillis = WrappedSplashMath.TOTAL_DURATION_MS,
                easing = LinearEasing
            )
        )
        onFinished()
    }

    val t = (progressMs.value / WrappedSplashMath.TOTAL_DURATION_MS.toFloat()).coerceIn(0f, 1f)
    val exitFade = 1f - WrappedSplashMath.smoothStep(t, 0.84f, 1.0f)
    val exitScale = 1f + WrappedSplashMath.smoothStep(t, 0.84f, 1.0f) * 0.06f

    // Keyframe motion beats (0..1 normalized across 2.35s)
    val introRibbon = WrappedSplashMath.smoothStep(t, 0.0f, 0.34f)
    val punchSnap = WrappedSplashMath.easeOutBack(WrappedSplashMath.smoothStep(t, 0.08f, 0.32f))
    val wordSlide = WrappedSplashMath.smoothStep(t, 0.16f, 0.56f)
    val waveFlash = WrappedSplashMath.smoothStep(t, 0.44f, 0.56f) * (1f - WrappedSplashMath.smoothStep(t, 0.60f, 0.72f))
    val logoSettle = WrappedSplashMath.easeOutBack(WrappedSplashMath.smoothStep(t, 0.48f, 0.74f))
    val wordmarkAlpha = WrappedSplashMath.smoothStep(t, 0.56f, 0.74f) * (1f - WrappedSplashMath.smoothStep(t, 0.88f, 1.0f))

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = exitFade
                scaleX = exitScale
                scaleY = exitScale
            }
            .background(palette.backdrop)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        val minDimDp = minOf(maxWidth, maxHeight)
        val emblemSize = (minDimDp * 0.36f).coerceIn(112.dp, 200.dp)
        val echoFontSp = (minDimDp.value * 0.24f).coerceIn(48f, 128f).sp
        val brandFontSp = (minDimDp.value * 0.088f).coerceIn(26f, 44f).sp

        // Layer 1: Wrapped-style diagonal graphic ribbons, pulsing audio rings & halftone dots
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val diag = kotlin.math.sqrt(w * w + h * h)

            // Subtle rotating ambient glow pool behind center
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primary.copy(alpha = 0.20f + 0.14f * sin(t * PI.toFloat())),
                        palette.secondary.copy(alpha = 0.09f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = diag * 0.46f
                ),
                radius = diag * 0.46f,
                center = Offset(cx, cy)
            )

            // Diagonal Wrapped-style bold color-block ribbons slicing cleanly across viewport
            val ribbonThickness = minOf(w, h) * 0.14f
            val ribbonSweep = (introRibbon * 1.15f - 0.15f).coerceIn(-0.2f, 1f)
            val sweepShift = (t - 0.35f) * w * 0.38f

            rotate(degrees = -18f + t * 8f, pivot = Offset(cx, cy)) {
                val topRibbonY = h * 0.18f - (1f - ribbonSweep.coerceAtLeast(0f)) * h * 0.28f
                val botRibbonY = h * 0.72f + (1f - ribbonSweep.coerceAtLeast(0f)) * h * 0.28f
                val ribbonFade = (1f - WrappedSplashMath.smoothStep(t, 0.72f, 0.94f)).coerceIn(0f, 1f)

                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(palette.primary, palette.tertiary)),
                    topLeft = Offset(-diag * 0.2f + sweepShift, topRibbonY),
                    size = Size(diag * 1.4f, ribbonThickness * 0.72f),
                    cornerRadius = CornerRadius(ribbonThickness, ribbonThickness),
                    alpha = 0.92f * ribbonFade
                )

                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(palette.secondary, palette.primary)),
                    topLeft = Offset(-diag * 0.2f - sweepShift * 0.9f, botRibbonY),
                    size = Size(diag * 1.4f, ribbonThickness * 0.62f),
                    cornerRadius = CornerRadius(ribbonThickness, ribbonThickness),
                    alpha = 0.88f * ribbonFade
                )
            }

            // Secondary counter-angled ribbon band (depth layering)
            rotate(degrees = 14f - t * 6f, pivot = Offset(cx, cy)) {
                val midAlpha = (WrappedSplashMath.smoothStep(t, 0.08f, 0.30f) *
                    (1f - WrappedSplashMath.smoothStep(t, 0.56f, 0.76f))).coerceIn(0f, 1f)
                if (midAlpha > 0.01f) {
                    drawRoundRect(
                        color = palette.tertiary,
                        topLeft = Offset(-diag * 0.15f - sweepShift * 0.4f, cy - ribbonThickness * 0.22f),
                        size = Size(diag * 1.3f, ribbonThickness * 0.44f),
                        cornerRadius = CornerRadius(ribbonThickness, ribbonThickness),
                        alpha = midAlpha * 0.32f
                    )
                }
            }

            // Concentric sound-pressure wave rings pulsing from center
            for (rIdx in 0..2) {
                val ringPhase = ((t * 1.6f) - rIdx * 0.24f).coerceIn(0f, 1f)
                if (ringPhase > 0.01f && ringPhase < 0.99f) {
                    val radius = (0.14f + ringPhase * 0.55f) * minOf(w, h)
                    val ringAlpha = (1f - ringPhase) * 0.42f
                    drawCircle(
                        color = (if (rIdx % 2 == 0) palette.primary else palette.tertiary).copy(alpha = ringAlpha),
                        radius = radius,
                        center = Offset(cx, cy),
                        style = Stroke(width = (3.5f - ringPhase * 2f).dp.toPx().coerceAtLeast(1f))
                    )
                }
            }

            // Crisp sparse halftone dot texture (editorial poster feel, ultra cheap to draw)
            val cols = 10
            val rows = 14
            val dx = w / cols
            val dy = h / rows
            val dotAlpha = (0.10f * introRibbon * (1f - WrappedSplashMath.smoothStep(t, 0.65f, 0.95f)))
            if (dotAlpha > 0.005f) {
                for (r in 0..rows) {
                    for (c in 0..cols) {
                        val px = c * dx + if (r % 2 == 0) 0f else dx * 0.5f
                        val py = r * dy
                        val distFrac = (Offset(px, py) - Offset(cx, cy)).getDistance() / (diag * 0.5f)
                        if (distFrac in 0.28f..0.95f) {
                            drawCircle(
                                color = palette.primary.copy(alpha = dotAlpha * distFrac),
                                radius = 1.9.dp.toPx(),
                                center = Offset(px, py)
                            )
                        }
                    }
                }
            }

            // Flowing sine wave ribbon curving horizontally across beat cut
            val waveAlpha = WrappedSplashMath.smoothStep(t, 0.14f, 0.34f) *
                (1f - WrappedSplashMath.smoothStep(t, 0.66f, 0.86f))
            if (waveAlpha > 0.01f) {
                val wavePath = Path()
                val amp = minOf(w, h) * 0.075f * (1f - t * 0.35f)
                val freq = 2.6f
                val phase = t * 9.5f
                val steps = 48
                for (i in 0..steps) {
                    val f = i.toFloat() / steps.toFloat()
                    val x = f * w
                    val y = cy + sin((f * freq * 2f * PI + phase).toDouble()).toFloat() * amp
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                drawPath(
                    path = wavePath,
                    brush = Brush.horizontalGradient(listOf(palette.secondary, palette.tertiary, palette.primary)),
                    style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
                    alpha = waveAlpha * 0.82f
                )
            }

            // Crisp mid-splash editorial color-block iris flash (Wrapped transition beat)
            if (waveFlash > 0.01f) {
                val irisRadius = diag * 0.62f * WrappedSplashMath.smoothStep(t, 0.42f, 0.60f)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            palette.primary.copy(alpha = waveFlash * 0.26f),
                            palette.secondary.copy(alpha = waveFlash * 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = irisRadius.coerceAtLeast(10f)
                    ),
                    radius = irisRadius.coerceAtLeast(10f),
                    center = Offset(cx, cy)
                )
            }
        }

        // Layer 2: Oversized kinetic poster echo typography sliding past behind logo
        val echoAlpha = (WrappedSplashMath.smoothStep(t, 0.12f, 0.26f) *
            (1f - WrappedSplashMath.smoothStep(t, 0.56f, 0.72f))).coerceIn(0f, 1f)
        if (echoAlpha > 0.01f) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = echoAlpha },
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (showYearTag) "2027" else "LISTEN",
                    color = palette.primary.copy(alpha = 0.20f),
                    fontFamily = poppinsFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = echoFontSp,
                    letterSpacing = 4.sp,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer {
                        translationX = (-140f + wordSlide * 180f)
                    }
                )
                Text(
                    text = "ECODOT",
                    color = palette.tertiary.copy(alpha = 0.14f),
                    fontFamily = poppinsFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = echoFontSp,
                    letterSpacing = 6.sp,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer {
                        translationX = (140f - wordSlide * 180f)
                    }
                )
            }
        }

        // Layer 3: Frameless Prism wave hero + bold EcoDot wordmark + rhythmic EQ bars
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val heroScale = if (t < 0.48f) {
                0.76f + 0.30f * punchSnap
            } else {
                1.06f - 0.06f * logoSettle
            }
            val heroAlpha = WrappedSplashMath.smoothStep(t, 0.04f, 0.20f)

            Image(
                painter = painterResource(id = palette.foregroundLogoRes),
                contentDescription = "EcoDot Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(emblemSize)
                    .graphicsLayer {
                        alpha = heroAlpha
                        scaleX = heroScale
                        scaleY = heroScale
                        rotationZ = (1f - punchSnap.coerceIn(0f, 1.2f)) * -6f
                    }
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "EcoDot",
                color = Color.White,
                fontFamily = poppinsFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = brandFontSp,
                letterSpacing = (-0.5).sp,
                modifier = Modifier.graphicsLayer {
                    alpha = wordmarkAlpha
                    translationY = (1f - wordmarkAlpha) * 24f
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = if (showYearTag) "YOUR SOUND · 2027" else "FEEL EVERY BEAT",
                color = palette.primary,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                letterSpacing = 2.6.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = wordmarkAlpha
                    translationY = (1f - wordmarkAlpha) * 18f
                }
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Minimal rhythmic equalizer pulse bars beneath wordmark
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer { alpha = wordmarkAlpha }
            ) {
                val barSeeds = listOf(0.0f, 1.1f, 2.3f, 0.7f, 1.9f)
                barSeeds.forEachIndexed { idx, seed ->
                    val hFrac = 0.35f + 0.65f * ((sin((t * 14f + seed).toDouble()).toFloat() + 1f) * 0.5f)
                    Box(
                        modifier = Modifier
                            .width(3.5.dp)
                            .height((6f + hFrac * 18f).dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (idx == 2) palette.tertiary else palette.primary)
                    )
                }
            }
        }
    }
}
