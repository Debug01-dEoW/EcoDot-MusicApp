package com.example.ecodot.domain.model

import androidx.compose.runtime.Immutable
import java.security.SecureRandom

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
    /** Real name kept internally for verification only — never displayed in user Profile UI. */
    val displayName: String = "",
    /** Public handle displayed on Profile and Home instead of the user's real name. */
    val username: String = "",
    val needsUsernameSetup: Boolean = false,
    val avatarUrl: String? = null,
    val twoFactorEmailEnabled: Boolean = true,
    val isDeviceTrusted: Boolean = false,
    val lastSignInAtMs: Long = 0L,
    val lastCloudSyncMs: Long = 0L,
    val isCloudSyncing: Boolean = false,
    val cloudSyncMessage: String = "",
    val privacyConsentAccepted: Boolean = false,
    val isBackendConfigured: Boolean = false
) {
    val maskedEmail: String get() = AuthValidation.maskEmail(email)

    /** Safe user-facing identity label that never exposes the user's real name. */
    val displayHandle: String
        get() = when {
            mode.isGuest -> "Guest Listener"
            username.isNotBlank() -> "@${username.removePrefix("@")}"
            mode.isGoogleAccount -> "@listener"
            else -> "EcoDot Listener"
        }

    val badgeLabel: String
        get() = when (mode) {
            AuthMode.UNAUTHENTICATED -> "Not signed in"
            AuthMode.GUEST -> "Guest"
            AuthMode.GOOGLE_PENDING_SYNC -> "Verification Pending"
            AuthMode.GOOGLE_VERIFIED -> "Verified Account"
        }
}

data class PasswordRuleStatus(
    val hasMinLength: Boolean,
    val hasUppercase: Boolean,
    val hasLowercase: Boolean,
    val hasSpecialChar: Boolean
) {
    val allMet: Boolean
        get() = hasMinLength && hasUppercase && hasLowercase && hasSpecialChar
}

/**
 * Pure input validation, password policy, username sanitization, and admin-key helpers.
 */
object AuthValidation {
    const val MIN_PASSWORD_LENGTH = 10
    const val USERNAME_MIN_LENGTH = 3
    const val USERNAME_MAX_LENGTH = 24

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val OTP_REGEX = Regex("^\\d{6}$")
    private val USERNAME_REGEX = Regex("^[a-zA-Z0-9._-]{3,24}$")
    private val HEX_CHARS = "0123456789abcdef"
    private val secureRandom by lazy { SecureRandom() }

    fun isValidEmail(email: String): Boolean = EMAIL_REGEX.matches(email.trim())

    fun isValidOtp6(code: String): Boolean = OTP_REGEX.matches(code.trim())

    fun normalizeUsername(raw: String): String =
        raw.trim().removePrefix("@").lowercase()

    fun isValidUsername(raw: String): Boolean =
        USERNAME_REGEX.matches(raw.trim().removePrefix("@"))

    /**
     * Generates a neutral handle that never reveals the user's real name or email address.
     */
    fun generateDefaultUsername(seed: String): String {
        val cleanSeed = seed.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }
        val suffix = buildString {
            append(cleanSeed.take(6))
            while (length < 6) {
                append(HEX_CHARS[secureRandom.nextInt(HEX_CHARS.length)])
            }
        }
        return "listener_$suffix"
    }

    /**
     * Returns true ONLY for verified non-anonymous Google Sign-In accounts.
     * Guests and non-Google providers must never receive an admin-only Google account key.
     */
    fun isGoogleProviderOnly(isAnonymous: Boolean, providerIds: Collection<String>): Boolean =
        !isAnonymous && providerIds.any { it == "google.com" }

    /**
     * Generates a cryptographically strong 256-bit unique key for Google accounts only.
     * Never display to users, never persist in SharedPreferences, and never log.
     */
    fun generateGoogleAccountKey(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        val hex = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hex[i * 2] = HEX_CHARS[v ushr 4]
            hex[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return "ECDK_${String(hex)}"
    }

    /**
     * Evaluates the 4 required password rules:
     * 10+ characters, 1 uppercase, 1 lowercase, and 1 unique/special character.
     */
    fun evaluatePassword(password: String): PasswordRuleStatus = PasswordRuleStatus(
        hasMinLength = password.length >= MIN_PASSWORD_LENGTH,
        hasUppercase = password.any { it.isUpperCase() },
        hasLowercase = password.any { it.isLowerCase() },
        hasSpecialChar = password.any { !it.isLetterOrDigit() && !it.isWhitespace() }
    )

    fun isStrongPassword(password: String): Boolean = evaluatePassword(password).allMet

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
