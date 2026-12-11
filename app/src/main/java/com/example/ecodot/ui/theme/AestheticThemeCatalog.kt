package com.example.ecodot.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.ecodot.data.local.prefs.ThemeColorSource

/**
 * Curated aesthetic theme specification for EcoDot (strictly 5 themes).
 * Combines cool + warm atmospheric gradients over a Pure Black (#000000) default
 * OLED canvas or Dark Slate surface hierarchy.
 */
data class AestheticThemeSpec(
    val source: ThemeColorSource,
    val title: String,
    val tagline: String,
    val accentColor: Color,
    val dominantGlowColor: Color,
    val secondaryGlowColor: Color,
    val oledBackground: Color,
    val slateBackground: Color,
    val oledCardColor: Color,
    val slateCardColor: Color,
    val previewStops: List<Color>,
    val coolGlowColor: Color = dominantGlowColor,
    val warmGlowColor: Color = secondaryGlowColor
)

object AestheticThemeCatalog {

    // Solar Mist: Cool Arctic Cyan + Warm Golden Ember
    private val glacierCyanSpec = AestheticThemeSpec(
        source = ThemeColorSource.SIMP_DEFAULT,
        title = "Solar Mist",
        tagline = "Cool arctic cyan & warm amber glow",
        accentColor = Color(0xFF4CC9F0),
        dominantGlowColor = Color(0xFF0E7490),
        secondaryGlowColor = Color(0xFFD97724),
        oledBackground = PureBlack,
        slateBackground = Color(0xFF0E141E),
        oledCardColor = OledSurface,
        slateCardColor = Color(0xFF161E2B),
        previewStops = listOf(Color(0xFF38BDF8), Color(0xFF7B8DF6), Color(0xFFF59E42)),
        coolGlowColor = Color(0xFF0EA5E9),
        warmGlowColor = Color(0xFFF59E42)
    )

    // Twilight Rose: Cool Indigo Twilight + Warm Blossom Peach
    private val midnightVioletSpec = AestheticThemeSpec(
        source = ThemeColorSource.MIDNIGHT_VIOLET,
        title = "Twilight Rose",
        tagline = "Cool indigo violet & warm rose dusk",
        accentColor = Color(0xFFB794F4),
        dominantGlowColor = Color(0xFF5B35D5),
        secondaryGlowColor = Color(0xFFE05780),
        oledBackground = PureBlack,
        slateBackground = Color(0xFF10101B),
        oledCardColor = OledSurface,
        slateCardColor = Color(0xFF181828),
        previewStops = listOf(Color(0xFF6366F1), Color(0xFFA855F7), Color(0xFFFB7185)),
        coolGlowColor = Color(0xFF6366F1),
        warmGlowColor = Color(0xFFFB7185)
    )

    // Velvet Dusk: Cool Cobalt Sapphire + Warm Crimson Tangerine
    private val crimsonVelvetSpec = AestheticThemeSpec(
        source = ThemeColorSource.CRIMSON_VELVET,
        title = "Velvet Dusk",
        tagline = "Cool sapphire night & warm studio ruby",
        accentColor = Color(0xFFFF5C7A),
        dominantGlowColor = Color(0xFF1D4ED8),
        secondaryGlowColor = Color(0xFFE11D48),
        oledBackground = PureBlack,
        slateBackground = Color(0xFF141016),
        oledCardColor = OledSurface,
        slateCardColor = Color(0xFF1F161E),
        previewStops = listOf(Color(0xFF3B82F6), Color(0xFFE11D48), Color(0xFFF97316)),
        coolGlowColor = Color(0xFF3B82F6),
        warmGlowColor = Color(0xFFF97316)
    )

