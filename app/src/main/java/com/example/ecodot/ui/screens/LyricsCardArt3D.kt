package com.example.ecodot.ui.screens

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal const val CARD_TWO_PI = (2.0 * PI).toFloat()

internal data class FloatingMote(
    val xSeed: Float,
    val ySeed: Float,
    val speed: Float,
    val size: Float,
    val phase: Float
)

internal fun buildCardMotes(count: Int, seed: Long = 7331L): List<FloatingMote> {
    var s = seed
    fun nextFloat(): Float {
        s = (s * 6364136223846793005L + 1442695040888963407L)
        return ((s ushr 40) and 0xFFFFFF).toFloat() / 0x1000000.toFloat()
    }
    return List(count) {
        FloatingMote(
            xSeed = nextFloat(),
            ySeed = nextFloat(),
            speed = 0.42f + nextFloat() * 0.85f,
            size = 0.5f + nextFloat() * 1.0f,
            phase = nextFloat() * CARD_TWO_PI
        )
    }
}

/**
 * Live 60fps atmospheric overlays drawn ON TOP of the photorealistic 3D CGI backdrops:
 * drifting cherry petals, shimmering sunlit dust motes, star lens flares, rainlight bokeh,
 * iridescent prism particles, and dynamic album-art color aura.
 */
