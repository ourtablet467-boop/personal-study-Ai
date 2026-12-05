package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class SyncStatus(val label: String) {
    SYNCED("Synced"),
    PENDING_SYNC("Pending sync"),
    LOCAL_ONLY("Local cache"),
    SYNC_FAILED("Sync failed");

    companion object {
        fun fromWire(raw: String?): SyncStatus {
            val normalized = raw?.trim()
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) } ?: LOCAL_ONLY
        }
    }
}

enum class AppLanguage(val code: String, val displayLabel: String) {
    EN("EN", "English"),
    BN("BN", "বাংলা");

    companion object {
        fun fromWire(raw: String?): AppLanguage {
            val normalized = raw?.trim()
            return entries.firstOrNull {
                it.code.equals(normalized, ignoreCase = true) ||
                    it.name.equals(normalized, ignoreCase = true)
            } ?: EN
        }
    }
}

enum class AccountabilityMode(val label: String, val bnLabel: String, val description: String) {
    BALANCED("Balanced", "ভারসাম্যপূর্ণ", "Supportive pacing with realistic nudges."),
    STRICT("Strict", "কঠোর", "Firm daily discipline and honest callouts."),
    VERY_STRICT("Very Strict", "অতি কঠোর", "Zero-excuses HSC 2027 sprint accountability.");

    companion object {
        fun fromWire(raw: String?): AccountabilityMode {
            val normalized = raw?.trim()
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) } ?: STRICT
        }
    }
}

enum class MemoryCategory(val label: String, val bnLabel: String) {
    ACADEMIC("Academic", "একাডেমিক"),
    SCHEDULE("Schedule", "সময়সূচি"),
    GOAL("Goal", "লক্ষ্য"),
    PREFERENCE("Preference", "পছন্দ"),
    BEHAVIOR("Behavior", "অভ্যাস");

    companion object {
        fun fromWire(raw: String?): MemoryCategory {
            val normalized = raw?.trim()
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) } ?: ACADEMIC
        }
    }
}

enum class MemorySource(val label: String) {
    USER("User"),
    AI_INFERRED("AI Inferred"),
    DOCUMENT("Document"),
    SYSTEM("System");

    companion object {
        fun fromWire(raw: String?): MemorySource {
            val normalized = raw?.trim()
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) } ?: USER
        }
    }
}

@Keep
@IgnoreExtraProperties
data class PersonalMemory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = MemoryCategory.ACADEMIC.name,
    val title: String = "",
    val content: String = "",
    val source: String = MemorySource.USER.name,
    val confirmedByUser: Boolean = true,
    val active: Boolean = true,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AcademicRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val examTitle: String = "",
    val subjectName: String = "",
    val examDateKey: String = "",
    val marks: Double = 0.0,
    val maxMarks: Double = 100.0,
    val grade: String = "",
    val topicNotes: String = "",
    val source: String = MemorySource.USER.name,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

enum class LeaderboardTier(
    val title: String,
    val minXp: Int,
    val badgeTag: String
) {
    IRON("Iron", 0, "Tier 1"),
    BRONZE("Bronze", 250, "Tier 2"),
    SILVER("Silver", 750, "Tier 3"),
    GOLD("Gold", 1500, "Tier 4"),
    DIAMOND("Diamond", 3000, "Tier 5"),
    PLATINUM("Platinum", 5500, "Tier 6"),
    INFINITY("Infinity", 9000, "Tier 7");

    companion object {
        fun forXp(xp: Int): LeaderboardTier =
            entries.lastOrNull { xp >= it.minXp } ?: IRON
    }
}

data class OnboardingSubmission(
    val displayName: String,
    val educationBoard: String,
    val collegeName: String,
    val examYear: Int,
    val mainAcademicTarget: String,
    val admissionGoal: String,
    val collegeScheduleSummary: String,
    val dailyTargetMinutes: Int,
    val weeklyTargetHours: Int,
    val preferredLanguage: AppLanguage,
    val accountabilityMode: AccountabilityMode,
    val focusSubjectHints: List<String> = emptyList()
)

object AcademicValidation {
    private val DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun normalizeMemoryKey(category: String, title: String): String {
        val cleanCat = MemoryCategory.fromWire(category).name.lowercase()
        val slug = title.trim().lowercase()
            .replace(Regex("[^a-z0-9\\u0980-\\u09FF]+"), "_")
            .trim('_')
            .take(80)
            .ifBlank { "item" }
        return "${cleanCat}_${slug}".take(110)
    }

    fun resolveConfirmedFlag(
        source: MemorySource,
        requestedConfirmed: Boolean
    ): Boolean {
        return when (source) {
            MemorySource.USER -> true
            MemorySource.SYSTEM -> requestedConfirmed
            MemorySource.AI_INFERRED, MemorySource.DOCUMENT -> false
        }
    }

    fun validateAcademicRecord(
        examTitle: String,
        subjectName: String,
        examDateKey: String,
        marks: Double,
        maxMarks: Double
    ): String? {
        if (examTitle.trim().isEmpty()) return "Exam title is required."
        if (subjectName.trim().isEmpty()) return "Subject name is required."
        if (!DATE_REGEX.matches(examDateKey.trim())) return "Use YYYY-MM-DD date format."
        if (maxMarks <= 0.0 || maxMarks > 10000.0) return "Max marks must be greater than 0."
        if (marks < 0.0 || marks > maxMarks) return "Marks must be between 0 and $maxMarks."
        return null
    }

    fun computeGradeLabel(marks: Double, maxMarks: Double): String {
        if (maxMarks <= 0.0) return "N/A"
        val pct = (marks / maxMarks) * 100.0
        return when {
            pct >= 80.0 -> "A+"
            pct >= 70.0 -> "A"
            pct >= 60.0 -> "A-"
            pct >= 50.0 -> "B"
            pct >= 40.0 -> "C"
            pct >= 33.0 -> "D"
            else -> "F"
        }
    }

    fun computeProfileCompleteness(
        profile: UserProfile,
        memories: List<PersonalMemory>,
        records: List<AcademicRecord>,
        subjects: List<StudySubject>
    ): Int {
        var score = 0
        if (profile.displayName.isNotBlank() && profile.displayName != "Learner") score += 15
        if (profile.collegeName.isNotBlank()) score += 15
        if (profile.mainAcademicTarget.isNotBlank()) score += 15
        if (profile.admissionGoal.isNotBlank()) score += 15
        if (profile.collegeScheduleSummary.isNotBlank()) score += 10
        if (memories.any { it.confirmedByUser && it.active }) score += 10
        if (subjects.isNotEmpty()) score += 10
        if (records.isNotEmpty()) score += 10
        return score.coerceIn(0, 100)
    }
}

// --- Clean Contracts for PART 2, PART 3, and PART 4 Modules ---

interface WeeklyPlanOcrParserContract {
    suspend fun extractScheduleDraftFromImageUri(uriString: String): Result<List<String>>
}

interface KeepPlanParserContract {
    fun parseQuickNotesToTopicDrafts(rawNote: String): List<String>
}

interface AdaptiveScheduleEngineContract {
    fun suggestNextWeekAdjustment(
        completionRatePercent: Int,
        weeklyTargetHours: Int
    ): Int
}

interface FridayExamEngineContract {
    fun nextFridayEvaluationWindow(): String
}

interface YptBattleLeaderboardContract {
    fun isLiveLeagueEnabled(): Boolean = false
}
