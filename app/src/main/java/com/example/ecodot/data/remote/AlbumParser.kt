package com.example.ecodot.data.remote

import com.example.ecodot.data.local.entities.Track
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder

/**
 * Pure JVM-testable parser for YouTube Music album, single, EP, and playlist browse responses.
 * Handles WEB_REMIX / WEB (`twoColumnBrowseResultsRenderer`, `musicResponsiveHeaderRenderer`,
 * `musicDetailHeaderRenderer`), legacy `singleColumnBrowseResultsRenderer`, and `ANDROID_MUSIC`
 * (`musicElementHeaderRenderer` + `musicListItemWrapperModel`) payloads, plus continuation tokens.
 */
object AlbumParser {

    data class ParsedAlbum(
        val albumId: String,
        val title: String,
        val artistName: String,
        val artistId: String?,
        val year: String?,
        val albumType: String?,
        val thumbnailUrl: String?,
        val tracks: List<Track>,
        val trackCountHint: String? = null
    )

    fun decodeAlbumId(rawId: String): String {
        val trimmed = rawId.trim()
        if (!trimmed.contains('%')) return trimmed
        return try {
            URLDecoder.decode(trimmed, "UTF-8").trim()
        } catch (_: Exception) {
            trimmed
        }
    }

    fun isYouTubeAlbumOrPlaylistId(albumId: String): Boolean {
        val id = albumId.trim()
        return id.startsWith("MPREb") ||
            id.startsWith("OLAK5") ||
            id.startsWith("VL") ||
            id.startsWith("PL") ||
            id.startsWith("RD") ||
            id.startsWith("MPSP") ||
            id.startsWith("FEmusic_liked")
    }

    fun toBrowseId(albumId: String): String {
        val id = albumId.trim()
        return when {
            id.startsWith("PL") || id.startsWith("RD") || id.startsWith("OLAK5") -> "VL$id"
            else -> id
        }
    }

