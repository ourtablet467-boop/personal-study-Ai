package com.example.monitoring

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.core.FocusTimerPersistence
import com.example.data.StudyRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class ActivityMonitorWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val user = Firebase.auth.currentUser ?: return Result.success()
        val monitor = AndroidUsageMonitor(applicationContext)
        if (!monitor.hasUsageAccessPermission() || monitor.isTemporarilyPaused()) {
            return Result.success()
        }

        val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
        val repository = StudyRepository(db)
        val profile = runCatching { repository.observeUserProfile(user.uid).first() }.getOrNull()
            ?: return Result.success()

        if (!profile.activityMonitorHookEnabled) return Result.success()

        val rules = runCatching { repository.observeAppRules(user.uid).first() }.getOrDefault(emptyList())
        val snapshot = monitor.collectTodaySnapshot(
            monitoringEnabled = true,
            userRules = rules
        )
        if (snapshot.todayAppSummaries.isEmpty()) return Result.success()

        val persistence = FocusTimerPersistence(applicationContext)
        val deviceId = persistence.getOrCreateDeviceId()
        val regRes = repository.upsertDeviceRegistration(
            deviceId = deviceId,
            deviceName = persistence.getDeviceDisplayName(),
            monitoringEnabled = true,
            shieldEnabled = profile.appBlockHookEnabled
        )
        if (regRes.isFailure) return Result.success()

        val activeSession = persistence.loadActiveOrPaused()
        val events = monitor.buildDailyActivityEvents(
            userId = user.uid,
            deviceId = deviceId,
            summaries = snapshot.todayAppSummaries,
            activeFocusSessionId = activeSession?.sessionId.orEmpty()
        )
        val saveRes = repository.saveActivityEventsBatch(events)
        if (saveRes.isSuccess) {
            monitor.markSynced()
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "nova_usage_monitor_sync"

        @Volatile
        private var lastScheduledEnabled: Boolean? = null

        fun schedule(context: Context, enabled: Boolean) {
            if (lastScheduledEnabled == enabled) return
            val wm = WorkManager.getInstance(context.applicationContext)
            if (enabled) {
                val req = PeriodicWorkRequestBuilder<ActivityMonitorWorker>(
                    30, TimeUnit.MINUTES
                ).build()
                wm.enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    req
                )
            } else {
                wm.cancelUniqueWork(WORK_NAME)
            }
            lastScheduledEnabled = enabled
        }
    }
}
