package com.example.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.alarm.WakeAlarmActivity
import com.example.alarm.WakeAlarmConfig
import com.example.alarm.WakeAlarmMessages
import com.example.alarm.WakeAlarmScheduler
import com.example.alarm.WakeLightSensorReader
import com.example.alarm.WakeRoutineForegroundService
import com.example.ui.components.SectionHeader
import com.example.ui.components.SproutCard
import com.example.ui.theme.novaColors
import java.util.Date
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WakeAlarmSettingsCard(
    alarms: List<WakeAlarmConfig>,
    hasNotificationPermission: Boolean,
    isGeneratingAiMessage: Boolean,
    onSaveAlarm: (WakeAlarmConfig) -> Unit,
    onToggleAlarm: (alarmId: String, enabled: Boolean) -> Unit,
    onDeleteAlarm: (alarmId: String) -> Unit,
    onToggleFavoriteMessage: (alarmId: String, msgId: String) -> Unit,
    onGenerateAiMessage: (alarmId: String) -> Unit,
    onRemoveCachedAiMessage: (alarmId: String, msgText: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val nova = MaterialTheme.novaColors
    var editingAlarm by remember { mutableStateOf<WakeAlarmConfig?>(null) }
    var isEditingNew by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var liveLux by remember { mutableStateOf<Float?>(null) }

    val canExact = WakeAlarmScheduler.canScheduleExactAlarms(context)
    val canFullScreen = WakeAlarmScheduler.canUseFullScreenIntent(context)
    val ignoringBattery = WakeAlarmScheduler.isIgnoringBatteryOptimizations(context)
    val hasLightSensor = remember(context) { WakeLightSensorReader.hasAmbientLightSensor(context) }
    val fgsError by WakeRoutineForegroundService.fgsStartError.collectAsStateWithLifecycle()
    val queuedAlarms by WakeRoutineForegroundService.queuedOccurrences.collectAsStateWithLifecycle()

    LaunchedEffect(showDiagnostics, hasLightSensor) {
        WakeRoutineForegroundService.refreshQueuedOccurrences(context)
        if (showDiagnostics && hasLightSensor) {
            WakeLightSensorReader.observeLux(context).collect { lux ->
                liveLux = lux
            }
        }
    }

    val nextAlarm = remember(alarms) { WakeAlarmScheduler.computeNextScheduledSummary(alarms) }

    SproutCard(modifier = modifier.testTag("wake_alarm_settings_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(
                title = "Multi-Alarm & 25-Min Wake Protocol",
                subtitle = "Native Android AlarmManager + custom audio + room light guard (tablet/phone only)",
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val templateLang = alarms.firstOrNull()?.language ?: com.example.model.AppLanguage.EN
                    val deviceOwner = alarms.firstOrNull()?.primaryDeviceId.orEmpty()
                    editingAlarm = WakeAlarmConfig.createNew(
                        existingCount = alarms.size,
                        language = templateLang,
                        primaryDeviceId = deviceOwner
                    )
                    isEditingNew = true
                },
                modifier = Modifier.testTag("add_wake_alarm_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add")
            }
        }

        // Next Scheduled Alarm Banner
        val bannerBg = when {
            nextAlarm == null -> MaterialTheme.colorScheme.surfaceVariant
            nextAlarm.exactScheduleUsed && canExact && hasNotificationPermission && canFullScreen && ignoringBattery -> nova.greenSoft
            else -> nova.goldSoft
        }
        val bannerInk = when {
            nextAlarm == null -> MaterialTheme.colorScheme.onSurfaceVariant
            nextAlarm.exactScheduleUsed && canExact && hasNotificationPermission && canFullScreen && ignoringBattery -> nova.onGreenSoft
            else -> nova.onGoldSoft
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = bannerBg
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (nextAlarm != null) {
                    val nextEpoch = if (nextAlarm.nextTriggerEpochMs > System.currentTimeMillis()) {
                        nextAlarm.nextTriggerEpochMs
                    } else {
                        WakeAlarmScheduler.computeNextTriggerMillis(nextAlarm)
                    }
                    val fmt = DateFormat.getMediumDateFormat(context).format(Date(nextEpoch)) +
                        " • " + DateFormat.getTimeFormat(context).format(Date(nextEpoch))
                    Text(
                        text = "Next Alarm: ${nextAlarm.formattedTime()} (${nextAlarm.label})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = bannerInk
                    )
                    Text(
                        text = if (nextAlarm.exactScheduleUsed && canExact) {
                            "Exact Alarm armed • Triggers $fmt"
                        } else {
                            "Inexact fallback • Grant Exact Alarm in Diagnostics • $fmt"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = bannerInk
                    )
                } else {
                    Text(
                        text = "No Active Alarms Armed",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = bannerInk
                    )
                    Text(
                        text = "Enable an alarm below or tap + Add to schedule a wake-up study routine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = bannerInk
                    )
                }
            }
        }

        // Alarm List
        if (alarms.isEmpty()) {
            Text(
                text = "No alarms created yet. Tap + Add above to create your morning or afternoon study alarm.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                alarms.forEach { alarm ->
                    WakeAlarmRowCard(
                        alarm = alarm,
                        onToggle = { enabled -> onToggleAlarm(alarm.alarmId, enabled) },
                        onEdit = {
                            editingAlarm = alarm
                            isEditingNew = false
                        },
                        onDelete = { onDeleteAlarm(alarm.alarmId) },
                        onPreview = {
                            val resolved = WakeAlarmMessages.resolveAlarmMessageOffline(alarm)
                            context.startActivity(
                                WakeAlarmActivity.createLaunchIntent(
                                    context = context,
                                    alarmId = alarm.alarmId,
                                    isPreview = true,
                                    messageText = resolved.text,
                                    messageStyle = resolved.style.label
                                )
                            )
                        }
                    )
                }
            }
        }

        // Collapsible Hardware & Permission Diagnostics Panel
        OutlinedButton(
            onClick = { showDiagnostics = !showDiagnostics },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("toggle_wake_diagnostics_button")
        ) {
            Icon(
                imageVector = if (showDiagnostics) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Hardware & Permission Diagnostics")
        }

        if (showDiagnostics) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wake_diagnostics_panel"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DiagnosticRow(
                        icon = Icons.Rounded.LightMode,
                        title = "Ambient Light Sensor (Sensor.TYPE_LIGHT)",
                        statusText = if (hasLightSensor) {
                            val luxNote = liveLux?.let { " • Live reading: ${it.roundToInt()} lx" } ?: " • Listening..."
                            "Present$luxNote (Reliable when screen/service active)"
                        } else {
                            "Not present on this hardware — uses Manual (Unverified) fallback"
                        },
                        ok = hasLightSensor
                    )
                    DiagnosticRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "Post Notifications (Android 13+)",
                        statusText = if (hasNotificationPermission) "Granted" else "Not granted — enable in Settings above",
                        ok = hasNotificationPermission
                    )
                    DiagnosticRow(
                        icon = Icons.Rounded.Schedule,
                        title = "Exact Alarm Access (SCHEDULE_EXACT_ALARM)",
                        statusText = if (canExact) "Granted (setAlarmClock active)" else "Denied — Android may delay alarms in Doze mode",
                        ok = canExact,
                        actionLabel = if (!canExact) "Grant" else null,
                        onAction = {
                            WakeAlarmScheduler.createRequestExactAlarmIntent(context)?.let {
                                runCatching { context.startActivity(it) }
                            }
                        }
                    )
                    DiagnosticRow(
                        icon = Icons.Rounded.Alarm,
                        title = "Full-Screen Alarm Intent (Android 14+)",
                        statusText = if (canFullScreen) "Granted" else "Restricted — lock-screen wake screen may appear as notification",
                        ok = canFullScreen,
                        actionLabel = if (!canFullScreen) "Grant" else null,
                        onAction = {
                            WakeAlarmScheduler.createFullScreenIntentSettingsIntent(context)?.let {
                                runCatching { context.startActivity(it) }
                            }
                        }
                    )
                    DiagnosticRow(
                        icon = Icons.Rounded.BatteryAlert,
                        title = "Battery Optimization Exemption",
                        statusText = if (ignoringBattery) {
                            "Unrestricted (Exempt from battery kills)"
                        } else {
                            "Optimized — recommend setting NOVA to Unrestricted for reliable Walpad 8G morning wake"
                        },
                        ok = ignoringBattery,
                        actionLabel = if (!ignoringBattery) "Battery Settings" else null,
                        actionTag = "open_battery_optimization_button",
                        onAction = {
                            runCatching {
                                context.startActivity(WakeAlarmScheduler.createBatteryOptimizationSettingsIntent(context))
                            }
                        }
                    )
                    if (!fgsError.isNullOrBlank()) {
                        DiagnosticRow(
                            icon = Icons.Rounded.WarningAmber,
                            title = "Foreground Wake Service Issue",
                            statusText = fgsError ?: "",
                            ok = false,
                            actionLabel = "Clear",
                            onAction = { WakeRoutineForegroundService.clearFgsError() }
                        )
                    }
                    if (queuedAlarms.isNotEmpty()) {
                        DiagnosticRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Queued Simultaneous Alarms (${queuedAlarms.size})",
                            statusText = queuedAlarms.joinToString(", ") { it.label },
                            ok = true,
                            actionLabel = "Clear Queue",
                            onAction = { WakeRoutineForegroundService.clearQueuedOccurrences(context) }
                        )
                    }
                }
            }
        }
    }

    val activeDraft = editingAlarm
    if (activeDraft != null) {
        val liveAlarm = if (isEditingNew) {
            activeDraft
        } else {
            alarms.firstOrNull { it.alarmId == activeDraft.alarmId } ?: activeDraft
        }
        WakeAlarmEditorDialog(
            initialConfig = liveAlarm,
            isNewAlarm = isEditingNew,
            isGeneratingAiMessage = isGeneratingAiMessage,
            onSave = { updated ->
                editingAlarm = null
                onSaveAlarm(updated)
            },
            onDismiss = { editingAlarm = null },
            onToggleFavoriteMessage = onToggleFavoriteMessage,
            onGenerateAiMessage = onGenerateAiMessage,
            onRemoveCachedAiMessage = onRemoveCachedAiMessage
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WakeAlarmRowCard(
    alarm: WakeAlarmConfig,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPreview: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wake_alarm_item_${alarm.alarmId}"),
        shape = MaterialTheme.shapes.medium,
        color = if (alarm.enabled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            if (alarm.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = alarm.formattedTime(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "${alarm.label} • ${alarm.repeatSummary()}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("wake_alarm_toggle_${alarm.alarmId}")
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (alarm.lightRoutineEnabled) {
                    AssistChip(
                        onClick = onEdit,
                        leadingIcon = {
                            Icon(Icons.Rounded.LightMode, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("${alarm.lightRoutineMinutes}m Light >= ${alarm.lightThresholdLux.roundToInt()} lx") }
                    )
                }
                AssistChip(
                    onClick = onEdit,
                    leadingIcon = {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(alarm.effectiveStudyAudioLabel()) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onPreview,
                    modifier = Modifier.testTag("wake_alarm_preview_${alarm.alarmId}")
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview")
                }
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("wake_alarm_edit_${alarm.alarmId}")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit")
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("wake_alarm_delete_${alarm.alarmId}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete alarm ${alarm.label}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    statusText: String,
    ok: Boolean,
    actionLabel: String? = null,
    actionTag: String? = null,
    onAction: () -> Unit = {}
) {
    val nova = MaterialTheme.novaColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (ok) nova.greenAccent else nova.goldAccent,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(text = title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (actionLabel != null) {
            OutlinedButton(
                onClick = onAction,
                modifier = if (actionTag != null) Modifier.testTag(actionTag) else Modifier
            ) {
                Text(actionLabel)
            }
        }
    }
}
