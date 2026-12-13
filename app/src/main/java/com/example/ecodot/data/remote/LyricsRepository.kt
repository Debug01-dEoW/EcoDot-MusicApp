package com.example.ecodot.data.remote

import android.util.Log
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.Response
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import java.text.Normalizer

@JsonClass(generateAdapter = true)
data class LrcLibResponse(
    @Json(name = "id") val id: Long?,
    @Json(name = "trackName") val trackName: String?,
    @Json(name = "artistName") val artistName: String?,
    @Json(name = "albumName") val albumName: String?,
    @Json(name = "duration") val duration: Double?,
    @Json(name = "instrumental") val instrumental: Boolean?,
    @Json(name = "plainLyrics") val plainLyrics: String?,
    @Json(name = "syncedLyrics") val syncedLyrics: String?
)

@JsonClass(generateAdapter = true)
data class SimpMusicLyricsData(
    @Json(name = "lyrics") val lyrics: String?,
    @Json(name = "syncedLyrics") val syncedLyrics: String?,
    @Json(name = "translation") val translation: String?
)

@JsonClass(generateAdapter = true)
data class SimpMusicLyricsResponse(
    @Json(name = "success") val success: Boolean,
    @Json(name = "data") val data: SimpMusicLyricsData?
)

@JsonClass(generateAdapter = true)
data class BetterLyricsResponse(
    @Json(name = "ttml") val ttml: String?,
    @Json(name = "score") val score: Int?
)

interface LrcLibService {
    @GET("get")
    suspend fun getLyrics(
        @Query("artist_name") artist: String,
        @Query("track_name") title: String,
        @Query("duration") duration: Int
    ): Response<LrcLibResponse>

    @GET("search")
    suspend fun searchLyrics(
        @Query("track_name") title: String,
        @Query("artist_name") artist: String
    ): Response<List<LrcLibResponse>>

    @GET("search")
    suspend fun searchLyricsGeneric(
        @Query("q") query: String
    ): Response<List<LrcLibResponse>>
}

interface BetterLyricsService {
    @GET("getLyrics")
    suspend fun getLyrics(
        @Query("a") artist: String,
        @Query("s") title: String
    ): Response<BetterLyricsResponse>
}

interface SimpMusicLyricsService {
    @GET("api/v1/lyrics")
    suspend fun getLyrics(
        @Query("videoId") videoId: String
    ): Response<SimpMusicLyricsResponse>
}

