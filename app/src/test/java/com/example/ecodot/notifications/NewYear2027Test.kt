package com.example.ecodot.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

class NewYear2027Test {

    private val istZone = ZoneId.of("Asia/Kolkata")
    private val istTz = TimeZone.getTimeZone("Asia/Kolkata")

    private fun ms(y: Int, m: Int, d: Int, h: Int, min: Int, sec: Int = 0): Long =
        LocalDateTime.of(y, m, d, h, min, sec).atZone(istZone).toInstant().toEpochMilli()

    @Test
    fun new_year_notification_schedules_right_after_midnight_with_expected_copy() {
        val (targetYear, triggerMs) = EcoDotNotificationPlanner.computeNextNewYearTriggerMs(
            nowMs = ms(2026, 12, 31, 20, 17),
            timeZone = istTz
        )
        assertEquals(2027, targetYear)
        assertEquals(ms(2027, 1, 1, 0, 0, 10), triggerMs)

        val copy = EcoDotNotificationPlanner.buildNewYearNotificationCopy(targetYear)
        assertTrue(copy.title.contains("2027"))
        assertTrue(copy.body.contains("Happy 2027"))
        assertEquals("new_year_2027", copy.uniqueKey)
    }
}
