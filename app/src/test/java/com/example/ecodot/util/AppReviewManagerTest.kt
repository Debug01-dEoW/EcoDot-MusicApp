package com.example.ecodot.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppReviewManagerTest {

    @Test
    fun shouldShowReviewPrompt_showsOnFreshInstallAndNeverAfterSubmission() {
        val now = 1_797_400_000_000L

        // Fresh user (nextPromptAtMs == 0, hasCompletedReview == false) -> show immediately on open
        assertTrue(AppReviewManager.shouldShowReviewPrompt(hasCompletedReview = false, nextPromptAtMs = 0L, nowMs = now))

        // After user fills in rating -> permanently marked done
        assertFalse(AppReviewManager.shouldShowReviewPrompt(hasCompletedReview = true, nextPromptAtMs = 0L, nowMs = now))
        assertFalse(AppReviewManager.shouldShowReviewPrompt(hasCompletedReview = true, nextPromptAtMs = now + 999_999L, nowMs = now + 9_999_999L))
    }

    @Test
    fun shouldShowReviewPrompt_laterDefersByExactlyOneDay() {
        val now = 1_797_400_000_000L
        val nextAt = AppReviewManager.computeLaterPromptTimestampMs(now)
        assertEquals(now + 24L * 60L * 60L * 1000L, nextAt)

        // Before 1 day passes -> do not prompt
        assertFalse(AppReviewManager.shouldShowReviewPrompt(hasCompletedReview = false, nextPromptAtMs = nextAt, nowMs = now + 60_000L))
        assertFalse(AppReviewManager.shouldShowReviewPrompt(hasCompletedReview = false, nextPromptAtMs = nextAt, nowMs = nextAt - 1L))

        // After 1 day passes -> prompt again
        assertTrue(AppReviewManager.shouldShowReviewPrompt(hasCompletedReview = false, nextPromptAtMs = nextAt, nowMs = nextAt))
    }
}
