package com.example.ecodot.ui.screens

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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
import androidx.annotation.FontRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

const val MAX_SHARE_LYRIC_LINES = 4

val SHARE_LYRICS_SEED_FALLBACK = Color(0xFF33294D)
val SHARE_LYRICS_CREAM_PAPER = Color(0xFFEBE2D0)

/**
 * Five hand-crafted editorial theme cards inspired by Spotify & SimpMusic lyric cards.
 */
enum class CardThemePreset(
    val displayName: String,
    val baseColor: Color,
    val inkColor: Color,
    val accentTint: Color,
    val supportsLineHighlight: Boolean
) {
    SAKURA_BLOOM(
        displayName = "Sakura",
        baseColor = Color(0xFF9F5E63),
        inkColor = Color(0xFF141213),
        accentTint = Color(0xFFFBD2E0),
        supportsLineHighlight = false
    ),
    MIDNIGHT_SKETCH(
        displayName = "Midnight",
        baseColor = Color(0xFF0A2239),
        inkColor = Color(0xFFFFFFFF),
        accentTint = Color(0xFFFFFFFF),
        supportsLineHighlight = true
    ),
    CELESTIAL_GOLD(
        displayName = "Celestial",
        baseColor = Color(0xFF1B1429),
        inkColor = Color(0xFFF6E7C4),
        accentTint = Color(0xFFF6E7C4),
        supportsLineHighlight = true
    ),
    PAPER_JOURNAL(
        displayName = "Journal",
        baseColor = Color(0xFFEDE4D2),
        inkColor = Color(0xFF181614),
        accentTint = Color(0xFF3F614A),
        supportsLineHighlight = true
    ),
    SONIC_AURA(
        displayName = "Aura",
        baseColor = Color(0xFF151926),
        inkColor = Color(0xFFFFFFFF),
        accentTint = Color(0xFFFFFFFF),
        supportsLineHighlight = false
    )
}

/**
 * Pure contiguous line-range selection helper matching SimpMusic & Spotify lyric sharing:
 * tapping inside extends or trims up to [maxLines] adjacent lines; tapping outside restarts
 * if the span would exceed [maxLines].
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
            val safeSeed = if (seedColor == Color.Unspecified || seedColor == Color.Transparent || seedColor.luminance() < 0.03f) {
                Color(0xFF222B45)
            } else {
                lerp(seedColor.copy(alpha = 1f), Color(0xFF0A0D18), 0.36f)
            }
            safeSeed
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
 * Editorial Spotify + SimpMusic lyric share card preview supporting 5 illustrated Theme cards
 * and 5 clean solid Color cards with a matching matte EcoDot disc emblem.
 */
