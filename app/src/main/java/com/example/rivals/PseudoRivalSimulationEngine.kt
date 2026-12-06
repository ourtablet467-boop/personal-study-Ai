package com.example.rivals

import com.example.core.DateUtils
import com.example.model.DayOfWeekKey
import com.example.model.PseudoRivalLiveState
import com.example.model.PseudoRivalProfile
import com.example.model.PseudoRivalStatus
import com.example.model.ReadingRoomFilter
import com.example.model.ReadingRoomParticipant
import com.example.model.RivalAvatarStyle
import com.example.model.RivalStudyWindow
import com.example.viewmodel.StudyDashboardData
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Deterministic, human-bounded study simulator for private PSEUDO RIVALS.
 * Strict guardrails:
 *  - Never generates extreme/harmful 17-hr/day schedules (daily hard cap = 540 min = 9h).
 *  - Includes breaks, sleep hours, rest days, and imperfect consistency.
 *  - Uses transparent diminishing-returns scoring so the real user can fairly win 1st place.
 */
object PseudoRivalSimulationEngine {

    const val MAX_HEALTHY_DAILY_MINUTES = 540 // 9.0h max ceiling even at highest settings

    private data class SimBlock(
        val startMinuteOfDay: Int,
        val studyEndMinuteOfDay: Int,
        val breakEndMinuteOfDay: Int,
        val subjectName: String,
        val studyMinutes: Int
    )

    private data class SimDayOutput(
        val totalPlannedMinutes: Int,
        val minutesSoFar: Int,
        val completedSessions: Int,
        val status: PseudoRivalStatus,
        val currentSubject: String,
        val currentBlockElapsedMin: Int,
        val currentBlockTargetMin: Int,
        val subjectMinutesSoFar: Map<String, Int>
    )

    fun calculateFairScore(
        studiedMinutes: Int,
        completedSessionsOrTopics: Int,
        streakDays: Int
    ): Int {
        val boundedMin = studiedMinutes.coerceAtLeast(0)
        val tier1 = boundedMin.coerceAtMost(240)
        val tier2 = (boundedMin - 240).coerceIn(0, 120) * 0.5
        val tier3 = (boundedMin - 360).coerceAtLeast(0) * 0.25
        val minuteScore = (tier1 + tier2 + tier3).roundToInt()
        val taskBonus = completedSessionsOrTopics.coerceAtLeast(0) * 5
        val streakBonus = streakDays.coerceIn(0, 14) * 3
        return minuteScore + taskBonus + streakBonus
    }

    fun buildLiveState(
        rival: PseudoRivalProfile,
        todayDateKey: String = DateUtils.todayDateKey(),
        currentMinuteOfDay: Int = currentMinuteOfDayNow()
    ): PseudoRivalLiveState {
        val weekKeys = DateUtils.currentWeekDateKeys().values.toSet()
        val subjectTotals = mutableMapOf<String, Int>()
        var todayMinutes = 0
        var weekMinutes = 0
        var overallMinutes = 0
        var todaySessionsDone = 0
        var totalSessionsOverall = 0

        val todaySim = simulateSingleDay(
            rival = rival,
            dateKey = todayDateKey,
            dayOffsetFromToday = 0,
            currentMinuteOfDay = currentMinuteOfDay
        )
        todayMinutes = todaySim.minutesSoFar
        todaySessionsDone = todaySim.completedSessions
        todaySim.subjectMinutesSoFar.forEach { (subj, mins) ->
            subjectTotals[subj] = (subjectTotals[subj] ?: 0) + mins
        }

        // Accumulate 14-day realistic window for week & overall totals (post-reset boundary)
        var streak = if (todayMinutes >= 30) 1 else 0
        var streakBroken = false
        for (daysAgo in 1..13) {
            val dateKey = DateUtils.dateKeyDaysAgo(daysAgo)
            val pastSim = simulateSingleDay(
                rival = rival,
                dateKey = dateKey,
                dayOffsetFromToday = daysAgo,
                currentMinuteOfDay = 24 * 60
            )
            overallMinutes += pastSim.minutesSoFar
            totalSessionsOverall += pastSim.completedSessions
            if (dateKey in weekKeys) {
                weekMinutes += pastSim.minutesSoFar
            }
            if (!streakBroken) {
                if (pastSim.minutesSoFar >= 30) streak++ else streakBroken = true
            }
        }
        weekMinutes += todayMinutes
        overallMinutes += todayMinutes
        totalSessionsOverall += todaySessionsDone

        val score = calculateFairScore(
            studiedMinutes = todayMinutes,
            completedSessionsOrTopics = todaySessionsDone,
            streakDays = streak
        )

        return PseudoRivalLiveState(
            rival = rival,
            status = if (rival.paused) PseudoRivalStatus.INACTIVE else todaySim.status,
            currentSubject = todaySim.currentSubject,
            currentBlockElapsedMin = todaySim.currentBlockElapsedMin,
            currentBlockTargetMin = todaySim.currentBlockTargetMin,
            todayStudiedMinutes = todayMinutes,
            weekStudiedMinutes = weekMinutes,
            overallStudiedMinutes = overallMinutes,
            todaySessionsCompleted = todaySessionsDone,
            streakDays = streak,
            scorePoints = score,
            subjectMinutes = subjectTotals
        )
    }

