package com.example.ecodot.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.ecodot.data.local.prefs.UserPreferencesManager

object EcoDotNotificationScheduler {

    private const val TAG = "EcoDotNotifScheduler"

    const val JOB_ID_UPDATE_CHECK = 9101
    private const val UPDATE_POLL_INTERVAL_MS = 4L * 60L * 60L * 1000L // Check every 4 hours in background

    const val ACTION_DAILY_ENGAGEMENT = "com.example.ecodot.action.DAILY_ENGAGEMENT_REMINDER"
    const val EXTRA_SLOT_INDEX = "slot_index"
    private const val REQUEST_CODE_DAILY_ENGAGEMENT = 9201

    const val ACTION_NEW_YEAR_GREETING = "com.example.ecodot.action.NEW_YEAR_GREETING"
    const val EXTRA_NEW_YEAR = "new_year"
    private const val REQUEST_CODE_NEW_YEAR = 9209

    fun syncAll(context: Context) {
        val appContext = context.applicationContext
        EcoDotNotificationManager.ensureChannels(appContext)
        syncUpdatePolling(appContext)
        syncDailyEngagement(appContext)
        syncNewYearGreeting(appContext)
    }

    fun syncUpdatePolling(context: Context) {
        val appContext = context.applicationContext
        val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val prefs = UserPreferencesManager(appContext)

        if (!prefs.autoCheckUpdates || !prefs.updateNotificationsEnabled) {
            scheduler.cancel(JOB_ID_UPDATE_CHECK)
            return
        }

        val alreadyScheduled = scheduler.allPendingJobs.any { it.id == JOB_ID_UPDATE_CHECK }
        if (alreadyScheduled) return

        val component = ComponentName(appContext, UpdateCheckJobService::class.java)
        val job = JobInfo.Builder(JOB_ID_UPDATE_CHECK, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(UPDATE_POLL_INTERVAL_MS)
            .setPersisted(true)
            .build()

        runCatching {
            scheduler.schedule(job)
        }.onFailure { e ->
            Log.w(TAG, "Failed to schedule UpdateCheckJobService: ${e.message}")
        }
    }

    fun syncDailyEngagement(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = UserPreferencesManager(appContext)

        if (!prefs.dailyEngagementNotificationsEnabled) {
            cancelDailyEngagementAlarm(appContext, alarmManager)
            cancelNewYearAlarm(appContext, alarmManager)
            return
        }

        syncNewYearGreeting(appContext, nowMs)

        val (nextSlot, triggerAtMs) = EcoDotNotificationPlanner.computeNextDailySlotTriggerMs(nowMs)
        val intent = Intent(appContext, DailyEngagementReceiver::class.java).apply {
            action = ACTION_DAILY_ENGAGEMENT
            putExtra(EXTRA_SLOT_INDEX, nextSlot.index)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_DAILY_ENGAGEMENT,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
        }.onFailure { e ->
            Log.w(TAG, "Failed to schedule daily engagement alarm: ${e.message}")
        }
    }

    private fun cancelDailyEngagementAlarm(context: Context, alarmManager: AlarmManager) {
        val intent = Intent(context, DailyEngagementReceiver::class.java).apply {
            action = ACTION_DAILY_ENGAGEMENT
        }
        val existing = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_DAILY_ENGAGEMENT,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    /**
     * Schedules a single local greeting notification right after midnight (Jan 1, 00:00:10 local time).
     * Respects `dailyEngagementNotificationsEnabled` and fires strictly once per year.
     */
    fun syncNewYearGreeting(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = UserPreferencesManager(appContext)

        if (!prefs.dailyEngagementNotificationsEnabled) {
            cancelNewYearAlarm(appContext, alarmManager)
            return
        }

        val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
        val currentYear = cal.get(java.util.Calendar.YEAR)
        val month = cal.get(java.util.Calendar.MONTH)
        val day = cal.get(java.util.Calendar.DAY_OF_MONTH)
        if (month == java.util.Calendar.JANUARY && day <= 2 && prefs.lastNewYearNotifYear < currentYear) {
            // App opened on Jan 1-2 before notification fired — deliver it once now.
            EcoDotNotificationManager.postNewYearGreetingIfDue(appContext, currentYear)
        }

        val (targetYear, triggerAtMs) = EcoDotNotificationPlanner.computeNextNewYearTriggerMs(nowMs)
        if (prefs.lastNewYearNotifYear >= targetYear) return

        val intent = Intent(appContext, NewYearGreetingReceiver::class.java).apply {
            action = ACTION_NEW_YEAR_GREETING
            putExtra(EXTRA_NEW_YEAR, targetYear)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_NEW_YEAR,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        runCatching {
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAtMs, 60_000L, pendingIntent)
        }.recoverCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
        }.onFailure { e ->
            Log.w(TAG, "Failed to schedule New Year greeting alarm: ${e.message}")
        }
    }

    private fun cancelNewYearAlarm(context: Context, alarmManager: AlarmManager) {
        val intent = Intent(context, NewYearGreetingReceiver::class.java).apply {
            action = ACTION_NEW_YEAR_GREETING
        }
        val existing = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_NEW_YEAR,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }
}
