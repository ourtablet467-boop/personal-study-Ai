package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Offline synthesized low-volume ambient instrumental generator using Android AudioTrack.
 * Produces non-copyrighted gentle study tones/chimes with smooth fade-in, AudioManager focus handling,
 * and strict zero-override of system volume.
 */
class WakeMusicSynthesizer(private val context: Context) {

    private companion object {
        const val TAG = "WakeMusicSynth"
        const val SAMPLE_RATE = 22050
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    private var previewStopJob: Job? = null
    @Volatile private var audioTrack: AudioTrack? = null
    @Volatile private var currentVolumeScale: Float = 0.28f
    @Volatile private var audioFocusDuckScale: Float = 1.0f
    private var focusRequest: Any? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> stop()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> audioFocusDuckScale = 0f
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> audioFocusDuckScale = 0.25f
            AudioManager.AUDIOFOCUS_GAIN -> audioFocusDuckScale = 1.0f
        }
    }

    val isPlaying: Boolean
        get() = playJob?.isActive == true

    fun startLoop(track: WakeMusicTrack, volumePercent: Int, isAlertRingMode: Boolean = false) {
        stop()
        if (track == WakeMusicTrack.SILENT && !isAlertRingMode) return
        currentVolumeScale = if (isAlertRingMode) {
            (volumePercent.coerceIn(10, 70) / 100f)
        } else {
            (volumePercent.coerceIn(5, 65) / 100f)
        }
        audioFocusDuckScale = 1.0f
        requestAudioFocus(isAlertRingMode)

        val effectiveTrack = if (track == WakeMusicTrack.SILENT && isAlertRingMode) {
            WakeMusicTrack.DAWN_CHIMES
        } else {
            track
        }

        playJob = scope.launch {
            try {
                val loopSamples = buildLoopSamples(effectiveTrack, isAlertRingMode)
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                val at = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(
                                if (isAlertRingMode) AudioAttributes.USAGE_ALARM
                                else AudioAttributes.USAGE_MEDIA
                            )
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                audioTrack = at
                at.play()

                var fadeGain = 0.15f
                val chunk = ShortArray(2048)
                var offset = 0
                while (isActive) {
                    val vol = currentVolumeScale * fadeGain * audioFocusDuckScale
                    for (i in chunk.indices) {
                        val s = loopSamples[offset]
                        chunk[i] = (s * vol).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()
                        offset++
                        if (offset >= loopSamples.size) offset = 0
                    }
                    fadeGain = (fadeGain + 0.04f).coerceAtMost(1f)
                    val written = at.write(chunk, 0, chunk.size)
                    if (written < 0) break
                }
            } catch (t: Throwable) {
                Log.w(TAG, "AudioTrack playback unavailable: ${t.message}")
            }
        }
    }

    fun playPreview(track: WakeMusicTrack, volumePercent: Int) {
        previewStopJob?.cancel()
        previewStopJob = null
        if (track == WakeMusicTrack.SILENT) {
            stop()
            return
        }
        startLoop(track, volumePercent, isAlertRingMode = false)
        previewStopJob = scope.launch {
            delay(4_500L)
            stop()
        }
    }

    fun updateVolume(volumePercent: Int) {
        currentVolumeScale = (volumePercent.coerceIn(5, 70) / 100f)
    }

    fun stop() {
        previewStopJob?.cancel()
        previewStopJob = null
        playJob?.cancel()
        playJob = null
        val track = audioTrack
        audioTrack = null
        if (track != null) {
            runCatching {
                track.pause()
                track.flush()
                track.stop()
                track.release()
            }
        }
        abandonAudioFocus()
    }

    private fun buildLoopSamples(track: WakeMusicTrack, isAlertRingMode: Boolean): FloatArray {
        val durationSec = 4
        val total = SAMPLE_RATE * durationSec
        val out = FloatArray(total)

        val notes = when (track) {
            WakeMusicTrack.SOFT_PIANO -> doubleArrayOf(261.63, 329.63, 392.00, 493.88)
            WakeMusicTrack.WARM_PAD -> doubleArrayOf(220.00, 277.18, 329.63, 440.00)
            WakeMusicTrack.DAWN_CHIMES -> doubleArrayOf(392.00, 493.88, 587.33, 783.99)
            WakeMusicTrack.SILENT -> doubleArrayOf(261.63, 329.63, 392.00, 523.25)
        }

        val segment = total / notes.size
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val env: Double
            val wave: Double
            when (track) {
                WakeMusicTrack.WARM_PAD -> {
                    val f1 = notes[0]
                    val f2 = notes[1]
                    val f3 = notes[2]
                    val breathe = 0.75 + 0.25 * sin(2.0 * PI * 0.25 * t)
                    wave = (sin(2.0 * PI * f1 * t) * 0.45 +
                        sin(2.0 * PI * f2 * t) * 0.30 +
                        sin(2.0 * PI * f3 * t) * 0.25) * breathe
                    env = 0.85
                }
                else -> {
                    val noteIdx = (i / segment).coerceIn(0, notes.lastIndex)
                    val localT = (i % segment).toDouble() / SAMPLE_RATE
                    val freq = notes[noteIdx]
                    val attack = (localT / 0.04).coerceAtMost(1.0)
                    val decay = exp(-localT * if (isAlertRingMode) 1.5 else 2.2)
                    env = attack * decay
                    wave = sin(2.0 * PI * freq * localT) * 0.75 +
                        sin(2.0 * PI * (freq * 2.0) * localT) * 0.20 +
                        sin(2.0 * PI * notes[0] * t) * 0.15
                }
            }
            out[i] = (wave * env * Short.MAX_VALUE * 0.48).toFloat()
        }
        return out
    }

    @Suppress("DEPRECATION")
    private fun requestAudioFocus(isAlertRingMode: Boolean) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(if (isAlertRingMode) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            focusRequest = req
            am.requestAudioFocus(req)
        } else {
            val stream = if (isAlertRingMode) AudioManager.STREAM_ALARM else AudioManager.STREAM_MUSIC
            am.requestAudioFocus(focusChangeListener, stream, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        }
    }

    @Suppress("DEPRECATION")
    private fun abandonAudioFocus() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            (focusRequest as? AudioFocusRequest)?.let { req ->
                am.abandonAudioFocusRequest(req)
            }
        } else {
            am.abandonAudioFocus(focusChangeListener)
        }
        focusRequest = null
    }
}

