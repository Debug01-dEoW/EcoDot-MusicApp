package com.example.ecodot.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.ecodot.data.local.prefs.ThemeColorSource
import com.example.ecodot.data.local.prefs.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AestheticThemeCatalogTest {

    @Test
    fun `availableSources returns all 10 curated themes with Greyscale Default first`() {
        val sources = AestheticThemeCatalog.availableSources()
        assertEquals(10, sources.size)
        assertEquals(10, ThemeColorSource.entries.size)
        assertEquals(ThemeColorSource.GREYSCALE, sources.first())
        assertTrue(ThemeColorSource.GREYSCALE in sources)
        assertTrue(ThemeColorSource.PRISM_GOLD in sources)
        assertTrue(ThemeColorSource.ALBUM_ART in sources)
        assertTrue(ThemeColorSource.NORDIC_NOEL in sources)
        assertTrue(ThemeColorSource.WINTER_FROST in sources)
        assertTrue(ThemeColorSource.FIRESIDE_HOLLY in sources)
        assertTrue(ThemeColorSource.SIMP_DEFAULT in sources)
        assertTrue(ThemeColorSource.MIDNIGHT_VIOLET in sources)
        assertTrue(ThemeColorSource.CRIMSON_VELVET in sources)
        assertTrue(ThemeColorSource.AURORA_EMERALD in sources)
    }

    @Test
    fun `all 9 theme presets resolve distinct accents, pure black OLED background, and cool plus warm glows`() {
        val albumDom = Color(0xFFAA2244)
        val albumAcc = Color(0xFFFF6688)

        val titles = mutableSetOf<String>()
        ThemeColorSource.entries.forEach { source ->
            val spec = AestheticThemeCatalog.resolve(
                source = source,
                albumDominant = albumDom,
                albumAccent = albumAcc
            )
            assertEquals(source, spec.source)
            assertEquals(PureBlack, spec.oledBackground)
            assertTrue(spec.title.isNotBlank())
            assertTrue(spec.tagline.isNotBlank())
            assertEquals(3, spec.previewStops.size)
            assertTrue(spec.coolGlowColor.alpha > 0.5f)
            assertTrue(spec.warmGlowColor.alpha > 0.5f)
            assertTrue("Duplicate theme title ${spec.title}", titles.add(spec.title))
        }

        val grey = AestheticThemeCatalog.resolve(ThemeColorSource.GREYSCALE, albumDom, albumAcc)
        assertEquals("Greyscale (Default)", grey.title)
        assertEquals(PureBlack, grey.oledBackground)

        assertTrue(AestheticThemeCatalog.isWinterTheme(ThemeColorSource.NORDIC_NOEL))
        assertTrue(AestheticThemeCatalog.isWinterTheme(ThemeColorSource.WINTER_FROST))
        assertTrue(AestheticThemeCatalog.isWinterTheme(ThemeColorSource.FIRESIDE_HOLLY))
        assertFalse(AestheticThemeCatalog.isWinterTheme(ThemeColorSource.GREYSCALE))
        assertFalse(AestheticThemeCatalog.isWinterTheme(ThemeColorSource.ALBUM_ART))
    }

    @Test
    fun `default ThemeMode is OLED_BLACK pure black`() {
        assertEquals(ThemeMode.OLED_BLACK, ThemeMode.fromPrefName(null))
        assertEquals(ThemeMode.OLED_BLACK, ThemeMode.fromPrefName(""))
        assertEquals(ThemeMode.OLED_BLACK, ThemeMode.fromPrefName("UNKNOWN"))
        assertEquals(ThemeMode.DARK_SLATE, ThemeMode.fromPrefName("DARK_SLATE"))
    }

    @Test
    fun `legacy and winter theme preferences map safely into 9-theme set defaulting to Greyscale`() {
        assertEquals(ThemeColorSource.GREYSCALE, ThemeColorSource.fromPrefName(null))
        assertEquals(ThemeColorSource.GREYSCALE, ThemeColorSource.fromPrefName(""))
        assertEquals(ThemeColorSource.GREYSCALE, ThemeColorSource.fromPrefName("WALLPAPER"))
        assertEquals(ThemeColorSource.GREYSCALE, ThemeColorSource.fromPrefName("CUSTOM"))
        assertEquals(ThemeColorSource.GREYSCALE, ThemeColorSource.fromPrefName("GREYSCALE"))
        assertEquals(ThemeColorSource.ALBUM_ART, ThemeColorSource.fromPrefName("ALBUM_ART"))
        assertEquals(ThemeColorSource.SIMP_DEFAULT, ThemeColorSource.fromPrefName("ABYSSAL_BLUE"))
        assertEquals(ThemeColorSource.MIDNIGHT_VIOLET, ThemeColorSource.fromPrefName("CYBER_NEON"))
        assertEquals(ThemeColorSource.CRIMSON_VELVET, ThemeColorSource.fromPrefName("GOLDEN_DUSK"))
        assertEquals(ThemeColorSource.AURORA_EMERALD, ThemeColorSource.fromPrefName("AURORA_EMERALD"))
        assertEquals(ThemeColorSource.NORDIC_NOEL, ThemeColorSource.fromPrefName("NORDIC_NOEL"))
        assertEquals(ThemeColorSource.PRISM_GOLD, ThemeColorSource.fromPrefName("PRISM_GOLD"))
        assertEquals(ThemeColorSource.WINTER_FROST, ThemeColorSource.fromPrefName("WINTER_FROST"))
        assertEquals(ThemeColorSource.FIRESIDE_HOLLY, ThemeColorSource.fromPrefName("FIRESIDE_HOLLY"))
    }
}
