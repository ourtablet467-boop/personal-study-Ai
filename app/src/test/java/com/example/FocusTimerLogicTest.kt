package com.example

import com.example.core.PersistedFocusSession
import com.example.model.FocusSessionStatus
import com.example.model.StudyLog
import org.junit.Assert.assertEquals
import org.junit.Test

class FocusTimerLogicTest {

    @Test
    fun activeTimerUsesElapsedAnchorAndIgnoresPausedDuration() {
        val started = PersistedFocusSession(
            sessionId = "sess_1",
            subjectId = "math",
            subjectName = "Calculus",
            topicTitle = "Integrals",
            targetMinutes = 25,
            status = FocusSessionStatus.ACTIVE,
            accumulatedSeconds = 0L,
            runAnchorElapsedMs = 10_000L,
            runAnchorWallMs = 1_000_000L,
            distractionMinutes = 0,
            startedEpochMs = 1_000_000L,
            targetNotified = false
        )

        // 90 seconds active
        assertEquals(90L, started.computeElapsedSeconds(nowElapsedMs = 100_000L, nowWallMs = 1_090_000L))

        val paused = started.pause(nowElapsedMs = 100_000L, nowWallMs = 1_090_000L)
        assertEquals(FocusSessionStatus.PAUSED, paused.status)
        assertEquals(90L, paused.accumulatedSeconds)

        // 10 minutes pass while paused -> elapsed stays 90s
        assertEquals(90L, paused.computeElapsedSeconds(nowElapsedMs = 700_000L, nowWallMs = 1_690_000L))

        val resumed = paused.resume(nowElapsedMs = 700_000L, nowWallMs = 1_690_000L)
        assertEquals(120L, resumed.computeElapsedSeconds(nowElapsedMs = 730_000L, nowWallMs = 1_720_000L))
    }

    @Test
    fun elapsedTimerFallsBackToWallClockAfterSimulatedReboot() {
        val preReboot = PersistedFocusSession(
            sessionId = "sess_boot",
            subjectId = "bio",
            subjectName = "Biology",
            topicTitle = "",
            targetMinutes = 30,
            status = FocusSessionStatus.ACTIVE,
            accumulatedSeconds = 120L,
            runAnchorElapsedMs = 500_000L,
            runAnchorWallMs = 2_000_000L,
            distractionMinutes = 0,
            startedEpochMs = 1_880_000L,
            targetNotified = false
        )

        // After reboot, elapsedRealtime() resets lower than anchor -> falls back to wall clock delta (60s)
        val total = preReboot.computeElapsedSeconds(nowElapsedMs = 15_000L, nowWallMs = 2_060_000L)
        assertEquals(180L, total)
    }

    @Test
    fun shortOneSecondSessionNeverRoundsUpToOneMinute() {
        assertEquals(0, PersistedFocusSession.wholeMinutesFromSeconds(1L))
        assertEquals(0, PersistedFocusSession.wholeMinutesFromSeconds(59L))
        assertEquals(1, PersistedFocusSession.wholeMinutesFromSeconds(60L))
        assertEquals(1, PersistedFocusSession.wholeMinutesFromSeconds(119L))

        val exactLog = StudyLog(studiedMinutes = 0L, durationSeconds = 42L)
        assertEquals(42L, exactLog.effectiveStudySeconds())

        val legacyLog = StudyLog(studiedMinutes = 25L, durationSeconds = 0L)
        assertEquals(1500L, legacyLog.effectiveStudySeconds())
    }
}
