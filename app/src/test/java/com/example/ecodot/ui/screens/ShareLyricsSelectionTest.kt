package com.example.ecodot.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareLyricsSelectionTest {

    @Test
    fun `contiguous selection adds, trims edges, caps at 4 lines, and clears single line`() {
        var range = ShareLyricsSelection.toggleLine(null, 4)
        assertEquals(4..4, range)
        assertEquals(1, ShareLyricsSelection.lineCount(range))

        // Bridging to line 6 yields 4..6 (3 lines)
        range = ShareLyricsSelection.toggleLine(range, 6)
        assertEquals(4..6, range)
        assertEquals(3, ShareLyricsSelection.lineCount(range))

        // Extending to line 7 yields 4..7 (max 4 lines)
        range = ShareLyricsSelection.toggleLine(range, 7)
        assertEquals(4..7, range)
        assertEquals(MAX_SHARE_LYRIC_LINES, ShareLyricsSelection.lineCount(range))

        // Tapping line 8 would make 5 lines -> resets cleanly to 8..8
        range = ShareLyricsSelection.toggleLine(range, 8)
        assertEquals(8..8, range)

        // Expand back to 4 lines and test edge trimming + single deselect
        range = ShareLyricsSelection.toggleLine(range, 11)
        assertEquals(8..11, range)
        range = ShareLyricsSelection.toggleLine(range, 8)
        assertEquals(9..11, range)
        range = ShareLyricsSelection.toggleLine(range, 11)
        assertEquals(9..10, range)
        range = ShareLyricsSelection.toggleLine(range, 10)
        assertEquals(9..9, range)
        range = ShareLyricsSelection.toggleLine(range, 9)
        assertNull(range)
        assertEquals(0, ShareLyricsSelection.lineCount(range))
    }

    @Test
    fun `palettes provide 5 swatches and flip ink for light Cream Paper vs dark obsidian`() {
        val palettes = shareLyricsPalettes(Color.Black)
        assertEquals(5, palettes.size)
        assertTrue(palettes.first().luminance() >= 0.015f)
        assertTrue(SHARE_LYRICS_CREAM_PAPER in palettes)

        assertEquals(Color(0xFF141414), shareCardInkColor(SHARE_LYRICS_CREAM_PAPER))
        assertEquals(Color.White, shareCardInkColor(Color(0xFF1F1F1F)))
        assertEquals(Color(0xFF141414), shareTintOn(Color.White))
        assertEquals(Color.White, shareTintOn(Color(0xFF1F1F1F)))
    }

    @Test
    fun `theme presets provide strictly 5 illustrated themes with high-contrast inks`() {
        assertEquals(5, CardThemePreset.entries.size)
        val names = CardThemePreset.entries.map { it.displayName }.toSet()
        assertEquals(5, names.size)

        val sakuraBg = resolveCardBackgroundColor(CardThemePreset.SAKURA_BLOOM, Color.Black, Color.Blue)
        val sakuraInk = resolveCardInkColor(CardThemePreset.SAKURA_BLOOM, sakuraBg)
        assertTrue(sakuraInk.luminance() < 0.1f)

        val midnightBg = resolveCardBackgroundColor(CardThemePreset.MIDNIGHT_SKETCH, Color.Black, Color.Blue)
        val midnightInk = resolveCardInkColor(CardThemePreset.MIDNIGHT_SKETCH, midnightBg)
        assertEquals(Color.White, midnightInk)

        val auraBg = resolveCardBackgroundColor(CardThemePreset.SONIC_AURA, Color.Black, Color(0xFF2266AA))
        assertTrue(auraBg != Color.Black)
    }
}
