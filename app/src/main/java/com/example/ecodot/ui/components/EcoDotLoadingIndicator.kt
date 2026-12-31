package com.example.ecodot.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

private const val MORPH_SAMPLES = 120
private const val TWO_PI = 2.0 * PI

/**
 * Spatial expressive easing modeled on Material 3 Expressive motion physics:
 * playful slight overshoot that settles softly into each morphed shape.
 */
private val ExpressiveMorphEasing = CubicBezierEasing(0.38f, 1.21f, 0.22f, 1.0f)

private val ExpressiveShapes: Array<FloatArray> by lazy {
    arrayOf(
        // 0: Soft Burst (8-lobe flower)
        buildNormalizedRadii { theta ->
            0.80f + 0.16f * cos(8.0 * theta).toFloat()
        },
        // 1: Cookie 4-sided (plump clover / squircle)
        buildNormalizedRadii { theta ->
            0.79f + 0.16f * cos(4.0 * theta).toFloat()
        },
        // 2: Rounded Pentagon
        smoothRadii(
            buildNormalizedRadii { theta ->
                regularPolygonRadius(theta, sides = 5, rotation = -PI / 2.0)
            },
            passes = 6
        ),
        // 3: Pill / Capsule Oval (superellipse)
        buildNormalizedRadii { theta ->
            val a = 0.96
            val b = 0.56
            val p = 2.8
            val cx = (abs(cos(theta)) / a).pow(p)
            val cy = (abs(sin(theta)) / b).pow(p)
            (cx + cy).pow(-1.0 / p).toFloat()
        },
        // 4: Sunny (10-lobe scalloped star)
        buildNormalizedRadii { theta ->
            0.85f + 0.11f * cos(10.0 * theta).toFloat()
        },
        // 5: Soft Triangle / Arch (3-lobe reuleaux)
        smoothRadii(
            buildNormalizedRadii { theta ->
                0.78f + 0.18f * cos(3.0 * theta - PI / 2.0).toFloat()
            },
            passes = 2
        ),
        // 6: Cookie 7-sided (organic rounded blossom)
        buildNormalizedRadii { theta ->
            0.83f + 0.12f * cos(7.0 * theta).toFloat()
        }
    )
}

private inline fun buildNormalizedRadii(radiusAt: (Double) -> Float): FloatArray {
    val arr = FloatArray(MORPH_SAMPLES)
    var maxR = 0.0001f
    for (i in 0 until MORPH_SAMPLES) {
        val theta = TWO_PI * i / MORPH_SAMPLES
        val r = radiusAt(theta).coerceAtLeast(0.15f)
        arr[i] = r
        if (r > maxR) maxR = r
    }
    val scale = 0.94f / maxR
    for (i in 0 until MORPH_SAMPLES) {
        arr[i] *= scale
    }
    return arr
}

private fun regularPolygonRadius(theta: Double, sides: Int, rotation: Double): Float {
    val sector = TWO_PI / sides
    val shifted = ((theta - rotation) % sector + sector) % sector - sector / 2.0
    return (cos(sector / 2.0) / cos(shifted)).toFloat()
}

private fun smoothRadii(source: FloatArray, passes: Int): FloatArray {
    var cur = source.copyOf()
    var next = FloatArray(MORPH_SAMPLES)
    repeat(passes) {
        for (i in 0 until MORPH_SAMPLES) {
            val prev = cur[(i - 1 + MORPH_SAMPLES) % MORPH_SAMPLES]
            val curr = cur[i]
            val nxt = cur[(i + 1) % MORPH_SAMPLES]
            next[i] = prev * 0.25f + curr * 0.50f + nxt * 0.25f
        }
        val tmp = cur
        cur = next
        next = tmp
    }
    var maxR = 0.0001f
    for (i in 0 until MORPH_SAMPLES) {
        if (cur[i] > maxR) maxR = cur[i]
    }
    val scale = 0.94f / maxR
    for (i in 0 until MORPH_SAMPLES) {
        cur[i] *= scale
    }
    return cur
}

private val CosTable: FloatArray by lazy {
    FloatArray(MORPH_SAMPLES) { i -> cos(TWO_PI * i / MORPH_SAMPLES).toFloat() }
}

