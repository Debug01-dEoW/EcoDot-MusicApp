package com.example.ecodot.util

import com.example.ecodot.data.local.prefs.AppLogoStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AppIconAndLogoTest {

    @Test
    fun appLogoStyle_defaultsToAuraGradientAndMapsAllFourVariants() {
        assertEquals(AppLogoStyle.AURA_GRADIENT, AppLogoStyle.fromPrefName(null))
        assertEquals(AppLogoStyle.AURA_GRADIENT, AppLogoStyle.fromPrefName(""))
        assertEquals(AppLogoStyle.AURA_GRADIENT, AppLogoStyle.fromPrefName("UNKNOWN_STYLE"))

        AppLogoStyle.entries.forEach { style ->
            assertEquals(style, AppLogoStyle.fromPrefName(style.name))
        }
    }

    @Test
    fun appIconManager_mapsDistinctAliasesAndPreviewResourcesForAllFourLogos() {
        assertEquals(4, AppLogoStyle.entries.size)
        val aliases = AppLogoStyle.entries.map { it.aliasClassName }.toSet()
        val drawables = AppLogoStyle.entries.map { AppIconManager.previewDrawableFor(it) }.toSet()

        assertEquals(4, aliases.size)
        assertEquals(4, drawables.size)
        assertEquals("com.example.ecodot.LauncherAura", AppLogoStyle.AURA_GRADIENT.aliasClassName)
        AppIconManager.previewDrawableFor(AppLogoStyle.AURA_GRADIENT).let { auraId ->
            assertNotEquals(0, auraId)
        }
    }

    @Test
    fun appIconManager_notificationCandidatesPrioritizeRasterPreviewBeforeAdaptiveMipmaps() {
        AppLogoStyle.entries.forEach { style ->
            val candidates = AppIconManager.notificationBitmapCandidatesFor(style)
            assertEquals(3, candidates.size)
            assertEquals(AppIconManager.previewDrawableFor(style), candidates[0])
            assertEquals(AppIconManager.launcherBitmapResFor(style), candidates[1])
            assertNotEquals(candidates[0], candidates[1])
        }
    }
}
