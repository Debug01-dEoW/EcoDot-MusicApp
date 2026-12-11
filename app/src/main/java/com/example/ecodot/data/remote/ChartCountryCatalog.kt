package com.example.ecodot.data.remote

import androidx.compose.runtime.Immutable

/**
 * Metadata for an official YouTube Music / SimpMusic chart country or region.
 */
@Immutable
data class ChartCountry(
    val name: String,
    val glCode: String,
    val regionLabel: String = name,
    val isPopular: Boolean = false
) {
    val flagEmoji: String
        get() = flagForGlCode(glCode)

    companion object {
        fun flagForGlCode(glCode: String): String {
            val code = glCode.uppercase()
            if (code == "ZZ" || code.length != 2 || code.any { it !in 'A'..'Z' }) return "🌐"
            val first = Character.codePointAt(code, 0) - 'A'.code + 0x1F1E6
            val second = Character.codePointAt(code, 1) - 'A'.code + 0x1F1E6
            return String(Character.toChars(first)) + String(Character.toChars(second))
        }
    }
}

/**
 * Complete catalog of official YouTube Music Charts countries/regions (~70 entries).
 * Matches SimpMusic & YouTube Music `FEmusic_charts` `formData` country codes (`gl`).
 */
object ChartCountryCatalog {

    val countries: List<ChartCountry> = listOf(
        ChartCountry("Global", "ZZ", "Global", isPopular = true),
        ChartCountry("India", "IN", "Indian", isPopular = true),
        ChartCountry("United States", "US", "US", isPopular = true),
        ChartCountry("United Kingdom", "GB", "UK", isPopular = true),
        ChartCountry("Canada", "CA", "Canadian", isPopular = true),
        ChartCountry("Australia", "AU", "Australian", isPopular = true),
        ChartCountry("Japan", "JP", "Japanese J-Pop", isPopular = true),
        ChartCountry("South Korea", "KR", "Korean K-Pop", isPopular = true),
        ChartCountry("Brazil", "BR", "Brazilian", isPopular = true),
        ChartCountry("Germany", "DE", "German", isPopular = true),
        ChartCountry("France", "FR", "French", isPopular = true),
        ChartCountry("Mexico", "MX", "Mexican", isPopular = true),
        ChartCountry("Argentina", "AR", "Argentine"),
        ChartCountry("Austria", "AT", "Austrian"),
        ChartCountry("Belgium", "BE", "Belgian"),
        ChartCountry("Bolivia", "BO", "Bolivian"),
        ChartCountry("Chile", "CL", "Chilean"),
        ChartCountry("Colombia", "CO", "Colombian"),
        ChartCountry("Costa Rica", "CR", "Costa Rican"),
        ChartCountry("Czechia", "CZ", "Czech"),
        ChartCountry("Denmark", "DK", "Danish"),
        ChartCountry("Dominican Republic", "DO", "Dominican"),
        ChartCountry("Ecuador", "EC", "Ecuadorian"),
        ChartCountry("Egypt", "EG", "Egyptian Arabic"),
        ChartCountry("El Salvador", "SV", "Salvadoran"),
        ChartCountry("Estonia", "EE", "Estonian"),
        ChartCountry("Finland", "FI", "Finnish"),
        ChartCountry("Guatemala", "GT", "Guatemalan"),
        ChartCountry("Honduras", "HN", "Honduran"),
        ChartCountry("Hong Kong", "HK", "Cantopop Hong Kong"),
        ChartCountry("Hungary", "HU", "Hungarian"),
        ChartCountry("Iceland", "IS", "Icelandic"),
        ChartCountry("Indonesia", "ID", "Indonesian"),
        ChartCountry("Ireland", "IE", "Irish"),
        ChartCountry("Israel", "IL", "Israeli"),
        ChartCountry("Italy", "IT", "Italian"),
        ChartCountry("Kenya", "KE", "Kenyan"),
        ChartCountry("Luxembourg", "LU", "Luxembourg"),
        ChartCountry("Malaysia", "MY", "Malaysian"),
        ChartCountry("Netherlands", "NL", "Dutch"),
        ChartCountry("New Zealand", "NZ", "New Zealand"),
        ChartCountry("Nicaragua", "NI", "Nicaraguan"),
        ChartCountry("Nigeria", "NG", "Nigerian Afrobeats"),
        ChartCountry("Norway", "NO", "Norwegian"),
        ChartCountry("Panama", "PA", "Panamanian"),
        ChartCountry("Paraguay", "PY", "Paraguayan"),
        ChartCountry("Peru", "PE", "Peruvian"),
        ChartCountry("Philippines", "PH", "OPM Philippines"),
        ChartCountry("Poland", "PL", "Polish"),
        ChartCountry("Portugal", "PT", "Portuguese"),
        ChartCountry("Romania", "RO", "Romanian"),
        ChartCountry("Russia", "RU", "Russian"),
        ChartCountry("Saudi Arabia", "SA", "Saudi Arabic"),
        ChartCountry("Serbia", "RS", "Serbian"),
        ChartCountry("Singapore", "SG", "Singapore"),
        ChartCountry("South Africa", "ZA", "South African Amapiano"),
        ChartCountry("Spain", "ES", "Spanish"),
        ChartCountry("Sweden", "SE", "Swedish"),
        ChartCountry("Switzerland", "CH", "Swiss"),
        ChartCountry("Taiwan", "TW", "Mandopop Taiwan"),
        ChartCountry("Tanzania", "TZ", "Tanzanian Bongo"),
        ChartCountry("Thailand", "TH", "Thai T-Pop"),
        ChartCountry("Turkey", "TR", "Turkish"),
        ChartCountry("Uganda", "UG", "Ugandan"),
        ChartCountry("Ukraine", "UA", "Ukrainian"),
        ChartCountry("United Arab Emirates", "AE", "Arabic UAE"),
        ChartCountry("Uruguay", "UY", "Uruguayan"),
        ChartCountry("Vietnam", "VN", "Vietnamese V-Pop"),
        ChartCountry("Zimbabwe", "ZW", "Zimbabwean")
    )

