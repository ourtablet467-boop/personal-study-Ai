package com.example.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.example.MainActivity
import com.example.model.DayOfWeekKey
import java.util.Calendar
import kotlin.math.absoluteValue

data class WakeAlarmScheduleResult(
    val alarmId: String = "primary",
    val scheduled: Boolean,
    val exactUsed: Boolean,
    val triggerAtEpochMs: Long
)

object WakeAlarmScheduler {

    private const val REQ_BASE_PRIMARY = 10_000
    private const val REQ_BASE_SNOOZE = 50_000
    private const val REQ_SHOW_BASE = 30_000

    const val ACTION_TRIGGER_ALARM = "com.example.action.NOVA_WAKE_ALARM"
    const val ACTION_DISMISS_ALARM = "com.example.action.NOVA_WAKE_DISMISS"
    const val ACTION_SNOOZE_ALARM = "com.example.action.NOVA_WAKE_SNOOZE"
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_ALARM_LABEL = "extra_alarm_label"
    const val EXTRA_OPEN_ALARM_SETTINGS = "extra_open_alarm_settings"

    fun requestCodeForPrimary(alarmId: String): Int =
        REQ_BASE_PRIMARY + (alarmId.hashCode().absoluteValue % 19_000)

    fun requestCodeForSnooze(alarmId: String): Int =
        REQ_BASE_SNOOZE + (alarmId.hashCode().absoluteValue % 19_000)

    fun requestCodeForShow(alarmId: String): Int =
        REQ_SHOW_BASE + (alarmId.hashCode().absoluteValue % 19_000)

    fun notificationIdForAlarm(alarmId: String): Int =
        7950 + (alarmId.hashCode().absoluteValue % 1_000)

