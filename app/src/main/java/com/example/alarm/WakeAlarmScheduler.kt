package com.example.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.MainActivity
import com.example.model.DayOfWeekKey
import java.util.Calendar

data class WakeAlarmScheduleResult(
    val scheduled: Boolean,
    val exactUsed: Boolean,
    val triggerAtEpochMs: Long
)

object WakeAlarmScheduler {

    private const val REQ_PRIMARY_ALARM = 7401
    private const val REQ_SNOOZE_ALARM = 7402
    const val ACTION_TRIGGER_ALARM = "com.example.action.NOVA_WAKE_ALARM"
    const val ACTION_DISMISS_ALARM = "com.example.action.NOVA_WAKE_DISMISS"
    const val ACTION_SNOOZE_ALARM = "com.example.action.NOVA_WAKE_SNOOZE"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_ALARM_LABEL = "extra_alarm_label"
    const val EXTRA_OPEN_ALARM_SETTINGS = "extra_open_alarm_settings"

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

    fun syncSchedule(context: Context, config: WakeAlarmConfig): WakeAlarmScheduleResult {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return WakeAlarmScheduleResult(scheduled = false, exactUsed = false, triggerAtEpochMs = 0L)

        val pi = alarmPendingIntent(context, REQ_PRIMARY_ALARM, isSnooze = false, label = config.label)
        am.cancel(pi)

        if (!config.enabled) {
            am.cancel(alarmPendingIntent(context, REQ_SNOOZE_ALARM, isSnooze = true, label = config.label))
            dismissActiveNotification(context)
            return WakeAlarmScheduleResult(scheduled = false, exactUsed = false, triggerAtEpochMs = 0L)
        }

        val triggerAt = computeNextTriggerMillis(config)
        var exactActuallyUsed = false
        if (canScheduleExactAlarms(context)) {
            val exactAttempt = runCatching {
                val showIntent = PendingIntent.getActivity(
                    context,
                    7400,
                    Intent(context, MainActivity::class.java).apply {
                        putExtra(EXTRA_OPEN_ALARM_SETTINGS, true)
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
            scheduled = true,
            exactUsed = exactActuallyUsed,
            triggerAtEpochMs = triggerAt
        )
    }

    fun syncAndPersist(
        context: Context,
        store: WakeAlarmConfigStore,
        config: WakeAlarmConfig = store.loadSync()
    ): WakeAlarmScheduleResult {
        val res = syncSchedule(context, config)
        store.saveSync(
            config.copy(
                nextTriggerEpochMs = if (res.scheduled) res.triggerAtEpochMs else 0L,
                exactScheduleUsed = res.scheduled && res.exactUsed
            )
        )
        return res
    }

    fun scheduleSnooze(context: Context, snoozeMinutes: Int, label: String): Long {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return 0L
        val triggerAt = System.currentTimeMillis() + snoozeMinutes.coerceIn(1, 30) * 60_000L
        val pi = alarmPendingIntent(context, REQ_SNOOZE_ALARM, isSnooze = true, label = label)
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

    fun cancelAll(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(alarmPendingIntent(context, REQ_PRIMARY_ALARM, isSnooze = false, label = ""))
        am.cancel(alarmPendingIntent(context, REQ_SNOOZE_ALARM, isSnooze = true, label = ""))
        dismissActiveNotification(context)
    }

    fun dismissActiveNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(WakeAlarmReceiver.NOTIF_ID)
    }

    private fun alarmPendingIntent(
        context: Context,
        requestCode: Int,
        isSnooze: Boolean,
        label: String
    ): PendingIntent {
        val intent = Intent(context, WakeAlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
            putExtra(EXTRA_ALARM_LABEL, label)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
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
