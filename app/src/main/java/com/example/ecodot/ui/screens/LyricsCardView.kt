package com.example.ecodot.ui.screens

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.DrawableRes
import androidx.annotation.FontRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import com.example.ecodot.ui.theme.Close
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import coil.ImageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.ecodot.R
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.MusicNote
import com.example.ecodot.ui.theme.PoppinsFontFamily
import com.example.ecodot.ui.theme.SimpIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

const val MAX_SHARE_LYRIC_LINES = 4

val SHARE_LYRICS_SEED_FALLBACK = Color(0xFF33294D)
val SHARE_LYRICS_CREAM_PAPER = Color(0xFFEBE2D0)

/**
 * Five vivid, photorealistic 3D CGI theme cards (bundled as lean WebP renders in `drawable-nodpi`)
 * paired with live 60fps floating particle/flare animations, 3D tilt parallax, holographic sheen,
 * and auto-detected key-word crayon underlines.
 */
enum class CardThemePreset(
    val displayName: String,
    val baseColor: Color,
    val inkColor: Color,
    val accentTint: Color,
    val supportsLineHighlight: Boolean,
    @param:DrawableRes val bgResId: Int
) {
    SAKURA_BLOOM(
        displayName = "Sakura",
        baseColor = Color(0xFFFF8BC0),
        inkColor = Color(0xFF320A1E),
        accentTint = Color(0xFFFF2480),
        supportsLineHighlight = true,
        bgResId = R.drawable.lyric_card_sakura
    ),
    MIDNIGHT_SKETCH(
        displayName = "Midnight",
        baseColor = Color(0xFF0E2C66),
        inkColor = Color(0xFFFFFFFF),
        accentTint = Color(0xFF5CEBFF),
        supportsLineHighlight = true,
        bgResId = R.drawable.lyric_card_midnight
    ),
    CELESTIAL_GOLD(
        displayName = "Celestial",
        baseColor = Color(0xFF2B145C),
        inkColor = Color(0xFFFFF3CC),
        accentTint = Color(0xFFFFCE5C),
        supportsLineHighlight = true,
        bgResId = R.drawable.lyric_card_celestial
    ),
    PAPER_JOURNAL(
        displayName = "Journal",
        baseColor = Color(0xFFF3D7D5),
        inkColor = Color(0xFF241116),
        accentTint = Color(0xFFE04578),
        supportsLineHighlight = true,
        bgResId = R.drawable.lyric_card_journal
    ),
    SONIC_AURA(
        displayName = "Aura",
        baseColor = Color(0xFF182242),
        inkColor = Color(0xFFFFFFFF),
        accentTint = Color(0xFF75F5FF),
        supportsLineHighlight = true,
        bgResId = R.drawable.lyric_card_aura
    )
}

/**
 * Pure contiguous line-range selection helper matching SimpMusic & Spotify lyric sharing.
 */
object ShareLyricsSelection {
    fun toggleLine(
        currentRange: IntRange?,
        index: Int,
        maxLines: Int = MAX_SHARE_LYRIC_LINES
    ): IntRange? {
        if (index < 0) return currentRange
        if (currentRange == null) return index..index

        return if (index in currentRange) {
            when {
                currentRange.first == currentRange.last -> null
                index == currentRange.first -> (index + 1)..currentRange.last
                index == currentRange.last -> currentRange.first..(index - 1)
                else -> index..index
            }
        } else {
            val newStart = minOf(currentRange.first, index)
            val newEnd = maxOf(currentRange.last, index)
            if (newEnd - newStart + 1 <= maxLines) newStart..newEnd else index..index
        }
    }

    fun lineCount(range: IntRange?): Int {
        if (range == null || range.last < range.first) return 0
        return range.last - range.first + 1
    }
}

data class SuggestedLyricClip(
    val range: IntRange,
    val label: String // "CHORUS", "HOOK", or "BEST PART"
)

data class LyricHighlightSpan(
    val lineIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val isUnderline: Boolean,
    val isHeartAnchor: Boolean = false
)

/**
 * Instagram-Story-grade best-part detector & key-word hook highlighter.
 *
 * Uses whole-block chorus repetition (Jaccard similarity across non-overlapping windows),
 * real `timeMs` song-position curves (favoring the first big chorus drop at 20%–62%),
 * pre-chorus instrumental gap entry, 8s–20s vocal cadence sweet spots, title keyword hooks,
 * and clean phrase-boundary penalties.
 */
object ShareLyricsHighlighter {

    private val titleStopwords = setOf(
        "the", "a", "an", "of", "in", "on", "to", "at", "by", "for", "and", "or",
        "feat", "ft", "remix", "version", "official", "audio", "video", "lyrics",
        "song", "edit", "mix", "slowed", "reverb", "live", "original", "from", "with"
    )

    private val danglingEndWords = setOf(
        "the", "a", "an", "to", "of", "in", "on", "at", "and", "but", "or",
        "if", "when", "that", "with", "for", "my", "your", "our", "their", "so", "as", "is"
    )

    private val weakStartWords = setOf(
        "and", "but", "or", "so", "then", "cause", "'cause", "because"
    )

    private val emotionalWords = setOf(
        "love", "loved", "loving", "heart", "hearts", "yours", "mine", "forever",
        "always", "dream", "dreams", "dreaming", "soul", "stars", "star", "moon",
        "sky", "night", "stay", "miss", "hold", "home", "feel", "magic", "fire",
        "light", "kiss", "eyes", "smile", "tears", "alive", "fly", "fall", "falling",
        "beautiful", "destiny", "never", "remember", "heaven", "angel",
        "dil", "pyaar", "pyar", "ishq", "yaad", "mohabbat", "khwab", "zindagi",
        "saath", "tera", "mera", "tum", "hum", "raat", "nasha", "baatein", "baithe",
        "sochun", "chahun", "sang", "umr", "duniya", "sapna", "dhadkan", "rooh"
    )

    private val heartAnchorWords = setOf(
        "heart", "hearts", "love", "loved", "yours", "mine", "dil", "pyaar", "pyar", "ishq", "mohabbat", "dhadkan", "rooh"
    )

    private val adLibWords = setOf("oh", "ooh", "ah", "ahh", "yeah", "yea", "uh", "hmm", "la", "na", "hey", "ayy", "woah", "whoa")
    private val headerRegex = Regex("""^\s*[\[(].*[\])]\s*$""")
    private val wordRegex = Regex("""[\p{L}\p{N}']+""")

    private fun tokenize(line: String): List<String> =
        wordRegex.findAll(line.lowercase()).map { it.value }.toList()

    private fun extractTitleKeywords(trackTitle: String): Set<String> {
        val cleaned = trackTitle
            .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
            .replace(Regex("""\s*[-–—|]\s*(remaster|live|acoustic|slowed|reverb|mix|edit|version).*$""", RegexOption.IGNORE_CASE), "")
            .lowercase()
        return wordRegex.findAll(cleaned)
            .map { it.value }
            .filter { it.length >= 2 && it !in titleStopwords }
            .toSet()
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        val inter = a.count { it in b }
        if (inter == 0) return 0f
        return inter.toFloat() / (a.size + b.size - inter).toFloat()
    }

    fun suggestBestRange(
        lines: List<String>,
        trackTitle: String,
        maxLines: Int = MAX_SHARE_LYRIC_LINES
    ): IntRange? = suggestBestClip(lines, trackTitle, emptyList(), maxLines)?.range