@Composable
fun ShareLyricsCard(
    track: Track,
    lines: List<String>,
    backgroundColor: Color,
    themePreset: CardThemePreset? = null,
    seedColor: Color = backgroundColor,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resolvedBg = resolveCardBackgroundColor(themePreset, backgroundColor, seedColor)
    val ink = resolveCardInkColor(themePreset, resolvedBg)
    val shape = RoundedCornerShape(18.dp)
    val totalChars = lines.sumOf { it.length }
    val lyricFontSize = when {
        lines.size <= 2 && totalChars <= 72 -> 21.5.sp
        lines.size <= 3 && totalChars <= 130 -> 19.sp
        else -> 16.8.sp
    }
    val supportsLineAccent = themePreset?.supportsLineHighlight == true

    var firstLineRect by remember(track.id, lines, themePreset) {
        mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    }
    var lastLineSpan by remember(track.id, lines, themePreset) {
        mutableStateOf<Triple<Float, Float, Float>?>(null)
    }

    Column(
        modifier = modifier
            .widthIn(max = 342.dp)
            .fillMaxWidth()
            .shadow(
                elevation = 20.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.42f),
                spotColor = Color.Black.copy(alpha = 0.72f)
            )
            .clip(shape)
            .background(resolvedBg)
            .drawBehind {
                drawThemeCardArtworkCompose(
                    themePreset = themePreset,
                    cardBg = resolvedBg,
                    ink = ink
                )
            }
            .padding(24.dp)
    ) {
        // Header: Artwork + Title + "Song · Artist"
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(ink.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = SimpIcons.MusicNote,
                    contentDescription = null,
                    tint = ink.copy(alpha = 0.48f),
                    modifier = Modifier.size(20.dp)
                )
                coil.compose.AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(track.albumArtUri)
                        .size(220, 220)
                        .crossfade(true)
                        .build(),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontFamily = PoppinsFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    lineHeight = 18.sp,
                    letterSpacing = (-0.2).sp,
                    color = ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Song · ${track.artist}",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp,
                    color = ink.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Bold Lyrics Stack (zero side line, clean open typography)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (lines.isNotEmpty()) {
                lines.forEachIndexed { idx, line ->
                    val isFirst = idx == 0 && supportsLineAccent
                    val isLast = idx == lines.lastIndex && supportsLineAccent && lines.size >= 2
                    val highlightColor = when (themePreset) {
                        CardThemePreset.MIDNIGHT_SKETCH -> Color.White.copy(alpha = 0.22f)
                        CardThemePreset.CELESTIAL_GOLD -> Color(0xFFF6E7C4).copy(alpha = 0.16f)
                        CardThemePreset.PAPER_JOURNAL -> Color(0xFF4E7A5B).copy(alpha = 0.20f)
                        else -> Color.Transparent
                    }
                    val underlineColor = when (themePreset) {
                        CardThemePreset.MIDNIGHT_SKETCH -> Color.White.copy(alpha = 0.80f)
                        CardThemePreset.CELESTIAL_GOLD -> Color(0xFFF6E7C4).copy(alpha = 0.65f)
                        CardThemePreset.PAPER_JOURNAL -> Color(0xFF3F614A).copy(alpha = 0.72f)
                        else -> Color.Transparent
                    }

                    Text(
                        text = line,
                        fontFamily = PoppinsFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = lyricFontSize,
                        lineHeight = lyricFontSize * 1.24f,
                        letterSpacing = (-0.35).sp,
                        color = ink,
                        onTextLayout = { layout ->
                            if (isFirst && layout.lineCount > 0) {
                                firstLineRect = androidx.compose.ui.geometry.Rect(
                                    left = layout.getLineLeft(0),
                                    top = layout.getLineTop(0),
                                    right = layout.getLineRight(0),
                                    bottom = layout.getLineBottom(0)
                                )
                            }
                            if (isLast && layout.lineCount > 0) {
                                val li = layout.lineCount - 1
                                lastLineSpan = Triple(
                                    layout.getLineLeft(li),
                                    layout.getLineRight(li),
                                    layout.getLineBottom(li)
                                )
                            }
                        },
                        modifier = Modifier.drawBehind {
                            if (isFirst) {
                                firstLineRect?.let { r ->
                                    val padX = 7.dp.toPx()
                                    val padY = 1.dp.toPx()
                                    drawRoundRect(
                                        color = highlightColor,
                                        topLeft = Offset((r.left - padX).coerceAtLeast(-padX), r.top - padY),
                                        size = Size(
                                            (r.right - r.left + padX * 2f).coerceAtMost(size.width + padX * 2f),
                                            (r.bottom - r.top + padY * 2f)
                                        ),
                                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                                    )
                                }
                            }
                            if (isLast) {
                                lastLineSpan?.let { (sx, ex, by) ->
                                    val y = by + 1.dp.toPx()
                                    drawLine(
                                        color = underlineColor,
                                        start = Offset(sx, y),
                                        end = Offset((ex + 4.dp.toPx()).coerceAtMost(size.width), y),
                                        strokeWidth = 2.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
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
                    fontFamily = PoppinsFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    color = ink.copy(alpha = 0.92f)
                )
            }
        }

        Spacer(modifier = Modifier.height(34.dp))

        // Matte Adaptive EcoDot Logo Lockup matching the card surface & ink
        Row(verticalAlignment = Alignment.CenterVertically) {
            MatteEcoDotCardLogo(
                ink = ink,
                cutoutColor = resolvedBg,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "EcoDot",
                fontFamily = PoppinsFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                letterSpacing = (-0.2).sp,
                color = ink
            )
        }
    }
}

/**
 * Pure matte circular EcoDot emblem filled with the card's [ink] color and punched cleanly with
 * the EcoDot waveform in [cutoutColor], matching Spotify's flat matte footer mark.
 */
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

/**
 * Renders decorative botanical, celestial, paper, or sonic line art onto the Compose card canvas.
 */
private fun DrawScope.drawThemeCardArtworkCompose(
    themePreset: CardThemePreset?,
    cardBg: Color,
    ink: Color
) {
    if (themePreset == null) return
    when (themePreset) {
        CardThemePreset.SAKURA_BLOOM -> {
            val w = size.width
            val h = size.height
            // Layered cherry blossom flower tucked bottom-right
            val cx = w * 0.80f
            val cy = h * 0.87f
            val petalLen = min(w, h) * 0.115f
            for (i in 0 until 5) {
                val angleDeg = i * 72f - 18f
                withTransform({
                    translate(cx, cy)
                    rotate(angleDeg, pivot = Offset.Zero)
                }) {
                    val petal = androidx.compose.ui.graphics.Path().apply {
                        moveTo(0f, 0f)
                        cubicTo(
                            -petalLen * 0.55f, -petalLen * 0.35f,
                            -petalLen * 0.45f, -petalLen * 1.02f,
                            0f, -petalLen
                        )
                        cubicTo(
                            petalLen * 0.45f, -petalLen * 1.02f,
                            petalLen * 0.55f, -petalLen * 0.35f,
                            0f, 0f
                        )
                    }
                    drawPath(
                        path = petal,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFFFDE8F0), Color(0xFFE799B5)),
                            startY = -petalLen,
                            endY = 0f
                        )
                    )
                }
            }
            // Stamen center & filaments
            for (i in 0 until 8) {
                val rad = Math.toRadians((i * 45).toDouble())
                val tx = cx + (cos(rad) * petalLen * 0.24f).toFloat()
                val ty = cy + (sin(rad) * petalLen * 0.24f).toFloat()
                drawLine(
                    color = Color(0xFFB3486C),
                    start = Offset(cx, cy),
                    end = Offset(tx, ty),
                    strokeWidth = 1.1.dp.toPx()
                )
                drawCircle(Color(0xFFF7D58A), radius = 1.6.dp.toPx(), center = Offset(tx, ty))
            }
            drawCircle(Color(0xFF9F3B5F), radius = 3.5.dp.toPx(), center = Offset(cx, cy))

            // Drifting petals bottom-right edge
            drawSakuraDriftingPetalCompose(
                center = Offset(w * 0.93f, h * 0.94f),
                len = petalLen * 0.62f,
                angleDeg = 42f
            )
            drawSakuraDriftingPetalCompose(
                center = Offset(w * 0.96f, h * 0.80f),
                len = petalLen * 0.48f,
                angleDeg = -28f
            )
        }

        CardThemePreset.MIDNIGHT_SKETCH -> {
            val w = size.width
            val h = size.height
            val strokeThin = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            // Top-right 4-point star sparkles
            drawFourPointStarCompose(Offset(w * 0.88f, h * 0.11f), r = 13.dp.toPx(), ink.copy(alpha = 0.82f), strokeThin)
            drawFourPointStarCompose(Offset(w * 0.92f, h * 0.17f), r = 7.dp.toPx(), ink.copy(alpha = 0.70f), strokeThin)

            // Bottom-left tiny sketch heart above logo
            drawSketchHeartCompose(Offset(w * 0.09f, h * 0.81f), r = 8.dp.toPx(), ink.copy(alpha = 0.55f), Stroke(1.1.dp.toPx()))

            // Bottom-right fine-line tulip bouquet
            val stemStroke = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val flowerTint = ink.copy(alpha = 0.72f)
            // Stems rising from bottom-right edge
            drawLine(flowerTint, Offset(w * 0.91f, h), Offset(w * 0.81f, h * 0.79f), strokeWidth = 1.2.dp.toPx())
            drawLine(flowerTint, Offset(w * 0.92f, h), Offset(w * 0.90f, h * 0.78f), strokeWidth = 1.2.dp.toPx())
            drawLine(flowerTint, Offset(w * 0.93f, h), Offset(w * 0.79f, h * 0.90f), strokeWidth = 1.1.dp.toPx())
            drawTulipBloomCompose(Offset(w * 0.81f, h * 0.78f), r = 16.dp.toPx(), rotDeg = -10f, flowerTint, stemStroke)
            drawTulipBloomCompose(Offset(w * 0.90f, h * 0.77f), r = 14.dp.toPx(), rotDeg = 12f, flowerTint, stemStroke)
            drawTulipBloomCompose(Offset(w * 0.79f, h * 0.89f), r = 13.dp.toPx(), rotDeg = -28f, flowerTint, stemStroke)
        }

        CardThemePreset.CELESTIAL_GOLD -> {
            val w = size.width
            val h = size.height
            val gold = themePreset.accentTint
            val thin = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
            // Soft plum radial nebula top-left
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF47316B).copy(alpha = 0.52f), Color.Transparent),
                    center = Offset(w * 0.22f, h * 0.14f),
                    radius = w * 0.65f
                )
            )
            // Top-right crescent & constellation sparkles
            val moonC = Offset(w * 0.88f, h * 0.12f)
            val moonR = 13.dp.toPx()
            val outer = androidx.compose.ui.graphics.Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(moonC.x - moonR, moonC.y - moonR, moonC.x + moonR, moonC.y + moonR))
            }
            val inner = androidx.compose.ui.graphics.Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(moonC.x - moonR * 0.45f, moonC.y - moonR * 1.05f, moonC.x + moonR * 1.25f, moonC.y + moonR * 0.75f))
            }
            val crescent = androidx.compose.ui.graphics.Path().apply {
                op(outer, inner, androidx.compose.ui.graphics.PathOperation.Difference)
            }
            drawPath(crescent, color = gold.copy(alpha = 0.82f))
            drawFourPointStarCompose(Offset(w * 0.78f, h * 0.09f), r = 6.dp.toPx(), gold.copy(alpha = 0.70f), thin)
            drawCircle(gold.copy(alpha = 0.65f), radius = 2.dp.toPx(), center = Offset(w * 0.93f, h * 0.19f))

            // Bottom-right golden arc orbits
            drawCircle(gold.copy(alpha = 0.14f), radius = w * 0.22f, center = Offset(w * 0.98f, h * 0.96f), style = thin)
            drawCircle(gold.copy(alpha = 0.22f), radius = w * 0.14f, center = Offset(w * 0.98f, h * 0.96f), style = thin)
        }

        CardThemePreset.PAPER_JOURNAL -> {
            val w = size.width
            val h = size.height
            // Subtle warm ruled paper lines
            var lineY = h * 0.25f
            val step = 30.dp.toPx()
            while (lineY < h * 0.88f) {
                drawLine(
                    color = ink.copy(alpha = 0.045f),
                    start = Offset(22.dp.toPx(), lineY),
                    end = Offset(w - 22.dp.toPx(), lineY),
                    strokeWidth = 0.8.dp.toPx()
                )
                lineY += step
            }
            // Pressed sage eucalyptus sprig bottom-right
            val leafGreen = Color(0xFF42674F).copy(alpha = 0.68f)
            val stemStroke = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
            drawLine(leafGreen, Offset(w * 0.94f, h), Offset(w * 0.81f, h * 0.79f), strokeWidth = 1.3.dp.toPx())
            val leafPositions = listOf(
                Triple(Offset(w * 0.83f, h * 0.81f), -42f, 11.dp.toPx()),
                Triple(Offset(w * 0.87f, h * 0.84f), 28f, 12.dp.toPx()),
                Triple(Offset(w * 0.86f, h * 0.88f), -50f, 11.dp.toPx()),
                Triple(Offset(w * 0.90f, h * 0.91f), 24f, 12.dp.toPx())
            )
            leafPositions.forEach { (pos, rot, len) ->
                withTransform({
                    translate(pos.x, pos.y)
                    rotate(rot, Offset.Zero)
                }) {
                    val leaf = androidx.compose.ui.graphics.Path().apply {
                        moveTo(0f, 0f)
                        quadraticTo(-len * 0.55f, -len * 0.55f, 0f, -len)
                        quadraticTo(len * 0.55f, -len * 0.55f, 0f, 0f)
                    }
                    drawPath(leaf, color = Color(0xFF5D876B).copy(alpha = 0.26f))
                    drawPath(leaf, color = leafGreen, style = stemStroke)
                }
            }
        }

        CardThemePreset.SONIC_AURA -> {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(lerp(cardBg, Color.White, 0.18f).copy(alpha = 0.35f), Color.Transparent),
                    center = Offset(w * 0.16f, h * 0.14f),
                    radius = w * 0.65f
                )
            )
            val origin = Offset(w * 0.94f, h * 0.94f)
            listOf(0.10f to 0.28f, 0.16f to 0.20f, 0.22f to 0.13f, 0.28f to 0.07f).forEach { (rFrac, a) ->
                drawCircle(
                    color = ink.copy(alpha = a),
                    radius = w * rFrac,
                    center = origin,
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }
            drawFourPointStarCompose(
                center = Offset(w * 0.89f, h * 0.11f),
                r = 8.dp.toPx(),
                color = ink.copy(alpha = 0.65f),
                stroke = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

private fun DrawScope.drawSakuraDriftingPetalCompose(center: Offset, len: Float, angleDeg: Float) {
    withTransform({
        translate(center.x, center.y)
        rotate(angleDeg, Offset.Zero)
    }) {
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, 0f)
            cubicTo(-len * 0.55f, -len * 0.35f, -len * 0.45f, -len, 0f, -len)
            cubicTo(len * 0.45f, -len, len * 0.55f, -len * 0.35f, 0f, 0f)
        }
        drawPath(
            path = p,
            brush = Brush.verticalGradient(listOf(Color(0xFFFDE8F0), Color(0xFFE799B5)), startY = -len, endY = 0f)
        )
    }
}

