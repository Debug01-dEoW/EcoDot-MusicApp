package com.example.ecodot.playback

import android.content.Context
import com.example.ecodot.data.remote.EcoDotHttp
import com.example.ecodot.domain.model.EQ_10_BAND_FREQS_HZ
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.net.URLDecoder
import kotlin.math.abs
import kotlin.math.roundToInt

enum class AutoEqCategory(val label: String) {
    ALL("All"),
    IN_EAR("IEMs / Earphones"),
    OVER_EAR("Over-Ear"),
    TWS("TWS / Buds")
}

data class AutoEqProfileEntry(
    val name: String,
    val source: String,
    val relativePath: String, // e.g. "oratory1990/over-ear/Sennheiser%20HD%20650"
    val category: AutoEqCategory
)

data class AutoEqCurve(
    val name: String,
    val source: String,
    val preampDb: Float,
    val bandsMb: List<Int>, // 10 bands at 31..16k Hz (-1200..+1200 mB)
    val bandQs: List<Double> = List(10) { 1.41 }
)

/**
 * Loads Jaakko Pasanen's open-source AutoEq database (8,800+ measured headphones,
 * IEMs, and TWS earbuds) with exact 10-band FixedBandEQ curves & Preamp values.
 * Ships with an instant offline curated list and caches the full INDEX.md for 7 days.
 */
object AutoEqRepository {
    private const val BASE_RAW_URL = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results"
    private const val INDEX_CACHE_FILE = "autoeq_index_v2.md"
    private const val INDEX_CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L

    // Greedy path capture preserves parentheses in model names like "(ANC Off)", "(CIEM)", "(80 Ohm)".
    private val indexLineWithSourceRegex = Regex("""^\s*-\s*\[(.+?)]\(\./(.+)\)\s+by\s+(.+)$""")
    private val indexLineNoSourceRegex = Regex("""^\s*-\s*\[(.+?)]\(\./(.+)\)\s*$""")
    private val preampRegex = Regex("""(?i)Preamp:\s*(-?\d+(?:\.\d+)?)\s*dB""")
    private val filterRegex = Regex(
        """(?i)Filter\s+\d+:\s*ON\s+[A-Z]+\s+Fc\s+(\d+(?:\.\d+)?)\s*Hz\s+Gain\s+(-?\d+(?:\.\d+)?)\s*dB(?:\s+Q\s+(\d+(?:\.\d+)?))?"""
    )

