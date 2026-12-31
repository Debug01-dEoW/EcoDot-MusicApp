package com.example.ecodot.util

import com.example.ecodot.R
import com.example.ecodot.data.local.prefs.AppLogoStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AppIconAndLogoTest {

    @Test
    fun appLogoStyle_defaultsToPrismAndMapsAllFourVariants() {
        assertEquals(AppLogoStyle.CHROMATIC_GLASS, AppLogoStyle.fromPrefName(null))
        assertEquals(AppLogoStyle.CHROMATIC_GLASS, AppLogoStyle.fromPrefName(""))
        assertEquals(AppLogoStyle.CHROMATIC_GLASS, AppLogoStyle.fromPrefName("UNKNOWN_STYLE"))

        AppLogoStyle.entries.forEach { style ->
            assertEquals(style, AppLogoStyle.fromPrefName(style.name))
        }
    }

    @Test
    fun appIconManager_mapsDistinctAliasesAndPreviewResourcesForAllLogos() {
        assertEquals(5, AppLogoStyle.entries.size)
        val aliases = AppLogoStyle.entries.map { it.aliasClassName }.toSet()
        val drawables = AppLogoStyle.entries.map { AppIconManager.previewDrawableFor(it) }.toSet()

        assertEquals(5, aliases.size)
        assertEquals(5, drawables.size)
        assertEquals("com.example.ecodot.LauncherPrism", AppLogoStyle.CHROMATIC_GLASS.aliasClassName)
        assertEquals("com.example.ecodot.LauncherGold", AppLogoStyle.PRISM_GOLD.aliasClassName)
        assertEquals(R.drawable.ic_logo_preview_prism, AppIconManager.previewDrawableFor(AppLogoStyle.CHROMATIC_GLASS))
        assertEquals(R.drawable.ic_logo_preview_gold, AppIconManager.previewDrawableFor(AppLogoStyle.PRISM_GOLD))
    }

    @Test
    fun appIconManager_notificationCandidatesPrioritizeRasterPreviewBeforeAdaptiveMipmaps() {
        AppLogoStyle.entries.forEach { style ->
            val candidates = AppIconManager.notificationBitmapCandidatesFor(style)
            assertEquals(3, candidates.size)
            assertEquals(AppIconManager.previewDrawableFor(style), candidates[0])
            assertEquals(AppIconManager.launcherBitmapResFor(style), candidates[1])
            assertEquals(R.drawable.ic_logo_preview_prism, candidates[2])
            assertNotEquals(candidates[0], candidates[1])
        }
    }
}