private fun DrawScope.drawFourPointStarCompose(center: Offset, r: Float, color: Color, stroke: Stroke) {
    val p = androidx.compose.ui.graphics.Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x + r * 0.14f, center.y - r * 0.14f, center.x + r, center.y)
        quadraticTo(center.x + r * 0.14f, center.y + r * 0.14f, center.x, center.y + r)
        quadraticTo(center.x - r * 0.14f, center.y + r * 0.14f, center.x - r, center.y)
        quadraticTo(center.x - r * 0.14f, center.y - r * 0.14f, center.x, center.y - r)
        close()
    }
    drawPath(p, color = color, style = stroke)
}

private fun DrawScope.drawSketchHeartCompose(center: Offset, r: Float, color: Color, stroke: Stroke) {
    val p = androidx.compose.ui.graphics.Path().apply {
        moveTo(center.x, center.y + r * 0.72f)
        cubicTo(
            center.x - r * 1.1f, center.y + r * 0.05f,
            center.x - r * 0.85f, center.y - r * 0.85f,
            center.x, center.y - r * 0.28f
        )
        cubicTo(
            center.x + r * 0.85f, center.y - r * 0.85f,
            center.x + r * 1.1f, center.y + r * 0.05f,
            center.x, center.y + r * 0.72f
        )
    }
    drawPath(p, color = color, style = stroke)
}

