package com.example.ecodot.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeImagePrefetchPlannerTest {

    @Test
    fun isPrefetchableUrl_acceptsOnlyValidSchemes() {
        assertTrue(HomeImagePrefetchPlanner.isPrefetchableUrl("https://i.ytimg.com/vi/abc/hqdefault.jpg"))
        assertTrue(HomeImagePrefetchPlanner.isPrefetchableUrl("  http://example.com/art.png  "))
        assertTrue(HomeImagePrefetchPlanner.isPrefetchableUrl("content://media/external/audio/albumart/12"))
        assertTrue(HomeImagePrefetchPlanner.isPrefetchableUrl("file:///storage/emulated/0/cover.jpg"))

        assertFalse(HomeImagePrefetchPlanner.isPrefetchableUrl(null))
        assertFalse(HomeImagePrefetchPlanner.isPrefetchableUrl("   "))
        assertFalse(HomeImagePrefetchPlanner.isPrefetchableUrl("/local/relative/path.jpg"))
        assertFalse(HomeImagePrefetchPlanner.isPrefetchableUrl("ftp://example.com/art.jpg"))
    }

    @Test
    fun nextUrlsToPrefetch_collectsWindowWithLookaheadAndDedupes() {
        val buckets = listOf(
            listOf("https://cdn.test/s0_a.jpg", "https://cdn.test/s0_b.jpg"),
            listOf("https://cdn.test/s1_a.jpg", "https://cdn.test/s0_a.jpg", null, "  "),
            listOf("https://cdn.test/s2_a.jpg", "https://cdn.test/s2_b.jpg"),
            listOf("https://cdn.test/s3_a.jpg")
        )

        val result = HomeImagePrefetchPlanner.nextUrlsToPrefetch(
            orderedBuckets = buckets,
            firstVisibleItemIndex = 1, // maps to bucket index 0 with headerItemOffset=1
            alreadyPrefetchedUrls = setOf("https://cdn.test/s0_b.jpg"),
            headerItemOffset = 1,
            lookaheadBuckets = 1,
            maxUrlsPerBatch = 10
        )

        assertEquals(
            listOf("https://cdn.test/s0_a.jpg", "https://cdn.test/s1_a.jpg"),
            result
        )
    }

    @Test
    fun nextUrlsToPrefetch_respectsMaxBatchAndClampsOutOfRangeIndex() {
        val buckets = listOf(
            listOf("https://cdn.test/1.jpg", "https://cdn.test/2.jpg"),
            listOf("https://cdn.test/3.jpg", "https://cdn.test/4.jpg")
        )

        val result = HomeImagePrefetchPlanner.nextUrlsToPrefetch(
            orderedBuckets = buckets,
            firstVisibleItemIndex = 99,
            alreadyPrefetchedUrls = emptySet(),
            headerItemOffset = 1,
            lookaheadBuckets = 2,
            maxUrlsPerBatch = 1
        )

        assertEquals(listOf("https://cdn.test/3.jpg"), result)
    }

    @Test
    fun nextUrlsToPrefetch_emptyBucketsReturnsEmpty() {
        val result = HomeImagePrefetchPlanner.nextUrlsToPrefetch(
            orderedBuckets = emptyList(),
            firstVisibleItemIndex = 0,
            alreadyPrefetchedUrls = emptySet()
        )
        assertTrue(result.isEmpty())
    }
}