enum class WakeAudioPhase {
    IDLE,
    RINGING,
    LIGHT_ROUTINE_AMBIENCE,
    DARKNESS_REMINDER,
    COMPLETED
}

data class WakeAudioDirective(
    val shouldStartPlayback: Boolean = false,
    val shouldStopAll: Boolean = false,
    val isAlertRingMode: Boolean = false,
    val allowVibration: Boolean = false,
    val phase: WakeAudioPhase = WakeAudioPhase.IDLE,
    val isMuted: Boolean = false
)

/**
 * Pure, deterministic state machine governing live wake-alarm audio phases so Activity rotation,
 * mute/unmute, light-routine ambience transition, darkness re-trigger, and completion stay consistent.
 */
class WakeAlarmAudioStateMachine {
    var activeTriggerEpochMs: Long? = null
        private set
    var currentPhase: WakeAudioPhase = WakeAudioPhase.IDLE
        private set
    var isMuted: Boolean = false
        private set
    var isPlaybackActive: Boolean = false
        private set
    var isCurrentPlaybackAlertMode: Boolean = false
        private set
    var isVibrationActive: Boolean = false
        private set

    @Synchronized
    fun onAlarmTriggered(
        triggerEpochMs: Long,
        musicEnabled: Boolean,
        vibrationEnabled: Boolean
    ): WakeAudioDirective {
        // Idempotent re-entry for same alarm trigger (e.g. Activity rotation/re-launch): never reset mute or restart audio
        if (triggerEpochMs > 0L && activeTriggerEpochMs == triggerEpochMs && currentPhase != WakeAudioPhase.IDLE) {
            return WakeAudioDirective(
                shouldStartPlayback = false,
                shouldStopAll = false,
                isAlertRingMode = currentPhase == WakeAudioPhase.RINGING || currentPhase == WakeAudioPhase.DARKNESS_REMINDER,
                allowVibration = !isMuted && vibrationEnabled && (currentPhase == WakeAudioPhase.RINGING || currentPhase == WakeAudioPhase.DARKNESS_REMINDER),
                phase = currentPhase,
                isMuted = isMuted
            )
        }

        activeTriggerEpochMs = triggerEpochMs
        currentPhase = WakeAudioPhase.RINGING
        isMuted = false
        val play = musicEnabled
        val vib = vibrationEnabled
        isPlaybackActive = play
        isCurrentPlaybackAlertMode = true
        isVibrationActive = vib
        return WakeAudioDirective(
            shouldStartPlayback = play || vib,
            shouldStopAll = false,
            isAlertRingMode = true,
            allowVibration = vib,
            phase = currentPhase,
            isMuted = false
        )
    }

