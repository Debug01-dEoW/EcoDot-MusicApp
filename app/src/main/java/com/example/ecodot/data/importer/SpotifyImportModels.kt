package com.example.ecodot.data.importer

import com.example.ecodot.data.local.entities.Track
import com.squareup.moshi.JsonClass

data class SpotifyTrackSpec(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val spotifyUri: String? = null,
    val isExplicit: Boolean = false
)

data class SpotifyCollectionSource(
    val id: String,
    val name: String,
    val subtitle: String = "",
    val coverUrl: String? = null,
    val isLikedLibrary: Boolean = false,
    val tracks: List<SpotifyTrackSpec>
)

enum class SpotifyTargetKind {
    PLAYLIST,
    ALBUM,
    TRACK
}

data class SpotifyTarget(
    val kind: SpotifyTargetKind,
    val id: String
)

enum class SpotifyImportDestination {
    LIKED_SONGS,
    NEW_PLAYLIST,
    EXISTING_PLAYLIST
}

enum class MatchConfidence {
    EXACT,
    CLOSE,
    MANUAL,
    NOT_FOUND,
    SEARCHING
}

data class MatchedSpotifyItem(
    val index: Int,
    val source: SpotifyTrackSpec,
    val candidates: List<Track> = emptyList(),
    val selectedCandidateIndex: Int = 0,
    val isSelected: Boolean = true,
    val confidence: MatchConfidence = MatchConfidence.SEARCHING,
    val errorNote: String? = null
) {
    val selectedTrack: Track?
        get() = candidates.getOrNull(selectedCandidateIndex)
}

// ── Moshi DTOs for Spotify Embed __NEXT_DATA__ & Official Account Exports ────

@JsonClass(generateAdapter = true)
data class SpotifyNextDataRoot(
    val props: SpotifyNextProps? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyNextProps(
    val pageProps: SpotifyPageProps? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyPageProps(
    val state: SpotifyPageState? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyPageState(
    val data: SpotifyStateData? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyStateData(
    val entity: SpotifyEmbedEntity? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyEmbedEntity(
    val type: String? = null,
    val name: String? = null,
    val title: String? = null,
    val subtitle: String? = null,
    val uri: String? = null,
    val id: String? = null,
    val duration: Long? = null,
    val isExplicit: Boolean? = null,
    val artists: List<SpotifyEmbedArtist>? = null,
    val authors: List<SpotifyEmbedAuthor>? = null,
    val coverArt: SpotifyEmbedCoverArt? = null,
    val visualIdentity: SpotifyVisualIdentity? = null,
    val trackList: List<SpotifyEmbedTrackItem>? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyEmbedArtist(
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyEmbedAuthor(
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyEmbedCoverArt(
    val sources: List<SpotifyEmbedImageSource>? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyVisualIdentity(
    val image: List<SpotifyEmbedImageSource>? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyEmbedImageSource(
    val url: String? = null,
    val maxWidth: Int? = null,
    val maxHeight: Int? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyEmbedTrackItem(
    val uri: String? = null,
    val title: String? = null,
    val subtitle: String? = null,
    val duration: Long? = null,
    val isExplicit: Boolean? = null
)

// Spotify Privacy Data Export (`YourLibrary.json` and `Playlist*.json`)
@JsonClass(generateAdapter = true)
data class SpotifyYourLibraryJson(
    val tracks: List<SpotifyLibraryTrackJson>? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyLibraryTrackJson(
    val artist: String? = null,
    val album: String? = null,
    val track: String? = null,
    val uri: String? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyPlaylistsExportJson(
    val playlists: List<SpotifyExportedPlaylistJson>? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyExportedPlaylistJson(
    val name: String? = null,
    val description: String? = null,
    val items: List<SpotifyExportedPlaylistEntryJson>? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyExportedPlaylistEntryJson(
    val track: SpotifyExportedTrackObjectJson? = null,
    val episode: SpotifyExportedEpisodeJson? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyExportedTrackObjectJson(
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val trackUri: String? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyExportedEpisodeJson(
    val episodeName: String? = null,
    val showName: String? = null,
    val episodeUri: String? = null
)

object SpotifyImportSafety {
    /**
     * Generates a non-colliding playlist title (case-insensitive) so importing as a "New Playlist"
     * never silently overrides or merges into an existing playlist with the same name.
     */
    fun resolveUniquePlaylistName(desiredName: String, existingPlaylistNames: Iterable<String>): String {
        val base = desiredName.trim().ifBlank { "Spotify Import" }
        val existingLower = existingPlaylistNames.map { it.trim().lowercase() }.toHashSet()
        if (base.lowercase() !in existingLower) return base
        var suffix = 2
        while ("$base ($suffix)".lowercase() in existingLower) {
            suffix++
        }
        return "$base ($suffix)"
    }

    /**
     * Deduplicates incoming tracks by ID and filters out tracks already present in the destination
     * playlist so existing timestamps and playlist order are never overwritten.
     * Returns Pair(tracksToAdd, skippedCount).
     */
    fun partitionTracksWithoutOverride(
        tracks: List<Track>,
        existingTrackIds: Set<String>,
        skipExisting: Boolean = true
    ): Pair<List<Track>, Int> {
        val uniqueIncoming = tracks.distinctBy { it.id }
        if (!skipExisting || existingTrackIds.isEmpty()) {
            return Pair(uniqueIncoming, 0)
        }
        val toAdd = uniqueIncoming.filter { it.id !in existingTrackIds }
        return Pair(toAdd, uniqueIncoming.size - toAdd.size)
    }
}
