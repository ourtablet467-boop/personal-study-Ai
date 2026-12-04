package com.example.notifications

import com.example.model.NotificationIntensity

enum class NovaNotificationType(
    val channelId: String,
    val titlePrefix: String,
    val cooldownMs: Long
) {
    MORNING_PLAN("nova_accountability", "Morning Plan", 18 * 3600_000L),
    FOCUS_NUDGE("nova_accountability", "Study Nudge", 4 * 3600_000L),
    DISTRACTION_CHECKIN("nova_accountability", "Focus Check-in", 45 * 60_000L),
    NIGHTLY_CHECKIN("nova_accountability", "Nightly Check-in", 18 * 3600_000L),
    STREAK_RISK("nova_accountability", "Streak Alert", 12 * 3600_000L),
    WEEKLY_REPORT("nova_reports", "Weekly Progress", 5 * 24 * 3600_000L),
    FOCUS_TARGET_COMPLETE("nova_focus", "Focus Sprint Complete", 60_000L)
}

/**
 * Pure Kotlin scheduling & quiet-hours rules for NOVA notifications.
 */
object NovaNotificationPolicy {

    fun isWithinQuietHours(hourOfDay: Int, quietStartHour: Int, quietEndHour: Int): Boolean {
        val h = hourOfDay.coerceIn(0, 23)
        val start = quietStartHour.coerceIn(0, 23)
        val end = quietEndHour.coerceIn(0, 23)
        if (start == end) return false
        return if (start < end) {
            h in start until end
        } else {
            // Wraps past midnight (e.g., 22 -> 7)
            h >= start || h < end
        }
    }

    fun isTypeAllowedByIntensity(
        type: NovaNotificationType,
        intensity: NotificationIntensity
    ): Boolean = when (intensity) {
        NotificationIntensity.LIGHT -> type in setOf(
            NovaNotificationType.NIGHTLY_CHECKIN,
            NovaNotificationType.STREAK_RISK,
            NovaNotificationType.FOCUS_TARGET_COMPLETE
        )
        NotificationIntensity.BALANCED -> type in setOf(
            NovaNotificationType.MORNING_PLAN,
            NovaNotificationType.FOCUS_NUDGE,
            NovaNotificationType.NIGHTLY_CHECKIN,
            NovaNotificationType.STREAK_RISK,
            NovaNotificationType.WEEKLY_REPORT,
            NovaNotificationType.FOCUS_TARGET_COMPLETE
        )
        NotificationIntensity.FIRM -> true
    }

    fun shouldPostNotification(
        type: NovaNotificationType,
        remindersEnabled: Boolean,
        intensity: NotificationIntensity,
        hourOfDay: Int,
        quietStartHour: Int,
        quietEndHour: Int,
        lastPostedMs: Long,
        nowMs: Long
    ): Boolean {
        if (type == NovaNotificationType.FOCUS_TARGET_COMPLETE) {
            return (nowMs - lastPostedMs) >= type.cooldownMs
        }
        if (!remindersEnabled) return false
        if (!isTypeAllowedByIntensity(type, intensity)) return false
        if (isWithinQuietHours(hourOfDay, quietStartHour, quietEndHour)) return false
        val effectiveCooldown = when (intensity) {
            NotificationIntensity.FIRM -> (type.cooldownMs * 0.7).toLong()
            NotificationIntensity.BALANCED -> type.cooldownMs
            NotificationIntensity.LIGHT -> (type.cooldownMs * 1.2).toLong()
        }
        return lastPostedMs <= 0L || (nowMs - lastPostedMs) >= effectiveCooldown
    }

    fun selectScheduledAccountabilityType(
        hourOfDay: Int,
        morningHour: Int,
        nightlyHour: Int,
        todayStudiedMinutes: Int,
        todayTargetMinutes: Int,
        currentStreakDays: Int,
        dayOfWeekCalendar: Int,
        weeklyReportEnabled: Boolean
    ): NovaNotificationType? {
        if (todayStudiedMinutes >= todayTargetMinutes && todayTargetMinutes > 0) {
            return if (weeklyReportEnabled && dayOfWeekCalendar == java.util.Calendar.SUNDAY && hourOfDay in 17..20) {
                NovaNotificationType.WEEKLY_REPORT
            } else {
                null
            }
        }
        return when {
            hourOfDay in morningHour..(morningHour + 2) && todayStudiedMinutes == 0 ->
                NovaNotificationType.MORNING_PLAN
            hourOfDay in (nightlyHour - 1).coerceAtLeast(0)..(nightlyHour + 1).coerceAtMost(23) ->
                NovaNotificationType.NIGHTLY_CHECKIN
            hourOfDay in 19..21 && currentStreakDays > 0 && todayStudiedMinutes < 15 ->
                NovaNotificationType.STREAK_RISK
            hourOfDay in 13..18 && todayStudiedMinutes < (todayTargetMinutes / 2) ->
                NovaNotificationType.FOCUS_NUDGE
            weeklyReportEnabled && dayOfWeekCalendar == java.util.Calendar.SUNDAY && hourOfDay in 17..20 ->
                NovaNotificationType.WEEKLY_REPORT
            else -> null
        }
    }
}
