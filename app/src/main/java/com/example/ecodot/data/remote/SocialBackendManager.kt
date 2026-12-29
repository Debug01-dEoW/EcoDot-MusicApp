package com.example.ecodot.data.remote

import android.util.Log
import com.example.ecodot.domain.model.AdvancedUserProfile
import com.example.ecodot.domain.model.AuthValidation
import com.example.ecodot.domain.model.FriendshipRecord
import com.example.ecodot.domain.model.FriendshipStatus
import com.example.ecodot.domain.model.JamQueueItem
import com.example.ecodot.domain.model.JamSessionState
import com.example.ecodot.domain.model.PublicUserProfile
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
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
import java.util.concurrent.TimeUnit

/**
 * REST v1 Firestore backend for:
 * - Private Advanced Profile (`users/{uid}/private/details`)
 * - Zero-PII global username directory (`publicProfiles/{usernameLower}`)
 * - Mutual friend invitations & friends (`friendships/{minUid_maxUid}`)
 * - Secure global Listen Together / Jam sessions (`jamSessions/{sessionCode}`)
 */
object SocialBackendManager {
    private const val TAG = "SocialBackend"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private fun projectId(): String? =
        runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun baseUrl(): String? {
        val pid = projectId() ?: return null
        return "https://firestore.googleapis.com/v1/projects/$pid/databases/(default)/documents"
    }

    private suspend fun requireAuth(): Pair<String, String> {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw IllegalStateException("Please sign in first.")
        if (user.isAnonymous) {
            throw IllegalStateException("Sign in with Google or email to use this feature.")
        }
        val token = user.getIdToken(false).await().token
            ?: throw IllegalStateException("Session expired. Sign in again.")
        return user.uid to token
    }

    /**
     * Requires a verified (non-anonymous, `email_verified == true`) account for sending
     * friend invitations, creating Jam rooms, or inviting friends into a Jam.
     */
    private suspend fun requireVerifiedAuth(): Pair<String, String> {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw IllegalStateException("Please sign in first.")
        if (user.isAnonymous) {
            throw IllegalStateException("Verify a Google or email account to invite friends or start a Jam.")
        }
        val wasVerified = user.isEmailVerified
        if (!wasVerified) {
            runCatching { user.reload().await() }
            if (!user.isEmailVerified) {
                throw IllegalStateException("Verify your email first to invite friends or start a Jam.")
            }
        }
        val token = user.getIdToken(!wasVerified).await().token
            ?: throw IllegalStateException("Session expired. Sign in again.")
        return user.uid to token
    }

    private fun sanitizeHttpsUrl(url: String?): String? =
        url?.trim()?.takeIf { it.startsWith("https://") && it.length in 9..500 && it.none(Char::isWhitespace) }

    private fun recentIso(): String = Instant.now().minusSeconds(5).toString()

    /**
     * Pure JSON builder for Firestore REST v1 `:commit` writes using server-side `REQUEST_TIME`
     * for timestamp fields so phone clock skew can never trigger `isRecent()` HTTP 403 rejections.
     */
    internal fun buildCommitUpdatePayload(
        projectId: String,
        documentPath: String,
        fields: JSONObject,
        updateMaskFieldPaths: List<String>,
        serverTimeFields: List<String> = listOf("updatedAt"),
        requireExists: Boolean = true
    ): JSONObject {
        val docName = "projects/$projectId/databases/(default)/documents/$documentPath"
        val writeObj = JSONObject()
            .put(
                "update",
                JSONObject()
                    .put("name", docName)
                    .put("fields", fields)
            )
            .put(
                "updateMask",
                JSONObject().put("fieldPaths", JSONArray(updateMaskFieldPaths))
            )
        if (serverTimeFields.isNotEmpty()) {
            val transforms = JSONArray()
            serverTimeFields.forEach { fp ->
                transforms.put(
                    JSONObject()
                        .put("fieldPath", fp)
                        .put("setToServerValue", "REQUEST_TIME")
                )
            }
            writeObj.put("updateTransforms", transforms)
        }
        if (requireExists) {
            writeObj.put("currentDocument", JSONObject().put("exists", true))
        }
        return JSONObject().put("writes", JSONArray().put(writeObj))
    }

    internal fun extractFirestoreErrorMessage(body: String?): String {
        if (body.isNullOrBlank()) return ""
        return runCatching {
            val trimmed = body.trimStart()
            val obj = if (trimmed.startsWith("[")) {
                JSONArray(trimmed).optJSONObject(0)?.optJSONObject("error")
            } else {
                val root = JSONObject(trimmed)
                if (root.has("error")) root.optJSONObject("error") else root
            }
            obj?.optString("message").orEmpty().take(160)
        }.getOrDefault("")
    }