private fun DrawScope.drawTulipBloomCompose(
    center: Offset,
    r: Float,
    rotDeg: Float,
    color: Color,
    stroke: Stroke
) {
    withTransform({
        translate(center.x, center.y)
        rotate(rotDeg, Offset.Zero)
    }) {
        val outerCup = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, r * 0.45f)
            cubicTo(-r * 0.95f, r * 0.35f, -r * 0.85f, -r * 0.65f, -r * 0.35f, -r * 0.9f)
            quadraticTo(0f, -r * 0.35f, 0f, -r * 0.98f)
            quadraticTo(0f, -r * 0.35f, r * 0.35f, -r * 0.9f)
            cubicTo(r * 0.85f, -r * 0.65f, r * 0.95f, r * 0.35f, 0f, r * 0.45f)
        }
        drawPath(outerCup, color = color, style = stroke)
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
 * Generates an anti-aliased high-resolution 1080px-wide PNG [Bitmap] matching [ShareLyricsCard]
 * for both Color Cards and illustrated Theme Cards with a matching matte EcoDot disc logo.
 */
suspend fun createShareLyricsBitmap(
    context: Context,
    track: Track,
    lines: List<String>,
    backgroundColor: Color,
    themePreset: CardThemePreset? = null,
    seedColor: Color = backgroundColor
): Bitmap? = withContext(Dispatchers.IO) {
    var artCopy: Bitmap? = null
    try {
        artCopy = fetchIsolatedArtworkBitmap(context, track.albumArtUri, 144)

        val width = 1080
        val pad = 74f
        val contentW = width - pad * 2f

        val poppinsBold = loadSafeTypeface(context, R.font.poppins_bold, Typeface.BOLD)
        val interMed = loadSafeTypeface(context, R.font.inter_medium, Typeface.NORMAL)

        val resolvedBg = resolveCardBackgroundColor(themePreset, backgroundColor, seedColor)
        val ink = resolveCardInkColor(themePreset, resolvedBg)
        val inkArgb = ink.toArgb()
        val inkMutedArgb = ink.copy(alpha = 0.78f).toArgb()
        val supportsLineAccent = themePreset?.supportsLineHighlight == true

        val artSize = 136f
        val artGap = 36f
        val textColW = (contentW - artSize - artGap).roundToInt().coerceAtLeast(240)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkArgb
            textSize = 46f
            typeface = poppinsBold
            letterSpacing = -0.01f
        }
        val titleLayout = StaticLayout.Builder
            .obtain(track.title, 0, track.title.length, titlePaint, textColW)
            .setMaxLines(2)
            .setLineSpacing(5f, 1.0f)
            .build()

        val subtitleText = "Song · ${track.artist}"
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMutedArgb
            textSize = 37f
            typeface = interMed
        }
        val artistLayout = StaticLayout.Builder
            .obtain(subtitleText, 0, subtitleText.length, artistPaint, textColW)
            .setMaxLines(1)
            .build()

        val headerH = maxOf(artSize, (titleLayout.height + 6 + artistLayout.height).toFloat())

        val displayLines = if (lines.isNotEmpty()) {
            lines
        } else {
            listOf(
                track.album.takeIf { it.isNotBlank() && !it.equals("unknown", true) }
                    ?: "Listening on EcoDot"
            )
        }
        val totalChars = displayLines.sumOf { it.length }
        val lyricPx = when {
            displayLines.size <= 2 && totalChars <= 72 -> 64f
            displayLines.size <= 3 && totalChars <= 130 -> 57f
            else -> 50f
        }

        val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkArgb
            textSize = lyricPx
            typeface = poppinsBold
            letterSpacing = -0.02f
        }
        val lyricLayouts = displayLines.map { line ->
            StaticLayout.Builder
                .obtain(line, 0, line.length, lyricPaint, contentW.roundToInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(lyricPx * 0.22f, 1.0f)
                .build()
        }
        val lyricGap = 22f
        val lyricsH = lyricLayouts.sumOf { it.height }.toFloat() +
            (lyricLayouts.size - 1).coerceAtLeast(0) * lyricGap

        val headerBottomGap = 70f
        val lyricsBottomGap = 104f
        val footerLogoSize = 78f
        val cardHeight = (pad + headerH + headerBottomGap + lyricsH + lyricsBottomGap + footerLogoSize + pad)
            .roundToInt()
            .coerceAtLeast(880)

        val result = Bitmap.createBitmap(width, cardHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val cardRect = RectF(0f, 0f, width.toFloat(), cardHeight.toFloat())
        val radius = 56f

        val clipPath = Path().apply {
            addRoundRect(cardRect, radius, radius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        // Base matte background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = resolvedBg.toArgb() }
        canvas.drawRect(cardRect, bgPaint)

        // Theme vector illustration layer
        drawThemeCardArtworkNative(
            canvas = canvas,
            w = width.toFloat(),
            h = cardHeight.toFloat(),
            themePreset = themePreset,
            cardBg = resolvedBg,
            ink = ink
        )

        // Header Artwork
        val artRect = RectF(pad, pad, pad + artSize, pad + artSize)
        val artPath = Path().apply { addRoundRect(artRect, 20f, 20f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(artPath)
        if (artCopy != null && !artCopy.isRecycled) {
            val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(artCopy, null, artRect, artPaint)
        } else {
            val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink.copy(alpha = 0.12f).toArgb()
            }
            canvas.drawRect(artRect, placeholderPaint)
        }
        canvas.restore()

        // Title & "Song · Artist"
        val metaTotalH = titleLayout.height + 6f + artistLayout.height
        val metaTop = pad + ((artSize - metaTotalH) / 2f).coerceAtLeast(0f)
        val textX = pad + artSize + artGap
        canvas.save()
        canvas.translate(textX, metaTop)
        titleLayout.draw(canvas)
        canvas.translate(0f, titleLayout.height + 6f)
        artistLayout.draw(canvas)
        canvas.restore()

        // Bold Lyrics Stack (no vertical rail, crisp highlighter/underline for editorial themes)
        var y = pad + headerH + headerBottomGap
        lyricLayouts.forEachIndexed { idx, layout ->
            if (supportsLineAccent && idx == 0 && layout.lineCount > 0) {
                val hlColor = when (themePreset) {
                    CardThemePreset.MIDNIGHT_SKETCH -> Color.White.copy(alpha = 0.22f)
                    CardThemePreset.CELESTIAL_GOLD -> Color(0xFFF6E7C4).copy(alpha = 0.16f)
                    CardThemePreset.PAPER_JOURNAL -> Color(0xFF4E7A5B).copy(alpha = 0.20f)
                    else -> Color.Transparent
                }
                val lw = layout.getLineWidth(0)
                val lt = y + layout.getLineTop(0) - 4f
                val lb = y + layout.getLineBottom(0) + 2f
                val hlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hlColor.toArgb() }
                canvas.drawRoundRect(
                    RectF((pad - 18f).coerceAtLeast(18f), lt, (pad + lw + 20f).coerceAtMost(width - 18f), lb),
                    36f,
                    36f,
                    hlPaint
                )
            }

            if (supportsLineAccent && idx == lyricLayouts.lastIndex && lyricLayouts.size >= 2 && layout.lineCount > 0) {
                val ulColor = when (themePreset) {
                    CardThemePreset.MIDNIGHT_SKETCH -> Color.White.copy(alpha = 0.80f)
                    CardThemePreset.CELESTIAL_GOLD -> Color(0xFFF6E7C4).copy(alpha = 0.65f)
                    CardThemePreset.PAPER_JOURNAL -> Color(0xFF3F614A).copy(alpha = 0.72f)
                    else -> Color.Transparent
                }
                val li = layout.lineCount - 1
                val uw = layout.getLineWidth(li)
                val uy = y + layout.getLineBottom(li) + 4f
                val ulPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ulColor.toArgb()
                    strokeWidth = 6f
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(pad, uy, (pad + uw + 12f).coerceAtMost(width - pad), uy, ulPaint)
            }

            canvas.save()
            canvas.translate(pad, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + lyricGap
        }

        // Matte Adaptive EcoDot Logo + "EcoDot" Wordmark
        val footerTop = cardHeight - pad - footerLogoSize
        val discCx = pad + footerLogoSize / 2f
        val discCy = footerTop + footerLogoSize / 2f
        val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkArgb }
        canvas.drawCircle(discCx, discCy, footerLogoSize / 2f, discPaint)

        runCatching {
            val nativeWave = androidx.core.graphics.PathParser.createPathFromPathData(
                ECODOT_WAVEFORM_PATH_DATA
            )
            val s = footerLogoSize / 74f
            canvas.save()
            canvas.translate(discCx - 54f * s, discCy - 53.5f * s)
            canvas.scale(s, s)
            val cutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = resolvedBg.toArgb()
            }
            canvas.drawPath(nativeWave, cutoutPaint)
            canvas.restore()
        }

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkArgb
            textSize = 44f
            typeface = poppinsBold
            letterSpacing = -0.015f
        }
        val brandY = discCy - (brandPaint.descent() + brandPaint.ascent()) / 2f
        canvas.drawText("EcoDot", pad + footerLogoSize + 24f, brandY, brandPaint)

        canvas.restore()
        result
    } catch (e: Throwable) {
        android.util.Log.e("LyricsCard", "Failed to render share lyrics bitmap", e)
        null
    } finally {
        if (artCopy != null && !artCopy.isRecycled) {
            artCopy.recycle()
        }
    }
}

