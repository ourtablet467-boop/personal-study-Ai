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
    FOCUSED,
    DISAPPOINTED,
    SLEEPING,
    CELEBRATING,
    WORRIED,
    MOTIVATING;

    companion object {
        fun fromWire(raw: String?): CompanionMood =
            entries.firstOrNull { it.name == raw } ?: IDLE
    }
}

enum class PersonalityIntensity(val label: String, val description: String) {
    GENTLE("Gentle", "Warm, patient, and encouraging reminders."),
    PLAYFUL("Playful", "Witty accountability with light, humorous roasting."),
    STRICT("Strict", "Direct, no-excuses academic discipline.")
    ;

    companion object {
        fun fromWire(raw: String?): PersonalityIntensity =
            entries.firstOrNull { it.name == raw } ?: PLAYFUL
    }
}

enum class NotificationIntensity(val label: String) {
    LIGHT("Light (essential only)"),
    BALANCED("Balanced"),
    FIRM("Firm accountability");

    companion object {
        fun fromWire(raw: String?): NotificationIntensity =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

enum class FocusSessionStatus {
    ACTIVE,
    PAUSED,
    COMPLETED,
    INTERRUPTED,
    CANCELLED;

    companion object {
        fun fromWire(raw: String?): FocusSessionStatus =
            entries.firstOrNull { it.name == raw } ?: COMPLETED
    }
}

enum class ActivityEventSource(val label: String) {
    FOCUS_TIMER("Focus Timer"),
    MANUAL("Manual"),
    ANDROID_USAGE("Android Usage"),
    WINDOWS_AGENT("Windows Agent"),
    BROWSER_EXTENSION("Browser Extension"),
    NOVA_DESK("NOVA Desk");

    companion object {
        fun fromWire(raw: String?): ActivityEventSource =
            entries.firstOrNull { it.name == raw } ?: FOCUS_TIMER
    }
}

enum class ActivityCategory(val label: String) {
    STUDY("Study"),
    PRODUCTIVE("Productive"),
    NEUTRAL("Neutral"),
    DISTRACTION("Distraction"),
    BLOCKED("Blocked");

    companion object {
        fun fromWire(raw: String?): ActivityCategory =
            entries.firstOrNull { it.name == raw } ?: NEUTRAL
    }
}

enum class DevicePlatform(val displayName: String) {
    ANDROID("Android Mobile/Tablet"),
    WINDOWS("Windows Companion"),
    BROWSER("Chrome Extension"),
    WEB_DESK("NOVA Desk Web");

    companion object {
        fun fromWire(raw: String?): DevicePlatform =
            entries.firstOrNull { it.name == raw } ?: ANDROID
    }
}

enum class DevicePermissionStatus {
    GRANTED,
    UNAVAILABLE,
    DENIED;

    companion object {
        fun fromWire(raw: String?): DevicePermissionStatus =
            entries.firstOrNull { it.name == raw } ?: UNAVAILABLE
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
    MOTIVATION,
    INTERVENTION,
    WEEKLY_ANALYSIS;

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
    val companionName: String = "NOVA",
    val dailyTargetMinutes: Long = 120L,
    val weeklyTargetHours: Long = 14L,
    val nightlyCheckInHour: Long = 20L,
    val nightlyCheckInMinute: Long = 0L,
    val focusReminderEnabled: Boolean = true,
    val appBlockHookEnabled: Boolean = false,
    val activityMonitorHookEnabled: Boolean = false,
    val personalityIntensity: String = PersonalityIntensity.PLAYFUL.name,
    val notificationIntensity: String = NotificationIntensity.BALANCED.name,
    val morningReminderHour: Long = 8L,
    val quietHoursStartHour: Long = 22L,
    val quietHoursEndHour: Long = 7L,
    val weeklyReportEnabled: Boolean = true,
    val distractionAlertsEnabled: Boolean = true,
    val reducedMotionEnabled: Boolean = false,
    val aiDailyCallLimit: Long = 20L,
    val country: String = "Bangladesh",
    val educationBoard: String = "Dhaka",
    val collegeName: String = "",
    val academicLevel: String = "HSC",
    val academicGroup: String = "Science",
    val examYear: Long = 2027L,
    val mainAcademicTarget: String = "",
    val admissionGoal: String = "",
    val collegeScheduleSummary: String = "",
    val preferredLanguage: String = "EN",
    val accountabilityMode: String = "STRICT",
    val onboardingCompleted: Boolean = false,
    val novaSoundEnabled: Boolean = true,
    val xpPoints: Long = 0L,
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
    val durationSeconds: Long = 0L,
    val source: String = ActivityEventSource.FOCUS_TIMER.name,
    val status: String = FocusSessionStatus.COMPLETED.name,
    val sessionId: String = "",
    val deviceId: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun effectiveStudySeconds(): Long =
        if (durationSeconds > 0L) durationSeconds else studiedMinutes * 60L
}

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

@Keep
@IgnoreExtraProperties
data class DeviceRegistration(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val platform: String = DevicePlatform.ANDROID.name,
    val deviceName: String = "Android Tablet",
    val monitoringEnabled: Boolean = false,
    val shieldEnabled: Boolean = false,
    val monitoringPaused: Boolean = false,
    val permissionStatus: String = DevicePermissionStatus.GRANTED.name,
    val appVersion: String = "1.0.0",
    val deviceSchemaVersion: Long = 2L,
    val lastSeenAt: Long = 0L,
    val revokedAt: Long = 0L,
    val lastSyncAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun isRevoked(): Boolean = revokedAt > 0L
}

@Keep
@IgnoreExtraProperties
data class ActivityEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val platform: String = DevicePlatform.ANDROID.name,
    val applicationIdentifier: String = "",
    val domain: String = "",
    val activityCategory: String = ActivityCategory.NEUTRAL.name,
    val dateKey: String = "",
    val startedAt: Long = 0L,
    val endedAt: Long = 0L,
    val durationSeconds: Long = 0L,
    val eventSource: String = ActivityEventSource.ANDROID_USAGE.name,
    val sessionId: String = "",
    val syncTimestamp: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppClassificationRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val packageOrDomain: String = "",
    val displayLabel: String = "",
    val platform: String = DevicePlatform.ANDROID.name,
    val category: String = ActivityCategory.NEUTRAL.name,
    val shieldBlocked: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActiveFocusSessionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val topicTitle: String = "",
    val targetMinutes: Long = 25L,
    val status: String = FocusSessionStatus.ACTIVE.name,
    val source: String = ActivityEventSource.FOCUS_TIMER.name,
    val accumulatedSeconds: Long = 0L,
    val distractionMinutes: Long = 0L,
    val startedEpochMs: Long = 0L,
    val deviceId: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FocusSessionLease(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val topicTitle: String = "",
    val targetMinutes: Long = 25L,
    val status: String = FocusSessionStatus.ACTIVE.name,
    val source: String = ActivityEventSource.FOCUS_TIMER.name,
    val accumulatedSeconds: Long = 0L,
    val distractionMinutes: Long = 0L,
    val startedEpochMs: Long = 0L,
    val ownerDeviceId: String = "",
    val ownerPlatform: String = DevicePlatform.ANDROID.name,
    val ownerDeviceName: String = "",
    val lastHeartbeatAt: Long = 0L,
    val leaseExpiresAt: Long = 0L,
    val transferVersion: Long = 1L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun isTerminal(): Boolean = when (FocusSessionStatus.fromWire(status)) {
        FocusSessionStatus.COMPLETED,
        FocusSessionStatus.INTERRUPTED,
        FocusSessionStatus.CANCELLED -> true
        else -> false
    }

    fun isExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        leaseExpiresAt <= 0L || leaseExpiresAt <= nowEpochMs

    fun isHeldByOtherDevice(localDeviceId: String, nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        sessionId.isNotBlank() &&
            !isTerminal() &&
            !isExpired(nowEpochMs) &&
            ownerDeviceId.isNotBlank() &&
            ownerDeviceId != localDeviceId

    fun computeLiveElapsedSeconds(nowEpochMs: Long = System.currentTimeMillis()): Long {
        if (FocusSessionStatus.fromWire(status) != FocusSessionStatus.ACTIVE) {
            return accumulatedSeconds.coerceAtLeast(0L)
        }
        val anchor = if (lastHeartbeatAt > 0L) lastHeartbeatAt else startedEpochMs
        val deltaSec = if (anchor > 0L && nowEpochMs > anchor) ((nowEpochMs - anchor) / 1000L) else 0L
        return (accumulatedSeconds + deltaSec).coerceIn(0L, 43200L)
    }
}

sealed interface FocusLeaseOutcome {
    data class Acquired(val lease: FocusSessionLease) : FocusLeaseOutcome
    data class Conflict(val activeLease: FocusSessionLease) : FocusLeaseOutcome
    data class OfflineLocalOnly(val reason: String) : FocusLeaseOutcome
    data class Error(val message: String) : FocusLeaseOutcome
}

@Keep
@IgnoreExtraProperties
data class DailySummaryRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val verifiedFocusSeconds: Long = 0L,
    val manualStudySeconds: Long = 0L,
    val deviceActivityStudySeconds: Long = 0L,
    val distractionSeconds: Long = 0L,
    val completedTopics: Long = 0L,
    val targetMinutes: Long = 120L,
    val targetMet: Boolean = false,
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