class LyricsRepository {
    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "EcoDot/1.0.0 (https://github.com/Debug01-dEoW/EcoDot-MusicApp; deep082008.patel@gmail.com)")
                .build()
            chain.proceed(request)
        }
        .build()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val lrcLibRetrofit = Retrofit.Builder()
        .baseUrl("https://lrclib.net/api/")
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .client(okHttpClient)
        .build()

    private val simpMusicRetrofit = Retrofit.Builder()
        .baseUrl("https://lyrics.simpmusic.org/")
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .client(okHttpClient)
        .build()

    private val betterLyricsRetrofit = Retrofit.Builder()
        .baseUrl("https://api.betterlyrics.cc/")
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .client(okHttpClient)
        .build()

    private val lrcLibService = lrcLibRetrofit.create(LrcLibService::class.java)
    private val simpMusicService = simpMusicRetrofit.create(SimpMusicLyricsService::class.java)
    private val betterLyricsService = betterLyricsRetrofit.create(BetterLyricsService::class.java)

    suspend fun fetchLyrics(videoId: String?, artist: String, title: String, duration: Long): LrcLibResponse? {
        var plainFallback: LrcLibResponse? = null

        // Strategy 1: SimpMusic Lyrics (videoId-keyed match)
        if (!videoId.isNullOrEmpty()) {
            try {
                val response = simpMusicService.getLyrics(videoId)
                if (response.isSuccessful && response.body()?.success == true) {
                    val data = response.body()?.data
                    if (data != null && (!data.syncedLyrics.isNullOrBlank() || !data.lyrics.isNullOrBlank())) {
                        val validSynced = data.syncedLyrics?.takeIf { hasUsableSyncedLines(it) }
                        val validPlain = data.lyrics?.takeIf { isUsablePlainLyrics(it) }
                        if (validSynced != null || validPlain != null) {
                            val lyricsResponse = LrcLibResponse(
                                id = null,
                                trackName = title,
                                artistName = artist,
                                albumName = null,
                                duration = (duration / 1000).toDouble(),
                                instrumental = false,
                                plainLyrics = validPlain ?: validSynced,
                                syncedLyrics = validSynced
                            )
                            if (validSynced != null) return lyricsResponse
                            plainFallback = lyricsResponse
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("LyricsRepo", "SimpMusic API failed for $videoId: ${e.message}")
            }
        }

        val parsedQuery = extractCleanTitleAndArtists(title, artist)
        val origArtist = parsedQuery.primaryArtist
        val origTitle = parsedQuery.primaryTitle
        val artistCandidates = parsedQuery.artistCandidates
        val titleCandidates = parsedQuery.titleCandidates
        val durationSeconds = (duration / 1000).toInt()
        val requestedModifiers = extractModifiers(title)

        // Strategy 2: BetterLyrics (only with verified non-label artist & clean title, with minimum line check)
        if (origTitle.isNotEmpty() && artistCandidates.isNotEmpty()) {
            for (candTitle in titleCandidates.take(2)) {
                for (candArtist in artistCandidates.take(2)) {
                    try {
                        val betterResponse = betterLyricsService.getLyrics(candArtist, candTitle)
                        if (betterResponse.isSuccessful && betterResponse.body()?.ttml != null) {
                            val synced = ttmlToLrc(betterResponse.body()!!.ttml!!)
                            if (hasUsableSyncedLines(synced)) {
                                return LrcLibResponse(
                                    id = null,
                                    trackName = candTitle,
                                    artistName = candArtist,
                                    albumName = null,
                                    duration = durationSeconds.toDouble(),
                                    instrumental = false,
                                    plainLyrics = synced.replace(Regex("[\\[|<][^\\]|>]*[\\]|>]"), "").trim(),
                                    syncedLyrics = synced
                                )
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("LyricsRepo", "BetterLyrics failed for $candArtist - $candTitle: ${e.message}")
                    }
                }
            }
        }

        // Strategy 3: Scored LRCLIB matching (never blindly returns mismatched titles/artists)
        val lrclibPool = mutableListOf<LrcLibResponse>()

        // 3a. Direct exact endpoint with real duration when we have a real non-label artist
        if (durationSeconds > 0 && origTitle.isNotEmpty() && origArtist.isNotEmpty()) {
            for (candTitle in titleCandidates.take(2)) {
                for (candArtist in artistCandidates.take(2)) {
                    try {
                        val response = lrcLibService.getLyrics(candArtist, candTitle, durationSeconds)
                        if (response.isSuccessful && response.body() != null) {
                            lrclibPool.add(response.body()!!)
                        }
                    } catch (e: Exception) {
                        Log.w("LyricsRepo", "LRCLIB get failed for $candArtist - $candTitle: ${e.message}")
                    }
                }
            }
            selectBestMatch(lrclibPool, origTitle, artistCandidates, durationSeconds, requestedModifiers)?.let { match ->
                if (match.syncedLyrics != null && hasUsableSyncedLines(match.syncedLyrics)) return match
                if (plainFallback == null && isUsablePlainLyrics(match.plainLyrics)) plainFallback = match
            }
        }

        // 3b. Fielded track_name + artist_name searches
        for (candTitle in titleCandidates.take(2)) {
            for (candArtist in artistCandidates.take(2)) {
                try {
                    val response = lrcLibService.searchLyrics(candTitle, candArtist)
                    if (response.isSuccessful && !response.body().isNullOrEmpty()) {
                        lrclibPool.addAll(response.body()!!)
                    }
                } catch (e: Exception) {
                    Log.w("LyricsRepo", "LRCLIB fielded search failed for $candArtist - $candTitle: ${e.message}")
                }
            }
        }
        selectBestMatch(lrclibPool, origTitle, artistCandidates, durationSeconds, requestedModifiers)?.let { match ->
            if (match.syncedLyrics != null && hasUsableSyncedLines(match.syncedLyrics)) return match
            if (plainFallback == null && isUsablePlainLyrics(match.plainLyrics)) plainFallback = match
        }

        // 3c. Generic searches (using title + artist hints, or title-only when label channel / video)
        val genericQueries = buildList {
            for (t in titleCandidates.take(2)) {
                for (a in artistCandidates.take(2)) {
                    add("$a $t")
                }
                if (t.length >= 4) add(t)
            }
        }.distinct()

        for (q in genericQueries) {
            try {
                val response = lrcLibService.searchLyricsGeneric(q)
                if (response.isSuccessful && !response.body().isNullOrEmpty()) {
                    lrclibPool.addAll(response.body()!!)
                    val match = selectBestMatch(lrclibPool, origTitle, artistCandidates, durationSeconds, requestedModifiers)
                    if (match != null) {
                        if (match.syncedLyrics != null && hasUsableSyncedLines(match.syncedLyrics)) return match
                        if (plainFallback == null && isUsablePlainLyrics(match.plainLyrics)) plainFallback = match
                    }
                }
            } catch (e: Exception) {
                Log.w("LyricsRepo", "LRCLIB generic search failed for $q: ${e.message}")
            }
        }

        val finalResult = selectBestMatch(lrclibPool, origTitle, artistCandidates, durationSeconds, requestedModifiers)
            ?: plainFallback
        if (finalResult == null) {
            com.example.ecodot.util.EcoDotAppLogger.log(
                com.example.ecodot.util.LogCategory.LYRICS,
                "LyricsRepo",
                "No lyrics match found for \"$title\" by $artist",
                level = "W"
            )
        }
        return finalResult
    }

    private fun ttmlToLrc(ttml: String): String {
        val lines = mutableListOf<String>()
        val pRegex = Regex("<p [^>]*begin=\"([^\"]+)\"[^>]*>(.*?)</p>", RegexOption.DOT_MATCHES_ALL)
        val spanRegex = Regex("<span[^>]*begin=\"([^\"]+)\"[^>]*>(.*?)</span>", RegexOption.DOT_MATCHES_ALL)

        pRegex.findAll(ttml).forEach { match ->
            val timeStr = match.groupValues[1]
            val content = match.groupValues[2]

            val timestamp = parseTtmlTime(timeStr) ?: return@forEach
            val wordSpans = spanRegex.findAll(content).toList()
            if (wordSpans.isNotEmpty()) {
                val wordSb = StringBuilder()
                for (ws in wordSpans) {
                    val wTime = parseTtmlTime(ws.groupValues[1])?.replace("[", "<")?.replace("]", ">")
                    val wText = decodeHtmlEntities(ws.groupValues[2].replace(Regex("<[^>]*>"), "")).trim()
                    if (wText.isNotEmpty()) {
                        if (wordSb.isNotEmpty()) wordSb.append(' ')
                        if (wTime != null) wordSb.append(wTime)
                        wordSb.append(wText)
                    }
                }
                val finalLine = wordSb.toString().trim()
                if (finalLine.isNotEmpty()) {
                    lines.add("$timestamp $finalLine")
                    return@forEach
                }
            }

            val text = decodeHtmlEntities(content.replace(Regex("<[^>]*>"), "")).trim()
            if (text.isNotEmpty()) {
                lines.add("$timestamp $text")
            }
        }
        return lines.joinToString("\n")
    }

    private fun decodeHtmlEntities(raw: String): String = raw
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")

    private fun parseTtmlTime(timeStr: String): String? {
        // Formats: "0:00:05.10", "00:05.10", "05.10", "5.1"
        return try {
            val parts = timeStr.split(":", ".")
            when (parts.size) {
                4 -> { // h:mm:ss.ms
                    val h = parts[0].toIntOrNull() ?: 0
                    val m = parts[1].toIntOrNull() ?: 0
                    val s = parts[2].toIntOrNull() ?: 0
                    val ms = parts[3].take(2).padEnd(2, '0')
                    String.format("[%02d:%02d.%s]", h * 60 + m, s, ms)
                }
                3 -> { // mm:ss.ms
                    val m = parts[0].toIntOrNull() ?: 0
                    val s = parts[1].toIntOrNull() ?: 0
                    val ms = parts[2].take(2).padEnd(2, '0')
                    String.format("[%02d:%02d.%s]", m, s, ms)
                }
                2 -> { // ss.ms
                    val s = parts[0].toIntOrNull() ?: 0
                    val ms = parts[1].take(2).padEnd(2, '0')
                    String.format("[%00:02d.%s]", s, ms)
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun cleanTitle(title: String): String {
        var s = title
        // Remove feat/ft details
        s = s.replace(Regex("\\s*[\\(\\[](feat\\.|ft\\.|cùng với|con|mukana|com|avec|合作音乐人:?|with)\\s+[^\\)\\]]+[\\)\\]]", RegexOption.IGNORE_CASE), "")
        
        // Remove common parentheticals like (Official Video), [Music Video], etc.
        val noiseWords = listOf("official", "video", "audio", "lyric", "lyrics", "hd", "4k", "remaster", "explicit", "high quality", "hq", "sped up", "slowed", "reverb", "tiktok", "remix", "cover", "visualizer", "live", "clip", "prod", "mono", "stereo", "version")
        val parentheticalRegex = Regex("[\\(\\[]([^\\)\\]]+)[\\)\\]]")
        s = parentheticalRegex.replace(s) { matchResult ->
            val innerText = matchResult.groupValues[1].lowercase()
            if (noiseWords.any { innerText.contains(it) }) "" else matchResult.value
        }
        
        // Remove trailing " - Official Video", etc.
        s = s.replace(Regex("\\s*-\\s*(official|video|audio|lyric|lyrics|hd|4k|music video|official video|remastered|remaster|explicit|high quality|clip|version)\\s*$", RegexOption.IGNORE_CASE), "")
        
        // Replace punctuation
        s = s.replace("\"", "").replace("'", "’")
        s = s.replace(Regex("\\s+"), " ").trim()
        return s
    }

    private fun cleanArtist(artist: String): String {
        var s = artist
        s = s.replace(Regex("VEVO$", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("Topic$", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("Official$", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("\\s*[\\(\\[](feat\\.|ft\\.|with)[\\)\\]]", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("\\s+"), " ").trim()
        return s
    }

    companion object {
        private val LRC_TIME_REGEX = Regex("\\[(\\d+):(\\d{2})(?:[.:](\\d{2,3}))?\\]")
        private val ENHANCED_WORD_TIME_REGEX = Regex("<(\\d+):(\\d{2})(?:[.:](\\d{2,3}))?>")
        private val LRC_METADATA_REGEX = Regex("^\\[[a-zA-Z]{1,10}:.*\\]$")
        private val PIPE_SPLIT_REGEX = Regex("\\s*\\|\\s*")
        private val DASH_SPLIT_REGEX = Regex("\\s+[-—–]\\s+")

        private val KNOWN_LABEL_CHANNELS = setOf(
            "t-series", "tseries", "sony music india", "sony music", "sonymusicindiavevo",
            "zee music company", "zeemusiccompany", "saregama music", "saregama",
            "tips official", "tips music", "yrf", "yash raj films", "junglee music",
            "speed records", "white hill music", "desi music factory", "times music",
            "shemaroo", "shemaroo filmy gaane", "venus", "eros now", "eros now music",
            "vyrl originals", "vyrloriginals", "coke studio", "colors tv",
            "various artists", "unknown", "unknown artist", "youtube", "music"
        )

        private val MIX_MODIFIERS = listOf(
            "remix", "slowed", "reverb", "lofi", "lo-fi", "instrumental",
            "karaoke", "sped up", "nightcore", "cover", "acapella", "8d",
            "unplugged", "mashup", "reprise", "acoustic", "live"
        )

        data class ParsedTrackQuery(
            val primaryTitle: String,
            val titleCandidates: List<String>,
            val primaryArtist: String,
            val artistCandidates: List<String>,
            val isLabelChannel: Boolean
        )

        internal fun isKnownLabelChannel(rawArtist: String): Boolean {
            val cleaned = rawArtist.trim().lowercase()
                .replace(Regex("\\s*-\\s*topic$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.isEmpty()) return true
            if (cleaned in KNOWN_LABEL_CHANNELS) return true
            return cleaned.endsWith("vevo") ||
                cleaned.endsWith(" records") ||
                cleaned.endsWith(" entertainment") ||
                cleaned.endsWith(" music company")
        }

        internal fun cleanSongTitle(rawTitle: String): String {
            var s = rawTitle
            // Remove pipe-separated YouTube Music Video credits if title is at start
            if (s.contains('|')) {
                val pipeParts = s.split(PIPE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
                if (pipeParts.size >= 2) {
                    val candidateFirst = pipeParts.first()
                    if (!isKnownLabelChannel(candidateFirst) && candidateFirst.length >= 2) {
                        s = candidateFirst
                    }
                }
            }
            // Strip inline "feat. X" / "ft. X" outside brackets
            s = s.replace(Regex("\\s+(?:feat\\.|ft\\.|featuring)\\s+[^\\-\\|\\(\\[]+", RegexOption.IGNORE_CASE), "")
            // Strip parenthetical featuring details
            s = s.replace(Regex("\\s*[\\(\\[](feat\\.|ft\\.|cùng với|con|mukana|com|avec|合作音乐人:?|with|from)\\s+[^\\)\\]]+[\\)\\]]", RegexOption.IGNORE_CASE), "")
            val noiseWords = listOf(
                "official", "video", "audio", "lyric", "lyrics", "lyrical", "hd", "4k", "8k",
                "remaster", "remastered", "explicit", "high quality", "hq", "sped up",
                "slowed", "reverb", "lofi", "lo-fi", "tiktok", "remix", "cover", "visualizer",
                "live", "clip", "prod", "mono", "stereo", "version", "full song", "full video",
                "jukebox", "status", "motion poster", "teaser", "promo", "title track", "from"
            )
            val parentheticalRegex = Regex("[\\(\\[【《]([^\\)\\]】》]+)[\\)\\]】》]")
            s = parentheticalRegex.replace(s) { matchResult ->
                val inner = matchResult.groupValues[1].lowercase()
                if (noiseWords.any { inner.contains(it) }) "" else matchResult.value
            }
            s = s.replace(
                Regex("\\s*[-—–:]\\s*(?:official.*|music\\s+video.*|video\\s+song.*|full\\s+(?:song|video).*|lyrical.*|audio.*|lyrics.*|hd|4k|remastered.*|version.*)\\s*$", RegexOption.IGNORE_CASE),
                ""
            )
            s = s.replace("\"", "").replace("'", "’")
            return s.replace(Regex("\\s+"), " ").trim()
        }

        internal fun cleanSongArtist(rawArtist: String): String {
            var s = rawArtist
            s = s.replace(Regex("VEVO$", RegexOption.IGNORE_CASE), "")
            s = s.replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            s = s.replace(Regex("\\bOfficial\\b$", RegexOption.IGNORE_CASE), "")
            s = s.replace(Regex("\\s*[\\(\\[](feat\\.|ft\\.|with)[\\)\\]]", RegexOption.IGNORE_CASE), "")
            return s.replace(Regex("\\s+"), " ").trim()
        }

        internal fun extractCleanTitleAndArtists(rawTitle: String, rawArtist: String): ParsedTrackQuery {
            val isLabel = isKnownLabelChannel(rawArtist)
            val cleanedPrimaryArtist = if (isLabel) "" else cleanSongArtist(rawArtist)
            val artistCandidates = LinkedHashSet<String>()

            if (cleanedPrimaryArtist.isNotEmpty()) {
                artistCandidates.add(cleanedPrimaryArtist)
                cleanedPrimaryArtist.split(Regex(",|&|/|\\bx\\b|\\bfeat\\.?\\b|\\bft\\.?\\b", RegexOption.IGNORE_CASE))
                    .map { it.trim() }
                    .filter { it.length >= 2 && !isKnownLabelChannel(it) }
                    .forEach { artistCandidates.add(it) }
            }

            // Extract featured artist names from title "(feat. Beyoncé)"
            val featRegex = Regex("(?:feat\\.|ft\\.|featuring)\\s+([^\\)\\]\\-\\|]+)", RegexOption.IGNORE_CASE)
            featRegex.findAll(rawTitle).forEach { m ->
                m.groupValues[1].split(Regex(",|&|/")).map { cleanSongArtist(it) }
                    .filter { it.length >= 2 && !isKnownLabelChannel(it) }
                    .forEach { artistCandidates.add(it) }
            }

            val titleCandidates = LinkedHashSet<String>()
            val cleanedOrigTitle = cleanSongTitle(rawTitle)
            if (cleanedOrigTitle.isNotEmpty()) titleCandidates.add(cleanedOrigTitle)

            // Parse pipe-separated YouTube Video credits (Movie / Cast / Singers / Composers)
            if (rawTitle.contains('|')) {
                val pipeParts = rawTitle.split(PIPE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
                if (pipeParts.size >= 2) {
                    pipeParts.drop(1).forEach { part ->
                        val pClean = cleanSongArtist(part)
                        if (pClean.length in 2..40 && !isKnownLabelChannel(pClean) &&
                            !pClean.contains("full", true) && !pClean.contains("official", true)
                        ) {
                            artistCandidates.add(pClean)
                        }
                    }
                }
            }

            // Parse "Artist - Track" or "Track - Movie" dash format
            val mainBeforePipe = rawTitle.split(PIPE_SPLIT_REGEX).firstOrNull().orEmpty()
            if (mainBeforePipe.contains(DASH_SPLIT_REGEX)) {
                val parts = mainBeforePipe.split(DASH_SPLIT_REGEX)
                if (parts.size >= 2) {
                    val leftClean = cleanSongTitle(parts[0])
                    val rightClean = cleanSongTitle(parts.drop(1).joinToString(" - "))
                    if (cleanedPrimaryArtist.isNotEmpty()) {
                        val normChannel = normalizeForMatch(cleanedPrimaryArtist)
                        val normLeft = normalizeForMatch(parts[0])
                        val normRight = normalizeForMatch(parts.drop(1).joinToString(" "))
                        if (normChannel.isNotEmpty() && (normChannel.contains(normLeft) || normLeft.contains(normChannel))) {
                            if (rightClean.isNotEmpty()) titleCandidates.add(rightClean)
                        } else if (normChannel.isNotEmpty() && (normChannel.contains(normRight) || normRight.contains(normChannel))) {
                            if (leftClean.isNotEmpty()) titleCandidates.add(leftClean)
                        } else {
                            if (rightClean.isNotEmpty()) titleCandidates.add(rightClean)
                            if (leftClean.isNotEmpty()) titleCandidates.add(leftClean)
                            cleanSongArtist(parts[0]).takeIf { it.length >= 2 && !isKnownLabelChannel(it) }?.let {
                                artistCandidates.add(it)
                            }
                        }
                    } else {
                        // Label channel: first segment or second segment can be artist or song
                        if (rightClean.isNotEmpty()) titleCandidates.add(rightClean)
                        if (leftClean.isNotEmpty()) titleCandidates.add(leftClean)
                        cleanSongArtist(parts[0]).takeIf { it.length >= 2 && !isKnownLabelChannel(it) }?.let {
                            artistCandidates.add(it)
                        }
                    }
                }
            }

            val finalTitle = titleCandidates.firstOrNull().orEmpty().ifEmpty { rawTitle.trim() }
            return ParsedTrackQuery(
                primaryTitle = finalTitle,
                titleCandidates = titleCandidates.toList().ifEmpty { listOf(finalTitle) },
                primaryArtist = cleanedPrimaryArtist,
                artistCandidates = artistCandidates.toList(),
                isLabelChannel = isLabel
            )
        }

        internal fun extractModifiers(text: String): Set<String> {
            val lower = text.lowercase()
            return MIX_MODIFIERS.filter { mod ->
                Regex("\\b${Regex.escape(mod)}\\b").containsMatchIn(lower)
            }.toSet()
        }

        internal fun normalizeForMatch(raw: String): String {
            val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFKD)
                .replace(Regex("\\p{M}"), "")
            return decomposed.lowercase()
                .replace("&", " and ")
                .replace("’", "'")
                .replace("'", "")
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        private fun normalizedLevenshteinSim(a: String, b: String): Double {
            if (a == b) return 1.0
            val maxLen = max(a.length, b.length)
            if (maxLen == 0) return 1.0
            val m = a.length
            val n = b.length
            var prev = IntArray(n + 1) { it }
            var curr = IntArray(n + 1)
            for (i in 1..m) {
                curr[0] = i
                for (j in 1..n) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
                }
                val tmp = prev
                prev = curr
                curr = tmp
            }
            return (1.0 - (prev[n].toDouble() / maxLen.toDouble())).coerceIn(0.0, 1.0)
        }

        internal fun computeTitleSimilarity(queryTitle: String, candidateTitle: String): Double {
            val qNorm = normalizeForMatch(cleanSongTitle(queryTitle))
            val cNorm = normalizeForMatch(cleanSongTitle(candidateTitle))
            if (qNorm.isEmpty() || cNorm.isEmpty()) return 0.0
            if (qNorm == cNorm) return 1.0

            val qTokens = qNorm.split(' ').filter { it.isNotEmpty() }
            val cTokens = cNorm.split(' ').filter { it.isNotEmpty() }
            if (qTokens.isEmpty() || cTokens.isEmpty()) return 0.0

            val allQInC = qTokens.all { it in cTokens }
            val allCInQ = cTokens.all { it in qTokens }
            if ((allQInC && cTokens.size <= qTokens.size + 3) || (allCInQ && qTokens.size <= cTokens.size + 3)) {
                return 0.88
            }

            val qSet = qTokens.toSet()
            val cSet = cTokens.toSet()
            val jaccard = qSet.intersect(cSet).size.toDouble() / qSet.union(cSet).size.toDouble()
            val editSim = normalizedLevenshteinSim(qNorm, cNorm)
            return (jaccard * 0.65 + editSim * 0.35).coerceIn(0.0, 1.0)
        }

        internal fun computeArtistSimilarity(artistCandidates: List<String>, candidateArtistRaw: String?): Double {
            if (artistCandidates.isEmpty() || candidateArtistRaw.isNullOrBlank()) return 0.0
            val cNorm = normalizeForMatch(cleanSongArtist(candidateArtistRaw))
            if (cNorm.isEmpty()) return 0.0
            val cTokens = cNorm.split(' ').filter { it.length >= 2 }.toSet()

            var best = 0.0
            for (qArtist in artistCandidates) {
                val qNorm = normalizeForMatch(qArtist)
                if (qNorm.isEmpty()) continue
                if (qNorm == cNorm || cNorm.contains(qNorm) || qNorm.contains(cNorm)) {
                    return 1.0
                }
                val qTokens = qNorm.split(' ').filter { it.length >= 2 }.toSet()
                if (qTokens.isNotEmpty() && cTokens.isNotEmpty()) {
                    val overlap = qTokens.intersect(cTokens).size.toDouble() / min(qTokens.size, cTokens.size).toDouble()
                    if (overlap > best) best = overlap
                }
                val editSim = normalizedLevenshteinSim(qNorm, cNorm)
                if (editSim > best) best = editSim * 0.9
            }
            return best
        }

        internal fun hasUsableSyncedLines(syncedLyrics: String?): Boolean {
            if (syncedLyrics.isNullOrBlank()) return false
            val lines = parseLrcLines(syncedLyrics).filter { it.text.isNotBlank() }
            if (lines.size < 2) return false
            val firstLower = lines.first().text.lowercase()
            if (lines.size <= 3 && (firstLower.contains("instrumental") || firstLower.contains("lyrics not available"))) {
                return false
            }
            return true
        }

        internal fun isUsablePlainLyrics(plain: String?): Boolean {
            if (plain.isNullOrBlank()) return false
            val trimmed = plain.trim()
            if (trimmed.length < 18) return false
            val lower = trimmed.lowercase()
            return !lower.startsWith("instrumental") && !lower.contains("lyrics not available")
        }

        /**
         * Scores and validates LRCLIB candidates using cleaned title match, non-label artist match,
         * remix/instrumental parity, and video-tolerant duration match so unrelated songs are rejected.
         */
        internal fun selectBestMatch(
            results: List<LrcLibResponse>?,
            queryTitle: String,
            artistCandidates: List<String>,
            durSec: Int,
            requestedModifiers: Set<String> = emptySet()
        ): LrcLibResponse? {
            if (results.isNullOrEmpty()) return null
            val qWords = normalizeForMatch(queryTitle).split(' ').filter { it.isNotEmpty() }

            var bestCandidate: LrcLibResponse? = null
            var bestScore = Double.NEGATIVE_INFINITY

            for (cand in results.distinctBy { Triple(it.id, it.trackName, it.artistName) }) {
                val hasSynced = hasUsableSyncedLines(cand.syncedLyrics)
                val hasPlain = isUsablePlainLyrics(cand.plainLyrics)
                if (!hasSynced && !hasPlain) continue

                if (cand.instrumental == true && "instrumental" !in requestedModifiers) continue
                val candTrackName = cand.trackName.orEmpty()
                val candMods = extractModifiers("$candTrackName ${cand.albumName.orEmpty()}")
                val extraMods = candMods - requestedModifiers
                if ("karaoke" in extraMods || "instrumental" in extraMods || "8d" in extraMods || "mashup" in extraMods) {
                    continue
                }

                val titleSim = computeTitleSimilarity(queryTitle, candTrackName)
                val minTitleSim = if (qWords.size <= 2) 0.72 else 0.54
                if (titleSim < minTitleSim) continue

                val candDur = cand.duration?.toInt() ?: 0
                val durDiff = if (durSec > 0 && candDur > 0) abs(candDur - durSec) else -1
                if (durDiff > 90) continue

                val artistSim = computeArtistSimilarity(artistCandidates, cand.artistName)
                // If we know a real singer/artist and title is short/ambiguous, guard against same-name wrong-artist tracks
                if (artistCandidates.isNotEmpty()) {
                    val artistMatches = artistSim >= 0.38
                    if (!artistMatches && qWords.size <= 2) {
                        val strictDurationConfirm = durDiff in 0..4 && titleSim >= 0.90
                        if (!strictDurationConfirm) continue
                    } else if (!artistMatches && titleSim < 0.85 && !(durDiff in 0..8)) {
                        continue
                    }
                }

                var score = titleSim * 1.15
                score += artistSim * 0.65
                if (hasSynced) score += 0.16 else score += 0.02
                if (durDiff >= 0) {
                    score += when {
                        durDiff <= 4 -> 0.30
                        durDiff <= 15 -> 0.20
                        durDiff <= 45 -> 0.08 // tolerates music video intros/outros when title+artist match
                        durDiff <= 65 -> 0.0
                        else -> -0.20
                    }
                }
                if (extraMods.isNotEmpty()) {
                    score -= 0.45
                }

                if (score >= 0.58 && score > bestScore) {
                    bestScore = score
                    bestCandidate = cand
                }
            }

            return bestCandidate
        }

        private fun parseTimeComponentsMs(minStr: String, secStr: String, fracStr: String): Long {
            val min = minStr.toLongOrNull() ?: 0L
            val sec = secStr.toLongOrNull() ?: 0L
            val ms = when (fracStr.length) {
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10
                3 -> fracStr.toLongOrNull() ?: 0L
                else -> 0L
            }
            return (min * 60 + sec) * 1000 + ms
        }

        private fun parseEnhancedWordSegments(
            rawBody: String,
            lineStartMs: Long
        ): Pair<String, List<com.example.ecodot.ui.viewmodel.LyricWord>> {
            val wordMatches = ENHANCED_WORD_TIME_REGEX.findAll(rawBody).toList()
            if (wordMatches.isEmpty()) return rawBody to emptyList()

            val cleanBuilder = StringBuilder()
            val rawWords = mutableListOf<Triple<Long, String, Pair<Int, Int>>>()
            for (idx in wordMatches.indices) {
                val m = wordMatches[idx]
                val wTime = parseTimeComponentsMs(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                    .coerceAtLeast(lineStartMs)
                val segStart = m.range.last + 1
                val segEnd = if (idx + 1 < wordMatches.size) wordMatches[idx + 1].range.first else rawBody.length
                val chunk = rawBody.substring(segStart, segEnd)
                if (chunk.isNotEmpty()) {
                    val startChar = cleanBuilder.length
                    cleanBuilder.append(chunk)
                    val endChar = cleanBuilder.length
                    rawWords.add(Triple(wTime, chunk, startChar to endChar))
                }
            }
            val cleanText = cleanBuilder.toString().trim()
            if (rawWords.isEmpty()) return cleanText to emptyList()
            val words = rawWords.mapIndexed { idx, (startMs, wText, range) ->
                val endMs = if (idx + 1 < rawWords.size) {
                    rawWords[idx + 1].first.coerceAtLeast(startMs + 60L)
                } else {
                    startMs + (wText.trim().length * 75L).coerceIn(220L, 950L)
                }
                com.example.ecodot.ui.viewmodel.LyricWord(
                    startMs = startMs,
                    endMs = endMs,
                    text = wText,
                    startChar = range.first.coerceAtMost(cleanText.length),
                    endChar = range.second.coerceAtMost(cleanText.length)
                )
            }
            return cleanText to words
        }

        /**
         * Shared LRC parser used by UI, background session notifications, and lockscreen lyrics.
         * Skips metadata tags (`[ti:...]`), extracts Enhanced LRC word timings when present,
         * and collapses accidental identical overlapping echoes (`<= 250ms`).
         */
        fun parseLrcLines(lrcContent: String): List<com.example.ecodot.ui.viewmodel.LyricLine> {
            val rawLines = mutableListOf<com.example.ecodot.ui.viewmodel.LyricLine>()
            lrcContent.lines().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) return@forEach
                val matches = LRC_TIME_REGEX.findAll(trimmed).toList()
                if (matches.isEmpty()) {
                    return@forEach
                }
                if (LRC_METADATA_REGEX.matches(trimmed)) return@forEach
                val lastMatch = matches.last()
                val rawBody = trimmed.substring(lastMatch.range.last + 1).trim()
                matches.forEach { match ->
                    val timeMs = parseTimeComponentsMs(match.groupValues[1], match.groupValues[2], match.groupValues[3])
                    val (cleanText, words) = parseEnhancedWordSegments(rawBody, timeMs)
                    rawLines.add(com.example.ecodot.ui.viewmodel.LyricLine(timeMs, cleanText, words))
                }
            }
            val sorted = rawLines.sortedBy { it.timeMs }
            val cleaned = ArrayList<com.example.ecodot.ui.viewmodel.LyricLine>(sorted.size)
            for (line in sorted) {
                val prev = cleaned.lastOrNull()
                val sameTextAsPrev = prev != null &&
                    line.text.isNotEmpty() &&
                    prev.text.equals(line.text, ignoreCase = true)
                val nearIdenticalTime = prev != null && kotlin.math.abs(line.timeMs - prev.timeMs) <= 250L
                val consecutiveBlank = prev != null && prev.text.isEmpty() && line.text.isEmpty()
                if ((sameTextAsPrev && nearIdenticalTime) || consecutiveBlank) {
                    continue
                }
                cleaned.add(line)
            }
            return cleaned
        }
    }
}

