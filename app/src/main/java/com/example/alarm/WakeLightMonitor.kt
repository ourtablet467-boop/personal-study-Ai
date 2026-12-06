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
    val currentLux: Float = 0f,
    val thresholdLux: Float = 75f,
    val sensorAvailable: Boolean = true,
    val isLightBrightEnough: Boolean = false,
    val isInGraceWindow: Boolean = false,
    val graceRemainingSec: Int = 0,
    val confirmedElapsedMs: Long = 0L,
    val requiredDurationMs: Long = 10L * 60_000L,
    val manuallyConfirmed: Boolean = false,
    val completed: Boolean = false,
    val darknessResetCount: Int = 0,
    val alarmRetriggeredByDarkness: Boolean = false
) {
    val progressFraction: Float
        get() = if (requiredDurationMs <= 0L) 1f else {
            (confirmedElapsedMs.toFloat() / requiredDurationMs.toFloat()).coerceIn(0f, 1f)
        }

    val remainingSeconds: Int
        get() = ((requiredDurationMs - confirmedElapsedMs).coerceAtLeast(0L) / 1000L).toInt()
}

data class LightRoutinePersistedState(
    val triggerEpochMs: Long = 0L,
    val confirmedElapsedMs: Long = 0L,
    val darknessAccumMs: Long = 0L,
    val isBrightLatched: Boolean = false,
    val manuallyConfirmed: Boolean = false,
    val completed: Boolean = false,
    val darknessResetCount: Int = 0,
    val alarmRetriggeredByDarkness: Boolean = false
)

/**
 * Lifecycle-safe state machine for the ambient room-light confirmation routine.
 * - Includes hysteresis so brief shadows or sensor noise do not flicker.
 * - Tracks monitored-only deltas: unmonitored/paused intervals are NEVER counted toward completion
 *   and NEVER trigger a false darkness reset.
 * - Resets confirmed progress to 0 and flags alarm restart if darkness persists past [gracePeriodMs].
 * - Supports explicit manual confirmation fallback when light sensor is absent/unreliable (never labeled sensor-verified).
 */
class LightConfirmationTracker(
    private val thresholdLux: Float = 75f,
    requiredMinutes: Int = 10,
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

    fun onLuxSample(lux: Float, nowMs: Long): LightRoutineSnapshot {
        currentLux = lux.coerceAtLeast(0f)
        if (completed || manuallyConfirmed) {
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
        manuallyConfirmed = true
        darknessAccumMs = 0L
        alarmRetriggeredByDarkness = false
        lastTickMs = nowMs
        return snapshot()
    }

    fun acknowledgeRetriggerAlert() {
        alarmRetriggeredByDarkness = false
    }

    fun exportState(triggerEpochMs: Long = 0L): LightRoutinePersistedState = LightRoutinePersistedState(
        triggerEpochMs = triggerEpochMs,
        confirmedElapsedMs = confirmedElapsedMs,
        darknessAccumMs = darknessAccumMs,
        isBrightLatched = isBrightLatched,
        manuallyConfirmed = manuallyConfirmed,
        completed = completed,
        darknessResetCount = darknessResetCount,
        alarmRetriggeredByDarkness = alarmRetriggeredByDarkness
    )

    fun restoreState(state: LightRoutinePersistedState) {
        confirmedElapsedMs = state.confirmedElapsedMs.coerceIn(0L, requiredDurationMs)
        darknessAccumMs = state.darknessAccumMs.coerceIn(0L, gracePeriodMs)
        isBrightLatched = state.isBrightLatched
        manuallyConfirmed = state.manuallyConfirmed
        completed = state.completed || confirmedElapsedMs >= requiredDurationMs
        darknessResetCount = state.darknessResetCount.coerceAtLeast(0)
        alarmRetriggeredByDarkness = state.alarmRetriggeredByDarkness
        lastTickMs = null // never count time spent while destroyed/backgrounded
    }

    private fun advanceTick(nowMs: Long): LightRoutineSnapshot {
        val prev = lastTickMs
        lastTickMs = nowMs
        val delta = if (prev != null && nowMs > prev) (nowMs - prev).coerceAtMost(5_000L) else 0L

        if (completed) {
            return snapshot()
        }

        if (manuallyConfirmed) {
            confirmedElapsedMs = (confirmedElapsedMs + delta).coerceAtMost(requiredDurationMs)
            if (confirmedElapsedMs >= requiredDurationMs) {
                completed = true
            }
            return snapshot()
        }

        if (isBrightLatched) {
            darknessAccumMs = 0L
            alarmRetriggeredByDarkness = false
            confirmedElapsedMs = (confirmedElapsedMs + delta).coerceAtMost(requiredDurationMs)
            if (confirmedElapsedMs >= requiredDurationMs) {
                completed = true
            }
        } else {
            if (confirmedElapsedMs > 0L) {
                darknessAccumMs = (darknessAccumMs + delta).coerceAtMost(gracePeriodMs)
                if (darknessAccumMs >= gracePeriodMs) {
                    confirmedElapsedMs = 0L
                    darknessAccumMs = 0L
                    darknessResetCount++
                    alarmRetriggeredByDarkness = true
                }
            } else {
                darknessAccumMs = 0L
            }
        }
        return snapshot()
    }

    fun snapshot(): LightRoutineSnapshot {
        val inGrace = darknessAccumMs > 0L && confirmedElapsedMs > 0L && !completed && !manuallyConfirmed && !isBrightLatched
        val graceRem = if (inGrace) {
            ((gracePeriodMs - darknessAccumMs).coerceAtLeast(0L) / 1000L).toInt()
        } else {
            0
        }
        return LightRoutineSnapshot(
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
            alarmRetriggeredByDarkness = alarmRetriggeredByDarkness
        )
    }
}

class WakeLightRoutineStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("nova_wake_light_routine", Context.MODE_PRIVATE)

    fun save(state: LightRoutinePersistedState) {
        val obj = JSONObject().apply {
            put("triggerEpochMs", state.triggerEpochMs)
            put("confirmedElapsedMs", state.confirmedElapsedMs)
            put("darknessAccumMs", state.darknessAccumMs)
            put("isBrightLatched", state.isBrightLatched)
            put("manuallyConfirmed", state.manuallyConfirmed)
            put("completed", state.completed)
            put("darknessResetCount", state.darknessResetCount)
            put("alarmRetriggeredByDarkness", state.alarmRetriggeredByDarkness)
        }
        prefs.edit().putString("routine_state_json", obj.toString()).apply()
    }

    fun loadForTrigger(triggerEpochMs: Long): LightRoutinePersistedState? {
        val raw = prefs.getString("routine_state_json", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val savedTrigger = obj.optLong("triggerEpochMs", 0L)
            if (triggerEpochMs > 0L && savedTrigger != 0L && savedTrigger != triggerEpochMs) {
                return null
            }
            LightRoutinePersistedState(
                triggerEpochMs = savedTrigger,
                confirmedElapsedMs = obj.optLong("confirmedElapsedMs", 0L),
                darknessAccumMs = obj.optLong("darknessAccumMs", 0L),
                isBrightLatched = obj.optBoolean("isBrightLatched", false),
                manuallyConfirmed = obj.optBoolean("manuallyConfirmed", false),
                completed = obj.optBoolean("completed", false),
                darknessResetCount = obj.optInt("darknessResetCount", 0),
                alarmRetriggeredByDarkness = obj.optBoolean("alarmRetriggeredByDarkness", false)
            )
        }.getOrNull()
    }

    fun clear() {
        prefs.edit().remove("routine_state_json").apply()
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