    @Synchronized
    fun ensureActivitySynced(
        triggerEpochMs: Long,
        musicEnabled: Boolean,
        vibrationEnabled: Boolean
    ): WakeAudioDirective {
        if (triggerEpochMs > 0L && activeTriggerEpochMs == triggerEpochMs && currentPhase != WakeAudioPhase.IDLE) {
            return WakeAudioDirective(
                shouldStartPlayback = false,
                shouldStopAll = false,
                isAlertRingMode = currentPhase == WakeAudioPhase.RINGING || currentPhase == WakeAudioPhase.DARKNESS_REMINDER,
                allowVibration = isVibrationActive,
                phase = currentPhase,
                isMuted = isMuted
            )
        }
        return onAlarmTriggered(triggerEpochMs, musicEnabled, vibrationEnabled)
    }

    @Synchronized
    fun onStartLightRoutine(
        triggerEpochMs: Long,
        musicEnabled: Boolean
    ): WakeAudioDirective {
        if (currentPhase == WakeAudioPhase.COMPLETED) {
            return WakeAudioDirective(phase = currentPhase, isMuted = isMuted)
        }
        if (activeTriggerEpochMs == null && triggerEpochMs > 0L) {
            activeTriggerEpochMs = triggerEpochMs
        }
        if (currentPhase == WakeAudioPhase.LIGHT_ROUTINE_AMBIENCE) {
            return WakeAudioDirective(
                shouldStartPlayback = false,
                shouldStopAll = false,
                isAlertRingMode = false,
                allowVibration = false,
                phase = currentPhase,
                isMuted = isMuted
            )
        }
        currentPhase = WakeAudioPhase.LIGHT_ROUTINE_AMBIENCE
        if (isMuted) {
            isPlaybackActive = false
            isVibrationActive = false
            return WakeAudioDirective(
                shouldStartPlayback = false,
                shouldStopAll = true,
                isAlertRingMode = false,
                allowVibration = false,
                phase = currentPhase,
                isMuted = true
            )
        }
        isPlaybackActive = musicEnabled
        isCurrentPlaybackAlertMode = false
        isVibrationActive = false
        return WakeAudioDirective(
            shouldStartPlayback = musicEnabled,
            shouldStopAll = !musicEnabled,
            isAlertRingMode = false,
            allowVibration = false,
            phase = currentPhase,
            isMuted = false
        )
    }

    @Synchronized
    fun onDarknessRetrigger(
        triggerEpochMs: Long,
        musicEnabled: Boolean,
        vibrationEnabled: Boolean
    ): WakeAudioDirective {
        if (currentPhase == WakeAudioPhase.COMPLETED || currentPhase == WakeAudioPhase.IDLE) {
            return WakeAudioDirective(phase = currentPhase, isMuted = isMuted)
        }
        if (activeTriggerEpochMs == null && triggerEpochMs > 0L) {
            activeTriggerEpochMs = triggerEpochMs
        }
        val alreadyReminder = currentPhase == WakeAudioPhase.DARKNESS_REMINDER
        currentPhase = WakeAudioPhase.DARKNESS_REMINDER
        if (isMuted || alreadyReminder) {
            return WakeAudioDirective(
                shouldStartPlayback = false,
                shouldStopAll = isMuted,
                isAlertRingMode = true,
                allowVibration = !isMuted && vibrationEnabled,
                phase = currentPhase,
                isMuted = isMuted
            )
        }
        isPlaybackActive = musicEnabled
        isCurrentPlaybackAlertMode = true
        isVibrationActive = vibrationEnabled
        return WakeAudioDirective(
            shouldStartPlayback = musicEnabled || vibrationEnabled,
            shouldStopAll = false,
            isAlertRingMode = true,
            allowVibration = vibrationEnabled,
            phase = currentPhase,
            isMuted = false
        )
    }

