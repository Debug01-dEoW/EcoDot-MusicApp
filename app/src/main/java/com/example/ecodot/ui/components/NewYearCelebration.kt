package com.example.ecodot.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.poppinsFamily
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

enum class NewYearPhase {
    HIDDEN,
    COUNTDOWN,
    CELEBRATION
}

@Immutable
data class FireworkBurstSpec(
    val xFrac: Float,
    val peakYFrac: Float,
    val launchDelaySec: Float,
    val particleCount: Int,
    val radiusFrac: Float,
    val isGold: Boolean
)

@Immutable
data class ConfettiPieceSpec(
    val xFrac: Float,
    val startDelaySec: Float,
    val speedFracPerSec: Float,
    val swayAmpDp: Float,
    val swayFreqHz: Float,
    val spinRadPerSec: Float,
    val widthDp: Float,
    val heightDp: Float,
    val isGold: Boolean,
    val phaseRad: Float
)

/**
 * Pure date-gating, countdown formatting, and particle math for EcoDot's New Year 2027 event.
 * Active strictly from Dec 31 through Jan 2 (auto-hides Jan 3+).
 */
object NewYearCelebrationMath {

    const val TARGET_YEAR = 2027

    fun resolvePhase(
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        targetYear: Int = TARGET_YEAR
    ): NewYearPhase {
        val date = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val eve = LocalDate.of(targetYear - 1, 12, 31)
        val day1 = LocalDate.of(targetYear, 1, 1)
        val day2 = LocalDate.of(targetYear, 1, 2)
        return when (date) {
            eve -> NewYearPhase.COUNTDOWN
            day1, day2 -> NewYearPhase.CELEBRATION
            else -> NewYearPhase.HIDDEN
        }
    }

    fun remainingMsToMidnight(
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        targetYear: Int = TARGET_YEAR
    ): Long {
        val targetMs = LocalDate.of(targetYear, 1, 1)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()
        return (targetMs - nowMs).coerceAtLeast(0L)
    }

    fun formatCountdown(remainingMs: Long): String {
        val totalSec = (remainingMs.coerceAtLeast(0L) + 999L) / 1000L
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            "%02d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    fun buildFireworkBursts(seed: Int = 2027): List<FireworkBurstSpec> {
        var s = seed.toLong() and 0xFFFFFFFFL
        fun next(): Float {
            s = (s * 1664525L + 1013904223L) and 0xFFFFFFFFL
            return ((s ushr 8) and 0xFFFFFFL).toFloat() / 0x1000000L.toFloat()
        }
        return listOf(
            FireworkBurstSpec(0.24f + next() * 0.08f, 0.22f + next() * 0.07f, 0.05f, 22, 0.16f, true),
            FireworkBurstSpec(0.70f + next() * 0.09f, 0.19f + next() * 0.07f, 0.55f, 20, 0.15f, false),
            FireworkBurstSpec(0.47f + next() * 0.08f, 0.16f + next() * 0.06f, 1.15f, 26, 0.19f, true),
            FireworkBurstSpec(0.30f + next() * 0.08f, 0.26f + next() * 0.07f, 1.85f, 18, 0.14f, false),
            FireworkBurstSpec(0.68f + next() * 0.08f, 0.24f + next() * 0.07f, 2.45f, 22, 0.17f, true)
        )
    }

    fun buildConfettiField(count: Int = 38, seed: Int = 20270101): List<ConfettiPieceSpec> {
        var s = seed.toLong() and 0xFFFFFFFFL
        fun next(): Float {
            s = (s * 1664525L + 1013904223L) and 0xFFFFFFFFL
            return ((s ushr 8) and 0xFFFFFFL).toFloat() / 0x1000000L.toFloat()
        }
        return List(count) { idx ->
            ConfettiPieceSpec(
                xFrac = next(),
                startDelaySec = next() * 2.1f,
                speedFracPerSec = 0.13f + next() * 0.11f,
                swayAmpDp = 10f + next() * 14f,
                swayFreqHz = 0.55f + next() * 0.65f,
                spinRadPerSec = (if (idx % 2 == 0) 1f else -1f) * (2.6f + next() * 3.8f),
                widthDp = 3.2f + next() * 2.6f,
                heightDp = 6.2f + next() * 4.4f,
                isGold = idx % 3 != 0,
                phaseRad = next() * 6.283185f
            )
        }
    }
}

