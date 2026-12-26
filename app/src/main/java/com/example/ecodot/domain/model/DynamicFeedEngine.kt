package com.example.ecodot.domain.model

import androidx.compose.runtime.Immutable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime

@Immutable
data class DynamicFeedEvent(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val searchQuery: String,
    val countryCodes: Set<String> = emptySet(), // empty = global
    val accentHex: Long = 0xFFFFFFFF,
    val isFestival: Boolean = true
)

@Immutable
data class DayOfWeekVibe(
    val dayName: String,
    val shortLabel: String,
    val title: String,
    val subtitle: String,
    val moodKeyword: String,
    val searchQuery: String
)

@Immutable
data class TimeOfDaySlot(
    val label: String,
    val moodKeyword: String,
    val greeting: String,
    val searchQuery: String
)

@Immutable
data class DynamicFeedContext(
    val countryName: String,
    val countryCode: String,
    val flagEmoji: String,
    val activeEvent: DynamicFeedEvent?,
    val dayVibe: DayOfWeekVibe,
    val timeSlot: TimeOfDaySlot,
    val heroEyebrow: String,
    val heroTitle: String,
    val heroSubtitle: String,
    val recommendedQuery: String,
    val greetingTitle: String,
    val suggestedTags: List<String>,
    val updatedAtEpochMs: Long
) {
    val isFestivalActive: Boolean get() = activeEvent?.isFestival == true
}

/**
 * Pure, privacy-first global/country/day-of-week/festival feed resolver.
 * Uses only the user's selected chart country (or region label) and local calendar date/time —
 * zero GPS or location permissions required. Designed so remote Supabase `festival_events` rows
 * can seamlessly override built-in events once connected.
 */
object DynamicFeedEngine {

    private data class CalendarRule(
        val id: String,
        val month: Month,
        val startDay: Int,
        val endDay: Int,
        val title: String,
        val subtitle: String,
        val badge: String,
        val searchQuery: String,
        val countryCodes: Set<String> = emptySet(),
        val accentHex: Long = 0xFFFFFFFF,
        val isFestival: Boolean = true
    )

    private data class DateWindowRule(
        val id: String,
        val start: LocalDate,
        val end: LocalDate,
        val title: String,
        val subtitle: String,
        val badge: String,
        val searchQuery: String,
        val countryCodes: Set<String> = emptySet(),
        val accentHex: Long = 0xFFFFFFFF,
        val isFestival: Boolean = true
    )

