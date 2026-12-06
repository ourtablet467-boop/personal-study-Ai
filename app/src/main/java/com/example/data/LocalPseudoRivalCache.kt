package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.PseudoRivalProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.rivalsLocalDataStore by preferencesDataStore(name = "nova_pseudo_rivals_cache")

data class LocalPseudoRivalDto(
    val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val nickname: String = "",
    val avatarStyle: String = "EMERALD_SCHOLAR",
    val colorThemeIndex: Long = 0L,
    val bio: String = "",
    val academicLevel: String = "HSC",
    val examYear: Long = 2027L,
    val academicGroup: String = "Science",
    val subjectsCsv: String = "Physics, Chemistry, Higher Math, Biology",
    val strongSubjectsCsv: String = "",
    val weakSubjectsCsv: String = "",
    val goalNote: String = "",
    val preset: String = "THE_BALANCED_SCHOLAR",
    val difficulty: String = "MODERATE",
    val dailyTargetMinMin: Long = 150L,
    val dailyTargetMaxMin: Long = 240L,
    val weeklyTargetHours: Long = 18L,
    val preferredStudyWindow: String = "MIXED",
    val sessionMinMinutes: Long = 35L,
    val sessionMaxMinutes: Long = 55L,
    val breakMinutes: Long = 10L,
    val dailySessionsMin: Long = 3L,
    val dailySessionsMax: Long = 5L,
    val restDayKey: String = "FRI",
    val consistencyPercent: Long = 76L,
    val variabilityPercent: Long = 20L,
    val paused: Boolean = false,
    val archived: Boolean = false,
    val historyResetEpochMs: Long = 0L
) {
    fun toModel(): PseudoRivalProfile = PseudoRivalProfile(
        id = id,
        userId = userId,
        displayName = displayName,
        nickname = nickname,
        avatarStyle = avatarStyle,
        colorThemeIndex = colorThemeIndex,
        bio = bio,
        academicLevel = academicLevel,
        examYear = examYear,
        academicGroup = academicGroup,
        subjectsCsv = subjectsCsv,
        strongSubjectsCsv = strongSubjectsCsv,
        weakSubjectsCsv = weakSubjectsCsv,
        goalNote = goalNote,
        preset = preset,
        difficulty = difficulty,
        dailyTargetMinMin = dailyTargetMinMin,
        dailyTargetMaxMin = dailyTargetMaxMin,
        weeklyTargetHours = weeklyTargetHours,
        preferredStudyWindow = preferredStudyWindow,
        sessionMinMinutes = sessionMinMinutes,
        sessionMaxMinutes = sessionMaxMinutes,
        breakMinutes = breakMinutes,
        dailySessionsMin = dailySessionsMin,
        dailySessionsMax = dailySessionsMax,
        restDayKey = restDayKey,
        consistencyPercent = consistencyPercent,
        variabilityPercent = variabilityPercent,
        paused = paused,
        archived = archived,
        historyResetEpochMs = historyResetEpochMs
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("userId", userId)
        put("displayName", displayName)
        put("nickname", nickname)
        put("avatarStyle", avatarStyle)
        put("colorThemeIndex", colorThemeIndex)
        put("bio", bio)
        put("academicLevel", academicLevel)
        put("examYear", examYear)
        put("academicGroup", academicGroup)
        put("subjectsCsv", subjectsCsv)
        put("strongSubjectsCsv", strongSubjectsCsv)
        put("weakSubjectsCsv", weakSubjectsCsv)
        put("goalNote", goalNote)
        put("preset", preset)
        put("difficulty", difficulty)
        put("dailyTargetMinMin", dailyTargetMinMin)
        put("dailyTargetMaxMin", dailyTargetMaxMin)
        put("weeklyTargetHours", weeklyTargetHours)
        put("preferredStudyWindow", preferredStudyWindow)
        put("sessionMinMinutes", sessionMinMinutes)
        put("sessionMaxMinutes", sessionMaxMinutes)
        put("breakMinutes", breakMinutes)
        put("dailySessionsMin", dailySessionsMin)
        put("dailySessionsMax", dailySessionsMax)
        put("restDayKey", restDayKey)
        put("consistencyPercent", consistencyPercent)
        put("variabilityPercent", variabilityPercent)
        put("paused", paused)
        put("archived", archived)
        put("historyResetEpochMs", historyResetEpochMs)
    }

    companion object {
        fun fromModel(m: PseudoRivalProfile): LocalPseudoRivalDto = LocalPseudoRivalDto(
            id = m.id,
            userId = m.userId,
            displayName = m.displayName,
            nickname = m.nickname,
            avatarStyle = m.avatarStyle,
            colorThemeIndex = m.colorThemeIndex,
            bio = m.bio,
            academicLevel = m.academicLevel,
            examYear = m.examYear,
            academicGroup = m.academicGroup,
            subjectsCsv = m.subjectsCsv,
            strongSubjectsCsv = m.strongSubjectsCsv,
            weakSubjectsCsv = m.weakSubjectsCsv,
            goalNote = m.goalNote,
            preset = m.preset,
            difficulty = m.difficulty,
            dailyTargetMinMin = m.dailyTargetMinMin,
            dailyTargetMaxMin = m.dailyTargetMaxMin,
            weeklyTargetHours = m.weeklyTargetHours,
            preferredStudyWindow = m.preferredStudyWindow,
            sessionMinMinutes = m.sessionMinMinutes,
            sessionMaxMinutes = m.sessionMaxMinutes,
            breakMinutes = m.breakMinutes,
            dailySessionsMin = m.dailySessionsMin,
            dailySessionsMax = m.dailySessionsMax,
            restDayKey = m.restDayKey,
            consistencyPercent = m.consistencyPercent,
            variabilityPercent = m.variabilityPercent,
            paused = m.paused,
            archived = m.archived,
            historyResetEpochMs = m.historyResetEpochMs
        )

        fun fromJson(obj: JSONObject): LocalPseudoRivalDto = LocalPseudoRivalDto(
            id = obj.optString("id", ""),
            userId = obj.optString("userId", ""),
            displayName = obj.optString("displayName", ""),
            nickname = obj.optString("nickname", ""),
            avatarStyle = obj.optString("avatarStyle", "EMERALD_SCHOLAR"),
            colorThemeIndex = obj.optLong("colorThemeIndex", 0L),
            bio = obj.optString("bio", ""),
            academicLevel = obj.optString("academicLevel", "HSC"),
            examYear = obj.optLong("examYear", 2027L),
            academicGroup = obj.optString("academicGroup", "Science"),
            subjectsCsv = obj.optString("subjectsCsv", "Physics, Chemistry, Higher Math, Biology"),
            strongSubjectsCsv = obj.optString("strongSubjectsCsv", ""),
            weakSubjectsCsv = obj.optString("weakSubjectsCsv", ""),
            goalNote = obj.optString("goalNote", ""),
            preset = obj.optString("preset", "THE_BALANCED_SCHOLAR"),
            difficulty = obj.optString("difficulty", "MODERATE"),
            dailyTargetMinMin = obj.optLong("dailyTargetMinMin", 150L),
            dailyTargetMaxMin = obj.optLong("dailyTargetMaxMin", 240L),
            weeklyTargetHours = obj.optLong("weeklyTargetHours", 18L),
            preferredStudyWindow = obj.optString("preferredStudyWindow", "MIXED"),
            sessionMinMinutes = obj.optLong("sessionMinMinutes", 35L),
            sessionMaxMinutes = obj.optLong("sessionMaxMinutes", 55L),
            breakMinutes = obj.optLong("breakMinutes", 10L),
            dailySessionsMin = obj.optLong("dailySessionsMin", 3L),
            dailySessionsMax = obj.optLong("dailySessionsMax", 5L),
            restDayKey = obj.optString("restDayKey", "FRI"),
            consistencyPercent = obj.optLong("consistencyPercent", 76L),
            variabilityPercent = obj.optLong("variabilityPercent", 20L),
            paused = obj.optBoolean("paused", false),
            archived = obj.optBoolean("archived", false),
            historyResetEpochMs = obj.optLong("historyResetEpochMs", 0L)
        )
    }
}

class LocalPseudoRivalCache(private val context: Context) {
    private fun keyFor(userId: String) = stringPreferencesKey("pseudo_rivals_${userId.ifBlank { "default" }}")

    fun observeRivals(userId: String): Flow<List<PseudoRivalProfile>> =
        context.rivalsLocalDataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs ->
                val raw = prefs[keyFor(userId)].orEmpty()
                if (raw.isBlank()) {
                    emptyList()
                } else {
                    runCatching {
                        val arr = JSONArray(raw)
                        buildList {
                            for (i in 0 until arr.length()) {
                                add(LocalPseudoRivalDto.fromJson(arr.getJSONObject(i)).toModel())
                            }
                        }
                    }.getOrDefault(emptyList())
                }
            }

    suspend fun saveRivals(userId: String, list: List<PseudoRivalProfile>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(LocalPseudoRivalDto.fromModel(item).toJson())
        }
        val encoded = arr.toString()
        context.rivalsLocalDataStore.edit { prefs ->
            prefs[keyFor(userId)] = encoded
        }
    }
}
