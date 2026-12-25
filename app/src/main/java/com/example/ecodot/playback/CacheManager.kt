package com.example.ecodot.playback

import android.content.Context
import android.os.Environment
import android.os.StatFs
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.example.ecodot.data.local.prefs.AudioQuality
import com.example.ecodot.data.local.prefs.UserPreferencesManager
import java.io.File

data class StorageStats(
    val downloadedBytes: Long = 0L,
    val playerCacheBytes: Long = 0L,
    val thumbnailCacheBytes: Long = 0L,
    val databaseBytes: Long = 0L,
    val freeBytes: Long = 0L,
    val totalBytes: Long = 0L
) {
    val otherAppBytes: Long
        get() = (totalBytes - freeBytes - downloadedBytes - playerCacheBytes - thumbnailCacheBytes - databaseBytes)
            .coerceAtLeast(0L)
}

object CacheManager {
    private var simpleCache: SimpleCache? = null

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun getCache(context: Context): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: run {
                val cacheDir = File(context.cacheDir, "media_cache")
                val prefs = UserPreferencesManager(context)
                val limitMb = prefs.cacheLimitMb
                // If limitMb > 0 use user preference; otherwise 20 GB (dynamic/unlimited)
                val maxBytes = if (limitMb > 0) limitMb * 1024L * 1024L else 20L * 1024L * 1024L * 1024L
                val evictor = LeastRecentlyUsedCacheEvictor(maxBytes)
                val databaseProvider = StandaloneDatabaseProvider(context)
                SimpleCache(cacheDir, evictor, databaseProvider).also {
                    simpleCache = it
                }
            }
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun getCacheSize(context: Context): Long {
        return try {
            getCache(context).cacheSpace
        } catch (e: Exception) {
            dirSize(File(context.cacheDir, "media_cache"))
        }
    }

    fun getStorageStats(context: Context): StorageStats {
        val playerCacheBytes = getCacheSize(context)
        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
        val internalDownloadsBytes = context.filesDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("ecodot_download_") }
            ?.sumOf { it.length() }
            ?: 0L
        val downloadedBytes = dirSize(downloadsDir) + internalDownloadsBytes
        val imageCacheDir = File(context.cacheDir, "image_cache")
        val thumbnailCacheBytes = dirSize(imageCacheDir)

        val dbDir = context.getDatabasePath("ecodot_database")?.parentFile
        val databaseBytes = dbDir?.listFiles()
            ?.filter { it.isFile && (it.name.contains("ecodot") || it.name.endsWith(".db") || it.name.endsWith(".db-wal") || it.name.endsWith(".db-shm")) }
            ?.sumOf { it.length() }
            ?: 0L

        val (freeBytes, totalBytes) = try {
            val stat = StatFs(Environment.getDataDirectory().path)
            stat.availableBytes to stat.totalBytes
        } catch (e: Exception) {
            0L to 0L
        }