    private val fixedRules = listOf(
        // Global & Seasonal Milestones
        CalendarRule(
            id = "new_year_eve",
            month = Month.DECEMBER,
            startDay = 29,
            endDay = 31,
            title = "New Year's Countdown",
            subtitle = "Party anthems, biggest hits of the year & midnight energy",
            badge = "Global Event",
            searchQuery = "new year party countdown hits",
            accentHex = 0xFFFFD54F
        ),
        CalendarRule(
            id = "new_year_day",
            month = Month.JANUARY,
            startDay = 1,
            endDay = 3,
            title = "Fresh Year, Fresh Sound",
            subtitle = "Reset playlists & uplifting anthems to kick off the year",
            badge = "Global Event",
            searchQuery = "feel good new year fresh start playlist",
            accentHex = 0xFF90CAF9
        ),
        CalendarRule(
            id = "christmas_season",
            month = Month.DECEMBER,
            startDay = 18,
            endDay = 26,
            title = "Christmas & Holiday Glow",
            subtitle = "Cozy winter classics, acoustic carols & fireside warmth",
            badge = "Global Festival",
            searchQuery = "cozy christmas holiday classics acoustic",
            accentHex = 0xFFEF5350
        ),
        CalendarRule(
            id = "valentines",
            month = Month.FEBRUARY,
            startDay = 10,
            endDay = 15,
            title = "Valentine's Week",
            subtitle = "Late-night slow jams, R&B & timeless romantic classics",
            badge = "Global Event",
            searchQuery = "romantic love songs acoustic r&b",
            accentHex = 0xFFF48FB1
        ),
        CalendarRule(
            id = "world_music_day",
            month = Month.JUNE,
            startDay = 20,
            endDay = 22,
            title = "World Music Day",
            subtitle = "Celebrating artists, live sessions & iconic global sounds",
            badge = "Global Event",
            searchQuery = "world music day live sessions global hits",
            accentHex = 0xFF81C784
        ),
        CalendarRule(
            id = "halloween",
            month = Month.OCTOBER,
            startDay = 27,
            endDay = 31,
            title = "Halloween After Dark",
            subtitle = "Dark synth, eerie indie, hip-hop classics & midnight vibes",
            badge = "Global Event",
            searchQuery = "dark synth halloween party mood",
            accentHex = 0xFFFF8A65
        ),
        // Country-specific observances
        CalendarRule(
            id = "makar_sankranti_pongal",
            month = Month.JANUARY,
            startDay = 13,
            endDay = 16,
            title = "Makar Sankranti & Pongal",
            subtitle = "Festive harvest rhythms, folk fusion & bright morning tunes",
            badge = "India Festival",
            searchQuery = "makar sankranti pongal festive songs",
            countryCodes = setOf("IN"),
            accentHex = 0xFFFFB74D
        ),
        CalendarRule(
            id = "india_republic_day",
            month = Month.JANUARY,
            startDay = 25,
            endDay = 27,
            title = "Republic Day India",
            subtitle = "Iconic patriotic classics, orchestral scores & proud anthems",
            badge = "India Event",
            searchQuery = "patriotic indian republic day songs",
            countryCodes = setOf("IN"),
            accentHex = 0xFFFF9800
        ),
        CalendarRule(
            id = "india_independence_day",
            month = Month.AUGUST,
            startDay = 13,
            endDay = 16,
            title = "Independence Day India",
            subtitle = "Timeless Indian anthems, AR Rahman & uplifting classics",
            badge = "India Event",
            searchQuery = "indian independence day patriotic classics",
            countryCodes = setOf("IN"),
            accentHex = 0xFF66BB6A
        ),
        CalendarRule(
            id = "us_independence_day",
            month = Month.JULY,
            startDay = 2,
            endDay = 5,
            title = "Fourth of July",
            subtitle = "Summer cookout bangers, road-trip rock & fireworks anthems",
            badge = "US Event",
            searchQuery = "4th of july summer bbq hits",
            countryCodes = setOf("US"),
            accentHex = 0xFF64B5F6
        ),
        CalendarRule(
            id = "canada_day",
            month = Month.JUNE,
            startDay = 30,
            endDay = 30,
            title = "Canada Day Eve",
            subtitle = "Canadian legends, indie anthems & summer hits",
            badge = "Canada Event",
            searchQuery = "canada day top canadian artists",
            countryCodes = setOf("CA"),
            accentHex = 0xFFEF5350
        ),
        CalendarRule(
            id = "canada_day_main",
            month = Month.JULY,
            startDay = 1,
            endDay = 2,
            title = "Canada Day",
            subtitle = "Best of Canadian pop, rock, R&B & summer vibes",
            badge = "Canada Event",
            searchQuery = "canada day top canadian artists",
            countryCodes = setOf("CA"),
            accentHex = 0xFFEF5350
        ),
        CalendarRule(
            id = "songkran",
            month = Month.APRIL,
            startDay = 12,
            endDay = 16,
            title = "Songkran Festival",
            subtitle = "High-energy Thai pop, dance drops & sunny festival anthems",
            badge = "Thailand Festival",
            searchQuery = "songkran festival dance party thai pop",
            countryCodes = setOf("TH"),
            accentHex = 0xFF4DD0E1
        ),
        CalendarRule(
            id = "korea_liberation_day",
            month = Month.AUGUST,
            startDay = 14,
            endDay = 16,
            title = "Liberation Day Korea",
            subtitle = "Top Korean anthems, timeless K-ballads & K-Pop icons",
            badge = "Korea Event",
            searchQuery = "korea top charts k-pop classics",
            countryCodes = setOf("KR"),
            accentHex = 0xFF90CAF9
        ),
        CalendarRule(
            id = "brazil_independence",
            month = Month.SEPTEMBER,
            startDay = 6,
            endDay = 8,
            title = "Independência do Brasil",
            subtitle = "Samba, MPB, funk & vibrant Brazilian classics",
            badge = "Brazil Event",
            searchQuery = "brazilian classics samba mpb hits",
            countryCodes = setOf("BR"),
            accentHex = 0xFF81C784
        ),
        CalendarRule(
            id = "mexico_independence",
            month = Month.SEPTEMBER,
            startDay = 14,
            endDay = 17,
            title = "Fiestas Patrias",
            subtitle = "Regional Mexican, mariachi, ranchera & fiesta essentials",
            badge = "Mexico Festival",
            searchQuery = "fiestas patrias mexican fiesta classics",
            countryCodes = setOf("MX"),
            accentHex = 0xFF66BB6A
        ),
        CalendarRule(
            id = "france_bastille_day",
            month = Month.JULY,
            startDay = 13,
            endDay = 15,
            title = "Bastille Day",
            subtitle = "French touch electronic, chanson & summer Paris grooves",
            badge = "France Event",
            searchQuery = "french touch electronic paris summer",
            countryCodes = setOf("FR"),
            accentHex = 0xFF64B5F6
        ),
        CalendarRule(
            id = "dia_muertos",
            month = Month.NOVEMBER,
            startDay = 1,
            endDay = 2,
            title = "Día de los Muertos",
            subtitle = "Soulful Latin guitar, remembrance ballads & heritage sounds",
            badge = "Mexico Festival",
            searchQuery = "dia de los muertos acoustic latin classics",
            countryCodes = setOf("MX"),
            accentHex = 0xFFFFB74D
        ),
        CalendarRule(
            id = "winter_solstice",
            month = Month.DECEMBER,
            startDay = 21,
            endDay = 22,
            title = "Winter Solstice",
            subtitle = "Deep ambient, piano & atmospheric late-night warmth",
            badge = "Seasonal Shift",
            searchQuery = "winter solstice ambient piano chill",
            accentHex = 0xFFB0BEC5,
            isFestival = false
        ),
        CalendarRule(
            id = "st_patricks",
            month = Month.MARCH,
            startDay = 16,
            endDay = 18,
            title = "St. Patrick's Day",
            subtitle = "Irish rock, folk fiddles & pub sing-along favorites",
            badge = "Regional Festival",
            searchQuery = "irish folk rock st patricks day",
            countryCodes = setOf("IE", "GB", "US", "CA", "AU"),
            accentHex = 0xFF66BB6A
        )
    )

