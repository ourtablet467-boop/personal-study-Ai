package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.core.DateUtils
import com.example.core.ProgressAnalyticsEngine
import com.example.model.AcademicRecord
import com.example.model.AccountabilityMode
import com.example.model.AiStreamState
import com.example.model.AppLanguage
import com.example.model.CompanionMood
import com.example.model.DayOfWeekKey
import com.example.model.MemoryCategory
import com.example.model.MemorySource
import com.example.model.OnboardingSubmission
import com.example.model.PersonalMemory
import com.example.model.SyncStatus
import com.example.model.UserProfile
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaFullScreenScene
import com.example.ui.components.NovaFullScreenSceneOverlay
import com.example.ui.components.NovaReactionState
import com.example.ui.components.NovaSceneType
import com.example.ui.i18n.NovaStrings
import com.example.ui.screens.BattleScreen
import com.example.ui.screens.OnboardingFlowScreen
import com.example.ui.screens.PlannerHubScreen
import com.example.ui.screens.ProfileHubScreen
import com.example.ui.screens.ProgressScreen
import com.example.ui.theme.SproutTheme
import com.example.viewmodel.PlatformStatusSnapshot
import com.example.viewmodel.StudyDashboardData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NovaPart1UiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleDashboardData(
        xp: Long = 320L,
        memories: List<PersonalMemory> = emptyList(),
        records: List<AcademicRecord> = emptyList()
    ): StudyDashboardData {
        val today = DateUtils.todayDateKey()
        val weekSet = DateUtils.currentWeekDateKeys().values.toSet()
        return StudyDashboardData(
            profile = UserProfile(
                userId = "u_hsc",
                displayName = "Farhan",
                educationBoard = "Dhaka",
                collegeName = "Notre Dame College",
                examYear = 2027,
                mainAcademicTarget = "HSC 2027 Golden A+",
                admissionGoal = "BUET CSE",
                preferredLanguage = AppLanguage.EN.code,
                accountabilityMode = AccountabilityMode.STRICT.name,
                onboardingCompleted = true,
                xpPoints = xp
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
            todayStudiedMinutes = 30,
            todayTargetMinutes = 120,
            currentStreakDays = 3,
            totalDistractionMinutesThisWeek = 10,
            totalStudiedMinutesThisWeek = 90,
            completedTopicsCount = 2,
            totalTopicsCount = 4,
            subjectProgress = emptyList(),
            weeklyConsistency = emptyList(),
            setbackLogs = emptyList(),
            analytics = ProgressAnalyticsEngine.buildAnalytics(
                subjects = emptyList(),
                topics = emptyList(),
                logs = emptyList(),
                activityEvents = emptyList(),
                dailyTargetMinutes = 120,
                todayKey = today,
                weekDateSet = weekSet
            ),
            recommendedMood = CompanionMood.HAPPY,
            recommendedNovaState = NovaAnimState.HAPPY,
            memories = memories,
            academicRecords = records,
            syncStatus = SyncStatus.SYNCED,
            profileCompletenessPercent = 80
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h740dp")
    fun `all 5 bottom navigation tabs display simultaneously on compact 360dp phone`() {
        var currentTab by mutableStateOf(NovaDestination.HOME)
        composeTestRule.setContent {
            SproutTheme {
                NovaBottomNavigationBar(
                    currentTab = currentTab,
                    strings = NovaStrings.get(AppLanguage.EN),
                    onSelectTab = { currentTab = it }
                )
            }
        }

        assertEquals(5, NovaDestination.entries.size)
        NovaDestination.entries.forEach { dest ->
            composeTestRule.onNodeWithTag("nav_${dest.routeId}").assertIsDisplayed()
        }

        composeTestRule.onNodeWithTag("nav_todo").performClick()
        assertEquals(NovaDestination.TODO, currentTab)
        composeTestRule.onNodeWithTag("nav_calendar").performClick()
        assertEquals(NovaDestination.CALENDAR, currentTab)
        composeTestRule.onNodeWithTag("nav_statistics").performClick()
        assertEquals(NovaDestination.STATISTICS, currentTab)
        composeTestRule.onNodeWithTag("nav_battle").performClick()
        assertEquals(NovaDestination.BATTLE, currentTab)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp")
    fun `onboarding flow switches EN and BN and completes HSC 2027 submission`() {
        composeTestRule.mainClock.autoAdvance = false
        var submitted: OnboardingSubmission? = null
        composeTestRule.setContent {
            SproutTheme {
                OnboardingFlowScreen(
                    profile = UserProfile(displayName = ""),
                    onComplete = { submitted = it },
                    onSkip = {}
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(150L)

        composeTestRule.onNodeWithTag("onboarding_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_lang_BN").performClick()
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.onNodeWithText("স্বাগতম! আমি NOVA").assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_lang_EN").performClick()
        composeTestRule.mainClock.advanceTimeBy(100L)

        // Step 0 -> 1
        composeTestRule.onNodeWithTag("onboarding_next_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.onNodeWithTag("onboarding_name_input").performTextInput("Tanvir")
        composeTestRule.mainClock.advanceTimeBy(80L)
        // Step 1 -> 2
        composeTestRule.onNodeWithTag("onboarding_next_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.onNodeWithTag("onboarding_admission_input").performTextInput("BUET ME")
        composeTestRule.mainClock.advanceTimeBy(80L)
        // Step 2 -> 3 -> 4 -> 5
        composeTestRule.onNodeWithTag("onboarding_next_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.onNodeWithTag("onboarding_next_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.onNodeWithTag("onboarding_mode_VERY_STRICT").performClick()
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.onNodeWithTag("onboarding_next_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(100L)
        // Finish
        composeTestRule.onNodeWithTag("onboarding_next_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(100L)

        assertNotNull(submitted)
        assertEquals("Tanvir", submitted?.displayName)
        assertEquals(2027, submitted?.examYear)
        assertEquals(AccountabilityMode.VERY_STRICT, submitted?.accountabilityMode)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp")
    fun `planner hub displays 3 equal-prominence input methods`() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            SproutTheme {
                PlannerHubScreen(
                    data = sampleDashboardData(),
                    novaReactionState = NovaReactionState(),
                    onNovaTapped = {},
                    onAddSubject = { _, _, _, _ -> },
                    onDeleteSubject = { _, _ -> },
                    onAddTopic = { _, _, _, _, _ -> },
                    onToggleTopicCompleted = {},
                    onDeleteTopic = {},
                    onLoadSamplePlan = {}
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(150L)

        composeTestRule.onNodeWithTag("planner_take_photo_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("planner_gallery_upload_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("planner_write_plan_card").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp")
    fun `profile hub displays unconfirmed memory confirm action and exam records tab`() {
        var confirmedId: String? = null
        val pendingMem = PersonalMemory(
            id = "mem_ai_1",
            category = MemoryCategory.BEHAVIOR.name,
            title = "Night focus pattern",
            content = "Prefers solving Physics after 8pm",
            source = MemorySource.AI_INFERRED.name,
            confirmedByUser = false
        )
        val record = AcademicRecord(
            id = "rec_1",
            examTitle = "Chemistry CT 1",
            subjectName = "Chemistry",
            examDateKey = "2026-11-28",
            marks = 44.0,
            maxMarks = 50.0,
            grade = "A+"
        )
        composeTestRule.setContent {
            SproutTheme {
                ProfileHubScreen(
                    data = sampleDashboardData(memories = listOf(pendingMem), records = listOf(record)),
                    userEmail = "farhan@example.com",
                    platformStatus = PlatformStatusSnapshot(),
                    companionAiState = AiStreamState.Idle,
                    displayedMood = CompanionMood.HAPPY,
                    aiGuardSnapshot = null,
                    novaReactionState = NovaReactionState(),
                    onNovaTapped = {},
                    onSaveMemory = { _, _, _, _ -> },
                    onConfirmMemory = { confirmedId = it.id },
                    onDeleteMemory = {},
                    onSaveAcademicRecord = { _, _, _, _, _, _, _ -> },
                    onDeleteAcademicRecord = {},
                    onSetLanguageAndMode = { _, _ -> },
                    onReopenOnboarding = {},
                    onSendCompanionMessage = { _, _ -> },
                    onNightlyCheckIn = {},
                    onWeeklyAnalysis = {},
                    onClearChat = {},
                    onSaveSettings = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onOpenUsageAccessSettings = {},
                    onOpenAccessibilitySettings = {},
                    onToggleMonitoringPaused = {},
                    onSyncUsageNow = {},
                    onSaveAppRule = { _, _, _, _, _ -> },
                    onDeleteAppRule = {},
                    onRefreshPermissions = {},
                    onSignOut = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("add_memory_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirm_memory_mem_ai_1").assertIsDisplayed().performClick()
        assertEquals("mem_ai_1", confirmedId)

        composeTestRule.onNodeWithTag("profile_tab_1").performClick()
        composeTestRule.onNodeWithTag("add_exam_record_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Chemistry CT 1").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp")
    fun `battle and statistics screens stay separated cleanly`() {
        composeTestRule.mainClock.autoAdvance = false
        val data = sampleDashboardData(xp = 400L)
        var showBattle by mutableStateOf(true)
        composeTestRule.setContent {
            SproutTheme {
                if (showBattle) {
                    BattleScreen(data = data, onOpenFocusHub = {}, onNovaTapped = {})
                } else {
                    ProgressScreen(
                        data = data,
                        platformStatus = PlatformStatusSnapshot(),
                        onLogManualSession = { _, _, _, _, _, _, _ -> }
                    )
                }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(150L)
        composeTestRule.onNodeWithTag("battle_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("battle_solo_focus_button").assertIsDisplayed()

        composeTestRule.runOnUiThread { showBattle = false }
        composeTestRule.mainClock.advanceTimeBy(150L)
        composeTestRule.onNodeWithTag("statistics_screen").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp")
    fun `fullscreen nova scene overlay displays and dismisses on skip`() {
        var dismissed = false
        val scene = NovaFullScreenScene(
            type = NovaSceneType.MOTIVATION,
            title = "Lock In Now",
            shortCaption = "Earn every minute.",
            primaryActionLabel = "Start Focus"
        )
        composeTestRule.setContent {
            SproutTheme {
                NovaFullScreenSceneOverlay(
                    scene = scene,
                    companionName = "NOVA",
                    reducedMotion = true,
                    onPrimaryAction = {},
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("nova_fullscreen_scene").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nova_scene_primary_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nova_scene_skip_button").performClick()
        assertTrue(dismissed)
    }
}