    /**
     * Instant offline catalog of iconic headphones, TWS earbuds, and IEMs
     * referencing verified AutoEq `INDEX.md` paths.
     */
    val FEATURED_PROFILES: List<AutoEqProfileEntry> = listOf(
        AutoEqProfileEntry("Sennheiser HD 650", "oratory1990", "oratory1990/over-ear/Sennheiser%20HD%20650", AutoEqCategory.OVER_EAR),
        AutoEqProfileEntry("Sony WH-1000XM5", "oratory1990", "oratory1990/over-ear/Sony%20WH-1000XM5", AutoEqCategory.OVER_EAR),
        AutoEqProfileEntry("Sony WH-1000XM4", "oratory1990", "oratory1990/over-ear/Sony%20WH-1000XM4", AutoEqCategory.OVER_EAR),
        AutoEqProfileEntry("Apple Airpods Pro 2", "HypetheSonics on GRAS RA0045", "HypetheSonics/GRAS%20RA0045%20in-ear/Apple%20Airpods%20Pro%202", AutoEqCategory.TWS),
        AutoEqProfileEntry("Apple AirPods Max", "oratory1990", "oratory1990/over-ear/Apple%20AirPods%20Max", AutoEqCategory.OVER_EAR),
        AutoEqProfileEntry("Moondrop Chu", "crinacle on 711", "crinacle/711%20in-ear/Moondrop%20Chu", AutoEqCategory.IN_EAR),
        AutoEqProfileEntry("Moondrop Aria", "crinacle on 711", "crinacle/711%20in-ear/Moondrop%20Aria", AutoEqCategory.IN_EAR),
        AutoEqProfileEntry("Truthear x Crinacle Zero", "crinacle on 711", "crinacle/711%20in-ear/Truthear%20x%20Crinacle%20Zero", AutoEqCategory.IN_EAR),
        AutoEqProfileEntry("TANGZU Wan'er S.G", "crinacle on 711", "crinacle/711%20in-ear/TANGZU%20Wan'er%20S.G", AutoEqCategory.IN_EAR),
        AutoEqProfileEntry("TANGZU Wan'er 2", "Jaytiss", "Jaytiss/in-ear/TANGZU%20Wan'er%202", AutoEqCategory.IN_EAR),
        AutoEqProfileEntry("7Hz Salnotes Zero", "crinacle on 711", "crinacle/711%20in-ear/7Hz%20Salnotes%20Zero", AutoEqCategory.IN_EAR),
        AutoEqProfileEntry("KZ ZSN Pro", "crinacle on 711", "crinacle/711%20in-ear/KZ%20ZSN%20Pro", AutoEqCategory.IN_EAR),
        AutoEqProfileEntry("Samsung Galaxy Buds2 Pro", "crinacle on 711", "crinacle/711%20in-ear/Samsung%20Galaxy%20Buds2%20Pro", AutoEqCategory.TWS),
        AutoEqProfileEntry("OnePlus Buds Pro 2", "Rtings on HMS II.3", "Rtings/HMS%20II.3%20in-ear/OnePlus%20Buds%20Pro%202", AutoEqCategory.TWS),
        AutoEqProfileEntry("Nothing ear (2)", "Super Review", "Super%20Review/in-ear/Nothing%20ear%20(2)", AutoEqCategory.TWS),
        AutoEqProfileEntry("Beyerdynamic DT 770 Pro (80 Ohm)", "crinacle on GRAS 43AG-7", "crinacle/GRAS%2043AG-7%20over-ear/Beyerdynamic%20DT%20770%20Pro%20(80%20Ohm)", AutoEqCategory.OVER_EAR),
        AutoEqProfileEntry("Sennheiser Momentum 4 Wireless", "oratory1990", "oratory1990/over-ear/Sennheiser%20Momentum%204%20Wireless", AutoEqCategory.OVER_EAR)
    )

    @Volatile
    private var memoryIndex: List<AutoEqProfileEntry>? = null

