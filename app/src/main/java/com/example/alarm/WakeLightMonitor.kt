package com.example.alarm

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.json.JSONObject

data class LightRoutineSnapshot(
    val alarmId: String = "primary",
    val currentLux: Float = 0f,
    val thresholdLux: Float = 75f,
    val sensorAvailable: Boolean = true,
    val isLightBrightEnough: Boolean = false,
    val isInGraceWindow: Boolean = false,
    val graceRemainingSec: Int = 0,
    val confirmedElapsedMs: Long = 0L,
    val requiredDurationMs: Long = 25L * 60_000L,
    val manuallyConfirmed: Boolean = false,
    val completed: Boolean = false,
    val darknessResetCount: Int = 0,
    val alarmRetriggeredByDarkness: Boolean = false,
    val protocolState: WakeProtocolState = WakeProtocolState.WAITING_FOR_LIGHT_CONFIRMATION
) {
    val progressFraction: Float
        get() = if (requiredDurationMs <= 0L) 1f else {
            (confirmedElapsedMs.toFloat() / requiredDurationMs.toFloat()).coerceIn(0f, 1f)
        }

    val remainingSeconds: Int
        get() = ((requiredDurationMs - confirmedElapsedMs).coerceAtLeast(0L) / 1000L).toInt()
}

data class LightRoutinePersistedState(
    val alarmId: String = "primary",
    val triggerEpochMs: Long = 0L,
    val confirmedElapsedMs: Long = 0L,
    val darknessAccumMs: Long = 0L,
    val isBrightLatched: Boolean = false,
    val manuallyConfirmed: Boolean = false,
    val completed: Boolean = false,
    val darknessResetCount: Int = 0,
    val alarmRetriggeredByDarkness: Boolean = false,
    val protocolState: WakeProtocolState = WakeProtocolState.WAITING_FOR_LIGHT_CONFIRMATION,
    val interruptedByReboot: Boolean = false
)

/**
 * Lifecycle-safe state machine for the NOVA 25-minute ambient room-light confirmation protocol.
 *
 * Key guarantees:
 * - Hysteresis prevents brief shadows/sensor jitter from flickering brightness state.
 * - Tracks monitored-only deltas: paused/backgrounded intervals never add false progress.
 * - On darkness persisting past [gracePeriodMs]: pauses music & progress, preserves
 *   [confirmedElapsedMs], transitions to [WakeProtocolState.DARKNESS_REMINDER], and triggers
 *   alarm reminder. When room light returns >= thresholdLux, resumes remaining duration cleanly!
 * - Supports explicit manual confirmation fallback labeled UNVERIFIED when light sensor is absent.
 */
