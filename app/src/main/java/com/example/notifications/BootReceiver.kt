package com.example.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.alarm.WakeAlarmConfigStore
import com.example.alarm.WakeAlarmScheduler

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
            val alarmCfg = alarmStore.loadSync()
            WakeAlarmScheduler.syncAndPersist(context, alarmStore, alarmCfg)
        }
    }
}
