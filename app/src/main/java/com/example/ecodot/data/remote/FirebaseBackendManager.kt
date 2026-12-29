package com.example.ecodot.data.remote

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.ecodot.R
import com.example.ecodot.data.backup.CloudBackupCodec
import com.example.ecodot.domain.model.AuthValidation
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
    /** Private real name stored strictly for account verification — never shown on Profile UI. */
    val displayName: String,
    val username: String = "",
    val needsUsernameSetup: Boolean = false,
    val isGoogleProvider: Boolean = false,
    val email: String,
    val photoUrl: String?,
    val isAnonymous: Boolean,
    val isEmailVerified: Boolean
)

data class CloudBackupSnapshot(
    val json: String,
    val updatedAtMs: Long
)

data class RemoteUserProfileFields(
    val username: String? = null,
    val usernameUpdatedAtMs: Long = 0L,
    val displayName: String? = null,
    val email: String? = null,
    val avatarUrl: String? = null,
    val countryCode: String? = null,
    val favoriteGenres: List<String> = emptyList(),
    val twoFactorEmailEnabled: Boolean? = null,
    val isGuest: Boolean = false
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
            "ERROR_WEAK_PASSWORD" -> "Password needs 10+ characters with uppercase, lowercase, and a special character."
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

        val baseMapped = user.toResult(fallbackName = googleToken.displayName)
        val existing = fetchUserProfileFields(user)
        val hasExistingUsername = existing?.username?.let { AuthValidation.isValidUsername(it) } == true
        val resolvedUsername = if (hasExistingUsername) {
            AuthValidation.normalizeUsername(existing!!.username!!)
        } else {
            AuthValidation.generateDefaultUsername(user.uid)
        }
        val mapped = baseMapped.copy(
            username = resolvedUsername,
            needsUsernameSetup = !hasExistingUsername,
            isGoogleProvider = AuthValidation.isGoogleProviderOnly(
                isAnonymous = user.isAnonymous,
                providerIds = user.providerData.map { it.providerId }
            )
        )
        upsertUserProfile(
            user = user,
            displayName = existing?.displayName?.takeIf { it.isNotBlank() } ?: mapped.displayName,
            username = resolvedUsername,
            email = mapped.email.ifBlank { null },
            avatarUrl = mapped.photoUrl,
            countryCode = countryCode,
            favoriteGenres = favoriteGenres,
            isGuest = false,
            twoFactorEmailEnabled = existing?.twoFactorEmailEnabled ?: true
        )
        // Provision hidden, immutable admin-only unique key STRICTLY for Google Sign-In accounts.
        ensureGoogleAdminAccountKey(user)
        SocialBackendManager.claimPublicProfile(
            username = resolvedUsername,
            avatarUrl = mapped.photoUrl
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
            username = null,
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
        username: String,
        countryCode: String,
        favoriteGenres: List<String>,
        twoFactorEmailEnabled: Boolean
    ): Result<FirebaseAuthResult> = runCatching {
        val normalizedUsername = AuthValidation.normalizeUsername(username)
        require(AuthValidation.isValidUsername(normalizedUsername)) {
            "Username: 3–24 letters, numbers & '_' (no symbols or trailing '_')."
        }
        require(AuthValidation.isStrongPassword(password)) {
            "Password needs 10+ characters with uppercase, lowercase, and a special character."
        }
        val authRes = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = authRes.user ?: throw IllegalStateException("Account creation failed.")
        val cleanName = AuthValidation.sanitizeDisplayName(displayName)
            .ifBlank { email.substringBefore('@').take(40) }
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
        val mapped = user.toResult(fallbackName = cleanName).copy(
            username = normalizedUsername,
            needsUsernameSetup = false,
            isGoogleProvider = false
        )
        upsertUserProfile(
            user = user,
            displayName = cleanName,
            username = normalizedUsername,
            email = mapped.email.ifBlank { email.trim() },
            avatarUrl = mapped.photoUrl,
            countryCode = countryCode,
            favoriteGenres = favoriteGenres,
            isGuest = false,
            twoFactorEmailEnabled = twoFactorEmailEnabled
        )
        SocialBackendManager.claimPublicProfile(
            username = normalizedUsername,
            avatarUrl = mapped.photoUrl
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
        val existing = fetchUserProfileFields(user)
        val hasExistingUsername = existing?.username?.let { AuthValidation.isValidUsername(it) } == true
        val resolvedUsername = if (hasExistingUsername) {
            AuthValidation.normalizeUsername(existing!!.username!!)
        } else {
            AuthValidation.generateDefaultUsername(user.uid)
        }
        val mapped = user.toResult(fallbackName = existing?.displayName).copy(
            username = resolvedUsername,
            needsUsernameSetup = !hasExistingUsername,
            isGoogleProvider = false
        )
        upsertUserProfile(
            user = user,
            displayName = existing?.displayName?.takeIf { it.isNotBlank() } ?: mapped.displayName,
            username = resolvedUsername,
            email = mapped.email.ifBlank { email.trim() },
            avatarUrl = mapped.photoUrl,
            countryCode = countryCode,
            favoriteGenres = favoriteGenres.ifEmpty { existing?.favoriteGenres.orEmpty() },
            isGuest = false,
            twoFactorEmailEnabled = existing?.twoFactorEmailEnabled ?: true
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
        if (user.isEmailVerified) {
            runCatching { user.getIdToken(true).await() }
        }
        user.isEmailVerified
    }.recoverCatching { throw toSafeAuthException(it) }

    suspend fun resendVerificationEmail(): Result<Unit> = runCatching {
        val user = auth.currentUser ?: throw IllegalStateException("Not signed in.")
        user.sendEmailVerification().await()
        Unit
    }.recoverCatching { throw toSafeAuthException(it) }

    suspend fun fetchUserProfileFields(userOverride: FirebaseUser? = null): RemoteUserProfileFields? =
        withContext(Dispatchers.IO) {
            runCatching {
                val user = userOverride ?: auth.currentUser ?: return@runCatching null
                val baseUrl = firestoreBaseUrl() ?: return@runCatching null
                val idToken = user.getIdToken(false).await().token ?: return@runCatching null
                val docUrl = "$baseUrl/users/${user.uid}"
                val req = Request.Builder()
                    .url(docUrl)
                    .header("Authorization", "Bearer $idToken")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val fields = JSONObject(resp.body?.string().orEmpty()).optJSONObject("fields")
                        ?: return@runCatching null
                    val genresArr = fields.optJSONObject("favoriteGenres")
                        ?.optJSONObject("arrayValue")
                        ?.optJSONArray("values")
                    val genres = buildList {
                        if (genresArr != null) {
                            for (i in 0 until genresArr.length()) {
                                val g = genresArr.optJSONObject(i)?.optString("stringValue")?.trim()
                                if (!g.isNullOrEmpty()) add(g)
                            }
                        }
                    }
                    val usernameTsIso = fields.optJSONObject("usernameUpdatedAt")?.optString("timestampValue").orEmpty()
                    val usernameUpdatedAtMs = if (usernameTsIso.isBlank()) 0L else {
                        runCatching { Instant.parse(usernameTsIso).toEpochMilli() }.getOrDefault(0L)
                    }
                    RemoteUserProfileFields(
                        username = fields.str("username"),
                        usernameUpdatedAtMs = usernameUpdatedAtMs,
                        displayName = fields.str("displayName"),
                        email = fields.str("email"),
                        avatarUrl = fields.str("avatarUrl"),
                        countryCode = fields.str("countryCode"),
                        favoriteGenres = genres,
                        twoFactorEmailEnabled = fields.optJSONObject("twoFactorEmailEnabled")
                            ?.takeIf { it.has("booleanValue") }
                            ?.optBoolean("booleanValue"),
                        isGuest = fields.optJSONObject("isGuest")
                            ?.optBoolean("booleanValue", false) ?: false
                    )
                }
            }.getOrNull()
        }

    suspend fun updateUserUsername(
        rawUsername: String,
        previousUsername: String? = null,
        avatarUrl: String? = null
    ): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
        runCatching {
            val user = auth.currentUser ?: throw IllegalStateException("Please sign in first.")
            if (user.isAnonymous) throw IllegalStateException("Guest accounts cannot set a username.")
            val normalized = AuthValidation.normalizeUsername(rawUsername)
            require(AuthValidation.isValidUsername(normalized)) {
                "Username must be 3–24 characters using letters, numbers, '.', '_' or '-'."
            }

            // Enforce 2-week cooldown before mutating username (first change from auto handle is allowed).
            val existing = fetchUserProfileFields(user)
            val prevName = previousUsername?.takeIf { it.isNotBlank() } ?: existing?.username
            val changed = !normalized.equals(prevName?.let { AuthValidation.normalizeUsername(it) }, ignoreCase = true)
            if (changed && existing != null) {
                val remDays = AuthValidation.usernameCooldownRemainingDays(
                    lastChangedAtMs = existing.usernameUpdatedAtMs,
                    currentUsername = existing.username.orEmpty()
                )
                if (remDays > 0) {
                    throw IllegalStateException("You can change your username again in $remDays ${if (remDays == 1) "day" else "days"} (once every 14 days).")
                }
            }

            // Reserve global unique handle in zero-PII publicProfiles directory first.
            SocialBackendManager.claimPublicProfile(
                username = normalized,
                avatarUrl = avatarUrl ?: user.photoUrl?.toString(),
                previousUsername = prevName
            ).getOrThrow()

            val baseUrl = firestoreBaseUrl() ?: throw IllegalStateException("Cloud service unavailable.")
            val idToken = user.getIdToken(false).await().token ?: throw IllegalStateException("Session expired.")
            val nowMs = System.currentTimeMillis()
            val safeIso = Instant.ofEpochMilli(nowMs - 5_000L).toString()
            val docUrl = "$baseUrl/users/${user.uid}?updateMask.fieldPaths=username&updateMask.fieldPaths=usernameUpdatedAt&updateMask.fieldPaths=lastSeenAt"
            val fields = JSONObject()
                .put("username", jsonString(normalized))
                .put("usernameUpdatedAt", jsonTimestamp(safeIso))
                .put("lastSeenAt", jsonTimestamp(safeIso))
            val req = Request.Builder()
                .url(docUrl)
                .header("Authorization", "Bearer $idToken")
                .patch(JSONObject().put("fields", fields).toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 403) {
                    throw IllegalStateException("Username can only be changed once every 14 days.")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Could not save username right now.")
                }
            }
            normalized to nowMs
        }
    }

    suspend fun syncProfileSettings(
        countryCode: String? = null,
        favoriteGenres: List<String>? = null,
        twoFactorEmailEnabled: Boolean? = null
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val user = auth.currentUser ?: return@runCatching
            if (user.isAnonymous) return@runCatching
            val baseUrl = firestoreBaseUrl() ?: return@runCatching
            val idToken = user.getIdToken(false).await().token ?: return@runCatching
            val fields = JSONObject().put("lastSeenAt", jsonTimestamp(Instant.now().toString()))
            val masks = mutableListOf("lastSeenAt")
            if (countryCode != null) {
                val safeCountry = countryCode.uppercase().filter { it in 'A'..'Z' }.take(3).let {
                    if (it.length in 2..3) it else "ZZ"
                }
                fields.put("countryCode", jsonString(safeCountry))
                masks += "countryCode"
            }
            if (favoriteGenres != null) {
                val safeGenres = favoriteGenres
                    .map { it.trim().take(40) }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(20)
                fields.put("favoriteGenres", jsonStringArray(safeGenres))
                masks += "favoriteGenres"
            }
            if (twoFactorEmailEnabled != null) {
                fields.put("twoFactorEmailEnabled", jsonBool(twoFactorEmailEnabled))
                masks += "twoFactorEmailEnabled"
            }
            val maskQuery = masks.joinToString("&") { "updateMask.fieldPaths=$it" }
            val req = Request.Builder()
                .url("$baseUrl/users/${user.uid}?$maskQuery")
                .header("Authorization", "Bearer $idToken")
                .patch(JSONObject().put("fields", fields).toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) Log.w(TAG, "Profile settings sync HTTP ${resp.code}")
            }
        }
    }

    /**
     * Atomically creates a hidden unique key document in `adminAccountKeys/{uid}` ONLY for
     * verified Google Sign-In accounts (never Guests or password-only accounts).
     * Never reads, caches, returns, or logs the generated key.
     */
    private suspend fun ensureGoogleAdminAccountKey(user: FirebaseUser) = withContext(Dispatchers.IO) {
        val providerIds = user.providerData.map { it.providerId }
        if (!AuthValidation.isGoogleProviderOnly(user.isAnonymous, providerIds)) return@withContext
        runCatching {
            val baseUrl = firestoreBaseUrl() ?: return@runCatching
            val idToken = user.getIdToken(false).await().token ?: return@runCatching
            val key = AuthValidation.generateGoogleAccountKey()
            val createUrl = "$baseUrl/adminAccountKeys?documentId=${user.uid}"
            val fields = JSONObject()
                .put("accountKey", jsonString(key))
                .put("provider", jsonString("google.com"))
                .put("version", JSONObject().put("integerValue", "1"))
                .put("createdAt", jsonTimestamp(recentTimestampIso()))
            val req = Request.Builder()
                .url(createUrl)
                .header("Authorization", "Bearer $idToken")
                .post(JSONObject().put("fields", fields).toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                // 409 ALREADY_EXISTS / 403 (immutable doc already exists) are expected on repeat logins.
                if (!resp.isSuccessful && resp.code != 409 && resp.code != 403) {
                    Log.w(TAG, "Admin key create status HTTP ${resp.code}")
                }
            }
        }.onFailure {
            Log.w(TAG, "Admin key create skipped (${it.javaClass.simpleName})")
        }
    }

    private suspend fun upsertUserProfile(
        user: FirebaseUser,
        displayName: String,
        username: String?,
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
                val safeUsername = username
                    ?.let { AuthValidation.normalizeUsername(it) }
                    ?.takeIf { AuthValidation.isValidUsername(it) }
                val nowIso = recentTimestampIso()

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
                    if (safeUsername != null) put("username", jsonString(safeUsername))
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
                        if (safeUsername != null) add("username")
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

    suspend fun uploadCloudBackup(backupJson: String, schemaVersion: Int = 2): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val user = auth.currentUser ?: throw IllegalStateException("Sign in first.")
            if (user.isAnonymous) throw IllegalStateException("Guest accounts cannot use cloud backup.")
            val idToken = user.getIdToken(false).await().token ?: throw IllegalStateException("Missing auth token.")
            val baseUrl = firestoreBaseUrl() ?: throw IllegalStateException("Cloud service unavailable.")
            val nowMs = System.currentTimeMillis()
            val safeIso = Instant.ofEpochMilli(nowMs - 5_000L).toString()
            val payload = CloudBackupCodec.encodeToCloudSlots(backupJson, nowMs)

            // Write chunks first so `backups/latest` acts as an atomic commit manifest.
            payload.chunks.forEachIndexed { idx, chunkStr ->
                val chunkUrl = "$baseUrl/users/${user.uid}/backups/chunk_$idx"
                val chunkFields = JSONObject()
                    .put("schemaVersion", JSONObject().put("integerValue", schemaVersion.toString()))
                    .put("backupJson", jsonString(chunkStr))
                    .put("updatedAt", jsonTimestamp(safeIso))
                val chunkReq = Request.Builder()
                    .url(chunkUrl)
                    .header("Authorization", "Bearer $idToken")
                    .patch(JSONObject().put("fields", chunkFields).toString().toRequestBody(JSON_MEDIA))
                    .build()
                httpClient.newCall(chunkReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Cloud backup failed (HTTP ${resp.code}).")
                    }
                }
            }

            val latestUrl = "$baseUrl/users/${user.uid}/backups/latest"
            val fields = JSONObject()
                .put("schemaVersion", JSONObject().put("integerValue", schemaVersion.toString()))
                .put("backupJson", jsonString(payload.latestValue))
                .put("updatedAt", jsonTimestamp(safeIso))
            val req = Request.Builder()
                .url(latestUrl)
                .header("Authorization", "Bearer $idToken")
                .patch(JSONObject().put("fields", fields).toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Cloud backup failed (HTTP ${resp.code}).")
            }
            nowMs
        }
    }

    suspend fun downloadCloudBackup(): Result<CloudBackupSnapshot?> = withContext(Dispatchers.IO) {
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
            val (latestValue, updatedAtMs) = httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@runCatching null
                if (!resp.isSuccessful) throw IllegalStateException("Restore failed. Please try again.")
                val json = JSONObject(resp.body?.string().orEmpty())
                val fields = json.optJSONObject("fields") ?: return@runCatching null
                val raw = fields.str("backupJson") ?: return@runCatching null
                val tsIso = fields.optJSONObject("updatedAt")?.optString("timestampValue").orEmpty()
                val tsMs = runCatching { Instant.parse(tsIso).toEpochMilli() }.getOrDefault(0L)
                raw to tsMs
            }

            val manifest = CloudBackupCodec.parseManifest(latestValue)
            val chunks = if (manifest != null) {
                buildList(manifest.chunkCount) {
                    for (idx in 0 until manifest.chunkCount) {
                        val chunkReq = Request.Builder()
                            .url("$baseUrl/users/${user.uid}/backups/chunk_$idx")
                            .header("Authorization", "Bearer $idToken")
                            .get()
                            .build()
                        val chunkStr = httpClient.newCall(chunkReq).execute().use { resp ->
                            if (!resp.isSuccessful) throw IllegalStateException("Restore incomplete. Please try again.")
                            JSONObject(resp.body?.string().orEmpty())
                                .optJSONObject("fields")
                                ?.str("backupJson")
                                ?: throw IllegalStateException("Backup chunk missing.")
                        }
                        add(chunkStr)
                    }
                }
            } else {
                emptyList()
            }

            val decoded = CloudBackupCodec.decodePayload(latestValue, chunks)
                ?: throw IllegalStateException("Cloud backup could not be decoded.")
            CloudBackupSnapshot(
                json = decoded,
                updatedAtMs = if (updatedAtMs > 0L) updatedAtMs else manifest?.updatedAtMs ?: 0L
            )
        }
    }

    fun signOut() {
        runCatching { auth.signOut() }
    }

    private fun jsonString(value: String) = JSONObject().put("stringValue", value)
    private fun jsonBool(value: Boolean) = JSONObject().put("booleanValue", value)
    private fun jsonNull() = JSONObject().put("nullValue", JSONObject.NULL)
    private fun jsonTimestamp(iso: String) = JSONObject().put("timestampValue", iso)
    private fun recentTimestampIso(): String = Instant.now().minusSeconds(5).toString()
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
