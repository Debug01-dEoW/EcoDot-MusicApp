package com.example.ecodot.notifications

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class AppNotificationType(val label: String) {
    UPDATE("Update"),
    AUTO_BACKUP("Backup"),
    DAILY_DISCOVERY("Discovery"),
    SUPPORT("Support"),
    FRIEND_REQUEST("Friend Request"),
    FRIEND_ONLINE("Friend Online"),
    JAM_INVITE("Jam Invite");

    companion object {
        fun fromStored(raw: String?): AppNotificationType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DAILY_DISCOVERY
    }
}

@Immutable
data class AppNotificationEntry(
    val id: String,
    val type: AppNotificationType,
    val title: String,
    val body: String,
    val timestampMs: Long,
    val route: String = "",
    val isRead: Boolean = false,
    val metaUsername: String = "",
    val metaSharedVibe: String = ""
)

/**
 * Persistent local Notification Inbox backing the in-app Notifications page.
 * Records every notification posted by EcoDot (updates, backups, daily picks, support,
 * friend requests, friend-online vibe reminders & Jam invites) — newest first, max 100 items.
 */
object NotificationInboxStore {
    private const val PREFS_NAME = "ecodot_notif_inbox"
    private const val KEY_ENTRIES = "entries_json"
    private const val MAX_ENTRIES = 100

    private val _entries = MutableStateFlow<List<AppNotificationEntry>>(emptyList())
    val entries: StateFlow<List<AppNotificationEntry>> = _entries.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_ENTRIES, null)
            _entries.value = decodeJson(raw)
            loaded = true
        }
    }

    fun record(
        context: Context,
        type: AppNotificationType,
        title: String,
        body: String,
        route: String = "",
        metaUsername: String = "",
        metaSharedVibe: String = "",
        dedupeKey: String? = null
    ) {
        ensureLoaded(context)
        val now = System.currentTimeMillis()
        val entryId = dedupeKey?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val nextItem = AppNotificationEntry(
            id = entryId,
            type = type,
            title = title,
            body = body,
            timestampMs = now,
            route = route,
            isRead = false,
            metaUsername = metaUsername,
            metaSharedVibe = metaSharedVibe
        )
        synchronized(this) {
            val updated = (listOf(nextItem) + _entries.value.filterNot { it.id == entryId })
                .sortedByDescending { it.timestampMs }
                .take(MAX_ENTRIES)
            _entries.value = updated
            persist(context, updated)
        }
    }

    fun markRead(context: Context, entryId: String) {
        ensureLoaded(context)
        synchronized(this) {
            val updated = _entries.value.map { if (it.id == entryId) it.copy(isRead = true) else it }
            _entries.value = updated
            persist(context, updated)
        }
    }

    fun markAllRead(context: Context) {
        ensureLoaded(context)
        synchronized(this) {
            val updated = _entries.value.map { it.copy(isRead = true) }
            _entries.value = updated
            persist(context, updated)
        }
    }

    fun clearAll(context: Context) {
        ensureLoaded(context)
        synchronized(this) {
            _entries.value = emptyList()
            persist(context, emptyList())
        }
    }

    private fun persist(context: Context, items: List<AppNotificationEntry>) {
        val arr = JSONArray()
        items.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("type", e.type.name)
                    .put("title", e.title)
                    .put("body", e.body)
                    .put("ts", e.timestampMs)
                    .put("route", e.route)
                    .put("read", e.isRead)
                    .put("metaUser", e.metaUsername)
                    .put("metaVibe", e.metaSharedVibe)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES, arr.toString())
            .apply()
    }

    private fun decodeJson(raw: String?): List<AppNotificationEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    add(
                        AppNotificationEntry(
                            id = id,
                            type = AppNotificationType.fromStored(o.optString("type")),
                            title = o.optString("title"),
                            body = o.optString("body"),
                            timestampMs = o.optLong("ts", 0L),
                            route = o.optString("route"),
                            isRead = o.optBoolean("read", false),
                            metaUsername = o.optString("metaUser"),
                            metaSharedVibe = o.optString("metaVibe")
                        )
                    )
                }
            }.sortedByDescending { it.timestampMs }
        }.getOrDefault(emptyList())
    }
}
