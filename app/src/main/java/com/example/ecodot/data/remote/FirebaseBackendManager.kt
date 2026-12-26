package com.example.ecodot.data.remote

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.ecodot.R
import com.example.ecodot.domain.model.DynamicFeedEvent
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.TimeUnit

data class FirebaseAuthResult(
    val uid: String,
    val displayName: String,
    val email: String,
    val photoUrl: String?,
    val isAnonymous: Boolean,
    val isEmailVerified: Boolean
)

/**
 * Live Firebase Auth + Cloud Functions + Credential Manager Google Sign-In bridge, paired with
 * Google's official **Cloud Firestore REST API v1** (authenticated with the user's real Firebase ID
 * token so all `firestore.rules` policies are enforced identically server-side, while avoiding the
 * `NewPipeExtractor` protobuf-javalite 4.35.1 vs Firestore `protolite-well-known-types` 18.0.1 crash).
 */
object FirebaseBackendManager {
    private const val TAG = "FirebaseBackend"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun isConfigured(context: Context): Boolean =
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val functions: FirebaseFunctions get() = FirebaseFunctions.getInstance()

    private fun projectId(): String? =
        runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun firestoreBaseUrl(): String? {
        val pid = projectId() ?: return null
        return "https://firestore.googleapis.com/v1/projects/$pid/databases/(default)/documents"
    }

    private fun toSafeAuthException(err: Throwable): IllegalStateException {
        val msg = when (val code = (err as? FirebaseAuthException)?.errorCode) {
            "ERROR_INVALID_EMAIL" -> "Please enter a valid email address."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "Unable to create account with this email. Try signing in or resetting your password."
            "ERROR_WEAK_PASSWORD" -> "Choose a stronger password (at least 8 characters with letters and numbers)."
            "ERROR_WRONG_PASSWORD",
            "ERROR_USER_NOT_FOUND",
            "ERROR_INVALID_CREDENTIAL" -> "Incorrect email or password."
            "ERROR_USER_DISABLED" -> "This account is currently disabled."
            "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Please wait a moment and try again."
            "ERROR_NETWORK_REQUEST_FAILED" -> "Network error. Check your connection and try again."
            else -> if (err.message?.contains("cancelled", ignoreCase = true) == true) {
                "Sign-in cancelled."
            } else {
                Log.w(TAG, "Auth error code=${code ?: err.javaClass.simpleName}")
                "Authentication failed. Please try again."
            }
        }
        return IllegalStateException(msg)
    }

    val currentUser: FirebaseUser?
        get() = runCatching { auth.currentUser }.getOrNull()

    suspend fun signInWithGoogle(
        activityContext: Context,
        countryCode: String,
        favoriteGenres: List<String>
    ): Result<FirebaseAuthResult> = runCatching {
        val webClientId = activityContext.getString(R.string.default_web_client_id)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val credentialManager = CredentialManager.create(activityContext)
        val result = try {
            credentialManager.getCredential(context = activityContext, request = request)
        } catch (e: GetCredentialCancellationException) {
            throw IllegalStateException("Google sign-in cancelled.", e)
        }

        val credential = result.credential
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw IllegalStateException("Unsupported credential type returned by device.")
        }

        val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCred = GoogleAuthProvider.getCredential(googleToken.idToken, null)
        val authRes = auth.signInWithCredential(firebaseCred).await()
        val user = authRes.user ?: throw IllegalStateException("Firebase returned empty user.")

