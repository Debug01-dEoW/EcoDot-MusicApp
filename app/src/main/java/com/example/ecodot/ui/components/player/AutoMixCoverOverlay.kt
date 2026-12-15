package com.example.ecodot.ui.components.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.remote.YouTubeParser
import com.example.ecodot.playback.PlaybackAudioTelemetry
import kotlinx.coroutines.isActive
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Snapshot published by [com.example.ecodot.playback.EcoDotSessionService] whenever Apple AutoMix
 * is actively mixing two music audio tracks (never populated for music videos).
 */
@Immutable
data class AutoMixVisualState(
    val isActive: Boolean = false,
    val isBeatMatched: Boolean = false,
    val durationMs: Long = 0L,
    val matchedBpm: Float = 0f,
    val outgoingTrackId: String? = null,
    val incomingTrackId: String? = null,
    val outgoingArtUrl: String? = null,
    val incomingArtUrl: String? = null
)

/**
 * Shared mix status text displayed inside the seekbar across all player styles.
 */
fun resolveMixStatusLabel(autoMixState: AutoMixVisualState, isTrackAVideo: Boolean): String {
    return when {
        !isTrackAVideo && autoMixState.isActive && autoMixState.isBeatMatched -> "AutoMix · Beat Match"
        !isTrackAVideo && autoMixState.isActive -> "AutoMix"
        else -> "Crossfading"
    }
}

private val IrisBloomEasing = CubicBezierEasing(0.22f, 0.88f, 0.24f, 1.0f)
private val OutgoingExhaleEasing = CubicBezierEasing(0.35f, 0.0f, 0.20f, 1.0f)

/**
 * High-framerate, zero-recomposition GPU cover transition for Apple AutoMix (music audio only):
 * - Outgoing artwork gracefully exhales backward with smooth tonal fade.
 * - Incoming artwork blooms cleanly out from the heart using a soft-feathered radial DstIn liquid
 *   mask + iridescent beat-reactive portal halo so two covers never mash into static double-exposure
 *   or clip awkwardly at frame edges.
 * - Strictly bypassed when [isTrackAVideo] is true so music videos stay untouched.
 */
