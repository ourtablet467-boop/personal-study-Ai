package com.example.core

import com.example.model.ActivityCategory
import com.example.model.ActivityEvent
import com.example.model.ActivityEventSource
import com.example.model.DayOfWeekKey
import com.example.model.FocusOutcome
import com.example.model.StudyLog
import com.example.model.StudySubject
import com.example.model.StudyTopic
import java.text.SimpleDateFormat
import java.util.Locale

enum class TrendDirection(val label: String) {
    IMPROVING("Improving"),
    STEADY("Steady"),
    SLIPPING("Needs Attention"),
    NO_DATA("Not Enough Data")
}

data class ThirtyDayPoint(
    val dateKey: String,
    val shortDateLabel: String,
    val studiedMinutes: Int,
    val verifiedFocusMinutes: Int,
    val manualMinutes: Int,
    val deviceStudyMinutes: Int,
    val distractionMinutes: Int,
    val targetMet: Boolean
)

data class SubjectDeficit(
    val subjectId: String,
    val subjectName: String,
    val plannedWeeklyMinutes: Int,
    val actualWeeklyMinutes: Int,
    val deficitMinutes: Int
)

data class DisciplineTrendReport(
    val consistency7DayPercent: Int,
    val consistency30DayPercent: Int,
    val recent7DayMinutes: Int,
    val prior7DayMinutes: Int,
    val weeklyDeltaPercent: Int,
    val consecutiveMissedTargetDays: Int,
    val recoveryCountAfterSetbacks: Int,
    val laggingSubjects: List<SubjectDeficit>,
    val trendDirection: TrendDirection
)

data class ActivityTimelineItem(
    val id: String,
    val dateKey: String,
    val sortTimestampMs: Long,
    val title: String,
    val subtitle: String,
    val durationSeconds: Long,
    val source: ActivityEventSource,
    val categoryLabel: String,
    val isVerified: Boolean
)

data class FullProgressAnalytics(
    val thirtyDayPoints: List<ThirtyDayPoint>,
    val trendReport: DisciplineTrendReport,
    val timeline: List<ActivityTimelineItem>,
    val verifiedStudyMinutesWeek: Int,
    val manualStudyMinutesWeek: Int,
    val deviceDistractionMinutesWeek: Int
)

object ProgressAnalyticsEngine {

