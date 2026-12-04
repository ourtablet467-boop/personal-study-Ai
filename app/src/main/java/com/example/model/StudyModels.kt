package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.util.Calendar

enum class CompanionMood {
    IDLE,
    HAPPY,
    THINKING,
    DISAPPOINTED,
    SLEEPING,
    CELEBRATING;

    companion object {
        fun fromWire(raw: String?): CompanionMood =
            entries.firstOrNull { it.name == raw } ?: IDLE
    }
}

enum class DayOfWeekKey(val shortLabel: String, val fullLabel: String) {
    MON("Mon", "Monday"),
    TUE("Tue", "Tuesday"),
    WED("Wed", "Wednesday"),
    THU("Thu", "Thursday"),
    FRI("Fri", "Friday"),
    SAT("Sat", "Saturday"),
    SUN("Sun", "Sunday");

    companion object {
        fun today(): DayOfWeekKey = when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> MON
            Calendar.TUESDAY -> TUE
            Calendar.WEDNESDAY -> WED
            Calendar.THURSDAY -> THU
            Calendar.FRIDAY -> FRI
            Calendar.SATURDAY -> SAT
            Calendar.SUNDAY -> SUN
            else -> MON
        }

        fun fromWire(raw: String?): DayOfWeekKey =
            entries.firstOrNull { it.name == raw } ?: MON
    }
}

enum class FocusOutcome(val label: String) {
    COMPLETED("Completed"),
    INTERRUPTED("Interrupted"),
    SETBACK("Setback");

    companion object {
        fun fromWire(raw: String?): FocusOutcome =
            entries.firstOrNull { it.name == raw } ?: COMPLETED
    }
}

enum class MessageSender {
    USER,
    COMPANION;

    companion object {
        fun fromWire(raw: String?): MessageSender =
            entries.firstOrNull { it.name == raw } ?: COMPANION
    }
}

enum class MessageType {
    CHAT,
    CHECK_IN,
    MOTIVATION;

    companion object {
        fun fromWire(raw: String?): MessageType =
            entries.firstOrNull { it.name == raw } ?: CHAT
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val displayName: String = "Learner",
    val companionName: String = "Sprout",
    val dailyTargetMinutes: Long = 120L,
    val weeklyTargetHours: Long = 14L,
    val nightlyCheckInHour: Long = 20L,
    val nightlyCheckInMinute: Long = 0L,
    val focusReminderEnabled: Boolean = true,
    val appBlockHookEnabled: Boolean = false,
    val activityMonitorHookEnabled: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudySubject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val colorIndex: Long = 0L,
    val weeklyTargetHours: Double = 3.0,
    val plannedDays: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyTopic(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subjectId: String = "",
    val chapterTitle: String = "",
    val topicTitle: String = "",
    val dayOfWeek: String = DayOfWeekKey.MON.name,
    val estimatedMinutes: Long = 30L,
    val completed: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val topicTitle: String = "",
    val dateKey: String = "",
    val studiedMinutes: Long = 0L,
    val distractionMinutes: Long = 0L,
    val focusOutcome: String = FocusOutcome.COMPLETED.name,
    val reflectionNote: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CompanionMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sender: String = MessageSender.COMPANION.name,
    val message: String = "",
    val mood: String = CompanionMood.IDLE.name,
    val messageType: String = MessageType.CHAT.name,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(val text: String) : AiStreamState
    data class Success(val text: String) : AiStreamState
    data class Error(val message: String) : AiStreamState
}
