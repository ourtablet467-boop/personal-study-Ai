package com.example

import android.app.AlarmManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.alarm.LightConfirmationTracker
import com.example.alarm.LightRoutinePersistedState
import com.example.alarm.WakeAlarmAudioStateMachine
import com.example.alarm.WakeAlarmConfig
import com.example.alarm.WakeAlarmConfigStore
import com.example.alarm.WakeAlarmMessages
import com.example.alarm.WakeAlarmScheduler
import com.example.alarm.WakeAlarmScreen
import com.example.alarm.WakeAudioPhase
import com.example.alarm.WakeLightRoutineStore
import com.example.alarm.WakeMessageStyle
import com.example.model.AppLanguage
import com.example.model.DayOfWeekKey
import com.example.ui.theme.SproutTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `scheduler reports exact status honestly based on permission and cancels when disabled`() {
        val context = RuntimeEnvironment.getApplication()
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAm = Shadows.shadowOf(am)

        val enabledCfg = WakeAlarmConfig(enabled = true, hour = 5, minute = 45)
        val result = WakeAlarmScheduler.syncSchedule(context, enabledCfg)
        assertTrue(result.scheduled)
        assertEquals(WakeAlarmScheduler.canScheduleExactAlarms(context), result.exactUsed)
        assertTrue(result.triggerAtEpochMs > System.currentTimeMillis())

        val disabledCfg = enabledCfg.copy(enabled = false)
        val offResult = WakeAlarmScheduler.syncSchedule(context, disabledCfg)
        assertFalse(offResult.scheduled)
        assertFalse(offResult.exactUsed)
        assertEquals(0L, offResult.triggerAtEpochMs)
        assertEquals(0, shadowAm.scheduledAlarms.size)
    }

    @Test
    fun `light routine completes continuously and handles darkness reset and pause without false time`() {
        val tracker = LightConfirmationTracker(
            thresholdLux = 75f,
            requiredMinutes = 1, // 60s for deterministic fast step testing
            gracePeriodMs = 8_000L,
            sensorAvailable = true
        )
        var now = 1_000_000L
        tracker.onMonitoringResumed(now)

        // Bright room sampled -> advances cleanly per 2s steps
        repeat(10) {
            now += 2_000L
            tracker.onLuxSample(120f, now)
        }
        assertEquals(20_000L, tracker.snapshot().confirmedElapsedMs)
        assertTrue(tracker.snapshot().isLightBrightEnough)

        // Hysteresis keeps latched bright at 60 lx (>= 75 * 0.72 = 54 lx)
        now += 2_000L
        tracker.onLuxSample(60f, now)
        assertEquals(22_000L, tracker.snapshot().confirmedElapsedMs)
        assertTrue(tracker.snapshot().isLightBrightEnough)

        // Pause monitoring for 5 minutes (unmonitored time must NEVER add progress or trigger darkness reset)
        tracker.onMonitoringPaused()
        now += 300_000L
        tracker.onMonitoringResumed(now)
        assertEquals(22_000L, tracker.snapshot().confirmedElapsedMs)
        assertFalse(tracker.snapshot().alarmRetriggeredByDarkness)

        // Room turns dark (< 54 lx) for 9s (> 8s grace) -> resets progress & flags alarm restart
        tracker.onLuxSample(5f, now + 1_000L)
        assertTrue(tracker.snapshot().isInGraceWindow || !tracker.snapshot().isLightBrightEnough)
        tracker.onLuxSample(5f, now + 5_000L)
        assertTrue(tracker.snapshot().isInGraceWindow)
        val afterDark = tracker.onLuxSample(5f, now + 9_500L)
        assertEquals(0L, afterDark.confirmedElapsedMs)
        assertEquals(1, afterDark.darknessResetCount)
        assertTrue(afterDark.alarmRetriggeredByDarkness)

        // Save & restore state across recreation
        val exported = tracker.exportState(triggerEpochMs = 555L)
        val restoredTracker = LightConfirmationTracker(thresholdLux = 75f, requiredMinutes = 1, gracePeriodMs = 8_000L, sensorAvailable = true)
        restoredTracker.restoreState(
            LightRoutinePersistedState(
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
    fun `config store and routine store persist roundtrip and favorite rotation resolves offline`() {
        val context = RuntimeEnvironment.getApplication()
        val store = WakeAlarmConfigStore(context)
        val routineStore = WakeLightRoutineStore(context)

        val cfg = WakeAlarmConfig(
            enabled = true,
            hour = 5,
            minute = 30,
            label = "HSC Dawn Prep",
            style = WakeMessageStyle.FIRM,
            language = AppLanguage.EN,
            favoriteMessageIds = setOf("en_firm_1", "en_firm_2"),
            cachedAiMessages = listOf("Own the quiet dawn for Physics!"),
            rotationIndex = 1,
            exactScheduleUsed = true
        )
        store.saveSync(cfg)
        val loaded = store.loadSync()
        assertEquals(cfg.hour, loaded.hour)
        assertEquals(cfg.minute, loaded.minute)
        assertEquals(cfg.label, loaded.label)
        assertEquals(cfg.favoriteMessageIds, loaded.favoriteMessageIds)
        assertEquals(cfg.cachedAiMessages, loaded.cachedAiMessages)
        assertTrue(loaded.exactScheduleUsed)

        val msg = WakeAlarmMessages.resolveAlarmMessageOffline(loaded)
        assertEquals("en_firm_2", msg.id)

        routineStore.save(LightRoutinePersistedState(triggerEpochMs = 999L, confirmedElapsedMs = 45_000L))
        assertEquals(45_000L, routineStore.loadForTrigger(999L)?.confirmedElapsedMs)
        routineStore.clear()
        assertEquals(null, routineStore.loadForTrigger(999L))
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h920dp")
    fun `wake alarm screen keeps emergency controls accessible and labels manual mode unverified`() {
        composeTestRule.mainClock.autoAdvance = false
        var dismissed = false
        var disabled = false
        composeTestRule.setContent {
            SproutTheme(darkTheme = true) {
                WakeAlarmScreen(
                    config = WakeAlarmConfig(enabled = true, lightRoutineEnabled = true, maxSnoozes = 3),
                    initialMessage = "Turn on the lamp and get ready.",
                    initialStyleLabel = "Direct",
                    isPreview = false,
                    isSnooze = false,
                    triggerEpochMs = 1234L,
                    snoozeCountUsed = 0,
                    hasLightSensor = false,
                    onSilenceToggle = {},
                    onSnooze = {},
                    onDismiss = { dismissed = true },
                    onDisableAlarm = { disabled = true },
                    onRoutineCompleted = {},
                    onOpenNovaApp = {}
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(150L)

        composeTestRule.onNodeWithTag("wake_alarm_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Manual / Unverified Fallback (No Light Sensor on Device)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("alarm_silence_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("alarm_snooze_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("alarm_dismiss_button").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(50L)
        assertTrue(dismissed)
        composeTestRule.onNodeWithTag("alarm_disable_button").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(50L)
        assertTrue(disabled)
    }

    @Test
    fun `audio phase state machine preserves mute on same trigger reentry and restores phase cleanly`() {
        val sm = WakeAlarmAudioStateMachine()
        val triggerId = 1_765_000_000_000L

        // 1. Alarm triggers -> RINGING (alert ring mode + vibration)
        val triggered = sm.onAlarmTriggered(triggerId, musicEnabled = true, vibrationEnabled = true)
        assertEquals(WakeAudioPhase.RINGING, sm.currentPhase)
        assertTrue(triggered.shouldStartPlayback)
        assertTrue(triggered.isAlertRingMode)
        assertTrue(triggered.allowVibration)

        // 2. User mutes -> stays muted even if Activity recreates / ensures sync on same trigger
        val muted = sm.setMuted(silenced = true, musicEnabled = true, vibrationEnabled = true)
        assertTrue(sm.isMuted)
        assertTrue(muted.shouldStopAll)

        val reentry = sm.ensureActivitySynced(triggerId, musicEnabled = true, vibrationEnabled = true)
        assertFalse(reentry.shouldStartPlayback)
        assertTrue(sm.isMuted)
        assertEquals(WakeAudioPhase.RINGING, sm.currentPhase)

        // 3. Starting light routine transitions to LIGHT_ROUTINE_AMBIENCE while still muted
        val startAmbMuted = sm.onStartLightRoutine(triggerId, musicEnabled = true)
        assertEquals(WakeAudioPhase.LIGHT_ROUTINE_AMBIENCE, sm.currentPhase)
        assertFalse(startAmbMuted.shouldStartPlayback)
        assertTrue(sm.isMuted)

        // 4. Unmuting during light routine restores ambience ONLY (NOT alert ring mode, NO vibration)
        val unmutedAmb = sm.setMuted(silenced = false, musicEnabled = true, vibrationEnabled = true)
        assertFalse(sm.isMuted)
        assertTrue(unmutedAmb.shouldStartPlayback)
        assertFalse(unmutedAmb.isAlertRingMode)
        assertFalse(unmutedAmb.allowVibration)

        // 5. Darkness retrigger enters DARKNESS_REMINDER in alert mode, repeated calls do not restart
        val dark = sm.onDarknessRetrigger(triggerId, musicEnabled = true, vibrationEnabled = true)
        assertEquals(WakeAudioPhase.DARKNESS_REMINDER, sm.currentPhase)
        assertTrue(dark.shouldStartPlayback)
        assertTrue(dark.isAlertRingMode)
        assertTrue(dark.allowVibration)

        val darkRepeat = sm.onDarknessRetrigger(triggerId, musicEnabled = true, vibrationEnabled = true)
        assertFalse(darkRepeat.shouldStartPlayback)

        // 6. Routine completion stops everything permanently and moves to COMPLETED
        val done = sm.onComplete()
        assertEquals(WakeAudioPhase.COMPLETED, sm.currentPhase)
        assertTrue(done.shouldStopAll)
        val unmuteAfterDone = sm.setMuted(silenced = false, musicEnabled = true, vibrationEnabled = true)
        assertFalse(unmuteAfterDone.shouldStartPlayback)

        // 7. Full-screen intent helper runs cleanly on SDK 36
        val context = RuntimeEnvironment.getApplication()
        // Just verify helper executes and returns a settings intent on API 34+
        val fsIntent = WakeAlarmScheduler.createFullScreenIntentSettingsIntent(context)
        assertTrue(fsIntent != null)
        // Verify boolean check does not throw
        WakeAlarmScheduler.canUseFullScreenIntent(context)
    }
}