    @Synchronized
    fun setMuted(
        silenced: Boolean,
        musicEnabled: Boolean,
        vibrationEnabled: Boolean
    ): WakeAudioDirective {
        isMuted = silenced
        if (silenced || currentPhase == WakeAudioPhase.IDLE || currentPhase == WakeAudioPhase.COMPLETED) {
            isPlaybackActive = false
            isVibrationActive = false
            return WakeAudioDirective(
                shouldStartPlayback = false,
                shouldStopAll = true,
                isAlertRingMode = false,
                allowVibration = false,
                phase = currentPhase,
                isMuted = isMuted
            )
        }
        val alertMode = currentPhase == WakeAudioPhase.RINGING || currentPhase == WakeAudioPhase.DARKNESS_REMINDER
        val vib = alertMode && vibrationEnabled
        val play = musicEnabled
        isPlaybackActive = play
        isCurrentPlaybackAlertMode = alertMode
        isVibrationActive = vib
        return WakeAudioDirective(
            shouldStartPlayback = play || vib,
            shouldStopAll = !play && !vib,
            isAlertRingMode = alertMode,
            allowVibration = vib,
            phase = currentPhase,
            isMuted = false
        )
    }

    @Synchronized
    fun onComplete(): WakeAudioDirective {
        currentPhase = WakeAudioPhase.COMPLETED
        isMuted = false
        isPlaybackActive = false
        isCurrentPlaybackAlertMode = false
        isVibrationActive = false
        return WakeAudioDirective(
            shouldStartPlayback = false,
            shouldStopAll = true,
            phase = WakeAudioPhase.COMPLETED,
            isMuted = false
        )
    }

    @Synchronized
    fun onDismissOrSnooze(): WakeAudioDirective {
        activeTriggerEpochMs = null
        currentPhase = WakeAudioPhase.IDLE
        isMuted = false
        isPlaybackActive = false
        isCurrentPlaybackAlertMode = false
        isVibrationActive = false
        return WakeAudioDirective(
            shouldStartPlayback = false,
            shouldStopAll = true,
            phase = WakeAudioPhase.IDLE,
            isMuted = false
        )
    }
}

/**
 * Coordinates alarm playback & gentle haptic vibration across WakeAlarmActivity and
 * WakeAlarmReceiver notification actions so Dismiss/Snooze always stop audio & vibration cleanly.
 * Preview playback uses an isolated synthesizer instance so it never mutates a live alarm session.
 */
object WakeAlarmPlaybackController {

    private val stateMachine = WakeAlarmAudioStateMachine()
    @Volatile private var activeSynth: WakeMusicSynthesizer? = null
    @Volatile private var previewSynth: WakeMusicSynthesizer? = null

    val currentPhase: WakeAudioPhase
        get() = stateMachine.currentPhase

    fun isMutedForTrigger(triggerEpochMs: Long): Boolean {
        return stateMachine.activeTriggerEpochMs == triggerEpochMs && stateMachine.isMuted
    }

    fun onAlarmTriggered(context: Context, triggerEpochMs: Long, config: WakeAlarmConfig) {
        val directive = stateMachine.onAlarmTriggered(
            triggerEpochMs = triggerEpochMs,
            musicEnabled = config.musicEnabled,
            vibrationEnabled = config.vibrationEnabled
        )
        applyDirective(context, directive, config)
    }

    fun ensureActivitySynced(context: Context, triggerEpochMs: Long, config: WakeAlarmConfig) {
        val directive = stateMachine.ensureActivitySynced(
            triggerEpochMs = triggerEpochMs,
            musicEnabled = config.musicEnabled,
            vibrationEnabled = config.vibrationEnabled
        )
        applyDirective(context, directive, config)
    }

