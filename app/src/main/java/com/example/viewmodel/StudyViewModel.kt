package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.SproutAiService
import com.example.core.DateUtils
import com.example.data.StudyRepository
import com.example.integrations.Phase1DeferredModuleRegistry
import com.example.model.AiStreamState
import com.example.model.CompanionMessage
import com.example.model.CompanionMood
import com.example.model.DayOfWeekKey
import com.example.model.FocusOutcome
import com.example.model.MessageSender
import com.example.model.MessageType
import com.example.model.StudyLog
import com.example.model.StudySubject
import com.example.model.StudyTopic
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SubjectProgressSummary(
    val subject: StudySubject,
    val plannedWeeklyMinutes: Int,
    val actualWeeklyMinutes: Int,
    val completedTopics: Int,
    val totalTopics: Int
)

data class DayConsistencyPoint(
    val day: DayOfWeekKey,
    val dateKey: String,
    val studiedMinutes: Int,
    val distractionMinutes: Int
)

data class FocusSessionState(
    val isActive: Boolean = false,
    val isRunning: Boolean = false,
    val subjectId: String = "",
    val subjectName: String = "",
    val topicTitle: String = "",
    val targetMinutes: Int = 25,
    val elapsedSeconds: Int = 0,
    val distractionMinutes: Int = 0
)

data class StudyDashboardData(
    val profile: UserProfile,
    val subjects: List<StudySubject>,
    val topics: List<StudyTopic>,
    val studyLogs: List<StudyLog>,
    val companionMessages: List<CompanionMessage>,
    val todayDayKey: DayOfWeekKey,
    val todayTopics: List<StudyTopic>,
    val todaySubjects: List<StudySubject>,
    val todayStudiedMinutes: Int,
    val todayTargetMinutes: Int,
    val currentStreakDays: Int,
    val totalDistractionMinutesThisWeek: Int,
    val totalStudiedMinutesThisWeek: Int,
    val completedTopicsCount: Int,
    val totalTopicsCount: Int,
    val subjectProgress: List<SubjectProgressSummary>,
    val weeklyConsistency: List<DayConsistencyPoint>,
    val setbackLogs: List<StudyLog>,
    val recommendedMood: CompanionMood
)

