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
import java.util.concurrent.TimeUnit

/**
 * Selectable lyrics providers inspired by SimpMusic, defaulting to [AUTO] which prioritizes
 * word- & syllable-synced Apple Music / Spotify-quality matches and prevents truncated lyrics.
 */
enum class LyricsProvider(
    val label: String,
    val subtitle: String,
    val badgeLabel: String
) {
    AUTO(
        label = "Auto (Best Sync)",
        subtitle = "Word-by-word Apple & Spotify style first, picks the fullest synced lyrics",
        badgeLabel = "Auto"
    ),
    LYRICS_PLUS(
        label = "LyricsPlus (Apple · Spotify)",
        subtitle = "Syllable & word-synced JSON across Apple Music, Spotify & Musixmatch",
        badgeLabel = "LyricsPlus"
    ),
    BETTER_LYRICS(
        label = "BetterLyrics (Apple TTML)",
        subtitle = "Apple Music word-timed TTML with rich chorus & vocal timing",
        badgeLabel = "BetterLyrics"
    ),
    LRCLIB(
        label = "LRCLIB (Spotify Sync)",
        subtitle = "Open Spotify-matched database great for Bollywood, indie & rap",
        badgeLabel = "LRCLIB"
    ),
    KUGOU(
        label = "KuGou",
        subtitle = "Global synced LRC source strong on Hindi, Asian & pop tracks",
        badgeLabel = "KuGou"
    );

    companion object {
        fun fromStored(raw: String?): LyricsProvider =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

@JsonClass(generateAdapter = true)
data class LrcLibResponse(
    @Json(name = "id") val id: Long?,
    @Json(name = "trackName") val trackName: String?,
    @Json(name = "artistName") val artistName: String?,
    @Json(name = "albumName") val albumName: String?,
    @Json(name = "duration") val duration: Double?,
    @Json(name = "instrumental") val instrumental: Boolean?,
    @Json(name = "plainLyrics") val plainLyrics: String?,
    @Json(name = "syncedLyrics") val syncedLyrics: String?,
    @Transient val providerName: String? = null,
    @Transient val isWordSynced: Boolean = false
)

@JsonClass(generateAdapter = true)
data class LyricsPlusSyllable(
    @Json(name = "time") val time: Long? = null,
    @Json(name = "duration") val duration: Long? = null,
    @Json(name = "text") val text: String? = null
)

@JsonClass(generateAdapter = true)
data class LyricsPlusLine(
    @Json(name = "time") val time: Long? = null,
    @Json(name = "duration") val duration: Long? = null,
    @Json(name = "text") val text: String? = null,
    @Json(name = "syllabus") val syllabus: List<LyricsPlusSyllable>? = null
)

@JsonClass(generateAdapter = true)
data class LyricsPlusMetadata(
    @Json(name = "source") val source: String? = null,
    @Json(name = "title") val title: String? = null,
    @Json(name = "artist") val artist: String? = null
)

@JsonClass(generateAdapter = true)
data class LyricsPlusResponse(
    @Json(name = "type") val type: String? = null,
    @Json(name = "metadata") val metadata: LyricsPlusMetadata? = null,
    @Json(name = "lyrics") val lyrics: List<LyricsPlusLine>? = null
)

@JsonClass(generateAdapter = true)
data class BetterLyricsResponse(
    @Json(name = "ttml") val ttml: String?,
    @Json(name = "score") val score: Int?
)

@JsonClass(generateAdapter = true)
data class KuGouSongItem(
    @Json(name = "hash") val hash: String? = null,
    @Json(name = "songname") val songName: String? = null,
    @Json(name = "singername") val singerName: String? = null,
    @Json(name = "duration") val duration: Int? = null
)

@JsonClass(generateAdapter = true)
data class KuGouSongData(
    @Json(name = "info") val info: List<KuGouSongItem>? = null
)

@JsonClass(generateAdapter = true)
data class KuGouSongSearchResponse(
    @Json(name = "data") val data: KuGouSongData? = null
)

@JsonClass(generateAdapter = true)
data class KuGouLyricCandidate(
    @Json(name = "id") val id: String? = null,
    @Json(name = "accesskey") val accesskey: String? = null,
    @Json(name = "song") val song: String? = null,
    @Json(name = "singer") val singer: String? = null,
    @Json(name = "duration") val duration: Long? = null
)

@JsonClass(generateAdapter = true)
data class KuGouLyricSearchResponse(
    @Json(name = "candidates") val candidates: List<KuGouLyricCandidate>? = null
)

@JsonClass(generateAdapter = true)
data class KuGouLyricDownloadResponse(
    @Json(name = "content") val content: String? = null
)

interface LyricsPlusService {
    @GET("v2/lyrics/get")
    suspend fun getLyrics(
        @Query("title") title: String,
        @Query("artist") artist: String,
        @Query("duration") duration: Int? = null
    ): Response<LyricsPlusResponse>
}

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
        @Query("s") title: String,
        @Query("d") duration: Int? = null
    ): Response<BetterLyricsResponse>
}

