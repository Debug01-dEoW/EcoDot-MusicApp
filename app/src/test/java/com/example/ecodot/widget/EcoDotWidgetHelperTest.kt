package com.example.ecodot.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class EcoDotWidgetHelperTest {

    @Test
    fun resolve_wideHorizontalCardsStayWide() {
        assertEquals(WidgetLayoutMode.WIDE, WidgetLayoutModeResolver.resolve(320f, 120f))
        assertEquals(WidgetLayoutMode.WIDE, WidgetLayoutModeResolver.resolve(280f, 130f))
        assertEquals(WidgetLayoutMode.WIDE, WidgetLayoutModeResolver.resolve(380f, 150f))
        assertEquals(WidgetLayoutMode.WIDE, WidgetLayoutModeResolver.resolve(250f, 110f))
    }

    @Test
    fun resolve_resizedSquareAndTallCardsSwitchToSquare() {
        assertEquals(WidgetLayoutMode.SQUARE, WidgetLayoutModeResolver.resolve(160f, 160f))
        assertEquals(WidgetLayoutMode.SQUARE, WidgetLayoutModeResolver.resolve(220f, 210f))
        assertEquals(WidgetLayoutMode.SQUARE, WidgetLayoutModeResolver.resolve(320f, 240f))
        assertEquals(WidgetLayoutMode.SQUARE, WidgetLayoutModeResolver.resolve(190f, 140f))
        assertEquals(WidgetLayoutMode.SQUARE, WidgetLayoutModeResolver.resolve(240f, 185f))
    }

    @Test
    fun formatElapsedAndRemaining_matchReferenceWidgetStyle() {
        assertEquals("1:43", WidgetLayoutModeResolver.formatElapsed(103_000L))
        assertEquals("\u22124:23", WidgetLayoutModeResolver.formatRemaining(103_000L, 366_000L))
        assertEquals("0:00", WidgetLayoutModeResolver.formatElapsed(-500L))
        assertEquals("\u22120:00", WidgetLayoutModeResolver.formatRemaining(400_000L, 366_000L))
        assertEquals("1:02:05", WidgetLayoutModeResolver.formatElapsed(3_725_000L))
    }

    @Test
    fun progressPermille_clampsAndHandlesZeroDuration() {
        assertEquals(0, WidgetLayoutModeResolver.progressPermille(5_000L, 0L))
        assertEquals(0, WidgetLayoutModeResolver.progressPermille(-100L, 10_000L))
        assertEquals(500, WidgetLayoutModeResolver.progressPermille(5_000L, 10_000L))
        assertEquals(1000, WidgetLayoutModeResolver.progressPermille(15_000L, 10_000L))
    }

    @Test
    fun dynamicPalette_derivesDistinctSongTintedAccents() {
        val redSeed = 0xFFB81D24.toInt()
        val blueSeed = 0xFF1D62B8.toInt()
        val redPalette = WidgetDynamicPalette.fromSeedColor(redSeed)
        val bluePalette = WidgetDynamicPalette.fromSeedColor(blueSeed)

        val redR = (redPalette.primaryAccent shr 16) and 0xFF
        val redB = redPalette.primaryAccent and 0xFF
        val blueR = (bluePalette.primaryAccent shr 16) and 0xFF
        val blueB = bluePalette.primaryAccent and 0xFF

        org.junit.Assert.assertTrue("Red cover should yield warmer accent", redR > redB)
        org.junit.Assert.assertTrue("Blue cover should yield cooler accent", blueB > blueR)
        org.junit.Assert.assertNotEquals(redPalette.surfaceTop, bluePalette.surfaceTop)
    }
}
