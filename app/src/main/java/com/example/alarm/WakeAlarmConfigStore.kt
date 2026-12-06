package com.example.alarm

import android.content.Context
import android.util.Log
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
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

class WakeAlarmConfigStore(private val context: Context) {

    private companion object {
        const val PREFS_NAME = "nova_wake_alarm_prefs"
        const val KEY_CONFIG_JSON = "wake_alarm_config_json"
        const val KEY_SNOOZE_COUNT = "wake_alarm_snooze_count"
        const val TAG = "WakeAlarmConfigStore"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _configFlow = MutableStateFlow(loadSync())
    val configFlow: StateFlow<WakeAlarmConfig> = _configFlow.asStateFlow()

    fun loadSync(): WakeAlarmConfig {
        val raw = prefs.getString(KEY_CONFIG_JSON, null) ?: return WakeAlarmConfig()
        return deserialize(raw)
    }

    fun saveSync(config: WakeAlarmConfig) {
        val normalized = config.copy(
            hour = config.hour.coerceIn(0, 23),
            minute = config.minute.coerceIn(0, 59),
            lightThresholdLux = config.lightThresholdLux.coerceIn(20f, 350f),
            lightRoutineMinutes = config.lightRoutineMinutes.coerceIn(1, 30),
            musicVolumePercent = config.musicVolumePercent.coerceIn(5, 70),
            snoozeMinutes = config.snoozeMinutes.coerceIn(1, 30),
            maxSnoozes = config.maxSnoozes.coerceIn(0, 5),
            label = config.label.trim().ifBlank { "Morning Study Routine" }.take(60),
            customMessage = config.customMessage.take(300)
        )
        prefs.edit().putString(KEY_CONFIG_JSON, serialize(normalized)).apply()
        _configFlow.value = normalized
    }

    fun reloadFromPrefs(): WakeAlarmConfig {
        val loaded = loadSync()
        _configFlow.value = loaded
        return loaded
    }

    fun getSnoozeCount(): Int = prefs.getInt(KEY_SNOOZE_COUNT, 0)

    fun setSnoozeCount(count: Int) {
        prefs.edit().putInt(KEY_SNOOZE_COUNT, count.coerceAtLeast(0)).apply()
    }

    fun advanceRotation(): WakeAlarmConfig {
        val current = loadSync()
        val next = current.copy(rotationIndex = (current.rotationIndex + 1) % 1000)
        saveSync(next)
        return next
    }

    suspend fun syncToFirestore(db: FirebaseFirestore, config: WakeAlarmConfig): Result<Unit> {
        val uid = Firebase.auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid/wakeAlarms/${config.alarmId}"
        return try {
            val docRef = db.collection("users").document(uid)
                .collection("wakeAlarms").document(config.alarmId)
            val snap = docRef.get().await()
            val data = mutableMapOf<String, Any>(
                "userId" to uid,
                "alarmId" to config.alarmId,
                "enabled" to config.enabled,
                "hour" to config.hour.toLong(),
                "minute" to config.minute.toLong(),
                "repeatDays" to config.repeatDays.map { it.name },
                "label" to config.label,
                "style" to config.style.name,
                "language" to config.language.code,
                "vibrationEnabled" to config.vibrationEnabled,
                "lightRoutineEnabled" to config.lightRoutineEnabled,
                "lightThresholdLux" to config.lightThresholdLux.toDouble(),
                "lightRoutineMinutes" to config.lightRoutineMinutes.toLong(),
                "musicEnabled" to config.musicEnabled,
                "musicTrack" to config.musicTrack.name,
                "musicVolumePercent" to config.musicVolumePercent.toLong(),
                "snoozeMinutes" to config.snoozeMinutes.toLong(),
                "maxSnoozes" to config.maxSnoozes.toLong(),
                "primaryDeviceId" to config.primaryDeviceId,
                "customMessage" to config.customMessage,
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

    private fun serialize(c: WakeAlarmConfig): String {
        val obj = JSONObject()
        obj.put("alarmId", c.alarmId)
        obj.put("enabled", c.enabled)
        obj.put("hour", c.hour)
        obj.put("minute", c.minute)
        obj.put("repeatDays", JSONArray(c.repeatDays.map { it.name }))
        obj.put("label", c.label)
        obj.put("style", c.style.name)
        obj.put("language", c.language.code)
        obj.put("vibrationEnabled", c.vibrationEnabled)
        obj.put("lightRoutineEnabled", c.lightRoutineEnabled)
        obj.put("lightThresholdLux", c.lightThresholdLux.toDouble())
        obj.put("lightRoutineMinutes", c.lightRoutineMinutes)
        obj.put("musicEnabled", c.musicEnabled)
        obj.put("musicTrack", c.musicTrack.name)
        obj.put("musicVolumePercent", c.musicVolumePercent)
        obj.put("snoozeMinutes", c.snoozeMinutes)
        obj.put("maxSnoozes", c.maxSnoozes)
        obj.put("primaryDeviceId", c.primaryDeviceId)
        obj.put("customMessage", c.customMessage)
        obj.put("favoriteMessageIds", JSONArray(c.favoriteMessageIds.toList()))
        obj.put("cachedAiMessages", JSONArray(c.cachedAiMessages))
        obj.put("rotationIndex", c.rotationIndex)
        obj.put("nextTriggerEpochMs", c.nextTriggerEpochMs)
        obj.put("exactScheduleUsed", c.exactScheduleUsed)
        return obj.toString()
    }

    private fun deserialize(raw: String): WakeAlarmConfig {
        return runCatching {
            val obj = JSONObject(raw)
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
            WakeAlarmConfig(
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
                lightRoutineMinutes = obj.optInt("lightRoutineMinutes", 10),
                musicEnabled = obj.optBoolean("musicEnabled", true),
                musicTrack = WakeMusicTrack.fromWire(obj.optString("musicTrack")),
                musicVolumePercent = obj.optInt("musicVolumePercent", 28),
                snoozeMinutes = obj.optInt("snoozeMinutes", 5),
                maxSnoozes = obj.optInt("maxSnoozes", 3),
                primaryDeviceId = obj.optString("primaryDeviceId", ""),
                customMessage = obj.optString("customMessage", ""),
                favoriteMessageIds = favs,
                cachedAiMessages = aiMsgs,
                rotationIndex = obj.optInt("rotationIndex", 0),
                nextTriggerEpochMs = obj.optLong("nextTriggerEpochMs", 0L),
                exactScheduleUsed = obj.optBoolean("exactScheduleUsed", false)
            )
        }.getOrDefault(WakeAlarmConfig())
    }
}