internal fun DrawScope.drawCardLiveOverlaysCompose(
    themePreset: CardThemePreset?,
    seedColor: Color,
    drift: Float,
    pulse: Float,
    motes: List<FloatingMote>,
    parallaxOffset: Offset
) {
    val w = size.width
    val h = size.height
    val angle = drift * CARD_TWO_PI
    val px = parallaxOffset.x
    val py = parallaxOffset.y

    when (themePreset) {
        CardThemePreset.SAKURA_BLOOM -> {
            // Vivid drifting pink-pearl sakura petals crossing the foreground edges
            val shX = 2.dp.toPx()
            val shY = 3.dp.toPx()
            motes.take(8).forEachIndexed { idx, m ->
                val t = (drift * (0.48f + m.speed * 0.42f) + m.ySeed) % 1f
                val tx = w * (1.10f - t * 1.28f + 0.04f * sin(angle * 2f + m.phase)) + px * (0.9f + m.size)
                val ty = h * (t * 1.12f - 0.06f + (m.xSeed - 0.5f) * 0.48f).coerceIn(-0.08f, 1.08f) + py * (0.8f + m.size)
                val rot = (drift * 240f * (if (idx % 2 == 0) 1f else -1f) + idx * 49f) % 360f
                val len = min(w, h) * (0.028f + m.size * 0.020f)
                val alpha = (0.55f + m.size * 0.35f) * (1f - kotlin.math.abs(t - 0.5f) * 1.05f).coerceIn(0.28f, 1f)
                drawFloatingPetalCompose(Offset(tx, ty), len, rot, alpha, shX, shY)
            }
            // Sparkling white star flares pulsing over the 3D crystal glints
            drawLensFlareCompose(Offset(w * 0.11f + px * 0.9f, h * 0.10f + py * 0.9f), (10f + 4f * pulse).dp.toPx(), Color.White.copy(alpha = 0.78f + 0.22f * pulse))
            drawLensFlareCompose(Offset(w * 0.89f + px * 0.9f, h * 0.88f + py * 0.9f), (9f + 4f * (1f - pulse)).dp.toPx(), Color.White.copy(alpha = 0.72f + 0.24f * (1f - pulse)))
            // Soft warm pearl-gold shimmer motes
            motes.drop(8).take(8).forEach { m ->
                val tw = 0.22f + 0.78f * ((sin(angle * 3f + m.phase) + 1f) * 0.5f)
                drawCircle(Color(0xFFFFF5FA).copy(alpha = tw * 0.55f), (1.1f + m.size * 1.3f).dp.toPx(), Offset(w * m.xSeed + px * 0.6f, h * m.ySeed + py * 0.6f))
            }
        }

        CardThemePreset.PAPER_JOURNAL -> {
            // Animated warm diagonal afternoon window sunbeam breathing softly over the cream-rose 3D scene
            val beamShift = w * 0.05f * sin(angle)
            val beamPath = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.02f + beamShift, 0f)
                lineTo(w * 0.34f + beamShift, 0f)
                lineTo(w * 0.04f + beamShift, h)
                lineTo(-w * 0.20f + beamShift, h)
                close()
            }
            drawPath(
                beamPath,
                brush = Brush.verticalGradient(
                    listOf(Color(0xFFFFF9EE).copy(alpha = 0.28f + 0.10f * pulse), Color.Transparent)
                )
            )
            // Floating sunlit golden dust motes drifting lazily through the beam
            motes.take(12).forEach { m ->
                val mx = w * ((m.xSeed + 0.04f * sin(angle + m.phase)).coerceIn(0.04f, 0.96f)) + px * 0.5f
                val my = h * ((m.ySeed - drift * 0.16f * m.speed + 1f) % 1f) + py * 0.5f
                val tw = 0.28f + 0.72f * ((sin(angle * 2.5f + m.phase) + 1f) * 0.5f)
                drawCircle(Color(0xFFFFFBF2).copy(alpha = tw * 0.65f), (1.0f + m.size * 1.2f).dp.toPx(), Offset(mx, my))
            }
            // Subtle sparkle glints dancing over the rose-gold headphones & hearts
            drawLensFlareCompose(Offset(w * 0.74f + px, h * 0.12f + py), (8f + 3f * pulse).dp.toPx(), Color(0xFFFFF7EC).copy(alpha = 0.85f))
            drawLensFlareCompose(Offset(w * 0.14f + px, h * 0.82f + py), (7f + 3f * (1f - pulse)).dp.toPx(), Color(0xFFFFE5EE).copy(alpha = 0.80f))
        }

        CardThemePreset.MIDNIGHT_SKETCH -> {
            // Soft diagonal electric-blue rain bokeh streaks gliding across the 3D sapphire scene
            for (i in 0 until 10) {
                val t = (drift * (1.25f + (i % 3) * 0.45f) + i * 0.14f) % 1f
                val sx = w * ((i * 0.12f + 0.05f) - t * 0.14f)
                val sy = h * (t * 1.25f - 0.15f)
                val len = 18.dp.toPx() + (i % 3) * 12.dp.toPx()
                drawLine(
                    brush = Brush.linearGradient(
                        listOf(Color.Transparent, Color(0xFF9DE6FF).copy(alpha = 0.22f), Color.Transparent),
                        Offset(sx, sy),
                        Offset(sx - len * 0.20f, sy + len)
                    ),
                    Offset(sx, sy),
                    Offset(sx - len * 0.20f, sy + len),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            // Twinkling cyan crystal star flares around headphones & tulips
            drawLensFlareCompose(Offset(w * 0.72f + px, h * 0.08f + py), (9f + 4f * pulse).dp.toPx(), Color(0xFF8CF2FF).copy(alpha = 0.85f))
            drawLensFlareCompose(Offset(w * 0.90f + px, h * 0.82f + py), (8f + 3.5f * (1f - pulse)).dp.toPx(), Color(0xFFC2F0FF).copy(alpha = 0.78f))
            motes.take(12).forEach { m ->
                val tw = 0.2f + 0.8f * ((sin(angle * 3.5f + m.phase) + 1f) * 0.5f)
                drawCircle(Color(0xFFB5ECFF).copy(alpha = tw * 0.62f), (0.9f + m.size * 1.2f).dp.toPx(), Offset(w * m.xSeed + px * 0.6f, h * m.ySeed + py * 0.6f))
            }
        }

        CardThemePreset.CELESTIAL_GOLD -> {
            // Radiant breathing golden aura pulsing around the sculpted 24k gold crescent moon
            val moonAuraC = Offset(w * 0.84f + px * 0.8f, h * 0.13f + py * 0.8f)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFE292).copy(alpha = 0.22f + 0.12f * pulse), Color.Transparent),
                    center = moonAuraC,
                    radius = w * 0.44f
                )
            )
            // Sparkling gold lens flares over the crystal stars
            drawLensFlareCompose(Offset(w * 0.10f + px, h * 0.10f + py), (10f + 4.5f * pulse).dp.toPx(), Color(0xFFFFF4CC).copy(alpha = 0.90f))
            drawLensFlareCompose(Offset(w * 0.91f + px, h * 0.26f + py), (8f + 3.5f * (1f - pulse)).dp.toPx(), Color(0xFFFFE6A0).copy(alpha = 0.82f))
            drawLensFlareCompose(Offset(w * 0.12f + px, h * 0.89f + py), (7f + 3f * pulse).dp.toPx(), Color(0xFFFFF0C2).copy(alpha = 0.78f))
            // Slowly drifting 24k golden stardust motes
            motes.forEach { m ->
                val dy = h * ((m.ySeed - drift * 0.12f * m.speed + 1f) % 1f)
                val tw = 0.18f + 0.82f * ((sin(angle * 4f + m.phase) + 1f) * 0.5f)
                drawCircle(Color(0xFFFFE8A8).copy(alpha = tw * 0.72f), (0.85f + m.size * 1.25f).dp.toPx(), Offset(w * m.xSeed + px * 0.7f, dy + py * 0.7f))
            }
        }

        CardThemePreset.SONIC_AURA -> {
            // Dynamic album-art seed aura glow harmonizing the 3D liquid-glass render to EVERY track!
            if (seedColor != Color.Unspecified && seedColor != Color.Transparent && seedColor.luminance() >= 0.03f) {
                val c1 = Offset(w * (0.20f + 0.10f * cos(angle)) + px * 0.8f, h * (0.18f + 0.08f * sin(angle)) + py * 0.8f)
                val c2 = Offset(w * (0.82f - 0.10f * sin(angle)) - px * 0.6f, h * (0.82f - 0.08f * cos(angle)) - py * 0.6f)
                drawRect(brush = Brush.radialGradient(listOf(seedColor.copy(alpha = 0.34f + 0.10f * pulse), Color.Transparent), c1, w * 0.78f))
                drawRect(brush = Brush.radialGradient(listOf(seedColor.copy(alpha = 0.24f + 0.08f * (1f - pulse)), Color.Transparent), c2, w * 0.72f))
            }
            // Subtle breathing holographic ripple around the bottom-right ribbon
            val rOrigin = Offset(w * 0.84f + px, h * 0.88f + py)
            for (i in 0..1) {
                val p = (drift * 1.8f + i * 0.5f) % 1f
                drawCircle(Color(0xFF9DF7FF).copy(alpha = (1f - p) * 0.24f), w * (0.10f + p * 0.28f), rOrigin, style = Stroke(1.3.dp.toPx()))
            }
            drawLensFlareCompose(Offset(w * 0.78f + px, h * 0.13f + py), (8f + 3.5f * pulse).dp.toPx(), Color(0xFFB3FAFF).copy(alpha = 0.85f))
            motes.take(12).forEach { m ->
                val tw = 0.25f + 0.75f * ((sin(angle * 3.5f + m.phase) + 1f) * 0.5f)
                drawCircle(Color.White.copy(alpha = tw * 0.58f), (0.9f + m.size * 1.15f).dp.toPx(), Offset(w * m.xSeed + px * 0.6f, h * m.ySeed + py * 0.6f))
            }
        }

        null -> {
            // Subtle living key-light sparkle on solid matte color cards
            val c = Offset(w * (0.18f + 0.08f * sin(angle)) + px * 0.5f, h * (0.14f + 0.06f * cos(angle)) + py * 0.5f)
            drawRect(brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.16f + 0.06f * pulse), Color.Transparent), c, w * 0.82f))
        }
    }
}

