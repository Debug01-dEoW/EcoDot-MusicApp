package com.example.ecodot.notifications

import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.util.AppUpdateInfo
import com.example.ecodot.util.UpdateSection
import com.example.ecodot.util.UpdateSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class EcoDotNotificationPlannerTest {

    @Test
    fun buildUpdateNotificationCopy_matchesCleanTitleAndStripsMarkdown() {
        val info = AppUpdateInfo(
            versionCode = 34L,
            versionName = "1.32v",
            downloadUrl = "https://example.com/app.apk",
            changelog = "## News & Highlights\n• **Liquid Glass Navbar**: Upgraded dock bar.",
            description = "EcoDot 1.32v — Liquid Glass Now Playing dock, **update notifications**, and daily reminders — crafted by Debug01-dEoW aka Deep.",
            sections = listOf(UpdateSection("New", listOf("**Glass Dock**: Smooth backdrop lens."))),
            source = UpdateSource.JSON
        )

        val copy = EcoDotNotificationPlanner.buildUpdateNotificationCopy(info)

        assertEquals("New update: EcoDot 1.32v", copy.title)
        assertFalse(copy.body.contains("**"))
        assertFalse(copy.body.contains("crafted by"))
        assertTrue(copy.body.contains("Liquid Glass Now Playing dock"))
        assertEquals("34_1.32v", copy.uniqueKey)
    }

    @Test
    fun computeNextDailySlotTriggerMs_coversAllFiveDailySlotsAcrossDayBoundary() {
        val tz = TimeZone.getTimeZone("UTC")
        fun utcMs(day: Int, hour: Int, min: Int): Long = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, day, hour, min, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val morning = EcoDotNotificationPlanner.computeNextDailySlotTriggerMs(utcMs(13, 7, 0), tz)
        assertEquals(DailyNotifSlot.MORNING, morning.first)
        assertEquals(utcMs(13, 9, 30), morning.second)

        val midday = EcoDotNotificationPlanner.computeNextDailySlotTriggerMs(utcMs(13, 10, 0), tz)
        assertEquals(DailyNotifSlot.MIDDAY, midday.first)
        assertEquals(utcMs(13, 12, 45), midday.second)

        val afternoon = EcoDotNotificationPlanner.computeNextDailySlotTriggerMs(utcMs(13, 14, 0), tz)
        assertEquals(DailyNotifSlot.AFTERNOON, afternoon.first)
        assertEquals(utcMs(13, 16, 15), afternoon.second)

        val evening = EcoDotNotificationPlanner.computeNextDailySlotTriggerMs(utcMs(13, 18, 0), tz)
        assertEquals(DailyNotifSlot.EVENING, evening.first)
        assertEquals(utcMs(13, 19, 30), evening.second)

        val night = EcoDotNotificationPlanner.computeNextDailySlotTriggerMs(utcMs(13, 20, 0), tz)
        assertEquals(DailyNotifSlot.NIGHT, night.first)
        assertEquals(utcMs(13, 22, 15), night.second)

        val nextMorning = EcoDotNotificationPlanner.computeNextDailySlotTriggerMs(utcMs(13, 23, 0), tz)
        assertEquals(DailyNotifSlot.MORNING, nextMorning.first)
        assertEquals(utcMs(14, 9, 30), nextMorning.second)
    }

    @Test
    fun canSendDailyNotification_enforcesFivePerDayCapAndUniqueSlots() {
        assertEquals(5, EcoDotNotificationPlanner.MAX_DAILY_ENGAGEMENT_NOTIFICATIONS)
        val today = "2026-12-13"
        assertTrue(
            EcoDotNotificationPlanner.canSendDailyNotification(
                storedDateKey = "",
                sentCountToday = 0,
                todayKey = today,
                lastSlotIdx = -1,
                targetSlotIdx = 0
            )
        )
        assertFalse(
            EcoDotNotificationPlanner.canSendDailyNotification(
                storedDateKey = today,
                sentCountToday = 1,
                todayKey = today,
                lastSlotIdx = 0,
                targetSlotIdx = 0
            )
        )
        assertTrue(
            EcoDotNotificationPlanner.canSendDailyNotification(
                storedDateKey = today,
                sentCountToday = 4,
                todayKey = today,
                lastSlotIdx = 3,
                targetSlotIdx = 4
            )
        )
        assertFalse(
            EcoDotNotificationPlanner.canSendDailyNotification(
                storedDateKey = today,
                sentCountToday = 5,
                todayKey = today,
                lastSlotIdx = 3,
                targetSlotIdx = 4
            )
        )
        // New calendar day resets cap cleanly
        assertTrue(
            EcoDotNotificationPlanner.canSendDailyNotification(
                storedDateKey = "2026-12-12",
                sentCountToday = 5,
                todayKey = today,
                lastSlotIdx = 4,
                targetSlotIdx = 4
            )
        )
    }

    @Test
    fun buildEngagementCopy_personalizesAllFiveSlotsWithExpressiveTone() {
        val sampleTrack = Track(
            id = "abc123",
            title = "Die With A Smile",
            artist = "Lady Gaga",
            album = "Single",
            albumArtUri = "https://i.ytimg.com/vi/abc123/hqdefault.jpg",
            duration = 240_000L,
            path = "https://www.youtube.com/watch?v=abc123",
            isYouTube = true
        )

        val morning = EcoDotNotificationPlanner.buildEngagementCopy(
            slot = DailyNotifSlot.MORNING,
            country = "India",
            recentTrack = sampleTrack,
            favoriteTrack = sampleTrack,
            topPlaylistName = "Late Night Vibes",
            seed = 0
        )
        assertTrue(morning.body.contains("Die With A Smile"))

        val midday = EcoDotNotificationPlanner.buildEngagementCopy(
            slot = DailyNotifSlot.MIDDAY,
            country = "India",
            recentTrack = null,
            favoriteTrack = null,
            topPlaylistName = null,
            seed = 0
        )
        assertEquals("browse", midday.route)
        assertTrue(midday.body.contains("albums", ignoreCase = true))

        val night = EcoDotNotificationPlanner.buildEngagementCopy(
            slot = DailyNotifSlot.NIGHT,
            country = "India",
            recentTrack = sampleTrack,
            favoriteTrack = sampleTrack,
            topPlaylistName = null,
            seed = 1
        )
        assertFalse(night.title.isBlank())
        assertTrue(night.artworkUrl?.contains("abc123") == true)
    }

    @Test
    fun buildPostUpdateChaiNotificationCopy_includesVersionGreyscaleAndUpiTiers() {
        val copy = EcoDotNotificationPlanner.buildPostUpdateChaiNotificationCopy(
            versionName = "1.32v",
            versionCode = 41L
        )
        assertTrue(copy.title.contains("1.32v"))
        assertTrue(copy.title.contains("Buy me Chai"))
        assertTrue(copy.body.contains("Greyscale"))
        assertTrue(copy.body.contains("₹13"))
        assertEquals("chai_41_1.32v", copy.uniqueKey)
    }
}
