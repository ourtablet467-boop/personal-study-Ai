package com.example.planner

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.weeklyPlanDraftDataStore by preferencesDataStore(name = "nova_planner_drafts")

data class SavedWeeklyPlanDraft(
    val text: String = "",
    val dayWire: String = ""
)

class WeeklyPlanDraftStore(private val context: Context) {

    private fun textKey(userId: String) = stringPreferencesKey("draft_text_$userId")
    private fun dayKey(userId: String) = stringPreferencesKey("draft_day_$userId")

    suspend fun loadDraft(userId: String): SavedWeeklyPlanDraft {
        val cleanUid = userId.ifBlank { "default" }
        return context.weeklyPlanDraftDataStore.data.map { prefs ->
            SavedWeeklyPlanDraft(
                text = prefs[textKey(cleanUid)].orEmpty(),
                dayWire = prefs[dayKey(cleanUid)].orEmpty()
            )
        }.first()
    }

    suspend fun saveDraft(userId: String, text: String, dayWire: String) {
        val cleanUid = userId.ifBlank { "default" }
        val bounded = text.take(WeeklyPlanParserConfig.MAX_DRAFT_CHARS)
        context.weeklyPlanDraftDataStore.edit { prefs ->
            prefs[textKey(cleanUid)] = bounded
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
}
