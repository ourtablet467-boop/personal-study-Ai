package com.example.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R

class WakeAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "nova_wake_alarm_channel"
        const val NOTIF_ID = 7901
        private const val REQ_FULLSCREEN = 7902
        private const val REQ_DISMISS = 7903
        private const val REQ_SNOOZE = 7904

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "NOVA Wake-Up Routine Alarm",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Morning wake-up alarm and room light confirmation reminder"
                    // Audio is managed gently by WakeMusicSynthesizer without forcing system volume
                    setSound(null, null)
                    enableVibration(false)
                    setBypassDnd(true)
                }
                nm.createNotificationChannel(channel)
            }
        }

        fun hasPostNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: WakeAlarmScheduler.ACTION_TRIGGER_ALARM
        when (action) {
            WakeAlarmScheduler.ACTION_DISMISS_ALARM -> {
                WakeAlarmPlaybackController.stopAll(context)
                WakeAlarmScheduler.dismissActiveNotification(context)
                WakeLightRoutineStore(context).clear()
                WakeAlarmConfigStore(context).setSnoozeCount(0)
                return
            }

            WakeAlarmScheduler.ACTION_SNOOZE_ALARM -> {
                WakeAlarmPlaybackController.stopAll(context)
                WakeAlarmScheduler.dismissActiveNotification(context)
                WakeLightRoutineStore(context).clear()
                val store = WakeAlarmConfigStore(context)
                val cfg = store.loadSync()
                val snoozed = store.getSnoozeCount()
                if (snoozed < cfg.maxSnoozes) {
                    store.setSnoozeCount(snoozed + 1)
                    WakeAlarmScheduler.scheduleSnooze(context, cfg.snoozeMinutes, cfg.label)
                }
                return
            }
        }

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nova:wake_alarm_lock")
        wakeLock?.acquire(45_000L)

        try {
            val store = WakeAlarmConfigStore(context)
            val isSnooze = intent?.getBooleanExtra(WakeAlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false
            val current = store.loadSync()
            if (!isSnooze && !current.enabled) {
                WakeAlarmScheduler.cancelAll(context)
                return
            }

            if (!isSnooze) {
                store.setSnoozeCount(0)
                WakeLightRoutineStore(context).clear()
            }
            val updated = store.advanceRotation()

            if (!isSnooze) {
                if (updated.repeatDays.isNotEmpty() && updated.enabled) {
                    WakeAlarmScheduler.syncAndPersist(context, store, updated)
                } else if (updated.repeatDays.isEmpty()) {
                    store.saveSync(
                        updated.copy(
                            enabled = false,
                            nextTriggerEpochMs = 0L,
                            exactScheduleUsed = false
                        )
                    )
                }
            }

            val triggerEpochMs = System.currentTimeMillis()
            val msgItem = WakeAlarmMessages.resolveAlarmMessageOffline(updated)

            WakeAlarmPlaybackController.startAlert(
                context = context,
                track = updated.musicTrack,
                volumePercent = updated.musicVolumePercent,
                musicEnabled = updated.musicEnabled,
                vibrationEnabled = updated.vibrationEnabled,
                isAlertRingMode = true
            )

            ensureChannel(context)

            val launchIntent = Intent(context, WakeAlarmActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
                putExtra(WakeAlarmActivity.EXTRA_TRIGGER_EPOCH_MS, triggerEpochMs)
                putExtra(WakeAlarmActivity.EXTRA_IS_SNOOZE, isSnooze)
                putExtra(WakeAlarmActivity.EXTRA_IS_PREVIEW, false)
                putExtra(WakeAlarmActivity.EXTRA_MESSAGE_TEXT, msgItem.text)
                putExtra(WakeAlarmActivity.EXTRA_MESSAGE_STYLE, msgItem.style.label)
            }

            val fullScreenPi = PendingIntent.getActivity(
                context,
                REQ_FULLSCREEN,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val dismissPi = PendingIntent.getBroadcast(
                context,
                REQ_DISMISS,
                Intent(context, WakeAlarmReceiver::class.java).setAction(WakeAlarmScheduler.ACTION_DISMISS_ALARM),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("NOVA Wake Routine • ${updated.label}")
                .setContentText(msgItem.text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(msgItem.text))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setOngoing(true)
                .setAutoCancel(false)
                .setFullScreenIntent(fullScreenPi, true)
                .setContentIntent(fullScreenPi)
                .addAction(0, "Dismiss", dismissPi)

            val snoozeCount = store.getSnoozeCount()
            if (snoozeCount < updated.maxSnoozes) {
                val snoozePi = PendingIntent.getBroadcast(
                    context,
                    REQ_SNOOZE,
                    Intent(context, WakeAlarmReceiver::class.java).setAction(WakeAlarmScheduler.ACTION_SNOOZE_ALARM),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "Snooze ${updated.snoozeMinutes}m", snoozePi)
            }

            if (hasPostNotificationPermission(context)) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                runCatching {
                    nm?.notify(NOTIF_ID, builder.build())
                }
            }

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
