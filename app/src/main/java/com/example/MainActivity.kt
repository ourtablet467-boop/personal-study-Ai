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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.unit.dp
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
import com.example.auth.signOut
import com.example.core.FocusTimerPersistence
import com.example.core.configureAppCheck
import com.example.data.StudyRepository
import com.example.integrations.AndroidPlatformIntegrationManager
import com.example.model.CompanionMood
import com.example.model.UiState
import com.example.shield.FocusShieldStatusMode
import com.example.ui.components.FocusSessionDialog
import com.example.ui.components.SproutMascot
import com.example.ui.screens.AiCompanionScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProgressScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WeeklyPlanScreen
import com.example.ui.theme.SproutTheme
import com.example.viewmodel.StudyViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

enum class SproutDestination(
    val routeId: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    WEEKLY_PLAN("weekly_plan", "Weekly Plan", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    PROGRESS("progress", "Progress", Icons.Rounded.Insights, Icons.Outlined.Insights),
    COMPANION("ai_companion", "NOVA", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase ops
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            SproutTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppContent()
                }
            }
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        val displayName = user.displayName.orEmpty().ifBlank { "Learner" }
        val userEmail = user.email
        key(uid) {
            AuthenticatedSproutShell(
                currentUserId = uid,
                defaultDisplayName = displayName,
                userEmail = userEmail
            )
        }
    }
}

@Composable
private fun AuthenticatedSproutShell(
    currentUserId: String,
    defaultDisplayName: String,
    userEmail: String?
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
                StudyViewModel(
                    repository = StudyRepository(db),
                    aiService = SproutAiService(),
                    currentUserId = currentUserId,
                    defaultDisplayName = defaultDisplayName,
                    timerPersistence = FocusTimerPersistence(app),
                    aiGuard = AiUsageGuard(app),
                    platformBridge = AndroidPlatformIntegrationManager(app)
                )
            }
        }
    )

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPlatformStatus()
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

    var currentTab by rememberSaveable { mutableStateOf(SproutDestination.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(actionBanner) {
        val message = actionBanner
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearBanner()
        }
    }

    BackHandler(enabled = currentTab != SproutDestination.HOME) {
        currentTab = SproutDestination.HOME
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        SproutDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.routeId}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            val railCompanionName = (dashboardState as? UiState.Success)?.data?.profile?.companionName ?: "NOVA"
                            val railReducedMotion = (dashboardState as? UiState.Success)?.data?.profile?.reducedMotionEnabled ?: false
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(top = 12.dp, bottom = 12.dp)
                            ) {
                                SproutMascot(
                                    mood = manualMoodOverride ?: CompanionMood.HAPPY,
                                    size = 48.dp,
                                    reducedMotion = railReducedMotion,
                                    companionName = railCompanionName
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Sprout",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    ) {
                        SproutDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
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
                                    text = "Syncing your study companion...",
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

                            when (currentTab) {
                                SproutDestination.HOME -> HomeScreen(
                                    data = data,
                                    homeAiState = homeAiState,
                                    displayedMood = displayedMood,
                                    onCycleMascotMood = { viewModel.cycleCompanionMoodPreview() },
                                    onRefreshAiNudge = { viewModel.refreshHomeNudge(data, forceRefresh = true) },
                                    onStartFocus = { id, name, topic, mins ->
                                        viewModel.openFocusSession(id, name, topic, mins)
                                    },
                                    onToggleTopic = { viewModel.toggleTopicCompleted(it) },
                                    onNavigateToPlan = { currentTab = SproutDestination.WEEKLY_PLAN },
                                    onRequestInitialNudge = { viewModel.maybeGenerateInitialHomeNudge(data) }
                                )

                                SproutDestination.WEEKLY_PLAN -> WeeklyPlanScreen(
                                    data = data,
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
                                    onLoadSamplePlan = { viewModel.loadStarterSamplePlan() }
                                )

                                SproutDestination.PROGRESS -> ProgressScreen(
                                    data = data,
                                    platformStatus = platformStatus,
                                    onLogManualSession = { id, name, topic, studied, distracted, outcome, note ->
                                        viewModel.logManualStudySession(
                                            id, name, topic, studied, distracted, outcome, note
                                        )
                                    }
                                )

                                SproutDestination.COMPANION -> AiCompanionScreen(
                                    data = data,
                                    aiStreamState = companionAiState,
                                    displayedMood = displayedMood,
                                    aiGuardSnapshot = aiGuardSnapshot,
                                    onSendMessage = { text, type ->
                                        viewModel.sendCompanionMessage(data, text, type)
                                    },
                                    onNightlyCheckIn = { viewModel.startNightlyCheckIn(data) },
                                    onWeeklyAnalysis = { viewModel.requestWeeklyAnalysis(data) },
                                    onClearChat = { msgs -> viewModel.clearCompanionChat(msgs) }
                                )

                                SproutDestination.SETTINGS -> SettingsScreen(
                                    data = data,
                                    userEmail = userEmail,
                                    platformStatus = platformStatus,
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
                                    }
                                )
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
                        }
                    }
                }
            }
        }
    }
}
