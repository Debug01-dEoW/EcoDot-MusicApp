package com.example.ecodot.widget

enum class WidgetLayoutMode {
    WIDE,
    SQUARE
}

/**
 * Pure sizing & formatting helpers for the resizable EcoDot homescreen widget.
 */
object WidgetLayoutModeResolver {

    const val MAX_PROGRESS = 1000
    private const val MINUS_SIGN = "\u2212"

    /**
     * Picks WIDE (horizontal pill card with Like + Output controls) or SQUARE
     * (full-bleed rounded album-art card with circular controls) based on widget bounds.
     */
    fun resolve(widthDp: Float, heightDp: Float): WidgetLayoutMode {
        if (widthDp <= 0f || heightDp <= 0f) return WidgetLayoutMode.WIDE
        // Tall expanded cards (e.g. 3x3, 4x3, 4x4, 2x3) switch to the full-bleed square card.
        if (heightDp >= 185f) return WidgetLayoutMode.SQUARE
        // Compact square-ish cards (e.g. 2x2) switch to the full-bleed square card.
        if (heightDp >= 145f && widthDp <= heightDp * 1.48f) return WidgetLayoutMode.SQUARE
        // Narrow widgets (2 columns) fit much more cleanly in the square layout.
        if (widthDp < 215f) return WidgetLayoutMode.SQUARE
        return WidgetLayoutMode.WIDE
    }

    fun formatElapsed(positionMs: Long): String {
        val totalSeconds = (positionMs.coerceAtLeast(0L)) / 1000L
        return formatSeconds(totalSeconds)
    }

    fun formatRemaining(positionMs: Long, durationMs: Long): String {
        val safeDuration = durationMs.coerceAtLeast(0L)
        val safePos = positionMs.coerceIn(0L, safeDuration)
        val remainingSeconds = (safeDuration - safePos) / 1000L
        return "$MINUS_SIGN${formatSeconds(remainingSeconds)}"
    }

    fun progressPermille(positionMs: Long, durationMs: Long): Int {
        if (durationMs <= 0L) return 0
        val ratio = positionMs.coerceIn(0L, durationMs).toDouble() / durationMs.toDouble()
        return (ratio * MAX_PROGRESS).toInt().coerceIn(0, MAX_PROGRESS)
    }

    private fun formatSeconds(totalSeconds: Long): String {
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }
}
