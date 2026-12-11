package com.example.ecodot.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricSeekFormatterTest {

    @Test
    fun formatTimestampMs_handlesZeroNegativeAndMinutesCorrectly() {
        assertEquals("0:00", LyricSeekFormatter.formatTimestampMs(-500L))
        assertEquals("0:00", LyricSeekFormatter.formatTimestampMs(0L))
        assertEquals("0:07", LyricSeekFormatter.formatTimestampMs(7_400L))
        assertEquals("1:05", LyricSeekFormatter.formatTimestampMs(65_000L))
        assertEquals("12:34", LyricSeekFormatter.formatTimestampMs((12 * 60 + 34) * 1000L))
    }

    @Test
    fun shouldShowJumpToCurrentPill_reflectsVisibleActiveLineAndModes() {
        assertTrue(
            LyricSeekFormatter.shouldShowJumpToCurrentPill(
                currentLineIndex = 12,
                visibleItemIndices = listOf(0, 1, 2, 3),
                isSelectionMode = false
            )
        )
        assertFalse(
            LyricSeekFormatter.shouldShowJumpToCurrentPill(
                currentLineIndex = 2,
                visibleItemIndices = listOf(0, 1, 2, 3),
                isSelectionMode = false
            )
        )
        assertFalse(
            LyricSeekFormatter.shouldShowJumpToCurrentPill(
                currentLineIndex = 12,
                visibleItemIndices = listOf(0, 1, 2, 3),
                isSelectionMode = true
            )
        )
        assertFalse(
            LyricSeekFormatter.shouldShowJumpToCurrentPill(
                currentLineIndex = -1,
                visibleItemIndices = listOf(0, 1, 2),
                isSelectionMode = false
            )
        )
    }
}
