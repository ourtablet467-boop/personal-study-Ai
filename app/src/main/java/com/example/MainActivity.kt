package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AiUsageGuard
import com.example.ai.SproutAiService
import com.example.alarm.WakeAlarmConfigStore
import com.example.alarm.WakeAlarmScheduler
import com.example.auth.signOut
import com.example.core.FocusTimerPersistence
import com.example.core.configureAppCheck
import com.example.data.AcademicMemoryRepository
import com.example.data.LocalAcademicCache
import com.example.data.LocalPseudoRivalCache
import com.example.data.PseudoRivalRepository
import com.example.data.StudyRepository
import com.example.integrations.AndroidPlatformIntegrationManager
import com.example.model.AccountabilityMode
import com.example.model.AppLanguage
import com.example.model.DevicePlatform
import com.example.model.UiState
import com.example.shield.FocusShieldStatusMode
import com.example.ui.components.FocusSessionDialog
import com.example.ui.components.NovaAppEvent
import com.example.ui.components.NovaCharacter
import com.example.ui.components.NovaFullScreenSceneOverlay
import com.example.ui.components.NovaSceneType
import com.example.ui.i18n.NovaLocalizedStrings
import com.example.ui.i18n.NovaStrings
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BattleScreen
import com.example.ui.screens.FocusHubScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LeaderboardScreen
import com.example.ui.screens.OnboardingFlowScreen
import com.example.ui.screens.PlannerHubScreen
import com.example.ui.screens.ProfileHubScreen
import com.example.ui.theme.SproutTheme
import com.example.viewmodel.OfflineConflictResolution
import com.example.viewmodel.StudyViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

enum class NovaDestination(
    val routeId: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", Icons.Rounded.Home, Icons.Outlined.Home),
    PLANNER("planner", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    FOCUS("focus", Icons.Rounded.Timer, Icons.Outlined.Timer),
    BATTLE("battle", Icons.Rounded.SportsEsports, Icons.Outlined.SportsEsports),
    LEADERBOARD("leaderboard", Icons.Rounded.EmojiEvents, Icons.Outlined.EmojiEvents),
    PROFILE("profile", Icons.Rounded.Person, Icons.Outlined.Person);

    fun labelFor(strings: NovaLocalizedStrings): String = when (this) {
        HOME -> strings.navHome
        PLANNER -> strings.navPlanner
        FOCUS -> strings.navFocus
        BATTLE -> strings.navBattle
        LEADERBOARD -> strings.navLeaderboard
        PROFILE -> strings.navProfile
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Configure App Check before Firebase / UI initialization
        configureAppCheck(this, intent)

        val openAlarmSettings = intent?.getBooleanExtra(WakeAlarmScheduler.EXTRA_OPEN_ALARM_SETTINGS, false) == true

        setContent {
            AppContent(initialOpenAlarmSettings = openAlarmSettings)
        }
    }
}

@Composable
fun AppContent(initialOpenAlarmSettings: Boolean = false) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var justSignedIn by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        SproutTheme {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                AuthScreen(
                    onAuthSuccess = {
                        justSignedIn = true
                        currentUser = Firebase.auth.currentUser
                    }
                )
            }
        }
    } else {
        val uid = user.uid
        val displayName = user.displayName.orEmpty().ifBlank { "HSC Scholar" }
        val userEmail = user.email
        key(uid) {
            AuthenticatedNovaShell(
                currentUserId = uid,
                defaultDisplayName = displayName,
                userEmail = userEmail,
                justSignedIn = justSignedIn,
                onConsumedSignInEvent = { justSignedIn = false },
                initialOpenAlarmSettings = initialOpenAlarmSettings
            )
        }
    }
}