class LightConfirmationTracker(
    private val alarmId: String = "primary",
    private val thresholdLux: Float = 75f,
    requiredMinutes: Int = 25,
    private val gracePeriodMs: Long = 8_000L,
    private val sensorAvailable: Boolean = true
) {
    private val requiredDurationMs: Long = requiredMinutes.coerceIn(1, 30) * 60_000L
    private val hysteresisLowLux: Float = (thresholdLux * 0.72f).coerceAtLeast(10f)

    private var currentLux: Float = 0f
    private var isBrightLatched: Boolean = false
    private var confirmedElapsedMs: Long = 0L
    private var lastTickMs: Long? = null
    private var darknessAccumMs: Long = 0L
    private var manuallyConfirmed: Boolean = false
    private var completed: Boolean = false
    private var darknessResetCount: Int = 0
    private var alarmRetriggeredByDarkness: Boolean = false
    private var emergencyOverride: Boolean = false
    private var protocolState: WakeProtocolState = WakeProtocolState.WAITING_FOR_LIGHT_CONFIRMATION

    fun onLuxSample(lux: Float, nowMs: Long): LightRoutineSnapshot {
        currentLux = lux.coerceAtLeast(0f)
        if (completed || manuallyConfirmed || emergencyOverride) {
            return advanceTick(nowMs)
        }
        isBrightLatched = if (isBrightLatched) {
            currentLux >= hysteresisLowLux
        } else {
            currentLux >= thresholdLux
        }
        return advanceTick(nowMs)
    }

    fun onTimerTick(nowMs: Long): LightRoutineSnapshot = advanceTick(nowMs)

    fun onMonitoringPaused() {
        lastTickMs = null
    }

    fun onMonitoringResumed(nowMs: Long) {
        lastTickMs = nowMs
    }

    fun confirmManually(nowMs: Long): LightRoutineSnapshot {
        if (emergencyOverride) return snapshot()
        manuallyConfirmed = true
        darknessAccumMs = 0L
        alarmRetriggeredByDarkness = false
        protocolState = WakeProtocolState.LIGHT_ROUTINE_ACTIVE
        lastTickMs = nowMs
        return snapshot()
    }

    fun markEmergencyOverride(): LightRoutineSnapshot {
        emergencyOverride = true
        lastTickMs = null
        alarmRetriggeredByDarkness = false
        protocolState = WakeProtocolState.EMERGENCY_OVERRIDE
        return snapshot()
    }

    fun acknowledgeRetriggerAlert() {
        alarmRetriggeredByDarkness = false
    }

    fun exportState(triggerEpochMs: Long = 0L): LightRoutinePersistedState = LightRoutinePersistedState(
        alarmId = alarmId,
        triggerEpochMs = triggerEpochMs,
        confirmedElapsedMs = confirmedElapsedMs,
        darknessAccumMs = darknessAccumMs,
        isBrightLatched = isBrightLatched,
        manuallyConfirmed = manuallyConfirmed,
        completed = completed,
        darknessResetCount = darknessResetCount,
        alarmRetriggeredByDarkness = alarmRetriggeredByDarkness,
        protocolState = protocolState,
        interruptedByReboot = false
    )

    fun restoreState(state: LightRoutinePersistedState) {
        confirmedElapsedMs = state.confirmedElapsedMs.coerceIn(0L, requiredDurationMs)
        darknessAccumMs = state.darknessAccumMs.coerceIn(0L, gracePeriodMs)
        isBrightLatched = state.isBrightLatched
        manuallyConfirmed = state.manuallyConfirmed
        completed = state.completed || confirmedElapsedMs >= requiredDurationMs
        darknessResetCount = state.darknessResetCount.coerceAtLeast(0)
        alarmRetriggeredByDarkness = state.alarmRetriggeredByDarkness
        emergencyOverride = state.protocolState == WakeProtocolState.EMERGENCY_OVERRIDE
        protocolState = when {
            completed -> WakeProtocolState.COMPLETED
            emergencyOverride -> WakeProtocolState.EMERGENCY_OVERRIDE
            else -> state.protocolState
        }
        lastTickMs = null // never count unmonitored interval
    }

    private fun advanceTick(nowMs: Long): LightRoutineSnapshot {
        val prev = lastTickMs
        lastTickMs = nowMs
        val delta = if (prev != null && nowMs > prev) (nowMs - prev).coerceAtMost(5_000L) else 0L

        if (completed) {
            protocolState = WakeProtocolState.COMPLETED
            return snapshot()
        }
        if (emergencyOverride) {
            protocolState = WakeProtocolState.EMERGENCY_OVERRIDE
            return snapshot()
        }

        if (manuallyConfirmed) {
            protocolState = WakeProtocolState.LIGHT_ROUTINE_ACTIVE
            confirmedElapsedMs = (confirmedElapsedMs + delta).coerceAtMost(requiredDurationMs)
            if (confirmedElapsedMs >= requiredDurationMs) {
                completed = true
                protocolState = WakeProtocolState.COMPLETED
            }
            return snapshot()
        }

        if (isBrightLatched) {
            darknessAccumMs = 0L
            alarmRetriggeredByDarkness = false
            protocolState = WakeProtocolState.LIGHT_ROUTINE_ACTIVE
            confirmedElapsedMs = (confirmedElapsedMs + delta).coerceAtMost(requiredDurationMs)
            if (confirmedElapsedMs >= requiredDurationMs) {
                completed = true
                protocolState = WakeProtocolState.COMPLETED
            }
        } else {
            if (confirmedElapsedMs > 0L) {
                if (!alarmRetriggeredByDarkness) {
                    darknessAccumMs = (darknessAccumMs + delta).coerceAtMost(gracePeriodMs)
                    if (darknessAccumMs >= gracePeriodMs) {
                        // Pause and preserve confirmedElapsedMs so remaining duration resumes when light returns!
                        darknessAccumMs = 0L
                        darknessResetCount++
                        alarmRetriggeredByDarkness = true
                        protocolState = WakeProtocolState.DARKNESS_REMINDER
                    } else {
                        protocolState = WakeProtocolState.LIGHT_TOO_LOW_GRACE
                    }
                } else {
                    protocolState = WakeProtocolState.DARKNESS_REMINDER
                }
            } else {
                darknessAccumMs = 0L
                protocolState = WakeProtocolState.WAITING_FOR_LIGHT_CONFIRMATION
            }
        }
        return snapshot()
    }

    fun snapshot(): LightRoutineSnapshot {
        val inGrace = protocolState == WakeProtocolState.LIGHT_TOO_LOW_GRACE &&
            !completed && !manuallyConfirmed && !isBrightLatched
        val graceRem = if (inGrace) {
            ((gracePeriodMs - darknessAccumMs).coerceAtLeast(0L) / 1000L).toInt()
        } else {
            0
        }
        return LightRoutineSnapshot(
            alarmId = alarmId,
            currentLux = currentLux,
            thresholdLux = thresholdLux,
            sensorAvailable = sensorAvailable,
            isLightBrightEnough = isBrightLatched || manuallyConfirmed,
            isInGraceWindow = inGrace,
            graceRemainingSec = graceRem,
            confirmedElapsedMs = confirmedElapsedMs,
            requiredDurationMs = requiredDurationMs,
            manuallyConfirmed = manuallyConfirmed,
            completed = completed,
            darknessResetCount = darknessResetCount,
            alarmRetriggeredByDarkness = alarmRetriggeredByDarkness,
            protocolState = protocolState
        )
    }
}

class WakeLightRoutineStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("nova_wake_light_routine", Context.MODE_PRIVATE)

    fun save(state: LightRoutinePersistedState) {
        val obj = JSONObject().apply {
            put("alarmId", state.alarmId)
            put("triggerEpochMs", state.triggerEpochMs)
            put("confirmedElapsedMs", state.confirmedElapsedMs)
            put("darknessAccumMs", state.darknessAccumMs)
            put("isBrightLatched", state.isBrightLatched)
            put("manuallyConfirmed", state.manuallyConfirmed)
            put("completed", state.completed)
            put("darknessResetCount", state.darknessResetCount)
            put("alarmRetriggeredByDarkness", state.alarmRetriggeredByDarkness)
            put("protocolState", state.protocolState.name)
            put("interruptedByReboot", state.interruptedByReboot)
        }
        prefs.edit().putString("routine_state_json", obj.toString()).apply()
    }

    fun loadActive(): LightRoutinePersistedState? {
        val raw = prefs.getString("routine_state_json", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            LightRoutinePersistedState(
                alarmId = obj.optString("alarmId", "primary"),
                triggerEpochMs = obj.optLong("triggerEpochMs", 0L),
                confirmedElapsedMs = obj.optLong("confirmedElapsedMs", 0L),
                darknessAccumMs = obj.optLong("darknessAccumMs", 0L),
                isBrightLatched = obj.optBoolean("isBrightLatched", false),
                manuallyConfirmed = obj.optBoolean("manuallyConfirmed", false),
                completed = obj.optBoolean("completed", false),
                darknessResetCount = obj.optInt("darknessResetCount", 0),
                alarmRetriggeredByDarkness = obj.optBoolean("alarmRetriggeredByDarkness", false),
                protocolState = WakeProtocolState.fromWire(obj.optString("protocolState")),
                interruptedByReboot = obj.optBoolean("interruptedByReboot", false)
            )
        }.getOrNull()
    }

    fun loadForTrigger(triggerEpochMs: Long, alarmId: String? = null): LightRoutinePersistedState? {
        val active = loadActive() ?: return null
        if (!alarmId.isNullOrBlank() && active.alarmId != alarmId) return null
        if (triggerEpochMs > 0L && active.triggerEpochMs != 0L && active.triggerEpochMs != triggerEpochMs) {
            return null
        }
        return active
    }

    fun clear() {
        prefs.edit().remove("routine_state_json").apply()
    }
}

