package com.example

import com.example.core.DateUtils
import com.example.core.ProgressAnalyticsEngine
import com.example.data.LocalPseudoRivalCache
import com.example.model.DayOfWeekKey
import com.example.model.PseudoRivalProfile
import com.example.model.PseudoRivalStatus
import com.example.model.ReadingRoomFilter
import com.example.model.RivalStudyWindow
import com.example.model.UserProfile
import com.example.rivals.PseudoRivalSimulationEngine
import com.example.viewmodel.StudyDashboardData
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PseudoRivalSimulationTest {

    private fun testRival(
        id: String = "rival_1",
        paused: Boolean = false,
        archived: Boolean = false,
        restDay: DayOfWeekKey = DayOfWeekKey.FRI,
        resetEpoch: Long = 0L
    ) = PseudoRivalProfile(
        id = id,
        userId = "u1",
        displayName = "Zara (AI Sim)",
        subjectsCsv = "Physics, Chemistry, Higher Math",
        dailyTargetMinMin = 240L,
        dailyTargetMaxMin = 420L,
        preferredStudyWindow = RivalStudyWindow.MORNING.name,
        sessionMinMinutes = 40L,
        sessionMaxMinutes = 60L,
        breakMinutes = 10L,
        restDayKey = restDay.name,
        consistencyPercent = 90L,
        variabilityPercent = 20L,
        paused = paused,
        archived = archived,
        historyResetEpochMs = resetEpoch
    )

    private fun sampleDashboard(todayMinutes: Int = 180): StudyDashboardData {
        val today = DateUtils.todayDateKey()
        val weekSet = DateUtils.currentWeekDateKeys().values.toSet()
        return StudyDashboardData(
            profile = UserProfile(userId = "u1", displayName = "Farhan", mainAcademicTarget = "HSC 2027"),
            subjects = emptyList(),
            topics = emptyList(),
            studyLogs = emptyList(),
            companionMessages = emptyList(),
            activityEvents = emptyList(),
            appRules = emptyList(),
            todayDayKey = DayOfWeekKey.SAT,
            todayTopics = emptyList(),
            todaySubjects = emptyList(),
            todayStudiedMinutes = todayMinutes,
            todayTargetMinutes = 180,
            currentStreakDays = 5,
            totalDistractionMinutesThisWeek = 0,
            totalStudiedMinutesThisWeek = todayMinutes,
            completedTopicsCount = 3,
            totalTopicsCount = 5,
            subjectProgress = emptyList(),
            weeklyConsistency = emptyList(),
            setbackLogs = emptyList(),
            analytics = ProgressAnalyticsEngine.buildAnalytics(
                subjects = emptyList(),
                topics = emptyList(),
                logs = emptyList(),
                activityEvents = emptyList(),
                dailyTargetMinutes = 180,
                todayKey = today,
                weekDateSet = weekSet
            ),
            recommendedMood = com.example.model.CompanionMood.HAPPY,
            recommendedNovaState = com.example.ui.components.NovaAnimState.HAPPY
        )
    }

    @Test
    fun `simulation output is deterministic and capped at healthy 540 min daily maximum`() {
        val extreme = PseudoRivalProfile(
            id = "extreme_r",
            userId = "u1",
            displayName = "Extreme Cap Check",
            dailyTargetMinMin = 420L,
            dailyTargetMaxMin = 999L, // intentionally above cap to verify enforcement
            consistencyPercent = 96L,
            variabilityPercent = 45L,
            restDayKey = DayOfWeekKey.THU.name
        )
        // Pick a Saturday in 2026 (non-rest day)
        val run1 = PseudoRivalSimulationEngine.buildLiveState(extreme, todayDateKey = "2026-12-05", currentMinuteOfDay = 23 * 60 + 20)
        val run2 = PseudoRivalSimulationEngine.buildLiveState(extreme, todayDateKey = "2026-12-05", currentMinuteOfDay = 23 * 60 + 20)

        assertEquals(run1.todayStudiedMinutes, run2.todayStudiedMinutes)
        assertEquals(run1.scorePoints, run2.scorePoints)
        assertTrue(run1.todayStudiedMinutes <= PseudoRivalSimulationEngine.MAX_HEALTHY_DAILY_MINUTES)
    }

    @Test
    fun `paused and archived and history reset behave accurately in simulation and room`() {
        val pausedRival = testRival(paused = true)
        val livePaused = PseudoRivalSimulationEngine.buildLiveState(pausedRival, todayDateKey = "2026-12-05", currentMinuteOfDay = 12 * 60)
        assertEquals(PseudoRivalStatus.INACTIVE, livePaused.status)
        assertEquals(0, livePaused.todayStudiedMinutes)

        val archivedRival = testRival(id = "arch_1", archived = true)
        val activeRival = testRival(id = "act_1", archived = false)
        val room = PseudoRivalSimulationEngine.buildReadingRoomParticipants(
            data = sampleDashboard(),
            rivals = listOf(archivedRival, activeRival),
            filter = ReadingRoomFilter.TODAY
        )
        assertTrue(room.any { it.isCurrentUser && !it.isPseudoRival })
        assertTrue(room.any { it.id == "act_1" && it.isPseudoRival })
        assertFalse(room.any { it.id == "arch_1" })

        val resetRival = testRival(id = "reset_1", resetEpoch = System.currentTimeMillis() + 86_400_000L)
        val afterReset = PseudoRivalSimulationEngine.buildLiveState(resetRival, todayDateKey = "2026-12-05", currentMinuteOfDay = 10 * 60)
        // Past 13 days prior to resetEpoch are zeroed out so weekStudiedMinutes == todayStudiedMinutes
        assertEquals(afterReset.todayStudiedMinutes, afterReset.weekStudiedMinutes)
    }

    @Test
    fun `diminishing returns scoring rewards sustainable study cleanly and starter pack is valid`() {
        val s4h = PseudoRivalSimulationEngine.calculateFairScore(240, 2, 3)
        val s6h = PseudoRivalSimulationEngine.calculateFairScore(360, 2, 3)
        val s9h = PseudoRivalSimulationEngine.calculateFairScore(540, 2, 3)

        // First 4h gives +240 pts; hours 5-6 give +60 pts; hours 7-9 give +45 pts
        assertEquals(60, s6h - s4h)
        assertEquals(45, s9h - s6h)

        val starters = PseudoRivalSimulationEngine.starterSampleRivals("u1")
        assertEquals(3, starters.size)
        assertTrue(starters.all { it.dailyTargetMaxMin <= PseudoRivalSimulationEngine.MAX_HEALTHY_DAILY_MINUTES })
    }

    @Test
    fun `local pseudo rival cache saves and restores rivals via DataStore`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val cache = LocalPseudoRivalCache(context)
        val item = testRival(id = "cached_1")
        cache.saveRivals("user_cache_test", listOf(item))

        val loaded = cache.observeRivals("user_cache_test").first()
        assertEquals(1, loaded.size)
        assertEquals("Zara (AI Sim)", loaded.first().displayName)
    }
}
