package com.example.alarm

import com.example.model.AppLanguage
import com.example.model.DayOfWeekKey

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
    val lightRoutineMinutes: Int = 10,
    val musicEnabled: Boolean = true,
    val musicTrack: WakeMusicTrack = WakeMusicTrack.SOFT_PIANO,
    val musicVolumePercent: Int = 28,
    val snoozeMinutes: Int = 5,
    val maxSnoozes: Int = 3,
    val primaryDeviceId: String = "",
    val customMessage: String = "",
    val favoriteMessageIds: Set<String> = emptySet(),
    val cachedAiMessages: List<String> = emptyList(),
    val rotationIndex: Int = 0,
    val nextTriggerEpochMs: Long = 0L,
    val exactScheduleUsed: Boolean = false
) {
    fun formattedTime(): String {
        val h12 = when (val h = hour % 12) {
            0 -> 12
            else -> h
        }
        val amPm = if (hour < 12) "AM" else "PM"
        return "%d:%02d %s".format(h12, minute, amPm)
    }
}
