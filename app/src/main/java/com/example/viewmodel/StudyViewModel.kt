package com.example.viewmodel

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiGuardPolicy
import com.example.ai.AiGuardSnapshot
import com.example.ai.AiUsageGuard
import com.example.ai.SproutAiService
import com.example.alarm.WakeAlarmConfig
import com.example.alarm.WakeAlarmConfigStore
import com.example.alarm.WakeAlarmScheduler
import com.example.core.DateUtils
import com.example.core.FocusTimerPersistence
import com.example.core.FullProgressAnalytics
import com.example.core.PersistedFocusSession
import com.example.core.ProgressAnalyticsEngine
import com.example.data.AcademicMemoryRepository
import com.example.data.CachedAcademicSnapshot
import com.example.data.LocalAcademicCache
import com.example.data.LocalPseudoRivalCache
import com.example.data.PseudoRivalRepository
import com.example.data.StudyRepository
import com.example.integrations.AndroidPlatformIntegrationManager
import com.example.integrations.NoOpPlatformIntegrationBridge
import com.example.integrations.PlatformIntegrationBridge
import com.example.model.AcademicRecord
import com.example.model.AcademicValidation
import com.example.model.AccountabilityMode
import com.example.model.ActiveFocusSessionRecord
import com.example.model.ActivityCategory
import com.example.model.ActivityEvent
import com.example.model.ActivityEventSource
import com.example.model.AiStreamState
import com.example.model.AppClassificationRule
import com.example.model.AppLanguage
import com.example.model.CompanionMessage
import com.example.model.CompanionMood
import com.example.model.DailySummaryRecord
import com.example.model.DayOfWeekKey
import com.example.model.DevicePlatform
import com.example.model.FocusOutcome
import com.example.model.FocusSessionStatus
import com.example.model.MemoryCategory
import com.example.model.MemorySource
import com.example.model.MessageSender
import com.example.model.MessageType
import com.example.model.NotificationIntensity
import com.example.model.OnboardingSubmission
import com.example.model.PersonalMemory
import com.example.model.PersonalityIntensity
import com.example.model.PseudoRivalProfile
import com.example.model.StudyLog
import com.example.model.StudySubject
import com.example.model.StudyTopic
import com.example.model.SyncStatus
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.monitoring.LocalAppUsageSummary
import com.example.monitoring.UsageMonitorSnapshot
import com.example.notifications.NotificationPreferencesCache
import com.example.notifications.NovaNotificationType
import com.example.planner.ParsedSubjectSpec
import com.example.planner.ParsedTopicSpec
import com.example.shield.FocusShieldStatusMode
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaAppEvent
import com.example.ui.components.NovaFullScreenScene
import com.example.ui.components.NovaReactionResolver
import com.example.ui.components.NovaReactionState
import com.example.ui.components.NovaSceneType
import com.example.ui.components.toCompanionMood
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    val recommendedMood: CompanionMood,
    val recommendedNovaState: NovaAnimState = NovaAnimState.IDLE,
    val daysSinceLastStudyLog: Int = 0,
    val memories: List<PersonalMemory> = emptyList(),
    val academicRecords: List<AcademicRecord> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
    val profileCompletenessPercent: Int = 0
)