    /**
     * Extracts ONLY the album's own audioPlaylistId (never scans the full JSON body, which
     * contains OLAK5uy_* IDs of unrelated recommended albums in carousels).
     */
    fun extractAudioPlaylistId(albumJson: JSONObject): String? {
        fun cleanPlaylistId(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val stripped = raw.trim().removePrefix("VL")
            return stripped.takeIf {
                it.startsWith("OLAK5") || it.startsWith("PL") || it.startsWith("RD")
            }
        }

        // Path 1: microformatDataRenderer.urlCanonical
        val microformatData = albumJson.optJSONObject("microformat")
            ?.optJSONObject("microformatDataRenderer")
        microformatData?.optString("urlCanonical")?.let { url ->
            if (url.contains("list=")) {
                val listParam = url.substringAfter("list=").substringBefore("&")
                cleanPlaylistId(listParam)?.let { return it }
            }
        }

        // Path 1.5: musicMicroformatRenderer
        val musicMicro = albumJson.optJSONObject("microformat")
            ?.optJSONObject("musicMicroformatRenderer")
        if (musicMicro != null) {
            cleanPlaylistId(musicMicro.optString("musicVideoId"))?.let { return it }
            val urlStr = musicMicro.optString("urlCanonical")
                .ifBlank { musicMicro.optJSONObject("urlCanonical")?.optString("url").orEmpty() }
            if (urlStr.contains("list=")) {
                cleanPlaylistId(urlStr.substringAfter("list=").substringBefore("&"))?.let { return it }
            }
        }

        // Path 2: header renderers (detail, immersive, visual)
        val headerObj = albumJson.optJSONObject("header")
        val headerCandidates = listOfNotNull(
            headerObj?.optJSONObject("musicDetailHeaderRenderer"),
            headerObj?.optJSONObject("musicImmersiveHeaderRenderer"),
            headerObj?.optJSONObject("musicVisualHeaderRenderer"),
            findResponsiveHeader(albumJson)
        )
        for (hdr in headerCandidates) {
            // Check buttons (e.g. musicPlayButtonRenderer)
            val buttons = hdr.optJSONArray("buttons")
            if (buttons != null) {
                for (i in 0 until buttons.length()) {
                    val btn = buttons.optJSONObject(i) ?: continue
                    val playBtn = btn.optJSONObject("musicPlayButtonRenderer")
                    val ep = playBtn?.optJSONObject("playNavigationEndpoint")
                    cleanPlaylistId(ep?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId"))?.let { return it }
                    cleanPlaylistId(ep?.optJSONObject("watchEndpoint")?.optString("playlistId"))?.let { return it }
                    cleanPlaylistId(ep?.optJSONObject("browseEndpoint")?.optString("browseId"))?.let { return it }

                    val toggleBtn = btn.optJSONObject("toggleButtonRenderer")
                    cleanPlaylistId(
                        toggleBtn?.optJSONObject("defaultNavigationEndpoint")
                            ?.optJSONObject("browseEndpoint")?.optString("browseId")
                    )?.let { return it }

                    val menuItems = btn.optJSONObject("menuRenderer")?.optJSONArray("items")
                    findPlaylistIdInMenuItems(menuItems, ::cleanPlaylistId)?.let { return it }
                }
            }

            // Check header menu items
            val menuItems = hdr.optJSONObject("menu")?.optJSONObject("menuRenderer")?.optJSONArray("items")
            findPlaylistIdInMenuItems(menuItems, ::cleanPlaylistId)?.let { return it }
        }

        // Path 3: primary album/playlist shelf playlistId (ignores musicCarouselShelfRenderer)
        val sections = findAlbumSections(albumJson.optJSONObject("contents"))
        for (section in sections) {
            val shelf = section.optJSONObject("musicShelfRenderer")
                ?: section.optJSONObject("musicPlaylistShelfRenderer")
                ?: continue
            cleanPlaylistId(shelf.optString("playlistId"))?.let { return it }
        }

        return null
    }

    private fun findPlaylistIdInMenuItems(
        menuItems: JSONArray?,
        clean: (String?) -> String?
    ): String? {
        if (menuItems == null) return null
        for (i in 0 until menuItems.length()) {
            val item = menuItems.optJSONObject(i) ?: continue
            val nav = item.optJSONObject("menuNavigationItemRenderer")?.optJSONObject("navigationEndpoint")
            clean(nav?.optJSONObject("browseEndpoint")?.optString("browseId"))?.let { return it }
            clean(nav?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId"))?.let { return it }
            clean(nav?.optJSONObject("watchEndpoint")?.optString("playlistId"))?.let { return it }
            val svc = item.optJSONObject("menuServiceItemRenderer")?.optJSONObject("serviceEndpoint")
            clean(svc?.optJSONObject("queueAddEndpoint")?.optJSONObject("queueTarget")?.optString("playlistId"))?.let { return it }
        }
        return null
    }

    /**
     * Extracts continuation tokens for fetching additional pages of tracks beyond the initial batch.
     */
    fun extractContinuationTokens(json: JSONObject): List<String> {
        val tokens = LinkedHashSet<String>()

        fun extractFromArray(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                obj.optJSONObject("nextContinuationData")?.optString("continuation")
                    ?.takeIf { it.isNotBlank() }?.let { tokens.add(it) }
                obj.optJSONObject("continuationItemRenderer")
                    ?.optJSONObject("continuationEndpoint")
                    ?.optJSONObject("continuationCommand")
                    ?.optString("token")
                    ?.takeIf { it.isNotBlank() }?.let { tokens.add(it) }
            }
        }

        fun inspectSection(section: JSONObject?) {
            if (section == null) return
            section.optJSONObject("musicPlaylistShelfRenderer")?.let { shelf ->
                extractFromArray(shelf.optJSONArray("continuations"))
                extractFromArray(shelf.optJSONArray("contents"))
            }
            section.optJSONObject("musicShelfRenderer")?.let { shelf ->
                extractFromArray(shelf.optJSONArray("continuations"))
                extractFromArray(shelf.optJSONArray("contents"))
            }
            section.optJSONObject("itemSectionRenderer")?.let { itemSection ->
                extractFromArray(itemSection.optJSONArray("continuations"))
                extractFromArray(itemSection.optJSONArray("contents"))
            }
        }

        val contents = json.optJSONObject("contents")
        val sections = findAlbumSections(contents)
        sections.forEach(::inspectSection)

        // Check sectionListRenderer-level continuations
        val twoCol = contents?.optJSONObject("twoColumnBrowseResultsRenderer")
        extractFromArray(twoCol?.optJSONObject("secondaryContents")?.optJSONObject("sectionListRenderer")?.optJSONArray("continuations"))
        extractFromArray(twoCol?.optJSONObject("secondaryContents")?.optJSONObject("sectionListRenderer")?.optJSONArray("contents"))
        val singleColSec = contents?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
        extractFromArray(singleColSec?.optJSONArray("continuations"))

        // Continuation response format (continuationContents)
        val contContents = json.optJSONObject("continuationContents")
        if (contContents != null) {
            contContents.optJSONObject("musicPlaylistShelfContinuation")?.let { c ->
                extractFromArray(c.optJSONArray("continuations"))
                extractFromArray(c.optJSONArray("contents"))
            }
            contContents.optJSONObject("musicShelfContinuation")?.let { c ->
                extractFromArray(c.optJSONArray("continuations"))
                extractFromArray(c.optJSONArray("contents"))
            }
            contContents.optJSONObject("sectionListContinuation")?.let { c ->
                extractFromArray(c.optJSONArray("continuations"))
                val arr = c.optJSONArray("contents")
                if (arr != null) {
                    for (i in 0 until arr.length()) inspectSection(arr.optJSONObject(i))
                }
            }
        }

        // Modern appendContinuationItemsAction format
        val actions = json.optJSONArray("onResponseReceivedActions")
        if (actions != null) {
            for (i in 0 until actions.length()) {
                val appendItems = actions.optJSONObject(i)
                    ?.optJSONObject("appendContinuationItemsAction")
                    ?.optJSONArray("continuationItems")
                extractFromArray(appendItems)
            }
        }

        return tokens.toList()
    }

    /**
     * Parses album metadata and ALL tracks from a header response plus zero or more track/continuation pages.
     * Merges header fields across all renderers so partial microformat titles never skip artist/year/thumbnail.
     */
    fun parseAlbumJsonBundle(
        albumId: String,
        headerJsonStr: String,
        trackPagesJsonStrs: List<String>
    ): ParsedAlbum? {
        return try {
            val headerJson = JSONObject(headerJsonStr)
            val trackPageJsons = trackPagesJsonStrs.mapNotNull { raw ->
                runCatching { JSONObject(raw) }.getOrNull()
            }

            var title = ""
            var artistName = ""
            var artistId: String? = null
            var year: String? = null
            var albumType: String? = null
            var thumbnailUrl: String? = null
            var trackCountHint: String? = null

            // Helper to fill only missing fields
            fun applyArtistIfMissing(name: String?, id: String? = null) {
                if (!name.isNullOrBlank() && artistName.isBlank()) {
                    artistName = name.trim()
                }
                if (!id.isNullOrBlank() && artistId.isNullOrBlank() && id.startsWith("UC")) {
                    artistId = id
                }
            }

            fun applyYearIfMissing(candidate: String?) {
                val clean = candidate?.trim().orEmpty()
                if (year.isNullOrBlank() && clean.length == 4 && clean.all { it.isDigit() }) {
                    year = clean
                }
            }

            fun applyTypeIfMissing(candidate: String?) {
                val clean = candidate?.trim().orEmpty()
                if (albumType.isNullOrBlank() && clean.lowercase() in setOf("album", "single", "ep", "playlist", "podcast")) {
                    albumType = clean
                }
            }

            fun parseSubtitleRuns(runs: JSONArray?) {
                if (runs == null) return
                for (i in 0 until runs.length()) {
                    val run = runs.optJSONObject(i) ?: continue
                    val text = run.optString("text").trim()
                    if (text.isEmpty() || text in setOf("•", "·", "●", ",")) continue
                    val runBrowseId = run.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("browseEndpoint")?.optString("browseId")
                    when {
                        runBrowseId?.startsWith("UC") == true -> applyArtistIfMissing(text, runBrowseId)
                        text.length == 4 && text.all { it.isDigit() } -> applyYearIfMissing(text)
                        text.lowercase() in setOf("album", "single", "ep", "playlist", "podcast") -> applyTypeIfMissing(text)
                        text.contains("song", ignoreCase = true) || text.contains("track", ignoreCase = true) -> {
                            if (trackCountHint.isNullOrBlank()) trackCountHint = text
                        }
                    }
                }
            }

            // 1. Check ANDROID_MUSIC musicElementHeaderRenderer
            val elementHeader = headerJson.optJSONObject("header")?.optJSONObject("musicElementHeaderRenderer")
                ?: trackPageJsons.firstNotNullOfOrNull { it.optJSONObject("header")?.optJSONObject("musicElementHeaderRenderer") }
            if (elementHeader != null) {
                title = joinRunsText(elementHeader.optJSONObject("title")?.optJSONArray("runs")).trim()
                val rawThumb = Regex("""https://[^"]+w\d+-h\d+[^"]+""").find(headerJsonStr)?.value
                thumbnailUrl = YouTubeParser.getHighResUrl(rawThumb)
            }

            // 2. Check microformatDataRenderer (common for WEB_REMIX)
            val microformatData = headerJson.optJSONObject("microformat")?.optJSONObject("microformatDataRenderer")
            if (microformatData != null) {
                val fullTitle = microformatData.optString("title").trim()
                if (title.isBlank() && fullTitle.isNotBlank()) {
                    when {
                        fullTitle.contains(" - Album by ") -> {
                            title = fullTitle.substringBefore(" - Album by ").trim()
                            applyArtistIfMissing(fullTitle.substringAfter(" - Album by "))
                            applyTypeIfMissing("Album")
                        }
                        fullTitle.contains(" - EP by ") -> {
                            title = fullTitle.substringBefore(" - EP by ").trim()
                            applyArtistIfMissing(fullTitle.substringAfter(" - EP by "))
                            applyTypeIfMissing("EP")
                        }
                        fullTitle.contains(" - Single by ") -> {
                            title = fullTitle.substringBefore(" - Single by ").trim()
                            applyArtistIfMissing(fullTitle.substringAfter(" - Single by "))
                            applyTypeIfMissing("Single")
                        }
                        else -> title = fullTitle
                    }
                }
                val thumbs = microformatData.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                if (thumbnailUrl.isNullOrBlank() && thumbs != null && thumbs.length() > 0) {
                    thumbnailUrl = getBestThumbnailFromArray(thumbs)
                }
            }

            // 3. Check musicDetailHeaderRenderer, musicImmersiveHeaderRenderer, musicVisualHeaderRenderer
            val header = headerJson.optJSONObject("header")
            listOfNotNull(
                header?.optJSONObject("musicDetailHeaderRenderer"),
                header?.optJSONObject("musicImmersiveHeaderRenderer"),
                header?.optJSONObject("musicVisualHeaderRenderer")
            ).forEach { hdr ->
                if (title.isBlank()) {
                    title = joinRunsText(hdr.optJSONObject("title")?.optJSONArray("runs")).trim()
                }
                parseSubtitleRuns(hdr.optJSONObject("subtitle")?.optJSONArray("runs"))
                parseSubtitleRuns(hdr.optJSONObject("secondSubtitle")?.optJSONArray("runs"))
                val thumb = getBestThumbnail(hdr.optJSONObject("thumbnail"))
                    ?: getBestThumbnail(hdr.optJSONObject("foregroundThumbnail"))
                if (!thumb.isNullOrBlank() && thumbnailUrl.isNullOrBlank()) {
                    thumbnailUrl = thumb
                }
            }

            // 4. ALWAYS inspect musicResponsiveHeaderRenderer (never skip just because microformat set title!)
            val respHeader = findResponsiveHeader(headerJson)
                ?: trackPageJsons.firstNotNullOfOrNull { findResponsiveHeader(it) }
            if (respHeader != null) {
                if (title.isBlank()) {
                    title = joinRunsText(respHeader.optJSONObject("title")?.optJSONArray("runs")).trim()
                }
                val strapRuns = respHeader.optJSONObject("straplineTextOne")?.optJSONArray("runs")
                if (strapRuns != null && strapRuns.length() > 0) {
                    val strapText = joinRunsText(strapRuns).trim()
                    val firstArtistId = firstArtistBrowseId(strapRuns)
                    applyArtistIfMissing(strapText, firstArtistId)
                }
                parseSubtitleRuns(respHeader.optJSONObject("subtitle")?.optJSONArray("runs"))
                parseSubtitleRuns(respHeader.optJSONObject("secondSubtitle")?.optJSONArray("runs"))
                val thumb = getBestThumbnail(respHeader.optJSONObject("thumbnail"))
                if (!thumb.isNullOrBlank() && thumbnailUrl.isNullOrBlank()) {
                    thumbnailUrl = thumb
                }
            }

            val resolvedArtist = artistName.ifBlank { "Various Artists" }
            val isStrictAlbum = albumId.startsWith("MPREb", ignoreCase = true) ||
                albumId.startsWith("OLAK", ignoreCase = true) ||
                albumType.equals("Album", ignoreCase = true) ||
                albumType.equals("EP", ignoreCase = true) ||
                albumType.equals("Single", ignoreCase = true)
            val isPlaylist = !isStrictAlbum && (
                albumId.startsWith("VL", ignoreCase = true) ||
                    albumId.startsWith("PL", ignoreCase = true) ||
                    albumId.startsWith("RD", ignoreCase = true) ||
                    albumId.startsWith("LM", ignoreCase = true) ||
                    albumId.startsWith("FL", ignoreCase = true) ||
                    albumType.equals("Playlist", ignoreCase = true)
                )

            // 5. Extract tracks from track pages (including continuations) AND headerJson fallback
            val trackPageTracks = mutableListOf<Track>()
            val seenPageIds = HashSet<String>()
            for (pageJson in trackPageJsons) {
                extractAllTracksFromJson(
                    json = pageJson,
                    albumId = albumId,
                    albumArtist = resolvedArtist,
                    albumArtistId = artistId,
                    albumTitle = title,
                    albumArtUrl = thumbnailUrl,
                    isPlaylist = isPlaylist,
                    target = trackPageTracks,
                    seenIds = seenPageIds
                )
            }

            val headerTracks = mutableListOf<Track>()
            val seenHeaderIds = HashSet<String>()
            extractAllTracksFromJson(
                json = headerJson,
                albumId = albumId,
                albumArtist = resolvedArtist,
                albumArtistId = artistId,
                albumTitle = title,
                albumArtUrl = thumbnailUrl,
                isPlaylist = isPlaylist,
                target = headerTracks,
                seenIds = seenHeaderIds
            )

            // Prefer the richer complete list; if one has all tracks and the other has 0/partial, keep the fuller one.
            val finalTracks = when {
                trackPageTracks.size >= headerTracks.size && trackPageTracks.isNotEmpty() -> {
                    // Merge any duration/artist/thumbnail/video-path fields present in headerTracks but absent in page tracks
                    val headerById = headerTracks.associateBy { it.id }
                    trackPageTracks.map { t ->
                        val h = headerById[t.id]
                        if (h == null) t else {
                            val mergedIsVideo = t.path.startsWith("ytvideo://", ignoreCase = true) ||
                                h.path.startsWith("ytvideo://", ignoreCase = true)
                            t.copy(
                                duration = if (t.duration > 0L) t.duration else h.duration,
                                artistId = t.artistId ?: h.artistId,
                                albumArtUri = if (mergedIsVideo && h.path.startsWith("ytvideo://", ignoreCase = true) && !t.path.startsWith("ytvideo://", ignoreCase = true)) {
                                    h.albumArtUri ?: t.albumArtUri
                                } else {
                                    t.albumArtUri ?: h.albumArtUri
                                },
                                path = if (mergedIsVideo) "ytvideo://${t.id}" else t.path,
                                isExplicit = t.isExplicit || h.isExplicit
                            )
                        }
                    }
                }
                headerTracks.isNotEmpty() -> headerTracks
                else -> emptyList()
            }

            val finalArtist = if (artistName.isNotBlank()) {
                artistName
            } else {
                finalTracks.firstOrNull { it.artist.isNotBlank() && it.artist != "Various Artists" }?.artist
                    ?: "Various Artists"
            }

            if (title.isBlank() && finalTracks.isEmpty()) return null

            ParsedAlbum(
                albumId = albumId,
                title = title.ifBlank { "Album" },
                artistName = finalArtist,
                artistId = artistId ?: finalTracks.firstOrNull { !it.artistId.isNullOrBlank() }?.artistId,
                year = year,
                albumType = albumType,
                thumbnailUrl = thumbnailUrl ?: finalTracks.firstOrNull { !it.albumArtUri.isNullOrBlank() }?.albumArtUri,
                tracks = finalTracks.map { track ->
                    if (track.album.isBlank() && title.isNotBlank()) track.copy(album = title) else track
                },
                trackCountHint = trackCountHint
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun findResponsiveHeader(json: JSONObject): JSONObject? {
        val contents = json.optJSONObject("contents") ?: return null
        val twoColTab = contents.optJSONObject("twoColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")?.optJSONArray("contents")
        if (twoColTab != null) {
            for (i in 0 until twoColTab.length()) {
                twoColTab.optJSONObject(i)?.optJSONObject("musicResponsiveHeaderRenderer")?.let { return it }
            }
        }
        val singleColTab = contents.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")?.optJSONArray("contents")
        if (singleColTab != null) {
            for (i in 0 until singleColTab.length()) {
                singleColTab.optJSONObject(i)?.optJSONObject("musicResponsiveHeaderRenderer")?.let { return it }
            }
        }
        return null
    }

    private fun extractAllTracksFromJson(
        json: JSONObject,
        albumId: String,
        albumArtist: String,
        albumArtistId: String?,
        albumTitle: String,
        albumArtUrl: String?,
        isPlaylist: Boolean,
        target: MutableList<Track>,
        seenIds: MutableSet<String>
    ) {
        fun addTrack(track: Track?) {
            if (track == null || track.id.isBlank()) return
            if (seenIds.add(track.id)) {
                target.add(track)
            }
        }

        fun parseItemsArray(items: JSONArray?) {
            if (items == null) return
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue

                item.optJSONObject("musicResponsiveListItemRenderer")?.let { renderer ->
                    addTrack(parseResponsiveListItem(renderer, albumId, albumArtist, albumArtistId, albumTitle, albumArtUrl, isPlaylist))
                    return@let
                }

                item.optJSONObject("musicMultiRowListItemRenderer")?.let { multiRow ->
                    addTrack(parseMultiRowListItem(multiRow, albumId, albumArtist, albumArtistId, albumTitle, albumArtUrl, isPlaylist))
                    return@let
                }

                // ANDROID_MUSIC element wrapper items
                item.optJSONObject("elementRenderer")
                    ?.optJSONObject("newElement")?.optJSONObject("type")?.optJSONObject("componentType")
                    ?.optJSONObject("model")?.optJSONObject("musicListItemWrapperModel")
                    ?.optJSONObject("musicListItemData")?.let { itemData ->
                        addTrack(parseAndroidMusicListItem(itemData, albumId, albumArtist, albumArtistId, albumTitle, albumArtUrl, isPlaylist))
                    }
            }
        }

        fun inspectSection(section: JSONObject) {
            // Only extract from primary album/playlist shelves — NEVER from musicCarouselShelfRenderer
            // (which holds "Fans might also like" / "More from artist" recommendations).
            section.optJSONObject("musicShelfRenderer")?.optJSONArray("contents")?.let(::parseItemsArray)
            section.optJSONObject("musicPlaylistShelfRenderer")?.optJSONArray("contents")?.let(::parseItemsArray)
            section.optJSONObject("itemSectionRenderer")?.optJSONArray("contents")?.let { arr ->
                // Either direct track rows (ANDROID_MUSIC) or nested shelves
                parseItemsArray(arr)
                for (i in 0 until arr.length()) {
                    val nested = arr.optJSONObject(i) ?: continue
                    nested.optJSONObject("musicShelfRenderer")?.optJSONArray("contents")?.let(::parseItemsArray)
                    nested.optJSONObject("musicPlaylistShelfRenderer")?.optJSONArray("contents")?.let(::parseItemsArray)
                }
            }
        }

        // Standard browse contents
        val sections = findAlbumSections(json.optJSONObject("contents"))
        sections.forEach(::inspectSection)

        // Legacy continuationContents responses
        val contContents = json.optJSONObject("continuationContents")
        if (contContents != null) {
            contContents.optJSONObject("musicPlaylistShelfContinuation")?.optJSONArray("contents")?.let(::parseItemsArray)
            contContents.optJSONObject("musicShelfContinuation")?.optJSONArray("contents")?.let(::parseItemsArray)
            contContents.optJSONObject("sectionListContinuation")?.optJSONArray("contents")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let(::inspectSection)
                }
            }
        }

        // Modern appendContinuationItemsAction responses
        val actions = json.optJSONArray("onResponseReceivedActions")
        if (actions != null) {
            for (i in 0 until actions.length()) {
                val items = actions.optJSONObject(i)
                    ?.optJSONObject("appendContinuationItemsAction")
                    ?.optJSONArray("continuationItems")
                parseItemsArray(items)
            }
        }
    }

    private fun findAlbumSections(contents: JSONObject?): List<JSONObject> {
        if (contents == null) return emptyList()
        val sections = mutableListOf<JSONObject>()

        fun addFrom(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { sections.add(it) }
            }
        }

        // Prefer twoColumnBrowseResultsRenderer.secondaryContents first (primary album tracklist)
        val twoCol = contents.optJSONObject("twoColumnBrowseResultsRenderer")
        if (twoCol != null) {
            addFrom(
                twoCol.optJSONObject("secondaryContents")
                    ?.optJSONObject("sectionListRenderer")?.optJSONArray("contents")
            )
            addFrom(
                twoCol.optJSONArray("tabs")?.optJSONObject(0)
                    ?.optJSONObject("tabRenderer")?.optJSONObject("content")
                    ?.optJSONObject("sectionListRenderer")?.optJSONArray("contents")
            )
        }

        // singleColumnBrowseResultsRenderer (ANDROID_MUSIC & legacy WEB_REMIX)
        addFrom(
            contents.optJSONObject("singleColumnBrowseResultsRenderer")
                ?.optJSONArray("tabs")?.optJSONObject(0)
                ?.optJSONObject("tabRenderer")?.optJSONObject("content")
                ?.optJSONObject("sectionListRenderer")?.optJSONArray("contents")
        )

        // Direct sectionListRenderer fallback
        if (sections.isEmpty()) {
            addFrom(contents.optJSONObject("sectionListRenderer")?.optJSONArray("contents"))
        }

        return sections
    }