private fun drawThemeCardArtworkNative(
    canvas: Canvas,
    w: Float,
    h: Float,
    themePreset: CardThemePreset?,
    cardBg: Color,
    ink: Color
) {
    if (themePreset == null) return
    when (themePreset) {
        CardThemePreset.SAKURA_BLOOM -> {
            val cx = w * 0.80f
            val cy = h * 0.87f
            val petalLen = min(w, h) * 0.115f
            for (i in 0 until 5) {
                val angleDeg = i * 72f - 18f
                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(angleDeg)
                val p = Path().apply {
                    moveTo(0f, 0f)
                    cubicTo(-petalLen * 0.55f, -petalLen * 0.35f, -petalLen * 0.45f, -petalLen * 1.02f, 0f, -petalLen)
                    cubicTo(petalLen * 0.45f, -petalLen * 1.02f, petalLen * 0.55f, -petalLen * 0.35f, 0f, 0f)
                }
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, -petalLen, 0f, 0f,
                        android.graphics.Color.parseColor("#FDE8F0"),
                        android.graphics.Color.parseColor("#E799B5"),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawPath(p, paint)
                canvas.restore()
            }
            val filPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#B3486C")
                strokeWidth = 3.5f
            }
            val tipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#F7D58A")
            }
            for (i in 0 until 8) {
                val rad = Math.toRadians((i * 45).toDouble())
                val tx = cx + (cos(rad) * petalLen * 0.24f).toFloat()
                val ty = cy + (sin(rad) * petalLen * 0.24f).toFloat()
                canvas.drawLine(cx, cy, tx, ty, filPaint)
                canvas.drawCircle(tx, ty, 5f, tipPaint)
            }
            val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#9F3B5F")
            }
            canvas.drawCircle(cx, cy, 10.5f, centerPaint)
            drawSakuraPetalNative(canvas, w * 0.93f, h * 0.94f, petalLen * 0.62f, 42f)
            drawSakuraPetalNative(canvas, w * 0.96f, h * 0.80f, petalLen * 0.48f, -28f)
        }

        CardThemePreset.MIDNIGHT_SKETCH -> {
            val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.8f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = ink.copy(alpha = 0.82f).toArgb()
            }
            drawFourPointStarNative(canvas, w * 0.88f, h * 0.11f, 39f, starPaint)
            starPaint.color = ink.copy(alpha = 0.70f).toArgb()
            drawFourPointStarNative(canvas, w * 0.92f, h * 0.17f, 21f, starPaint)

            val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.2f
                color = ink.copy(alpha = 0.55f).toArgb()
            }
            drawHeartNative(canvas, w * 0.09f, h * 0.81f, 24f, heartPaint)

            val flowerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.6f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = ink.copy(alpha = 0.72f).toArgb()
            }
            canvas.drawLine(w * 0.91f, h, w * 0.81f, h * 0.79f, flowerPaint)
            canvas.drawLine(w * 0.92f, h, w * 0.90f, h * 0.78f, flowerPaint)
            canvas.drawLine(w * 0.93f, h, w * 0.79f, h * 0.90f, flowerPaint)
            drawTulipNative(canvas, w * 0.81f, h * 0.78f, 48f, -10f, flowerPaint)
            drawTulipNative(canvas, w * 0.90f, h * 0.77f, 42f, 12f, flowerPaint)
            drawTulipNative(canvas, w * 0.79f, h * 0.89f, 39f, -28f, flowerPaint)
        }

        CardThemePreset.CELESTIAL_GOLD -> {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.RadialGradient(
                    w * 0.22f, h * 0.14f, w * 0.65f,
                    intArrayOf(
                        android.graphics.Color.argb(132, 71, 49, 107),
                        android.graphics.Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h, glowPaint)

            val gold = themePreset.accentTint
            val moonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = gold.copy(alpha = 0.82f).toArgb()
            }
            val mx = w * 0.88f
            val my = h * 0.12f
            val mr = 39f
            val outer = Path().apply { addOval(RectF(mx - mr, my - mr, mx + mr, my + mr), Path.Direction.CW) }
            val inner = Path().apply { addOval(RectF(mx - mr * 0.45f, my - mr * 1.05f, mx + mr * 1.25f, my + mr * 0.75f), Path.Direction.CW) }
            outer.op(inner, Path.Op.DIFFERENCE)
            canvas.drawPath(outer, moonPaint)

            val starStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.5f
                color = gold.copy(alpha = 0.70f).toArgb()
            }
            drawFourPointStarNative(canvas, w * 0.78f, h * 0.09f, 18f, starStroke)
            canvas.drawCircle(w * 0.93f, h * 0.19f, 6f, moonPaint)

            val orbitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.5f
                color = gold.copy(alpha = 0.14f).toArgb()
            }
            canvas.drawCircle(w * 0.98f, h * 0.96f, w * 0.22f, orbitPaint)
            orbitPaint.color = gold.copy(alpha = 0.22f).toArgb()
            canvas.drawCircle(w * 0.98f, h * 0.96f, w * 0.14f, orbitPaint)
        }

        CardThemePreset.PAPER_JOURNAL -> {
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink.copy(alpha = 0.045f).toArgb()
                strokeWidth = 2.4f
            }
            var ly = h * 0.25f
            val step = 90f
            while (ly < h * 0.88f) {
                canvas.drawLine(66f, ly, w - 66f, ly, linePaint)
                ly += step
            }
            val leafGreen = Color(0xFF42674F).copy(alpha = 0.68f).toArgb()
            val fillGreen = Color(0xFF5D876B).copy(alpha = 0.26f).toArgb()
            val stemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.8f
                strokeCap = Paint.Cap.ROUND
                color = leafGreen
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = fillGreen
            }
            canvas.drawLine(w * 0.94f, h, w * 0.81f, h * 0.79f, stemPaint)
            listOf(
                Triple(w * 0.83f to h * 0.81f, -42f, 33f),
                Triple(w * 0.87f to h * 0.84f, 28f, 36f),
                Triple(w * 0.86f to h * 0.88f, -50f, 33f),
                Triple(w * 0.90f to h * 0.91f, 24f, 36f)
            ).forEach { (pt, rot, len) ->
                canvas.save()
                canvas.translate(pt.first, pt.second)
                canvas.rotate(rot)
                val leaf = Path().apply {
                    moveTo(0f, 0f)
                    quadTo(-len * 0.55f, -len * 0.55f, 0f, -len)
                    quadTo(len * 0.55f, -len * 0.55f, 0f, 0f)
                }
                canvas.drawPath(leaf, fillPaint)
                canvas.drawPath(leaf, stemPaint)
                canvas.restore()
            }
        }

        CardThemePreset.SONIC_AURA -> {
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.RadialGradient(
                    w * 0.16f, h * 0.14f, w * 0.65f,
                    intArrayOf(
                        lerp(cardBg, Color.White, 0.18f).copy(alpha = 0.35f).toArgb(),
                        android.graphics.Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h, haloPaint)

            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4.2f
            }
            listOf(0.10f to 0.28f, 0.16f to 0.20f, 0.22f to 0.13f, 0.28f to 0.07f).forEach { (rf, a) ->
                ringPaint.color = ink.copy(alpha = a).toArgb()
                canvas.drawCircle(w * 0.94f, h * 0.94f, w * rf, ringPaint)
            }
            val spPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.6f
                color = ink.copy(alpha = 0.65f).toArgb()
            }
            drawFourPointStarNative(canvas, w * 0.89f, h * 0.11f, 24f, spPaint)
        }
    }
}