    /**
     * Picks the best Instagram-Story-style 3–[maxLines] clip using multi-line chorus block
     * repetition, real `timeMs` drop timing, vocal cadence, and title/phrase completeness.
     */
    fun suggestBestClip(
        lines: List<String>,
        trackTitle: String,
        timestampsMs: List<Long> = emptyList(),
        maxLines: Int = MAX_SHARE_LYRIC_LINES
    ): SuggestedLyricClip? {
        if (lines.isEmpty()) return null
        if (lines.size <= maxLines) {
            return SuggestedLyricClip(lines.indices, "BEST PART")
        }

        val tokenLists = lines.map(::tokenize)
        val tokenSets = tokenLists.map { it.toSet() }
        val titleWords = extractTitleKeywords(trackTitle)

        val hasTimestamps = timestampsMs.size == lines.size && timestampsMs.last() > timestampsMs.first()
        val totalSpanMs = if (hasTimestamps) (timestampsMs.last() - timestampsMs.first()).coerceAtLeast(1L) else 1L
        val medianGapMs = if (hasTimestamps) {
            val gaps = (1 until timestampsMs.size).map { (timestampsMs[it] - timestampsMs[it - 1]).coerceAtLeast(0L) }.sorted()
            gaps[gaps.size / 2].coerceAtLeast(1200L)
        } else 0L

        var bestRange: IntRange? = null
        var bestReason = "BEST PART"
        var bestScore = Float.NEGATIVE_INFINITY

        val preferredMin = minOf(3, maxLines)
        for (start in lines.indices) {
            for (len in preferredMin..maxLines) {
                val end = start + len - 1
                if (end >= lines.size) continue

                val windowSets = tokenSets.subList(start, end + 1)
                val unionTokens = windowSets.flatten().toSet()

                var score = 0f
                var totalChars = 0
                var validCount = 0
                var adLibLines = 0
                val uniqueNorms = mutableSetOf<String>()

                for (i in start..end) {
                    val raw = lines[i].trim()
                    val toks = tokenLists[i]
                    if (raw.isEmpty() || headerRegex.matches(raw)) {
                        score -= 10f
                        continue
                    }
                    if (toks.isEmpty()) {
                        score -= 6f
                        continue
                    }
                    validCount++
                    totalChars += raw.length
                    uniqueNorms.add(toks.joinToString(" "))
                    if (toks.all { it in adLibWords }) {
                        adLibLines++
                        score -= 5.5f
                    }
                    if (toks.any { it in emotionalWords }) score += 1.2f
                }

                if (validCount < 2 || adLibLines >= validCount - 1) continue

                // Penalize monotonous single-line spam inside the same window ("yeah / yeah / yeah")
                if (uniqueNorms.size == 1) score -= 12f
                else if (uniqueNorms.size == 2 && len == 4) score -= 3f

                // 1. REAL CHORUS DETECTION: Multi-line block repetition elsewhere in the song!
                var repeatBlocks = 0
                var other = 0
                while (other + len - 1 < lines.size) {
                    val overlaps = other <= end && (other + len - 1) >= start
                    if (!overlaps) {
                        var lineMatches = 0
                        for (k in 0 until len) {
                            if (jaccard(windowSets[k], tokenSets[other + k]) >= 0.58f) {
                                lineMatches++
                            }
                        }
                        val blockSim = lineMatches.toFloat() / len.toFloat()
                        if (blockSim >= 0.5f) {
                            repeatBlocks++
                            other += len // Jump past this repeat instance so we don't double-count
                            continue
                        }
                    }
                    other++
                }
                when {
                    repeatBlocks >= 3 -> score += 46f
                    repeatBlocks == 2 -> score += 38f
                    repeatBlocks == 1 -> score += 24f
                }

                // 2. Title Hook Overlap (big bonus especially combined with repetition!)
                val titleHits = titleWords.count { it in unionTokens }
                if (titleWords.isNotEmpty() && titleHits > 0) {
                    val ratio = titleHits.toFloat() / titleWords.size.toFloat()
                    score += ratio * 11f
                    if (titleHits >= 2) score += 5f
                }

                // 3. Instagram Story Timing Curve (prefers first big chorus drop at 20%–62%)
                val pos = if (hasTimestamps) {
                    (timestampsMs[start] - timestampsMs.first()).toFloat() / totalSpanMs.toFloat()
                } else {
                    start.toFloat() / lines.size.toFloat()
                }
                when {
                    pos < 0.14f -> score -= 11f
                    pos in 0.20f..0.62f -> score += 10f
                    pos in 0.62f..0.78f -> score += 4f
                    pos > 0.83f -> score -= 11f
                }

                // 4. Pre-chorus instrumental gap / beat-drop entry & 8s–20s vocal cadence
                if (hasTimestamps) {
                    if (start > 0) {
                        val gapBefore = (timestampsMs[start] - timestampsMs[start - 1]).coerceAtLeast(0L)
                        if (gapBefore >= medianGapMs * 1.4f && gapBefore >= 3200L) {
                            score += 8f
                        }
                    }
                    val endStamp = timestampsMs.getOrNull(end + 1) ?: (timestampsMs[end] + 3000L)
                    val clipMs = (endStamp - timestampsMs[start]).coerceAtLeast(0L)
                    when {
                        clipMs in 8_000L..20_000L -> score += 8f
                        clipMs in 20_000L..26_000L -> score += 3f
                        clipMs > 30_000L || clipMs < 4_000L -> score -= 6f
                    }
                }

                // 5. Clean Instagram phrase boundaries & story readability
                val firstWord = tokenLists[start].firstOrNull()
                val lastWord = tokenLists[end].lastOrNull()
                if (firstWord != null && firstWord in weakStartWords) {
                    val hasEntryGap = hasTimestamps && start > 0 && (timestampsMs[start] - timestampsMs[start - 1]) >= medianGapMs * 1.35f
                    if (!hasEntryGap) score -= 3.5f
                }
                if (lastWord != null && lastWord in danglingEndWords) {
                    score -= 6f
                }
                if (len == maxLines) score += 2.2f
                when {
                    totalChars in 58..170 -> score += 3.5f
                    totalChars > 225 -> score -= 5f
                    totalChars < 28 -> score -= 3.5f
                }

                if (score > bestScore) {
                    bestScore = score
                    bestRange = start..end
                    bestReason = when {
                        repeatBlocks >= 1 -> "CHORUS"
                        titleWords.isNotEmpty() && titleHits >= minOf(2, titleWords.size) -> "HOOK"
                        else -> "BEST PART"
                    }
                }
            }
        }

        val finalRange = bestRange ?: (0 until minOf(maxLines, lines.size))
        return SuggestedLyricClip(finalRange, bestReason)
    }

