package com.example.core

import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.FocusSessionStatus
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.focusTimerDataStore by preferencesDataStore(name = "nova_focus_timer")

data class OfflinePendingFocusRecord(
    val sessionId: String,
    val subjectId: String,
    val subjectName: String,
    val topicTitle: String,
    val dateKey: String,
    val studiedMinutes: Int,
    val distractionMinutes: Int,
    val durationSeconds: Long,
    val outcomeName: String,
    val statusName: String,
    val reflectionNote: String,
    val startedEpochMs: Long,
    val endedEpochMs: Long,
    val deviceId: String
)

data class PersistedFocusSession(
    val sessionId: String,
    val subjectId: String,
    val subjectName: String,
    val topicTitle: String,
    val targetMinutes: Int,
    val status: FocusSessionStatus,
    val accumulatedSeconds: Long,
    val runAnchorElapsedMs: Long,
    val runAnchorWallMs: Long,
    val distractionMinutes: Int,
    val startedEpochMs: Long,
    val targetNotified: Boolean,
    val offlinePendingSync: Boolean = false,
    val offlineEndedEpochMs: Long = 0L
) {
    fun computeElapsedSeconds(
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowWallMs: Long = System.currentTimeMillis()
    ): Long {
        if (status != FocusSessionStatus.ACTIVE) {
            return accumulatedSeconds.coerceAtLeast(0L)
        }
        val activeDeltaMs = if (runAnchorElapsedMs > 0L && nowElapsedMs >= runAnchorElapsedMs) {
            nowElapsedMs - runAnchorElapsedMs
        } else if (runAnchorWallMs > 0L && nowWallMs >= runAnchorWallMs) {
            nowWallMs - runAnchorWallMs
        } else {
            0L
        }
        return (accumulatedSeconds + (activeDeltaMs / 1000L)).coerceAtLeast(0L)
    }

    fun pause(
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowWallMs: Long = System.currentTimeMillis()
    ): PersistedFocusSession {
        if (status != FocusSessionStatus.ACTIVE) return this
        val total = computeElapsedSeconds(nowElapsedMs, nowWallMs)
        return copy(
            status = FocusSessionStatus.PAUSED,
            accumulatedSeconds = total,
            runAnchorElapsedMs = 0L,
            runAnchorWallMs = 0L
        )
    }

    fun resume(
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        nowWallMs: Long = System.currentTimeMillis()
    ): PersistedFocusSession {
        if (status == FocusSessionStatus.ACTIVE) return this
        return copy(
            status = FocusSessionStatus.ACTIVE,
            runAnchorElapsedMs = nowElapsedMs,
            runAnchorWallMs = nowWallMs
        )
    }

    companion object {
        fun wholeMinutesFromSeconds(elapsedSeconds: Long): Int =
            (elapsedSeconds.coerceAtLeast(0L) / 60L).toInt()
    }
}

class FocusTimerPersistence(private val context: Context) {
    private object Keys {
        val DEVICE_ID = stringPreferencesKey("device_id")
        val SESSION_ID = stringPreferencesKey("session_id")
        val SUBJECT_ID = stringPreferencesKey("subject_id")
        val SUBJECT_NAME = stringPreferencesKey("subject_name")
        val TOPIC_TITLE = stringPreferencesKey("topic_title")
        val TARGET_MINUTES = intPreferencesKey("target_minutes")
        val STATUS = stringPreferencesKey("status")
        val ACCUMULATED_SECONDS = longPreferencesKey("accumulated_seconds")
        val RUN_ANCHOR_ELAPSED_MS = longPreferencesKey("run_anchor_elapsed_ms")
        val RUN_ANCHOR_WALL_MS = longPreferencesKey("run_anchor_wall_ms")
        val DISTRACTION_MINUTES = intPreferencesKey("distraction_minutes")
        val STARTED_EPOCH_MS = longPreferencesKey("started_epoch_ms")
        val TARGET_NOTIFIED = booleanPreferencesKey("target_notified")
        val OFFLINE_PENDING_SYNC = booleanPreferencesKey("offline_pending_sync")
        val OFFLINE_ENDED_EPOCH_MS = longPreferencesKey("offline_ended_epoch_ms")
        val OFFLINE_QUEUE_JSON = stringPreferencesKey("offline_queue_json")
    }