private fun drawSakuraPetalNative(canvas: Canvas, cx: Float, cy: Float, len: Float, rotDeg: Float) {
    canvas.save()
    canvas.translate(cx, cy)
    canvas.rotate(rotDeg)
    val p = Path().apply {
        moveTo(0f, 0f)
        cubicTo(-len * 0.55f, -len * 0.35f, -len * 0.45f, -len, 0f, -len)
        cubicTo(len * 0.45f, -len, len * 0.55f, -len * 0.35f, 0f, 0f)
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, -len, 0f, 0f,
            android.graphics.Color.parseColor("#FDE8F0"),
            android.graphics.Color.parseColor("#E799B5"),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawPath(p, paint)
    canvas.restore()
}

private fun drawFourPointStarNative(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
    val p = Path().apply {
        moveTo(cx, cy - r)
        quadTo(cx + r * 0.14f, cy - r * 0.14f, cx + r, cy)
        quadTo(cx + r * 0.14f, cy + r * 0.14f, cx, cy + r)
        quadTo(cx - r * 0.14f, cy + r * 0.14f, cx - r, cy)
        quadTo(cx - r * 0.14f, cy - r * 0.14f, cx, cy - r)
        close()
    }
    canvas.drawPath(p, paint)
}

private fun drawHeartNative(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
    val p = Path().apply {
        moveTo(cx, cy + r * 0.72f)
        cubicTo(cx - r * 1.1f, cy + r * 0.05f, cx - r * 0.85f, cy - r * 0.85f, cx, cy - r * 0.28f)
        cubicTo(cx + r * 0.85f, cy - r * 0.85f, cx + r * 1.1f, cy + r * 0.05f, cx, cy + r * 0.72f)
    }
    canvas.drawPath(p, paint)
}

private fun drawTulipNative(canvas: Canvas, cx: Float, cy: Float, r: Float, rotDeg: Float, paint: Paint) {
    canvas.save()
    canvas.translate(cx, cy)
    canvas.rotate(rotDeg)
    val cup = Path().apply {
        moveTo(0f, r * 0.45f)
        cubicTo(-r * 0.95f, r * 0.35f, -r * 0.85f, -r * 0.65f, -r * 0.35f, -r * 0.9f)
        quadTo(0f, -r * 0.35f, 0f, -r * 0.98f)
        quadTo(0f, -r * 0.35f, r * 0.35f, -r * 0.9f)
        cubicTo(r * 0.85f, -r * 0.65f, r * 0.95f, r * 0.35f, 0f, r * 0.45f)
    }
    canvas.drawPath(cup, paint)
    canvas.restore()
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
        } else {
            src
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(safeSrc, null, RectF(0f, 0f, targetPx.toFloat(), targetPx.toFloat()), paint)
        if (safeSrc !== src && !safeSrc.isRecycled) {
            safeSrc.recycle()
        }
    } else {
        drawable.setBounds(0, 0, targetPx, targetPx)
        drawable.draw(canvas)
    }
    return bmp
}