    /**
     * Picks ONLY key hook words/phrases to underline with glowing crayon strokes,
     * plus up to 2 emotional anchor words for floating 3D glossy mini-hearts.
     */
    fun detectHighlights(
        lines: List<String>,
        trackTitle: String
    ): List<LyricHighlightSpan> {
        if (lines.isEmpty()) return emptyList()
        val titleWords = extractTitleKeywords(trackTitle)
        val results = mutableListOf<LyricHighlightSpan>()

        data class LineMatch(val lineIdx: Int, val firstStart: Int, val lastEnd: Int, val hitCount: Int, val isEmotional: Boolean)
        val matches = mutableListOf<LineMatch>()
        var heartsPlaced = 0

        lines.forEachIndexed { idx, line ->
            val words = wordRegex.findAll(line).toList()
            if (words.isEmpty()) return@forEachIndexed

            val titleHits = words.filter { it.value.lowercase() in titleWords }
            val emoHits = words.filter { it.value.lowercase() in emotionalWords }

            if (heartsPlaced < 2) {
                val anchor = words.firstOrNull { it.value.lowercase() in heartAnchorWords }
                if (anchor != null) {
                    results.add(
                        LyricHighlightSpan(
                            lineIndex = idx,
                            charStart = anchor.range.first,
                            charEnd = anchor.range.last + 1,
                            isUnderline = false,
                            isHeartAnchor = true
                        )
                    )
                    heartsPlaced++
                }
            }

            if (titleHits.isNotEmpty()) {
                val hitStartIdx = words.indexOf(titleHits.first())
                val hitEndIdx = words.indexOf(titleHits.last())
                val expandStart = if (hitStartIdx > 0 && words[hitStartIdx - 1].value.lowercase() in setOf("i", "just", "wanna", "gonna", "be", "my", "you", "tu", "main")) hitStartIdx - 1 else hitStartIdx
                matches.add(LineMatch(idx, words[expandStart].range.first, words[hitEndIdx].range.last + 1, titleHits.size, emoHits.isNotEmpty()))
            } else if (emoHits.isNotEmpty()) {
                matches.add(LineMatch(idx, emoHits.first().range.first, emoHits.last().range.last + 1, 0, true))
            }
        }

        val titleMatches = matches.filter { it.hitCount > 0 }
        if (titleMatches.isNotEmpty()) {
            titleMatches
                .sortedByDescending { it.hitCount * 2 + (if (it.lineIdx == lines.lastIndex) 1 else 0) }
                .take(2)
                .forEach { m ->
                    results.add(LyricHighlightSpan(m.lineIdx, m.firstStart, m.lastEnd, isUnderline = true))
                }
        } else {
            val emoPick = matches.firstOrNull { it.isEmotional }
            if (emoPick != null) {
                results.add(LyricHighlightSpan(emoPick.lineIdx, emoPick.firstStart, emoPick.lastEnd, isUnderline = true))
            } else {
                val lastIdx = lines.lastIndex
                val words = wordRegex.findAll(lines[lastIdx]).toList()
                if (words.isNotEmpty()) {
                    val startW = words.drop((words.size - 3).coerceAtLeast(0)).first()
                    results.add(LyricHighlightSpan(lastIdx, startW.range.first, words.last().range.last + 1, isUnderline = true))
                }
            }
        }
        return results
    }
}

/**
 * Curated 5-swatch solid matte color palette:
 * artwork seed, obsidian charcoal, dusty mauve, pine green, and warm cream paper.
 */
fun shareLyricsPalettes(seedColor: Color): List<Color> {
    val resolvedSeed = when {
        seedColor == Color.Unspecified || seedColor == Color.Transparent -> SHARE_LYRICS_SEED_FALLBACK
        seedColor.luminance() < 0.035f -> SHARE_LYRICS_SEED_FALLBACK
        else -> seedColor.copy(alpha = 1f)
    }
    return listOf(
        resolvedSeed,
        Color(0xFF16181F),
        Color(0xFF9E5E63),
        Color(0xFF234D40),
        SHARE_LYRICS_CREAM_PAPER
    )
}

fun resolveCardBackgroundColor(
    themePreset: CardThemePreset?,
    solidColor: Color,
    seedColor: Color
): Color {
    return when (themePreset) {
        null -> solidColor
        CardThemePreset.SONIC_AURA -> {
            if (seedColor == Color.Unspecified || seedColor == Color.Transparent || seedColor.luminance() < 0.03f) {
                Color(0xFF182242)
            } else {
                lerp(seedColor.copy(alpha = 1f), Color(0xFF0A0D18), 0.36f)
            }
        }
        else -> themePreset.baseColor
    }
}

fun resolveCardInkColor(themePreset: CardThemePreset?, cardBg: Color): Color {
    return themePreset?.inkColor ?: shareCardInkColor(cardBg)
}

fun shareCardInkColor(surface: Color): Color {
    return if (surface.luminance() > 0.5f) Color(0xFF141414) else Color.White
}

fun shareTintOn(fill: Color): Color {
    return if (fill.luminance() > 0.5f) Color(0xFF141414) else Color.White
}

private const val ECODOT_WAVEFORM_PATH_DATA =
    "M52.8,37.5Q55.0,37.0 57.8,37.2Q60.5,37.5 62.2,38.2Q64.0,39.0 66.2,41.2Q68.5,43.5 69.8,46.0" +
        "Q71.0,48.5 75.0,49.2Q79.0,50.0 80.2,51.2Q81.5,52.5 82.0,55.0Q82.5,57.5 81.0,59.8" +
        "Q79.5,62.0 78.5,62.5Q77.5,63.0 69.8,62.8Q62.0,62.5 60.2,60.5Q58.5,58.5 58.5,54.2" +
        "Q58.5,50.0 57.8,49.2Q57.0,48.5 56.0,48.5Q55.0,48.5 54.2,49.2Q53.5,50.0 53.5,58.0" +
        "Q53.5,66.0 53.2,66.8Q53.0,67.5 51.2,68.8Q49.5,70.0 47.5,70.0Q45.5,70.0 44.0,68.8" +
        "Q42.5,67.5 42.0,66.2Q41.5,65.0 41.5,59.0Q41.5,53.0 40.8,52.5Q40.0,52.0 38.8,52.5" +
        "Q37.5,53.0 37.5,55.8Q37.5,58.5 36.2,60.2Q35.0,62.0 32.5,62.5Q30.0,63.0 28.2,62.0" +
        "Q26.5,61.0 26.0,60.0Q25.5,59.0 25.8,57.2Q26.0,55.5 27.2,55.5Q28.5,55.5 29.5,57.2" +
        "Q30.5,59.0 31.5,59.0Q32.5,59.0 33.0,58.5Q33.5,58.0 33.5,55.2Q33.5,52.5 34.0,51.5" +
        "Q34.5,50.5 36.0,49.5Q37.5,48.5 39.5,48.5Q41.5,48.5 43.0,49.5Q44.5,50.5 45.0,51.8" +
        "Q45.5,53.0 45.5,59.2Q45.5,65.5 47.0,66.0Q48.5,66.5 49.2,65.8Q50.0,65.0 50.0,56.5" +
        "Q50.0,48.0 50.8,47.0Q51.5,46.0 53.0,45.2Q54.5,44.5 56.0,44.5Q57.5,44.5 59.2,45.5" +
        "Q61.0,46.5 61.5,47.5Q62.0,48.5 62.0,52.8Q62.0,57.0 62.8,58.0Q63.5,59.0 70.2,59.0" +
        "Q77.0,59.0 77.8,58.0Q78.5,57.0 78.2,55.8Q78.0,54.5 76.8,53.8Q75.5,53.0 73.2,53.0" +
        "Q71.0,53.0 70.0,52.5Q69.0,52.0 67.8,50.8Q66.5,49.5 65.8,47.5Q65.0,45.5 62.2,43.5" +
        "Q59.5,41.5 56.0,41.5Q52.5,41.5 51.0,42.2Q49.5,43.0 47.8,45.0Q46.0,47.0 44.8,46.8" +
        "Q43.5,46.5 43.2,45.5Q43.0,44.5 44.2,42.8Q45.5,41.0 48.0,39.5Q50.5,38.0 52.8,37.5Z"

/**
 * Interactive 3D CGI lyrics share card backed by Octane-quality 3D WebP renders in `drawable-nodpi`
 * with Z-depth parallax tilt, live particles/flares/sunbeams, animated key-word crayon underlines,
 * floating glossy mini-hearts next to emotional words, and exact 1:1 1080px PNG export.
 */
