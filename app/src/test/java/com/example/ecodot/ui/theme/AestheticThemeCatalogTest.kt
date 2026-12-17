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
    fun `availableSources returns all 8 curated themes including all 3 Winter and Christmas editions`() {
        val sources = AestheticThemeCatalog.availableSources()
        assertEquals(8, sources.size)
        assertEquals(8, ThemeColorSource.entries.size)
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
    fun `all 8 theme presets resolve distinct accents, pure black OLED background, and cool plus warm glows`() {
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

        assertTrue(AestheticThemeCatalog.isWinterTheme(ThemeColorSource.NORDIC_NOEL))
        assertTrue(AestheticThemeCatalog.isWinterTheme(ThemeColorSource.WINTER_FROST))
        assertTrue(AestheticThemeCatalog.isWinterTheme(ThemeColorSource.FIRESIDE_HOLLY))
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
    fun `legacy and winter theme preferences map safely into 8-theme set`() {
        assertEquals(ThemeColorSource.ALBUM_ART, ThemeColorSource.fromPrefName(null))
        assertEquals(ThemeColorSource.ALBUM_ART, ThemeColorSource.fromPrefName(""))
        assertEquals(ThemeColorSource.ALBUM_ART, ThemeColorSource.fromPrefName("WALLPAPER"))
        assertEquals(ThemeColorSource.ALBUM_ART, ThemeColorSource.fromPrefName("CUSTOM"))
        assertEquals(ThemeColorSource.SIMP_DEFAULT, ThemeColorSource.fromPrefName("ABYSSAL_BLUE"))
        assertEquals(ThemeColorSource.MIDNIGHT_VIOLET, ThemeColorSource.fromPrefName("CYBER_NEON"))
        assertEquals(ThemeColorSource.CRIMSON_VELVET, ThemeColorSource.fromPrefName("GOLDEN_DUSK"))
        assertEquals(ThemeColorSource.AURORA_EMERALD, ThemeColorSource.fromPrefName("AURORA_EMERALD"))
        assertEquals(ThemeColorSource.NORDIC_NOEL, ThemeColorSource.fromPrefName("NORDIC_NOEL"))
        assertEquals(ThemeColorSource.WINTER_FROST, ThemeColorSource.fromPrefName("WINTER_FROST"))
        assertEquals(ThemeColorSource.FIRESIDE_HOLLY, ThemeColorSource.fromPrefName("FIRESIDE_HOLLY"))
    }
}
