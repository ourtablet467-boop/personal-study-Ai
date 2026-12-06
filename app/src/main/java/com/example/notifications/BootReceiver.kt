package com.example.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.alarm.WakeAlarmConfigStore
import com.example.alarm.WakeAlarmScheduler
import com.example.alarm.WakeLightRoutineStore
import com.example.alarm.WakeProtocolState

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val relevant = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED

        if (relevant) {
            val manager = NovaNotificationManager(context)
            val cfg = manager.loadPreferences()
            manager.syncWorkSchedule(cfg.remindersEnabled)

            val alarmStore = WakeAlarmConfigStore(context)
            WakeAlarmScheduler.syncAllAlarms(context, alarmStore)

            // If a wake routine was interrupted mid-countdown by reboot, keep progress safe without falsely advancing time.
            val routineStore = WakeLightRoutineStore(context)
            val active = routineStore.loadActive()
            if (active != null &&
                !active.completed &&
                active.protocolState != WakeProtocolState.EMERGENCY_OVERRIDE
            ) {
                routineStore.save(active.copy(interruptedByReboot = true))
            }
        }
    }
}
