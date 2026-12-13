package com.example.ecodot.notifications

import android.annotation.SuppressLint
import android.app.job.JobParameters
import android.app.job.JobService
import android.util.Log
import com.example.ecodot.data.local.prefs.UserPreferencesManager
import com.example.ecodot.util.AppUpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@SuppressLint("SpecifyJobSchedulerIdRange")
class UpdateCheckJobService : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        val prefs = UserPreferencesManager(applicationContext)
        if (!prefs.autoCheckUpdates || !prefs.updateNotificationsEnabled) {
            return false
        }

        scope.launch {
            var rescheduleNeeded = false
            try {
                val manager = AppUpdateManager(applicationContext)
                val available = manager.checkForUpdates(force = false, notifyIfFound = true)
                if (available != null) {
                    Log.d("UpdateCheckJobService", "Background update detected: ${available.versionName} (${available.versionCode})")
                }
            } catch (e: Exception) {
                Log.w("UpdateCheckJobService", "Background update check failed: ${e.message}")
                rescheduleNeeded = true
            } finally {
                jobFinished(params, rescheduleNeeded)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
