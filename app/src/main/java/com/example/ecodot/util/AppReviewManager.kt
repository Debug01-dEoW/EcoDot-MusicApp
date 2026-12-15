package com.example.ecodot.util

/**
 * Pure scheduling helpers for the in-app developer profile & 5-star GitHub review dialog.
 */
object AppReviewManager {

    const val REVIEW_LATER_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L // 1 day

    fun shouldShowReviewPrompt(
        hasCompletedReview: Boolean,
        nextPromptAtMs: Long,
        nowMs: Long
    ): Boolean {
        if (hasCompletedReview) return false
        if (nextPromptAtMs <= 0L) return true
        return nowMs >= nextPromptAtMs
    }

    fun computeLaterPromptTimestampMs(nowMs: Long): Long = nowMs + REVIEW_LATER_INTERVAL_MS
}
