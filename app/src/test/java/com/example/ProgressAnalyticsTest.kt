package com.example

import com.example.core.ProgressAnalyticsEngine
import com.example.core.TrendDirection
import com.example.model.ActivityCategory
import com.example.model.ActivityEvent
import com.example.model.ActivityEventSource
import com.example.model.DevicePlatform
import com.example.model.FocusOutcome
import com.example.model.StudyLog
import com.example.model.StudySubject
import com.example.model.StudyTopic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressAnalyticsTest {

    @Test
    fun analyticsSeparatesVerifiedVsManualAndDetectsRecoveriesAndSubjectDeficits() {
        val trailing30 = (29 downTo 0).map { offset ->
            val dayNum = 30 - offset
            "2026-11-%02d".format(dayNum)
        }
        val todayKey = trailing30.last() // 2026-11-30
        val weekSet = trailing30.takeLast(7).toSet()

        val math = StudySubject(
            id = "sub_math",
            name = "Mathematics",
            weeklyTargetHours = 5.0 // 300m weekly plan
        )
        val logs = listOf(
            // Prior 7 days: modest activity
            StudyLog(
                id = "l1",
                subjectId = "sub_math",
                subjectName = "Mathematics",
                dateKey = trailing30[20],
                studiedMinutes = 30L,
                durationSeconds = 1800L,
                source = ActivityEventSource.FOCUS_TIMER.name,
                focusOutcome = FocusOutcome.COMPLETED.name
            ),
            // Setback day followed by recovery next day
            StudyLog(
                id = "l2",
                subjectId = "sub_math",
                subjectName = "Mathematics",
                dateKey = trailing30[27],
                studiedMinutes = 15L,
                distractionMinutes = 25L,
                durationSeconds = 900L,
                source = ActivityEventSource.MANUAL.name,
                focusOutcome = FocusOutcome.SETBACK.name
            ),
            StudyLog(
                id = "l3",
                subjectId = "sub_math",
                subjectName = "Mathematics",
                dateKey = trailing30[28],
                studiedMinutes = 65L,
                durationSeconds = 3900L,
                source = ActivityEventSource.FOCUS_TIMER.name,
                focusOutcome = FocusOutcome.COMPLETED.name
            )
        )

        val events = listOf(
            ActivityEvent(
                id = "ev_1",
                deviceId = "browser_1",
                platform = DevicePlatform.BROWSER.name,
                applicationIdentifier = "chrome",
                domain = "youtube.com",
                activityCategory = ActivityCategory.DISTRACTION.name,
                dateKey = todayKey,
                startedAt = 1000L,
                endedAt = 2200L,
                durationSeconds = 1200L, // 20m distraction
                eventSource = ActivityEventSource.BROWSER_EXTENSION.name
            )
        )

        val report = ProgressAnalyticsEngine.buildAnalytics(
            subjects = listOf(math),
            topics = listOf(StudyTopic(id = "t1", subjectId = "sub_math", topicTitle = "Eigenvalues")),
            logs = logs,
            activityEvents = events,
            dailyTargetMinutes = 60,
            todayKey = todayKey,
            trailing30Keys = trailing30,
            weekDateSet = weekSet
        )

        assertEquals(30, report.thirtyDayPoints.size)
        assertEquals(65, report.verifiedStudyMinutesWeek)
        assertEquals(15, report.manualStudyMinutesWeek)
        assertEquals(20, report.deviceDistractionMinutesWeek)
        assertEquals(1, report.trendReport.recoveryCountAfterSetbacks)
        assertEquals(TrendDirection.IMPROVING, report.trendReport.trendDirection)
        assertTrue(report.trendReport.laggingSubjects.any { it.subjectId == "sub_math" })

        val manualTimelineItem = report.timeline.first { it.id == "log_l2" }
        val timerTimelineItem = report.timeline.first { it.id == "log_l3" }
        assertFalse(manualTimelineItem.isVerified)
        assertTrue(timerTimelineItem.isVerified)
    }

    @Test
    fun analyticsSuppressesWindowsBrowserDoubleCountingAndCapsOverlappingIntervals() {
        val today = "2026-12-05"
        val trailing30 = (29 downTo 0).map { offset ->
            val dayNum = 30 - offset
            if (offset == 0) today else "2026-11-%02d".format(dayNum.coerceIn(1, 30))
        }
        val weekSet = trailing30.takeLast(7).toSet()

        val events = listOf(
            // Chrome Extension logs 20m distraction on reddit.com (100_000..1_300_000)
            ActivityEvent(
                id = "browser_reddit",
                deviceId = "chrome_1",
                platform = DevicePlatform.BROWSER.name,
                applicationIdentifier = "reddit.com",
                domain = "reddit.com",
                activityCategory = ActivityCategory.DISTRACTION.name,
                dateKey = today,
                startedAt = 100_000L,
                endedAt = 1_300_000L,
                durationSeconds = 1200L,
                eventSource = ActivityEventSource.BROWSER_EXTENSION.name
            ),
            // Overlapping Chrome Extension event (should union rather than sum both full durations)
            ActivityEvent(
                id = "browser_instagram",
                deviceId = "chrome_1",
                platform = DevicePlatform.BROWSER.name,
                applicationIdentifier = "instagram.com",
                domain = "instagram.com",
                activityCategory = ActivityCategory.DISTRACTION.name,
                dateKey = today,
                startedAt = 700_000L,
                endedAt = 1_600_000L,
                durationSeconds = 900L,
                eventSource = ActivityEventSource.BROWSER_EXTENSION.name
            ),
            // Windows companion logs chrome.exe on the same day -> MUST BE SUPPRESSED
            ActivityEvent(
                id = "win_chrome",
                deviceId = "win_1",
                platform = DevicePlatform.WINDOWS.name,
                applicationIdentifier = "chrome.exe",
                activityCategory = ActivityCategory.DISTRACTION.name,
                dateKey = today,
                startedAt = 100_000L,
                endedAt = 1_600_000L,
                durationSeconds = 1500L,
                eventSource = ActivityEventSource.WINDOWS_AGENT.name
            ),
            // Windows companion logs non-browser IDE pycharm64.exe -> MUST BE KEPT
            ActivityEvent(
                id = "win_pycharm",
                deviceId = "win_1",
                platform = DevicePlatform.WINDOWS.name,
                applicationIdentifier = "pycharm64.exe",
                activityCategory = ActivityCategory.STUDY.name,
                dateKey = today,
                startedAt = 2_000_000L,
                endedAt = 3_800_000L,
                durationSeconds = 1800L, // 30m
                eventSource = ActivityEventSource.WINDOWS_AGENT.name
            )
        )

        val deduped = ProgressAnalyticsEngine.deduplicateActivityEvents(events)
        assertFalse(deduped.any { it.id == "win_chrome" })
        assertTrue(deduped.any { it.id == "win_pycharm" })

        val report = ProgressAnalyticsEngine.buildAnalytics(
            subjects = emptyList(),
            topics = emptyList(),
            logs = emptyList(),
            activityEvents = events,
            dailyTargetMinutes = 60,
            todayKey = today,
            trailing30Keys = trailing30,
            weekDateSet = weekSet
        )

        // [100_000..1_600_000] = 1500s = 25m (not 20+15+25 = 60m)
        assertEquals(25, report.deviceDistractionMinutesWeek)
        // pycharm64.exe 1800s = 30m
        assertEquals(30, report.thirtyDayPoints.last().deviceStudyMinutes)
    }

    @Test
    fun intervalDeduplicationPreservesNonOverlappingBrowserUsageAndHandlesEdgeCases() {
        val t0 = 1_765_000_000_000L
        fun winEvt(
            id: String,
            app: String,
            start: Long,
            end: Long,
            dateKey: String = "2026-12-06"
        ) = ActivityEvent(
            id = id,
            deviceId = "win_1",
            platform = DevicePlatform.WINDOWS.name,
            applicationIdentifier = app,
            activityCategory = if (app == "obsidian.exe") {
                ActivityCategory.STUDY.name
            } else {
                ActivityCategory.DISTRACTION.name
            },
            dateKey = dateKey,
            startedAt = start,
            endedAt = end,
            durationSeconds = if (start > 0L && end > start) (end - start) / 1000L else 300L,
            eventSource = ActivityEventSource.WINDOWS_AGENT.name
        )

        fun extEvt(
            id: String,
            domain: String,
            start: Long,
            end: Long,
            dateKey: String = "2026-12-06"
        ) = ActivityEvent(
            id = id,
            deviceId = "ext_1",
            platform = DevicePlatform.BROWSER.name,
            applicationIdentifier = domain,
            domain = domain,
            activityCategory = ActivityCategory.STUDY.name,
            dateKey = dateKey,
            startedAt = start,
            endedAt = end,
            durationSeconds = if (start > 0L && end > start) (end - start) / 1000L else 120L,
            eventSource = ActivityEventSource.BROWSER_EXTENSION.name
        )

        // 1. Full overlap -> suppressed
        val c1 = ProgressAnalyticsEngine.deduplicateActivityEvents(
            listOf(extEvt("e1", "khan.org", t0, t0 + 600_000L), winEvt("w1", "chrome.exe", t0, t0 + 600_000L))
        )
        assertFalse(c1.any { it.id == "w1" })

        // 2. Partial overlap (Chrome 0..600s, Windows 0..1800s) -> 1200s remaining
        val c2 = ProgressAnalyticsEngine.deduplicateActivityEvents(
            listOf(extEvt("e2", "khan.org", t0, t0 + 600_000L), winEvt("w2", "chrome.exe", t0, t0 + 1_800_000L))
        )
        assertEquals(1200L, c2.first { it.id == "w2" }.durationSeconds)

        // 3. Disjoint same-day msedge.exe usage -> full 1800s preserved
        val c3 = ProgressAnalyticsEngine.deduplicateActivityEvents(
            listOf(
                extEvt("e3", "khan.org", t0, t0 + 600_000L),
                winEvt("w3", "msedge.exe", t0 + 2_000_000L, t0 + 3_800_000L)
            )
        )
        assertEquals(1800L, c3.first { it.id == "w3" }.durationSeconds)

        // 4. Different dateKey -> untouched
        val c4 = ProgressAnalyticsEngine.deduplicateActivityEvents(
            listOf(
                extEvt("e4", "khan.org", t0, t0 + 600_000L, "2026-12-05"),
                winEvt("w4", "chrome.exe", t0, t0 + 600_000L, "2026-12-06")
            )
        )
        assertEquals(600L, c4.first { it.id == "w4" }.durationSeconds)

        // 5. Multiple Chrome gaps inside one Windows block -> 1200s remaining
        val c5 = ProgressAnalyticsEngine.deduplicateActivityEvents(
            listOf(
                extEvt("e5a", "khan.org", t0 + 300_000L, t0 + 600_000L),
                extEvt("e5b", "docs.org", t0 + 900_000L, t0 + 1_200_000L),
                winEvt("w5", "chrome.exe", t0, t0 + 1_800_000L)
            )
        )
        assertEquals(1200L, c5.first { it.id == "w5" }.durationSeconds)

        // 6. Overlapping Chrome segments merged before subtraction -> 300s remaining
        val c6 = ProgressAnalyticsEngine.deduplicateActivityEvents(
            listOf(
                extEvt("e6a", "a.org", t0, t0 + 600_000L),
                extEvt("e6b", "b.org", t0 + 300_000L, t0 + 900_000L),
                winEvt("w6", "chrome.exe", t0, t0 + 1_200_000L)
            )
        )
        assertEquals(300L, c6.first { it.id == "w6" }.durationSeconds)

        // 7. Non-browser Windows app untouched
        val c7 = ProgressAnalyticsEngine.deduplicateActivityEvents(
            listOf(
                extEvt("e7", "khan.org", t0, t0 + 1_800_000L),
                winEvt("w7", "obsidian.exe", t0, t0 + 1_800_000L)
            )
        )
        assertEquals(1800L, c7.first { it.id == "w7" }.durationSeconds)

        // 8. Zero/invalid timestamps handled safely
        val c8 = ProgressAnalyticsEngine.deduplicateActivityEvents(
            listOf(
                extEvt("e8_bad", "bad.org", 0L, 0L),
                winEvt("w8_bad", "chrome.exe", -10L, -5L),
                winEvt("w8_valid", "firefox.exe", t0, t0 + 300_000L)
            )
        )
        assertEquals(300L, c8.first { it.id == "w8_bad" }.durationSeconds)
        assertEquals(300L, c8.first { it.id == "w8_valid" }.durationSeconds)
    }
}
