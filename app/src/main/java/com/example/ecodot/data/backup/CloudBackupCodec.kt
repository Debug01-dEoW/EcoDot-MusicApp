package com.example.ecodot.data.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class CloudBackupManifest(
    val format: String,
    val chunkCount: Int,
    val totalLength: Int,
    val updatedAtMs: Long
)

data class CloudBackupPayload(
    val latestValue: String,
    val chunks: List<String>
) {
    val isChunked: Boolean get() = chunks.isNotEmpty()
}

/**
 * Pure-Kotlin GZIP + Base64 codec and chunker for Firestore cloud library backups.
 * Keeps documents well under the 500,000-byte per-document limit without ever truncating JSON.
 * Uses pure Kotlin Base64 so JVM unit tests run cleanly without mocking android.util.Base64.
 */
object CloudBackupCodec {
    const val GZIP_PREFIX = "GZ1:"
    const val MAX_SINGLE_DOC_CHARS = 450_000
    const val CHUNK_SIZE_CHARS = 400_000
    const val MAX_CHUNKS = 20
    const val MAX_CLOUD_HISTORY_ROWS = 500
    const val MAX_CLOUD_RECENT_SEARCHES = 100

    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val B64_DECODE = IntArray(128) { -1 }.apply {
        B64_ALPHABET.forEachIndexed { idx, ch -> this[ch.code] = idx }
    }

    fun encodeToCloudSlots(rawJson: String, updatedAtMs: Long = System.currentTimeMillis()): CloudBackupPayload {
        val compressedBytes = gzip(rawJson.toByteArray(Charsets.UTF_8))
        val encoded = base64Encode(compressedBytes)
        val singlePayload = "$GZIP_PREFIX$encoded"
        if (singlePayload.length <= MAX_SINGLE_DOC_CHARS) {
            return CloudBackupPayload(latestValue = singlePayload, chunks = emptyList())
        }
        val chunks = encoded.chunked(CHUNK_SIZE_CHARS)
        require(chunks.size <= MAX_CHUNKS) {
            "Cloud library exceeds maximum sync size (${chunks.size} chunks)."
        }
        val manifest = "{\"chunked\":true,\"format\":\"GZ1\",\"chunkCount\":${chunks.size},\"totalLength\":${encoded.length},\"updatedAtMs\":$updatedAtMs}"
        return CloudBackupPayload(latestValue = manifest, chunks = chunks)
    }

    fun parseManifest(latestValue: String): CloudBackupManifest? {
        val trimmed = latestValue.trim()
        if (!trimmed.startsWith("{") || !trimmed.contains("\"chunked\":true")) return null
        val chunkCount = extractInt(trimmed, "chunkCount") ?: return null
        val totalLength = extractInt(trimmed, "totalLength") ?: return null
        val updatedAtMs = extractLong(trimmed, "updatedAtMs") ?: 0L
        if (chunkCount !in 1..MAX_CHUNKS || totalLength <= 0) return null
        return CloudBackupManifest(
            format = "GZ1",
            chunkCount = chunkCount,
            totalLength = totalLength,
            updatedAtMs = updatedAtMs
        )
    }

    fun decodePayload(latestValue: String, chunks: List<String> = emptyList()): String? {
        val trimmed = latestValue.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith(GZIP_PREFIX)) {
            return runCatching {
                val decodedBytes = base64Decode(trimmed.removePrefix(GZIP_PREFIX))
                String(gunzip(decodedBytes), Charsets.UTF_8)
            }.getOrNull()
        }
        val manifest = parseManifest(trimmed)
        if (manifest != null) {
            if (chunks.size != manifest.chunkCount) return null
            val joined = buildString(manifest.totalLength) {
                chunks.forEach { append(it) }
            }
            if (joined.length != manifest.totalLength) return null
            return runCatching {
                String(gunzip(base64Decode(joined)), Charsets.UTF_8)
            }.getOrNull()
        }
        return if (trimmed.startsWith("{")) trimmed else null
    }

    private fun gzip(input: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(maxOf(64, input.size / 4))
        GZIPOutputStream(out).use { it.write(input) }
        return out.toByteArray()
    }

    private fun gunzip(input: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(maxOf(128, input.size * 3))
        GZIPInputStream(ByteArrayInputStream(input)).use { gz ->
            val buf = ByteArray(8192)
            while (true) {
                val read = gz.read(buf)
                if (read <= 0) break
                out.write(buf, 0, read)
            }
        }
        return out.toByteArray()
    }

    private fun base64Encode(data: ByteArray): String {
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(B64_ALPHABET[(triple ushr 18) and 0x3F])
            sb.append(B64_ALPHABET[(triple ushr 12) and 0x3F])
            sb.append(if (i + 1 < data.size) B64_ALPHABET[(triple ushr 6) and 0x3F] else '=')
            sb.append(if (i + 2 < data.size) B64_ALPHABET[triple and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }

    private fun base64Decode(encoded: String): ByteArray {
        val cleanLen = encoded.length
        if (cleanLen == 0) return ByteArray(0)
        val out = ByteArrayOutputStream((cleanLen / 4) * 3)
        var buf = 0
        var bits = 0
        for (i in 0 until cleanLen) {
            val c = encoded[i]
            if (c == '=' || c == '\n' || c == '\r' || c == ' ') continue
            val code = c.code
            if (code >= 128) throw IllegalArgumentException("Invalid base64 character")
            val val6 = B64_DECODE[code]
            if (val6 < 0) throw IllegalArgumentException("Invalid base64 character")
            buf = (buf shl 6) or val6
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buf ushr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    private fun extractInt(json: String, key: String): Int? =
        Regex("\"$key\"\\s*:\\s*(\\d+)").find(json)?.groupValues?.get(1)?.toIntOrNull()

    private fun extractLong(json: String, key: String): Long? =
        Regex("\"$key\"\\s*:\\s*(\\d+)").find(json)?.groupValues?.get(1)?.toLongOrNull()
}
