package com.example.ecodot.notifications

import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.util.AppUpdateInfo
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class DailyNotifSlot(
    val index: Int,
    val hour: Int,
    val minute: Int
) {
    MORNING(index = 0, hour = 9, minute = 30),
    AFTERNOON(index = 1, hour = 14, minute = 30),
    EVENING(index = 2, hour = 20, minute = 15);

    companion object {
        fun fromIndex(index: Int): DailyNotifSlot =
            entries.firstOrNull { it.index == index } ?: MORNING
    }
}

data class UpdateNotificationCopy(
    val title: String,
    val body: String,
    val uniqueKey: String
)

data class EngagementNotificationCopy(
    val title: String,
    val body: String,
    val route: String,
    val artworkUrl: String?
)

/**
 * Pure planning and formatting helpers for EcoDot's update notifications and
 * 3x/day music engagement reminders. Keeping this pure allows thorough JVM unit testing.
 */
object EcoDotNotificationPlanner {

    const val MAX_DAILY_ENGAGEMENT_NOTIFICATIONS = 3

    fun buildUpdateNotificationCopy(info: AppUpdateInfo): UpdateNotificationCopy {
        val cleanVersion = normalizeDisplayVersion(info.versionName, info.versionCode)
        val title = "New update: EcoDot $cleanVersion"

        val bodyCandidates = buildList {
            info.description?.takeIf { it.isNotBlank() }?.let { add(stripMarkdownForNotification(it)) }
            val highlightItems = info.sections
                .filter { sec ->
                    sec.title.contains("Highlight", ignoreCase = true) ||
                        sec.title.equals("New", ignoreCase = true) ||
                        sec.title.equals("Improved", ignoreCase = true)
                }
                .flatMap { it.items }
                .take(3)
            if (highlightItems.isNotEmpty()) {
                add(highlightItems.joinToString(". ") { stripMarkdownForNotification(it).trimEnd('.') } + ".")
            }
            if (info.changelog.isNotBlank()) {
                add(stripMarkdownForNotification(info.changelog))
            }
        }

        val rawSummary = bodyCandidates.firstOrNull { it.isNotBlank() }
            ?: "EcoDot $cleanVersion is here with new visual polish, smoother playback, and improvements."

        val body = clampNotificationBody(
            if (rawSummary.contains("EcoDot", ignoreCase = true)) rawSummary
            else "EcoDot $cleanVersion is here. $rawSummary"
        )

        val uniqueKey = "${info.versionCode}_${cleanVersion.lowercase(Locale.ROOT)}"
        return UpdateNotificationCopy(
            title = title,
            body = body,
            uniqueKey = uniqueKey
        )
    }

    fun normalizeDisplayVersion(versionName: String, versionCode: Long = 0L): String {
        val trimmed = versionName.trim()
        if (trimmed.isEmpty()) return if (versionCode > 0L) "Build $versionCode" else "Latest"
        return when {
            trimmed.endsWith("v", ignoreCase = true) -> trimmed.removePrefix("v").removePrefix("V")
            trimmed.startsWith("v", ignoreCase = true) -> "v" + trimmed.drop(1)
            else -> "v$trimmed"
        }
    }

    fun stripMarkdownForNotification(raw: String): String {
        return raw.lines()
            .map { line -> line.trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !line.startsWith("#") &&
                    line != "---" &&
                    !line.startsWith("Full changelog", ignoreCase = true) &&
                    !line.startsWith("Read user-guide", ignoreCase = true)
            }
            .joinToString(" ") { line ->
                line.removePrefix("- ")
                    .removePrefix("* ")
                    .removePrefix("• ")
                    .replace(Regex("^\\d+\\.\\s+"), "")
                    .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
                    .replace("**", "")
                    .replace("__", "")
                    .replace("`", "")
                    .replace(Regex("—\\s*crafted by.*$", RegexOption.IGNORE_CASE), "")
                    .trim()
            }
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun clampNotificationBody(text: String, maxChars: Int = 260): String {
        if (text.length <= maxChars) return text
        val sliced = text.take(maxChars - 1)
        val lastBreak = sliced.lastIndexOfAny(charArrayOf(' ', '.', ','))
        return (if (lastBreak > maxChars / 2) sliced.take(lastBreak) else sliced).trimEnd() + "…"
    }

    fun formatDateKey(timeMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }
        return fmt.format(Date(timeMs))
    }

    fun canSendDailyNotification(
        storedDateKey: String,
        sentCountToday: Int,
        todayKey: String,
        lastSlotIdx: Int,
        targetSlotIdx: Int
    ): Boolean {
        val effectiveSent = if (storedDateKey == todayKey) sentCountToday else 0
        if (effectiveSent >= MAX_DAILY_ENGAGEMENT_NOTIFICATIONS) return false
        if (storedDateKey == todayKey && lastSlotIdx == targetSlotIdx) return false
        return true
    }

