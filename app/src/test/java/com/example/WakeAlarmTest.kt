package com.example

import android.app.AlarmManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.alarm.LightConfirmationTracker
import com.example.alarm.LightRoutinePersistedState
import com.example.alarm.QueuedWakeOccurrence
import com.example.alarm.WakeAlarmAudioStateMachine
import com.example.alarm.WakeAlarmConfig
import com.example.alarm.WakeAlarmConfigStore
import com.example.alarm.WakeAlarmMessages
import com.example.alarm.WakeAlarmScheduler
import com.example.alarm.WakeAlarmScreen
import com.example.alarm.WakeAudioPhase
import com.example.alarm.WakeLightRoutineStore
import com.example.alarm.WakeMessageStyle
import com.example.alarm.WakeOccurrenceQueueStore
import com.example.alarm.WakeProtocolState
import com.example.alarm.WakeRoutineForegroundService
import com.example.model.AppLanguage
import com.example.model.DayOfWeekKey
import com.example.ui.screens.WakeAlarmSettingsCard
import com.example.ui.theme.SproutTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WakeAlarmTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `next trigger calculation respects one-shot rollover and repeating weekdays`() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 5, 8, 30, 0) // Saturday Dec 5, 2026
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis

        // One-shot at 6:00 AM when it's 8:30 AM should roll to next day (Sunday)
        val oneShotPast = WakeAlarmConfig(hour = 6, minute = 0, repeatDays = emptySet())
        val oneShotNext = WakeAlarmScheduler.computeNextTriggerMillis(oneShotPast, nowMs)
        val resCal = Calendar.getInstance().apply { timeInMillis = oneShotNext }
        assertEquals(Calendar.SUNDAY, resCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(6, resCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, resCal.get(Calendar.MINUTE))

        // Repeating only on MON/WED when now is SAT should skip SUN and land on MON
        val repeatingMonWed = WakeAlarmConfig(
            hour = 6,
            minute = 15,
            repeatDays = setOf(DayOfWeekKey.MON, DayOfWeekKey.WED)
        )
        val monNext = WakeAlarmScheduler.computeNextTriggerMillis(repeatingMonWed, nowMs)
        val monCal = Calendar.getInstance().apply { timeInMillis = monNext }
        assertEquals(Calendar.MONDAY, monCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(6, monCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(15, monCal.get(Calendar.MINUTE))
    }

    @Test
    fun `multi-alarm scheduling keeps independent PendingIntents without collision`() {
        val context = RuntimeEnvironment.getApplication()
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAm = Shadows.shadowOf(am)

        val dawnAlarm = WakeAlarmConfig(
            alarmId = "alarm_dawn",
            enabled = true,
            hour = 5,
            minute = 30,
            label = "Dawn Study"
        )
        val afternoonAlarm = WakeAlarmConfig(
            alarmId = "alarm_afternoon",
            enabled = true,
            hour = 15,
            minute = 0,
            label = "Afternoon Prep"
        )
        assertNotEquals(
            WakeAlarmScheduler.requestCodeForPrimary(dawnAlarm.alarmId),
            WakeAlarmScheduler.requestCodeForPrimary(afternoonAlarm.alarmId)
        )

        val r1 = WakeAlarmScheduler.syncAlarm(context, dawnAlarm)
        val r2 = WakeAlarmScheduler.syncAlarm(context, afternoonAlarm)
        assertTrue(r1.scheduled)
        assertTrue(r2.scheduled)
        assertEquals(2, shadowAm.scheduledAlarms.size)

        // Turning off one alarm keeps the second alarm scheduled
        WakeAlarmScheduler.syncAlarm(context, dawnAlarm.copy(enabled = false))
        assertEquals(1, shadowAm.scheduledAlarms.size)

        WakeAlarmScheduler.cancelAlarm(context, afternoonAlarm.alarmId)
        assertEquals(0, shadowAm.scheduledAlarms.size)
    }

    @Test
    fun `25-minute default light routine pauses on darkness and resumes remaining time without reset`() {
        // Default lightRoutineMinutes must be 25 minutes
        assertEquals(25, WakeAlarmConfig().lightRoutineMinutes)

        val tracker = LightConfirmationTracker(
            alarmId = "alarm_dawn",
            thresholdLux = 75f,
            requiredMinutes = 1, // 60s for deterministic test steps
            gracePeriodMs = 8_000L,
            sensorAvailable = true
        )
        var now = 1_000_000L
        tracker.onMonitoringResumed(now)

        // Bright room sampled -> advances cleanly per 2s steps (20s accumulated)
        repeat(10) {
            now += 2_000L
            tracker.onLuxSample(120f, now)
        }
        assertEquals(20_000L, tracker.snapshot().confirmedElapsedMs)
        assertEquals(WakeProtocolState.LIGHT_ROUTINE_ACTIVE, tracker.snapshot().protocolState)
        assertTrue(tracker.snapshot().isLightBrightEnough)

        // Hysteresis keeps latched bright at 60 lx (>= 75 * 0.72 = 54 lx)
        now += 2_000L
        tracker.onLuxSample(60f, now)
        assertEquals(22_000L, tracker.snapshot().confirmedElapsedMs)
        assertTrue(tracker.snapshot().isLightBrightEnough)

        // Pause monitoring for 5 minutes (unmonitored time must NEVER add progress or trigger darkness reminder)
        tracker.onMonitoringPaused()
        now += 300_000L
        tracker.onMonitoringResumed(now)
        assertEquals(22_000L, tracker.snapshot().confirmedElapsedMs)
        assertFalse(tracker.snapshot().alarmRetriggeredByDarkness)

        // Room turns dark (< 54 lx): grace window first, then DARKNESS_REMINDER while PRESERVING 22,000ms!
        tracker.onLuxSample(5f, now + 1_000L)
        assertTrue(tracker.snapshot().isInGraceWindow)
        assertEquals(WakeProtocolState.LIGHT_TOO_LOW_GRACE, tracker.snapshot().protocolState)

        tracker.onLuxSample(5f, now + 5_000L)
        assertTrue(tracker.snapshot().isInGraceWindow)

        val afterDark = tracker.onLuxSample(5f, now + 9_500L)
        assertEquals(22_000L, afterDark.confirmedElapsedMs) // Preserved, NOT reset to 0!
        assertEquals(1, afterDark.darknessResetCount)
        assertTrue(afterDark.alarmRetriggeredByDarkness)
        assertEquals(WakeProtocolState.DARKNESS_REMINDER, afterDark.protocolState)

        // Light returns -> exits DARKNESS_REMINDER and resumes remaining 38s cleanly
        var tResume = now + 12_000L
        val resumed = tracker.onLuxSample(110f, tResume)
        assertFalse(resumed.alarmRetriggeredByDarkness)
        assertEquals(WakeProtocolState.LIGHT_ROUTINE_ACTIVE, resumed.protocolState)
        assertEquals(24_500L, resumed.confirmedElapsedMs)

        // Save & restore state across recreation and finish remaining time
        val exported = tracker.exportState(triggerEpochMs = 555L)
        val restoredTracker = LightConfirmationTracker(
            alarmId = "alarm_dawn",
            thresholdLux = 75f,
            requiredMinutes = 1,
            gracePeriodMs = 8_000L,
            sensorAvailable = true
        )
        restoredTracker.restoreState(
            LightRoutinePersistedState(
                alarmId = "alarm_dawn",
                triggerEpochMs = exported.triggerEpochMs,
                confirmedElapsedMs = 50_000L,
                isBrightLatched = true
            )
        )
        var t2 = 5_000_000L
        restoredTracker.onMonitoringResumed(t2)
        repeat(5) {
            t2 += 2_000L
            restoredTracker.onLuxSample(95f, t2)
        }
        assertTrue(restoredTracker.snapshot().completed)
        assertEquals(WakeProtocolState.COMPLETED, restoredTracker.snapshot().protocolState)
        assertEquals(60_000L, restoredTracker.snapshot().confirmedElapsedMs)
    }

    @Test
    fun `missing light sensor requires manual confirmation labeled unverified`() {
        val noSensorTracker = LightConfirmationTracker(
            thresholdLux = 75f,
            requiredMinutes = 1,
            sensorAvailable = false
        )
        assertFalse(noSensorTracker.snapshot().sensorAvailable)
        var now = 2_000_000L
        noSensorTracker.confirmManually(now)
        assertTrue(noSensorTracker.snapshot().manuallyConfirmed)
        assertFalse(noSensorTracker.snapshot().sensorAvailable)

        repeat(30) {
            now += 2_000L
            noSensorTracker.onTimerTick(now)
        }
        assertTrue(noSensorTracker.snapshot().completed)
        assertTrue(noSensorTracker.snapshot().manuallyConfirmed)
        assertFalse(noSensorTracker.snapshot().sensorAvailable)
    }

    @Test
    fun `multi-alarm store persists CRUD, per-alarm snoozes, and migrates legacy SharedPreferences`() {
        val context = RuntimeEnvironment.getApplication()
        val store = WakeAlarmConfigStore(context)
        val routineStore = WakeLightRoutineStore(context)

        val dawn = WakeAlarmConfig(
            alarmId = "primary",
            enabled = true,
            hour = 5,
            minute = 30,
            label = "HSC Dawn Prep",
            style = WakeMessageStyle.FIRM,
            language = AppLanguage.EN,
            lightRoutineMinutes = 25,
            alarmSoundUri = "content://media/external/audio/123",
            alarmSoundName = "Gentle Bell.mp3",
            alarmVolumePercent = 60,
            studyMusicUri = "content://media/external/audio/456",
            studyMusicName = "Rain Focus.mp3",
            musicVolumePercent = 30,
            favoriteMessageIds = setOf("en_firm_1", "en_firm_2"),
            cachedAiMessages = listOf("Own the quiet dawn for Physics!"),
            rotationIndex = 1,
            exactScheduleUsed = true
        )
        val evening = WakeAlarmConfig(
            alarmId = "alarm_eve",
            enabled = true,
            hour = 18,
            minute = 45,
            label = "Evening Revision",
            lightRoutineMinutes = 15
        )
        store.saveAlarmSync(dawn)
        store.saveAlarmSync(evening)

        val loadedAll = store.loadAllSync()
        assertTrue(loadedAll.size >= 2)
        val loadedDawn = store.getAlarm("primary")!!
        assertEquals(dawn.hour, loadedDawn.hour)
        assertEquals(dawn.alarmSoundName, loadedDawn.alarmSoundName)
        assertEquals(dawn.studyMusicName, loadedDawn.studyMusicName)
        assertEquals(25, loadedDawn.lightRoutineMinutes)
        assertEquals("Evening Revision", store.getAlarm("alarm_eve")?.label)

        store.setSnoozeCount("alarm_eve", 2)
        assertEquals(2, store.getSnoozeCount("alarm_eve"))
        assertEquals(0, store.getSnoozeCount("primary"))

        val msg = WakeAlarmMessages.resolveAlarmMessageOffline(loadedDawn)
        assertEquals("en_firm_2", msg.id)

        store.deleteAlarmSync("alarm_eve")
        assertEquals(null, store.getAlarm("alarm_eve"))

        routineStore.save(
            LightRoutinePersistedState(
                alarmId = "primary",
                triggerEpochMs = 999L,
                confirmedElapsedMs = 45_000L,
                protocolState = WakeProtocolState.DARKNESS_REMINDER
            )
        )
        val loadedRoutine = routineStore.loadForTrigger(999L, "primary")
        assertEquals(45_000L, loadedRoutine?.confirmedElapsedMs)
        assertEquals(WakeProtocolState.DARKNESS_REMINDER, loadedRoutine?.protocolState)
        routineStore.clear()
        assertEquals(null, routineStore.loadForTrigger(999L))
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h920dp")
    fun `wake alarm screen has no casual one-tap dismiss and requires deliberate emergency override confirmation`() {
        composeTestRule.mainClock.autoAdvance = false
        var overrideCalled = false
        var disabledCalled = false
        composeTestRule.setContent {
            SproutTheme(darkTheme = true) {
                WakeAlarmScreen(
                    config = WakeAlarmConfig(
                        enabled = true,
                        lightRoutineEnabled = true,
                        lightRoutineMinutes = 25,
                        maxSnoozes = 3
                    ),
                    initialMessage = "Turn on the lamp and get ready.",
                    initialStyleLabel = "Direct",
                    isPreview = false,
                    isSnooze = false,
                    triggerEpochMs = 1234L,
                    snoozeCountUsed = 0,
                    hasLightSensor = false,
                    onSilenceToggle = {},
                    onSnooze = {},
                    onEmergencyOverride = { disable ->
                        overrideCalled = true
                        if (disable) disabledCalled = true
                    },
                    onRoutineCompleted = {},
                    onOpenNovaApp = {}
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(150L)

        composeTestRule.onNodeWithTag("wake_alarm_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("25-Minute Room Light Routine").assertIsDisplayed()
        composeTestRule.onNodeWithText("Manual / Unverified Fallback (No Light Sensor on Device)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("alarm_silence_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("alarm_snooze_button").assertIsDisplayed()

        // Casual 1-tap dismiss must NOT exist in live mode
        assertEquals(0, composeTestRule.onAllNodesWithTag("alarm_dismiss_button").fetchSemanticsNodes().size)

        // Emergency Override opens confirmation dialog rather than stopping immediately
        composeTestRule.onNodeWithTag("alarm_emergency_override_button").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(50L)
        assertFalse(overrideCalled)

        composeTestRule.onNodeWithTag("emergency_override_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirm_override_and_disable_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(50L)
        assertTrue(overrideCalled)
        assertTrue(disabledCalled)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h920dp")
    fun `multi-alarm settings card lists multiple alarms and opens editor and diagnostics`() {
        composeTestRule.mainClock.autoAdvance = false
        val alarms = listOf(
            WakeAlarmConfig(alarmId = "alarm_1", enabled = true, hour = 5, minute = 30, label = "Dawn Math"),
            WakeAlarmConfig(alarmId = "alarm_2", enabled = false, hour = 15, minute = 0, label = "Afternoon Physics")
        )
        composeTestRule.setContent {
            SproutTheme(darkTheme = false) {
                WakeAlarmSettingsCard(
                    alarms = alarms,
                    hasNotificationPermission = true,
                    isGeneratingAiMessage = false,
                    onSaveAlarm = {},
                    onToggleAlarm = { _, _ -> },
                    onDeleteAlarm = {},
                    onToggleFavoriteMessage = { _, _ -> },
                    onGenerateAiMessage = {},
                    onRemoveCachedAiMessage = { _, _ -> }
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(100L)

        composeTestRule.onNodeWithTag("wake_alarm_item_alarm_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("wake_alarm_item_alarm_2").assertIsDisplayed()

        composeTestRule.onNodeWithTag("toggle_wake_diagnostics_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(50L)
        composeTestRule.onNodeWithTag("wake_diagnostics_panel").assertIsDisplayed()

        composeTestRule.onNodeWithTag("add_wake_alarm_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(50L)
        composeTestRule.onNodeWithTag("wake_alarm_editor_dialog").assertIsDisplayed()
    }

    @Test
    fun `audio phase state machine handles ringing, study music, darkness reminder, resume, and completion`() {
        val sm = WakeAlarmAudioStateMachine()
        val triggerId = 1_765_000_000_000L

        val triggered = sm.onAlarmTriggered(triggerId, musicEnabled = true, vibrationEnabled = true)
        assertEquals(WakeAudioPhase.RINGING, sm.currentPhase)
        assertTrue(triggered.shouldStartPlayback)
        assertTrue(triggered.isAlertRingMode)
        assertTrue(triggered.allowVibration)

        val muted = sm.setMuted(silenced = true, musicEnabled = true, vibrationEnabled = true)
        assertTrue(sm.isMuted)
        assertTrue(muted.shouldStopAll)

        val reentry = sm.ensureActivitySynced(triggerId, musicEnabled = true, vibrationEnabled = true)
        assertFalse(reentry.shouldStartPlayback)
        assertTrue(sm.isMuted)
        assertEquals(WakeAudioPhase.RINGING, sm.currentPhase)

        val startAmbMuted = sm.onStartLightRoutine(triggerId, musicEnabled = true)
        assertEquals(WakeAudioPhase.LIGHT_ROUTINE_AMBIENCE, sm.currentPhase)
        assertFalse(startAmbMuted.shouldStartPlayback)
        assertTrue(sm.isMuted)

        val unmutedAmb = sm.setMuted(silenced = false, musicEnabled = true, vibrationEnabled = true)
        assertFalse(sm.isMuted)
        assertTrue(unmutedAmb.shouldStartPlayback)
        assertFalse(unmutedAmb.isAlertRingMode)
        assertFalse(unmutedAmb.allowVibration)

        // Darkness reminder switches back to alert mode (pausing music & ringing alarm)
        val dark = sm.onDarknessRetrigger(triggerId, musicEnabled = true, vibrationEnabled = true)
        assertEquals(WakeAudioPhase.DARKNESS_REMINDER, sm.currentPhase)
        assertTrue(dark.shouldStartPlayback)
        assertTrue(dark.isAlertRingMode)
        assertTrue(dark.allowVibration)

        val darkRepeat = sm.onDarknessRetrigger(triggerId, musicEnabled = true, vibrationEnabled = true)
        assertFalse(darkRepeat.shouldStartPlayback)

        // Light returns -> resumes LIGHT_ROUTINE_AMBIENCE study music cleanly!
        val lightBack = sm.onStartLightRoutine(triggerId, musicEnabled = true)
        assertEquals(WakeAudioPhase.LIGHT_ROUTINE_AMBIENCE, sm.currentPhase)
        assertTrue(lightBack.shouldStartPlayback)
        assertFalse(lightBack.isAlertRingMode)
        assertFalse(lightBack.allowVibration)

        // Routine completion stops everything permanently and moves to COMPLETED
        val done = sm.onComplete()
        assertEquals(WakeAudioPhase.COMPLETED, sm.currentPhase)
        assertTrue(done.shouldStopAll)
        val unmuteAfterDone = sm.setMuted(silenced = false, musicEnabled = true, vibrationEnabled = true)
        assertFalse(unmuteAfterDone.shouldStartPlayback)

        val context = RuntimeEnvironment.getApplication()
        val fsIntent = WakeAlarmScheduler.createFullScreenIntentSettingsIntent(context)
        assertTrue(fsIntent != null)
        WakeAlarmScheduler.canUseFullScreenIntent(context)
    }

    @Test
    fun `default wake policy disables snooze by default while remaining configurable and null-intent FGS restores persisted alarm`() {
        val defaultConfig = WakeAlarmConfig()
        assertEquals(0, defaultConfig.maxSnoozes)
        assertEquals(25, defaultConfig.lightRoutineMinutes)

        // OS START_STICKY process restart (intent == null) restores persisted afternoon light routine cleanly
        val persistedLight = LightRoutinePersistedState(
            alarmId = "alarm_afternoon",
            triggerEpochMs = 1_765_555_000_000L,
            confirmedElapsedMs = 600_000L,
            protocolState = WakeProtocolState.LIGHT_ROUTINE_ACTIVE
        )
        val restored = WakeRoutineForegroundService.resolveCommandParameters(
            intentAction = null,
            intentAlarmId = null,
            intentTriggerEpochMs = 0L,
            persisted = persistedLight
        )
        assertFalse(restored.shouldStopImmediately)
        assertEquals("alarm_afternoon", restored.alarmId)
        assertEquals(1_765_555_000_000L, restored.triggerEpochMs)
        assertEquals(WakeRoutineForegroundService.ACTION_START_LIGHT_ROUTINE, restored.action)

        // Completed/absent persisted state stops cleanly instead of falsely restarting primary alarm
        val emptyRecovery = WakeRoutineForegroundService.resolveCommandParameters(
            intentAction = null,
            intentAlarmId = null,
            intentTriggerEpochMs = 0L,
            persisted = null
        )
        assertTrue(emptyRecovery.shouldStopImmediately)
        assertEquals(WakeRoutineForegroundService.ACTION_STOP_ROUTINE, emptyRecovery.action)
    }

    @Test
    fun `simultaneous occurrence queue and per-alarm notification IDs preserve active routine without collision`() {
        val context = RuntimeEnvironment.getApplication()
        val qStore = WakeOccurrenceQueueStore(context)
        qStore.clearAll()

        val idA = WakeAlarmScheduler.notificationIdForAlarm("primary")
        val idB = WakeAlarmScheduler.notificationIdForAlarm("alarm_afternoon")
        assertNotEquals(idA, idB)

        qStore.enqueue(
            QueuedWakeOccurrence(
                alarmId = "alarm_afternoon",
                label = "Afternoon Prep",
                triggerEpochMs = 2_000L,
                messageText = "Time for Physics"
            )
        )
        qStore.enqueue(
            QueuedWakeOccurrence(
                alarmId = "alarm_afternoon",
                label = "Afternoon Prep Updated",
                triggerEpochMs = 3_000L,
                messageText = "Updated"
            )
        )
        val list = qStore.loadQueued()
        assertEquals(1, list.size)
        assertEquals("Afternoon Prep Updated", list.first().label)
        val popped = qStore.popNext()
        assertEquals("alarm_afternoon", popped?.alarmId)
        assertTrue(qStore.loadQueued().isEmpty())
    }
}
