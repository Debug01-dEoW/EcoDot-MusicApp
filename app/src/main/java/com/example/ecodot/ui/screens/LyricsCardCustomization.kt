package com.example.ecodot.ui.screens

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import com.example.ecodot.R
import com.example.ecodot.data.local.database.EcoDotDatabase
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.repository.MusicRepository
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.PlayfairFontFamily
import com.example.ecodot.ui.theme.PoppinsFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class CardFontStyle(
    val displayName: String,
    val fontFamily: FontFamily,
    val isItalic: Boolean = false
) {
    MODERN("Modern", PoppinsFontFamily),
    EDITORIAL("Editorial", PlayfairFontFamily),
    CLEAN("Clean", InterFontFamily),
    MONO("Mono", FontFamily.Monospace),
    SCRIPT("Italic", PlayfairFontFamily, isItalic = true)
}

enum class CardTextAlign(val displayName: String, val composeAlign: TextAlign) {
    LEFT("Left", TextAlign.Start),
    CENTER("Center", TextAlign.Center),
    RIGHT("Right", TextAlign.End)
}

enum class CardTextCase(val badge: String) {
    NORMAL("Aa"),
    UPPER("AA"),
    LOWER("aa")
}

enum class CardTextSize(val badge: String, val scaleFactor: Float) {
    SMALL("S", 0.86f),
    MEDIUM("M", 1.0f),
    LARGE("L", 1.15f)
}

enum class CardImageMode {
    NONE,
    SONG_COVER,
    ARTIST
}

data class LyricStickerItem(
    val id: String,
    val label: String,
    @param:DrawableRes val resId: Int
)

data class PlacedSticker(
    val uid: Long,
    @param:DrawableRes val resId: Int,
    val xFrac: Float = 0.5f,
    val yFrac: Float = 0.5f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f
)

data class LyricsCardCustomStyle(
    val fontStyle: CardFontStyle = CardFontStyle.MODERN,
    val textAlign: CardTextAlign = CardTextAlign.LEFT,
    val textCase: CardTextCase = CardTextCase.NORMAL,
    val textSize: CardTextSize = CardTextSize.MEDIUM,
    val imageMode: CardImageMode = CardImageMode.NONE,
    val artistImageUrl: String? = null,
    val placedStickers: List<PlacedSticker> = emptyList()
)

fun applyCardTextCase(text: String, textCase: CardTextCase): String = when (textCase) {
    CardTextCase.NORMAL -> text
    CardTextCase.UPPER -> text.uppercase()
    CardTextCase.LOWER -> text.lowercase()
}