class StudyViewModel(
    private val repository: StudyRepository,
    private val aiService: SproutAiService,
    private val currentUserId: String,
    private val defaultDisplayName: String,
    val moduleRegistry: Phase1DeferredModuleRegistry = Phase1DeferredModuleRegistry()
) : ViewModel() {

    private companion object {
        const val TAG = "StudyViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }

    private fun <T> Flow<T>.asUiState(errorFallback: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, errorFallback, rootError)
                emit(UiState.Error(rootError.message ?: errorFallback))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val dashboardState: StateFlow<UiState<StudyDashboardData>> = combine(
        repository.observeUserProfile(currentUserId),
        repository.observeSubjects(currentUserId),
        repository.observeTopics(currentUserId),
        repository.observeStudyLogs(currentUserId),
        repository.observeCompanionMessages(currentUserId)
    ) { profileOrNull, subjects, topics, logs, messages ->
        val profile = profileOrNull ?: UserProfile(
            userId = currentUserId,
            displayName = defaultDisplayName.ifBlank { "Learner" }
        )
        buildDashboardData(profile, subjects, topics, logs, messages)
    }.asUiState("Failed to sync your study workspace.")

    private val _homeAiState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val homeAiState: StateFlow<AiStreamState> = _homeAiState.asStateFlow()

    private val _companionAiState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val companionAiState: StateFlow<AiStreamState> = _companionAiState.asStateFlow()

    private val _actionBanner = MutableStateFlow<String?>(null)
    val actionBanner: StateFlow<String?> = _actionBanner.asStateFlow()

    private val _manualMoodOverride = MutableStateFlow<CompanionMood?>(null)
    val manualMoodOverride: StateFlow<CompanionMood?> = _manualMoodOverride.asStateFlow()

    private val _focusState = MutableStateFlow(FocusSessionState())
    val focusState: StateFlow<FocusSessionState> = _focusState.asStateFlow()

    private var timerJob: Job? = null
    private var hasAutoGeneratedHomeNudge = false

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(defaultDisplayName)
        }
    }

    fun clearBanner() {
        _actionBanner.value = null
    }

    fun cycleCompanionMoodPreview() {
        val moods = CompanionMood.entries
        val current = _manualMoodOverride.value
        val next = if (current == null) {
            CompanionMood.HAPPY
        } else {
            val nextIdx = (moods.indexOf(current) + 1) % moods.size
            if (nextIdx == 0) null else moods[nextIdx]
        }
        _manualMoodOverride.value = next
    }

    fun setMoodPreview(mood: CompanionMood?) {
        _manualMoodOverride.value = mood
    }

    private fun buildDashboardData(
        profile: UserProfile,
        subjects: List<StudySubject>,
        topics: List<StudyTopic>,
        logs: List<StudyLog>,
        messages: List<CompanionMessage>
    ): StudyDashboardData {
        val todayDay = DayOfWeekKey.today()
        val todayKey = DateUtils.todayDateKey()
        val weekMap = DateUtils.currentWeekDateKeys()
        val weekDateSet = weekMap.values.toSet()

        val todayTopics = topics.filter { DayOfWeekKey.fromWire(it.dayOfWeek) == todayDay }
        val todayTopicSubjectIds = todayTopics.map { it.subjectId }.toSet()
        val todaySubjects = subjects.filter { subject ->
            subject.plannedDays.contains(todayDay.name) || todayTopicSubjectIds.contains(subject.id)
        }

        val todayLogs = logs.filter { it.dateKey == todayKey }
        val todayStudiedMinutes = todayLogs.sumOf { it.studiedMinutes.toInt() }
        val todayTargetMinutes = profile.dailyTargetMinutes.toInt().coerceAtLeast(15)

        val logsThisWeek = logs.filter { it.dateKey in weekDateSet }
        val totalStudiedWeek = logsThisWeek.sumOf { it.studiedMinutes.toInt() }
        val totalDistractionWeek = logsThisWeek.sumOf { it.distractionMinutes.toInt() }

        val completedTopicsCount = topics.count { it.completed }
        val totalTopicsCount = topics.size

        val subjectProgress = subjects.map { subject ->
            val subjectTopics = topics.filter { it.subjectId == subject.id }
            val subjectLogsThisWeek = logsThisWeek.filter { it.subjectId == subject.id }
            SubjectProgressSummary(
                subject = subject,
                plannedWeeklyMinutes = (subject.weeklyTargetHours * 60.0).toInt(),
                actualWeeklyMinutes = subjectLogsThisWeek.sumOf { it.studiedMinutes.toInt() },
                completedTopics = subjectTopics.count { it.completed },
                totalTopics = subjectTopics.size
            )
        }

        val weeklyConsistency = DayOfWeekKey.entries.map { day ->
            val dateKey = weekMap[day] ?: todayKey
            val dayLogs = logsThisWeek.filter { it.dateKey == dateKey }
            DayConsistencyPoint(
                day = day,
                dateKey = dateKey,
                studiedMinutes = dayLogs.sumOf { it.studiedMinutes.toInt() },
                distractionMinutes = dayLogs.sumOf { it.distractionMinutes.toInt() }
            )
        }

        val studyDates = logs.filter { it.studiedMinutes > 0L }.map { it.dateKey }.toSet()
        var streak = 0
        var checkOffset = if (studyDates.contains(todayKey)) 0 else 1
        while (checkOffset < 365) {
            val key = DateUtils.dateKeyDaysAgo(checkOffset)
            if (studyDates.contains(key)) {
                streak++
                checkOffset++
            } else {
                break
            }
        }

        val setbackLogs = logs.filter {
            val outcome = FocusOutcome.fromWire(it.focusOutcome)
            outcome == FocusOutcome.SETBACK || outcome == FocusOutcome.INTERRUPTED || it.distractionMinutes >= 15L
        }

        val todaySetbackOnly = todayLogs.any {
            FocusOutcome.fromWire(it.focusOutcome) == FocusOutcome.SETBACK
        } && todayStudiedMinutes < (todayTargetMinutes / 2)

        val hour = DateUtils.currentHourOfDay()
        val recommendedMood = when {
            todayStudiedMinutes >= todayTargetMinutes && todayTargetMinutes > 0 -> CompanionMood.CELEBRATING
            todaySetbackOnly -> CompanionMood.DISAPPOINTED
            hour >= 22 || hour < 5 -> CompanionMood.SLEEPING
            todayStudiedMinutes > 0 || streak > 0 -> CompanionMood.HAPPY
            else -> CompanionMood.IDLE
        }

        return StudyDashboardData(
            profile = profile,
            subjects = subjects,
            topics = topics,
            studyLogs = logs,
            companionMessages = messages,
            todayDayKey = todayDay,
            todayTopics = todayTopics,
            todaySubjects = todaySubjects,
            todayStudiedMinutes = todayStudiedMinutes,
            todayTargetMinutes = todayTargetMinutes,
            currentStreakDays = streak,
            totalDistractionMinutesThisWeek = totalDistractionWeek,
            totalStudiedMinutesThisWeek = totalStudiedWeek,
            completedTopicsCount = completedTopicsCount,
            totalTopicsCount = totalTopicsCount,
            subjectProgress = subjectProgress,
            weeklyConsistency = weeklyConsistency,
            setbackLogs = setbackLogs,
            recommendedMood = recommendedMood
        )
    }

    fun buildAcademicContextSummary(data: StudyDashboardData): String {
        val subjectLines = if (data.subjectProgress.isEmpty()) {
            "No subjects planned yet."
        } else {
            data.subjectProgress.joinToString("\n") { summary ->
                "- ${summary.subject.name}: ${summary.actualWeeklyMinutes}m studied / ${summary.plannedWeeklyMinutes}m weekly plan (${summary.completedTopics}/${summary.totalTopics} topics done)"
            }
        }
        val todayTopicLines = if (data.todayTopics.isEmpty()) {
            "No specific topics scheduled for ${data.todayDayKey.fullLabel}."
        } else {
            data.todayTopics.joinToString("\n") { topic ->
                "- [${if (topic.completed) "DONE" else "OPEN"}] ${topic.topicTitle} (${topic.chapterTitle.ifBlank { "General" }}, ~${topic.estimatedMinutes}m)"
            }
        }
        val recentSetbacks = data.setbackLogs.take(3).joinToString("; ") { log ->
            "${log.dateKey} ${log.subjectName} (${log.focusOutcome}, ${log.distractionMinutes}m distracted${if (log.reflectionNote.isNotBlank()) ": ${log.reflectionNote}" else ""})"
        }.ifBlank { "None logged." }

        return """
            Learner: ${data.profile.displayName} (Companion name: ${data.profile.companionName})
            Today (${data.todayDayKey.fullLabel}, ${DateUtils.todayDateKey()}): ${data.todayStudiedMinutes} / ${data.todayTargetMinutes} minutes studied
            Current streak: ${data.currentStreakDays} day(s)
            This week: ${data.totalStudiedMinutesThisWeek}m studied, ${data.totalDistractionMinutesThisWeek}m distraction logged
            Topics completed overall: ${data.completedTopicsCount}/${data.totalTopicsCount}
            Weekly subjects:
            $subjectLines
            Today's planned topics:
            $todayTopicLines
            Recent setbacks/interruptions: $recentSetbacks
        """.trimIndent()
    }

    fun maybeGenerateInitialHomeNudge(data: StudyDashboardData) {
        if (hasAutoGeneratedHomeNudge || _homeAiState.value !is AiStreamState.Idle) return
        hasAutoGeneratedHomeNudge = true
        refreshHomeNudge(data)
    }

    fun refreshHomeNudge(data: StudyDashboardData) {
        val contextSummary = buildAcademicContextSummary(data)
        viewModelScope.launch {
            _homeAiState.value = AiStreamState.Loading
            try {
                val result = aiService.streamDailyNudge(contextSummary) { partial ->
                    _homeAiState.value = AiStreamState.Streaming(partial)
                }
                if (result.isNotBlank()) {
                    _homeAiState.value = AiStreamState.Success(result)
                } else {
                    _homeAiState.value = AiStreamState.Error("Companion returned an empty message.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Home nudge timed out", e)
                _homeAiState.value = AiStreamState.Error("Companion timed out. Tap refresh to try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate home nudge", e)
                _homeAiState.value = AiStreamState.Error(e.localizedMessage ?: "Unable to reach Gemini AI.")
            }
        }
    }

    fun sendCompanionMessage(
        data: StudyDashboardData,
        userText: String,
        messageType: MessageType = MessageType.CHAT
    ) {
        val cleanText = userText.trim()
        if (cleanText.isEmpty()) return
        val contextSummary = buildAcademicContextSummary(data)
        val history = data.companionMessages

        viewModelScope.launch {
            val saveUserResult = repository.saveCompanionMessage(
                sender = MessageSender.USER,
                message = cleanText,
                mood = CompanionMood.IDLE,
                messageType = messageType
            )
            if (saveUserResult.isFailure) {
                _actionBanner.value = saveUserResult.exceptionOrNull()?.localizedMessage
                    ?: "Could not save your message."
                return@launch
            }

            _companionAiState.value = AiStreamState.Loading
            try {
                val reply = aiService.streamChatReply(
                    academicContext = contextSummary,
                    recentMessages = history,
                    userPrompt = cleanText
                ) { partial ->
                    _companionAiState.value = AiStreamState.Streaming(partial)
                }
                if (reply.isNotBlank()) {
                    repository.saveCompanionMessage(
                        sender = MessageSender.COMPANION,
                        message = reply,
                        mood = data.recommendedMood,
                        messageType = messageType
                    )
                    _companionAiState.value = AiStreamState.Idle
                } else {
                    _companionAiState.value = AiStreamState.Error("Companion returned an empty reply.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Companion chat timed out", e)
                _companionAiState.value = AiStreamState.Error("Response timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Companion chat failed", e)
                _companionAiState.value = AiStreamState.Error(
                    e.localizedMessage ?: "Failed to connect to Gemini AI."
                )
            }
        }
    }

    fun startNightlyCheckIn(data: StudyDashboardData) {
        val contextSummary = buildAcademicContextSummary(data)
        viewModelScope.launch {
            _companionAiState.value = AiStreamState.Loading
            try {
                val reply = aiService.streamNightlyCheckIn(contextSummary) { partial ->
                    _companionAiState.value = AiStreamState.Streaming(partial)
                }
                if (reply.isNotBlank()) {
                    repository.saveCompanionMessage(
                        sender = MessageSender.COMPANION,
                        message = reply,
                        mood = data.recommendedMood,
                        messageType = MessageType.CHECK_IN
                    )
                    _companionAiState.value = AiStreamState.Idle
                } else {
                    _companionAiState.value = AiStreamState.Error("Nightly check-in returned empty text.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Nightly check-in timed out", e)
                _companionAiState.value = AiStreamState.Error("Check-in timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Nightly check-in failed", e)
                _companionAiState.value = AiStreamState.Error(
                    e.localizedMessage ?: "Unable to run nightly check-in."
                )
            }
        }
    }

    fun clearCompanionChat(messages: List<CompanionMessage>) {
        viewModelScope.launch {
            val result = repository.clearCompanionMessages(messages.map { it.id })
            if (result.isFailure) {
                _actionBanner.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to clear chat."
            } else {
                _companionAiState.value = AiStreamState.Idle
            }
        }
    }

    // --- Focus Session Timer ---

    fun openFocusSession(
        subjectId: String,
        subjectName: String,
        topicTitle: String = "",
        targetMinutes: Int = 25
    ) {
        timerJob?.cancel()
        _focusState.value = FocusSessionState(
            isActive = true,
            isRunning = true,
            subjectId = subjectId,
            subjectName = subjectName.ifBlank { "General Study" },
            topicTitle = topicTitle,
            targetMinutes = targetMinutes.coerceIn(5, 180),
            elapsedSeconds = 0,
            distractionMinutes = 0
        )
        moduleRegistry.onFocusSessionStarted(targetMinutes)
        startTimerLoop()
    }

    fun toggleFocusRunning() {
        val current = _focusState.value
        if (!current.isActive) return
        val nextRunning = !current.isRunning
        _focusState.update { it.copy(isRunning = nextRunning) }
        if (nextRunning) startTimerLoop() else timerJob?.cancel()
    }

    fun addFocusDistractionMinute(minutes: Int = 1) {
        _focusState.update {
            it.copy(distractionMinutes = (it.distractionMinutes + minutes).coerceIn(0, 360))
        }
    }

    fun dismissFocusWithoutSaving() {
        timerJob?.cancel()
        moduleRegistry.onFocusSessionEnded()
        _focusState.value = FocusSessionState()
    }

    fun finishAndSaveFocusSession(outcome: FocusOutcome, reflectionNote: String) {
        val current = _focusState.value
        timerJob?.cancel()
        moduleRegistry.onFocusSessionEnded()
        val elapsedMinutes = ((current.elapsedSeconds + 59) / 60).coerceAtLeast(1)
        val subjectId = current.subjectId.ifBlank { "general_focus" }
        val subjectName = current.subjectName.ifBlank { "Focused Study" }
        _focusState.value = FocusSessionState()

        viewModelScope.launch {
            val result = repository.recordStudyLog(
                subjectId = subjectId,
                subjectName = subjectName,
                topicTitle = current.topicTitle,
                dateKey = DateUtils.todayDateKey(),
                studiedMinutes = elapsedMinutes,
                distractionMinutes = current.distractionMinutes,
                focusOutcome = outcome,
                reflectionNote = reflectionNote
            )
            if (result.isFailure) {
                _actionBanner.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to save study log."
            } else {
                _manualMoodOverride.value = if (outcome == FocusOutcome.COMPLETED) {
                    CompanionMood.CELEBRATING
                } else {
                    CompanionMood.DISAPPOINTED
                }
                _actionBanner.value = "Logged ${elapsedMinutes}m for $subjectName."
            }
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _focusState.update { state ->
                    if (state.isActive && state.isRunning) {
                        state.copy(elapsedSeconds = state.elapsedSeconds + 1)
                    } else {
                        state
                    }
                }
            }
        }
    }

    // --- Weekly Planner & Settings Mutations ---

    fun addSubject(
        name: String,
        colorIndex: Int,
        weeklyTargetHours: Double,
        plannedDays: List<DayOfWeekKey>
    ) {
        viewModelScope.launch {
            val res = repository.addSubject(name, colorIndex, weeklyTargetHours, plannedDays)
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Could not add subject."
            }
        }
    }

    fun deleteSubject(subject: StudySubject, allTopics: List<StudyTopic>) {
        val childIds = allTopics.filter { it.subjectId == subject.id }.map { it.id }
        viewModelScope.launch {
            val res = repository.deleteSubject(subject.id, childIds)
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Could not remove subject."
            }
        }
    }

    fun addTopic(
        subjectId: String,
        chapterTitle: String,
        topicTitle: String,
        dayOfWeek: DayOfWeekKey,
        estimatedMinutes: Int
    ) {
        viewModelScope.launch {
            val res = repository.addTopic(subjectId, chapterTitle, topicTitle, dayOfWeek, estimatedMinutes)
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Could not add topic."
            }
        }
    }

    fun toggleTopicCompleted(topic: StudyTopic) {
        viewModelScope.launch {
            val res = repository.toggleTopicCompleted(topic.id, !topic.completed)
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Could not update task."
            }
        }
    }

    fun deleteTopic(topicId: String) {
        viewModelScope.launch {
            val res = repository.deleteTopic(topicId)
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Could not remove topic."
            }
        }
    }

    fun logManualStudySession(
        subjectId: String,
        subjectName: String,
        topicTitle: String,
        studiedMinutes: Int,
        distractionMinutes: Int,
        outcome: FocusOutcome,
        reflectionNote: String
    ) {
        viewModelScope.launch {
            val res = repository.recordStudyLog(
                subjectId = subjectId.ifBlank { "general_focus" },
                subjectName = subjectName.ifBlank { "Study Session" },
                topicTitle = topicTitle,
                dateKey = DateUtils.todayDateKey(),
                studiedMinutes = studiedMinutes,
                distractionMinutes = distractionMinutes,
                focusOutcome = outcome,
                reflectionNote = reflectionNote
            )
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Could not record session."
            } else {
                _actionBanner.value = "Recorded ${studiedMinutes}m session."
            }
        }
    }

    fun saveSettings(
        displayName: String,
        companionName: String,
        dailyTargetMinutes: Int,
        weeklyTargetHours: Int,
        nightlyCheckInHour: Int,
        nightlyCheckInMinute: Int,
        focusReminderEnabled: Boolean,
        appBlockHookEnabled: Boolean,
        activityMonitorHookEnabled: Boolean
    ) {
        viewModelScope.launch {
            val res = repository.updateUserProfile(
                displayName = displayName,
                companionName = companionName,
                dailyTargetMinutes = dailyTargetMinutes,
                weeklyTargetHours = weeklyTargetHours,
                nightlyCheckInHour = nightlyCheckInHour,
                nightlyCheckInMinute = nightlyCheckInMinute,
                focusReminderEnabled = focusReminderEnabled,
                appBlockHookEnabled = appBlockHookEnabled,
                activityMonitorHookEnabled = activityMonitorHookEnabled
            )
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save settings."
            } else {
                if (focusReminderEnabled) {
                    moduleRegistry.scheduleNightlyCheckIn(nightlyCheckInHour, nightlyCheckInMinute)
                } else {
                    moduleRegistry.cancelNightlyCheckIn()
                }
                _actionBanner.value = "Preferences saved."
            }
        }
    }

    fun loadStarterSamplePlan() {
        viewModelScope.launch {
            val res = repository.loadStarterSamplePlan()
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to add sample plan."
            } else {
                _actionBanner.value = "Starter sample subjects added."
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }
}