    // Movable lunar/cultural festivals for 2025–2028 (server overrides take precedence when connected)
    private val movableRules = listOf(
        // Lunar New Year
        DateWindowRule("lny_2025", LocalDate.of(2025, 1, 28), LocalDate.of(2025, 2, 2), "Lunar New Year", "Festive celebrations, family classics & lucky new year energy", "Festival", "lunar new year festive hits", setOf("CN", "KR", "JP", "SG", "MY", "TW", "VN", "HK"), 0xFFEF5350),
        DateWindowRule("lny_2026", LocalDate.of(2026, 2, 16), LocalDate.of(2026, 2, 21), "Lunar New Year", "Festive celebrations, family classics & lucky new year energy", "Festival", "lunar new year festive hits", setOf("CN", "KR", "JP", "SG", "MY", "TW", "VN", "HK"), 0xFFEF5350),
        DateWindowRule("lny_2027", LocalDate.of(2027, 2, 5), LocalDate.of(2027, 2, 10), "Lunar New Year", "Festive celebrations, family classics & lucky new year energy", "Festival", "lunar new year festive hits", setOf("CN", "KR", "JP", "SG", "MY", "TW", "VN", "HK"), 0xFFEF5350),
        DateWindowRule("lny_2028", LocalDate.of(2028, 1, 25), LocalDate.of(2028, 1, 30), "Lunar New Year", "Festive celebrations, family classics & lucky new year energy", "Festival", "lunar new year festive hits", setOf("CN", "KR", "JP", "SG", "MY", "TW", "VN", "HK"), 0xFFEF5350),
        // Holi (India)
        DateWindowRule("holi_2025", LocalDate.of(2025, 3, 12), LocalDate.of(2025, 3, 15), "Holi Festival of Colors", "High-energy Bollywood Holi anthems, dhol beats & party mixes", "India Festival", "holi festival bollywood party songs", setOf("IN"), 0xFFEC407A),
        DateWindowRule("holi_2026", LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 5), "Holi Festival of Colors", "High-energy Bollywood Holi anthems, dhol beats & party mixes", "India Festival", "holi festival bollywood party songs", setOf("IN"), 0xFFEC407A),
        DateWindowRule("holi_2027", LocalDate.of(2027, 3, 20), LocalDate.of(2027, 3, 23), "Holi Festival of Colors", "High-energy Bollywood Holi anthems, dhol beats & party mixes", "India Festival", "holi festival bollywood party songs", setOf("IN"), 0xFFEC407A),
        DateWindowRule("holi_2028", LocalDate.of(2028, 3, 9), LocalDate.of(2028, 3, 12), "Holi Festival of Colors", "High-energy Bollywood Holi anthems, dhol beats & party mixes", "India Festival", "holi festival bollywood party songs", setOf("IN"), 0xFFEC407A),
        // Diwali (India + global diaspora)
        DateWindowRule("diwali_2025", LocalDate.of(2025, 10, 17), LocalDate.of(2025, 10, 23), "Diwali — Festival of Lights", "Festive classics, warm indie-bollywood & celebration mixes", "Festival", "diwali festive bollywood playlist", setOf("IN", "SG", "MY", "GB", "US", "CA", "AU"), 0xFFFFB74D),
        DateWindowRule("diwali_2026", LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 11), "Diwali — Festival of Lights", "Festive classics, warm indie-bollywood & celebration mixes", "Festival", "diwali festive bollywood playlist", setOf("IN", "SG", "MY", "GB", "US", "CA", "AU"), 0xFFFFB74D),
        DateWindowRule("diwali_2027", LocalDate.of(2027, 10, 26), LocalDate.of(2027, 11, 1), "Diwali — Festival of Lights", "Festive classics, warm indie-bollywood & celebration mixes", "Festival", "diwali festive bollywood playlist", setOf("IN", "SG", "MY", "GB", "US", "CA", "AU"), 0xFFFFB74D),
        DateWindowRule("diwali_2028", LocalDate.of(2028, 10, 14), LocalDate.of(2028, 10, 20), "Diwali — Festival of Lights", "Festive classics, warm indie-bollywood & celebration mixes", "Festival", "diwali festive bollywood playlist", setOf("IN", "SG", "MY", "GB", "US", "CA", "AU"), 0xFFFFB74D),
        // Eid al-Fitr
        DateWindowRule("eid_fitr_2026", LocalDate.of(2026, 3, 19), LocalDate.of(2026, 3, 22), "Eid Mubarak", "Soulful qawwali, nasheeds, warm pop & celebration playlists", "Global Festival", "eid mubarak festive soulful songs", emptySet(), 0xFF81C784),
        DateWindowRule("eid_fitr_2027", LocalDate.of(2027, 3, 8), LocalDate.of(2027, 3, 11), "Eid Mubarak", "Soulful qawwali, nasheeds, warm pop & celebration playlists", "Global Festival", "eid mubarak festive soulful songs", emptySet(), 0xFF81C784),
        // US Thanksgiving
        DateWindowRule("thanksgiving_2026", LocalDate.of(2026, 11, 25), LocalDate.of(2026, 11, 27), "Thanksgiving Warmth", "Autumn folk, cozy dinner jazz & acoustic classics", "US Holiday", "thanksgiving cozy acoustic folk jazz", setOf("US"), 0xFFFF8A65),
        DateWindowRule("thanksgiving_2027", LocalDate.of(2027, 11, 24), LocalDate.of(2027, 11, 26), "Thanksgiving Warmth", "Autumn folk, cozy dinner jazz & acoustic classics", "US Holiday", "thanksgiving cozy acoustic folk jazz", setOf("US"), 0xFFFF8A65)
    )

    fun resolve(
        countryName: String = "Global",
        countryGlCode: String = "ZZ",
        flagEmoji: String = "🌍",
        epochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        remoteEvents: List<DynamicFeedEvent> = emptyList()
    ): DynamicFeedContext {
        val zoned = ZonedDateTime.ofInstant(Instant.ofEpochMilli(epochMs), zoneId)
        val today = zoned.toLocalDate()
        val hour = zoned.hour
        val normalizedCode = countryGlCode.uppercase().trim().ifBlank { "ZZ" }
        val dayVibe = resolveDayVibe(zoned.dayOfWeek)
        val timeSlot = resolveTimeSlot(hour)

        val matchedEvent = remoteEvents.firstOrNull {
            it.countryCodes.isNotEmpty() && normalizedCode in it.countryCodes
        } ?: remoteEvents.firstOrNull {
            it.countryCodes.isEmpty()
        } ?: findActiveBuiltInEvent(today, normalizedCode)

        val countryHint = if (normalizedCode == "ZZ") "global" else countryName.lowercase()
        val heroEyebrow = when {
            matchedEvent != null -> "${matchedEvent.badge.uppercase()} · ${countryName.uppercase()}"
            else -> "${dayVibe.shortLabel.uppercase()} · ${timeSlot.label.uppercase()} · ${countryName.uppercase()}"
        }
        val heroTitle = matchedEvent?.title ?: dayVibe.title
        val heroSubtitle = matchedEvent?.subtitle ?: "${timeSlot.greeting} — ${dayVibe.subtitle}"
        val recommendedQuery = matchedEvent?.searchQuery
            ?: "${dayVibe.searchQuery} $countryHint ${timeSlot.moodKeyword}".trim()

        val tags = buildList {
            if (matchedEvent != null) add(matchedEvent.badge)
            add(dayVibe.dayName)
            add(timeSlot.label)
            add(countryName)
        }.distinct()

        return DynamicFeedContext(
            countryName = countryName,
            countryCode = normalizedCode,
            flagEmoji = flagEmoji,
            activeEvent = matchedEvent,
            dayVibe = dayVibe,
            timeSlot = timeSlot,
            heroEyebrow = heroEyebrow,
            heroTitle = heroTitle,
            heroSubtitle = heroSubtitle,
            recommendedQuery = recommendedQuery,
            greetingTitle = matchedEvent?.title ?: "${timeSlot.greeting} · ${dayVibe.shortLabel} Mix",
            suggestedTags = tags,
            updatedAtEpochMs = epochMs
        )
    }

    private fun findActiveBuiltInEvent(today: LocalDate, countryCode: String): DynamicFeedEvent? {
        // Country-specific movable matches beat global matches, which beat generic fixed rules
        val movableMatches = movableRules.filter { !today.isBefore(it.start) && !today.isAfter(it.end) }
        val specificMovable = movableMatches.firstOrNull { countryCode != "ZZ" && countryCode in it.countryCodes }
        if (specificMovable != null) {
            return DynamicFeedEvent(
                id = specificMovable.id,
                title = specificMovable.title,
                subtitle = specificMovable.subtitle,
                badge = specificMovable.badge,
                searchQuery = specificMovable.searchQuery,
                countryCodes = specificMovable.countryCodes,
                accentHex = specificMovable.accentHex,
                isFestival = specificMovable.isFestival
            )
        }

        val fixedMatches = fixedRules.filter {
            it.month == today.month && today.dayOfMonth in it.startDay..it.endDay
        }
        val specificFixed = fixedMatches.firstOrNull { countryCode != "ZZ" && countryCode in it.countryCodes }
        if (specificFixed != null) {
            return DynamicFeedEvent(
                id = specificFixed.id,
                title = specificFixed.title,
                subtitle = specificFixed.subtitle,
                badge = specificFixed.badge,
                searchQuery = specificFixed.searchQuery,
                countryCodes = specificFixed.countryCodes,
                accentHex = specificFixed.accentHex,
                isFestival = specificFixed.isFestival
            )
        }

        val globalMovable = movableMatches.firstOrNull { it.countryCodes.isEmpty() }
        if (globalMovable != null) {
            return DynamicFeedEvent(
                id = globalMovable.id,
                title = globalMovable.title,
                subtitle = globalMovable.subtitle,
                badge = globalMovable.badge,
                searchQuery = globalMovable.searchQuery,
                countryCodes = emptySet(),
                accentHex = globalMovable.accentHex,
                isFestival = globalMovable.isFestival
            )
        }

        val globalFixed = fixedMatches.firstOrNull { it.countryCodes.isEmpty() }
        if (globalFixed != null) {
            return DynamicFeedEvent(
                id = globalFixed.id,
                title = globalFixed.title,
                subtitle = globalFixed.subtitle,
                badge = globalFixed.badge,
                searchQuery = globalFixed.searchQuery,
                countryCodes = emptySet(),
                accentHex = globalFixed.accentHex,
                isFestival = globalFixed.isFestival
            )
        }
        return null
    }

    fun resolveDayVibe(dayOfWeek: DayOfWeek): DayOfWeekVibe = when (dayOfWeek) {
        DayOfWeek.MONDAY -> DayOfWeekVibe("Monday", "Mon", "Monday Reset & Focus", "Clean instrumentals & momentum builders for the week", "Focus", "focus instrumental reset beats")
        DayOfWeek.TUESDAY -> DayOfWeekVibe("Tuesday", "Tue", "Tuesday Flow State", "Steady grooves, indie alt & productive rhythms", "Focus", "indie flow beats playlist")
        DayOfWeek.WEDNESDAY -> DayOfWeekVibe("Wednesday", "Wed", "Midweek Boost", "Feel-good pop, energy lifts & rising favorites", "Upbeat", "midweek feel good pop hits")
        DayOfWeek.THURSDAY -> DayOfWeekVibe("Thursday", "Thu", "Throwback Thursday", "Nostalgic classics, iconic albums & timeless hooks", "Chill", "throwback classics 2000s 2010s hits")
        DayOfWeek.FRIDAY -> DayOfWeekVibe("Friday", "Fri", "Friday Night Turn Up", "New drops, club energy & weekend starters", "Party", "friday night new music party hits")
        DayOfWeek.SATURDAY -> DayOfWeekVibe("Saturday", "Sat", "Saturday Weekend Hits", "Crowd favorites, road-trip bangers & charting music", "Upbeat", "saturday weekend top hits")
        DayOfWeek.SUNDAY -> DayOfWeekVibe("Sunday", "Sun", "Sunday Slow & Soulful", "Acoustic mornings, warm lo-fi & deep recharge", "Relax", "sunday acoustic chill soul")
    }

    fun resolveTimeSlot(hour: Int): TimeOfDaySlot = when (hour) {
        in 4..6 -> TimeOfDaySlot("Early Dawn", "Chill", "Early Dawn", "soft dawn acoustic piano")
        in 7..10 -> TimeOfDaySlot("Morning", "Chill", "Good Morning", "fresh morning coffee indie")
        in 11..15 -> TimeOfDaySlot("Afternoon", "Upbeat", "Good Afternoon", "afternoon energy pop hits")
        in 16..19 -> TimeOfDaySlot("Golden Hour", "Focus", "Good Evening", "sunset chill electronic r&b")
        in 20..22 -> TimeOfDaySlot("Night", "Chill", "Good Evening", "night drive synthwave r&b")
        else -> TimeOfDaySlot("Late Night", "Sleep", "Late Night", "midnight lofi ambient slow")
    }
}
