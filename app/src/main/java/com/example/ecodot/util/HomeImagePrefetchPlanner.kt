package com.example.ecodot.util

/**
 * Pure Kotlin planner for proactive Coil thumbnail prefetching while scrolling Home feeds.
 * Computes the next deduplicated batch of valid artwork URLs from upcoming shelves.
 */
object HomeImagePrefetchPlanner {

    fun isPrefetchableUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("content://", ignoreCase = true) ||
            trimmed.startsWith("file://", ignoreCase = true)
    }

    /**
     * Maps a LazyColumn [firstVisibleItemIndex] into the [orderedBuckets] list and collects up to
     * [maxUrlsPerBatch] unseen artwork URLs across the current + next [lookaheadBuckets] shelves.
     */
    fun nextUrlsToPrefetch(
        orderedBuckets: List<List<String?>>,
        firstVisibleItemIndex: Int,
        alreadyPrefetchedUrls: Set<String>,
        headerItemOffset: Int = 1,
        lookaheadBuckets: Int = 2,
        maxUrlsPerBatch: Int = 18
    ): List<String> {
        if (orderedBuckets.isEmpty() || maxUrlsPerBatch <= 0) return emptyList()

        val startBucket = (firstVisibleItemIndex - headerItemOffset)
            .coerceIn(0, orderedBuckets.lastIndex)
        val endBucket = (startBucket + lookaheadBuckets.coerceAtLeast(0))
            .coerceAtMost(orderedBuckets.lastIndex)

        val result = ArrayList<String>(maxUrlsPerBatch)
        val seenInBatch = HashSet<String>()

        for (bucketIndex in startBucket..endBucket) {
            val urls = orderedBuckets[bucketIndex]
            for (rawUrl in urls) {
                val candidate = rawUrl?.trim() ?: continue
                if (!isPrefetchableUrl(candidate)) continue
                if (candidate in alreadyPrefetchedUrls) continue
                if (!seenInBatch.add(candidate)) continue
                result.add(candidate)
                if (result.size >= maxUrlsPerBatch) {
                    return result
                }
            }
        }
        return result
    }
}
