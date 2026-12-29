package com.example.ecodot.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Zero-recomposition mutable physics holder driven by a low-frequency accelerometer listener
 * (only active while snow is enabled and the app is RESUMED).
 */
@Stable
class SnowMotionState {
    @Volatile var tiltX: Float = 0f          // -1 (left) .. +1 (right)
    @Volatile var shedEnergy: Float = 0f     // 0 .. 1 burst when device shakes/tilts fast
    @Volatile var capRetention: Float = 1f   // 0.22 .. 1.0 remaining snow settled on capsules
    @Volatile var lastBurstTimeSec: Float = -10f
    @Volatile var currentTimeSec: Float = 0f
    private var prevAccelX: Float = 0f
    private var prevAccelY: Float = 0f
    private var prevAccelZ: Float = 0f
    private var initialized: Boolean = false

    fun onAccelerometer(ax: Float, ay: Float, az: Float) {
        val normX = (-ax / 9.81f).coerceIn(-1f, 1f)
        tiltX = tiltX * 0.82f + normX * 0.18f
        if (!initialized) {
            prevAccelX = ax
            prevAccelY = ay
            prevAccelZ = az
            initialized = true
            return
        }
        val delta = abs(ax - prevAccelX) + abs(ay - prevAccelY) + abs(az - prevAccelZ)
        prevAccelX = ax
        prevAccelY = ay
        prevAccelZ = az
        val tiltShift = abs(normX)
        if (delta > 3.2f || tiltShift > 0.58f) {
            val impulse = ((delta - 2.6f) / 8f + (tiltShift - 0.50f).coerceAtLeast(0f) * 0.7f)
                .coerceIn(0.18f, 1f)
            shedEnergy = maxOf(shedEnergy, impulse)
            capRetention = (capRetention - impulse * 0.55f).coerceIn(0.18f, 1f)
            lastBurstTimeSec = currentTimeSec
        }
    }

    fun step(dtSec: Float) {
        currentTimeSec += dtSec
        shedEnergy = (shedEnergy - dtSec * 0.75f).coerceAtLeast(0f)
        // Gently re-accumulate settled snow back onto capsules from falling snow.
        capRetention = (capRetention + dtSec * 0.085f).coerceIn(0.18f, 1f)
    }
}

val LocalSnowMotionState = androidx.compose.runtime.compositionLocalOf<SnowMotionState?> { null }

