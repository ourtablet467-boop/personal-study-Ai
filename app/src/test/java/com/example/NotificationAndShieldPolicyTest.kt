package com.example

import com.example.model.NotificationIntensity
import com.example.notifications.NovaNotificationPolicy
import com.example.notifications.NovaNotificationType
import com.example.shield.FocusShieldPolicy
import com.example.shield.FocusShieldStatusMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAndShieldPolicyTest {

    @Test
    fun quietHoursHandlesMidnightWrapAndIntensityFiltering() {
        assertTrue(NovaNotificationPolicy.isWithinQuietHours(23, quietStartHour = 22, quietEndHour = 7))
        assertTrue(NovaNotificationPolicy.isWithinQuietHours(6, quietStartHour = 22, quietEndHour = 7))
        assertFalse(NovaNotificationPolicy.isWithinQuietHours(14, quietStartHour = 22, quietEndHour = 7))

        assertFalse(
            NovaNotificationPolicy.isTypeAllowedByIntensity(
                NovaNotificationType.DISTRACTION_CHECKIN,
                NotificationIntensity.LIGHT
            )
        )
        assertTrue(
            NovaNotificationPolicy.isTypeAllowedByIntensity(
                NovaNotificationType.DISTRACTION_CHECKIN,
                NotificationIntensity.FIRM
            )
        )

        // Quiet hours block accountability check-ins, even when reminders enabled
        assertFalse(
            NovaNotificationPolicy.shouldPostNotification(
                type = NovaNotificationType.NIGHTLY_CHECKIN,
                remindersEnabled = true,
                intensity = NotificationIntensity.BALANCED,
                hourOfDay = 23,
                quietStartHour = 22,
                quietEndHour = 7,
                lastPostedMs = 0L,
                nowMs = 1_000_000L
            )
        )
    }

    @Test
    fun focusShieldSafelistsEssentialAppsAndHonorsEmergencyBypass() {
        val blocked = setOf("com.zhiliaoapp.musically", "com.instagram.android")

        // Never block Sprout, Settings, Dialer, or Launcher
        assertFalse(
            FocusShieldPolicy.shouldInterceptPackage(
                packageName = "com.android.settings",
                masterEnabled = true,
                sessionArmed = true,
                blockedPackages = blocked,
                bypassUntilEpochMs = 0L,
                nowMs = 5000L
            )
        )
        assertFalse(
            FocusShieldPolicy.shouldInterceptPackage(
                packageName = "com.google.android.dialer",
                masterEnabled = true,
                sessionArmed = true,
                blockedPackages = blocked,
                bypassUntilEpochMs = 0L,
                nowMs = 5000L
            )
        )

        // Blocks distraction app only when armed and outside bypass
        assertTrue(
            FocusShieldPolicy.shouldInterceptPackage(
                packageName = "com.instagram.android",
                masterEnabled = true,
                sessionArmed = true,
                blockedPackages = blocked,
                bypassUntilEpochMs = 0L,
                nowMs = 5000L
            )
        )
        assertFalse(
            FocusShieldPolicy.shouldInterceptPackage(
                packageName = "com.instagram.android",
                masterEnabled = true,
                sessionArmed = true,
                blockedPackages = blocked,
                bypassUntilEpochMs = 125_000L,
                nowMs = 5000L
            )
        )

        assertEquals(
            FocusShieldStatusMode.SOFT_BLOCK,
            FocusShieldPolicy.resolveMode(
                masterEnabled = true,
                sessionArmed = true,
                hasAccessibilityPermission = false,
                bypassUntilEpochMs = 0L,
                nowMs = 5000L
            )
        )
        assertEquals(
            FocusShieldStatusMode.ARMED_HARD,
            FocusShieldPolicy.resolveMode(
                masterEnabled = true,
                sessionArmed = true,
                hasAccessibilityPermission = true,
                bypassUntilEpochMs = 0L,
                nowMs = 5000L
            )
        )
    }
}