    fun buildAnalytics(
        subjects: List<StudySubject>,
        topics: List<StudyTopic>,
        logs: List<StudyLog>,
        activityEvents: List<ActivityEvent>,
        dailyTargetMinutes: Int,
        todayKey: String = DateUtils.todayDateKey(),
        trailing30Keys: List<String> = DateUtils.trailingDateKeys(30),
        weekDateSet: Set<String> = DateUtils.currentWeekDateKeys().values.toSet()
    ): FullProgressAnalytics {
        val target = dailyTargetMinutes.coerceAtLeast(15)
        val logsByDate = logs.groupBy { it.dateKey }
        val eventsByDate = activityEvents.groupBy { it.dateKey }

        val thirtyDayPoints = trailing30Keys.map { dateKey ->
            val dayLogs = logsByDate[dateKey].orEmpty()
            val dayEvents = eventsByDate[dateKey].orEmpty()

            var verifiedFocusSec = 0L
            var manualSec = 0L
            var logDistractionMin = 0

            dayLogs.forEach { log ->
                val src = ActivityEventSource.fromWire(log.source)
                val sec = log.effectiveStudySeconds()
                if (src == ActivityEventSource.MANUAL) {
                    manualSec += sec
                } else {
                    verifiedFocusSec += sec
                }
                logDistractionMin += log.distractionMinutes.toInt()
            }

            val deviceStudySec = dayEvents.filter { ev ->
                val cat = ActivityCategory.fromWire(ev.activityCategory)
                cat == ActivityCategory.STUDY || cat == ActivityCategory.PRODUCTIVE
            }.sumOf { it.durationSeconds }

            val deviceDistractionSec = dayEvents.filter { ev ->
                val cat = ActivityCategory.fromWire(ev.activityCategory)
                cat == ActivityCategory.DISTRACTION || cat == ActivityCategory.BLOCKED
            }.sumOf { it.durationSeconds }

            val verifiedMin = (verifiedFocusSec / 60L).toInt()
            val manualMin = (manualSec / 60L).toInt()
            val deviceStudyMin = (deviceStudySec / 60L).toInt()
            val totalStudiedMin = ((verifiedFocusSec + manualSec) / 60L).toInt()
            val totalDistractionMin = logDistractionMin + (deviceDistractionSec / 60L).toInt()

            ThirtyDayPoint(
                dateKey = dateKey,
                shortDateLabel = formatShortDate(dateKey),
                studiedMinutes = totalStudiedMin,
                verifiedFocusMinutes = verifiedMin,
                manualMinutes = manualMin,
                deviceStudyMinutes = deviceStudyMin,
                distractionMinutes = totalDistractionMin,
                targetMet = totalStudiedMin >= target
            )
        }

        val last7 = thirtyDayPoints.takeLast(7)
        val prior7 = thirtyDayPoints.dropLast(7).takeLast(7)

        val daysMet7 = last7.count { it.targetMet }
        val daysMet30 = thirtyDayPoints.count { it.targetMet }
        val consistency7 = ((daysMet7 * 100f) / last7.size.coerceAtLeast(1)).toInt()
        val consistency30 = ((daysMet30 * 100f) / thirtyDayPoints.size.coerceAtLeast(1)).toInt()

        val recent7Min = last7.sumOf { it.studiedMinutes }
        val prior7Min = prior7.sumOf { it.studiedMinutes }
        val deltaPercent = when {
            prior7Min == 0 && recent7Min > 0 -> 100
            prior7Min == 0 -> 0
            else -> (((recent7Min - prior7Min) * 100f) / prior7Min.toFloat()).toInt()
        }

        // Consecutive missed target days counting backward from yesterday (or today if day ended)
        var consecutiveMissed = 0
        val completedDays = thirtyDayPoints.filter { it.dateKey < todayKey }
        for (point in completedDays.reversed()) {
            if (point.studiedMinutes == 0 && logs.none { it.dateKey <= point.dateKey }) {
                break // Do not count days before learner started using the app
            }
            if (!point.targetMet) {
                consecutiveMissed++
            } else {
                break
            }
        }

        // Count recoveries: a day with >= 25m focus study following a setback day
        val setbackDateSet = logs.filter {
            val outcome = FocusOutcome.fromWire(it.focusOutcome)
            outcome == FocusOutcome.SETBACK || outcome == FocusOutcome.INTERRUPTED
        }.map { it.dateKey }.toSet()

        var recoveryCount = 0
        for (i in 1 until thirtyDayPoints.size) {
            val prev = thirtyDayPoints[i - 1]
            val curr = thirtyDayPoints[i]
            val prevHadSetback = setbackDateSet.contains(prev.dateKey) || prev.distractionMinutes >= 20
            if (prevHadSetback && curr.studiedMinutes >= 25) {
                recoveryCount++
            }
        }

        // Subject allocation deficits for current week
        val weekLogs = logs.filter { it.dateKey in weekDateSet }
        val elapsedDaysInWeek = weekDateSet.count { it <= todayKey }.coerceIn(1, 7)
        val laggingSubjects = subjects.mapNotNull { subject ->
            val plannedMin = (subject.weeklyTargetHours * 60.0).toInt()
            val expectedSoFar = (plannedMin * (elapsedDaysInWeek / 7.0)).toInt()
            val actualMin = weekLogs.filter { it.subjectId == subject.id }
                .sumOf { (it.effectiveStudySeconds() / 60L).toInt() }
            val deficit = expectedSoFar - actualMin
            if (deficit >= 25) {
                SubjectDeficit(
                    subjectId = subject.id,
                    subjectName = subject.name,
                    plannedWeeklyMinutes = plannedMin,
                    actualWeeklyMinutes = actualMin,
                    deficitMinutes = deficit
                )
            } else {
                null
            }
        }.sortedByDescending { it.deficitMinutes }

        val trendDirection = when {
            logs.isEmpty() && activityEvents.isEmpty() -> TrendDirection.NO_DATA
            deltaPercent >= 12 || (consistency7 >= 70 && consecutiveMissed == 0) -> TrendDirection.IMPROVING
            deltaPercent <= -15 || consecutiveMissed >= 3 -> TrendDirection.SLIPPING
            else -> TrendDirection.STEADY
        }

        val weekStudyLogs = logs.filter { it.dateKey in weekDateSet }
        val verifiedWeekMin = (weekStudyLogs
            .filter { ActivityEventSource.fromWire(it.source) != ActivityEventSource.MANUAL }
            .sumOf { it.effectiveStudySeconds() } / 60L).toInt()
        val manualWeekMin = (weekStudyLogs
            .filter { ActivityEventSource.fromWire(it.source) == ActivityEventSource.MANUAL }
            .sumOf { it.effectiveStudySeconds() } / 60L).toInt()
        val deviceDistractionWeekMin = (activityEvents
            .filter { it.dateKey in weekDateSet }
            .filter {
                val c = ActivityCategory.fromWire(it.activityCategory)
                c == ActivityCategory.DISTRACTION || c == ActivityCategory.BLOCKED
            }
            .sumOf { it.durationSeconds } / 60L).toInt()

        val timeline = buildTimeline(logs, activityEvents)

        return FullProgressAnalytics(
            thirtyDayPoints = thirtyDayPoints,
            trendReport = DisciplineTrendReport(
                consistency7DayPercent = consistency7,
                consistency30DayPercent = consistency30,
                recent7DayMinutes = recent7Min,
                prior7DayMinutes = prior7Min,
                weeklyDeltaPercent = deltaPercent,
                consecutiveMissedTargetDays = consecutiveMissed,
                recoveryCountAfterSetbacks = recoveryCount,
                laggingSubjects = laggingSubjects,
                trendDirection = trendDirection
            ),
            timeline = timeline,
            verifiedStudyMinutesWeek = verifiedWeekMin,
            manualStudyMinutesWeek = manualWeekMin,
            deviceDistractionMinutesWeek = deviceDistractionWeekMin
        )
    }