@Composable
fun rememberSnowMotionState(enabled: Boolean): SnowMotionState {
    val state = remember { SnowMotionState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(enabled, context, lifecycleOwner) {
        if (!enabled) return@DisposableEffect onDispose { }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return@DisposableEffect onDispose { }
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: return@DisposableEffect onDispose { }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                state.onAccelerometer(event.values[0], event.values[1], event.values[2])
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        var registered = false
        fun register() {
            if (!registered) {
                sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
                registered = true
            }
        }
        fun unregister() {
            if (registered) {
                sm.unregisterListener(listener)
                registered = false
            }
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> unregister()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }
    return state
}

enum class SnowDepthLayer {
    FAR,
    MID,
    NEAR
}

@Immutable
data class SnowflakeParticle(
    val xFrac: Float,
    val yOffsetFrac: Float,
    val depthLayer: SnowDepthLayer,
    val radiusDp: Float,
    val fallSpeedFracPerSec: Float,
    val windBiasFracPerSec: Float,
    val swayAmplitudeDp: Float,
    val swayFreqHz: Float,
    val secondaryFreqHz: Float,
    val phaseRad: Float,
    val spinRadPerSec: Float,
    val isCrystal: Boolean,
    val baseAlpha: Float,
    val iceTintMix: Float
)

@Immutable
data class DriftProfilePoint(
    val xFrac: Float,
    val crestRiseDp: Float,
    val skirtDropDp: Float
)

@Immutable
data class EvaluatedSnowflake(
    val xPx: Float,
    val yPx: Float,
    val radiusPx: Float,
    val rotationRad: Float,
    val alpha: Float,
    val iceTintMix: Float,
    val isCrystal: Boolean,
    val depthLayer: SnowDepthLayer
)

/**
 * Deterministic physics & geometry math for parallax snowfall (both 6-arm crystals and soft bokeh)
 * and organic resting snowdrifts.
 */
object WinterSnowMath {

    fun buildSnowflakeField(
        count: Int = 60,
        seed: Int = 20261225
    ): List<SnowflakeParticle> {
        if (count <= 0) return emptyList()
        var state = seed.toLong() and 0xFFFFFFFFL
        fun nextUnit(): Float {
            state = (state * 1664525L + 1013904223L) and 0xFFFFFFFFL
            return ((state ushr 8) and 0xFFFFFFL).toFloat() / 0x1000000L.toFloat()
        }

        return List(count) { idx ->
            val depthLayer = when {
                idx < (count * 0.40f).toInt() -> SnowDepthLayer.FAR
                idx < (count * 0.80f).toInt() -> SnowDepthLayer.MID
                else -> SnowDepthLayer.NEAR
            }
            val goldenX = ((idx * 0.61803398875f) + nextUnit() * 0.14f) % 1f
            val yOffset = nextUnit()

            val isCrystal = when (depthLayer) {
                SnowDepthLayer.FAR -> false
                SnowDepthLayer.MID -> (idx % 2 == 0)
                SnowDepthLayer.NEAR -> (idx % 2 == 1)
            }

            val (radiusDp, fallSpeed, swayAmp, alpha) = when (depthLayer) {
                SnowDepthLayer.FAR -> listOf(
                    1.1f + nextUnit() * 0.85f,
                    0.022f + nextUnit() * 0.015f,
                    6f + nextUnit() * 6f,
                    0.22f + nextUnit() * 0.16f
                )
                SnowDepthLayer.MID -> listOf(
                    if (isCrystal) 3.8f + nextUnit() * 2.1f else 2.2f + nextUnit() * 1.3f,
                    0.036f + nextUnit() * 0.022f,
                    12f + nextUnit() * 10f,
                    if (isCrystal) 0.56f + nextUnit() * 0.24f else 0.42f + nextUnit() * 0.20f
                )
                SnowDepthLayer.NEAR -> listOf(
                    if (isCrystal) 6.2f + nextUnit() * 2.8f else 4.6f + nextUnit() * 2.6f,
                    0.060f + nextUnit() * 0.026f,
                    18f + nextUnit() * 14f,
                    if (isCrystal) 0.62f + nextUnit() * 0.22f else 0.24f + nextUnit() * 0.14f
                )
            }

            val spinSign = if (idx % 2 == 0) 1f else -1f
            SnowflakeParticle(
                xFrac = goldenX,
                yOffsetFrac = yOffset,
                depthLayer = depthLayer,
                radiusDp = radiusDp,
                fallSpeedFracPerSec = fallSpeed,
                windBiasFracPerSec = 0.004f + nextUnit() * 0.005f,
                swayAmplitudeDp = swayAmp,
                swayFreqHz = 0.14f + nextUnit() * 0.18f,
                secondaryFreqHz = 0.31f + nextUnit() * 0.21f,
                phaseRad = (nextUnit() * 2.0 * PI).toFloat(),
                spinRadPerSec = spinSign * (0.28f + nextUnit() * 0.42f),
                isCrystal = isCrystal,
                baseAlpha = alpha,
                iceTintMix = nextUnit() * 0.45f
            )
        }
    }

    fun evaluateSnowflake(
        particle: SnowflakeParticle,
        elapsedSec: Float,
        widthPx: Float,
        heightPx: Float,
        density: Float
    ): EvaluatedSnowflake {
        val rawYFrac = (particle.yOffsetFrac + elapsedSec * particle.fallSpeedFracPerSec) % 1f
        val yFrac = if (rawYFrac < 0f) rawYFrac + 1f else rawYFrac

        val primarySway = sin(2.0 * PI * particle.swayFreqHz * elapsedSec + particle.phaseRad).toFloat()
        val secondarySway = cos(2.0 * PI * particle.secondaryFreqHz * elapsedSec + particle.phaseRad * 1.6f).toFloat()
        val swayPx = (primarySway * particle.swayAmplitudeDp + secondarySway * particle.swayAmplitudeDp * 0.42f) * density

        val rawXFrac = (particle.xFrac + elapsedSec * particle.windBiasFracPerSec) % 1f
        val wrappedXFrac = if (rawXFrac < 0f) rawXFrac + 1f else rawXFrac
        val xPx = ((wrappedXFrac * widthPx + swayPx) % widthPx + widthPx) % widthPx
        val yPx = yFrac * heightPx

        val topFade = (yFrac / 0.08f).coerceIn(0f, 1f)
        val bottomFade = ((1f - yFrac) / 0.16f).coerceIn(0f, 1f)
        val alpha = (particle.baseAlpha * topFade * bottomFade).coerceIn(0f, 1f)

        return EvaluatedSnowflake(
            xPx = xPx,
            yPx = yPx,
            radiusPx = (particle.radiusDp * density).coerceAtLeast(1f),
            rotationRad = particle.phaseRad + elapsedSec * particle.spinRadPerSec,
            alpha = alpha,
            iceTintMix = particle.iceTintMix,
            isCrystal = particle.isCrystal,
            depthLayer = particle.depthLayer
        )
    }

    /**
     * Generates organic dual-belly snowdrift thicknesses across a pill's top edge.
     */
    fun computeDriftProfile(
        sampleCount: Int = 40,
        variant: Int = 1,
        compact: Boolean = false
    ): List<DriftProfilePoint> {
        val safeCount = sampleCount.coerceAtLeast(8)
        val phaseShift = (variant % 3) * 1.15f
        val riseScale = if (compact) 2.9f else 6.0f
        val skirtScale = if (compact) 3.4f else 7.2f
        return List(safeCount) { i ->
            val t = i.toFloat() / (safeCount - 1).toFloat()
            val edgeEnvelope = sin(t * PI).toFloat().coerceIn(0f, 1f).pow(0.45f)
            val mainSwell = 0.56f + 0.44f * sin(t * PI.toFloat() * 2.25f + phaseShift).coerceAtLeast(-0.8f)
            val secondaryRipple = 0.74f + 0.26f * cos(t * PI.toFloat() * 4.8f - phaseShift * 0.7f)
            val organic = (mainSwell * 0.68f + secondaryRipple * 0.32f).coerceIn(0.20f, 1.0f)

            val crestRise = riseScale * edgeEnvelope * organic
            val skirtDrop = skirtScale * edgeEnvelope * (0.68f + 0.32f * sin(t * PI.toFloat() * 3.7f + phaseShift))
            DriftProfilePoint(
                xFrac = t,
                crestRiseDp = crestRise.coerceAtLeast(0f),
                skirtDropDp = skirtDrop.coerceAtLeast(0f)
            )
        }
    }
}

private fun DrawScope.drawSnowflakeCrystal(
    center: Offset,
    radiusPx: Float,
    rotationRad: Float,
    alpha: Float,
    tint: Color
) {
    // Soft ambient frost halo around the crystal
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                tint.copy(alpha = alpha * 0.36f),
                Color.Transparent
            ),
            center = center,
            radius = radiusPx * 1.6f
        ),
        radius = radiusPx * 1.6f,
        center = center
    )

    val strokeW = (radiusPx * 0.145f).coerceIn(1.1f, 3.0f)
    val branchStrokeW = (strokeW * 0.80f).coerceAtLeast(0.95f)
    val deg = (rotationRad * 180.0 / PI).toFloat()

    rotate(degrees = deg, pivot = center) {
        val colorMain = Color.White.copy(alpha = (alpha * 0.96f).coerceAtMost(0.94f))
        val colorBranch = tint.copy(alpha = (alpha * 0.85f).coerceAtMost(0.88f))
        for (arm in 0 until 6) {
            val angle = arm * (PI / 3.0)
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            val tip = Offset(center.x + cosA * radiusPx, center.y + sinA * radiusPx)
            drawLine(
                color = colorMain,
                start = center,
                end = tip,
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )

            // Twin crystalline V-barbs on outer arm
            val branchOrigin = Offset(
                center.x + cosA * (radiusPx * 0.56f),
                center.y + sinA * (radiusPx * 0.56f)
            )
            val branchLen = radiusPx * 0.36f
            for (side in -1..1 step 2) {
                val bAngle = angle + side * 0.72 // ~41 deg
                val bEnd = Offset(
                    branchOrigin.x + cos(bAngle).toFloat() * branchLen,
                    branchOrigin.y + sin(bAngle).toFloat() * branchLen
                )
                drawLine(
                    color = colorBranch,
                    start = branchOrigin,
                    end = bEnd,
                    strokeWidth = branchStrokeW,
                    cap = StrokeCap.Round
                )
            }
        }
        drawCircle(
            color = colorMain,
            radius = strokeW * 1.15f,
            center = center
        )
    }
}