    fun buildReadingRoomParticipants(
        data: StudyDashboardData,
        rivals: List<PseudoRivalProfile>,
        filter: ReadingRoomFilter,
        selectedSubjectFilter: String? = null,
        isUserFocusing: Boolean = false,
        activeFocusSubject: String = "",
        activeFocusElapsedMin: Int = 0,
        activeFocusTargetMin: Int = 25,
        currentMinuteOfDay: Int = currentMinuteOfDayNow()
    ): List<ReadingRoomParticipant> {
        val todayKey = DateUtils.todayDateKey()
        val weekKeys = DateUtils.currentWeekDateKeys().values.toSet()

        val userPeriodMinutes = when (filter) {
            ReadingRoomFilter.TODAY -> data.todayStudiedMinutes + (if (isUserFocusing) activeFocusElapsedMin else 0)
            ReadingRoomFilter.THIS_WEEK -> data.totalStudiedMinutesThisWeek + (if (isUserFocusing) activeFocusElapsedMin else 0)
            ReadingRoomFilter.OVERALL -> (data.studyLogs.sumOf { it.effectiveStudySeconds() } / 60L).toInt() +
                (if (isUserFocusing) activeFocusElapsedMin else 0)
            ReadingRoomFilter.BY_SUBJECT -> {
                val targetSub = selectedSubjectFilter?.trim().orEmpty()
                if (targetSub.isBlank()) {
                    data.todayStudiedMinutes + (if (isUserFocusing) activeFocusElapsedMin else 0)
                } else {
                    val logged = (data.studyLogs.filter {
                        it.subjectName.equals(targetSub, ignoreCase = true)
                    }.sumOf { it.effectiveStudySeconds() } / 60L).toInt()
                    val activeExtra = if (isUserFocusing && activeFocusSubject.equals(targetSub, ignoreCase = true)) {
                        activeFocusElapsedMin
                    } else 0
                    logged + activeExtra
                }
            }
        }

        val userSessionsOrTopics = when (filter) {
            ReadingRoomFilter.TODAY -> data.studyLogs.count { it.dateKey == todayKey } + data.todayTopics.count { it.completed }
            ReadingRoomFilter.THIS_WEEK -> data.studyLogs.count { it.dateKey in weekKeys } + data.completedTopicsCount
            else -> data.studyLogs.size + data.completedTopicsCount
        }
        val userScore = calculateFairScore(
            studiedMinutes = userPeriodMinutes,
            completedSessionsOrTopics = userSessionsOrTopics,
            streakDays = data.currentStreakDays
        )
        val userStatus = when {
            isUserFocusing -> PseudoRivalStatus.STUDYING
            data.todayStudiedMinutes >= data.todayTargetMinutes -> PseudoRivalStatus.SESSION_COMPLETED
            data.todayStudiedMinutes > 0 -> PseudoRivalStatus.ON_BREAK
            else -> PseudoRivalStatus.RESTING
        }

        val userParticipant = ReadingRoomParticipant(
            id = "current_user",
            displayName = data.profile.displayName.ifBlank { "You" },
            nickname = "YOU",
            isCurrentUser = true,
            isPseudoRival = false,
            status = userStatus,
            activeSubject = if (isUserFocusing) activeFocusSubject else {
                data.todaySubjects.firstOrNull()?.name ?: "Focused Study"
            },
            sessionElapsedMin = if (isUserFocusing) activeFocusElapsedMin else data.todayStudiedMinutes,
            sessionTargetMin = if (isUserFocusing) activeFocusTargetMin else data.todayTargetMinutes,
            periodStudiedMinutes = userPeriodMinutes,
            streakDays = data.currentStreakDays,
            scorePoints = userScore,
            colorThemeIndex = 0,
            avatarStyle = RivalAvatarStyle.CYBER_OWL,
            goalNote = data.profile.mainAcademicTarget
        )

        val rivalParticipants = rivals
            .filter { !it.archived }
            .map { rival ->
                val live = buildLiveState(rival, todayDateKey = todayKey, currentMinuteOfDay = currentMinuteOfDay)
                val periodMin = when (filter) {
                    ReadingRoomFilter.TODAY -> live.todayStudiedMinutes
                    ReadingRoomFilter.THIS_WEEK -> live.weekStudiedMinutes
                    ReadingRoomFilter.OVERALL -> live.overallStudiedMinutes
                    ReadingRoomFilter.BY_SUBJECT -> {
                        val sub = selectedSubjectFilter?.trim().orEmpty()
                        if (sub.isBlank()) live.todayStudiedMinutes
                        else live.subjectMinutes.entries.firstOrNull { it.key.equals(sub, ignoreCase = true) }?.value ?: 0
                    }
                }
                val periodScore = calculateFairScore(
                    studiedMinutes = periodMin,
                    completedSessionsOrTopics = if (filter == ReadingRoomFilter.TODAY) {
                        live.todaySessionsCompleted
                    } else {
                        (periodMin / 45).coerceAtLeast(if (periodMin > 0) 1 else 0)
                    },
                    streakDays = live.streakDays
                )
                ReadingRoomParticipant(
                    id = rival.id,
                    displayName = rival.displayName.ifBlank { "Study Peer" },
                    nickname = rival.nickname,
                    isCurrentUser = false,
                    isPseudoRival = true,
                    status = live.status,
                    activeSubject = live.currentSubject,
                    sessionElapsedMin = live.currentBlockElapsedMin,
                    sessionTargetMin = live.currentBlockTargetMin,
                    periodStudiedMinutes = periodMin,
                    streakDays = live.streakDays,
                    scorePoints = periodScore,
                    colorThemeIndex = rival.colorThemeIndex.toInt(),
                    avatarStyle = RivalAvatarStyle.fromWire(rival.avatarStyle),
                    goalNote = rival.goalNote
                )
            }

        return (listOf(userParticipant) + rivalParticipants)
            .sortedWith(
                compareByDescending<ReadingRoomParticipant> { it.scorePoints }
                    .thenByDescending { it.periodStudiedMinutes }
                    .thenBy { if (it.isCurrentUser) 0 else 1 }
            )
            .mapIndexed { index, item -> item.copy(rank = index + 1) }
    }

