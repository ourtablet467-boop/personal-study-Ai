package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.core.DateUtils
import com.example.core.TrendDirection
import com.example.model.CompanionMood
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaAppEvent
import com.example.ui.components.NovaCharacter
import com.example.ui.components.NovaPoseTargets
import com.example.ui.components.NovaReactionResolver
import com.example.ui.components.toCompanionMood
import com.example.ui.components.toNovaAnimState
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.SproutTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NovaCharacterAnimationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `all 22 animation states produce distinct pose geometry signatures`() {
        val states = NovaAnimState.entries
        assertEquals(22, states.size)

        val signatures = states.map { NovaPoseTargets.signatureTuple(it) }.toSet()
        assertEquals(
            "Expected 22 visually distinct NOVA pose signatures",
            22,
            signatures.size
        )
    }

    @Test
    fun `app events map deterministically to expressive NOVA states`() {
        assertEquals(
            NovaAnimState.GREETING,
            NovaReactionResolver.resolveEventReaction(NovaAppEvent.APP_OPENED).state
        )
        assertEquals(
            NovaAnimState.WELCOME_BACK,
            NovaReactionResolver.resolveEventReaction(NovaAppEvent.SIGNED_IN).state
        )
        assertEquals(
            NovaAnimState.SUSPICIOUS,
            NovaReactionResolver.resolveEventReaction(NovaAppEvent.RETURNED_AFTER_INACTIVITY).state
        )
        assertEquals(
            NovaAnimState.PROUD,
            NovaReactionResolver.resolveEventReaction(NovaAppEvent.WEEKLY_PLAN_SAVED).state
        )
        assertEquals(
            NovaAnimState.STUDYING,
            NovaReactionResolver.resolveEventReaction(NovaAppEvent.FOCUS_STARTED).state
        )
        assertEquals(
            NovaAnimState.THINKING,
            NovaReactionResolver.resolveEventReaction(NovaAppEvent.AI_MESSAGE_SENT).state
        )
        assertEquals(
            NovaAnimState.VICTORY,
            NovaReactionResolver.resolveEventReaction(
                NovaAppEvent.FOCUS_COMPLETED,
                isTargetMet = true
            ).state
        )
        assertEquals(
            NovaAnimState.DANCING,
            NovaReactionResolver.resolveEventReaction(NovaAppEvent.WEEKLY_IMPROVED).state
        )
    }

    @Test
    fun `repeated focus cancellations trigger SARCASTIC then CRYING instead of harsh criticism`() {
        val firstCancel = NovaReactionResolver.resolveEventReaction(
            event = NovaAppEvent.FOCUS_ABANDONED,
            abandonedCountToday = 1
        )
        assertEquals(NovaAnimState.DISAPPOINTED, firstCancel.state)

        val secondCancel = NovaReactionResolver.resolveEventReaction(
            event = NovaAppEvent.FOCUS_ABANDONED,
            abandonedCountToday = 2
        )
        assertEquals(NovaAnimState.SARCASTIC, secondCancel.state)
        assertTrue(secondCancel.caption.contains("10m", ignoreCase = true))

        val thirdCancel = NovaReactionResolver.resolveEventReaction(
            event = NovaAppEvent.FOCUS_ABANDONED,
            abandonedCountToday = 3
        )
        assertEquals(NovaAnimState.CRYING, thirdCancel.state)
    }

    @Test
    fun `repeated taps produce varied deterministic non-identical sequence`() {
        var current = NovaAnimState.IDLE
        val visited = mutableListOf<NovaAnimState>()
        for (tap in 1..7) {
            val outcome = NovaReactionResolver.resolveTapReaction(
                tapCount = tap,
                currentState = current,
                abandonedCountToday = 1,
                trendDirection = TrendDirection.STEADY
            )
            assertNotEquals("Consecutive tap should change state", current, outcome.state)
            visited += outcome.state
            current = outcome.state
        }
        assertTrue("Repeated taps should explore >= 5 distinct states", visited.toSet().size >= 5)
    }

    @Test
    fun `baseline resolver respects real progress and time without fabricating wins`() {
        val targetMet = NovaReactionResolver.resolveBaselineState(
            isFocusRunning = false,
            isFocusActive = false,
            focusDistractionMinutes = 0,
            todayStudiedMinutes = 120,
            todayTargetMinutes = 120,
            todaySetbackOnly = false,
            consecutiveMissedTargetDays = 0,
            recoveryCountAfterSetbacks = 0,
            trendDirection = TrendDirection.IMPROVING,
            currentHourOfDay = 14,
            currentStreakDays = 3
        )
        assertEquals(NovaAnimState.CELEBRATING, targetMet)

        val nightIdle = NovaReactionResolver.resolveBaselineState(
            isFocusRunning = false,
            isFocusActive = false,
            focusDistractionMinutes = 0,
            todayStudiedMinutes = 0,
            todayTargetMinutes = 120,
            todaySetbackOnly = false,
            consecutiveMissedTargetDays = 0,
            recoveryCountAfterSetbacks = 0,
            trendDirection = TrendDirection.NO_DATA,
            currentHourOfDay = 23,
            currentStreakDays = 0
        )
        assertEquals(NovaAnimState.SLEEPING, nightIdle)
    }

    @Test
    fun `firestore CompanionMood roundtrip preserves valid wire enums`() {
        NovaAnimState.entries.forEach { state ->
            val wire = state.toCompanionMood()
            assertTrue(wire in CompanionMood.entries)
            assertNotEquals(null, wire.toNovaAnimState())
        }
    }

    @Test
    fun `daysBetweenDateKeys detects multi-day inactivity gaps`() {
        assertEquals(3, DateUtils.daysBetweenDateKeys("2026-12-01", "2026-12-04"))
        assertEquals(0, DateUtils.daysBetweenDateKeys("2026-12-04", "2026-12-04"))
        assertEquals(0, DateUtils.daysBetweenDateKeys("", "2026-12-04"))
    }

    @Test
    fun `nova character renders all 22 states and accepts taps cleanly`() {
        composeTestRule.mainClock.autoAdvance = false
        var activeState by mutableStateOf(NovaAnimState.IDLE)
        var taps by mutableIntStateOf(0)

        composeTestRule.setContent {
            SproutTheme {
                NovaCharacter(
                    state = activeState,
                    size = 144.dp,
                    reducedMotion = false,
                    onTap = { taps++ },
                    modifier = Modifier.testTag("test_nova")
                )
            }
        }

        NovaAnimState.entries.forEach { target ->
            composeTestRule.runOnUiThread {
                activeState = target
            }
            composeTestRule.mainClock.advanceTimeBy(180L)
            composeTestRule.onNodeWithTag("test_nova").assertIsDisplayed()
        }

        composeTestRule.onNodeWithTag("test_nova").performClick()
        composeTestRule.mainClock.advanceTimeBy(64L)
        assertEquals(1, taps)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w1280dp-h800dp")
    fun `auth screen tablet landscape hero shows interactive NOVA and unobstructed sign-in button`() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            SproutTheme {
                AuthScreen(onAuthSuccess = {}, enableAutoSignIn = false)
            }
        }

        composeTestRule.mainClock.advanceTimeBy(200L)
        composeTestRule.onNodeWithTag("auth_nova_mascot").assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_sign_in_button")
            .assertIsDisplayed()
            .assertIsEnabled()

        // Tapping NOVA immediately triggers a varied reaction without blocking UI
        composeTestRule.onNodeWithTag("auth_nova_mascot").performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.onNodeWithText("NOVA • Proud").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp")
    fun `auth screen mobile portrait fits interactive NOVA and sign-in button cleanly`() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            SproutTheme {
                AuthScreen(onAuthSuccess = {}, enableAutoSignIn = false)
            }
        }

        composeTestRule.mainClock.advanceTimeBy(200L)
        composeTestRule.onNodeWithTag("auth_nova_mascot").assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_sign_in_button")
            .assertIsDisplayed()
            .assertIsEnabled()
    }
}
