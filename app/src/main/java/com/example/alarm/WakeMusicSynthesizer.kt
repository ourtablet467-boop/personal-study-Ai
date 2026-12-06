package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.ContextCompat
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
 * Helper for Storage Access Framework (SAF) zero-permission audio URIs.
 * Never requires READ_EXTERNAL_STORAGE or READ_MEDIA_AUDIO.
 */
object WakeAudioUriHelper {
    private const val TAG = "WakeAudioUriHelper"

    fun persistReadPermission(context: Context, uri: Uri): Boolean {
        return runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
            true
        }.onFailure { err ->
            Log.w(TAG, "Persistable URI permission unavailable: ${err.message}")
        }.getOrDefault(false)
    }

    fun resolveDisplayName(context: Context, uri: Uri, fallback: String): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
        val candidate = queried ?: uri.lastPathSegment?.substringAfterLast('/')
        return candidate?.trim()?.takeIf { it.isNotBlank() }?.take(120) ?: fallback
    }

    fun isReadable(context: Context, uriString: String): Boolean {
        if (uriString.isBlank()) return false
        return runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }
}

/**
 * Audio playback engine supporting BOTH:
 * 1) Custom user-chosen device audio files via SAF URI (MediaPlayer, looping, independent volume)
 * 2) Automatic offline synthesized instrumental fallback via Android AudioTrack if URI is unset/revoked/corrupt.
 *
 * Includes audio focus handling, ACTION_AUDIO_BECOMING_NOISY protection, and strict zero-override of system volume.
 */
class WakeMusicSynthesizer(private val context: Context) {

