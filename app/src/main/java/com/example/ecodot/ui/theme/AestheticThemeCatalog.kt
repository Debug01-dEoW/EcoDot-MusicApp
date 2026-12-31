package com.example.ecodot.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.ecodot.data.local.prefs.ThemeColorSource

/**
 * Curated aesthetic theme specification for EcoDot (6 themes).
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

    // Greyscale (Default): Pure AMOLED Black with a soft subtle grey ambient light
    private val greyscaleSpec = AestheticThemeSpec(
        source = ThemeColorSource.GREYSCALE,
        title = "Greyscale (Default)",
        tagline = "AMOLED black with a subtle soft grey light",
        accentColor = Color(0xFFD4D4D8),
        dominantGlowColor = Color(0xFF3A3D45),
        secondaryGlowColor = Color(0xFF272A30),
        oledBackground = PureBlack,
        slateBackground = Color(0xFF0D0E11),
        oledCardColor = Color(0xFF121316),
        slateCardColor = Color(0xFF181A1F),
        previewStops = listOf(Color(0xFF3F434C), Color(0xFFA1A1AA), Color(0xFFE4E4E7)),
        coolGlowColor = Color(0xFF3F434C),
        warmGlowColor = Color(0xFF2B2E35)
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

    // Winter Frost: Glacial Ice Cyan + Arctic Sapphire + Silver Moon Frost
    private val winterFrostSpec = AestheticThemeSpec(
        source = ThemeColorSource.WINTER_FROST,
        title = "Winter Frost",
        tagline = "Glacial ice cyan, silver moon & deep frost",
        accentColor = Color(0xFF8BE2FF),
        dominantGlowColor = Color(0xFF2563EB),
        secondaryGlowColor = Color(0xFFB8C7FF),
        oledBackground = PureBlack,
        slateBackground = Color(0xFF09101A),
        oledCardColor = OledSurface,
        slateCardColor = Color(0xFF111B29),
        previewStops = listOf(Color(0xFF7DD3FC), Color(0xFF60A5FA), Color(0xFFE2E8F0)),
        coolGlowColor = Color(0xFF38BDF8),
        warmGlowColor = Color(0xFFCBD5E1)
    )

    // Fireside Holly: Evergreen Spruce + Holly Crimson + Warm Hearth Amber
    private val firesideHollySpec = AestheticThemeSpec(
        source = ThemeColorSource.FIRESIDE_HOLLY,
        title = "Fireside Holly",
        tagline = "Evergreen holly crimson & fireplace amber",
        accentColor = Color(0xFFFB7185),
        dominantGlowColor = Color(0xFF15803D),
        secondaryGlowColor = Color(0xFFF59E0B),
        oledBackground = PureBlack,
        slateBackground = Color(0xFF140D10),
        oledCardColor = OledSurface,
        slateCardColor = Color(0xFF1E1418),
        previewStops = listOf(Color(0xFF16A34A), Color(0xFFEF4444), Color(0xFFF59E0B)),
        coolGlowColor = Color(0xFF16A34A),
        warmGlowColor = Color(0xFFF59E0B)
    )

    fun availableSources(): List<ThemeColorSource> = listOf(
        ThemeColorSource.GREYSCALE,
        ThemeColorSource.ALBUM_ART,
        ThemeColorSource.WINTER_FROST,
        ThemeColorSource.FIRESIDE_HOLLY,
        ThemeColorSource.MIDNIGHT_VIOLET,
        ThemeColorSource.AURORA_EMERALD
    )

    fun isWinterTheme(source: ThemeColorSource): Boolean = when (source) {
        ThemeColorSource.WINTER_FROST,
        ThemeColorSource.FIRESIDE_HOLLY -> true
        else -> false
    }

    fun resolve(
        source: ThemeColorSource,
        albumDominant: Color,
        albumAccent: Color
    ): AestheticThemeSpec = when (source) {
        ThemeColorSource.GREYSCALE -> greyscaleSpec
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
        ThemeColorSource.MIDNIGHT_VIOLET -> midnightVioletSpec
        ThemeColorSource.AURORA_EMERALD -> auroraEmeraldSpec
        ThemeColorSource.WINTER_FROST -> winterFrostSpec
        ThemeColorSource.FIRESIDE_HOLLY -> firesideHollySpec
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