@Composable
fun ShareLyricsCard(
    track: Track,
    lines: List<String>,
    backgroundColor: Color,
    themePreset: CardThemePreset? = null,
    seedColor: Color = backgroundColor,
    customStyle: LyricsCardCustomStyle? = null,
    selectedStickerId: Long? = null,
    onSelectSticker: ((Long?) -> Unit)? = null,
    onUpdateSticker: ((PlacedSticker) -> Unit)? = null,
    onRemoveSticker: ((Long) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    // Customization (custom images, fonts, alignment, case, size, stickers) ONLY applies on Color mode!
    val activeCustom = if (themePreset == null) customStyle else null
    val activeImageUri = when (activeCustom?.imageMode) {
        CardImageMode.SONG_COVER -> track.albumArtUri
        CardImageMode.ARTIST -> activeCustom.artistImageUrl
        else -> null
    }
    val hasImageBg = !activeImageUri.isNullOrBlank()
    val targetBg = resolveCardBackgroundColor(themePreset, backgroundColor, seedColor)
    val targetInk = if (hasImageBg) Color.White else resolveCardInkColor(themePreset, targetBg)

    val animatedBg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "card_bg_anim"
    )
    val animatedInk by animateColorAsState(
        targetValue = targetInk,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "card_ink_anim"
    )

    val motes = remember { buildCardMotes(18) }
    val displayLines = remember(lines, activeCustom?.textCase) {
        val textCase = activeCustom?.textCase ?: CardTextCase.NORMAL
        lines.map { applyCardTextCase(it, textCase) }
    }
    val highlights = remember(track.id, lines, themePreset) {
        if (themePreset != null) ShareLyricsHighlighter.detectHighlights(lines, track.title) else emptyList()
    }

    val highlightReveal = remember { Animatable(0f) }
    LaunchedEffect(track.id, lines, themePreset) {
        highlightReveal.snapTo(0f)
        highlightReveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 880, delayMillis = 120, easing = FastOutSlowInEasing)
        )
    }

    val infinite = rememberInfiniteTransition(label = "lyrics_card_3d")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "card_drift"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "card_pulse"
    )
    val sheenSweep by infinite.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "card_sheen"
    )

    var dragTiltX by remember { mutableStateOf(0f) }
    var dragTiltY by remember { mutableStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val smoothTiltX by animateFloatAsState(
        targetValue = dragTiltX,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 240f),
        label = "card_tilt_x"
    )
    val smoothTiltY by animateFloatAsState(
        targetValue = dragTiltY,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 240f),
        label = "card_tilt_y"
    )
    val cardScale by animateFloatAsState(
        targetValue = if (isDragging) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 360f),
        label = "card_scale_drag"
    )

    val allowTilt = themePreset != null
    val idleAngle = drift * CARD_TWO_PI
    val rotX = if (allowTilt) (smoothTiltX + sin(idleAngle) * 1.9f).coerceIn(-11f, 11f) else 0f
    val rotY = if (allowTilt) (smoothTiltY + cos(idleAngle * 0.5f) * 2.3f).coerceIn(-11f, 11f) else 0f
    val parallaxOffset = if (allowTilt) Offset(x = rotY * 2.2f, y = -rotX * 1.8f) else Offset.Zero
    val sheenCenter = sheenSweep + (rotY * 0.05f) - (rotX * 0.032f)

    val isCompactColor = themePreset == null
    val cornerDp = if (isCompactColor) 20.dp else 22.dp
    val shape = RoundedCornerShape(cornerDp)
    val totalChars = displayLines.sumOf { it.length }
    val baseFontSize = if (isCompactColor) {
        when {
            displayLines.size <= 2 && totalChars <= 72 -> 22.5f
            displayLines.size <= 3 && totalChars <= 130 -> 21f
            else -> 19.5f
        }
    } else {
        when {
            displayLines.size <= 2 && totalChars <= 72 -> 21.5f
            displayLines.size <= 3 && totalChars <= 130 -> 19f
            else -> 16.8f
        }
    }
    val sizeFactor = activeCustom?.textSize?.scaleFactor ?: 1f
    val lyricFontSize = (baseFontSize * sizeFactor).coerceIn(13.5f, 27f).sp
    val activeFontStyle = activeCustom?.fontStyle ?: CardFontStyle.MODERN
    val activeTextAlign = activeCustom?.textAlign?.composeAlign ?: androidx.compose.ui.text.style.TextAlign.Start
    val activeHorizontalAlign = when (activeCustom?.textAlign) {
        CardTextAlign.CENTER -> Alignment.CenterHorizontally
        CardTextAlign.RIGHT -> Alignment.End
        else -> Alignment.Start
    }
    val crayonColor = themePreset?.accentTint
        ?: if (animatedBg.luminance() > 0.5f) Color(0xFFE04578) else Color(0xFFFF59A3)
    var cardSizePx by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .widthIn(max = 342.dp)
            .fillMaxWidth()
            .then(
                if (isCompactColor) Modifier.wrapContentHeight()
                else Modifier.aspectRatio(0.75f)
            )
            .onSizeChanged { cardSizePx = it }
            .then(
                if (allowTilt) {
                    Modifier.pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { isDragging = true },
                            onDragEnd = { isDragging = false; dragTiltX = 0f; dragTiltY = 0f },
                            onDragCancel = { isDragging = false; dragTiltX = 0f; dragTiltY = 0f },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragTiltY = (dragTiltY + dragAmount.x * 0.06f).coerceIn(-9.5f, 9.5f)
                                dragTiltX = (dragTiltX - dragAmount.y * 0.06f).coerceIn(-8.5f, 8.5f)
                            }
                        )
                    }
                } else {
                    Modifier.pointerInput(onSelectSticker) {
                        detectTapGestures { onSelectSticker?.invoke(null) }
                    }
                }
            )
            .graphicsLayer {
                rotationX = rotX
                rotationY = rotY
                scaleX = cardScale
                scaleY = cardScale
                cameraDistance = 13f * density
            }
            .shadow(
                elevation = 32.dp,
                shape = shape,
                clip = false,
                ambientColor = targetBg.copy(alpha = 0.65f),
                spotColor = Color.Black.copy(alpha = 0.85f)
            )
            .clip(shape)
            .background(animatedBg)
            .drawWithContent {
                drawContent()
                if (themePreset != null) {
                    // Live moving atmospheric particles, petals, star flares, sunbeams (animated themes only)
                    drawCardLiveOverlaysCompose(
                        themePreset = themePreset,
                        seedColor = seedColor,
                        drift = drift,
                        pulse = pulse,
                        motes = motes,
                        parallaxOffset = parallaxOffset
                    )
                    // Glossy diagonal holographic sheen responding to card tilt
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.14f), Color.Transparent),
                            start = Offset(size.width * (sheenCenter - 0.34f), 0f),
                            end = Offset(size.width * (sheenCenter + 0.34f), size.height)
                        )
                    )
                }
                // Tactile beveled glass rim
                val isLight = !hasImageBg && (
                    themePreset == CardThemePreset.PAPER_JOURNAL ||
                        themePreset == CardThemePreset.SAKURA_BLOOM ||
                        animatedBg.luminance() > 0.5f
                    )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isLight) 0.65f else 0.30f),
                            Color.Transparent,
                            Color.Black.copy(alpha = if (isLight) 0.16f else 0.42f)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    ),
                    cornerRadius = CornerRadius(cornerDp.toPx(), cornerDp.toPx()),
                    style = Stroke(width = 1.1.dp.toPx())
                )
            }
    ) {
        val cardWidthPx by rememberUpdatedState(cardSizePx.width.toFloat().coerceAtLeast(1f))
        val cardHeightPx by rememberUpdatedState(cardSizePx.height.toFloat().coerceAtLeast(1f))

        // Z-Back Layer: Vivid 3D CGI render OR custom Color/Image background
        when {
            themePreset != null -> {
                Image(
                    painter = painterResource(id = themePreset.bgResId),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            scaleX = 1.07f
                            scaleY = 1.07f
                            translationX = -parallaxOffset.x * 0.45f
                            translationY = -parallaxOffset.y * 0.45f
                        }
                )
            }
            hasImageBg -> {
                coil.compose.AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(activeImageUri)
                        .size(900, 1200)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                // Smooth editorial dark scrim so lyrics read crisply over cover/artist photos
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.42f),
                                    Color.Black.copy(alpha = 0.56f),
                                    Color.Black.copy(alpha = 0.68f)
                                )
                            )
                        )
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    lerp(animatedBg, Color.White, 0.14f),
                                    animatedBg,
                                    lerp(animatedBg, Color.Black, 0.28f)
                                )
                            )
                        )
                )
            }
        }

        // Z-Mid Layer: Editorial typography (snug hug on Color mode like Spotify; full 3:4 centered on 3D themes)
        Column(
            modifier = if (isCompactColor) {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp)
            } else {
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 26.dp, vertical = 28.dp)
            },
            verticalArrangement = if (isCompactColor) Arrangement.Top else Arrangement.SpaceBetween
        ) {
            // Header: Elevated artwork + Title + "Song · Artist"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = if (themePreset != null) 68.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isCompactColor) 42.dp else 46.dp)
                        .shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(if (isCompactColor) 7.dp else 9.dp),
                            ambientColor = Color.Black.copy(alpha = 0.42f),
                            spotColor = Color.Black.copy(alpha = 0.62f)
                        )
                        .clip(RoundedCornerShape(if (isCompactColor) 7.dp else 9.dp))
                        .background(animatedInk.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = SimpIcons.MusicNote,
                        contentDescription = null,
                        tint = animatedInk.copy(alpha = 0.48f),
                        modifier = Modifier.size(if (isCompactColor) 18.dp else 20.dp)
                    )
                    coil.compose.AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(track.albumArtUri)
                            .size(240, 240)
                            .crossfade(true)
                            .build(),
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.width(if (isCompactColor) 10.dp else 12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        fontFamily = PoppinsFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isCompactColor) 14.5.sp else 15.sp,
                        lineHeight = 18.sp,
                        letterSpacing = (-0.2).sp,
                        color = animatedInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(if (isCompactColor) 1.dp else 2.dp))
                    Text(
                        text = "Song · ${track.artist}",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = animatedInk.copy(alpha = 0.80f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isCompactColor) {
                Spacer(modifier = Modifier.height(18.dp))
            }

            // Center Lyrics Stack (custom fonts/alignment/case/size on Color mode; key-word crayon underline on 3D themes!)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompactColor) 0.dp else 4.dp),
                horizontalAlignment = activeHorizontalAlign,
                verticalArrangement = Arrangement.spacedBy(if (isCompactColor) 4.dp else 9.dp)
            ) {
                if (displayLines.isNotEmpty()) {
                    displayLines.forEachIndexed { idx, line ->
                        val lineHighlights = remember(highlights, idx) {
                            highlights.filter { it.lineIndex == idx }
                        }
                        var layoutResult by remember(track.id, line, lyricFontSize, activeFontStyle) {
                            mutableStateOf<TextLayoutResult?>(null)
                        }
                        Text(
                            text = line,
                            fontFamily = activeFontStyle.fontFamily,
                            fontStyle = if (activeFontStyle.isItalic) FontStyle.Italic else FontStyle.Normal,
                            fontWeight = FontWeight.Bold,
                            fontSize = lyricFontSize,
                            lineHeight = lyricFontSize * (if (isCompactColor) 1.18f else 1.24f),
                            letterSpacing = if (activeFontStyle == CardFontStyle.MONO) (-0.2).sp else (-0.35).sp,
                            textAlign = activeTextAlign,
                            color = animatedInk,
                            onTextLayout = { layoutResult = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    val layout = layoutResult ?: return@drawBehind
                                    if (themePreset == null || lineHighlights.isEmpty()) return@drawBehind
                                    val shX = 1.dp.toPx()
                                    val shY = 2.dp.toPx()
                                    lineHighlights.forEach { hl ->
                                        val s = hl.charStart.coerceIn(0, line.length)
                                        val e = hl.charEnd.coerceIn(s, line.length)
                                        if (e <= s) return@forEach

                                        if (hl.isUnderline) {
                                            val firstBox = layout.getBoundingBox(s)
                                            val lastBox = layout.getBoundingBox((e - 1).coerceAtLeast(s))
                                            val firstVl = layout.getLineForOffset(s)
                                            val lastVl = layout.getLineForOffset((e - 1).coerceAtLeast(s))
                                            for (vl in firstVl..lastVl) {
                                                val sx = if (vl == firstVl) firstBox.left - 2.dp.toPx() else layout.getLineLeft(vl)
                                                val ex = if (vl == lastVl) lastBox.right + 4.dp.toPx() else layout.getLineRight(vl)
                                                drawCrayonUnderlineCompose(
                                                    startX = sx,
                                                    endX = ex,
                                                    y = layout.getLineBottom(vl) + 1.dp.toPx(),
                                                    color = crayonColor,
                                                    progress = highlightReveal.value
                                                )
                                            }
                                        }
                                        if (hl.isHeartAnchor && highlightReveal.value > 0.35f) {
                                            val wb = layout.getBoundingBox((e - 1).coerceAtLeast(s))
                                            val pop = ((highlightReveal.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                            val hx = (wb.right + 11.dp.toPx()).coerceAtMost(size.width + 10.dp.toPx())
                                            val hy = wb.top + wb.height * 0.36f + sin(drift * CARD_TWO_PI * 2f + idx) * 2.dp.toPx()
                                            val (topC, midC, deepC) = when (themePreset) {
                                                CardThemePreset.CELESTIAL_GOLD -> Triple(Color(0xFFFFF6DC), Color(0xFFFFCE5C), Color(0xFF9C6B14))
                                                CardThemePreset.MIDNIGHT_SKETCH -> Triple(Color(0xFFD6F5FF), Color(0xFF47C5FF), Color(0xFF154E9C))
                                                else -> Triple(Color(0xFFFFC1DC), Color(0xFFFF2F89), Color(0xFF9E104E))
                                            }
                                            draw3DMiniHeartCompose(Offset(hx, hy), (6.8f * pop).dp.toPx(), 14f + sin(drift * CARD_TWO_PI * 2f) * 6f, topC, midC, deepC, shX, shY)
                                        }
                                    }
                                }
                        )
                    }
                } else {
                    val subtitle = track.album.takeIf { it.isNotBlank() && !it.equals("unknown", true) }
                        ?: "Listening on EcoDot"
                    Text(
                        text = subtitle,
                        fontFamily = activeFontStyle.fontFamily,
                        fontStyle = if (activeFontStyle.isItalic) FontStyle.Italic else FontStyle.Normal,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        textAlign = activeTextAlign,
                        color = animatedInk.copy(alpha = 0.92f),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (isCompactColor) {
                Spacer(modifier = Modifier.height(22.dp))
            }

            // Matte Adaptive EcoDot Logo lockup (left on Color mode like Spotify, centered on 3D themes to clear corner props)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (themePreset != null) Arrangement.Center else Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MatteEcoDotCardLogo(
                    ink = animatedInk,
                    cutoutColor = if (hasImageBg) Color(0xFF18181B) else animatedBg,
                    modifier = Modifier.size(if (isCompactColor) 22.dp else 25.dp)
                )
                Spacer(modifier = Modifier.width(if (isCompactColor) 7.dp else 8.dp))
                Text(
                    text = "EcoDot",
                    fontFamily = PoppinsFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isCompactColor) 13.5.sp else 14.5.sp,
                    letterSpacing = (-0.2).sp,
                    color = animatedInk
                )
            }
        }

        // Interactive Card-Area-Only Stickers Overlay (strictly Color mode ONLY, clipped inside the card!)
        if (activeCustom != null && activeCustom.placedStickers.isNotEmpty()) {
            val baseStickerDp = 76.dp
            val baseStickerPx = with(LocalDensity.current) { baseStickerDp.toPx() }
            Box(modifier = Modifier.matchParentSize()) {
                activeCustom.placedStickers.forEach { sticker ->
                    val currentSticker by rememberUpdatedState(sticker)
                    val isSelected = selectedStickerId == sticker.uid
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (currentSticker.xFrac * cardWidthPx - baseStickerPx / 2f).roundToInt(),
                                    y = (currentSticker.yFrac * cardHeightPx - baseStickerPx / 2f).roundToInt()
                                )
                            }
                            .size(baseStickerDp)
                            .graphicsLayer {
                                scaleX = currentSticker.scale
                                scaleY = currentSticker.scale
                                rotationZ = currentSticker.rotationDeg
                            }
                            .pointerInput(sticker.uid) {
                                detectTapGestures { onSelectSticker?.invoke(currentSticker.uid) }
                            }
                            .pointerInput(sticker.uid) {
                                detectTransformGestures { _, pan, zoom, rotation ->
                                    val st = currentSticker
                                    val w = cardWidthPx.coerceAtLeast(1f)
                                    val h = cardHeightPx.coerceAtLeast(1f)
                                    val nextX = (st.xFrac + pan.x / w).coerceIn(0.06f, 0.94f)
                                    val nextY = (st.yFrac + pan.y / h).coerceIn(0.06f, 0.94f)
                                    val nextScale = (st.scale * zoom).coerceIn(0.45f, 2.2f)
                                    val nextRot = (st.rotationDeg + rotation) % 360f
                                    onSelectSticker?.invoke(st.uid)
                                    onUpdateSticker?.invoke(
                                        st.copy(xFrac = nextX, yFrac = nextY, scale = nextScale, rotationDeg = nextRot)
                                    )
                                }
                            }
                    ) {
                        Image(
                            painter = painterResource(id = sticker.resId),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (isSelected) {
                                        Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(1.4.dp, Color.White.copy(alpha = 0.88f), RoundedCornerShape(12.dp))
                                    } else Modifier
                                )
                                .padding(if (isSelected) 3.dp else 0.dp)
                        )
                        if (isSelected && onRemoveSticker != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xEE18181B))
                                    .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                                    .clickable { onRemoveSticker(sticker.uid) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = SimpIcons.Close,
                                    contentDescription = "Remove sticker",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MatteEcoDotCardLogo(
    ink: Color,
    cutoutColor: Color,
    modifier: Modifier = Modifier
) {
    val wavePath = remember {
        PathParser().parsePathString(ECODOT_WAVEFORM_PATH_DATA).toPath()
    }
    Canvas(modifier = modifier.clip(CircleShape)) {
        drawCircle(color = ink)
        val s = size.minDimension / 74f
        withTransform({
            translate(left = size.width / 2f - 54f * s, top = size.height / 2f - 53.5f * s)
            scale(scaleX = s, scaleY = s, pivot = Offset.Zero)
        }) {
            drawPath(path = wavePath, color = cutoutColor)
        }
    }
}

private fun loadSafeTypeface(
    context: Context,
    @FontRes resId: Int,
    fallbackStyle: Int
): Typeface {
    val fallback = Typeface.create(Typeface.SANS_SERIF, fallbackStyle)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        runCatching { context.resources.getFont(resId) }.getOrNull()?.let { return it }
    }
    runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()?.let { return it }
    return fallback
}

