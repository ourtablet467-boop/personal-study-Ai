package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.core.DateUtils
import java.util.Calendar

class NovaReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val manager = NovaNotificationManager(applicationContext)
        val cfg = manager.loadPreferences()
        if (!cfg.remindersEnabled || !manager.hasNotificationPermission()) {
            return Result.success()
        }

        val hour = DateUtils.currentHourOfDay()
        val dayOfWeek = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)

        val selectedType = NovaNotificationPolicy.selectScheduledAccountabilityType(
            hourOfDay = hour,
            morningHour = cfg.morningHour,
            nightlyHour = cfg.nightlyHour,
            todayStudiedMinutes = cfg.todayStudiedMinutes,
            todayTargetMinutes = cfg.todayTargetMinutes,
            currentStreakDays = cfg.currentStreakDays,
            dayOfWeekCalendar = dayOfWeek,
            weeklyReportEnabled = cfg.weeklyReportEnabled
        ) ?: return Result.success()

        val name = cfg.companionName.ifBlank { "NOVA" }
        val (title, body) = when (selectedType) {
            NovaNotificationType.MORNING_PLAN ->
                "$name • Good morning" to "Today's study target is ${cfg.todayTargetMinutes}m. Start your first focus block when ready."
            NovaNotificationType.FOCUS_NUDGE ->
                "$name • Quick check-in" to "You've logged ${cfg.todayStudiedMinutes}/${cfg.todayTargetMinutes}m today. A 25m sprint will build momentum."
            NovaNotificationType.NIGHTLY_CHECKIN ->
                "$name • Nightly reflection" to "Time to check in on what you studied today and line up tomorrow's first topic."
            NovaNotificationType.STREAK_RISK ->
                "$name • Keep your ${cfg.currentStreakDays}d streak alive" to "Only ${cfg.todayStudiedMinutes}m logged so far today — a focused session saves the streak."
            NovaNotificationType.WEEKLY_REPORT ->
                "$name • Weekly review ready" to "Open Progress to review your 7-day consistency, subject balance, and trajectory."
            NovaNotificationType.DISTRACTION_CHECKIN ->
                "$name • Focus nudge" to "Distracting usage picked up. Ready to jump back into a focus session?"
            NovaNotificationType.FOCUS_TARGET_COMPLETE ->
                "$name • Sprint complete" to "Nice work reaching your target study block!"
        }

        manager.postAccountabilityNotification(
            type = selectedType,
            title = title,
            body = body
        )
        return Result.success()
    }
}
