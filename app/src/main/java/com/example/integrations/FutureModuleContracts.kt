package com.example.integrations

/**
 * Clean Phase 2 integration contracts prepared for future native Android modules:
 * - UsageStatsManager-based activity monitoring
 * - WorkManager / AlarmManager nightly check-in notification scheduling
 * - Accessibility / Focus Shield app-blocking during study sprints
 *
 * Phase 1 stores user readiness preferences in Firestore without simulating fake telemetry.
 */
interface ActivityMonitoringBridge {
    val isModuleAttached: Boolean
    fun hasSystemPermission(): Boolean
}

interface NotificationSchedulerBridge {
    val isModuleAttached: Boolean
    fun scheduleNightlyCheckIn(hour: Int, minute: Int)
    fun cancelNightlyCheckIn()
}

interface AppBlockingBridge {
    val isModuleAttached: Boolean
    fun onFocusSessionStarted(durationMinutes: Int)
    fun onFocusSessionEnded()
}

class Phase1DeferredModuleRegistry :
    ActivityMonitoringBridge,
    NotificationSchedulerBridge,
    AppBlockingBridge {
    override val isModuleAttached: Boolean = false

    override fun hasSystemPermission(): Boolean = false

    override fun scheduleNightlyCheckIn(hour: Int, minute: Int) {
        // Deferred to Phase 2 notification scheduling module.
    }

    override fun cancelNightlyCheckIn() {
        // Deferred to Phase 2 notification scheduling module.
    }

    override fun onFocusSessionStarted(durationMinutes: Int) {
        // Deferred to Phase 2 app-blocking module.
    }

    override fun onFocusSessionEnded() {
        // Deferred to Phase 2 app-blocking module.
    }
}
