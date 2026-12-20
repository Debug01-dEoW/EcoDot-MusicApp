package com.example.ecodot.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val SAMPLE_COUNT = 128
private const val TWO_PI = (2.0 * PI).toFloat()

// Material 3 Expressive spring-overshoot easing (snappy morph with gentle playful bounce)
private val ExpressiveMorphEasing = CubicBezierEasing(0.36f, 1.48f, 0.58f, 1.0f)

/**
 * Material 3 Expressive / Play Store-style morphing shape loading indicator.
 * Cycles smoothly with springy snaps and rotation through soft geometric Material shapes:
 * Soft Burst -> Rounded Gem -> Pill -> 4-Leaf Clover -> Soft Pentagon -> Scallop.
 */
@Composable
fun EcoDotSymbolLoader(
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
    accentColor: Color = LocalEcoDotThemeTokens.current.accent,
    secondaryColor: Color = accentColor.copy(alpha = 0.14f),
    contained: Boolean = true,
    label: String? = null
) {
    val tokens = LocalEcoDotThemeTokens.current
    val shapes = remember { buildExpressiveShapes() }
    val shapeCount = shapes.size
    val morphPath = remember { Path() }
    val cosTable = remember {
        FloatArray(SAMPLE_COUNT) { i -> cos((i.toFloat() / SAMPLE_COUNT) * TWO_PI) }
    }
    val sinTable = remember {
        FloatArray(SAMPLE_COUNT) { i -> sin((i.toFloat() / SAMPLE_COUNT) * TWO_PI) }
    }

    val durationPerShapeMs = 680
    val transition = rememberInfiniteTransition(label = "ecodot_expressive_loader")
    val timeline by transition.animateFloat(
        initialValue = 0f,
        targetValue = shapeCount.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = shapeCount * durationPerShapeMs,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "expressive_shape_timeline"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val containerRadius = minOf(this.size.width, this.size.height) / 2f

            if (contained) {
                drawCircle(
                    color = secondaryColor,
                    radius = containerRadius,
                    center = Offset(cx, cy)
                )
            }

            val index = timeline.toInt().coerceIn(0, shapeCount - 1)
            val nextIndex = (index + 1) % shapeCount
            val rawFrac = timeline - index

            // Morph happens over the first 62% of each beat with expressive overshoot, then settles briefly
            val morphWindow = (rawFrac / 0.62f).coerceIn(0f, 1f)
            val eased = ExpressiveMorphEasing.transform(morphWindow)

            // Signature Play Store rotation: gentle continuous drift + discrete spring step per morph
            // 6 shapes * 60 deg = 360 deg so the infinite loop wraps seamlessly with zero jump
            val baseDriftDeg = (timeline / shapeCount.toFloat()) * 360f
            val stepSpinDeg = (index + eased) * (360f / shapeCount.toFloat())
            val totalRotationDeg = baseDriftDeg + stepSpinDeg

            val shapeRadius = if (contained) containerRadius * 0.62f else containerRadius * 0.88f
            val fromShape = shapes[index]
            val toShape = shapes[nextIndex]

            morphPath.reset()
            for (i in 0 until SAMPLE_COUNT) {
                val r = (fromShape[i] + (toShape[i] - fromShape[i]) * eased) * shapeRadius
                val x = cx + cosTable[i] * r
                val y = cy + sinTable[i] * r
                if (i == 0) {
                    morphPath.moveTo(x, y)
                } else {
                    morphPath.lineTo(x, y)
                }
            }
            morphPath.close()

            rotate(degrees = totalRotationDeg, pivot = Offset(cx, cy)) {
                drawPath(path = morphPath, color = accentColor)
            }
        }

        if (!label.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = label,
                color = tokens.textSecondary,
                fontFamily = InterFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.3.sp
            )
        }
    }
}

private fun buildExpressiveShapes(): List<FloatArray> {
    // 1. Soft Burst (7-petal rounded star)
    val softBurst = FloatArray(SAMPLE_COUNT) { i ->
        val theta = (i.toFloat() / SAMPLE_COUNT) * TWO_PI
        0.80f + 0.20f * cos(7f * theta)
    }

    // 2. Rounded Gem / Diamond (soft superellipse rotated 45 deg)
    val roundedDiamond = FloatArray(SAMPLE_COUNT) { i ->
        val theta = (i.toFloat() / SAMPLE_COUNT) * TWO_PI - (PI / 4.0).toFloat()
        val p = 2.15f
        val denom = (abs(cos(theta)).pow(p) + abs(sin(theta)).pow(p)).pow(1f / p)
        (0.92f / denom.coerceAtLeast(0.5f)).coerceIn(0.65f, 1.04f)
    }

    // 3. Soft Pill / Oval
    val pill = FloatArray(SAMPLE_COUNT) { i ->
        val theta = (i.toFloat() / SAMPLE_COUNT) * TWO_PI
        val rx = 1.02f
        val ry = 0.62f
        val c = cos(theta) / rx
        val s = sin(theta) / ry
        1f / sqrt(c * c + s * s)
    }

    // 4. Cookie-4 (4-leaf rounded clover)
    val clover = FloatArray(SAMPLE_COUNT) { i ->
        val theta = (i.toFloat() / SAMPLE_COUNT) * TWO_PI
        0.80f + 0.20f * cos(4f * theta)
    }

    // 5. Soft Pentagon
    val pentagon = FloatArray(SAMPLE_COUNT) { i ->
        val theta = (i.toFloat() / SAMPLE_COUNT) * TWO_PI
        val sector = TWO_PI / 5f
        val local = ((theta % sector) + sector) % sector - sector / 2f
        // Dampened polygon radius gives plush rounded corners matching M3 Expressive
        val sharp = cos(sector / 2f) / cos(local * 0.78f)
        (sharp * 0.96f).coerceIn(0.72f, 1.0f)
    }

    // 6. Scallop / Sunny (9-lobe rounded cookie)
    val scallop = FloatArray(SAMPLE_COUNT) { i ->
        val theta = (i.toFloat() / SAMPLE_COUNT) * TWO_PI
        0.86f + 0.14f * cos(9f * theta)
    }

    return listOf(softBurst, roundedDiamond, pill, clover, pentagon, scallop)
}
