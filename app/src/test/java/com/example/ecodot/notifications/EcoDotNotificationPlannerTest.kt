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
    fun computeNextDailySlotTriggerMs_picksMorningAfternoonEveningAcrossDayBoundary() {
        val tz = TimeZone.getTimeZone("UTC")
        fun utcMs(day: Int, hour: Int, min: Int): Long = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, day, hour, min, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val earlyMorning = EcoDotNotificationPlanner.computeNextDailySlotTriggerMs(utcMs(13, 7, 0), tz)
        assertEquals(DailyNotifSlot.MORNING, earlyMorning.first)
        assertEquals(utcMs(13, 9, 30), earlyMorning.second)

        val midday = EcoDotNotificationPlanner.computeNextDailySlotTriggerMs(utcMs(13, 10, 0), tz)
        assertEquals(DailyNotifSlot.AFTERNOON, midday.first)
        assertEquals(utcMs(13, 14, 30), midday.second)

        val lateAfternoon = EcoDotNotificationPlanner.computeNextDailySlotTriggerMs(utcMs(13, 16, 0), tz)
        assertEquals(DailyNotifSlot.EVENING, lateAfternoon.first)
        assertEquals(utcMs(13, 20, 15), lateAfternoon.second)

        val lateNight = EcoDotNotificationPlanner.computeNextDailySlotTriggerMs(utcMs(13, 22, 0), tz)
        assertEquals(DailyNotifSlot.MORNING, lateNight.first)
        assertEquals(utcMs(14, 9, 30), lateNight.second)
    }

    @Test
    fun canSendDailyNotification_enforcesThreePerDayCapAndUniqueSlots() {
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
                sentCountToday = 2,
                todayKey = today,
                lastSlotIdx = 1,
                targetSlotIdx = 2
            )
        )
        assertFalse(
            EcoDotNotificationPlanner.canSendDailyNotification(
                storedDateKey = today,
                sentCountToday = 3,
                todayKey = today,
                lastSlotIdx = 1,
                targetSlotIdx = 2
            )
        )
        // New calendar day resets cap cleanly
        assertTrue(
            EcoDotNotificationPlanner.canSendDailyNotification(
                storedDateKey = "2026-12-12",
                sentCountToday = 3,
                todayKey = today,
                lastSlotIdx = 2,
                targetSlotIdx = 2
            )
        )
    }

    @Test
    fun buildEngagementCopy_personalizesWithTrackCountryAndPlaylist() {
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

        val afternoon = EcoDotNotificationPlanner.buildEngagementCopy(
            slot = DailyNotifSlot.AFTERNOON,
            country = "India",
            recentTrack = null,
            favoriteTrack = null,
            topPlaylistName = null,
            seed = 0
        )
        assertEquals("browse", afternoon.route)
        assertTrue(afternoon.title.contains("albums", ignoreCase = true))

        val evening = EcoDotNotificationPlanner.buildEngagementCopy(
            slot = DailyNotifSlot.EVENING,
            country = "India",
            recentTrack = sampleTrack,
            favoriteTrack = sampleTrack,
            topPlaylistName = "Late Night Vibes",
            seed = 1
        )
        assertEquals("profile", evening.route)
        assertTrue(evening.body.contains("India"))
    }
}
