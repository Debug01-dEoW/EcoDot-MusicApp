package com.example.ecodot.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DailyEngagementReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != EcoDotNotificationScheduler.ACTION_DAILY_ENGAGEMENT) return
        val appContext = context.applicationContext
        val slotIndex = intent.getIntExtra(
            EcoDotNotificationScheduler.EXTRA_SLOT_INDEX,
            DailyNotifSlot.MORNING.index
        )
        val slot = DailyNotifSlot.fromIndex(slotIndex)
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                EcoDotNotificationManager.postDailyEngagementIfDue(appContext, slot)
            } finally {
                // Schedule next slot strictly after this alarm has elapsed
                EcoDotNotificationScheduler.syncDailyEngagement(
                    appContext,
                    nowMs = System.currentTimeMillis() + 65_000L
                )
                pendingResult.finish()
            }
        }
    }
}

class NewYearGreetingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != EcoDotNotificationScheduler.ACTION_NEW_YEAR_GREETING) return
        val appContext = context.applicationContext
        val year = intent.getIntExtra(
            EcoDotNotificationScheduler.EXTRA_NEW_YEAR,
            java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        )
        EcoDotNotificationManager.postNewYearGreetingIfDue(appContext, year)
        // Queue next year's midnight trigger cleanly
        EcoDotNotificationScheduler.syncNewYearGreeting(
            appContext,
            nowMs = System.currentTimeMillis() + 65_000L
        )
    }
}

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            EcoDotNotificationScheduler.syncAll(context.applicationContext)
        }
    }
}