    private fun parseResponsiveListItem(
        renderer: JSONObject,
        albumId: String,
        albumArtist: String,
        albumArtistId: String?,
        albumTitle: String,
        albumArtUrl: String?,
        isPlaylist: Boolean
    ): Track? {
        val overlayWatchEndpoint = renderer.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")
        val navWatchEndpoint = renderer.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")
        val flexColumns = renderer.optJSONArray("flexColumns")
        val titleRuns = flexColumns?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")?.optJSONArray("runs")
        val titleWatchEndpoint = titleRuns?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")
        val subtitleRuns = flexColumns?.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")?.optJSONArray("runs")

        val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: overlayWatchEndpoint?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: navWatchEndpoint?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: findVideoIdInFlexColumns(flexColumns)
            ?: return null

        val trackTitle = joinRunsText(titleRuns).trim().ifBlank { "Unknown" }
        val (parsedArtist, parsedArtistId, subtitleDurationMs) = parseArtistAndDurationFromRuns(subtitleRuns)
        val finalArtist = parsedArtist.ifBlank { albumArtist }

        // Duration: prefer fixedColumns (e.g. "5:18"), fallback to subtitle duration
        val fixedDurationMs = parseFixedColumnsDurationMs(renderer.optJSONArray("fixedColumns"))
        val durationMs = if (fixedDurationMs > 0L) fixedDurationMs else subtitleDurationMs

        val isExplicit = hasExplicitBadge(renderer.optJSONArray("badges")) ||
            trackTitle.contains("explicit", ignoreCase = true)

        val thumbMeta = getBestThumbnailMeta(renderer.optJSONObject("thumbnail"))
        val musicVideoType = extractMusicVideoType(overlayWatchEndpoint, navWatchEndpoint, titleWatchEndpoint)
        val isVid = resolveIsPlaylistVideo(
            musicVideoType = musicVideoType,
            rawThumbUrl = thumbMeta?.url,
            thumbWidth = thumbMeta?.width ?: 0,
            thumbHeight = thumbMeta?.height ?: 0,
            subtitleRuns = subtitleRuns,
            titleLower = trackTitle.lowercase(),
            isPlaylist = isPlaylist
        )
        val thumbUrl = thumbMeta?.url?.let { YouTubeParser.getHighResUrl(it, isWide = isVid) } ?: albumArtUrl

        return Track(
            id = videoId,
            title = trackTitle,
            artist = finalArtist,
            album = if (isVid && albumTitle.isBlank()) "YouTube Video" else albumTitle,
            duration = durationMs,
            path = if (isVid) "ytvideo://$videoId" else "https://www.youtube.com/watch?v=$videoId",
            albumArtUri = thumbUrl,
            isYouTube = true,
            artistId = parsedArtistId ?: albumArtistId,
            albumId = albumId.takeIf { it.isNotBlank() },
            isExplicit = isExplicit
        )
    }