@Composable
fun AutoMixCoverTransitionStage(
    autoMixState: AutoMixVisualState,
    isTrackAVideo: Boolean,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val activeAudioMix = !isTrackAVideo && autoMixState.isActive

    if (!activeAudioMix) {
        Box(modifier = modifier) {
            content()
        }
        return
    }

    val context = LocalContext.current
    val transitionKey = "${autoMixState.outgoingTrackId}_${autoMixState.incomingTrackId}_${autoMixState.durationMs}"
    val mixProgress = remember(transitionKey) { Animatable(0f) }

    LaunchedEffect(transitionKey, isPlaying) {
        if (isPlaying && mixProgress.value < 1f) {
            val totalMs = autoMixState.durationMs.coerceIn(1_200L, 12_000L)
            val remainingMs = ((1f - mixProgress.value) * totalMs).toInt().coerceAtLeast(350)
            mixProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = remainingMs, easing = LinearEasing)
            )
        }
    }

    // Track live beat pulse at display vsync; read strictly inside graphicsLayer/drawWithContent (0 recompositions)
    val beatPulseState = remember(transitionKey) { mutableFloatStateOf(0f) }
    LaunchedEffect(transitionKey, isPlaying) {
        if (!isPlaying) {
            beatPulseState.floatValue = 0f
            return@LaunchedEffect
        }
        var smoothed = 0f
        while (isActive) {
            withFrameNanos {
                val raw = PlaybackAudioTelemetry.beatPulse
                smoothed += (raw - smoothed) * 0.22f
                beatPulseState.floatValue = smoothed
            }
        }
    }

    val initialOutUrl = remember(autoMixState.outgoingArtUrl) {
        YouTubeParser.getHighResUrl(autoMixState.outgoingArtUrl, isWide = false)
            ?: autoMixState.outgoingArtUrl
    }
    var activeOutUrl by remember(initialOutUrl) { mutableStateOf(initialOutUrl) }
    val resolvedAccent = if (accentColor == Color.Unspecified || accentColor == Color.Transparent) {
        Color(0xFFA78BFA)
    } else {
        accentColor
    }
    val prismTint = remember(resolvedAccent) {
        lerp(resolvedAccent, Color(0xFFF5D0FE), 0.38f)
    }

    Box(
        modifier = modifier.clipToBounds()
    ) {
        // 1. Outgoing artwork exhaling gracefully back while remaining razor clear until masked over
        if (!activeOutUrl.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = mixProgress.value.coerceIn(0f, 1f)
                        val exit = OutgoingExhaleEasing.transform(p)
                        val beat = beatPulseState.floatValue
                        val scale = 1.0f + 0.065f * exit + 0.008f * beat * (1f - exit)
                        scaleX = scale
                        scaleY = scale
                        alpha = (1f - ((p - 0.16f) / 0.72f).coerceIn(0f, 1f).pow(1.1f)).coerceIn(0f, 1f)
                    }
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(activeOutUrl)
                        .size(720, 720)
                        .crossfade(false)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = {
                        val fallback = YouTubeParser.getFallbackThumbUrl(activeOutUrl)
                        if (fallback != null && fallback != activeOutUrl) {
                            activeOutUrl = fallback
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // 2. Incoming artwork blooming radially from center with soft feathered liquid DstIn mask
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    val p = mixProgress.value.coerceIn(0f, 1f)
                    val bloom = IrisBloomEasing.transform(((p - 0.05f) / 0.87f).coerceIn(0f, 1f))
                    val beat = beatPulseState.floatValue
                    val settlePulse = sin(p * Math.PI).toFloat().coerceIn(0f, 1f) * beat
                    val scale = 0.90f + 0.10f * bloom + 0.012f * settlePulse
                    scaleX = scale
                    scaleY = scale
                }
                .drawWithContent {
                    val p = mixProgress.value.coerceIn(0f, 1f)
                    val bloom = IrisBloomEasing.transform(((p - 0.05f) / 0.87f).coerceIn(0f, 1f))
                    if (bloom <= 0.002f && !activeOutUrl.isNullOrBlank()) return@drawWithContent

                    drawContent()

                    if (bloom < 0.988f && !activeOutUrl.isNullOrBlank()) {
                        val maxRadius = hypot(size.width, size.height) * 0.62f
                        val center = Offset(
                            x = size.width * 0.5f,
                            y = size.height * (0.55f - 0.05f * bloom)
                        )
                        val feather = maxRadius * (0.26f + 0.14f * sin(bloom * Math.PI).toFloat())
                        val outerR = (maxRadius + feather) * bloom
                        val innerFrac = ((outerR - feather) / outerR.coerceAtLeast(1f)).coerceIn(0f, 0.92f)
                        val midFrac = ((innerFrac + 1.0f) * 0.5f).coerceIn(innerFrac, 0.99f)

                        drawRect(
                            brush = Brush.radialGradient(
                                0f to Color.White,
                                innerFrac to Color.White,
                                midFrac to Color.White.copy(alpha = 0.56f),
                                1f to Color.Transparent,
                                center = center,
                                radius = outerR.coerceAtLeast(1f)
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
        ) {
            content()
        }

        // 3. Iridescent beat-synced luminous wave riding the expanding iris boundary
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val p = mixProgress.value.coerceIn(0f, 1f)
                    val bloom = IrisBloomEasing.transform(((p - 0.05f) / 0.87f).coerceIn(0f, 1f))
                    val waveVis = sin(bloom * Math.PI).toFloat().coerceIn(0f, 1f)
                    if (waveVis > 0.015f) {
                        val beat = beatPulseState.floatValue
                        val maxRadius = hypot(size.width, size.height) * 0.62f
                        val center = Offset(
                            x = size.width * 0.5f,
                            y = size.height * (0.55f - 0.05f * bloom)
                        )
                        val feather = maxRadius * (0.26f + 0.14f * sin(bloom * Math.PI).toFloat())
                        val outerR = ((maxRadius + feather) * bloom).coerceAtLeast(12f)
                        val ringCore = (1f - (feather * 0.55f) / outerR).coerceIn(0.05f, 0.96f)
                        val ringInner = (ringCore - 0.24f).coerceAtLeast(0f)
                        val ringOuter = (ringCore + 0.18f).coerceAtMost(1f)
                        val glowAlpha = waveVis * (0.24f + 0.28f * beat)

                        drawRect(
                            brush = Brush.radialGradient(
                                0f to Color.Transparent,
                                ringInner to Color.Transparent,
                                ringCore to prismTint.copy(alpha = glowAlpha),
                                ringOuter to resolvedAccent.copy(alpha = glowAlpha * 0.45f),
                                1f to Color.Transparent,
                                center = center,
                                radius = outerR * 1.10f
                            )
                        )
                    }
                }
        )
    }
}
