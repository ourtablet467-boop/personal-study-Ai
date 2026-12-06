package com.example.alarm

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AppLanguage
import com.example.model.DayOfWeekKey
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

private val Context.wakeAlarmDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nova_wake_alarms_ds"
)

class WakeAlarmConfigStore(private val context: Context) {

    private companion object {
        const val LEGACY_PREFS_NAME = "nova_wake_alarm_prefs"
        const val LEGACY_KEY_CONFIG_JSON = "wake_alarm_config_json"
        const val LEGACY_KEY_SNOOZE_COUNT = "wake_alarm_snooze_count"
        const val TAG = "WakeAlarmConfigStore"

        val KEY_ALARMS_JSON = stringPreferencesKey("wake_alarms_json")
        val KEY_SNOOZE_COUNTS_JSON = stringPreferencesKey("wake_alarm_snooze_counts_json")
        val KEY_MIGRATED_LEGACY = booleanPreferencesKey("migrated_legacy_single_alarm")
    }

    private val appContext = context.applicationContext
    private val legacyPrefs = appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _alarmsFlow = MutableStateFlow(readInitialAlarms())
    val alarmsFlow: StateFlow<List<WakeAlarmConfig>> = _alarmsFlow.asStateFlow()

    private val _configFlow = MutableStateFlow(pickPrimaryAlarm(_alarmsFlow.value))
    val configFlow: StateFlow<WakeAlarmConfig> = _configFlow.asStateFlow()

    private fun readInitialAlarms(): List<WakeAlarmConfig> = synchronized(lock) {
        runBlocking {
            val prefs = appContext.wakeAlarmDataStore.data.first()
            val storedRaw = prefs[KEY_ALARMS_JSON]
            val alreadyMigrated = prefs[KEY_MIGRATED_LEGACY] ?: false

            if (!storedRaw.isNullOrBlank()) {
                val parsed = deserializeList(storedRaw)
                if (parsed.isNotEmpty() || alreadyMigrated) {
                    return@runBlocking parsed
                }
            }

            // One-time lossless migration from legacy Part 4.1 single-alarm SharedPreferences
            val legacyRaw = legacyPrefs.getString(LEGACY_KEY_CONFIG_JSON, null)
            val legacySnooze = legacyPrefs.getInt(LEGACY_KEY_SNOOZE_COUNT, 0).coerceAtLeast(0)
            val initialList = if (!legacyRaw.isNullOrBlank()) {
                listOf(normalizeConfig(deserializeSingle(legacyRaw)))
            } else {
                listOf(WakeAlarmConfig())
            }

            val snoozeJson = JSONObject().apply {
                val primaryId = initialList.firstOrNull()?.alarmId ?: "primary"
                if (legacySnooze > 0) {
                    put(primaryId, legacySnooze)
                }
            }.toString()

            appContext.wakeAlarmDataStore.edit { mutable ->
                mutable[KEY_ALARMS_JSON] = serializeList(initialList)
                mutable[KEY_SNOOZE_COUNTS_JSON] = snoozeJson
                mutable[KEY_MIGRATED_LEGACY] = true
            }
            initialList
        }
    }

    fun loadAllSync(): List<WakeAlarmConfig> = synchronized(lock) {
        val current = runCatching {
            runBlocking {
                val prefs = appContext.wakeAlarmDataStore.data.first()
                val raw = prefs[KEY_ALARMS_JSON]
                if (!raw.isNullOrBlank()) deserializeList(raw) else _alarmsFlow.value
            }
        }.getOrDefault(_alarmsFlow.value)
        emitAll(current)
        current
    }

    fun getAlarm(alarmId: String): WakeAlarmConfig? =
        loadAllSync().firstOrNull { it.alarmId == alarmId }

    fun loadSync(alarmId: String? = null): WakeAlarmConfig {
        val all = loadAllSync()
        if (!alarmId.isNullOrBlank()) {
            all.firstOrNull { it.alarmId == alarmId }?.let { return it }
        }
        return pickPrimaryAlarm(all)
    }

