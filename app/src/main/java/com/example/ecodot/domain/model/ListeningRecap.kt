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

    @Immutable
    data class MostPlayedTrackRow(
        val track: Track,
        val playCount: Int,
        val minutesListened: Int
    )

    @Immutable
    data class MostPlayedArtistRow(
        val name: String,
        val artistId: String?,
        val artworkUrl: String?,
        val playCount: Int,
        val uniqueTracks: Int,
        val minutesListened: Int
    )

    @Immutable
    data class MostPlayedInsights(
        val totalPlays: Int = 0,
        val totalMinutesListened: Int = 0,
        val formattedTotalTime: String = "0m",
        val tracks: List<MostPlayedTrackRow> = emptyList(),
        val artists: List<MostPlayedArtistRow> = emptyList()
    )

    fun calculateMostPlayedInsights(
        mostPlayedTracks: List<Track>,
        playbackHistory: List<PlaybackHistoryWithTrack>,
        lastSevenDaysOnly: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): MostPlayedInsights {
        val weekCutoffMs = nowMs - ONE_WEEK_MS
        val filteredHistory = if (lastSevenDaysOnly) {
            playbackHistory.filter { it.history.timestamp >= weekCutoffMs }
        } else {
            playbackHistory
        }

        val historyCounts = HashMap<String, Int>()
        val tracksById = LinkedHashMap<String, Track>()
        if (!lastSevenDaysOnly) {
            mostPlayedTracks.forEach { tracksById[it.id] = it }
        }
        filteredHistory.forEach { entry ->
            historyCounts[entry.track.id] = (historyCounts[entry.track.id] ?: 0) + 1
            if (entry.track.id !in tracksById) {
                tracksById[entry.track.id] = entry.track
            }
        }

        val trackRows = tracksById.values.mapNotNull { t ->
            val plays = if (lastSevenDaysOnly) {
                historyCounts[t.id] ?: 0
            } else {
                maxOf(t.playCount.coerceAtLeast(0), historyCounts[t.id] ?: 0)
            }
            if (plays <= 0) return@mapNotNull null
            val totalMs = plays.toLong() * t.duration.coerceAtLeast(0L)
            val mins = ((totalMs + 30_000L) / 60_000L).toInt().coerceAtLeast(if (totalMs > 0L) 1 else 0)
            MostPlayedTrackRow(track = t, playCount = plays, minutesListened = mins)
        }.sortedWith(
            compareByDescending<MostPlayedTrackRow> { it.playCount }
                .thenByDescending { it.minutesListened }
                .thenByDescending { it.track.lastPlayedAt ?: 0L }
                .thenBy { it.track.title }
        )

        if (trackRows.isEmpty()) return MostPlayedInsights()

        val artistMap = LinkedHashMap<String, MutableArtistRow>()
        trackRows.forEach { row ->
            val rawName = row.track.artist.trim()
            if (rawName.isNotEmpty() && !rawName.equals("Unknown Artist", ignoreCase = true)) {
                val key = rawName.lowercase()
                val acc = artistMap[key]
                val totalMs = row.playCount.toLong() * row.track.duration.coerceAtLeast(0L)
                if (acc == null) {
                    artistMap[key] = MutableArtistRow(
                        name = rawName,
                        artistId = row.track.artistId,
                        artworkUrl = row.track.albumArtUri,
                        plays = row.playCount,
                        trackIds = hashSetOf(row.track.id),
                        totalDurationMs = totalMs
                    )
                } else {
                    if (acc.artistId.isNullOrBlank() && !row.track.artistId.isNullOrBlank()) {
                        acc.artistId = row.track.artistId
                    }
                    if (acc.artworkUrl.isNullOrBlank() && !row.track.albumArtUri.isNullOrBlank()) {
                        acc.artworkUrl = row.track.albumArtUri
                    }
                    acc.plays += row.playCount
                    acc.trackIds.add(row.track.id)
                    acc.totalDurationMs += totalMs
                }
            }
        }

        val artistRows = artistMap.values.map { a ->
            val mins = ((a.totalDurationMs + 30_000L) / 60_000L).toInt()
                .coerceAtLeast(if (a.totalDurationMs > 0L) 1 else 0)
            MostPlayedArtistRow(
                name = a.name,
                artistId = a.artistId,
                artworkUrl = a.artworkUrl,
                playCount = a.plays,
                uniqueTracks = a.trackIds.size,
                minutesListened = mins
            )
        }.sortedWith(
            compareByDescending<MostPlayedArtistRow> { it.playCount }
                .thenByDescending { it.minutesListened }
                .thenBy { it.name }
        )

        val totalPlays = trackRows.sumOf { it.playCount }
        val totalDurationMs = trackRows.sumOf { it.playCount.toLong() * it.track.duration.coerceAtLeast(0L) }
        val totalMins = (totalDurationMs / 60_000L).toInt()
            .coerceAtLeast(if (totalDurationMs > 0L) 1 else 0)

        return MostPlayedInsights(
            totalPlays = totalPlays,
            totalMinutesListened = totalMins,
            formattedTotalTime = formatListeningDuration(totalMins),
            tracks = trackRows,
            artists = artistRows
        )
    }

    private data class MutableArtistRow(
        val name: String,
        var artistId: String?,
        var artworkUrl: String?,
        var plays: Int,
        val trackIds: MutableSet<String>,
        var totalDurationMs: Long
    )
}