data class QueuedWakeOccurrence(
    val alarmId: String,
    val label: String,
    val triggerEpochMs: Long,
    val isSnooze: Boolean = false,
    val messageText: String = "",
    val messageStyle: String = ""
)

/**
 * Durable FIFO queue for alarms that fire while another wake routine already owns audio/light monitoring.
 */
class WakeOccurrenceQueueStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("nova_wake_light_routine", Context.MODE_PRIVATE)
    private val lock = Any()

    fun loadQueued(): List<QueuedWakeOccurrence> = synchronized(lock) {
        val raw = prefs.getString("queued_occurrences_json", null) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("alarmId", "").trim()
                    if (id.isNotBlank()) {
                        add(
                            QueuedWakeOccurrence(
                                alarmId = id,
                                label = obj.optString("label", "Study Alarm"),
                                triggerEpochMs = obj.optLong("triggerEpochMs", 0L),
                                isSnooze = obj.optBoolean("isSnooze", false),
                                messageText = obj.optString("messageText", ""),
                                messageStyle = obj.optString("messageStyle", "")
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun enqueue(item: QueuedWakeOccurrence): List<QueuedWakeOccurrence> = synchronized(lock) {
        if (item.alarmId.isBlank()) return loadQueued()
        val next = loadQueued().filterNot { it.alarmId == item.alarmId } + item
        persistLocked(next)
        next
    }

    fun popNext(): QueuedWakeOccurrence? = synchronized(lock) {
        val current = loadQueued()
        val head = current.firstOrNull() ?: return null
        persistLocked(current.drop(1))
        head
    }

    fun remove(alarmId: String): List<QueuedWakeOccurrence> = synchronized(lock) {
        val next = loadQueued().filterNot { it.alarmId == alarmId }
        persistLocked(next)
        next
    }

    fun clearAll() = synchronized(lock) {
        prefs.edit().remove("queued_occurrences_json").apply()
    }

    private fun persistLocked(items: List<QueuedWakeOccurrence>) {
        val arr = org.json.JSONArray()
        items.forEach { q ->
            arr.put(
                JSONObject().apply {
                    put("alarmId", q.alarmId)
                    put("label", q.label)
                    put("triggerEpochMs", q.triggerEpochMs)
                    put("isSnooze", q.isSnooze)
                    put("messageText", q.messageText)
                    put("messageStyle", q.messageStyle)
                }
            )
        }
        prefs.edit().putString("queued_occurrences_json", arr.toString()).apply()
    }
}

object WakeLightSensorReader {
    fun hasAmbientLightSensor(context: Context): Boolean {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return false
        return manager.getDefaultSensor(Sensor.TYPE_LIGHT) != null
    }

    fun observeLux(context: Context): Flow<Float> = callbackFlow {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (manager == null || sensor == null) {
            close()
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val lux = event?.values?.firstOrNull() ?: return
                trySend(lux)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { manager.unregisterListener(listener) }
    }
}
