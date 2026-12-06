package com.example.planner

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.weeklyPlanDraftDataStore by preferencesDataStore(name = "nova_planner_drafts")

data class SavedWeeklyPlanDraft(
    val text: String = "",
    val dayWire: String = "",
    val queuedParts: List<String> = emptyList()
)

class WeeklyPlanDraftStore(private val context: Context) {

    private fun textKey(userId: String) = stringPreferencesKey("draft_text_$userId")
    private fun dayKey(userId: String) = stringPreferencesKey("draft_day_$userId")
    private fun queueKey(userId: String) = stringPreferencesKey("draft_queue_$userId")

    suspend fun loadDraft(userId: String): SavedWeeklyPlanDraft {
        val cleanUid = userId.ifBlank { "default" }
        return context.weeklyPlanDraftDataStore.data.map { prefs ->
            SavedWeeklyPlanDraft(
                text = prefs[textKey(cleanUid)].orEmpty(),
                dayWire = prefs[dayKey(cleanUid)].orEmpty(),
                queuedParts = decodeQueue(prefs[queueKey(cleanUid)])
            )
        }.first()
    }

    suspend fun saveDraft(userId: String, text: String, dayWire: String) {
        val cleanUid = userId.ifBlank { "default" }
        // Never silently clip draft text on auto-save
        context.weeklyPlanDraftDataStore.edit { prefs ->
            prefs[textKey(cleanUid)] = text
            prefs[dayKey(cleanUid)] = dayWire
        }
    }

    suspend fun clearDraft(userId: String) {
        val cleanUid = userId.ifBlank { "default" }
        context.weeklyPlanDraftDataStore.edit { prefs ->
            prefs.remove(textKey(cleanUid))
            prefs.remove(dayKey(cleanUid))
        }
    }

    suspend fun saveQueuedParts(userId: String, parts: List<String>) {
        val cleanUid = userId.ifBlank { "default" }
        val nonBlank = parts.filter { it.isNotBlank() }
        context.weeklyPlanDraftDataStore.edit { prefs ->
            if (nonBlank.isEmpty()) {
                prefs.remove(queueKey(cleanUid))
            } else {
                val arr = JSONArray()
                nonBlank.forEach { arr.put(it) }
                prefs[queueKey(cleanUid)] = arr.toString()
            }
        }
    }

    suspend fun loadQueuedParts(userId: String): List<String> {
        val cleanUid = userId.ifBlank { "default" }
        return context.weeklyPlanDraftDataStore.data.map { prefs ->
            decodeQueue(prefs[queueKey(cleanUid)])
        }.first()
    }

    suspend fun popNextQueuedPart(userId: String): String? {
        val cleanUid = userId.ifBlank { "default" }
        var popped: String? = null
        context.weeklyPlanDraftDataStore.edit { prefs ->
            val list = decodeQueue(prefs[queueKey(cleanUid)]).toMutableList()
            if (list.isNotEmpty()) {
                popped = list.removeAt(0)
                if (list.isEmpty()) {
                    prefs.remove(queueKey(cleanUid))
                } else {
                    val arr = JSONArray()
                    list.forEach { arr.put(it) }
                    prefs[queueKey(cleanUid)] = arr.toString()
                }
            }
        }
        return popped
    }

    suspend fun clearQueue(userId: String) {
        val cleanUid = userId.ifBlank { "default" }
        context.weeklyPlanDraftDataStore.edit { prefs ->
            prefs.remove(queueKey(cleanUid))
        }
    }

    private fun decodeQueue(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optString(i, "")
                    if (item.isNotBlank()) add(item)
                }
            }
        }.getOrElse { emptyList() }
    }
}