/**
 * Generates a high-resolution 1080×1440 (3:4) PNG [Bitmap] matching [ShareLyricsCard] 1:1
 * using the exact bundled 3D CGI WebP render, key-word crayon underlines, mini-heart anchors,
 * glossy sheen, and beveled edge rim.
 */
suspend fun createShareLyricsBitmap(
    context: Context,
    track: Track,
    lines: List<String>,
    backgroundColor: Color,
    themePreset: CardThemePreset? = null,
    seedColor: Color = backgroundColor,
    customStyle: LyricsCardCustomStyle? = null
): Bitmap? = withContext(Dispatchers.IO) {
    var artCopy: Bitmap? = null
    var bgBmp: Bitmap? = null
    var customBgBmp: Bitmap? = null
    try {
        val activeCustom = if (themePreset == null) customStyle else null
        val customImageUri = when (activeCustom?.imageMode) {
            CardImageMode.SONG_COVER -> track.albumArtUri
            CardImageMode.ARTIST -> activeCustom.artistImageUrl
            else -> null
        }
        val hasImageBg = !customImageUri.isNullOrBlank()

        artCopy = fetchIsolatedArtworkBitmap(context, track.albumArtUri, 160)
        if (hasImageBg) {
            customBgBmp = fetchIsolatedArtworkBitmap(context, customImageUri, 720)
        }

        val isCompactColor = themePreset == null
        val width = 1080
        val pad = if (isCompactColor) 70f else 82f
        val contentW = width - pad * 2f
        val radius = if (isCompactColor) 63f else 68f

        val poppinsBold = loadSafeTypeface(context, R.font.poppins_bold, Typeface.BOLD)
        val interMed = loadSafeTypeface(context, R.font.inter_medium, Typeface.NORMAL)
        val interBold = loadSafeTypeface(context, R.font.inter_bold, Typeface.BOLD)
        val playfairBold = loadSafeTypeface(context, R.font.playfair_bold, Typeface.BOLD)
        val lyricTypeface = when (activeCustom?.fontStyle) {
            CardFontStyle.EDITORIAL -> playfairBold
            CardFontStyle.CLEAN -> interBold
            CardFontStyle.MONO -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            CardFontStyle.SCRIPT -> Typeface.create(playfairBold, Typeface.ITALIC)
            else -> poppinsBold
        }
        val lyricAlignment = when (activeCustom?.textAlign) {
            CardTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            CardTextAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }

        val resolvedBg = resolveCardBackgroundColor(themePreset, backgroundColor, seedColor)
        val ink = if (hasImageBg && customBgBmp != null) Color.White else resolveCardInkColor(themePreset, resolvedBg)
        val inkArgb = ink.toArgb()
        val inkMutedArgb = ink.copy(alpha = 0.80f).toArgb()
        val crayonColor = themePreset?.accentTint
            ?: if (resolvedBg.luminance() > 0.5f) Color(0xFFE04578) else Color(0xFFFF59A3)

        // Pre-measure header & lyrics so Color mode exports a snug Spotify-style height (3D themes stay fixed 1080x1440)
        val artSize = if (isCompactColor) 132f else 144f
        val artGap = if (isCompactColor) 32f else 36f
        val headerReserve = if (themePreset != null) 210f else 0f
        val textColW = (contentW - artSize - artGap - headerReserve).roundToInt().coerceAtLeast(240)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkArgb
            textSize = if (isCompactColor) 44f else 46f
            typeface = poppinsBold
            letterSpacing = -0.01f
        }
        val titleLayout = StaticLayout.Builder.obtain(track.title, 0, track.title.length, titlePaint, textColW)
            .setMaxLines(2)
            .setLineSpacing(5f, 1.0f)
            .build()
        val subtitleText = "Song · ${track.artist}"
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMutedArgb; textSize = 36f; typeface = interMed }
        val artistLayout = StaticLayout.Builder.obtain(subtitleText, 0, subtitleText.length, artistPaint, textColW)
            .setMaxLines(1)
            .build()

        val activeCase = activeCustom?.textCase ?: CardTextCase.NORMAL
        val displayLines = if (lines.isNotEmpty()) {
            lines.map { applyCardTextCase(it, activeCase) }
        } else {
            listOf(track.album.takeIf { it.isNotBlank() && !it.equals("unknown", true) } ?: "Listening on EcoDot")
        }
        val highlights = if (themePreset != null && lines.isNotEmpty()) ShareLyricsHighlighter.detectHighlights(lines, track.title) else emptyList()
        val totalChars = displayLines.sumOf { it.length }
        val basePx = if (isCompactColor) {
            when {
                displayLines.size <= 2 && totalChars <= 72 -> 71f
                displayLines.size <= 3 && totalChars <= 130 -> 66f
                else -> 61f
            }
        } else {
            when {
                displayLines.size <= 2 && totalChars <= 72 -> 68f
                displayLines.size <= 3 && totalChars <= 130 -> 60f
                else -> 53f
            }
        }
        val lyricPx = (basePx * (activeCustom?.textSize?.scaleFactor ?: 1f)).coerceIn(40f, 86f)
        val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkArgb; textSize = lyricPx; typeface = lyricTypeface; letterSpacing = -0.02f }
        val lyricInsetX = if (isCompactColor) 0f else 12f
        val lyricWidth = (contentW - lyricInsetX * 2f).roundToInt().coerceAtLeast(200)
        val lyricLayouts = displayLines.map { line ->
            StaticLayout.Builder.obtain(line, 0, line.length, lyricPaint, lyricWidth)
                .setAlignment(lyricAlignment)
                .setIncludePad(false)
                .setLineSpacing(if (isCompactColor) 0f else lyricPx * 0.22f, 1.0f)
                .build()
        }
        val lyricGap = if (isCompactColor) 14f else 28f
        val lyricsH = lyricLayouts.sumOf { it.height }.toFloat() + (lyricLayouts.size - 1).coerceAtLeast(0) * lyricGap
        val headerH = maxOf(artSize, titleLayout.height + 6f + artistLayout.height)
        val headerGap = 58f
        val footerGap = 70f
        val footerLogoSize = if (isCompactColor) 70f else 78f
        val height = if (isCompactColor) {
            (pad + headerH + headerGap + lyricsH + footerGap + footerLogoSize + pad).roundToInt().coerceIn(660, 1440)
        } else {
            1440
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val cardRect = RectF(0f, 0f, width.toFloat(), height.toFloat())

        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(cardRect, radius, radius, Path.Direction.CW) })

        // Draw exact bundled 3D CGI render OR custom image background OR tonal gradient
        if (themePreset != null) {
            bgBmp = runCatching { BitmapFactory.decodeResource(context.resources, themePreset.bgResId) }.getOrNull()
        }
        val drawnBg = bgBmp ?: customBgBmp
        if (drawnBg != null && !drawnBg.isRecycled) {
            val scale = maxOf(width.toFloat() / drawnBg.width, height.toFloat() / drawnBg.height)
            val srcW = (width / scale).roundToInt()
            val srcH = (height / scale).roundToInt()
            val sx = ((drawnBg.width - srcW) / 2).coerceAtLeast(0)
            val sy = ((drawnBg.height - srcH) / 2).coerceAtLeast(0)
            canvas.drawBitmap(drawnBg, Rect(sx, sy, sx + srcW, sy + srcH), cardRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            if (drawnBg === customBgBmp) {
                canvas.drawRect(cardRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, height.toFloat(),
                        intArrayOf(android.graphics.Color.argb(108, 0, 0, 0), android.graphics.Color.argb(145, 0, 0, 0), android.graphics.Color.argb(176, 0, 0, 0)),
                        null, Shader.TileMode.CLAMP
                    )
                })
            }
        } else {
            canvas.drawRect(cardRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(lerp(resolvedBg, Color.White, 0.14f).toArgb(), resolvedBg.toArgb(), lerp(resolvedBg, Color.Black, 0.28f).toArgb()),
                    null, Shader.TileMode.CLAMP
                )
            })
        }

        // Subtle album-art color aura tint for SONIC_AURA theme
        if (themePreset == CardThemePreset.SONIC_AURA && seedColor != Color.Unspecified && seedColor != Color.Transparent && seedColor.luminance() >= 0.03f) {
            canvas.drawRect(cardRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.RadialGradient(width * 0.22f, height * 0.18f, width * 0.78f, intArrayOf(seedColor.copy(alpha = 0.34f).toArgb(), android.graphics.Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
            })
        }

        // Header: Artwork + Title + "Song · Artist"
        val artCorner = if (isCompactColor) 22f else 26f
        canvas.drawRoundRect(
            RectF(pad + 6f, pad + 14f, pad + artSize + 6f, pad + artSize + 14f),
            artCorner, artCorner,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(95, 0, 0, 0) }
        )
        val artRect = RectF(pad, pad, pad + artSize, pad + artSize)
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(artRect, artCorner, artCorner, Path.Direction.CW) })
        if (artCopy != null && !artCopy.isRecycled) {
            canvas.drawBitmap(artCopy, null, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawRect(artRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink.copy(alpha = 0.14f).toArgb() })
        }
        canvas.restore()

        val metaTotalH = titleLayout.height + 6f + artistLayout.height
        val metaTop = pad + ((artSize - metaTotalH) / 2f).coerceAtLeast(0f)
        canvas.save()
        canvas.translate(pad + artSize + artGap, metaTop)
        titleLayout.draw(canvas)
        canvas.translate(0f, titleLayout.height + 6f)
        artistLayout.draw(canvas)
        canvas.restore()

        // Bold Lyrics Stack (snug under header on Color mode; vertically centered on 3D themes)
        var y = if (isCompactColor) {
            pad + headerH + headerGap
        } else {
            (height - lyricsH) / 2f + 10f
        }

        lyricLayouts.forEachIndexed { idx, layout ->
            val lineText = displayLines[idx]
            highlights.filter { it.lineIndex == idx }.forEach { hl ->
                val s = hl.charStart.coerceIn(0, lineText.length)
                val e = hl.charEnd.coerceIn(s, lineText.length)
                if (e <= s) return@forEach
                if (hl.isUnderline) {
                    val fVl = layout.getLineForOffset(s)
                    val lVl = layout.getLineForOffset((e - 1).coerceAtLeast(s))
                    for (vl in fVl..lVl) {
                        val sx = if (vl == fVl) pad + lyricInsetX + layout.getPrimaryHorizontal(s) - 6f else pad + lyricInsetX + layout.getLineLeft(vl)
                        val ex = if (vl == lVl) pad + lyricInsetX + layout.getPrimaryHorizontal(e) + 12f else pad + lyricInsetX + layout.getLineRight(vl)
                        drawCrayonUnderlineNative(canvas, sx, ex.coerceAtMost(width - pad), y + layout.getLineBottom(vl) + 3f, crayonColor)
                    }
                }
                if (hl.isHeartAnchor) {
                    val vl = layout.getLineForOffset((e - 1).coerceAtLeast(s))
                    val hx = (pad + lyricInsetX + layout.getPrimaryHorizontal(e) + 34f).coerceAtMost(width - pad + 24f)
                    val hy = y + (layout.getLineTop(vl) + layout.getLineBottom(vl)) * 0.48f
                    val (topC, midC, deepC) = when (themePreset) {
                        CardThemePreset.CELESTIAL_GOLD -> Triple(Color(0xFFFFF6DC), Color(0xFFFFCE5C), Color(0xFF9C6B14))
                        CardThemePreset.MIDNIGHT_SKETCH -> Triple(Color(0xFFD6F5FF), Color(0xFF47C5FF), Color(0xFF154E9C))
                        else -> Triple(Color(0xFFFFC1DC), Color(0xFFFF2F89), Color(0xFF9E104E))
                    }
                    draw3DMiniHeartNative(canvas, hx, hy, 22f, 14f, topC, midC, deepC)
                }
            }
            canvas.save()
            canvas.translate(pad + lyricInsetX, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + lyricGap
        }

        // Matte Adaptive EcoDot Logo lockup
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkArgb
            textSize = if (isCompactColor) 42f else 46f
            typeface = poppinsBold
            letterSpacing = -0.015f
        }
        val logoGap = if (isCompactColor) 22f else 24f
        val wordW = brandPaint.measureText("EcoDot")
        val lockupW = footerLogoSize + logoGap + wordW
        val startX = if (themePreset != null) (width - lockupW) / 2f else pad
        val discCx = startX + footerLogoSize / 2f
        val discCy = height - pad - footerLogoSize / 2f
        val logoCutout = if (hasImageBg && customBgBmp != null) android.graphics.Color.rgb(24, 24, 27) else resolvedBg.toArgb()
        canvas.drawCircle(discCx, discCy, footerLogoSize / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkArgb })
        runCatching {
            val nativeWave = androidx.core.graphics.PathParser.createPathFromPathData(ECODOT_WAVEFORM_PATH_DATA)
            val s = footerLogoSize / 74f
            canvas.save()
            canvas.translate(discCx - 54f * s, discCy - 53.5f * s)
            canvas.scale(s, s)
            canvas.drawPath(nativeWave, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = logoCutout })
            canvas.restore()
        }
        canvas.drawText("EcoDot", startX + footerLogoSize + logoGap, discCy - (brandPaint.descent() + brandPaint.ascent()) / 2f, brandPaint)

        // Placed 3D Stickers (Color mode ONLY, clipped cleanly to the card!)
        if (activeCustom != null && activeCustom.placedStickers.isNotEmpty()) {
            val basePx = 240f
            activeCustom.placedStickers.forEach { st ->
                val stBmp = runCatching { BitmapFactory.decodeResource(context.resources, st.resId) }.getOrNull()
                if (stBmp != null && !stBmp.isRecycled) {
                    val drawSize = basePx * st.scale
                    canvas.save()
                    canvas.translate(st.xFrac * width, st.yFrac * height)
                    canvas.rotate(st.rotationDeg)
                    val dst = RectF(-drawSize / 2f, -drawSize / 2f, drawSize / 2f, drawSize / 2f)
                    canvas.drawBitmap(stBmp, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    canvas.restore()
                    stBmp.recycle()
                }
            }
        }

        // Specular sheen (animated 3D themes) + beveled glass rim
        if (themePreset != null) {
            canvas.drawRect(cardRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    width * 0.14f, 0f, width * 0.86f, height.toFloat(),
                    intArrayOf(android.graphics.Color.TRANSPARENT, android.graphics.Color.argb(32, 255, 255, 255), android.graphics.Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
            })
        }
        val isLight = !hasImageBg && (
            themePreset == CardThemePreset.PAPER_JOURNAL ||
                themePreset == CardThemePreset.SAKURA_BLOOM ||
                resolvedBg.luminance() > 0.5f
            )
        canvas.drawRoundRect(
            RectF(1.5f, 1.5f, width - 1.5f, height - 1.5f),
            radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 3f
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(android.graphics.Color.argb(if (isLight) 165 else 82, 255, 255, 255), android.graphics.Color.TRANSPARENT, android.graphics.Color.argb(if (isLight) 42 else 108, 0, 0, 0)),
                    null, Shader.TileMode.CLAMP
                )
            }
        )

        canvas.restore()
        result
    } catch (e: Throwable) {
        android.util.Log.e("LyricsCard", "Failed to render share lyrics bitmap", e)
        null
    } finally {
        if (artCopy != null && !artCopy.isRecycled) artCopy.recycle()
        if (bgBmp != null && !bgBmp.isRecycled) bgBmp.recycle()
        if (customBgBmp != null && !customBgBmp.isRecycled) customBgBmp.recycle()
    }
}

