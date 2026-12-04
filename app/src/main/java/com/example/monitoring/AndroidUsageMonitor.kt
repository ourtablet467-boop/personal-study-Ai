package com.example.monitoring

import android.app.AppOpsManager
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.example.core.DateUtils
import com.example.model.ActivityCategory
import com.example.model.ActivityEvent
import com.example.model.ActivityEventSource
import com.example.model.AppClassificationRule
import com.example.model.DevicePlatform
import java.util.Calendar

data class LocalAppUsageSummary(
    val packageName: String,
    val displayName: String,
    val durationSeconds: Long,
    val category: ActivityCategory,
    val isShieldBlocked: Boolean,
    val lastUsedEpochMs: Long
)

data class UsageMonitorSnapshot(
    val hasSystemPermission: Boolean,
    val isMonitoringEnabled: Boolean,
    val isPausedTemporarily: Boolean,
    val lastSyncedEpochMs: Long,
    val todayAppSummaries: List<LocalAppUsageSummary>,
    val totalDistractionSecondsToday: Long,
    val totalStudySecondsToday: Long
)

object AppCategoryClassifier {
    private val systemSafePackages = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.example"
    )

    val defaultSuggestionRules: List<Triple<String, String, ActivityCategory>> = listOf(
        Triple("com.zhiliaoapp.musically", "TikTok", ActivityCategory.BLOCKED),
        Triple("com.instagram.android", "Instagram", ActivityCategory.DISTRACTION),
        Triple("com.google.android.youtube", "YouTube", ActivityCategory.DISTRACTION),
        Triple("com.reddit.frontpage", "Reddit", ActivityCategory.DISTRACTION),
        Triple("com.twitter.android", "X / Twitter", ActivityCategory.DISTRACTION),
        Triple("com.discord", "Discord", ActivityCategory.DISTRACTION),
        Triple("md.obsidian", "Obsidian Notes", ActivityCategory.STUDY),
        Triple("com.ichi2.anki", "AnkiDroid", ActivityCategory.STUDY),
        Triple("notion.id", "Notion", ActivityCategory.STUDY),
        Triple("com.google.android.apps.docs", "Google Docs", ActivityCategory.PRODUCTIVE)
    )

    fun isSystemNoise(packageName: String): Boolean {
        val pkg = packageName.lowercase()
        if (pkg in systemSafePackages) return true
        if ("launcher" in pkg || "inputmethod" in pkg || "keyboard" in pkg) return true
        return false
    }

    fun classifyPackage(
        packageName: String,
        userRules: List<AppClassificationRule>
    ): Pair<ActivityCategory, Boolean> {
        val lower = packageName.lowercase()
        val matchedRule = userRules.firstOrNull {
            it.platform == DevicePlatform.ANDROID.name &&
                it.packageOrDomain.equals(lower, ignoreCase = true)
        }
        if (matchedRule != null) {
            return ActivityCategory.fromWire(matchedRule.category) to matchedRule.shieldBlocked
        }
        val defaultMatch = defaultSuggestionRules.firstOrNull { it.first.equals(lower, ignoreCase = true) }
        return if (defaultMatch != null) {
            defaultMatch.third to (defaultMatch.third == ActivityCategory.BLOCKED)
        } else {
            ActivityCategory.NEUTRAL to false
        }
    }
}

