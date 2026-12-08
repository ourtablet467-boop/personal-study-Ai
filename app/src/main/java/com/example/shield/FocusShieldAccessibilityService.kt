package com.example.shield

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Lightweight Focus Shield AccessibilityService.
 * Strictly sets canRetrieveWindowContent="false" and reads ONLY the active package name
 * when a focus sprint is armed and Focus Shield is enabled.
 */
class FocusShieldAccessibilityService : AccessibilityService() {

    private var lastBlockedPkg: String = ""
    private var lastLaunchedMs: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.trim().orEmpty()
        if (pkg.isBlank() || pkg == packageName) return

        val runtime = FocusShieldStateHolder.currentState()
        val nowMs = System.currentTimeMillis()
        val shouldBlock = FocusShieldPolicy.shouldInterceptPackage(
            packageName = pkg,
            masterEnabled = runtime.masterEnabled,
            sessionArmed = runtime.sessionArmed,
            blockedPackages = runtime.blockedPackages,
            bypassUntilEpochMs = runtime.bypassUntilEpochMs,
            nowMs = nowMs,
            strictWhitelistMode = runtime.strictWhitelistMode,
            allowedPackages = runtime.allowedPackages,
            selfPackageName = packageName
        )
        if (!shouldBlock) return

        // Avoid tight launch loops on slow transitions
        if (pkg == lastBlockedPkg && (nowMs - lastLaunchedMs) < 1200L) return
        lastBlockedPkg = pkg
        lastLaunchedMs = nowMs

        val label = runtime.blockedLabelsByPkg[pkg.lowercase()]
            ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }

        val shieldIntent = Intent(this, FocusShieldActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(FocusShieldActivity.EXTRA_BLOCKED_PACKAGE, pkg)
            putExtra(FocusShieldActivity.EXTRA_BLOCKED_LABEL, label)
            putExtra(FocusShieldActivity.EXTRA_SUBJECT_NAME, runtime.subjectName)
        }
        startActivity(shieldIntent)
    }

    override fun onInterrupt() {
        // No continuous stream to clean up
    }
}