        return StorageStats(
            downloadedBytes = downloadedBytes,
            playerCacheBytes = playerCacheBytes,
            thumbnailCacheBytes = thumbnailCacheBytes,
            databaseBytes = databaseBytes,
            freeBytes = freeBytes,
            totalBytes = totalBytes
        )
    }

    private fun dirSize(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        var total = 0L
        file.listFiles()?.forEach { child ->
            total += dirSize(child)
        }
        return total
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun getCachedBytesForKey(cache: SimpleCache, key: String): Long {
        return try {
            cache.getCachedBytes(key, 0L, Long.MAX_VALUE)
        } catch (_: Exception) {
            0L
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun isKeyFullyCached(cache: SimpleCache, key: String): Boolean {
        return try {
            val contentLength = ContentMetadata.getContentLength(cache.getContentMetadata(key))
            if (contentLength < PlaybackStability.MIN_VALID_FULL_CACHE_BYTES) return false
            cache.isCached(key, 0L, contentLength) &&
                PlaybackStability.isKeyValidForCachedListing(
                    cachedBytes = cache.getCachedBytes(key, 0L, contentLength),
                    contentLength = contentLength
                )
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Selects the best matching cached key for [videoId].
     * - When [requireFull] is true (online fast-path), only returns a 100%-complete clean itag-scoped entry.
     *   If [allowAnyQualityItag] is true, prefers [quality] first and falls back to any other complete
     *   itag-scoped quality for [videoId] so Cached Songs always play instantly with zero network calls.
     * - When [strictItagOnly] is false (strict Offline Mode), falls back to legacy keys and picks the
     *   entry with the most cached bytes starting at [minPosition].
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun findBestCachedKeyForTrack(
        cache: SimpleCache,
        videoId: String,
        quality: AudioQuality,
        strictItagOnly: Boolean,
        minPosition: Long = 0L,
        requireFull: Boolean = false,
        allowAnyQualityItag: Boolean = false
    ): String? {
        return try {
            val candidates = cache.keys.filter { key ->
                if (strictItagOnly) {
                    if (allowAnyQualityItag) {
                        PlaybackStability.isItagScopedCacheKeyForAnyQuality(key, videoId)
                    } else {
                        PlaybackStability.isItagScopedCacheKeyForTrack(key, videoId, quality)
                    }
                } else {
                    PlaybackStability.matchesTrackCacheKey(key, videoId)
                }
            }
            if (candidates.isEmpty()) return null
            if (requireFull) {
                candidates
                    .filter { isKeyFullyCached(cache, it) }
                    .maxWithOrNull(
                        compareBy<String>(
                            { if (PlaybackStability.isItagScopedCacheKeyForTrack(it, videoId, quality)) 1 else 0 },
                            { ContentMetadata.getContentLength(cache.getContentMetadata(it)) }
                        )
                    )
            } else {
                candidates
                    .filter { cache.isCached(it, minPosition.coerceAtLeast(0L), 1L) }
                    .maxWithOrNull(
                        compareBy<String>(
                            { if (PlaybackStability.isItagScopedCacheKeyForAnyQuality(it, videoId)) 1 else 0 },
                            { if (PlaybackStability.isItagScopedCacheKeyForTrack(it, videoId, quality)) 1 else 0 },
                            { getCachedBytesForKey(cache, it) }
                        )
                    )
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns true ONLY when SimpleCache holds a 100%-complete clean itag-scoped audio file
     * for [videoId] ready for instant offline zero-buffer playback.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun isTrackFullyCached(context: Context, videoId: String): Boolean {
        return try {
            val cache = getCache(context)
            cache.keys.any { key ->
                PlaybackStability.isItagScopedCacheKeyForAnyQuality(key, videoId) &&
                    isKeyFullyCached(cache, key)
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Scans SimpleCache and returns the exact set of track IDs with a 100%-complete clean
     * itag-scoped audio entry on disk (purging partial, 0-byte, stub, legacy, and evicted entries).
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun getFullyCachedTrackIds(context: Context): Set<String> {
        return try {
            val cache = getCache(context)
            val result = mutableSetOf<String>()
            for (key in cache.keys.toList()) {
                val vid = PlaybackStability.extractItagScopedVideoId(key) ?: continue
                if (vid !in result && isKeyFullyCached(cache, key)) {
                    result.add(vid)
                }
            }
            result
        } catch (_: Exception) {
            emptySet()
        }
    }

    /**
     * Exact byte footprint of verified 100%-complete cached audio entries on disk.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun getFullyCachedBytes(context: Context): Long {
        return try {
            val cache = getCache(context)
            var total = 0L
            for (key in cache.keys.toList()) {
                if (PlaybackStability.extractItagScopedVideoId(key) != null && isKeyFullyCached(cache, key)) {
                    total += getCachedBytesForKey(cache, key)
                }
            }
            total
        } catch (_: Exception) {
            0L
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun isTrackActuallyCached(context: Context, videoId: String): Boolean =
        isTrackFullyCached(context, videoId)

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun removeCachedResource(cache: SimpleCache, key: String) {
        try {
            cache.removeResource(key)
        } catch (_: Exception) {
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun removeCachedSong(context: Context, key: String) {
        try {
            val cache = getCache(context)
            cache.removeResource("yt_$key")
            cache.removeResource(key)
            cache.removeResource("yt://$key")
            cache.keys.filter { PlaybackStability.matchesTrackCacheKey(it, key) }.forEach { resKey ->
                try {
                    cache.removeResource(resKey)
                } catch (e: Exception) {
                    // ignore
                }
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun clearCache(context: Context) {
        try {
            val cache = getCache(context)
            val keys = cache.keys.toList()
            keys.forEach { key ->
                try {
                    cache.removeResource(key)
                } catch (e: Exception) {
                    // ignore
                }
            }
        } catch (e: Exception) {
            // ignore
        }
        try {
            val cacheDir = File(context.cacheDir, "media_cache")
            if (cacheDir.exists()) {
                cacheDir.listFiles()?.forEach { file ->
                    if (!file.name.endsWith(".uid") && !file.name.endsWith(".db")) {
                        file.deleteRecursively()
                    }
                }
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    fun clearThumbnailCache(context: Context) {
        try {
            context.imageLoader.diskCache?.clear()
            context.imageLoader.memoryCache?.clear()
        } catch (e: Exception) {
            // ignore
        }
        try {
            val imageCacheDir = File(context.cacheDir, "image_cache")
            if (imageCacheDir.exists()) {
                imageCacheDir.deleteRecursively()
            }
        } catch (e: Exception) {
            // ignore
        }
    }
}
