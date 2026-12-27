package com.example.ecodot.domain.model

import com.example.ecodot.data.local.entities.PlaybackHistory
import com.example.ecodot.data.local.entities.PlaybackHistoryWithTrack
import com.example.ecodot.data.local.entities.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DynamicFeedAndAuthTest {

    private val utc = ZoneId.of("UTC")

    private fun epoch(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        ZonedDateTime.of(year, month, day, hour, 0, 0, 0, utc).toInstant().toEpochMilli()

    @Test
    fun `christmas global festival matches globally and country-specific beats global`() {
        val dec25 = epoch(2026, 12, 25, 20)
        val global = DynamicFeedEngine.resolve("Global", "ZZ", "🌍", dec25, utc)
        assertTrue(global.isFestivalActive)
        assertEquals("Christmas & Holiday Glow", global.activeEvent?.title)

        val diwali = epoch(2026, 11, 8, 19)
        val india = DynamicFeedEngine.resolve("India", "IN", "🇮🇳", diwali, utc)
        assertEquals("Diwali — Festival of Lights", india.activeEvent?.title)

        val brazilOnDiwali = DynamicFeedEngine.resolve("Brazil", "BR", "🇧🇷", diwali, utc)
        assertEquals(null, brazilOnDiwali.activeEvent)
        assertEquals("Sunday", brazilOnDiwali.dayVibe.dayName)
    }

    @Test
    fun `day of week and time slot resolve correctly on regular days`() {
        val friNight = epoch(2026, 6, 5, 21) // Friday 21:00 UTC
        val ctx = DynamicFeedEngine.resolve("United States", "US", "🇺🇸", friNight, utc)
        assertEquals("Friday", ctx.dayVibe.dayName)
        assertEquals("Night", ctx.timeSlot.label)
        assertEquals("Friday Night Turn Up", ctx.heroTitle)
        assertTrue(ctx.recommendedQuery.contains("united states", ignoreCase = true))
    }

    @Test
    fun `auth validation enforces 10-char password rules, username format, and google-only admin keys`() {
        assertTrue(AuthValidation.isValidEmail("user@gmail.com"))
        assertFalse(AuthValidation.isValidEmail("not-an-email"))
        assertTrue(AuthValidation.isValidOtp6("482910"))
        assertFalse(AuthValidation.isValidOtp6("48a910"))
        assertFalse(AuthValidation.isValidOtp6("1234"))

        // 10+ chars, 1 uppercase, 1 lowercase, 1 special/unique character
        assertTrue(AuthValidation.isStrongPassword("EcoDot@2026"))
        assertTrue(AuthValidation.isStrongPassword("My_Strong!Pw"))
        assertFalse(AuthValidation.isStrongPassword("EcoDot@1"))       // too short (<10)
        assertFalse(AuthValidation.isStrongPassword("ecodot@2026"))    // missing uppercase
        assertFalse(AuthValidation.isStrongPassword("ECODOT@2026"))    // missing lowercase
        assertFalse(AuthValidation.isStrongPassword("EcoDot2026"))     // missing special char
        assertFalse(AuthValidation.isStrongPassword("EcoDot 2026"))    // whitespace is not special char

        val partial = AuthValidation.evaluatePassword("EcoDot1234")
        assertTrue(partial.hasMinLength)
        assertTrue(partial.hasUppercase)
        assertTrue(partial.hasLowercase)
        assertFalse(partial.hasSpecialChar)
        assertFalse(partial.allMet)

        // Username rules & non-identifying fallback handle (no symbols, commas, slashes, or trailing '_')
        assertTrue(AuthValidation.isValidUsername("night_owl99"))
        assertTrue(AuthValidation.isValidUsername("listener_axynqq"))
        assertTrue(AuthValidation.isValidUsername("@eco_listener"))
        assertFalse(AuthValidation.isValidUsername("ab"))
        assertFalse(AuthValidation.isValidUsername("bad name!"))
        assertFalse(AuthValidation.isValidUsername("bad,name"))
        assertFalse(AuthValidation.isValidUsername("bad/name"))
        assertFalse(AuthValidation.isValidUsername("bad.name"))
        assertFalse(AuthValidation.isValidUsername("bad-name"))
        assertFalse(AuthValidation.isValidUsername("trailing_"))
        assertFalse(AuthValidation.isValidUsername("_leading"))
        assertEquals("clean_name9", AuthValidation.filterUsernameInput("clean,/!_name9"))
        assertEquals("night_owl", AuthValidation.normalizeUsername("  @Night_Owl "))
        val fallbackHandle = AuthValidation.generateDefaultUsername("AbC123xyzUid")
        assertTrue(AuthValidation.isValidUsername(fallbackHandle))
        assertTrue(fallbackHandle.startsWith("listener_"))

        // Friend online vibe matching
        val shared = FriendPresenceMatcher.describeSharedVibe(
            myGenres = listOf("Pop", "Hip-Hop"),
            friendGenres = listOf("hip-hop", "Jazz"),
            myVibe = "Late Night",
            friendVibe = "Chill"
        )
        assertTrue(shared.contains("hip-hop", ignoreCase = true))
        val vibeMatch = FriendPresenceMatcher.describeSharedVibe(
            myGenres = listOf("Pop"),
            friendGenres = listOf("Jazz"),
            myVibe = "Late Night",
            friendVibe = "Late Night"
        )
        assertTrue(vibeMatch.contains("Late Night"))

        // Display handle never leaks real name
        val signedIn = AuthSessionState(
            mode = AuthMode.GOOGLE_VERIFIED,
            displayName = "Private Real Name",
            username = "music_fox"
        )
        assertEquals("@music_fox", signedIn.displayHandle)
        assertFalse(signedIn.displayHandle.contains("Private"))
        val guest = AuthSessionState(mode = AuthMode.GUEST, displayName = "Should Not Show")
        assertEquals("Guest Listener", guest.displayHandle)

        // Admin unique key ONLY for Google provider (never Guest or password-only)
        assertTrue(AuthValidation.isGoogleProviderOnly(isAnonymous = false, listOf("google.com")))
        assertFalse(AuthValidation.isGoogleProviderOnly(isAnonymous = true, listOf("google.com")))
        assertFalse(AuthValidation.isGoogleProviderOnly(isAnonymous = false, listOf("password")))
        assertFalse(AuthValidation.isGoogleProviderOnly(isAnonymous = true, listOf("anonymous")))
        val k1 = AuthValidation.generateGoogleAccountKey()
        val k2 = AuthValidation.generateGoogleAccountKey()
        assertTrue(k1.startsWith("ECDK_"))
        assertTrue(k1.length in 32..128)
        assertTrue(k1 != k2)

        assertEquals("a•••d@gmail.com", AuthValidation.maskEmail("anand@gmail.com"))

        val now = 100_000L
        assertEquals(0, AuthValidation.computeCooldownRemainingSec(2, now - 1000L, now))
        assertTrue(AuthValidation.computeCooldownRemainingSec(3, now - 2000L, now) in 12..14)
        assertEquals(0, AuthValidation.computeCooldownRemainingSec(3, now - 20_000L, now))
    }

    @Test
    fun `username 14-day cooldown, pincode, pairId, and jam code behave correctly`() {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 1_800_000_000_000L

        // Never changed yet or upgrading from auto-generated listener_ handle -> 0 cooldown
        assertEquals(0, AuthValidation.usernameCooldownRemainingDays(0L, "music_fox", now))
        assertEquals(0, AuthValidation.usernameCooldownRemainingDays(now - dayMs, "listener_ab12cd", now))

        // Changed 1 day ago -> 13 days left; changed 14 days ago -> unlocked
        assertEquals(13, AuthValidation.usernameCooldownRemainingDays(now - dayMs, "music_fox", now))
        assertEquals(1, AuthValidation.usernameCooldownRemainingDays(now - 13 * dayMs - 1000L, "music_fox", now))
        assertEquals(0, AuthValidation.usernameCooldownRemainingDays(now - 14 * dayMs, "music_fox", now))

        // Deterministic sorted friendship pair ID
        assertEquals("aaa_bbb", AuthValidation.deterministicPairId("bbb", "aaa"))
        assertEquals("aaa_bbb", AuthValidation.deterministicPairId("aaa", "bbb"))

        // Pincode validation
        assertTrue(AuthValidation.isValidPincode("380001"))
        assertTrue(AuthValidation.isValidPincode("SW1A 1AA"))
        assertTrue(AuthValidation.isValidPincode("94107-1234"))
        assertFalse(AuthValidation.isValidPincode("bad!@#pin"))

        // Secure Jam code generation
        val code1 = AuthValidation.generateJamSessionCode()
        val code2 = AuthValidation.generateJamSessionCode()
        assertEquals(8, code1.length)
        assertTrue(code1.matches(Regex("^[A-Z2-9]{8}$")))
        assertTrue(code1 != code2)
    }

    @Test
    fun `profile insights calculates real streak peak window and 7 day bars`() {
        val t1 = Track("t1", "Midnight", "Artist A", "Album One", 180_000L, "p", null, true, "a1", "alb1", "Pop", 4, null)
        val t2 = Track("t2", "Dawn", "Artist B", "Album Two", 240_000L, "p", null, true, "a2", "alb2", "Indie", 2, null)
        val now = epoch(2026, 12, 26, 22)
        val history = listOf(
            PlaybackHistoryWithTrack(PlaybackHistory(1, "t1", epoch(2026, 12, 26, 22)), t1),
            PlaybackHistoryWithTrack(PlaybackHistory(2, "t1", epoch(2026, 12, 26, 22)), t1),
            PlaybackHistoryWithTrack(PlaybackHistory(3, "t2", epoch(2026, 12, 25, 22)), t2),
            PlaybackHistoryWithTrack(PlaybackHistory(4, "t1", epoch(2026, 12, 24, 9)), t1),
            PlaybackHistoryWithTrack(PlaybackHistory(5, "t1", epoch(2026, 12, 20, 9)), t1)
        )

        val insights = ProfileInsightsCalculator.calculate(
            mostPlayedTracks = listOf(t1, t2),
            playbackHistory = history,
            favoriteGenres = emptyList(),
            nowMs = now,
            zoneId = utc
        )

        assertEquals(3, insights.currentStreakDays)
        assertEquals(3, insights.longestStreakDays)
        assertEquals(7, insights.last7Days.size)
        assertEquals(2, insights.last7Days.last().playCount)
        assertTrue(insights.last7Days.last().isToday)
        assertNotNull(insights.peakHour)
        assertEquals(22, insights.peakHour)
        assertEquals("Album One", insights.topAlbumTitle)
        assertEquals(LocalDate.of(2026, 12, 26), insights.last7Days.last().date)
    }
}
