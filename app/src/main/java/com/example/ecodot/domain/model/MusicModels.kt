package com.example.ecodot.domain.model

import com.example.ecodot.data.local.entities.Track

data class Artist(
    val id: String,
    val name: String,
    val imageUrl: String?
)

data class Album(
    val id: String?,
    val title: String,
    val artist: String,
    val artUri: String?,
    val tracks: List<Track>
)

data class Genre(
    val name: String,
    val tracks: List<Track>
)

data class EqPreset(
    val name: String,
    val description: String,
    val bands: List<Int>, // bands in mB (-1500..1500)
    val isCustom: Boolean = false
)

/**
 * Serializes band index -> millibel map cleanly as a stable sorted CSV (`0:300,1:-100,...`).
 */
fun encodeEqBands(bands: Map<Int, Int>): String {
    return bands.entries
        .sortedBy { it.key }
        .joinToString(",") { "${it.key}:${it.value}" }
}

/**
 * Parses a previously encoded EQ band string, falling back to flat (0 mB) for missing bands.
 */
fun decodeEqBands(raw: String?, bandCount: Int = 5): Map<Int, Int> {
    val result = (0 until bandCount).associateWith { 0 }.toMutableMap()
    if (raw.isNullOrBlank()) return result
    raw.split(",").forEach { entry ->
        val parts = entry.split(":")
        if (parts.size == 2) {
            val idx = parts[0].trim().toIntOrNull()
            val level = parts[1].trim().toIntOrNull()
            if (idx != null && level != null && idx >= 0) {
                result[idx] = level
            }
        }
    }
    return result
}

/**
 * Encodes user-saved EQ presets cleanly using `|` and `=` delimiters to avoid JSON reflection edge cases.
 */
fun encodeCustomEqPresets(presets: List<EqPreset>): String {
    return presets.joinToString("\n") { preset ->
        val safeName = preset.name.replace("\n", " ").replace("|", "/").trim()
        val bandsStr = preset.bands.joinToString(",")
        "$safeName|$bandsStr"
    }
}

/**
 * Decodes user-saved EQ presets previously written by [encodeCustomEqPresets].
 */
fun decodeCustomEqPresets(raw: String?): List<EqPreset> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.lineSequence()
        .mapNotNull { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            val sep = trimmed.indexOf('|')
            if (sep <= 0) return@mapNotNull null
            val name = trimmed.substring(0, sep).trim()
            val bands = trimmed.substring(sep + 1)
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
            if (name.isEmpty() || bands.isEmpty()) return@mapNotNull null
            EqPreset(
                name = name,
                description = "Custom user preset",
                bands = bands,
                isCustom = true
            )
        }
        .toList()
}

/**
 * Formats an integer Hz center frequency cleanly (e.g. `60 Hz`, `3.6 kHz`).
 */
fun formatEqFrequency(freqHz: Int): String {
    return when {
        freqHz >= 1000 -> {
            val k = freqHz / 1000.0
            if (k % 1.0 == 0.0) "${k.toInt()} kHz" else "${String.format(java.util.Locale.US, "%.1f", k)} kHz"
        }
        else -> "$freqHz Hz"
    }
}

val EQ_10_BAND_FREQS_HZ = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

fun formatEqFrequencyCompact(freqHz: Int): String = when {
    freqHz >= 1000 -> "${freqHz / 1000}k"
    else -> "$freqHz"
}

val DEFAULT_EQ_PRESETS = listOf(
    EqPreset("Flat", "Linear reference response", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
    EqPreset("Dance", "Punchy club bass & crisp highs", listOf(500, 650, 350, 0, 200, 320, 440, 440, 320, 0)),
    EqPreset("Bass Boost", "Deep sub-bass & warm kick", listOf(750, 650, 450, 200, 0, -100, -100, 0, 100, 150)),
    EqPreset("Bass & Treble", "Energetic V-shaped signature", listOf(600, 500, 250, -100, -200, -100, 150, 400, 550, 600)),
    EqPreset("Vocal", "Forward mids & crisp lyrics", listOf(-250, -150, 0, 200, 450, 550, 450, 250, 0, -150)),
    EqPreset("Rock", "Tight drums & guitar presence", listOf(500, 400, 200, -100, -200, 100, 350, 450, 500, 500)),
    EqPreset("Pop", "Balanced warmth & vocal shine", listOf(-100, 100, 300, 400, 300, 100, 200, 350, 300, 150)),
    EqPreset("Electronic", "Sub slam & sparkling synths", listOf(650, 550, 200, -100, -150, 100, 300, 450, 550, 600)),
    EqPreset("Hip Hop", "Heavy 808 sub & snare snap", listOf(700, 600, 300, 50, -100, 50, 200, 300, 350, 300)),
    EqPreset("Classical", "Natural concert hall air", listOf(350, 250, 100, 0, -100, 0, 150, 300, 400, 450)),
    EqPreset("Acoustic", "Warm unplugged timber", listOf(300, 250, 150, 100, 200, 250, 200, 250, 300, 200)),
    EqPreset("Jazz", "Smooth upright bass & brass", listOf(350, 250, 150, 200, -100, -100, 100, 250, 350, 350)),
    EqPreset("Late Night", "Gentle lows & smooth highs", listOf(300, 200, 50, 0, 0, 100, 0, -150, -300, -400)),
    EqPreset("Podcast", "Speech clarity & rumble cut", listOf(-500, -350, -100, 150, 400, 550, 500, 300, 0, -200))
)