    fun canScheduleExactAlarms(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun createRequestExactAlarmIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false
            nm.canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun createFullScreenIntentSettingsIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        return Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pm.isIgnoringBatteryOptimizations(context.packageName)
        } else {
            true
        }
    }

    fun createBatteryOptimizationSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun computeNextTriggerMillis(
        config: WakeAlarmConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val base = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, config.hour.coerceIn(0, 23))
            set(Calendar.MINUTE, config.minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (config.repeatDays.isEmpty()) {
            if (base.timeInMillis <= nowMillis + 1000L) {
                base.add(Calendar.DAY_OF_YEAR, 1)
            }
            return base.timeInMillis
        }
        for (offset in 0..7) {
            val candidate = (base.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            if (candidate.timeInMillis <= nowMillis + 1000L) continue
            val dayKey = calendarDayToKey(candidate.get(Calendar.DAY_OF_WEEK))
            if (dayKey in config.repeatDays) {
                return candidate.timeInMillis
            }
        }
        base.add(Calendar.DAY_OF_YEAR, 1)
        return base.timeInMillis
    }

    fun computeNextScheduledSummary(
        alarms: List<WakeAlarmConfig>,
        nowMillis: Long = System.currentTimeMillis()
    ): WakeAlarmConfig? {
        return alarms
            .filter { it.enabled }
            .minByOrNull { cfg ->
                if (cfg.nextTriggerEpochMs > nowMillis) cfg.nextTriggerEpochMs
                else computeNextTriggerMillis(cfg, nowMillis)
            }
    }

    fun syncAlarm(context: Context, config: WakeAlarmConfig): WakeAlarmScheduleResult {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return WakeAlarmScheduleResult(
                alarmId = config.alarmId,
                scheduled = false,
                exactUsed = false,
                triggerAtEpochMs = 0L
            )

        val pi = alarmPendingIntent(
            context = context,
            alarmId = config.alarmId,
            isSnooze = false,
            label = config.label
        )
        am.cancel(pi)

        if (!config.enabled) {
            am.cancel(
                alarmPendingIntent(
                    context = context,
                    alarmId = config.alarmId,
                    isSnooze = true,
                    label = config.label
                )
            )
            return WakeAlarmScheduleResult(
                alarmId = config.alarmId,
                scheduled = false,
                exactUsed = false,
                triggerAtEpochMs = 0L
            )
        }

        val triggerAt = computeNextTriggerMillis(config)
        var exactActuallyUsed = false
        if (canScheduleExactAlarms(context)) {
            val exactAttempt = runCatching {
                val showIntent = PendingIntent.getActivity(
                    context,
                    requestCodeForShow(config.alarmId),
                    Intent(context, MainActivity::class.java).apply {
                        putExtra(EXTRA_OPEN_ALARM_SETTINGS, true)
                        putExtra(EXTRA_ALARM_ID, config.alarmId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), pi)
            }
            if (exactAttempt.isSuccess) {
                exactActuallyUsed = true
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }

        return WakeAlarmScheduleResult(
            alarmId = config.alarmId,
            scheduled = true,
            exactUsed = exactActuallyUsed,
            triggerAtEpochMs = triggerAt
        )
    }

    fun syncSchedule(context: Context, config: WakeAlarmConfig): WakeAlarmScheduleResult =
        syncAlarm(context, config)

    fun syncAndPersist(
        context: Context,
        store: WakeAlarmConfigStore,
        config: WakeAlarmConfig = store.loadSync()
    ): WakeAlarmScheduleResult {
        val res = syncAlarm(context, config)
        store.saveAlarmSync(
            config.copy(
                nextTriggerEpochMs = if (res.scheduled) res.triggerAtEpochMs else 0L,
                exactScheduleUsed = res.scheduled && res.exactUsed
            )
        )
        return res
    }

    fun syncAllAlarms(
        context: Context,
        store: WakeAlarmConfigStore
    ): List<WakeAlarmScheduleResult> {
        val alarms = store.loadAllSync()
        val updated = mutableListOf<WakeAlarmConfig>()
        val results = mutableListOf<WakeAlarmScheduleResult>()
        alarms.forEach { cfg ->
            val res = syncAlarm(context, cfg)
            results += res
            updated += cfg.copy(
                nextTriggerEpochMs = if (res.scheduled) res.triggerAtEpochMs else 0L,
                exactScheduleUsed = res.scheduled && res.exactUsed
            )
        }
        store.saveAllSync(updated)
        if (alarms.none { it.enabled }) {
            dismissActiveNotification(context)
        }
        return results
    }

    fun cancelAlarm(context: Context, alarmId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(alarmPendingIntent(context, alarmId = alarmId, isSnooze = false, label = ""))
        am.cancel(alarmPendingIntent(context, alarmId = alarmId, isSnooze = true, label = ""))
    }

    fun scheduleSnooze(
        context: Context,
        alarmId: String,
        snoozeMinutes: Int,
        label: String
    ): Long {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return 0L
        val triggerAt = System.currentTimeMillis() + snoozeMinutes.coerceIn(1, 30) * 60_000L
        val pi = alarmPendingIntent(
            context = context,
            alarmId = alarmId,
            isSnooze = true,
            label = label
        )
        am.cancel(pi)
        if (canScheduleExactAlarms(context)) {
            runCatching {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }.onFailure {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
        return triggerAt
    }

    fun scheduleSnooze(context: Context, snoozeMinutes: Int, label: String): Long =
        scheduleSnooze(context, "primary", snoozeMinutes, label)

    fun cancelAll(context: Context) {
        val store = WakeAlarmConfigStore(context)
        val alarms = store.loadAllSync()
        val ids = (alarms.map { it.alarmId } + "primary").distinct()
        ids.forEach { cancelAlarm(context, it) }
        dismissActiveNotification(context)
        val qStore = WakeOccurrenceQueueStore(context)
        qStore.loadQueued().forEach { dismissQueuedNotification(context, it.alarmId) }
        qStore.clearAll()
    }

    fun dismissActiveNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(WakeAlarmReceiver.NOTIF_ID)
    }

    fun dismissQueuedNotification(context: Context, alarmId: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(notificationIdForAlarm(alarmId))
    }

    private fun alarmPendingIntent(
        context: Context,
        alarmId: String,
        isSnooze: Boolean,
        label: String
    ): PendingIntent {
        val schemePath = if (isSnooze) "snooze" else "alarm"
        val intent = Intent(context, WakeAlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            data = Uri.parse("nova://$schemePath/$alarmId")
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
            putExtra(EXTRA_ALARM_LABEL, label)
        }
        val reqCode = if (isSnooze) requestCodeForSnooze(alarmId) else requestCodeForPrimary(alarmId)
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun calendarDayToKey(calDay: Int): DayOfWeekKey = when (calDay) {
        Calendar.MONDAY -> DayOfWeekKey.MON
        Calendar.TUESDAY -> DayOfWeekKey.TUE
        Calendar.WEDNESDAY -> DayOfWeekKey.WED
        Calendar.THURSDAY -> DayOfWeekKey.THU
        Calendar.FRIDAY -> DayOfWeekKey.FRI
        Calendar.SATURDAY -> DayOfWeekKey.SAT
        else -> DayOfWeekKey.SUN
    }
}
