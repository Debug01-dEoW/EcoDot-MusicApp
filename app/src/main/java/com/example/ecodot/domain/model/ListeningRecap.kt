package com.example.ecodot.domain.model

import androidx.compose.runtime.Immutable
import com.example.ecodot.data.local.entities.PlaybackHistoryWithTrack
import com.example.ecodot.data.local.entities.Track
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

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
    private const val REAL_PLAY_MIN_GAP_MS = 15_000L

    /**
     * Counts genuine plays from raw playback history by collapsing rapid duplicate bursts
     * (e.g., repeated transitions/reloads for the same track within 15 seconds).
     */
    fun countRealPlaysByTrack(
        history: List<PlaybackHistoryWithTrack>,
        minGapMs: Long = REAL_PLAY_MIN_GAP_MS
    ): Map<String, Int> {
        if (history.isEmpty()) return emptyMap()
        val counts = HashMap<String, Int>()
        val lastAcceptedByTrack = HashMap<String, Long>()
        history.sortedBy { it.history.timestamp }.forEach { entry ->
            val trackId = entry.track.id
            val ts = entry.history.timestamp
            val prev = lastAcceptedByTrack[trackId]
            if (prev == null || (ts - prev) >= minGapMs) {
                counts[trackId] = (counts[trackId] ?: 0) + 1
                lastAcceptedByTrack[trackId] = ts
            }
        }
        return counts
    }

    private fun isRealTrack(track: Track): Boolean {
        val t = track.title.trim()
        return t.isNotEmpty() && !t.equals("Unknown", ignoreCase = true) && !t.equals("Unknown Title", ignoreCase = true)
    }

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
            mostPlayedTracks.forEach { if (isRealTrack(it)) tracksById[it.id] = it }
        }
        filteredHistory.forEach { entry ->
            if (isRealTrack(entry.track)) {
                historyCounts[entry.track.id] = (historyCounts[entry.track.id] ?: 0) + 1
                if (entry.track.id !in tracksById) {
                    tracksById[entry.track.id] = entry.track
                }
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
            val mins = if (totalMs > 0L) {
                ((totalMs + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
            } else {
                0
            }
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

@Immutable
data class DayPlayPoint(
    val date: LocalDate,
    val shortLabel: String,
    val playCount: Int,
    val isToday: Boolean
)

@Immutable
data class ProfileInsights(
    val recap: ListeningRecapStats = ListeningRecapStats(),
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val activeDaysCount: Int = 0,
    val avgPlaysPerActiveDay: Int = 0,
    val peakWindowLabel: String = "No data yet",
    val peakHour: Int? = null,
    val last7Days: List<DayPlayPoint> = emptyList(),
    val topAlbumTitle: String? = null,
    val topAlbumPlays: Int = 0,
    val topArtists: List<ListeningRecapCalculator.MostPlayedArtistRow> = emptyList(),
    val topTracks: List<ListeningRecapCalculator.MostPlayedTrackRow> = emptyList(),
    val topGenres: List<Pair<String, Int>> = emptyList()
)

/**
 * Computes authentic, deep listening analytics from persisted Room playback history and track counts.
 * Zero placeholder or fabricated numbers.
 */
object ProfileInsightsCalculator {

    fun calculate(
        mostPlayedTracks: List<Track>,
        playbackHistory: List<PlaybackHistoryWithTrack>,
        favoriteGenres: List<String> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ProfileInsights {
        val recap = ListeningRecapCalculator.calculate(
            mostPlayedTracks = mostPlayedTracks,
            playbackHistory = playbackHistory,
            favoriteGenres = favoriteGenres,
            nowMs = nowMs
        )
        val detailed = ListeningRecapCalculator.calculateMostPlayedInsights(
            mostPlayedTracks = mostPlayedTracks,
            playbackHistory = playbackHistory,
            lastSevenDaysOnly = false,
            nowMs = nowMs
        )

        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val playsByDate = HashMap<LocalDate, Int>()
        val hourCounts = IntArray(24)

        playbackHistory.forEach { entry ->
            val zdt = Instant.ofEpochMilli(entry.history.timestamp).atZone(zoneId)
            val d = zdt.toLocalDate()
            playsByDate[d] = (playsByDate[d] ?: 0) + 1
            hourCounts[zdt.hour] += 1
        }

        // Last 7 days bar points (oldest -> today)
        val last7 = (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            DayPlayPoint(
                date = d,
                shortLabel = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).take(3),
                playCount = playsByDate[d] ?: 0,
                isToday = d == today
            )
        }

        // Current daily listening streak (accepts today or yesterday as active tail)
        val sortedDatesDesc = playsByDate.keys.sortedDescending()
        var currentStreak = 0
        if (sortedDatesDesc.isNotEmpty()) {
            val anchor = when {
                playsByDate.containsKey(today) -> today
                playsByDate.containsKey(today.minusDays(1)) -> today.minusDays(1)
                else -> null
            }
            if (anchor != null) {
                var cursor: LocalDate = anchor
                while (playsByDate.containsKey(cursor)) {
                    currentStreak += 1
                    cursor = cursor.minusDays(1)
                }
            }
        }

        // Longest streak across all recorded dates
        var longestStreak = 0
        if (sortedDatesDesc.isNotEmpty()) {
            val asc = sortedDatesDesc.asReversed()
            var run = 1
            longestStreak = 1
            for (i in 1 until asc.size) {
                if (asc[i] == asc[i - 1].plusDays(1)) {
                    run += 1
                    if (run > longestStreak) longestStreak = run
                } else {
                    run = 1
                }
            }
        }

        // Peak hour window
        val peakHourIdx = hourCounts.indices.maxByOrNull { hourCounts[it] }?.takeIf { hourCounts[it] > 0 }
        val peakWindowLabel = when (peakHourIdx) {
            null -> "Not enough plays yet"
            in 4..6 -> "Early Dawn · 4 – 7 AM"
            in 7..10 -> "Morning Listener · 7 – 11 AM"
            in 11..15 -> "Afternoon Groove · 11 AM – 4 PM"
            in 16..19 -> "Golden Hour · 4 – 8 PM"
            in 20..22 -> "Night Owl · 8 – 11 PM"
            else -> "Midnight Listener · 11 PM – 4 AM"
        }

        // Top album & real genre breakdown from played tracks
        val albumCounts = HashMap<String, Int>()
        val genreCounts = HashMap<String, Int>()
        detailed.tracks.forEach { row ->
            val albumName = row.track.album.trim()
            if (albumName.isNotEmpty() && !albumName.equals("Unknown Album", ignoreCase = true) && !albumName.equals("Single", ignoreCase = true)) {
                albumCounts[albumName] = (albumCounts[albumName] ?: 0) + row.playCount
            }
            val genreName = row.track.genre?.trim().orEmpty()
            if (genreName.isNotEmpty()) {
                genreCounts[genreName] = (genreCounts[genreName] ?: 0) + row.playCount
            }
        }
        val topAlbumEntry = albumCounts.maxByOrNull { it.value }
        val topGenres = genreCounts.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key to it.value }

        val activeDays = playsByDate.size
        val avgPlaysPerActiveDay = if (activeDays > 0) {
            ((playbackHistory.size.toFloat() / activeDays.toFloat()) + 0.5f).toInt().coerceAtLeast(1)
        } else 0

        return ProfileInsights(
            recap = recap,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            activeDaysCount = activeDays,
            avgPlaysPerActiveDay = avgPlaysPerActiveDay,
            peakWindowLabel = peakWindowLabel,
            peakHour = peakHourIdx,
            last7Days = last7,
            topAlbumTitle = topAlbumEntry?.key,
            topAlbumPlays = topAlbumEntry?.value ?: 0,
            topArtists = detailed.artists.take(5),
            topTracks = detailed.tracks.take(5),
            topGenres = topGenres
        )
    }
}
