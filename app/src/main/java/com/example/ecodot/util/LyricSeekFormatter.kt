package com.example.ecodot.util

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.ecodot.ui.viewmodel.LyricLine
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure formatting, letter-by-letter karaoke sweep, and visibility helpers for interactive synced lyrics.
 */
object LyricSeekFormatter {

    fun formatTimestampMs(timeMs: Long): String {
        val totalSeconds = (timeMs.coerceAtLeast(0L)) / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "$minutes:${seconds.toString().padStart(2, '0')}"
    }

    fun shouldShowJumpToCurrentPill(
        currentLineIndex: Int,
        visibleItemIndices: List<Int>,
        isSelectionMode: Boolean
    ): Boolean {
        if (isSelectionMode || currentLineIndex < 0 || visibleItemIndices.isEmpty()) return false
        return currentLineIndex !in visibleItemIndices
    }

    /**
     * Computes exact floating character reveal index [0f .. line.text.length] synced to
     * word timestamps (when present), line window cadence, punctuation phrasing, and beat energy.
     */
    fun computeLetterRevealCursor(
        line: LyricLine,
        positionMs: Long,
        nextLineTimeMs: Long?,
        beatPulse: Float = 0f,
        rmsEnergy: Float = 0f
    ): Float {
        val text = line.text
        if (text.isEmpty()) return 0f
        if (positionMs <= line.timeMs) return 0f

        // Prefer exact Enhanced LRC / TTML word-level timings when available.
        if (line.words.isNotEmpty()) {
            val words = line.words
            for (w in words) {
                if (positionMs < w.startMs) {
                    return w.startChar.toFloat()
                }
                if (positionMs <= w.endMs) {
                    val dur = (w.endMs - w.startMs).coerceAtLeast(80L).toFloat()
                    val raw = ((positionMs - w.startMs).toFloat() / dur).coerceIn(0f, 1f)
                    val eased = raw * raw * (3f - 2f * raw)
                    val len = (w.endChar - w.startChar).coerceAtLeast(1)
                    return (w.startChar + eased * len).coerceIn(0f, text.length.toFloat())
                }
            }
            return text.length.toFloat()
        }

        // Standard line-synced LRC: compute organic syllable/word weight distribution across characters.
        val rawWindowMs = if (nextLineTimeMs != null && nextLineTimeMs > line.timeMs) {
            ((nextLineTimeMs - line.timeMs) * 0.90f).toLong().coerceIn(550L, 6800L)
        } else {
            (text.length * 68L).coerceIn(1400L, 5200L)
        }
        val elapsed = (positionMs - line.timeMs).coerceAtLeast(0L)
        val linearProgress = (elapsed.toFloat() / rawWindowMs.toFloat()).coerceIn(0f, 1f)
        if (linearProgress >= 1f) return text.length.toFloat()

        val weights = FloatArray(text.length)
        var totalWeight = 0f
        for (i in text.indices) {
            val c = text[i]
            val w = when {
                c.isWhitespace() -> 0.40f
                c == ',' || c == ';' || c == ':' || c == '-' -> 1.55f
                c == '.' || c == '!' || c == '?' -> 1.65f
                else -> 1.0f
            }
            weights[i] = w
            totalWeight += w
        }
        if (totalWeight <= 0f) return text.length * linearProgress

        // Subtle rhythmic inflection tuned to playback beat transient without reversing progression.
        val beatNudge = (beatPulse * 0.032f + rmsEnergy * 0.015f) *
            sin(linearProgress * PI).toFloat()
        val musicalProgress = (linearProgress + beatNudge).coerceIn(0f, 1f)
        val targetWeight = musicalProgress * totalWeight

        var acc = 0f
        for (i in text.indices) {
            val w = weights[i]
            if (acc + w >= targetWeight) {
                val frac = ((targetWeight - acc) / w).coerceIn(0f, 1f)
                return (i + frac).coerceIn(0f, text.length.toFloat())
            }
            acc += w
        }
        return text.length.toFloat()
    }

    /**
     * Builds an [AnnotatedString] highlighting [line] letter-by-letter with soft frontier glow
     * synced with [beatPulse] and [rmsEnergy].
     */
    fun buildLetterSyncedAnnotatedString(
        line: LyricLine,
        positionMs: Long,
        nextLineTimeMs: Long?,
        beatPulse: Float,
        rmsEnergy: Float,
        accentColor: Color,
        inactiveAlpha: Float = 0.44f,
        activeFontWeight: FontWeight = FontWeight.Bold,
        upcomingFontWeight: FontWeight = FontWeight.SemiBold,
        showGlowShadow: Boolean = true
    ): AnnotatedString {
        val text = line.text
        if (text.isEmpty()) return AnnotatedString("")

        val cursor = computeLetterRevealCursor(
            line = line,
            positionMs = positionMs,
            nextLineTimeMs = nextLineTimeMs,
            beatPulse = beatPulse,
            rmsEnergy = rmsEnergy
        )
        val frontierWidth = 2.4f
        val glowStrength = (0.28f + beatPulse * 0.45f + rmsEnergy * 0.22f).coerceIn(0.25f, 0.92f)
        val frontierAccent = lerp(Color.White, accentColor, (0.22f + beatPulse * 0.28f).coerceIn(0f, 0.55f))

        return buildAnnotatedString {
            append(text)
            for (i in text.indices) {
                val distPastCursor = i.toFloat() - cursor
                val lit = when {
                    distPastCursor <= -0.15f -> 1f
                    distPastCursor < frontierWidth -> {
                        val t = 1f - ((distPastCursor + 0.15f) / (frontierWidth + 0.15f)).coerceIn(0f, 1f)
                        t * t * (3f - 2f * t)
                    }
                    else -> 0f
                }

                val alpha = inactiveAlpha + (1f - inactiveAlpha) * lit
                val baseColor = if (lit in 0.15f..0.92f) {
                    lerp(Color.White, frontierAccent, 0.48f).copy(alpha = alpha)
                } else {
                    Color.White.copy(alpha = alpha)
                }

                addStyle(
                    style = SpanStyle(
                        color = baseColor,
                        fontWeight = if (lit > 0.42f) activeFontWeight else upcomingFontWeight,
                        shadow = if (showGlowShadow && lit > 0.35f) {
                            Shadow(
                                color = lerp(Color.White, accentColor, 0.50f).copy(alpha = glowStrength * lit * 0.58f),
                                offset = Offset.Zero,
                                blurRadius = 8f + 10f * beatPulse * lit
                            )
                        } else null
                    ),
                    start = i,
                    end = i + 1
                )
            }
        }
    }
}