    fun saveAlarmSync(config: WakeAlarmConfig): WakeAlarmConfig = synchronized(lock) {
        val now = System.currentTimeMillis()
        val existing = loadAllSync()
        val prev = existing.firstOrNull { it.alarmId == config.alarmId }
        val normalized = normalizeConfig(
            config.copy(
                createdAt = if (config.createdAt > 0L) config.createdAt else (prev?.createdAt ?: now),
                updatedAt = now
            )
        )
        val nextList = (existing.filterNot { it.alarmId == normalized.alarmId } + normalized)
            .sortedWith(compareBy<WakeAlarmConfig> { it.hour * 60 + it.minute }.thenBy { it.alarmId })
        persistListLocked(nextList)
        normalized
    }

    fun saveSync(config: WakeAlarmConfig) {
        saveAlarmSync(config)
    }

    fun saveAllSync(alarms: List<WakeAlarmConfig>) = synchronized(lock) {
        val normalized = alarms.map { normalizeConfig(it) }
            .distinctBy { it.alarmId }
            .sortedWith(compareBy<WakeAlarmConfig> { it.hour * 60 + it.minute }.thenBy { it.alarmId })
        persistListLocked(normalized)
    }

    fun deleteAlarmSync(alarmId: String): List<WakeAlarmConfig> = synchronized(lock) {
        val nextList = loadAllSync().filterNot { it.alarmId == alarmId }
        persistListLocked(nextList)
        setSnoozeCount(alarmId, 0)
        nextList
    }

    fun reloadFromStorage(): List<WakeAlarmConfig> = loadAllSync()

    fun reloadFromPrefs(): WakeAlarmConfig = loadSync()

    fun getSnoozeCount(alarmId: String = "primary"): Int = synchronized(lock) {
        runCatching {
            runBlocking {
                val prefs = appContext.wakeAlarmDataStore.data.first()
                val raw = prefs[KEY_SNOOZE_COUNTS_JSON] ?: return@runBlocking 0
                JSONObject(raw).optInt(alarmId, 0).coerceAtLeast(0)
            }
        }.getOrDefault(0)
    }

    fun setSnoozeCount(alarmId: String = "primary", count: Int) = synchronized(lock) {
        runBlocking {
            appContext.wakeAlarmDataStore.edit { mutable ->
                val obj = runCatching {
                    JSONObject(mutable[KEY_SNOOZE_COUNTS_JSON] ?: "{}")
                }.getOrDefault(JSONObject())
                val clamped = count.coerceAtLeast(0)
                if (clamped == 0) {
                    obj.remove(alarmId)
                } else {
                    obj.put(alarmId, clamped)
                }
                mutable[KEY_SNOOZE_COUNTS_JSON] = obj.toString()
            }
        }
    }

    fun getSnoozeCount(): Int = getSnoozeCount("primary")

    fun setSnoozeCount(count: Int) = setSnoozeCount("primary", count)

    fun advanceRotation(alarmId: String = "primary"): WakeAlarmConfig {
        val current = getAlarm(alarmId) ?: loadSync()
        val next = current.copy(rotationIndex = (current.rotationIndex + 1) % 1000)
        return saveAlarmSync(next)
    }