private val ChampagneGold = Color(0xFFE6C67A)
private val ChampagneHighlight = Color(0xFFFFF2C6)
private val ChampagneSilver = Color(0xFFE2E8F0)

/**
 * Container-free, hairline-refined midnight countdown strip rendered on Home strictly Dec 31 -> Jan 2.
 * Reuses the app's seasonal toggle so users can hide it cleanly.
 */
@Composable
fun NewYearCountdownStrip(
    enabled: Boolean,
    onMidnightOrReplayBurst: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val tokens = LocalEcoDotThemeTokens.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var triggeredMidnight by remember { mutableLongStateOf(0L) }

    val phase = remember(nowMs) { NewYearCelebrationMath.resolvePhase(nowMs) }
    if (phase == NewYearPhase.HIDDEN) return

    LaunchedEffect(phase) {
        if (phase == NewYearPhase.COUNTDOWN) {
            while (true) {
                delay(1_000L)
                val updated = System.currentTimeMillis()
                val prevPhase = NewYearCelebrationMath.resolvePhase(nowMs)
                nowMs = updated
                val nextPhase = NewYearCelebrationMath.resolvePhase(updated)
                if (prevPhase == NewYearPhase.COUNTDOWN && nextPhase == NewYearPhase.CELEBRATION && triggeredMidnight == 0L) {
                    triggeredMidnight = updated
                    onMidnightOrReplayBurst()
                }
            }
        }
    }

    val remainingMs = remember(nowMs, phase) {
        if (phase == NewYearPhase.COUNTDOWN) NewYearCelebrationMath.remainingMsToMidnight(nowMs) else 0L
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(enabled = phase == NewYearPhase.CELEBRATION) { onMidnightOrReplayBurst() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(listOf(ChampagneHighlight, ChampagneGold))
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (phase == NewYearPhase.COUNTDOWN) "New Year’s Eve" else "Happy 2027",
                    color = ChampagneHighlight,
                    fontFamily = poppinsFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp
                )
            }

            if (phase == NewYearPhase.COUNTDOWN) {
                Text(
                    text = "${NewYearCelebrationMath.formatCountdown(remainingMs)} to ${NewYearCelebrationMath.TARGET_YEAR}",
                    color = ChampagneGold,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    letterSpacing = 0.4.sp
                )
            } else {
                Text(
                    text = "Tap for fireworks",
                    color = tokens.textSecondary,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp
                )
            }
        }
        HorizontalDivider(
            color = ChampagneGold.copy(alpha = 0.24f),
            thickness = 0.6.dp
        )
    }
}

/**
 * Lightweight champagne-gold & silver fireworks + confetti overlay drawn on Canvas.
 * Runs automatically once when opening on Jan 1-2 or at midnight (and on replay taps),
 * then stops cleanly after ~7.5 seconds for 0% idle CPU/GPU usage.
 */
