package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.ai.AiProviderManager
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
import com.example.data.OwnerVaultRepository
import com.example.data.PseudoRivalRepository
import com.example.data.StudyRepository
import com.example.integrations.AndroidPlatformIntegrationManager
import com.example.model.AccountabilityMode
import com.example.model.AppLanguage
import com.example.model.DevicePlatform
import com.example.model.UiState
import com.example.security.DeviceCryptoManager
import com.example.shield.AllowedAppsManager
import com.example.shield.FocusShieldStatusMode
import com.example.sync.LanSyncTransport
import com.example.sync.SyncOutboxStore
import com.example.ui.components.NovaAppEvent
import com.example.ui.components.NovaCharacter
import com.example.ui.components.NovaFullScreenSceneOverlay
import com.example.ui.components.NovaSceneType
import com.example.ui.i18n.NovaLocalizedStrings
import com.example.ui.i18n.NovaStrings
import com.example.ui.screens.AllowedAppsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BattleScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.FocusModeScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingFlowScreen
import com.example.ui.screens.PlannerHubScreen
import com.example.ui.screens.ProfileHubScreen
import com.example.ui.screens.ProgressScreen
import com.example.ui.screens.TodoScreen
import com.example.ui.theme.NovaFocusAmber
import com.example.ui.theme.NovaOledSurface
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
    TODO("todo", Icons.Rounded.CheckCircle, Icons.Outlined.CheckCircle),
    CALENDAR("calendar", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    STATISTICS("statistics", Icons.Rounded.Insights, Icons.Outlined.Insights),
    BATTLE("battle", Icons.Rounded.Groups, Icons.Outlined.Groups);

    fun labelFor(strings: NovaLocalizedStrings): String = when (this) {
        HOME -> strings.navHome
        TODO -> strings.navTodo
        CALENDAR -> strings.navCalendar
        STATISTICS -> strings.navStatistics
        BATTLE -> strings.navBattle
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
                val crypto = DeviceCryptoManager(app)
                val aiProviders = AiProviderManager(app, crypto)
                val vaultRepo = OwnerVaultRepository(app, crypto, db)
                val lanTransport = LanSyncTransport(app, crypto)
                val outboxStore = SyncOutboxStore(app)
                val allowedApps = AllowedAppsManager(app)
                StudyViewModel(
                    repository = StudyRepository(db),
                    aiService = SproutAiService(aiProviderManager = aiProviders),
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
                    wakeAlarmDb = db,
                    ownerVaultRepo = vaultRepo,
                    lanSyncTransport = lanTransport,
                    syncOutboxStore = outboxStore,
                    aiProviderManager = aiProviders,
                    allowedAppsManager = allowedApps,
                    cryptoManager = crypto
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

    val vaultId by viewModel.vaultIdState.collectAsStateWithLifecycle()
    val localKeyFingerprint by viewModel.localKeyFingerprintState.collectAsStateWithLifecycle()
    val transportStatus by viewModel.transportStatusState.collectAsStateWithLifecycle()
    val trustedDevices by viewModel.trustedDevicesState.collectAsStateWithLifecycle()
    val pairingInvites by viewModel.pairingInvitesState.collectAsStateWithLifecycle()
    val securityAuditLogs by viewModel.securityAuditLogsState.collectAsStateWithLifecycle()
    val activeQrPayload by viewModel.activeQrPayloadState.collectAsStateWithLifecycle()
    val todos by viewModel.todosState.collectAsStateWithLifecycle()
    val calendarEvents by viewModel.calendarEventsState.collectAsStateWithLifecycle()
    val ddays by viewModel.ddaysState.collectAsStateWithLifecycle()
    val books by viewModel.booksState.collectAsStateWithLifecycle()
    val challenges by viewModel.challengesState.collectAsStateWithLifecycle()
    val aiSlots by viewModel.aiSlotsState.collectAsStateWithLifecycle()
    val aiManualOverrideSlotId by viewModel.aiManualOverrideSlotIdState.collectAsStateWithLifecycle()
    val whitelistSettings by viewModel.whitelistSettingsState.collectAsStateWithLifecycle()

    LaunchedEffect(justSignedIn) {
        if (justSignedIn) {
            viewModel.emitNovaEvent(NovaAppEvent.SIGNED_IN)
            onConsumedSignInEvent()
        }
    }

    var currentTab by rememberSaveable { mutableStateOf(NovaDestination.HOME) }
    var reopenOnboarding by rememberSaveable { mutableStateOf(false) }
    var showProfileOverlay by rememberSaveable { mutableStateOf(initialOpenAlarmSettings) }
    var showPlannerOverlay by rememberSaveable { mutableStateOf(false) }
    var showAllowedAppsScreen by rememberSaveable { mutableStateOf(false) }
    var minimizedFocusSession by rememberSaveable { mutableStateOf(false) }
    var profileInitialSubTab by rememberSaveable { mutableIntStateOf(if (initialOpenAlarmSettings) 2 else 0) }
    var profileOpenVersion by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(focusState.sessionId, focusState.isActive) {
        if (!focusState.isActive) {
            minimizedFocusSession = false
        }
    }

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
    val showFullscreenFocus = focusState.isActive && !minimizedFocusSession
    val hideChrome = showOnboarding ||
        activeFullScreenScene != null ||
        showFullscreenFocus ||
        showProfileOverlay ||
        showAllowedAppsScreen ||
        showPlannerOverlay

    BackHandler(enabled = showAllowedAppsScreen || showProfileOverlay || showPlannerOverlay || (currentTab != NovaDestination.HOME && !hideChrome)) {
        when {
            showAllowedAppsScreen -> showAllowedAppsScreen = false
            showProfileOverlay -> showProfileOverlay = false
            showPlannerOverlay -> showPlannerOverlay = false
            currentTab != NovaDestination.HOME -> currentTab = NovaDestination.HOME
        }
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
                                        onClick = { currentTab = dest },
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
                                    } else if (showAllowedAppsScreen) {
                                        AllowedAppsScreen(
                                            whitelistSettings = whitelistSettings,
                                            onTogglePackage = { viewModel.toggleAllowedAppPackage(it) },
                                            onSetStrictWhitelistMode = { viewModel.setStrictWhitelistMode(it) },
                                            onSetShowReturnButton = { viewModel.setShowReturnButton(it) },
                                            onNavigateBack = { showAllowedAppsScreen = false }
                                        )
                                    } else if (showProfileOverlay) {
                                        Column(modifier = Modifier.fillMaxSize()) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surface,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    IconButton(onClick = { showProfileOverlay = false }) {
                                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                                    }
                                                    Text(
                                                        text = "Profile, Devices & Settings",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            key(profileOpenVersion) {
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
                                                    onReopenOnboarding = {
                                                        showProfileOverlay = false
                                                        reopenOnboarding = true
                                                    },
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
                                                    },
                                                    vaultId = vaultId,
                                                    localKeyFingerprint = localKeyFingerprint,
                                                    transportStatus = transportStatus,
                                                    trustedDevices = trustedDevices,
                                                    pairingInvites = pairingInvites,
                                                    securityAuditLogs = securityAuditLogs,
                                                    activeQrPayload = activeQrPayload,
                                                    onCreatePairingInvite = { viewModel.createPairingInvite() },
                                                    onJoinWithPairingCode = { codeOrQr, devName ->
                                                        viewModel.joinVaultWithPairingCode(codeOrQr, devName)
                                                    },
                                                    onApprovePairingClaim = { invite ->
                                                        viewModel.approvePairingInvite(invite)
                                                    },
                                                    onConnectLanManual = { host, port ->
                                                        viewModel.connectLanManual(host, port)
                                                    },
                                                    aiSlots = aiSlots,
                                                    aiManualOverrideSlotId = aiManualOverrideSlotId,
                                                    onUpsertAiSlot = { slotId, label, kind, model, baseUrl, keyPlain, enabled, order, tasks, tag ->
                                                        viewModel.upsertAiSlot(
                                                            slotId, label, kind, model, baseUrl, keyPlain, enabled, order, tasks, tag
                                                        )
                                                    },
                                                    onDeleteAiSlot = { viewModel.deleteAiSlot(it) },
                                                    onClearAiCooldown = { viewModel.clearAiCooldown(it) },
                                                    onSetAiManualOverride = { viewModel.setAiManualOverride(it) },
                                                    onOpenAllowedApps = { showAllowedAppsScreen = true },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    } else if (showPlannerOverlay) {
                                        Column(modifier = Modifier.fillMaxSize()) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surface,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    IconButton(onClick = { showPlannerOverlay = false }) {
                                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                                    }
                                                    Text(
                                                        text = strings.plannerTitle,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            PlannerHubScreen(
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
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    } else {
                                        Column(modifier = Modifier.fillMaxSize()) {
                                            if (focusState.isActive && minimizedFocusSession) {
                                                Surface(
                                                    color = NovaFocusAmber,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { minimizedFocusSession = false }
                                                        .testTag("resume_focus_pill")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            Icon(Icons.Rounded.Timer, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                                            Text(
                                                                text = "Focusing: ${focusState.subjectName} • Tap to return",
                                                                color = Color.Black,
                                                                fontWeight = FontWeight.Bold,
                                                                style = MaterialTheme.typography.labelLarge
                                                            )
                                                        }
                                                        Text(
                                                            text = if (focusState.isRunning) "LIVE" else "PAUSED",
                                                            color = Color.Black,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.ExtraBold
                                                        )
                                                    }
                                                }
                                            }

                                            when (currentTab) {
                                                NovaDestination.HOME -> HomeScreen(
                                                    data = data,
                                                    homeAiState = homeAiState,
                                                    displayedMood = displayedMood,
                                                    onCycleMascotMood = { viewModel.onNovaTapped() },
                                                    onRefreshAiNudge = { viewModel.refreshHomeNudge(data, forceRefresh = true) },
                                                    onStartFocus = { id, name, topic, mins ->
                                                        minimizedFocusSession = false
                                                        viewModel.openFocusSession(id, name, topic, mins)
                                                    },
                                                    onToggleTopic = { viewModel.toggleTopicCompleted(it) },
                                                    onNavigateToPlan = { showPlannerOverlay = true },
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
                                                        showProfileOverlay = true
                                                    },
                                                    onOpenStatisticsTab = { currentTab = NovaDestination.STATISTICS },
                                                    onOpenDevicesSheet = {
                                                        profileInitialSubTab = 3
                                                        profileOpenVersion++
                                                        showProfileOverlay = true
                                                    },
                                                    onOpenAlarmsSheet = {
                                                        profileInitialSubTab = 2
                                                        profileOpenVersion++
                                                        showProfileOverlay = true
                                                    },
                                                    onOpenCalendarDDay = { currentTab = NovaDestination.CALENDAR },
                                                    ddays = ddays,
                                                    books = books,
                                                    transportStatus = transportStatus,
                                                    onAddBook = { title, subj, totalPages ->
                                                        viewModel.addBook(title, subj, totalPages)
                                                    },
                                                    onUpdateBookPage = { book, page ->
                                                        viewModel.updateBookPage(book, page)
                                                    },
                                                    onDeleteBook = { viewModel.deleteBook(it) },
                                                    companionAiState = companionAiState,
                                                    aiGuardSnapshot = aiGuardSnapshot,
                                                    onSendCompanionMessage = { text, type ->
                                                        viewModel.sendCompanionMessage(data, text, type)
                                                    },
                                                    onNightlyCheckIn = { viewModel.startNightlyCheckIn(data) },
                                                    onWeeklyAnalysis = { viewModel.requestWeeklyAnalysis(data) },
                                                    onClearChat = { msgs -> viewModel.clearCompanionChat(msgs) },
                                                    modifier = Modifier.weight(1f)
                                                )

                                                NovaDestination.TODO -> TodoScreen(
                                                    todos = todos,
                                                    subjects = data.subjects,
                                                    onAddTodo = { title, subId, subName, dueKey ->
                                                        viewModel.addOrUpdateTodo(title, subId, subName, dueKey)
                                                    },
                                                    onToggleTodo = { viewModel.toggleTodo(it) },
                                                    onDeleteTodo = { viewModel.deleteTodo(it) },
                                                    modifier = Modifier.weight(1f)
                                                )

                                                NovaDestination.CALENDAR -> CalendarScreen(
                                                    studyLogs = data.studyLogs,
                                                    calendarEvents = calendarEvents,
                                                    ddays = ddays,
                                                    subjects = data.subjects,
                                                    onAddEvent = { title, dateKey, subId, duration, type ->
                                                        viewModel.addCalendarEvent(title, dateKey, subId, duration, type)
                                                    },
                                                    onToggleEvent = { viewModel.toggleCalendarEvent(it) },
                                                    onDeleteEvent = { viewModel.deleteCalendarEvent(it) },
                                                    onAddDDay = { title, targetKey, isPrimary ->
                                                        viewModel.addDDay(title, targetKey, isPrimary)
                                                    },
                                                    onDeleteDDay = { viewModel.deleteDDay(it) },
                                                    modifier = Modifier.weight(1f)
                                                )

                                                NovaDestination.STATISTICS -> ProgressScreen(
                                                    data = data,
                                                    platformStatus = platformStatus,
                                                    onLogManualSession = { id, name, topic, studied, distracted, outcome, note ->
                                                        viewModel.logManualStudySession(
                                                            id, name, topic, studied, distracted, outcome, note
                                                        )
                                                    },
                                                    novaReactionState = novaReactionState,
                                                    onNovaTapped = { viewModel.onNovaTapped() },
                                                    modifier = Modifier.weight(1f)
                                                )

                                                NovaDestination.BATTLE -> BattleScreen(
                                                    data = data,
                                                    onOpenFocusHub = {
                                                        val sub = data.todaySubjects.firstOrNull() ?: data.subjects.firstOrNull()
                                                        minimizedFocusSession = false
                                                        viewModel.openFocusSession(
                                                            sub?.id ?: "general_focus",
                                                            sub?.name ?: "Focused Study",
                                                            "",
                                                            25
                                                        )
                                                    },
                                                    onNovaTapped = { viewModel.onNovaTapped() },
                                                    pseudoRivals = pseudoRivals,
                                                    focusState = focusState,
                                                    challenges = challenges,
                                                    onStartFocus = { id, name, topic, mins ->
                                                        minimizedFocusSession = false
                                                        viewModel.openFocusSession(id, name, topic, mins)
                                                    },
                                                    onSaveRival = { viewModel.upsertPseudoRival(it) },
                                                    onTogglePauseRival = { viewModel.togglePseudoRivalPaused(it) },
                                                    onResetRivalHistory = { viewModel.resetPseudoRivalHistory(it) },
                                                    onArchiveRival = { rival, archived ->
                                                        viewModel.archivePseudoRival(rival, archived)
                                                    },
                                                    onDeleteRival = { viewModel.deletePseudoRival(it) },
                                                    onAddStarterRivals = { viewModel.addStarterPseudoRivals() },
                                                    onToggleJoinChallenge = { viewModel.toggleJoinChallenge(it) },
                                                    onAddCustomChallenge = { title, cat, target ->
                                                        viewModel.addCustomChallenge(title, cat, target)
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }

                                    val shieldBadge = when (platformStatus.shieldMode) {
                                        FocusShieldStatusMode.ARMED_HARD -> "Focus Shield Active"
                                        FocusShieldStatusMode.SOFT_BLOCK -> "Soft Block (Enable Accessibility in Settings)"
                                        FocusShieldStatusMode.BYPASSED -> "2-Min Emergency Bypass Active"
                                        FocusShieldStatusMode.DISARMED -> if (data.profile.appBlockHookEnabled) "Shield Standby" else ""
                                    }

                                    if (showFullscreenFocus) {
                                        FocusModeScreen(
                                            data = data,
                                            focusState = focusState,
                                            pseudoRivals = pseudoRivals,
                                            whitelistSettings = whitelistSettings,
                                            shieldLabel = shieldBadge,
                                            onToggleRunning = { viewModel.toggleFocusRunning() },
                                            onSwitchSubject = { sid, sname ->
                                                viewModel.switchActiveFocusSubject(sid, sname)
                                            },
                                            onAddDistraction = { viewModel.addFocusDistractionMinute() },
                                            onFinishSession = { outcome, status, note ->
                                                viewModel.finishAndSaveFocusSession(outcome, status, note)
                                            },
                                            onCancelSession = { viewModel.cancelFocusSession() },
                                            onToggleCameraStudy = { viewModel.setCameraStudyEnabled(it) },
                                            onSetShowReturnButton = { viewModel.setShowReturnButton(it) },
                                            onOpenAllowedAppsManager = {
                                                minimizedFocusSession = true
                                                showAllowedAppsScreen = true
                                            },
                                            onMinimizeToDashboard = { minimizedFocusSession = true }
                                        )
                                    }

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
                                minimizedFocusSession = false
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
                                minimizedFocusSession = false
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
                                showProfileOverlay = true
                            }

                            NovaSceneType.FRIDAY_EXAM -> {
                                profileInitialSubTab = 1
                                profileOpenVersion++
                                showProfileOverlay = true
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

@Composable
fun NovaBottomNavigationBar(
    currentTab: NovaDestination,
    strings: NovaLocalizedStrings,
    onSelectTab: (NovaDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("nova_bottom_nav"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            color = NovaOledSurface,
            border = BorderStroke(1.dp, Color(0xFF282D37)),
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NovaDestination.entries.forEach { dest ->
                    val selected = currentTab == dest
                    val label = dest.labelFor(strings)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { onSelectTab(dest) }
                            .testTag("nav_${dest.routeId}"),
                        shape = RoundedCornerShape(24.dp),
                        color = if (selected) NovaFocusAmber.copy(alpha = 0.16f) else Color.Transparent
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = label,
                                tint = if (selected) NovaFocusAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                            Text(
                                text = label,
                                maxLines = 1,
                                softWrap = false,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) NovaFocusAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