    private suspend fun executeCommitUpdate(
        documentPath: String,
        fields: JSONObject,
        updateMaskFieldPaths: List<String>,
        serverTimeFields: List<String> = listOf("updatedAt"),
        requireExists: Boolean = true,
        requireVerified: Boolean = false
    ): Pair<Int, String> {
        val (_, token) = if (requireVerified) requireVerifiedAuth() else requireAuth()
        val pid = projectId() ?: throw IllegalStateException("Cloud unavailable.")
        val root = baseUrl() ?: throw IllegalStateException("Cloud unavailable.")
        val payload = buildCommitUpdatePayload(
            projectId = pid,
            documentPath = documentPath,
            fields = fields,
            updateMaskFieldPaths = updateMaskFieldPaths,
            serverTimeFields = serverTimeFields,
            requireExists = requireExists
        )
        val req = Request.Builder()
            .url("$root:commit")
            .header("Authorization", "Bearer $token")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            resp.code to resp.body?.string().orEmpty()
        }
    }

    // ── Private Advanced Profile (users/{uid}/private/details) ────────────────

    suspend fun fetchAdvancedProfile(): Result<AdvancedUserProfile?> = withContext(Dispatchers.IO) {
        runCatching {
            val (uid, token) = requireAuth()
            val url = "${baseUrl() ?: throw IllegalStateException("Cloud unavailable.")}/users/$uid/private/details"
            val req = Request.Builder().url(url).header("Authorization", "Bearer $token").get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@runCatching null
                if (!resp.isSuccessful) throw IllegalStateException("Could not load details right now.")
                val fields = JSONObject(resp.body?.string().orEmpty()).optJSONObject("fields")
                    ?: return@runCatching null
                AdvancedUserProfile(
                    firstName = fields.str("firstName").orEmpty(),
                    lastName = fields.str("lastName").orEmpty(),
                    country = fields.str("country").orEmpty(),
                    countryCode = fields.str("countryCode").orEmpty(),
                    city = fields.str("city").orEmpty(),
                    pincode = fields.str("pincode").orEmpty(),
                    updatedAtMs = fields.tsMs("updatedAt")
                )
            }
        }
    }

    suspend fun saveAdvancedProfile(profile: AdvancedUserProfile): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val (uid, token) = requireAuth()
            val safeFirst = profile.firstName.trim().take(50)
            val safeLast = profile.lastName.trim().take(50)
            val safeCountry = profile.country.trim().take(60)
            val safeCountryCode = profile.countryCode.trim().uppercase().filter { it in 'A'..'Z' }.take(3).let {
                if (it.length in 2..3) it else ""
            }
            val safeCity = profile.city.trim().take(60)
            val safePin = profile.pincode.trim().take(16)
            require(AuthValidation.isValidPincode(safePin)) {
                "Pincode may only include letters, numbers, spaces, or dashes."
            }
            val nowMs = System.currentTimeMillis()
            val fields = JSONObject()
                .put("firstName", jsonString(safeFirst))
                .put("lastName", jsonString(safeLast))
                .put("country", jsonString(safeCountry))
                .put("countryCode", jsonString(safeCountryCode))
                .put("city", jsonString(safeCity))
                .put("pincode", jsonString(safePin))
            val (code, errBody) = executeCommitUpdate(
                documentPath = "users/$uid/private/details",
                fields = fields,
                updateMaskFieldPaths = listOf("firstName", "lastName", "country", "countryCode", "city", "pincode"),
                serverTimeFields = listOf("updatedAt"),
                requireExists = false
            )
            if (code !in 200..299) {
                Log.w(TAG, "saveAdvancedProfile HTTP $code: ${extractFirestoreErrorMessage(errBody)}")
                throw IllegalStateException("Could not save advanced profile (HTTP $code).")
            }
            nowMs
        }
    }

    // ── Zero-PII Global Username Directory (publicProfiles/{usernameLower}) ──

    suspend fun claimPublicProfile(
        username: String,
        avatarUrl: String?,
        previousUsername: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (uid, token) = requireAuth()
            val root = baseUrl() ?: throw IllegalStateException("Cloud unavailable.")
            val normalized = AuthValidation.normalizeUsername(username)
            require(AuthValidation.isValidUsername(normalized)) {
                "Username: 3–24 letters, numbers & '_' (no symbols or trailing '_')."
            }
            val safeAvatar = avatarUrl?.takeIf { it.startsWith("https://") && it.length in 9..500 }

            val fields = JSONObject()
                .put("uid", jsonString(uid))
                .put("username", jsonString(normalized))
                .put("avatarUrl", if (safeAvatar != null) jsonString(safeAvatar) else jsonNull())
                .put("updatedAt", jsonTimestamp(recentIso()))
            val body = JSONObject().put("fields", fields).toString().toRequestBody(JSON_MEDIA)

            // Check if handle already belongs to someone else first.
            val checkReq = Request.Builder()
                .url("$root/publicProfiles/$normalized")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            val existingOwnerUid = httpClient.newCall(checkReq).execute().use { resp ->
                when (resp.code) {
                    404 -> null
                    in 200..299 -> JSONObject(resp.body?.string().orEmpty())
                        .optJSONObject("fields")?.str("uid")
                    else -> throw IllegalStateException("Could not verify username availability.")
                }
            }
            if (existingOwnerUid != null && existingOwnerUid != uid) {
                throw IllegalStateException("@$normalized is already taken. Try another username.")
            }

            val req = Request.Builder()
                .url("$root/publicProfiles/$normalized")
                .header("Authorization", "Bearer $token")
                .patch(body)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 403 || resp.code == 409) {
                        throw IllegalStateException("@$normalized is already taken. Try another username.")
                    }
                    throw IllegalStateException("Could not register username (HTTP ${resp.code}).")
                }
            }

            val prevNorm = previousUsername?.let { AuthValidation.normalizeUsername(it) }
            if (!prevNorm.isNullOrBlank() && prevNorm != normalized && AuthValidation.isValidUsername(prevNorm)) {
                runCatching {
                    val delReq = Request.Builder()
                        .url("$root/publicProfiles/$prevNorm")
                        .header("Authorization", "Bearer $token")
                        .delete()
                        .build()
                    httpClient.newCall(delReq).execute().close()
                }
            }
            Unit
        }
    }

    suspend fun updateMyPresence(
        username: String,
        avatarUrl: String?,
        isOnline: Boolean,
        topVibe: String,
        currentGenres: List<String>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (uid, token) = requireAuth()
            val root = baseUrl() ?: throw IllegalStateException("Cloud unavailable.")
            val normalized = AuthValidation.normalizeUsername(username)
            if (!AuthValidation.isValidUsername(normalized)) return@runCatching
            val safeAvatar = avatarUrl?.takeIf { it.startsWith("https://") && it.length in 9..500 }
            val safeVibe = topVibe.trim().take(40)
            val safeGenres = currentGenres.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct().take(5)
            val nowIso = recentIso()
            val masks = listOf(
                "uid", "username", "avatarUrl", "updatedAt",
                "isOnline", "lastActiveAt", "topVibe", "currentGenres"
            ).joinToString("&") { "updateMask.fieldPaths=$it" }
            val fields = JSONObject()
                .put("uid", jsonString(uid))
                .put("username", jsonString(normalized))
                .put("avatarUrl", if (safeAvatar != null) jsonString(safeAvatar) else jsonNull())
                .put("updatedAt", jsonTimestamp(nowIso))
                .put("isOnline", jsonBool(isOnline))
                .put("lastActiveAt", jsonTimestamp(nowIso))
                .put("topVibe", jsonString(safeVibe))
                .put("currentGenres", jsonStringArray(safeGenres))
            val req = Request.Builder()
                .url("$root/publicProfiles/$normalized?$masks")
                .header("Authorization", "Bearer $token")
                .patch(JSONObject().put("fields", fields).toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "updateMyPresence HTTP ${resp.code}")
                }
            }
            Unit
        }
    }

    suspend fun fetchPublicProfile(rawUsername: String): PublicUserProfile? = withContext(Dispatchers.IO) {
        runCatching {
            val (_, token) = requireAuth()
            val root = baseUrl() ?: return@runCatching null
            val normalized = AuthValidation.normalizeUsername(rawUsername)
            if (!AuthValidation.isValidUsername(normalized)) return@runCatching null
            val req = Request.Builder()
                .url("$root/publicProfiles/$normalized")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val fields = JSONObject(resp.body?.string().orEmpty()).optJSONObject("fields")
                    ?: return@runCatching null
                val uid = fields.str("uid") ?: return@runCatching null
                val uname = fields.str("username") ?: return@runCatching null
                PublicUserProfile(
                    uid = uid,
                    username = uname,
                    avatarUrl = fields.str("avatarUrl"),
                    isOnline = fields.optJSONObject("isOnline")?.optBoolean("booleanValue", false) ?: false,
                    lastActiveAtMs = fields.tsMs("lastActiveAt"),
                    topVibe = fields.str("topVibe").orEmpty(),
                    currentGenres = fields.strList("currentGenres")
                )
            }
        }.getOrNull()
    }

    suspend fun searchUsersByUsername(rawQuery: String): Result<List<PublicUserProfile>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (myUid, token) = requireAuth()
                val root = baseUrl() ?: throw IllegalStateException("Cloud unavailable.")
                val query = rawQuery.trim().removePrefix("@").lowercase()
                    .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }
                if (query.length < 2) return@runCatching emptyList()

                val structuredQuery = JSONObject()
                    .put("from", JSONArray().put(JSONObject().put("collectionId", "publicProfiles")))
                    .put(
                        "where",
                        JSONObject().put(
                            "compositeFilter",
                            JSONObject()
                                .put("op", "AND")
                                .put(
                                    "filters",
                                    JSONArray()
                                        .put(
                                            JSONObject().put(
                                                "fieldFilter",
                                                JSONObject()
                                                    .put("field", JSONObject().put("fieldPath", "username"))
                                                    .put("op", "GREATER_THAN_OR_EQUAL")
                                                    .put("value", jsonString(query))
                                            )
                                        )
                                        .put(
                                            JSONObject().put(
                                                "fieldFilter",
                                                JSONObject()
                                                    .put("field", JSONObject().put("fieldPath", "username"))
                                                    .put("op", "LESS_THAN_OR_EQUAL")
                                                    .put("value", jsonString("$query\uf8ff"))
                                            )
                                        )
                                )
                        )
                    )
                    .put("limit", 15)

                val req = Request.Builder()
                    .url("$root:runQuery")
                    .header("Authorization", "Bearer $token")
                    .post(JSONObject().put("structuredQuery", structuredQuery).toString().toRequestBody(JSON_MEDIA))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "searchUsers HTTP ${resp.code}")
                        throw IllegalStateException("Search unavailable right now.")
                    }
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    buildList {
                        for (i in 0 until arr.length()) {
                            val fields = arr.optJSONObject(i)?.optJSONObject("document")?.optJSONObject("fields")
                                ?: continue
                            val uid = fields.str("uid") ?: continue
                            val uname = fields.str("username") ?: continue
                            if (uid == myUid) continue
                            add(
                                PublicUserProfile(
                                    uid = uid,
                                    username = uname,
                                    avatarUrl = fields.str("avatarUrl"),
                                    isOnline = fields.optJSONObject("isOnline")?.optBoolean("booleanValue", false) ?: false,
                                    lastActiveAtMs = fields.tsMs("lastActiveAt"),
                                    topVibe = fields.str("topVibe").orEmpty(),
                                    currentGenres = fields.strList("currentGenres")
                                )
                            )
                        }
                    }
                }
            }
        }

    // ── Friend Requests & Mutual Friends (friendships/{minUid_maxUid}) ────────

    suspend fun sendFriendRequest(
        myUsername: String,
        myAvatarUrl: String?,
        target: PublicUserProfile
    ): Result<FriendshipRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val (myUid, token) = requireVerifiedAuth()
            val root = baseUrl() ?: throw IllegalStateException("Cloud unavailable.")
            require(target.uid != myUid) { "You cannot add yourself." }
            val safeMyName = AuthValidation.normalizeUsername(myUsername)
            require(AuthValidation.isValidUsername(safeMyName)) {
                "Set a valid @username in Edit Profile before inviting friends."
            }
            val safeTargetName = AuthValidation.normalizeUsername(target.username)
            val pairId = AuthValidation.deterministicPairId(myUid, target.uid)
            val sorted = listOf(myUid, target.uid).sorted()
            val nowMs = System.currentTimeMillis()
            val nowIso = Instant.ofEpochMilli(nowMs - 5_000L).toString()
            val safeMyAvatar = myAvatarUrl?.takeIf { it.startsWith("https://") && it.length in 9..500 }
            val safeTargetAvatar = target.avatarUrl?.takeIf { it.startsWith("https://") && it.length in 9..500 }

            val fields = JSONObject()
                .put("participants", jsonStringArray(sorted))
                .put("senderUid", jsonString(myUid))
                .put("receiverUid", jsonString(target.uid))
                .put("senderUsername", jsonString(safeMyName))
                .put("receiverUsername", jsonString(safeTargetName))
                .put("senderAvatarUrl", if (safeMyAvatar != null) jsonString(safeMyAvatar) else jsonNull())
                .put("receiverAvatarUrl", if (safeTargetAvatar != null) jsonString(safeTargetAvatar) else jsonNull())
                .put("status", jsonString("pending"))
                .put("createdAt", jsonTimestamp(nowIso))
                .put("updatedAt", jsonTimestamp(nowIso))

            val req = Request.Builder()
                .url("$root/friendships?documentId=$pairId")
                .header("Authorization", "Bearer $token")
                .post(JSONObject().put("fields", fields).toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 409) {
                    throw IllegalStateException("You're already friends or an invite is pending with @$safeTargetName.")
                }
                if (resp.code == 403) {
                    throw IllegalStateException("Only verified accounts can send friend invitations.")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Could not send invitation right now.")
                }
            }
            FriendshipRecord(
                pairId = pairId,
                senderUid = myUid,
                receiverUid = target.uid,
                senderUsername = safeMyName,
                receiverUsername = safeTargetName,
                senderAvatarUrl = safeMyAvatar,
                receiverAvatarUrl = safeTargetAvatar,
                status = FriendshipStatus.PENDING,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            )
        }
    }

    suspend fun listMyFriendships(): Result<List<FriendshipRecord>> = withContext(Dispatchers.IO) {
        runCatching {
            val (myUid, token) = requireAuth()
            val root = baseUrl() ?: throw IllegalStateException("Cloud unavailable.")
            val q = JSONObject()
                .put("from", JSONArray().put(JSONObject().put("collectionId", "friendships")))
                .put(
                    "where",
                    JSONObject().put(
                        "fieldFilter",
                        JSONObject()
                            .put("field", JSONObject().put("fieldPath", "participants"))
                            .put("op", "ARRAY_CONTAINS")
                            .put("value", jsonString(myUid))
                    )
                )
            val req = Request.Builder()
                .url("$root:runQuery")
                .header("Authorization", "Bearer $token")
                .post(JSONObject().put("structuredQuery", q).toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Could not load friends right now.")
                val arr = JSONArray(resp.body?.string().orEmpty())
                buildList {
                    for (i in 0 until arr.length()) {
                        val doc = arr.optJSONObject(i)?.optJSONObject("document") ?: continue
                        val fields = doc.optJSONObject("fields") ?: continue
                        val pairId = doc.optString("name").substringAfterLast('/')
                        add(parseFriendship(pairId, fields) ?: continue)
                    }
                }.sortedByDescending { it.updatedAtMs }
            }
        }
    }

    suspend fun respondToFriendRequest(pairId: String, accept: Boolean): Result<FriendshipStatus> =
        withContext(Dispatchers.IO) {
            runCatching {
                val nextStatus = if (accept) "accepted" else "declined"
                val fields = JSONObject().put("status", jsonString(nextStatus))
                val (httpCode, errBody) = executeCommitUpdate(
                    documentPath = "friendships/$pairId",
                    fields = fields,
                    updateMaskFieldPaths = listOf("status"),
                    serverTimeFields = listOf("updatedAt"),
                    requireExists = true
                )
                if (httpCode !in 200..299) {
                    Log.w(TAG, "respondToFriendRequest HTTP $httpCode: ${extractFirestoreErrorMessage(errBody)}")
                    throw IllegalStateException("Could not update request (HTTP $httpCode).")
                }
                if (accept) FriendshipStatus.ACCEPTED else FriendshipStatus.DECLINED
            }
        }

    suspend fun removeFriendship(pairId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (_, token) = requireAuth()
            val root = baseUrl() ?: throw IllegalStateException("Cloud unavailable.")
            val req = Request.Builder()
                .url("$root/friendships/$pairId")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 404) {
                    throw IllegalStateException("Could not remove friend.")
                }
            }
            Unit
        }
    }

    // ── Global Secure Jam / Listen Together (jamSessions/{sessionCode}) ───────

    suspend fun createJamSession(
        hostUsername: String,
        trackId: String,
        trackTitle: String,
        trackArtist: String,
        trackAlbum: String,
        trackArtUrl: String?,
        durationMs: Long,
        positionMs: Long,
        isPlaying: Boolean
    ): Result<JamSessionState> = withContext(Dispatchers.IO) {
        runCatching {
            val (myUid, token) = requireVerifiedAuth()
            val root = baseUrl() ?: throw IllegalStateException("Cloud unavailable.")
            val safeHost = AuthValidation.normalizeUsername(hostUsername)
            require(AuthValidation.isValidUsername(safeHost)) {
                "Set a valid @username in Edit Profile before starting a Jam."
            }
            val code = AuthValidation.generateJamSessionCode(8)
            val nowMs = System.currentTimeMillis()
            val safeNowIso = Instant.ofEpochMilli(nowMs - 5_000L).toString()
            val expiresMs = nowMs + 24L * 60L * 60L * 1000L
            val safeArt = sanitizeHttpsUrl(trackArtUrl)

            val fields = JSONObject()
                .put("code", jsonString(code))
                .put("hostUid", jsonString(myUid))
                .put("hostUsername", jsonString(safeHost))
                .put("active", jsonBool(true))
                .put("memberUids", jsonStringArray(listOf(myUid)))
                .put("memberUsernames", jsonStringArray(listOf(safeHost)))
                .put("invitedUids", jsonStringArray(emptyList()))
                .put("currentTrackId", jsonString(trackId.take(64)))
                .put("currentTrackTitle", jsonString(trackTitle.take(140)))
                .put("currentTrackArtist", jsonString(trackArtist.take(140)))
                .put("currentTrackAlbum", jsonString(trackAlbum.take(140)))
                .put("currentTrackArtUrl", if (safeArt != null) jsonString(safeArt) else jsonNull())
                .put("currentTrackDurationMs", jsonInt(durationMs.coerceIn(0L, 36_000_000L)))
                .put("positionMs", jsonInt(positionMs.coerceIn(0L, 36_000_000L)))
                .put("isPlaying", jsonBool(isPlaying))
                .put("updatedAt", jsonTimestamp(safeNowIso))
                .put("expiresAt", jsonTimestamp(Instant.ofEpochMilli(expiresMs).toString()))

            val req = Request.Builder()
                .url("$root/jamSessions?documentId=$code")
                .header("Authorization", "Bearer $token")
                .post(JSONObject().put("fields", fields).toString().toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 403) {
                    throw IllegalStateException("Only verified accounts can start a Jam.")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Could not create Jam session (HTTP ${resp.code}).")
                }
            }
            JamSessionState(
                code = code,
                hostUid = myUid,
                hostUsername = safeHost,
                active = true,
                memberUids = listOf(myUid),
                memberUsernames = listOf(safeHost),
                invitedUids = emptyList(),
                currentTrackId = trackId.take(64),
                currentTrackTitle = trackTitle.take(140),
                currentTrackArtist = trackArtist.take(140),
                currentTrackAlbum = trackAlbum.take(140),
                currentTrackArtUrl = safeArt,
                currentTrackDurationMs = durationMs.coerceIn(0L, 36_000_000L),
                positionMs = positionMs.coerceIn(0L, 36_000_000L),
                isPlaying = isPlaying,
                updatedAtMs = nowMs,
                expiresAtMs = expiresMs
            )
        }
    }

    suspend fun fetchJamSession(rawCode: String): Result<JamSessionState?> = withContext(Dispatchers.IO) {
        runCatching {
            val (_, token) = requireAuth()
            val code = rawCode.trim().uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
            if (code.length !in 6..12) return@runCatching null
            val root = baseUrl() ?: throw IllegalStateException("Cloud unavailable.")
            val req = Request.Builder()
                .url("$root/jamSessions/$code")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@runCatching null
                if (!resp.isSuccessful) throw IllegalStateException("Could not fetch Jam session.")
                val fields = JSONObject(resp.body?.string().orEmpty()).optJSONObject("fields")
                    ?: return@runCatching null
                parseJamSession(fields)
            }
        }
    }

    suspend fun listMyAndInvitedJams(): Result<List<JamSessionState>> = withContext(Dispatchers.IO) {
        runCatching {
            val (myUid, token) = requireAuth()
            val root = baseUrl() ?: throw IllegalStateException("Cloud unavailable.")
            val nowMs = System.currentTimeMillis()
            val results = linkedMapOf<String, JamSessionState>()
            for (fieldName in listOf("memberUids", "invitedUids")) {
                val q = JSONObject()
                    .put("from", JSONArray().put(JSONObject().put("collectionId", "jamSessions")))
                    .put(
                        "where",
                        JSONObject().put(
                            "fieldFilter",
                            JSONObject()
                                .put("field", JSONObject().put("fieldPath", fieldName))
                                .put("op", "ARRAY_CONTAINS")
                                .put("value", jsonString(myUid))
                        )
                    )
                val req = Request.Builder()
                    .url("$root:runQuery")
                    .header("Authorization", "Bearer $token")
                    .post(JSONObject().put("structuredQuery", q).toString().toRequestBody(JSON_MEDIA))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    for (i in 0 until arr.length()) {
                        val fields = arr.optJSONObject(i)?.optJSONObject("document")?.optJSONObject("fields")
                            ?: continue
                        val jam = parseJamSession(fields) ?: continue
                        if (jam.active && (jam.expiresAtMs == 0L || jam.expiresAtMs > nowMs)) {
                            results[jam.code] = jam
                        }
                    }
                }
            }
            results.values.sortedByDescending { it.updatedAtMs }
        }
    }

    suspend fun joinJamSession(rawCode: String, myUsername: String): Result<JamSessionState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (myUid, _) = requireAuth()
                val code = rawCode.trim().uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
                require(code.length in 6..12) { "Enter a valid Jam room code." }
                val safeName = AuthValidation.normalizeUsername(myUsername)
                require(AuthValidation.isValidUsername(safeName)) {
                    "Set a valid @username before joining a Jam."
                }

                // Retry once on concurrent join / stale update conflict (HTTP 409 / 412).
                var lastError: IllegalStateException? = null
                for (attempt in 0..1) {
                    val current = fetchJamSession(code).getOrThrow()
                        ?: throw IllegalStateException("Jam session $code not found.")
                    if (!current.active) throw IllegalStateException("This Jam session has ended.")
                    if (current.isKicked(myUid)) {
                        throw IllegalStateException("You were removed from this Jam by the host.")
                    }
                    if (current.expiresAtMs > 0L && System.currentTimeMillis() >= current.expiresAtMs) {
                        throw IllegalStateException("This Jam session has expired.")
                    }
                    if (myUid in current.memberUids) return@runCatching current
                    if (current.memberUids.size >= 12) throw IllegalStateException("This Jam room is full (max 12).")

                    val nextUids = current.memberUids + myUid
                    val nextNames = (current.memberUsernames + safeName).take(12)
                    val nextInvited = current.invitedUids.filterNot { it == myUid }
                    val fields = JSONObject()
                        .put("memberUids", jsonStringArray(nextUids))
                        .put("memberUsernames", jsonStringArray(nextNames))
                    val maskPaths = mutableListOf("memberUids", "memberUsernames")
                    if (nextInvited.size != current.invitedUids.size) {
                        fields.put("invitedUids", jsonStringArray(nextInvited))
                        maskPaths += "invitedUids"
                    }

                    // Use server REQUEST_TIME so device clock skew can never trigger HTTP 403.
                    val (httpCode, errBody) = executeCommitUpdate(
                        documentPath = "jamSessions/$code",
                        fields = fields,
                        updateMaskFieldPaths = maskPaths,
                        serverTimeFields = listOf("updatedAt"),
                        requireExists = true
                    )
                    if (httpCode in 200..299) {
                        return@runCatching current.copy(
                            memberUids = nextUids,
                            memberUsernames = nextNames,
                            invitedUids = nextInvited
                        )
                    }

                    val serverMsg = extractFirestoreErrorMessage(errBody)
                    Log.w(TAG, "joinJamSession $code attempt=$attempt HTTP $httpCode: $serverMsg")
                    if (attempt == 0 && (httpCode == 409 || httpCode == 412)) {
                        continue
                    }
                    lastError = IllegalStateException(
                        when (httpCode) {
                            404 -> "Jam session $code no longer exists."
                            403 -> "Permission denied joining Jam $code. Ask host to start a fresh Jam."
                            409, 412 -> "Jam $code updated right as you joined — tap Join again."
                            else -> "Could not join Jam $code (HTTP $httpCode)."
                        }
                    )
                    break
                }
                throw lastError ?: IllegalStateException("Could not join Jam $code.")
            }
        }

    suspend fun inviteFriendToJam(session: JamSessionState, friendUid: String): Result<JamSessionState> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (friendUid in session.invitedUids || friendUid in session.memberUids) return@runCatching session
                val nextInvited = (session.invitedUids + friendUid).distinct().take(20)
                val fields = JSONObject().put("invitedUids", jsonStringArray(nextInvited))
                val (httpCode, errBody) = executeCommitUpdate(
                    documentPath = "jamSessions/${session.code}",
                    fields = fields,
                    updateMaskFieldPaths = listOf("invitedUids"),
                    serverTimeFields = listOf("updatedAt"),
                    requireExists = true,
                    requireVerified = true
                )
                if (httpCode !in 200..299) {
                    Log.w(TAG, "inviteFriendToJam ${session.code} HTTP $httpCode: ${extractFirestoreErrorMessage(errBody)}")
                    throw IllegalStateException(
                        if (httpCode == 403) "Only verified accounts can invite friends to a Jam."
                        else "Could not send Jam invite (HTTP $httpCode)."
                    )
                }
                session.copy(invitedUids = nextInvited)
            }
        }

    suspend fun updateJamPlayback(
        code: String,
        trackId: String,
        trackTitle: String,
        trackArtist: String,
        trackAlbum: String,
        trackArtUrl: String?,
        durationMs: Long,
        positionMs: Long,
        isPlaying: Boolean
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val nowMs = System.currentTimeMillis()
            val safeArt = sanitizeHttpsUrl(trackArtUrl)
            val fields = JSONObject()
                .put("currentTrackId", jsonString(trackId.take(64)))
                .put("currentTrackTitle", jsonString(trackTitle.take(140)))
                .put("currentTrackArtist", jsonString(trackArtist.take(140)))
                .put("currentTrackAlbum", jsonString(trackAlbum.take(140)))
                .put("currentTrackArtUrl", if (safeArt != null) jsonString(safeArt) else jsonNull())
                .put("currentTrackDurationMs", jsonInt(durationMs.coerceIn(0L, 36_000_000L)))
                .put("positionMs", jsonInt(positionMs.coerceIn(0L, 36_000_000L)))
                .put("isPlaying", jsonBool(isPlaying))
            val masks = listOf(
                "currentTrackId", "currentTrackTitle", "currentTrackArtist",
                "currentTrackAlbum", "currentTrackArtUrl", "currentTrackDurationMs",
                "positionMs", "isPlaying"
            )
            val (httpCode, errBody) = executeCommitUpdate(
                documentPath = "jamSessions/$code",
                fields = fields,
                updateMaskFieldPaths = masks,
                serverTimeFields = listOf("updatedAt"),
                requireExists = true
            )
            if (httpCode !in 200..299) {
                Log.w(TAG, "updateJamPlayback $code HTTP $httpCode: ${extractFirestoreErrorMessage(errBody)}")
                throw IllegalStateException("Jam sync failed (HTTP $httpCode).")
            }
            nowMs
        }
    }

    suspend fun leaveOrEndJamSession(session: JamSessionState): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (myUid, _) = requireAuth()
            if (session.hostUid == myUid) {
                executeCommitUpdate(
                    documentPath = "jamSessions/${session.code}",
                    fields = JSONObject().put("active", jsonBool(false)),
                    updateMaskFieldPaths = listOf("active"),
                    serverTimeFields = listOf("updatedAt"),
                    requireExists = true
                )
            } else {
                val idx = session.memberUids.indexOf(myUid)
                if (idx >= 0) {
                    val nextUids = session.memberUids.filterIndexed { i, _ -> i != idx }
                    val nextNames = session.memberUsernames.filterIndexed { i, _ -> i != idx }
                    val nextSkip = session.skipVoteUids.filterNot { it == myUid }
                    val fields = JSONObject()
                        .put("memberUids", jsonStringArray(nextUids))
                        .put("memberUsernames", jsonStringArray(nextNames))
                    val masks = mutableListOf("memberUids", "memberUsernames")
                    if (nextSkip.size != session.skipVoteUids.size) {
                        fields.put("skipVoteUids", jsonStringArray(nextSkip))
                        masks += "skipVoteUids"
                    }
                    executeCommitUpdate(
                        documentPath = "jamSessions/${session.code}",
                        fields = fields,
                        updateMaskFieldPaths = masks,
                        serverTimeFields = listOf("updatedAt"),
                        requireExists = true
                    )
                }
            }
            Unit
        }
    }

    // ── Collaborative Jam Queue, Voting, Presence & Host Controls ─────────────

    suspend fun fetchJamQueue(code: String): Result<List<JamQueueItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val (_, token) = requireAuth()
            val root = baseUrl() ?: throw IllegalStateException("Cloud unavailable.")
            val req = Request.Builder()
                .url("$root/jamSessions/$code/queue?pageSize=50")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val docs = JSONObject(resp.body?.string().orEmpty()).optJSONArray("documents")
                    ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until docs.length()) {
                        val fields = docs.optJSONObject(i)?.optJSONObject("fields") ?: continue
                        parseJamQueueItem(fields)?.let { add(it) }
                    }
                }.sortedWith(compareByDescending<JamQueueItem> { it.voteCount }.thenBy { it.addedAtMs })
            }
        }
    }

    suspend fun addTrackToJamQueue(
        code: String,
        trackId: String,
        title: String,
        artist: String,
        album: String,
        artUrl: String?,
        durationMs: Long,
        addedByUsername: String
    ): Result<JamQueueItem> = withContext(Dispatchers.IO) {
        runCatching {
            val (myUid, _) = requireAuth()
            val safeName = AuthValidation.normalizeUsername(addedByUsername)
            require(AuthValidation.isValidUsername(safeName)) {
                "Set a valid @username first."
            }
            val safeTrackId = trackId.trim().take(64)
            require(safeTrackId.isNotEmpty()) { "Invalid track." }
            val safeTitle = title.trim().ifBlank { "Untitled Track" }.take(140)
            val safeArtist = artist.trim().take(140)
            val safeAlbum = album.trim().take(140)
            val safeArt = sanitizeHttpsUrl(artUrl)
            val safeDur = durationMs.coerceIn(0L, 36_000_000L)
            val nowMs = System.currentTimeMillis()
            val itemId = "q_${nowMs}_${AuthValidation.generateJamSessionCode(6).lowercase()}"

            val fields = JSONObject()
                .put("id", jsonString(itemId))
                .put("trackId", jsonString(safeTrackId))
                .put("title", jsonString(safeTitle))
                .put("artist", jsonString(safeArtist))
                .put("album", jsonString(safeAlbum))
                .put("artUrl", if (safeArt != null) jsonString(safeArt) else jsonNull())
                .put("durationMs", jsonInt(safeDur))
                .put("addedByUid", jsonString(myUid))
                .put("addedByUsername", jsonString(safeName))
                .put("votes", jsonStringArray(listOf(myUid)))
                .put("addedAtMs", jsonInt(nowMs))
            val masks = listOf(
                "id", "trackId", "title", "artist", "album", "artUrl",
                "durationMs", "addedByUid", "addedByUsername", "votes", "addedAtMs"
            )
            val (httpCode, errBody) = executeCommitUpdate(
                documentPath = "jamSessions/$code/queue/$itemId",
                fields = fields,
                updateMaskFieldPaths = masks,
                serverTimeFields = listOf("updatedAt"),
                requireExists = false
            )
            if (httpCode !in 200..299) {
                Log.w(TAG, "addTrackToJamQueue HTTP $httpCode: ${extractFirestoreErrorMessage(errBody)}")
                throw IllegalStateException("Could not add song to queue (HTTP $httpCode).")
            }
            JamQueueItem(
                id = itemId,
                trackId = safeTrackId,
                title = safeTitle,
                artist = safeArtist,
                album = safeAlbum,
                artUrl = safeArt,
                durationMs = safeDur,
                addedByUid = myUid,
                addedByUsername = safeName,
                votes = listOf(myUid),
                addedAtMs = nowMs
            )
        }
    }

    suspend fun toggleJamQueueVote(code: String, item: JamQueueItem): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (myUid, _) = requireAuth()
                val nextVotes = if (myUid in item.votes) {
                    item.votes.filterNot { it == myUid }
                } else {
                    (item.votes + myUid).distinct().take(12)
                }
                val (httpCode, errBody) = executeCommitUpdate(
                    documentPath = "jamSessions/$code/queue/${item.id}",
                    fields = JSONObject().put("votes", jsonStringArray(nextVotes)),
                    updateMaskFieldPaths = listOf("votes"),
                    serverTimeFields = listOf("updatedAt"),
                    requireExists = true
                )
                if (httpCode !in 200..299) {
                    Log.w(TAG, "toggleJamQueueVote HTTP $httpCode: ${extractFirestoreErrorMessage(errBody)}")
                    throw IllegalStateException("Could not update vote (HTTP $httpCode).")
                }
                nextVotes
            }
        }

    suspend fun removeJamQueueItem(code: String, itemId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (_, token) = requireAuth()
            val root = baseUrl() ?: throw IllegalStateException("Cloud unavailable.")
            val req = Request.Builder()
                .url("$root/jamSessions/$code/queue/$itemId")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 404) {
                    throw IllegalStateException("Could not remove song (HTTP ${resp.code}).")
                }
            }
            Unit
        }
    }

    suspend fun toggleJamSkipVote(session: JamSessionState): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (myUid, _) = requireAuth()
                val nextSkip = if (myUid in session.skipVoteUids) {
                    session.skipVoteUids.filterNot { it == myUid }
                } else {
                    (session.skipVoteUids + myUid).distinct().take(12)
                }
                val (httpCode, errBody) = executeCommitUpdate(
                    documentPath = "jamSessions/${session.code}",
                    fields = JSONObject().put("skipVoteUids", jsonStringArray(nextSkip)),
                    updateMaskFieldPaths = listOf("skipVoteUids"),
                    serverTimeFields = listOf("updatedAt"),
                    requireExists = true
                )
                if (httpCode !in 200..299) {
                    Log.w(TAG, "toggleJamSkipVote HTTP $httpCode: ${extractFirestoreErrorMessage(errBody)}")
                    throw IllegalStateException("Could not update skip vote (HTTP $httpCode).")
                }
                nextSkip
            }
        }

    suspend fun clearJamSkipVotes(code: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (httpCode, errBody) = executeCommitUpdate(
                documentPath = "jamSessions/$code",
                fields = JSONObject().put("skipVoteUids", jsonStringArray(emptyList())),
                updateMaskFieldPaths = listOf("skipVoteUids"),
                serverTimeFields = listOf("updatedAt"),
                requireExists = true
            )
            if (httpCode !in 200..299) {
                Log.w(TAG, "clearJamSkipVotes HTTP $httpCode: ${extractFirestoreErrorMessage(errBody)}")
                throw IllegalStateException("Could not reset skip votes (HTTP $httpCode).")
            }
            Unit
        }
    }

    suspend fun kickJamMember(session: JamSessionState, targetUid: String): Result<JamSessionState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (myUid, _) = requireAuth()
                require(session.hostUid == myUid) { "Only the host can remove members." }
                require(targetUid != myUid) { "You cannot remove yourself." }
                val idx = session.memberUids.indexOf(targetUid)
                if (idx < 0) return@runCatching session

                val nextUids = session.memberUids.filterIndexed { i, _ -> i != idx }
                val nextNames = if (idx < session.memberUsernames.size) {
                    session.memberUsernames.filterIndexed { i, _ -> i != idx }
                } else {
                    session.memberUsernames
                }
                val nextKicked = (session.kickedUids + targetUid).distinct().take(20)
                val nextSkip = session.skipVoteUids.filterNot { it == targetUid }
                val fields = JSONObject()
                    .put("memberUids", jsonStringArray(nextUids))
                    .put("memberUsernames", jsonStringArray(nextNames))
                    .put("kickedUids", jsonStringArray(nextKicked))
                val masks = mutableListOf("memberUids", "memberUsernames", "kickedUids")
                if (nextSkip.size != session.skipVoteUids.size) {
                    fields.put("skipVoteUids", jsonStringArray(nextSkip))
                    masks += "skipVoteUids"
                }
                val (httpCode, errBody) = executeCommitUpdate(
                    documentPath = "jamSessions/${session.code}",
                    fields = fields,
                    updateMaskFieldPaths = masks,
                    serverTimeFields = listOf("updatedAt"),
                    requireExists = true
                )
                if (httpCode !in 200..299) {
                    Log.w(TAG, "kickJamMember HTTP $httpCode: ${extractFirestoreErrorMessage(errBody)}")
                    throw IllegalStateException("Could not remove member (HTTP $httpCode).")
                }
                session.copy(
                    memberUids = nextUids,
                    memberUsernames = nextNames,
                    kickedUids = nextKicked,
                    skipVoteUids = nextSkip
                )
            }
        }

    suspend fun transferJamHost(
        session: JamSessionState,
        newHostUid: String,
        newHostUsername: String
    ): Result<JamSessionState> = withContext(Dispatchers.IO) {
        runCatching {
            val (myUid, _) = requireAuth()
            require(session.hostUid == myUid) { "Only the host can transfer host role." }
            require(newHostUid in session.memberUids && newHostUid != myUid) {
                "Pick another member in the room."
            }
            val safeName = AuthValidation.normalizeUsername(newHostUsername)
            require(AuthValidation.isValidUsername(safeName)) { "Invalid target username." }
            val (httpCode, errBody) = executeCommitUpdate(
                documentPath = "jamSessions/${session.code}",
                fields = JSONObject()
                    .put("hostUid", jsonString(newHostUid))
                    .put("hostUsername", jsonString(safeName)),
                updateMaskFieldPaths = listOf("hostUid", "hostUsername"),
                serverTimeFields = listOf("updatedAt"),
                requireExists = true
            )
            if (httpCode !in 200..299) {
                Log.w(TAG, "transferJamHost HTTP $httpCode: ${extractFirestoreErrorMessage(errBody)}")
                throw IllegalStateException("Could not transfer host (HTTP $httpCode).")
            }
            session.copy(hostUid = newHostUid, hostUsername = safeName)
        }
    }

    suspend fun writeJamPresence(code: String, username: String, isOnline: Boolean) =
        withContext(Dispatchers.IO) {
            runCatching {
                val (myUid, _) = requireAuth()
                val safeName = AuthValidation.normalizeUsername(username)
                if (!AuthValidation.isValidUsername(safeName)) return@runCatching
                executeCommitUpdate(
                    documentPath = "jamSessions/$code/presence/$myUid",
                    fields = JSONObject()
                        .put("uid", jsonString(myUid))
                        .put("username", jsonString(safeName))
                        .put("isOnline", jsonBool(isOnline)),
                    updateMaskFieldPaths = listOf("uid", "username", "isOnline"),
                    serverTimeFields = listOf("lastSeenAt"),
                    requireExists = false
                )
            }
        }

    suspend fun fetchJamOnlineUids(code: String, maxAgeMs: Long = 20_000L): Set<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (_, token) = requireAuth()
                val root = baseUrl() ?: return@runCatching emptySet()
                val nowMs = System.currentTimeMillis()
                val req = Request.Builder()
                    .url("$root/jamSessions/$code/presence?pageSize=20")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching emptySet()
                    val docs = JSONObject(resp.body?.string().orEmpty()).optJSONArray("documents")
                        ?: return@runCatching emptySet()
                    buildSet {
                        for (i in 0 until docs.length()) {
                            val fields = docs.optJSONObject(i)?.optJSONObject("fields") ?: continue
                            val uid = fields.str("uid") ?: continue
                            val online = fields.optJSONObject("isOnline")?.optBoolean("booleanValue", false) ?: false
                            val lastSeen = fields.tsMs("lastSeenAt")
                            if (online && lastSeen > 0L && (nowMs - lastSeen) in -10_000L..maxAgeMs) {
                                add(uid)
                            }
                        }
                    }
                }
            }.getOrDefault(emptySet())
        }

    // ── JSON Helpers ──────────────────────────────────────────────────────────

    private fun parseFriendship(pairId: String, f: JSONObject): FriendshipRecord? {
        val senderUid = f.str("senderUid") ?: return null
        val receiverUid = f.str("receiverUid") ?: return null
        return FriendshipRecord(
            pairId = pairId,
            senderUid = senderUid,
            receiverUid = receiverUid,
            senderUsername = f.str("senderUsername").orEmpty(),
            receiverUsername = f.str("receiverUsername").orEmpty(),
            senderAvatarUrl = f.str("senderAvatarUrl"),
            receiverAvatarUrl = f.str("receiverAvatarUrl"),
            status = FriendshipStatus.fromWire(f.str("status")),
            createdAtMs = f.tsMs("createdAt"),
            updatedAtMs = f.tsMs("updatedAt")
        )
    }

    private fun parseJamSession(f: JSONObject): JamSessionState? {
        val code = f.str("code") ?: return null
        val hostUid = f.str("hostUid") ?: return null
        return JamSessionState(
            code = code,
            hostUid = hostUid,
            hostUsername = f.str("hostUsername").orEmpty(),
            active = f.optJSONObject("active")?.optBoolean("booleanValue", false) ?: false,
            memberUids = f.strList("memberUids"),
            memberUsernames = f.strList("memberUsernames"),
            invitedUids = f.strList("invitedUids"),
            currentTrackId = f.str("currentTrackId").orEmpty(),
            currentTrackTitle = f.str("currentTrackTitle").orEmpty(),
            currentTrackArtist = f.str("currentTrackArtist").orEmpty(),
            currentTrackAlbum = f.str("currentTrackAlbum").orEmpty(),
            currentTrackArtUrl = f.str("currentTrackArtUrl"),
            currentTrackDurationMs = f.intLong("currentTrackDurationMs"),
            positionMs = f.intLong("positionMs"),
            isPlaying = f.optJSONObject("isPlaying")?.optBoolean("booleanValue", false) ?: false,
            updatedAtMs = f.tsMs("updatedAt"),
            expiresAtMs = f.tsMs("expiresAt"),
            skipVoteUids = f.strList("skipVoteUids"),
            kickedUids = f.strList("kickedUids")
        )
    }

    private fun parseJamQueueItem(f: JSONObject): JamQueueItem? {
        val id = f.str("id") ?: return null
        val trackId = f.str("trackId") ?: return null
        return JamQueueItem(
            id = id,
            trackId = trackId,
            title = f.str("title").orEmpty(),
            artist = f.str("artist").orEmpty(),
            album = f.str("album").orEmpty(),
            artUrl = f.str("artUrl"),
            durationMs = f.intLong("durationMs"),
            addedByUid = f.str("addedByUid").orEmpty(),
            addedByUsername = f.str("addedByUsername").orEmpty(),
            votes = f.strList("votes"),
            addedAtMs = f.intLong("addedAtMs")
        )
    }

    private fun jsonString(v: String) = JSONObject().put("stringValue", v)
    private fun jsonBool(v: Boolean) = JSONObject().put("booleanValue", v)
    private fun jsonInt(v: Long) = JSONObject().put("integerValue", v.toString())
    private fun jsonNull() = JSONObject().put("nullValue", JSONObject.NULL)
    private fun jsonTimestamp(iso: String) = JSONObject().put("timestampValue", iso)
    private fun jsonStringArray(items: List<String>) = JSONObject().put(
        "arrayValue",
        JSONObject().put("values", JSONArray().apply { items.forEach { put(jsonString(it)) } })
    )

    private fun JSONObject.str(key: String): String? =
        optJSONObject(key)?.takeIf { it.has("stringValue") }?.optString("stringValue")

    private fun JSONObject.intLong(key: String): Long =
        optJSONObject(key)?.optString("integerValue")?.toLongOrNull() ?: 0L

    private fun JSONObject.tsMs(key: String): Long {
        val raw = optJSONObject(key)?.optString("timestampValue").orEmpty()
        return if (raw.isBlank()) 0L else runCatching { Instant.parse(raw).toEpochMilli() }.getOrDefault(0L)
    }

    private fun JSONObject.strList(key: String): List<String> {
        val vals = optJSONObject(key)?.optJSONObject("arrayValue")?.optJSONArray("values") ?: return emptyList()
        return buildList {
            for (i in 0 until vals.length()) {
                val s = vals.optJSONObject(i)?.optString("stringValue")
                if (!s.isNullOrBlank()) add(s)
            }
        }
    }
}