@Composable
private fun AuthenticatedNovaShell(
    currentUserId: String,
    defaultDisplayName: String,
    userEmail: String?,
    justSignedIn: Boolean = false,
    onConsumedSignInEvent: () -> Unit = {},
    initialOpenAlarmSettings: Boolean = false
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StudyViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val cache = LocalAcademicCache(app)
                val rivalCache = LocalPseudoRivalCache(app)
                val alarmStore = WakeAlarmConfigStore(app)
                StudyViewModel(
                    repository = StudyRepository(db),
                    aiService = SproutAiService(),
                    currentUserId = currentUserId,
                    defaultDisplayName = defaultDisplayName,
                    timerPersistence = FocusTimerPersistence(app),
                    aiGuard = AiUsageGuard(app),
                    platformBridge = AndroidPlatformIntegrationManager(app),
                    academicRepo = AcademicMemoryRepository(db, cache),
                    academicCache = cache,
                    pseudoRivalRepo = PseudoRivalRepository(db, rivalCache),
                    pseudoRivalCache = rivalCache,
                    wakeAlarmStore = alarmStore,
                    wakeAlarmDb = db
                )
            }
        }
    )

    DisposableEffect(lifecycleOwner, viewModel, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPlatformStatus()
                viewModel.syncWakeAlarmOnResume(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val homeAiState by viewModel.homeAiState.collectAsStateWithLifecycle()
    val companionAiState by viewModel.companionAiState.collectAsStateWithLifecycle()
    val actionBanner by viewModel.actionBanner.collectAsStateWithLifecycle()
    val manualMoodOverride by viewModel.manualMoodOverride.collectAsStateWithLifecycle()
    val focusState by viewModel.focusState.collectAsStateWithLifecycle()
    val platformStatus by viewModel.platformStatus.collectAsStateWithLifecycle()
    val aiGuardSnapshot by viewModel.aiGuardSnapshot.collectAsStateWithLifecycle()
    val novaReactionState by viewModel.novaReactionState.collectAsStateWithLifecycle()
    val activeFullScreenScene by viewModel.activeFullScreenScene.collectAsStateWithLifecycle()
    val pseudoRivals by viewModel.pseudoRivalsState.collectAsStateWithLifecycle()
    val wakeAlarmConfig by viewModel.wakeAlarmState.collectAsStateWithLifecycle()
    val wakeAlarms by viewModel.wakeAlarmsState.collectAsStateWithLifecycle()
    val wakeAlarmAiGenerating by viewModel.wakeAlarmAiGenerating.collectAsStateWithLifecycle()
    val devices by viewModel.devicesState.collectAsStateWithLifecycle()
    val activeFocusLease by viewModel.activeFocusLeaseState.collectAsStateWithLifecycle()
    val focusConflictPrompt by viewModel.focusConflictPrompt.collectAsStateWithLifecycle()
    val offlinePendingSessions by viewModel.offlinePendingSessions.collectAsStateWithLifecycle()
    val offlineConflictPrompt by viewModel.offlineConflictPrompt.collectAsStateWithLifecycle()
    val localDeviceId by viewModel.localDeviceId.collectAsStateWithLifecycle()

    LaunchedEffect(justSignedIn) {
        if (justSignedIn) {
            viewModel.emitNovaEvent(NovaAppEvent.SIGNED_IN)
            onConsumedSignInEvent()
        }
    }

    var currentTab by rememberSaveable {
        mutableStateOf(if (initialOpenAlarmSettings) NovaDestination.PROFILE else NovaDestination.HOME)
    }
    var reopenOnboarding by rememberSaveable { mutableStateOf(false) }
    var profileInitialSubTab by rememberSaveable { mutableIntStateOf(if (initialOpenAlarmSettings) 2 else 0) }
    var profileOpenVersion by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(actionBanner) {
        val message = actionBanner
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearBanner()
        }
    }

    val successData = (dashboardState as? UiState.Success)?.data
    val isBangla = successData?.profile?.preferredLanguage == AppLanguage.BN.code
    val strings = NovaStrings.get(if (isBangla) AppLanguage.BN else AppLanguage.EN)
    val showOnboarding = successData != null && (!successData.profile.onboardingCompleted || reopenOnboarding)
    val hideChrome = showOnboarding || activeFullScreenScene != null || focusState.isActive

    BackHandler(enabled = currentTab != NovaDestination.HOME && !hideChrome) {
        currentTab = NovaDestination.HOME
    }

    SproutTheme(isBangla = isBangla) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 780.dp

                Scaffold(
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        if (!useNavigationRail && !hideChrome) {
                            NovaBottomNavigationBar(
                                currentTab = currentTab,
                                strings = strings,
                                onSelectTab = { dest ->
                                    if (dest == NovaDestination.PROFILE) {
                                        profileInitialSubTab = 0
                                        profileOpenVersion++
                                    }
                                    currentTab = dest
                                }
                            )
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavigationRail && !hideChrome) {
                            NavigationRail(
                                modifier = Modifier.fillMaxHeight(),
                                containerColor = MaterialTheme.colorScheme.surface,
                                header = {
                                    val railCompanionName = successData?.profile?.companionName ?: "NOVA"
                                    val railReducedMotion = successData?.profile?.reducedMotionEnabled ?: false
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(top = 12.dp, bottom = 12.dp)
                                    ) {
                                        NovaCharacter(
                                            state = novaReactionState.activeState,
                                            size = 52.dp,
                                            reducedMotion = railReducedMotion,
                                            companionName = railCompanionName,
                                            reactionKey = novaReactionState.reactionKey,
                                            onTap = { viewModel.onNovaTapped() }
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "NOVA",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            ) {
                                NovaDestination.entries.forEach { dest ->
                                    val selected = currentTab == dest
                                    val label = dest.labelFor(strings)
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = {
                                            if (dest == NovaDestination.PROFILE) {
                                                profileInitialSubTab = 0
                                                profileOpenVersion++
                                            }
                                            currentTab = dest
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = label
                                            )
                                        },
                                        label = { Text(label, maxLines = 1, softWrap = false) },
                                        modifier = Modifier
                                            .padding(vertical = 4.dp)
                                            .testTag("nav_${dest.routeId}")
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            when (val state = dashboardState) {
                                UiState.Loading -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(36.dp))
                                        Text(
                                            text = "Waking up NOVA...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                is UiState.Error -> {
                                    Surface(
                                        modifier = Modifier
                                            .padding(24.dp)
                                            .widthIn(max = 520.dp),
                                        shape = MaterialTheme.shapes.large,
                                        color = MaterialTheme.colorScheme.errorContainer
                                    ) {
                                        Text(
                                            text = state.message,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(24.dp)
                                        )
                                    }
                                }

                                is UiState.Success -> {
                                    val data = state.data
                                    val displayedMood = manualMoodOverride ?: data.recommendedMood

                                    if (showOnboarding) {
                                        OnboardingFlowScreen(
                                            profile = data.profile,
                                            onComplete = { submission ->
                                                viewModel.completeOnboarding(data.profile, submission)
                                                reopenOnboarding = false
                                                currentTab = NovaDestination.HOME
                                            },
                                            onSkip = {
                                                viewModel.skipOnboarding(data.profile)
                                                reopenOnboarding = false
                                                currentTab = NovaDestination.HOME
                                            }
                                        )
                                    } else {
                                        when (currentTab) {
                                            NovaDestination.HOME -> HomeScreen(
                                                data = data,
                                                homeAiState = homeAiState,
                                                displayedMood = displayedMood,
                                                onCycleMascotMood = { viewModel.onNovaTapped() },
                                                onRefreshAiNudge = { viewModel.refreshHomeNudge(data, forceRefresh = true) },
                                                onStartFocus = { id, name, topic, mins ->
                                                    viewModel.openFocusSession(id, name, topic, mins)
                                                },
                                                onToggleTopic = { viewModel.toggleTopicCompleted(it) },
                                                onNavigateToPlan = { currentTab = NovaDestination.PLANNER },
                                                onRequestInitialNudge = { viewModel.maybeGenerateInitialHomeNudge(data) },
                                                novaReactionState = novaReactionState,
                                                onLaunchFullScreenScene = { sceneType ->
                                                    viewModel.showFullScreenScene(sceneType, data)
                                                },
                                                onToggleLanguage = { nextLang ->
                                                    viewModel.setLanguageAndMode(
                                                        data.profile,
                                                        nextLang,
                                                        AccountabilityMode.fromWire(data.profile.accountabilityMode)
                                                    )
                                                },
                                                onOpenProfileTab = {
                                                    profileInitialSubTab = 0
                                                    profileOpenVersion++
                                                    currentTab = NovaDestination.PROFILE
                                                },
                                                companionAiState = companionAiState,
                                                aiGuardSnapshot = aiGuardSnapshot,
                                                onSendCompanionMessage = { text, type ->
                                                    viewModel.sendCompanionMessage(data, text, type)
                                                },
                                                onNightlyCheckIn = { viewModel.startNightlyCheckIn(data) },
                                                onWeeklyAnalysis = { viewModel.requestWeeklyAnalysis(data) },
                                                onClearChat = { msgs -> viewModel.clearCompanionChat(msgs) }
                                            )

                                            NovaDestination.PLANNER -> PlannerHubScreen(
                                                data = data,
                                                novaReactionState = novaReactionState,
                                                onNovaTapped = { viewModel.onNovaTapped() },
                                                onAddSubject = { name, colorIdx, hours, days ->
                                                    viewModel.addSubject(name, colorIdx, hours, days)
                                                },
                                                onDeleteSubject = { sub, topics ->
                                                    viewModel.deleteSubject(sub, topics)
                                                },
                                                onAddTopic = { subId, chapter, topic, day, mins ->
                                                    viewModel.addTopic(subId, chapter, topic, day, mins)
                                                },
                                                onToggleTopicCompleted = { viewModel.toggleTopicCompleted(it) },
                                                onDeleteTopic = { viewModel.deleteTopic(it) },
                                                onLoadSamplePlan = { viewModel.loadStarterSamplePlan() },
                                                onSaveParsedPlan = { subjectsToCreate, topicsToCreate ->
                                                    viewModel.saveParsedWeeklyPlan(
                                                        newSubjects = subjectsToCreate,
                                                        topics = topicsToCreate,
                                                        existingSubjects = data.subjects
                                                    )
                                                }
                                            )

                                            NovaDestination.FOCUS -> FocusHubScreen(
                                                data = data,
                                                platformStatus = platformStatus,
                                                novaReactionState = novaReactionState,
                                                onNovaTapped = { viewModel.onNovaTapped() },
                                                onStartFocus = { id, name, topic, mins ->
                                                    viewModel.openFocusSession(id, name, topic, mins)
                                                },
                                                onLogManualSession = { id, name, topic, studied, distracted, outcome, note ->
                                                    viewModel.logManualStudySession(
                                                        id, name, topic, studied, distracted, outcome, note
                                                    )
                                                },
                                                activeFocusLease = activeFocusLease,
                                                localDeviceId = localDeviceId,
                                                onTransferLeaseHere = { lease ->
                                                    viewModel.transferFocusSessionHere(lease)
                                                }
                                            )

                                            NovaDestination.BATTLE -> BattleScreen(
                                                data = data,
                                                onOpenFocusHub = { currentTab = NovaDestination.FOCUS },
                                                onNovaTapped = { viewModel.onNovaTapped() },
                                                pseudoRivals = pseudoRivals,
                                                focusState = focusState,
                                                onStartFocus = { id, name, topic, mins ->
                                                    viewModel.openFocusSession(id, name, topic, mins)
                                                },
                                                onSaveRival = { viewModel.upsertPseudoRival(it) },
                                                onTogglePauseRival = { viewModel.togglePseudoRivalPaused(it) },
                                                onResetRivalHistory = { viewModel.resetPseudoRivalHistory(it) },
                                                onArchiveRival = { rival, archived ->
                                                    viewModel.archivePseudoRival(rival, archived)
                                                },
                                                onDeleteRival = { viewModel.deletePseudoRival(it) },
                                                onAddStarterRivals = { viewModel.addStarterPseudoRivals() }
                                            )

                                            NovaDestination.LEADERBOARD -> LeaderboardScreen(
                                                data = data,
                                                pseudoRivals = pseudoRivals,
                                                focusState = focusState,
                                                onNavigateToBattleRoom = { currentTab = NovaDestination.BATTLE }
                                            )

                                            NovaDestination.PROFILE -> key(profileOpenVersion) {
                                                ProfileHubScreen(
                                                    data = data,
                                                    userEmail = userEmail,
                                                    platformStatus = platformStatus,
                                                    companionAiState = companionAiState,
                                                    displayedMood = displayedMood,
                                                    aiGuardSnapshot = aiGuardSnapshot,
                                                    novaReactionState = novaReactionState,
                                                    onNovaTapped = { viewModel.onNovaTapped() },
                                                    onSaveMemory = { existingId, cat, title, content ->
                                                        viewModel.saveMemory(
                                                            existingId = existingId,
                                                            category = cat,
                                                            title = title,
                                                            content = content
                                                        )
                                                    },
                                                    onConfirmMemory = { viewModel.confirmMemory(it) },
                                                    onDeleteMemory = { viewModel.deleteMemory(it) },
                                                    onSaveAcademicRecord = { existingId, title, subj, dateKey, marks, maxMarks, notes ->
                                                        viewModel.saveAcademicRecord(
                                                            existingId = existingId,
                                                            examTitle = title,
                                                            subjectName = subj,
                                                            examDateKey = dateKey,
                                                            marks = marks,
                                                            maxMarks = maxMarks,
                                                            topicNotes = notes
                                                        )
                                                    },
                                                    onDeleteAcademicRecord = { viewModel.deleteAcademicRecord(it) },
                                                    onSetLanguageAndMode = { lang, mode ->
                                                        viewModel.setLanguageAndMode(data.profile, lang, mode)
                                                    },
                                                    onReopenOnboarding = { reopenOnboarding = true },
                                                    onSendCompanionMessage = { text, type ->
                                                        viewModel.sendCompanionMessage(data, text, type)
                                                    },
                                                    onNightlyCheckIn = { viewModel.startNightlyCheckIn(data) },
                                                    onWeeklyAnalysis = { viewModel.requestWeeklyAnalysis(data) },
                                                    onClearChat = { msgs -> viewModel.clearCompanionChat(msgs) },
                                                    onSaveSettings = { dName, cName, dailyMin, weeklyHr, hour, min, rem, appBlk, actMon, pTone, nInt, mHr, qStart, qEnd, wRep, dAlerts, redMotion, aiLim ->
                                                        viewModel.saveSettings(
                                                            dName, cName, dailyMin, weeklyHr, hour, min, rem, appBlk, actMon,
                                                            pTone, nInt, mHr, qStart, qEnd, wRep, dAlerts, redMotion, aiLim
                                                        )
                                                    },
                                                    onOpenUsageAccessSettings = {
                                                        viewModel.platformBridge.createUsageAccessIntent()?.let {
                                                            context.startActivity(it)
                                                        }
                                                    },
                                                    onOpenAccessibilitySettings = {
                                                        viewModel.platformBridge.createAccessibilitySettingsIntent()?.let {
                                                            context.startActivity(it)
                                                        }
                                                    },
                                                    onToggleMonitoringPaused = {
                                                        viewModel.toggleMonitoringPaused(data.profile, data.appRules)
                                                    },
                                                    onSyncUsageNow = { viewModel.syncDeviceUsageNow(data) },
                                                    onSaveAppRule = { pkg, label, plat, cat, blocked ->
                                                        viewModel.saveAppRule(pkg, label, plat, cat, blocked)
                                                    },
                                                    onDeleteAppRule = { ruleId ->
                                                        viewModel.deleteAppRule(ruleId)
                                                    },
                                                    onRefreshPermissions = {
                                                        viewModel.refreshPlatformStatus(data.profile, data.appRules)
                                                    },
                                                    onSignOut = {
                                                        signOut(credentialManager = credentialManager, scope = scope)
                                                    },
                                                    initialSubTab = profileInitialSubTab,
                                                    wakeAlarmConfig = wakeAlarmConfig,
                                                    wakeAlarms = wakeAlarms,
                                                    isWakeAlarmAiGenerating = wakeAlarmAiGenerating,
                                                    onSaveWakeAlarm = { cfg ->
                                                        viewModel.saveWakeAlarm(context, cfg)
                                                    },
                                                    onToggleWakeAlarm = { id, enabled ->
                                                        viewModel.toggleWakeAlarm(context, id, enabled)
                                                    },
                                                    onDeleteWakeAlarm = { id ->
                                                        viewModel.deleteWakeAlarm(context, id)
                                                    },
                                                    onUpdateWakeAlarm = { showBanner, transform ->
                                                        viewModel.updateWakeAlarmConfig(context, showBanner, transform)
                                                    },
                                                    onToggleFavoriteWakeMessage = { alarmId, msgId ->
                                                        viewModel.toggleFavoriteWakeMessage(alarmId, msgId)
                                                    },
                                                    onGenerateAiWakeMessage = { alarmId ->
                                                        viewModel.generateAiWakeMessage(data, alarmId)
                                                    },
                                                    onRemoveCachedAiWakeMessage = { alarmId, txt ->
                                                        viewModel.removeCachedAiWakeMessage(alarmId, txt)
                                                    },
                                                    devices = devices,
                                                    localDeviceId = localDeviceId,
                                                    activeFocusLease = activeFocusLease,
                                                    offlinePendingSessions = offlinePendingSessions,
                                                    onTransferLeaseHere = { lease ->
                                                        viewModel.transferFocusSessionHere(lease)
                                                    },
                                                    onReconcileOfflineNow = {
                                                        viewModel.reconcileOfflinePendingSessionsNow()
                                                    },
                                                    onRenameDevice = { devId, name ->
                                                        viewModel.renameDevice(devId, name)
                                                    },
                                                    onRevokeDevice = { devId ->
                                                        viewModel.revokeDevice(devId)
                                                    },
                                                    onRemoveDevice = { devId ->
                                                        viewModel.removeDevice(devId)
                                                    }
                                                )
                                            }
                                        }

                                        val shieldBadge = when (platformStatus.shieldMode) {
                                            FocusShieldStatusMode.ARMED_HARD -> "Focus Shield Active"
                                            FocusShieldStatusMode.SOFT_BLOCK -> "Soft Block (Enable Accessibility in Settings)"
                                            FocusShieldStatusMode.BYPASSED -> "2-Min Emergency Bypass Active"
                                            FocusShieldStatusMode.DISARMED -> if (data.profile.appBlockHookEnabled) "Shield Standby" else ""
                                        }

                                        FocusSessionDialog(
                                            state = focusState,
                                            companionName = data.profile.companionName,
                                            shieldLabel = shieldBadge,
                                            reducedMotion = data.profile.reducedMotionEnabled,
                                            onToggleRunning = { viewModel.toggleFocusRunning() },
                                            onAddDistraction = { viewModel.addFocusDistractionMinute() },
                                            onFinish = { outcome, status, note ->
                                                viewModel.finishAndSaveFocusSession(outcome, status, note)
                                            },
                                            onCancelSession = { viewModel.cancelFocusSession() }
                                        )

                                        val conflict = focusConflictPrompt
                                        if (conflict != null) {
                                            val holderPlatform = DevicePlatform.fromWire(conflict.existingLease.ownerPlatform).displayName
                                            val holderName = conflict.existingLease.ownerDeviceName.ifBlank { holderPlatform }
                                            val liveMin = conflict.existingLease.computeLiveElapsedSeconds() / 60L
                                            AlertDialog(
                                                onDismissRequest = { viewModel.dismissFocusConflict() },
                                                title = { Text("Active Session on $holderName") },
                                                text = {
                                                    Text(
                                                        "'${conflict.existingLease.subjectName}' (${liveMin}m elapsed) is currently running on $holderName ($holderPlatform). Only one active Focus Session can run across your devices at once."
                                                    )
                                                },
                                                confirmButton = {
                                                    Button(
                                                        onClick = { viewModel.transferFocusSessionHere(conflict.existingLease) },
                                                        modifier = Modifier.testTag("conflict_transfer_here_button")
                                                    ) {
                                                        Text("Transfer Session Here")
                                                    }
                                                },
                                                dismissButton = {
                                                    TextButton(
                                                        onClick = { viewModel.dismissFocusConflict() },
                                                        modifier = Modifier.testTag("conflict_cancel_button")
                                                    ) {
                                                        Text("Keep on $holderName")
                                                    }
                                                }
                                            )
                                        }

                                        val offlineConflict = offlineConflictPrompt
                                        if (offlineConflict != null) {
                                            AlertDialog(
                                                onDismissRequest = { /* Force explicit choice */ },
                                                title = { Text("Offline Session Overlap") },
                                                text = {
                                                    Text(
                                                        "Your offline '${offlineConflict.pendingRecord.subjectName}' (${offlineConflict.pendingRecord.studiedMinutes}m) overlaps with ${offlineConflict.overlappingLogs.size} synced session(s) on ${offlineConflict.pendingRecord.dateKey}."
                                                    )
                                                },
                                                confirmButton = {
                                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Button(
                                                            onClick = {
                                                                viewModel.resolveOfflineConflict(
                                                                    offlineConflict.pendingRecord,
                                                                    OfflineConflictResolution.MERGE_NON_OVERLAPPING
                                                                )
                                                            },
                                                            modifier = Modifier.testTag("offline_merge_button")
                                                        ) {
                                                            Text("Merge Non-Overlapping")
                                                        }
                                                        OutlinedButton(
                                                            onClick = {
                                                                viewModel.resolveOfflineConflict(
                                                                    offlineConflict.pendingRecord,
                                                                    OfflineConflictResolution.KEEP_BOTH
                                                                )
                                                            },
                                                            modifier = Modifier.testTag("offline_keep_both_button")
                                                        ) {
                                                            Text("Keep Both")
                                                        }
                                                    }
                                                },
                                                dismissButton = {
                                                    TextButton(
                                                        onClick = {
                                                            viewModel.resolveOfflineConflict(
                                                                offlineConflict.pendingRecord,
                                                                OfflineConflictResolution.DISCARD_LOCAL
                                                            )
                                                        },
                                                        modifier = Modifier.testTag("offline_discard_button")
                                                    ) {
                                                        Text("Discard Local")
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Level C Full-Screen Animated NOVA Stage Overlay
                if (successData != null) {
                    NovaFullScreenSceneOverlay(
                        scene = activeFullScreenScene,
                        companionName = successData.profile.companionName.ifBlank { "NOVA" },
                        reducedMotion = successData.profile.reducedMotionEnabled,
                        onPrimaryAction = { sceneType ->
                            viewModel.dismissFullScreenScene()
                            when (sceneType) {
                                NovaSceneType.WELCOME, NovaSceneType.MOTIVATION -> {
                                    val sub = successData.todaySubjects.firstOrNull()
                                        ?: successData.subjects.firstOrNull()
                                    viewModel.openFocusSession(
                                        sub?.id ?: "general_focus",
                                        sub?.name ?: "Focused Study",
                                        "",
                                        25
                                    )
                                }

                                NovaSceneType.DISAPPOINTMENT -> {
                                    val sub = successData.todaySubjects.firstOrNull()
                                        ?: successData.subjects.firstOrNull()
                                    viewModel.openFocusSession(
                                        sub?.id ?: "general_focus",
                                        sub?.name ?: "Recovery Sprint",
                                        "",
                                        15
                                    )
                                }

                                NovaSceneType.WEEKLY_REVIEW -> {
                                    profileInitialSubTab = 0
                                    profileOpenVersion++
                                    currentTab = NovaDestination.PROFILE
                                }

                                NovaSceneType.FRIDAY_EXAM -> {
                                    profileInitialSubTab = 1
                                    profileOpenVersion++
                                    currentTab = NovaDestination.PROFILE
                                }

                                NovaSceneType.ACHIEVEMENT -> Unit
                            }
                        },
                        onDismiss = { viewModel.dismissFullScreenScene() }
                    )
                }
            }
        }
    }
}

@Composable
fun NovaBottomNavigationBar(
    currentTab: NovaDestination,
    strings: NovaLocalizedStrings,
    onSelectTab: (NovaDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(
        modifier = modifier.testTag("nova_bottom_nav"),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        NovaDestination.entries.forEach { dest ->
            val selected = currentTab == dest
            val label = dest.labelFor(strings)
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(dest) },
                icon = {
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = label
                    )
                },
                label = {
                    Text(
                        text = label,
                        maxLines = 1,
                        softWrap = false,
                        fontSize = 10.sp,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("nav_${dest.routeId}")
            )
        }
    }
}