interface KuGouSearchService {
    @GET("api/v3/search/song")
    suspend fun searchSong(
        @Query("format") format: String = "json",
        @Query("keyword") keyword: String,
        @Query("page") page: Int = 1,
        @Query("pagesize") pageSize: Int = 5
    ): Response<KuGouSongSearchResponse>
}

interface KuGouLyricsService {
    @GET("search")
    suspend fun searchLyrics(
        @Query("ver") ver: Int = 1,
        @Query("man") man: String = "yes",
        @Query("client") client: String = "pc",
        @Query("keyword") keyword: String,
        @Query("duration") durationMs: Long,
        @Query("hash") hash: String
    ): Response<KuGouLyricSearchResponse>

    @GET("download")
    suspend fun downloadLyrics(
        @Query("ver") ver: Int = 1,
        @Query("client") client: String = "pc",
        @Query("id") id: String,
        @Query("accesskey") accesskey: String,
        @Query("fmt") fmt: String = "lrc",
        @Query("charset") charset: String = "utf8"
    ): Response<KuGouLyricDownloadResponse>
}

class LyricsRepository {
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "EcoDot/1.32 (https://github.com/Debug01-dEoW/EcoDot-MusicApp; deep082008.patel@gmail.com)")
                .build()
            chain.proceed(request)
        }
        .build()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val lyricsPlusService = Retrofit.Builder()
        .baseUrl("https://lyricsplus.binimum.org/")
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .client(okHttpClient)
        .build()
        .create(LyricsPlusService::class.java)

    private val lrcLibService = Retrofit.Builder()
        .baseUrl("https://lrclib.net/api/")
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .client(okHttpClient)
        .build()
        .create(LrcLibService::class.java)

    private val betterLyricsService = Retrofit.Builder()
        .baseUrl("https://lyrics-api.boidu.dev/")
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .client(okHttpClient)
        .build()
        .create(BetterLyricsService::class.java)

    private val kuGouSearchService = Retrofit.Builder()
        .baseUrl("https://mobileservice.kugou.com/")
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .client(okHttpClient)
        .build()
        .create(KuGouSearchService::class.java)

    private val kuGouLyricsService = Retrofit.Builder()
        .baseUrl("https://lyrics.kugou.com/")
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .client(okHttpClient)
        .build()
        .create(KuGouLyricsService::class.java)

    suspend fun fetchLyrics(
        videoId: String?,
        artist: String,
        title: String,
        duration: Long,
        preferredProvider: LyricsProvider = LyricsProvider.AUTO
    ): LrcLibResponse? {
        val parsedQuery = extractCleanTitleAndArtists(title, artist)
        val durationSeconds = (duration / 1000L).toInt().coerceAtLeast(0)
        val requestedModifiers = extractModifiers(title)
        val providerOrder = resolveProviderOrder(preferredProvider)

        var bestSynced: LrcLibResponse? = null
        var bestSyncedScore = Int.MIN_VALUE
        var plainFallback: LrcLibResponse? = null

        for (provider in providerOrder) {
            val result = when (provider) {
                LyricsProvider.AUTO -> null
                LyricsProvider.LYRICS_PLUS -> fetchFromLyricsPlus(parsedQuery, durationSeconds)
                LyricsProvider.BETTER_LYRICS -> fetchFromBetterLyrics(parsedQuery, durationSeconds)
                LyricsProvider.LRCLIB -> fetchFromLrcLib(parsedQuery, durationSeconds, requestedModifiers)
                LyricsProvider.KUGOU -> fetchFromKuGou(parsedQuery, durationSeconds)
            } ?: continue

            val hasSynced = hasUsableSyncedLines(result.syncedLyrics)
            if (hasSynced) {
                val complete = isLikelyCompleteSyncedLyrics(result.syncedLyrics, durationSeconds)
                // Respect explicit user choice immediately once usable synced lyrics are returned.
                if (preferredProvider != LyricsProvider.AUTO && provider == preferredProvider) {
                    logProviderMatch(provider, result, title, durationSeconds)
                    return result
                }
                // In Auto mode, return immediately on complete word-synced Apple/Spotify-quality lyrics.
                if (result.isWordSynced && complete) {
                    logProviderMatch(provider, result, title, durationSeconds)
                    return result
                }
                val score = scoreSyncedCompleteness(result, durationSeconds)
                if (score > bestSyncedScore) {
                    bestSyncedScore = score
                    bestSynced = result
                }
                // If user picked a fallback provider after their preferred one missed, or we have a complete match
                // on a high-priority fallback and no word-synced provider remains ahead, return cleanly.
                if (preferredProvider != LyricsProvider.AUTO && complete) {
                    logProviderMatch(provider, result, title, durationSeconds)
                    return result
                }
            } else if (plainFallback == null && isUsablePlainLyrics(result.plainLyrics)) {
                plainFallback = result
            }
        }

        val chosen = bestSynced ?: plainFallback
        if (chosen != null) {
            com.example.ecodot.util.EcoDotAppLogger.log(
                com.example.ecodot.util.LogCategory.LYRICS,
                "LyricsRepo",
                "Resolved \"$title\" via ${chosen.providerName ?: "Unknown"} (wordSync=${chosen.isWordSynced}, lines=${chosen.syncedLyrics?.let { parseLrcLines(it).size } ?: 0})"
            )
        } else {
            com.example.ecodot.util.EcoDotAppLogger.log(
                com.example.ecodot.util.LogCategory.LYRICS,
                "LyricsRepo",
                "No lyrics match found for \"$title\" by $artist (mode=${preferredProvider.name})",
                level = "W"
            )
        }
        return chosen
    }

    private fun logProviderMatch(
        provider: LyricsProvider,
        result: LrcLibResponse,
        title: String,
        durationSeconds: Int
    ) {
        val count = result.syncedLyrics?.let { parseLrcLines(it).size } ?: 0
        com.example.ecodot.util.EcoDotAppLogger.log(
            com.example.ecodot.util.LogCategory.LYRICS,
            "LyricsRepo",
            "Resolved \"$title\" (${durationSeconds}s) via ${result.providerName ?: provider.badgeLabel} (wordSync=${result.isWordSynced}, lines=$count)"
        )
    }

    private suspend fun fetchFromLyricsPlus(
        parsedQuery: ParsedTrackQuery,
        durationSeconds: Int
    ): LrcLibResponse? {
        if (parsedQuery.primaryTitle.isEmpty()) return null
        val artists = parsedQuery.artistCandidates.ifEmpty { listOf("") }
        val durationParam = durationSeconds.takeIf { it > 0 }
        for (candTitle in parsedQuery.titleCandidates.take(2)) {
            for (candArtist in artists.take(2)) {
                try {
                    val response = lyricsPlusService.getLyrics(
                        title = candTitle,
                        artist = candArtist,
                        duration = durationParam
                    )
                    if (!response.isSuccessful) continue
                    val body = response.body() ?: continue
                    val converted = lyricsPlusToLrc(body) ?: continue
                    val (lrcText, wordSynced) = converted
                    if (!hasUsableSyncedLines(lrcText)) continue
                    val sourceTag = body.metadata?.source?.trim()?.takeIf { it.isNotEmpty() }
                    val label = when {
                        sourceTag.equals("Apple", ignoreCase = true) -> "LyricsPlus (Apple Music)"
                        sourceTag != null -> "LyricsPlus ($sourceTag)"
                        else -> "LyricsPlus"
                    }
                    return LrcLibResponse(
                        id = null,
                        trackName = body.metadata?.title ?: candTitle,
                        artistName = body.metadata?.artist ?: candArtist,
                        albumName = null,
                        duration = durationSeconds.toDouble(),
                        instrumental = false,
                        plainLyrics = stripLrcTimestamps(lrcText),
                        syncedLyrics = lrcText,
                        providerName = label,
                        isWordSynced = wordSynced
                    )
                } catch (e: Exception) {
                    Log.w("LyricsRepo", "LyricsPlus failed for $candArtist - $candTitle: ${e.message}")
                }
            }
        }
        return null
    }

    private suspend fun fetchFromBetterLyrics(
        parsedQuery: ParsedTrackQuery,
        durationSeconds: Int
    ): LrcLibResponse? {
        if (parsedQuery.primaryTitle.isEmpty() || parsedQuery.artistCandidates.isEmpty()) return null
        val durationParam = durationSeconds.takeIf { it > 0 }
        for (candTitle in parsedQuery.titleCandidates.take(2)) {
            for (candArtist in parsedQuery.artistCandidates.take(2)) {
                try {
                    val response = betterLyricsService.getLyrics(
                        artist = candArtist,
                        title = candTitle,
                        duration = durationParam
                    )
                    if (!response.isSuccessful) continue
                    val ttml = response.body()?.ttml ?: continue
                    val synced = ttmlToLrc(ttml)
                    if (!hasUsableSyncedLines(synced)) continue
                    val isWord = ENHANCED_WORD_TIME_REGEX.containsMatchIn(synced)
                    return LrcLibResponse(
                        id = null,
                        trackName = candTitle,
                        artistName = candArtist,
                        albumName = null,
                        duration = durationSeconds.toDouble(),
                        instrumental = false,
                        plainLyrics = stripLrcTimestamps(synced),
                        syncedLyrics = synced,
                        providerName = "BetterLyrics (Apple TTML)",
                        isWordSynced = isWord
                    )
                } catch (e: Exception) {
                    Log.w("LyricsRepo", "BetterLyrics failed for $candArtist - $candTitle: ${e.message}")
                }
            }
        }
        return null
    }

    private suspend fun fetchFromLrcLib(
        parsedQuery: ParsedTrackQuery,
        durationSeconds: Int,
        requestedModifiers: Set<String>
    ): LrcLibResponse? {
        val origArtist = parsedQuery.primaryArtist
        val origTitle = parsedQuery.primaryTitle
        val artistCandidates = parsedQuery.artistCandidates
        val titleCandidates = parsedQuery.titleCandidates
        val lrclibPool = mutableListOf<LrcLibResponse>()
        var plainFallback: LrcLibResponse? = null

        fun tagLrcLib(item: LrcLibResponse): LrcLibResponse =
            item.copy(
                providerName = "LRCLIB",
                isWordSynced = item.syncedLyrics?.let { ENHANCED_WORD_TIME_REGEX.containsMatchIn(it) } == true
            )

        // 1. Direct exact endpoint with real duration when we have a non-label artist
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
                if (hasUsableSyncedLines(match.syncedLyrics)) return tagLrcLib(match)
                if (plainFallback == null && isUsablePlainLyrics(match.plainLyrics)) plainFallback = tagLrcLib(match)
            }
        }

        // 2. Fielded track_name + artist_name searches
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
            if (hasUsableSyncedLines(match.syncedLyrics)) return tagLrcLib(match)
            if (plainFallback == null && isUsablePlainLyrics(match.plainLyrics)) plainFallback = tagLrcLib(match)
        }

        // 3. Generic searches (using title + artist hints, or title-only when label channel / video)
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
                        if (hasUsableSyncedLines(match.syncedLyrics)) return tagLrcLib(match)
                        if (plainFallback == null && isUsablePlainLyrics(match.plainLyrics)) plainFallback = tagLrcLib(match)
                    }
                }
            } catch (e: Exception) {
                Log.w("LyricsRepo", "LRCLIB generic search failed for $q: ${e.message}")
            }
        }

        return selectBestMatch(lrclibPool, origTitle, artistCandidates, durationSeconds, requestedModifiers)?.let(::tagLrcLib)
            ?: plainFallback
    }

    private suspend fun fetchFromKuGou(
        parsedQuery: ParsedTrackQuery,
        durationSeconds: Int
    ): LrcLibResponse? {
        if (parsedQuery.primaryTitle.isEmpty()) return null
        val targetDurMs = durationSeconds * 1000L
        val artistHint = parsedQuery.artistCandidates.firstOrNull().orEmpty()
        val keyword = "$artistHint ${parsedQuery.primaryTitle}".trim()
        return try {
            val songResp = kuGouSearchService.searchSong(keyword = keyword)
            if (!songResp.isSuccessful) return null
            val songItems = songResp.body()?.data?.info.orEmpty()
            val bestSong = songItems
                .filter { !it.hash.isNullOrBlank() }
                .firstOrNull { item ->
                    val titleOk = computeTitleSimilarity(parsedQuery.primaryTitle, item.songName.orEmpty()) >= 0.60
                    val durOk = durationSeconds <= 0 || item.duration == null || item.duration <= 0 ||
                        abs(item.duration - durationSeconds) <= 25
                    titleOk && durOk
                } ?: return null

            val candDurMs = (bestSong.duration ?: durationSeconds).toLong() * 1000L
            val lyricSearchResp = kuGouLyricsService.searchLyrics(
                keyword = parsedQuery.primaryTitle,
                durationMs = if (candDurMs > 0L) candDurMs else targetDurMs,
                hash = bestSong.hash!!
            )
            if (!lyricSearchResp.isSuccessful) return null
            val candidate = lyricSearchResp.body()?.candidates.orEmpty()
                .filter { !it.id.isNullOrBlank() && !it.accesskey.isNullOrBlank() }
                .firstOrNull { c ->
                    val durOk = durationSeconds <= 0 || c.duration == null || c.duration <= 0L ||
                        abs(c.duration - candDurMs.coerceAtLeast(targetDurMs)) <= 20_000L
                    durOk
                } ?: lyricSearchResp.body()?.candidates?.firstOrNull {
                    !it.id.isNullOrBlank() && !it.accesskey.isNullOrBlank()
                } ?: return null

            val downloadResp = kuGouLyricsService.downloadLyrics(
                id = candidate.id!!,
                accesskey = candidate.accesskey!!
            )
            if (!downloadResp.isSuccessful) return null
            val b64 = downloadResp.body()?.content?.takeIf { it.isNotBlank() } ?: return null
            val decoded = String(android.util.Base64.decode(b64.replace("\n", "").trim(), android.util.Base64.DEFAULT), Charsets.UTF_8)
            val cleanedLrc = stripKuGouCreditLines(decoded)
            if (!hasUsableSyncedLines(cleanedLrc)) return null
            LrcLibResponse(
                id = null,
                trackName = bestSong.songName ?: parsedQuery.primaryTitle,
                artistName = bestSong.singerName ?: artistHint,
                albumName = null,
                duration = durationSeconds.toDouble(),
                instrumental = false,
                plainLyrics = stripLrcTimestamps(cleanedLrc),
                syncedLyrics = cleanedLrc,
                providerName = "KuGou",
                isWordSynced = ENHANCED_WORD_TIME_REGEX.containsMatchIn(cleanedLrc)
            )
        } catch (e: Exception) {
            Log.w("LyricsRepo", "KuGou failed for ${parsedQuery.primaryTitle}: ${e.message}")
            null
        }
    }

    private fun stripLrcTimestamps(lrc: String): String =
        lrc.replace(Regex("[\\[|<][^\\]|>]*[\\]|>]"), "")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")

    private fun stripKuGouCreditLines(lrc: String): String =
        lrc.lines().filterNot { raw ->
            val t = raw.replace(LRC_TIME_REGEX, "").trim().lowercase()
            t.startsWith("lyrics by") ||
                t.startsWith("composed by") ||
                t.startsWith("arranged by") ||
                t.startsWith("produced by") ||
                t.startsWith("mixed by") ||
                t.startsWith("mastered by")
        }.joinToString("\n")

    private fun ttmlToLrc(ttml: String): String = parseTtmlToLrc(ttml)

    private fun decodeHtmlEntities(raw: String): String = decodeTtmlEntities(raw)

    private fun parseTtmlTime(timeStr: String): String? = parseTtmlTimeTag(timeStr)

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

        private fun formatMsTag(timeMs: Long, open: Char = '[', close: Char = ']'): String {
            val safe = timeMs.coerceAtLeast(0L)
            val totalSec = safe / 1000L
            val min = totalSec / 60L
            val sec = totalSec % 60L
            val ms = safe % 1000L
            return String.format(java.util.Locale.US, "%c%02d:%02d.%03d%c", open, min, sec, ms, close)
        }

        internal fun resolveProviderOrder(preferred: LyricsProvider): List<LyricsProvider> = when (preferred) {
            LyricsProvider.AUTO -> listOf(
                LyricsProvider.LYRICS_PLUS,
                LyricsProvider.BETTER_LYRICS,
                LyricsProvider.LRCLIB,
                LyricsProvider.KUGOU
            )
            LyricsProvider.LYRICS_PLUS -> listOf(
                LyricsProvider.LYRICS_PLUS,
                LyricsProvider.BETTER_LYRICS,
                LyricsProvider.LRCLIB,
                LyricsProvider.KUGOU
            )
            LyricsProvider.BETTER_LYRICS -> listOf(
                LyricsProvider.BETTER_LYRICS,
                LyricsProvider.LYRICS_PLUS,
                LyricsProvider.LRCLIB,
                LyricsProvider.KUGOU
            )
            LyricsProvider.LRCLIB -> listOf(
                LyricsProvider.LRCLIB,
                LyricsProvider.LYRICS_PLUS,
                LyricsProvider.BETTER_LYRICS,
                LyricsProvider.KUGOU
            )
            LyricsProvider.KUGOU -> listOf(
                LyricsProvider.KUGOU,
                LyricsProvider.LYRICS_PLUS,
                LyricsProvider.LRCLIB,
                LyricsProvider.BETTER_LYRICS
            )
        }

        internal fun minimumCompleteLines(durationSeconds: Int): Int = when {
            durationSeconds >= 180 -> 14
            durationSeconds >= 120 -> 10
            durationSeconds >= 60 -> 6
            else -> 3
        }

        internal fun isLikelyCompleteSyncedLyrics(syncedLyrics: String?, durationSeconds: Int): Boolean {
            if (syncedLyrics.isNullOrBlank()) return false
            val lines = parseLrcLines(syncedLyrics).filter { it.text.isNotBlank() }
            if (lines.size < minimumCompleteLines(durationSeconds)) return false
            return true
        }

        internal fun scoreSyncedCompleteness(response: LrcLibResponse, durationSeconds: Int): Int {
            val count = response.syncedLyrics?.let { parseLrcLines(it).count { line -> line.text.isNotBlank() } } ?: 0
            val complete = isLikelyCompleteSyncedLyrics(response.syncedLyrics, durationSeconds)
            return when {
                response.isWordSynced && complete -> 2_000 + count
                complete -> 1_000 + count
                response.isWordSynced -> 400 + count * 5
                else -> count * 5
            }
        }

        internal fun lyricsPlusToLrc(response: LyricsPlusResponse): Pair<String, Boolean>? {
            val rawLines = response.lyrics.orEmpty()
            if (rawLines.isEmpty()) return null
            val outLines = ArrayList<Pair<Long, String>>(rawLines.size)
            var hasWordTiming = false

            for (line in rawLines) {
                val lineTime = line.time ?: continue
                val syllabus = line.syllabus.orEmpty().filter { it.text != null }
                if (syllabus.isNotEmpty()) {
                    val sb = StringBuilder()
                    var lastEndMs = lineTime
                    var wroteAny = false
                    for (syl in syllabus) {
                        val rawPiece = syl.text ?: continue
                        val piece = if (!wroteAny) rawPiece.trimStart() else rawPiece
                        if (piece.isEmpty()) continue
                        val sTime = (syl.time ?: lastEndMs).coerceAtLeast(lineTime)
                        sb.append(formatMsTag(sTime, '<', '>'))
                        sb.append(piece)
                        val dur = (syl.duration ?: 0L).coerceAtLeast(0L)
                        lastEndMs = sTime + dur
                        wroteAny = true
                    }
                    val rendered = sb.toString().trimEnd()
                    if (wroteAny && rendered.isNotEmpty()) {
                        val lineEndMs = line.duration?.let { lineTime + it } ?: lastEndMs
                        val tailTag = if (lineEndMs > lineTime) formatMsTag(max(lastEndMs, lineEndMs), '<', '>') else ""
                        outLines.add(lineTime to "${formatMsTag(lineTime)} $rendered$tailTag")
                        hasWordTiming = true
                        continue
                    }
                }
                val fallbackText = line.text?.trim().orEmpty()
                if (fallbackText.isNotEmpty()) {
                    outLines.add(lineTime to "${formatMsTag(lineTime)} $fallbackText")
                }
            }
            if (outLines.isEmpty()) return null
            return outLines.sortedBy { it.first }.joinToString("\n") { it.second } to hasWordTiming
        }

        internal fun decodeTtmlEntities(raw: String): String = raw
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")

        internal fun parseTtmlTimeMs(rawTime: String): Long? {
            val cleaned = rawTime.trim().removeSuffix("s").trim()
            if (cleaned.isEmpty()) return null
            return try {
                val colonParts = cleaned.split(':')
                when (colonParts.size) {
                    3 -> {
                        val h = colonParts[0].toLongOrNull() ?: 0L
                        val m = colonParts[1].toLongOrNull() ?: 0L
                        val secDouble = colonParts[2].toDoubleOrNull() ?: return null
                        ((h * 3600L + m * 60L) * 1000L + kotlin.math.round(secDouble * 1000.0).toLong())
                    }
                    2 -> {
                        val m = colonParts[0].toLongOrNull() ?: 0L
                        val secDouble = colonParts[1].toDoubleOrNull() ?: return null
                        (m * 60L * 1000L + kotlin.math.round(secDouble * 1000.0).toLong())
                    }
                    1 -> {
                        val secDouble = colonParts[0].toDoubleOrNull() ?: return null
                        kotlin.math.round(secDouble * 1000.0).toLong()
                    }
                    else -> null
                }
            } catch (_: Exception) {
                null
            }
        }

        internal fun parseTtmlTimeTag(timeStr: String): String? =
            parseTtmlTimeMs(timeStr)?.let { formatMsTag(it, '[', ']') }

        internal fun parseTtmlToLrc(ttml: String): String {
            val entries = mutableListOf<Pair<Long, String>>()
            val pRegex = Regex("<p\\b([^>]*)>(.*?)</p>", RegexOption.DOT_MATCHES_ALL)
            val attrBeginRegex = Regex("""begin="([^"]+)"""")
            val attrEndRegex = Regex("""end="([^"]+)"""")
            val spanRegex = Regex("<span\\b([^>]*)>(.*?)</span>", RegexOption.DOT_MATCHES_ALL)
            val skipRoleRegex = Regex("""ttm:role="(?:x-translation|x-roman)"""", RegexOption.IGNORE_CASE)

            pRegex.findAll(ttml).forEach { match ->
                val attrs = match.groupValues[1]
                val beginRaw = attrBeginRegex.find(attrs)?.groupValues?.getOrNull(1) ?: return@forEach
                val lineStartMs = parseTtmlTimeMs(beginRaw) ?: return@forEach
                val lineEndMs = attrEndRegex.find(attrs)?.groupValues?.getOrNull(1)?.let(::parseTtmlTimeMs)
                val content = match.groupValues[2]

                val wordSpans = spanRegex.findAll(content).filterNot {
                    skipRoleRegex.containsMatchIn(it.groupValues[1])
                }.toList()

                if (wordSpans.isNotEmpty() && wordSpans.any { attrBeginRegex.containsMatchIn(it.groupValues[1]) }) {
                    val wordSb = StringBuilder()
                    var lastTimeMs = lineStartMs
                    var cursor = 0
                    var wroteAny = false
                    for (ws in wordSpans) {
                        val between = decodeTtmlEntities(content.substring(cursor, ws.range.first).replace(Regex("<[^>]*>"), ""))
                        if (between.isNotEmpty() && wroteAny) {
                            wordSb.append(between)
                        }
                        val wBegin = attrBeginRegex.find(ws.groupValues[1])?.groupValues?.getOrNull(1)?.let(::parseTtmlTimeMs)
                        val wEnd = attrEndRegex.find(ws.groupValues[1])?.groupValues?.getOrNull(1)?.let(::parseTtmlTimeMs)
                        val rawWord = decodeTtmlEntities(ws.groupValues[2].replace(Regex("<[^>]*>"), ""))
                        val wText = if (!wroteAny) rawWord.trimStart() else rawWord
                        if (wText.isNotEmpty()) {
                            val wt = (wBegin ?: lastTimeMs).coerceAtLeast(lineStartMs)
                            wordSb.append(formatMsTag(wt, '<', '>'))
                            wordSb.append(wText)
                            lastTimeMs = wEnd ?: wt
                            wroteAny = true
                        }
                        cursor = ws.range.last + 1
                    }
                    val trailing = decodeTtmlEntities(content.substring(cursor).replace(Regex("<[^>]*>"), "")).trimEnd()
                    if (trailing.isNotEmpty() && wroteAny) {
                        wordSb.append(trailing)
                    }
                    val finalLine = wordSb.toString().trimEnd()
                    if (wroteAny && finalLine.isNotEmpty()) {
                        val tailTag = lineEndMs?.takeIf { it > lineStartMs }?.let { formatMsTag(max(it, lastTimeMs), '<', '>') }.orEmpty()
                        entries.add(lineStartMs to "${formatMsTag(lineStartMs)} $finalLine$tailTag")
                        return@forEach
                    }
                }

                // Fallback line-only content (also strip any embedded translation/roman spans cleanly)
                val cleanedContent = spanRegex.replace(content) { sm ->
                    if (skipRoleRegex.containsMatchIn(sm.groupValues[1])) "" else sm.groupValues[2]
                }
                val text = decodeTtmlEntities(cleanedContent.replace(Regex("<[^>]*>"), "")).replace(Regex("\\s+"), " ").trim()
                if (text.isNotEmpty()) {
                    entries.add(lineStartMs to "${formatMsTag(lineStartMs)} $text")
                }
            }
            return entries.sortedBy { it.first }.joinToString("\n") { it.second }
        }

        private fun parseEnhancedWordSegments(
            rawBody: String,
            lineStartMs: Long
        ): Pair<String, List<com.example.ecodot.ui.viewmodel.LyricWord>> {
            val wordMatches = ENHANCED_WORD_TIME_REGEX.findAll(rawBody).toList()
            if (wordMatches.isEmpty()) return rawBody to emptyList()

            val cleanBuilder = StringBuilder()
            val rawWords = mutableListOf<Triple<Long, String, Pair<Int, Int>>>()
            var trailingEndMs: Long? = null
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
                } else if (idx == wordMatches.lastIndex) {
                    trailingEndMs = wTime
                }
            }
            val cleanText = cleanBuilder.toString().trim()
            if (rawWords.isEmpty()) return cleanText to emptyList()
            val words = rawWords.mapIndexed { idx, (startMs, wText, range) ->
                val endMs = when {
                    idx + 1 < rawWords.size -> rawWords[idx + 1].first.coerceAtLeast(startMs + 60L)
                    trailingEndMs != null && trailingEndMs > startMs -> trailingEndMs
                    else -> startMs + (wText.trim().length * 75L).coerceIn(220L, 950L)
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

