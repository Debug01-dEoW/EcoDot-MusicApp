package com.example.ecodot.data.remote

import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Handles FCM device token registration in Firestore (`users/{uid}/fcmTokens/{tokenHash}`)
 * and triggers verified server-side push sends via EcoDot's Cloudflare Worker (`POST /v1/push/notify`).
 */
object PushNotificationClient {
    private const val TAG = "EcoDotPush"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private fun projectId(): String? =
        runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun firestoreBaseUrl(): String? {
        val pid = projectId() ?: return null
        return "https://firestore.googleapis.com/v1/projects/$pid/databases/(default)/documents"
    }

    private fun tokenDocId(fcmToken: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(fcmToken.toByteArray(Charsets.UTF_8))
        return digest.take(16).joinToString("") { "%02x".format(it) } // 32 lowercase hex chars
    }

    suspend fun syncCurrentTokenToCloud() = withContext(Dispatchers.IO) {
        val user = FirebaseAuth.getInstance().currentUser ?: return@withContext
        if (user.isAnonymous) return@withContext
        val fcmToken = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
        if (!fcmToken.isNullOrBlank()) {
            saveFcmToken(fcmToken)
        }
    }

    suspend fun saveFcmToken(fcmToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = fcmToken.trim()
            if (cleaned.length !in 20..4096 || cleaned.any(Char::isWhitespace)) return@runCatching
            val user = FirebaseAuth.getInstance().currentUser ?: return@runCatching
            if (user.isAnonymous) return@runCatching
            val idToken = user.getIdToken(false).await().token ?: return@runCatching
            val pid = projectId() ?: return@runCatching
            val root = firestoreBaseUrl() ?: return@runCatching
            val docId = tokenDocId(cleaned)

            val payload = SocialBackendManager.buildCommitUpdatePayload(
                projectId = pid,
                documentPath = "users/${user.uid}/fcmTokens/$docId",
                fields = JSONObject()
                    .put("token", JSONObject().put("stringValue", cleaned))
                    .put("platform", JSONObject().put("stringValue", "android")),
                updateMaskFieldPaths = listOf("token", "platform"),
                serverTimeFields = listOf("updatedAt"),
                requireExists = false
            )
            val req = Request.Builder()
                .url("$root:commit")
                .header("Authorization", "Bearer $idToken")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "saveFcmToken HTTP ${resp.code}")
                }
            }
            Unit
        }
    }

    suspend fun deleteCurrentTokenFromCloud() = withContext(Dispatchers.IO) {
        runCatching {
            val user = FirebaseAuth.getInstance().currentUser ?: return@runCatching
            if (user.isAnonymous) return@runCatching
            val fcmToken = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
                ?: return@runCatching
            val idToken = user.getIdToken(false).await().token ?: return@runCatching
            val root = firestoreBaseUrl() ?: return@runCatching
            val docId = tokenDocId(fcmToken.trim())
            val req = Request.Builder()
                .url("$root/users/${user.uid}/fcmTokens/$docId")
                .header("Authorization", "Bearer $idToken")
                .delete()
                .build()
            httpClient.newCall(req).execute().close()
        }
    }

    suspend fun sendSocialPush(
        kind: String,
        targetUid: String,
        senderUsername: String,
        roomCode: String = "",
        trackTitle: String = "",
        vibeText: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        if (!SecurityWorkerClient.isConfigured) return@withContext false
        val user = FirebaseAuth.getInstance().currentUser ?: return@withContext false
        if (user.isAnonymous) return@withContext false
        val idToken = runCatching { user.getIdToken(false).await().token }.getOrNull()
            ?: return@withContext false

        runCatching {
            val body = JSONObject()
                .put("kind", kind)
                .put("targetUid", targetUid)
                .put("senderUsername", senderUsername.removePrefix("@"))
                .apply {
                    if (roomCode.isNotBlank()) put("roomCode", roomCode)
                    if (trackTitle.isNotBlank()) put("trackTitle", trackTitle.take(80))
                    if (vibeText.isNotBlank()) put("vibeText", vibeText.take(120))
                }
            val url = "${SecurityWorkerClient.WORKER_BASE_URL.trim().trimEnd('/')}/v1/push/notify"
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $idToken")
                .post(body.toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 503) {
                    Log.w(TAG, "sendSocialPush($kind) HTTP ${resp.code}")
                }
                resp.isSuccessful
            }
        }.getOrDefault(false)
    }
}