    suspend fun syncToFirestore(db: FirebaseFirestore, config: WakeAlarmConfig): Result<Unit> {
        val uid = Firebase.auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid/wakeAlarms/${config.alarmId}"
        return try {
            val normalized = normalizeConfig(config)
            val docRef = db.collection("users").document(uid)
                .collection("wakeAlarms").document(normalized.alarmId)
            val snap = docRef.get().await()
            val data = mutableMapOf<String, Any>(
                "userId" to uid,
                "alarmId" to normalized.alarmId,
                "enabled" to normalized.enabled,
                "hour" to normalized.hour.toLong(),
                "minute" to normalized.minute.toLong(),
                "repeatDays" to normalized.repeatDays.map { it.name },
                "label" to normalized.label,
                "style" to normalized.style.name,
                "language" to normalized.language.code,
                "vibrationEnabled" to normalized.vibrationEnabled,
                "lightRoutineEnabled" to normalized.lightRoutineEnabled,
                "lightThresholdLux" to normalized.lightThresholdLux.toDouble(),
                "lightRoutineMinutes" to normalized.lightRoutineMinutes.toLong(),
                "alarmSoundUri" to normalized.alarmSoundUri,
                "alarmSoundName" to normalized.alarmSoundName,
                "alarmVolumePercent" to normalized.alarmVolumePercent.toLong(),
                "musicEnabled" to normalized.musicEnabled,
                "musicTrack" to normalized.musicTrack.name,
                "studyMusicUri" to normalized.studyMusicUri,
                "studyMusicName" to normalized.studyMusicName,
                "musicVolumePercent" to normalized.musicVolumePercent.toLong(),
                "snoozeMinutes" to normalized.snoozeMinutes.toLong(),
                "maxSnoozes" to normalized.maxSnoozes.toLong(),
                "primaryDeviceId" to normalized.primaryDeviceId,
                "customMessage" to normalized.customMessage,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) {
                docRef.update(data).await()
            } else {
                data["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(data).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Wake alarm backup failed: ${e.message}")
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteFromFirestore(db: FirebaseFirestore, alarmId: String): Result<Unit> {
        val uid = Firebase.auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid/wakeAlarms/$alarmId"
        return try {
            db.collection("users").document(uid)
                .collection("wakeAlarms").document(alarmId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Wake alarm delete failed: ${e.message}")
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun persistListLocked(alarms: List<WakeAlarmConfig>) {
        val json = serializeList(alarms)
        runBlocking {
            appContext.wakeAlarmDataStore.edit { mutable ->
                mutable[KEY_ALARMS_JSON] = json
                mutable[KEY_MIGRATED_LEGACY] = true
            }
        }
        emitAll(alarms)
    }

    private fun emitAll(alarms: List<WakeAlarmConfig>) {
        _alarmsFlow.value = alarms
        _configFlow.value = pickPrimaryAlarm(alarms)
    }

    private fun pickPrimaryAlarm(alarms: List<WakeAlarmConfig>): WakeAlarmConfig {
        return alarms.firstOrNull { it.enabled }
            ?: alarms.firstOrNull()
            ?: WakeAlarmConfig()
    }

    private fun normalizeConfig(config: WakeAlarmConfig): WakeAlarmConfig {
        val safeId = config.alarmId.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").take(64)
            .ifBlank { "primary" }
        return config.copy(
            alarmId = safeId,
            hour = config.hour.coerceIn(0, 23),
            minute = config.minute.coerceIn(0, 59),
            lightThresholdLux = config.lightThresholdLux.coerceIn(20f, 350f),
            lightRoutineMinutes = config.lightRoutineMinutes.coerceIn(1, 30),
            alarmSoundUri = config.alarmSoundUri.trim().take(512),
            alarmSoundName = config.alarmSoundName.trim().ifBlank { "Default Soft Chimes" }.take(120),
            alarmVolumePercent = config.alarmVolumePercent.coerceIn(5, 80),
            studyMusicUri = config.studyMusicUri.trim().take(512),
            studyMusicName = config.studyMusicName.trim().take(120),
            musicVolumePercent = config.musicVolumePercent.coerceIn(5, 70),
            snoozeMinutes = config.snoozeMinutes.coerceIn(1, 30),
            maxSnoozes = config.maxSnoozes.coerceIn(0, 5),
            label = config.label.trim().ifBlank { "Morning Study Routine" }.take(60),
            customMessage = config.customMessage.take(300),
            primaryDeviceId = config.primaryDeviceId.trim().take(128)
        )
    }

    private fun serializeList(list: List<WakeAlarmConfig>): String {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        return arr.toString()
    }

    private fun deserializeList(raw: String): List<WakeAlarmConfig> {
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<WakeAlarmConfig>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list += fromJson(obj)
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun toJson(c: WakeAlarmConfig): JSONObject {
        return JSONObject().apply {
            put("alarmId", c.alarmId)
            put("enabled", c.enabled)
            put("hour", c.hour)
            put("minute", c.minute)
            put("repeatDays", JSONArray(c.repeatDays.map { it.name }))
            put("label", c.label)
            put("style", c.style.name)
            put("language", c.language.code)
            put("vibrationEnabled", c.vibrationEnabled)
            put("lightRoutineEnabled", c.lightRoutineEnabled)
            put("lightThresholdLux", c.lightThresholdLux.toDouble())
            put("lightRoutineMinutes", c.lightRoutineMinutes)
            put("alarmSoundUri", c.alarmSoundUri)
            put("alarmSoundName", c.alarmSoundName)
            put("alarmVolumePercent", c.alarmVolumePercent)
            put("musicEnabled", c.musicEnabled)
            put("musicTrack", c.musicTrack.name)
            put("studyMusicUri", c.studyMusicUri)
            put("studyMusicName", c.studyMusicName)
            put("musicVolumePercent", c.musicVolumePercent)
            put("snoozeMinutes", c.snoozeMinutes)
            put("maxSnoozes", c.maxSnoozes)
            put("primaryDeviceId", c.primaryDeviceId)
            put("customMessage", c.customMessage)
            put("favoriteMessageIds", JSONArray(c.favoriteMessageIds.toList()))
            put("cachedAiMessages", JSONArray(c.cachedAiMessages))
            put("rotationIndex", c.rotationIndex)
            put("nextTriggerEpochMs", c.nextTriggerEpochMs)
            put("exactScheduleUsed", c.exactScheduleUsed)
            put("createdAt", c.createdAt)
            put("updatedAt", c.updatedAt)
        }
    }

    private fun deserializeSingle(raw: String): WakeAlarmConfig {
        return runCatching { fromJson(JSONObject(raw)) }.getOrDefault(WakeAlarmConfig())
    }

    private fun fromJson(obj: JSONObject): WakeAlarmConfig {
        val days = mutableSetOf<DayOfWeekKey>()
        val daysArr = obj.optJSONArray("repeatDays")
        if (daysArr != null) {
            for (i in 0 until daysArr.length()) {
                val d = DayOfWeekKey.entries.firstOrNull { it.name == daysArr.optString(i) }
                if (d != null) days += d
            }
        }
        val favs = mutableSetOf<String>()
        val favArr = obj.optJSONArray("favoriteMessageIds")
        if (favArr != null) {
            for (i in 0 until favArr.length()) {
                favArr.optString(i).takeIf { it.isNotBlank() }?.let { favs += it }
            }
        }
        val aiMsgs = mutableListOf<String>()
        val aiArr = obj.optJSONArray("cachedAiMessages")
        if (aiArr != null) {
            for (i in 0 until aiArr.length()) {
                aiArr.optString(i).takeIf { it.isNotBlank() }?.let { aiMsgs += it }
            }
        }
        return WakeAlarmConfig(
            alarmId = obj.optString("alarmId", "primary"),
            enabled = obj.optBoolean("enabled", false),
            hour = obj.optInt("hour", 6),
            minute = obj.optInt("minute", 0),
            repeatDays = days,
            label = obj.optString("label", "Morning Study Routine"),
            style = WakeMessageStyle.fromWire(obj.optString("style")),
            language = AppLanguage.fromWire(obj.optString("language")),
            vibrationEnabled = obj.optBoolean("vibrationEnabled", true),
            lightRoutineEnabled = obj.optBoolean("lightRoutineEnabled", true),
            lightThresholdLux = obj.optDouble("lightThresholdLux", 75.0).toFloat(),
            lightRoutineMinutes = obj.optInt("lightRoutineMinutes", 25),
            alarmSoundUri = obj.optString("alarmSoundUri", ""),
            alarmSoundName = obj.optString("alarmSoundName", "Default Soft Chimes"),
            alarmVolumePercent = obj.optInt("alarmVolumePercent", 55),
            musicEnabled = obj.optBoolean("musicEnabled", true),
            musicTrack = WakeMusicTrack.fromWire(obj.optString("musicTrack")),
            studyMusicUri = obj.optString("studyMusicUri", ""),
            studyMusicName = obj.optString("studyMusicName", ""),
            musicVolumePercent = obj.optInt("musicVolumePercent", 28),
            snoozeMinutes = obj.optInt("snoozeMinutes", 5),
            maxSnoozes = obj.optInt("maxSnoozes", 3),
            primaryDeviceId = obj.optString("primaryDeviceId", ""),
            customMessage = obj.optString("customMessage", ""),
            favoriteMessageIds = favs,
            cachedAiMessages = aiMsgs,
            rotationIndex = obj.optInt("rotationIndex", 0),
            nextTriggerEpochMs = obj.optLong("nextTriggerEpochMs", 0L),
            exactScheduleUsed = obj.optBoolean("exactScheduleUsed", false),
            createdAt = obj.optLong("createdAt", 0L),
            updatedAt = obj.optLong("updatedAt", 0L)
        )
    }
}
