package com.example.ecodot.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import okhttp3.Call
import okhttp3.Headers.Companion.toHeaders
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.IOException
import java.io.EOFException
import java.io.InputStream
import java.io.InterruptedIOException
import kotlin.math.min

/**
 * Lightweight OkHttp-backed Media3 [HttpDataSource] sharing [EcoDotHttp.getStreamingClient]
 * HTTP/2 connections across audio playback and pre-caching for faster startups and cellular handoffs.
 *
 * For unbounded progressive `googlevideo.com` requests, transparently fetches in 2 MB HTTP Range
 * chunks and retries transient chunk drops/EOFs at the exact byte offset so YouTube CDN connection
 * resets never stall or pause playback mid-song.
 */
@UnstableApi
class PooledOkHttpDataSource(
    private val callFactory: Call.Factory,
    private val userAgent: String,
    private val defaultRequestProperties: HttpDataSource.RequestProperties? = null
) : BaseDataSource(true), HttpDataSource {

    private val requestProperties = HttpDataSource.RequestProperties()
    private var dataSpec: DataSpec? = null
    private var response: Response? = null
    private var responseByteStream: InputStream? = null
    private var opened = false
    private var bytesToRead: Long = 0L
    private var bytesRead: Long = 0L
    private var initialPosition: Long = 0L
    private var targetEndOffset: Long = C.LENGTH_UNSET.toLong()
    private var chunkingActive: Boolean = false
    private var boundedRangeRetryAllowed: Boolean = false
    private var chunkBytesExpected: Long = C.LENGTH_UNSET.toLong()
    private var chunkBytesRead: Long = 0L
    private var totalRemoteLength: Long = C.LENGTH_UNSET.toLong()
    private var chunkRetryCount: Int = 0
    private var lastRequestedChunkLength: Long = CHUNK_BYTES

    override fun getUri(): Uri? = response?.request?.url?.toString()?.let(Uri::parse) ?: dataSpec?.uri

    override fun getResponseCode(): Int = response?.code ?: -1

    override fun getResponseHeaders(): Map<String, List<String>> =
        response?.headers?.toMultimap() ?: emptyMap()

    override fun setRequestProperty(name: String, value: String) {
        requestProperties.set(name, value)
    }

    override fun clearRequestProperty(name: String) {
        requestProperties.remove(name)
    }

    override fun clearAllRequestProperties() {
        requestProperties.clear()
    }

    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        bytesRead = 0L
        bytesToRead = 0L
        initialPosition = dataSpec.position.coerceAtLeast(0L)
        targetEndOffset = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            initialPosition + dataSpec.length
        } else {
            C.LENGTH_UNSET.toLong()
        }
        chunkBytesExpected = C.LENGTH_UNSET.toLong()
        chunkBytesRead = 0L
        totalRemoteLength = C.LENGTH_UNSET.toLong()
        chunkRetryCount = 0
        chunkingActive = shouldUseChunkedRange(
            url = dataSpec.uri.toString(),
            httpMethod = dataSpec.httpMethod,
            length = dataSpec.length
        )
        boundedRangeRetryAllowed = shouldAllowBoundedRangeRetry(
            url = dataSpec.uri.toString(),
            httpMethod = dataSpec.httpMethod,
            length = dataSpec.length
        )
        transferInitializing(dataSpec)

        openChunkAt(offset = initialPosition, isInitialOpen = true, activeSpec = dataSpec)
        opened = true
        transferStarted(dataSpec)
        return bytesToRead
    }

    private fun openChunkAt(offset: Long, isInitialOpen: Boolean, activeSpec: DataSpec): Boolean {
        closeConnectionQuietly()
        chunkBytesRead = 0L
        chunkBytesExpected = C.LENGTH_UNSET.toLong()

        val requestLength: Long = when {
            chunkingActive -> {
                if (totalRemoteLength != C.LENGTH_UNSET.toLong()) {
                    val left = totalRemoteLength - offset
                    if (left <= 0L) return false
                    min(CHUNK_BYTES, left)
                } else {
                    CHUNK_BYTES
                }
            }
            !isInitialOpen && boundedRangeRetryAllowed && targetEndOffset != C.LENGTH_UNSET.toLong() -> {
                val left = targetEndOffset - offset
                if (left <= 0L) return false
                left
            }
            else -> activeSpec.length
        }
        lastRequestedChunkLength = requestLength

        val request = buildRequest(activeSpec, rangeStart = offset, rangeLength = requestLength)
        val okResponse = try {
            callFactory.newCall(request).execute()
        } catch (e: IOException) {
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                activeSpec,
                if (isInitialOpen) HttpDataSource.HttpDataSourceException.TYPE_OPEN
                else HttpDataSource.HttpDataSourceException.TYPE_READ
            )
        }
        response = okResponse
        val code = okResponse.code
        val responseHeaders = okResponse.headers.toMultimap()
        val body = okResponse.body

        if (!okResponse.isSuccessful || body == null) {
            val errorBody = try {
                body?.bytes() ?: ByteArray(0)
            } catch (_: Exception) {
                ByteArray(0)
            }
            closeConnectionQuietly()
            // When chunking with unknown total length, HTTP 416 on a later chunk simply marks clean EOF.
            if (code == 416 && !isInitialOpen && chunkingActive && totalRemoteLength == C.LENGTH_UNSET.toLong()) {
                return false
            }
            if (code == 416) {
                throw HttpDataSource.HttpDataSourceException(
                    DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE),
                    activeSpec,
                    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                    HttpDataSource.HttpDataSourceException.TYPE_OPEN
                )
            }
            throw HttpDataSource.InvalidResponseCodeException(
                code,
                okResponse.message,
                null,
                responseHeaders,
                activeSpec,
                errorBody
            )
        }

        val contentLength = body.contentLength()
        if ((chunkingActive || (!isInitialOpen && boundedRangeRetryAllowed)) && code == 206) {
            val parsedTotal = parseContentRangeTotalBytes(okResponse.header("Content-Range"))
            if (parsedTotal != C.LENGTH_UNSET.toLong()) {
                totalRemoteLength = parsedTotal
                if (isInitialOpen) {
                    bytesToRead = (parsedTotal - initialPosition).coerceAtLeast(0L)
                }
            } else if (isInitialOpen) {
                bytesToRead = C.LENGTH_UNSET.toLong()
            }
            chunkBytesExpected = contentLength
            responseByteStream = body.byteStream()
            return true
        }

        // Server responded 200 (ignored Range) or request was not chunked.
        if (isInitialOpen) {
            chunkingActive = false
            if (code == 200 && offset != 0L) {
                bytesToRead = if (activeSpec.length != C.LENGTH_UNSET.toLong()) {
                    activeSpec.length
                } else if (contentLength != -1L) {
                    (contentLength - offset).coerceAtLeast(0L)
                } else {
                    C.LENGTH_UNSET.toLong()
                }
                try {
                    val stream = body.byteStream()
                    var remaining = offset
                    val skipBuf = ByteArray(4096)
                    while (remaining > 0L) {
                        val skipped = stream.read(skipBuf, 0, min(remaining, skipBuf.size.toLong()).toInt())
                        if (skipped == -1) break
                        remaining -= skipped
                    }
                    responseByteStream = stream
                } catch (e: IOException) {
                    closeConnectionQuietly()
                    throw HttpDataSource.HttpDataSourceException.createForIOException(
                        e,
                        activeSpec,
                        HttpDataSource.HttpDataSourceException.TYPE_OPEN
                    )
                }
            } else {
                responseByteStream = body.byteStream()
                bytesToRead = if (activeSpec.length != C.LENGTH_UNSET.toLong()) {
                    activeSpec.length
                } else {
                    contentLength
                }
            }
            chunkBytesExpected = bytesToRead
            return true
        }

        // Server ignored Range on a subsequent chunk — unexpected, bail out cleanly so caller recovers.
        closeConnectionQuietly()
        throw HttpDataSource.HttpDataSourceException.createForIOException(
            EOFException("Expected HTTP 206 for Range continuation at offset $offset but got HTTP $code"),
            activeSpec,
            HttpDataSource.HttpDataSourceException.TYPE_READ
        )
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val activeSpec = dataSpec ?: return C.RESULT_END_OF_INPUT
        if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val remaining = bytesToRead - bytesRead
            if (remaining <= 0L) return C.RESULT_END_OF_INPUT
            val toRead = min(length.toLong(), remaining).toInt()
            return readInternal(activeSpec, buffer, offset, toRead)
        }
        return readInternal(activeSpec, buffer, offset, length)
    }

    private fun readInternal(activeSpec: DataSpec, buffer: ByteArray, offset: Int, toRead: Int): Int {
        while (true) {
            val stream = responseByteStream ?: return C.RESULT_END_OF_INPUT
            if (chunkingActive &&
                chunkBytesExpected != C.LENGTH_UNSET.toLong() &&
                chunkBytesRead >= chunkBytesExpected
            ) {
                // Current chunk finished cleanly — advance seamlessly to the next 2 MB range.
                val hasMoreKnown = bytesToRead == C.LENGTH_UNSET.toLong() || bytesRead < bytesToRead
                val wasShortChunk = chunkBytesExpected < lastRequestedChunkLength &&
                    totalRemoteLength == C.LENGTH_UNSET.toLong()
                if (!hasMoreKnown || wasShortChunk) {
                    return C.RESULT_END_OF_INPUT
                }
                chunkRetryCount = 0
                val openedNext = retryOpenChunkIfTransient(activeSpec, initialPosition + bytesRead)
                if (!openedNext) return C.RESULT_END_OF_INPUT
                continue
            }

            val cappedRead = if (chunkingActive && chunkBytesExpected != C.LENGTH_UNSET.toLong()) {
                min(toRead.toLong(), (chunkBytesExpected - chunkBytesRead).coerceAtLeast(1L)).toInt()
            } else {
                toRead
            }

            try {
                val read = stream.read(buffer, offset, cappedRead)
                if (read == -1) {
                    if (chunkingActive) {
                        val truncatedChunk = chunkBytesExpected != C.LENGTH_UNSET.toLong() &&
                            chunkBytesRead < chunkBytesExpected
                        if (truncatedChunk) {
                            if (chunkRetryCount < MAX_CHUNK_RETRIES) {
                                chunkRetryCount++
                                com.example.ecodot.util.EcoDotAppLogger.log(
                                    com.example.ecodot.util.LogCategory.STREAM,
                                    "PooledHttp",
                                    "Chunk EOF at ${initialPosition + bytesRead} (retry #$chunkRetryCount)",
                                    level = "W"
                                )
                                sleepBeforeChunkRetry(chunkRetryCount)
                                val openedNext = retryOpenChunkIfTransient(activeSpec, initialPosition + bytesRead)
                                if (!openedNext) return C.RESULT_END_OF_INPUT
                                continue
                            }
                            throw EOFException("Unexpected end of chunked stream at ${initialPosition + bytesRead}")
                        }
                        val hasMoreKnown = bytesToRead == C.LENGTH_UNSET.toLong() || bytesRead < bytesToRead
                        val wasShortChunk = chunkBytesRead < lastRequestedChunkLength &&
                            totalRemoteLength == C.LENGTH_UNSET.toLong()
                        if (hasMoreKnown && !wasShortChunk && chunkBytesRead > 0L) {
                            chunkRetryCount = 0
                            val openedNext = retryOpenChunkIfTransient(activeSpec, initialPosition + bytesRead)
                            if (!openedNext) return C.RESULT_END_OF_INPUT
                            continue
                        }
                        return C.RESULT_END_OF_INPUT
                    }
                    if (bytesToRead != C.LENGTH_UNSET.toLong() && bytesRead < bytesToRead) {
                        if (boundedRangeRetryAllowed && chunkRetryCount < MAX_CHUNK_RETRIES) {
                            chunkRetryCount++
                            com.example.ecodot.util.EcoDotAppLogger.log(
                                com.example.ecodot.util.LogCategory.STREAM,
                                "PooledHttp",
                                "Bounded range EOF at ${initialPosition + bytesRead} (retry #$chunkRetryCount)",
                                level = "W"
                            )
                            sleepBeforeChunkRetry(chunkRetryCount)
                            val openedNext = retryOpenChunkIfTransient(activeSpec, initialPosition + bytesRead)
                            if (!openedNext) return C.RESULT_END_OF_INPUT
                            continue
                        }
                        throw EOFException("Unexpected end of stream")
                    }
                    return C.RESULT_END_OF_INPUT
                }
                bytesRead += read
                chunkBytesRead += read
                chunkRetryCount = 0
                bytesTransferred(read)
                return read
            } catch (e: IOException) {
                if (e is InterruptedIOException && Thread.currentThread().isInterrupted) {
                    throw HttpDataSource.HttpDataSourceException.createForIOException(
                        e,
                        activeSpec,
                        HttpDataSource.HttpDataSourceException.TYPE_READ
                    )
                }
                if ((chunkingActive || boundedRangeRetryAllowed) &&
                    chunkRetryCount < MAX_CHUNK_RETRIES &&
                    (bytesToRead == C.LENGTH_UNSET.toLong() || bytesRead < bytesToRead)
                ) {
                    chunkRetryCount++
                    com.example.ecodot.util.EcoDotAppLogger.log(
                        com.example.ecodot.util.LogCategory.STREAM,
                        "PooledHttp",
                        "Chunk read drop (${e.javaClass.simpleName}) at ${initialPosition + bytesRead} (retry #$chunkRetryCount)",
                        level = "W"
                    )
                    sleepBeforeChunkRetry(chunkRetryCount)
                    val openedNext = retryOpenChunkIfTransient(activeSpec, initialPosition + bytesRead)
                    if (!openedNext) return C.RESULT_END_OF_INPUT
                    continue
                }
                throw HttpDataSource.HttpDataSourceException.createForIOException(
                    e,
                    activeSpec,
                    HttpDataSource.HttpDataSourceException.TYPE_READ
                )
            }
        }
    }

    private fun retryOpenChunkIfTransient(activeSpec: DataSpec, nextOffset: Long): Boolean {
        var lastError: IOException? = null
        while (chunkRetryCount <= MAX_CHUNK_RETRIES) {
            try {
                return openChunkAt(nextOffset, isInitialOpen = false, activeSpec = activeSpec)
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                // Never swallow HTTP 403/404/410/416 — bubble straight up to refresh the expired CDN URL.
                throw e
            } catch (e: HttpDataSource.HttpDataSourceException) {
                if (e.reason == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE) throw e
                if (e.cause is InterruptedIOException && Thread.currentThread().isInterrupted) throw e
                lastError = e
                if (chunkRetryCount >= MAX_CHUNK_RETRIES) throw e
                chunkRetryCount++
                sleepBeforeChunkRetry(chunkRetryCount)
            }
        }
        throw lastError ?: HttpDataSource.HttpDataSourceException.createForIOException(
            EOFException("Chunk reopen exhausted at offset $nextOffset"),
            activeSpec,
            HttpDataSource.HttpDataSourceException.TYPE_READ
        )
    }

    private fun sleepBeforeChunkRetry(attempt: Int) {
        try {
            Thread.sleep(min(200L * attempt * attempt, 1200L))
        } catch (ie: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("Chunk retry interrupted").apply { initCause(ie) }
        }
    }

    override fun close() {
        try {
            closeConnectionQuietly()
        } finally {
            dataSpec = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    private fun closeConnectionQuietly() {
        try {
            responseByteStream?.close()
        } catch (_: Exception) {
        }
        try {
            response?.close()
        } catch (_: Exception) {
        }
        responseByteStream = null
        response = null
    }

    private fun buildRequest(dataSpec: DataSpec, rangeStart: Long, rangeLength: Long): Request {
        val requestUrl = dataSpec.uri.toString()
        val headersMap = linkedMapOf<String, String>()
        defaultRequestProperties?.snapshot?.let { headersMap.putAll(it) }
        headersMap.putAll(requestProperties.snapshot)
        headersMap.putAll(dataSpec.httpRequestHeaders)
        if (!headersMap.containsKey("User-Agent")) {
            headersMap["User-Agent"] = resolveUserAgentForUrl(requestUrl, userAgent)
        }
        if (rangeStart != 0L || rangeLength != C.LENGTH_UNSET.toLong()) {
            val rangeHeader = if (rangeLength != C.LENGTH_UNSET.toLong()) {
                "bytes=$rangeStart-${rangeStart + rangeLength - 1}"
            } else {
                "bytes=$rangeStart-"
            }
            headersMap["Range"] = rangeHeader
        }
        if (!dataSpec.isFlagSet(DataSpec.FLAG_ALLOW_GZIP)) {
            headersMap["Accept-Encoding"] = "identity"
        }

        val builder = Request.Builder()
            .url(requestUrl)
            .headers(headersMap.toHeaders())

        when (dataSpec.httpMethod) {
            DataSpec.HTTP_METHOD_POST -> {
                val body = (dataSpec.httpBody ?: ByteArray(0)).toRequestBody(null)
                builder.post(body)
            }
            DataSpec.HTTP_METHOD_HEAD -> builder.head()
            else -> builder.get()
        }
        return builder.build()
    }

    companion object {
        const val CHUNK_BYTES = 2L * 1024L * 1024L
        const val MAX_CHUNK_RETRIES = 3
        private val clientParamRegex = Regex("(?:^|[?&])c=([^&#]+)")
        private val contentRangeTotalRegex = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE)

        fun shouldUseChunkedRange(url: String?, httpMethod: Int, length: Long): Boolean {
            if (url.isNullOrBlank()) return false
            if (httpMethod != DataSpec.HTTP_METHOD_GET) return false
            if (length != C.LENGTH_UNSET.toLong()) return false
            val lower = url.lowercase()
            if (!lower.contains("googlevideo.com")) return false
            if (lower.contains(".m3u8") || lower.contains(".mpd") || lower.contains("playlist/index.m3u8")) {
                return false
            }
            return true
        }

        fun shouldAllowBoundedRangeRetry(url: String?, httpMethod: Int, length: Long): Boolean {
            if (url.isNullOrBlank()) return false
            if (httpMethod != DataSpec.HTTP_METHOD_GET) return false
            if (length == C.LENGTH_UNSET.toLong() || length <= 0L) return false
            val lower = url.lowercase()
            if (!lower.contains("googlevideo.com")) return false
            if (lower.contains(".m3u8") || lower.contains(".mpd") || lower.contains("playlist/index.m3u8")) {
                return false
            }
            return true
        }

        fun parseContentRangeTotalBytes(header: String?): Long {
            if (header.isNullOrBlank()) return C.LENGTH_UNSET.toLong()
            return contentRangeTotalRegex.find(header)?.groupValues?.getOrNull(1)?.toLongOrNull()
                ?: C.LENGTH_UNSET.toLong()
        }

        /**
         * Matches the googlevideo CDN `c=` client token to an authentic User-Agent so mobile/VR/iOS
         * streams are not throttled or rejected mid-stream by a desktop Chrome UA mismatch.
         */
        fun resolveUserAgentForUrl(url: String?, fallbackUserAgent: String): String {
            if (url.isNullOrBlank()) return fallbackUserAgent
            val clientTag = clientParamRegex.find(url)?.groupValues?.getOrNull(1)?.uppercase()
                ?: return fallbackUserAgent
            return when (clientTag) {
                "IOS" -> "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
                "ANDROID_VR" -> "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 14; en_US; Quest 3; Build/UP1A.231005.007;)"
                "ANDROID_MUSIC" -> "com.google.android.apps.youtube.music/7.32.51 (Linux; U; Android 14; en_US; Pixel 8; Build/UP1A.231005.007;)"
                "ANDROID" -> "com.google.android.youtube/19.45.38 (Linux; U; Android 14; en_US; Pixel 8; Build/UP1A.231005.007;)"
                "TVHTML5" -> "Mozilla/5.0 (WebOS; Linux/SmartTV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36 SmartTV"
                "ANDROID_EMBEDDED_PLAYER" -> "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UP1A.231005.007; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.135 Mobile Safari/537.36"
                else -> fallbackUserAgent
            }
        }
    }

    class Factory(
        private val callFactory: Call.Factory,
        private val userAgent: String
    ) : HttpDataSource.Factory {
        private val defaultRequestProperties = HttpDataSource.RequestProperties()
        private var transferListener: TransferListener? = null

        override fun setDefaultRequestProperties(defaultRequestProperties: Map<String, String>): HttpDataSource.Factory {
            this.defaultRequestProperties.clearAndSet(defaultRequestProperties)
            return this
        }

        fun setTransferListener(listener: TransferListener?): Factory {
            this.transferListener = listener
            return this
        }

        override fun createDataSource(): HttpDataSource {
            return PooledOkHttpDataSource(callFactory, userAgent, defaultRequestProperties).apply {
                transferListener?.let { addTransferListener(it) }
            }
        }
    }
}
