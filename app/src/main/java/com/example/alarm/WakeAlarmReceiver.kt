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
        val intentAction = intent?.action ?: WakeAlarmScheduler.ACTION_TRIGGER_ALARM
        val alarmId = intent?.getStringExtra(WakeAlarmScheduler.EXTRA_ALARM_ID)
            ?.takeIf { it.isNotBlank() }
            ?: "primary"

        when (intentAction) {
            WakeAlarmScheduler.ACTION_DISMISS_ALARM -> {
                WakeRoutineForegroundService.stopService(context)
                WakeAlarmPlaybackController.stopAll(context)
                WakeAlarmScheduler.dismissActiveNotification(context)
                WakeLightRoutineStore(context).clear()
                WakeAlarmConfigStore(context).setSnoozeCount(alarmId, 0)
                return
            }

            WakeAlarmScheduler.ACTION_SNOOZE_ALARM -> {
                WakeRoutineForegroundService.stopService(context)
                WakeAlarmPlaybackController.stopAll(context)
                WakeAlarmScheduler.dismissActiveNotification(context)
                WakeLightRoutineStore(context).clear()
                val store = WakeAlarmConfigStore(context)
                val cfg = store.getAlarm(alarmId) ?: store.loadSync(alarmId)
                val snoozed = store.getSnoozeCount(alarmId)
                if (snoozed < cfg.maxSnoozes) {
                    store.setSnoozeCount(alarmId, snoozed + 1)
                    WakeAlarmScheduler.scheduleSnooze(context, cfg.alarmId, cfg.snoozeMinutes, cfg.label)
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
            val current = store.getAlarm(alarmId) ?: store.loadSync(alarmId)
            if (!isSnooze && !current.enabled) {
                WakeAlarmScheduler.cancelAlarm(context, current.alarmId)
                return
            }

            if (!isSnooze) {
                store.setSnoozeCount(current.alarmId, 0)
            }
            val updated = store.advanceRotation(current.alarmId)

            if (!isSnooze) {
                if (updated.repeatDays.isNotEmpty() && updated.enabled) {
                    WakeAlarmScheduler.syncAndPersist(context, store, updated)
                } else if (updated.repeatDays.isEmpty()) {
                    store.saveAlarmSync(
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

            // Simultaneous alarm occurrence policy: never overwrite an active different wake routine!
            val routineStore = WakeLightRoutineStore(context)
            val existingRoutine = routineStore.loadActive()
            val activeOwnerId = WakeRoutineForegroundService.liveSnapshot.value?.alarmId
                ?: existingRoutine?.alarmId
            val hasRunningRoutine = existingRoutine != null &&
                !existingRoutine.completed &&
                existingRoutine.protocolState != WakeProtocolState.EMERGENCY_OVERRIDE &&
                existingRoutine.protocolState != WakeProtocolState.IDLE
            if (hasRunningRoutine && !activeOwnerId.isNullOrBlank() && activeOwnerId != updated.alarmId) {
                val queued = WakeOccurrenceQueueStore(context).enqueue(
                    QueuedWakeOccurrence(
                        alarmId = updated.alarmId,
                        label = updated.label,
                        triggerEpochMs = triggerEpochMs,
                        isSnooze = isSnooze,
                        messageText = msgItem.text,
                        messageStyle = msgItem.style.label
                    )
                )
                WakeRoutineForegroundService.refreshQueuedOccurrences(context, queued)
                postQueuedAlarmNotification(context, updated, activeOwnerId, msgItem.text)
                return
            }

            // Persist active alarm occurrence immediately so OS START_STICKY recovery never falls back to "primary"
            routineStore.save(
                LightRoutinePersistedState(
                    alarmId = updated.alarmId,
                    triggerEpochMs = triggerEpochMs,
                    confirmedElapsedMs = 0L,
                    protocolState = WakeProtocolState.RINGING
                )
            )
            WakeAlarmScheduler.dismissQueuedNotification(context, updated.alarmId)

            WakeAlarmPlaybackController.onAlarmTriggered(
                context = context,
                triggerEpochMs = triggerEpochMs,
                config = updated
            )

            ensureChannel(context)
            WakeRoutineForegroundService.startAlarmForeground(
                context = context,
                alarmId = updated.alarmId,
                triggerEpochMs = triggerEpochMs,
                messageText = msgItem.text,
                messageStyle = msgItem.style.label
            )

            val launchIntent = WakeAlarmActivity.createLaunchIntent(
                context = context,
                alarmId = updated.alarmId,
                isPreview = false,
                messageText = msgItem.text,
                messageStyle = msgItem.style.label
            ).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
                putExtra(WakeAlarmActivity.EXTRA_TRIGGER_EPOCH_MS, triggerEpochMs)
                putExtra(WakeAlarmActivity.EXTRA_IS_SNOOZE, isSnooze)
            }

            val fullScreenPi = PendingIntent.getActivity(
                context,
                WakeAlarmScheduler.requestCodeForShow(updated.alarmId),
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Notification deliberately omits a 1-tap Dismiss button; user opens routine or uses limited Snooze.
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
                .addAction(0, "Open Wake Routine", fullScreenPi)

            val snoozeCount = store.getSnoozeCount(updated.alarmId)
            if (snoozeCount < updated.maxSnoozes) {
                val snoozePi = PendingIntent.getBroadcast(
                    context,
                    WakeAlarmScheduler.requestCodeForSnooze(updated.alarmId),
                    Intent(context, WakeAlarmReceiver::class.java).apply {
                        action = WakeAlarmScheduler.ACTION_SNOOZE_ALARM
                        putExtra(WakeAlarmScheduler.EXTRA_ALARM_ID, updated.alarmId)
                    },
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

    private fun postQueuedAlarmNotification(
        context: Context,
        queuedConfig: WakeAlarmConfig,
        activeOwnerAlarmId: String,
        messageText: String
    ) {
        if (!hasPostNotificationPermission(context)) return
        ensureChannel(context)
        val openPi = PendingIntent.getActivity(
            context,
            WakeAlarmScheduler.requestCodeForShow(queuedConfig.alarmId),
            WakeAlarmActivity.createLaunchIntent(
                context = context,
                alarmId = activeOwnerAlarmId,
                isPreview = false
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Queued Alarm • ${queuedConfig.label} (${queuedConfig.formattedTime()})")
            .setContentText("Another NOVA wake routine is active — queued cleanly without overlapping audio. $messageText")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "\"${queuedConfig.label}\" fired while an active wake routine ($activeOwnerAlarmId) is already running. Audio was preserved and this alarm was queued."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            nm.notify(WakeAlarmScheduler.notificationIdForAlarm(queuedConfig.alarmId), notif)
        }
    }
}