    fun starterSampleRivals(userId: String): List<PseudoRivalProfile> = listOf(
        PseudoRivalProfile(
            id = "starter_aarav",
            userId = userId,
            displayName = "Aarav (AI Sim)",
            nickname = "Steady",
            avatarStyle = RivalAvatarStyle.EMERALD_SCHOLAR.name,
            colorThemeIndex = 0L,
            bio = "Consistent morning physics & calculus sprints.",
            academicGroup = "Science",
            subjectsCsv = "Physics, Higher Math, Chemistry",
            strongSubjectsCsv = "Physics",
            weakSubjectsCsv = "Organic Chemistry",
            goalNote = "BUET CSE Target",
            preset = "THE_CONSISTENT_ONE",
            difficulty = "COMPETITIVE",
            dailyTargetMinMin = 210L,
            dailyTargetMaxMin = 300L,
            weeklyTargetHours = 26L,
            preferredStudyWindow = RivalStudyWindow.MORNING.name,
            sessionMinMinutes = 40L,
            sessionMaxMinutes = 55L,
            breakMinutes = 10L,
            dailySessionsMin = 4L,
            dailySessionsMax = 6L,
            restDayKey = DayOfWeekKey.FRI.name,
            consistencyPercent = 85L,
            variabilityPercent = 15L
        ),
        PseudoRivalProfile(
            id = "starter_nadia",
            userId = userId,
            displayName = "Nadia (AI Sim)",
            nickname = "Deep Focus",
            avatarStyle = RivalAvatarStyle.VIOLET_COSMOS.name,
            colorThemeIndex = 4L,
            bio = "Long afternoon biology & chemistry study sessions.",
            academicGroup = "Science",
            subjectsCsv = "Biology, Chemistry, Physics",
            strongSubjectsCsv = "Biology",
            weakSubjectsCsv = "Mechanics",
            goalNote = "Dhaka Medical Target",
            preset = "THE_DEEP_WORKER",
            difficulty = "MODERATE",
            dailyTargetMinMin = 150L,
            dailyTargetMaxMin = 240L,
            weeklyTargetHours = 18L,
            preferredStudyWindow = RivalStudyWindow.AFTERNOON.name,
            sessionMinMinutes = 55L,
            sessionMaxMinutes = 80L,
            breakMinutes = 15L,
            dailySessionsMin = 2L,
            dailySessionsMax = 4L,
            restDayKey = DayOfWeekKey.SAT.name,
            consistencyPercent = 78L,
            variabilityPercent = 20L
        ),
        PseudoRivalProfile(
            id = "starter_tanvir",
            userId = userId,
            displayName = "Tanvir (AI Sim)",
            nickname = "Night Owl",
            avatarStyle = RivalAvatarStyle.SKY_NAVIGATOR.name,
            colorThemeIndex = 1L,
            bio = "Evening problem sets, mixes light & burst days.",
            academicGroup = "Science",
            subjectsCsv = "Higher Math, ICT, Physics",
            strongSubjectsCsv = "Higher Math",
            weakSubjectsCsv = "Bangla",
            goalNote = "DU KA Target",
            preset = "THE_UNPREDICTABLE_COMPETITOR",
            difficulty = "MODERATE",
            dailyTargetMinMin = 110L,
            dailyTargetMaxMin = 250L,
            weeklyTargetHours = 16L,
            preferredStudyWindow = RivalStudyWindow.EVENING.name,
            sessionMinMinutes = 35L,
            sessionMaxMinutes = 65L,
            breakMinutes = 10L,
            dailySessionsMin = 2L,
            dailySessionsMax = 5L,
            restDayKey = DayOfWeekKey.SUN.name,
            consistencyPercent = 68L,
            variabilityPercent = 35L
        )
    )