private suspend fun fetchIsolatedArtworkBitmap(
    context: Context,
    uri: String?,
    targetPx: Int
): Bitmap? {
    if (uri.isNullOrBlank()) return null
    return runCatching {
        val loader = ImageLoader(context)
        val request = ImageRequest.Builder(context)
            .data(uri)
            .size(targetPx * 2, targetPx * 2)
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
        val result = loader.execute(request) as? SuccessResult ?: return null
        drawableToOwnedSoftwareBitmap(result.drawable, targetPx)
    }.getOrNull()
}

private fun drawableToOwnedSoftwareBitmap(drawable: Drawable, targetPx: Int): Bitmap {
    val bmp = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val src = (drawable as? BitmapDrawable)?.bitmap
    if (src != null && !src.isRecycled) {
        val safeSrc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && src.config == Bitmap.Config.HARDWARE) {
            src.copy(Bitmap.Config.ARGB_8888, false)
        } else src
        canvas.drawBitmap(safeSrc, null, RectF(0f, 0f, targetPx.toFloat(), targetPx.toFloat()), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        if (safeSrc !== src && !safeSrc.isRecycled) safeSrc.recycle()
    } else {
        drawable.setBounds(0, 0, targetPx, targetPx)
        drawable.draw(canvas)
    }
    return bmp
}