private fun DrawScope.drawFloatingPetalCompose(center: Offset, len: Float, rotDeg: Float, alpha: Float, shX: Float, shY: Float) {
    withTransform({
        translate(center.x + shX, center.y + shY)
        rotate(rotDeg, Offset.Zero)
    }) {
        val sh = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, 0f)
            cubicTo(-len * 0.56f, -len * 0.35f, -len * 0.45f, -len, 0f, -len * 0.96f)
            cubicTo(len * 0.45f, -len, len * 0.56f, -len * 0.35f, 0f, 0f)
        }
        drawPath(sh, Color(0xFF7D1942).copy(alpha = 0.14f * alpha))
    }
    withTransform({
        translate(center.x, center.y)
        rotate(rotDeg, Offset.Zero)
    }) {
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, 0f)
            cubicTo(-len * 0.56f, -len * 0.35f, -len * 0.45f, -len, 0f, -len * 0.96f)
            cubicTo(len * 0.45f, -len, len * 0.56f, -len * 0.35f, 0f, 0f)
        }
        drawPath(
            p,
            brush = Brush.verticalGradient(
                listOf(Color(0xFFFFFFFF).copy(alpha = alpha), Color(0xFFFFB2D4).copy(alpha = alpha)),
                -len, 0f
            )
        )
    }
}

private fun DrawScope.drawLensFlareCompose(center: Offset, r: Float, color: Color) {
    drawCircle(
        brush = Brush.radialGradient(listOf(color.copy(alpha = color.alpha * 0.55f), Color.Transparent), center, r * 1.4f),
        radius = r * 1.4f,
        center = center
    )
    val star = androidx.compose.ui.graphics.Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x + r * 0.12f, center.y - r * 0.12f, center.x + r, center.y)
        quadraticTo(center.x + r * 0.12f, center.y + r * 0.12f, center.x, center.y + r)
        quadraticTo(center.x - r * 0.12f, center.y + r * 0.12f, center.x - r, center.y)
        quadraticTo(center.x - r * 0.12f, center.y - r * 0.12f, center.x, center.y - r)
        close()
    }
    drawPath(star, color)
}

/**
 * Glossy 3D puffy heart anchored beside emotional lyric words (e.g. "heart", "love", "dil").
 */
