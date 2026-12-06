package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class RivalDifficulty(
    val label: String,
    val defaultMinMinutes: Int,
    val defaultMaxMinutes: Int,
    val defaultWeeklyHours: Int,
    val defaultConsistency: Int
) {
    EASY("Easy", 90, 165, 10, 62),
    MODERATE("Moderate", 150, 240, 18, 76),
    COMPETITIVE("Competitive", 220, 330, 28, 84),
    VERY_COMPETITIVE("Very Competitive", 290, 440, 38, 90);

    companion object {
        fun fromWire(raw: String?): RivalDifficulty =
            entries.firstOrNull { it.name == raw } ?: MODERATE
    }
}

enum class PseudoRivalPreset(
    val label: String,
    val summary: String,
    val preferredWindow: RivalStudyWindow,
    val sessionMin: Int,
    val sessionMax: Int,
    val breakMin: Int,
    val defaultDifficulty: RivalDifficulty
) {
    THE_CONSISTENT_ONE(
        label = "The Consistent One",
        summary = "Steady daily blocks, rarely misses planned days.",
        preferredWindow = RivalStudyWindow.MORNING,
        sessionMin = 40,
        sessionMax = 55,
        breakMin = 10,
        defaultDifficulty = RivalDifficulty.COMPETITIVE
    ),
    THE_DEEP_WORKER(
        label = "The Deep Worker",
        summary = "Longer uninterrupted concept & problem-solving sprints.",
        preferredWindow = RivalStudyWindow.AFTERNOON,
        sessionMin = 60,
        sessionMax = 90,
        breakMin = 15,
        defaultDifficulty = RivalDifficulty.COMPETITIVE
    ),
    THE_SCIENCE_SPECIALIST(
        label = "The Science Specialist",
        summary = "Focused on Physics, Chemistry, Math & Biology mastery.",
        preferredWindow = RivalStudyWindow.EVENING,
        sessionMin = 45,
        sessionMax = 75,
        breakMin = 12,
        defaultDifficulty = RivalDifficulty.VERY_COMPETITIVE
    ),
    THE_BALANCED_SCHOLAR(
        label = "The Balanced Scholar",
        summary = "Healthy rotation of subjects with guaranteed weekly rest.",
        preferredWindow = RivalStudyWindow.MIXED,
        sessionMin = 35,
        sessionMax = 50,
        breakMin = 10,
        defaultDifficulty = RivalDifficulty.MODERATE
    ),
    THE_UNPREDICTABLE_COMPETITOR(
        label = "The Unpredictable Competitor",
        summary = "Alternates high-energy bursts with lighter rest days.",
        preferredWindow = RivalStudyWindow.LATE_NIGHT,
        sessionMin = 30,
        sessionMax = 80,
        breakMin = 12,
        defaultDifficulty = RivalDifficulty.MODERATE
    );

    companion object {
        fun fromWire(raw: String?): PseudoRivalPreset =
            entries.firstOrNull { it.name == raw } ?: THE_BALANCED_SCHOLAR
    }
}

enum class RivalStudyWindow(val label: String, val startHour: Int, val endHour: Int) {
    MORNING("Early Morning (06:30–12:30)", 6, 12),
    AFTERNOON("Afternoon (13:00–18:30)", 13, 18),
    EVENING("Evening (17:00–22:30)", 17, 22),
    LATE_NIGHT("Night Desk (19:30–23:30)", 19, 23),
    MIXED("Split Day (Morning + Evening)", 8, 22);

    companion object {
        fun fromWire(raw: String?): RivalStudyWindow =
            entries.firstOrNull { it.name == raw } ?: MIXED
    }
}

enum class RivalAvatarStyle(val label: String) {
    CYBER_OWL("Cyber Owl"),
    EMERALD_SCHOLAR("Emerald Scholar"),
    SKY_NAVIGATOR("Sky Navigator"),
    AMBER_LANTERN("Amber Lantern"),
    VIOLET_COSMOS("Violet Cosmos"),
    CORAL_SPRINTER("Coral Sprinter");

    companion object {
        fun fromWire(raw: String?): RivalAvatarStyle =
            entries.firstOrNull { it.name == raw } ?: EMERALD_SCHOLAR
    }
}

enum class PseudoRivalStatus(val label: String) {
    STUDYING("Studying"),
    ON_BREAK("On Break"),
    SESSION_COMPLETED("Session Done"),
    RESTING("Resting"),
    INACTIVE("Paused / Off")
}

@Keep
@IgnoreExtraProperties
data class PseudoRivalProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val nickname: String = "",
    val avatarStyle: String = RivalAvatarStyle.EMERALD_SCHOLAR.name,
    val colorThemeIndex: Long = 0L,
    val bio: String = "",
    val academicLevel: String = "HSC",
    val examYear: Long = 2027L,
    val academicGroup: String = "Science",
    val subjectsCsv: String = "Physics, Chemistry, Higher Math, Biology",
    val strongSubjectsCsv: String = "Physics",
    val weakSubjectsCsv: String = "Organic Chemistry",
    val goalNote: String = "",
    val preset: String = PseudoRivalPreset.THE_BALANCED_SCHOLAR.name,
    val difficulty: String = RivalDifficulty.MODERATE.name,
    val dailyTargetMinMin: Long = 150L,
    val dailyTargetMaxMin: Long = 240L,
    val weeklyTargetHours: Long = 18L,
    val preferredStudyWindow: String = RivalStudyWindow.MIXED.name,
    val sessionMinMinutes: Long = 35L,
    val sessionMaxMinutes: Long = 55L,
    val breakMinutes: Long = 10L,
    val dailySessionsMin: Long = 3L,
    val dailySessionsMax: Long = 5L,
    val restDayKey: String = DayOfWeekKey.FRI.name,
    val consistencyPercent: Long = 76L,
    val variabilityPercent: Long = 20L,
    val paused: Boolean = false,
    val archived: Boolean = false,
    val historyResetEpochMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun subjectList(): List<String> =
        subjectsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty {
            listOf("Physics", "Chemistry", "Higher Math")
        }
}

data class PseudoRivalLiveState(
    val rival: PseudoRivalProfile,
    val status: PseudoRivalStatus,
    val currentSubject: String,
    val currentBlockElapsedMin: Int,
    val currentBlockTargetMin: Int,
    val todayStudiedMinutes: Int,
    val weekStudiedMinutes: Int,
    val overallStudiedMinutes: Int,
    val todaySessionsCompleted: Int,
    val streakDays: Int,
    val scorePoints: Int,
    val subjectMinutes: Map<String, Int>
)

data class ReadingRoomParticipant(
    val id: String,
    val displayName: String,
    val nickname: String,
    val isCurrentUser: Boolean,
    val isPseudoRival: Boolean,
    val status: PseudoRivalStatus,
    val activeSubject: String,
    val sessionElapsedMin: Int,
    val sessionTargetMin: Int,
    val periodStudiedMinutes: Int,
    val streakDays: Int,
    val scorePoints: Int,
    val colorThemeIndex: Int,
    val avatarStyle: RivalAvatarStyle,
    val goalNote: String,
    val rank: Int = 0
)

enum class ReadingRoomFilter(val label: String) {
    TODAY("Today"),
    THIS_WEEK("This Week"),
    OVERALL("Overall"),
    BY_SUBJECT("Subject-wise")
}
