package com.example.shield

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import com.example.model.FocusWhitelistSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class InstalledLauncherApp(
    val packageName: String,
    val label: String,
    val iconDrawable: Drawable? = null
)

/**
 * Play-Policy-compliant installed launcher app manager.
 * Uses PackageManager launcher intent resolution via `<queries>` in AndroidManifest.xml
 * (never QUERY_ALL_PACKAGES) and persists Allowed Apps / Camera Study preferences locally.
 */
class AllowedAppsManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<FocusWhitelistSettings> = _settings.asStateFlow()

    fun loadSettings(): FocusWhitelistSettings {
        val pkgs = prefs.getStringSet(KEY_ALLOWED_PKGS, emptySet())
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
        return FocusWhitelistSettings(
            allowedPackages = pkgs,
            showReturnButton = prefs.getBoolean(KEY_SHOW_RETURN_BTN, true),
            strictWhitelistMode = prefs.getBoolean(KEY_STRICT_WHITELIST, false),
            cameraStudyEnabled = prefs.getBoolean(KEY_CAMERA_STUDY, false)
        )
    }

    fun updateSettings(transform: (FocusWhitelistSettings) -> FocusWhitelistSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putStringSet(KEY_ALLOWED_PKGS, next.allowedPackages)
            .putBoolean(KEY_SHOW_RETURN_BTN, next.showReturnButton)
            .putBoolean(KEY_STRICT_WHITELIST, next.strictWhitelistMode)
            .putBoolean(KEY_CAMERA_STUDY, next.cameraStudyEnabled)
            .apply()
        _settings.value = next
        FocusShieldStateHolder.updateWhitelistSettings(appContext, next)
    }

    fun togglePackageAllowed(packageName: String) {
        val clean = packageName.trim().lowercase()
        if (clean.isBlank()) return
        updateSettings { cur ->
            val updated = if (clean in cur.allowedPackages) {
                cur.allowedPackages - clean
            } else {
                cur.allowedPackages + clean
            }
            cur.copy(allowedPackages = updated)
        }
    }

    fun queryLaunchableApps(): List<InstalledLauncherApp> {
        val pm = appContext.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        }.getOrDefault(emptyList())

        return resolveInfos
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName?.trim().orEmpty()
                if (pkg.isBlank() || pkg == appContext.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                InstalledLauncherApp(packageName = pkg, label = label, iconDrawable = icon)
            }
            .distinctBy { it.packageName.lowercase() }
            .sortedBy { it.label.lowercase() }
    }

    fun resolveAllowedApps(apps: List<InstalledLauncherApp>, allowedPackages: Set<String>): List<InstalledLauncherApp> {
        val allowedLower = allowedPackages.map { it.lowercase() }.toSet()
        return apps.filter { it.packageName.lowercase() in allowedLower }
    }

    fun launchAllowedApp(packageName: String): Boolean {
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            appContext.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    companion object {
        private const val PREFS_NAME = "nova_allowed_apps_v1"
        private const val KEY_ALLOWED_PKGS = "allowed_packages"
        private const val KEY_SHOW_RETURN_BTN = "show_return_button"
        private const val KEY_STRICT_WHITELIST = "strict_whitelist_mode"
        private const val KEY_CAMERA_STUDY = "camera_study_enabled"
    }
}