/**
 * 120Hz atmospheric parallax snowfall overlay for HomeScreen featuring real 6-arm crystals
 * mixed with out-of-focus snow bokeh circles. Never consumes pointer events.
 */
@Composable
fun HomeSnowfallOverlay(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    val motion = LocalSnowMotionState.current
    val widthDp = LocalConfiguration.current.screenWidthDp
    // Responsive particle budget: super light on flip cover screens, lush on tablets/foldables
    val optimalCount = remember(widthDp) {
        when {
            widthDp < 360 -> 30
            widthDp < 600 -> 48
            else -> 64
        }
    }
    val particles = remember(optimalCount) { WinterSnowMath.buildSnowflakeField(count = optimalCount) }
    var elapsedSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(enabled, motion) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSec = ((frameNanos - lastNanos).coerceIn(0L, 50_000_000L)) / 1_000_000_000f
                    elapsedSeconds += dtSec
                    motion?.step(dtSec)
                }
                lastNanos = frameNanos
            }
        }
    }

    val frostPure = Color(0xFFFFFFFF)
    val frostIce = Color(0xFFD6EEFF)

    Canvas(modifier = modifier.fillMaxSize()) {
        val widthPx = size.width
        val heightPx = size.height
        if (widthPx <= 1f || heightPx <= 1f) return@Canvas

        // Very faint cool winter mist at the top edge
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFD8EEFF).copy(alpha = 0.06f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = (140.dp.toPx()).coerceAtMost(heightPx * 0.35f)
            )
        )

        val currentTime = elapsedSeconds
        val tiltShiftPx = (motion?.tiltX ?: 0f) * widthPx * 0.14f
        val shedBoost = 1f + (motion?.shedEnergy ?: 0f) * 1.4f
        for (i in particles.indices) {
            val p = particles[i]
            val evaluated = WinterSnowMath.evaluateSnowflake(
                particle = p,
                elapsedSec = currentTime * (if (p.depthLayer == SnowDepthLayer.NEAR) shedBoost.coerceAtMost(1.8f) else 1f),
                widthPx = widthPx,
                heightPx = heightPx,
                density = density
            )
            if (evaluated.alpha <= 0.01f) continue

            val depthFactor = when (p.depthLayer) {
                SnowDepthLayer.FAR -> 0.35f
                SnowDepthLayer.MID -> 0.65f
                SnowDepthLayer.NEAR -> 1.0f
            }
            val shiftedX = ((evaluated.xPx + tiltShiftPx * depthFactor) % widthPx + widthPx) % widthPx
            val center = Offset(shiftedX, evaluated.yPx)
            val tint = lerp(frostPure, frostIce, evaluated.iceTintMix)

            if (evaluated.isCrystal) {
                drawSnowflakeCrystal(
                    center = center,
                    radiusPx = evaluated.radiusPx,
                    rotationRad = evaluated.rotationRad,
                    alpha = evaluated.alpha,
                    tint = tint
                )
            } else {
                when (evaluated.depthLayer) {
                    SnowDepthLayer.FAR -> {
                        drawCircle(
                            color = tint.copy(alpha = evaluated.alpha),
                            radius = evaluated.radiusPx,
                            center = center
                        )
                    }
                    SnowDepthLayer.MID -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    tint.copy(alpha = evaluated.alpha),
                                    tint.copy(alpha = evaluated.alpha * 0.32f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = evaluated.radiusPx * 1.9f
                            ),
                            radius = evaluated.radiusPx * 1.9f,
                            center = center
                        )
                        drawCircle(
                            color = frostPure.copy(alpha = (evaluated.alpha * 0.92f).coerceAtMost(0.85f)),
                            radius = evaluated.radiusPx * 0.56f,
                            center = center
                        )
                    }
                    SnowDepthLayer.NEAR -> {
                        val bokehRadius = evaluated.radiusPx * 1.75f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    frostPure.copy(alpha = evaluated.alpha * 0.85f),
                                    tint.copy(alpha = evaluated.alpha * 0.42f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = bokehRadius
                            ),
                            radius = bokehRadius,
                            center = center
                        )
                    }
                }
            }
        }
    }
}

