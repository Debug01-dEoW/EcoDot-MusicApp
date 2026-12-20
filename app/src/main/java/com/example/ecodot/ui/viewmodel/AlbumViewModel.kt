package com.example.ecodot.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.remote.AlbumParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class AlbumUiState(
    val albumId: String = "",
    val title: String = "",
    val artistName: String = "",
    val artistId: String? = null,
    val year: String? = null,
    val albumType: String? = null,
    val thumbnailUrl: String? = null,
    val tracks: List<Track> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

class AlbumViewModel(application: Application) : AndroidViewModel(application) {
    private val TAG = "AlbumViewModel"
    private val database = com.example.ecodot.data.local.database.EcoDotDatabase.getInstance(application)
    private val repository = com.example.ecodot.data.repository.MusicRepository(
        application,
        database.trackDao(),
        database.historyDao(),
        database.profileDao(),
        database.playlistDao(),
        database.recentSearchDao(),
        database.followedArtistDao()
    )

    private val _uiState = MutableStateFlow(AlbumUiState())
    val uiState: StateFlow<AlbumUiState> = _uiState.asStateFlow()

    fun loadAlbum(albumId: String) {
        val decodedId = AlbumParser.decodeAlbumId(albumId)
        if (decodedId.isEmpty()) return

        viewModelScope.launch {
            val isSwitching = _uiState.value.albumId != decodedId
            _uiState.value = if (isSwitching) {
                AlbumUiState(albumId = decodedId, isLoading = true, error = null)
            } else {
                _uiState.value.copy(isLoading = true, error = null)
            }

            if (AlbumParser.isYouTubeAlbumOrPlaylistId(decodedId)) {
                var lastError = "Failed to load album details"
                try {
                    val bundle = repository.getAlbumJsonBundle(decodedId)
                    if (bundle != null) {
                        val parsed = AlbumParser.parseAlbumJsonBundle(
                            albumId = decodedId,
                            headerJsonStr = bundle.first,
                            trackPagesJsonStrs = bundle.second
                        )
                        if (parsed != null) {
                            Log.d(TAG, "Loaded album '${parsed.title}' (${parsed.albumId}) with ${parsed.tracks.size} tracks")
                            _uiState.value = AlbumUiState(
                                albumId = parsed.albumId,
                                title = parsed.title,
                                artistName = parsed.artistName,
                                artistId = parsed.artistId,
                                year = parsed.year,
                                albumType = parsed.albumType,
                                thumbnailUrl = parsed.thumbnailUrl,
                                tracks = parsed.tracks,
                                isLoading = false,
                                error = null
                            )
                            return@launch
                        } else {
                            lastError = if (bundle.first.contains("musicElementHeaderRenderer")) {
                                "Rate limited by YouTube. Please try again later."
                            } else {
                                "Failed to parse album data (Id: $decodedId)"
                            }
                        }
                    } else {
                        lastError = "Network error or rate limit for album: $decodedId"
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading album $decodedId", e)
                    lastError = e.message ?: "Failed to load album"
                }

                _uiState.value = _uiState.value.copy(
                    albumId = decodedId,
                    isLoading = false,
                    error = lastError
                )
            } else {
                try {
                    val allTracks = repository.allTracks.first()
                    val albumTracks = allTracks.filter {
                        it.albumId.equals(decodedId, ignoreCase = true) ||
                            it.album.equals(decodedId, ignoreCase = true)
                    }
                    if (albumTracks.isNotEmpty()) {
                        val firstTrack = albumTracks.first()
                        _uiState.value = AlbumUiState(
                            albumId = firstTrack.albumId ?: decodedId,
                            title = firstTrack.album.ifBlank { decodedId },
                            artistName = firstTrack.artist,
                            artistId = firstTrack.artistId,
                            thumbnailUrl = firstTrack.albumArtUri,
                            tracks = albumTracks,
                            isLoading = false
                        )
                    } else {
                        _uiState.value = _uiState.value.copy(
                            albumId = decodedId,
                            isLoading = false,
                            error = "Album not found: $decodedId"
                        )
                    }
                } catch (e: Exception) {
                    _uiState.value = _uiState.value.copy(
                        albumId = decodedId,
                        isLoading = false,
                        error = e.localizedMessage ?: "Failed to load local album"
                    )
                }
            }
        }
    }
}
