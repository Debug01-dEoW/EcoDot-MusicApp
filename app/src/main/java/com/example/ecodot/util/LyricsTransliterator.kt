package com.example.ecodot.util

import android.os.Build

/**
 * Supported non-Latin script families users can enable/disable individually for lyrics romanization.
 */
enum class RomanizationLanguage(
    val label: String,
    val subtitle: String
) {
    HINDI_DEVANAGARI("Hindi & Devanagari", "Hindi, Marathi, Nepali, Sanskrit"),
    PUNJABI_GURMUKHI("Punjabi (Gurmukhi)", "Punjabi lyrics"),
    RUSSIAN_CYRILLIC("Cyrillic", "Russian, Ukrainian, Bulgarian"),
    BENGALI("Bengali & Assamese", "Requires Android 10+"),
    SOUTH_INDIAN("Tamil, Telugu, Kannada & Malayalam", "Requires Android 10+"),
    ARABIC_PERSIAN_URDU("Arabic, Urdu & Persian", "Requires Android 10+"),
    JAPANESE("Japanese (Romaji)", "Hiragana, Katakana, Kanji (Android 10+)"),
    KOREAN("Korean (Hangul)", "Hangul syllables (Android 10+)"),
    OTHER("Other Non-Latin Scripts", "Thai, Greek, Georgian, etc. (Android 10+)")
}

/**
 * Converts non-Latin script lyrics (Hindi/Devanagari, Punjabi/Gurmukhi, Bengali, Tamil, Arabic,
 * Korean, Japanese, Cyrillic, etc.) into clean, readable Latin romanization to display
 * alongside original lyrics. Returns null for text that is already purely Latin/punctuation or disabled.
 */
object LyricsTransliterator {

    @Volatile
    private var icuChecked = false
    @Volatile
    private var icuTransliterateFn: ((String) -> String)? = null

    fun detectScriptLanguage(ch: Char): RomanizationLanguage? {
        if (!Character.isLetter(ch) || isLatinLetter(ch)) return null
        val code = ch.code
        return when {
            code in 0x0900..0x097F -> RomanizationLanguage.HINDI_DEVANAGARI
            code in 0x0A00..0x0A7F -> RomanizationLanguage.PUNJABI_GURMUKHI
            code in 0x0400..0x04FF -> RomanizationLanguage.RUSSIAN_CYRILLIC
            code in 0x0980..0x09FF -> RomanizationLanguage.BENGALI
            code in 0x0B80..0x0BFF ||
                code in 0x0C00..0x0C7F ||
                code in 0x0C80..0x0CFF ||
                code in 0x0D00..0x0D7F -> RomanizationLanguage.SOUTH_INDIAN
            code in 0x0600..0x06FF ||
                code in 0x0750..0x077F ||
                code in 0xFB50..0xFDFF ||
                code in 0xFE70..0xFEFF -> RomanizationLanguage.ARABIC_PERSIAN_URDU
            code in 0x3040..0x30FF ||
                code in 0x31F0..0x31FF ||
                code in 0x4E00..0x9FFF -> RomanizationLanguage.JAPANESE
            code in 0xAC00..0xD7AF ||
                code in 0x1100..0x11FF ||
                code in 0x3130..0x318F -> RomanizationLanguage.KOREAN
            else -> RomanizationLanguage.OTHER
        }
    }

    fun needsRomanization(
        text: String,
        allowedLanguages: Set<String> = emptySet()
    ): Boolean {
        if (text.isBlank()) return false
        for (i in text.indices) {
            val lang = detectScriptLanguage(text[i])
            if (lang != null && (allowedLanguages.isEmpty() || lang.name in allowedLanguages)) {
                return true
            }
        }
        return false
    }