/**
 * Saves a lossless PNG lyric card into `Pictures/EcoDot`.
 */
suspend fun saveLyricsCardToGallery(
    context: Context,
    track: Track,
    lines: List<String>,
    backgroundColor: Color,
    themePreset: CardThemePreset? = null,
    seedColor: Color = backgroundColor
): Result<Unit> = withContext(Dispatchers.IO) {
    val bitmap = createShareLyricsBitmap(context, track, lines, backgroundColor, themePreset, seedColor)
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
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "EcoDot"
            )
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
            }
        }
        Result.success(Unit)
    } catch (e: Throwable) {
        android.util.Log.e("LyricsCard", "Save failed", e)
        Result.failure(e)
    } finally {
        if (!bitmap.isRecycled) {
            bitmap.recycle()
        }
    }
}

/**
 * Generates a high-res PNG lyric card in cacheDir/lyrics_cards and launches Android's image-only
 * share chooser (no EXTRA_TEXT caption so recipients receive purely the lyric card image).
 */
suspend fun shareLyricsCard(
    context: Context,
    track: Track,
    lines: List<String>,
    backgroundColor: Color,
    themePreset: CardThemePreset? = null,
    seedColor: Color = backgroundColor
): Result<Unit> {
    val uri: Uri = withContext(Dispatchers.IO) {
        val bitmap = createShareLyricsBitmap(context, track, lines, backgroundColor, themePreset, seedColor)
            ?: return@withContext null
        try {
            val cacheDir = File(context.cacheDir, "lyrics_cards").apply { mkdirs() }
            cacheDir.listFiles()?.forEach { oldFile ->
                if (oldFile.name.startsWith("ecodot_lyrics_") &&
                    System.currentTimeMillis() - oldFile.lastModified() > 60_000L
                ) {
                    oldFile.delete()
                }
            }
            val file = File(cacheDir, "ecodot_lyrics_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        } catch (e: Throwable) {
            android.util.Log.e("LyricsCard", "Share file write failed", e)
            null
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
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
            if (hostActivity == null) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        withContext(Dispatchers.Main) {
            launchContext.startActivity(chooser)
        }
        Result.success(Unit)
    } catch (e: Throwable) {
        android.util.Log.e("LyricsCard", "Share chooser failed", e)
        Result.failure(e)
    }
}
