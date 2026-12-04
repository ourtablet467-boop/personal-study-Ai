package com.example.integrations

import android.content.Context
import android.content.Intent
import com.example.model.AppClassificationRule
import com.example.monitoring.ActivityMonitorWorker
import com.example.monitoring.AndroidUsageMonitor
import com.example.monitoring.UsageMonitorSnapshot
import com.example.notifications.NotificationPreferencesCache
import com.example.notifications.NovaNotificationManager
import com.example.notifications.NovaNotificationType
import com.example.shield.FocusShieldPolicy
import com.example.shield.FocusShieldStateHolder
import com.example.shield.FocusShieldStatusMode

interface PlatformIntegrationBridge {
    val isRealAndroidBridge: Boolean
    fun hasUsagePermission(): Boolean
    fun hasNotificationPermission(): Boolean
    fun hasAccessibilityPermission(): Boolean
    fun createUsageAccessIntent(): Intent?
    fun createAccessibilitySettingsIntent(): Intent?
    fun isMonitoringPaused(): Boolean
    fun setMonitoringPaused(paused: Boolean)
    fun collectUsageSnapshot(monitoringEnabled: Boolean, rules: List<AppClassificationRule>): UsageMonitorSnapshot
    fun syncNotifications(cache: NotificationPreferencesCache)
    fun syncMonitoringWorker(enabled: Boolean)
    fun postFocusTargetComplete(companionName: String, subjectName: String, targetMinutes: Int)
    fun configureShieldMaster(enabled: Boolean, rules: List<AppClassificationRule>)
    fun armFocusShield(subjectName: String, targetMinutes: Int, rules: List<AppClassificationRule>)
    fun disarmFocusShield()
    fun currentShieldMode(masterEnabled: Boolean, sessionArmed: Boolean): FocusShieldStatusMode
}

class NoOpPlatformIntegrationBridge : PlatformIntegrationBridge {
    override val isRealAndroidBridge: Boolean = false
    override fun hasUsagePermission(): Boolean = false
    override fun hasNotificationPermission(): Boolean = false
    override fun hasAccessibilityPermission(): Boolean = false
    override fun createUsageAccessIntent(): Intent? = null
    override fun createAccessibilitySettingsIntent(): Intent? = null
    override fun isMonitoringPaused(): Boolean = false
    override fun setMonitoringPaused(paused: Boolean) = Unit
    override fun collectUsageSnapshot(monitoringEnabled: Boolean, rules: List<AppClassificationRule>): UsageMonitorSnapshot =
        UsageMonitorSnapshot(
            hasSystemPermission = false,
            isMonitoringEnabled = monitoringEnabled,
            isPausedTemporarily = false,
            lastSyncedEpochMs = 0L,
            todayAppSummaries = emptyList(),
            totalDistractionSecondsToday = 0L,
            totalStudySecondsToday = 0L
        )
    override fun syncNotifications(cache: NotificationPreferencesCache) = Unit
    override fun syncMonitoringWorker(enabled: Boolean) = Unit
    override fun postFocusTargetComplete(companionName: String, subjectName: String, targetMinutes: Int) = Unit
    override fun configureShieldMaster(enabled: Boolean, rules: List<AppClassificationRule>) = Unit
    override fun armFocusShield(subjectName: String, targetMinutes: Int, rules: List<AppClassificationRule>) = Unit
    override fun disarmFocusShield() = Unit
    override fun currentShieldMode(masterEnabled: Boolean, sessionArmed: Boolean): FocusShieldStatusMode =
        FocusShieldStatusMode.DISARMED
}

class AndroidPlatformIntegrationManager(context: Context) : PlatformIntegrationBridge {
    private val appContext = context.applicationContext
    val usageMonitor = AndroidUsageMonitor(appContext)
    val notificationManager = NovaNotificationManager(appContext)

    override val isRealAndroidBridge: Boolean = true

    override fun hasUsagePermission(): Boolean = usageMonitor.hasUsageAccessPermission()

    override fun hasNotificationPermission(): Boolean = notificationManager.hasNotificationPermission()

    override fun hasAccessibilityPermission(): Boolean =
        FocusShieldStateHolder.hasAccessibilityServiceEnabled(appContext)

    override fun createUsageAccessIntent(): Intent = usageMonitor.createUsageAccessSettingsIntent()

    override fun createAccessibilitySettingsIntent(): Intent =
        FocusShieldStateHolder.createAccessibilitySettingsIntent()

    override fun isMonitoringPaused(): Boolean = usageMonitor.isTemporarilyPaused()

    override fun setMonitoringPaused(paused: Boolean) {
        usageMonitor.setTemporarilyPaused(paused)
    }

    override fun collectUsageSnapshot(
        monitoringEnabled: Boolean,
        rules: List<AppClassificationRule>
    ): UsageMonitorSnapshot = usageMonitor.collectTodaySnapshot(monitoringEnabled, rules)

    override fun syncNotifications(cache: NotificationPreferencesCache) {
        notificationManager.savePreferences(cache)
        notificationManager.syncWorkSchedule(cache.remindersEnabled)
    }

    override fun syncMonitoringWorker(enabled: Boolean) {
        ActivityMonitorWorker.schedule(appContext, enabled && !usageMonitor.isTemporarilyPaused())
    }

    override fun postFocusTargetComplete(companionName: String, subjectName: String, targetMinutes: Int) {
        notificationManager.postAccountabilityNotification(
            type = NovaNotificationType.FOCUS_TARGET_COMPLETE,
            title = "$companionName • ${targetMinutes}m sprint reached!",
            body = "You stayed focused on $subjectName for ${targetMinutes}m. Complete & save or keep going!",
            bypassThrottle = true
        )
    }

    override fun configureShieldMaster(enabled: Boolean, rules: List<AppClassificationRule>) {
        FocusShieldStateHolder.configureMaster(appContext, enabled, rules)
    }

    override fun armFocusShield(
        subjectName: String,
        targetMinutes: Int,
        rules: List<AppClassificationRule>
    ) {
        FocusShieldStateHolder.armForFocusSession(appContext, subjectName, targetMinutes, rules)
    }

    override fun disarmFocusShield() {
        FocusShieldStateHolder.disarm()
    }

    override fun currentShieldMode(
        masterEnabled: Boolean,
        sessionArmed: Boolean
    ): FocusShieldStatusMode = FocusShieldPolicy.resolveMode(
        masterEnabled = masterEnabled,
        sessionArmed = sessionArmed,
        hasAccessibilityPermission = hasAccessibilityPermission(),
        bypassUntilEpochMs = FocusShieldStateHolder.currentState().bypassUntilEpochMs
    )
}