    suspend fun getOrCreateDeviceId(): String {
        val prefs = context.focusTimerDataStore.data.first()
        val existing = prefs[Keys.DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = "android_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        context.focusTimerDataStore.edit { mutable ->
            mutable[Keys.DEVICE_ID] = generated
        }
        return generated
    }

    fun getDeviceDisplayName(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val combined = listOf(manufacturer, model).filter { it.isNotBlank() }.joinToString(" ")
        return combined.ifBlank { "Android Device" }.take(80)
    }

    suspend fun save(session: PersistedFocusSession) {
        context.focusTimerDataStore.edit { prefs ->
            prefs[Keys.SESSION_ID] = session.sessionId
            prefs[Keys.SUBJECT_ID] = session.subjectId
            prefs[Keys.SUBJECT_NAME] = session.subjectName
            prefs[Keys.TOPIC_TITLE] = session.topicTitle
            prefs[Keys.TARGET_MINUTES] = session.targetMinutes
            prefs[Keys.STATUS] = session.status.name
            prefs[Keys.ACCUMULATED_SECONDS] = session.accumulatedSeconds
            prefs[Keys.RUN_ANCHOR_ELAPSED_MS] = session.runAnchorElapsedMs
            prefs[Keys.RUN_ANCHOR_WALL_MS] = session.runAnchorWallMs
            prefs[Keys.DISTRACTION_MINUTES] = session.distractionMinutes
            prefs[Keys.STARTED_EPOCH_MS] = session.startedEpochMs
            prefs[Keys.TARGET_NOTIFIED] = session.targetNotified
            prefs[Keys.OFFLINE_PENDING_SYNC] = session.offlinePendingSync
            prefs[Keys.OFFLINE_ENDED_EPOCH_MS] = session.offlineEndedEpochMs
        }
    }

    suspend fun loadActiveOrPaused(): PersistedFocusSession? {
        val prefs = context.focusTimerDataStore.data.first()
        val sessionId = prefs[Keys.SESSION_ID].orEmpty()
        val statusRaw = prefs[Keys.STATUS].orEmpty()
        if (sessionId.isBlank() || statusRaw.isBlank()) return null
        val status = FocusSessionStatus.fromWire(statusRaw)
        if (status != FocusSessionStatus.ACTIVE && status != FocusSessionStatus.PAUSED) {
            return null
        }
        return PersistedFocusSession(
            sessionId = sessionId,
            subjectId = prefs[Keys.SUBJECT_ID].orEmpty().ifBlank { "general_focus" },
            subjectName = prefs[Keys.SUBJECT_NAME].orEmpty().ifBlank { "Focused Study" },
            topicTitle = prefs[Keys.TOPIC_TITLE].orEmpty(),
            targetMinutes = (prefs[Keys.TARGET_MINUTES] ?: 25).coerceIn(1, 360),
            status = status,
            accumulatedSeconds = (prefs[Keys.ACCUMULATED_SECONDS] ?: 0L).coerceAtLeast(0L),
            runAnchorElapsedMs = prefs[Keys.RUN_ANCHOR_ELAPSED_MS] ?: 0L,
            runAnchorWallMs = prefs[Keys.RUN_ANCHOR_WALL_MS] ?: 0L,
            distractionMinutes = (prefs[Keys.DISTRACTION_MINUTES] ?: 0).coerceIn(0, 360),
            startedEpochMs = prefs[Keys.STARTED_EPOCH_MS] ?: System.currentTimeMillis(),
            targetNotified = prefs[Keys.TARGET_NOTIFIED] ?: false,
            offlinePendingSync = prefs[Keys.OFFLINE_PENDING_SYNC] ?: false,
            offlineEndedEpochMs = prefs[Keys.OFFLINE_ENDED_EPOCH_MS] ?: 0L
        )
    }

