package com.example.ecodot.data.remote

import android.util.Log
import com.example.ecodot.domain.model.JamConnectionMode
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed interface JamRealtimeEvent {
    data class Playback(
        val trackId: String,
        val trackTitle: String,
        val trackArtist: String,
        val trackAlbum: String,
        val trackArtUrl: String?,
        val durationMs: Long,
        val positionMs: Long,
        val isPlaying: Boolean,
        val updatedAtMs: Long
    ) : JamRealtimeEvent

    data object QueueSync : JamRealtimeEvent
    data class SkipVote(val skipVoteUids: List<String>) : JamRealtimeEvent
    data class RoomRefresh(val onlineUids: Set<String>) : JamRealtimeEvent
    data class Presence(val onlineUids: Set<String>) : JamRealtimeEvent
    data class MemberKicked(val targetUid: String) : JamRealtimeEvent
    data class HostTransferred(val newHostUid: String, val newHostUsername: String) : JamRealtimeEvent
    data object JamEnded : JamRealtimeEvent
}

/**
 * Low-latency WebSocket client backed by EcoDot's Cloudflare Durable Object (`JamRoomDO`).
 * Auth uses a first-frame JSON message (`{"type":"auth","token":"..."}`) — never query params.
 * Automatically reconnects with exponential backoff and falls back cleanly if unavailable.
 */
