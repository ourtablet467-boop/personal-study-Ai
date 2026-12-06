package com.example.alarm

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Foreground mediaPlayback service keeping the NOVA 25-minute wake alarm, ambient light monitoring,
 * darkness reminder loop, and audio/music playback alive reliably when backgrounded or screen-locked.
 */
class WakeRoutineForegroundService : Service() {

    companion object {
        const val ACTION_START_ALARM = "com.example.action.WAKE_FGS_START_ALARM"
        const val ACTION_START_LIGHT_ROUTINE = "com.example.action.WAKE_FGS_START_LIGHT"
        const val ACTION_MANUAL_CONFIRM = "com.example.action.WAKE_FGS_MANUAL_CONFIRM"
        const val ACTION_STOP_ROUTINE = "com.example.action.WAKE_FGS_STOP"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_TRIGGER_EPOCH_MS = "extra_trigger_epoch_ms"
        const val EXTRA_MESSAGE_TEXT = "extra_message_text"
        const val EXTRA_MESSAGE_STYLE = "extra_message_style"

        private val _liveSnapshot = MutableStateFlow<LightRoutineSnapshot?>(null)
        val liveSnapshot: StateFlow<LightRoutineSnapshot?> = _liveSnapshot.asStateFlow()

        private val _activeTriggerEpochMs = MutableStateFlow(0L)
        val activeTriggerEpochMs: StateFlow<Long> = _activeTriggerEpochMs.asStateFlow()

        private val _fgsStartError = MutableStateFlow<String?>(null)
        val fgsStartError: StateFlow<String?> = _fgsStartError.asStateFlow()

        private val _queuedOccurrences = MutableStateFlow<List<QueuedWakeOccurrence>>(emptyList())
        val queuedOccurrences: StateFlow<List<QueuedWakeOccurrence>> = _queuedOccurrences.asStateFlow()

        data class RecoveryResolution(
            val action: String,
            val alarmId: String,
            val triggerEpochMs: Long,
            val shouldStopImmediately: Boolean = false
        )

        /**
         * Resolves intent or null-intent OS restart parameters strictly against persisted active routine state.
         */
        fun resolveCommandParameters(
            intentAction: String?,
            intentAlarmId: String?,
            intentTriggerEpochMs: Long,
            persisted: LightRoutinePersistedState?,
            nowEpochMs: Long = System.currentTimeMillis()
        ): RecoveryResolution {
            if (intentAction != null) {
                val safeId = intentAlarmId?.takeIf { it.isNotBlank() }
                    ?: persisted?.alarmId?.takeIf { it.isNotBlank() }
                    ?: "primary"
                val safeTrigger = when {
                    intentTriggerEpochMs > 0L -> intentTriggerEpochMs
                    persisted != null && persisted.alarmId == safeId && persisted.triggerEpochMs > 0L -> persisted.triggerEpochMs
                    else -> nowEpochMs
                }
                return RecoveryResolution(
                    action = intentAction,
                    alarmId = safeId,
                    triggerEpochMs = safeTrigger,
                    shouldStopImmediately = false
                )
            }
            // OS START_STICKY process restart (intent == null): NEVER reset blindly to loud "primary"
            if (persisted == null ||
                persisted.completed ||
                persisted.protocolState == WakeProtocolState.EMERGENCY_OVERRIDE ||
                persisted.protocolState == WakeProtocolState.IDLE
            ) {
                return RecoveryResolution(
                    action = ACTION_STOP_ROUTINE,
                    alarmId = persisted?.alarmId ?: "primary",
                    triggerEpochMs = 0L,
                    shouldStopImmediately = true
                )
            }
            val resumeAction = when {
                persisted.protocolState == WakeProtocolState.RINGING &&
                    persisted.confirmedElapsedMs == 0L &&
                    !persisted.manuallyConfirmed -> ACTION_START_ALARM
                else -> ACTION_START_LIGHT_ROUTINE
            }
            return RecoveryResolution(
                action = resumeAction,
                alarmId = persisted.alarmId.ifBlank { "primary" },
                triggerEpochMs = persisted.triggerEpochMs.takeIf { it > 0L } ?: nowEpochMs,
                shouldStopImmediately = false
            )
        }

        fun refreshQueuedOccurrences(context: Context, known: List<QueuedWakeOccurrence>? = null) {
            _queuedOccurrences.value = known ?: WakeOccurrenceQueueStore(context).loadQueued()
        }

        fun clearQueuedOccurrences(context: Context) {
            val qStore = WakeOccurrenceQueueStore(context)
            qStore.loadQueued().forEach { WakeAlarmScheduler.dismissQueuedNotification(context, it.alarmId) }
            qStore.clearAll()
            _queuedOccurrences.value = emptyList()
        }

        fun clearFgsError() {
            _fgsStartError.value = null
        }

        fun startAlarmForeground(
            context: Context,
            alarmId: String,
            triggerEpochMs: Long,
            messageText: String,
            messageStyle: String
        ): Boolean {
            val intent = Intent(context, WakeRoutineForegroundService::class.java).apply {
                action = ACTION_START_ALARM
                putExtra(EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_TRIGGER_EPOCH_MS, triggerEpochMs)
                putExtra(EXTRA_MESSAGE_TEXT, messageText)
                putExtra(EXTRA_MESSAGE_STYLE, messageStyle)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onSuccess {
                _fgsStartError.value = null
            }.onFailure { err ->
                _fgsStartError.value = "Foreground alarm start blocked: ${err.localizedMessage ?: err::class.simpleName}"
            }.isSuccess
        }

        fun startLightRoutine(context: Context, alarmId: String, triggerEpochMs: Long): Boolean {
            val intent = Intent(context, WakeRoutineForegroundService::class.java).apply {
                action = ACTION_START_LIGHT_ROUTINE
                putExtra(EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_TRIGGER_EPOCH_MS, triggerEpochMs)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onSuccess {
                _fgsStartError.value = null
            }.onFailure { err ->
                _fgsStartError.value = "Foreground light routine blocked: ${err.localizedMessage ?: err::class.simpleName}"
            }.isSuccess
        }

        fun confirmManually(context: Context, alarmId: String, triggerEpochMs: Long): Boolean {
            val intent = Intent(context, WakeRoutineForegroundService::class.java).apply {
                action = ACTION_MANUAL_CONFIRM
                putExtra(EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_TRIGGER_EPOCH_MS, triggerEpochMs)
            }
            return runCatching {
                context.startService(intent)
            }.onSuccess {
                _fgsStartError.value = null
            }.onFailure { err ->
                _fgsStartError.value = "Manual confirm service error: ${err.localizedMessage ?: err::class.simpleName}"
            }.isSuccess
        }

        fun stopService(context: Context) {
            _liveSnapshot.value = null
            _activeTriggerEpochMs.value = 0L
            runCatching {
                context.stopService(Intent(context, WakeRoutineForegroundService::class.java))
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sensorJob: Job? = null
    private var tickJob: Job? = null
    private var tracker: LightConfirmationTracker? = null
    private var activeConfig: WakeAlarmConfig = WakeAlarmConfig()
    private var activeTriggerMs: Long = 0L
    private var activeMessage: String = ""
    private var activeStyle: String = ""
    private var lightRoutineStarted: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val routineStore = WakeLightRoutineStore(this)
        val persisted = routineStore.loadActive()
        val resolved = resolveCommandParameters(
            intentAction = intent?.action,
            intentAlarmId = intent?.getStringExtra(EXTRA_ALARM_ID),
            intentTriggerEpochMs = intent?.getLongExtra(EXTRA_TRIGGER_EPOCH_MS, 0L) ?: 0L,
            persisted = persisted
        )
        if (resolved.action == ACTION_STOP_ROUTINE || resolved.shouldStopImmediately) {
            stopAllMonitors()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val action = resolved.action
        val store = WakeAlarmConfigStore(this)
        val alarmId = resolved.alarmId
        val loadedConfig = store.getAlarm(alarmId) ?: store.loadSync(alarmId)
        val triggerMs = resolved.triggerEpochMs.takeIf { it > 0L }
            ?: activeTriggerMs.takeIf { it > 0L }
            ?: System.currentTimeMillis()

        val msg = intent?.getStringExtra(EXTRA_MESSAGE_TEXT).orEmpty().ifBlank {
            activeMessage.ifBlank { WakeAlarmMessages.resolveAlarmMessageOffline(loadedConfig).text }
        }
        val style = intent?.getStringExtra(EXTRA_MESSAGE_STYLE).orEmpty().ifBlank {
            activeStyle.ifBlank { loadedConfig.style.label }
        }

        activeConfig = loadedConfig
        activeTriggerMs = triggerMs
        activeMessage = msg
        activeStyle = style
        _activeTriggerEpochMs.value = triggerMs
        refreshQueuedOccurrences(this)

        WakeAlarmReceiver.ensureChannel(this)
        val notif = buildNotification(loadedConfig, _liveSnapshot.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                WakeAlarmReceiver.NOTIF_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(WakeAlarmReceiver.NOTIF_ID, notif)
        }

        if (tracker == null || tracker?.snapshot()?.alarmId != loadedConfig.alarmId) {
            val hasSensor = WakeLightSensorReader.hasAmbientLightSensor(this)
            val created = LightConfirmationTracker(
                alarmId = loadedConfig.alarmId,
                thresholdLux = loadedConfig.lightThresholdLux,
                requiredMinutes = loadedConfig.lightRoutineMinutes,
                gracePeriodMs = 8_000L,
                sensorAvailable = hasSensor
            )
            routineStore.loadForTrigger(triggerMs, loadedConfig.alarmId)?.let { saved ->
                created.restoreState(saved)
                if (saved.confirmedElapsedMs > 0L ||
                    saved.manuallyConfirmed ||
                    saved.protocolState == WakeProtocolState.LIGHT_ROUTINE_ACTIVE ||
                    saved.protocolState == WakeProtocolState.LIGHT_TOO_LOW_GRACE ||
                    saved.protocolState == WakeProtocolState.DARKNESS_REMINDER
                ) {
                    lightRoutineStarted = true
                }
            }
            tracker = created
            _liveSnapshot.value = created.snapshot()
        }

        when (action) {
            ACTION_START_ALARM -> {
                WakeAlarmPlaybackController.onAlarmTriggered(this, triggerMs, loadedConfig)
            }
            ACTION_START_LIGHT_ROUTINE -> {
                lightRoutineStarted = true
                tracker?.onMonitoringResumed(System.currentTimeMillis())
                val snap = tracker?.snapshot()
                if (snap?.alarmRetriggeredByDarkness == true ||
                    snap?.protocolState == WakeProtocolState.DARKNESS_REMINDER
                ) {
                    WakeAlarmPlaybackController.onDarknessRetrigger(this, triggerMs, loadedConfig)
                } else {
                    WakeAlarmPlaybackController.transitionToLightAmbience(this, triggerMs, loadedConfig)
                }
                routineStore.save((tracker?.exportState(triggerMs) ?: LightRoutinePersistedState(alarmId = loadedConfig.alarmId, triggerEpochMs = triggerMs)).copy(
                    protocolState = snap?.protocolState ?: WakeProtocolState.WAITING_FOR_LIGHT_CONFIRMATION
                ))
                ensureMonitoringLoops()
            }
            ACTION_MANUAL_CONFIRM -> {
                lightRoutineStarted = true
                val snap = tracker?.confirmManually(System.currentTimeMillis())
                if (snap != null) {
                    _liveSnapshot.value = snap
                }
                tracker?.exportState(triggerMs)?.let { routineStore.save(it) }
                WakeAlarmPlaybackController.transitionToLightAmbience(this, triggerMs, loadedConfig)
                ensureMonitoringLoops()
            }
        }

        updateNotification(loadedConfig, _liveSnapshot.value)
        return START_STICKY
    }

    private fun ensureMonitoringLoops() {
        val currentTracker = tracker ?: return
        val routineStore = WakeLightRoutineStore(this)
        val hasSensor = WakeLightSensorReader.hasAmbientLightSensor(this)

        if (hasSensor && sensorJob?.isActive != true) {
            sensorJob = serviceScope.launch {
                WakeLightSensorReader.observeLux(this@WakeRoutineForegroundService).collect { lux ->
                    val next = currentTracker.onLuxSample(lux, System.currentTimeMillis())
                    handleTrackerSnapshot(next, routineStore)
                }
            }
        }

        if (tickJob?.isActive != true) {
            tickJob = serviceScope.launch {
                while (isActive) {
                    delay(1_000L)
                    val next = currentTracker.onTimerTick(System.currentTimeMillis())
                    handleTrackerSnapshot(next, routineStore)
                }
            }
        }
    }

    private fun handleTrackerSnapshot(next: LightRoutineSnapshot, routineStore: WakeLightRoutineStore) {
        _liveSnapshot.value = next
        if (activeConfig.lightRoutineEnabled) {
            tracker?.exportState(activeTriggerMs)?.let { routineStore.save(it) }
        }
        if (next.completed) {
            WakeAlarmPlaybackController.completeRoutine(this)
            routineStore.clear()
            WakeAlarmConfigStore(this).setSnoozeCount(activeConfig.alarmId, 0)
            stopAllMonitors()
            updateNotification(activeConfig, next)
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
            return
        }

        if (next.alarmRetriggeredByDarkness) {
            WakeAlarmPlaybackController.onDarknessRetrigger(this, activeTriggerMs, activeConfig)
        } else if (next.isLightBrightEnough &&
            WakeAlarmPlaybackController.currentPhase == WakeAudioPhase.DARKNESS_REMINDER
        ) {
            WakeAlarmPlaybackController.transitionToLightAmbience(this, activeTriggerMs, activeConfig)
        }
        updateNotification(activeConfig, next)
    }

    private fun updateNotification(config: WakeAlarmConfig, snapshot: LightRoutineSnapshot?) {
        if (!WakeAlarmReceiver.hasPostNotificationPermission(this)) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            nm.notify(WakeAlarmReceiver.NOTIF_ID, buildNotification(config, snapshot))
        }
    }

    private fun buildNotification(
        config: WakeAlarmConfig,
        snapshot: LightRoutineSnapshot?
    ): Notification {
        val launchIntent = WakeAlarmActivity.createLaunchIntent(
            context = this,
            alarmId = config.alarmId,
            isPreview = false,
            messageText = activeMessage,
            messageStyle = activeStyle
        ).apply {
            putExtra(WakeAlarmActivity.EXTRA_TRIGGER_EPOCH_MS, activeTriggerMs)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        val openPi = PendingIntent.getActivity(
            this,
            WakeAlarmScheduler.requestCodeForShow(config.alarmId),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = when {
            snapshot == null || !lightRoutineStarted -> activeMessage.ifBlank {
                "Open NOVA Wake Routine to begin room light verification."
            }
            snapshot.completed -> "Wake routine complete! Audio stopped."
            snapshot.alarmRetriggeredByDarkness -> "Room light is too low (${snapshot.currentLux.roundToInt()} lx) — turn lights back on to resume!"
            snapshot.isInGraceWindow -> "Room light low — ${snapshot.graceRemainingSec}s before darkness reminder"
            snapshot.isLightBrightEnough -> {
                val rem = snapshot.remainingSeconds
                "Light verified • %02d:%02d remaining (%d lx)".format(rem / 60, rem % 60, snapshot.currentLux.roundToInt())
            }
            else -> "Waiting for room light >= ${config.lightThresholdLux.roundToInt()} lx..."
        }

        val builder = NotificationCompat.Builder(this, WakeAlarmReceiver.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("NOVA Wake Routine • ${config.label}")
            .setContentText(statusText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(statusText))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(snapshot?.completed != true)
            .setOnlyAlertOnce(snapshot?.alarmRetriggeredByDarkness != true)
            .setFullScreenIntent(openPi, true)
            .setContentIntent(openPi)
            .addAction(0, "Open Routine", openPi)

        val snoozesUsed = WakeAlarmConfigStore(this).getSnoozeCount(config.alarmId)
        if (snoozesUsed < config.maxSnoozes && snapshot?.completed != true && !lightRoutineStarted) {
            val snoozeIntent = Intent(this, WakeAlarmReceiver::class.java).apply {
                action = WakeAlarmScheduler.ACTION_SNOOZE_ALARM
                putExtra(WakeAlarmScheduler.EXTRA_ALARM_ID, config.alarmId)
            }
            val snoozePi = PendingIntent.getBroadcast(
                this,
                WakeAlarmScheduler.requestCodeForSnooze(config.alarmId) + 100,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Snooze ${config.snoozeMinutes}m", snoozePi)
        }
        return builder.build()
    }

    private fun stopAllMonitors() {
        sensorJob?.cancel()
        sensorJob = null
        tickJob?.cancel()
        tickJob = null
        tracker?.onMonitoringPaused()
    }

    override fun onDestroy() {
        stopAllMonitors()
        serviceScope.cancel()
        super.onDestroy()
    }
}