    private fun parseMultiRowListItem(
        multiRow: JSONObject,
        albumId: String,
        albumArtist: String,
        albumArtistId: String?,
        albumTitle: String,
        albumArtUrl: String?,
        isPlaylist: Boolean
    ): Track? {
        val epTitle = joinRunsText(multiRow.optJSONObject("title")?.optJSONArray("runs")).trim()
        val onTapWatch = multiRow.optJSONObject("onTap")?.optJSONObject("watchEndpoint")
        val titleWatch = multiRow.optJSONObject("title")?.optJSONArray("runs")
            ?.optJSONObject(0)?.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")
        val overlayWatch = multiRow.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")
        val epVideoId = onTapWatch?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: titleWatch?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: overlayWatch?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: return null

        if (epTitle.isBlank()) return null

        val subtitleRuns = multiRow.optJSONObject("subtitle")?.optJSONArray("runs")
        val thumbMeta = getBestThumbnailMeta(multiRow.optJSONObject("thumbnail"))
        val musicVideoType = extractMusicVideoType(onTapWatch, titleWatch, overlayWatch)
        val isVid = resolveIsPlaylistVideo(
            musicVideoType = musicVideoType,
            rawThumbUrl = thumbMeta?.url,
            thumbWidth = thumbMeta?.width ?: 0,
            thumbHeight = thumbMeta?.height ?: 0,
            subtitleRuns = subtitleRuns,
            titleLower = epTitle.lowercase(),
            isPlaylist = isPlaylist
        )
        val epThumb = thumbMeta?.url?.let { YouTubeParser.getHighResUrl(it, isWide = isVid) } ?: albumArtUrl
        val subText = joinRunsText(subtitleRuns)
        val durationMs = extractDurationFromText(subText)

        return Track(
            id = epVideoId,
            title = epTitle,
            artist = albumArtist,
            album = if (isVid && albumTitle.isBlank()) "YouTube Video" else albumTitle,
            duration = durationMs,
            path = if (isVid) "ytvideo://$epVideoId" else "https://www.youtube.com/watch?v=$epVideoId",
            albumArtUri = epThumb,
            isYouTube = true,
            artistId = albumArtistId,
            albumId = albumId.takeIf { it.isNotBlank() }
        )
    }

