package com.example.viewmodel

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiGuardPolicy
import com.example.ai.AiGuardSnapshot
import com.example.ai.AiUsageGuard
import com.example.ai.SproutAiService
import com.example.core.DateUtils
import com.example.core.FocusTimerPersistence
import com.example.core.FullProgressAnalytics
import com.example.core.PersistedFocusSession
import com.example.core.ProgressAnalyticsEngine
import com.example.data.StudyRepository
import com.example.integrations.AndroidPlatformIntegrationManager
import com.example.integrations.NoOpPlatformIntegrationBridge
import com.example.integrations.PlatformIntegrationBridge
import com.example.model.ActiveFocusSessionRecord
import com.example.model.ActivityCategory
import com.example.model.ActivityEvent
import com.example.model.ActivityEventSource
import com.example.model.AiStreamState
import com.example.model.AppClassificationRule
import com.example.model.CompanionMessage
import com.example.model.CompanionMood
import com.example.model.DailySummaryRecord
import com.example.model.DayOfWeekKey
import com.example.model.DevicePlatform
import com.example.model.FocusOutcome
import com.example.model.FocusSessionStatus
import com.example.model.MessageSender
import com.example.model.MessageType
import com.example.model.NotificationIntensity
import com.example.model.PersonalityIntensity
import com.example.model.StudyLog
import com.example.model.StudySubject
import com.example.model.StudyTopic
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.monitoring.LocalAppUsageSummary
import com.example.monitoring.UsageMonitorSnapshot
import com.example.notifications.NotificationPreferencesCache
import com.example.notifications.NovaNotificationType
import com.example.shield.FocusShieldStatusMode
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
import java.util.UUID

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
    val sessionId: String = "",
    val isActive: Boolean = false,
    val isRunning: Boolean = false,
    val status: FocusSessionStatus = FocusSessionStatus.CANCELLED,
    val subjectId: String = "",
    val subjectName: String = "",
    val topicTitle: String = "",
    val targetMinutes: Int = 25,
    val elapsedSeconds: Long = 0L,
    val distractionMinutes: Int = 0
)

data class PlatformStatusSnapshot(
    val hasUsagePermission: Boolean = false,
    val hasNotificationPermission: Boolean = false,
    val hasAccessibilityPermission: Boolean = false,
    val isMonitoringPaused: Boolean = false,
    val shieldMode: FocusShieldStatusMode = FocusShieldStatusMode.DISARMED,
    val usageSnapshot: UsageMonitorSnapshot = UsageMonitorSnapshot(
        hasSystemPermission = false,
        isMonitoringEnabled = false,
        isPausedTemporarily = false,
        lastSyncedEpochMs = 0L,
        todayAppSummaries = emptyList(),
        totalDistractionSecondsToday = 0L,
        totalStudySecondsToday = 0L
    )
)

data class StudyDashboardData(
    val profile: UserProfile,
    val subjects: List<StudySubject>,
    val topics: List<StudyTopic>,
    val studyLogs: List<StudyLog>,
    val companionMessages: List<CompanionMessage>,
    val activityEvents: List<ActivityEvent>,
    val appRules: List<AppClassificationRule>,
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
    val analytics: FullProgressAnalytics,
    val recommendedMood: CompanionMood
)

