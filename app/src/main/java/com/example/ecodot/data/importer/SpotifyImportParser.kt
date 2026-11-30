package com.example.ecodot.data.importer

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale

object SpotifyImportParser {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val nextDataAdapter = moshi.adapter(SpotifyNextDataRoot::class.java)
    private val yourLibraryAdapter = moshi.adapter(SpotifyYourLibraryJson::class.java)
    private val playlistsExportAdapter = moshi.adapter(SpotifyPlaylistsExportJson::class.java)

    private val spotifyUrlRegex = Regex(
        """(?:https?://open\.spotify\.com(?:/intl-[a-zA-Z-]+)?(?:/embed)?/|spotify:)(playlist|album|track)[/:]([A-Za-z0-9]+)""",
        RegexOption.IGNORE_CASE
    )

    private val shortSpotifyUrlRegex = Regex(
        """https?://(?:spotify\.link|spoti\.fi)/[A-Za-z0-9_-]+""",
        RegexOption.IGNORE_CASE
    )

    private val nextDataScriptRegex = Regex(
        """<script[^>]*id=["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    /**
     * Parses a Spotify share URL or `spotify:` URI directly into its target kind and ID.
     */
    fun parseSpotifyUrl(rawInput: String): SpotifyTarget? {
        val trimmed = rawInput.trim()
        val match = spotifyUrlRegex.find(trimmed) ?: return null
        val kindStr = match.groupValues[1].lowercase(Locale.ROOT)
        val id = match.groupValues[2].trim()
        if (id.isBlank()) return null
        val kind = when (kindStr) {
            "playlist" -> SpotifyTargetKind.PLAYLIST
            "album" -> SpotifyTargetKind.ALBUM
            "track" -> SpotifyTargetKind.TRACK
            else -> return null
        }
        return SpotifyTarget(kind = kind, id = id)
    }

    fun isShortSpotifyLink(rawInput: String): Boolean {
        return shortSpotifyUrlRegex.containsMatchIn(rawInput.trim())
    }

    /**
     * Extracts track list and metadata from Spotify's public embed HTML (`__NEXT_DATA__` payload).
     */
    fun parseSpotifyEmbedHtml(html: String, fallbackName: String? = null): SpotifyCollectionSource? {
        val scriptMatch = nextDataScriptRegex.find(html) ?: return null
        val jsonRaw = scriptMatch.groupValues[1].trim()
        if (jsonRaw.isBlank()) return null

        val root = runCatching { nextDataAdapter.fromJson(jsonRaw) }.getOrNull() ?: return null
        val entity = root.props?.pageProps?.state?.data?.entity ?: return null

        val coverUrl = entity.visualIdentity?.image
            ?.maxByOrNull { it.maxWidth ?: 0 }
            ?.url
            ?: entity.coverArt?.sources?.firstOrNull()?.url

        val collectionName = entity.name?.takeIf { it.isNotBlank() }
            ?: entity.title?.takeIf { it.isNotBlank() }
            ?: fallbackName?.takeIf { it.isNotBlank() }
            ?: "Spotify Import"

        val entityTracks = entity.trackList.orEmpty()
        val parsedTracks: List<SpotifyTrackSpec> = if (entityTracks.isNotEmpty()) {
            entityTracks.mapNotNull { item ->
                val title = item.title?.trim().orEmpty()
                if (title.isBlank()) return@mapNotNull null
                SpotifyTrackSpec(
                    title = title,
                    artist = item.subtitle?.trim().orEmpty(),
                    album = if (entity.type.equals("album", ignoreCase = true)) collectionName else "",
                    durationMs = item.duration ?: 0L,
                    spotifyUri = item.uri,
                    isExplicit = item.isExplicit == true
                )
            }
        } else if (entity.type.equals("track", ignoreCase = true) && !entity.title.isNullOrBlank()) {
            val artistJoined = entity.artists.orEmpty()
                .mapNotNull { it.name?.trim()?.takeIf { n -> n.isNotBlank() } }
                .joinToString(", ")
                .ifBlank { entity.subtitle?.trim().orEmpty() }
            listOf(
                SpotifyTrackSpec(
                    title = entity.title.trim(),
                    artist = artistJoined,
                    durationMs = entity.duration ?: 0L,
                    spotifyUri = entity.uri,
                    isExplicit = entity.isExplicit == true
                )
            )
        } else {
            emptyList()
        }

        if (parsedTracks.isEmpty()) return null

        val authorSub = entity.authors.orEmpty()
            .mapNotNull { it.name?.trim()?.takeIf { n -> n.isNotBlank() } }
            .joinToString(", ")
            .ifBlank { entity.subtitle?.trim().orEmpty() }

        return SpotifyCollectionSource(
            id = entity.id ?: entity.uri ?: collectionName,
            name = collectionName,
            subtitle = authorSub,
            coverUrl = coverUrl,
            isLikedLibrary = false,
            tracks = parsedTracks
        )
    }

    /**
     * Parses Exportify CSV, Soundiiz/TuneMyMusic CSV/TXT, or Spotify Privacy Export JSON (`YourLibrary.json` / `Playlist*.json`).
     */
    fun parseImportedFileContent(rawContent: String, fileName: String? = null): List<SpotifyCollectionSource> {
        val clean = rawContent.removePrefix("\uFEFF").trim()
        if (clean.isBlank()) return emptyList()

        val baseTitle = fileName
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.replace('-', ' ')
            ?.trim()
            ?.takeIf { it.isNotBlank() }

        // 1. JSON formats (Spotify Account Privacy export: YourLibrary.json / Playlist*.json)
        if (clean.startsWith("{")) {
            val fromPlaylistsJson = parseSpotifyPlaylistsJson(clean)
            if (fromPlaylistsJson.isNotEmpty()) return fromPlaylistsJson

            val fromLibraryJson = parseSpotifyYourLibraryJson(clean)
            if (fromLibraryJson != null) return listOf(fromLibraryJson)
        }

        // 2. CSV (Exportify / Soundiiz / TuneMyMusic)
        val csvCollections = parseSpotifyCsv(clean, baseTitle)
        if (csvCollections.isNotEmpty()) return csvCollections

        // 3. Plain TXT fallback (`Artist - Title`)
        val txtCollection = parsePlainTextTrackList(clean, baseTitle ?: "Imported Tracks")
        return if (txtCollection != null) listOf(txtCollection) else emptyList()
    }

    private fun parseSpotifyYourLibraryJson(jsonStr: String): SpotifyCollectionSource? {
        val parsed = runCatching { yourLibraryAdapter.fromJson(jsonStr) }.getOrNull() ?: return null
        val tracks = parsed.tracks.orEmpty().mapNotNull { item ->
            val title = item.track?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null
            SpotifyTrackSpec(
                title = title,
                artist = item.artist?.trim().orEmpty(),
                album = item.album?.trim().orEmpty(),
                spotifyUri = item.uri
            )
        }
        if (tracks.isEmpty()) return null
        return SpotifyCollectionSource(
            id = "spotify_your_library",
            name = "Spotify Liked Songs",
            subtitle = "YourLibrary.json",
            isLikedLibrary = true,
            tracks = tracks
        )
    }

    private fun parseSpotifyPlaylistsJson(jsonStr: String): List<SpotifyCollectionSource> {
        val parsed = runCatching { playlistsExportAdapter.fromJson(jsonStr) }.getOrNull() ?: return emptyList()
        return parsed.playlists.orEmpty().mapIndexedNotNull { idx, pl ->
            val tracks = pl.items.orEmpty().mapNotNull { entry ->
                val tr = entry.track
                if (tr != null && !tr.trackName.isNullOrBlank()) {
                    SpotifyTrackSpec(
                        title = tr.trackName.trim(),
                        artist = tr.artistName?.trim().orEmpty(),
                        album = tr.albumName?.trim().orEmpty(),
                        spotifyUri = tr.trackUri
                    )
                } else {
                    val ep = entry.episode
                    if (ep != null && !ep.episodeName.isNullOrBlank()) {
                        SpotifyTrackSpec(
                            title = ep.episodeName.trim(),
                            artist = ep.showName?.trim().orEmpty(),
                            spotifyUri = ep.episodeUri
                        )
                    } else null
                }
            }
            if (tracks.isEmpty()) return@mapIndexedNotNull null
            val plName = pl.name?.trim()?.takeIf { it.isNotBlank() } ?: "Spotify Playlist ${idx + 1}"
            SpotifyCollectionSource(
                id = "spotify_json_pl_$idx",
                name = plName,
                subtitle = pl.description?.trim().orEmpty(),
                isLikedLibrary = plName.equals("Liked Songs", ignoreCase = true),
                tracks = tracks
            )
        }
    }

    fun parseSpotifyCsv(csvText: String, fallbackPlaylistName: String? = null): List<SpotifyCollectionSource> {
        val clean = csvText.removePrefix("\uFEFF").trim()
        if (clean.isBlank()) return emptyList()

        val lines = splitCsvRecords(clean)
        if (lines.size < 2) return emptyList()

        val firstLine = lines.first()
        val delimiter = detectCsvDelimiter(firstLine)
        val headers = parseCsvRow(firstLine, delimiter).map { it.trim().lowercase(Locale.ROOT) }

        val titleCol = findHeaderIndex(headers, listOf("track name", "title", "track", "song", "name"))
        if (titleCol < 0) return emptyList()

        val artistCol = findHeaderIndex(headers, listOf("artist name(s)", "artist(s)", "artist name", "artists", "artist"))
        val albumCol = findHeaderIndex(headers, listOf("album name", "album"))
        val durationCol = findHeaderIndex(headers, listOf("duration (ms)", "duration_ms", "duration"))
        val uriCol = findHeaderIndex(headers, listOf("track uri", "uri", "spotify uri", "spotify id"))
        val explicitCol = findHeaderIndex(headers, listOf("explicit"))
        val playlistCol = findHeaderIndex(headers, listOf("playlist name", "playlist"))

        val grouped = linkedMapOf<String, MutableList<SpotifyTrackSpec>>()
        val defaultName = fallbackPlaylistName?.takeIf { it.isNotBlank() } ?: "Spotify CSV Import"

        for (i in 1 until lines.size) {
            val cols = parseCsvRow(lines[i], delimiter)
            val title = cols.getOrNull(titleCol)?.trim().orEmpty()
            if (title.isBlank()) continue

            val artist = cols.getOrNull(artistCol)?.trim().orEmpty()
                .replace(Regex("""\s*;\s*"""), ", ")
            val album = cols.getOrNull(albumCol)?.trim().orEmpty()
            val rawDur = cols.getOrNull(durationCol)?.trim().orEmpty()
            val durationMs = parseDurationMs(rawDur)
            val uri = cols.getOrNull(uriCol)?.trim()?.takeIf { it.isNotBlank() }
            val explicit = cols.getOrNull(explicitCol)?.trim().equals("true", ignoreCase = true)
            val plName = if (playlistCol >= 0) {
                cols.getOrNull(playlistCol)?.trim()?.takeIf { it.isNotBlank() } ?: defaultName
            } else {
                defaultName
            }

            grouped.getOrPut(plName) { mutableListOf() }.add(
                SpotifyTrackSpec(
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    spotifyUri = uri,
                    isExplicit = explicit
                )
            )
        }

        return grouped.entries.mapIndexed { idx, (name, tracks) ->
            SpotifyCollectionSource(
                id = "csv_$idx",
                name = name,
                subtitle = "${tracks.size} tracks from CSV",
                isLikedLibrary = name.contains("liked", ignoreCase = true),
                tracks = tracks
            )
        }.filter { it.tracks.isNotEmpty() }
    }

    private fun parsePlainTextTrackList(text: String, name: String): SpotifyCollectionSource? {
        val tracks = text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { line ->
                val stripped = line.replace(Regex("""^\d+[.)]\s*"""), "")
                val sepIdx = stripped.indexOf(" - ")
                if (sepIdx > 0) {
                    val left = stripped.substring(0, sepIdx).trim()
                    val right = stripped.substring(sepIdx + 3).trim()
                    if (left.isNotEmpty() && right.isNotEmpty()) {
                        SpotifyTrackSpec(title = right, artist = left)
                    } else null
                } else {
                    SpotifyTrackSpec(title = stripped, artist = "")
                }
            }
            .toList()
        if (tracks.isEmpty()) return null
        return SpotifyCollectionSource(
            id = "txt_import",
            name = name,
            subtitle = "${tracks.size} tracks from text list",
            tracks = tracks
        )
    }

    private fun findHeaderIndex(headers: List<String>, candidates: List<String>): Int {
        for (c in candidates) {
            val exact = headers.indexOfFirst { it == c }
            if (exact >= 0) return exact
        }
        for (c in candidates) {
            val partial = headers.indexOfFirst { it.contains(c) }
            if (partial >= 0) return partial
        }
        return -1
    }

    private fun detectCsvDelimiter(headerLine: String): Char {
        var inQuotes = false
        var commas = 0
        var semis = 0
        for (ch in headerLine) {
            when (ch) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) commas++
                ';' -> if (!inQuotes) semis++
            }
        }
        return if (semis > commas) ';' else ','
    }

    private fun splitCsvRecords(raw: String): List<String> {
        val records = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            when {
                ch == '"' -> {
                    inQuotes = !inQuotes
                    sb.append(ch)
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < raw.length && raw[i + 1] == '\n') i++
                    val line = sb.toString()
                    if (line.isNotBlank()) records.add(line)
                    sb.clear()
                }
                else -> sb.append(ch)
            }
            i++
        }
        if (sb.isNotBlank()) records.add(sb.toString())
        return records
    }

    private fun parseCsvRow(row: String, delimiter: Char): List<String> {
        val fields = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < row.length) {
            val ch = row[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < row.length && row[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    fields.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(ch)
            }
            i++
        }
        fields.add(sb.toString())
        return fields
    }

    private fun parseDurationMs(raw: String): Long {
        if (raw.isBlank()) return 0L
        raw.toLongOrNull()?.let { num ->
            return if (num > 10_000L) num else num * 1000L
        }
        // mm:ss format fallback
        val parts = raw.split(":")
        if (parts.size == 2) {
            val m = parts[0].trim().toLongOrNull() ?: 0L
            val s = parts[1].trim().toLongOrNull() ?: 0L
            return (m * 60L + s) * 1000L
        }
        return 0L
    }
}
