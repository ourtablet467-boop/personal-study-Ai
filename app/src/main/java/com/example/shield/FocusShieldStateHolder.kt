package com.example.shield

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.example.model.AppClassificationRule

data class FocusShieldRuntimeState(
    val masterEnabled: Boolean = false,
    val sessionArmed: Boolean = false,
    val subjectName: String = "",
    val sessionEndTargetMs: Long = 0L,
    val blockedPackages: Set<String> = emptySet(),
    val bypassUntilEpochMs: Long = 0L,
    val blockedLabelsByPkg: Map<String, String> = emptyMap(),
    val strictWhitelistMode: Boolean = false,
    val allowedPackages: Set<String> = emptySet(),
    val showReturnButton: Boolean = true
)

object FocusShieldStateHolder {
    private const val PREFS_NAME = "nova_focus_shield"

    @Volatile
    private var state: FocusShieldRuntimeState = FocusShieldRuntimeState()

    fun currentState(): FocusShieldRuntimeState = state

    fun updateWhitelistSettings(context: Context, whitelist: com.example.model.FocusWhitelistSettings) {
        state = state.copy(
            strictWhitelistMode = whitelist.strictWhitelistMode,
            allowedPackages = whitelist.allowedPackages.map { it.lowercase() }.toSet(),
            showReturnButton = whitelist.showReturnButton
        )
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("strict_whitelist", whitelist.strictWhitelistMode)
            .putBoolean("show_return_button", whitelist.showReturnButton)
            .putStringSet("allowed_pkgs", whitelist.allowedPackages)
            .apply()
    }

    fun configureMaster(context: Context, enabled: Boolean, rules: List<AppClassificationRule>) {
        val blocked = FocusShieldPolicy.resolveBlockedAndroidPackages(rules)
        val labels = rules.associate { it.packageOrDomain.lowercase() to it.displayLabel }
        val whitelist = AllowedAppsManager(context).loadSettings()
        state = state.copy(
            masterEnabled = enabled,
            blockedPackages = blocked,
            blockedLabelsByPkg = labels,
            strictWhitelistMode = whitelist.strictWhitelistMode,
            allowedPackages = whitelist.allowedPackages,
            showReturnButton = whitelist.showReturnButton
        )
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("master_enabled", enabled)
            .putStringSet("blocked_pkgs", blocked)
            .apply()
    }

    fun armForFocusSession(
        context: Context,
        subjectName: String,
        targetMinutes: Int,
        rules: List<AppClassificationRule>
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val master = state.masterEnabled || prefs.getBoolean("master_enabled", false)
        val blocked = FocusShieldPolicy.resolveBlockedAndroidPackages(rules)
        val labels = rules.associate { it.packageOrDomain.lowercase() to it.displayLabel }
        val whitelist = AllowedAppsManager(context).loadSettings()
        state = state.copy(
            masterEnabled = master,
            sessionArmed = true,
            subjectName = subjectName.ifBlank { "Focused Study" },
            sessionEndTargetMs = System.currentTimeMillis() + targetMinutes * 60_000L,
            blockedPackages = blocked,
            blockedLabelsByPkg = labels,
            strictWhitelistMode = whitelist.strictWhitelistMode,
            allowedPackages = whitelist.allowedPackages,
            showReturnButton = whitelist.showReturnButton
        )
    }

    fun disarm() {
        state = state.copy(
            sessionArmed = false,
            subjectName = "",
            sessionEndTargetMs = 0L
        )
    }

    fun grantEmergencyBypass(durationMs: Long = 120_000L) {
        state = state.copy(
            bypassUntilEpochMs = System.currentTimeMillis() + durationMs
        )
    }

    fun hasAccessibilityServiceEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        val targetPkg = context.packageName
        return enabledServices.any { info ->
            val servicePkg = info.resolveInfo?.serviceInfo?.packageName
            val serviceName = info.resolveInfo?.serviceInfo?.name.orEmpty()
            servicePkg == targetPkg && serviceName.contains("FocusShieldAccessibilityService")
        }
    }

    fun createAccessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