@Composable
fun NewYearFireworksOverlay(
    enabled: Boolean,
    burstTrigger: Int,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val phase = remember { NewYearCelebrationMath.resolvePhase(System.currentTimeMillis()) }
    if (phase == NewYearPhase.HIDDEN && burstTrigger <= 0) return

    val activeKey = if (phase == NewYearPhase.CELEBRATION || burstTrigger > 0) burstTrigger else -1
    if (activeKey < 0) return

    val bursts = remember(activeKey) { NewYearCelebrationMath.buildFireworkBursts(seed = 2027 + activeKey * 19) }
    val confetti = remember(activeKey) { NewYearCelebrationMath.buildConfettiField(count = 38, seed = 202701 + activeKey * 31) }

    var elapsedSec by remember(activeKey) { mutableFloatStateOf(0f) }
    val totalDurationSec = 7.4f

    LaunchedEffect(activeKey, enabled) {
        elapsedSec = 0f
        var lastNanos = 0L
        while (elapsedSec < totalDurationSec) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos).coerceIn(0L, 50_000_000L)) / 1_000_000_000f
                    elapsedSec += dt
                }
                lastNanos = frameNanos
            }
        }
    }

    if (elapsedSec >= totalDurationSec) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas
        val t = elapsedSec

        // 1. Fireworks bursts (rising trail -> radial champagne-gold/silver bloom)
        for (b in bursts) {
            val localT = t - b.launchDelaySec
            if (localT < 0f || localT > 2.3f) continue
            val cx = b.xFrac * w
            val peakY = b.peakYFrac * h

            if (localT < 0.42f) {
                val p = localT / 0.42f
                val ry = h * 0.56f + (peakY - h * 0.56f) * (1f - (1f - p) * (1f - p))
                val trailColor = if (b.isGold) ChampagneGold else ChampagneSilver
                drawLine(
                    brush = Brush.verticalGradient(
                        listOf(Color.Transparent, trailColor.copy(alpha = 0.7f)),
                        startY = ry + 36.dp.toPx(),
                        endY = ry
                    ),
                    start = Offset(cx, ry + 36.dp.toPx()),
                    end = Offset(cx, ry),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            } else {
                val bt = (localT - 0.42f) / 1.88f
                val ease = 1f - (1f - bt) * (1f - bt) * (1f - bt)
                val alpha = (1f - bt).coerceIn(0f, 1f)
                val maxR = b.radiusFrac * minOf(w, h)
                val baseColor = if (b.isGold) ChampagneGold else ChampagneSilver
                val coreColor = if (b.isGold) ChampagneHighlight else Color.White

                // Soft central bloom flash early in burst
                if (bt < 0.35f) {
                    val flashA = (1f - bt / 0.35f) * 0.32f
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(coreColor.copy(alpha = flashA), Color.Transparent),
                            center = Offset(cx, peakY),
                            radius = maxR * 0.75f
                        ),
                        radius = maxR * 0.75f,
                        center = Offset(cx, peakY)
                    )
                }

                for (i in 0 until b.particleCount) {
                    val angle = (i.toFloat() / b.particleCount.toFloat()) * 6.283185f
                    val ringScale = if (i % 2 == 0) 1f else 0.62f
                    val dist = ease * maxR * ringScale
                    val gravityY = bt * bt * 26.dp.toPx()
                    val px = cx + cos(angle) * dist
                    val py = peakY + sin(angle) * dist + gravityY
                    val dotR = ((if (i % 2 == 0) 2.2f else 1.5f) * (1f - bt * 0.45f)).dp.toPx()
                    drawCircle(
                        color = lerpColor(coreColor, baseColor, bt * 0.6f).copy(alpha = alpha * 0.90f),
                        radius = dotR,
                        center = Offset(px, py)
                    )
                }
            }
        }

        // 2. Tumbling metallic champagne-gold & silver confetti ribbons
        for (c in confetti) {
            val ct = t - c.startDelaySec
            if (ct < 0f) continue
            val yFrac = ct * c.speedFracPerSec
            if (yFrac > 1.05f) continue
            val fade = when {
                ct < 0.3f -> ct / 0.3f
                yFrac > 0.72f -> ((1.05f - yFrac) / 0.33f).coerceIn(0f, 1f)
                t > totalDurationSec - 1.2f -> ((totalDurationSec - t) / 1.2f).coerceIn(0f, 1f)
                else -> 1f
            }
            val cx = c.xFrac * w + sin((ct * c.swayFreqHz * 6.283185f + c.phaseRad).toDouble()).toFloat() * c.swayAmpDp.dp.toPx()
            val cy = yFrac * h
            val deg = (ct * c.spinRadPerSec + c.phaseRad) * 57.29578f
            val color = if (c.isGold) ChampagneGold else ChampagneSilver
            val cw = c.widthDp.dp.toPx()
            val ch = c.heightDp.dp.toPx()
            rotate(degrees = deg, pivot = Offset(cx, cy)) {
                drawRect(
                    color = color.copy(alpha = fade * 0.80f),
                    topLeft = Offset(cx - cw * 0.5f, cy - ch * 0.5f),
                    size = androidx.compose.ui.geometry.Size(cw, ch)
                )
            }
        }
    }
}

private fun lerpColor(start: Color, stop: Color, fraction: Float): Color =
    androidx.compose.ui.graphics.lerp(start, stop, fraction.coerceIn(0f, 1f))
