package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.PseudoRivalProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.rivalsLocalDataStore by preferencesDataStore(name = "nova_pseudo_rivals_cache")

@Serializable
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
    }
}

class LocalPseudoRivalCache(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private fun keyFor(userId: String) = stringPreferencesKey("pseudo_rivals_${userId.ifBlank { "default" }}")

    fun observeRivals(userId: String): Flow<List<PseudoRivalProfile>> =
        context.rivalsLocalDataStore.data.map { prefs ->
            val raw = prefs[keyFor(userId)].orEmpty()
            if (raw.isBlank()) emptyList()
            else runCatching {
                json.decodeFromString<List<LocalPseudoRivalDto>>(raw).map { it.toModel() }
            }.getOrDefault(emptyList())
        }

    suspend fun saveRivals(userId: String, list: List<PseudoRivalProfile>) {
        val dtos = list.map { LocalPseudoRivalDto.fromModel(it) }
        val encoded = json.encodeToString(dtos)
        context.rivalsLocalDataStore.edit { prefs ->
            prefs[keyFor(userId)] = encoded
        }
    }
}