    private fun simulateSingleDay(
        rival: PseudoRivalProfile,
        dateKey: String,
        dayOffsetFromToday: Int,
        currentMinuteOfDay: Int
    ): SimDayOutput {
        val subjects = rival.subjectList()
        if (rival.paused || rival.archived) {
            return SimDayOutput(0, 0, 0, PseudoRivalStatus.INACTIVE, subjects.first(), 0, 45, emptyMap())
        }
        if (rival.historyResetEpochMs > 0L && dayOffsetFromToday > 0) {
            val dayEndEpoch = DateUtils.dayEndEpochMsDaysAgo(dayOffsetFromToday)
            if (dayEndEpoch < rival.historyResetEpochMs) {
                return SimDayOutput(0, 0, 0, PseudoRivalStatus.RESTING, subjects.first(), 0, 45, emptyMap())
            }
        }

        val seed = deterministicHash("${rival.id}|$dateKey|${rival.historyResetEpochMs}")
        val rng = DeterministicRng(seed)

        val dayOfWeek = dayKeyFromDateKey(dateKey)
        val isDesignatedRestDay = rival.restDayKey.equals(dayOfWeek.name, ignoreCase = true)
        val consistencyRoll = rng.nextInt(100)
        val isMissedDay = consistencyRoll >= rival.consistencyPercent.toInt().coerceIn(20, 96)

        if (isDesignatedRestDay || isMissedDay) {
            return SimDayOutput(
                totalPlannedMinutes = 0,
                minutesSoFar = 0,
                completedSessions = 0,
                status = PseudoRivalStatus.RESTING,
                currentSubject = "Rest & Recovery",
                currentBlockElapsedMin = 0,
                currentBlockTargetMin = 30,
                subjectMinutesSoFar = emptyMap()
            )
        }

        val minTarget = rival.dailyTargetMinMin.toInt().coerceIn(30, 420)
        val maxTarget = rival.dailyTargetMaxMin.toInt().coerceIn(minTarget, MAX_HEALTHY_DAILY_MINUTES)
        val rawTarget = minTarget + rng.nextInt((maxTarget - minTarget).coerceAtLeast(0) + 1)

        val varPct = rival.variabilityPercent.toInt().coerceIn(0, 45)
        val swing = if (varPct > 0) (rng.nextInt(varPct * 2 + 1) - varPct) else 0
        val dailyMinutesTarget = (rawTarget * (100 + swing) / 100.0).roundToInt()
            .coerceIn(25, MAX_HEALTHY_DAILY_MINUTES)

        val sessionMin = rival.sessionMinMinutes.toInt().coerceIn(20, 90)
        val sessionMax = rival.sessionMaxMinutes.toInt().coerceIn(sessionMin, 95)
        val breakMin = rival.breakMinutes.toInt().coerceIn(5, 20)
        val window = RivalStudyWindow.fromWire(rival.preferredStudyWindow)

        val blocks = buildDailyScheduleBlocks(
            rng = rng,
            subjects = subjects,
            totalTargetMin = dailyMinutesTarget,
            sessionMin = sessionMin,
            sessionMax = sessionMax,
            breakMin = breakMin,
            window = window
        )

        var minutesSoFar = 0
        var completedSessions = 0
        var status = PseudoRivalStatus.RESTING
        var activeSubject = subjects.first()
        var blockElapsed = 0
        var blockTarget = sessionMin
        val subjectBreakdown = mutableMapOf<String, Int>()

        for (block in blocks) {
            when {
                currentMinuteOfDay >= block.studyEndMinuteOfDay -> {
                    minutesSoFar += block.studyMinutes
                    completedSessions++
                    subjectBreakdown[block.subjectName] = (subjectBreakdown[block.subjectName] ?: 0) + block.studyMinutes
                    if (currentMinuteOfDay < block.breakEndMinuteOfDay) {
                        status = PseudoRivalStatus.ON_BREAK
                        activeSubject = block.subjectName
                        blockElapsed = currentMinuteOfDay - block.studyEndMinuteOfDay
                        blockTarget = breakMin
                    } else {
                        status = PseudoRivalStatus.SESSION_COMPLETED
                        activeSubject = block.subjectName
                        blockElapsed = block.studyMinutes
                        blockTarget = block.studyMinutes
                    }
                }
                currentMinuteOfDay in block.startMinuteOfDay until block.studyEndMinuteOfDay -> {
                    val elapsed = (currentMinuteOfDay - block.startMinuteOfDay).coerceAtLeast(1)
                    minutesSoFar += elapsed
                    subjectBreakdown[block.subjectName] = (subjectBreakdown[block.subjectName] ?: 0) + elapsed
                    status = PseudoRivalStatus.STUDYING
                    activeSubject = block.subjectName
                    blockElapsed = elapsed
                    blockTarget = block.studyMinutes
                }
            }
        }

        if (currentMinuteOfDay < (blocks.firstOrNull()?.startMinuteOfDay ?: 480) ||
            currentMinuteOfDay >= 23 * 60 + 30
        ) {
            if (status != PseudoRivalStatus.STUDYING && status != PseudoRivalStatus.ON_BREAK) {
                status = PseudoRivalStatus.RESTING
            }
        }

        return SimDayOutput(
            totalPlannedMinutes = blocks.sumOf { it.studyMinutes },
            minutesSoFar = minutesSoFar.coerceAtMost(MAX_HEALTHY_DAILY_MINUTES),
            completedSessions = completedSessions,
            status = status,
            currentSubject = activeSubject,
            currentBlockElapsedMin = blockElapsed,
            currentBlockTargetMin = blockTarget,
            subjectMinutesSoFar = subjectBreakdown
        )
    }