    fun transitionToLightAmbience(context: Context, triggerEpochMs: Long, config: WakeAlarmConfig) {
        val directive = stateMachine.onStartLightRoutine(
            triggerEpochMs = triggerEpochMs,
            musicEnabled = config.musicEnabled
        )
        applyDirective(context, directive, config)
    }

    fun onDarknessRetrigger(context: Context, triggerEpochMs: Long, config: WakeAlarmConfig) {
        val directive = stateMachine.onDarknessRetrigger(
            triggerEpochMs = triggerEpochMs,
            musicEnabled = config.musicEnabled,
            vibrationEnabled = config.vibrationEnabled
        )
        applyDirective(context, directive, config)
    }

    fun setMuted(context: Context, silenced: Boolean, config: WakeAlarmConfig) {
        val directive = stateMachine.setMuted(
            silenced = silenced,
            musicEnabled = config.musicEnabled,
            vibrationEnabled = config.vibrationEnabled
        )
        applyDirective(context, directive, config)
    }

    fun completeRoutine(context: Context) {
        stateMachine.onComplete()
        stopAudioOnly()
        stopVibration(context.applicationContext)
    }

    fun startAlert(
        context: Context,
        track: WakeMusicTrack,
        volumePercent: Int,
        musicEnabled: Boolean,
        vibrationEnabled: Boolean,
        isAlertRingMode: Boolean = true
    ) {
        stopAudioOnly()
        if (musicEnabled) {
            val synth = WakeMusicSynthesizer(context.applicationContext)
            activeSynth = synth
            synth.startLoop(track, volumePercent, isAlertRingMode = isAlertRingMode)
        }
        if (vibrationEnabled) {
            startGentleVibration(context.applicationContext)
        } else {
            stopVibration(context.applicationContext)
        }
    }

    fun startPreviewAudio(context: Context, track: WakeMusicTrack, volumePercent: Int, musicEnabled: Boolean) {
        stopPreviewAudio()
        if (!musicEnabled || track == WakeMusicTrack.SILENT) return
        val synth = WakeMusicSynthesizer(context.applicationContext)
        previewSynth = synth
        synth.startLoop(track, volumePercent, isAlertRingMode = false)
    }

    fun stopPreviewAudio() {
        previewSynth?.stop()
        previewSynth = null
    }

    private fun applyDirective(context: Context, directive: WakeAudioDirective, config: WakeAlarmConfig) {
        if (directive.shouldStopAll) {
            stopAudioOnly()
            stopVibration(context.applicationContext)
            return
        }
        if (directive.shouldStartPlayback) {
            startAlert(
                context = context,
                track = config.musicTrack,
                volumePercent = config.musicVolumePercent,
                musicEnabled = config.musicEnabled,
                vibrationEnabled = directive.allowVibration,
                isAlertRingMode = directive.isAlertRingMode
            )
        } else if (!directive.allowVibration && directive.phase == WakeAudioPhase.LIGHT_ROUTINE_AMBIENCE) {
            stopVibration(context.applicationContext)
        }
    }

    fun updateVolume(volumePercent: Int) {
        activeSynth?.updateVolume(volumePercent)
    }

    fun stopAudioOnly() {
        activeSynth?.stop()
        activeSynth = null
    }

    fun stopAll(context: Context) {
        stateMachine.onDismissOrSnooze()
        stopAudioOnly()
        stopVibration(context.applicationContext)
    }

    @Suppress("DEPRECATION")
    private fun startGentleVibration(context: Context) {
        runCatching {
            val vibrator = obtainVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            val pattern = longArrayOf(0L, 450L, 850L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amps = intArrayOf(0, 120, 0)
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(pattern, amps, 0)
                } else {
                    VibrationEffect.createWaveform(pattern, 0)
                }
                vibrator.vibrate(effect)
            } else {
                vibrator.vibrate(pattern, 0)
            }
        }
    }

    @Suppress("DEPRECATION")
    fun stopVibration(context: Context) {
        runCatching {
            obtainVibrator(context)?.cancel()
        }
    }

    @Suppress("DEPRECATION")
    private fun obtainVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
