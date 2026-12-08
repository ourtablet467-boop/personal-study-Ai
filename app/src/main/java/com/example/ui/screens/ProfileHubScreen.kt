package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.AiGuardSnapshot
import com.example.alarm.WakeAlarmConfig
import com.example.core.OfflinePendingFocusRecord
import com.example.data.QrPairingPayload
import com.example.model.AcademicRecord
import com.example.model.AccountabilityMode
import com.example.model.ActivityCategory
import com.example.model.AiProviderKind
import com.example.model.AiProviderSlotMeta
import com.example.model.AiTaskType
import com.example.model.AppLanguage
import com.example.model.CompanionMessage
import com.example.model.CompanionMood
import com.example.model.DevicePlatform
import com.example.model.DeviceRegistration
import com.example.model.FocusSessionLease
import com.example.model.MemoryCategory
import com.example.model.MemorySource
import com.example.model.MessageType
import com.example.model.NotificationIntensity
import com.example.model.PairingInvite
import com.example.model.PersonalMemory
import com.example.model.PersonalityIntensity
import com.example.model.SecurityAuditEvent
import com.example.model.SyncStatus
import com.example.model.TrustedDevice
import com.example.sync.TransportStatusSnapshot
import com.example.ui.components.DuoCard
import com.example.ui.components.DuoProgressBar
import com.example.ui.components.DuoStatPill
import com.example.ui.components.DuoTactileButton
import com.example.ui.components.NovaReactionState
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.novaColors
import com.example.viewmodel.PlatformStatusSnapshot
import com.example.viewmodel.StudyDashboardData

