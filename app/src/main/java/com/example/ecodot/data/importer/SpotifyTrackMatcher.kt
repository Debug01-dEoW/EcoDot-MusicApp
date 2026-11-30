package com.example.ecodot.data.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.repository.MusicRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.Locale
import kotlin.math.abs

object SpotifyMatchScorer {

    private val parentheticalNoise = Regex("""\s*[\(\[](?:official\s*(?:music\s*)?(?:video|audio)|lyrics?|hd|4k|explicit|remaster(?:ed)?(?:\s*\d{4})?|feat\.?[^\)\]]*|ft\.?[^\)\]]*)[\)\]]""", RegexOption.IGNORE_CASE)
    private val dashNoise = Regex("""\s*-\s*(?:remaster(?:ed)?(?:\s*\d{4})?|radio edit|single version|mono|stereo).*$""", RegexOption.IGNORE_CASE)
    private val nonAlnum = Regex("""[^\p{L}\p{N}\s]""")
    private val multiSpace = Regex("""\s+""")

    private val remixOrCoverKeywords = listOf(
        "slowed", "reverb", "sped up", "nightcore", "karaoke", "instrumental", "cover", "8d audio", "live at", "live from"
    )

    fun normalizeForMatch(raw: String): String {
        return raw
            .replace(parentheticalNoise, " ")
            .replace(dashNoise, " ")
            .lowercase(Locale.ROOT)
            .replace(nonAlnum, " ")
            .replace(multiSpace, " ")
            .trim()
    }

    fun buildCleanSearchQuery(source: SpotifyTrackSpec): String {
        val cleanTitle = source.title
            .replace(parentheticalNoise, " ")
            .replace(dashNoise, " ")
            .replace(multiSpace, " ")
            .trim()
            .ifBlank { source.title.trim() }
        val primaryArtist = source.artist.split(",", "&", "feat.", "ft.")
            .firstOrNull()
            ?.trim()
            .orEmpty()
        return listOf(cleanTitle, primaryArtist)
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }

    fun scoreCandidate(source: SpotifyTrackSpec, candidate: Track): Int {
        var score = 0
        val srcTitle = normalizeForMatch(source.title)
        val candTitle = normalizeForMatch(candidate.title)
        val candFullTitleLower = candidate.title.lowercase(Locale.ROOT)
        val srcFullTitleLower = source.title.lowercase(Locale.ROOT)

        // 1. Title similarity
        when {
            srcTitle.isNotEmpty() && candTitle == srcTitle -> score += 50
            srcTitle.isNotEmpty() && (candTitle.contains(srcTitle) || srcTitle.contains(candTitle)) -> score += 35
            else -> {
                val srcTokens = srcTitle.split(" ").filter { it.length > 1 }.toSet()
                val candTokens = candTitle.split(" ").filter { it.length > 1 }.toSet()
                if (srcTokens.isNotEmpty()) {
                    val overlap = srcTokens.intersect(candTokens).size.toFloat() / srcTokens.size.toFloat()
                    score += (overlap * 30f).toInt()
                }
            }
        }

        // 2. Artist similarity
        val srcArtists = source.artist
            .split(",", "&", ";", "feat.", "ft.")
            .map { normalizeForMatch(it) }
            .filter { it.isNotBlank() }
        val candArtist = normalizeForMatch(candidate.artist)
        if (srcArtists.isNotEmpty() && candArtist.isNotBlank()) {
            val matchedArtist = srcArtists.any { a -> candArtist.contains(a) || a.contains(candArtist) }
            if (matchedArtist) {
                score += 32
            } else {
                val srcArtistTokens = srcArtists.flatMap { it.split(" ") }.filter { it.length > 1 }.toSet()
                val candArtistTokens = candArtist.split(" ").filter { it.length > 1 }.toSet()
                if (srcArtistTokens.isNotEmpty()) {
                    val overlap = srcArtistTokens.intersect(candArtistTokens).size.toFloat() / srcArtistTokens.size.toFloat()
                    score += (overlap * 20f).toInt()
                }
            }
        }

        // 3. Studio audio preference over unofficial edits/videos unless requested in source title
        if (!candidate.path.startsWith("ytvideo://", ignoreCase = true)) {
            score += 12
        }
        remixOrCoverKeywords.forEach { kw ->
            if (candFullTitleLower.contains(kw) && !srcFullTitleLower.contains(kw)) {
                score -= 22
            }
        }

        // 4. Duration proximity
        val srcSec = source.durationMs / 1000L
        val candSec = when {
            candidate.duration > 10_000L -> candidate.duration / 1000L
            candidate.duration > 0L -> candidate.duration
            else -> 0L
        }
        if (srcSec > 0L && candSec > 0L) {
            val diff = abs(srcSec - candSec)
            score += when {
                diff <= 5L -> 20
                diff <= 15L -> 12
                diff <= 30L -> 4
                else -> -16
            }
        }

        return score
    }

