package com.example.ecodot.notifications

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.ecodot.MainActivity
import com.example.ecodot.R
import com.example.ecodot.data.remote.PushNotificationClient
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives real-time FCM push notifications (friend requests, Jam invites, friend-online vibe alerts)
 * even when EcoDot is backgrounded or killed. Persists every alert into [NotificationInboxStore].
 */
class EcoDotMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        serviceScope.launch {
            PushNotificationClient.saveFcmToken(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val kind = data["kind"].orEmpty()
        val title = data["title"].orEmpty()
            .ifBlank { message.notification?.title.orEmpty() }
            .ifBlank { "EcoDot" }
        val body = data["body"].orEmpty()
            .ifBlank { message.notification?.body.orEmpty() }
        val route = data["route"].orEmpty().ifBlank {
            if (kind == "jam_invite" || kind == "friend_online") "friends_jam" else "notifications"
        }
        val senderUsername = data["senderUsername"].orEmpty()
        val roomCode = data["roomCode"].orEmpty()
        val vibeText = data["vibeText"].orEmpty()

        val inboxType = when (kind) {
            "friend_request" -> AppNotificationType.FRIEND_REQUEST
            "jam_invite" -> AppNotificationType.JAM_INVITE
            "friend_online" -> AppNotificationType.FRIEND_ONLINE
            else -> AppNotificationType.DAILY_DISCOVERY
        }
        val dedupeKey = when {
            kind == "jam_invite" && roomCode.isNotBlank() -> "jam_push_$roomCode"
            kind == "friend_request" && senderUsername.isNotBlank() -> "fr_push_$senderUsername"
            kind == "friend_online" && senderUsername.isNotBlank() -> "online_push_${senderUsername}_${System.currentTimeMillis() / 21_600_000L}"
            else -> null
        }

        NotificationInboxStore.record(
            context = applicationContext,
            type = inboxType,
            title = title,
            body = body,
            route = route,
            metaUsername = senderUsername,
            metaSharedVibe = vibeText,
            dedupeKey = dedupeKey
        )

        if (!EcoDotNotificationManager.hasNotificationPermission(applicationContext)) return
        EcoDotNotificationManager.ensureChannels(applicationContext)

        val tapIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EcoDotNotificationManager.EXTRA_NAV_ROUTE, route)
        }
        val notifId = (44_000 + (dedupeKey ?: title).hashCode()).and(0x7FFFFFFF)
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(applicationContext, EcoDotNotificationManager.CHANNEL_SOCIAL)
            .setSmallIcon(R.drawable.ic_ecodot_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().setBigContentTitle(title).bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(notifId, builder.build())
        }
    }
}
