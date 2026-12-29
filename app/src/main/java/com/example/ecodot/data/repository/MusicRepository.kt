package com.example.ecodot.data.repository

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.example.ecodot.data.local.dao.*
import com.example.ecodot.data.local.entities.*
import com.example.ecodot.data.remote.LyricsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import okio.buffer
import okio.sink
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import com.example.ecodot.ui.viewmodel.Album
import com.example.ecodot.ui.viewmodel.Artist
import com.example.ecodot.ui.viewmodel.InstantSearchItem
import com.example.ecodot.data.remote.*
import com.example.ecodot.data.local.prefs.AudioQuality
import com.example.ecodot.data.local.prefs.VideoQuality


class MusicRepository(
    private val context: Context,
    private val trackDao: TrackDao,
    private val historyDao: PlaybackHistoryDao,
    private val profileDao: UserProfileDao,
    private val playlistDao: PlaylistDao,
    private val recentSearchDao: RecentSearchDao,
    private val followedArtistDao: FollowedArtistDao,
    private val streamResolver: com.example.ecodot.data.remote.YouTubeStreamResolver = com.example.ecodot.data.remote.YouTubeStreamResolver(sharedHttpClient)
) : com.example.ecodot.domain.repository.IMusicRepository {
    
    private val lyricsRepository = LyricsRepository()
    private val prefsManager = com.example.ecodot.data.local.prefs.UserPreferencesManager(context.applicationContext)

    init {
        EcoDotHttp.getApiClient(context.applicationContext)
    }
    
    override val allTracks: Flow<List<Track>> = trackDao.getAllTracks()
    suspend fun getAllLibraryTracksSnapshot(): List<Track> = withContext(Dispatchers.IO) {
        trackDao.getAllTracksOnce()
    }
    override val recentlyPlayed: Flow<List<Track>> = trackDao.getRecentlyPlayed()
    override val mostPlayed: Flow<List<Track>> = trackDao.getMostPlayed()
    override val userProfile: Flow<UserProfile?> = profileDao.getUserProfile()
    override val allPlaylists: Flow<List<Playlist>> = playlistDao.getAllPlaylists()
    override val playbackHistory: Flow<List<PlaybackHistoryWithTrack>> = historyDao.getHistoryWithTracks()
    override val recentSearches: Flow<List<RecentSearchItem>> = recentSearchDao.getRecentSearches()
    override val followedArtists: Flow<List<FollowedArtist>> = followedArtistDao.getFollowedArtists()

    fun getOnRepeatTracks(sinceTimestamp: Long): Flow<List<Track>> {
        return historyDao.getTopTracksSince(sinceTimestamp)
    }


    override suspend fun followArtist(artistId: String, name: String, imageUrl: String?) {
        followedArtistDao.followArtist(FollowedArtist(artistId, name, imageUrl))
    }

    override suspend fun unfollowArtist(artistId: String) {
        followedArtistDao.unfollowArtist(artistId)
    }

    fun isArtistFollowed(artistId: String): Flow<Boolean> {
        return followedArtistDao.isArtistFollowed(artistId)
    }

    suspend fun addRecentSearch(
        query: String,
        type: String,
        itemId: String? = null,
        imageUrl: String? = null,
        subtitle: String? = null
    ) = withContext(Dispatchers.IO) {
        recentSearchDao.deleteByQueryAndType(query, type)
        recentSearchDao.insertRecentSearch(
            RecentSearchItem(
                query = query,
                type = type,
                itemId = itemId,
                imageUrl = imageUrl,
                subtitle = subtitle,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeRecentSearch(item: RecentSearchItem) = withContext(Dispatchers.IO) {
        recentSearchDao.deleteRecentSearch(item)
    }

    suspend fun clearRecentSearches() = withContext(Dispatchers.IO) {
        recentSearchDao.clearAllRecentSearches()
    }

    suspend fun saveTracks(tracks: List<Track>) = withContext(Dispatchers.IO) {
        trackDao.insertTracks(tracks)
    }

    suspend fun saveTrack(track: Track) = withContext(Dispatchers.IO) {
        trackDao.insertTracks(listOf(track))
    }

    suspend fun deleteTrack(track: Track) = withContext(Dispatchers.IO) {
        trackDao.deleteTrack(track)
    }

    // --- Playlist management ---
    suspend fun createPlaylist(name: String, description: String = ""): Long = withContext(Dispatchers.IO) {
        playlistDao.insertPlaylist(Playlist(name = name, description = description))
    }

    suspend fun renamePlaylist(playlist: Playlist, newName: String) = withContext(Dispatchers.IO) {
        playlistDao.updatePlaylist(playlist.copy(name = newName))
    }

    suspend fun updatePlaylistDetails(playlist: Playlist, name: String, description: String, coverArtUri: String?) = withContext(Dispatchers.IO) {
        playlistDao.updatePlaylist(playlist.copy(name = name, description = description, coverArtUri = coverArtUri))
    }

    suspend fun reorderTracks(playlistId: Long, trackIdsInOrder: List<String>) = withContext(Dispatchers.IO) {
        playlistDao.reorderTracks(playlistId, trackIdsInOrder)
    }

    fun getPlaylistByIdFlow(playlistId: Long): Flow<Playlist?> = playlistDao.getPlaylistByIdFlow(playlistId)

    suspend fun updatePlaylistFolder(playlist: Playlist, folderName: String?) = withContext(Dispatchers.IO) {
        playlistDao.updatePlaylist(playlist.copy(folder = folderName))
    }

    suspend fun deletePlaylist(playlist: Playlist) = withContext(Dispatchers.IO) {
        playlistDao.deletePlaylist(playlist)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, track: Track) = withContext(Dispatchers.IO) {
        // Ensure the track exists in the tracks table to prevent Foreign Key constraint failures
        trackDao.insertTracks(listOf(track))
        playlistDao.addTrackToPlaylist(PlaylistTrack(playlistId = playlistId, trackId = track.id))
        
        // Auto-update playlist cover art if it's currently empty
        val playlist = playlistDao.getPlaylistById(playlistId)
        if (playlist != null && playlist.coverArtUri.isNullOrEmpty() && !track.albumArtUri.isNullOrEmpty()) {
            playlistDao.updatePlaylist(playlist.copy(coverArtUri = track.albumArtUri))
        }
    }

    suspend fun getPlaylistTrackIdsOnce(playlistId: Long): Set<String> = withContext(Dispatchers.IO) {
        playlistDao.getPlaylistTrackIdsOnce(playlistId).toHashSet()
    }

    /**
     * Inserts tracks sequentially without overwriting already-present playlist entries or their
     * existing addedAt order. Returns (addedCount, skippedCount).
     */
    suspend fun addTracksToPlaylistInOrder(
        playlistId: Long,
        tracks: List<Track>,
        overrideCoverArtUri: String? = null,
        skipExisting: Boolean = true
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val existingIds = if (skipExisting) {
            playlistDao.getPlaylistTrackIdsOnce(playlistId).toHashSet()
        } else {
            emptySet()
        }
        val (tracksToAdd, skippedCount) = com.example.ecodot.data.importer.SpotifyImportSafety
            .partitionTracksWithoutOverride(tracks, existingIds, skipExisting)
        if (tracksToAdd.isEmpty() && tracks.isEmpty()) return@withContext Pair(0, 0)
        if (tracksToAdd.isNotEmpty()) {
            trackDao.insertTracks(tracksToAdd)
            val baseTime = System.currentTimeMillis()
            tracksToAdd.forEachIndexed { idx, track ->
                playlistDao.addTrackToPlaylist(
                    PlaylistTrack(
                        playlistId = playlistId,
                        trackId = track.id,
                        addedAt = baseTime - idx * 500L
                    )
                )
            }
        }
        val playlist = playlistDao.getPlaylistById(playlistId)
        if (playlist != null && playlist.coverArtUri.isNullOrEmpty() && tracksToAdd.isNotEmpty()) {
            val cover = overrideCoverArtUri?.takeIf { it.isNotBlank() }
                ?: tracksToAdd.firstNotNullOfOrNull { it.albumArtUri?.takeIf { u -> u.isNotBlank() } }
            if (!cover.isNullOrBlank()) {
                playlistDao.updatePlaylist(playlist.copy(coverArtUri = cover))
            }
        }
        Pair(tracksToAdd.size, skippedCount)
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) = withContext(Dispatchers.IO) {
        playlistDao.removeTrackFromPlaylist(PlaylistTrack(playlistId = playlistId, trackId = trackId))
    }

    fun getTracksInPlaylist(playlistId: Long): Flow<List<Track>> = playlistDao.getTracksInPlaylist(playlistId)
    fun getAllPlaylistTrackIds(): Flow<List<String>> = playlistDao.getAllPlaylistTrackIds()
    fun getPlaylistsContainingTrack(trackId: String): Flow<List<Playlist>> = playlistDao.getPlaylistsContainingTrack(trackId)
    fun getPlaylistTrackCount(playlistId: Long): Flow<Int> = playlistDao.getPlaylistTrackCount(playlistId)
    fun isTrackLiked(trackId: String): Flow<Boolean> = playlistDao.isTrackLiked(trackId)
    fun getLikedTrackIds(): Flow<Set<String>> = playlistDao.getLikedTrackIds().map { it.toSet() }

    suspend fun getPlaylistByName(name: String): Playlist? = withContext(Dispatchers.IO) {
        playlistDao.getPlaylistByName(name)
    }

    suspend fun isTrackLikedSuspended(trackId: String): Boolean = withContext(Dispatchers.IO) {
        playlistDao.isTrackLikedSuspended(trackId)
    }

    suspend fun searchTracksLocally(query: String): List<Track> = withContext(Dispatchers.IO) {
        trackDao.searchTracksLocally(query)
    }

    suspend fun initDefaultPlaylists() = withContext(Dispatchers.IO) {
        if (playlistDao.getPlaylistByName("Liked Songs") == null) {
            playlistDao.insertPlaylist(Playlist(name = "Liked Songs", description = "Your favourite tracks"))
        }
        if (playlistDao.getPlaylistByName("Downloads") == null) {
            playlistDao.insertPlaylist(Playlist(name = "Downloads", description = "Downloaded tracks"))
        }
    }

    suspend fun toggleTrackLike(track: Track) = withContext(Dispatchers.IO) {
        // Ensure "Liked Songs" playlist is created. Under normal flow initDefaultPlaylists handles this,
        // but let's fall back just in case.
        val likedId = playlistDao.getPlaylistByName("Liked Songs")?.id
            ?: playlistDao.insertPlaylist(Playlist(name = "Liked Songs", description = "Your favourite tracks"))
        
        val alreadyLiked = playlistDao.isTrackLikedSuspended(track.id)
        if (alreadyLiked) {
            playlistDao.removeTrackFromPlaylist(PlaylistTrack(playlistId = likedId, trackId = track.id))
        } else {
            // Save metadata first to satisfy foreign key constraints
            trackDao.insertTracks(listOf(track))
            playlistDao.addTrackToPlaylist(PlaylistTrack(playlistId = likedId, trackId = track.id))
            
            // Auto-update playlist cover art if it's currently empty
            val playlist = playlistDao.getPlaylistById(likedId)
            if (playlist != null && playlist.coverArtUri.isNullOrEmpty() && !track.albumArtUri.isNullOrEmpty()) {
                playlistDao.updatePlaylist(playlist.copy(coverArtUri = track.albumArtUri))
            }
        }
    }

    
    // ---- NETWORK LOGIC IMPORTED FROM YouTubeApiClient ----
        companion object {
        private const val TAG = "MusicRepository"
        // Cache visitorData for session tracking globally across all repository instances
        @Volatile
        var cachedVisitorData: String? = null

        val sharedHttpClient: okhttp3.OkHttpClient
            get() = EcoDotHttp.apiClient

        // Track in-flight stream resolutions so concurrent prefetch/precache/prepare calls coalesce onto one network request
        private val inFlightStreamResolutions = ConcurrentHashMap<String, CompletableDeferred<ResolvedStreamSpec?>>()
        private val sourceCooldownUntilMs = ConcurrentHashMap<String, Long>()
        private const val SOURCE_COOLDOWN_MS = 180_000L

        fun markStreamSourceFailed(sourceKey: String) {
            sourceCooldownUntilMs[sourceKey] = System.currentTimeMillis() + SOURCE_COOLDOWN_MS
        }

        fun isStreamSourceInCooldown(sourceKey: String): Boolean {
            val until = sourceCooldownUntilMs[sourceKey] ?: return false
            if (System.currentTimeMillis() >= until) {
                sourceCooldownUntilMs.remove(sourceKey)
                return false
            }
            return true
        }

        fun clearStreamCooldowns() {
            sourceCooldownUntilMs.clear()
        }

        val apiService: YouTubeApiService by lazy {
            Retrofit.Builder()
                .baseUrl("https://music.youtube.com/youtubei/v1/")
                .client(sharedHttpClient)
                .addConverterFactory(MoshiConverterFactory.create())
                .build()
                .create(YouTubeApiService::class.java)
        }
    }

    enum class Client(
        val clientName: String,
        val clientVersion: String,
        val userAgent: String,
        val clientLabel: String? = null
    ) {
        WEB_REMIX(
            "WEB_REMIX",
            "1.20240722.01.00",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36",
            "67"
        ),
        ANDROID_MUSIC(
            "ANDROID_MUSIC",
            "7.32.51",
            "com.google.android.apps.youtube.music/73251 (Linux; U; Android 14; en_US; Pixel 8; Build/UP1A.231005.007;)",
            "26"
        ),
        ANDROID(
            "ANDROID",
            "19.45.38",
            "com.google.android.youtube/19.45.38 (Linux; U; Android 14; en_US; Pixel 8; Build/UP1A.231005.007;)",
            "3"
        ),
        TVHTML5(
            "TVHTML5",
            "7.20250219.16.00",
            "Mozilla/5.0 (WebOS; Linux/SmartTV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36 SmartTV",
            "85"
        ),
        WEB(
            "WEB",
            "2.20250219.01.00",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        ),
        IOS(
            "IOS",
            "20.10.4",
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            "5"
        ),
        MWEB(
            "MWEB",
            "2.20250219.01.00",
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
            "2"
        ),
        ANDROID_VR(
            "ANDROID_VR",
            "1.60.19",
            "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 14; en_US; Quest 3; Build/UP1A.231005.007;)",
            "28"
        ),
        ANDROID_TESTSUITE(
            "ANDROID_TESTSUITE",
            "1.9.3",
            "com.google.android.youtube.testsuite/1.9.3 (Linux; U; Android 14; en_US; V2334; Build/UP1A.231005.007;)",
            "30"
        ),
        ANDROID_EMBEDDED_PLAYER(
            "ANDROID_EMBEDDED_PLAYER",
            "19.45.38",
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UP1A.231005.007; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.135 Mobile Safari/537.36",
            "55"
        )
    }





    private fun getContext(client: Client): JSONObject {
        return JSONObject().apply {
            put("client", JSONObject().apply {
                put("clientName", client.clientName)
                put("clientVersion", client.clientVersion)
                put("hl", "en")
                put("gl", "US")
                put("utcOffsetMinutes", 0)
                
                if (cachedVisitorData != null) {
                    put("visitorData", cachedVisitorData)
                }

                when (client) {
                    Client.ANDROID_MUSIC, Client.ANDROID, Client.ANDROID_VR, Client.ANDROID_TESTSUITE -> {
                        put("androidSdkVersion", 34)
                        put("osName", "Android")
                        put("osVersion", "14")
                        put("platform", "MOBILE")
                    }
                    Client.IOS -> {
                        put("osName", "iOS")
                        put("osVersion", "18.3.2")
                        put("platform", "MOBILE")
                        put("deviceMake", "Apple")
                        put("deviceModel", "iPhone16,2")
                    }
                    Client.TVHTML5 -> {
                        put("platform", "TV")
                        put("deviceMake", "LG")
                        put("deviceModel", "OLED55C1PUB")
                    }
                    else -> {}
                }
            })
            put("user", JSONObject().apply {
                put("lockedSafetyMode", false)
            })
        }
    }

    private fun getHeaders(client: Client): Map<String, String> {
        val headers = mutableMapOf(
            "Content-Type" to "application/json",
            "User-Agent" to client.userAgent,
            "Origin" to "https://music.youtube.com",
            "Referer" to "https://music.youtube.com/"
        )
        
        // Android / Non-Web clients often require strict YouTube headers
        // WEB_REMIX without these headers acts like a normal browser request (matching ytmusicapi), avoiding bot detection
        if (client != Client.WEB_REMIX) {
            headers["X-Goog-Api-Format-Return-Instruction"] = "true"
            headers["X-YouTube-Client-Name"] = client.clientLabel ?: "1"
            headers["X-YouTube-Client-Version"] = client.clientVersion
        }
        
        cachedVisitorData?.let {
            headers["X-Goog-Visitor-Id"] = it
        }
        return headers
    }


    data class SearchSuggestionsData(
        val suggestions: List<String>,
        val instantItems: List<InstantSearchItem>
    )

    suspend fun getSearchSuggestions(query: String): List<String> {
        return getSearchSuggestionsAndInstantMatches(query).suggestions
    }

    suspend fun getSearchSuggestionsAndInstantMatches(query: String): SearchSuggestionsData = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val suggestions = mutableListOf<String>()
        val instantItems = mutableListOf<InstantSearchItem>()

        try {
            val jsonBody = org.json.JSONObject().apply {
                put("context", org.json.JSONObject().apply {
                    put("client", org.json.JSONObject().apply {
                        put("clientName", "WEB_REMIX")
                        put("clientVersion", "1.20240101.01.00")
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
                put("input", query)
            }
            val requestBody = okhttp3.RequestBody.create(null, jsonBody.toString())
            val request = okhttp3.Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/music/get_search_suggestions")
                .post(requestBody)
                .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                .addHeader("Referer", "https://music.youtube.com/")
                .build()

            val responseStr = sharedHttpClient.newCall(request).execute().body?.string().orEmpty()
            val json = org.json.JSONObject(responseStr)
            val contents = json.optJSONArray("contents")

            if (contents != null) {
                for (c in 0 until contents.length()) {
                    val secRenderer = contents.optJSONObject(c)?.optJSONObject("searchSuggestionsSectionRenderer")
                    val items = secRenderer?.optJSONArray("contents") ?: continue

                    for (i in 0 until items.length()) {
                        val item = items.optJSONObject(i) ?: continue

                        // 1. Textual Query Autocomplete Suggestion
                        val sug = item.optJSONObject("searchSuggestionRenderer")
                        if (sug != null) {
                            val runs = sug.optJSONObject("suggestion")?.optJSONArray("runs")
                            if (runs != null) {
                                val sb = StringBuilder()
                                for (r in 0 until runs.length()) {
                                    sb.append(runs.getJSONObject(r).optString("text", ""))
                                }
                                val text = sb.toString().trim()
                                if (text.isNotEmpty() && !suggestions.contains(text)) {
                                    suggestions.add(text)
                                }
                            }
                        }

                        // 2. Instant Media Matches (Top Artist or Top Songs or Album)
                        val resp = item.optJSONObject("musicResponsiveListItemRenderer")
                        if (resp != null) {
                            val flexCols = resp.optJSONArray("flexColumns")
                            val title = flexCols?.optJSONObject(0)
                                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                ?.optJSONObject("text")
                                ?.optJSONArray("runs")
                                ?.optJSONObject(0)
                                ?.optString("text")
                                .orEmpty()

                            val subRuns = flexCols?.optJSONObject(1)
                                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                ?.optJSONObject("text")
                                ?.optJSONArray("runs")

                            val subSb = StringBuilder()
                            if (subRuns != null) {
                                for (sr in 0 until subRuns.length()) {
                                    subSb.append(subRuns.getJSONObject(sr).optString("text", ""))
                                }
                            }
                            val fullSub = subSb.toString().trim()

                            // Get thumbnail URL
                            val thumbArray = resp.optJSONObject("thumbnail")
                                ?.optJSONObject("musicThumbnailRenderer")
                                ?.optJSONObject("thumbnail")
                                ?.optJSONArray("thumbnails")
                            var thumbUrl: String? = null
                            if (thumbArray != null && thumbArray.length() > 0) {
                                thumbUrl = YouTubeParser.getHighResUrl(
                                    thumbArray.getJSONObject(thumbArray.length() - 1).optString("url")
                                )
                            }

                            val nav = resp.optJSONObject("navigationEndpoint")
                            val browseId = nav?.optJSONObject("browseEndpoint")?.optString("browseId")
                            val videoId = nav?.optJSONObject("watchEndpoint")?.optString("videoId")

                            val isArtist = (browseId != null && browseId.startsWith("UC")) ||
                                    fullSub.contains("audience", ignoreCase = true) ||
                                    fullSub.contains("artist", ignoreCase = true)

                            if (isArtist && browseId != null && title.isNotEmpty()) {
                                if (instantItems.none { it is InstantSearchItem.ArtistMatch }) {
                                    instantItems.add(
                                        InstantSearchItem.ArtistMatch(
                                            id = browseId,
                                            name = title,
                                            thumbnailUrl = thumbUrl
                                        )
                                    )
                                }
                            } else if (!videoId.isNullOrEmpty() && title.isNotEmpty()) {
                                val parts = fullSub.split(" • ")
                                val artistName = if (parts.size >= 2) parts[1].trim() else fullSub
                                val track = Track(
                                    id = videoId,
                                    title = title,
                                    artist = artistName.ifEmpty { "YouTube Music" },
                                    album = "YouTube Music",
                                    duration = 0,
                                    path = "https://www.youtube.com/watch?v=$videoId",
                                    albumArtUri = thumbUrl,
                                    isYouTube = true
                                )
                                if (instantItems.none { it is InstantSearchItem.SongMatch && it.track.id == videoId }) {
                                    instantItems.add(InstantSearchItem.SongMatch(track))
                                }
                            } else if (browseId != null && browseId.startsWith("MPREb") && title.isNotEmpty()) {
                                val parts = fullSub.split(" • ")
                                val artistName = if (parts.size >= 2) parts[1].trim() else "Album"
                                instantItems.add(
                                    InstantSearchItem.AlbumMatch(
                                        id = browseId,
                                        title = title,
                                        artist = artistName,
                                        artUri = thumbUrl
                                    )
                                )
                            } else if (browseId != null && (
                                    browseId.startsWith("VL") ||
                                    browseId.startsWith("PL") ||
                                    browseId.startsWith("RD") ||
                                    browseId.startsWith("MPSP")
                                ) && title.isNotEmpty()
                            ) {
                                instantItems.add(
                                    InstantSearchItem.PlaylistMatch(
                                        id = browseId,
                                        title = title,
                                        subtitle = fullSub.ifBlank { "Playlist" },
                                        thumbnailUrl = thumbUrl
                                    )
                                )
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "YTM search suggestions fallback: ${e.message}")
        }

        // Fallback for suggestions if empty
        if (suggestions.isEmpty()) {
            val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
            val url = "https://suggestqueries.google.com/complete/search?client=youtube&ds=yt&q=$encodedQuery&oe=utf-8"
            try {
                val response = sharedHttpClient.newCall(
                    okhttp3.Request.Builder().url(url).build()
                ).execute().body?.string() ?: ""

                val startIndex = response.indexOf("[[")
                val endIndex = response.lastIndexOf("]]")
                if (startIndex != -1 && endIndex != -1) {
                    val suggestionsJson = response.substring(startIndex, endIndex + 2)
                    val jsonArray = org.json.JSONArray(suggestionsJson)
                    for (i in 0 until jsonArray.length()) {
                        val sug = jsonArray.getJSONArray(i).getString(0)
                        if (!suggestions.contains(sug)) {
                            suggestions.add(sug)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get suggestions", e)
            }
        }

        SearchSuggestionsData(
            suggestions = suggestions,
            instantItems = instantItems
        )
    }

    suspend fun getStreamUrl(videoId: String, quality: AudioQuality, videoQuality: VideoQuality = VideoQuality.HIGH, isVideo: Boolean = false): String? =
        getStreamSpec(videoId, quality, videoQuality, isVideo)?.url

    suspend fun getStreamSpec(
        videoId: String,
        quality: AudioQuality,
        videoQuality: VideoQuality = VideoQuality.HIGH,
        isVideo: Boolean = false,
        excludeClients: Set<String> = emptySet(),
        allowManifests: Boolean = true,
        preferCompatH264: Boolean = true
    ): ResolvedStreamSpec? {
        val rawClients = when {
            isVideo -> listOf(
                Client.IOS,
                Client.ANDROID_VR,
                Client.TVHTML5,
                Client.ANDROID_EMBEDDED_PLAYER,
                Client.ANDROID,
                Client.WEB
            )
            quality == AudioQuality.HIGH_AAC -> listOf(
                Client.IOS,
                Client.ANDROID_MUSIC,
                Client.ANDROID_VR,
                Client.TVHTML5,
                Client.ANDROID_EMBEDDED_PLAYER,
                Client.WEB
            )
            else -> listOf(
                Client.ANDROID_MUSIC,
                Client.ANDROID_VR,
                Client.IOS,
                Client.TVHTML5,
                Client.ANDROID_EMBEDDED_PLAYER,
                Client.WEB
            )
        }

        val candidateClients = rawClients.filterNot { it.clientName in excludeClients }
            .ifEmpty { rawClients }
        // Try healthy non-cooled clients first; try cooled-down clients last only if all healthy fail.
        val orderedClients = candidateClients.sortedBy { if (isStreamSourceInCooldown(it.clientName)) 1 else 0 }
        for (client in orderedClients) {
            val spec = fetchStreamSpec(videoId, client, quality, videoQuality, isVideo, allowManifests, preferCompatH264)
            if (spec != null) {
                YouTubeStreamResolver.putResolvedSpec(spec)
                return spec
            }
            Log.d(TAG, "${client.clientName} failed, trying next...")
        }

        return null
    }

    private fun generateCPN(): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"
        return (1..16).map { chars.random() }.joinToString("")
    }

    private fun resolveDirectOrCipherUrl(format: AdaptiveFormat): String? = when {
        !format.url.isNullOrEmpty() -> format.url
        !format.signatureCipher.isNullOrEmpty() -> extractUrlFromCipher(format.signatureCipher)
        else -> null
    }

    private fun selectBestInnerTubeAudioFormat(
        audioFormats: List<AdaptiveFormat>,
        quality: AudioQuality
    ): AdaptiveFormat? {
        if (audioFormats.isEmpty()) return null
        val safeFormats = audioFormats.filter { format ->
            val codec = format.mimeType?.substringAfter("codecs=\"", "")?.substringBefore("\"")
            YouTubeStreamResolver.isAudioCodecSafeForDevice(format.mimeType, codec)
        }.ifEmpty { audioFormats }

        return when (quality) {
            AudioQuality.HIGH -> {
                safeFormats.maxByOrNull { format ->
                    YouTubeStreamResolver.scoreHighFidelityAudioStream(
                        bitrateBps = ((format.averageBitrate ?: format.bitrate) ?: 0L).toInt(),
                        isOpus = !isAacFormat(format),
                        itag = format.itag.toString().toIntOrNull()?.takeIf { it > 0 }
                    )
                }
            }
            AudioQuality.HIGH_AAC -> {
                safeFormats.filter(::isAacFormat)
                    .maxByOrNull { it.averageBitrate ?: it.bitrate ?: 0L }
                    ?: safeFormats.maxByOrNull { it.averageBitrate ?: it.bitrate ?: 0L }
            }
            AudioQuality.NORMAL -> {
                safeFormats.minByOrNull { kotlin.math.abs((it.averageBitrate ?: it.bitrate ?: 0L) - 128000L) }
            }
            AudioQuality.LOW -> {
                safeFormats.minByOrNull { kotlin.math.abs((it.averageBitrate ?: it.bitrate ?: 0L) - 48000L) }
            }
        }
    }

    private suspend fun fetchStreamSpec(
        videoId: String,
        client: Client,
        quality: AudioQuality,
        videoQuality: VideoQuality,
        isVideo: Boolean,
        allowManifests: Boolean = true,
        preferCompatH264: Boolean = true
    ): ResolvedStreamSpec? {
        Log.d(TAG, "Fetching stream for videoId: $videoId using client: ${client.clientName}")

        val json = JSONObject().apply {
            put("context", getContext(client))
            put("videoId", videoId)
            put("cpn", generateCPN())
            put("playbackContext", JSONObject().apply {
                put("contentPlaybackContext", JSONObject().apply {
                    put("signatureTimestamp", 20252)
                    put("visid_sent", 1)
                })
            })
        }

        val requestBody = json.toString().toRequestBody("application/json".toMediaType())

        return try {
            val response = apiService.getPlayer(requestBody, getHeaders(client))
            val formats = response.streamingData?.adaptiveFormats
            val status = response.playabilityStatus?.status
            val reason = response.playabilityStatus?.reason

            response.responseContext?.visitorData?.let {
                cachedVisitorData = it
            }

            Log.d(TAG, "[${client.clientName}] Status: $status, Reason: $reason, Formats: ${formats?.size ?: 0}")

            val hasManifest = !response.streamingData?.hlsManifestUrl.isNullOrEmpty() ||
                !response.streamingData?.dashManifestUrl.isNullOrEmpty()
            if (formats.isNullOrEmpty() && response.streamingData?.formats.isNullOrEmpty() && !hasManifest) {
                return null
            }

            if (isVideo) {
                if (allowManifests) {
                    val hlsUrl = response.streamingData?.hlsManifestUrl
                    if (!hlsUrl.isNullOrEmpty()) {
                        Log.d(TAG, "[${client.clientName}] Selected HLS Manifest for Video")
                        return ResolvedStreamSpec(
                            videoId = videoId,
                            isVideo = true,
                            url = hlsUrl,
                            container = StreamContainer.HLS,
                            sourceClient = client.clientName,
                            mimeType = "application/x-mpegURL",
                            expiresAtMs = YouTubeStreamResolver.parseExpiresAtMs(hlsUrl)
                        )
                    }
                    val dashUrl = response.streamingData?.dashManifestUrl
                    if (!dashUrl.isNullOrEmpty()) {
                        Log.d(TAG, "[${client.clientName}] Selected DASH Manifest for Video")
                        return ResolvedStreamSpec(
                            videoId = videoId,
                            isVideo = true,
                            url = dashUrl,
                            container = StreamContainer.DASH,
                            sourceClient = client.clientName,
                            mimeType = "application/dash+xml",
                            expiresAtMs = YouTubeStreamResolver.parseExpiresAtMs(dashUrl)
                        )
                    }
                }

                // Pair adaptive video-only stream (H.264/VP9 capped to VideoQuality) + compatible audio
                val resolvedAudioCandidates = formats.orEmpty()
                    .filter { it.mimeType?.contains("audio", ignoreCase = true) == true }
                    .mapNotNull { af -> resolveDirectOrCipherUrl(af)?.let { af to it } }
                val adaptiveVideoCandidates = formats.orEmpty()
                    .filter { it.mimeType?.contains("video", ignoreCase = true) == true }
                    .mapNotNull { vf ->
                        val vUrl = resolveDirectOrCipherUrl(vf) ?: return@mapNotNull null
                        val codec = vf.mimeType?.substringAfter("codecs=\"", "")?.substringBefore("\"")
                        YouTubeStreamResolver.VideoCandidate(
                            item = vf to vUrl,
                            height = vf.height ?: 0,
                            mimeType = vf.mimeType,
                            codec = codec,
                            bitrate = vf.averageBitrate ?: vf.bitrate ?: 0L,
                            fps = vf.fps ?: 30
                        )
                    }

                val bestAdaptiveVideo = YouTubeStreamResolver.selectBestVideoCandidate(
                    candidates = adaptiveVideoCandidates,
                    quality = videoQuality,
                    preferCompatH264 = preferCompatH264
                )
                if (bestAdaptiveVideo != null && resolvedAudioCandidates.isNotEmpty()) {
                    val (vf, videoUrl) = bestAdaptiveVideo.item
                    val preferAac = bestAdaptiveVideo.mimeType?.contains("mp4", ignoreCase = true) == true
                    val audioFormatsOnly = resolvedAudioCandidates.map { it.first }
                    val bestAudio = selectBestInnerTubeAudioFormat(
                        audioFormats = audioFormatsOnly,
                        quality = if (preferAac) AudioQuality.HIGH_AAC else AudioQuality.HIGH
                    )
                    val audioUrl = bestAudio?.let { chosen ->
                        resolvedAudioCandidates.firstOrNull { it.first === chosen }?.second
                    }
                    if (!audioUrl.isNullOrEmpty()) {
                        Log.d(
                            TAG,
                            "[${client.clientName}] Selected MERGED_ADAPTIVE video: ${bestAdaptiveVideo.height}p (${bestAdaptiveVideo.codec ?: vf.mimeType})"
                        )
                        return ResolvedStreamSpec(
                            videoId = videoId,
                            isVideo = true,
                            url = videoUrl,
                            audioUrl = audioUrl,
                            container = StreamContainer.MERGED_ADAPTIVE,
                            sourceClient = client.clientName,
                            mimeType = vf.mimeType?.substringBefore(";")?.trim(),
                            codec = bestAdaptiveVideo.codec,
                            itag = vf.itag.toString().toIntOrNull()?.takeIf { it > 0 },
                            height = bestAdaptiveVideo.height,
                            expiresAtMs = minOf(
                                YouTubeStreamResolver.parseExpiresAtMs(videoUrl),
                                YouTubeStreamResolver.parseExpiresAtMs(audioUrl)
                            )
                        )
                    }
                }

                // Fallback: muxed progressive video+audio MP4
                val muxedCandidates = response.streamingData?.formats.orEmpty()
                    .filter { it.mimeType?.contains("video", ignoreCase = true) == true }
                    .mapNotNull { vf ->
                        val vUrl = resolveDirectOrCipherUrl(vf) ?: return@mapNotNull null
                        val codec = vf.mimeType?.substringAfter("codecs=\"", "")?.substringBefore("\"")
                        YouTubeStreamResolver.VideoCandidate(
                            item = vf to vUrl,
                            height = vf.height ?: 0,
                            mimeType = vf.mimeType,
                            codec = codec,
                            bitrate = vf.averageBitrate ?: vf.bitrate ?: 0L,
                            fps = vf.fps ?: 30
                        )
                    }
                val bestMuxed = YouTubeStreamResolver.selectBestVideoCandidate(
                    candidates = muxedCandidates,
                    quality = videoQuality,
                    preferCompatH264 = preferCompatH264
                )
                if (bestMuxed != null) {
                    val (vf, videoUrl) = bestMuxed.item
                    Log.d(TAG, "[${client.clientName}] Selected PROGRESSIVE video: ${bestMuxed.height}p")
                    return ResolvedStreamSpec(
                        videoId = videoId,
                        isVideo = true,
                        url = videoUrl,
                        container = StreamContainer.PROGRESSIVE,
                        sourceClient = client.clientName,
                        mimeType = vf.mimeType?.substringBefore(";")?.trim(),
                        codec = bestMuxed.codec,
                        itag = vf.itag.toString().toIntOrNull()?.takeIf { it > 0 },
                        height = bestMuxed.height,
                        expiresAtMs = YouTubeStreamResolver.parseExpiresAtMs(videoUrl)
                    )
                }

                Log.w(TAG, "[${client.clientName}] No playable video format found, trying next client")
                return null
            }

            // Audio resolution
            val audioFormats = formats?.filter { it.mimeType?.contains("audio", ignoreCase = true) == true }
                ?: emptyList()
            val resolvedAudioWithUrls = audioFormats.mapNotNull { af ->
                resolveDirectOrCipherUrl(af)?.let { af to it }
            }
            if (resolvedAudioWithUrls.isEmpty()) return null

            val bestFormat = selectBestInnerTubeAudioFormat(resolvedAudioWithUrls.map { it.first }, quality)
                ?: return null
            val finalUrl = resolvedAudioWithUrls.firstOrNull { it.first === bestFormat }?.second ?: return null

            val resolvedBps = com.example.ecodot.ui.components.player.PlayerStyleMath.normalizeBitrateBps(
                ((bestFormat.averageBitrate ?: bestFormat.bitrate) ?: 0L).toInt()
            )
            val codecName = bestFormat.mimeType
                ?.substringAfter("codecs=\"", "")
                ?.substringBefore("\"")
                ?.takeIf { it.isNotEmpty() }
                ?: bestFormat.mimeType
            val parsedItag = bestFormat.itag.toString().toIntOrNull()?.takeIf { it > 0 }
            if (resolvedBps > 0) {
                com.example.ecodot.data.remote.YouTubeStreamResolver.resolvedAudioTelemetry[videoId] =
                    com.example.ecodot.data.remote.ResolvedAudioTelemetry(
                        bitrateBps = resolvedBps,
                        sampleRateHz = 48_000,
                        codec = codecName,
                        mimeType = bestFormat.mimeType?.substringBefore(";")?.trim(),
                        itag = parsedItag
                    )
            }
            Log.d(TAG, "[${client.clientName}] Selected bitrate: ${bestFormat.bitrate}")
            ResolvedStreamSpec(
                videoId = videoId,
                isVideo = false,
                url = finalUrl,
                container = StreamContainer.PROGRESSIVE,
                sourceClient = client.clientName,
                mimeType = bestFormat.mimeType?.substringBefore(";")?.trim(),
                codec = codecName,
                itag = parsedItag,
                expiresAtMs = YouTubeStreamResolver.parseExpiresAtMs(finalUrl),
                audioQuality = quality
            )
        } catch (e: retrofit2.HttpException) {
            if (e.code() == 400 || e.code() == 429) {
                markStreamSourceFailed(client.clientName)
            }
            val errorBody = e.response()?.errorBody()?.string()
            Log.e(TAG, "[${client.clientName}] getPlayer failed with body: $errorBody", e)
            null
        } catch (e: Exception) {
            Log.e(TAG, "[${client.clientName}] getPlayer failed", e)
            null
        }
    }



    private fun isAacFormat(format: AdaptiveFormat): Boolean {
        val mime = format.mimeType?.lowercase().orEmpty()
        return mime.contains("mp4a") ||
            mime.contains("audio/mp4") ||
            format.itag in setOf(139, 140, 141)
    }

    private fun extractUrlFromCipher(cipher: String): String? {
        return try {
            val parts = cipher.split("&")
            var url: String? = null
            var s: String? = null
            
            parts.forEach {
                val keyValue = it.split("=")
                if (keyValue.size == 2) {
                    val key = keyValue[0]
                    val value = URLDecoder.decode(keyValue[1], "UTF-8")
                    when (key) {
                        "url" -> url = value
                        "s" -> s = value
                    }
                }
            }
            
            if (url != null && s != null) {
                // We do NOT implement the YouTube signature deciphering algorithm.
                // Returning a URL with just &sig=$s will result in an HTTP 403 Forbidden.
                // We MUST return null here to force the repository to fallback to another client
                // (like TVHTML5) which might provide a direct URL without signature cipher.
                Log.w(TAG, "Signature deciphering required. Returning null to force client fallback.")
                null
            } else if (url != null) {
                url
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing cipher", e)
            null
        }
    }

    override suspend fun getArtistDetails(artistId: String): YouTubeBrowseResponse? {
        val client = Client.WEB_REMIX
        val json = JSONObject().apply {
            put("context", getContext(client))
            put("browseId", artistId)
        }
        val requestBody = json.toString().toRequestBody("application/json".toMediaType())
        return try {
            apiService.browse(requestBody, getHeaders(client))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get artist details", e)
            null
        }
    }

    /**
     * Two-step album fetch (the approach used by SimpMusic/ytmusicapi):
     * Step 1: Browse `MPREb_*` → get album header info + audioPlaylistId (OLAK5uy_...)
     * Step 2: Browse `VL` + audioPlaylistId → fetch tracks from the playlist container
     * Returns a pair of (headerJson, tracksJson) raw strings for the ViewModel to parse.
     */
    /**
     * Two-step album fetch with full continuation pagination:
     * Step 1: Browse `MPREb_*` (or normalized `VL*`) → get album header info + audioPlaylistId
     * Step 2: Browse `VL` + audioPlaylistId → fetch ALL tracks across continuation pages
     * Keeps whichever track source (Step 1 vs Step 2) yields the richer tracklist and falls back
     * across InnerTube clients if a client returns 0 tracks or fails.
     */
    suspend fun getAlbumJsonBundle(albumId: String): Pair<String, List<String>>? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val decodedId = AlbumParser.decodeAlbumId(albumId)
        if (decodedId.isBlank()) return@withContext null

        val apiKey = YouTubeApiService.API_KEY
        val httpClient = sharedHttpClient
        val clientsToTry = listOf(
            Client.WEB_REMIX,
            Client.IOS,
            Client.ANDROID_MUSIC,
            Client.WEB
        )

        var lastExceptionMessage = "Unknown error"
        var bestFallback: Pair<String, List<String>>? = null
        var bestFallbackTrackCount = -1
        val normalizedBrowseId = AlbumParser.toBrowseId(decodedId)

        fun executeBrowse(client: Client, browseId: String? = null, continuation: String? = null): String? {
            val bodyJson = JSONObject().apply {
                put("context", getContext(client))
                if (!browseId.isNullOrBlank()) put("browseId", browseId)
                if (!continuation.isNullOrBlank()) put("continuation", continuation)
            }
            val url = if (!continuation.isNullOrBlank()) {
                val enc = java.net.URLEncoder.encode(continuation, "UTF-8")
                "https://music.youtube.com/youtubei/v1/browse?key=$apiKey&continuation=$enc&prettyPrint=false"
            } else {
                "https://music.youtube.com/youtubei/v1/browse?key=$apiKey&prettyPrint=false"
            }
            val req = okhttp3.Request.Builder()
                .url(url)
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .apply { getHeaders(client).forEach { (k, v) -> header(k, v) } }
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "Album browse HTTP ${resp.code} for client=${client.clientName} browseId=$browseId cont=${!continuation.isNullOrBlank()}")
                    return null
                }
                return resp.body?.string()
            }
        }

        fun fetchAllPages(client: Client, initialRaw: String, maxPages: Int = 15): List<String> {
            val pages = mutableListOf(initialRaw)
            val visitedTokens = mutableSetOf<String>()
            var currentJson = runCatching { JSONObject(initialRaw) }.getOrNull() ?: return pages
            var pageCount = 0
            while (pageCount < maxPages) {
                val nextToken = AlbumParser.extractContinuationTokens(currentJson)
                    .firstOrNull { visitedTokens.add(it) } ?: break
                val nextRaw = executeBrowse(client = client, continuation = nextToken) ?: break
                val nextObj = runCatching { JSONObject(nextRaw) }.getOrNull() ?: break
                pages.add(nextRaw)
                currentJson = nextObj
                pageCount++
            }
            return pages
        }

        for (client in clientsToTry) {
            try {
                val step1Raw = executeBrowse(client = client, browseId = normalizedBrowseId) ?: continue
                Log.d(TAG, "Album Step1 with ${client.clientName}: ${step1Raw.length} bytes, albumId=$decodedId")

                val albumObj = JSONObject(step1Raw)
                if (!albumObj.has("header") && !albumObj.has("contents") && !albumObj.has("microformat")) {
                    Log.w(TAG, "Album Step1 invalid response with ${client.clientName}, keys: ${albumObj.keys().asSequence().toList()}")
                    continue
                }

                // Paginate Step 1 directly (handles albums/playlists where tracks are already in Step 1)
                val step1Pages = fetchAllPages(client, step1Raw)
                val step1Parsed = AlbumParser.parseAlbumJsonBundle(decodedId, step1Raw, step1Pages)
                val step1TrackCount = step1Parsed?.tracks?.size ?: 0

                if (client == Client.ANDROID_MUSIC) {
                    if (step1TrackCount > 0) {
                        Log.d(TAG, "Album Step1 succeeded with ANDROID_MUSIC: $step1TrackCount tracks")
                        return@withContext Pair(step1Raw, step1Pages)
                    }
                    if (step1TrackCount > bestFallbackTrackCount) {
                        bestFallback = Pair(step1Raw, step1Pages)
                        bestFallbackTrackCount = step1TrackCount
                    }
                    continue
                }

                // Step 2: Fetch scoped VL<audioPlaylistId> only if distinct from normalizedBrowseId
                val audioPlaylistId = AlbumParser.extractAudioPlaylistId(albumObj)
                var chosenPages = step1Pages
                var chosenTrackCount = step1TrackCount

                if (!audioPlaylistId.isNullOrBlank()) {
                    val vlBrowseId = AlbumParser.toBrowseId(audioPlaylistId)
                    if (!vlBrowseId.equals(normalizedBrowseId, ignoreCase = true)) {
                        val step2Raw = executeBrowse(client = client, browseId = vlBrowseId)
                        if (step2Raw != null) {
                            Log.d(TAG, "Album Step2 with ${client.clientName}: ${step2Raw.length} bytes, vl=$vlBrowseId")
                            val step2Pages = fetchAllPages(client, step2Raw)
                            val step2Parsed = AlbumParser.parseAlbumJsonBundle(decodedId, step1Raw, step2Pages)
                            val step2TrackCount = step2Parsed?.tracks?.size ?: 0
                            // Prefer Step 2 when it returns at least as many tracks as Step 1 (it often carries
                            // full durations / playlist thumbnails); never let an empty Step 2 overwrite Step 1.
                            if (step2TrackCount > 0 && step2TrackCount >= step1TrackCount) {
                                chosenPages = step2Pages
                                chosenTrackCount = step2TrackCount
                            }
                        }
                    }
                }

                if (chosenTrackCount > 0) {
                    Log.d(TAG, "Album loaded with ${client.clientName}: $chosenTrackCount tracks across ${chosenPages.size} page(s)")
                    return@withContext Pair(step1Raw, chosenPages)
                }

                if (chosenTrackCount > bestFallbackTrackCount) {
                    bestFallback = Pair(step1Raw, chosenPages)
                    bestFallbackTrackCount = chosenTrackCount
                }
                Log.w(TAG, "Album client ${client.clientName} returned 0 tracks for $decodedId; trying next client")
            } catch (e: Exception) {
                lastExceptionMessage = e.message ?: e.toString()
                Log.e(TAG, "getAlbumJsonBundle failed for client ${client.clientName}: $lastExceptionMessage")
            }
        }

        if (bestFallback != null) {
            return@withContext bestFallback
        }

        Log.e(TAG, "All clients failed to fetch album details for $decodedId. Last error: $lastExceptionMessage")
        throw Exception("API Error: $lastExceptionMessage")
    }

    override suspend fun getAlbumJsonPair(albumId: String): Pair<String, String>? {
        val bundle = getAlbumJsonBundle(albumId) ?: return null
        return Pair(bundle.first, bundle.second.firstOrNull() ?: bundle.first)
    }

    // Keep getRawAlbumJson for backward compat (now just wraps step1)
    suspend fun getRawAlbumJson(albumId: String): String? {
        return getAlbumJsonPair(albumId)?.first
    }


    /**
     * Fetches rich video metadata: view count, likes, description, codec info.
     * Uses the player endpoint (already called for stream URL) which returns videoDetails,
     * and parses the best audio format for codec/bitrate/itag.
     */
    suspend fun fetchVideoInfo(
        videoId: String,
        preferredQuality: AudioQuality = AudioQuality.HIGH
    ): VideoInfo? = withContext(Dispatchers.IO) {
        val telemetry = com.example.ecodot.data.remote.YouTubeStreamResolver.resolvedAudioTelemetry[videoId]
        val newPipeMeta = runCatching {
            streamResolver.resolveTrackMetadata(videoId, preferredQuality)
        }.getOrNull()

        val innerTubeMeta = if (newPipeMeta == null || newPipeMeta.viewCountRaw <= 0L) {
            runCatching { fetchVideoInfoInnerTubeFallback(videoId, preferredQuality) }.getOrNull()
        } else {
            null
        }

        val base = newPipeMeta ?: innerTubeMeta
        if (base != null) {
            val activeBitrate = telemetry?.bitrateBps?.takeIf { it > 0 }?.let {
                com.example.ecodot.ui.components.player.PlayerStyleMath.formatBitrateKbpsLabel(it)
            }
            val baseBitrateNormalized = base.bitrate.replace(",", "").substringBefore(" ").toIntOrNull()
                ?.takeIf { it > 0 }
                ?.let { raw ->
                    com.example.ecodot.ui.components.player.PlayerStyleMath.formatBitrateKbpsLabel(
                        com.example.ecodot.ui.components.player.PlayerStyleMath.normalizeBitrateBps(raw)
                    )
                }
                ?: base.bitrate.takeIf { it.isNotBlank() && it != "0" && it != "—" }

            val resolvedSampleRate = telemetry?.sampleRateHz?.takeIf { it > 0 }?.let { hz ->
                val khz = hz / 1000.0
                if (hz % 1000 == 0) "${hz / 1000} kHz" else "%.1f kHz".format(java.util.Locale.US, khz)
            } ?: base.sampleRate.takeIf { it.isNotBlank() } ?: "48 kHz"

            val parsedInnerViews = innerTubeMeta?.viewCount?.filter(Char::isDigit)?.toLongOrNull() ?: -1L
            val parsedBaseViews = base.viewCount.filter(Char::isDigit).toLongOrNull() ?: -1L
            val mergedViewsRaw = maxOf(
                base.viewCountRaw,
                innerTubeMeta?.viewCountRaw ?: -1L,
                if (parsedInnerViews > 0L) parsedInnerViews else -1L,
                if (parsedBaseViews > 0L) parsedBaseViews else -1L
            )
            val mergedViews = if (base.viewCount != "0" && base.viewCount != "—" && base.viewCount.isNotBlank()) {
                base.viewCount
            } else {
                innerTubeMeta?.viewCount?.takeIf { it.isNotBlank() && it != "0" } ?: base.viewCount
            }
            val mergedLikesRaw = maxOf(base.likeCountRaw, innerTubeMeta?.likeCountRaw ?: -1L)
            val mergedLikes = if (base.likeCountRaw > 0L) base.likeCount else (innerTubeMeta?.likeCount ?: base.likeCount)
            val mergedCodec = telemetry?.codec?.takeIf { it.isNotBlank() }
                ?: base.codec.takeIf { it.isNotBlank() && it != "—" }
                ?: innerTubeMeta?.codec
                ?: "—"
            val mergedMime = telemetry?.mimeType?.takeIf { it.isNotBlank() }
                ?: base.mimeType.takeIf { it.isNotBlank() && it != "—" }
                ?: innerTubeMeta?.mimeType
                ?: "—"
            val mergedItag = telemetry?.itag?.takeIf { it > 0 }?.toString()
                ?: base.itag.takeIf { it.isNotBlank() && it != "0" && it != "—" }
                ?: innerTubeMeta?.itag?.takeIf { it.isNotBlank() && it != "0" && it != "—" }
                ?: "—"
            val mergedDesc = base.description.takeIf { it.isNotBlank() }
                ?: innerTubeMeta?.description.orEmpty()
            val mergedChannel = base.channelName.takeIf { it.isNotBlank() }
                ?: innerTubeMeta?.channelName.orEmpty()
            val mergedDuration = base.durationSeconds.takeIf { it.isNotBlank() && it != "—" }
                ?: innerTubeMeta?.durationSeconds
                ?: "—"

            return@withContext base.copy(
                description = mergedDesc,
                viewCount = mergedViews,
                likeCount = mergedLikes,
                codec = mergedCodec,
                mimeType = mergedMime,
                bitrate = activeBitrate ?: baseBitrateNormalized ?: "—",
                itag = mergedItag,
                durationSeconds = mergedDuration,
                sampleRate = resolvedSampleRate,
                channelName = mergedChannel,
                likeCountRaw = mergedLikesRaw,
                viewCountRaw = mergedViewsRaw
            )
        }
        null
    }

    private suspend fun fetchVideoInfoInnerTubeFallback(
        videoId: String,
        preferredQuality: AudioQuality = AudioQuality.HIGH
    ): VideoInfo? {
        return try {
            val client = if (preferredQuality == AudioQuality.HIGH_AAC) Client.ANDROID_MUSIC else Client.WEB_REMIX
            val json = JSONObject().apply {
                put("context", getContext(client))
                put("videoId", videoId)
                put("cpn", generateCPN())
                put("playbackContext", JSONObject().apply {
                    put("contentPlaybackContext", JSONObject().apply {
                        put("signatureTimestamp", 20252)
                    })
                })
            }
            val requestBody = json.toString().toRequestBody("application/json".toMediaType())
            val response = apiService.getPlayer(requestBody, getHeaders(client))

            val details = response.videoDetails
            val formats = response.streamingData?.adaptiveFormats
            val audioCandidates = formats?.filter { it.mimeType?.contains("audio") == true }.orEmpty()

            // Match audio format to active quality setting (High AAC vs Opus/Normal/Low)
            val bestAudio = when (preferredQuality) {
                AudioQuality.HIGH_AAC -> {
                    audioCandidates.filter(::isAacFormat).maxByOrNull { it.averageBitrate ?: it.bitrate ?: 0L }
                        ?: audioCandidates.maxByOrNull { it.averageBitrate ?: it.bitrate ?: 0L }
                }
                AudioQuality.NORMAL -> {
                    audioCandidates.minByOrNull { kotlin.math.abs((it.averageBitrate ?: it.bitrate ?: 0L) - 128000L) }
                }
                AudioQuality.LOW -> {
                    audioCandidates.minByOrNull { kotlin.math.abs((it.averageBitrate ?: it.bitrate ?: 0L) - 48000L) }
                }
                AudioQuality.HIGH -> {
                    audioCandidates.maxByOrNull { format ->
                        YouTubeStreamResolver.scoreHighFidelityAudioStream(
                            bitrateBps = ((format.averageBitrate ?: format.bitrate) ?: 0L).toInt(),
                            isOpus = !isAacFormat(format),
                            itag = format.itag.toString().toIntOrNull()?.takeIf { it > 0 }
                        )
                    }
                }
            }

            val rawMime   = bestAudio?.mimeType ?: "audio/webm"
            val codec     = Regex("codecs=\"([^\"]+)\"").find(rawMime)?.groupValues?.getOrNull(1) ?: "opus"
            val mimeClean = rawMime.substringBefore(";").trim()
            val bitrate   = bestAudio?.averageBitrate ?: bestAudio?.bitrate ?: 0L
            val itag      = bestAudio?.itag?.toString() ?: "—"

            // View count: in videoDetails as "viewCount" string
            // We parse it manually from the raw JSON because Moshi model doesn't include it yet
            val rawJson = JSONObject(json.toString())  // re-use same body for parsing trick
            // Re-fetch raw to get viewCount from response JSON
            val rawResponse = sharedHttpClient.newCall(
                okhttp3.Request.Builder()
                    .url("https://music.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .post(requestBody)
                    .apply { getHeaders(client).forEach { (k, v) -> header(k, v) } }
                    .build()
            ).execute().body?.string() ?: "{}"

            val playerObj   = JSONObject(rawResponse)
            val detailsObj  = playerObj.optJSONObject("videoDetails")
            val viewCount   = detailsObj?.optString("viewCount", "0") ?: "0"
            val rawDesc     = detailsObj?.optString("shortDescription", "") ?: ""
            val authorName  = detailsObj?.optString("author", details?.author ?: "Unknown") ?: "Unknown"
            val title       = detailsObj?.optString("title", details?.title ?: "") ?: ""

            // Format view count with commas
            val formattedViews = try {
                "%,d".format(viewCount.toLong())
            } catch (e: Exception) { viewCount }

            val durationSec = detailsObj?.optString("lengthSeconds", "0")?.toLongOrNull() ?: 0L
            val durFormatted = "%d:%02d".format(durationSec / 60, durationSec % 60)

            VideoInfo(
                videoId       = videoId,
                title         = title.ifEmpty { details?.title ?: "" },
                artist        = authorName,
                album         = "",
                viewCount     = formattedViews,
                likeCount     = "—",            // YouTube hides likes in API responses
                description   = rawDesc,
                mimeType      = mimeClean,
                codec         = codec,
                bitrate       = com.example.ecodot.ui.components.player.PlayerStyleMath.formatBitrateKbpsLabel(bitrate.toInt()) ?: "—",
                itag          = itag,
                durationSeconds = durFormatted
            )
        } catch (e: Exception) {
            Log.e(TAG, "fetchVideoInfo failed for $videoId", e)
            null
        }
    }

    suspend fun getYouTubeLyrics(videoId: String): String? {
        val client = Client.WEB_REMIX
        val json = JSONObject().apply {
            put("context", getContext(client))
            put("videoId", videoId)
        }
        val requestBody = json.toString().toRequestBody("application/json".toMediaType())
        
        return try {
            val responseString = apiService.getNext(requestBody, getHeaders(client)).string()
            val nextObj = JSONObject(responseString)
            
            // Extract lyricsBrowseId
            var lyricsBrowseId: String? = null
            val tabs = nextObj.optJSONObject("contents")
                ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
                ?.optJSONObject("tabbedRenderer")
                ?.optJSONObject("watchNextTabbedResultsRenderer")
                ?.optJSONArray("tabs")
            
            if (tabs != null) {
                for (i in 0 until tabs.length()) {
                    val tabRenderer = tabs.optJSONObject(i)?.optJSONObject("tabRenderer")
                    if (tabRenderer?.optString("title")?.lowercase() == "lyrics") {
                        lyricsBrowseId = tabRenderer.optJSONObject("endpoint")
                            ?.optJSONObject("browseEndpoint")
                            ?.optString("browseId")
                        break
                    }
                }
            }
            
            if (lyricsBrowseId == null) return null
            
            val browseJson = JSONObject().apply {
                put("context", getContext(client))
                put("browseId", lyricsBrowseId)
            }
            val browseBody = browseJson.toString().toRequestBody("application/json".toMediaType())
            val browseResponse = apiService.browse(browseBody, getHeaders(client))
            
            // Extract lyrics text from browse response
            val lyricsText = browseResponse.contents?.sectionListRenderer?.contents?.getOrNull(0)
                ?.musicDescriptionShelfRenderer?.description?.runs?.getOrNull(0)?.text
                
            lyricsText
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get YT lyrics for $videoId", e)
            null
        }
    }
    
    // Add getHomeFeed (backwards-compatible wrapper using rich raw InnerTube parser)
    override suspend fun getHomeFeed(params: String?): List<HomeSection> =
        getHomeFeedPage(params = params).sections

    private fun countryNameToGlCode(country: String): String =
        ChartCountryCatalog.toGlCode(country)

    private suspend fun executeBrowseRaw(
        browseId: String? = null,
        params: String? = null,
        continuation: String? = null,
        glOverride: String? = null,
        resetVisitorData: Boolean = false,
        formDataSelectedValues: List<String>? = null
    ): String? = withContext(Dispatchers.IO) {
        if (resetVisitorData) {
            cachedVisitorData = null
        }
        val client = Client.WEB_REMIX
        val contextObj = getContext(client)
        if (!glOverride.isNullOrBlank()) {
            contextObj.optJSONObject("client")?.put("gl", glOverride)
        }
        val json = JSONObject().apply {
            put("context", contextObj)
            if (!browseId.isNullOrBlank()) put("browseId", browseId)
            if (!params.isNullOrBlank()) put("params", params)
            if (!continuation.isNullOrBlank()) put("continuation", continuation)
            if (!formDataSelectedValues.isNullOrEmpty()) {
                put("formData", JSONObject().put("selectedValues", JSONArray(formDataSelectedValues)))
            }
        }
        val url = if (!continuation.isNullOrBlank()) {
            "https://music.youtube.com/youtubei/v1/browse?ctoken=$continuation&continuation=$continuation&type=next&key=${YouTubeApiService.API_KEY}&prettyPrint=false"
        } else {
            "https://music.youtube.com/youtubei/v1/browse?key=${YouTubeApiService.API_KEY}&prettyPrint=false"
        }
        try {
            val request = okhttp3.Request.Builder()
                .url(url)
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .apply { getHeaders(client).forEach { (k, v) -> header(k, v) } }
                .build()
            sharedHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w("MusicRepository", "Browse HTTP ${resp.code} for $browseId / cont=${continuation != null}")
                    return@withContext null
                }
                resp.body?.string()
            }
        } catch (e: Exception) {
            Log.e("MusicRepository", "executeBrowseRaw failed for $browseId", e)
            null
        }
    }

    suspend fun getHomeFeedPage(
        params: String? = null,
        continuation: String? = null,
        country: String? = null,
        resetVisitorData: Boolean = false
    ): HomeFeedPage = withContext(Dispatchers.IO) {
        val gl = country?.let(::countryNameToGlCode)?.takeIf { it != "ZZ" }
        val raw = executeBrowseRaw(
            browseId = if (continuation == null) "FEmusic_home" else null,
            params = if (continuation == null) params else null,
            continuation = continuation,
            glOverride = gl,
            resetVisitorData = resetVisitorData
        )
        if (!raw.isNullOrBlank()) {
            val parsed = YouTubeParser.parseHomeFeedRaw(raw)
            parsed.visitorData?.let { cachedVisitorData = it }
            if (parsed.sections.isNotEmpty() || continuation != null) {
                return@withContext parsed
            }
        }
        if (continuation == null) {
            // Fallback to typed Retrofit call if raw call yielded empty
            try {
                val client = Client.WEB_REMIX
                val json = JSONObject().apply {
                    put("context", getContext(client))
                    put("browseId", "FEmusic_home")
                    if (!params.isNullOrBlank()) put("params", params)
                }
                val requestBody = json.toString().toRequestBody("application/json".toMediaType())
                val response = apiService.browse(requestBody, getHeaders(client))
                HomeFeedPage(sections = YouTubeParser.parseHomeFeed(response))
            } catch (e: Exception) {
                Log.e("MusicRepository", "Fallback getHomeFeed failed", e)
                HomeFeedPage(emptyList())
            }
        } else {
            HomeFeedPage(emptyList())
        }
    }

    suspend fun getNewReleasesSections(country: String? = null): List<HomeSection> = withContext(Dispatchers.IO) {
        val gl = country?.let(::countryNameToGlCode)?.takeIf { it != "ZZ" }
        val raw = executeBrowseRaw(browseId = "FEmusic_new_releases", glOverride = gl) ?: return@withContext emptyList()
        YouTubeParser.parseHomeFeedRaw(raw).sections
    }

    suspend fun getMoodsAndGenres(country: String? = null): HomeMoodsData = withContext(Dispatchers.IO) {
        val gl = country?.let(::countryNameToGlCode)?.takeIf { it != "ZZ" }
        val raw = executeBrowseRaw(
            browseId = "FEmusic_moods_and_genres",
            glOverride = gl
        ) ?: return@withContext HomeMoodsData()
        YouTubeParser.parseMoodsAndGenresRaw(raw)
    }

    suspend fun getChartsForCountry(country: String): HomeChartData = withContext(Dispatchers.IO) {
        val resolved = ChartCountryCatalog.resolve(country)
        val glCode = resolved.glCode
        val raw = executeBrowseRaw(
            browseId = "FEmusic_charts",
            params = if (glCode == "ZZ") "ggMGCgQIAhAB" else null,
            glOverride = if (glCode == "ZZ") "US" else glCode,
            resetVisitorData = true,
            formDataSelectedValues = listOf(glCode)
        )
        var parsed = if (!raw.isNullOrBlank()) {
            YouTubeParser.parseChartsRaw(raw, resolved.name)
        } else {
            HomeChartData(countryName = resolved.name)
        }
        if (parsed.topPodcasts.isEmpty()) {
            val podItems = searchYouTubePodcasts(
                if (glCode == "ZZ") "top podcasts" else "${resolved.name} top podcasts"
            )
            if (podItems.isNotEmpty()) {
                val mapped = podItems.take(12).mapIndexed { idx, item ->
                    HomeChartPodcast(
                        rank = "${idx + 1}",
                        title = item.title,
                        host = item.subtitle.ifBlank { "Podcast Show" },
                        thumbnailUrl = item.thumbnailUrl,
                        browseId = item.id
                    )
                }
                parsed = parsed.copy(topPodcasts = mapped)
            }
        }
        if (parsed.videoCharts.isNotEmpty() || parsed.topArtists.isNotEmpty() || parsed.chartPlaylists.isNotEmpty() || parsed.topPodcasts.isNotEmpty()) {
            return@withContext parsed
        }
        HomeChartData(countryName = resolved.name)
    }

    /**
     * Builds localized Home discovery shelves derived from the selected region's live
     * YouTube Music Charts (trending tracks, top artists, chart playlists, and regional mixes).
     */
    suspend fun getRegionalFeedForCountry(
        country: String,
        charts: HomeChartData
    ): Pair<List<HomeSection>, List<Track>> = withContext(Dispatchers.IO) {
        val resolved = ChartCountryCatalog.resolve(country)
        if (resolved.glCode == "ZZ") return@withContext emptyList<HomeSection>() to emptyList()

        coroutineScope {
            val preferredVideoChart = charts.videoCharts.firstOrNull {
                it.title.contains("Trending", ignoreCase = true)
            } ?: charts.videoCharts.firstOrNull()

            val secondaryChart = charts.videoCharts.firstOrNull { it.id != preferredVideoChart?.id }
                ?: charts.chartPlaylists.firstOrNull()

            val primaryTracksDeferred = async {
                val browseId = preferredVideoChart?.id?.takeIf { it.isNotBlank() } ?: return@async emptyList()
                runCatching { browseCategorySections(browseId) }
                    .getOrDefault(emptyList())
                    .flatMap { it.items }
                    .distinctBy { it.id }
                    .take(24)
            }

            val secondaryTracksDeferred = async {
                val browseId = secondaryChart?.id?.takeIf { it.isNotBlank() } ?: return@async emptyList()
                runCatching { browseCategorySections(browseId) }
                    .getOrDefault(emptyList())
                    .flatMap { it.items }
                    .distinctBy { it.id }
                    .take(18)
            }

            val regionalPlaylistsDeferred = async {
                runCatching { searchYouTubeFeaturedPlaylists("${resolved.regionLabel} top hits") }
                    .getOrDefault(emptyList())
                    .filterNot { it.isYouTubeChartPlaylist() }
                    .take(12)
            }

            val regionalSongsDeferred = async {
                runCatching { searchYouTube("${resolved.regionLabel} top trending songs") }
                    .getOrDefault(emptyList())
                    .take(16)
            }

            val chartItems = primaryTracksDeferred.await()
            val secondaryItems = secondaryTracksDeferred.await()
            val regionalPlaylists = regionalPlaylistsDeferred.await()
            val regionalSongs = regionalSongsDeferred.await()

            val sections = mutableListOf<HomeSection>()

            if (chartItems.isNotEmpty()) {
                sections.add(
                    HomeSection(
                        title = "Trending in ${resolved.name}",
                        strapline = "${resolved.flagEmoji} TOP TRACKS IN ${resolved.name.uppercase()}",
                        items = chartItems.take(15),
                        moreBrowseId = preferredVideoChart?.id
                    )
                )
            }

            if (charts.topArtists.isNotEmpty()) {
                sections.add(
                    HomeSection(
                        title = "Top Artists in ${resolved.name}",
                        strapline = "MOST STREAMED IN ${resolved.name.uppercase()}",
                        items = charts.topArtists.take(16).map { artist ->
                            HomeMediaItem(
                                id = artist.browseId,
                                title = artist.title,
                                subtitle = artist.subscribers.ifBlank { "${resolved.name} Chart Artist" },
                                thumbnailUrl = artist.thumbnailUrl,
                                type = MediaType.ARTIST,
                                artistId = artist.browseId
                            )
                        }
                    )
                )
            }

            if (charts.chartPlaylists.isNotEmpty()) {
                sections.add(
                    HomeSection(
                        title = "${resolved.name} Chart Mixes",
                        strapline = "GENRES & CURATED CHARTS",
                        items = charts.chartPlaylists.take(15)
                    )
                )
            }

            if (secondaryItems.isNotEmpty()) {
                sections.add(
                    HomeSection(
                        title = secondaryChart?.title ?: "Popular in ${resolved.name}",
                        strapline = "${resolved.name.uppercase()} PICKS FOR YOU",
                        items = secondaryItems.take(16),
                        moreBrowseId = secondaryChart?.id
                    )
                )
            }

            if (regionalPlaylists.isNotEmpty()) {
                sections.add(
                    HomeSection(
                        title = "${resolved.name} Featured Playlists",
                        strapline = "LOCAL FAVORITES",
                        items = regionalPlaylists
                    )
                )
            }

            val quickPickTracks = buildList {
                chartItems.filter { it.type == MediaType.TRACK && it.id.isNotBlank() }.forEach { item ->
                    val cleanArtist = item.subtitle.substringBefore(" • ").ifBlank { resolved.name }
                    add(
                        Track(
                            id = item.id,
                            title = item.title,
                            artist = cleanArtist,
                            album = preferredVideoChart?.title ?: "${resolved.name} Charts",
                            duration = 0L,
                            albumArtUri = item.thumbnailUrl,
                            path = "https://www.youtube.com/watch?v=${item.id}",
                            isYouTube = true,
                            artistId = item.artistId
                        )
                    )
                }
                regionalSongs.forEach { tr ->
                    if (none { it.id == tr.id }) add(tr)
                }
            }.take(24)

            sections to quickPickTracks
        }
    }

    private val moodArtworkCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val moodArtworkSemaphore = Semaphore(2)

    suspend fun browseCategorySections(browseId: String, params: String? = null): List<HomeSection> = withContext(Dispatchers.IO) {
        val raw = executeBrowseRaw(browseId = browseId, params = params) ?: return@withContext emptyList()
        YouTubeParser.parseHomeFeedRaw(raw).sections
    }

    /**
     * Resolves and caches representative cover art for a YouTube Music Mood/Genre category tile.
     * Uses a concurrency limit (2) and direct window scan (no full JSONObject DOM tree) to avoid OOM
     * when dozens of category tiles compose in a grid.
     */
    suspend fun getMoodCategoryArtwork(browseId: String, params: String): String? = withContext(Dispatchers.IO) {
        moodArtworkCache[params]?.let { return@withContext it }
        moodArtworkSemaphore.withPermit {
            moodArtworkCache[params]?.let { return@withPermit it }
            val raw = executeBrowseRaw(browseId = browseId, params = params) ?: return@withPermit null
            val url = extractFirstMoodArtworkUrl(raw)
            if (!url.isNullOrBlank()) {
                moodArtworkCache[params] = url
            }
            url
        }
    }

    private suspend fun searchPlaylistsWithFilter(
        query: String,
        primaryParam: String?,
        fallbackSuffix: String?,
        itemFilter: (HomeMediaItem) -> Boolean = { true }
    ): List<HomeMediaItem> = withContext(Dispatchers.IO) {
        val client = Client.WEB_REMIX
        val attempts = buildList {
            add(primaryParam to query)
            if (fallbackSuffix != null) add(null to "$query $fallbackSuffix")
        }
        for ((searchParams, q) in attempts) {
            try {
                val json = JSONObject().apply {
                    put("context", getContext(client))
                    put("query", q)
                    if (searchParams != null) put("params", searchParams)
                }
                val request = okhttp3.Request.Builder()
                    .url("https://music.youtube.com/youtubei/v1/search?key=${YouTubeApiService.API_KEY}&prettyPrint=false")
                    .post(json.toString().toRequestBody("application/json".toMediaType()))
                    .apply { getHeaders(client).forEach { (k, v) -> header(k, v) } }
                    .build()
                val raw = sharedHttpClient.newCall(request).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                }
                if (!raw.isNullOrBlank()) {
                    val playlists = YouTubeParser.parsePlaylistsFromSearchJson(raw).filter(itemFilter)
                    if (playlists.isNotEmpty()) return@withContext playlists
                }
            } catch (e: Exception) {
                Log.w("MusicRepository", "searchPlaylistsWithFilter failed for $q", e)
            }
        }
        emptyList()
    }

    suspend fun searchYouTubePlaylists(query: String): List<HomeMediaItem> =
        searchPlaylistsWithFilter(query, "EgWKAQIoAWoKEAMQBBAJEAoQCg==", "playlist")

    suspend fun searchYouTubeFeaturedPlaylists(query: String): List<HomeMediaItem> =
        searchPlaylistsWithFilter(
            query = query,
            primaryParam = "EgeKAQQoADgBahIQBRAOEAkQAxAEEAoQFRAQEBE=",
            fallbackSuffix = "mix playlist",
            itemFilter = { !it.isYouTubeChartPlaylist() }
        )

    private fun HomeMediaItem.isYouTubeChartPlaylist(): Boolean {
        val sub = subtitle.lowercase()
        val ttl = title.lowercase()
        val pid = id.lowercase().removePrefix("vl")
        return sub.contains("youtube chart") ||
            sub.contains("yt chart") ||
            sub.contains("music chart") ||
            ttl.contains("youtube chart") ||
            ttl.contains("yt chart") ||
            ttl.contains("music chart") ||
            ttl.startsWith("daily top music videos") ||
            ttl.startsWith("weekly top songs") ||
            ttl.startsWith("weekly top music videos") ||
            ttl.startsWith("top 100 songs") ||
            ttl.startsWith("top 100 music videos") ||
            ttl.startsWith("trending 20") ||
            ttl.startsWith("hot 100") ||
            pid.startsWith("pl4fgsi1pdjn") ||
            pid.startsWith("pl4fghh3gqb") ||
            pid.startsWith("plfgqulnl59") ||
            (sub.contains("chart") && (sub.contains("youtube") || ttl.contains("top 100") || ttl.contains("top 50") || ttl.contains("top 20") || ttl.contains("trending")))
    }

    suspend fun searchYouTubePodcasts(query: String): List<HomeMediaItem> =
        searchPlaylistsWithFilter(query, "EgWKAQJQAWoSEAUQDhAJEAMQBBAKEBUQEBAR", "podcast")

    // Wrappers pointing to YouTubeParser
    override suspend fun searchYouTube(query: String): List<Track> = withContext(Dispatchers.IO) {
        val client = Client.WEB_REMIX
        val json = JSONObject().apply {
            put("context", getContext(client))
            put("query", query)
            put("params", "EgWKAQIIAWoKEAMQBBAJEAoQCg==")
        }
        val requestBody = json.toString().toRequestBody("application/json".toMediaType())
        try {
            val response = apiService.search(requestBody, getHeaders(client))
            YouTubeParser.parseSearchResponse(response)
        } catch (e: Exception) {
            Log.e("MusicRepository", "Search failed", e)
            emptyList()
        }
    }

    suspend fun searchYouTubeInstantMatches(query: String): SearchResults = withContext(Dispatchers.IO) {
        searchYouTubeSingleQuery(query, null, forceDisableParams = true)
    }

    suspend fun searchTracksForMatching(query: String): List<Track> = withContext(Dispatchers.IO) {
        val songsRes = runCatching { searchYouTubeSingleQuery(query, "Songs") }.getOrNull()
        val primarySongs = songsRes?.songs.orEmpty()
        if (primarySongs.size >= 3) {
            return@withContext primarySongs.distinctBy { it.id }
        }
        val mixedRes = runCatching {
            searchYouTubeSingleQuery(query, null, forceDisableParams = true)
        }.getOrNull()
        return@withContext (primarySongs + mixedRes?.songs.orEmpty() + mixedRes?.videos.orEmpty())
            .distinctBy { it.id }
    }

    private suspend fun searchYouTubeSingleQuery(query: String, type: String? = null, forceDisableParams: Boolean = false): SearchResults {
        val clientsToTry = listOf(
            Client.WEB_REMIX,
            Client.ANDROID_MUSIC
        )

        val isLikelyLyrics = query.split("\\s+".toRegex()).size >= 3

        for (client in clientsToTry) {
            try {
                val searchParams = if (forceDisableParams || (isLikelyLyrics && type == "Songs")) {
                    null
                } else {
                    when (type) {
                        "Songs"   -> "EgWKAQIIAWoKEAMQBBAJEAoQCg=="
                        "Videos"  -> "EgWKAQIQAWoKEAMQBBAJEAoQCg=="
                        "Albums"  -> "EgWKAQIYAWoKEAMQBBAJEAoQCg=="
                        "Artists" -> "EgWKAQIgAWoKEAMQBBAJEAoQCg=="
                        else      -> null
                    }
                }

                val json = JSONObject().apply {
                    put("context", getContext(client))
                    put("query", query)
                    if (searchParams != null) {
                        put("params", searchParams)
                    }
                }

                val requestBody = json.toString().toRequestBody("application/json".toMediaType())
                val response = apiService.search(requestBody, getHeaders(client))
                
                response.responseContext?.visitorData?.let {
                    if (it.isNotEmpty()) cachedVisitorData = it
                }
                
                val results = YouTubeParser.parseCategorizedSearchResponse(response)

                if (results.songs.isNotEmpty() || results.videos.isNotEmpty() || results.albums.isNotEmpty() || results.artists.isNotEmpty()) {
                    return results
                }
            } catch (e: Exception) {
                Log.e("MusicRepository", "Search failed for client", e)
            }
        }
        
        try {
            val json = JSONObject().apply {
                put("context", getContext(Client.WEB_REMIX))
                put("query", query)
            }
            val requestBody = json.toString().toRequestBody("application/json".toMediaType())
            val response = apiService.search(requestBody, getHeaders(Client.WEB_REMIX))
            return YouTubeParser.parseCategorizedSearchResponse(response)
        } catch (e: Exception) {
            Log.e("MusicRepository", "Fallback search failed", e)
        }

        return SearchResults()
    }

    override suspend fun searchYouTubeCategorized(query: String, type: String?): SearchResults = withContext(Dispatchers.IO) {
        if (type == null || type == "All") {
            // Vast Multi-Category Parallel Search (matching SimpMusic architecture)
            val topMatchDeferred = async { searchYouTubeSingleQuery(query, null, forceDisableParams = true) }
            val songsDeferred = async { searchYouTubeSingleQuery(query, "Songs") }
            val videosDeferred = async { searchYouTubeSingleQuery(query, "Videos") }
            val albumsDeferred = async { searchYouTubeSingleQuery(query, "Albums") }
            val artistsDeferred = async { searchYouTubeSingleQuery(query, "Artists") }
            val playlistsDeferred = async { searchYouTubePlaylists(query) }
            val featuredPlaylistsDeferred = async { searchYouTubeFeaturedPlaylists(query) }
            val podcastsDeferred = async { searchYouTubePodcasts(query) }

            val topMatch = topMatchDeferred.await()
            val songsRes = songsDeferred.await()
            val videosRes = videosDeferred.await()
            val albumsRes = albumsDeferred.await()
            val artistsRes = artistsDeferred.await()
            val playlistsRes = playlistsDeferred.await()
            val featuredRes = featuredPlaylistsDeferred.await()
            val podcastsRes = podcastsDeferred.await()

            val combinedSongs = (topMatch.songs + songsRes.songs).distinctBy { it.id }
            val normalizedVideosShelf = (videosRes.videos + videosRes.songs).map { t ->
                val cleanAlbum = if (
                    t.album.isBlank() ||
                    t.album.equals("Unknown", true) ||
                    t.album.equals("Video", true) ||
                    t.album.contains("view", true) ||
                    t.album.contains("like", true)
                ) "YouTube Video" else t.album
                t.copy(album = cleanAlbum, path = "ytvideo://${t.id}")
            }
            val combinedVideos = (normalizedVideosShelf + topMatch.videos + topMatch.songs.filter {
                it.path.startsWith("ytvideo://") ||
                it.title.contains("official music video", ignoreCase = true) ||
                it.title.contains("official video", ignoreCase = true) ||
                it.title.contains("(mv)", ignoreCase = true) ||
                it.title.contains("[mv]", ignoreCase = true)
            }.map { it.copy(album = "YouTube Video", path = "ytvideo://${it.id}") }).distinctBy { it.id }
            val combinedAlbums = (topMatch.albums + albumsRes.albums).distinctBy { it.id ?: it.title }
            val combinedArtists = (topMatch.artists + artistsRes.artists).distinctBy { it.id }

            val sortedSongs = combinedSongs.sortedWith(compareByDescending { song ->
                val titleLower = song.title.lowercase()
                val queryLower = query.lowercase()
                when {
                    titleLower == queryLower -> 5
                    titleLower.startsWith(queryLower) -> 4
                    titleLower.contains(queryLower) -> 3
                    song.artist.lowercase().contains(queryLower) -> 2
                    else -> 1
                }
            })

            SearchResults(
                songs = sortedSongs,
                albums = combinedAlbums,
                artists = combinedArtists,
                videos = combinedVideos,
                playlists = playlistsRes,
                featuredPlaylists = featuredRes,
                podcasts = podcastsRes
            )
        } else if (type == "Videos") {
            val res = searchYouTubeSingleQuery(query, "Videos")
            val normalizedVideos = (res.videos + res.songs).distinctBy { it.id }.map { t ->
                t.copy(album = "YouTube Video", path = "ytvideo://${t.id}")
            }
            res.copy(songs = normalizedVideos, videos = normalizedVideos)
        } else if (type == "Playlists") {
            SearchResults(playlists = searchYouTubePlaylists(query))
        } else if (type == "Featured playlists") {
            SearchResults(featuredPlaylists = searchYouTubeFeaturedPlaylists(query))
        } else if (type == "Podcasts") {
            SearchResults(podcasts = searchYouTubePodcasts(query))
        } else {
            searchYouTubeSingleQuery(query, type)
        }
    }

    suspend fun getYouTubeRelatedTracks(videoId: String): List<Track> = withContext(Dispatchers.IO) {
        val client = Client.WEB_REMIX
        val json = JSONObject().apply {
            put("context", getContext(client))
            put("videoId", videoId)
            put("playlistId", "RDAMVM$videoId")
        }
        val requestBody = json.toString().toRequestBody("application/json".toMediaType())
        var lastError: Exception? = null
        repeat(2) { attempt ->
            try {
                val responseString = apiService.getNext(requestBody, getHeaders(client)).string()
                val results = YouTubeParser.parseNextResponse(responseString)
                    .distinctBy { it.id }
                    .filter { it.id != videoId }
                if (results.isNotEmpty() || attempt == 1) {
                    return@withContext results
                }
            } catch (e: Exception) {
                lastError = e
                Log.w("MusicRepository", "Related tracks attempt ${attempt + 1} failed for $videoId: ${e.message}")
            }
            if (attempt == 0) delay(300L)
        }
        lastError?.let { throw it }
        emptyList()
    }

    override suspend fun getYouTubeStreamUrl(videoId: String, quality: AudioQuality, videoQuality: VideoQuality, isVideo: Boolean): String? =
        resolveYouTubeStreamUrl(videoId, quality, videoQuality, isVideo, preferDirectFirst = prefsManager.dataSaver)

    suspend fun resolveYouTubeStreamUrl(
        videoId: String,
        quality: AudioQuality,
        videoQuality: VideoQuality = VideoQuality.HIGH,
        isVideo: Boolean = false,
        preferDirectFirst: Boolean = prefsManager.dataSaver
    ): String? = resolveYouTubeStreamSpec(
        videoId = videoId,
        quality = quality,
        videoQuality = videoQuality,
        isVideo = isVideo,
        preferDirectFirst = preferDirectFirst
    )?.url

    suspend fun resolveYouTubeStreamSpec(
        videoId: String,
        quality: AudioQuality,
        videoQuality: VideoQuality = VideoQuality.HIGH,
        isVideo: Boolean = false,
        preferDirectFirst: Boolean = prefsManager.dataSaver,
        excludeClients: Set<String> = emptySet(),
        allowManifests: Boolean = true,
        preferCompatH264: Boolean = true
    ): ResolvedStreamSpec? = withContext(Dispatchers.IO) {
        val excludedKey = if (excludeClients.isEmpty()) "" else excludeClients.sorted().joinToString(",")
        val flightKey = "$videoId|${quality.name}|${videoQuality.name}|$isVideo|$preferDirectFirst|$allowManifests|$preferCompatH264|$excludedKey"
        val existing = inFlightStreamResolutions[flightKey]
        if (existing != null) {
            return@withContext runCatching { existing.await() }.getOrNull()
        }

        val deferred = CompletableDeferred<ResolvedStreamSpec?>()
        val prev = inFlightStreamResolutions.putIfAbsent(flightKey, deferred)
        if (prev != null) {
            return@withContext runCatching { prev.await() }.getOrNull()
        }

        try {
            val allowNewPipe = "NEWPIPE" !in excludeClients &&
                "NEWPIPE_HLS" !in excludeClients &&
                "NEWPIPE_DASH" !in excludeClients
            val resolved: ResolvedStreamSpec? = if (preferDirectFirst && !isStreamSourceInCooldown("INNERTUBE_DIRECT")) {
                getStreamSpec(videoId, quality, videoQuality, isVideo, excludeClients, allowManifests, preferCompatH264)
                    ?: tryNewPipeExtractSpec(videoId, quality, videoQuality, isVideo, allowManifests, preferCompatH264)
            } else {
                val newPipeSpec = if (allowNewPipe && !isStreamSourceInCooldown("NEWPIPE")) {
                    tryNewPipeExtractSpec(videoId, quality, videoQuality, isVideo, allowManifests, preferCompatH264)
                } else null
                newPipeSpec
                    ?: getStreamSpec(videoId, quality, videoQuality, isVideo, excludeClients, allowManifests, preferCompatH264)
                    ?: if (!allowNewPipe || isStreamSourceInCooldown("NEWPIPE")) {
                        tryNewPipeExtractSpec(videoId, quality, videoQuality, isVideo, allowManifests, preferCompatH264)
                    } else null
            }
            if (resolved != null) {
                YouTubeStreamResolver.putResolvedSpec(resolved)
            }
            deferred.complete(resolved)
            resolved
        } catch (e: Exception) {
            deferred.complete(null)
            null
        } finally {
            inFlightStreamResolutions.remove(flightKey, deferred)
        }
    }

    private suspend fun tryNewPipeExtractSpec(
        videoId: String,
        quality: AudioQuality,
        videoQuality: VideoQuality,
        isVideo: Boolean,
        allowManifests: Boolean = true,
        preferCompatH264: Boolean = true
    ): ResolvedStreamSpec? {
        return try {
            val resolved = if (isVideo) {
                streamResolver.resolveVideoStreamSpec(
                    videoId = videoId,
                    quality = videoQuality,
                    allowManifests = allowManifests,
                    preferCompatH264 = preferCompatH264
                )
            } else {
                val url = streamResolver.resolveAudioStream(videoId, quality) ?: return null
                YouTubeStreamResolver.getResolvedSpec(videoId, false) ?: ResolvedStreamSpec(
                    videoId = videoId,
                    isVideo = false,
                    url = url,
                    container = StreamContainer.PROGRESSIVE,
                    sourceClient = "NEWPIPE",
                    expiresAtMs = YouTubeStreamResolver.parseExpiresAtMs(url)
                )
            }
            if (resolved != null) {
                Log.d(TAG, "Resolved stream for $videoId via ${resolved.sourceClient} (${resolved.container})")
            }
            resolved
        } catch (e: Exception) {
            Log.w(TAG, "NewPipe extraction failed for $videoId: ${e.message}")
            null
        }
    }

    private val lastLoggedPlayByTrack = java.util.concurrent.ConcurrentHashMap<String, Long>()

    suspend fun updateTrackDurationIfUnset(trackId: String, durationMs: Long) = withContext(Dispatchers.IO) {
        if (durationMs > 0L) {
            trackDao.updateTrackDurationIfUnset(trackId, durationMs)
        }
    }

    suspend fun logPlayback(track: Track) = withContext(Dispatchers.IO) {
        val timestamp = System.currentTimeMillis()
        trackDao.insertTracks(listOf(track))
        // Deduplicate rapid repeated transitions for the same track (30s window) to prevent inflated play counts.
        val prev = lastLoggedPlayByTrack[track.id]
        if (prev != null && (timestamp - prev) < 30_000L) return@withContext
        lastLoggedPlayByTrack[track.id] = timestamp
        trackDao.incrementPlayCount(track.id, timestamp)
        historyDao.insertHistory(PlaybackHistory(trackId = track.id, timestamp = timestamp))
    }

    suspend fun logPlayback(trackId: String) = withContext(Dispatchers.IO) {
        val timestamp = System.currentTimeMillis()
        val prev = lastLoggedPlayByTrack[trackId]
        if (prev != null && (timestamp - prev) < 30_000L) return@withContext
        val track = trackDao.getTrackById(trackId)
        if (track != null) {
            lastLoggedPlayByTrack[trackId] = timestamp
            trackDao.incrementPlayCount(trackId, timestamp)
            historyDao.insertHistory(PlaybackHistory(trackId = trackId, timestamp = timestamp))
        } else {
            Log.w("MusicRepository", "Skipping history log for unknown track ID: $trackId")
        }
    }

    suspend fun updateProfile(profile: UserProfile) = withContext(Dispatchers.IO) {
        profileDao.updateProfile(profile)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        historyDao.clearHistory()
    }

    suspend fun downloadTrackToLocal(context: android.content.Context, track: Track, quality: AudioQuality): Track? = withContext(Dispatchers.IO) {
        if (!track.isYouTube) return@withContext track // Already local
        try {
            val url = getYouTubeStreamUrl(track.id, quality) ?: return@withContext null
            val request = okhttp3.Request.Builder().url(url).build()
            val response = sharedHttpClient.newCall(request).execute()
            if (response.isSuccessful && response.body != null) {
                val file = java.io.File(context.filesDir, "ecodot_download_${track.id}.m4a")
                val sink = file.sink().buffer()
                sink.writeAll(response.body!!.source())
                sink.close()
                // Return updated track with local path
                return@withContext track.copy(path = file.absolutePath, isYouTube = false)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Download failed for ${track.id}", e)
        }
        return@withContext null
    }

    /**
     * Downloads a YouTube audio track via EcoDot's dedicated pooled streaming client using:
     * 1. Instant local copy from Media3 SimpleCache when already fully cached at [quality].
     * 2. Reuse of non-expired quality-matched [ResolvedStreamSpec] before extracting fresh.
     * 3. Fast direct InnerTube clients first (falling back to NewPipeExtractor on failure/403).
     * 4. 2 MB bounded HTTP `Range` chunks + client-matched `User-Agent` + 128 KB buffer so
     *    `googlevideo.com` serves at full CDN speed instead of single-GET real-time pacing.
     * 5. Container-accurate output extension (`.webm` / `.m4a` / `.opus` / `.mp3`) via magic bytes.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    suspend fun streamDownloadTrackSmart(
        context: android.content.Context?,
        trackId: String,
        quality: AudioQuality,
        destDir: java.io.File,
        forcedDestFile: java.io.File? = null,
        onProgress: (Float) -> Unit
    ): java.io.File? = withContext(Dispatchers.IO) {
        destDir.mkdirs()
        val tempFile = if (forcedDestFile != null) {
            java.io.File(forcedDestFile.parentFile ?: destDir, "${forcedDestFile.name}.part")
        } else {
            val legacyPart = java.io.File(destDir, "$trackId.m4a.part")
            val newPart = java.io.File(destDir, "$trackId.download.part")
            if (legacyPart.exists() && legacyPart.length() > 0L && !newPart.exists()) legacyPart else newPart
        }

        fun finalizeOutput(partFile: java.io.File, mimeType: String?): java.io.File? {
            if (!partFile.exists() || partFile.length() <= 0L) return null
            val header = ByteArray(16)
            val headerLen = runCatching {
                java.io.FileInputStream(partFile).use { it.read(header) }
            }.getOrDefault(0).coerceAtLeast(0)
            val targetFile = forcedDestFile ?: java.io.File(
                destDir,
                "$trackId.${detectAudioDownloadExtension(header.copyOf(headerLen), mimeType)}"
            )
            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            return targetFile.takeIf { it.exists() && it.length() > 0L }
        }

        // Fast path 1: Copy straight off disk if SimpleCache already holds a complete clean copy.
        if (context != null) {
            val cachedCopy = copyFullyCachedAudioFromSimpleCache(
                context = context,
                trackId = trackId,
                quality = quality,
                tempFile = tempFile,
                onProgress = onProgress
            )
            if (cachedCopy) {
                val saved = finalizeOutput(tempFile, mimeType = null)
                if (saved != null) {
                    onProgress(1f)
                    com.example.ecodot.util.EcoDotAppLogger.log(
                        com.example.ecodot.util.LogCategory.DOWNLOAD,
                        "Download",
                        "Copied from SimpleCache track=$trackId file=${saved.name} bytes=${saved.length()}"
                    )
                    return@withContext saved
                }
            }
        }

        val httpClient = EcoDotHttp.getStreamingClient(context)
        val chunkBytes = com.example.ecodot.playback.PooledOkHttpDataSource.CHUNK_BYTES
        val maxAttempts = 4
        var activeSpec: ResolvedStreamSpec? = null
        var preferDirectOnResolve = true
        var resetRangeOnce = false

        for (attempt in 0 until maxAttempts) {
            if (!kotlinx.coroutines.currentCoroutineContext().isActive) return@withContext null
            try {
                if (activeSpec == null) {
                    val reused = if (attempt == 0) {
                        YouTubeStreamResolver.getResolvedAudioSpecMatchingQuality(trackId, quality)
                    } else {
                        null
                    }
                    val resolved = reused ?: resolveYouTubeStreamSpec(
                        videoId = trackId,
                        quality = quality,
                        isVideo = false,
                        preferDirectFirst = preferDirectOnResolve
                    )
                    if (reused == null && resolved != null) {
                        YouTubeStreamResolver.putResolvedSpec(resolved)
                    }
                    activeSpec = resolved
                }
                val spec = activeSpec ?: run {
                    preferDirectOnResolve = !preferDirectOnResolve
                    if (attempt < maxAttempts - 1) {
                        kotlinx.coroutines.delay(1_200L * (attempt + 1))
                        continue
                    }
                    return@withContext null
                }

                val startOffset = if (tempFile.exists() && !resetRangeOnce) tempFile.length() else 0L
                val startMs = System.currentTimeMillis()
                val outcome = downloadUrlWithChunkedRange(
                    httpClient = httpClient,
                    url = spec.url,
                    tempFile = tempFile,
                    chunkBytes = chunkBytes,
                    resetRange = resetRangeOnce,
                    trackId = trackId,
                    sourceClient = spec.sourceClient,
                    attempt = attempt,
                    onProgress = onProgress
                )
                resetRangeOnce = outcome == ChunkDownloadOutcome.RESET_RANGE
                when (outcome) {
                    ChunkDownloadOutcome.COMPLETED -> {
                        val saved = finalizeOutput(tempFile, spec.mimeType)
                        if (saved != null) {
                            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                            val bytesFetched = (saved.length() - startOffset).coerceAtLeast(0L)
                            val kbps = (bytesFetched * 8L) / elapsedMs
                            onProgress(1f)
                            com.example.ecodot.util.EcoDotAppLogger.log(
                                com.example.ecodot.util.LogCategory.DOWNLOAD,
                                "Download",
                                "Saved offline audio track=$trackId file=${saved.name} client=${spec.sourceClient} bytes=${saved.length()} elapsedMs=$elapsedMs rateKbps=$kbps attempts=${attempt + 1}"
                            )
                            return@withContext saved
                        }
                    }
                    ChunkDownloadOutcome.RETRY_REFRESH_URL -> {
                        if (spec.sourceClient != "NEWPIPE") {
                            preferDirectOnResolve = false
                        }
                        YouTubeStreamResolver.invalidateResolvedSpec(trackId, isVideo = false)
                        activeSpec = null
                        if (attempt < maxAttempts - 1) {
                            kotlinx.coroutines.delay(1_200L * (1L shl attempt.coerceAtMost(2)))
                            continue
                        }
                    }
                    ChunkDownloadOutcome.RESET_RANGE -> {
                        activeSpec = null
                        if (attempt < maxAttempts - 1) continue
                    }
                    ChunkDownloadOutcome.ABORT -> break
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Stream download attempt=$attempt failed for $trackId: ${e.message}")
                com.example.ecodot.util.EcoDotAppLogger.error(
                    com.example.ecodot.util.LogCategory.DOWNLOAD,
                    "Download",
                    "Stream download attempt=$attempt failed for track=$trackId",
                    e
                )
                activeSpec = null
                preferDirectOnResolve = attempt % 2 == 1
                if (attempt < maxAttempts - 1) {
                    kotlinx.coroutines.delay(1_200L * (1L shl attempt.coerceAtMost(2)))
                    continue
                }
            }
        }

        runCatching { tempFile.delete() }
        null
    }

    /**
     * Downloads a YouTube music video offline using the user's separate [videoQuality] &
     * [audioQuality] download preferences:
     * - Forces non-manifest streams (`MERGED_ADAPTIVE` or `PROGRESSIVE`), preferring H.264/AAC MP4.
     * - For `MERGED_ADAPTIVE`, downloads video (`0..70%`) + audio (`70..96%`) with chunked Range,
     *   then muxes directly into a single `<trackId>.video.mp4` via Android's built-in `MediaMuxer`
     *   (zero transcoding, instant playback in EcoDot & external players).
     * - If codec pairing isn't MP4-muxable (e.g. VP9+Opus), keeps paired `<trackId>.vid.<ext>` +
     *   `<trackId>.<audioExt>` so Media3 `MergingMediaSource` plays it seamlessly offline.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    suspend fun streamDownloadVideoSmart(
        context: android.content.Context,
        trackId: String,
        audioQuality: AudioQuality,
        videoQuality: VideoQuality,
        destDir: java.io.File,
        onProgress: (Float) -> Unit
    ): java.io.File? = withContext(Dispatchers.IO) {
        destDir.mkdirs()
        val httpClient = EcoDotHttp.getStreamingClient(context)
        val chunkBytes = com.example.ecodot.playback.PooledOkHttpDataSource.CHUNK_BYTES
        val maxAttempts = 3
        var preferDirect = true

        val videoPart = java.io.File(destDir, "$trackId.vid.mp4.part")
        val audioPart = java.io.File(destDir, "$trackId.aud.m4a.part")

        for (attempt in 0 until maxAttempts) {
            if (!kotlinx.coroutines.currentCoroutineContext().isActive) return@withContext null
            try {
                val spec = resolveYouTubeStreamSpec(
                    videoId = trackId,
                    quality = audioQuality,
                    videoQuality = videoQuality,
                    isVideo = true,
                    preferDirectFirst = preferDirect,
                    allowManifests = false,
                    preferCompatH264 = true
                ) ?: run {
                    preferDirect = !preferDirect
                    if (attempt < maxAttempts - 1) {
                        kotlinx.coroutines.delay(1_200L * (attempt + 1))
                        continue
                    }
                    return@withContext null
                }

                if (spec.container == StreamContainer.PROGRESSIVE || spec.audioUrl.isNullOrBlank()) {
                    val outcome = downloadUrlWithChunkedRange(
                        httpClient = httpClient,
                        url = spec.url,
                        tempFile = videoPart,
                        chunkBytes = chunkBytes,
                        resetRange = false,
                        trackId = trackId,
                        sourceClient = spec.sourceClient,
                        attempt = attempt,
                        onProgress = { onProgress(it.coerceIn(0f, 0.99f)) }
                    )
                    if (outcome == ChunkDownloadOutcome.COMPLETED && videoPart.exists() && videoPart.length() > 0L) {
                        val header = readFileHeader(videoPart)
                        val vExt = detectVideoDownloadExtension(header, spec.mimeType)
                        val target = java.io.File(destDir, "$trackId.video.$vExt")
                        if (target.exists()) target.delete()
                        if (!videoPart.renameTo(target)) {
                            videoPart.copyTo(target, overwrite = true)
                            videoPart.delete()
                        }
                        onProgress(1f)
                        com.example.ecodot.util.EcoDotAppLogger.log(
                            com.example.ecodot.util.LogCategory.DOWNLOAD,
                            "Download",
                            "Saved progressive offline video track=$trackId file=${target.name} h=${spec.height}p client=${spec.sourceClient}"
                        )
                        return@withContext target
                    }
                    preferDirect = !preferDirect
                    if (outcome == ChunkDownloadOutcome.ABORT) break
                    continue
                }

                // MERGED_ADAPTIVE: download video + audio, then mux to single `.video.mp4` when possible.
                val vOutcome = downloadUrlWithChunkedRange(
                    httpClient = httpClient,
                    url = spec.url,
                    tempFile = videoPart,
                    chunkBytes = chunkBytes,
                    resetRange = false,
                    trackId = "$trackId-v",
                    sourceClient = spec.sourceClient,
                    attempt = attempt,
                    onProgress = { onProgress((it * 0.70f).coerceIn(0f, 0.70f)) }
                )
                if (vOutcome != ChunkDownloadOutcome.COMPLETED) {
                    preferDirect = !preferDirect
                    if (vOutcome == ChunkDownloadOutcome.ABORT) break
                    continue
                }

                val aOutcome = downloadUrlWithChunkedRange(
                    httpClient = httpClient,
                    url = spec.audioUrl,
                    tempFile = audioPart,
                    chunkBytes = chunkBytes,
                    resetRange = false,
                    trackId = "$trackId-a",
                    sourceClient = spec.sourceClient,
                    attempt = attempt,
                    onProgress = { onProgress((0.70f + it * 0.25f).coerceIn(0.70f, 0.95f)) }
                )
                if (aOutcome != ChunkDownloadOutcome.COMPLETED) {
                    preferDirect = !preferDirect
                    if (aOutcome == ChunkDownloadOutcome.ABORT) break
                    continue
                }

                val videoHeader = readFileHeader(videoPart)
                val audioHeader = readFileHeader(audioPart)
                val vExt = detectVideoDownloadExtension(videoHeader, spec.mimeType)
                val aExt = detectAudioDownloadExtension(audioHeader, null)

                val muxedTarget = java.io.File(destDir, "$trackId.video.mp4")
                val canTryMux = vExt == "mp4" && aExt == "m4a"
                val muxedOk = canTryMux && muxMp4VideoAndAudio(videoPart, audioPart, muxedTarget)
                if (muxedOk) {
                    runCatching { videoPart.delete() }
                    runCatching { audioPart.delete() }
                    onProgress(1f)
                    com.example.ecodot.util.EcoDotAppLogger.log(
                        com.example.ecodot.util.LogCategory.DOWNLOAD,
                        "Download",
                        "Muxed offline video track=$trackId file=${muxedTarget.name} h=${spec.height}p bytes=${muxedTarget.length()}"
                    )
                    return@withContext muxedTarget
                }

                // Fallback: save paired adaptive video + audio for seamless MergingMediaSource offline playback.
                val pairedVideo = java.io.File(destDir, "$trackId.vid.$vExt")
                val pairedAudio = java.io.File(destDir, "$trackId.$aExt")
                if (pairedVideo.exists()) pairedVideo.delete()
                if (pairedAudio.exists()) pairedAudio.delete()
                if (!videoPart.renameTo(pairedVideo)) {
                    videoPart.copyTo(pairedVideo, overwrite = true)
                    videoPart.delete()
                }
                if (!audioPart.renameTo(pairedAudio)) {
                    audioPart.copyTo(pairedAudio, overwrite = true)
                    audioPart.delete()
                }
                if (pairedVideo.exists() && pairedVideo.length() > 0L && pairedAudio.exists() && pairedAudio.length() > 0L) {
                    onProgress(1f)
                    com.example.ecodot.util.EcoDotAppLogger.log(
                        com.example.ecodot.util.LogCategory.DOWNLOAD,
                        "Download",
                        "Saved paired offline video track=$trackId video=${pairedVideo.name} audio=${pairedAudio.name} h=${spec.height}p"
                    )
                    return@withContext pairedVideo
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Video download attempt=$attempt failed for $trackId: ${e.message}")
                preferDirect = !preferDirect
                if (attempt < maxAttempts - 1) {
                    kotlinx.coroutines.delay(1_200L * (attempt + 1))
                    continue
                }
            }
        }

        runCatching { videoPart.delete() }
        runCatching { audioPart.delete() }
        null
    }

    private fun readFileHeader(file: java.io.File): ByteArray {
        val header = ByteArray(16)
        val len = runCatching {
            java.io.FileInputStream(file).use { it.read(header) }
        }.getOrDefault(0).coerceAtLeast(0)
        return header.copyOf(len)
    }

    private enum class ChunkDownloadOutcome {
        COMPLETED,
        RETRY_REFRESH_URL,
        RESET_RANGE,
        ABORT
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private suspend fun downloadUrlWithChunkedRange(
        httpClient: okhttp3.OkHttpClient,
        url: String,
        tempFile: java.io.File,
        chunkBytes: Long,
        resetRange: Boolean,
        trackId: String,
        sourceClient: String,
        attempt: Int,
        onProgress: (Float) -> Unit
    ): ChunkDownloadOutcome {
        val defaultDownloadUa =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        val matchedUa = com.example.ecodot.playback.PooledOkHttpDataSource.resolveUserAgentForUrl(
            url = url,
            fallbackUserAgent = defaultDownloadUa
        )
        var offset = if (tempFile.exists() && !resetRange) tempFile.length() else 0L
        var knownTotal = -1L
        var lastProgressEmit = 0L
        var receivedAnyChunk = false

        while (kotlinx.coroutines.currentCoroutineContext().isActive) {
            val rangeHeader = buildChunkRangeHeader(offset, chunkBytes, knownTotal)
            val req = okhttp3.Request.Builder()
                .url(url)
                .header("User-Agent", matchedUa)
                .header("Accept-Encoding", "identity")
                .header("Range", rangeHeader)
                .build()

            var outcome: ChunkDownloadOutcome? = null
            httpClient.newCall(req).execute().use { response ->
                val code = response.code
                when (resolveRangeResumeMode(code, offset)) {
                    RangeResumeMode.RANGE_NOT_SATISFIABLE -> {
                        val crTotal = com.example.ecodot.playback.PooledOkHttpDataSource
                            .parseContentRangeTotalBytes(response.header("Content-Range"))
                        outcome = if ((knownTotal > 0L && offset >= knownTotal) || (crTotal > 0L && offset >= crTotal)) {
                            if (tempFile.exists() && tempFile.length() > 0L) ChunkDownloadOutcome.COMPLETED
                            else ChunkDownloadOutcome.RESET_RANGE
                        } else {
                            runCatching { tempFile.delete() }
                            ChunkDownloadOutcome.RESET_RANGE
                        }
                    }
                    RangeResumeMode.RETRY_WITH_FRESH_URL -> {
                        Log.w(TAG, "Download HTTP $code attempt=$attempt client=$sourceClient for $trackId")
                        com.example.ecodot.util.EcoDotAppLogger.error(
                            com.example.ecodot.util.LogCategory.DOWNLOAD,
                            "Download",
                            "HTTP $code downloading track=$trackId client=$sourceClient attempt=$attempt"
                        )
                        outcome = ChunkDownloadOutcome.RETRY_REFRESH_URL
                    }
                    RangeResumeMode.ABORT -> {
                        Log.w(TAG, "Download aborted HTTP $code for $trackId")
                        outcome = ChunkDownloadOutcome.ABORT
                    }
                    RangeResumeMode.APPEND_PARTIAL,
                    RangeResumeMode.RESTART_FROM_ZERO -> {
                        val body = response.body ?: run {
                            outcome = ChunkDownloadOutcome.RETRY_REFRESH_URL
                            return@use
                        }
                        val append = code == 206 && offset > 0L
                        if (!append && offset > 0L) offset = 0L
                        val remainingLen = body.contentLength()
                        if (code == 206) {
                            val crTotal = com.example.ecodot.playback.PooledOkHttpDataSource
                                .parseContentRangeTotalBytes(response.header("Content-Range"))
                            if (crTotal > 0L) knownTotal = crTotal
                        } else if (remainingLen > 0L) {
                            knownTotal = remainingLen
                        }

                        var chunkRead = 0L
                        body.byteStream().use { input ->
                            java.io.FileOutputStream(tempFile, append).use { output ->
                                val buffer = ByteArray(128 * 1024)
                                while (true) {
                                    if (!kotlinx.coroutines.currentCoroutineContext().isActive) {
                                        output.flush()
                                        throw kotlinx.coroutines.CancellationException("Download cancelled")
                                    }
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    chunkRead += read
                                    offset += read
                                    val now = System.currentTimeMillis()
                                    if (knownTotal > 0L && (now - lastProgressEmit >= 160L || offset == knownTotal)) {
                                        lastProgressEmit = now
                                        onProgress((offset.toFloat() / knownTotal.toFloat()).coerceIn(0f, 0.99f))
                                    }
                                }
                                output.flush()
                            }
                        }

                        if (chunkRead > 0L) receivedAnyChunk = true
                        outcome = when {
                            code == 206 && remainingLen > 0L && chunkRead < remainingLen ->
                                ChunkDownloadOutcome.RETRY_REFRESH_URL
                            knownTotal > 0L && offset >= knownTotal ->
                                if (tempFile.exists() && tempFile.length() > 0L) ChunkDownloadOutcome.COMPLETED
                                else ChunkDownloadOutcome.RETRY_REFRESH_URL
                            code != 206 ->
                                if (knownTotal > 0L && offset < knownTotal) ChunkDownloadOutcome.RETRY_REFRESH_URL
                                else if (tempFile.exists() && tempFile.length() > 0L) ChunkDownloadOutcome.COMPLETED
                                else ChunkDownloadOutcome.RETRY_REFRESH_URL
                            chunkRead == 0L || (remainingLen > 0L && remainingLen < chunkBytes && knownTotal <= 0L) ->
                                if (tempFile.exists() && tempFile.length() > 0L && receivedAnyChunk) ChunkDownloadOutcome.COMPLETED
                                else ChunkDownloadOutcome.RETRY_REFRESH_URL
                            else -> null // Keep fetching next 2 MB chunk
                        }
                    }
                }
            }
            if (outcome != null) return outcome!!
        }
        throw kotlinx.coroutines.CancellationException("Download cancelled")
    }

    private fun muxMp4VideoAndAudio(
        videoFile: java.io.File,
        audioFile: java.io.File,
        outputFile: java.io.File
    ): Boolean {
        var videoExtractor: android.media.MediaExtractor? = null
        var audioExtractor: android.media.MediaExtractor? = null
        var muxer: android.media.MediaMuxer? = null
        return try {
            if (outputFile.exists()) outputFile.delete()
            videoExtractor = android.media.MediaExtractor().apply { setDataSource(videoFile.absolutePath) }
            audioExtractor = android.media.MediaExtractor().apply { setDataSource(audioFile.absolutePath) }

            var videoTrackIdx = -1
            var videoFormat: android.media.MediaFormat? = null
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                val mime = fmt.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videoTrackIdx = i
                    videoFormat = fmt
                    break
                }
            }
            var audioTrackIdx = -1
            var audioFormat: android.media.MediaFormat? = null
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                val mime = fmt.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    audioFormat = fmt
                    break
                }
            }
            if (videoTrackIdx < 0 || audioTrackIdx < 0 || videoFormat == null || audioFormat == null) {
                return false
            }

            muxer = android.media.MediaMuxer(
                outputFile.absolutePath,
                android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            )
            val outVideoTrack = muxer.addTrack(videoFormat)
            val outAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()

            fun copyTrack(ext: android.media.MediaExtractor, srcIdx: Int, dstIdx: Int, fmt: android.media.MediaFormat) {
                ext.selectTrack(srcIdx)
                val maxSize = runCatching { fmt.getInteger(android.media.MediaFormat.KEY_MAX_INPUT_SIZE) }
                    .getOrDefault(0)
                    .coerceAtLeast(1024 * 1024)
                val buf = java.nio.ByteBuffer.allocateDirect(maxSize)
                val info = android.media.MediaCodec.BufferInfo()
                while (true) {
                    buf.clear()
                    val size = ext.readSampleData(buf, 0)
                    if (size < 0) break
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = ext.sampleTime.coerceAtLeast(0L)
                    info.flags = ext.sampleFlags
                    muxer.writeSampleData(dstIdx, buf, info)
                    ext.advance()
                }
            }

            copyTrack(videoExtractor, videoTrackIdx, outVideoTrack, videoFormat)
            copyTrack(audioExtractor, audioTrackIdx, outAudioTrack, audioFormat)
            muxer.stop()
            outputFile.exists() && outputFile.length() > 0L
        } catch (e: Exception) {
            Log.w(TAG, "MediaMuxer failed, falling back to paired video+audio: ${e.message}")
            runCatching { outputFile.delete() }
            false
        } finally {
            runCatching { videoExtractor?.release() }
            runCatching { audioExtractor?.release() }
            runCatching { muxer?.release() }
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun copyFullyCachedAudioFromSimpleCache(
        context: android.content.Context,
        trackId: String,
        quality: AudioQuality,
        tempFile: java.io.File,
        onProgress: (Float) -> Unit
    ): Boolean {
        return try {
            val cache = com.example.ecodot.playback.CacheManager.getCache(context)
            val key = com.example.ecodot.playback.CacheManager.findBestCachedKeyForTrack(
                cache = cache,
                videoId = trackId,
                quality = quality,
                strictItagOnly = true,
                requireFull = true,
                allowAnyQualityItag = false
            ) ?: return false
            val totalBytes = androidx.media3.datasource.cache.ContentMetadata.getContentLength(
                cache.getContentMetadata(key)
            )
            if (totalBytes <= 0L) return false

            val cacheOnlyUpstream = object : androidx.media3.datasource.DataSource {
                override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) = Unit
                override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
                    throw java.io.IOException("Cache-only read miss for $key")
                }
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                    throw java.io.IOException("Cache-only read miss for $key")
                override fun getUri(): android.net.Uri? = null
                override fun close() = Unit
            }
            val cacheDs = androidx.media3.datasource.cache.CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory { cacheOnlyUpstream }
                .setCacheWriteDataSinkFactory(null)
                .createDataSource()

            val spec = androidx.media3.datasource.DataSpec.Builder()
                .setUri(android.net.Uri.parse("ecodot-cache://$trackId"))
                .setKey(key)
                .setPosition(0L)
                .setLength(totalBytes)
                .build()
            val opened = cacheDs.open(spec)
            if (opened <= 0L) {
                cacheDs.close()
                return false
            }
            var copied = 0L
            try {
                java.io.FileOutputStream(tempFile, false).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val read = cacheDs.read(buffer, 0, buffer.size)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        copied += read
                        onProgress((copied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.99f))
                    }
                    output.flush()
                }
            } finally {
                runCatching { cacheDs.close() }
            }
            if (copied >= totalBytes && tempFile.length() == totalBytes) {
                true
            } else {
                runCatching { tempFile.delete() }
                false
            }
        } catch (_: Exception) {
            runCatching { tempFile.delete() }
            false
        }
    }

    suspend fun streamDownloadTrackToFile(
        trackId: String,
        quality: AudioQuality,
        destFile: java.io.File,
        onProgress: (Float) -> Unit
    ): Boolean = streamDownloadTrackSmart(
        context = context,
        trackId = trackId,
        quality = quality,
        destDir = destFile.parentFile ?: context.filesDir,
        forcedDestFile = destFile,
        onProgress = onProgress
    ) != null
}

internal enum class RangeResumeMode {
    RESTART_FROM_ZERO,
    APPEND_PARTIAL,
    RANGE_NOT_SATISFIABLE,
    RETRY_WITH_FRESH_URL,
    ABORT
}

internal fun resolveRangeResumeMode(httpCode: Int, requestedStartOffset: Long): RangeResumeMode = when (httpCode) {
    206 -> if (requestedStartOffset > 0L) RangeResumeMode.APPEND_PARTIAL else RangeResumeMode.RESTART_FROM_ZERO
    in 200..299 -> RangeResumeMode.RESTART_FROM_ZERO
    416 -> RangeResumeMode.RANGE_NOT_SATISFIABLE
    403, 408, 410, 429, in 500..599 -> RangeResumeMode.RETRY_WITH_FRESH_URL
    else -> RangeResumeMode.ABORT
}

internal fun buildChunkRangeHeader(offset: Long, chunkBytes: Long, knownTotalBytes: Long): String {
    val start = offset.coerceAtLeast(0L)
    val safeChunk = chunkBytes.coerceAtLeast(1L)
    val rawEnd = start + safeChunk - 1L
    val end = if (knownTotalBytes > 0L) minOf(rawEnd, knownTotalBytes - 1L) else rawEnd
    return "bytes=$start-${maxOf(start, end)}"
}

internal fun detectAudioDownloadExtension(headerBytes: ByteArray, mimeType: String?): String {
    if (headerBytes.size >= 4 &&
        headerBytes[0] == 0x1A.toByte() &&
        headerBytes[1] == 0x45.toByte() &&
        headerBytes[2] == 0xDF.toByte() &&
        headerBytes[3] == 0xA3.toByte()
    ) {
        return "webm"
    }
    if (headerBytes.size >= 8 &&
        headerBytes[4] == 'f'.code.toByte() &&
        headerBytes[5] == 't'.code.toByte() &&
        headerBytes[6] == 'y'.code.toByte() &&
        headerBytes[7] == 'p'.code.toByte()
    ) {
        return "m4a"
    }
    if (headerBytes.size >= 4 &&
        headerBytes[0] == 'O'.code.toByte() &&
        headerBytes[1] == 'g'.code.toByte() &&
        headerBytes[2] == 'g'.code.toByte() &&
        headerBytes[3] == 'S'.code.toByte()
    ) {
        return "opus"
    }
    if (headerBytes.size >= 3 &&
        ((headerBytes[0] == 'I'.code.toByte() && headerBytes[1] == 'D'.code.toByte() && headerBytes[2] == '3'.code.toByte()) ||
            (headerBytes[0] == 0xFF.toByte() && (headerBytes[1].toInt() and 0xE0) == 0xE0))
    ) {
        return "mp3"
    }
    val lowerMime = mimeType?.lowercase().orEmpty()
    return when {
        lowerMime.contains("webm") || lowerMime.contains("opus") -> "webm"
        lowerMime.contains("ogg") -> "opus"
        lowerMime.contains("mpeg") || lowerMime.contains("mp3") -> "mp3"
        else -> "m4a"
    }
}

internal fun detectVideoDownloadExtension(headerBytes: ByteArray, mimeType: String?): String {
    if (headerBytes.size >= 4 &&
        headerBytes[0] == 0x1A.toByte() &&
        headerBytes[1] == 0x45.toByte() &&
        headerBytes[2] == 0xDF.toByte() &&
        headerBytes[3] == 0xA3.toByte()
    ) {
        return "webm"
    }
    if (headerBytes.size >= 8 &&
        headerBytes[4] == 'f'.code.toByte() &&
        headerBytes[5] == 't'.code.toByte() &&
        headerBytes[6] == 'y'.code.toByte() &&
        headerBytes[7] == 'p'.code.toByte()
    ) {
        return "mp4"
    }
    return if (mimeType?.contains("webm", ignoreCase = true) == true) "webm" else "mp4"
}

private val moodThumbRegex = Regex(
    """"(https://(?:lh3\.googleusercontent\.com|i\.ytimg\.com|yt3\.googleusercontent\.com)/[^"\\]+)"""",
    RegexOption.IGNORE_CASE
)

internal fun extractFirstMoodArtworkUrl(raw: String): String? {
    val anchor = raw.indexOf("\"sectionListRenderer\"").let { if (it >= 0) it else 0 }
    val end = (anchor + 16000).coerceAtMost(raw.length)
    val url = moodThumbRegex.find(raw.substring(anchor, end))?.groupValues?.getOrNull(1) ?: return null
    return url.replace(Regex("""=w\d+-h\d+"""), "=w544-h544")
}