    fun rankCandidates(source: SpotifyTrackSpec, rawCandidates: List<Track>): Pair<List<Track>, MatchConfidence> {
        if (rawCandidates.isEmpty()) return emptyList<Track>() to MatchConfidence.NOT_FOUND

        val scored = rawCandidates
            .distinctBy { it.id }
            .map { it to scoreCandidate(source, it) }
            .sortedByDescending { it.second }

        val topScore = scored.first().second
        val confidence = when {
            topScore >= 75 -> MatchConfidence.EXACT
            topScore >= 38 -> MatchConfidence.CLOSE
            else -> MatchConfidence.CLOSE
        }
        return scored.take(6).map { it.first } to confidence
    }
}

class SpotifyImportService(
    private val repository: MusicRepository
) {
    companion object {
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }

    suspend fun fetchFromSpotifyUrl(rawUrl: String): Result<SpotifyCollectionSource> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = rawUrl.trim()
            require(trimmed.isNotBlank()) { "Please enter a Spotify link." }

            var resolvedUrl = trimmed
            var target = SpotifyImportParser.parseSpotifyUrl(resolvedUrl)

            if (target == null && (SpotifyImportParser.isShortSpotifyLink(trimmed) || trimmed.startsWith("http", true))) {
                val redirectReq = Request.Builder()
                    .url(trimmed)
                    .header("User-Agent", DESKTOP_USER_AGENT)
                    .build()
                MusicRepository.sharedHttpClient.newCall(redirectReq).execute().use { resp ->
                    resolvedUrl = resp.request.url.toString()
                }
                target = SpotifyImportParser.parseSpotifyUrl(resolvedUrl)
            }

            requireNotNull(target) {
                "Unsupported link. Paste an open.spotify.com playlist, album, or track URL."
            }

            val typeSegment = when (target.kind) {
                SpotifyTargetKind.PLAYLIST -> "playlist"
                SpotifyTargetKind.ALBUM -> "album"
                SpotifyTargetKind.TRACK -> "track"
            }
            val embedUrl = "https://open.spotify.com/embed/$typeSegment/${target.id}"
            val req = Request.Builder()
                .url(embedUrl)
                .header("User-Agent", DESKTOP_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .build()

            val html = MusicRepository.sharedHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Spotify returned HTTP ${resp.code}. Make sure the playlist is public.")
                }
                resp.body?.string().orEmpty()
            }

            SpotifyImportParser.parseSpotifyEmbedHtml(html)
                ?: error("Could not read tracks from that link. Make sure it is a public Spotify playlist, album, or track.")
        }
    }

    suspend fun parseFromFile(context: Context, uri: Uri): Result<List<SpotifyCollectionSource>> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveDisplayName(context, uri)
            val raw = context.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Could not open selected file.")

            val parsed = SpotifyImportParser.parseImportedFileContent(raw, fileName)
            if (parsed.isEmpty()) {
                error("No tracks recognized in this file. Supported formats: Exportify CSV, Spotify YourLibrary.json / Playlist*.json, or Soundiiz CSV/TXT.")
            }
            parsed
        }
    }

    suspend fun matchTrack(index: Int, source: SpotifyTrackSpec): MatchedSpotifyItem = withContext(Dispatchers.IO) {
        val primaryQuery = SpotifyMatchScorer.buildCleanSearchQuery(source)
        val fallbackQuery = "${source.title} ${source.artist}".trim()

        val rawCandidates = runCatching {
            var res = repository.searchTracksForMatching(primaryQuery)
            if (res.isEmpty() && fallbackQuery != primaryQuery) {
                res = repository.searchTracksForMatching(fallbackQuery)
            }
            res
        }.getOrDefault(emptyList())

        val (ranked, confidence) = SpotifyMatchScorer.rankCandidates(source, rawCandidates)
        MatchedSpotifyItem(
            index = index,
            source = source,
            candidates = ranked,
            selectedCandidateIndex = 0,
            isSelected = ranked.isNotEmpty(),
            confidence = confidence,
            errorNote = if (ranked.isEmpty()) "No YouTube match found" else null
        )
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }
}
