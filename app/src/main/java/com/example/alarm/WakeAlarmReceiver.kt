package com.example.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.R

class WakeAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "nova_wake_alarm_channel"
        const val NOTIF_ID = 7901

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "NOVA Wake-Up Routine Alarm",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Morning wake-up alarm and room light confirmation reminder"
                    enableVibration(true)
                    setBypassDnd(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nova:wake_alarm_lock")
        wakeLock?.acquire(45_000L)

        try {
            val store = WakeAlarmConfigStore(context)
            val isSnooze = intent?.getBooleanExtra(WakeAlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false
            if (!isSnooze) {
                store.setSnoozeCount(0)
            }
            val updated = store.advanceRotation()

            // Reschedule next repeating alarm (or turn off one-shot non-repeating alarm)
            if (!isSnooze) {
                if (updated.repeatDays.isNotEmpty() && updated.enabled) {
                    WakeAlarmScheduler.syncSchedule(context, updated)
                } else if (updated.repeatDays.isEmpty()) {
                    store.saveSync(updated.copy(enabled = false))
                }
            }

            ensureChannel(context)
            val msgItem = WakeAlarmMessages.resolveAlarmMessageOffline(updated)

            val launchIntent = Intent(context, WakeAlarmActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
                putExtra(WakeAlarmActivity.EXTRA_MESSAGE_TEXT, msgItem.text)
                putExtra(WakeAlarmActivity.EXTRA_MESSAGE_STYLE, msgItem.style.label)
            }

            val fullScreenPi = PendingIntent.getActivity(
                context,
                7902,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("NOVA Wake Routine • ${updated.label}")
                .setContentText(msgItem.text)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setFullScreenIntent(fullScreenPi, true)
                .setContentIntent(fullScreenPi)
                .build()

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(NOTIF_ID, notif)

            runCatching {
                context.startActivity(launchIntent)
            }
        } finally {
            if (wakeLock?.isHeld == true) {
                wakeLock.release()
            }
        }
    }
}