    private fun buildTimeline(
        logs: List<StudyLog>,
        activityEvents: List<ActivityEvent>
    ): List<ActivityTimelineItem> {
        val logItems = logs.map { log ->
            val src = ActivityEventSource.fromWire(log.source)
            val outcome = FocusOutcome.fromWire(log.focusOutcome)
            val ts = log.createdAt?.toDate()?.time ?: dateKeyToEpochMs(log.dateKey)
            val seconds = log.effectiveStudySeconds()
            val subtitleParts = buildList {
                if (log.topicTitle.isNotBlank()) add(log.topicTitle)
                add(outcome.label)
                if (log.distractionMinutes > 0L) add("${log.distractionMinutes}m distracted")
            }
            ActivityTimelineItem(
                id = "log_${log.id}",
                dateKey = log.dateKey,
                sortTimestampMs = ts,
                title = log.subjectName,
                subtitle = subtitleParts.joinToString(" • "),
                durationSeconds = seconds,
                source = src,
                categoryLabel = if (src == ActivityEventSource.MANUAL) "Self-logged" else "Verified Focus",
                isVerified = src != ActivityEventSource.MANUAL
            )
        }

        val eventItems = activityEvents.map { ev ->
            val src = ActivityEventSource.fromWire(ev.eventSource)
            val cat = ActivityCategory.fromWire(ev.activityCategory)
            val ts = if (ev.endedAt > 0L) ev.endedAt else ev.startedAt
            val targetName = ev.domain.ifBlank { ev.applicationIdentifier }
            ActivityTimelineItem(
                id = "evt_${ev.id}",
                dateKey = ev.dateKey,
                sortTimestampMs = ts,
                title = targetName,
                subtitle = "${ev.platform} • ${cat.label}",
                durationSeconds = ev.durationSeconds,
                source = src,
                categoryLabel = cat.label,
                isVerified = true
            )
        }

        return (logItems + eventItems)
            .sortedByDescending { it.sortTimestampMs }
            .take(50)
    }

    private fun formatShortDate(dateKey: String): String {
        return try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey) ?: return dateKey
            SimpleDateFormat("MM/dd", Locale.US).format(parsed)
        } catch (_: Exception) {
            dateKey
        }
    }

    private fun dateKeyToEpochMs(dateKey: String): Long {
        return try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }
}
