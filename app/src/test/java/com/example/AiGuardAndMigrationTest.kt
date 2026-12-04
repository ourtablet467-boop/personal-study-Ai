package com.example

import com.example.ai.AiGuardPolicy
import com.example.ai.AiUsageGuard
import com.example.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AiGuardAndMigrationTest {

    @Test
    fun defaultCompanionNameIsNovaAndCooldownGuardEnforcesLimits() {
        val defaultProfile = UserProfile(userId = "u1")
        assertEquals("NOVA", defaultProfile.companionName)

        assertTrue(AiGuardPolicy.canMakeCall(callsToday = 19, dailyLimit = 20))
        assertFalse(AiGuardPolicy.canMakeCall(callsToday = 20, dailyLimit = 20))

        assertTrue(
            AiGuardPolicy.isDuplicateMessage(
                candidate = "Great job focusing on Calculus today!",
                recentMessages = listOf("Great job focusing on Calculus today.")
            )
        )
        assertFalse(
            AiGuardPolicy.isDuplicateMessage(
                candidate = "Ready for a 25m Biology sprint?",
                recentMessages = listOf("Great job focusing on Calculus today.")
            )
        )
    }

    @Test
    fun aiUsageGuardCachesHomeNudgeAndResetsCounterOnNewDate() {
        val context = RuntimeEnvironment.getApplication()
        val guard = AiUsageGuard(context)

        val ctxHash = AiGuardPolicy.hashContext("today=60m")
        assertNull(guard.getCachedHomeNudge(ctxHash, todayKey = "2026-12-03"))

        guard.saveHomeNudgeCache(ctxHash, "Keep your streak steady!", todayKey = "2026-12-03")
        assertEquals(
            "Keep your streak steady!",
            guard.getCachedHomeNudge(ctxHash, todayKey = "2026-12-03")
        )
        assertNull(guard.getCachedHomeNudge(ctxHash, todayKey = "2026-12-04"))

        guard.recordSuccess("home", nowMs = 10_000L, todayKey = "2026-12-03")
        assertEquals(1, guard.snapshot(20, todayKey = "2026-12-03").callsUsedToday)
        assertEquals(0, guard.snapshot(20, todayKey = "2026-12-04").callsUsedToday)
    }
}