class StudyViewModel(
    private val repository: StudyRepository,
    private val aiService: SproutAiService,
    private val currentUserId: String,
    private val defaultDisplayName: String,
    private val timerPersistence: FocusTimerPersistence? = null,
    private val aiGuard: AiUsageGuard? = null,
    val platformBridge: PlatformIntegrationBridge = NoOpPlatformIntegrationBridge()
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

    private val coreStreams = combine(
        repository.observeUserProfile(currentUserId),
        repository.observeSubjects(currentUserId),
        repository.observeTopics(currentUserId),
        repository.observeStudyLogs(currentUserId),
        repository.observeCompanionMessages(currentUserId)
    ) { profileOrNull, subjects, topics, logs, messages ->
        CoreDataBundle(profileOrNull, subjects, topics, logs, messages)
    }

    val dashboardState: StateFlow<UiState<StudyDashboardData>> = combine(
        coreStreams,
        repository.observeActivityEvents(currentUserId),
        repository.observeAppRules(currentUserId)
    ) { core, events, rules ->
        val profile = core.profile ?: UserProfile(
            userId = currentUserId,
            displayName = defaultDisplayName.ifBlank { "Learner" }
        )
        buildDashboardData(profile, core.subjects, core.topics, core.logs, core.messages, events, rules)
    }.asUiState("Failed to sync your study workspace.")

    private data class CoreDataBundle(
        val profile: UserProfile?,
        val subjects: List<StudySubject>,
        val topics: List<StudyTopic>,
        val logs: List<StudyLog>,
        val messages: List<CompanionMessage>
    )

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

    private val _platformStatus = MutableStateFlow(PlatformStatusSnapshot())
    val platformStatus: StateFlow<PlatformStatusSnapshot> = _platformStatus.asStateFlow()

    private val _aiGuardSnapshot = MutableStateFlow<AiGuardSnapshot?>(null)
    val aiGuardSnapshot: StateFlow<AiGuardSnapshot?> = _aiGuardSnapshot.asStateFlow()

    private var timerJob: Job? = null
    private var persistedSession: PersistedFocusSession? = null
    private var deviceId: String = "android_device"
    private var hasAutoGeneratedHomeNudge = false
    private var latestRules: List<AppClassificationRule> = emptyList()
    private var latestProfile: UserProfile? = null

    init {
        viewModelScope.launch {
            deviceId = timerPersistence?.getOrCreateDeviceId() ?: "android_device"
            repository.ensureUserProfile(defaultDisplayName)
            restorePersistedFocusSessionIfAny()
            refreshPlatformStatus()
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

    fun refreshPlatformStatus(
        profile: UserProfile? = latestProfile,
        rules: List<AppClassificationRule> = latestRules
    ) {
        val monitoringEnabled = profile?.activityMonitorHookEnabled ?: false
        val shieldMaster = profile?.appBlockHookEnabled ?: false
        val sessionArmed = _focusState.value.isActive && _focusState.value.isRunning

        if (profile != null) {
            platformBridge.configureShieldMaster(shieldMaster, rules)
            platformBridge.syncMonitoringWorker(monitoringEnabled)
        }

        val usageSnap = platformBridge.collectUsageSnapshot(monitoringEnabled, rules)
        _platformStatus.value = PlatformStatusSnapshot(
            hasUsagePermission = platformBridge.hasUsagePermission(),
            hasNotificationPermission = platformBridge.hasNotificationPermission(),
            hasAccessibilityPermission = platformBridge.hasAccessibilityPermission(),
            isMonitoringPaused = platformBridge.isMonitoringPaused(),
            shieldMode = platformBridge.currentShieldMode(shieldMaster, sessionArmed),
            usageSnapshot = usageSnap
        )
        _aiGuardSnapshot.value = aiGuard?.snapshot(profile?.aiDailyCallLimit?.toInt() ?: 20)
    }

    fun toggleMonitoringPaused(profile: UserProfile, rules: List<AppClassificationRule>) {
        val nextPaused = !platformBridge.isMonitoringPaused()
        platformBridge.setMonitoringPaused(nextPaused)
        platformBridge.syncMonitoringWorker(profile.activityMonitorHookEnabled)
        refreshPlatformStatus(profile, rules)
        _actionBanner.value = if (nextPaused) {
            "Activity monitoring paused temporarily."
        } else {
            "Activity monitoring resumed."
        }
    }

    fun syncDeviceUsageNow(data: StudyDashboardData) {
        viewModelScope.launch {
            if (!platformBridge.hasUsagePermission()) {
                _actionBanner.value = "Grant Android Usage Access first to collect foreground app telemetry."
                return@launch
            }
            val usageSnap = platformBridge.collectUsageSnapshot(true, data.appRules)
            val androidBridge = platformBridge as? AndroidPlatformIntegrationManager
            if (androidBridge == null) {
                refreshPlatformStatus(data.profile, data.appRules)
                return@launch
            }
            val events = androidBridge.usageMonitor.buildDailyActivityEvents(
                userId = currentUserId,
                deviceId = deviceId,
                summaries = usageSnap.todayAppSummaries,
                activeFocusSessionId = _focusState.value.sessionId
            )
            val res = repository.saveActivityEventsBatch(events)
            if (res.isSuccess) {
                androidBridge.usageMonitor.markSynced()
                repository.upsertDeviceRegistration(
                    deviceId = deviceId,
                    deviceName = timerPersistence?.getDeviceDisplayName() ?: "Android Tablet",
                    monitoringEnabled = data.profile.activityMonitorHookEnabled,
                    shieldEnabled = data.profile.appBlockHookEnabled
                )
                refreshPlatformStatus(data.profile, data.appRules)
                _actionBanner.value = "Synced ${events.size} foreground app summaries."
            } else {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to sync usage events."
            }
        }
    }

    private fun buildDashboardData(
        profile: UserProfile,
        subjects: List<StudySubject>,
        topics: List<StudyTopic>,
        logs: List<StudyLog>,
        messages: List<CompanionMessage>,
        activityEvents: List<ActivityEvent>,
        appRules: List<AppClassificationRule>
    ): StudyDashboardData {
        latestProfile = profile
        latestRules = appRules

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
        val todayStudiedMinutes = (todayLogs.sumOf { it.effectiveStudySeconds() } / 60L).toInt()
        val todayTargetMinutes = profile.dailyTargetMinutes.toInt().coerceAtLeast(15)

        val logsThisWeek = logs.filter { it.dateKey in weekDateSet }
        val totalStudiedWeek = (logsThisWeek.sumOf { it.effectiveStudySeconds() } / 60L).toInt()
        val totalDistractionWeek = logsThisWeek.sumOf { it.distractionMinutes.toInt() }

        val completedTopicsCount = topics.count { it.completed }
        val totalTopicsCount = topics.size

        val subjectProgress = subjects.map { subject ->
            val subjectTopics = topics.filter { it.subjectId == subject.id }
            val subjectLogsThisWeek = logsThisWeek.filter { it.subjectId == subject.id }
            SubjectProgressSummary(
                subject = subject,
                plannedWeeklyMinutes = (subject.weeklyTargetHours * 60.0).toInt(),
                actualWeeklyMinutes = (subjectLogsThisWeek.sumOf { it.effectiveStudySeconds() } / 60L).toInt(),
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
                studiedMinutes = (dayLogs.sumOf { it.effectiveStudySeconds() } / 60L).toInt(),
                distractionMinutes = dayLogs.sumOf { it.distractionMinutes.toInt() }
            )
        }

        val studyDates = logs.filter { it.effectiveStudySeconds() >= 60L }.map { it.dateKey }.toSet()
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

        val analytics = ProgressAnalyticsEngine.buildAnalytics(
            subjects = subjects,
            topics = topics,
            logs = logs,
            activityEvents = activityEvents,
            dailyTargetMinutes = todayTargetMinutes,
            todayKey = todayKey,
            weekDateSet = weekDateSet
        )

        val todaySetbackOnly = todayLogs.any {
            FocusOutcome.fromWire(it.focusOutcome) == FocusOutcome.SETBACK
        } && todayStudiedMinutes < (todayTargetMinutes / 2)

        val hour = DateUtils.currentHourOfDay()
        val recommendedMood = when {
            _focusState.value.isActive && _focusState.value.isRunning -> CompanionMood.FOCUSED
            todayStudiedMinutes >= todayTargetMinutes && todayTargetMinutes > 0 -> CompanionMood.CELEBRATING
            todaySetbackOnly -> CompanionMood.DISAPPOINTED
            analytics.trendReport.consecutiveMissedTargetDays >= 2 -> CompanionMood.WORRIED
            hour >= 22 || hour < 5 -> CompanionMood.SLEEPING
            analytics.trendReport.recoveryCountAfterSetbacks > 0 && todayStudiedMinutes > 0 -> CompanionMood.MOTIVATING
            todayStudiedMinutes > 0 || streak > 0 -> CompanionMood.HAPPY
            else -> CompanionMood.IDLE
        }

        platformBridge.syncNotifications(
            NotificationPreferencesCache(
                companionName = profile.companionName,
                remindersEnabled = profile.focusReminderEnabled,
                intensity = NotificationIntensity.fromWire(profile.notificationIntensity),
                morningHour = profile.morningReminderHour.toInt(),
                nightlyHour = profile.nightlyCheckInHour.toInt(),
                quietStartHour = profile.quietHoursStartHour.toInt(),
                quietEndHour = profile.quietHoursEndHour.toInt(),
                weeklyReportEnabled = profile.weeklyReportEnabled,
                distractionAlertsEnabled = profile.distractionAlertsEnabled,
                todayStudiedMinutes = todayStudiedMinutes,
                todayTargetMinutes = todayTargetMinutes,
                currentStreakDays = streak,
                todayDateKey = todayKey
            )
        )
        platformBridge.configureShieldMaster(profile.appBlockHookEnabled, appRules)

        return StudyDashboardData(
            profile = profile,
            subjects = subjects,
            topics = topics,
            studyLogs = logs,
            companionMessages = messages,
            activityEvents = activityEvents,
            appRules = appRules,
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
            analytics = analytics,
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
        val lagging = data.analytics.trendReport.laggingSubjects.joinToString("; ") {
            "${it.subjectName} (-${it.deficitMinutes}m behind pace)"
        }.ifBlank { "None" }

        val recentSetbacks = data.setbackLogs.take(3).joinToString("; ") { log ->
            "${log.dateKey} ${log.subjectName} (${log.focusOutcome}, ${log.distractionMinutes}m distracted)"
        }.ifBlank { "None logged." }

        val verifiedMin = data.analytics.verifiedStudyMinutesWeek
        val manualMin = data.analytics.manualStudyMinutesWeek

        return """
            Learner: ${data.profile.displayName} (Companion: ${data.profile.companionName})
            Today (${data.todayDayKey.fullLabel}, ${DateUtils.todayDateKey()}): ${data.todayStudiedMinutes} / ${data.todayTargetMinutes}m studied
            Streak: ${data.currentStreakDays} day(s) | 7d consistency: ${data.analytics.trendReport.consistency7DayPercent}% | 30d consistency: ${data.analytics.trendReport.consistency30DayPercent}%
            Trend: ${data.analytics.trendReport.trendDirection.label} (${data.analytics.trendReport.weeklyDeltaPercent}% vs prior 7d) | Consecutive missed days: ${data.analytics.trendReport.consecutiveMissedTargetDays}
            This week verified focus/timer: ${verifiedMin}m | Manual self-logged: ${manualMin}m | Distractions logged: ${data.totalDistractionMinutesThisWeek}m | Device tracked distractions: ${data.analytics.deviceDistractionMinutesWeek}m
            Lagging subjects: $lagging
            Topics done overall: ${data.completedTopicsCount}/${data.totalTopicsCount}
            Weekly subjects:
            $subjectLines
            Today's planned topics:
            $todayTopicLines
            Recent setbacks: $recentSetbacks
        """.trimIndent()
    }

    fun maybeGenerateInitialHomeNudge(data: StudyDashboardData) {
        if (hasAutoGeneratedHomeNudge || _homeAiState.value !is AiStreamState.Idle) return
        hasAutoGeneratedHomeNudge = true
        refreshHomeNudge(data, forceRefresh = false)
    }

    fun refreshHomeNudge(data: StudyDashboardData, forceRefresh: Boolean = true) {
        val contextSummary = buildAcademicContextSummary(data)
        val contextHash = AiGuardPolicy.hashContext(contextSummary)
        val cached = aiGuard?.getCachedHomeNudge(contextHash)
        if (!forceRefresh && !cached.isNullOrBlank()) {
            _homeAiState.value = AiStreamState.Success(cached)
            return
        }

        val dailyLimit = data.profile.aiDailyCallLimit.toInt()
        val guardCheck = aiGuard?.checkAllowed(
            featureKey = "home",
            dailyLimit = dailyLimit,
            bypassCooldown = !forceRefresh
        )
        if (guardCheck != null && guardCheck.isFailure) {
            if (!cached.isNullOrBlank()) {
                _homeAiState.value = AiStreamState.Success(cached)
            } else {
                _homeAiState.value = AiStreamState.Error(guardCheck.exceptionOrNull()?.message ?: "AI cooldown active.")
            }
            return
        }

        val intensity = PersonalityIntensity.fromWire(data.profile.personalityIntensity)
        viewModelScope.launch {
            _homeAiState.value = AiStreamState.Loading
            try {
                val result = aiService.streamDailyNudge(
                    academicContext = contextSummary,
                    intensity = intensity,
                    companionName = data.profile.companionName
                ) { partial ->
                    _homeAiState.value = AiStreamState.Streaming(partial)
                }
                if (result.isNotBlank()) {
                    aiGuard?.saveHomeNudgeCache(contextHash, result)
                    aiGuard?.recordSuccess("home")
                    _aiGuardSnapshot.value = aiGuard?.snapshot(dailyLimit)
                    _homeAiState.value = AiStreamState.Success(result)
                } else {
                    _homeAiState.value = AiStreamState.Error("${data.profile.companionName} returned an empty message.")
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
        val dailyLimit = data.profile.aiDailyCallLimit.toInt()
        val guardCheck = aiGuard?.checkAllowed("chat", dailyLimit)
        if (guardCheck != null && guardCheck.isFailure) {
            _actionBanner.value = guardCheck.exceptionOrNull()?.message ?: "Rate limit reached."
            return
        }

        val contextSummary = buildAcademicContextSummary(data)
        val history = data.companionMessages
        val intensity = PersonalityIntensity.fromWire(data.profile.personalityIntensity)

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
                val reply = when (messageType) {
                    MessageType.MOTIVATION -> aiService.streamMotivation(
                        academicContext = contextSummary,
                        intensity = intensity,
                        companionName = data.profile.companionName
                    ) { _companionAiState.value = AiStreamState.Streaming(it) }

                    MessageType.WEEKLY_ANALYSIS -> aiService.streamWeeklyAnalysis(
                        academicContext = contextSummary,
                        intensity = intensity,
                        companionName = data.profile.companionName
                    ) { _companionAiState.value = AiStreamState.Streaming(it) }

                    else -> aiService.streamChatReply(
                        academicContext = contextSummary,
                        recentMessages = history,
                        userPrompt = cleanText,
                        intensity = intensity,
                        companionName = data.profile.companionName
                    ) { _companionAiState.value = AiStreamState.Streaming(it) }
                }

                if (reply.isNotBlank()) {
                    aiGuard?.recordSuccess("chat")
                    _aiGuardSnapshot.value = aiGuard?.snapshot(dailyLimit)
                    repository.saveCompanionMessage(
                        sender = MessageSender.COMPANION,
                        message = reply,
                        mood = data.recommendedMood,
                        messageType = messageType
                    )
                    _companionAiState.value = AiStreamState.Idle
                } else {
                    _companionAiState.value = AiStreamState.Error("${data.profile.companionName} returned an empty reply.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Companion chat timed out", e)
                _companionAiState.value = AiStreamState.Error("Response timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Companion chat failed", e)
                _companionAiState.value = AiStreamState.Error(e.localizedMessage ?: "Failed to connect to Gemini AI.")
            }
        }
    }

    fun startNightlyCheckIn(data: StudyDashboardData) {
        runCompanionAction(
            data = data,
            featureKey = "chat",
            messageType = MessageType.CHECK_IN,
            mood = data.recommendedMood
        ) { ctx, intensity, name, onChunk ->
            aiService.streamNightlyCheckIn(ctx, intensity, name, onChunk)
        }
    }

    fun requestWeeklyAnalysis(data: StudyDashboardData) {
        runCompanionAction(
            data = data,
            featureKey = "weekly",
            messageType = MessageType.WEEKLY_ANALYSIS,
            mood = CompanionMood.THINKING
        ) { ctx, intensity, name, onChunk ->
            aiService.streamWeeklyAnalysis(ctx, intensity, name, onChunk)
        }
    }

    private fun runCompanionAction(
        data: StudyDashboardData,
        featureKey: String,
        messageType: MessageType,
        mood: CompanionMood,
        runner: suspend (String, PersonalityIntensity, String, (String) -> Unit) -> String
    ) {
        val dailyLimit = data.profile.aiDailyCallLimit.toInt()
        val guardCheck = aiGuard?.checkAllowed(featureKey, dailyLimit)
        if (guardCheck != null && guardCheck.isFailure) {
            _actionBanner.value = guardCheck.exceptionOrNull()?.message ?: "Cooldown active."
            return
        }
        val contextSummary = buildAcademicContextSummary(data)
        val intensity = PersonalityIntensity.fromWire(data.profile.personalityIntensity)
        val recentTexts = data.companionMessages.map { it.message }

        viewModelScope.launch {
            _companionAiState.value = AiStreamState.Loading
            try {
                val reply = runner(contextSummary, intensity, data.profile.companionName) { partial ->
                    _companionAiState.value = AiStreamState.Streaming(partial)
                }
                if (reply.isNotBlank() && !AiGuardPolicy.isDuplicateMessage(reply, recentTexts)) {
                    aiGuard?.recordSuccess(featureKey)
                    _aiGuardSnapshot.value = aiGuard?.snapshot(dailyLimit)
                    repository.saveCompanionMessage(
                        sender = MessageSender.COMPANION,
                        message = reply,
                        mood = mood,
                        messageType = messageType
                    )
                    _companionAiState.value = AiStreamState.Idle
                } else if (reply.isNotBlank()) {
                    _companionAiState.value = AiStreamState.Idle
                    _actionBanner.value = "Same check-in already posted recently."
                } else {
                    _companionAiState.value = AiStreamState.Error("Companion returned empty text.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Companion action timed out", e)
                _companionAiState.value = AiStreamState.Error("Request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Companion action failed", e)
                _companionAiState.value = AiStreamState.Error(e.localizedMessage ?: "Unable to connect to Gemini AI.")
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

    // --- Persistent Focus Session Timer ---

    private suspend fun restorePersistedFocusSessionIfAny() {
        val loaded = timerPersistence?.loadActiveOrPaused() ?: return
        persistedSession = loaded
        val elapsed = loaded.computeElapsedSeconds()
        _focusState.value = FocusSessionState(
            sessionId = loaded.sessionId,
            isActive = true,
            isRunning = loaded.status == FocusSessionStatus.ACTIVE,
            status = loaded.status,
            subjectId = loaded.subjectId,
            subjectName = loaded.subjectName,
            topicTitle = loaded.topicTitle,
            targetMinutes = loaded.targetMinutes,
            elapsedSeconds = elapsed,
            distractionMinutes = loaded.distractionMinutes
        )
        if (loaded.status == FocusSessionStatus.ACTIVE) {
            platformBridge.armFocusShield(loaded.subjectName, loaded.targetMinutes, latestRules)
            startTimerLoop()
        }
    }

    fun openFocusSession(
        subjectId: String,
        subjectName: String,
        topicTitle: String = "",
        targetMinutes: Int = 25
    ) {
        timerJob?.cancel()
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val sessionId = "focus_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val cleanSubject = subjectName.ifBlank { "General Study" }
        val cleanTarget = targetMinutes.coerceIn(5, 180)

        val session = PersistedFocusSession(
            sessionId = sessionId,
            subjectId = subjectId.ifBlank { "general_focus" },
            subjectName = cleanSubject,
            topicTitle = topicTitle,
            targetMinutes = cleanTarget,
            status = FocusSessionStatus.ACTIVE,
            accumulatedSeconds = 0L,
            runAnchorElapsedMs = nowElapsed,
            runAnchorWallMs = nowWall,
            distractionMinutes = 0,
            startedEpochMs = nowWall,
            targetNotified = false
        )
        persistedSession = session
        _focusState.value = FocusSessionState(
            sessionId = sessionId,
            isActive = true,
            isRunning = true,
            status = FocusSessionStatus.ACTIVE,
            subjectId = session.subjectId,
            subjectName = cleanSubject,
            topicTitle = topicTitle,
            targetMinutes = cleanTarget,
            elapsedSeconds = 0L,
            distractionMinutes = 0
        )

        platformBridge.armFocusShield(cleanSubject, cleanTarget, latestRules)
        refreshPlatformStatus()
        viewModelScope.launch {
            timerPersistence?.save(session)
            repository.upsertActiveFocusSession(
                ActiveFocusSessionRecord(
                    sessionId = sessionId,
                    subjectId = session.subjectId,
                    subjectName = cleanSubject,
                    topicTitle = topicTitle,
                    targetMinutes = cleanTarget.toLong(),
                    status = FocusSessionStatus.ACTIVE.name,
                    source = ActivityEventSource.FOCUS_TIMER.name,
                    accumulatedSeconds = 0L,
                    distractionMinutes = 0L,
                    startedEpochMs = nowWall,
                    deviceId = deviceId
                )
            )
        }
        startTimerLoop()
    }

    fun toggleFocusRunning() {
        val active = persistedSession ?: return
        val next = if (active.status == FocusSessionStatus.ACTIVE) {
            timerJob?.cancel()
            platformBridge.disarmFocusShield()
            active.pause()
        } else {
            platformBridge.armFocusShield(active.subjectName, active.targetMinutes, latestRules)
            active.resume()
        }
        persistedSession = next
        _focusState.value = _focusState.value.copy(
            isRunning = next.status == FocusSessionStatus.ACTIVE,
            status = next.status,
            elapsedSeconds = next.computeElapsedSeconds()
        )
        refreshPlatformStatus()
        viewModelScope.launch {
            timerPersistence?.save(next)
            repository.upsertActiveFocusSession(
                ActiveFocusSessionRecord(
                    sessionId = next.sessionId,
                    subjectId = next.subjectId,
                    subjectName = next.subjectName,
                    topicTitle = next.topicTitle,
                    targetMinutes = next.targetMinutes.toLong(),
                    status = next.status.name,
                    source = ActivityEventSource.FOCUS_TIMER.name,
                    accumulatedSeconds = next.accumulatedSeconds,
                    distractionMinutes = next.distractionMinutes.toLong(),
                    startedEpochMs = next.startedEpochMs,
                    deviceId = deviceId
                )
            )
        }
        if (next.status == FocusSessionStatus.ACTIVE) startTimerLoop()
    }

    fun addFocusDistractionMinute(minutes: Int = 1) {
        val active = persistedSession ?: return
        val updatedDistraction = (active.distractionMinutes + minutes).coerceIn(0, 360)
        val next = active.copy(distractionMinutes = updatedDistraction)
        persistedSession = next
        _focusState.update { it.copy(distractionMinutes = updatedDistraction) }
        viewModelScope.launch { timerPersistence?.save(next) }
    }

    fun cancelFocusSession() {
        val activeId = persistedSession?.sessionId ?: _focusState.value.sessionId
        timerJob?.cancel()
        persistedSession = null
        platformBridge.disarmFocusShield()
        _focusState.value = FocusSessionState()
        refreshPlatformStatus()
        viewModelScope.launch {
            timerPersistence?.clear()
            if (activeId.isNotBlank()) {
                repository.deleteActiveFocusSession(activeId)
            }
        }
        _actionBanner.value = "Focus session cancelled. No study time logged."
    }

    fun finishAndSaveFocusSession(
        outcome: FocusOutcome,
        finalStatus: FocusSessionStatus,
        reflectionNote: String
    ) {
        if (finalStatus == FocusSessionStatus.CANCELLED) {
            cancelFocusSession()
            return
        }
        val active = persistedSession
        timerJob?.cancel()
        platformBridge.disarmFocusShield()

        val current = _focusState.value
        val exactSeconds = active?.computeElapsedSeconds() ?: current.elapsedSeconds
        // Never round 1s up to 1m: keep exact durationSeconds and whole elapsed minutes
        val elapsedMinutes = PersistedFocusSession.wholeMinutesFromSeconds(exactSeconds)
        val subjectId = current.subjectId.ifBlank { "general_focus" }
        val subjectName = current.subjectName.ifBlank { "Focused Study" }
        val sessionId = current.sessionId
        persistedSession = null
        _focusState.value = FocusSessionState()
        refreshPlatformStatus()

        viewModelScope.launch {
            timerPersistence?.clear()
            if (sessionId.isNotBlank()) {
                repository.deleteActiveFocusSession(sessionId)
            }
            if (exactSeconds < 1L) {
                _actionBanner.value = "Session ended under 1 second; nothing logged."
                return@launch
            }
            val result = repository.recordStudyLog(
                subjectId = subjectId,
                subjectName = subjectName,
                topicTitle = current.topicTitle,
                dateKey = DateUtils.todayDateKey(),
                studiedMinutes = elapsedMinutes,
                distractionMinutes = current.distractionMinutes,
                focusOutcome = outcome,
                reflectionNote = reflectionNote,
                durationSeconds = exactSeconds,
                source = ActivityEventSource.FOCUS_TIMER,
                status = finalStatus,
                sessionId = sessionId,
                deviceId = deviceId
            )
            if (result.isFailure) {
                _actionBanner.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to save study log."
            } else {
                _manualMoodOverride.value = if (outcome == FocusOutcome.COMPLETED) {
                    CompanionMood.CELEBRATING
                } else {
                    CompanionMood.DISAPPOINTED
                }
                val timeDesc = if (elapsedMinutes > 0) "${elapsedMinutes}m" else "${exactSeconds}s"
                _actionBanner.value = "Logged $timeDesc (${finalStatus.name.lowercase()}) for $subjectName."
            }
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val active = persistedSession ?: break
                if (active.status != FocusSessionStatus.ACTIVE) break
                val elapsed = active.computeElapsedSeconds()
                _focusState.update { state ->
                    if (state.isActive && state.isRunning) {
                        state.copy(elapsedSeconds = elapsed)
                    } else {
                        state
                    }
                }
                val targetSec = active.targetMinutes * 60L
                if (!active.targetNotified && elapsed >= targetSec) {
                    val marked = active.copy(targetNotified = true)
                    persistedSession = marked
                    timerPersistence?.save(marked)
                    val cName = latestProfile?.companionName ?: "NOVA"
                    platformBridge.postFocusTargetComplete(cName, active.subjectName, active.targetMinutes)
                }
            }
        }
    }

    // --- Weekly Planner, Rules & Settings Mutations ---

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
                reflectionNote = reflectionNote,
                durationSeconds = studiedMinutes.coerceAtLeast(0) * 60L,
                source = ActivityEventSource.MANUAL,
                status = FocusSessionStatus.COMPLETED,
                deviceId = deviceId
            )
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Could not record session."
            } else {
                _actionBanner.value = "Logged ${studiedMinutes}m manual session."
            }
        }
    }

    fun saveAppRule(
        packageOrDomain: String,
        displayLabel: String,
        platform: DevicePlatform,
        category: ActivityCategory,
        shieldBlocked: Boolean
    ) {
        viewModelScope.launch {
            val res = repository.upsertAppRule(packageOrDomain, displayLabel, platform, category, shieldBlocked)
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Could not save app rule."
            } else {
                _actionBanner.value = "Saved rule for $displayLabel."
            }
        }
    }

    fun deleteAppRule(ruleId: String) {
        viewModelScope.launch {
            val res = repository.deleteAppRule(ruleId)
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Could not delete rule."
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
        activityMonitorHookEnabled: Boolean,
        personalityIntensity: PersonalityIntensity,
        notificationIntensity: NotificationIntensity,
        morningReminderHour: Int,
        quietHoursStartHour: Int,
        quietHoursEndHour: Int,
        weeklyReportEnabled: Boolean,
        distractionAlertsEnabled: Boolean,
        reducedMotionEnabled: Boolean,
        aiDailyCallLimit: Int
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
                activityMonitorHookEnabled = activityMonitorHookEnabled,
                personalityIntensity = personalityIntensity,
                notificationIntensity = notificationIntensity,
                morningReminderHour = morningReminderHour,
                quietHoursStartHour = quietHoursStartHour,
                quietHoursEndHour = quietHoursEndHour,
                weeklyReportEnabled = weeklyReportEnabled,
                distractionAlertsEnabled = distractionAlertsEnabled,
                reducedMotionEnabled = reducedMotionEnabled,
                aiDailyCallLimit = aiDailyCallLimit
            )
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save settings."
            } else {
                platformBridge.configureShieldMaster(appBlockHookEnabled, latestRules)
                platformBridge.syncMonitoringWorker(activityMonitorHookEnabled)
                refreshPlatformStatus(latestProfile, latestRules)
                repository.upsertDeviceRegistration(
                    deviceId = deviceId,
                    deviceName = timerPersistence?.getDeviceDisplayName() ?: "Android Tablet",
                    monitoringEnabled = activityMonitorHookEnabled,
                    shieldEnabled = appBlockHookEnabled
                )
                _actionBanner.value = "Preferences synced."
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
