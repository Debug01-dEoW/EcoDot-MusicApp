package com.example.ecodot.notifications

import com.example.ecodot.ui.components.NewYearCelebrationMath
import com.example.ecodot.ui.components.NewYearPhase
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
    fun resolvePhase_gates_strictly_dec31_to_jan2() {
        assertEquals(NewYearPhase.HIDDEN, NewYearCelebrationMath.resolvePhase(ms(2026, 12, 30, 23, 59), istZone))
        assertEquals(NewYearPhase.COUNTDOWN, NewYearCelebrationMath.resolvePhase(ms(2026, 12, 31, 20, 17), istZone))
        assertEquals(NewYearPhase.CELEBRATION, NewYearCelebrationMath.resolvePhase(ms(2027, 1, 1, 0, 0), istZone))
        assertEquals(NewYearPhase.CELEBRATION, NewYearCelebrationMath.resolvePhase(ms(2027, 1, 2, 23, 59), istZone))
        assertEquals(NewYearPhase.HIDDEN, NewYearCelebrationMath.resolvePhase(ms(2027, 1, 3, 0, 0), istZone))
    }

    @Test
    fun countdown_and_remaining_ms_format_cleanly() {
        val remaining = NewYearCelebrationMath.remainingMsToMidnight(ms(2026, 12, 31, 20, 17, 30), istZone)
        assertEquals("03:42:30", NewYearCelebrationMath.formatCountdown(remaining))
        assertEquals("05:10", NewYearCelebrationMath.formatCountdown(310_000L))
        assertEquals("00:00", NewYearCelebrationMath.formatCountdown(0L))
    }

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

    @Test
    fun firework_and_confetti_specs_are_non_empty_and_bounded() {
        val bursts = NewYearCelebrationMath.buildFireworkBursts()
        val confetti = NewYearCelebrationMath.buildConfettiField(count = 38)
        assertTrue(bursts.isNotEmpty())
        assertEquals(38, confetti.size)
        bursts.forEach {
            assertTrue(it.xFrac in 0f..1f)
            assertTrue(it.peakYFrac in 0f..1f)
            assertTrue(it.particleCount > 0)
        }
    }
}
