package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AcademicRecord
import com.example.model.PersonalMemory
import com.example.model.SyncStatus
import com.example.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.academicCacheDataStore by preferencesDataStore(name = "nova_academic_cache")

data class CachedAcademicSnapshot(
    val profile: UserProfile? = null,
    val memories: List<PersonalMemory> = emptyList(),
    val records: List<AcademicRecord> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

class LocalAcademicCache(private val context: Context) {

    private fun profileKey(uid: String) = stringPreferencesKey("profile_json_$uid")
    private fun memoriesKey(uid: String) = stringPreferencesKey("memories_json_$uid")
    private fun recordsKey(uid: String) = stringPreferencesKey("records_json_$uid")
    private fun syncKey(uid: String) = stringPreferencesKey("sync_status_$uid")

    fun observeSnapshot(userId: String): Flow<CachedAcademicSnapshot> {
        return context.academicCacheDataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs ->
                val profile = prefs[profileKey(userId)]?.let { decodeProfile(it) }
                val memories = prefs[memoriesKey(userId)]?.let { decodeMemories(it) } ?: emptyList()
                val records = prefs[recordsKey(userId)]?.let { decodeRecords(it) } ?: emptyList()
                val syncStatus = SyncStatus.fromWire(prefs[syncKey(userId)])
                CachedAcademicSnapshot(
                    profile = profile,
                    memories = memories,
                    records = records,
                    syncStatus = syncStatus
                )
            }
    }

    suspend fun loadSnapshot(userId: String): CachedAcademicSnapshot =
        observeSnapshot(userId).first()

    suspend fun saveProfile(userId: String, profile: UserProfile, syncStatus: SyncStatus) {
        context.academicCacheDataStore.edit { prefs ->
            prefs[profileKey(userId)] = encodeProfile(profile)
            prefs[syncKey(userId)] = syncStatus.name
        }
    }

    suspend fun saveMemories(userId: String, memories: List<PersonalMemory>, syncStatus: SyncStatus) {
        context.academicCacheDataStore.edit { prefs ->
            prefs[memoriesKey(userId)] = encodeMemories(memories)
            prefs[syncKey(userId)] = syncStatus.name
        }
    }

    suspend fun saveRecords(userId: String, records: List<AcademicRecord>, syncStatus: SyncStatus) {
        context.academicCacheDataStore.edit { prefs ->
            prefs[recordsKey(userId)] = encodeRecords(records)
            prefs[syncKey(userId)] = syncStatus.name
        }
    }

    suspend fun updateSyncStatus(userId: String, syncStatus: SyncStatus) {
        context.academicCacheDataStore.edit { prefs ->
            prefs[syncKey(userId)] = syncStatus.name
        }
    }

    suspend fun upsertLocalMemory(userId: String, memory: PersonalMemory, syncStatus: SyncStatus) {
        val current = loadSnapshot(userId).memories.filterNot { it.id == memory.id }
        saveMemories(userId, listOf(memory) + current, syncStatus)
    }

    suspend fun removeLocalMemory(userId: String, memoryId: String, syncStatus: SyncStatus) {
        val current = loadSnapshot(userId).memories.filterNot { it.id == memoryId }
        saveMemories(userId, current, syncStatus)
    }

    suspend fun upsertLocalRecord(userId: String, record: AcademicRecord, syncStatus: SyncStatus) {
        val current = loadSnapshot(userId).records.filterNot { it.id == record.id }
        saveRecords(userId, (listOf(record) + current).sortedByDescending { it.examDateKey }, syncStatus)
    }

    suspend fun removeLocalRecord(userId: String, recordId: String, syncStatus: SyncStatus) {
        val current = loadSnapshot(userId).records.filterNot { it.id == recordId }
        saveRecords(userId, current, syncStatus)
    }

    private fun encodeProfile(p: UserProfile): String = JSONObject().apply {
        put("userId", p.userId)
        put("displayName", p.displayName)
        put("companionName", p.companionName)
        put("dailyTargetMinutes", p.dailyTargetMinutes)
        put("weeklyTargetHours", p.weeklyTargetHours)
        put("country", p.country)
        put("educationBoard", p.educationBoard)
        put("collegeName", p.collegeName)
        put("academicLevel", p.academicLevel)
        put("academicGroup", p.academicGroup)
        put("examYear", p.examYear)
        put("mainAcademicTarget", p.mainAcademicTarget)
        put("admissionGoal", p.admissionGoal)
        put("collegeScheduleSummary", p.collegeScheduleSummary)
        put("preferredLanguage", p.preferredLanguage)
        put("accountabilityMode", p.accountabilityMode)
        put("onboardingCompleted", p.onboardingCompleted)
        put("novaSoundEnabled", p.novaSoundEnabled)
        put("xpPoints", p.xpPoints)
    }.toString()

    private fun decodeProfile(raw: String): UserProfile? = runCatching {
        val obj = JSONObject(raw)
        UserProfile(
            userId = obj.optString("userId", ""),
            displayName = obj.optString("displayName", "Learner"),
            companionName = obj.optString("companionName", "NOVA"),
            dailyTargetMinutes = obj.optLong("dailyTargetMinutes", 120L),
            weeklyTargetHours = obj.optLong("weeklyTargetHours", 14L),
            country = obj.optString("country", "Bangladesh"),
            educationBoard = obj.optString("educationBoard", "Dhaka"),
            collegeName = obj.optString("collegeName", ""),
            academicLevel = obj.optString("academicLevel", "HSC"),
            academicGroup = obj.optString("academicGroup", "Science"),
            examYear = obj.optLong("examYear", 2027L),
            mainAcademicTarget = obj.optString("mainAcademicTarget", ""),
            admissionGoal = obj.optString("admissionGoal", ""),
            collegeScheduleSummary = obj.optString("collegeScheduleSummary", ""),
            preferredLanguage = obj.optString("preferredLanguage", "EN"),
            accountabilityMode = obj.optString("accountabilityMode", "STRICT"),
            onboardingCompleted = obj.optBoolean("onboardingCompleted", false),
            novaSoundEnabled = obj.optBoolean("novaSoundEnabled", true),
            xpPoints = obj.optLong("xpPoints", 0L)
        )
    }.getOrNull()

    private fun encodeMemories(list: List<PersonalMemory>): String {
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("userId", m.userId)
                put("category", m.category)
                put("title", m.title)
                put("content", m.content)
                put("source", m.source)
                put("confirmedByUser", m.confirmedByUser)
                put("active", m.active)
            })
        }
        return arr.toString()
    }

    private fun decodeMemories(raw: String): List<PersonalMemory> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    PersonalMemory(
                        id = obj.optString("id", ""),
                        userId = obj.optString("userId", ""),
                        category = obj.optString("category", "ACADEMIC"),
                        title = obj.optString("title", ""),
                        content = obj.optString("content", ""),
                        source = obj.optString("source", "USER"),
                        confirmedByUser = obj.optBoolean("confirmedByUser", false),
                        active = obj.optBoolean("active", true)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun encodeRecords(list: List<AcademicRecord>): String {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("userId", r.userId)
                put("examTitle", r.examTitle)
                put("subjectName", r.subjectName)
                put("examDateKey", r.examDateKey)
                put("marks", r.marks)
                put("maxMarks", r.maxMarks)
                put("grade", r.grade)
                put("topicNotes", r.topicNotes)
                put("source", r.source)
            })
        }
        return arr.toString()
    }

    private fun decodeRecords(raw: String): List<AcademicRecord> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    AcademicRecord(
                        id = obj.optString("id", ""),
                        userId = obj.optString("userId", ""),
                        examTitle = obj.optString("examTitle", ""),
                        subjectName = obj.optString("subjectName", ""),
                        examDateKey = obj.optString("examDateKey", ""),
                        marks = obj.optDouble("marks", 0.0),
                        maxMarks = obj.optDouble("maxMarks", 100.0),
                        grade = obj.optString("grade", ""),
                        topicNotes = obj.optString("topicNotes", ""),
                        source = obj.optString("source", "USER")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}