        val mapped = user.toResult(fallbackName = googleToken.displayName)
        upsertUserProfile(
            user = user,
            displayName = mapped.displayName,
            email = mapped.email.ifBlank { null },
            avatarUrl = mapped.photoUrl,
            countryCode = countryCode,
            favoriteGenres = favoriteGenres,
            isGuest = false,
            twoFactorEmailEnabled = true
        )
        mapped
    }.recoverCatching { throw toSafeAuthException(it) }

    suspend fun signInAnonymouslyAsGuest(
        countryCode: String,
        favoriteGenres: List<String>
    ): Result<FirebaseAuthResult> = runCatching {
        val user = auth.currentUser?.takeIf { it.isAnonymous }
            ?: auth.signInAnonymously().await().user
            ?: throw IllegalStateException("Anonymous sign-in returned null user.")
        val mapped = user.toResult(fallbackName = "Guest Listener")
        upsertUserProfile(
            user = user,
            displayName = mapped.displayName.ifBlank { "Guest Listener" },
            email = null,
            avatarUrl = null,
            countryCode = countryCode,
            favoriteGenres = favoriteGenres,
            isGuest = true,
            twoFactorEmailEnabled = false
        )
        mapped
    }.recoverCatching { throw toSafeAuthException(it) }

    suspend fun signUpWithEmail(
        email: String,
        password: String,
        displayName: String,
        countryCode: String,
        favoriteGenres: List<String>,
        twoFactorEmailEnabled: Boolean
    ): Result<FirebaseAuthResult> = runCatching {
        val authRes = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = authRes.user ?: throw IllegalStateException("Account creation failed.")
        val cleanName = displayName.trim().take(40).ifBlank { email.substringBefore('@').take(40) }
        runCatching {
            user.updateProfile(
                UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()
            ).await()
        }
        val emailSendErr = runCatching { user.sendEmailVerification().await() }.exceptionOrNull()
        if (emailSendErr != null) {
            val code = (emailSendErr as? FirebaseAuthException)?.errorCode
            Log.w(TAG, "Verification email code=${code ?: emailSendErr.javaClass.simpleName}")
        }
        val mapped = user.toResult(fallbackName = cleanName)
        upsertUserProfile(
            user = user,
            displayName = cleanName,
            email = mapped.email.ifBlank { email.trim() },
            avatarUrl = mapped.photoUrl,
            countryCode = countryCode,
            favoriteGenres = favoriteGenres,
            isGuest = false,
            twoFactorEmailEnabled = twoFactorEmailEnabled
        )
        mapped
    }.recoverCatching { throw toSafeAuthException(it) }

    suspend fun signInWithEmail(
        email: String,
        password: String,
        countryCode: String,
        favoriteGenres: List<String>
    ): Result<FirebaseAuthResult> = runCatching {
        val authRes = auth.signInWithEmailAndPassword(email.trim(), password).await()
        val user = authRes.user ?: throw IllegalStateException("Sign-in failed.")
        val mapped = user.toResult(fallbackName = null)
        upsertUserProfile(
            user = user,
            displayName = mapped.displayName,
            email = mapped.email.ifBlank { email.trim() },
            avatarUrl = mapped.photoUrl,
            countryCode = countryCode,
            favoriteGenres = favoriteGenres,
            isGuest = false,
            twoFactorEmailEnabled = true
        )
        mapped
    }.recoverCatching { throw toSafeAuthException(it) }

    /**
     * Sends a password reset link with anti-enumeration behavior:
     * never reveals whether an email address has an account.
     */
    suspend fun sendPasswordResetEmail(email: String): Result<String> = runCatching {
        val trimmed = email.trim()
        require(trimmed.contains('@') && trimmed.length in 3..120) { "Enter a valid email address." }
        try {
            auth.sendPasswordResetEmail(trimmed).await()
        } catch (e: FirebaseAuthException) {
            when (e.errorCode) {
                "ERROR_TOO_MANY_REQUESTS" ->
                    throw IllegalStateException("Too many reset requests. Wait a minute and try again.")
                "ERROR_NETWORK_REQUEST_FAILED" ->
                    throw IllegalStateException("Network error. Check your connection and try again.")
                "ERROR_INVALID_EMAIL" ->
                    throw IllegalStateException("Please enter a valid email address.")
                else -> Unit // Anti-enumeration: never reveal whether an account exists
            }
        } catch (e: Exception) {
            Log.w(TAG, "Password reset skipped (${e.javaClass.simpleName})")
            throw IllegalStateException("Couldn't reach the server. Check your connection and try again.")
        }
        "If an account exists for that email, a reset link has been sent. Check Inbox and Spam."
    }

    suspend fun fetchCurrentIdToken(forceRefresh: Boolean = false): String? =
        runCatching { auth.currentUser?.getIdToken(forceRefresh)?.await()?.token }.getOrNull()

    suspend fun reloadAndIsEmailVerified(): Result<Boolean> = runCatching {
        val user = auth.currentUser ?: throw IllegalStateException("Please sign in first.")
        user.reload().await()
        user.isEmailVerified
    }.recoverCatching { throw toSafeAuthException(it) }

    suspend fun resendVerificationEmail(): Result<Unit> = runCatching {
        val user = auth.currentUser ?: throw IllegalStateException("Not signed in.")
        user.sendEmailVerification().await()
        Unit
    }.recoverCatching { throw toSafeAuthException(it) }

    private suspend fun upsertUserProfile(
        user: FirebaseUser,
        displayName: String,
        email: String?,
        avatarUrl: String?,
        countryCode: String,
        favoriteGenres: List<String>,
        isGuest: Boolean,
        twoFactorEmailEnabled: Boolean
    ) {
        withContext(Dispatchers.IO) {
            runCatching {
                val baseUrl = firestoreBaseUrl() ?: return@runCatching
                val idToken = user.getIdToken(false).await().token ?: return@runCatching
                val docUrl = "$baseUrl/users/${user.uid}"
                val safeCountry = countryCode.uppercase().filter { it in 'A'..'Z' }.take(3).let {
                    if (it.length in 2..3) it else "ZZ"
                }
                val safeGenres = favoriteGenres
                    .map { it.trim().take(40) }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(20)
                val safeAvatar = avatarUrl?.takeIf { it.startsWith("https://") && it.length in 9..500 }
                val safeEmail = email?.trim()?.takeIf { it.contains('@') && it.length in 3..120 }
                val safeName = displayName.trim().take(40).ifBlank { "EcoDot Listener" }
                val nowIso = Instant.now().toString()

                val getReq = Request.Builder()
                    .url(docUrl)
                    .header("Authorization", "Bearer $idToken")
                    .get()
                    .build()
                val existingJson = httpClient.newCall(getReq).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                }

                val fields = JSONObject().apply {
                    put("displayName", jsonString(safeName))
                    put("countryCode", jsonString(safeCountry))
                    put("favoriteGenres", jsonStringArray(safeGenres))
                    put("twoFactorEmailEnabled", jsonBool(twoFactorEmailEnabled))
                    put("lastSeenAt", jsonTimestamp(nowIso))
                    if (existingJson == null) {
                        put("email", if (safeEmail != null) jsonString(safeEmail) else jsonNull())
                        put("avatarUrl", if (safeAvatar != null) jsonString(safeAvatar) else jsonNull())
                        put("role", jsonString("user"))
                        put("isGuest", jsonBool(isGuest))
                        put("privacyConsentAt", jsonTimestamp(nowIso))
                        put("createdAt", jsonTimestamp(nowIso))
                    } else {
                        if (safeEmail != null) put("email", jsonString(safeEmail))
                        if (safeAvatar != null) put("avatarUrl", jsonString(safeAvatar))
                        val prevIsGuest = JSONObject(existingJson)
                            .optJSONObject("fields")
                            ?.optJSONObject("isGuest")
                            ?.optBoolean("booleanValue", false) ?: false
                        if (!isGuest && prevIsGuest) put("isGuest", jsonBool(false))
                    }
                }

                val targetUrl = if (existingJson == null) {
                    docUrl
                } else {
                    val maskParams = buildList {
                        add("displayName")
                        add("countryCode")
                        add("favoriteGenres")
                        add("twoFactorEmailEnabled")
                        add("lastSeenAt")
                        if (safeEmail != null) add("email")
                        if (safeAvatar != null) add("avatarUrl")
                        if (!isGuest) add("isGuest")
                    }.joinToString("&") { "updateMask.fieldPaths=$it" }
                    "$docUrl?$maskParams"
                }

                val body = JSONObject().put("fields", fields).toString().toRequestBody(JSON_MEDIA)
                val patchReq = Request.Builder()
                    .url(targetUrl)
                    .header("Authorization", "Bearer $idToken")
                    .patch(body)
                    .build()
                httpClient.newCall(patchReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "Profile sync HTTP ${resp.code}")
                    }
                }
            }.onFailure {
                Log.w(TAG, "Profile sync skipped (${it.javaClass.simpleName})")
            }
        }
    }

    suspend fun fetchActiveFestivalEvents(): List<DynamicFeedEvent> = withContext(Dispatchers.IO) {
        runCatching {
            val user = auth.currentUser ?: return@runCatching emptyList()
            val idToken = user.getIdToken(false).await().token ?: return@runCatching emptyList()
            val today = LocalDate.now().toString()
            val queryBody = JSONObject().put(
                "structuredQuery",
                JSONObject()
                    .put("from", JSONArray().put(JSONObject().put("collectionId", "festivalEvents")))
                    .put(
                        "where",
                        JSONObject().put(
                            "fieldFilter",
                            JSONObject()
                                .put("field", JSONObject().put("fieldPath", "active"))
                                .put("op", "EQUAL")
                                .put("value", JSONObject().put("booleanValue", true))
                        )
                    )
            )
            val baseUrl = firestoreBaseUrl() ?: return@runCatching emptyList()
            val req = Request.Builder()
                .url("$baseUrl:runQuery")
                .header("Authorization", "Bearer $idToken")
                .post(queryBody.toString().toRequestBody(JSON_MEDIA))
                .build()

            val raw = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                resp.body?.string().orEmpty()
            }
            val arr = JSONArray(raw)
            val out = mutableListOf<DynamicFeedEvent>()
            for (i in 0 until arr.length()) {
                val doc = arr.optJSONObject(i)?.optJSONObject("document") ?: continue
                val fields = doc.optJSONObject("fields") ?: continue
                val start = fields.str("startDate") ?: continue
                val end = fields.str("endDate") ?: continue
                if (today < start || today > end) continue
                val title = fields.str("title") ?: continue
                val docId = doc.optString("name").substringAfterLast('/')
                val rawAccent = fields.str("accentHex").orEmpty().removePrefix("#")
                val parsedAccent = when (rawAccent.length) {
                    6 -> ("FF$rawAccent").toLongOrNull(16) ?: 0xFFFFFFFFL
                    8 -> rawAccent.toLongOrNull(16) ?: 0xFFFFFFFFL
                    else -> 0xFFFFFFFFL
                }
                val codesArr = fields.optJSONObject("countryCodes")
                    ?.optJSONObject("arrayValue")
                    ?.optJSONArray("values")
                val codes = buildSet {
                    if (codesArr != null) {
                        for (j in 0 until codesArr.length()) {
                            val c = codesArr.optJSONObject(j)?.optString("stringValue")?.uppercase()?.trim()
                            if (!c.isNullOrEmpty()) add(c)
                        }
                    }
                }
                out += DynamicFeedEvent(
                    id = docId,
                    title = title,
                    subtitle = fields.str("subtitle").orEmpty(),
                    badge = fields.str("badge") ?: "Live Event",
                    searchQuery = fields.str("searchQuery") ?: title,
                    countryCodes = codes,
                    accentHex = parsedAccent,
                    isFestival = fields.optJSONObject("isFestival")?.optBoolean("booleanValue", true) ?: true
                )
            }
            out
        }.getOrElse {
            Log.w(TAG, "Remote events fetch skipped (${it.javaClass.simpleName})")
            emptyList()
        }
    }

    suspend fun requestNewDeviceEmailOtp(deviceToken: String, deviceLabel: String): Result<Unit> = runCatching {
        functions.getHttpsCallable("sendNewDeviceOtp")
            .call(mapOf("deviceToken" to deviceToken, "deviceLabel" to deviceLabel))
            .await()
        Unit
    }

    suspend fun verifyNewDeviceEmailOtp(code: String, deviceToken: String, deviceLabel: String): Result<Unit> = runCatching {
        functions.getHttpsCallable("verifyNewDeviceOtp")
            .call(mapOf("code" to code, "deviceToken" to deviceToken, "deviceLabel" to deviceLabel))
            .await()
        Unit
    }

    suspend fun uploadCloudBackup(backupJson: String, schemaVersion: Int = 1): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val user = auth.currentUser ?: throw IllegalStateException("Sign in first.")
            if (user.isAnonymous) throw IllegalStateException("Guest accounts cannot use cloud backup.")
            val idToken = user.getIdToken(false).await().token ?: throw IllegalStateException("Missing auth token.")
            val baseUrl = firestoreBaseUrl() ?: throw IllegalStateException("Cloud service unavailable.")
            val docUrl = "$baseUrl/users/${user.uid}/backups/latest"
            val fields = JSONObject()
                .put("schemaVersion", JSONObject().put("integerValue", schemaVersion.toString()))
                .put("backupJson", jsonString(backupJson.take(490_000)))
                .put("updatedAt", jsonTimestamp(Instant.now().toString()))
            val req = Request.Builder()
                .url(docUrl)
                .header("Authorization", "Bearer $idToken")
                .patch(JSONObject().put("fields", fields).toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Backup failed. Please try again.")
            }
            Unit
        }
    }

    suspend fun downloadCloudBackup(): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val user = auth.currentUser ?: throw IllegalStateException("Sign in first.")
            if (user.isAnonymous) throw IllegalStateException("Guest accounts cannot use cloud backup.")
            val idToken = user.getIdToken(false).await().token ?: throw IllegalStateException("Session expired. Sign in again.")
            val baseUrl = firestoreBaseUrl() ?: throw IllegalStateException("Cloud service unavailable.")
            val docUrl = "$baseUrl/users/${user.uid}/backups/latest"
            val req = Request.Builder()
                .url(docUrl)
                .header("Authorization", "Bearer $idToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@runCatching null
                if (!resp.isSuccessful) throw IllegalStateException("Restore failed. Please try again.")
                val json = JSONObject(resp.body?.string().orEmpty())
                json.optJSONObject("fields")?.str("backupJson")
            }
        }
    }

    fun signOut() {
        runCatching { auth.signOut() }
    }

    private fun jsonString(value: String) = JSONObject().put("stringValue", value)
    private fun jsonBool(value: Boolean) = JSONObject().put("booleanValue", value)
    private fun jsonNull() = JSONObject().put("nullValue", JSONObject.NULL)
    private fun jsonTimestamp(iso: String) = JSONObject().put("timestampValue", iso)
    private fun jsonStringArray(items: List<String>) = JSONObject().put(
        "arrayValue",
        JSONObject().put("values", JSONArray().apply { items.forEach { put(jsonString(it)) } })
    )

    private fun JSONObject.str(key: String): String? =
        optJSONObject(key)?.takeIf { it.has("stringValue") }?.optString("stringValue")

    private fun FirebaseUser.toResult(fallbackName: String?): FirebaseAuthResult =
        FirebaseAuthResult(
            uid = uid,
            displayName = displayName?.takeIf { it.isNotBlank() }
                ?: fallbackName?.takeIf { it.isNotBlank() }
                ?: email?.substringBefore('@')?.replaceFirstChar { it.uppercase() }
                ?: "EcoDot Listener",
            email = email.orEmpty(),
            photoUrl = photoUrl?.toString(),
            isAnonymous = isAnonymous,
            isEmailVerified = isEmailVerified
        )
}
