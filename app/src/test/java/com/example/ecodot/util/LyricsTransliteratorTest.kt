package com.example.ecodot.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTransliteratorTest {

    private val hindiLine = "बेहद और बेशुमार आया है"
    private val punjabiLine = "ਸਤ ਸ੍ਰੀ ਅਕਾਲ"
    private val englishLine = "All I need in this life"

    @Test
    fun romanizeOrNull_whenDisabled_returnsNullEvenForDevanagari() {
        val out = LyricsTransliterator.romanizeOrNull(
            text = hindiLine,
            enabled = false,
            allowedLanguages = emptySet()
        )
        assertNull(out)
    }

    @Test
    fun romanizeOrNull_whenAllLanguagesEnabled_transliteratesHindiAndPunjabi() {
        val hindiRomanized = LyricsTransliterator.romanizeOrNull(
            text = hindiLine,
            enabled = true,
            allowedLanguages = emptySet()
        )
        val punjabiRomanized = LyricsTransliterator.romanizeOrNull(
            text = punjabiLine,
            enabled = true,
            allowedLanguages = emptySet()
        )

        assertNotNull(hindiRomanized)
        assertTrue(hindiRomanized!!.any { it in 'a'..'z' })
        assertNotNull(punjabiRomanized)
        assertTrue(punjabiRomanized!!.any { it in 'a'..'z' })
    }

    @Test
    fun romanizeOrNull_languageFiltering_respectsSelectedScriptsOnly() {
        val onlyPunjabi = setOf(RomanizationLanguage.PUNJABI_GURMUKHI.name)
        assertNull(
            LyricsTransliterator.romanizeOrNull(
                text = hindiLine,
                enabled = true,
                allowedLanguages = onlyPunjabi
            )
        )
        assertNotNull(
            LyricsTransliterator.romanizeOrNull(
                text = punjabiLine,
                enabled = true,
                allowedLanguages = onlyPunjabi
            )
        )

        val onlyHindi = setOf(RomanizationLanguage.HINDI_DEVANAGARI.name)
        assertNotNull(
            LyricsTransliterator.romanizeOrNull(
                text = hindiLine,
                enabled = true,
                allowedLanguages = onlyHindi
            )
        )
        assertNull(
            LyricsTransliterator.romanizeOrNull(
                text = punjabiLine,
                enabled = true,
                allowedLanguages = onlyHindi
            )
        )
    }

    @Test
    fun romanizeOrNull_latinOnlyText_alwaysReturnsNull() {
        assertNull(LyricsTransliterator.romanizeOrNull(englishLine, enabled = true))
        assertFalse(
            LyricsTransliterator.needsRomanization(
                englishLine,
                allowedLanguages = RomanizationLanguage.entries.map { it.name }.toSet()
            )
        )
    }
}