    suspend fun clear() {
        context.focusTimerDataStore.edit { prefs ->
            prefs.remove(Keys.SESSION_ID)
            prefs.remove(Keys.SUBJECT_ID)
            prefs.remove(Keys.SUBJECT_NAME)
            prefs.remove(Keys.TOPIC_TITLE)
            prefs.remove(Keys.TARGET_MINUTES)
            prefs.remove(Keys.STATUS)
            prefs.remove(Keys.ACCUMULATED_SECONDS)
            prefs.remove(Keys.RUN_ANCHOR_ELAPSED_MS)
            prefs.remove(Keys.RUN_ANCHOR_WALL_MS)
            prefs.remove(Keys.DISTRACTION_MINUTES)
            prefs.remove(Keys.STARTED_EPOCH_MS)
            prefs.remove(Keys.TARGET_NOTIFIED)
            prefs.remove(Keys.OFFLINE_PENDING_SYNC)
            prefs.remove(Keys.OFFLINE_ENDED_EPOCH_MS)
        }
    }

    suspend fun loadOfflinePendingQueue(): List<OfflinePendingFocusRecord> {
        val prefs = context.focusTimerDataStore.data.first()
        val raw = prefs[Keys.OFFLINE_QUEUE_JSON].orEmpty()
        if (raw.isBlank()) return emptyList()
        return parseQueue(raw)
    }

    suspend fun enqueueOfflinePending(record: OfflinePendingFocusRecord): List<OfflinePendingFocusRecord> {
        var updated: List<OfflinePendingFocusRecord> = emptyList()
        context.focusTimerDataStore.edit { prefs ->
            val current = parseQueue(prefs[Keys.OFFLINE_QUEUE_JSON].orEmpty())
                .filterNot { it.sessionId == record.sessionId }
            updated = (current + record).takeLast(30)
            prefs[Keys.OFFLINE_QUEUE_JSON] = serializeQueue(updated)
        }
        return updated
    }

    suspend fun removeOfflinePending(sessionId: String): List<OfflinePendingFocusRecord> {
        var updated: List<OfflinePendingFocusRecord> = emptyList()
        context.focusTimerDataStore.edit { prefs ->
            updated = parseQueue(prefs[Keys.OFFLINE_QUEUE_JSON].orEmpty())
                .filterNot { it.sessionId == sessionId }
            prefs[Keys.OFFLINE_QUEUE_JSON] = serializeQueue(updated)
        }
        return updated
    }

    private fun serializeQueue(items: List<OfflinePendingFocusRecord>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("sessionId", item.sessionId)
                    put("subjectId", item.subjectId)
                    put("subjectName", item.subjectName)
                    put("topicTitle", item.topicTitle)
                    put("dateKey", item.dateKey)
                    put("studiedMinutes", item.studiedMinutes)
                    put("distractionMinutes", item.distractionMinutes)
                    put("durationSeconds", item.durationSeconds)
                    put("outcomeName", item.outcomeName)
                    put("statusName", item.statusName)
                    put("reflectionNote", item.reflectionNote)
                    put("startedEpochMs", item.startedEpochMs)
                    put("endedEpochMs", item.endedEpochMs)
                    put("deviceId", item.deviceId)
                }
            )
        }
        return arr.toString()
    }

    private fun parseQueue(raw: String): List<OfflinePendingFocusRecord> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val sessionId = obj.optString("sessionId")
                    if (sessionId.isBlank()) continue
                    add(
                        OfflinePendingFocusRecord(
                            sessionId = sessionId,
                            subjectId = obj.optString("subjectId", "general_focus"),
                            subjectName = obj.optString("subjectName", "Focused Study"),
                            topicTitle = obj.optString("topicTitle", ""),
                            dateKey = obj.optString("dateKey", ""),
                            studiedMinutes = obj.optInt("studiedMinutes", 0),
                            distractionMinutes = obj.optInt("distractionMinutes", 0),
                            durationSeconds = obj.optLong("durationSeconds", 0L),
                            outcomeName = obj.optString("outcomeName", "COMPLETED"),
                            statusName = obj.optString("statusName", "COMPLETED"),
                            reflectionNote = obj.optString("reflectionNote", ""),
                            startedEpochMs = obj.optLong("startedEpochMs", 0L),
                            endedEpochMs = obj.optLong("endedEpochMs", 0L),
                            deviceId = obj.optString("deviceId", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