class AndroidUsageMonitor(private val context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("nova_usage_monitor", Context.MODE_PRIVATE)

    fun hasUsageAccessPermission(): Boolean {
        val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                appContext.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                appContext.packageName
            )
        }
        if (mode == AppOpsManager.MODE_ALLOWED) return true
        if (mode == AppOpsManager.MODE_DEFAULT) {
            return appContext.checkCallingOrSelfPermission("android.permission.PACKAGE_USAGE_STATS") ==
                PackageManager.PERMISSION_GRANTED
        }
        return false
    }

    fun createUsageAccessSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun isTemporarilyPaused(): Boolean = prefs.getBoolean("paused_temporarily", false)

    fun setTemporarilyPaused(paused: Boolean) {
        prefs.edit().putBoolean("paused_temporarily", paused).apply()
    }

    fun getLastSyncTimestampMs(): Long = prefs.getLong("last_sync_ms", 0L)

    fun markSynced(nowMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong("last_sync_ms", nowMs).apply()
    }

    fun collectTodaySnapshot(
        monitoringEnabled: Boolean,
        userRules: List<AppClassificationRule>
    ): UsageMonitorSnapshot {
        val permitted = hasUsageAccessPermission()
        val paused = isTemporarilyPaused()
        if (!permitted || !monitoringEnabled || paused) {
            return UsageMonitorSnapshot(
                hasSystemPermission = permitted,
                isMonitoringEnabled = monitoringEnabled,
                isPausedTemporarily = paused,
                lastSyncedEpochMs = getLastSyncTimestampMs(),
                todayAppSummaries = emptyList(),
                totalDistractionSecondsToday = 0L,
                totalStudySecondsToday = 0L
            )
        }

        val statsManager = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        val nowMs = System.currentTimeMillis()
        val dayStartMs = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val rawStats: List<UsageStats> = statsManager
            ?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, dayStartMs, nowMs)
            .orEmpty()

        val aggregatedByPkg = mutableMapOf<String, Pair<Long, Long>>() // pkg -> (foregroundMs, lastUsedMs)
        rawStats.forEach { stat ->
            val pkg = stat.packageName ?: return@forEach
            if (AppCategoryClassifier.isSystemNoise(pkg)) return@forEach
            val fgMs = stat.totalTimeInForeground
            if (fgMs < 60_000L) return@forEach // Ignore < 1m transient launches
            val prev = aggregatedByPkg[pkg]
            val mergedFg = maxOf(prev?.first ?: 0L, fgMs)
            val mergedLast = maxOf(prev?.second ?: 0L, stat.lastTimeUsed)
            aggregatedByPkg[pkg] = mergedFg to mergedLast
        }

        val summaries = aggregatedByPkg.entries
            .map { (pkg, pair) ->
                val (fgMs, lastUsed) = pair
                val (category, blocked) = AppCategoryClassifier.classifyPackage(pkg, userRules)
                val label = resolveReadableAppLabel(pkg, userRules)
                LocalAppUsageSummary(
                    packageName = pkg,
                    displayName = label,
                    durationSeconds = (fgMs / 1000L).coerceAtLeast(1L),
                    category = category,
                    isShieldBlocked = blocked,
                    lastUsedEpochMs = lastUsed
                )
            }
            .sortedByDescending { it.durationSeconds }
            .take(25)

        val studySec = summaries.filter {
            it.category == ActivityCategory.STUDY || it.category == ActivityCategory.PRODUCTIVE
        }.sumOf { it.durationSeconds }

        val distractionSec = summaries.filter {
            it.category == ActivityCategory.DISTRACTION || it.category == ActivityCategory.BLOCKED
        }.sumOf { it.durationSeconds }

        return UsageMonitorSnapshot(
            hasSystemPermission = true,
            isMonitoringEnabled = true,
            isPausedTemporarily = false,
            lastSyncedEpochMs = getLastSyncTimestampMs(),
            todayAppSummaries = summaries,
            totalDistractionSecondsToday = distractionSec,
            totalStudySecondsToday = studySec
        )
    }

    fun buildDailyActivityEvents(
        userId: String,
        deviceId: String,
        summaries: List<LocalAppUsageSummary>,
        activeFocusSessionId: String = ""
    ): List<ActivityEvent> {
        if (summaries.isEmpty()) return emptyList()
        val todayKey = DateUtils.todayDateKey()
        val dayStartMs = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        return summaries.map { item ->
            val started = dayStartMs
            val ended = maxOf(started + item.durationSeconds * 1000L, item.lastUsedEpochMs)
            ActivityEvent(
                id = "${deviceId}_${todayKey}_${item.packageName.replace(Regex("[^a-zA-Z0-9_\\-.]"), "_")}".take(120),
                userId = userId,
                deviceId = deviceId,
                platform = DevicePlatform.ANDROID.name,
                applicationIdentifier = item.packageName,
                domain = "",
                activityCategory = item.category.name,
                dateKey = todayKey,
                startedAt = started,
                endedAt = ended,
                durationSeconds = item.durationSeconds,
                eventSource = ActivityEventSource.ANDROID_USAGE.name,
                sessionId = activeFocusSessionId
            )
        }
    }

    private fun resolveReadableAppLabel(
        packageName: String,
        userRules: List<AppClassificationRule>
    ): String {
        val ruleLabel = userRules.firstOrNull {
            it.packageOrDomain.equals(packageName, ignoreCase = true)
        }?.displayLabel
        if (!ruleLabel.isNullOrBlank()) return ruleLabel

        val defaultLabel = AppCategoryClassifier.defaultSuggestionRules.firstOrNull {
            it.first.equals(packageName, ignoreCase = true)
        }?.second
        if (!defaultLabel.isNullOrBlank()) return defaultLabel

        return try {
            val info = appContext.packageManager.getApplicationInfo(packageName, 0)
            appContext.packageManager.getApplicationLabel(info).toString().take(80)
        } catch (_: Exception) {
            packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }
}