private val SinTable: FloatArray by lazy {
    FloatArray(MORPH_SAMPLES) { i -> sin(TWO_PI * i / MORPH_SAMPLES).toFloat() }
}

/**
 * Material 3 Expressive morphing-shape loading indicator used app-wide in place of
 * standard circular spinner arcs. Cycles smoothly through 7 soft geometric shapes
 * with spring-eased morphing and stepped rotation at 60–120 fps.
 */
@Composable
fun EcoDotLoadingIndicator(
    modifier: Modifier = Modifier.size(44.dp),
    color: Color = LocalEcoDotThemeTokens.current.accent,
    contained: Boolean = false,
    containerColor: Color = LocalEcoDotThemeTokens.current.surfaceElevated
) {
    val shapes = ExpressiveShapes
    val shapeCount = shapes.size
    val transition = rememberInfiniteTransition(label = "ecodot_m3_loading")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = shapeCount.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = shapeCount * 680,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "ecodot_m3_phase"
    )

    val semanticsModifier = modifier.semantics {
        contentDescription = "Loading"
        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    }

    if (contained) {
        Box(
            modifier = semanticsModifier
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            MorphingShapeCanvas(
                phase = phase,
                color = color,
                modifier = Modifier.fillMaxSize(0.68f)
            )
        }
    } else {
        MorphingShapeCanvas(
            phase = phase,
            color = color,
            modifier = semanticsModifier
        )
    }
}

@Composable
private fun MorphingShapeCanvas(
    phase: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val path = remember { Path() }
    val shapes = ExpressiveShapes
    val shapeCount = shapes.size

    Canvas(modifier = modifier) {
        val rawIdx = floor(phase).toInt()
        val fromIdx = ((rawIdx % shapeCount) + shapeCount) % shapeCount
        val toIdx = (fromIdx + 1) % shapeCount
        val localT = phase - floor(phase)

        // Hold briefly on each crisp shape before snapping into the next with spring overshoot
        val holdPortion = 0.22f
        val morphProgress = if (localT <= holdPortion) {
            0f
        } else {
            ExpressiveMorphEasing.transform((localT - holdPortion) / (1f - holdPortion))
        }

        val from = shapes[fromIdx]
        val to = shapes[toIdx]
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val maxRadius = (size.minDimension * 0.5f)
        // Subtle breathe during morph peak
        val breathe = 1f - 0.06f * sin((morphProgress.coerceIn(0f, 1f) * PI).toFloat())
        val baseRotation = phase * 54f + (rawIdx + morphProgress) * 60f

        path.rewind()
        for (i in 0 until MORPH_SAMPLES) {
            val r = (from[i] + (to[i] - from[i]) * morphProgress) * maxRadius * breathe
            val x = cx + r * CosTable[i]
            val y = cy + r * SinTable[i]
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()

        rotate(degrees = baseRotation, pivot = androidx.compose.ui.geometry.Offset(cx, cy)) {
            drawPath(path = path, color = color)
        }
    }
}

/**
 * Custom Material 3 Expressive Pull-To-Refresh badge rendering [EcoDotLoadingIndicator]
 * inside a soft elevated circular pill.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcoDotPullToRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalEcoDotThemeTokens.current.surfaceElevated,
    color: Color = LocalEcoDotThemeTokens.current.accent
) {
    val fraction = state.distanceFraction.coerceIn(0f, 1.35f)
    if (!isRefreshing && fraction <= 0.01f) return

    val visualScale = if (isRefreshing) 1f else fraction.coerceIn(0.3f, 1f)
    val visualAlpha = if (isRefreshing) 1f else (fraction * 1.4f).coerceIn(0f, 1f)
    val offsetY = if (isRefreshing) 28f else (fraction * 60f - 20f).coerceAtMost(44f)

    Box(
        modifier = modifier
            .graphicsLayer {
                translationY = offsetY * density
                scaleX = visualScale
                scaleY = visualScale
                alpha = visualAlpha
            }
            .size(44.dp)
            .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        if (isRefreshing) {
            EcoDotLoadingIndicator(
                color = color,
                modifier = Modifier.size(26.dp)
            )
        } else {
            // Static-to-morphing pull preview driven directly by drag fraction
            MorphingShapeCanvas(
                phase = fraction * 3.2f,
                color = color,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}