object JamRealtimeClient {
    private const val TAG = "JamRealtime"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val wsClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .build()
    }

    private val _connectionMode = MutableStateFlow(JamConnectionMode.DISCONNECTED)
    val connectionMode: StateFlow<JamConnectionMode> = _connectionMode.asStateFlow()

    private val _onlineUids = MutableStateFlow<Set<String>>(emptySet())
    val onlineUids: StateFlow<Set<String>> = _onlineUids.asStateFlow()

    private val _events = MutableSharedFlow<JamRealtimeEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<JamRealtimeEvent> = _events.asSharedFlow()

    @Volatile
    private var activeSocket: WebSocket? = null

    @Volatile
    private var activeCode: String? = null

    @Volatile
    private var activeUsername: String = ""

    @Volatile
    private var intentionalClose = false

    private var reconnectAttempt = 0
    private var reconnectJob: Job? = null

    private fun wsBaseUrl(): String? {
        val base = SecurityWorkerClient.WORKER_BASE_URL.trim().trimEnd('/')
        if (!base.startsWith("https://")) return null
        return "wss://${base.removePrefix("https://")}"
    }

    fun connect(roomCode: String, username: String) {
        val code = roomCode.trim().uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
        if (code.length !in 6..12) return
        if (activeCode == code && activeSocket != null && _connectionMode.value == JamConnectionMode.LIVE_WS) {
            return
        }
        disconnect(keepState = false)
        activeCode = code
        activeUsername = username
        intentionalClose = false
        reconnectAttempt = 0
        openSocket(code, forceTokenRefresh = false)
    }

    fun disconnect(keepState: Boolean = false) {
        intentionalClose = true
        reconnectJob?.cancel()
        reconnectJob = null
        activeSocket?.close(1000, "Leaving Jam")
        activeSocket = null
        if (!keepState) {
            activeCode = null
            _onlineUids.value = emptySet()
            _connectionMode.value = JamConnectionMode.DISCONNECTED
        }
    }

    private fun openSocket(code: String, forceTokenRefresh: Boolean) {
        val wsRoot = wsBaseUrl()
        if (wsRoot == null) {
            _connectionMode.value = JamConnectionMode.FALLBACK_POLL
            return
        }
        _connectionMode.value = JamConnectionMode.CONNECTING

        scope.launch {
            val user = FirebaseAuth.getInstance().currentUser
            if (user == null || user.isAnonymous) {
                _connectionMode.value = JamConnectionMode.DISCONNECTED
                return@launch
            }
            val token = runCatching { user.getIdToken(forceTokenRefresh).await().token }.getOrNull()
            if (token.isNullOrBlank()) {
                scheduleReconnect(code)
                return@launch
            }
            if (intentionalClose || activeCode != code) return@launch

            val req = Request.Builder()
                .url("$wsRoot/v1/jam/ws/$code")
                .build()

            val socket = wsClient.newWebSocket(
                req,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        val authFrame = JSONObject()
                            .put("type", "auth")
                            .put("token", token)
                            .put("username", activeUsername)
                        webSocket.send(authFrame.toString())
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        handleIncomingFrame(text)
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(1000, null)
                        if (code == 4404 || code == 4410) {
                            intentionalClose = true
                            _connectionMode.value = JamConnectionMode.DISCONNECTED
                            if (code == 4410) {
                                _events.tryEmit(JamRealtimeEvent.MemberKicked(user.uid))
                            } else {
                                _events.tryEmit(JamRealtimeEvent.JamEnded)
                            }
                        }
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        if (activeSocket === webSocket) activeSocket = null
                        if (!intentionalClose && activeCode == this@JamRealtimeClient.activeCode) {
                            if (code == 4401) {
                                activeCode?.let { openSocket(it, forceTokenRefresh = true) }
                            } else if (code != 4403 && code != 4404 && code != 4410) {
                                activeCode?.let { scheduleReconnect(it) }
                            } else {
                                _connectionMode.value = JamConnectionMode.FALLBACK_POLL
                            }
                        }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (activeSocket === webSocket) activeSocket = null
                        Log.w(TAG, "WS failure: ${t.message}")
                        if (!intentionalClose) {
                            _connectionMode.value = JamConnectionMode.FALLBACK_POLL
                            activeCode?.let { scheduleReconnect(it) }
                        }
                    }
                }
            )
            activeSocket = socket
        }
    }

    private fun scheduleReconnect(code: String) {
        if (intentionalClose || activeCode != code) return
        reconnectJob?.cancel()
        val delayMs = when (reconnectAttempt) {
            0 -> 1_500L
            1 -> 3_000L
            2 -> 6_000L
            3 -> 12_000L
            else -> 20_000L
        }
        reconnectAttempt = (reconnectAttempt + 1).coerceAtMost(5)
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!intentionalClose && activeCode == code) {
                openSocket(code, forceTokenRefresh = false)
            }
        }
    }

    private fun handleIncomingFrame(raw: String) {
        runCatching {
            val json = JSONObject(raw)
            when (json.optString("type")) {
                "auth_ok" -> {
                    reconnectAttempt = 0
                    _connectionMode.value = JamConnectionMode.LIVE_WS
                    _onlineUids.value = json.optJSONArray("onlineUids").toStringSet()
                    _events.tryEmit(JamRealtimeEvent.Presence(_onlineUids.value))
                }
                "presence" -> {
                    val set = json.optJSONArray("onlineUids").toStringSet()
                    _onlineUids.value = set
                    _events.tryEmit(JamRealtimeEvent.Presence(set))
                }
                "playback" -> {
                    _events.tryEmit(
                        JamRealtimeEvent.Playback(
                            trackId = json.optString("trackId"),
                            trackTitle = json.optString("trackTitle"),
                            trackArtist = json.optString("trackArtist"),
                            trackAlbum = json.optString("trackAlbum"),
                            trackArtUrl = json.optString("trackArtUrl").takeIf { it.startsWith("https://") },
                            durationMs = json.optLong("durationMs", 0L),
                            positionMs = json.optLong("positionMs", 0L),
                            isPlaying = json.optBoolean("isPlaying", false),
                            updatedAtMs = json.optLong("updatedAtMs", System.currentTimeMillis())
                        )
                    )
                }
                "queue_sync" -> _events.tryEmit(JamRealtimeEvent.QueueSync)
                "skip_vote" -> {
                    val list = json.optJSONArray("skipVoteUids").toStringList()
                    _events.tryEmit(JamRealtimeEvent.SkipVote(list))
                }
                "room_refresh" -> {
                    val set = json.optJSONArray("onlineUids").toStringSet()
                    if (set.isNotEmpty()) _onlineUids.value = set
                    _events.tryEmit(JamRealtimeEvent.RoomRefresh(set))
                }
                "member_kicked" -> {
                    val target = json.optString("targetUid")
                    if (target.isNotBlank()) _events.tryEmit(JamRealtimeEvent.MemberKicked(target))
                }
                "host_transferred" -> {
                    val uid = json.optString("newHostUid")
                    val uname = json.optString("newHostUsername")
                    if (uid.isNotBlank()) _events.tryEmit(JamRealtimeEvent.HostTransferred(uid, uname))
                }
                "jam_ended" -> _events.tryEmit(JamRealtimeEvent.JamEnded)
            }
        }
    }

    private fun sendJson(obj: JSONObject): Boolean {
        val sock = activeSocket ?: return false
        return if (_connectionMode.value == JamConnectionMode.LIVE_WS) {
            runCatching { sock.send(obj.toString()) }.getOrDefault(false)
        } else {
            false
        }
    }

    fun sendPlayback(
        trackId: String,
        trackTitle: String,
        trackArtist: String,
        trackAlbum: String,
        trackArtUrl: String?,
        durationMs: Long,
        positionMs: Long,
        isPlaying: Boolean
    ): Boolean = sendJson(
        JSONObject()
            .put("type", "playback")
            .put("trackId", trackId.take(64))
            .put("trackTitle", trackTitle.take(140))
            .put("trackArtist", trackArtist.take(140))
            .put("trackAlbum", trackAlbum.take(140))
            .put("trackArtUrl", trackArtUrl?.takeIf { it.startsWith("https://") } ?: JSONObject.NULL)
            .put("durationMs", durationMs.coerceIn(0L, 36_000_000L))
            .put("positionMs", positionMs.coerceIn(0L, 36_000_000L))
            .put("isPlaying", isPlaying)
    )

    fun sendQueueSync(): Boolean = sendJson(JSONObject().put("type", "queue_sync"))

    fun sendSkipVote(skipVoteUids: List<String>): Boolean =
        sendJson(JSONObject().put("type", "skip_vote").put("skipVoteUids", JSONArray(skipVoteUids)))

    fun sendRoomRefresh(): Boolean = sendJson(JSONObject().put("type", "room_refresh"))

    fun sendMemberKicked(targetUid: String): Boolean =
        sendJson(JSONObject().put("type", "member_kicked").put("targetUid", targetUid))

    fun sendHostTransferred(newHostUid: String, newHostUsername: String, idToken: String?): Boolean =
        sendJson(
            JSONObject()
                .put("type", "host_transferred")
                .put("newHostUid", newHostUid)
                .put("newHostUsername", newHostUsername)
                .apply { if (!idToken.isNullOrBlank()) put("token", idToken) }
        )

    fun sendJamEnded(): Boolean = sendJson(JSONObject().put("type", "jam_ended"))

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val s = optString(i)
                if (s.isNotBlank()) add(s)
            }
        }
    }

    private fun JSONArray?.toStringSet(): Set<String> = toStringList().toSet()
}