    private fun isLatinLetter(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x0041..0x005A) ||
            (code in 0x0061..0x007A) ||
            (code in 0x00C0..0x024F) ||
            (code in 0x1E00..0x1EFF)
    }

    /**
     * Returns a clean romanized reading line if [enabled] is true and [text] contains an enabled
     * non-Latin script, or `null` when disabled, blank, purely Latin, or unchanged.
     */
    fun romanizeOrNull(
        text: String,
        enabled: Boolean = true,
        allowedLanguages: Set<String> = emptySet()
    ): String? {
        if (!enabled || !needsRomanization(text, allowedLanguages)) return null

        val converted = transliterateText(text, allowedLanguages).trim()
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex(" ([,.!?;:])"), "$1")
        if (converted.isBlank() || converted.equals(text.trim(), ignoreCase = true)) {
            return null
        }
        return converted
    }

    internal fun transliterateText(
        input: String,
        allowedLanguages: Set<String> = emptySet()
    ): String {
        fun isAllowed(lang: RomanizationLanguage): Boolean =
            allowedLanguages.isEmpty() || lang.name in allowedLanguages

        val out = StringBuilder(input.length * 2)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            val code = ch.code
            when {
                code in 0x0900..0x097F && isAllowed(RomanizationLanguage.HINDI_DEVANAGARI) -> {
                    i = appendDevanagariRun(input, i, out)
                }
                code in 0x0A00..0x0A7F && isAllowed(RomanizationLanguage.PUNJABI_GURMUKHI) -> {
                    i = appendGurmukhiRun(input, i, out)
                }
                code in 0x0400..0x04FF && isAllowed(RomanizationLanguage.RUSSIAN_CYRILLIC) -> {
                    out.append(cyrillicCharToLatin(ch))
                    i++
                }
                !isLatinLetter(ch) && Character.isLetter(ch) -> {
                    val scriptLang = detectScriptLanguage(ch)
                    val start = i
                    while (i < input.length && !isLatinLetter(input[i]) &&
                        input[i].code !in 0x0900..0x097F &&
                        input[i].code !in 0x0A00..0x0A7F &&
                        input[i].code !in 0x0400..0x04FF &&
                        (Character.isLetter(input[i]) || Character.getType(input[i]).let {
                            it == Character.NON_SPACING_MARK.toInt() ||
                                it == Character.COMBINING_SPACING_MARK.toInt()
                        })
                    ) {
                        i++
                    }
                    val segment = input.substring(start, i)
                    if (scriptLang != null && isAllowed(scriptLang)) {
                        out.append(icuTransliterateOrKeep(segment))
                    } else {
                        out.append(segment)
                    }
                }
                else -> {
                    out.append(ch)
                    i++
                }
            }
        }
        return out.toString()
    }

    private fun icuTransliterateOrKeep(segment: String): String {
        val fn = getIcuTransliterator() ?: return segment
        return runCatching { fn(segment) }.getOrDefault(segment)
    }

    private fun getIcuTransliterator(): ((String) -> String)? {
        if (icuChecked) return icuTransliterateFn
        synchronized(this) {
            if (!icuChecked) {
                icuTransliterateFn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching {
                        val tr = android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII")
                        val fn: (String) -> String = { s -> tr.transliterate(s) }
                        fn
                    }.getOrNull()
                } else null
                icuChecked = true
            }
        }
        return icuTransliterateFn
    }

    private fun appendDevanagariRun(s: String, startIndex: Int, out: StringBuilder): Int {
        var i = startIndex
        while (i < s.length && s[i].code in 0x0900..0x097F) {
            val c = s[i]
            val next = s.getOrNull(i + 1)

            // Handle nukta-modified consonants (e.g. क़->q, ख़->kh, ग़->gh, ज़->z, फ़->f, ड़->r, ढ़->rh)
            val baseConsonant = if (next == '\u093C') {
                i += 2
                DEVANAGARI_NUKTA_CONSONANTS[c] ?: DEVANAGARI_CONSONANTS[c]
            } else {
                val mapped = DEVANAGARI_CONSONANTS[c]
                if (mapped != null) {
                    i++
                    mapped
                } else null
            }

            if (baseConsonant != null) {
                out.append(baseConsonant)
                var hasVirama = false
                var hasMatra = false
                while (i < s.length) {
                    val m = s[i]
                    when {
                        m == '\u094D' -> { // Virama / Halant suppresses inherent 'a'
                            hasVirama = true
                            i++
                            break
                        }
                        m in DEVANAGARI_MATRAS -> {
                            out.append(DEVANAGARI_MATRAS.getValue(m))
                            hasMatra = true
                            i++
                        }
                        m == '\u0902' || m == '\u0901' -> { // Anusvara / Chandrabindu
                            if (!hasMatra && !hasVirama) {
                                out.append('a')
                                hasMatra = true
                            }
                            out.append(nasalForFollowing(s.getOrNull(i + 1)))
                            i++
                        }
                        m == '\u0903' -> { // Visarga
                            if (!hasMatra && !hasVirama) {
                                out.append('a')
                                hasMatra = true
                            }
                            out.append('h')
                            i++
                        }
                        else -> break
                    }
                }
                if (!hasVirama && !hasMatra) {
                    out.append('a')
                }
                continue
            }

            // Independent vowel or sign
            val indep = DEVANAGARI_VOWELS[c]
            if (indep != null) {
                out.append(indep)
                i++
                // Trailing nasal/visarga attached to independent vowel
                while (i < s.length) {
                    val m = s[i]
                    if (m == '\u0902' || m == '\u0901') {
                        out.append(nasalForFollowing(s.getOrNull(i + 1)))
                        i++
                    } else if (m == '\u0903') {
                        out.append('h')
                        i++
                    } else break
                }
                continue
            }

            when (c) {
                '\u0902', '\u0901' -> out.append(nasalForFollowing(s.getOrNull(i + 1)))
                '\u0903' -> out.append('h')
                '\u0964', '\u0965' -> out.append('.')
                in '\u0966'..'\u096F' -> out.append((c.code - 0x0966).toString())
                else -> Unit
            }
            i++
        }
        return i
    }

    private fun nasalForFollowing(nextChar: Char?): String {
        return when (nextChar) {
            'प', 'फ', 'ब', 'भ', 'म' -> "m"
            else -> "n"
        }
    }

    private fun appendGurmukhiRun(s: String, startIndex: Int, out: StringBuilder): Int {
        var i = startIndex
        while (i < s.length && s[i].code in 0x0A00..0x0A7F) {
            val c = s[i]
            val next = s.getOrNull(i + 1)

            val cons = if (next == '\u0A3C') {
                i += 2
                GURMUKHI_NUKTA_CONSONANTS[c] ?: GURMUKHI_CONSONANTS[c]
            } else {
                val mapped = GURMUKHI_CONSONANTS[c]
                if (mapped != null) {
                    i++
                    mapped
                } else null
            }

            if (cons != null) {
                out.append(cons)
                var hasVirama = false
                var hasMatra = false
                while (i < s.length) {
                    val m = s[i]
                    when {
                        m == '\u0A4D' -> {
                            hasVirama = true
                            i++
                            break
                        }
                        m in GURMUKHI_MATRAS -> {
                            out.append(GURMUKHI_MATRAS.getValue(m))
                            hasMatra = true
                            i++
                        }
                        m == '\u0A02' || m == '\u0A70' || m == '\u0A01' -> { // Bindi / Tippi
                            if (!hasMatra && !hasVirama) {
                                out.append('a')
                                hasMatra = true
                            }
                            out.append('n')
                            i++
                        }
                        m == '\u0A71' -> { // Addak gemination sign
                            i++
                        }
                        else -> break
                    }
                }
                if (!hasVirama && !hasMatra) {
                    out.append('a')
                }
                continue
            }

            val vowel = GURMUKHI_VOWELS[c]
            if (vowel != null) {
                out.append(vowel)
            } else when (c) {
                '\u0A02', '\u0A70', '\u0A01' -> out.append('n')
                in '\u0A66'..'\u0A6F' -> out.append((c.code - 0x0A66).toString())
                else -> Unit
            }
            i++
        }
        return i
    }

    private fun cyrillicCharToLatin(c: Char): String = when (c.lowercaseChar()) {
        'а' -> "a"; 'б' -> "b"; 'в' -> "v"; 'г' -> "g"; 'д' -> "d"
        'е' -> "e"; 'ё' -> "yo"; 'ж' -> "zh"; 'з' -> "z"; 'и' -> "i"
        'й' -> "y"; 'к' -> "k"; 'л' -> "l"; 'м' -> "m"; 'н' -> "n"
        'о' -> "o"; 'п' -> "p"; 'р' -> "r"; 'с' -> "s"; 'т' -> "t"
        'у' -> "u"; 'ф' -> "f"; 'х' -> "kh"; 'ц' -> "ts"; 'ч' -> "ch"
        'ш' -> "sh"; 'щ' -> "shch"; 'ъ' -> ""; 'ы' -> "y"; 'ь' -> ""
        'э' -> "e"; 'ю' -> "yu"; 'я' -> "ya"
        else -> c.toString()
    }

    private val DEVANAGARI_VOWELS = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee",
        'उ' to "u", 'ऊ' to "oo", 'ऋ' to "ri", 'ए' to "e",
        'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o",
        'ऍ' to "ae", 'ॐ' to "om"
    )

    private val DEVANAGARI_MATRAS = mapOf(
        '\u093E' to "aa", '\u093F' to "i", '\u0940' to "ee",
        '\u0941' to "u", '\u0942' to "oo", '\u0943' to "ri",
        '\u0947' to "e", '\u0948' to "ai", '\u094B' to "o",
        '\u094C' to "au", '\u0949' to "o", '\u0945' to "ae",
        '\u0946' to "e", '\u094A' to "o"
    )

    private val DEVANAGARI_CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
        'ळ' to "l", '\u095C' to "r", '\u095D' to "rh", '\u0958' to "q",
        '\u0959' to "kh", '\u095A' to "gh", '\u095B' to "z", '\u095E' to "f", '\u095F' to "y"
    )

    private val DEVANAGARI_NUKTA_CONSONANTS = mapOf(
        'क' to "q", 'ख' to "kh", 'ग' to "gh", 'ज' to "z",
        'ड' to "r", 'ढ' to "rh", 'फ' to "f", 'य' to "y"
    )

    private val GURMUKHI_VOWELS = mapOf(
        'ਅ' to "a", 'ਆ' to "aa", 'ਇ' to "i", 'ਈ' to "ee",
        'ਉ' to "u", 'ਊ' to "oo", 'ਏ' to "e", 'ਐ' to "ai",
        'ਓ' to "o", 'ਔ' to "au"
    )

    private val GURMUKHI_MATRAS = mapOf(
        '\u0A3E' to "aa", '\u0A3F' to "i", '\u0A40' to "ee",
        '\u0A41' to "u", '\u0A42' to "oo", '\u0A47' to "e",
        '\u0A48' to "ai", '\u0A4B' to "o", '\u0A4C' to "au"
    )

    private val GURMUKHI_CONSONANTS = mapOf(
        'ਸ' to "s", 'ਹ' to "h", 'ਕ' to "k", 'ਖ' to "kh", 'ਗ' to "g", 'ਘ' to "gh", 'ਙ' to "n",
        'ਚ' to "ch", 'ਛ' to "chh", 'ਜ' to "j", 'ਝ' to "jh", 'ਞ' to "n",
        'ਟ' to "t", 'ਠ' to "th", 'ਡ' to "d", 'ਢ' to "dh", 'ਣ' to "n",
        'ਤ' to "t", 'ਥ' to "th", 'ਦ' to "d", 'ਧ' to "dh", 'ਨ' to "n",
        'ਪ' to "p", 'ਫ' to "ph", 'ਬ' to "b", 'ਭ' to "bh", 'ਮ' to "m",
        'ਯ' to "y", 'ਰ' to "r", 'ਲ' to "l", 'ਵ' to "v", 'ੜ' to "r",
        '\u0A36' to "sh", '\u0A59' to "kh", '\u0A5A' to "gh", '\u0A5B' to "z", '\u0A5E' to "f", '\u0A33' to "l"
    )

    private val GURMUKHI_NUKTA_CONSONANTS = mapOf(
        'ਸ' to "sh", 'ਖ' to "kh", 'ਗ' to "gh", 'ਜ' to "z", 'ਫ' to "f", 'ਲ' to "l"
    )
}
