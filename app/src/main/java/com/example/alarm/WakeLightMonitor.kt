package com.example.alarm

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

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

/**
 * Pure Kotlin state machine for the 10-minute ambient room-light confirmation routine.
 * - Includes hysteresis so brief shadows or sensor noise do not flicker.
 * - Resets confirmed progress to 0 and flags alarm restart if darkness persists past [gracePeriodMs].
 * - Supports explicit manual confirmation fallback when light sensor is absent/unreliable.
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
    private var darknessStartMs: Long? = null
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

    fun confirmManually(nowMs: Long): LightRoutineSnapshot {
        manuallyConfirmed = true
        lastTickMs = nowMs
        return snapshot(nowMs)
    }

    fun acknowledgeRetriggerAlert() {
        alarmRetriggeredByDarkness = false
    }

    private fun advanceTick(nowMs: Long): LightRoutineSnapshot {
        val prev = lastTickMs
        lastTickMs = nowMs
        val delta = if (prev != null && nowMs > prev) (nowMs - prev).coerceAtMost(5_000L) else 0L

        if (completed) {
            return snapshot(nowMs)
        }

        if (manuallyConfirmed) {
            confirmedElapsedMs = (confirmedElapsedMs + delta).coerceAtMost(requiredDurationMs)
            if (confirmedElapsedMs >= requiredDurationMs) {
                completed = true
            }
            return snapshot(nowMs)
        }

        if (isBrightLatched) {
            darknessStartMs = null
            alarmRetriggeredByDarkness = false
            confirmedElapsedMs = (confirmedElapsedMs + delta).coerceAtMost(requiredDurationMs)
            if (confirmedElapsedMs >= requiredDurationMs) {
                completed = true
            }
        } else {
            if (confirmedElapsedMs > 0L) {
                if (darknessStartMs == null) {
                    darknessStartMs = nowMs
                }
                val darkDuration = nowMs - (darknessStartMs ?: nowMs)
                if (darkDuration >= gracePeriodMs) {
                    confirmedElapsedMs = 0L
                    darknessStartMs = null
                    darknessResetCount++
                    alarmRetriggeredByDarkness = true
                }
            }
        }
        return snapshot(nowMs)
    }

    fun snapshot(nowMs: Long = System.currentTimeMillis()): LightRoutineSnapshot {
        val darkStart = darknessStartMs
        val inGrace = darkStart != null && confirmedElapsedMs > 0L && !completed && !manuallyConfirmed
        val graceRem = if (inGrace && darkStart != null) {
            ((gracePeriodMs - (nowMs - darkStart)).coerceAtLeast(0L) / 1000L).toInt()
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