    suspend fun loadIndex(context: Context, forceRefresh: Boolean = false): List<AutoEqProfileEntry> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                memoryIndex?.takeIf { it.size > 50 }?.let { return@withContext it }
            }
            val cacheFile = File(context.cacheDir, INDEX_CACHE_FILE)
            val cacheFresh = cacheFile.exists() &&
                (System.currentTimeMillis() - cacheFile.lastModified() < INDEX_CACHE_TTL_MS)

            if (!forceRefresh && cacheFresh) {
                val cachedText = runCatching { cacheFile.readText() }.getOrNull()
                if (!cachedText.isNullOrBlank()) {
                    val parsed = parseIndexMarkdown(cachedText)
                    if (parsed.size > 100) {
                        memoryIndex = parsed
                        return@withContext parsed
                    }
                }
            }

            val remoteText = runCatching {
                val req = Request.Builder()
                    .url("$BASE_RAW_URL/INDEX.md")
                    .header("User-Agent", "EcoDot-Android")
                    .build()
                EcoDotHttp.apiClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null else resp.body?.string()
                }
            }.getOrNull()

            if (!remoteText.isNullOrBlank()) {
                val parsed = parseIndexMarkdown(remoteText)
                if (parsed.size > 100) {
                    runCatching { cacheFile.writeText(remoteText) }
                    memoryIndex = parsed
                    return@withContext parsed
                }
            }

            // Offline fallback: stale cache if available, else curated featured list
            if (cacheFile.exists()) {
                val stale = runCatching { cacheFile.readText() }.getOrNull()
                if (!stale.isNullOrBlank()) {
                    val parsed = parseIndexMarkdown(stale)
                    if (parsed.isNotEmpty()) return@withContext parsed
                }
            }
            FEATURED_PROFILES
        }

    suspend fun fetchCurve(entry: AutoEqProfileEntry): AutoEqCurve? = withContext(Dispatchers.IO) {
        val dirEncoded = entry.relativePath.trim().trimStart('/').trimEnd('/')
        val lastSegmentEncoded = dirEncoded.substringAfterLast('/')
        val decodedName = runCatching { URLDecoder.decode(lastSegmentEncoded, "UTF-8") }.getOrDefault(entry.name)
        val altEncodedName = decodedName.replace(" ", "%20")

        val fixedUrls = linkedSetOf(
            "$BASE_RAW_URL/$dirEncoded/${lastSegmentEncoded}%20FixedBandEQ.txt",
            "$BASE_RAW_URL/$dirEncoded/${altEncodedName}%20FixedBandEQ.txt"
        )
        for (url in fixedUrls) {
            val text = httpGetText(url)
            if (!text.isNullOrBlank()) {
                val parsed = parseFixedBandEq(text, entry.name, entry.source)
                if (parsed != null) return@withContext parsed
            }
        }

        // Fallback: sample 10 octave bands from GraphicEQ.txt if FixedBandEQ.txt is missing
        val graphicUrls = linkedSetOf(
            "$BASE_RAW_URL/$dirEncoded/${lastSegmentEncoded}%20GraphicEQ.txt",
            "$BASE_RAW_URL/$dirEncoded/${altEncodedName}%20GraphicEQ.txt"
        )
        for (url in graphicUrls) {
            val text = httpGetText(url)
            if (!text.isNullOrBlank()) {
                val parsed = parseGraphicEq(text, entry.name, entry.source)
                if (parsed != null) return@withContext parsed
            }
        }
        null
    }

    private fun httpGetText(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "EcoDot-Android")
            .build()
        EcoDotHttp.apiClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()

    /**
     * Pure parser for `jaakkopasanen/AutoEq` `results/INDEX.md`.
     * Preserves every single entry including parenthesized variants (`(ANC On)`, `(CIEM)`, `(80 Ohm)`).
     */
    fun parseIndexMarkdown(markdown: String): List<AutoEqProfileEntry> {
        val out = ArrayList<AutoEqProfileEntry>(9000)
        markdown.lineSequence().forEach { line ->
            val match = indexLineWithSourceRegex.find(line)
            val name: String
            val relPath: String
            val source: String
            if (match != null) {
                name = match.groupValues[1].trim()
                relPath = match.groupValues[2].trim()
                source = match.groupValues[3].trim().ifEmpty { "AutoEq" }
            } else {
                val fallback = indexLineNoSourceRegex.find(line) ?: return@forEach
                name = fallback.groupValues[1].trim()
                relPath = fallback.groupValues[2].trim()
                source = "AutoEq"
            }
            if (name.isEmpty() || relPath.isEmpty()) return@forEach
            out.add(
                AutoEqProfileEntry(
                    name = name,
                    source = source,
                    relativePath = relPath,
                    category = inferCategory(name, relPath)
                )
            )
        }
        return out
    }

    /**
     * Smart multi-token + punctuation/roman-numeral-insensitive search matcher
     * so queries like "chu 2", "dt770", "wh1000xm5", or "waner" find every match.
     */
    fun matchesSearch(entry: AutoEqProfileEntry, rawQuery: String): Boolean {
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) return true
        val haystack = "${entry.name} ${entry.source}".lowercase()
        if (haystack.contains(q)) return true

        val compactQuery = normalizeCompact(q)
        val compactHaystack = normalizeCompact(haystack)
        if (compactQuery.isNotEmpty() && compactHaystack.contains(compactQuery)) return true

        val tokens = q.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        return tokens.all { token ->
            val compactToken = normalizeCompact(token)
            val romanAlt = when (compactToken) {
                "2" -> "ii"
                "3" -> "iii"
                "4" -> "iv"
                "ii" -> "2"
                "iii" -> "3"
                else -> null
            }
            haystack.contains(token) ||
                (compactToken.isNotEmpty() && compactHaystack.contains(compactToken)) ||
                (romanAlt != null && haystack.contains(romanAlt))
        }
    }

    private fun normalizeCompact(input: String): String =
        input.filter { it.isLetterOrDigit() }

    private fun inferCategory(name: String, relPath: String): AutoEqCategory {
        val lowerName = name.lowercase()
        val lowerPath = relPath.lowercase()
        val isTwS = lowerName.contains("airpods") && !lowerName.contains("max") ||
            lowerName.contains("buds") ||
            lowerName.contains("ear (") ||
            lowerName.contains("ear(") ||
            lowerName.contains("wf-") ||
            lowerName.contains("tws") ||
            lowerName.contains("earbuds") ||
            lowerName.contains("freebuds") ||
            lowerName.contains("soundcore") ||
            lowerName.contains("linkbuds")
        return when {
            isTwS -> AutoEqCategory.TWS
            lowerPath.contains("over-ear") || lowerPath.contains("on-ear") -> AutoEqCategory.OVER_EAR
            lowerPath.contains("in-ear") -> AutoEqCategory.IN_EAR
            else -> AutoEqCategory.ALL
        }
    }

    /**
     * Pure parser for AutoEq `FixedBandEQ.txt` (10 octave bands: 31..16k Hz + Preamp dB).
     */
    fun parseFixedBandEq(
        text: String,
        name: String = "",
        source: String = "AutoEq"
    ): AutoEqCurve? {
        if (text.isBlank()) return null
        val preampDb = preampRegex.find(text)?.groupValues?.get(1)?.toFloatOrNull()?.coerceIn(-12f, 12f) ?: 0f
        val bands = MutableList(EQ_10_BAND_FREQS_HZ.size) { 0 }
        val qs = MutableList(EQ_10_BAND_FREQS_HZ.size) { 1.41 }
        var matchedAny = false

        filterRegex.findAll(text).forEach { m ->
            val fc = m.groupValues[1].toFloatOrNull() ?: return@forEach
            val gainDb = m.groupValues[2].toFloatOrNull() ?: return@forEach
            val qVal = m.groupValues[3].toDoubleOrNull()?.coerceIn(0.4, 4.0) ?: 1.41
            val idx = EQ_10_BAND_FREQS_HZ.indices.minByOrNull { abs(EQ_10_BAND_FREQS_HZ[it] - fc) } ?: return@forEach
            bands[idx] = (gainDb * 100f).roundToInt().coerceIn(-1200, 1200)
            qs[idx] = qVal
            matchedAny = true
        }
        if (!matchedAny) return null
        return AutoEqCurve(
            name = name,
            source = source,
            preampDb = preampDb,
            bandsMb = bands,
            bandQs = qs
        )
    }

    /**
     * Fallback parser for AutoEq `GraphicEQ.txt` (127-point curve sampled cleanly at 10 octave bands).
     */
    fun parseGraphicEq(
        text: String,
        name: String = "",
        source: String = "AutoEq"
    ): AutoEqCurve? {
        val payload = text.substringAfter("GraphicEQ:", "").trim()
        if (payload.isEmpty()) return null
        val points = payload.split(';').mapNotNull { pair ->
            val parts = pair.trim().split(Regex("""\s+"""))
            if (parts.size < 2) return@mapNotNull null
            val freq = parts[0].toFloatOrNull() ?: return@mapNotNull null
            val gain = parts[1].toFloatOrNull() ?: return@mapNotNull null
            freq to gain
        }
        if (points.isEmpty()) return null
        val bands = EQ_10_BAND_FREQS_HZ.map { targetHz ->
            val closest = points.minByOrNull { abs(it.first - targetHz) } ?: (targetHz.toFloat() to 0f)
            (closest.second * 100f).roundToInt().coerceIn(-1200, 1200)
        }
        val maxBoostDb = (bands.maxOrNull() ?: 0) / 100f
        val safePreamp = if (maxBoostDb > 0f) (-maxBoostDb).coerceIn(-12f, 0f) else 0f
        return AutoEqCurve(
            name = name,
            source = source,
            preampDb = safePreamp,
            bandsMb = bands,
            bandQs = List(EQ_10_BAND_FREQS_HZ.size) { 1.41 }
        )
    }
}
