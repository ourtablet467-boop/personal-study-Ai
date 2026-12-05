package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.MainActivity
import com.example.R
import com.example.core.DateUtils
import com.example.model.NotificationIntensity
import java.util.concurrent.TimeUnit

data class NotificationPreferencesCache(
    val companionName: String = "NOVA",
    val remindersEnabled: Boolean = true,
    val intensity: NotificationIntensity = NotificationIntensity.BALANCED,
    val morningHour: Int = 8,
    val nightlyHour: Int = 20,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 7,
    val weeklyReportEnabled: Boolean = true,
    val distractionAlertsEnabled: Boolean = true,
    val todayStudiedMinutes: Int = 0,
    val todayTargetMinutes: Int = 120,
    val currentStreakDays: Int = 0,
    val todayDateKey: String = ""
)

class NovaNotificationManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("nova_notifications", Context.MODE_PRIVATE)

    companion object {
        const val CHANNEL_ACCOUNTABILITY = "nova_accountability"
        const val CHANNEL_FOCUS = "nova_focus"
        const val CHANNEL_REPORTS = "nova_reports"
        private const val PERIODIC_REMINDER_WORK = "nova_periodic_accountability_work"

        @Volatile
        private var channelsEnsured: Boolean = false

        @Volatile
        private var lastScheduledReminderEnabled: Boolean? = null
    }

    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannels() {
        if (channelsEnsured) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            channelsEnsured = true
            return
        }
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_ACCOUNTABILITY,
                "NOVA Study Accountability",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Morning plans, focus nudges, distraction check-ins, and nightly check-ins."
            },
            NotificationChannel(
                CHANNEL_FOCUS,
                "Focus Session Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Focus sprint target completion alerts."
            },
            NotificationChannel(
                CHANNEL_REPORTS,
                "Weekly Progress Summaries",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Weekly consistency and study trajectory reminders."
            }
        )
        channels.forEach { manager.createNotificationChannel(it) }
        channelsEnsured = true
    }

    fun savePreferences(cache: NotificationPreferencesCache) {
        prefs.edit()
            .putString("companion_name", cache.companionName)
            .putBoolean("reminders_enabled", cache.remindersEnabled)
            .putString("intensity", cache.intensity.name)
            .putInt("morning_hour", cache.morningHour)
            .putInt("nightly_hour", cache.nightlyHour)
            .putInt("quiet_start", cache.quietStartHour)
            .putInt("quiet_end", cache.quietEndHour)
            .putBoolean("weekly_report", cache.weeklyReportEnabled)
            .putBoolean("distraction_alerts", cache.distractionAlertsEnabled)
            .putInt("today_studied_min", cache.todayStudiedMinutes)
            .putInt("today_target_min", cache.todayTargetMinutes)
            .putInt("streak_days", cache.currentStreakDays)
            .putString("today_date_key", cache.todayDateKey.ifBlank { DateUtils.todayDateKey() })
            .apply()
    }

    fun loadPreferences(): NotificationPreferencesCache {
        val savedDate = prefs.getString("today_date_key", "").orEmpty()
        val today = DateUtils.todayDateKey()
        val studiedToday = if (savedDate == today) prefs.getInt("today_studied_min", 0) else 0
        return NotificationPreferencesCache(
            companionName = prefs.getString("companion_name", "NOVA") ?: "NOVA",
            remindersEnabled = prefs.getBoolean("reminders_enabled", true),
            intensity = NotificationIntensity.fromWire(prefs.getString("intensity", null)),
            morningHour = prefs.getInt("morning_hour", 8),
            nightlyHour = prefs.getInt("nightly_hour", 20),
            quietStartHour = prefs.getInt("quiet_start", 22),
            quietEndHour = prefs.getInt("quiet_end", 7),
            weeklyReportEnabled = prefs.getBoolean("weekly_report", true),
            distractionAlertsEnabled = prefs.getBoolean("distraction_alerts", true),
            todayStudiedMinutes = studiedToday,
            todayTargetMinutes = prefs.getInt("today_target_min", 120),
            currentStreakDays = prefs.getInt("streak_days", 0),
            todayDateKey = today
        )
    }

    fun syncWorkSchedule(remindersEnabled: Boolean) {
        ensureChannels()
        if (lastScheduledReminderEnabled == remindersEnabled) return
        val workManager = WorkManager.getInstance(appContext)
        if (remindersEnabled) {
            val request = PeriodicWorkRequestBuilder<NovaReminderWorker>(
                2, TimeUnit.HOURS
            ).build()
            workManager.enqueueUniquePeriodicWork(
                PERIODIC_REMINDER_WORK,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        } else {
            workManager.cancelUniqueWork(PERIODIC_REMINDER_WORK)
        }
        lastScheduledReminderEnabled = remindersEnabled
    }

    fun postAccountabilityNotification(
        type: NovaNotificationType,
        title: String,
        body: String,
        bypassThrottle: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()

        val cfg = loadPreferences()
        val nowMs = System.currentTimeMillis()
        val lastKey = "last_posted_${type.name}"
        val lastPostedMs = prefs.getLong(lastKey, 0L)

        if (!bypassThrottle) {
            val allowed = NovaNotificationPolicy.shouldPostNotification(
                type = type,
                remindersEnabled = cfg.remindersEnabled,
                intensity = cfg.intensity,
                hourOfDay = DateUtils.currentHourOfDay(),
                quietStartHour = cfg.quietStartHour,
                quietEndHour = cfg.quietEndHour,
                lastPostedMs = lastPostedMs,
                nowMs = nowMs
            )
            if (!allowed) return false
        }

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("nova_notification_type", type.name)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            type.ordinal + 100,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, type.channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (type == NovaNotificationType.FOCUS_TARGET_COMPLETE) {
                    NotificationCompat.PRIORITY_HIGH
                } else {
                    NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(appContext).notify(2000 + type.ordinal, notification)
            prefs.edit().putLong(lastKey, nowMs).apply()
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