    private fun buildDailyScheduleBlocks(
        rng: DeterministicRng,
        subjects: List<String>,
        totalTargetMin: Int,
        sessionMin: Int,
        sessionMax: Int,
        breakMin: Int,
        window: RivalStudyWindow
    ): List<SimBlock> {
        val result = mutableListOf<SimBlock>()
        var remaining = totalTargetMin
        var cursorMinute = (window.startHour * 60 + rng.nextInt(45)).coerceIn(390, 1260)
        val hardNightCutoff = 23 * 60 + 25 // always stops before sleep
        var idx = rng.nextInt(subjects.size)

        while (remaining >= 15 && cursorMinute + 20 <= hardNightCutoff) {
            val rawDur = sessionMin + rng.nextInt((sessionMax - sessionMin).coerceAtLeast(0) + 1)
            val dur = rawDur.coerceAtMost(remaining).coerceAtMost(hardNightCutoff - cursorMinute)
            if (dur < 15) break
            val subj = subjects[idx % subjects.size]
            val studyEnd = cursorMinute + dur
            val breakEnd = (studyEnd + breakMin).coerceAtMost(hardNightCutoff)
            result += SimBlock(
                startMinuteOfDay = cursorMinute,
                studyEndMinuteOfDay = studyEnd,
                breakEndMinuteOfDay = breakEnd,
                subjectName = subj,
                studyMinutes = dur
            )
            remaining -= dur
            val gapAfterBreak = if (window == RivalStudyWindow.MIXED && result.size == 2) {
                150 + rng.nextInt(90)
            } else {
                rng.nextInt(25)
            }
            cursorMinute = breakEnd + gapAfterBreak
            idx++
        }
        return result
    }

