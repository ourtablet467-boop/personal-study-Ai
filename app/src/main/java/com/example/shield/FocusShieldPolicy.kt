package com.example.shield

import com.example.model.AppClassificationRule
import com.example.model.DevicePlatform

enum class FocusShieldStatusMode(val label: String) {
    ARMED_HARD("Focus Shield Active"),
    SOFT_BLOCK("Soft Block (Accessibility off)"),
    BYPASSED("Emergency Bypass Active"),
    DISARMED("Standby")
}

object FocusShieldPolicy {
    private val safelistedExactPackages = setOf(
        "com.example",
        "com.android.settings",
        "com.android.systemui",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.emergency",
        "com.android.phone",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller"
    )

    fun isSafelistedPackage(packageName: String): Boolean {
        val pkg = packageName.lowercase().trim()
        if (pkg.isBlank()) return true
        if (pkg in safelistedExactPackages) return true
        return "launcher" in pkg || "inputmethod" in pkg || "keyboard" in pkg || "emergency" in pkg
    }

    fun shouldInterceptPackage(
        packageName: String,
        masterEnabled: Boolean,
        sessionArmed: Boolean,
        blockedPackages: Set<String>,
        bypassUntilEpochMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        strictWhitelistMode: Boolean = false,
        allowedPackages: Set<String> = emptySet(),
        selfPackageName: String = ""
    ): Boolean {
        if (!masterEnabled || !sessionArmed) return false
        if (nowMs < bypassUntilEpochMs) return false
        val pkg = packageName.lowercase().trim()
        if (selfPackageName.isNotBlank() && pkg == selfPackageName.lowercase().trim()) return false
        if (isSafelistedPackage(pkg)) return false
        if (strictWhitelistMode) {
            return allowedPackages.none { it.equals(pkg, ignoreCase = true) }
        }
        if (allowedPackages.any { it.equals(pkg, ignoreCase = true) }) {
            return false
        }
        return blockedPackages.any { it.equals(pkg, ignoreCase = true) }
    }

    fun resolveBlockedAndroidPackages(rules: List<AppClassificationRule>): Set<String> {
        val explicit = rules.filter {
            it.platform == DevicePlatform.ANDROID.name &&
                (it.shieldBlocked || it.category == "BLOCKED")
        }.map { it.packageOrDomain.lowercase().trim() }.filter { it.isNotBlank() }

        return if (explicit.isNotEmpty()) {
            explicit.toSet()
        } else {
            // Transparent default blocked distracting apps if shield enabled without custom rules yet
            setOf(
                "com.zhiliaoapp.musically",
                "com.instagram.android",
                "com.reddit.frontpage"
            )
        }
    }

    fun resolveMode(
        masterEnabled: Boolean,
        sessionArmed: Boolean,
        hasAccessibilityPermission: Boolean,
        bypassUntilEpochMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): FocusShieldStatusMode = when {
        !masterEnabled || !sessionArmed -> FocusShieldStatusMode.DISARMED
        nowMs < bypassUntilEpochMs -> FocusShieldStatusMode.BYPASSED
        hasAccessibilityPermission -> FocusShieldStatusMode.ARMED_HARD
        else -> FocusShieldStatusMode.SOFT_BLOCK
    }
}
