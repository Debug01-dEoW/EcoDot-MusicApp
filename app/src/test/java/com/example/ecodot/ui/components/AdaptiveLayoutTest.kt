package com.example.ecodot.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutTest {

    @Test
    fun `width and height size classes match Material 3 breakpoints`() {
        assertEquals(WindowWidthClass.COMPACT, AdaptiveMath.classifyWidth(320f))
        assertEquals(WindowWidthClass.COMPACT, AdaptiveMath.classifyWidth(599f))
        assertEquals(WindowWidthClass.MEDIUM, AdaptiveMath.classifyWidth(600f))
        assertEquals(WindowWidthClass.MEDIUM, AdaptiveMath.classifyWidth(839f))
        assertEquals(WindowWidthClass.EXPANDED, AdaptiveMath.classifyWidth(840f))
        assertEquals(WindowWidthClass.EXPANDED, AdaptiveMath.classifyWidth(1200f))

        assertEquals(WindowHeightClass.COMPACT, AdaptiveMath.classifyHeight(360f))
        assertEquals(WindowHeightClass.COMPACT, AdaptiveMath.classifyHeight(479f))
        assertEquals(WindowHeightClass.MEDIUM, AdaptiveMath.classifyHeight(480f))
        assertEquals(WindowHeightClass.MEDIUM, AdaptiveMath.classifyHeight(899f))
        assertEquals(WindowHeightClass.EXPANDED, AdaptiveMath.classifyHeight(900f))
    }

    @Test
    fun `portrait phone and Flip cover display stay stacked with bottom nav`() {
        // Flip outer cover screen (~300x580)
        assertFalse(AdaptiveMath.shouldUseNavigationRail(300f, 580f, FoldPosture.FLAT))
        assertEquals(
            PlayerLayoutMode.STACKED,
            AdaptiveMath.computePlayerLayoutMode(300f, 580f, FoldPosture.FLAT)
        )

        // Standard portrait phone (411x891)
        assertFalse(AdaptiveMath.shouldUseNavigationRail(411f, 891f, FoldPosture.FLAT))
        assertEquals(
            PlayerLayoutMode.STACKED,
            AdaptiveMath.computePlayerLayoutMode(411f, 891f, FoldPosture.FLAT)
        )
    }

    @Test
    fun `rotated landscape phone enables navigation rail and side-by-side player`() {
        val widthDp = 780f
        val heightDp = 360f

        assertTrue(AdaptiveMath.shouldUseNavigationRail(widthDp, heightDp, FoldPosture.FLAT))
        assertEquals(
            PlayerLayoutMode.SIDE_BY_SIDE,
            AdaptiveMath.computePlayerLayoutMode(widthDp, heightDp, FoldPosture.FLAT)
        )
        assertEquals(2, AdaptiveMath.computeQuickPicksRows(heightDp, isLandscape = true))
        assertEquals(2, AdaptiveMath.computeCompactShelfRows(heightDp, isLandscape = true))
    }

    @Test
    fun `foldable postures adapt for tabletop Flip and book or flat Fold`() {
        // Galaxy Z Flip half-folded Flex / Tabletop mode
        assertEquals(
            PlayerLayoutMode.TOP_BOTTOM_HINGE,
            AdaptiveMath.computePlayerLayoutMode(411f, 891f, FoldPosture.TABLETOP)
        )

        // Galaxy Z Fold half-opened Book hinge posture
        assertTrue(AdaptiveMath.shouldUseNavigationRail(680f, 840f, FoldPosture.BOOK))
        assertEquals(
            PlayerLayoutMode.SIDE_BY_SIDE,
            AdaptiveMath.computePlayerLayoutMode(680f, 840f, FoldPosture.BOOK)
        )

        // Unfolded Galaxy Z Fold / Tablet wide screen
        assertTrue(AdaptiveMath.shouldUseNavigationRail(840f, 760f, FoldPosture.FLAT))
        assertEquals(
            PlayerLayoutMode.SIDE_BY_SIDE,
            AdaptiveMath.computePlayerLayoutMode(840f, 760f, FoldPosture.FLAT)
        )
    }

    @Test
    fun `home shelf rows and horizontal grid column width scale across phones foldables and tablets`() {
        // Portrait phone uses 4 quick picks rows and 3 shelf rows
        assertEquals(4, AdaptiveMath.computeQuickPicksRows(heightDp = 860f, isLandscape = false))
        assertEquals(3, AdaptiveMath.computeCompactShelfRows(heightDp = 860f, isLandscape = false))

        // Compact phone width (~360dp) gives ~316dp row width; Flip cover (~300dp) gives 256dp
        assertEquals(256f, AdaptiveMath.computeHorizontalGridColumnWidth(300f), 0.01f)
        assertEquals(316f, AdaptiveMath.computeHorizontalGridColumnWidth(360f), 0.01f)

        // Large foldable / tablet (>404dp) clamps column width to maxItemWidthDp instead of stretching
        assertEquals(360f, AdaptiveMath.computeHorizontalGridColumnWidth(880f, maxItemWidthDp = 360f), 0.01f)

        // Grid columns scale between minCols and maxCols
        assertEquals(2, AdaptiveMath.computeGridColumns(availableWidthDp = 300f, minCardWidthDp = 156f))
        assertEquals(3, AdaptiveMath.computeGridColumns(availableWidthDp = 420f, minCardWidthDp = 114f))
        assertEquals(6, AdaptiveMath.computeGridColumns(availableWidthDp = 1200f, minCardWidthDp = 114f))
    }

    @Test
    fun `adaptive artwork and bottom padding respect chrome and pane bounds`() {
        val portraitArt = AdaptiveMath.computeAdaptiveArtworkSizeDp(paneWidthDp = 411f, paneHeightDp = 891f, isTwoPane = false)
        assertTrue(portraitArt in 150f..400f)

        val landscapeArt = AdaptiveMath.computeAdaptiveArtworkSizeDp(paneWidthDp = 360f, paneHeightDp = 320f, isTwoPane = true)
        assertTrue(landscapeArt in 140f..380f)
        assertTrue(landscapeArt <= 320f * 0.78f + 0.01f)

        assertEquals(
            144f,
            AdaptiveMath.computeBottomContentPaddingDp(showNavChrome = true, hasMiniPlayer = true, useNavigationRail = false),
            0.01f
        )
        assertEquals(
            92f,
            AdaptiveMath.computeBottomContentPaddingDp(showNavChrome = true, hasMiniPlayer = true, useNavigationRail = true),
            0.01f
        )
        assertEquals(
            24f,
            AdaptiveMath.computeBottomContentPaddingDp(showNavChrome = false, hasMiniPlayer = false, useNavigationRail = false),
            0.01f
        )
    }
}