/**
 * Sculpted realistic 3D snowdrift settled along the rounded top arch of floating capsules
 * (MiniPlayer music bar, bottom/side navbars, and top header pills).
 */
@Composable
fun CapsuleSnowCap(
    cornerRadius: Dp,
    variant: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    if (!enabled) return

    val profile = remember(variant, compact) {
        WinterSnowMath.computeDriftProfile(sampleCount = 32, variant = variant, compact = compact)
    }
    val motion = LocalSnowMotionState.current
    // Lightweight tick only when actively shedding or refilling from motion
    var animTick by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(enabled, motion) {
        if (motion == null) return@LaunchedEffect
        while (true) {
            withFrameNanos {
                if (motion.shedEnergy > 0.01f || motion.capRetention < 0.995f || abs(motion.tiltX) > 0.06f) {
                    animTick = motion.currentTimeSec
                }
            }
        }
    }

    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 22.dp else 36.dp)
                .align(Alignment.TopCenter)
        ) {
            val _readTick = animTick // Read to invalidate only while snow is moving/shedding
            val w = size.width
            if (w <= 4f) return@Canvas

            val retention = motion?.capRetention ?: 1f
            val tiltX = motion?.tiltX ?: 0f
            val cornerPx = cornerRadius.toPx().coerceIn(6f, w * 0.30f)
            val spanStart = cornerPx * if (compact) 0.42f else 0.24f
            val spanWidth = (w - spanStart * 2f).coerceAtLeast(12f)
            val tiltOffsetPx = (tiltX * spanWidth * 0.08f)

            val snowPath = Path()
            val ridgeHighlightPath = Path()
            val shadowPath = Path()

            fun cornerDropPx(xPx: Float): Float {
                val leftDist = cornerPx - xPx
                val rightDist = xPx - (w - cornerPx)
                val dx = when {
                    leftDist > 0f -> leftDist
                    rightDist > 0f -> rightDist
                    else -> 0f
                }
                if (dx <= 0f) return 0f
                val clamped = dx.coerceAtMost(cornerPx)
                return cornerPx - sqrt((cornerPx * cornerPx - clamped * clamped).coerceAtLeast(0f))
            }

            fun crestScale(xFrac: Float): Float {
                val slopeBias = (1f + tiltX * (xFrac - 0.5f) * 0.65f).coerceIn(0.45f, 1.35f)
                return retention * slopeBias
            }

            // Top crest curve (left -> right)
            val firstPt = profile.first()
            val firstX = (spanStart + firstPt.xFrac * spanWidth + tiltOffsetPx).coerceIn(spanStart * 0.5f, w - spanStart * 0.5f)
            val firstBaseY = cornerDropPx(firstX)
            val firstRise = firstPt.crestRiseDp.dp.toPx() * crestScale(firstPt.xFrac)
            snowPath.moveTo(firstX, firstBaseY - firstRise)
            ridgeHighlightPath.moveTo(firstX, firstBaseY - firstRise)

            for (i in 1 until profile.size) {
                val pt = profile[i]
                val prev = profile[i - 1]
                val x = (spanStart + pt.xFrac * spanWidth + tiltOffsetPx).coerceIn(spanStart * 0.5f, w - spanStart * 0.5f)
                val prevX = (spanStart + prev.xFrac * spanWidth + tiltOffsetPx).coerceIn(spanStart * 0.5f, w - spanStart * 0.5f)
                val y = cornerDropPx(x) - pt.crestRiseDp.dp.toPx() * crestScale(pt.xFrac)
                val prevY = cornerDropPx(prevX) - prev.crestRiseDp.dp.toPx() * crestScale(prev.xFrac)
                val midX = (prevX + x) * 0.5f
                snowPath.cubicTo(midX, prevY, midX, y, x, y)
                ridgeHighlightPath.cubicTo(midX, prevY, midX, y, x, y)
            }

            // Feathered underside belly curve (right -> left)
            val lastPt = profile.last()
            val lastX = (spanStart + lastPt.xFrac * spanWidth + tiltOffsetPx).coerceIn(spanStart * 0.5f, w - spanStart * 0.5f)
            val lastBottomY = cornerDropPx(lastX) + lastPt.skirtDropDp.dp.toPx() * retention.coerceAtLeast(0.45f)
            shadowPath.moveTo(lastX, lastBottomY)
            snowPath.lineTo(lastX, lastBottomY)

            for (i in profile.size - 2 downTo 0) {
                val pt = profile[i]
                val next = profile[i + 1]
                val x = (spanStart + pt.xFrac * spanWidth + tiltOffsetPx).coerceIn(spanStart * 0.5f, w - spanStart * 0.5f)
                val nextX = (spanStart + next.xFrac * spanWidth + tiltOffsetPx).coerceIn(spanStart * 0.5f, w - spanStart * 0.5f)
                val y = cornerDropPx(x) + pt.skirtDropDp.dp.toPx() * retention.coerceAtLeast(0.45f)
                val nextY = cornerDropPx(nextX) + next.skirtDropDp.dp.toPx() * retention.coerceAtLeast(0.45f)
                val midX = (nextX + x) * 0.5f
                snowPath.cubicTo(midX, nextY, midX, y, x, y)
                shadowPath.cubicTo(midX, nextY, midX, y, x, y)
            }
            snowPath.close()

            // Animated falling snow clumps shedding off capsule edges on device tilt/shake
            if (motion != null) {
                val sinceBurst = motion.currentTimeSec - motion.lastBurstTimeSec
                if (sinceBurst in 0f..1.4f) {
                    val t = sinceBurst / 1.4f
                    val clumpCount = if (compact) 4 else 8
                    val fade = (1f - t).coerceIn(0f, 1f)
                    for (c in 0 until clumpCount) {
                        val seed = ((c * 37 + variant * 17) % 100) / 100f
                        val startX = spanStart + seed * spanWidth
                        val dropY = (t * t * (if (compact) 22f else 38f) + seed * 6f).dp.toPx()
                        val driftX = tiltX * t * 28.dp.toPx() + sin((t * 6f + c).toDouble()).toFloat() * 3.dp.toPx()
                        val r = ((if (compact) 1.5f else 2.2f) * (1f - t * 0.45f)).dp.toPx()
                        drawCircle(
                            color = Color.White.copy(alpha = fade * 0.90f),
                            radius = r,
                            center = Offset(startX + driftX, cornerDropPx(startX) + dropY)
                        )
                    }
                }
            }

            // 1. Contact shadow under snow belly onto glass edge
            drawPath(
                path = shadowPath,
                color = Color.Black.copy(alpha = if (compact) 0.22f else 0.30f),
                style = Stroke(width = (if (compact) 1.8 else 2.8).dp.toPx(), cap = StrokeCap.Round)
            )

            // 2. Lush 3D snow fill
            drawPath(
                path = snowPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFFFFF).copy(alpha = 0.98f),
                        Color(0xFFE9F4FF).copy(alpha = 0.94f),
                        Color(0xFF9FC3E8).copy(alpha = 0.78f)
                    ),
                    startY = -7.dp.toPx(),
                    endY = 12.dp.toPx()
                )
            )

            // 3. Delicate short frost icicle tips along full-size bars
            if (!compact && retention >= 0.30f) {
                val icicleFracs = if (variant % 2 == 0) {
                    listOf(0.28f to 4.2f, 0.57f to 5.4f, 0.80f to 3.6f)
                } else {
                    listOf(0.24f to 4.8f, 0.51f to 3.8f, 0.76f to 5.1f)
                }
                for ((frac, dropDp) in icicleFracs) {
                    val idx = (frac * (profile.size - 1)).toInt().coerceIn(1, profile.lastIndex - 1)
                    val p = profile[idx]
                    val ix = (spanStart + p.xFrac * spanWidth + tiltOffsetPx).coerceIn(spanStart * 0.5f, w - spanStart * 0.5f)
                    val baseIcyY = cornerDropPx(ix) + p.skirtDropDp.dp.toPx() * retention.coerceAtLeast(0.45f) - 0.8.dp.toPx()
                    val halfW = 2.1.dp.toPx()
                    val tipLen = dropDp.dp.toPx() * retention.coerceIn(0.35f, 1f)
                    val icicle = Path().apply {
                        moveTo(ix - halfW, baseIcyY)
                        quadraticTo(ix - halfW * 0.35f, baseIcyY + tipLen * 0.55f, ix, baseIcyY + tipLen)
                        quadraticTo(ix + halfW * 0.35f, baseIcyY + tipLen * 0.55f, ix + halfW, baseIcyY)
                        close()
                    }
                    drawPath(
                        path = icicle,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFE4F2FF).copy(alpha = 0.88f),
                                Color(0xFFAAD1F5).copy(alpha = 0.56f),
                                Color.White.copy(alpha = 0.78f)
                            ),
                            startY = baseIcyY,
                            endY = baseIcyY + tipLen
                        )
                    )
                }
            }

            // 4. Sunlit white crest highlight
            drawPath(
                path = ridgeHighlightPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 1.0f),
                        Color(0xFFE5F3FF).copy(alpha = 0.88f),
                        Color.White.copy(alpha = 1.0f),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = (if (compact) 1.0 else 1.35).dp.toPx(), cap = StrokeCap.Round)
            )

            // 5. Crisp snow sparkles along crest
            val sparkleFracs = if (variant % 2 == 0) {
                listOf(0.21f, 0.45f, 0.69f, 0.85f)
            } else {
                listOf(0.16f, 0.38f, 0.61f, 0.82f)
            }
            for (frac in sparkleFracs) {
                val idx = (frac * (profile.size - 1)).toInt().coerceIn(0, profile.lastIndex)
                val p = profile[idx]
                val sx = (spanStart + p.xFrac * spanWidth + tiltOffsetPx).coerceIn(spanStart * 0.5f, w - spanStart * 0.5f)
                val sy = cornerDropPx(sx) - p.crestRiseDp.dp.toPx() * crestScale(p.xFrac) + 1.0.dp.toPx()
                drawCircle(
                    color = Color.White.copy(alpha = 0.94f),
                    radius = (if (compact) 0.85 else 1.15).dp.toPx(),
                    center = Offset(sx, sy)
                )
            }
        }
    }
}

