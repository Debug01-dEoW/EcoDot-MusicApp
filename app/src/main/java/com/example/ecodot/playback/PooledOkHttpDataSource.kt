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
        transferInitializing(dataSpec)

        val request = buildRequest(dataSpec)
        val okResponse = try {
            callFactory.newCall(request).execute()
        } catch (e: IOException) {
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                dataSpec,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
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
            if (code == 416) {
                throw HttpDataSource.HttpDataSourceException(
                    DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE),
                    dataSpec,
                    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                    HttpDataSource.HttpDataSourceException.TYPE_OPEN
                )
            }
            throw HttpDataSource.InvalidResponseCodeException(
                code,
                okResponse.message,
                null,
                responseHeaders,
                dataSpec,
                errorBody
            )
        }

        val contentLength = body.contentLength()
        if (code == 200 && dataSpec.position != 0L) {
            bytesToRead = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                dataSpec.length
            } else if (contentLength != -1L) {
                (contentLength - dataSpec.position).coerceAtLeast(0L)
            } else {
                C.LENGTH_UNSET.toLong()
            }
            // Skip ahead if server ignored Range header
            try {
                val stream = body.byteStream()
                var remaining = dataSpec.position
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
                    dataSpec,
                    HttpDataSource.HttpDataSourceException.TYPE_OPEN
                )
            }
        } else {
            responseByteStream = body.byteStream()
            bytesToRead = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                dataSpec.length
            } else {
                contentLength
            }
        }

        opened = true
        transferStarted(dataSpec)
        return bytesToRead
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val stream = responseByteStream ?: return C.RESULT_END_OF_INPUT
        if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val remaining = bytesToRead - bytesRead
            if (remaining <= 0L) return C.RESULT_END_OF_INPUT
            val toRead = min(length.toLong(), remaining).toInt()
            return readInternal(stream, buffer, offset, toRead)
        }
        return readInternal(stream, buffer, offset, length)
    }

    private fun readInternal(stream: InputStream, buffer: ByteArray, offset: Int, toRead: Int): Int {
        return try {
            val read = stream.read(buffer, offset, toRead)
            if (read == -1) {
                if (bytesToRead != C.LENGTH_UNSET.toLong() && bytesRead < bytesToRead) {
                    throw EOFException("Unexpected end of stream")
                }
                return C.RESULT_END_OF_INPUT
            }
            bytesRead += read
            bytesTransferred(read)
            read
        } catch (e: IOException) {
            val spec = dataSpec ?: DataSpec(Uri.EMPTY)
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                spec,
                HttpDataSource.HttpDataSourceException.TYPE_READ
            )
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

    private fun buildRequest(dataSpec: DataSpec): Request {
        val requestUrl = dataSpec.uri.toString()
        val headersMap = linkedMapOf<String, String>()
        defaultRequestProperties?.snapshot?.let { headersMap.putAll(it) }
        headersMap.putAll(requestProperties.snapshot)
        headersMap.putAll(dataSpec.httpRequestHeaders)
        if (!headersMap.containsKey("User-Agent")) {
            headersMap["User-Agent"] = resolveUserAgentForUrl(requestUrl, userAgent)
        }
        if (dataSpec.position != 0L || dataSpec.length != C.LENGTH_UNSET.toLong()) {
            val rangeStart = dataSpec.position
            val rangeHeader = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                "bytes=$rangeStart-${rangeStart + dataSpec.length - 1}"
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
        private val clientParamRegex = Regex("(?:^|[?&])c=([^&#]+)")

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
