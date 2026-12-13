package com.example.ecodot.util

import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogCategory(val label: String) {
    PLAYBACK("PLAYBACK"),
    STREAM("STREAM"),
    DOWNLOAD("DOWNLOAD"),
    LYRICS("LYRICS"),
    UPDATE("UPDATE"),
    CRASH("CRASH")
}

data class AppLogEntry(
    val timestampMs: Long,
    val level: String,
    val category: LogCategory,
    val tag: String,
    val message: String
)

/**
 * Pure thread-safe formatting & sanitization engine for in-app playback diagnostics and crash traces.
 */
object LogSanitizer {
    private val SENSITIVE_QUERY_REGEX = Regex("([?&](?:sig|lsig|signature|token|key|cookie|auth|sapisid|ei|ip)=)[^&\\s]+", RegexOption.IGNORE_CASE)

    fun sanitize(text: String): String =
        SENSITIVE_QUERY_REGEX.replace(text, "$1[REDACTED]")

    fun formatLine(entry: AppLogEntry): String {
        val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
        val ts = fmt.format(Date(entry.timestampMs))
        return "$ts [${entry.level}/${entry.category.label}] ${entry.tag}: ${sanitize(entry.message)}"
    }
}

/**
 * Captures playback telemetry, stream resolution failures, download errors, and uncaught crashes
 * inside a bounded in-memory ring buffer + persisted disk logs so users can inspect or share them cleanly.
 */
object EcoDotAppLogger {

    private const val MAX_MEMORY_ENTRIES = 250
    private const val MAX_DISK_BYTES = 160_000L

    private val lock = Any()
    private val ringBuffer = ArrayDeque<AppLogEntry>(MAX_MEMORY_ENTRIES)

    private val _entries = MutableStateFlow<List<AppLogEntry>>(emptyList())
    val entries: StateFlow<List<AppLogEntry>> = _entries.asStateFlow()

    private val _lastCrashSummary = MutableStateFlow<String?>(null)
    val lastCrashSummary: StateFlow<String?> = _lastCrashSummary.asStateFlow()

    @Volatile
    private var appFilesDir: File? = null

    @Volatile
    private var crashHandlerInstalled = false

    fun init(context: Context) {
        val appContext = context.applicationContext
        val dir = File(appContext.filesDir, "logs").apply { mkdirs() }
        appFilesDir = dir

        // Load any previous crash report so user can view/export it inside Settings -> Diagnostics
        runCatching {
            val crashFile = File(dir, "last_crash.txt")
            if (crashFile.exists() && crashFile.length() > 0L) {
                _lastCrashSummary.value = crashFile.readText().take(8_000)
            }
        }

        if (!crashHandlerInstalled) {
            synchronized(lock) {
                if (!crashHandlerInstalled) {
                    val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
                    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                        runCatching { recordUncaughtCrash(thread, throwable) }
                        previousHandler?.uncaughtException(thread, throwable)
                    }
                    crashHandlerInstalled = true
                }
            }
        }
        log(LogCategory.PLAYBACK, "App", "EcoDot diagnostics initialized (${Build.MANUFACTURER} ${Build.MODEL}, API ${Build.VERSION.SDK_INT})")
    }

    fun log(
        category: LogCategory,
        tag: String,
        message: String,
        level: String = "I"
    ) {
        val entry = AppLogEntry(
            timestampMs = System.currentTimeMillis(),
            level = level,
            category = category,
            tag = tag,
            message = LogSanitizer.sanitize(message)
        )
        synchronized(lock) {
            if (ringBuffer.size >= MAX_MEMORY_ENTRIES) {
                ringBuffer.removeFirst()
            }
            ringBuffer.addLast(entry)
            _entries.value = ringBuffer.toList()
        }
        appendToDiskLog(LogSanitizer.formatLine(entry))
    }

    fun error(category: LogCategory, tag: String, message: String, throwable: Throwable? = null) {
        val fullMsg = buildString {
            append(message)
            if (throwable != null) {
                append(" | ").append(throwable::class.java.simpleName)
                throwable.message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
            }
        }
        log(category = category, tag = tag, message = fullMsg, level = "E")
    }

    private fun recordUncaughtCrash(thread: Thread, throwable: Throwable) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val report = buildString {
            appendLine("=== ECODOT CRASH REPORT ===")
            appendLine("Time: $timestamp")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine()
            appendLine(LogSanitizer.sanitize(throwable.stackTraceToString()))
        }
        val dir = appFilesDir ?: return
        runCatching {
            File(dir, "last_crash.txt").writeText(report)
        }
        appendToDiskLog("$timestamp [CRASH/${thread.name}] ${throwable::class.java.simpleName}: ${throwable.message}")
    }

    private fun appendToDiskLog(line: String) {
        val dir = appFilesDir ?: return
        runCatching {
            val file = File(dir, "ecodot_diagnostics.log")
            if (file.exists() && file.length() > MAX_DISK_BYTES) {
                val tail = file.readLines().takeLast(200).joinToString("\n")
                file.writeText(tail + "\n")
            }
            file.appendText(line + "\n")
        }
    }

    fun buildExportableReport(): String {
        val lines = synchronized(lock) { ringBuffer.toList() }
        val crash = _lastCrashSummary.value
        val diskTail = runCatching {
            appFilesDir?.let { dir ->
                val f = File(dir, "ecodot_diagnostics.log")
                if (f.exists()) f.readLines().takeLast(250).joinToString("\n") else ""
            }.orEmpty()
        }.getOrDefault("")

        return buildString {
            appendLine("EcoDot Playback & Crash Diagnostics")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Exported: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine()
            if (!crash.isNullOrBlank()) {
                appendLine(crash)
                appendLine()
            }
            appendLine("=== RECENT LOGS ===")
            if (diskTail.isNotBlank()) {
                appendLine(diskTail)
            } else {
                lines.forEach { appendLine(LogSanitizer.formatLine(it)) }
            }
        }
    }

    fun clearLogs() {
        synchronized(lock) {
            ringBuffer.clear()
            _entries.value = emptyList()
        }
        _lastCrashSummary.value = null
        appFilesDir?.let { dir ->
            runCatching { File(dir, "ecodot_diagnostics.log").delete() }
            runCatching { File(dir, "last_crash.txt").delete() }
        }
    }
}
