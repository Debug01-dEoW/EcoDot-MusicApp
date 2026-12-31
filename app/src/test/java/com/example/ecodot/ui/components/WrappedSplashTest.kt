package com.example.ecodot.ui.components

import com.example.ecodot.data.local.prefs.AppLogoStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WrappedSplashTest {

    @Test
    fun wrappedSplashPalette_mapsEveryLogoStyleAndDistinctPrimaryAccent() {
        val primaries = AppLogoStyle.entries.map { WrappedSplashMath.paletteFor(it).primary }.toSet()
        assertEquals(AppLogoStyle.entries.size, primaries.size)
        assertEquals(
            com.example.ecodot.R.drawable.ic_logo_prism_gold_fg,
            WrappedSplashMath.paletteFor(AppLogoStyle.PRISM_GOLD).foregroundLogoRes
        )
    }

    @Test
    fun wrappedSplashEasing_staysBoundedAndSmooth() {
        assertEquals(0f, WrappedSplashMath.smoothStep(0f, 0.2f, 0.8f), 0.0001f)
        assertEquals(1f, WrappedSplashMath.smoothStep(0.9f, 0.2f, 0.8f), 0.0001f)
        assertTrue(WrappedSplashMath.smoothStep(0.5f, 0.2f, 0.8f) in 0.49f..0.51f)
        assertEquals(0f, WrappedSplashMath.easeOutBack(0f), 0.0001f)
        assertEquals(1f, WrappedSplashMath.easeOutBack(1f), 0.0001f)
    }
}
