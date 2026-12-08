package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class TransportMode(val label: String) {
    DIRECT_LAN("Direct LAN"),
    DIRECT_REMOTE_PEER("Direct Remote Peer"),
    SECURE_RELAY("Secure Relay"),
    RECONNECTING("Reconnecting"),
    OFFLINE("Offline");

    companion object {
        fun fromWire(raw: String?): TransportMode =
            entries.firstOrNull { it.name == raw } ?: OFFLINE
    }
}

enum class PairingStatus {
    PENDING,
    CLAIMED,
    APPROVED,
    CONSUMED,
    EXPIRED,
    REJECTED;

    companion object {
        fun fromWire(raw: String?): PairingStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class OwnerVault(
    @DocumentId val id: String = "",
    val vaultId: String = "",
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val displayName: String = "",
    val activeFocusOwnerDeviceId: String = "",
    val wakeAlarmPrimaryDeviceId: String = "",
    val schemaVersion: Long = 3L,
    val migratedFromUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TrustedDevice(
    @DocumentId val id: String = "",
    val vaultId: String = "",
    val deviceId: String = "",
    val physicalDeviceKey: String = "",
    val platform: String = DevicePlatform.ANDROID.name,
    val deviceName: String = "",
    val publicKeyBase64: String = "",
    val keyFingerprint: String = "",
    val pairingMethod: String = "BOOTSTRAP",
    val revokedAt: Long = 0L,
    val lastSeenAt: Long = 0L,
    val transportCapableLan: Boolean = false,
    val lanHost: String = "",
    val lanPort: Int = 0,
    val approvedByDeviceId: String = "",
    val appVersion: String = "4.5.0",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun isRevoked(): Boolean = revokedAt > 0L
}

@Keep
@IgnoreExtraProperties
data class PairingInvite(
    @DocumentId val id: String = "",
    val vaultId: String = "",
    val inviteCode: String = "",
    val creatorDeviceId: String = "",
    val creatorDeviceName: String = "",
    val creatorPublicKeyBase64: String = "",
    val challengeNonce: String = "",
    val status: String = PairingStatus.PENDING.name,
    val expiresAtMs: Long = 0L,
    val claimedByDeviceId: String = "",
    val claimedByDeviceName: String = "",
    val claimedByPlatform: String = "",
    val claimedPublicKeyBase64: String = "",
    val claimedSignatureBase64: String = "",
    val lanEndpoint: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtMs > 0L && nowMs > expiresAtMs
}

@Keep
@IgnoreExtraProperties
data class SecurityAuditEvent(
    @DocumentId val id: String = "",
    val vaultId: String = "",
    val actorDeviceId: String = "",
    val targetDeviceId: String = "",
    val eventType: String = "",
    val summary: String = "",
    val occurredAtMs: Long = 0L,
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TodoItem(
    @DocumentId val id: String = "",
    val vaultId: String = "",
    val userId: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val title: String = "",
    val notes: String = "",
    val dueDateKey: String = "",
    val completed: Boolean = false,
    val completedAtMs: Long = 0L,
    val priority: Int = 1,
    val sortOrder: Int = 0,
    val updatedByDeviceId: String = "",
    val updatedAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CalendarStudyEvent(
    @DocumentId val id: String = "",
    val vaultId: String = "",
    val userId: String = "",
    val title: String = "",
    val subjectId: String = "",
    val dateKey: String = "",
    val startTimeMinutes: Int = 540,
    val durationMinutes: Int = 60,
    val eventType: String = "STUDY_BLOCK", // STUDY_BLOCK, EXAM, DEADLINE, REMINDER
    val completed: Boolean = false,
    val updatedByDeviceId: String = "",
    val updatedAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DDayCountdown(
    @DocumentId val id: String = "",
    val vaultId: String = "",
    val userId: String = "",
    val title: String = "",
    val targetDateKey: String = "",
    val isPrimary: Boolean = false,
    val colorIndex: Int = 2,
    val updatedAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyBookRecord(
    @DocumentId val id: String = "",
    val vaultId: String = "",
    val userId: String = "",
    val title: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val totalPages: Int = 100,
    val currentPage: Int = 0,
    val updatedAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyChallengeItem(
    @DocumentId val id: String = "",
    val vaultId: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = "STUDY_PLAN", // WAKE_UP, SIT_DOWN, BEDTIME, CAM_STUDY, WITH_FRIENDS, STUDY_PLAN
    val description: String = "",
    val targetValue: Int = 7,
    val currentProgress: Int = 0,
    val unitLabel: String = "days",
    val isOfficial: Boolean = true,
    val joined: Boolean = false,
    val updatedAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
data class FocusWhitelistSettings(
    val allowedPackages: Set<String> = emptySet(),
    val showReturnButton: Boolean = true,
    val strictWhitelistMode: Boolean = false,
    val cameraStudyEnabled: Boolean = false
)

enum class AiProviderKind(val label: String, val defaultEndpoint: String, val defaultModel: String) {
    GEMINI("Google Gemini API", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash"),
    OPENAI_COMPATIBLE("OpenAI-Compatible API", "https://api.openai.com/v1", "gpt-4o-mini"),
    GROQ_COMPATIBLE("Groq / OpenAI-Compat", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-2.0-flash-exp:free");

    companion object {
        fun fromWire(raw: String?): AiProviderKind =
            entries.firstOrNull { it.name == raw } ?: GEMINI
    }
}

enum class AiTaskType(val wireName: String, val displayName: String) {
    CHAT("chat", "Study Chat"),
    NUDGE("nudge", "Focus Nudge"),
    WEEKLY_ANALYSIS("weekly_analysis", "Weekly Analysis"),
    WAKE_MSG("wake_msg", "Wake Motivation");

    companion object {
        fun fromWire(raw: String?): AiTaskType =
            entries.firstOrNull { it.wireName == raw || it.name == raw } ?: CHAT
    }
}

/**
 * Metadata-only slot descriptor persisted in local DataStore/UI state.
 * The raw secret API key is NEVER stored inside this object or Firestore —
 * it is encrypted separately inside Android Keystore / Windows DPAPI by [slotId].
 */
data class AiProviderSlotMeta(
    val slotId: String,
    val slotIndex: Int,
    val label: String,
    val providerKind: AiProviderKind = AiProviderKind.GEMINI,
    val modelName: String = providerKind.defaultModel,
    val baseUrl: String = providerKind.defaultEndpoint,
    val enabled: Boolean = true,
    val priorityOrder: Int = slotIndex,
    val assignedTasks: Set<AiTaskType> = AiTaskType.entries.toSet(),
    val hasStoredKey: Boolean = false,
    val maskedKeyPreview: String = "",
    val projectGroupTag: String = "",
    val cooldownUntilMs: Long = 0L,
    val lastError: String = "",
    val successCount: Long = 0L,
    val failureCount: Long = 0L
) {
    fun isInCooldown(nowMs: Long = System.currentTimeMillis()): Boolean =
        cooldownUntilMs > nowMs
}
