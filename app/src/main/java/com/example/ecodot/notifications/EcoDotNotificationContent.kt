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
    MIDDAY(index = 1, hour = 12, minute = 45),
    AFTERNOON(index = 2, hour = 16, minute = 15),
    EVENING(index = 3, hour = 19, minute = 30),
    NIGHT(index = 4, hour = 22, minute = 15);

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
 * 5x/day sarcastic, aesthetic, high-personality music engagement reminders.
 */
object EcoDotNotificationPlanner {

    const val MAX_DAILY_ENGAGEMENT_NOTIFICATIONS = 5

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
            ?: "EcoDot $cleanVersion is here with shiny upgrades, seamless AutoMix, and better vibes ✨"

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

    fun buildPostUpdateChaiNotificationCopy(
        versionName: String,
        versionCode: Long = 0L
    ): UpdateNotificationCopy {
        val cleanVersion = normalizeDisplayVersion(versionName, versionCode)
        val title = "Updated to EcoDot $cleanVersion — Buy me Chai ☕"
        val body = "You're now on $cleanVersion with real-time WebSocket Jam rooms, collaborative queue voting, host controls, FCM push alerts & verified-account protection! Enjoying EcoDot? Tap to buy Deep a chai via UPI (₹13 / ₹29 / ₹49 / ₹99)."
        return UpdateNotificationCopy(
            title = title,
            body = body,
            uniqueKey = "chai_${versionCode}_${cleanVersion.lowercase(Locale.ROOT)}"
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

    /**
     * Computes the next New Year's midnight trigger timestamp (Jan 1 at 00:00:10 local time).
     */
    fun computeNextNewYearTriggerMs(
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Int, Long> {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
        val nextYear = cal.get(Calendar.YEAR) + 1
        val target = Calendar.getInstance(timeZone).apply {
            clear()
            set(nextYear, Calendar.JANUARY, 1, 0, 0, 10)
        }
        return nextYear to target.timeInMillis
    }

    fun buildNewYearNotificationCopy(year: Int): UpdateNotificationCopy = UpdateNotificationCopy(
        title = "Happy $year ✨",
        body = "Happy $year — start the year with your favorite track.",
        uniqueKey = "new_year_$year"
    )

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

        // All 5 slots for today have passed -> schedule tomorrow's morning slot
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
                        title = "Wake up, main character 🎀✨",
                        body = "Silence isn't fixing your mood today babe. Put \"${recentTrack.title}\" on & romanticize your life immediately 💅🎧",
                        route = "home",
                        artworkUrl = recentTrack.albumArtUri
                    )
                } else {
                    EngagementNotificationCopy(
                        title = "Iced coffee & charts in $regionLabel ☕🌷",
                        body = "You really tried starting the morning with zero background music?? Cute. Fresh albums & Quick Picks are waiting ✨💅",
                        route = "home",
                        artworkUrl = favoriteTrack?.albumArtUri
                    )
                }
                1 -> EngagementNotificationCopy(
                    title = "Iced coffee & charts in $regionLabel ☕🌷",
                    body = "You really tried starting the morning with zero background music?? Cute. Fresh albums & Quick Picks are waiting ✨💅",
                    route = "home",
                    artworkUrl = favoriteTrack?.albumArtUri
                )
                else -> EngagementNotificationCopy(
                    title = if (!topPlaylistName.isNullOrBlank()) "\"$topPlaylistName\" is begging 💁‍♀️🔮" else "Morning aura check 🌸✨",
                    body = "Today's horoscope says press play on AutoMix before you get bored out of your mind. Don't fight it bestie 😘🎶",
                    route = if (!topPlaylistName.isNullOrBlank()) "library" else "home",
                    artworkUrl = recentTrack?.albumArtUri ?: favoriteTrack?.albumArtUri
                )
            }

            DailyNotifSlot.MIDDAY -> when (variant) {
                0 -> EngagementNotificationCopy(
                    title = "Mentally checked out yet? 🦋🪩",
                    body = "Pretend you're in a dramatic soft-lit edit rn—new albums, Moods & glossy tracks in Browse just dropped for u 💖💿",
                    route = "browse",
                    artworkUrl = favoriteTrack?.albumArtUri
                )
                1 -> if (favoriteTrack != null) {
                    EngagementNotificationCopy(
                        title = "Obsessed much? 💅🤭",
                        body = "Not to expose u, but \"${favoriteTrack.title}\" by ${favoriteTrack.artist} misses carrying your whole personality 💕🎧",
                        route = "search",
                        artworkUrl = favoriteTrack.albumArtUri
                    )
                } else {
                    EngagementNotificationCopy(
                        title = "Stop scrolling, serve vibes 🫧💎",
                        body = "Give those two overworked brain cells a glamorous beat drop instead of doom-scrolling all lunch break ✨🙄",
                        route = "browse",
                        artworkUrl = recentTrack?.albumArtUri
                    )
                }
                else -> EngagementNotificationCopy(
                    title = "Stop scrolling, serve vibes 🫧💎",
                    body = "Give those two overworked brain cells a glamorous beat drop instead of doom-scrolling all lunch break ✨🙄",
                    route = "browse",
                    artworkUrl = recentTrack?.albumArtUri ?: favoriteTrack?.albumArtUri
                )
            }