internal fun DrawScope.draw3DMiniHeartCompose(
    center: Offset,
    r: Float,
    rotDeg: Float,
    topColor: Color,
    midColor: Color,
    deepColor: Color,
    shX: Float,
    shY: Float
) {
    fun heart() = androidx.compose.ui.graphics.Path().apply {
        moveTo(0f, r * 0.86f)
        cubicTo(-r * 1.24f, r * 0.08f, -r * 0.98f, -r * 1.00f, 0f, -r * 0.30f)
        cubicTo(r * 0.98f, -r * 1.00f, r * 1.24f, r * 0.08f, 0f, r * 0.86f)
        close()
    }
    withTransform({ translate(center.x + shX, center.y + shY); rotate(rotDeg, Offset.Zero) }) {
        drawPath(heart(), Color.Black.copy(alpha = 0.22f))
    }
    withTransform({ translate(center.x, center.y); rotate(rotDeg, Offset.Zero) }) {
        drawPath(
            heart(),
            brush = Brush.radialGradient(listOf(topColor, midColor, deepColor), Offset(-r * 0.32f, -r * 0.36f), r * 1.75f)
        )
        drawCircle(Color.White.copy(alpha = 0.78f), r * 0.18f, Offset(-r * 0.30f, -r * 0.42f))
    }
}

/**
 * Hand-drawn glowing crayon/marker underline matching Reference Image 2 ("I just wanna / be yours").
 */
internal fun DrawScope.drawCrayonUnderlineCompose(
    startX: Float,
    endX: Float,
    y: Float,
    color: Color,
    progress: Float
) {
    val clamped = progress.coerceIn(0f, 1f)
    if (clamped <= 0.01f || endX <= startX) return
    val drawEnd = startX + (endX - startX) * clamped
    val steps = 16
    val dx = (drawEnd - startX) / steps
    val pMain = androidx.compose.ui.graphics.Path()
    val pWisp = androidx.compose.ui.graphics.Path()
    for (i in 0..steps) {
        val x = startX + i * dx
        val w1 = sin(i * 1.45f) * 1.1.dp.toPx()
        val w2 = cos(i * 2.15f) * 0.85.dp.toPx()
        if (i == 0) {
            pMain.moveTo(x, y + w1)
            pWisp.moveTo(x, y + 1.4.dp.toPx() + w2)
        } else {
            pMain.lineTo(x, y + w1)
            pWisp.lineTo(x, y + 1.4.dp.toPx() + w2)
        }
    }
    drawPath(pMain, color = color.copy(alpha = 0.36f), style = Stroke(width = 7.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(pMain, color = color.copy(alpha = 0.96f), style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(pWisp, color = color.copy(alpha = 0.65f), style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// ── Native 1080px PNG Helpers ────────────────────────────────────────────────

internal fun draw3DMiniHeartNative(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    r: Float,
    rotDeg: Float,
    topColor: Color,
    midColor: Color,
    deepColor: Color
) {
    fun heart() = Path().apply {
        moveTo(0f, r * 0.86f)
        cubicTo(-r * 1.24f, r * 0.08f, -r * 0.98f, -r * 1.00f, 0f, -r * 0.30f)
        cubicTo(r * 0.98f, -r * 1.00f, r * 1.24f, r * 0.08f, 0f, r * 0.86f)
        close()
    }
    canvas.save()
    canvas.translate(cx + r * 0.16f, cy + r * 0.30f)
    canvas.rotate(rotDeg)
    canvas.drawPath(heart(), Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.argb(56, 0, 0, 0) })
    canvas.restore()

    canvas.save()
    canvas.translate(cx, cy)
    canvas.rotate(rotDeg)
    canvas.drawPath(heart(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.RadialGradient(-r * 0.32f, -r * 0.36f, r * 1.75f, intArrayOf(topColor.toArgb(), midColor.toArgb(), deepColor.toArgb()), null, android.graphics.Shader.TileMode.CLAMP)
    })
    canvas.drawCircle(-r * 0.30f, -r * 0.42f, r * 0.18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.argb(200, 255, 255, 255) })
    canvas.restore()
}

internal fun drawCrayonUnderlineNative(canvas: Canvas, sx: Float, ex: Float, y: Float, color: Color) {
    if (ex <= sx) return
    val steps = 16
    val dx = (ex - sx) / steps
    val pMain = Path()
    val pWisp = Path()
    for (i in 0..steps) {
        val x = sx + i * dx
        val w1 = sin(i * 1.45f) * 3.4f
        val w2 = cos(i * 2.15f) * 2.6f
        if (i == 0) {
            pMain.moveTo(x, y + w1)
            pWisp.moveTo(x, y + 4.4f + w2)
        } else {
            pMain.lineTo(x, y + w1)
            pWisp.lineTo(x, y + 4.4f + w2)
        }
    }
    canvas.drawPath(pMain, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 22f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; this.color = color.copy(alpha = 0.36f).toArgb() })
    canvas.drawPath(pMain, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 9.5f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; this.color = color.copy(alpha = 0.96f).toArgb() })
    canvas.drawPath(pWisp, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4.8f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; this.color = color.copy(alpha = 0.65f).toArgb() })
}
