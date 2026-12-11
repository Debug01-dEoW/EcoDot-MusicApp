package com.example.ecodot.domain.model

import androidx.compose.runtime.Immutable
import com.example.ecodot.data.local.entities.PlaybackHistoryWithTrack
import com.example.ecodot.data.local.entities.Track

@Immutable
data class RecapTopTrack(
    val track: Track,
    val playCount: Int
)

@Immutable
data class ListeningRecapStats(
    val totalPlays: Int = 0,
    val totalMinutesListened: Int = 0,
    val formattedListeningTime: String = "0m",
    val playsThisWeek: Int = 0,
    val uniqueTracksCount: Int = 0,
    val uniqueArtistsCount: Int = 0,
    val topArtist: String? = null,
    val topArtistPlays: Int = 0,
    val topVibeLabel: String = "Discovery",
    val topTracks: List<RecapTopTrack> = emptyList()
) {
    val hasListeningData: Boolean
        get() = totalPlays > 0 || topTracks.isNotEmpty()
}

/**
 * Pure calculator deriving lifetime and weekly EcoDot Listening Recap insights
 * from persisted Room playback history and track play counts.
 */
object ListeningRecapCalculator {

    private const val ONE_WEEK_MS = 7L * 24L * 60L * 60L * 1000L

    fun formatListeningDuration(totalMinutes: Int): String {
        val safeMinutes = totalMinutes.coerceAtLeast(0)
        if (safeMinutes == 0) return "0m"
        val hours = safeMinutes / 60
        val remainingMinutes = safeMinutes % 60
        return when {
            hours <= 0 -> "${remainingMinutes}m"
            remainingMinutes == 0 -> "${hours}h"
            else -> "${hours}h ${remainingMinutes}m"
        }
    }

    fun calculate(
        mostPlayedTracks: List<Track>,
        playbackHistory: List<PlaybackHistoryWithTrack>,
        favoriteGenres: List<String> = emptyList(),
        nowMs: Long = System.currentTimeMillis()
    ): ListeningRecapStats {
        val historyCountsByTrackId = HashMap<String, Int>()
        val tracksById = LinkedHashMap<String, Track>()

        mostPlayedTracks.forEach { track ->
            tracksById[track.id] = track
        }
        playbackHistory.forEach { entry ->
            historyCountsByTrackId[entry.track.id] = (historyCountsByTrackId[entry.track.id] ?: 0) + 1
            if (entry.track.id !in tracksById) {
                tracksById[entry.track.id] = entry.track
            }
        }

        val effectiveEntries = tracksById.values.mapNotNull { track ->
            val plays = maxOf(track.playCount.coerceAtLeast(0), historyCountsByTrackId[track.id] ?: 0)
            if (plays <= 0) null else RecapTrackAggregate(track, plays)
        }

        if (effectiveEntries.isEmpty()) {
            val vibe = favoriteGenres.firstOrNull { it.isNotBlank() }?.trim() ?: "Discovery"
            return ListeningRecapStats(topVibeLabel = vibe)
        }

        val totalPlays = effectiveEntries.sumOf { it.plays }
        val totalDurationMs = effectiveEntries.sumOf { agg ->
            agg.plays.toLong() * agg.track.duration.coerceAtLeast(0L)
        }
        val rawMinutes = (totalDurationMs / 60_000L).toInt()
        val totalMinutesListened = if (rawMinutes == 0 && totalDurationMs > 0L) 1 else rawMinutes

        val weekCutoffMs = nowMs - ONE_WEEK_MS
        val playsThisWeek = playbackHistory.count { it.history.timestamp >= weekCutoffMs }

        val artistAggregates = LinkedHashMap<String, ArtistPlayAccumulator>()
        val genreCounts = HashMap<String, Int>()

        effectiveEntries.forEach { agg ->
            val rawArtist = agg.track.artist.trim()
            if (rawArtist.isNotEmpty() && !rawArtist.equals("Unknown Artist", ignoreCase = true)) {
                val key = rawArtist.lowercase()
                val existing = artistAggregates[key]
                if (existing == null) {
                    artistAggregates[key] = ArtistPlayAccumulator(
                        displayName = rawArtist,
                        plays = agg.plays,
                        uniqueTracks = 1
                    )
                } else {
                    existing.plays += agg.plays
                    existing.uniqueTracks += 1
                }
            }

            val rawGenre = agg.track.genre?.trim().orEmpty()
            if (rawGenre.isNotEmpty()) {
                genreCounts[rawGenre] = (genreCounts[rawGenre] ?: 0) + agg.plays
            }
        }

        val topArtistAcc = artistAggregates.values.maxWithOrNull(
            compareBy<ArtistPlayAccumulator> { it.plays }
                .thenBy { it.uniqueTracks }
        )

        val topGenreFromTracks = genreCounts.maxByOrNull { it.value }?.key
        val topVibeLabel = favoriteGenres.firstOrNull { it.isNotBlank() }?.trim()
            ?: topGenreFromTracks
            ?: topArtistAcc?.displayName
            ?: "Discovery"

        val topTracks = effectiveEntries
            .sortedWith(
                compareByDescending<RecapTrackAggregate> { it.plays }
                    .thenByDescending { it.track.lastPlayedAt ?: 0L }
                    .thenBy { it.track.title }
            )
            .take(3)
            .map { RecapTopTrack(track = it.track, playCount = it.plays) }

        return ListeningRecapStats(
            totalPlays = totalPlays,
            totalMinutesListened = totalMinutesListened,
            formattedListeningTime = formatListeningDuration(totalMinutesListened),
            playsThisWeek = playsThisWeek,
            uniqueTracksCount = effectiveEntries.size,
            uniqueArtistsCount = artistAggregates.size,
            topArtist = topArtistAcc?.displayName,
            topArtistPlays = topArtistAcc?.plays ?: 0,
            topVibeLabel = topVibeLabel,
            topTracks = topTracks
        )
    }

    private data class RecapTrackAggregate(
        val track: Track,
        val plays: Int
    )

    private data class ArtistPlayAccumulator(
        val displayName: String,
        var plays: Int,
        var uniqueTracks: Int
    )
}