/**
 * Plush crimson velvet Santa hat perched jauntily on the upper-left corner of the MiniPlayer music bar.
 */
@Composable
fun MiniPlayerSantaHat(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    Canvas(modifier = modifier.size(width = 40.dp, height = 31.dp)) {
        val w = size.width
        val h = size.height
        val tiltPivot = Offset(w * 0.56f, h * 0.80f)

        rotate(degrees = -11f, pivot = tiltPivot) {
            // 1. Contact shadow beneath fur cuff on music bar edge
            val shadowTrim = Path().apply {
                moveTo(w * 0.24f, h * 0.86f)
                cubicTo(w * 0.45f, h * 0.95f, w * 0.78f, h * 0.95f, w * 0.96f, h * 0.83f)
            }
            drawPath(
                path = shadowTrim,
                color = Color.Black.copy(alpha = 0.36f),
                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
            )

            // 2. Crimson velvet body curving softly leftward into a draped tip
            val hatCrown = Path().apply {
                moveTo(w * 0.28f, h * 0.70f)
                cubicTo(w * 0.31f, h * 0.30f, w * 0.52f, h * 0.06f, w * 0.72f, h * 0.10f)
                cubicTo(w * 0.86f, h * 0.13f, w * 0.88f, h * 0.28f, w * 0.22f, h * 0.40f)
                cubicTo(w * 0.12f, h * 0.43f, w * 0.10f, h * 0.50f, w * 0.16f, h * 0.54f)
                cubicTo(w * 0.24f, h * 0.56f, w * 0.52f, h * 0.40f, w * 0.65f, h * 0.40f)
                cubicTo(w * 0.78f, h * 0.40f, w * 0.86f, h * 0.52f, w * 0.91f, h * 0.68f)
                close()
            }
            // Wait — simpler ultra-clean plush drooping silhouette pointing softly left-back:
            hatCrown.reset()
            hatCrown.apply {
                moveTo(w * 0.29f, h * 0.72f)
                // Left back ascending curve to arched crown
                cubicTo(w * 0.33f, h * 0.34f, w * 0.46f, h * 0.08f, w * 0.66f, h * 0.08f)
                // Smooth top droop curving gracefully leftwards toward pom-pom
                cubicTo(w * 0.82f, h * 0.08f, w * 0.91f, h * 0.34f, w * 0.92f, h * 0.70f)
                close()
            }

            // Plus drooping left tail extending from upper crown down to pom-pom at left-mid
            val hatTail = Path().apply {
                moveTo(w * 0.55f, h * 0.11f)
                cubicTo(w * 0.32f, h * 0.08f, w * 0.16f, h * 0.26f, w * 0.15f, h * 0.47f)
                cubicTo(w * 0.14f, h * 0.53f, w * 0.23f, h * 0.56f, w * 0.26f, h * 0.49f)
                cubicTo(w * 0.30f, h * 0.36f, w * 0.42f, h * 0.30f, w * 0.56f, h * 0.32f)
                close()
            }

            val redVelvetBrush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFF4D62),
                    Color(0xFFD61D39),
                    Color(0xFF8A0C20)
                ),
                start = Offset(w * 0.60f, h * 0.08f),
                end = Offset(w * 0.22f, h * 0.72f)
            )
            drawPath(path = hatTail, brush = redVelvetBrush)
            drawPath(path = hatCrown, brush = redVelvetBrush)

            // Subtle velvet fold shadow where tail drapes
            drawLine(
                color = Color(0xFF630615).copy(alpha = 0.52f),
                start = Offset(w * 0.36f, h * 0.28f),
                end = Offset(w * 0.52f, h * 0.24f),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )

            // 3. Soft sunlit crimson rim along upper dome
            val domeRim = Path().apply {
                moveTo(w * 0.42f, h * 0.14f)
                cubicTo(w * 0.58f, h * 0.06f, w * 0.78f, h * 0.09f, w * 0.86f, h * 0.32f)
            }
            drawPath(
                path = domeRim,
                color = Color(0xFFFF8896).copy(alpha = 0.55f),
                style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round)
            )

            // 4. Fluffy creamy white wool fur cuff
            val woolTufts = listOf(
                Triple(0.28f, 0.74f, 0.115f),
                Triple(0.41f, 0.76f, 0.125f),
                Triple(0.55f, 0.77f, 0.130f),
                Triple(0.69f, 0.76f, 0.128f),
                Triple(0.83f, 0.74f, 0.120f),
                Triple(0.92f, 0.71f, 0.105f)
            )
            val tuftBrush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFFFFFFF),
                    Color(0xFFE9F1FA),
                    Color(0xFFB5C9DF)
                ),
                startY = h * 0.60f,
                endY = h * 0.92f
            )
            for ((cx, cy, rFrac) in woolTufts) {
                drawCircle(
                    brush = tuftBrush,
                    radius = w * rFrac,
                    center = Offset(w * cx, h * cy)
                )
            }

            // 5. Fluffy shaded white pom-pom at hanging tip
            val pomCenter = Offset(w * 0.17f, h * 0.50f)
            val pomRadius = w * 0.125f
            drawCircle(
                color = Color.Black.copy(alpha = 0.25f),
                radius = pomRadius * 1.04f,
                center = Offset(pomCenter.x + 1f, pomCenter.y + 1.8f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White,
                        Color(0xFFEAF2FB),
                        Color(0xFFB3C7DE)
                    ),
                    center = Offset(pomCenter.x - pomRadius * 0.25f, pomCenter.y - pomRadius * 0.25f),
                    radius = pomRadius * 1.4f
                ),
                radius = pomRadius,
                center = pomCenter
            )
        }
    }
}