    fun computeNextDailySlotTriggerMs(
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<DailyNotifSlot, Long> {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        for (slot in DailyNotifSlot.entries) {
            val candidate = (cal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, slot.hour)
                set(Calendar.MINUTE, slot.minute)
            }
            if (candidate.timeInMillis > nowMs + 60_000L) {
                return slot to candidate.timeInMillis
            }
        }

        // All 3 slots for today have passed -> schedule tomorrow's morning slot
        val tomorrowMorning = (cal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, DailyNotifSlot.MORNING.hour)
            set(Calendar.MINUTE, DailyNotifSlot.MORNING.minute)
        }
        return DailyNotifSlot.MORNING to tomorrowMorning.timeInMillis
    }

    fun buildEngagementCopy(
        slot: DailyNotifSlot,
        country: String,
        recentTrack: Track?,
        favoriteTrack: Track?,
        topPlaylistName: String?,
        seed: Int
    ): EngagementNotificationCopy {
        val regionLabel = country.takeIf { it.isNotBlank() && !it.equals("Global", ignoreCase = true) }
            ?: "global charts"
        val variant = ((seed % 3) + 3) % 3

        return when (slot) {
            DailyNotifSlot.MORNING -> when (variant) {
                0 -> if (recentTrack != null) {
                    EngagementNotificationCopy(
                        title = "Start your morning in tune",
                        body = "Pick up with \"${recentTrack.title}\" by ${recentTrack.artist} or let Endless Queue guide your morning.",
                        route = "home",
                        artworkUrl = recentTrack.albumArtUri
                    )
                } else {
                    EngagementNotificationCopy(
                        title = "Fresh albums & charts in $regionLabel",
                        body = "Explore today's top albums, rising artists, and personalized Quick Picks on EcoDot.",
                        route = "home",
                        artworkUrl = favoriteTrack?.albumArtUri
                    )
                }
                1 -> EngagementNotificationCopy(
                    title = "Fresh albums & charts in $regionLabel",
                    body = "Explore today's top albums, rising artists, and personalized Quick Picks on EcoDot.",
                    route = "home",
                    artworkUrl = favoriteTrack?.albumArtUri
                )
                else -> EngagementNotificationCopy(
                    title = if (!topPlaylistName.isNullOrBlank()) "Spin \"$topPlaylistName\" today" else "Your morning mix is ready",
                    body = "Tap in for crisp Liquid Glass playback, 5-band EQ tuning, and seamless AutoMix transitions.",
                    route = if (!topPlaylistName.isNullOrBlank()) "library" else "home",
                    artworkUrl = recentTrack?.albumArtUri ?: favoriteTrack?.albumArtUri
                )
            }

            DailyNotifSlot.AFTERNOON -> when (variant) {
                0 -> EngagementNotificationCopy(
                    title = "Explore new albums & genres",
                    body = "Switch up your afternoon vibe with curated Moods, Video Charts, and trending releases.",
                    route = "browse",
                    artworkUrl = favoriteTrack?.albumArtUri
                )
                1 -> if (favoriteTrack != null) {
                    EngagementNotificationCopy(
                        title = "Craving ${favoriteTrack.artist}?",
                        body = "Replay \"${favoriteTrack.title}\" or discover matching artists and 1080p music videos now.",
                        route = "search",
                        artworkUrl = favoriteTrack.albumArtUri
                    )
                } else {
                    EngagementNotificationCopy(
                        title = "Time for a quick music break",
                        body = "Dive into Quick Picks, global charts, and letter-synced Romanized lyrics in EcoDot.",
                        route = "search",
                        artworkUrl = recentTrack?.albumArtUri
                    )
                }
                else -> EngagementNotificationCopy(
                    title = "Time for a quick music break",
                    body = "Dive into Quick Picks, global charts, and letter-synced Romanized lyrics in EcoDot.",
                    route = "search",
                    artworkUrl = recentTrack?.albumArtUri
                )
            }

            DailyNotifSlot.EVENING -> when (variant) {
                0 -> if (recentTrack != null) {
                    EngagementNotificationCopy(
                        title = "Evening rewind: ${recentTrack.title}",
                        body = "Continue where you left off with ${recentTrack.artist} and wind down with Ambient Glow.",
                        route = "home",
                        artworkUrl = recentTrack.albumArtUri
                    )
                } else {
                    EngagementNotificationCopy(
                        title = "Tonight's top picks & artists",
                        body = "Check what's trending across $regionLabel tonight and explore your Listening Recap stats.",
                        route = "profile",
                        artworkUrl = favoriteTrack?.albumArtUri
                    )
                }
                1 -> EngagementNotificationCopy(
                    title = "Tonight's top picks & artists",
                    body = "Check what's trending across $regionLabel tonight and explore your Listening Recap stats.",
                    route = "profile",
                    artworkUrl = favoriteTrack?.albumArtUri
                )
                else -> EngagementNotificationCopy(
                    title = "Your late-night session awaits",
                    body = "Open your saved playlists, share custom lyric cards, or queue up a fresh endless radio.",
                    route = "library",
                    artworkUrl = recentTrack?.albumArtUri ?: favoriteTrack?.albumArtUri
                )
            }
        }
    }
}