    val popularCountries: List<ChartCountry> by lazy {
        countries.filter { it.isPopular }
    }

    private val byNameLower: Map<String, ChartCountry> by lazy {
        countries.associateBy { it.name.lowercase() }
    }

    private val byGlUpper: Map<String, ChartCountry> by lazy {
        countries.associateBy { it.glCode.uppercase() }
    }

    private val aliasMap: Map<String, String> = mapOf(
        "us" to "United States",
        "usa" to "United States",
        "united states of america" to "United States",
        "uk" to "United Kingdom",
        "great britain" to "United Kingdom",
        "britain" to "United Kingdom",
        "korea" to "South Korea",
        "republic of korea" to "South Korea",
        "uae" to "United Arab Emirates",
        "czech republic" to "Czechia",
        "russian federation" to "Russia"
    )

    fun resolve(countryOrCode: String?): ChartCountry {
        val raw = countryOrCode?.trim().orEmpty()
        if (raw.isBlank()) return byGlUpper["ZZ"] ?: countries.first()
        val lower = raw.lowercase()
        byNameLower[lower]?.let { return it }
        byGlUpper[raw.uppercase()]?.let { return it }
        aliasMap[lower]?.lowercase()?.let { canonical ->
            byNameLower[canonical]?.let { return it }
        }
        return countries.firstOrNull { it.name.contains(raw, ignoreCase = true) }
            ?: ChartCountry(name = raw, glCode = "US", regionLabel = raw)
    }

    fun toGlCode(countryOrCode: String?): String = resolve(countryOrCode).glCode

    fun filter(query: String): List<ChartCountry> {
        val q = query.trim()
        if (q.isBlank()) return countries
        return countries.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.glCode.equals(q, ignoreCase = true) ||
                it.regionLabel.contains(q, ignoreCase = true)
        }
    }
}