class StudyViewModel(
    private val repository: StudyRepository,
    private val aiService: SproutAiService,
    private val currentUserId: String,
    private val defaultDisplayName: String,
    private val timerPersistence: FocusTimerPersistence? = null,
    private val aiGuard: AiUsageGuard? = null,
    val platformBridge: PlatformIntegrationBridge = NoOpPlatformIntegrationBridge(),
    private val academicRepo: AcademicMemoryRepository? = null,
    private val academicCache: LocalAcademicCache? = null,
    private val pseudoRivalRepo: PseudoRivalRepository? = null,
    private val pseudoRivalCache: LocalPseudoRivalCache? = null,
    private val wakeAlarmStore: WakeAlarmConfigStore? = null,
    private val wakeAlarmDb: FirebaseFirestore? = null
) : ViewModel() {

    companion object {
        private const val TAG = "StudyViewModel"
        private const val STOP_TIMEOUT_MS = 5000L

        fun formatAcademicContextSummary(data: StudyDashboardData): String {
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

            val confirmedMemoryLines = data.memories
                .filter { it.confirmedByUser && it.active }
                .take(10)
                .joinToString("\n") { "- [${it.category}] ${it.title}: ${it.content}" }
                .ifBlank { "No confirmed Know Me notes saved yet." }

            val recordLines = data.academicRecords
                .take(6)
                .joinToString("\n") { "- ${it.examDateKey} ${it.subjectName} (${it.examTitle}): ${it.marks}/${it.maxMarks} [${it.grade}]" }
                .ifBlank { "No exam records logged yet." }

            val p = data.profile
            return """
                Learner: ${p.displayName} (Companion: ${p.companionName}, Language: ${p.preferredLanguage}, Mode: ${p.accountabilityMode})
                Academic Identity: ${p.country} • ${p.academicLevel} ${p.academicGroup} ${p.examYear} • Board: ${p.educationBoard} • College: ${p.collegeName.ifBlank { "Not specified" }}
                Main Target: ${p.mainAcademicTarget.ifBlank { "Not set" }} | Admission Goal: ${p.admissionGoal.ifBlank { "Not set" }} | Schedule: ${p.collegeScheduleSummary.ifBlank { "Not set" }}
                Today (${data.todayDayKey.fullLabel}, ${DateUtils.todayDateKey()}): ${data.todayStudiedMinutes} / ${data.todayTargetMinutes}m studied
                Streak: ${data.currentStreakDays} day(s) | 7d consistency: ${data.analytics.trendReport.consistency7DayPercent}% | 30d consistency: ${data.analytics.trendReport.consistency30DayPercent}%
                Trend: ${data.analytics.trendReport.trendDirection.label} (${data.analytics.trendReport.weeklyDeltaPercent}% vs prior 7d) | Consecutive missed days: ${data.analytics.trendReport.consecutiveMissedTargetDays}
                This week verified focus/timer: ${verifiedMin}m | Manual self-logged: ${manualMin}m | Distractions logged: ${data.totalDistractionMinutesThisWeek}m | Device tracked distractions: ${data.analytics.deviceDistractionMinutesWeek}m
                Lagging subjects: $lagging
                Topics done overall: ${data.completedTopicsCount}/${data.totalTopicsCount}
                Confirmed Know Me Memories:
                $confirmedMemoryLines
                Recent Academic Records:
                $recordLines
                Weekly subjects:
                $subjectLines
                Today's planned topics:
                $todayTopicLines
                Recent setbacks: $recentSetbacks
            """.trimIndent()
        }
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

    private val academicStreams = combine(
        academicRepo?.observeMemories(currentUserId) ?: flowOf(emptyList()),
        academicRepo?.observeAcademicRecords(currentUserId) ?: flowOf(emptyList()),
        academicCache?.observeSnapshot(currentUserId) ?: flowOf(CachedAcademicSnapshot())
    ) { memories, records, cached ->
        AcademicBundle(memories, records, cached)
    }

    val dashboardState: StateFlow<UiState<StudyDashboardData>> = combine(
        coreStreams,
        repository.observeActivityEvents(currentUserId),
        repository.observeAppRules(currentUserId),
        academicStreams
    ) { core, events, rules, academic ->
        val cachedProfile = academic.cached.profile
        val baseProfile = core.profile ?: cachedProfile ?: UserProfile(
            userId = currentUserId,
            displayName = defaultDisplayName.ifBlank { "Learner" }
        )
        val mergedProfile = if (
            cachedProfile != null &&
            (academic.cached.syncStatus == SyncStatus.PENDING_SYNC || academic.cached.syncStatus == SyncStatus.SYNC_FAILED)
        ) {
            baseProfile.copy(
                displayName = cachedProfile.displayName,
                collegeName = cachedProfile.collegeName,
                educationBoard = cachedProfile.educationBoard,
                examYear = cachedProfile.examYear,
                mainAcademicTarget = cachedProfile.mainAcademicTarget,
                admissionGoal = cachedProfile.admissionGoal,
                collegeScheduleSummary = cachedProfile.collegeScheduleSummary,
                preferredLanguage = cachedProfile.preferredLanguage,
                accountabilityMode = cachedProfile.accountabilityMode,
                onboardingCompleted = cachedProfile.onboardingCompleted
            )
        } else {
            baseProfile
        }
        val effectiveMemories = academic.memories.ifEmpty { academic.cached.memories }
        val effectiveRecords = academic.records.ifEmpty { academic.cached.records }
        val effectiveSync = if (core.profile != null && academic.cached.syncStatus == SyncStatus.LOCAL_ONLY) {
            SyncStatus.SYNCED
        } else {
            academic.cached.syncStatus
        }
        buildDashboardData(
            profile = mergedProfile,
            subjects = core.subjects,
            topics = core.topics,
            logs = core.logs,
            messages = core.messages,
            activityEvents = events,
            appRules = rules,
            memories = effectiveMemories,
            academicRecords = effectiveRecords,
            syncStatus = effectiveSync
        )
    }
        .flowOn(Dispatchers.Default)
        .asUiState("Failed to sync your study workspace.")

    private data class CoreDataBundle(
        val profile: UserProfile?,
        val subjects: List<StudySubject>,
        val topics: List<StudyTopic>,
        val logs: List<StudyLog>,
        val messages: List<CompanionMessage>
    )

    private data class AcademicBundle(
        val memories: List<PersonalMemory>,
        val records: List<AcademicRecord>,
        val cached: CachedAcademicSnapshot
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

    private val _novaReactionState = MutableStateFlow(
        NovaReactionState(
            activeState = NovaAnimState.GREETING,
            baselineState = NovaAnimState.IDLE,
            caption = "Hey! Ready for a focused session?",
            isTransient = true
        )
    )
    val novaReactionState: StateFlow<NovaReactionState> = _novaReactionState.asStateFlow()

    private val _activeFullScreenScene = MutableStateFlow<NovaFullScreenScene?>(null)
    val activeFullScreenScene: StateFlow<NovaFullScreenScene?> = _activeFullScreenScene.asStateFlow()

    val pseudoRivalsState: StateFlow<List<PseudoRivalProfile>> = combine(
        pseudoRivalRepo?.observePseudoRivals(currentUserId) ?: flowOf(emptyList()),
        pseudoRivalCache?.observeRivals(currentUserId) ?: flowOf(emptyList())
    ) { remote, local ->
        remote.ifEmpty { local }
    }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Pseudo rivals flow error: ${error.message}")
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    private val _fallbackWakeAlarm = MutableStateFlow(WakeAlarmConfig())
    val wakeAlarmState: StateFlow<WakeAlarmConfig> = wakeAlarmStore?.configFlow ?: _fallbackWakeAlarm.asStateFlow()

    private val _wakeAlarmAiGenerating = MutableStateFlow(false)
    val wakeAlarmAiGenerating: StateFlow<Boolean> = _wakeAlarmAiGenerating.asStateFlow()

    private var timerJob: Job? = null
    private var transientReactionJob: Job? = null
    private var platformRefreshJob: Job? = null
    private var sideEffectSyncJob: Job? = null
    @Volatile private var persistedSession: PersistedFocusSession? = null
    @Volatile private var deviceId: String = "android_device"
    private var hasAutoGeneratedHomeNudge = false
    @Volatile private var hasEvaluatedLaunchInactivity = false
    private var abandonedDateKey: String = DateUtils.todayDateKey()
    @Volatile private var latestRules: List<AppClassificationRule> = emptyList()
    @Volatile private var latestProfile: UserProfile? = null
    @Volatile private var latestDashboard: StudyDashboardData? = null
    @Volatile private var lastNotifSyncCache: NotificationPreferencesCache? = null
    @Volatile private var lastShieldConfigState: Pair<Boolean, List<AppClassificationRule>>? = null

    init {
        emitNovaEvent(NovaAppEvent.APP_OPENED)
        viewModelScope.launch(Dispatchers.IO) {
            deviceId = timerPersistence?.getOrCreateDeviceId() ?: "android_device"
            repository.ensureUserProfile(defaultDisplayName)
            restorePersistedFocusSessionIfAny()
            refreshPlatformStatusInternal(latestProfile, latestRules)
        }
    }

    fun clearBanner() {
        _actionBanner.value = null
    }

    fun cycleCompanionMoodPreview() {
        onNovaTapped()
    }

    fun onNovaTapped() {
        val current = _novaReactionState.value
        val nextTapCount = current.tapCount + 1
        val trend = latestDashboard?.analytics?.trendReport?.trendDirection
            ?: com.example.core.TrendDirection.STEADY
        val outcome = NovaReactionResolver.resolveTapReaction(
            tapCount = nextTapCount,
            currentState = current.activeState,
            abandonedCountToday = current.abandonedFocusCountToday,
            trendDirection = trend
        )
        _manualMoodOverride.value = outcome.state.toCompanionMood()
        applyTransientReaction(
            targetState = outcome.state,
            caption = outcome.caption,
            durationMs = outcome.durationMs,
            tapCountOverride = nextTapCount
        )
    }

    fun emitNovaEvent(event: NovaAppEvent) {
        val today = DateUtils.todayDateKey()
        val current = _novaReactionState.value
        val abandonedToday = if (abandonedDateKey == today) current.abandonedFocusCountToday else 0
        if (abandonedDateKey != today) {
            abandonedDateKey = today
        }
        val nextAbandoned = if (event == NovaAppEvent.FOCUS_ABANDONED) abandonedToday + 1 else abandonedToday
        val dash = latestDashboard
        val isTargetMet = (dash?.todayStudiedMinutes ?: 0) >= (dash?.todayTargetMinutes ?: 120)
        val streakDays = dash?.currentStreakDays ?: 0
        val trend = dash?.analytics?.trendReport?.trendDirection ?: com.example.core.TrendDirection.STEADY

        val outcome = NovaReactionResolver.resolveEventReaction(
            event = event,
            abandonedCountToday = nextAbandoned,
            isTargetMet = isTargetMet,
            streakDays = streakDays,
            trendDirection = trend
        )
        applyTransientReaction(
            targetState = outcome.state,
            caption = outcome.caption,
            durationMs = outcome.durationMs,
            abandonedOverride = nextAbandoned
        )
    }

    private fun applyTransientReaction(
        targetState: NovaAnimState,
        caption: String,
        durationMs: Long,
        abandonedOverride: Int? = null,
        tapCountOverride: Int? = null
    ) {
        transientReactionJob?.cancel()
        val nextKey = _novaReactionState.value.reactionKey + 1L
        _novaReactionState.update { state ->
            state.copy(
                activeState = targetState,
                caption = caption,
                reactionKey = nextKey,
                isTransient = true,
                abandonedFocusCountToday = abandonedOverride ?: state.abandonedFocusCountToday,
                tapCount = tapCountOverride ?: state.tapCount
            )
        }
        transientReactionJob = viewModelScope.launch {
            delay(durationMs)
            _manualMoodOverride.value = null
            _novaReactionState.update { state ->
                if (state.reactionKey != nextKey) {
                    state
                } else {
                    val dash = latestDashboard
                    val baseline = dash?.recommendedNovaState ?: state.baselineState
                    val baseCaption = if (dash != null) {
                        NovaReactionResolver.resolveBaselineCaption(
                            state = baseline,
                            companionName = dash.profile.companionName,
                            todayStudiedMinutes = dash.todayStudiedMinutes,
                            todayTargetMinutes = dash.todayTargetMinutes,
                            trendDirection = dash.analytics.trendReport.trendDirection
                        )
                    } else {
                        "Ready when you are."
                    }
                    state.copy(
                        activeState = baseline,
                        baselineState = baseline,
                        caption = baseCaption,
                        isTransient = false
                    )
                }
            }
        }
    }

    fun refreshPlatformStatus(
        profile: UserProfile? = latestProfile,
        rules: List<AppClassificationRule> = latestRules
    ) {
        platformRefreshJob?.cancel()
        platformRefreshJob = viewModelScope.launch(Dispatchers.IO) {
            refreshPlatformStatusInternal(profile, rules)
        }
    }

    private fun refreshPlatformStatusInternal(
        profile: UserProfile?,
        rules: List<AppClassificationRule>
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

    private fun schedulePlatformSideEffectsAsync(
        notifCache: NotificationPreferencesCache,
        shieldMasterEnabled: Boolean,
        rules: List<AppClassificationRule>
    ) {
        val shieldTuple = shieldMasterEnabled to rules
        if (notifCache == lastNotifSyncCache && shieldTuple == lastShieldConfigState) return
        sideEffectSyncJob?.cancel()
        sideEffectSyncJob = viewModelScope.launch(Dispatchers.IO) {
            if (notifCache != lastNotifSyncCache) {
                platformBridge.syncNotifications(notifCache)
                lastNotifSyncCache = notifCache
            }
            if (shieldTuple != lastShieldConfigState) {
                platformBridge.configureShieldMaster(shieldMasterEnabled, rules)
                lastShieldConfigState = shieldTuple
            }
        }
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
        appRules: List<AppClassificationRule>,
        memories: List<PersonalMemory> = emptyList(),
        academicRecords: List<AcademicRecord> = emptyList(),
        syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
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

        val latestLogDateKey = logs.maxOfOrNull { it.dateKey }.orEmpty()
        val daysSinceLastStudyLog = if (latestLogDateKey.isNotBlank()) {
            DateUtils.daysBetweenDateKeys(latestLogDateKey, todayKey).coerceAtLeast(0)
        } else {
            0
        }

        val hour = DateUtils.currentHourOfDay()
        val focusNow = _focusState.value
        val recommendedNovaState = NovaReactionResolver.resolveBaselineState(
            isFocusRunning = focusNow.isRunning,
            isFocusActive = focusNow.isActive,
            focusDistractionMinutes = focusNow.distractionMinutes,
            todayStudiedMinutes = todayStudiedMinutes,
            todayTargetMinutes = todayTargetMinutes,
            todaySetbackOnly = todaySetbackOnly,
            consecutiveMissedTargetDays = analytics.trendReport.consecutiveMissedTargetDays,
            recoveryCountAfterSetbacks = analytics.trendReport.recoveryCountAfterSetbacks,
            trendDirection = analytics.trendReport.trendDirection,
            currentHourOfDay = hour,
            currentStreakDays = streak
        )
        val recommendedMood = recommendedNovaState.toCompanionMood()

        val notifCache = NotificationPreferencesCache(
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
        schedulePlatformSideEffectsAsync(notifCache, profile.appBlockHookEnabled, appRules)

        val completeness = AcademicValidation.computeProfileCompleteness(
            profile = profile,
            memories = memories,
            records = academicRecords,
            subjects = subjects
        )

        val result = StudyDashboardData(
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
            recommendedMood = recommendedMood,
            recommendedNovaState = recommendedNovaState,
            daysSinceLastStudyLog = daysSinceLastStudyLog,
            memories = memories,
            academicRecords = academicRecords,
            syncStatus = syncStatus,
            profileCompletenessPercent = completeness
        )
        latestDashboard = result

        val baselineCaption = NovaReactionResolver.resolveBaselineCaption(
            state = recommendedNovaState,
            companionName = profile.companionName,
            todayStudiedMinutes = todayStudiedMinutes,
            todayTargetMinutes = todayTargetMinutes,
            trendDirection = analytics.trendReport.trendDirection
        )
        _novaReactionState.update { state ->
            if (state.isTransient) {
                state.copy(baselineState = recommendedNovaState)
            } else {
                state.copy(
                    activeState = recommendedNovaState,
                    baselineState = recommendedNovaState,
                    caption = baselineCaption
                )
            }
        }

        if (!hasEvaluatedLaunchInactivity && logs.isNotEmpty()) {
            hasEvaluatedLaunchInactivity = true
            viewModelScope.launch(Dispatchers.Main.immediate) {
                when {
                    daysSinceLastStudyLog >= 2 -> emitNovaEvent(NovaAppEvent.RETURNED_AFTER_INACTIVITY)
                    analytics.trendReport.consecutiveMissedTargetDays >= 2 -> emitNovaEvent(NovaAppEvent.MISSED_TARGET)
                }
            }
        }

        return result
    }

    fun buildAcademicContextSummary(data: StudyDashboardData): String =
        formatAcademicContextSummary(data)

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
            emitNovaEvent(NovaAppEvent.AI_MESSAGE_SENT)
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
                    emitNovaEvent(NovaAppEvent.AI_REPLY_RECEIVED)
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
            emitNovaEvent(NovaAppEvent.AI_MESSAGE_SENT)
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
                    emitNovaEvent(NovaAppEvent.AI_REPLY_RECEIVED)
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
            withContext(Dispatchers.Main) {
                startTimerLoop()
            }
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
        emitNovaEvent(NovaAppEvent.FOCUS_STARTED)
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
        emitNovaEvent(
            if (next.status == FocusSessionStatus.ACTIVE) NovaAppEvent.FOCUS_STARTED else NovaAppEvent.FOCUS_PAUSED
        )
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
        if (updatedDistraction >= 3) {
            emitNovaEvent(NovaAppEvent.SHIELD_BLOCKED)
        }
        viewModelScope.launch { timerPersistence?.save(next) }
    }

    fun cancelFocusSession() {
        val activeId = persistedSession?.sessionId ?: _focusState.value.sessionId
        timerJob?.cancel()
        persistedSession = null
        platformBridge.disarmFocusShield()
        _focusState.value = FocusSessionState()
        refreshPlatformStatus()
        emitNovaEvent(NovaAppEvent.FOCUS_ABANDONED)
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
                val dash = latestDashboard
                val willMeetTarget = ((dash?.todayStudiedMinutes ?: 0) + elapsedMinutes.toInt()) >=
                    (dash?.todayTargetMinutes ?: 120)
                if (outcome == FocusOutcome.COMPLETED) {
                    emitNovaEvent(
                        if (willMeetTarget) NovaAppEvent.DAILY_TARGET_MET else NovaAppEvent.FOCUS_COMPLETED
                    )
                } else {
                    emitNovaEvent(NovaAppEvent.MISSED_TARGET)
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
            } else {
                emitNovaEvent(NovaAppEvent.WEEKLY_PLAN_SAVED)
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
            } else {
                emitNovaEvent(NovaAppEvent.WEEKLY_PLAN_SAVED)
            }
        }
    }

    fun saveParsedWeeklyPlan(
        newSubjects: List<ParsedSubjectSpec>,
        topics: List<ParsedTopicSpec>,
        existingSubjects: List<StudySubject>
    ) {
        if (newSubjects.isEmpty() && topics.isEmpty()) return
        viewModelScope.launch {
            val subjectIdByNormName = existingSubjects
                .associate { it.name.trim().lowercase() to it.id }
                .toMutableMap()

            var createdSubjectsCount = 0
            for (spec in newSubjects) {
                val key = spec.name.trim().lowercase()
                if (key.isBlank() || key in subjectIdByNormName) continue
                val res = repository.addSubject(
                    name = spec.name,
                    colorIndex = spec.colorIndex,
                    weeklyTargetHours = spec.weeklyTargetHours,
                    plannedDays = spec.plannedDays
                )
                val newId = res.getOrNull()
                if (!newId.isNullOrBlank()) {
                    subjectIdByNormName[key] = newId
                    createdSubjectsCount++
                }
            }

            var createdTopicsCount = 0
            for (topic in topics) {
                val resolvedSubjectId = topic.existingSubjectId?.takeIf { it.isNotBlank() }
                    ?: subjectIdByNormName[topic.subjectName.trim().lowercase()]
                    ?: continue
                val res = repository.addTopic(
                    subjectId = resolvedSubjectId,
                    chapterTitle = topic.chapterTitle,
                    topicTitle = topic.topicTitle,
                    dayOfWeek = topic.dayOfWeek,
                    estimatedMinutes = topic.estimatedMinutes
                )
                if (res.isSuccess) {
                    createdTopicsCount++
                }
            }

            if (createdSubjectsCount > 0 || createdTopicsCount > 0) {
                emitNovaEvent(NovaAppEvent.WEEKLY_PLAN_SAVED)
                _actionBanner.value = "Saved $createdSubjectsCount subjects & $createdTopicsCount topics."
            } else {
                _actionBanner.value = "Could not save parsed weekly plan."
            }
        }
    }

    fun toggleTopicCompleted(topic: StudyTopic) {
        val nextCompleted = !topic.completed
        viewModelScope.launch {
            val res = repository.toggleTopicCompleted(topic.id, nextCompleted)
            if (res.isFailure) {
                _actionBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Could not update task."
            } else if (nextCompleted) {
                emitNovaEvent(NovaAppEvent.TOPIC_COMPLETED)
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
                val dash = latestDashboard
                val willMeet = ((dash?.todayStudiedMinutes ?: 0) + studiedMinutes) >= (dash?.todayTargetMinutes ?: 120)
                if (outcome == FocusOutcome.COMPLETED) {
                    emitNovaEvent(if (willMeet) NovaAppEvent.DAILY_TARGET_MET else NovaAppEvent.FOCUS_COMPLETED)
                } else {
                    emitNovaEvent(NovaAppEvent.MISSED_TARGET)
                }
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
                emitNovaEvent(NovaAppEvent.WEEKLY_PLAN_SAVED)
                _actionBanner.value = "Starter sample subjects added."
            }
        }
    }

    // --- PART 1 Onboarding, Know Me Memories, Exam Records & Full-Screen Scenes ---

    fun showFullScreenScene(type: NovaSceneType, data: StudyDashboardData) {
        val cName = data.profile.companionName.ifBlank { "NOVA" }
        val lang = AppLanguage.fromWire(data.profile.preferredLanguage)
        val scene = when (type) {
            NovaSceneType.WELCOME -> NovaFullScreenScene(
                type = type,
                title = if (lang == AppLanguage.BN) "স্বাগতম, ${data.profile.displayName}!" else "Welcome back, ${data.profile.displayName}!",
                shortCaption = if (lang == AppLanguage.BN) "HSC 2027 প্রস্তুতি শুরু করি। আজকের লক্ষ্য ${data.todayTargetMinutes} মিনিট।" else "$cName is ready. Today's goal: ${data.todayTargetMinutes}m.",
                primaryActionLabel = if (lang == AppLanguage.BN) "ফোকাস শুরু" else "Start 25m Focus",
                secondaryActionLabel = if (lang == AppLanguage.BN) "এড়িয়ে যান" else "Skip"
            )
            NovaSceneType.ACHIEVEMENT -> NovaFullScreenScene(
                type = type,
                title = if (lang == AppLanguage.BN) "দারুণ অর্জন!" else "Victory Unlocked!",
                shortCaption = "${data.todayStudiedMinutes}m focused • ${data.currentStreakDays}-day streak.",
                primaryActionLabel = if (lang == AppLanguage.BN) "হোমে ফিরুন" else "Keep Momentum",
                secondaryActionLabel = if (lang == AppLanguage.BN) "বন্ধ করুন" else "Close"
            )
            NovaSceneType.DISAPPOINTMENT -> NovaFullScreenScene(
                type = type,
                title = if (lang == AppLanguage.BN) "সাবধান, লক্ষ্য পিছিয়ে পড়ছে!" else "Pace Slipped!",
                shortCaption = "${data.todayStudiedMinutes}/${data.todayTargetMinutes}m logged today. Reset with 15m now.",
                primaryActionLabel = if (lang == AppLanguage.BN) "১৫ মি. ফোকাস" else "15m Recovery Sprint",
                secondaryActionLabel = if (lang == AppLanguage.BN) "পরে" else "Dismiss"
            )
            NovaSceneType.MOTIVATION -> NovaFullScreenScene(
                type = type,
                title = if (lang == AppLanguage.BN) "HSC ২০২৭ বুস্ট!" else "Lock In Now",
                shortCaption = data.profile.admissionGoal.takeIf { it.isNotBlank() }?.let { "Target: $it. Earn every minute!" }
                    ?: "25 focused minutes right now beats 2 hours of regret tonight.",
                primaryActionLabel = if (lang == AppLanguage.BN) "ফোকাস শুরু" else "Start Focus Sprint",
                secondaryActionLabel = if (lang == AppLanguage.BN) "বন্ধ করুন" else "Close"
            )
            NovaSceneType.WEEKLY_REVIEW -> NovaFullScreenScene(
                type = type,
                title = if (lang == AppLanguage.BN) "সাপ্তাহিক রিপোর্ট" else "Weekly Check-In",
                shortCaption = "${data.totalStudiedMinutesThisWeek}m this week • ${data.analytics.trendReport.consistency7DayPercent}% consistency.",
                primaryActionLabel = if (lang == AppLanguage.BN) "চ্যাটে দেখুন" else "Ask NOVA in Chat",
                secondaryActionLabel = if (lang == AppLanguage.BN) "বন্ধ করুন" else "Close"
            )
            NovaSceneType.FRIDAY_EXAM -> NovaFullScreenScene(
                type = type,
                title = if (lang == AppLanguage.BN) "শুক্রবার চেক-ইন" else "Friday Exam Readiness",
                shortCaption = "PART 3 weekly accountability check-ins launch soon. Keep logging scores!",
                primaryActionLabel = if (lang == AppLanguage.BN) "পরীক্ষার ফল দেখুন" else "Open Exam Records",
                secondaryActionLabel = if (lang == AppLanguage.BN) "বন্ধ করুন" else "Close"
            )
        }
        _activeFullScreenScene.value = scene
    }

    fun dismissFullScreenScene() {
        _activeFullScreenScene.value = null
    }

    fun completeOnboarding(currentProfile: UserProfile, submission: OnboardingSubmission) {
        viewModelScope.launch {
            val res = academicRepo?.saveOnboardingProfile(currentProfile, submission)
                ?: Result.failure(IllegalStateException("Memory repository unavailable"))
            if (res.isFailure) {
                _actionBanner.value = "Saved locally — cloud sync pending."
            } else {
                _actionBanner.value = "Welcome aboard, ${submission.displayName}!"
            }
            // Optionally add selected starter HSC Science subjects if user currently has none
            if (submission.focusSubjectHints.isNotEmpty() && (latestDashboard?.subjects?.isEmpty() == true)) {
                submission.focusSubjectHints.take(5).forEachIndexed { idx, subjectName ->
                    repository.addSubject(
                        name = subjectName,
                        colorIndex = idx % 6,
                        weeklyTargetHours = 4.0,
                        plannedDays = listOf(DayOfWeekKey.SAT, DayOfWeekKey.MON, DayOfWeekKey.WED)
                    )
                }
            }
            emitNovaEvent(NovaAppEvent.SIGNED_IN)
        }
    }

    fun skipOnboarding(currentProfile: UserProfile) {
        val quick = OnboardingSubmission(
            displayName = currentProfile.displayName.ifBlank { defaultDisplayName },
            educationBoard = currentProfile.educationBoard.ifBlank { "Dhaka" },
            collegeName = currentProfile.collegeName,
            examYear = currentProfile.examYear.toInt().takeIf { it in 2025..2035 } ?: 2027,
            mainAcademicTarget = currentProfile.mainAcademicTarget,
            admissionGoal = currentProfile.admissionGoal,
            collegeScheduleSummary = currentProfile.collegeScheduleSummary,
            dailyTargetMinutes = currentProfile.dailyTargetMinutes.toInt().coerceIn(15, 360),
            weeklyTargetHours = currentProfile.weeklyTargetHours.toInt().coerceIn(1, 60),
            preferredLanguage = AppLanguage.fromWire(currentProfile.preferredLanguage),
            accountabilityMode = AccountabilityMode.fromWire(currentProfile.accountabilityMode)
        )
        completeOnboarding(currentProfile, quick)
    }

    fun setLanguageAndMode(profile: UserProfile, language: AppLanguage, mode: AccountabilityMode) {
        viewModelScope.launch {
            val res = academicRepo?.updateLanguageAndMode(profile, language, mode)
            if (res?.isFailure == true) {
                _actionBanner.value = "Updated offline cache — cloud sync pending."
            } else {
                _actionBanner.value = "${language.displayLabel} • ${mode.label}"
            }
        }
    }

    fun saveMemory(
        existingId: String = "",
        category: MemoryCategory,
        title: String,
        content: String,
        source: MemorySource = MemorySource.USER,
        confirmedByUser: Boolean = true
    ) {
        viewModelScope.launch {
            val res = academicRepo?.upsertMemory(
                existingId = existingId,
                category = category,
                title = title,
                content = content,
                source = source,
                confirmedByUser = confirmedByUser
            )
            _actionBanner.value = if (res?.isSuccess == true) {
                "Memory saved."
            } else {
                res?.exceptionOrNull()?.localizedMessage ?: "Saved offline (pending sync)."
            }
        }
    }

    fun confirmMemory(memory: PersonalMemory) {
        viewModelScope.launch {
            val res = academicRepo?.confirmMemory(memory)
            if (res?.isSuccess == true) {
                _actionBanner.value = "Confirmed for NOVA memory."
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            val res = academicRepo?.deleteMemory(memoryId)
            if (res?.isSuccess == true) {
                _actionBanner.value = "Memory removed."
            }
        }
    }

    fun saveAcademicRecord(
        existingId: String = "",
        examTitle: String,
        subjectName: String,
        examDateKey: String,
        marks: Double,
        maxMarks: Double,
        topicNotes: String
    ) {
        viewModelScope.launch {
            val res = academicRepo?.upsertAcademicRecord(
                existingId = existingId,
                examTitle = examTitle,
                subjectName = subjectName,
                examDateKey = examDateKey,
                marks = marks,
                maxMarks = maxMarks,
                topicNotes = topicNotes
            )
            _actionBanner.value = if (res?.isSuccess == true) {
                "Exam record saved."
            } else {
                res?.exceptionOrNull()?.localizedMessage ?: "Check exam marks & date."
            }
        }
    }

    fun deleteAcademicRecord(recordId: String) {
        viewModelScope.launch {
            val res = academicRepo?.deleteAcademicRecord(recordId)
            if (res?.isSuccess == true) {
                _actionBanner.value = "Exam record removed."
            }
        }
    }

    fun upsertPseudoRival(profile: PseudoRivalProfile) {
        viewModelScope.launch {
            val res = pseudoRivalRepo?.upsertRival(profile, pseudoRivalsState.value)
            _actionBanner.value = if (res?.isSuccess == true) {
                "${profile.displayName} saved to Reading Room."
            } else {
                res?.exceptionOrNull()?.localizedMessage ?: "Saved competitor locally."
            }
        }
    }

    fun togglePseudoRivalPaused(rival: PseudoRivalProfile) {
        viewModelScope.launch {
            val nextPaused = !rival.paused
            val res = pseudoRivalRepo?.setPaused(rival, nextPaused, pseudoRivalsState.value)
            if (res?.isSuccess == true || pseudoRivalCache != null) {
                _actionBanner.value = if (nextPaused) {
                    "${rival.displayName} paused."
                } else {
                    "${rival.displayName} resumed."
                }
            }
        }
    }

    fun resetPseudoRivalHistory(rival: PseudoRivalProfile) {
        viewModelScope.launch {
            val res = pseudoRivalRepo?.resetHistory(rival, pseudoRivalsState.value)
            if (res?.isSuccess == true || pseudoRivalCache != null) {
                _actionBanner.value = "History reset for ${rival.displayName}."
            }
        }
    }

    fun archivePseudoRival(rival: PseudoRivalProfile, archived: Boolean) {
        viewModelScope.launch {
            val res = pseudoRivalRepo?.setArchived(rival, archived, pseudoRivalsState.value)
            if (res?.isSuccess == true || pseudoRivalCache != null) {
                _actionBanner.value = if (archived) {
                    "${rival.displayName} archived."
                } else {
                    "${rival.displayName} restored."
                }
            }
        }
    }

    fun deletePseudoRival(rivalId: String) {
        viewModelScope.launch {
            val res = pseudoRivalRepo?.deleteRival(rivalId, pseudoRivalsState.value)
            if (res?.isSuccess == true || pseudoRivalCache != null) {
                _actionBanner.value = "Competitor removed."
            }
        }
    }

    fun addStarterPseudoRivals() {
        viewModelScope.launch {
            val res = pseudoRivalRepo?.addStarterRivals(pseudoRivalsState.value)
            val added = res?.getOrNull() ?: 0
            _actionBanner.value = if (added > 0) {
                "Added $added sample AI competitors."
            } else {
                "Sample AI competitors are already in your room."
            }
        }
    }

    // --- PART 2 Wake-Up Alarm Settings, Lifecycle Sync & Cached AI Messages ---

    fun syncWakeAlarmOnResume(context: Context) {
        val store = wakeAlarmStore ?: return
        val current = store.reloadFromPrefs()
        if (current.enabled) {
            WakeAlarmScheduler.syncAndPersist(context, store, current)
        }
    }

    fun updateWakeAlarmConfig(
        context: Context,
        showSavedBanner: Boolean = false,
        transform: (WakeAlarmConfig) -> WakeAlarmConfig
    ) {
        val store = wakeAlarmStore
        val current = store?.loadSync() ?: _fallbackWakeAlarm.value
        val updated = transform(current).copy(primaryDeviceId = deviceId)
        if (store != null) {
            store.saveSync(updated)
            val res = WakeAlarmScheduler.syncAndPersist(context, store, updated)
            if (showSavedBanner) {
                _actionBanner.value = when {
                    !updated.enabled -> "Wake alarm disabled."
                    res.exactUsed -> "Exact wake alarm scheduled for ${updated.formattedTime()}."
                    else -> "Inexact wake alarm scheduled (grant Exact Alarm access for precise timing)."
                }
            }
            val db = wakeAlarmDb
            if (db != null) {
                viewModelScope.launch(Dispatchers.IO) {
                    store.syncToFirestore(db, store.loadSync())
                }
            }
        } else {
            _fallbackWakeAlarm.value = updated
        }
    }

    fun toggleFavoriteWakeMessage(messageId: String) {
        val store = wakeAlarmStore ?: return
        val current = store.loadSync()
        val nextFavs = if (messageId in current.favoriteMessageIds) {
            current.favoriteMessageIds - messageId
        } else {
            current.favoriteMessageIds + messageId
        }
        store.saveSync(current.copy(favoriteMessageIds = nextFavs))
    }

    fun removeCachedAiWakeMessage(messageText: String) {
        val store = wakeAlarmStore ?: return
        val current = store.loadSync()
        val nextList = current.cachedAiMessages.filterNot { it == messageText }
        store.saveSync(current.copy(cachedAiMessages = nextList))
    }

    fun generateAiWakeMessage(data: StudyDashboardData) {
        val store = wakeAlarmStore ?: return
        if (_wakeAlarmAiGenerating.value) return
        viewModelScope.launch {
            val current = store.loadSync()
            val guard = aiGuard
            val dailyCap = data.profile.aiDailyCallLimit.toInt().coerceIn(5, 60)
            val guardCheck = guard?.checkAllowed(
                featureKey = "chat",
                dailyLimit = dailyCap
            )
            if (guardCheck != null && guardCheck.isFailure) {
                _actionBanner.value = guardCheck.exceptionOrNull()?.localizedMessage ?: "AI wake message cooling down."
                return@launch
            }
            _wakeAlarmAiGenerating.value = true
            try {
                val contextText = formatAcademicContextSummary(data)
                val generated = aiService.generateWakeAlarmMessage(
                    academicContext = contextText,
                    style = current.style,
                    language = current.language,
                    companionName = data.profile.companionName.ifBlank { "NOVA" }
                )
                if (generated.isNotBlank()) {
                    guard?.recordSuccess("chat")
                    if (guard != null) {
                        _aiGuardSnapshot.value = guard.snapshot(dailyCap)
                    }
                    val latest = store.loadSync()
                    val merged = (listOf(generated) + latest.cachedAiMessages)
                        .distinct()
                        .take(12)
                    store.saveSync(latest.copy(cachedAiMessages = merged))
                    _actionBanner.value = "Generated and cached wake message locally."
                } else {
                    _actionBanner.value = "Could not generate message; try again."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionBanner.value = "AI wake message unavailable right now — offline library active."
            } finally {
                _wakeAlarmAiGenerating.value = false
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }
}
