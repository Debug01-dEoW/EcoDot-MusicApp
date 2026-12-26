package com.example.ecodot.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class DeviceCheckOutcome(
    val trusted: Boolean,
    val otpRequired: Boolean,
    val revoked: Boolean = false,
    val expiresInSec: Int = 300,
    val workerConfigured: Boolean = false
)

/**
 * Client for EcoDot's free-tier Cloudflare Worker security service (`cloudflare-worker/`).
 * Authenticates every call with the user's real Firebase Auth ID token (verified cryptographically
 * inside the Worker via Google's public JWKS).
 *
 * Uses a random app-generated install UUID — never IMEI, serial number, or phone model.
 */
object SecurityWorkerClient {
    /**
     * Paste your deployed `https://ecodot-security-worker.<subdomain>.workers.dev` URL here
     * after running `npx wrangler deploy` inside `cloudflare-worker/`.
     */
    const val WORKER_BASE_URL: String = "https://ecodot-security-worker.ecodot-security-worker.workers.dev"

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val isConfigured: Boolean
        get() = WORKER_BASE_URL.trim().startsWith("https://")

    private fun baseUrl(): String = WORKER_BASE_URL.trim().trimEnd('/')

    suspend fun checkAndAlertNewDevice(
        idToken: String,
        installToken: String,
        turnstileToken: String? = null
    ): Result<DeviceCheckOutcome> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.success(
                DeviceCheckOutcome(trusted = true, otpRequired = false, workerConfigured = false)
            )
        }
        runCatching {
            val payload = JSONObject()
                .put("deviceToken", installToken)
                .apply {
                    if (!turnstileToken.isNullOrBlank()) put("turnstileToken", turnstileToken)
                }
            val req = Request.Builder()
                .url("${baseUrl()}/v1/device/check-and-alert")
                .header("Authorization", "Bearer $idToken")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
                if (resp.code == 403 && json.optBoolean("revoked", false)) {
                    return@runCatching DeviceCheckOutcome(
                        trusted = false,
                        otpRequired = false,
                        revoked = true,
                        workerConfigured = true
                    )
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException(
                        json.optString("error").ifBlank { "Security check failed. Please try again." }
                    )
                }
                DeviceCheckOutcome(
                    trusted = json.optBoolean("trusted", false),
                    otpRequired = json.optBoolean("otpRequired", false),
                    expiresInSec = json.optInt("expiresInSec", 300),
                    workerConfigured = true
                )
            }
        }
    }

    suspend fun verifyNewDeviceOtp(
        idToken: String,
        installToken: String,
        code: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Security service unavailable."))
        }
        runCatching {
            val payload = JSONObject()
                .put("deviceToken", installToken)
                .put("code", code.trim())
            val req = Request.Builder()
                .url("${baseUrl()}/v1/device/verify-otp")
                .header("Authorization", "Bearer $idToken")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val raw = resp.body?.string().orEmpty()
                    val err = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                    throw IllegalStateException(
                        err?.takeIf { it.isNotBlank() } ?: "Verification failed. Please try again."
                    )
                }
            }
            Unit
        }
    }
}