suspend fun saveLyricsCardToGallery(
    context: Context,
    track: Track,
    lines: List<String>,
    backgroundColor: Color,
    themePreset: CardThemePreset? = null,
    seedColor: Color = backgroundColor,
    customStyle: LyricsCardCustomStyle? = null
): Result<Unit> = withContext(Dispatchers.IO) {
    val bitmap = createShareLyricsBitmap(context, track, lines, backgroundColor, themePreset, seedColor, customStyle)
        ?: return@withContext Result.failure(IllegalStateException("Unable to generate card bitmap"))
    try {
        val safeTitle = track.title.replace(Regex("[^A-Za-z0-9_\\-]"), "_").take(28).ifBlank { "track" }
        val fileName = "EcoDot_${safeTitle}_${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/EcoDot")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("MediaStore insert failed"))
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.flush()
                } ?: return@withContext Result.failure(IllegalStateException("Output stream unavailable"))
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                return@withContext Result.failure(t)
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "EcoDot")
            if (!dir.exists()) dir.mkdirs()
            FileOutputStream(File(dir, fileName)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
            }
        }
        Result.success(Unit)
    } catch (e: Throwable) {
        android.util.Log.e("LyricsCard", "Save failed", e)
        Result.failure(e)
    } finally {
        if (!bitmap.isRecycled) bitmap.recycle()
    }
}

