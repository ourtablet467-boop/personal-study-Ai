package com.example.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.R
import com.example.model.AppLanguage
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaCharacter
import com.example.ui.theme.SproutTheme
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class WakeAlarmActivity : ComponentActivity() {

    companion object {
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_TRIGGER_EPOCH_MS = "extra_trigger_epoch_ms"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
        const val EXTRA_IS_PREVIEW = "extra_is_preview"
        const val EXTRA_MESSAGE_TEXT = "extra_message_text"
        const val EXTRA_MESSAGE_STYLE = "extra_message_style"

        fun createLaunchIntent(
            context: Context,
            alarmId: String = "primary",
            isPreview: Boolean = false,
            messageText: String? = null,
            messageStyle: String? = null
        ): Intent = Intent(context, WakeAlarmActivity::class.java).apply {
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_IS_PREVIEW, isPreview)
            putExtra(EXTRA_TRIGGER_EPOCH_MS, if (isPreview) -1L else System.currentTimeMillis())
            if (!messageText.isNullOrBlank()) putExtra(EXTRA_MESSAGE_TEXT, messageText)
            if (!messageStyle.isNullOrBlank()) putExtra(EXTRA_MESSAGE_STYLE, messageStyle)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val store = WakeAlarmConfigStore(this)
        val routineStore = WakeLightRoutineStore(this)
        val alarmId = intent?.getStringExtra(EXTRA_ALARM_ID)?.takeIf { it.isNotBlank() } ?: "primary"
        val config = store.getAlarm(alarmId) ?: store.loadSync(alarmId)
        val isPreview = intent?.getBooleanExtra(EXTRA_IS_PREVIEW, false) ?: false
        val isSnooze = intent?.getBooleanExtra(EXTRA_IS_SNOOZE, false) ?: false
        val triggerEpochMs = intent?.getLongExtra(EXTRA_TRIGGER_EPOCH_MS, System.currentTimeMillis())
            ?: System.currentTimeMillis()
        val resolvedOffline = WakeAlarmMessages.resolveAlarmMessageOffline(config)
        val initialMessage = intent?.getStringExtra(EXTRA_MESSAGE_TEXT).orEmpty().ifBlank { resolvedOffline.text }
        val initialStyle = intent?.getStringExtra(EXTRA_MESSAGE_STYLE).orEmpty().ifBlank { config.style.label }
        val hasLightSensor = WakeLightSensorReader.hasAmbientLightSensor(this)

        if (!isPreview) {
            WakeAlarmPlaybackController.ensureActivitySynced(this, triggerEpochMs, config)
            WakeRoutineForegroundService.startAlarmForeground(
                context = this,
                alarmId = config.alarmId,
                triggerEpochMs = triggerEpochMs,
                messageText = initialMessage,
                messageStyle = initialStyle
            )
        }

        setContent {
            val isBangla = config.language == AppLanguage.BN
            val serviceSnap by WakeRoutineForegroundService.liveSnapshot.collectAsStateWithLifecycle()
            val fgsError by WakeRoutineForegroundService.fgsStartError.collectAsStateWithLifecycle()
            val queuedAlarms by WakeRoutineForegroundService.queuedOccurrences.collectAsStateWithLifecycle()
            SproutTheme(darkTheme = true, isBangla = isBangla) {
                WakeAlarmScreen(
                    config = config,
                    initialMessage = initialMessage,
                    initialStyleLabel = initialStyle,
                    isPreview = isPreview,
                    isSnooze = isSnooze,
                    triggerEpochMs = triggerEpochMs,
                    snoozeCountUsed = store.getSnoozeCount(config.alarmId),
                    hasLightSensor = hasLightSensor,
                    routineStore = routineStore,
                    externalSnapshot = if (isPreview) null else serviceSnap,
                    fgsErrorBanner = if (isPreview) null else fgsError,
                    queuedCount = if (isPreview) 0 else queuedAlarms.size,
                    onStartLightRoutineService = {
                        if (!isPreview) {
                            WakeRoutineForegroundService.startLightRoutine(this, config.alarmId, triggerEpochMs)
                        }
                    },
                    onManualConfirmService = {
                        if (!isPreview) {
                            WakeRoutineForegroundService.confirmManually(this, config.alarmId, triggerEpochMs)
                        }
                    },
                    onSilenceToggle = { silenced ->
                        if (isPreview) {
                            if (silenced) {
                                WakeAlarmPlaybackController.stopPreviewAudio()
                            } else {
                                WakeAlarmPlaybackController.startPreviewAudio(
                                    context = this,
                                    track = config.musicTrack,
                                    volumePercent = config.musicVolumePercent,
                                    musicEnabled = config.musicEnabled,
                                    customUriString = config.studyMusicUri.ifBlank { config.alarmSoundUri },
                                    isAlertRingMode = true
                                )
                            }
                        } else {
                            WakeAlarmPlaybackController.setMuted(this, silenced, config)
                        }
                    },
                    onSnooze = {
                        WakeRoutineForegroundService.stopService(this)
                        WakeAlarmPlaybackController.stopAll(this)
                        WakeAlarmScheduler.dismissActiveNotification(this)
                        routineStore.clear()
                        if (!isPreview) {
                            val used = store.getSnoozeCount(config.alarmId)
                            if (used < config.maxSnoozes) {
                                store.setSnoozeCount(config.alarmId, used + 1)
                                WakeAlarmScheduler.scheduleSnooze(
                                    context = this,
                                    alarmId = config.alarmId,
                                    snoozeMinutes = config.snoozeMinutes,
                                    label = config.label
                                )
                            }
                        }
                        finish()
                    },
                    onEmergencyOverride = { disableFutureRepeats ->
                        WakeRoutineForegroundService.stopService(this)
                        WakeAlarmPlaybackController.stopAll(this)
                        WakeAlarmScheduler.dismissActiveNotification(this)
                        routineStore.clear()
                        if (!isPreview) {
                            store.setSnoozeCount(config.alarmId, 0)
                            if (disableFutureRepeats) {
                                WakeAlarmScheduler.cancelAlarm(this, config.alarmId)
                                val updated = config.copy(
                                    enabled = false,
                                    nextTriggerEpochMs = 0L,
                                    exactScheduleUsed = false
                                )
                                store.saveAlarmSync(updated)
                                bestEffortSyncAlarmDisabled(updated)
                            }
                        }
                        finish()
                    },
                    onRoutineCompleted = {
                        if (isPreview) {
                            WakeAlarmPlaybackController.stopPreviewAudio()
                        } else {
                            WakeRoutineForegroundService.stopService(this)
                            WakeAlarmPlaybackController.completeRoutine(this)
                        }
                        WakeAlarmScheduler.dismissActiveNotification(this)
                        routineStore.clear()
                        if (!isPreview) {
                            store.setSnoozeCount(config.alarmId, 0)
                        }
                    },
                    onOpenNovaApp = {
                        WakeRoutineForegroundService.stopService(this)
                        WakeAlarmPlaybackController.stopAll(this)
                        WakeAlarmScheduler.dismissActiveNotification(this)
                        routineStore.clear()
                        requestDismissKeyguardIfNeeded()
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                        )
                        finish()
                    }
                )
            }
        }
    }

    private fun bestEffortSyncAlarmDisabled(updated: WakeAlarmConfig) {
        runCatching {
            val dbId = getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val store = WakeAlarmConfigStore(this)
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                store.syncToFirestore(db, updated)
            }
        }
    }

    private fun requestDismissKeyguardIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return
            if (km.isKeyguardLocked) {
                km.requestDismissKeyguard(this, null)
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            val isPreview = intent?.getBooleanExtra(EXTRA_IS_PREVIEW, false) ?: false
            if (isPreview) {
                WakeAlarmPlaybackController.stopPreviewAudio()
            } else {
                WakeAlarmPlaybackController.stopAudioOnly()
                WakeAlarmPlaybackController.stopVibration(this)
            }
        }
        super.onDestroy()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WakeAlarmScreen(
    config: WakeAlarmConfig,
    initialMessage: String,
    initialStyleLabel: String,
    isPreview: Boolean,
    isSnooze: Boolean,
    triggerEpochMs: Long,
    snoozeCountUsed: Int,
    hasLightSensor: Boolean,
    routineStore: WakeLightRoutineStore? = null,
    externalSnapshot: LightRoutineSnapshot? = null,
    fgsErrorBanner: String? = null,
    queuedCount: Int = 0,
    onStartLightRoutineService: () -> Unit = {},
    onManualConfirmService: () -> Unit = {},
    onSilenceToggle: (silenced: Boolean) -> Unit,
    onSnooze: () -> Unit,
    onEmergencyOverride: (disableFutureRepeats: Boolean) -> Unit,
    onRoutineCompleted: () -> Unit,
    onOpenNovaApp: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val isBangla = config.language == AppLanguage.BN
    var showEmergencyConfirmDialog by rememberSaveable { mutableStateOf(false) }

    var audioSilenced by rememberSaveable(triggerEpochMs, isPreview) {
        mutableStateOf(
            if (isPreview) false else WakeAlarmPlaybackController.isMutedForTrigger(triggerEpochMs)
        )
    }

    val tracker = remember(config.alarmId, config.lightThresholdLux, config.lightRoutineMinutes, hasLightSensor, triggerEpochMs) {
        LightConfirmationTracker(
            alarmId = config.alarmId,
            thresholdLux = config.lightThresholdLux,
            requiredMinutes = config.lightRoutineMinutes,
            gracePeriodMs = 8_000L,
            sensorAvailable = hasLightSensor
        ).apply {
            if (!isPreview) {
                routineStore?.loadForTrigger(triggerEpochMs, config.alarmId)?.let { saved ->
                    restoreState(saved)
                }
            }
        }
    }

    var routineStarted by rememberSaveable(triggerEpochMs, isPreview) {
        mutableStateOf(
            !config.lightRoutineEnabled ||
                tracker.snapshot().confirmedElapsedMs > 0L ||
                (externalSnapshot?.confirmedElapsedMs ?: 0L) > 0L
        )
    }
    var localSnapshot by remember(tracker) { mutableStateOf(tracker.snapshot()) }
    var previewCompletedOverride by remember { mutableStateOf(false) }

    val routineSnapshot = externalSnapshot ?: localSnapshot
    val isMorningCompleted = (config.lightRoutineEnabled && routineSnapshot.completed) || previewCompletedOverride

    // Preview audio when preview launches
    LaunchedEffect(isPreview, config.alarmSoundUri, config.alarmVolumePercent) {
        if (isPreview && !audioSilenced) {
            WakeAlarmPlaybackController.startPreviewAudio(
                context = context,
                track = WakeMusicTrack.DAWN_CHIMES,
                volumePercent = config.alarmVolumePercent,
                musicEnabled = true,
                customUriString = config.alarmSoundUri,
                isAlertRingMode = true
            )
        }
    }

    // Transition live alarm into study music once light routine starts
    LaunchedEffect(isPreview, routineStarted, config.lightRoutineEnabled, isMorningCompleted) {
        if (!isPreview && config.lightRoutineEnabled && routineStarted && !isMorningCompleted) {
            if (externalSnapshot == null) {
                WakeAlarmPlaybackController.transitionToLightAmbience(context, triggerEpochMs, config)
            }
        }
    }

    // Notify host when routine completes
    LaunchedEffect(isMorningCompleted) {
        if (isMorningCompleted) {
            onRoutineCompleted()
        }
    }

    // Local lifecycle-aware ambient light sensor & 1s ticker when foreground service snapshot is not active (e.g., preview / tests)
    DisposableEffect(lifecycleOwner, routineStarted, config.lightRoutineEnabled, isMorningCompleted, externalSnapshot != null) {
        if (externalSnapshot != null) {
            onDispose { }
        } else {
            var sensorJob: Job? = null
            var tickJob: Job? = null

            fun syncAudioWithLightSnapshot(next: LightRoutineSnapshot) {
                if (isPreview) return
                if (next.alarmRetriggeredByDarkness) {
                    WakeAlarmPlaybackController.onDarknessRetrigger(context, triggerEpochMs, config)
                } else if (next.isLightBrightEnough && WakeAlarmPlaybackController.currentPhase == WakeAudioPhase.DARKNESS_REMINDER) {
                    WakeAlarmPlaybackController.transitionToLightAmbience(context, triggerEpochMs, config)
                }
            }

            fun startMonitoring() {
                if (!config.lightRoutineEnabled || !routineStarted || isMorningCompleted) return
                tracker.onMonitoringResumed(System.currentTimeMillis())
                if (hasLightSensor && sensorJob?.isActive != true) {
                    sensorJob = scope.launch {
                        WakeLightSensorReader.observeLux(context).collect { lux ->
                            val next = tracker.onLuxSample(lux, System.currentTimeMillis())
                            localSnapshot = next
                            syncAudioWithLightSnapshot(next)
                        }
                    }
                }
                if (tickJob?.isActive != true) {
                    tickJob = scope.launch {
                        while (isActive) {
                            delay(1_000L)
                            val next = tracker.onTimerTick(System.currentTimeMillis())
                            localSnapshot = next
                            syncAudioWithLightSnapshot(next)
                        }
                    }
                }
            }

            fun stopMonitoring() {
                sensorJob?.cancel()
                sensorJob = null
                tickJob?.cancel()
                tickJob = null
                tracker.onMonitoringPaused()
                if (!isPreview && config.lightRoutineEnabled) {
                    routineStore?.save(tracker.exportState(triggerEpochMs))
                }
            }

            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> startMonitoring()
                    Lifecycle.Event.ON_PAUSE -> stopMonitoring()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                startMonitoring()
            }

            onDispose {
                stopMonitoring()
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    // Back button exits preview cleanly; on live alarm, prompts emergency override dialog instead of silently escaping
    BackHandler(enabled = true) {
        if (isPreview) {
            onEmergencyOverride(false)
        } else {
            showEmergencyConfirmDialog = true
        }
    }

    val bgTop = if (isMorningCompleted) Color(0xFF0E2922) else Color(0xFF0D1722)
    val bgBottom = if (isMorningCompleted) Color(0xFF173D2B) else Color(0xFF162736)
    val cardBg = Color(0xFF1A2B38)
    val cardBorder = if (isMorningCompleted) Color(0xFF7BE82E) else Color(0xFF3E5A70)
    val primaryInk = Color(0xFFF5F8FA)
    val secondaryInk = Color(0xFFC4D4DF)
    val goldHi = Color(0xFFFFD54F)
    val greenHi = Color(0xFF7FE832)
    val greenBtnBg = Color(0xFF2B7A00)
    val skyHi = Color(0xFF66D1FF)
    val coralSoftBg = Color(0xFF5A1A1A)
    val coralInk = Color(0xFFFFDADA)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("wake_alarm_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isPreview) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = Color(0xFF284359),
                    border = BorderStroke(1.dp, skyHi)
                ) {
                    Text(
                        text = if (isBangla) "প্রিভিউ মোড • অ্যালার্ম টেস্ট" else "PREVIEW MODE • ALARM TEST",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = primaryInk,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            if (!fgsErrorBanner.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("wake_fgs_error_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = coralSoftBg,
                    border = BorderStroke(1.dp, coralInk)
                ) {
                    Text(
                        text = fgsErrorBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = coralInk,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (queuedCount > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("wake_queued_count_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF1F3547),
                    border = BorderStroke(1.dp, skyHi)
                ) {
                    Text(
                        text = if (isBangla) {
                            "$queuedCount টি পরবর্তী অ্যালার্ম অপেক্ষমাণ আছে (অডিও ওভারল্যাপ ছাড়াই সংরক্ষিত)।"
                        } else {
                            "$queuedCount simultaneous alarm queued cleanly without overlapping this routine's audio."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = primaryInk,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (isMorningCompleted) {
                MorningCompletionScene(
                    config = config,
                    snapshot = routineSnapshot,
                    primaryInk = primaryInk,
                    secondaryInk = secondaryInk,
                    greenHi = greenHi,
                    goldHi = goldHi,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    isBangla = isBangla,
                    isPreview = isPreview,
                    onOpenNovaApp = onOpenNovaApp,
                    onClose = { onEmergencyOverride(false) }
                )
            } else {
                Text(
                    text = config.formattedTime(),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Black,
                    color = primaryInk
                )
                Text(
                    text = config.label + if (isSnooze) " • Snooze #$snoozeCountUsed" else "",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = goldHi,
                    textAlign = TextAlign.Center
                )

                NovaCharacter(
                    state = if (routineSnapshot.isLightBrightEnough) NovaAnimState.PROUD else NovaAnimState.MOTIVATING,
                    size = 112.dp,
                    companionName = "NOVA"
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = cardBg,
                    border = BorderStroke(1.5.dp, cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "NOVA • $initialStyleLabel",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = skyHi
                            )
                            Text(
                                text = if (config.language == AppLanguage.BN) "বাংলা" else "EN",
                                style = MaterialTheme.typography.labelMedium,
                                color = secondaryInk
                            )
                        }
                        Text(
                            text = initialMessage,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = primaryInk
                        )
                    }
                }

                if (config.lightRoutineEnabled) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wake_light_routine_card"),
                        shape = RoundedCornerShape(20.dp),
                        color = cardBg,
                        border = BorderStroke(
                            1.5.dp,
                            if (routineSnapshot.isLightBrightEnough) greenHi else cardBorder
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (routineSnapshot.isLightBrightEnough) {
                                        Icons.Rounded.BrightnessHigh
                                    } else {
                                        Icons.Rounded.BrightnessLow
                                    },
                                    contentDescription = null,
                                    tint = if (routineSnapshot.isLightBrightEnough) greenHi else goldHi,
                                    modifier = Modifier.size(26.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isBangla) {
                                            "${config.lightRoutineMinutes}-মিনিট আলোর রুটিন"
                                        } else {
                                            "${config.lightRoutineMinutes}-Minute Room Light Routine"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = primaryInk
                                    )
                                    Text(
                                        text = if (hasLightSensor) {
                                            "Ambient Light Sensor • Target >= ${config.lightThresholdLux.roundToInt()} lx • ${config.effectiveStudyAudioLabel()}"
                                        } else {
                                            "Manual / Unverified Fallback (No Light Sensor on Device)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryInk
                                    )
                                }
                            }

                            if (!routineStarted) {
                                Text(
                                    text = if (isBangla) {
                                        "ঘুম থেকে উঠে ঘরের বাতি জ্বালান। আলো নিশ্চিত হলে ${config.lightRoutineMinutes} মিনিটের মৃদু স্টাডি মিউজিক চালু হবে।"
                                    } else {
                                        "Turn on room lights or open curtains, then start the ${config.lightRoutineMinutes}-minute light confirmation routine."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = secondaryInk
                                )
                                Button(
                                    onClick = {
                                        routineStarted = true
                                        tracker.onMonitoringResumed(System.currentTimeMillis())
                                        onStartLightRoutineService()
                                        if (isPreview && config.musicEnabled && !audioSilenced) {
                                            WakeAlarmPlaybackController.startPreviewAudio(
                                                context = context,
                                                track = config.musicTrack,
                                                volumePercent = config.musicVolumePercent,
                                                musicEnabled = true,
                                                customUriString = config.studyMusicUri,
                                                isAlertRingMode = false
                                            )
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = greenBtnBg,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("start_light_routine_button")
                                ) {
                                    Icon(Icons.Rounded.LightMode, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isBangla) "লাইট রুটিন শুরু করুন" else "Start Light Routine",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                val remSec = routineSnapshot.remainingSeconds
                                val mm = remSec / 60
                                val ss = remSec % 60
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "%02d:%02d remaining".format(mm, ss),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Black,
                                        color = if (routineSnapshot.isLightBrightEnough) greenHi else goldHi
                                    )
                                    if (hasLightSensor) {
                                        Text(
                                            text = "${routineSnapshot.currentLux.roundToInt()} lx",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = skyHi
                                        )
                                    } else {
                                        Text(
                                            text = "UNVERIFIED",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = goldHi
                                        )
                                    }
                                }

                                LinearProgressIndicator(
                                    progress = { routineSnapshot.progressFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(99.dp)),
                                    color = if (routineSnapshot.isLightBrightEnough) greenHi else goldHi,
                                    trackColor = Color(0xFF2A3E4D)
                                )

                                if (routineSnapshot.isInGraceWindow) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFF4A3400),
                                        border = BorderStroke(1.dp, goldHi)
                                    ) {
                                        Text(
                                            text = if (isBangla) {
                                                "ঘরের আলো ${config.lightThresholdLux.roundToInt()} lx-এর নিচে নেমেছে — ${routineSnapshot.graceRemainingSec} সেকেন্ডের মধ্যে আলো ফেরান, না হলে মিউজিক থেমে অ্যালার্ম বাজবে।"
                                            } else {
                                                "Room dropped below ${config.lightThresholdLux.roundToInt()} lx — keep lights on (${routineSnapshot.graceRemainingSec}s grace before progress pauses and alarm reminds you)."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFFFF2C6),
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                } else if (routineSnapshot.alarmRetriggeredByDarkness) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = coralSoftBg,
                                        border = BorderStroke(1.dp, coralInk),
                                        modifier = Modifier.testTag("darkness_reminder_banner")
                                    ) {
                                        Text(
                                            text = if (isBangla) {
                                                "Room light is too low (ঘরের আলো অনেক কম) — মিউজিক পজ করা হয়েছে এবং পূর্বের সম্পন্ন সময় সংরক্ষিত আছে। বাকি সময় চালু করতে আলো বাড়ান।"
                                            } else {
                                                "Room light is too low — study music paused and your completed progress is saved (interruptions: ${routineSnapshot.darknessResetCount}). Bring room light >= ${config.lightThresholdLux.roundToInt()} lx to resume remaining time."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = coralInk,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                } else if (!hasLightSensor) {
                                    if (!routineSnapshot.manuallyConfirmed) {
                                        OutlinedButton(
                                            onClick = {
                                                localSnapshot = tracker.confirmManually(System.currentTimeMillis())
                                                onManualConfirmService()
                                            },
                                            border = BorderStroke(1.5.dp, goldHi),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = goldHi),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("manual_light_confirm_button")
                                        ) {
                                            Text("Confirm Awake & Lights On Manually (Unverified)")
                                        }
                                    } else {
                                        Text(
                                            text = "Manual timer running (Unverified — device has no ambient light sensor).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = goldHi
                                        )
                                    }
                                } else if (!routineSnapshot.isLightBrightEnough) {
                                    Text(
                                        text = "Waiting for room light >= ${config.lightThresholdLux.roundToInt()} lx...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryInk
                                    )
                                } else {
                                    Text(
                                        text = if (isBangla) {
                                            "আলো নিশ্চিত হয়েছে — বাকি সময় শেষ না হওয়া পর্যন্ত বাতি জ্বালিয়ে রাখুন!"
                                        } else {
                                            "Ambient light verified — keep room lit while study music plays until timer completes!"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = greenHi
                                    )
                                }

                                if (isPreview) {
                                    TextButton(
                                        onClick = { previewCompletedOverride = true },
                                        colors = ButtonDefaults.textButtonColors(contentColor = skyHi),
                                        modifier = Modifier.testTag("preview_complete_scene_button")
                                    ) {
                                        Text("Preview Morning Completion Scene")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Button(
                        onClick = { previewCompletedOverride = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = greenBtnBg,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("I'm Awake — Complete Morning Check-In")
                    }
                }

                // Controls: Silence / Snooze / Deliberate Emergency Override (NO casual 1-tap Dismiss!)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wake_emergency_controls_card"),
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF14212C),
                    border = BorderStroke(1.dp, Color(0xFF33495B))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isBangla) "অডিও ও জরুরি কন্ট্রোল" else "Audio & Emergency Controls",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = secondaryInk
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val next = !audioSilenced
                                    audioSilenced = next
                                    onSilenceToggle(next)
                                },
                                border = BorderStroke(1.5.dp, skyHi),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = primaryInk),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("alarm_silence_button")
                            ) {
                                Icon(
                                    imageVector = if (audioSilenced) {
                                        Icons.AutoMirrored.Rounded.VolumeUp
                                    } else {
                                        Icons.AutoMirrored.Rounded.VolumeOff
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (audioSilenced) "Unmute" else "Silence")
                            }

                            val snoozesLeft = (config.maxSnoozes - snoozeCountUsed).coerceAtLeast(0)
                            OutlinedButton(
                                onClick = onSnooze,
                                enabled = !isPreview && snoozesLeft > 0,
                                border = BorderStroke(
                                    1.5.dp,
                                    if (!isPreview && snoozesLeft > 0) goldHi else Color(0xFF4A5D6C)
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = goldHi,
                                    disabledContentColor = Color(0xFF8FA3B2)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("alarm_snooze_button")
                            ) {
                                Icon(Icons.Rounded.Snooze, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isPreview) {
                                        "Snooze (${config.snoozeMinutes}m)"
                                    } else if (snoozesLeft > 0) {
                                        "Snooze ${config.snoozeMinutes}m ($snoozesLeft)"
                                    } else {
                                        "No Snoozes Left"
                                    }
                                )
                            }
                        }

                        if (isPreview) {
                            Button(
                                onClick = { onEmergencyOverride(false) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFB71C1C),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("alarm_exit_preview_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Exit Preview", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { showEmergencyConfirmDialog = true },
                                border = BorderStroke(1.5.dp, Color(0xFFFF8A8A)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFB8B8)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("alarm_emergency_override_button")
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isBangla) "জরুরি ওভাররাইড (নিশ্চিতকরণ প্রয়োজন)" else "Emergency Override (Confirmation Required)",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEmergencyConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showEmergencyConfirmDialog = false },
            modifier = Modifier.testTag("emergency_override_dialog"),
            title = {
                Text(
                    text = if (isBangla) "জরুরি ওভাররাইড নিশ্চিত করবেন?" else "Confirm Emergency Override?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isBangla) {
                        "ঘরের আলোর রুটিন এখনো সম্পূর্ণ হয়নি। শুধুমাত্র বাস্তব কোনো জরুরি অবস্থায় অ্যালার্ম ও রুটিন থামাতে এটি ব্যবহার করুন।"
                    } else {
                        "Your continuous room-light wake protocol is still active. Only stop this alarm early for a genuine emergency."
                    }
                )
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showEmergencyConfirmDialog = false
                            tracker.markEmergencyOverride()
                            onEmergencyOverride(false)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFB71C1C),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_emergency_override_button")
                    ) {
                        Text(if (isBangla) "হ্যাঁ, এখন অ্যালার্ম থামান" else "Confirm Emergency Stop")
                    }
                    OutlinedButton(
                        onClick = {
                            showEmergencyConfirmDialog = false
                            tracker.markEmergencyOverride()
                            onEmergencyOverride(true)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_override_and_disable_button")
                    ) {
                        Text(if (isBangla) "থামান এবং এই অ্যালার্মটি বন্ধ করুন" else "Stop & Disable Future Repeats")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEmergencyConfirmDialog = false },
                    modifier = Modifier.testTag("cancel_emergency_override_button")
                ) {
                    Text(if (isBangla) "রুটিনে ফিরে যান" else "Stay in Routine")
                }
            }
        )
    }
}

@Composable
private fun MorningCompletionScene(
    config: WakeAlarmConfig,
    snapshot: LightRoutineSnapshot,
    primaryInk: Color,
    secondaryInk: Color,
    greenHi: Color,
    goldHi: Color,
    cardBg: Color,
    cardBorder: Color,
    isBangla: Boolean,
    isPreview: Boolean,
    onOpenNovaApp: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .testTag("morning_completion_scene"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.WbSunny,
            contentDescription = null,
            tint = goldHi,
            modifier = Modifier.size(44.dp)
        )
        NovaCharacter(
            state = NovaAnimState.VICTORY,
            size = 152.dp,
            companionName = "NOVA"
        )
        Text(
            text = if (isBangla) "সুপ্রভাত! পড়ার দিন শুরু!" else "Good Morning! Study Desk Ready",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black,
            color = primaryInk,
            textAlign = TextAlign.Center
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = cardBg,
            border = BorderStroke(1.5.dp, cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val badge = when {
                    !config.lightRoutineEnabled -> "Standard Morning Check-In"
                    snapshot.sensorAvailable && !snapshot.manuallyConfirmed -> "Sensor-Verified Bright Room"
                    else -> "Manual Confirmation (Unverified — No Light Sensor)"
                }
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (snapshot.manuallyConfirmed || !snapshot.sensorAvailable) goldHi else greenHi
                )
                Text(
                    text = if (isBangla) {
                        "তুমি সফলভাবে ${config.lightRoutineMinutes}-মিনিটের সকালের আলোর রুটিন সম্পন্ন করেছো। আজকের প্রথম ফোকাস সেশন শুরু করতে NOVA প্রস্তুত।"
                    } else {
                        "Your ${config.lightRoutineMinutes}-minute wake routine is complete and audio is stopped. Open NOVA to lock in your first study sprint."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = secondaryInk
                )
            }
        }
        Button(
            onClick = if (isPreview) onClose else onOpenNovaApp,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF2B7A00),
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("morning_complete_cta")
        ) {
            Text(
                text = if (isPreview) "Done With Preview" else "Open NOVA & Start Studying",
                fontWeight = FontWeight.ExtraBold
            )
        }
        if (!isPreview) {
            TextButton(
                onClick = onClose,
                colors = ButtonDefaults.textButtonColors(contentColor = secondaryInk)
            ) {
                Text("Dismiss Screen")
            }
        }
    }
}
