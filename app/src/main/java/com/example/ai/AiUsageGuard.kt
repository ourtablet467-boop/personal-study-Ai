package com.example.ai

import android.content.Context
import android.content.SharedPreferences
import com.example.core.DateUtils
import java.security.MessageDigest

data class AiGuardSnapshot(
    val dateKey: String,
    val callsUsedToday: Int,
    val dailyLimit: Int,
    val cachedHomeMessage: String?,
    val cachedHomeContextHash: String?
)

/**
 * Pure Kotlin policy rules for AI rate limiting, caching, cooldowns, and deduplication.
 */
object AiGuardPolicy {
    const val COOLDOWN_HOME_NUDGE_MS = 180_000L // 3 minutes unless context changes
    const val COOLDOWN_CHAT_MS = 2_500L
    const val COOLDOWN_INTERVENTION_MS = 600_000L // 10 minutes
    const val COOLDOWN_WEEKLY_ANALYSIS_MS = 300_000L // 5 minutes

    fun hashContext(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun normalizeForDedup(message: String): String =
        message.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    fun isDuplicateMessage(candidate: String, recentMessages: List<String>): Boolean {
        val normalized = normalizeForDedup(candidate)
        if (normalized.isBlank()) return true
        return recentMessages.takeLast(5).any { existing ->
            normalizeForDedup(existing) == normalized
        }
    }

    fun remainingCooldownMs(lastCallMs: Long, nowMs: Long, cooldownMs: Long): Long {
        if (lastCallMs <= 0L) return 0L
        val elapsed = (nowMs - lastCallMs).coerceAtLeast(0L)
        return (cooldownMs - elapsed).coerceAtLeast(0L)
    }

    fun canMakeCall(callsToday: Int, dailyLimit: Int): Boolean =
        callsToday < dailyLimit.coerceIn(1, 100)
}

class AiUsageGuard(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("nova_ai_guard", Context.MODE_PRIVATE)

    private object Keys {
        const val DATE_KEY = "date_key"
        const val CALL_COUNT = "call_count"
        const val LAST_HOME_MS = "last_home_ms"
        const val LAST_CHAT_MS = "last_chat_ms"
        const val LAST_INTERVENTION_MS = "last_intervention_ms"
        const val LAST_WEEKLY_MS = "last_weekly_ms"
        const val HOME_CACHE_DATE = "home_cache_date"
        const val HOME_CACHE_HASH = "home_cache_hash"
        const val HOME_CACHE_TEXT = "home_cache_text"
    }

    private fun rollDateIfNeeded(todayKey: String = DateUtils.todayDateKey()) {
        val stored = prefs.getString(Keys.DATE_KEY, null)
        if (stored != todayKey) {
            prefs.edit()
                .putString(Keys.DATE_KEY, todayKey)
                .putInt(Keys.CALL_COUNT, 0)
                .apply()
        }
    }

    fun snapshot(dailyLimit: Int, todayKey: String = DateUtils.todayDateKey()): AiGuardSnapshot {
        rollDateIfNeeded(todayKey)
        val cachedDate = prefs.getString(Keys.HOME_CACHE_DATE, null)
        return AiGuardSnapshot(
            dateKey = todayKey,
            callsUsedToday = prefs.getInt(Keys.CALL_COUNT, 0),
            dailyLimit = dailyLimit.coerceIn(1, 100),
            cachedHomeMessage = if (cachedDate == todayKey) prefs.getString(Keys.HOME_CACHE_TEXT, null) else null,
            cachedHomeContextHash = if (cachedDate == todayKey) prefs.getString(Keys.HOME_CACHE_HASH, null) else null
        )
    }

    fun getCachedHomeNudge(contextHash: String, todayKey: String = DateUtils.todayDateKey()): String? {
        val cachedDate = prefs.getString(Keys.HOME_CACHE_DATE, null)
        val cachedHash = prefs.getString(Keys.HOME_CACHE_HASH, null)
        if (cachedDate == todayKey && cachedHash == contextHash) {
            return prefs.getString(Keys.HOME_CACHE_TEXT, null)?.takeIf { it.isNotBlank() }
        }
        return null
    }

    fun saveHomeNudgeCache(
        contextHash: String,
        message: String,
        todayKey: String = DateUtils.todayDateKey()
    ) {
        prefs.edit()
            .putString(Keys.HOME_CACHE_DATE, todayKey)
            .putString(Keys.HOME_CACHE_HASH, contextHash)
            .putString(Keys.HOME_CACHE_TEXT, message)
            .apply()
    }

    fun checkAllowed(
        featureKey: String,
        dailyLimit: Int,
        bypassCooldown: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        todayKey: String = DateUtils.todayDateKey()
    ): Result<Unit> {
        rollDateIfNeeded(todayKey)
        val used = prefs.getInt(Keys.CALL_COUNT, 0)
        if (!AiGuardPolicy.canMakeCall(used, dailyLimit)) {
            return Result.failure(
                IllegalStateException("Daily AI limit ($dailyLimit calls) reached for today to protect your quota.")
            )
        }
        if (!bypassCooldown) {
            val (prefKey, cooldownMs) = when (featureKey) {
                "home" -> Keys.LAST_HOME_MS to AiGuardPolicy.COOLDOWN_HOME_NUDGE_MS
                "chat" -> Keys.LAST_CHAT_MS to AiGuardPolicy.COOLDOWN_CHAT_MS
                "intervention" -> Keys.LAST_INTERVENTION_MS to AiGuardPolicy.COOLDOWN_INTERVENTION_MS
                "weekly" -> Keys.LAST_WEEKLY_MS to AiGuardPolicy.COOLDOWN_WEEKLY_ANALYSIS_MS
                else -> Keys.LAST_CHAT_MS to AiGuardPolicy.COOLDOWN_CHAT_MS
            }
            val lastMs = prefs.getLong(prefKey, 0L)
            val remaining = AiGuardPolicy.remainingCooldownMs(lastMs, nowMs, cooldownMs)
            if (remaining > 0L) {
                val secs = ((remaining + 999L) / 1000L).coerceAtLeast(1L)
                return Result.failure(
                    IllegalStateException("NOVA is cooling down — try again in ${secs}s.")
                )
            }
        }
        return Result.success(Unit)
    }

    fun recordSuccess(
        featureKey: String,
        nowMs: Long = System.currentTimeMillis(),
        todayKey: String = DateUtils.todayDateKey()
    ) {
        rollDateIfNeeded(todayKey)
        val nextCount = prefs.getInt(Keys.CALL_COUNT, 0) + 1
        val prefKey = when (featureKey) {
            "home" -> Keys.LAST_HOME_MS
            "chat" -> Keys.LAST_CHAT_MS
            "intervention" -> Keys.LAST_INTERVENTION_MS
            "weekly" -> Keys.LAST_WEEKLY_MS
            else -> Keys.LAST_CHAT_MS
        }
        prefs.edit()
            .putInt(Keys.CALL_COUNT, nextCount)
            .putLong(prefKey, nowMs)
            .apply()
    }
}