suspend fun shareLyricsCard(
    context: Context,
    track: Track,
    lines: List<String>,
    backgroundColor: Color,
    themePreset: CardThemePreset? = null,
    seedColor: Color = backgroundColor,
    customStyle: LyricsCardCustomStyle? = null
): Result<Unit> {
    val uri: Uri = withContext(Dispatchers.IO) {
        val bitmap = createShareLyricsBitmap(context, track, lines, backgroundColor, themePreset, seedColor, customStyle)
            ?: return@withContext null
        try {
            val cacheDir = File(context.cacheDir, "lyrics_cards").apply { mkdirs() }
            cacheDir.listFiles()?.forEach { oldFile ->
                if (oldFile.name.startsWith("ecodot_lyrics_") && System.currentTimeMillis() - oldFile.lastModified() > 60_000L) {
                    oldFile.delete()
                }
            }
            val file = File(cacheDir, "ecodot_lyrics_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Throwable) {
            android.util.Log.e("LyricsCard", "Share file write failed", e)
            null
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    } ?: return Result.failure(IllegalStateException("Unable to generate share image"))

    return try {
        val hostActivity = context.findActivity()
        val launchContext = hostActivity ?: context
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, "EcoDot Lyrics Card", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Share Lyrics Card").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (hostActivity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        withContext(Dispatchers.Main) { launchContext.startActivity(chooser) }
        Result.success(Unit)
    } catch (e: Throwable) {
        android.util.Log.e("LyricsCard", "Share chooser failed", e)
        Result.failure(e)
    }
}