@Composable
fun ProfileHubScreen(
    data: StudyDashboardData,
    userEmail: String?,
    platformStatus: PlatformStatusSnapshot,
    companionAiState: com.example.model.AiStreamState,
    displayedMood: CompanionMood,
    aiGuardSnapshot: AiGuardSnapshot?,
    novaReactionState: NovaReactionState,
    onNovaTapped: () -> Unit,
    onSaveMemory: (existingId: String, category: MemoryCategory, title: String, content: String) -> Unit,
    onConfirmMemory: (PersonalMemory) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onSaveAcademicRecord: (existingId: String, examTitle: String, subjectName: String, examDateKey: String, marks: Double, maxMarks: Double, notes: String) -> Unit,
    onDeleteAcademicRecord: (String) -> Unit,
    onSetLanguageAndMode: (AppLanguage, AccountabilityMode) -> Unit,
    onReopenOnboarding: () -> Unit,
    onSendCompanionMessage: (String, MessageType) -> Unit,
    onNightlyCheckIn: () -> Unit,
    onWeeklyAnalysis: () -> Unit,
    onClearChat: (List<CompanionMessage>) -> Unit,
    onSaveSettings: (
        String, String, Int, Int, Int, Int, Boolean, Boolean, Boolean,
        PersonalityIntensity, NotificationIntensity, Int, Int, Int, Boolean, Boolean, Boolean, Int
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
    initialSubTab: Int = 0,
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
    devices: List<DeviceRegistration> = emptyList(),
    localDeviceId: String = "android_device",
    activeFocusLease: FocusSessionLease? = null,
    offlinePendingSessions: List<OfflinePendingFocusRecord> = emptyList(),
    onTransferLeaseHere: (FocusSessionLease) -> Unit = {},
    onReconcileOfflineNow: () -> Unit = {},
    onRenameDevice: (String, String) -> Unit = { _, _ -> },
    onRevokeDevice: (String) -> Unit = {},
    onRemoveDevice: (String) -> Unit = {},
    vaultId: String = "",
    localKeyFingerprint: String = "",
    transportStatus: TransportStatusSnapshot = TransportStatusSnapshot(),
    trustedDevices: List<TrustedDevice> = emptyList(),
    pairingInvites: List<PairingInvite> = emptyList(),
    securityAuditLogs: List<SecurityAuditEvent> = emptyList(),
    activeQrPayload: QrPairingPayload? = null,
    onCreatePairingInvite: () -> Unit = {},
    onJoinWithPairingCode: (codeOrQr: String, deviceName: String) -> Unit = { _, _ -> },
    onApprovePairingClaim: (PairingInvite) -> Unit = {},
    onConnectLanManual: (host: String, port: Int) -> Unit = { _, _ -> },
    aiSlots: List<AiProviderSlotMeta> = emptyList(),
    aiManualOverrideSlotId: String = "",
    onUpsertAiSlot: (slotId: String, label: String, providerKind: AiProviderKind, modelName: String, baseUrl: String, apiKeyPlaintext: String?, enabled: Boolean, priorityOrder: Int, assignedTasks: Set<AiTaskType>, projectGroupTag: String) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteAiSlot: (String) -> Unit = {},
    onClearAiCooldown: (String) -> Unit = {},
    onSetAiManualOverride: (String) -> Unit = {},
    onOpenAllowedApps: () -> Unit = {}
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(initialSubTab) }
    var showAiChatOverlay by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = showAiChatOverlay || selectedSubTab != 0) {
        if (showAiChatOverlay) {
            showAiChatOverlay = false
        } else {
            selectedSubTab = 0
        }
    }

    if (showAiChatOverlay) {
        Column(modifier = modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showAiChatOverlay = false }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Profile")
                    }
                    Text(
                        text = "${data.profile.companionName} Chat",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            AiCompanionScreen(
                data = data,
                aiStreamState = companionAiState,
                displayedMood = displayedMood,
                aiGuardSnapshot = aiGuardSnapshot,
                onSendMessage = onSendCompanionMessage,
                onNightlyCheckIn = onNightlyCheckIn,
                onWeeklyAnalysis = onWeeklyAnalysis,
                onClearChat = onClearChat,
                novaReactionState = novaReactionState,
                onNovaTapped = onNovaTapped,
                modifier = Modifier.weight(1f)
            )
        }
        return
    }

    val lang = AppLanguage.fromWire(data.profile.preferredLanguage)
    val strings = NovaStrings.get(lang)
    val subTabLabels = listOf(strings.knowMeTab, strings.recordsTab, strings.settingsTab, "Devices")

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("profile_hub_screen")
    ) {
        // Segmented top header + Sync badge
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.profileTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    val nova = MaterialTheme.novaColors
                    val syncIcon = when (data.syncStatus) {
                        SyncStatus.SYNCED -> Icons.Rounded.CloudDone
                        SyncStatus.PENDING_SYNC -> Icons.Rounded.CloudSync
                        else -> Icons.Rounded.CloudOff
                    }
                    val syncTint = when (data.syncStatus) {
                        SyncStatus.SYNCED -> nova.greenAccent
                        SyncStatus.PENDING_SYNC -> nova.orangeAccent
                        else -> nova.coralAccent
                    }
                    DuoStatPill(
                        icon = syncIcon,
                        value = data.syncStatus.label,
                        tint = syncTint
                    )
                }

                val novaTabs = MaterialTheme.novaColors
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    subTabLabels.forEachIndexed { idx, label ->
                        val active = selectedSubTab == idx
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedSubTab = idx }
                                .testTag("profile_tab_$idx"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) novaTabs.greenSoft else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.5.dp,
                                if (active) novaTabs.greenAccent else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (active) novaTabs.onGreenSoft else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp, horizontal = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        when (selectedSubTab) {
            0 -> KnowMeTabContent(
                data = data,
                onSaveMemory = onSaveMemory,
                onConfirmMemory = onConfirmMemory,
                onDeleteMemory = onDeleteMemory,
                onReopenOnboarding = onReopenOnboarding,
                onOpenAiChat = { showAiChatOverlay = true },
                modifier = Modifier.weight(1f)
            )

            1 -> AcademicRecordsTabContent(
                data = data,
                onSaveAcademicRecord = onSaveAcademicRecord,
                onDeleteAcademicRecord = onDeleteAcademicRecord,
                modifier = Modifier.weight(1f)
            )

            2 -> Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LanguageAndModeQuickCard(
                    currentLanguage = lang,
                    currentMode = AccountabilityMode.fromWire(data.profile.accountabilityMode),
                    onUpdate = onSetLanguageAndMode
                )
                SettingsScreen(
                    data = data,
                    userEmail = userEmail,
                    platformStatus = platformStatus,
                    onSaveSettings = onSaveSettings,
                    onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onToggleMonitoringPaused = onToggleMonitoringPaused,
                    onSyncUsageNow = onSyncUsageNow,
                    onSaveAppRule = onSaveAppRule,
                    onDeleteAppRule = onDeleteAppRule,
                    onRefreshPermissions = onRefreshPermissions,
                    onSignOut = onSignOut,
                    wakeAlarmConfig = wakeAlarmConfig,
                    wakeAlarms = wakeAlarms,
                    isWakeAlarmAiGenerating = isWakeAlarmAiGenerating,
                    onSaveWakeAlarm = onSaveWakeAlarm,
                    onToggleWakeAlarm = onToggleWakeAlarm,
                    onDeleteWakeAlarm = onDeleteWakeAlarm,
                    onUpdateWakeAlarm = onUpdateWakeAlarm,
                    onToggleFavoriteWakeMessage = onToggleFavoriteWakeMessage,
                    onGenerateAiWakeMessage = onGenerateAiWakeMessage,
                    onRemoveCachedAiWakeMessage = onRemoveCachedAiWakeMessage,
                    aiSlots = aiSlots,
                    aiManualOverrideSlotId = aiManualOverrideSlotId,
                    onUpsertAiSlot = onUpsertAiSlot,
                    onDeleteAiSlot = onDeleteAiSlot,
                    onClearAiCooldown = onClearAiCooldown,
                    onSetAiManualOverride = onSetAiManualOverride,
                    onOpenAllowedApps = onOpenAllowedApps,
                    modifier = Modifier.weight(1f)
                )
            }

            else -> DevicesAndSyncScreen(
                devices = devices,
                localDeviceId = localDeviceId,
                activeFocusLease = activeFocusLease,
                offlinePendingSessions = offlinePendingSessions,
                syncStatus = data.syncStatus,
                wakeAlarmPrimaryDeviceId = wakeAlarmConfig.primaryDeviceId,
                onTransferLeaseHere = onTransferLeaseHere,
                onReconcileOfflineNow = onReconcileOfflineNow,
                onRenameDevice = onRenameDevice,
                onRevokeDevice = onRevokeDevice,
                onRemoveDevice = onRemoveDevice,
                vaultId = vaultId,
                localKeyFingerprint = localKeyFingerprint,
                transportStatus = transportStatus,
                trustedDevices = trustedDevices,
                pairingInvites = pairingInvites,
                securityAuditLogs = securityAuditLogs,
                activeQrPayload = activeQrPayload,
                onCreatePairingInvite = onCreatePairingInvite,
                onJoinWithPairingCode = onJoinWithPairingCode,
                onApprovePairingClaim = onApprovePairingClaim,
                onConnectLanManual = onConnectLanManual,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KnowMeTabContent(
    data: StudyDashboardData,
    onSaveMemory: (String, MemoryCategory, String, String) -> Unit,
    onConfirmMemory: (PersonalMemory) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onReopenOnboarding: () -> Unit,
    onOpenAiChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingMemory by remember { mutableStateOf<PersonalMemory?>(null) }
    var showAddMemory by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 880.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val nova = MaterialTheme.novaColors
            DuoCard(borderColor = nova.skyAccent) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${data.profile.displayName} • ${data.profile.academicLevel} ${data.profile.academicGroup} ${data.profile.examYear}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${data.profile.educationBoard} Board • ${data.profile.collegeName.ifBlank { "Add your college" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DuoStatPill(
                        icon = Icons.Rounded.School,
                        value = "${data.profileCompletenessPercent}%",
                        tint = nova.greenAccent
                    )
                }

                DuoProgressBar(
                    progress = data.profileCompletenessPercent / 100f,
                    fillColor = nova.skyAccent
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onReopenOnboarding,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("profile_edit_onboarding_button")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit Profile")
                    }
                    OutlinedButton(
                        onClick = onOpenAiChat,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("profile_open_ai_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("AI Companion")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Know Me Memory (${data.memories.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = { showAddMemory = true },
                    modifier = Modifier.testTag("add_memory_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Memory")
                }
            }

            if (data.memories.isEmpty()) {
                DuoCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null, tint = nova.purpleAccent)
                        Text(
                            text = "Save goals, coaching times, or study preferences so NOVA stays sharp.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                data.memories.forEach { memory ->
                    val source = MemorySource.fromWire(memory.source)
                    val category = MemoryCategory.fromWire(memory.category)
                    val (sourceBg, sourceText) = when (source) {
                        MemorySource.USER -> nova.greenSoft to nova.onGreenSoft
                        MemorySource.AI_INFERRED -> nova.goldSoft to nova.onGoldSoft
                        MemorySource.DOCUMENT -> nova.purpleSoft to nova.onPurpleSoft
                        MemorySource.SYSTEM -> nova.skySoft to nova.onSkySoft
                    }
                    DuoCard(
                        borderColor = if (!memory.confirmedByUser) nova.goldAccent else MaterialTheme.colorScheme.outlineVariant,
                        contentPadding = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(shape = RoundedCornerShape(8.dp), color = nova.skySoft) {
                                    Text(
                                        text = category.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = nova.onSkySoft,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = sourceBg
                                ) {
                                    Text(
                                        text = source.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sourceText,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                if (!memory.confirmedByUser) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = nova.goldSoft) {
                                        Text(
                                            text = "Needs Confirm",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = nova.onGoldSoft,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            Row {
                                if (!memory.confirmedByUser) {
                                    IconButton(
                                        onClick = { onConfirmMemory(memory) },
                                        modifier = Modifier.testTag("confirm_memory_${memory.id}")
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = "Confirm memory", tint = nova.greenAccent)
                                    }
                                }
                                IconButton(onClick = { editingMemory = memory }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit memory")
                                }
                                IconButton(
                                    onClick = { onDeleteMemory(memory.id) },
                                    modifier = Modifier.testTag("delete_memory_${memory.id}")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory", tint = nova.coralAccent)
                                }
                            }
                        }
                        Text(text = memory.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = memory.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showAddMemory || editingMemory != null) {
        EditMemoryDialog(
            initial = editingMemory,
            onDismiss = {
                showAddMemory = false
                editingMemory = null
            },
            onSave = { cat, title, content ->
                onSaveMemory(editingMemory?.id.orEmpty(), cat, title, content)
                showAddMemory = false
                editingMemory = null
            }
        )
    }
}

@Composable
private fun AcademicRecordsTabContent(
    data: StudyDashboardData,
    onSaveAcademicRecord: (String, String, String, String, Double, Double, String) -> Unit,
    onDeleteAcademicRecord: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingRecord by remember { mutableStateOf<AcademicRecord?>(null) }
    var showAddRecord by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 880.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Exam Score History (${data.academicRecords.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = { showAddRecord = true },
                    modifier = Modifier.testTag("add_exam_record_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Log Exam")
                }
            }

            val novaRecords = MaterialTheme.novaColors
            DuoCard(containerColor = novaRecords.purpleSoft, borderColor = novaRecords.purpleAccent, contentPadding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = novaRecords.purpleAccent)
                    Text(
                        text = "Manual exam logging active now. Answer-sheet & marksheet OCR extraction unlocks in PART 3.",
                        style = MaterialTheme.typography.bodySmall,
                        color = novaRecords.onPurpleSoft
                    )
                }
            }

            if (data.academicRecords.isEmpty()) {
                DuoCard {
                    Text(
                        text = "No exam marks logged yet. Record your college CTs, weekly tests, or mock scores.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                data.academicRecords.forEach { rec ->
                    val pct = if (rec.maxMarks > 0.0) (rec.marks / rec.maxMarks).toFloat().coerceIn(0f, 1f) else 0f
                    DuoCard(contentPadding = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.examTitle, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${rec.subjectName} • ${rec.examDateKey}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(shape = RoundedCornerShape(10.dp), color = novaRecords.greenSoft) {
                                Text(
                                    text = "${rec.grade} (${rec.marks.toInt()}/${rec.maxMarks.toInt()})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = novaRecords.onGreenSoft,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            IconButton(onClick = { editingRecord = rec }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit record")
                            }
                            IconButton(onClick = { onDeleteAcademicRecord(rec.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete record", tint = novaRecords.coralAccent)
                            }
                        }
                        DuoProgressBar(progress = pct, height = 10.dp)
                        if (rec.topicNotes.isNotBlank()) {
                            Text(
                                text = rec.topicNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddRecord || editingRecord != null) {
        EditAcademicRecordDialog(
            initial = editingRecord,
            onDismiss = {
                showAddRecord = false
                editingRecord = null
            },
            onSave = { title, subj, dateKey, marks, maxMarks, notes ->
                onSaveAcademicRecord(editingRecord?.id.orEmpty(), title, subj, dateKey, marks, maxMarks, notes)
                showAddRecord = false
                editingRecord = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageAndModeQuickCard(
    currentLanguage: AppLanguage,
    currentMode: AccountabilityMode,
    onUpdate: (AppLanguage, AccountabilityMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Language & HSC Accountability Mode", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = currentLanguage == lang,
                    onClick = { onUpdate(lang, currentMode) },
                    label = { Text(lang.displayLabel) }
                )
            }
            AccountabilityMode.entries.forEach { mode ->
                FilterChip(
                    selected = currentMode == mode,
                    onClick = { onUpdate(currentLanguage, mode) },
                    label = { Text(mode.label) }
                )
            }
        }
    }
}
