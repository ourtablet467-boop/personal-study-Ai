package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.alarm.WakeAlarmConfig
import com.example.model.ActivityCategory
import com.example.model.AiProviderKind
import com.example.model.AiProviderSlotMeta
import com.example.model.AiTaskType
import com.example.model.DevicePlatform
import com.example.model.NotificationIntensity
import com.example.model.PersonalityIntensity
import com.example.ui.components.SectionHeader
import com.example.ui.components.SproutCard
import com.example.viewmodel.PlatformStatusSnapshot
import com.example.viewmodel.StudyDashboardData
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    data: StudyDashboardData,
    userEmail: String?,
    platformStatus: PlatformStatusSnapshot,
    onSaveSettings: (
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
    ) -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onToggleMonitoringPaused: () -> Unit,
    onSyncUsageNow: () -> Unit,
    onSaveAppRule: (String, String, DevicePlatform, ActivityCategory, Boolean) -> Unit,
    onDeleteAppRule: (String) -> Unit,
    onRefreshPermissions: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    wakeAlarmConfig: WakeAlarmConfig = WakeAlarmConfig(),
    wakeAlarms: List<WakeAlarmConfig> = listOf(wakeAlarmConfig),
    isWakeAlarmAiGenerating: Boolean = false,
    onSaveWakeAlarm: (WakeAlarmConfig) -> Unit = {},
    onToggleWakeAlarm: (alarmId: String, enabled: Boolean) -> Unit = { _, _ -> },
    onDeleteWakeAlarm: (alarmId: String) -> Unit = {},
    onUpdateWakeAlarm: (showBanner: Boolean, (WakeAlarmConfig) -> WakeAlarmConfig) -> Unit = { _, _ -> },
    onToggleFavoriteWakeMessage: (alarmId: String, msgId: String) -> Unit = { _, _ -> },
    onGenerateAiWakeMessage: (alarmId: String) -> Unit = {},
    onRemoveCachedAiWakeMessage: (alarmId: String, msgText: String) -> Unit = { _, _ -> },
    aiSlots: List<AiProviderSlotMeta> = emptyList(),
    aiManualOverrideSlotId: String = "",
    onUpsertAiSlot: (slotId: String, label: String, providerKind: AiProviderKind, modelName: String, baseUrl: String, apiKeyPlaintext: String?, enabled: Boolean, priorityOrder: Int, assignedTasks: Set<AiTaskType>, projectGroupTag: String) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteAiSlot: (String) -> Unit = {},
    onClearAiCooldown: (String) -> Unit = {},
    onSetAiManualOverride: (String) -> Unit = {},
    onOpenAllowedApps: () -> Unit = {}
) {
    val profile = data.profile

    var displayName by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var companionName by remember(profile.companionName) { mutableStateOf(profile.companionName) }
    var dailyMinutes by remember(profile.dailyTargetMinutes) {
        mutableFloatStateOf(profile.dailyTargetMinutes.toFloat().coerceIn(15f, 360f))
    }
    var weeklyHours by remember(profile.weeklyTargetHours) {
        mutableFloatStateOf(profile.weeklyTargetHours.toFloat().coerceIn(1f, 60f))
    }
    var checkInHour by remember(profile.nightlyCheckInHour) {
        mutableIntStateOf(profile.nightlyCheckInHour.toInt().coerceIn(0, 23))
    }
    var checkInMinute by remember(profile.nightlyCheckInMinute) {
        mutableIntStateOf(profile.nightlyCheckInMinute.toInt().coerceIn(0, 59))
    }
    var morningHour by remember(profile.morningReminderHour) {
        mutableIntStateOf(profile.morningReminderHour.toInt().coerceIn(4, 12))
    }
    var quietStartHour by remember(profile.quietHoursStartHour) {
        mutableIntStateOf(profile.quietHoursStartHour.toInt().coerceIn(0, 23))
    }
    var quietEndHour by remember(profile.quietHoursEndHour) {
        mutableIntStateOf(profile.quietHoursEndHour.toInt().coerceIn(0, 23))
    }
    var focusReminderEnabled by remember(profile.focusReminderEnabled) {
        mutableStateOf(profile.focusReminderEnabled)
    }
    var weeklyReportEnabled by remember(profile.weeklyReportEnabled) {
        mutableStateOf(profile.weeklyReportEnabled)
    }
    var distractionAlertsEnabled by remember(profile.distractionAlertsEnabled) {
        mutableStateOf(profile.distractionAlertsEnabled)
    }
    var appBlockHookEnabled by remember(profile.appBlockHookEnabled) {
        mutableStateOf(profile.appBlockHookEnabled)
    }
    var activityMonitorHookEnabled by remember(profile.activityMonitorHookEnabled) {
        mutableStateOf(profile.activityMonitorHookEnabled)
    }
    var personalityIntensity by remember(profile.personalityIntensity) {
        mutableStateOf(PersonalityIntensity.fromWire(profile.personalityIntensity))
    }
    var notificationIntensity by remember(profile.notificationIntensity) {
        mutableStateOf(NotificationIntensity.fromWire(profile.notificationIntensity))
    }
    var reducedMotionEnabled by remember(profile.reducedMotionEnabled) {
        mutableStateOf(profile.reducedMotionEnabled)
    }
    var aiDailyCallLimit by remember(profile.aiDailyCallLimit) {
        mutableFloatStateOf(profile.aiDailyCallLimit.toFloat().coerceIn(5f, 60f))
    }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onRefreshPermissions()
    }

    LaunchedEffect(profile) {
        displayName = profile.displayName
        companionName = profile.companionName
        dailyMinutes = profile.dailyTargetMinutes.toFloat().coerceIn(15f, 360f)
        weeklyHours = profile.weeklyTargetHours.toFloat().coerceIn(1f, 60f)
        checkInHour = profile.nightlyCheckInHour.toInt().coerceIn(0, 23)
        checkInMinute = profile.nightlyCheckInMinute.toInt().coerceIn(0, 59)
        morningHour = profile.morningReminderHour.toInt().coerceIn(4, 12)
        quietStartHour = profile.quietHoursStartHour.toInt().coerceIn(0, 23)
        quietEndHour = profile.quietHoursEndHour.toInt().coerceIn(0, 23)
        focusReminderEnabled = profile.focusReminderEnabled
        weeklyReportEnabled = profile.weeklyReportEnabled
        distractionAlertsEnabled = profile.distractionAlertsEnabled
        appBlockHookEnabled = profile.appBlockHookEnabled
        activityMonitorHookEnabled = profile.activityMonitorHookEnabled
        personalityIntensity = PersonalityIntensity.fromWire(profile.personalityIntensity)
        notificationIntensity = NotificationIntensity.fromWire(profile.notificationIntensity)
        reducedMotionEnabled = profile.reducedMotionEnabled
        aiDailyCallLimit = profile.aiDailyCallLimit.toFloat().coerceIn(5f, 60f)
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Companion & AI Guardrails
            SproutCard {
                SectionHeader(
                    title = "NOVA Companion & AI Personality",
                    subtitle = "Tune accountability tone, motion accessibility, and daily Gemini quota"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { if (it.length <= 60) displayName = it },
                        label = { Text("Your name") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_display_name_input"),
                        shape = MaterialTheme.shapes.medium
                    )
                    OutlinedTextField(
                        value = companionName,
                        onValueChange = { if (it.length <= 30) companionName = it },
                        label = { Text("Companion name") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_companion_name_input"),
                        shape = MaterialTheme.shapes.medium
                    )
                }

                Text("Accountability Tone", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PersonalityIntensity.entries.forEach { mode ->
                        FilterChip(
                            selected = personalityIntensity == mode,
                            onClick = { personalityIntensity = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Text(
                    text = personalityIntensity.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SettingsToggleRow(
                    title = "Reduced mascot motion",
                    subtitle = "Keeps NOVA static while preserving all 9 facial expressions.",
                    checked = reducedMotionEnabled,
                    onCheckedChange = { reducedMotionEnabled = it }
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Daily AI call limit", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${aiDailyCallLimit.roundToInt()} calls/day",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = aiDailyCallLimit,
                        onValueChange = { aiDailyCallLimit = (it / 5f).roundToInt() * 5f },
                        valueRange = 5f..60f
                    )
                }
            }

            // 10-Slot Multi-Model AI Provider & Keystore Router
            AiProvidersSectionCard(
                slots = aiSlots,
                manualOverrideSlotId = aiManualOverrideSlotId,
                onUpsertSlot = onUpsertAiSlot,
                onDeleteSlot = onDeleteAiSlot,
                onClearCooldown = onClearAiCooldown,
                onSetManualOverride = onSetAiManualOverride
            )

            // Study Targets
            SproutCard {
                SectionHeader(
                    title = "Study Targets",
                    subtitle = "Set realistic daily and weekly expectations"
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Daily study target", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${dailyMinutes.roundToInt()} min/day",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = dailyMinutes,
                        onValueChange = { dailyMinutes = (it / 15f).roundToInt() * 15f },
                        valueRange = 15f..360f
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Weekly study target", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${weeklyHours.roundToInt()} hours/week",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = weeklyHours,
                        onValueChange = { weeklyHours = it.roundToInt().toFloat() },
                        valueRange = 1f..60f
                    )
                }
            }

            // Notifications & Quiet Hours
            SproutCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(
                        title = "Accountability Notifications",
                        subtitle = if (platformStatus.hasNotificationPermission) {
                            "Notification permission granted"
                        } else {
                            "Android 13+ notification permission needed for reminders"
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (!platformStatus.hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        OutlinedButton(
                            onClick = {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Allow")
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NotificationIntensity.entries.forEach { level ->
                        FilterChip(
                            selected = notificationIntensity == level,
                            onClick = { notificationIntensity = level },
                            label = { Text(level.label) }
                        )
                    }
                }

                HourStepperRow("Morning plan nudge", morningHour) { morningHour = ((morningHour + it).coerceIn(4, 12)) }
                HourStepperRow("Nightly check-in time", checkInHour) { checkInHour = (checkInHour + it + 24) % 24 }
                HourStepperRow("Quiet hours start", quietStartHour) { quietStartHour = (quietStartHour + it + 24) % 24 }
                HourStepperRow("Quiet hours end", quietEndHour) { quietEndHour = (quietEndHour + it + 24) % 24 }

                SettingsToggleRow(
                    title = "Enable WorkManager study reminders",
                    subtitle = "Schedules morning, focus, streak, and nightly check-in alerts outside quiet hours.",
                    checked = focusReminderEnabled,
                    onCheckedChange = { focusReminderEnabled = it }
                )
                SettingsToggleRow(
                    title = "Weekly summary notification",
                    subtitle = "Sunday evening recap reminder for 7-day consistency.",
                    checked = weeklyReportEnabled,
                    onCheckedChange = { weeklyReportEnabled = it }
                )
                SettingsToggleRow(
                    title = "Distraction check-in alerts",
                    subtitle = "Remind when distracting usage is detected.",
                    checked = distractionAlertsEnabled,
                    onCheckedChange = { distractionAlertsEnabled = it }
                )
            }

            // Multi-Alarm & 25-Min Ambient Light Wake Protocol
            WakeAlarmSettingsCard(
                alarms = wakeAlarms,
                hasNotificationPermission = platformStatus.hasNotificationPermission,
                isGeneratingAiMessage = isWakeAlarmAiGenerating,
                onSaveAlarm = onSaveWakeAlarm,
                onToggleAlarm = onToggleWakeAlarm,
                onDeleteAlarm = onDeleteWakeAlarm,
                onToggleFavoriteMessage = onToggleFavoriteWakeMessage,
                onGenerateAiMessage = onGenerateAiWakeMessage,
                onRemoveCachedAiMessage = onRemoveCachedAiWakeMessage
            )

            // Activity Monitoring & Focus Shield
            SproutCard {
                SectionHeader(
                    title = "Activity Monitoring & Focus Shield",
                    subtitle = "Privacy-first foreground summaries and session-scoped app blocking"
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Android Usage Access", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (platformStatus.hasUsagePermission) {
                                        "Granted • ${platformStatus.usageSnapshot.todayAppSummaries.size} apps summarized locally today"
                                    } else {
                                        "Not granted • Required for real app duration summaries"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(onClick = onOpenUsageAccessSettings) {
                                Text(if (platformStatus.hasUsagePermission) "Manage" else "Grant")
                            }
                        }

                        if (platformStatus.hasUsagePermission) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onToggleMonitoringPaused) {
                                    Text(if (platformStatus.isMonitoringPaused) "Resume Tracking" else "Pause Tracking")
                                }
                                OutlinedButton(onClick = onSyncUsageNow) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sync Now")
                                }
                            }
                        }
                    }
                }

                SettingsToggleRow(
                    title = "Enable foreground activity monitoring",
                    subtitle = "Summarizes app foreground minutes locally and syncs to your private account.",
                    checked = activityMonitorHookEnabled,
                    onCheckedChange = { activityMonitorHookEnabled = it }
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Focus Shield Accessibility", style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                text = if (platformStatus.hasAccessibilityPermission) {
                                    "Enabled • Hard Shield active during Focus sessions (canRetrieveWindowContent=false)"
                                } else {
                                    "Off • Falls back to Soft Block mode unless Accessibility is enabled"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(onClick = onOpenAccessibilitySettings) {
                            Text(if (platformStatus.hasAccessibilityPermission) "Manage" else "Enable")
                        }
                    }
                }

                SettingsToggleRow(
                    title = "Arm Focus Shield during focus sessions",
                    subtitle = "Intercepts blocked distraction apps while a study timer is actively running.",
                    checked = appBlockHookEnabled,
                    onCheckedChange = { appBlockHookEnabled = it }
                )

                OutlinedButton(
                    onClick = onOpenAllowedApps,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_allowed_apps_button")
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Configure Allowed Apps Whitelist")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Custom App & Domain Rules (${data.appRules.size})", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(onClick = { showAddRuleDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Rule")
                    }
                }

                if (data.appRules.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        data.appRules.forEach { rule ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rule.displayLabel, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${rule.platform} • ${rule.packageOrDomain} • ${rule.category}${if (rule.shieldBlocked) " • Shielded" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeleteAppRule(rule.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete rule")
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onSaveSettings(
                            displayName,
                            companionName,
                            dailyMinutes.roundToInt(),
                            weeklyHours.roundToInt(),
                            checkInHour,
                            checkInMinute,
                            focusReminderEnabled,
                            appBlockHookEnabled,
                            activityMonitorHookEnabled,
                            personalityIntensity,
                            notificationIntensity,
                            morningHour,
                            quietStartHour,
                            quietEndHour,
                            weeklyReportEnabled,
                            distractionAlertsEnabled,
                            reducedMotionEnabled,
                            aiDailyCallLimit.roundToInt()
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_settings_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save All Preferences")
                }
            }

            // Account
            SproutCard {
                SectionHeader(
                    title = "Account & Cloud Sync",
                    subtitle = userEmail ?: "Signed in with Google"
                )
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Firebase Sync Active",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Weekly plan, focus logs, rules, and cross-device telemetry sync securely.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        OutlinedButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }
    }

    if (showAddRuleDialog) {
        AddAppRuleDialog(
            onDismiss = { showAddRuleDialog = false },
            onSave = { pkg, label, platform, category, blocked ->
                onSaveAppRule(pkg, label, platform, category, blocked)
                showAddRuleDialog = false
            }
        )
    }
}

@Composable
private fun HourStepperRow(
    label: String,
    hour: Int,
    onDelta: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(
                text = "%02d:00".format(hour),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onDelta(-1) }) { Text("-1h") }
            OutlinedButton(onClick = { onDelta(1) }) { Text("+1h") }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddAppRuleDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, DevicePlatform, ActivityCategory, Boolean) -> Unit
) {
    var packageOrDomain by remember { mutableStateOf("") }
    var displayLabel by remember { mutableStateOf("") }
    var selectedPlatform by remember { mutableStateOf(DevicePlatform.ANDROID) }
    var selectedCategory by remember { mutableStateOf(ActivityCategory.BLOCKED) }
    var shieldBlocked by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add App or Domain Rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = displayLabel,
                    onValueChange = { if (it.length <= 80) displayLabel = it },
                    label = { Text("Display label (e.g., YouTube)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = packageOrDomain,
                    onValueChange = { if (it.length <= 160) packageOrDomain = it },
                    label = { Text("Package name or domain (e.g., com.google.android.youtube)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Platform", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DevicePlatform.entries.forEach { p ->
                        FilterChip(
                            selected = selectedPlatform == p,
                            onClick = { selectedPlatform = p },
                            label = { Text(p.name) }
                        )
                    }
                }
                Text("Category", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActivityCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                selectedCategory = cat
                                shieldBlocked = cat == ActivityCategory.BLOCKED || cat == ActivityCategory.DISTRACTION
                            },
                            label = { Text(cat.label) }
                        )
                    }
                }
                SettingsToggleRow(
                    title = "Block during Focus Shield",
                    subtitle = "Intercept while a focus timer is running",
                    checked = shieldBlocked,
                    onCheckedChange = { shieldBlocked = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pkg = packageOrDomain.trim()
                    if (pkg.isNotEmpty()) {
                        onSave(
                            pkg,
                            displayLabel.trim().ifBlank { pkg },
                            selectedPlatform,
                            selectedCategory,
                            shieldBlocked
                        )
                    }
                },
                enabled = packageOrDomain.isNotBlank()
            ) {
                Text("Save Rule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