    private fun parseAndroidMusicListItem(
        itemData: JSONObject,
        albumId: String,
        albumArtist: String,
        albumArtistId: String?,
        albumTitle: String,
        albumArtUrl: String?,
        isPlaylist: Boolean
    ): Track? {
        val titleObj = itemData.optJSONObject("title")
        val trackTitle = if (titleObj != null) {
            joinRunsText(titleObj.optJSONArray("runs")).trim()
        } else {
            itemData.optString("title", "").trim()
        }

        val watchEndpoint = itemData.optJSONObject("onTap")
            ?.optJSONObject("innertubeCommand")
            ?.optJSONObject("watchEndpoint")
        val videoId = watchEndpoint?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: return null

        if (trackTitle.isBlank()) return null

        val subtitleObj = itemData.optJSONObject("subtitle")
        val subtitleRuns = subtitleObj?.optJSONArray("runs")
        val subtitle = if (subtitleObj != null) {
            joinRunsText(subtitleRuns).trim()
        } else {
            itemData.optString("subtitle", "").trim()
        }

        // ANDROID_MUSIC formats subtitle as "Kendrick Lamar • 5:18 • 71M plays" or "Artist   3:45"
        val segments = subtitle
            .split(Regex("""\s*[•·●]\s*|\s{3,}"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val parsedArtist = segments.firstOrNull { !isDurationText(it) && !isPlayCountText(it) }
            ?: albumArtist
        val durationMs = segments.firstNotNullOfOrNull { seg ->
            parseDurationMs(seg).takeIf { it > 0L }
        } ?: 0L

        val isExplicit = itemData.optJSONArray("musicInlineBadges")?.let { badges ->
            (0 until badges.length()).any { idx ->
                val badge = badges.optJSONObject(idx) ?: return@any false
                badge.optString("iconName").contains("explicit", ignoreCase = true) ||
                    badge.optJSONObject("accessibilityData")?.optString("label")?.contains("explicit", ignoreCase = true) == true
            }
        } ?: false

        val thumbMeta = getBestThumbnailMeta(itemData.optJSONObject("thumbnail"))
        val musicVideoType = extractMusicVideoType(watchEndpoint)
        val isVid = resolveIsPlaylistVideo(
            musicVideoType = musicVideoType,
            rawThumbUrl = thumbMeta?.url,
            thumbWidth = thumbMeta?.width ?: 0,
            thumbHeight = thumbMeta?.height ?: 0,
            subtitleRuns = subtitleRuns,
            titleLower = trackTitle.lowercase(),
            isPlaylist = isPlaylist
        )
        val thumbUrl = thumbMeta?.url?.let { YouTubeParser.getHighResUrl(it, isWide = isVid) } ?: albumArtUrl

        return Track(
            id = videoId,
            title = trackTitle,
            artist = parsedArtist,
            album = if (isVid && albumTitle.isBlank()) "YouTube Video" else albumTitle,
            duration = durationMs,
            path = if (isVid) "ytvideo://$videoId" else "https://www.youtube.com/watch?v=$videoId",
            albumArtUri = thumbUrl,
            isYouTube = true,
            artistId = albumArtistId,
            albumId = albumId.takeIf { it.isNotBlank() },
            isExplicit = isExplicit
        )
    }

    private data class ThumbnailMeta(val url: String, val width: Int, val height: Int)

    private fun extractMusicVideoType(vararg watchEndpoints: JSONObject?): String? {
        for (ep in watchEndpoints) {
            val type = ep
                ?.optJSONObject("watchEndpointMusicSupportedConfigs")
                ?.optJSONObject("watchEndpointMusicConfig")
                ?.optString("musicVideoType")
                ?.takeIf { it.isNotBlank() }
            if (type != null) return type
        }
        return null
    }

    internal fun resolveIsPlaylistVideo(
        musicVideoType: String?,
        rawThumbUrl: String?,
        thumbWidth: Int,
        thumbHeight: Int,
        subtitleRuns: JSONArray?,
        titleLower: String,
        isPlaylist: Boolean
    ): Boolean {
        if (musicVideoType == "MUSIC_VIDEO_TYPE_ATV") return false
        if (musicVideoType == "MUSIC_VIDEO_TYPE_OMV" ||
            musicVideoType == "MUSIC_VIDEO_TYPE_UGC" ||
            musicVideoType == "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC"
        ) {
            return true
        }
        if (!isPlaylist) return false
        return YouTubeParser.isVideoTrackSignal(
            musicVideoType = musicVideoType,
            rawThumbUrl = rawThumbUrl,
            thumbWidth = thumbWidth,
            thumbHeight = thumbHeight,
            hasExplicitVideoRun = YouTubeParser.isVideoFromJsonRuns(subtitleRuns),
            hasViewsOrLikesRun = YouTubeParser.hasViewsOrLikesFromJsonRuns(subtitleRuns),
            hasAlbumBrowseId = YouTubeParser.hasAlbumBrowseIdInJsonRuns(subtitleRuns),
            titleLower = titleLower
        )
    }

    private fun parseArtistAndDurationFromRuns(runs: JSONArray?): Triple<String, String?, Long> {
        if (runs == null || runs.length() == 0) return Triple("", null, 0L)
        val artistBuilder = StringBuilder()
        var foundArtistId: String? = null
        var durationMs = 0L
        var passedBullet = false

        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val text = run.optString("text")
            if (text.isEmpty()) continue
            val trimmed = text.trim()

            if (trimmed in setOf("•", "·", "●")) {
                passedBullet = true
                continue
            }

            if (isDurationText(trimmed)) {
                if (durationMs == 0L) durationMs = parseDurationMs(trimmed)
                passedBullet = true
                continue
            }

            if (isPlayCountText(trimmed)) {
                passedBullet = true
                continue
            }

            if (!passedBullet) {
                val browseId = run.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")?.optString("browseId")
                if (foundArtistId == null && browseId?.startsWith("UC") == true) {
                    foundArtistId = browseId
                }
                artistBuilder.append(text)
            }
        }

        val cleanedArtist = artistBuilder.toString().trim().trimEnd(',', '&').trim()
        return Triple(cleanedArtist, foundArtistId, durationMs)
    }

    private fun findVideoIdInFlexColumns(flexCols: JSONArray?): String? {
        if (flexCols == null) return null
        for (i in 0 until flexCols.length()) {
            val runs = flexCols.optJSONObject(i)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")?.optJSONArray("runs") ?: continue
            for (j in 0 until runs.length()) {
                val vid = runs.optJSONObject(j)
                    ?.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("watchEndpoint")
                    ?.optString("videoId")
                if (!vid.isNullOrBlank()) return vid
            }
        }
        return null
    }

    private fun parseFixedColumnsDurationMs(fixedCols: JSONArray?): Long {
        if (fixedCols == null) return 0L
        for (i in 0 until fixedCols.length()) {
            val runs = fixedCols.optJSONObject(i)
                ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                ?.optJSONObject("text")?.optJSONArray("runs") ?: continue
            val txt = joinRunsText(runs).trim()
            val ms = parseDurationMs(txt)
            if (ms > 0L) return ms
        }
        return 0L
    }

    private fun hasExplicitBadge(badges: JSONArray?): Boolean {
        if (badges == null) return false
        for (i in 0 until badges.length()) {
            val badge = badges.optJSONObject(i) ?: continue
            if (badge.has("musicInlineExplicitBadgeRenderer")) return true
            val iconType = badge.optJSONObject("musicInlineBadgeRenderer")
                ?.optJSONObject("icon")?.optString("iconType")
            if (iconType == "MUSIC_EXPLICIT_BADGE") return true
        }
        return false
    }

    fun parseDurationMs(raw: String): Long {
        val clean = raw.trim()
        if (!Regex("""^\d{1,2}:\d{2}(:\d{2})?$""").matches(clean)) return 0L
        val parts = clean.split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }

    private fun extractDurationFromText(text: String): Long {
        val match = Regex("""\b(\d{1,2}:\d{2}(?::\d{2})?)\b""").find(text) ?: return 0L
        return parseDurationMs(match.groupValues[1])
    }

    private fun isDurationText(text: String): Boolean =
        Regex("""^\d{1,2}:\d{2}(:\d{2})?$""").matches(text.trim())

    private fun isPlayCountText(text: String): Boolean {
        val lower = text.trim().lowercase()
        return lower.endsWith("plays") || lower.endsWith("play") ||
            lower.endsWith("views") || lower.endsWith("view") ||
            lower.endsWith("listens")
    }

    private fun joinRunsText(runs: JSONArray?): String {
        if (runs == null || runs.length() == 0) return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString()
    }

    private fun firstArtistBrowseId(runs: JSONArray?): String? {
        if (runs == null) return null
        for (i in 0 until runs.length()) {
            val id = runs.optJSONObject(i)
                ?.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId")
            if (!id.isNullOrBlank() && id.startsWith("UC")) return id
        }
        return null
    }

    private fun getBestThumbnailMeta(thumbnailObj: JSONObject?): ThumbnailMeta? {
        if (thumbnailObj == null) return null
        val arr = thumbnailObj.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?: thumbnailObj.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
            ?: thumbnailObj.optJSONArray("thumbnails")
        if (arr == null || arr.length() == 0) return null
        val last = arr.optJSONObject(arr.length() - 1) ?: return null
        val rawUrl = last.optString("url").takeIf { it.isNotBlank() } ?: return null
        return ThumbnailMeta(
            url = rawUrl,
            width = last.optInt("width", 0),
            height = last.optInt("height", 0)
        )
    }

    private fun getBestThumbnail(thumbnailObj: JSONObject?): String? {
        if (thumbnailObj == null) return null
        val arr = thumbnailObj.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?: thumbnailObj.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
            ?: thumbnailObj.optJSONArray("thumbnails")
        return getBestThumbnailFromArray(arr)
    }

    private fun getBestThumbnailFromArray(arr: JSONArray?): String? {
        if (arr == null || arr.length() == 0) return null
        val rawUrl = arr.optJSONObject(arr.length() - 1)?.optString("url")?.takeIf { it.isNotBlank() }
        return YouTubeParser.getHighResUrl(rawUrl)
    }
}
