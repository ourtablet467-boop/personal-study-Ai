package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.SproutAiService
import com.example.core.DateUtils
import com.example.core.ProgressAnalyticsEngine
import com.example.data.LocalAcademicCache
import com.example.data.StudyRepository
import com.example.model.AcademicRecord
import com.example.model.AcademicValidation
import com.example.model.AccountabilityMode
import com.example.model.AppLanguage
import com.example.model.CompanionMood
import com.example.model.DayOfWeekKey
import com.example.model.LeaderboardTier
import com.example.model.MemoryCategory
import com.example.model.MemorySource
import com.example.model.PersonalMemory
import com.example.model.StudySubject
import com.example.model.SyncStatus
import com.example.model.UserProfile
import com.example.viewmodel.StudyDashboardData
import com.example.viewmodel.StudyViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AcademicMemoryLogicTest {

    @Test
    fun `normalizeMemoryKey deduplicates casing punctuation and Bangla text deterministically`() {
        val k1 = AcademicValidation.normalizeMemoryKey("GOAL", "  BUET CSE Admission! ")
        val k2 = AcademicValidation.normalizeMemoryKey("goal", "buet cse admission")
        assertEquals(k1, k2)
        assertEquals("goal_buet_cse_admission", k1)

        val bnKey = AcademicValidation.normalizeMemoryKey("ACADEMIC", "পদার্থবিজ্ঞান অধ্যায় ২")
        assertTrue(bnKey.startsWith("academic_"))
        assertTrue(bnKey.length > "academic_".length)
    }

    @Test
    fun `resolveConfirmedFlag enforces unconfirmed AI_INFERRED and DOCUMENT entries`() {
        assertFalse(AcademicValidation.resolveConfirmedFlag(MemorySource.AI_INFERRED, requestedConfirmed = true))
        assertFalse(AcademicValidation.resolveConfirmedFlag(MemorySource.DOCUMENT, requestedConfirmed = true))
        assertTrue(AcademicValidation.resolveConfirmedFlag(MemorySource.USER, requestedConfirmed = false))
        assertTrue(AcademicValidation.resolveConfirmedFlag(MemorySource.SYSTEM, requestedConfirmed = true))
        assertFalse(AcademicValidation.resolveConfirmedFlag(MemorySource.SYSTEM, requestedConfirmed = false))
    }

    @Test
    fun `validateAcademicRecord rejects marks exceeding maxMarks and malformed dates`() {
        assertNotNull(
            AcademicValidation.validateAcademicRecord(
                examTitle = "Physics CT 2",
                subjectName = "Physics",
                examDateKey = "2026-12-01",
                marks = 55.0,
                maxMarks = 50.0
            )
        )
        assertNotNull(
            AcademicValidation.validateAcademicRecord(
                examTitle = "Physics CT 2",
                subjectName = "Physics",
                examDateKey = "12/01/2026",
                marks = 42.0,
                maxMarks = 50.0
            )
        )
        assertNull(
            AcademicValidation.validateAcademicRecord(
                examTitle = "Physics CT 2",
                subjectName = "Physics",
                examDateKey = "2026-12-01",
                marks = 42.0,
                maxMarks = 50.0
            )
        )
    }

    @Test
    fun `computeGradeLabel follows Bangladesh HSC grading scale`() {
        assertEquals("A+", AcademicValidation.computeGradeLabel(80.0, 100.0))
        assertEquals("A", AcademicValidation.computeGradeLabel(35.0, 50.0))
        assertEquals("A-", AcademicValidation.computeGradeLabel(62.0, 100.0))
        assertEquals("F", AcademicValidation.computeGradeLabel(15.0, 50.0))
    }

    @Test
    fun `computeProfileCompleteness computes bounded percentage from real fields only`() {
        val emptyProfile = UserProfile(displayName = "Learner")
        assertEquals(0, AcademicValidation.computeProfileCompleteness(emptyProfile, emptyList(), emptyList(), emptyList()))

        val fullProfile = UserProfile(
            displayName = "Rafiq",
            collegeName = "Dhaka College",
            mainAcademicTarget = "HSC 2027 Golden A+",
            admissionGoal = "BUET CSE",
            collegeScheduleSummary = "Sun-Thu 8am-1pm"
        )
        val memories = listOf(PersonalMemory(id = "m1", title = "Note", content = "Math evening", confirmedByUser = true))
        val records = listOf(AcademicRecord(id = "r1", examTitle = "CT 1", subjectName = "Physics", marks = 44.0, maxMarks = 50.0))
        val subjects = listOf(StudySubject(id = "s1", name = "Physics"))

        assertEquals(100, AcademicValidation.computeProfileCompleteness(fullProfile, memories, records, subjects))
    }

    @Test
    fun `leaderboard tiers resolve accurately for XP boundaries`() {
        assertEquals(LeaderboardTier.IRON, LeaderboardTier.forXp(0))
        assertEquals(LeaderboardTier.BRONZE, LeaderboardTier.forXp(250))
        assertEquals(LeaderboardTier.SILVER, LeaderboardTier.forXp(750))
        assertEquals(LeaderboardTier.GOLD, LeaderboardTier.forXp(1500))
        assertEquals(LeaderboardTier.DIAMOND, LeaderboardTier.forXp(3000))
        assertEquals(LeaderboardTier.PLATINUM, LeaderboardTier.forXp(5500))
        assertEquals(LeaderboardTier.INFINITY, LeaderboardTier.forXp(9500))
    }

    @Test
    fun `local academic cache persists profile memories and exam records offline`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cache = LocalAcademicCache(context)
        val uid = "test_uid_offline_1"

        val profile = UserProfile(
            userId = uid,
            displayName = "Tasnim",
            educationBoard = "Dhaka",
            collegeName = "Viqarunnisa Noon College",
            examYear = 2027,
            admissionGoal = "Dhaka Medical",
            preferredLanguage = AppLanguage.BN.code,
            accountabilityMode = AccountabilityMode.VERY_STRICT.name,
            onboardingCompleted = true
        )
        val memories = listOf(
            PersonalMemory(
                id = "m_1",
                userId = uid,
                category = MemoryCategory.GOAL.name,
                title = "Target Rank",
                content = "Top 200 Medical",
                source = MemorySource.USER.name,
                confirmedByUser = true
            )
        )
        val records = listOf(
            AcademicRecord(
                id = "r_1",
                userId = uid,
                examTitle = "Biology Monthly",
                subjectName = "Biology",
                examDateKey = "2026-12-01",
                marks = 45.0,
                maxMarks = 50.0,
                grade = "A+"
            )
        )

        cache.saveProfile(uid, profile, SyncStatus.PENDING_SYNC)
        cache.saveMemories(uid, memories, SyncStatus.PENDING_SYNC)
        cache.saveRecords(uid, records, SyncStatus.PENDING_SYNC)

        val restored = cache.loadSnapshot(uid)
        assertEquals("Tasnim", restored.profile?.displayName)
        assertEquals("Viqarunnisa Noon College", restored.profile?.collegeName)
        assertEquals("BN", restored.profile?.preferredLanguage)
        assertEquals(SyncStatus.PENDING_SYNC, restored.syncStatus)
        assertEquals(1, restored.memories.size)
        assertEquals("Top 200 Medical", restored.memories.first().content)
        assertEquals(1, restored.records.size)
        assertEquals("A+", restored.records.first().grade)
    }

    @Test
    fun `buildAcademicContextSummary excludes unconfirmed AI_INFERRED memories`() {
        val confirmedMemory = PersonalMemory(
            id = "m_confirmed",
            category = MemoryCategory.GOAL.name,
            title = "Approved Goal",
            content = "BUET EEE",
            source = MemorySource.USER.name,
            confirmedByUser = true
        )
        val unconfirmedMemory = PersonalMemory(
            id = "m_pending",
            category = MemoryCategory.BEHAVIOR.name,
            title = "Unconfirmed Guess",
            content = "SECRET_UNCONFIRMED_TOKEN",
            source = MemorySource.AI_INFERRED.name,
            confirmedByUser = false
        )
        val dash = StudyDashboardData(
            profile = UserProfile(
                userId = "u1",
                displayName = "Nadia",
                educationBoard = "Dhaka",
                collegeName = "Holy Cross College",
                examYear = 2027,
                mainAcademicTarget = "HSC 2027 A+",
                admissionGoal = "BUET"
            ),
            subjects = emptyList(),
            topics = emptyList(),
            studyLogs = emptyList(),
            companionMessages = emptyList(),
            activityEvents = emptyList(),
            appRules = emptyList(),
            todayDayKey = DayOfWeekKey.SAT,
            todayTopics = emptyList(),
            todaySubjects = emptyList(),
            todayStudiedMinutes = 0,
            todayTargetMinutes = 120,
            currentStreakDays = 0,
            totalDistractionMinutesThisWeek = 0,
            totalStudiedMinutesThisWeek = 0,
            completedTopicsCount = 0,
            totalTopicsCount = 0,
            subjectProgress = emptyList(),
            weeklyConsistency = emptyList(),
            setbackLogs = emptyList(),
            analytics = ProgressAnalyticsEngine.buildAnalytics(
                subjects = emptyList(),
                topics = emptyList(),
                logs = emptyList(),
                activityEvents = emptyList(),
                dailyTargetMinutes = 120,
                todayKey = DateUtils.todayDateKey(),
                weekDateSet = DateUtils.currentWeekDateKeys().values.toSet()
            ),
            recommendedMood = CompanionMood.IDLE,
            memories = listOf(confirmedMemory, unconfirmedMemory)
        )

        val summary = StudyViewModel.formatAcademicContextSummary(dash)
        assertTrue(summary.contains("BUET EEE"))
        assertTrue(summary.contains("HSC Science 2027"))
        assertTrue(summary.contains("Dhaka"))
        assertFalse(summary.contains("SECRET_UNCONFIRMED_TOKEN"))
    }
}
