package com.example.ecodot.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.ecodot.MainActivity
import com.example.ecodot.R
import com.example.ecodot.data.local.database.EcoDotDatabase
import com.example.ecodot.data.local.prefs.UserPreferencesManager
import com.example.ecodot.data.remote.YouTubeParser
import com.example.ecodot.util.AppIconManager
import com.example.ecodot.util.AppUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object EcoDotNotificationManager {

    private const val TAG = "EcoDotNotifications"

    const val CHANNEL_UPDATES = "ecodot_app_updates"
    const val CHANNEL_DISCOVERY = "ecodot_daily_discovery"
    const val CHANNEL_SOCIAL = "ecodot_friends_social"

    const val NOTIFICATION_ID_UPDATE = 41001
    const val NOTIFICATION_ID_POST_UPDATE_CHAI = 41002
    const val NOTIFICATION_ID_AUTO_BACKUP = 41003
    const val NOTIFICATION_ID_NEW_YEAR = 41004
    private const val NOTIFICATION_ID_ENGAGEMENT_BASE = 42000
    private const val NOTIFICATION_ID_FRIEND_BASE = 43000

    const val EXTRA_OPEN_UPDATE = "ecodot_extra_open_update"
    const val EXTRA_START_DOWNLOAD = "ecodot_extra_start_download"
    const val EXTRA_NAV_ROUTE = "ecodot_extra_nav_route"
    const val EXTRA_OPEN_SUPPORT = "ecodot_extra_open_support"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (manager.getNotificationChannel(CHANNEL_UPDATES) == null) {
            val updateChannel = NotificationChannel(
                CHANNEL_UPDATES,
                "App updates",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies you when a new EcoDot update is pushed"
                enableLights(true)
                enableVibration(true)
            }
            manager.createNotificationChannel(updateChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_DISCOVERY) == null) {
            val discoveryChannel = NotificationChannel(
                CHANNEL_DISCOVERY,
                "Music & discovery",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Up to 3 daily reminders to explore new albums, charts, and mixes"
            }
            manager.createNotificationChannel(discoveryChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_SOCIAL) == null) {
            val socialChannel = NotificationChannel(
                CHANNEL_SOCIAL,
                "Friends & Jam",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Friend requests, Jam invites, and reminders when friends with similar vibes are online"
                enableVibration(true)
            }
            manager.createNotificationChannel(socialChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun maybePostUpdateNotification(context: Context, info: AppUpdateInfo): Boolean {
        val prefs = UserPreferencesManager(context.applicationContext)
        if (!prefs.updateNotificationsEnabled || !hasNotificationPermission(context)) {
            return false
        }

        val copy = EcoDotNotificationPlanner.buildUpdateNotificationCopy(info)
        if (prefs.lastNotifiedUpdateKey == copy.uniqueKey) {
            return false
        }

        ensureChannels(context)
        val appLargeIcon = loadActiveAppIconBitmap(context, prefs)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_UPDATE, true)
        }
        val tapPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_UPDATE,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val downloadIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_UPDATE, true)
            putExtra(EXTRA_START_DOWNLOAD, true)
        }
        val downloadPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_UPDATE + 1,
            downloadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_ecodot_notification)
            .setLargeIcon(appLargeIcon)
            .setContentTitle(copy.title)
            .setContentText(copy.body)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(copy.title)
                    .bigText(copy.body)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(tapPendingIntent)
            .addAction(
                R.drawable.ic_ecodot_notification,
                "Update now",
                downloadPendingIntent
            )

        return postSafely(context, NOTIFICATION_ID_UPDATE, builder).also { posted ->
            if (posted) {
                prefs.lastNotifiedUpdateKey = copy.uniqueKey
            }
            NotificationInboxStore.record(
                context = context,
                type = AppNotificationType.UPDATE,
                title = copy.title,
                body = copy.body,
                route = "settings",
                dedupeKey = "update_${copy.uniqueKey}"
            )
        }
    }

    fun maybePostBuyMeChaiAfterUpdateNotification(
        context: Context,
        versionCode: Long,
        versionName: String
    ): Boolean {
        val prefs = UserPreferencesManager(context.applicationContext)
        if (prefs.lastPostUpdateChaiVersionCode >= versionCode || !hasNotificationPermission(context)) {
            return false
        }

        ensureChannels(context)
        val appLargeIcon = loadActiveAppIconBitmap(context, prefs)
        val copy = EcoDotNotificationPlanner.buildPostUpdateChaiNotificationCopy(
            versionName = versionName,
            versionCode = versionCode
        )

        val supportIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SUPPORT, true)
        }
        val supportPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_POST_UPDATE_CHAI,
            supportIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_ecodot_notification)
            .setLargeIcon(appLargeIcon)
            .setContentTitle(copy.title)
            .setContentText(copy.body)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(copy.title)
                    .bigText(copy.body)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(supportPendingIntent)
            .addAction(
                R.drawable.ic_ecodot_notification,
                "Buy me Chai",
                supportPendingIntent
            )

        return postSafely(context, NOTIFICATION_ID_POST_UPDATE_CHAI, builder).also { posted ->
            if (posted) {
                prefs.lastPostUpdateChaiVersionCode = versionCode
            }
            NotificationInboxStore.record(
                context = context,
                type = AppNotificationType.SUPPORT,
                title = copy.title,
                body = copy.body,
                dedupeKey = "chai_$versionCode"
            )
        }
    }

    /**
     * Posts a confirmation notification after EcoDot completes an automatic library-only backup
     * (songs, playlists, artists & history saved; legacy local profile permanently removed).
     */
    fun postAutoBackupNotification(
        context: Context,
        result: com.example.ecodot.data.backup.BackupOperationResult
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)
        val prefs = UserPreferencesManager(context.applicationContext)
        val appLargeIcon = loadActiveAppIconBitmap(context, prefs)
        val title = "Auto Backup Complete"
        val body = "Saved ${result.trackCount} songs, ${result.playlistCount} playlists & ${result.artistCount} artists. " +
            "Legacy local profiles were retired — sign in with Google or verified email to restore anytime."

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val tapPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_AUTO_BACKUP,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_ecodot_notification)
            .setLargeIcon(appLargeIcon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(body)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(tapPendingIntent)

        NotificationInboxStore.record(
            context = context,
            type = AppNotificationType.AUTO_BACKUP,
            title = title,
            body = body,
            route = "profile",
            dedupeKey = "backup_${System.currentTimeMillis() / 60_000L}"
        )
        return postSafely(context, NOTIFICATION_ID_AUTO_BACKUP, builder)
    }

    /**
     * Pushes a friend-request notification & records it in the Notifications Inbox.
     */
    fun postFriendRequestNotification(
        context: Context,
        senderUsername: String,
        pairId: String
    ): Boolean {
        val clean = senderUsername.removePrefix("@")
        val title = "New friend request"
        val body = "@$clean sent you a friend request — tap to accept or decline."
        NotificationInboxStore.record(
            context = context,
            type = AppNotificationType.FRIEND_REQUEST,
            title = title,
            body = body,
            route = "notifications",
            metaUsername = clean,
            dedupeKey = "freq_$pairId"
        )
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)
        val prefs = UserPreferencesManager(context.applicationContext)
        val largeIcon = loadActiveAppIconBitmap(context, prefs)
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAV_ROUTE, "notifications")
        }
        val notifId = NOTIFICATION_ID_FRIEND_BASE + (pairId.hashCode() and 0x0FFF)
        val pending = PendingIntent.getActivity(
            context,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_SOCIAL)
            .setSmallIcon(R.drawable.ic_ecodot_notification)
            .setLargeIcon(largeIcon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().setBigContentTitle(title).bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(pending)
        return postSafely(context, notifId, builder)
    }

    /**
     * Pushes a throttled reminder that a friend is online along with shared song taste / vibe.
     */
    fun postFriendOnlineNotification(
        context: Context,
        friendUsername: String,
        sharedTasteSummary: String,
        friendUid: String
    ): Boolean {
        val clean = friendUsername.removePrefix("@")
        val title = "@$clean is online"
        NotificationInboxStore.record(
            context = context,
            type = AppNotificationType.FRIEND_ONLINE,
            title = title,
            body = sharedTasteSummary,
            route = "friends_jam",
            metaUsername = clean,
            metaSharedVibe = sharedTasteSummary,
            dedupeKey = "fonline_${friendUid}_${System.currentTimeMillis() / (6L * 60L * 60L * 1000L)}"
        )
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)
        val prefs = UserPreferencesManager(context.applicationContext)
        val largeIcon = loadActiveAppIconBitmap(context, prefs)
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAV_ROUTE, "friends_jam")
        }
        val notifId = NOTIFICATION_ID_FRIEND_BASE + 0x1000 + (friendUid.hashCode() and 0x0FFF)
        val pending = PendingIntent.getActivity(
            context,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_SOCIAL)
            .setSmallIcon(R.drawable.ic_ecodot_notification)
            .setLargeIcon(largeIcon)
            .setContentTitle(title)
            .setContentText(sharedTasteSummary)
            .setStyle(NotificationCompat.BigTextStyle().setBigContentTitle(title).bigText(sharedTasteSummary))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(pending)
        return postSafely(context, notifId, builder)
    }

    suspend fun postDailyEngagementIfDue(context: Context, slot: DailyNotifSlot): Boolean {
        val appContext = context.applicationContext
        val prefs = UserPreferencesManager(appContext)
        if (!prefs.dailyEngagementNotificationsEnabled || !hasNotificationPermission(appContext)) {
            return false
        }

        val now = System.currentTimeMillis()
        val todayKey = EcoDotNotificationPlanner.formatDateKey(now)
        val canSend = EcoDotNotificationPlanner.canSendDailyNotification(
            storedDateKey = prefs.dailyNotifDateKey,
            sentCountToday = prefs.dailyNotifSentCount,
            todayKey = todayKey,
            lastSlotIdx = prefs.lastEngagementSlotIdx,
            targetSlotIdx = slot.index
        )
        if (!canSend) return false

        ensureChannels(appContext)

        val dbStats = withContext(Dispatchers.IO) {
            runCatching {
                val db = EcoDotDatabase.getInstance(appContext)
                val allTracks = db.trackDao().getAllTracksOnce()
                val recentTrack = allTracks
                    .filter { it.lastPlayedAt != null }
                    .maxByOrNull { it.lastPlayedAt ?: 0L }
                val favoriteTrack = allTracks
                    .filter { it.playCount > 0 }
                    .maxByOrNull { it.playCount }
                val playlistName = db.playlistDao().getAllPlaylistsOnce()
                    .firstOrNull { it.name.isNotBlank() }
                    ?.name
                Triple(recentTrack, favoriteTrack, playlistName)
            }.getOrElse {
                Log.w(TAG, "Reading library context for reminder skipped: ${it.message}")
                Triple(null, null, null)
            }
        }

        val seed = prefs.engagementRotationSeed
        val copy = EcoDotNotificationPlanner.buildEngagementCopy(
            slot = slot,
            country = prefs.selectedHomeCountry,
            recentTrack = dbStats.first,
            favoriteTrack = dbStats.second,
            topPlaylistName = dbStats.third,
            seed = seed
        )

        val largeIcon = loadArtworkOrAppIconBitmap(appContext, copy.artworkUrl, prefs)

        val tapIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAV_ROUTE, copy.route)
        }
        val notifId = NOTIFICATION_ID_ENGAGEMENT_BASE + slot.index
        val tapPendingIntent = PendingIntent.getActivity(
            appContext,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appContext, CHANNEL_DISCOVERY)
            .setSmallIcon(R.drawable.ic_ecodot_notification)
            .setLargeIcon(largeIcon)
            .setContentTitle(copy.title)
            .setContentText(copy.body)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(copy.title)
                    .bigText(copy.body)
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(tapPendingIntent)

        return postSafely(appContext, notifId, builder).also { posted ->
            if (posted) {
                val prevCount = if (prefs.dailyNotifDateKey == todayKey) prefs.dailyNotifSentCount else 0
                prefs.dailyNotifDateKey = todayKey
                prefs.dailyNotifSentCount = prevCount + 1
                prefs.lastEngagementSlotIdx = slot.index
                prefs.engagementRotationSeed = (seed + 1) % 10_000
            }
            NotificationInboxStore.record(
                context = appContext,
                type = AppNotificationType.DAILY_DISCOVERY,
                title = copy.title,
                body = copy.body,
                route = copy.route,
                dedupeKey = "daily_${todayKey}_${slot.index}"
            )
        }
    }

    /**
     * Posts the one-time Happy New Year greeting right after midnight, respecting
     * `dailyEngagementNotificationsEnabled` and ensuring it fires at most once per year.
     */
    fun postNewYearGreetingIfDue(context: Context, year: Int): Boolean {
        val appContext = context.applicationContext
        val prefs = UserPreferencesManager(appContext)
        if (!prefs.dailyEngagementNotificationsEnabled) return false
        if (prefs.lastNewYearNotifYear >= year) return false

        ensureChannels(appContext)
        val copy = EcoDotNotificationPlanner.buildNewYearNotificationCopy(year)
        val largeIcon = AppIconManager.loadNotificationLogoBitmap(appContext, prefs.appLogoStyle)
        val tapIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAV_ROUTE, "home")
        }
        val tapPendingIntent = PendingIntent.getActivity(
            appContext,
            NOTIFICATION_ID_NEW_YEAR,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appContext, CHANNEL_DISCOVERY)
            .setSmallIcon(R.drawable.ic_ecodot_notification)
            .setLargeIcon(largeIcon)
            .setContentTitle(copy.title)
            .setContentText(copy.body)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(copy.title)
                    .bigText(copy.body)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(tapPendingIntent)

        return postSafely(appContext, NOTIFICATION_ID_NEW_YEAR, builder).also { posted ->
            if (posted) {
                prefs.lastNewYearNotifYear = year
            }
            NotificationInboxStore.record(
                context = appContext,
                type = AppNotificationType.DAILY_DISCOVERY,
                title = copy.title,
                body = copy.body,
                route = "home",
                dedupeKey = copy.uniqueKey
            )
        }
    }

    private fun postSafely(
        context: Context,
        notificationId: Int,
        builder: NotificationCompat.Builder
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        }.getOrElse { e ->
            Log.w(TAG, "Failed to post notification $notificationId: ${e.message}")
            false
        }
    }

    private fun loadActiveAppIconBitmap(context: Context, prefs: UserPreferencesManager): Bitmap? =
        AppIconManager.loadNotificationLogoBitmap(context, com.example.ecodot.data.local.prefs.AppLogoStyle.CHROMATIC_GLASS)

    private suspend fun loadArtworkOrAppIconBitmap(
        context: Context,
        rawUrl: String?,
        prefs: UserPreferencesManager
    ): Bitmap? {
        if (!rawUrl.isNullOrBlank()) {
            val fetched = withTimeoutOrNull(2_800L) {
                runCatching {
                    val url = YouTubeParser.getHighResUrl(rawUrl, isWide = false) ?: rawUrl
                    val req = ImageRequest.Builder(context)
                        .data(url)
                        .size(256, 256)
                        .allowHardware(false)
                        .build()
                    val result = context.imageLoader.execute(req)
                    (result as? SuccessResult)?.drawable?.toBitmap()
                }.getOrNull()
            }
            if (fetched != null) return fetched
        }
        return loadActiveAppIconBitmap(context, prefs)
    }
}
