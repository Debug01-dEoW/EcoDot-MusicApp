package com.example.ecodot.widget

import android.graphics.Bitmap
import android.graphics.Color
import androidx.palette.graphics.Palette
import kotlin.math.max
import kotlin.math.min

/**
 * Material 3 Expressive tonal color palette extracted from the active song's cover art.
 * Keeps dark surfaces calm and readable while letting accents, progress, and Play/Pause
 * adapt smoothly to each track.
 */
data class WidgetDynamicPalette(
    val surfaceTop: Int = DEFAULT_SURFACE_TOP,
    val surfaceBottom: Int = DEFAULT_SURFACE_BOTTOM,
    val frameColor: Int = DEFAULT_FRAME_COLOR,
    val primaryAccent: Int = DEFAULT_PRIMARY,
    val onPrimary: Int = DEFAULT_ON_PRIMARY,
    val tonalButtonBg: Int = DEFAULT_TONAL_BTN,
    val rimStroke: Int = DEFAULT_RIM,
    val titleColor: Int = DEFAULT_TITLE,
    val subtitleColor: Int = DEFAULT_SUBTITLE,
    val progressTrack: Int = DEFAULT_TRACK
) {
    companion object {
        const val DEFAULT_SURFACE_TOP = 0xF0222226.toInt()
        const val DEFAULT_SURFACE_BOTTOM = 0xF5151518.toInt()
        const val DEFAULT_FRAME_COLOR = 0xFF141820.toInt()
        const val DEFAULT_PRIMARY = 0xFFE2E0E8.toInt()
        const val DEFAULT_ON_PRIMARY = 0xFF141418.toInt()
        const val DEFAULT_TONAL_BTN = 0x7A202026.toInt()
        const val DEFAULT_RIM = 0x33FFFFFF
        const val DEFAULT_TITLE = 0xFFF7F6FA.toInt()
        const val DEFAULT_SUBTITLE = 0xC9D8D6DF.toInt()
        const val DEFAULT_TRACK = 0x45FFFFFF

        fun defaultPalette(): WidgetDynamicPalette = WidgetDynamicPalette()

        fun fromBitmap(bitmap: Bitmap?): WidgetDynamicPalette {
            if (bitmap == null || bitmap.isRecycled) return defaultPalette()
            val palette = runCatching {
                Palette.from(bitmap)
                    .maximumColorCount(16)
                    .generate()
            }.getOrNull() ?: return defaultPalette()

            val seedRgb = palette.darkMutedSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
                ?: palette.vibrantSwatch?.rgb
                ?: palette.mutedSwatch?.rgb
                ?: return defaultPalette()

            val accentSeed = palette.vibrantSwatch?.rgb
                ?: palette.lightVibrantSwatch?.rgb
                ?: seedRgb

            return fromSeedColor(accentSeed, frameSeedRgb = seedRgb)
        }

        /**
         * Pure color-math derivation from an ARGB seed color (unit-testable).
         */
        fun fromSeedColor(seedRgb: Int, frameSeedRgb: Int = seedRgb): WidgetDynamicPalette {
            val hsl = FloatArray(3)
            rgbToHsl(
                (seedRgb shr 16) and 0xFF,
                (seedRgb shr 8) and 0xFF,
                seedRgb and 0xFF,
                hsl
            )
            val hue = hsl[0]
            val sat = hsl[1]

            val fHsl = FloatArray(3)
            rgbToHsl(
                (frameSeedRgb shr 16) and 0xFF,
                (frameSeedRgb shr 8) and 0xFF,
                frameSeedRgb and 0xFF,
                fHsl
            )
            // Deep rich gallery frame color matched to the artwork's dominant mood (e.g. ocean navy)
            val frameColor = withAlpha(
                hslToRgb(fHsl[0], (fHsl[1] * 0.72f).coerceIn(0.08f, 0.58f), 0.135f),
                255
            )

            // Rich, calm dark Material You surface (very low luminance, subtle chroma)
            val topRgb = hslToRgb(hue, (sat * 0.42f).coerceIn(0.08f, 0.36f), 0.145f)
            val bottomRgb = hslToRgb(hue, (sat * 0.48f).coerceIn(0.08f, 0.38f), 0.085f)
            val surfaceTop = withAlpha(topRgb, 238)
            val surfaceBottom = withAlpha(bottomRgb, 245)

            // Pastel vibrant Material You primary pill accent
            val primarySat = (sat * 0.85f).coerceIn(0.18f, 0.72f)
            val primaryLight = if (sat < 0.08f) 0.88f else 0.77f
            val primaryAccent = withAlpha(hslToRgb(hue, primarySat, primaryLight), 255)

            // High-contrast ink on primary pill button
            val onPrimary = withAlpha(hslToRgb(hue, (sat * 0.50f).coerceIn(0.08f, 0.45f), 0.11f), 255)

            // Frosted tinted tonal button fill (for square circular transport & Like)
            val tonalButtonBg = withAlpha(hslToRgb(hue, (sat * 0.42f).coerceIn(0.10f, 0.38f), 0.14f), 178)

            // Subtle Material edge rim
            val rimStroke = withAlpha(hslToRgb(hue, (sat * 0.45f).coerceIn(0.05f, 0.40f), 0.84f), 58)

            // Slightly warm/cool tinted crisp title & muted subtitle
            val titleColor = withAlpha(hslToRgb(hue, (sat * 0.16f).coerceIn(0f, 0.14f), 0.96f), 255)
            val subtitleColor = withAlpha(hslToRgb(hue, (sat * 0.28f).coerceIn(0f, 0.24f), 0.79f), 220)
            val progressTrack = withAlpha(hslToRgb(hue, (sat * 0.25f).coerceIn(0f, 0.22f), 0.90f), 74)

            return WidgetDynamicPalette(
                surfaceTop = surfaceTop,
                surfaceBottom = surfaceBottom,
                frameColor = frameColor,
                primaryAccent = primaryAccent,
                onPrimary = onPrimary,
                tonalButtonBg = tonalButtonBg,
                rimStroke = rimStroke,
                titleColor = titleColor,
                subtitleColor = subtitleColor,
                progressTrack = progressTrack
            )
        }

        private fun withAlpha(rgb: Int, alpha: Int): Int {
            return ((alpha and 0xFF) shl 24) or (rgb and 0x00FFFFFF)
        }

        // Pure Kotlin RGB <-> HSL so unit tests work cleanly with stubbed android.graphics.Color
        private fun rgbToHsl(rInt: Int, gInt: Int, bInt: Int, out: FloatArray) {
            val r = rInt / 255f
            val g = gInt / 255f
            val b = bInt / 255f
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val delta = maxC - minC
            val l = (maxC + minC) / 2f
            val s: Float
            val h: Float
            if (delta == 0f) {
                h = 0f
                s = 0f
            } else {
                s = if (l > 0.5f) delta / (2f - maxC - minC) else delta / (maxC + minC)
                h = when (maxC) {
                    r -> ((g - b) / delta + if (g < b) 6f else 0f) * 60f
                    g -> ((b - r) / delta + 2f) * 60f
                    else -> ((r - g) / delta + 4f) * 60f
                }
            }
            out[0] = (h + 360f) % 360f
            out[1] = s.coerceIn(0f, 1f)
            out[2] = l.coerceIn(0f, 1f)
        }

        private fun hslToRgb(h: Float, s: Float, l: Float): Int {
            val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
            val hPrime = ((h % 360f) + 360f) % 360f / 60f
            val x = c * (1f - kotlin.math.abs(hPrime % 2f - 1f))
            val m = l - c / 2f
            val (r1, g1, b1) = when {
                hPrime < 1f -> Triple(c, x, 0f)
                hPrime < 2f -> Triple(x, c, 0f)
                hPrime < 3f -> Triple(0f, c, x)
                hPrime < 4f -> Triple(0f, x, c)
                hPrime < 5f -> Triple(x, 0f, c)
                else -> Triple(c, 0f, x)
            }
            val r = ((r1 + m) * 255f).toInt().coerceIn(0, 255)
            val g = ((g1 + m) * 255f).toInt().coerceIn(0, 255)
            val b = ((b1 + m) * 255f).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
}
