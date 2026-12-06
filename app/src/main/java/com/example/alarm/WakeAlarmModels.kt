package com.example.alarm

import com.example.model.AppLanguage
import com.example.model.DayOfWeekKey
import java.util.UUID

enum class WakeMessageStyle(val label: String, val bnLabel: String) {
    CALM("Calm", "শান্ত"),
    MOTIVATING("Motivating", "অনুপ্রেরণাদায়ক"),
    DIRECT("Direct", "সরাসরি"),
    PLAYFUL("Playful", "মজাদার"),
    FIRM("Firm Accountability", "দৃঢ় দায়বদ্ধতা");

    companion object {
        fun fromWire(raw: String?): WakeMessageStyle =
            entries.firstOrNull { it.name == raw } ?: MOTIVATING
    }
}

enum class WakeMusicTrack(val label: String, val summary: String) {
    SOFT_PIANO("Soft Morning Piano", "Warm arpeggiated low-volume piano chords"),
    WARM_PAD("Warm Study Pad", "Gentle ambient harmonic drone"),
    DAWN_CHIMES("Dawn Glass Chimes", "Soft bell harmonics for waking up"),
    SILENT("Silent (Light Routine Only)", "No background music during routine");

    companion object {
        fun fromWire(raw: String?): WakeMusicTrack =
            entries.firstOrNull { it.name == raw } ?: SOFT_PIANO
    }
}

/**
 * Explicit lifecycle state of the 25-minute NOVA Wake Protocol.
 */
enum class WakeProtocolState {
    IDLE,
    RINGING,
    WAITING_FOR_LIGHT_CONFIRMATION,
    LIGHT_ROUTINE_ACTIVE,
    LIGHT_TOO_LOW_GRACE,
    DARKNESS_REMINDER,
    EMERGENCY_OVERRIDE,
    COMPLETED;

    companion object {
        fun fromWire(raw: String?): WakeProtocolState =
            entries.firstOrNull { it.name == raw } ?: IDLE
    }
}

data class WakeAlarmMessageItem(
    val id: String,
    val style: WakeMessageStyle,
    val language: AppLanguage,
    val text: String,
    val isAiGenerated: Boolean = false,
    val isFavorite: Boolean = false
)

data class WakeAlarmConfig(
    val alarmId: String = "primary",
    val enabled: Boolean = false,
    val hour: Int = 6,
    val minute: Int = 0,
    val repeatDays: Set<DayOfWeekKey> = setOf(
        DayOfWeekKey.SUN, DayOfWeekKey.MON, DayOfWeekKey.TUE,
        DayOfWeekKey.WED, DayOfWeekKey.THU, DayOfWeekKey.SAT
    ),
    val label: String = "Morning Study Routine",
    val style: WakeMessageStyle = WakeMessageStyle.MOTIVATING,
    val language: AppLanguage = AppLanguage.EN,
    val vibrationEnabled: Boolean = true,
    val lightRoutineEnabled: Boolean = true,
    val lightThresholdLux: Float = 75f,
    val lightRoutineMinutes: Int = 25,
    val alarmSoundUri: String = "",
    val alarmSoundName: String = "Default Soft Chimes",
    val alarmVolumePercent: Int = 55,
    val musicEnabled: Boolean = true,
    val musicTrack: WakeMusicTrack = WakeMusicTrack.SOFT_PIANO,
    val studyMusicUri: String = "",
    val studyMusicName: String = "",
    val musicVolumePercent: Int = 28,
    val snoozeMinutes: Int = 5,
    val maxSnoozes: Int = 3,
    val primaryDeviceId: String = "",
    val customMessage: String = "",
    val favoriteMessageIds: Set<String> = emptySet(),
    val cachedAiMessages: List<String> = emptyList(),
    val rotationIndex: Int = 0,
    val nextTriggerEpochMs: Long = 0L,
    val exactScheduleUsed: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    fun formattedTime(): String {
        val h12 = when (val h = hour % 12) {
            0 -> 12
            else -> h
        }
        val amPm = if (hour < 12) "AM" else "PM"
        return "%d:%02d %s".format(h12, minute, amPm)
    }

    fun repeatSummary(isBangla: Boolean = language == AppLanguage.BN): String {
        return when {
            repeatDays.isEmpty() -> if (isBangla) "একবার" else "One-shot"
            repeatDays.size == 7 -> if (isBangla) "প্রতিদিন" else "Every day"
            else -> DayOfWeekKey.entries
                .filter { it in repeatDays }
                .joinToString(", ") { it.shortLabel }
        }
    }

    fun effectiveStudyAudioLabel(): String = when {
        !musicEnabled -> "Muted during routine"
        studyMusicName.isNotBlank() -> studyMusicName
        else -> musicTrack.label
    }

    companion object {
        fun createNew(
            existingCount: Int,
            language: AppLanguage = AppLanguage.EN,
            primaryDeviceId: String = ""
        ): WakeAlarmConfig {
            val now = System.currentTimeMillis()
            val id = if (existingCount == 0) {
                "primary"
            } else {
                "alarm_${UUID.randomUUID().toString().replace("-", "").take(8)}"
            }
            val defaultHour = when (existingCount % 3) {
                0 -> 6
                1 -> 15
                else -> 21
            }
            val defaultLabel = when (existingCount) {
                0 -> "Morning Study Routine"
                1 -> "Afternoon Revision Block"
                else -> "Study Alarm #${existingCount + 1}"
            }
            return WakeAlarmConfig(
                alarmId = id,
                enabled = true,
                hour = defaultHour,
                minute = 0,
                label = defaultLabel,
                language = language,
                lightRoutineMinutes = 25,
                primaryDeviceId = primaryDeviceId,
                createdAt = now,
                updatedAt = now
            )
        }
    }
}
