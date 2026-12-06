package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.example.core.DateUtils
import com.example.core.ProgressAnalyticsEngine
import com.example.model.AppLanguage
import com.example.model.DayOfWeekKey
import com.example.model.PseudoRivalProfile
import com.example.model.ReadingRoomFilter
import com.example.model.UserProfile
import com.example.rivals.PseudoRivalSimulationEngine
import com.example.ui.screens.BattleScreen
import com.example.ui.theme.DarkNovaSemanticColors
import com.example.ui.theme.LightNovaSemanticColors
import com.example.ui.theme.NovaDarkColorScheme
import com.example.ui.theme.NovaDarkInk
import com.example.ui.theme.NovaDarkInkMuted
import com.example.ui.theme.NovaInk
import com.example.ui.theme.NovaInkMuted
import com.example.ui.theme.NovaLightColorScheme
import com.example.ui.theme.SproutTheme
import com.example.ui.theme.wcagContrastRatio
import com.example.viewmodel.StudyDashboardData
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemeContrastTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun assertWcagPair(label: String, fg: Color, bg: Color, minRatio: Float = 4.5f) {
        val ratio = wcagContrastRatio(fg, bg)
        assertTrue(
            "$label failed WCAG contrast: expected >= $minRatio:1, got ${"%.2f".format(ratio)}:1",
            ratio >= minRatio
        )
    }

    @Test
    fun `light and dark color schemes meet WCAG AA text and container contrast`() {
        listOf(
            "Light" to NovaLightColorScheme,
            "Dark" to NovaDarkColorScheme
        ).forEach { (mode, scheme) ->
            assertWcagPair("$mode primary/onPrimary", scheme.onPrimary, scheme.primary)
            assertWcagPair("$mode primaryContainer/onPrimaryContainer", scheme.onPrimaryContainer, scheme.primaryContainer)
            assertWcagPair("$mode secondary/onSecondary", scheme.onSecondary, scheme.secondary)
            assertWcagPair("$mode secondaryContainer/onSecondaryContainer", scheme.onSecondaryContainer, scheme.secondaryContainer)
            assertWcagPair("$mode tertiary/onTertiary", scheme.onTertiary, scheme.tertiary)
            assertWcagPair("$mode tertiaryContainer/onTertiaryContainer", scheme.onTertiaryContainer, scheme.tertiaryContainer)
            assertWcagPair("$mode background/onBackground", scheme.onBackground, scheme.background)
            assertWcagPair("$mode surface/onSurface", scheme.onSurface, scheme.surface)
            assertWcagPair("$mode surface/onSurfaceVariant", scheme.onSurfaceVariant, scheme.surface)
            assertWcagPair("$mode surfaceVariant/onSurface", scheme.onSurface, scheme.surfaceVariant)
            assertWcagPair("$mode surfaceVariant/onSurfaceVariant", scheme.onSurfaceVariant, scheme.surfaceVariant)
            assertWcagPair("$mode error/onError", scheme.onError, scheme.error)
            assertWcagPair("$mode errorContainer/onErrorContainer", scheme.onErrorContainer, scheme.errorContainer)
        }
    }

    @Test
    fun `semantic tokens reading room and alarm dark palettes meet WCAG AA`() {
        listOf(
            Triple("Light", LightNovaSemanticColors, NovaInk to NovaInkMuted),
            Triple("Dark", DarkNovaSemanticColors, NovaDarkInk to NovaDarkInkMuted)
        ).forEach { (mode, sem, inks) ->
            assertWcagPair("$mode greenSoft", sem.onGreenSoft, sem.greenSoft)
            assertWcagPair("$mode skySoft", sem.onSkySoft, sem.skySoft)
            assertWcagPair("$mode goldSoft", sem.onGoldSoft, sem.goldSoft)
            assertWcagPair("$mode purpleSoft", sem.onPurpleSoft, sem.purpleSoft)
            assertWcagPair("$mode orangeSoft", sem.onOrangeSoft, sem.orangeSoft)
            assertWcagPair("$mode coralSoft", sem.onCoralSoft, sem.coralSoft)
            assertWcagPair("$mode actionGreen", sem.actionGreenText, sem.actionGreenBg)
            assertWcagPair("$mode actionSky", sem.actionSkyText, sem.actionSkyBg)
            assertWcagPair("$mode readingRoomBg/ink", inks.first, sem.readingRoomBg)
            assertWcagPair("$mode readingRoomDesk/muted", inks.second, sem.readingRoomDeskSurface)
            assertWcagPair("$mode alarmSurface/onSurface", sem.alarmOnSurface, sem.alarmSurface)
        }

        // Leaderboard dark-mode metallic tiers on NovaDarkSurface
        assertWcagPair("Dark Iron tier", Color(0xFFA6B8CA), NovaDarkColorScheme.surface, minRatio = 4.5f)
        assertWcagPair("Dark Bronze tier", Color(0xFFE59A54), NovaDarkColorScheme.surface, minRatio = 4.5f)
        assertWcagPair("Dark Silver tier", Color(0xFFB8CADB), NovaDarkColorScheme.surface, minRatio = 4.5f)
        // Scene overlay skip button
        assertWcagPair("Scene skip button", Color.White, Color(0xFF1A2B38))
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h740dp")
    fun `reading room renders pseudo rival cards cleanly on compact 360dp phone in dark mode and Bangla`() {
        composeTestRule.mainClock.autoAdvance = false
        val today = DateUtils.todayDateKey()
        val weekSet = DateUtils.currentWeekDateKeys().values.toSet()
        val data = StudyDashboardData(
            profile = UserProfile(userId = "u1", displayName = "Farhan", preferredLanguage = AppLanguage.BN.code),
            subjects = emptyList(),
            topics = emptyList(),
            studyLogs = emptyList(),
            companionMessages = emptyList(),
            activityEvents = emptyList(),
            appRules = emptyList(),
            todayDayKey = DayOfWeekKey.SAT,
            todayTopics = emptyList(),
            todaySubjects = emptyList(),
            todayStudiedMinutes = 60,
            todayTargetMinutes = 120,
            currentStreakDays = 4,
            totalDistractionMinutesThisWeek = 0,
            totalStudiedMinutesThisWeek = 120,
            completedTopicsCount = 1,
            totalTopicsCount = 2,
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
            recommendedMood = com.example.model.CompanionMood.HAPPY,
            recommendedNovaState = com.example.ui.components.NovaAnimState.HAPPY
        )
        val rivals = listOf(
            PseudoRivalProfile(id = "r_sim_1", userId = "u1", displayName = "Nadia (AI Sim)")
        )

        composeTestRule.setContent {
            SproutTheme(darkTheme = true, isBangla = true) {
                BattleScreen(
                    data = data,
                    pseudoRivals = rivals,
                    onOpenFocusHub = {},
                    onNovaTapped = {}
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(150L)
        composeTestRule.onNodeWithTag("battle_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reading_desk_user").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reading_desk_r_sim_1").assertIsDisplayed()
    }
}
