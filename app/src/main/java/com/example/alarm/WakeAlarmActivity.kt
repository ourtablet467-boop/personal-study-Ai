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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.WbSunny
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
import com.example.MainActivity
import com.example.R
import com.example.model.AppLanguage
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaCharacter
import com.example.ui.theme.SproutTheme
import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class WakeAlarmActivity : ComponentActivity() {

    companion object {
        const val EXTRA_TRIGGER_EPOCH_MS = "extra_trigger_epoch_ms"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
        const val EXTRA_IS_PREVIEW = "extra_is_preview"
        const val EXTRA_MESSAGE_TEXT = "extra_message_text"
        const val EXTRA_MESSAGE_STYLE = "extra_message_style"

        fun createLaunchIntent(
            context: Context,
            isPreview: Boolean = false,
            messageText: String? = null,
            messageStyle: String? = null
        ): Intent = Intent(context, WakeAlarmActivity::class.java).apply {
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
        val config = store.loadSync()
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
        }

        setContent {
            val isBangla = config.language == AppLanguage.BN
            SproutTheme(darkTheme = true, isBangla = isBangla) {
                WakeAlarmScreen(
                    config = config,
                    initialMessage = initialMessage,
                    initialStyleLabel = initialStyle,
                    isPreview = isPreview,
                    isSnooze = isSnooze,
                    triggerEpochMs = triggerEpochMs,
                    snoozeCountUsed = store.getSnoozeCount(),
                    hasLightSensor = hasLightSensor,
                    routineStore = routineStore,
                    onSilenceToggle = { silenced ->
                        if (isPreview) {
                            if (silenced) {
                                WakeAlarmPlaybackController.stopPreviewAudio()
                            } else {
                                WakeAlarmPlaybackController.startPreviewAudio(
                                    context = this,
                                    track = config.musicTrack,
                                    volumePercent = config.musicVolumePercent,
                                    musicEnabled = config.musicEnabled
                                )
                            }
                        } else {
                            WakeAlarmPlaybackController.setMuted(this, silenced, config)
                        }
                    },
                    onSnooze = {
                        WakeAlarmPlaybackController.stopAll(this)
                        WakeAlarmScheduler.dismissActiveNotification(this)
                        routineStore.clear()
                        if (!isPreview) {
                            val used = store.getSnoozeCount()
                            if (used < config.maxSnoozes) {
                                store.setSnoozeCount(used + 1)
                                WakeAlarmScheduler.scheduleSnooze(this, config.snoozeMinutes, config.label)
                            }
                        }
                        finish()
                    },
                    onDismiss = {
                        WakeAlarmPlaybackController.stopAll(this)
                        WakeAlarmScheduler.dismissActiveNotification(this)
                        routineStore.clear()
                        if (!isPreview) {
                            store.setSnoozeCount(0)
                        }
                        finish()
                    },
                    onDisableAlarm = {
                        WakeAlarmPlaybackController.stopAll(this)
                        WakeAlarmScheduler.cancelAll(this)
                        routineStore.clear()
                        if (!isPreview) {
                            store.setSnoozeCount(0)
                            val updated = config.copy(
                                enabled = false,
                                nextTriggerEpochMs = 0L,
                                exactScheduleUsed = false
                            )
                            store.saveSync(updated)
                            bestEffortSyncAlarmDisabled(updated)
                        }
                        finish()
                    },
                    onRoutineCompleted = {
                        if (isPreview) {
                            WakeAlarmPlaybackController.stopPreviewAudio()
                        } else {
                            WakeAlarmPlaybackController.completeRoutine(this)
                        }
                        WakeAlarmScheduler.dismissActiveNotification(this)
                        routineStore.clear()
                        if (!isPreview) {
                            store.setSnoozeCount(0)
                        }
                    },
                    onOpenNovaApp = {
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
                WakeAlarmPlaybackController.stopAll(this)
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
    onSilenceToggle: (silenced: Boolean) -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
    onDisableAlarm: () -> Unit,
    onRoutineCompleted: () -> Unit,
    onOpenNovaApp: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val isBangla = config.language == AppLanguage.BN
    var audioSilenced by rememberSaveable(triggerEpochMs, isPreview) {
        mutableStateOf(
            if (isPreview) false else WakeAlarmPlaybackController.isMutedForTrigger(triggerEpochMs)
        )
    }

    val tracker = remember(config.lightThresholdLux, config.lightRoutineMinutes, hasLightSensor, triggerEpochMs) {
        LightConfirmationTracker(
            thresholdLux = config.lightThresholdLux,
            requiredMinutes = config.lightRoutineMinutes,
            gracePeriodMs = 8_000L,
            sensorAvailable = hasLightSensor
        ).apply {
            if (!isPreview) {
                routineStore?.loadForTrigger(triggerEpochMs)?.let { saved ->
                    restoreState(saved)
                }
            }
        }
    }

    var routineStarted by rememberSaveable(triggerEpochMs, isPreview) {
        mutableStateOf(!config.lightRoutineEnabled || tracker.snapshot().confirmedElapsedMs > 0L)
    }
    var routineSnapshot by remember(tracker) { mutableStateOf(tracker.snapshot()) }
    var previewCompletedOverride by remember { mutableStateOf(false) }

    val isMorningCompleted = (config.lightRoutineEnabled && routineSnapshot.completed) || previewCompletedOverride

    // Start preview sound cleanly via isolated preview synthesizer when preview launches
    LaunchedEffect(isPreview, config.musicEnabled, config.musicTrack, config.musicVolumePercent) {
        if (isPreview && config.musicEnabled && !audioSilenced) {
            WakeAlarmPlaybackController.startPreviewAudio(
                context = context,
                track = config.musicTrack,
                volumePercent = config.musicVolumePercent,
                musicEnabled = true
            )
        }
    }

    // Transition live alarm into gentle light-routine ambience once routine starts
    LaunchedEffect(isPreview, routineStarted, config.lightRoutineEnabled, isMorningCompleted) {
        if (!isPreview && config.lightRoutineEnabled && routineStarted && !isMorningCompleted) {
            WakeAlarmPlaybackController.transitionToLightAmbience(context, triggerEpochMs, config)
        }
    }

    // Notify host when routine completes
    LaunchedEffect(isMorningCompleted) {
        if (isMorningCompleted) {
            onRoutineCompleted()
        }
    }

    // Lifecycle-aware ambient light sensor & 1s timer monitoring.
    // Unregisters on ON_PAUSE and pauses tracker clock so unmonitored time NEVER counts.
    DisposableEffect(lifecycleOwner, routineStarted, config.lightRoutineEnabled, isMorningCompleted) {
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
                        routineSnapshot = next
                        syncAudioWithLightSnapshot(next)
                    }
                }
            }
            if (tickJob?.isActive != true) {
                tickJob = scope.launch {
                    while (isActive) {
                        delay(1_000L)
                        val next = tracker.onTimerTick(System.currentTimeMillis())
                        routineSnapshot = next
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

    BackHandler(enabled = true) {
        if (isPreview) {
            onDismiss()
        }
    }

    // High-contrast dedicated dawn dark palette (>= 4.5:1 for all text & controls)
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
                    onClose = onDismiss
                )
            } else {
                // Header clock & label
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

                // Resolved Wake Message Card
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

                // Ambient Light Routine Section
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
                                            "Ambient Light Sensor • Target >= ${config.lightThresholdLux.roundToInt()} lx"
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
                                        "ঘুম থেকে উঠে ঘরের বাতি জ্বালান বা জানালার পর্দা সরিয়ে রুটিন শুরু করুন।"
                                    } else {
                                        "Turn on room lights or open curtains, then start the continuous light confirmation countdown."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = secondaryInk
                                )
                                Button(
                                    onClick = {
                                        routineStarted = true
                                        tracker.onMonitoringResumed(System.currentTimeMillis())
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
                                        text = if (isBangla) "লাইট রুটিন শুরু করুন" else "Open Light Confirmation Routine",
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
                                            text = "Room dropped below ${config.lightThresholdLux.roundToInt()} lx — keep lights on (${routineSnapshot.graceRemainingSec}s grace before progress resets).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFFFF2C6),
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                } else if (routineSnapshot.alarmRetriggeredByDarkness) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = coralSoftBg,
                                        border = BorderStroke(1.dp, coralInk)
                                    ) {
                                        Text(
                                            text = "Gentle reminder: Room stayed dark past grace time, so countdown reset (resets: ${routineSnapshot.darknessResetCount}). Bring bright light back to resume.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = coralInk,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                } else if (!hasLightSensor) {
                                    if (!routineSnapshot.manuallyConfirmed) {
                                        OutlinedButton(
                                            onClick = {
                                                routineSnapshot = tracker.confirmManually(System.currentTimeMillis())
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
                                        text = "Ambient light verified — keep room lit until timer finishes!",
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

                // Always-Accessible Emergency Controls (never gated behind light routine)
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
                            text = if (isBangla) "তাৎক্ষণিক কন্ট্রোল (সবসময় সক্রিয়)" else "Emergency & Audio Controls (Always Available)",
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onDismiss,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFB71C1C),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("alarm_dismiss_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPreview) "Exit Preview" else "Dismiss", fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = onDisableAlarm,
                                border = BorderStroke(1.5.dp, Color(0xFFFF8A8A)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFB8B8)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("alarm_disable_button")
                            ) {
                                Icon(Icons.Rounded.AlarmOff, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Disable Alarm", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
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
                        "তুমি সফলভাবে সকালের রুটিন সম্পন্ন করেছো। আজকের প্রথম ফোকাস সেশন শুরু করতে NOVA প্রস্তুত।"
                    } else {
                        "Your morning wake routine is complete and audio is stopped. Open NOVA to lock in your first study sprint."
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
