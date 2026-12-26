package com.example.ecodot.domain.model

import androidx.compose.runtime.Immutable

enum class AuthMode {
    UNAUTHENTICATED,
    GUEST,
    GOOGLE_PENDING_SYNC,
    GOOGLE_VERIFIED;

    val isSignedInOrGuest: Boolean get() = this != UNAUTHENTICATED
    val isGuest: Boolean get() = this == GUEST
    val isGoogleAccount: Boolean get() = this == GOOGLE_PENDING_SYNC || this == GOOGLE_VERIFIED
    val hasCloudSync: Boolean get() = this == GOOGLE_VERIFIED

    companion object {
        fun fromStored(raw: String?): AuthMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNAUTHENTICATED
    }
}

@Immutable
data class AuthSessionState(
    val mode: AuthMode = AuthMode.UNAUTHENTICATED,
    val email: String = "",
    val displayName: String = "",
    val avatarUrl: String? = null,
    val twoFactorEmailEnabled: Boolean = true,
    val isDeviceTrusted: Boolean = false,
    val lastSignInAtMs: Long = 0L,
    val privacyConsentAccepted: Boolean = false,
    val isBackendConfigured: Boolean = false
) {
    val maskedEmail: String get() = AuthValidation.maskEmail(email)
    val badgeLabel: String
        get() = when (mode) {
            AuthMode.UNAUTHENTICATED -> "Not signed in"
            AuthMode.GUEST -> "Guest"
            AuthMode.GOOGLE_PENDING_SYNC -> "Verification Pending"
            AuthMode.GOOGLE_VERIFIED -> "Verified Account"
        }
}

/**
 * Pure input validation & client-side spam throttle helpers for account authentication.
 */
object AuthValidation {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val OTP_REGEX = Regex("^\\d{6}$")

    fun isValidEmail(email: String): Boolean = EMAIL_REGEX.matches(email.trim())

    fun isValidOtp6(code: String): Boolean = OTP_REGEX.matches(code.trim())

    /**
     * Requires at least 8 characters with at least one letter and one digit for new accounts.
     */
    fun isStrongPassword(password: String): Boolean =
        password.length >= 8 && password.any { it.isLetter() } && password.any { it.isDigit() }

    fun sanitizeDisplayName(name: String): String =
        name.trim().replace(Regex("\\s+"), " ").take(40)

    fun maskEmail(email: String): String {
        val trimmed = email.trim()
        val atIdx = trimmed.indexOf('@')
        if (atIdx <= 0) return ""
        val local = trimmed.substring(0, atIdx)
        val domain = trimmed.substring(atIdx)
        return when {
            local.length <= 2 -> "${local.first()}•$domain"
            else -> "${local.first()}${"•".repeat((local.length - 2).coerceIn(2, 5))}${local.last()}$domain"
        }
    }

    fun computeCooldownRemainingSec(
        failedAttempts: Int,
        lastAttemptMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        if (failedAttempts < 3) return 0
        val cooldownMs = when {
            failedAttempts >= 6 -> 30_000L
            else -> 15_000L
        }
        val elapsed = (nowMs - lastAttemptMs).coerceAtLeast(0L)
        return if (elapsed >= cooldownMs) 0 else ((cooldownMs - elapsed + 999L) / 1000L).toInt()
    }
}