private fun rgbToHsv(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val h = when {
        delta <= 1e-5f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val s = if (max <= 1e-5f) 0f else delta / max
    return floatArrayOf(h, s, max)
}

private fun hsvToColor(h: Float, s: Float, v: Float): Color {
    val c = v * s
    val hh = ((h % 360f) + 360f) % 360f / 60f
    val x = c * (1f - kotlin.math.abs((hh % 2f) - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        hh < 1f -> Triple(c, x, 0f)
        hh < 2f -> Triple(x, c, 0f)
        hh < 3f -> Triple(0f, c, x)
        hh < 4f -> Triple(0f, x, c)
        hh < 5f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f
    )
}

/**
 * Generates a Spotify-style 4-swatch dynamic palette (Vibrant -> Deep Dark -> Soft Pastel -> Airy Light)
 * directly from the song cover's dominant [seedColor]. Never returns the same fixed colors across tracks.
 */
fun shareLyricsTonalPalette(seedColor: Color): List<Color> {
    val safeSeed = when {
        seedColor == Color.Unspecified || seedColor == Color.Transparent -> SHARE_LYRICS_SEED_FALLBACK
        seedColor.luminance() < 0.015f -> SHARE_LYRICS_SEED_FALLBACK
        else -> seedColor.copy(alpha = 1f)
    }
    val hsv = rgbToHsv(safeSeed)
    val hue = hsv[0]
    val baseSat = hsv[1].coerceIn(0.28f, 0.94f)

    // 1. Vibrant saturated cover tone (Spotify swatch #1)
    val vibrant = hsvToColor(hue, (baseSat * 1.10f).coerceIn(0.45f, 0.92f), 0.50f)
    // 2. Deep moody dark shade (Spotify swatch #2)
    val deepDark = hsvToColor(hue, (baseSat * 1.05f).coerceIn(0.40f, 0.90f), 0.23f)
    // 3. Soft dusty mid-light pastel (Spotify swatch #3)
    val midLight = hsvToColor(hue, (baseSat * 0.52f).coerceIn(0.18f, 0.52f), 0.72f)
    // 4. Airy light tint (Spotify swatch #4 — flips text ink dark automatically!)
    val airyLight = hsvToColor(hue, (baseSat * 0.24f).coerceIn(0.06f, 0.24f), 0.92f)

    return listOf(vibrant, deepDark, midLight, airyLight)
}

/**
 * 30 trending aesthetic glossy 3D cutout stickers (192x192 transparent RGBA WebP in drawable-nodpi).
 */
val TRENDING_LYRIC_STICKERS: List<LyricStickerItem> = listOf(
    LyricStickerItem("bow", "Pink Bow", R.drawable.sticker_01),
    LyricStickerItem("sparkle", "Chrome Star", R.drawable.sticker_02),
    LyricStickerItem("flaming_heart", "Fire Heart", R.drawable.sticker_03),
    LyricStickerItem("disco", "Disco Ball", R.drawable.sticker_04),
    LyricStickerItem("lips", "Glossy Lips", R.drawable.sticker_05),
    LyricStickerItem("neon_heart", "Neon Heart", R.drawable.sticker_06),
    LyricStickerItem("shades", "Y2K Shades", R.drawable.sticker_07),
    LyricStickerItem("sakura", "Sakura", R.drawable.sticker_08),
    LyricStickerItem("heart_hands", "Heart Hands", R.drawable.sticker_09),
    LyricStickerItem("balloon_dog", "Balloon Dog", R.drawable.sticker_10),
    LyricStickerItem("chrome_smile", "Smiley", R.drawable.sticker_11),
    LyricStickerItem("ice", "Ice Cubes", R.drawable.sticker_12),
    LyricStickerItem("butterfly", "Butterfly", R.drawable.sticker_13),
    LyricStickerItem("cassette", "Cassette", R.drawable.sticker_14),
    LyricStickerItem("vinyl", "Vinyl", R.drawable.sticker_15),
    LyricStickerItem("cloud", "Cloud", R.drawable.sticker_16),
    LyricStickerItem("moon", "Gold Moon", R.drawable.sticker_17),
    LyricStickerItem("headphones", "Headphones", R.drawable.sticker_18),
    LyricStickerItem("wings", "Angel Wings", R.drawable.sticker_19),
    LyricStickerItem("cherries", "Cherries", R.drawable.sticker_20),
    LyricStickerItem("kiss", "Kiss Mark", R.drawable.sticker_21),
    LyricStickerItem("iced_latte", "Iced Latte", R.drawable.sticker_22),
    LyricStickerItem("saturn", "Saturn", R.drawable.sticker_23),
    LyricStickerItem("flames", "Flames", R.drawable.sticker_24),
    LyricStickerItem("cool_sun", "Cool Sun", R.drawable.sticker_25),
    LyricStickerItem("clover", "Clover", R.drawable.sticker_26),
    LyricStickerItem("rainbow", "Rainbow", R.drawable.sticker_27),
    LyricStickerItem("dolphin", "Dolphin", R.drawable.sticker_28),
    LyricStickerItem("teardrop", "Crystal Drop", R.drawable.sticker_29),
    LyricStickerItem("music_notes", "Music Notes", R.drawable.sticker_30)
)

private val artistPhotoCache = mutableMapOf<String, String>()

/**
 * Fetches the artist's photo URL lazily (with in-memory cache) so the Spotify-style
 * `images` tab can offer both Song Cover and Artist Photo backgrounds.
 */
suspend fun resolveShareCardArtistPhoto(context: Context, track: Track): String? = withContext(Dispatchers.IO) {
    val cacheKey = track.artistId?.takeIf { it.isNotBlank() } ?: track.artist.trim().lowercase()
    if (cacheKey.isBlank()) return@withContext null
    artistPhotoCache[cacheKey]?.let { return@withContext it }

    return@withContext runCatching {
        val db = EcoDotDatabase.getInstance(context.applicationContext)
        val repo = MusicRepository(
            context.applicationContext,
            db.trackDao(),
            db.historyDao(),
            db.profileDao(),
            db.playlistDao(),
            db.recentSearchDao(),
            db.followedArtistDao()
        )
        var url: String? = null
        val aid = track.artistId
        if (!aid.isNullOrBlank() && (aid.startsWith("UC") || aid.startsWith("FE"))) {
            val details = repo.getArtistDetails(aid)
            url = details?.header?.musicImmersiveHeaderRenderer?.thumbnail?.musicThumbnailRenderer?.thumbnail?.thumbnails?.lastOrNull()?.url
                ?: details?.header?.musicVisualHeaderRenderer?.thumbnail?.musicThumbnailRenderer?.thumbnail?.thumbnails?.lastOrNull()?.url
                ?: details?.header?.musicDetailHeaderRenderer?.thumbnail?.musicThumbnailRenderer?.thumbnail?.thumbnails?.lastOrNull()?.url
        }
        if (url.isNullOrBlank() && track.artist.isNotBlank()) {
            val search = repo.searchYouTubeCategorized(track.artist, "Artists")
            val match = search.artists.firstOrNull { it.name.equals(track.artist, ignoreCase = true) }
                ?: search.artists.firstOrNull()
            url = match?.imageUrl
        }
        if (!url.isNullOrBlank()) {
            // Convert wide banner to clean square portrait for crisp card backgrounds
            val formatted = Regex("""([=-])w(\d+)-h(\d+)([^/\s]*)""").find(url)?.let { m ->
                val suffix = m.groupValues[4]
                val newSuffix = when {
                    suffix.contains("-p") -> suffix
                    suffix.isBlank() -> "-p-l90-rj"
                    else -> "-p$suffix"
                }
                url.replaceRange(m.range, "${m.groupValues[1]}w720-h720$newSuffix")
            } ?: url
            artistPhotoCache[cacheKey] = formatted
            formatted
        } else null
    }.getOrNull()
}