    // Aurora Gold: Cool Borealis Emerald + Warm Sunlit Amber
    private val auroraEmeraldSpec = AestheticThemeSpec(
        source = ThemeColorSource.AURORA_EMERALD,
        title = "Aurora Gold",
        tagline = "Cool emerald teal & warm golden honey",
        accentColor = Color(0xFF2EE58B),
        dominantGlowColor = Color(0xFF0D9488),
        secondaryGlowColor = Color(0xFFE5A024),
        oledBackground = PureBlack,
        slateBackground = Color(0xFF0E1614),
        oledCardColor = OledSurface,
        slateCardColor = Color(0xFF16221E),
        previewStops = listOf(Color(0xFF14B8A6), Color(0xFF22C55E), Color(0xFFFBBF24)),
        coolGlowColor = Color(0xFF14B8A6),
        warmGlowColor = Color(0xFFF59E0B)
    )

    fun availableSources(): List<ThemeColorSource> = listOf(
        ThemeColorSource.ALBUM_ART,
        ThemeColorSource.SIMP_DEFAULT,
        ThemeColorSource.MIDNIGHT_VIOLET,
        ThemeColorSource.CRIMSON_VELVET,
        ThemeColorSource.AURORA_EMERALD
    )

    fun resolve(
        source: ThemeColorSource,
        albumDominant: Color,
        albumAccent: Color
    ): AestheticThemeSpec = when (source) {
        ThemeColorSource.ALBUM_ART -> {
            val isFallbackBlack = albumDominant == Color.Black ||
                (albumDominant.red < 0.04f && albumDominant.green < 0.04f && albumDominant.blue < 0.04f) ||
                albumDominant == Color(0xFF191C19)

            val resolvedAccent = if (isFallbackBlack || (albumAccent.red < 0.08f && albumAccent.green < 0.08f && albumAccent.blue < 0.08f)) {
                Color(0xFF63D2FF)
            } else {
                albumAccent
            }
            val resolvedCool = if (isFallbackBlack) {
                Color(0xFF1D4E89)
            } else {
                ensureHarmonicCounterpart(albumDominant, preferWarm = false)
            }
            val resolvedWarm = if (isFallbackBlack) {
                Color(0xFFD97736)
            } else {
                ensureHarmonicCounterpart(albumAccent, preferWarm = true)
            }
            val primaryGlow = if (isFallbackBlack) resolvedCool else albumDominant
            AestheticThemeSpec(
                source = ThemeColorSource.ALBUM_ART,
                title = "Dynamic (Album Art)",
                tagline = "Live cool & warm album gradient aura",
                accentColor = resolvedAccent,
                dominantGlowColor = primaryGlow,
                secondaryGlowColor = resolvedWarm,
                oledBackground = PureBlack,
                slateBackground = SlateBackground,
                oledCardColor = OledSurface,
                slateCardColor = SlateSurface,
                previewStops = listOf(resolvedCool, resolvedAccent, resolvedWarm),
                coolGlowColor = resolvedCool,
                warmGlowColor = resolvedWarm
            )
        }
        ThemeColorSource.SIMP_DEFAULT -> glacierCyanSpec
        ThemeColorSource.MIDNIGHT_VIOLET -> midnightVioletSpec
        ThemeColorSource.CRIMSON_VELVET -> crimsonVelvetSpec
        ThemeColorSource.AURORA_EMERALD -> auroraEmeraldSpec
    }

    /**
     * Ensures the dynamic album gradient retains balanced cool and warm tonal richness
     * even when an album cover leans heavily monochromatic.
     */
    private fun ensureHarmonicCounterpart(base: Color, preferWarm: Boolean): Color {
        val warmAnchor = Color(0xFFE07A38)
        val coolAnchor = Color(0xFF2874C8)
        val isBaseWarm = base.red > base.blue + 0.08f
        return when {
            preferWarm && isBaseWarm -> lerp(base, warmAnchor, 0.25f)
            preferWarm && !isBaseWarm -> lerp(base, warmAnchor, 0.58f)
            !preferWarm && !isBaseWarm -> lerp(base, coolAnchor, 0.25f)
            else -> lerp(base, coolAnchor, 0.58f)
        }
    }
}