            DailyNotifSlot.AFTERNOON -> when (variant) {
                0 -> EngagementNotificationCopy(
                    title = "4 PM personality crash 🪩😵‍💫",
                    body = "Your productivity officially left the group chat. Fix the vibe with fresh albums, charts & AutoMix transitions 💅✨",
                    route = "browse",
                    artworkUrl = favoriteTrack?.albumArtUri
                )
                1 -> if (favoriteTrack != null) {
                    EngagementNotificationCopy(
                        title = "New crush or new album? 💖👀",
                        body = "At least \"${favoriteTrack.title}\" won't dry-text you \"k\". Go explore similar bops & 1080p visuals right now 🌷🎶",
                        route = "search",
                        artworkUrl = favoriteTrack.albumArtUri
                    )
                } else {
                    EngagementNotificationCopy(
                        title = "Vibe rescue in progress 🌸🔥",
                        body = "Hair flip, volume all the way up, ignore every single problem. Quick Picks & Romanized lyrics are glowing for u 💋🔊",
                        route = "search",
                        artworkUrl = recentTrack?.albumArtUri
                    )
                }
                else -> EngagementNotificationCopy(
                    title = "Vibe rescue in progress 🌸🔥",
                    body = "Hair flip, volume all the way up, ignore every single problem. Quick Picks & $regionLabel charts are glowing for u 💋🔊",
                    route = "search",
                    artworkUrl = recentTrack?.albumArtUri
                )
            }

            DailyNotifSlot.EVENING -> when (variant) {
                0 -> if (recentTrack != null) {
                    EngagementNotificationCopy(
                        title = "Golden hour cinema 🌇🥂",
                        body = "Walking around acting unbothered requires \"${recentTrack.title}\"—let ${recentTrack.artist} narrate your evening strut 💫🎀",
                        route = "home",
                        artworkUrl = recentTrack.albumArtUri
                    )
                } else {
                    EngagementNotificationCopy(
                        title = "Hot girl walk alert 💃🌸",
                        body = "Your headphones look criminally neglected tonight. Pull up $regionLabel's trending bops & Ambient Glow ✨🎧",
                        route = "home",
                        artworkUrl = favoriteTrack?.albumArtUri
                    )
                }
                1 -> EngagementNotificationCopy(
                    title = "Hot girl walk alert 💃🌸",
                    body = "Your headphones look criminally neglected tonight. Pull up $regionLabel's trending bops & Ambient Glow ✨🎧",
                    route = "profile",
                    artworkUrl = favoriteTrack?.albumArtUri
                )
                else -> EngagementNotificationCopy(
                    title = "Pretty lights, prettier stats 🪩🖤",
                    body = "Check your Most Played & Listening Recap before yet another chaotic song secretly owns your whole month 😭💅",
                    route = "library",
                    artworkUrl = recentTrack?.albumArtUri ?: favoriteTrack?.albumArtUri
                )
            }

            DailyNotifSlot.NIGHT -> when (variant) {
                0 -> if (favoriteTrack != null) {
                    EngagementNotificationCopy(
                        title = "10 PM delusions club 🌙🥀",
                        body = "Why go to sleep normally when \"${favoriteTrack.title}\" hits 10x harder under dim fairy lights? Just press play babe 💫🎶",
                        route = "library",
                        artworkUrl = favoriteTrack.albumArtUri
                    )
                } else {
                    EngagementNotificationCopy(
                        title = "10 PM delusions club 🌙🥀",
                        body = "Why pay for therapy when you can dramatic whisper-sing Romanized lyrics in the dark on EcoDot? ✨🎧",
                        route = "home",
                        artworkUrl = recentTrack?.albumArtUri
                    )
                }
                1 -> EngagementNotificationCopy(
                    title = "Glossy midnight session 🫧🤍",
                    body = "Skin routine done, mood unreasonably cinematic. Queue up AutoMix & match tracks until you fall asleep gracefully 🎀🖤",
                    route = "home",
                    artworkUrl = recentTrack?.albumArtUri ?: favoriteTrack?.albumArtUri
                )
                else -> EngagementNotificationCopy(
                    title = "Caught feeling things? 💀✨",
                    body = "Make a gorgeous Lyric Story card or disappear into endless chill radio before anyone sees u staring at the ceiling 🔮🎶",
                    route = "library",
                    artworkUrl = favoriteTrack?.albumArtUri ?: recentTrack?.albumArtUri
                )
            }
        }
    }
}
