package com.example.ecodot.data.remote

import android.content.Context
import com.example.ecodot.data.local.prefs.AudioQuality
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/**
 * Shared HTTP/2 connection pool and Data Saver / URL optimization utilities for EcoDot.
 * Keeps API metadata, NewPipe JS deciphering, Coil images, and ExoPlayer audio chunks on one
 * warm connection pool rather than spinning up separate cold TLS connections per track.
 */
object EcoDotHttp {

    private val sharedConnectionPool = ConnectionPool(12, 5, TimeUnit.MINUTES)

    /**
     * Prefer IPv4 endpoints first while keeping IPv6 as fallback. Many mobile carriers and home
     * routers have flaky IPv6 paths to googlevideo.com CDN edges that stall or drop mid-stream.
     */
    val ipv4PreferredDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            NetworkOptimization.sortAddressesPreferringIpv4(Dns.SYSTEM.lookup(hostname))
    }

    @Volatile
    private var apiClientInstance: OkHttpClient? = null

    @Volatile
    private var streamingClientInstance: OkHttpClient? = null

    /** Default pool-backed client for early lazy initializers before Context is bound. */
    val apiClient: OkHttpClient
        get() = apiClientInstance ?: synchronized(this) {
            apiClientInstance ?: buildBaseClientBuilder().build().also { apiClientInstance = it }
        }

    fun getApiClient(context: Context): OkHttpClient {
        val current = apiClientInstance
        if (current?.cache != null) return current
        return synchronized(this) {
            val existing = apiClientInstance
            if (existing?.cache != null) {
                existing
            } else {
                val cacheDir = File(context.applicationContext.cacheDir, "http_cache")
                val cache = Cache(cacheDir, 16L * 1024L * 1024L) // 16 MB for static scripts/metadata
                buildBaseClientBuilder()
                    .cache(cache)
                    .build()
                    .also { apiClientInstance = it }
            }
        }
    }

    /**
     * Pooled streaming client sharing TCP/HTTP2 connections with zero disk cache interference
     * (ExoPlayer's SimpleCache handles audio byte caching directly) and a dedicated dispatcher
     * so concurrent album downloads and playback chunks never queue behind artwork/API calls.
     */
    fun getStreamingClient(context: Context? = null): OkHttpClient {
        context?.let { getApiClient(it) }
        return streamingClientInstance ?: synchronized(this) {
            streamingClientInstance ?: buildBaseClientBuilder()
                .dispatcher(
                    okhttp3.Dispatcher().apply {
                        maxRequests = 64
                        maxRequestsPerHost = 12
                    }
                )
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(12, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
                .also { streamingClientInstance = it }
        }
    }

    private fun buildBaseClientBuilder(): OkHttpClient.Builder = OkHttpClient.Builder()
        .connectionPool(sharedConnectionPool)
        .dns(ipv4PreferredDns)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
}

object NetworkOptimization {

    private val ytDimensionRegex = Regex("""([=/-])w\d+-h\d+""")
    private val ytSquareRegex = Regex("""=s\d+""")

    fun sortAddressesPreferringIpv4(addresses: List<InetAddress>): List<InetAddress> {
        if (addresses.size <= 1) return addresses
        return addresses.sortedBy { if (it is Inet4Address) 0 else 1 }
    }

    /**
     * When Data Saver is enabled in Settings, automatically cap stream bitrate to LOW (~48-64 kbps)
     * so playback consumes ~70-80% less mobile data without dropping streams.
     */
    fun resolveEffectiveAudioQuality(preferred: AudioQuality, dataSaver: Boolean): AudioQuality {
        return if (dataSaver) AudioQuality.LOW else preferred
    }

    /**
     * Limits Google/YouTube thumbnail dimensions on metered/Data Saver connections while keeping
     * crisp quality on standard connections.
     */
    fun optimizeArtworkUrl(url: String?, dataSaver: Boolean, normalSizePx: Int = 544): String? {
        if (url.isNullOrBlank()) return url
        val targetSize = if (dataSaver) 240 else normalSizePx
        return url
            .replace(ytDimensionRegex, "$1w$targetSize-h$targetSize")
            .replace(ytSquareRegex, "=s$targetSize")
    }
}