    private fun dayKeyFromDateKey(dateKey: String): DayOfWeekKey {
        val cal = Calendar.getInstance()
        val parts = dateKey.split("-")
        if (parts.size == 3) {
            val y = parts[0].toIntOrNull()
            val m = parts[1].toIntOrNull()
            val d = parts[2].toIntOrNull()
            if (y != null && m != null && d != null) {
                cal.set(y, m - 1, d)
            }
        }
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> DayOfWeekKey.MON
            Calendar.TUESDAY -> DayOfWeekKey.TUE
            Calendar.WEDNESDAY -> DayOfWeekKey.WED
            Calendar.THURSDAY -> DayOfWeekKey.THU
            Calendar.FRIDAY -> DayOfWeekKey.FRI
            Calendar.SATURDAY -> DayOfWeekKey.SAT
            else -> DayOfWeekKey.SUN
        }
    }

    fun currentMinuteOfDayNow(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    private fun deterministicHash(input: String): Long {
        var h = -0x340d631b7bdddcdbL
        for (ch in input) {
            h = h xor ch.code.toLong()
            h *= 0x100000001b3L
        }
        return h
    }

    private class DeterministicRng(private var state: Long) {
        fun nextInt(bound: Int): Int {
            if (bound <= 1) return 0
            state = state * 6364136223846793005L + 1442695040888963407L
            val positive = ((state ushr 16) and 0x7FFFFFFFL).toInt()
            return positive % bound
        }
    }
}