    private companion object {
        const val TAG = "WakeMusicSynth"
        const val SAMPLE_RATE = 22050
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    private var previewStopJob: Job? = null
    @Volatile private var audioTrack: AudioTrack? = null
    @Volatile private var mediaPlayer: MediaPlayer? = null
    @Volatile private var currentVolumeScale: Float = 0.28f
    @Volatile private var audioFocusDuckScale: Float = 1.0f
    @Volatile private var noisyReceiverRegistered: Boolean = false
    private var focusRequest: Any? = null

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                Log.i(TAG, "Audio becoming noisy (headset disconnected); pausing gentle playback")
                stop()
            }
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> stop()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                audioFocusDuckScale = 0f
                applyMediaPlayerVolume()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                audioFocusDuckScale = 0.25f
                applyMediaPlayerVolume()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                audioFocusDuckScale = 1.0f
                applyMediaPlayerVolume()
            }
        }
    }

    val isPlaying: Boolean
        get() = playJob?.isActive == true || (runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false))

    fun startLoop(
        track: WakeMusicTrack,
        volumePercent: Int,
        isAlertRingMode: Boolean = false,
        customUriString: String = ""
    ) {
        stop()
        val hasCustomUri = customUriString.isNotBlank()
        if (!hasCustomUri && track == WakeMusicTrack.SILENT && !isAlertRingMode) return

        currentVolumeScale = if (isAlertRingMode) {
            (volumePercent.coerceIn(5, 80) / 100f)
        } else {
            (volumePercent.coerceIn(5, 70) / 100f)
        }
        audioFocusDuckScale = 1.0f
        requestAudioFocus(isAlertRingMode)
        registerNoisyReceiver()

        // Try custom device SAF audio URI first if configured
        if (hasCustomUri) {
            val startedUri = tryStartMediaPlayerUri(
                uriString = customUriString,
                isAlertRingMode = isAlertRingMode
            )
            if (startedUri) {
                return
            }
            Log.w(TAG, "Custom audio URI failed or revoked; falling back cleanly to synthesized audio")
        }

        val effectiveTrack = if (track == WakeMusicTrack.SILENT && isAlertRingMode) {
            WakeMusicTrack.DAWN_CHIMES
        } else if (track == WakeMusicTrack.SILENT) {
            abandonAudioFocus()
            unregisterNoisyReceiver()
            return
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

    private fun tryStartMediaPlayerUri(uriString: String, isAlertRingMode: Boolean): Boolean {
        return runCatching {
            val uri = Uri.parse(uriString)
            val attrs = AudioAttributes.Builder()
                .setUsage(if (isAlertRingMode) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(appContext, uri)
                isLooping = true
                prepare()
                val eff = (currentVolumeScale * audioFocusDuckScale).coerceIn(0f, 1f)
                setVolume(eff, eff)
                start()
            }
            mediaPlayer = mp
            true
        }.onFailure { err ->
            Log.w(TAG, "Unable to play custom audio URI: ${err.message}")
        }.getOrDefault(false)
    }

    fun playPreview(
        track: WakeMusicTrack,
        volumePercent: Int,
        customUriString: String = "",
        isAlertRingMode: Boolean = false,
        durationMs: Long = 5_000L
    ) {
        previewStopJob?.cancel()
        previewStopJob = null
        if (customUriString.isBlank() && track == WakeMusicTrack.SILENT && !isAlertRingMode) {
            stop()
            return
        }
        startLoop(
            track = track,
            volumePercent = volumePercent,
            isAlertRingMode = isAlertRingMode,
            customUriString = customUriString
        )
        previewStopJob = scope.launch {
            delay(durationMs)
            stop()
        }
    }

    fun updateVolume(volumePercent: Int) {
        currentVolumeScale = (volumePercent.coerceIn(5, 80) / 100f)
        applyMediaPlayerVolume()
    }

    private fun applyMediaPlayerVolume() {
        val eff = (currentVolumeScale * audioFocusDuckScale).coerceIn(0f, 1f)
        runCatching {
            mediaPlayer?.setVolume(eff, eff)
        }
    }

    fun stop() {
        previewStopJob?.cancel()
        previewStopJob = null
        playJob?.cancel()
        playJob = null

        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        }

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
        unregisterNoisyReceiver()
        abandonAudioFocus()
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                becomingNoisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        }
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching {
            appContext.unregisterReceiver(becomingNoisyReceiver)
        }
        noisyReceiverRegistered = false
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
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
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
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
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
 * mute/unmute, light-routine ambience transition, darkness re-trigger (pauses music, rings alarm),
 * light recovery (resumes music), and completion stay consistent.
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
        vibrationEnabled: Boolean,
        hasAlarmAudio: Boolean = true
    ): WakeAudioDirective {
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
        val play = hasAlarmAudio || musicEnabled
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
        vibrationEnabled: Boolean,
        hasAlarmAudio: Boolean = true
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
        return onAlarmTriggered(triggerEpochMs, musicEnabled, vibrationEnabled, hasAlarmAudio)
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
        vibrationEnabled: Boolean,
        hasAlarmAudio: Boolean = true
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
        val play = hasAlarmAudio || musicEnabled
        isPlaybackActive = play
        isCurrentPlaybackAlertMode = true
        isVibrationActive = vibrationEnabled
        return WakeAudioDirective(
            shouldStartPlayback = play || vibrationEnabled,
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
        val play = if (alertMode) true else musicEnabled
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
 * Coordinates alarm playback, study music playback, and gentle haptic vibration across
 * WakeAlarmActivity, WakeAlarmReceiver, and WakeRoutineForegroundService.
 * Uses distinct custom SAF URIs when configured, with automatic fallback to WakeMusicSynthesizer.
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
            vibrationEnabled = config.vibrationEnabled,
            hasAlarmAudio = true
        )
        applyDirective(context, directive, config)
    }

    fun ensureActivitySynced(context: Context, triggerEpochMs: Long, config: WakeAlarmConfig) {
        val directive = stateMachine.ensureActivitySynced(
            triggerEpochMs = triggerEpochMs,
            musicEnabled = config.musicEnabled,
            vibrationEnabled = config.vibrationEnabled,
            hasAlarmAudio = true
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
            vibrationEnabled = config.vibrationEnabled,
            hasAlarmAudio = true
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
        isAlertRingMode: Boolean = true,
        customUriString: String = ""
    ) {
        stopAudioOnly()
        val shouldPlay = if (isAlertRingMode) true else musicEnabled
        if (shouldPlay) {
            val synth = WakeMusicSynthesizer(context.applicationContext)
            activeSynth = synth
            synth.startLoop(
                track = track,
                volumePercent = volumePercent,
                isAlertRingMode = isAlertRingMode,
                customUriString = customUriString
            )
        }
        if (vibrationEnabled) {
            startGentleVibration(context.applicationContext)
        } else {
            stopVibration(context.applicationContext)
        }
    }

    fun startPreviewAudio(
        context: Context,
        track: WakeMusicTrack,
        volumePercent: Int,
        musicEnabled: Boolean,
        customUriString: String = "",
        isAlertRingMode: Boolean = false
    ) {
        stopPreviewAudio()
        if (!isAlertRingMode && (!musicEnabled || (customUriString.isBlank() && track == WakeMusicTrack.SILENT))) {
            return
        }
        val synth = WakeMusicSynthesizer(context.applicationContext)
        previewSynth = synth
        synth.startLoop(
            track = track,
            volumePercent = volumePercent,
            isAlertRingMode = isAlertRingMode,
            customUriString = customUriString
        )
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
            val isAlert = directive.isAlertRingMode
            val customUri = if (isAlert) config.alarmSoundUri else config.studyMusicUri
            val vol = if (isAlert) config.alarmVolumePercent else config.musicVolumePercent
            val track = if (isAlert) WakeMusicTrack.DAWN_CHIMES else config.musicTrack
            startAlert(
                context = context,
                track = track,
                volumePercent = vol,
                musicEnabled = config.musicEnabled,
                vibrationEnabled = directive.allowVibration,
                isAlertRingMode = isAlert,
                customUriString = customUri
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
