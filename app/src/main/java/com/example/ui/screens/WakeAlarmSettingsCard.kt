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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.example.alarm.WakeAlarmActivity
import com.example.alarm.WakeAlarmConfig
import com.example.alarm.WakeAlarmMessages
import com.example.alarm.WakeAlarmScheduler
import com.example.alarm.WakeLightSensorReader
import com.example.alarm.WakeMessageStyle
import com.example.alarm.WakeMusicSynthesizer
import com.example.alarm.WakeMusicTrack
import com.example.model.AppLanguage
import com.example.model.DayOfWeekKey
import com.example.ui.components.SectionHeader
import com.example.ui.components.SproutCard
import com.example.ui.theme.novaColors
import java.util.Date
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WakeAlarmSettingsCard(
    config: WakeAlarmConfig,
    hasNotificationPermission: Boolean,
    isGeneratingAiMessage: Boolean,
    onUpdateConfig: (showBanner: Boolean, (WakeAlarmConfig) -> WakeAlarmConfig) -> Unit,
    onToggleFavoriteMessage: (String) -> Unit,
    onGenerateAiMessage: () -> Unit,
    onRemoveCachedAiMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val nova = MaterialTheme.novaColors
    var showTimePicker by remember { mutableStateOf(false) }
    var isAudioPreviewing by remember { mutableStateOf(false) }
    val previewSynth = remember(context) { WakeMusicSynthesizer(context.applicationContext) }

    DisposableEffect(previewSynth) {
        onDispose {
            previewSynth.stop()
            isAudioPreviewing = false
        }
    }

    val canExact = WakeAlarmScheduler.canScheduleExactAlarms(context)
    val canFullScreen = WakeAlarmScheduler.canUseFullScreenIntent(context)
    val hasLightSensor = remember(context) { WakeLightSensorReader.hasAmbientLightSensor(context) }
    val resolvedPreview = remember(config) { WakeAlarmMessages.resolveAlarmMessageOffline(config) }

    SproutCard(modifier = modifier.testTag("wake_alarm_settings_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(
                title = "Morning Wake-Up & Light Routine Alarm",
                subtitle = "Runs locally on this Android phone/tablet only • Exact AlarmManager + 10-min light check",
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = config.enabled,
                onCheckedChange = { enabled ->
                    onUpdateConfig(true) { it.copy(enabled = enabled) }
                },
                modifier = Modifier.testTag("wake_alarm_enable_switch")
            )
        }

        // Honest Scheduling & Permission Banner
        val statusBg = when {
            !config.enabled -> MaterialTheme.colorScheme.surfaceVariant
            config.exactScheduleUsed && canExact && hasNotificationPermission && canFullScreen -> nova.greenSoft
            else -> nova.goldSoft
        }
        val statusInk = when {
            !config.enabled -> MaterialTheme.colorScheme.onSurfaceVariant
            config.exactScheduleUsed && canExact && hasNotificationPermission && canFullScreen -> nova.onGreenSoft
            else -> nova.onGoldSoft
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = statusBg
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val statusTitle = when {
                    !config.enabled -> "Alarm Off"
                    config.exactScheduleUsed && canExact -> "Exact Alarm Scheduled (${config.formattedTime()})"
                    else -> "Inexact Fallback Scheduled (${config.formattedTime()})"
                }
                val nextText = if (config.enabled && config.nextTriggerEpochMs > 0L) {
                    val fmt = DateFormat.getMediumDateFormat(context).format(Date(config.nextTriggerEpochMs)) +
                        " • " + DateFormat.getTimeFormat(context).format(Date(config.nextTriggerEpochMs))
                    "Next trigger: $fmt"
                } else {
                    "Enable switch above to arm next morning alarm."
                }
                Text(
                    text = statusTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = statusInk
                )
                Text(
                    text = nextText,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusInk
                )
                if (config.enabled && !canExact) {
                    Text(
                        text = "Exact Alarm permission is not granted. Android may delay this alarm in Doze mode until granted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = statusInk
                    )
                    WakeAlarmScheduler.createRequestExactAlarmIntent(context)?.let { intent ->
                        OutlinedButton(
                            onClick = { runCatching { context.startActivity(intent) } },
                            modifier = Modifier.testTag("grant_exact_alarm_button")
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Grant Exact Alarm Access")
                        }
                    }
                }
                if (config.enabled && !hasNotificationPermission) {
                    Text(
                        text = "Notification permission is off — enable Notifications above so full-screen wake alerts appear on lock screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = statusInk
                    )
                }
                if (config.enabled && !canFullScreen) {
                    Text(
                        text = "Full-Screen Alarm permission (Android 14+) is off — without it, the wake alarm shows as a high-priority notification instead of waking the lock screen automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = statusInk
                    )
                    WakeAlarmScheduler.createFullScreenIntentSettingsIntent(context)?.let { fsIntent ->
                        OutlinedButton(
                            onClick = { runCatching { context.startActivity(fsIntent) } },
                            modifier = Modifier.testTag("grant_full_screen_intent_button")
                        ) {
                            Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Grant Full-Screen Alarm")
                        }
                    }
                }
            }
        }

        // Time + Label + Repeat Days
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { showTimePicker = true },
                modifier = Modifier
                    .height(54.dp)
                    .testTag("wake_alarm_time_button")
            ) {
                Icon(Icons.Rounded.Alarm, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = config.formattedTime(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            OutlinedTextField(
                value = config.label,
                onValueChange = { next ->
                    if (next.length <= 60) {
                        onUpdateConfig(false) { it.copy(label = next) }
                    }
                },
                label = { Text("Alarm label") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("wake_alarm_label_input")
            )
        }

        Text("Repeat Days (empty = one-shot alarm)", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DayOfWeekKey.entries.forEach { day ->
                val selected = day in config.repeatDays
                FilterChip(
                    selected = selected,
                    onClick = {
                        onUpdateConfig(false) { cur ->
                            val nextDays = if (day in cur.repeatDays) {
                                cur.repeatDays - day
                            } else {
                                cur.repeatDays + day
                            }
                            cur.copy(repeatDays = nextDays)
                        }
                    },
                    label = { Text(day.shortLabel) },
                    modifier = Modifier.testTag("wake_day_${day.name}")
                )
            }
            FilterChip(
                selected = config.repeatDays.isEmpty(),
                onClick = { onUpdateConfig(false) { it.copy(repeatDays = emptySet()) } },
                label = { Text("One-Shot") }
            )
        }

        // Language & Personality Style
        Text("Wake Message Language & Personality", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = config.language == lang,
                    onClick = { onUpdateConfig(false) { it.copy(language = lang) } },
                    label = { Text(lang.displayLabel) },
                    modifier = Modifier.testTag("wake_lang_${lang.code}")
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            WakeMessageStyle.entries.forEach { st ->
                FilterChip(
                    selected = config.style == st,
                    onClick = { onUpdateConfig(false) { it.copy(style = st) } },
                    label = { Text(if (config.language == AppLanguage.BN) st.bnLabel else st.label) },
                    modifier = Modifier.testTag("wake_style_${st.name}")
                )
            }
        }

        // Custom message + Preset/AI library + Favorites rotation
        OutlinedTextField(
            value = config.customMessage,
            onValueChange = { next ->
                if (next.length <= 300) {
                    onUpdateConfig(false) { it.copy(customMessage = next) }
                }
            },
            label = { Text("Custom wake message (leave blank to rotate presets & favorites)") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wake_custom_msg_input")
        )

        if (config.customMessage.isNotBlank()) {
            TextButton(onClick = { onUpdateConfig(false) { it.copy(customMessage = "") } }) {
                Text("Clear Custom Message & Resume Favorite Rotation")
            }
        }

        val presets = remember(config.style, config.language) {
            WakeAlarmMessages.libraryFor(config.style, config.language)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Preset & Favorite Messages",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = if (config.favoriteMessageIds.isNotEmpty()) {
                        "Rotating between ${config.favoriteMessageIds.size} favorited message(s) offline"
                    } else {
                        "Tap star to rotate favorites, or tap Use to lock one message"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onGenerateAiMessage,
                enabled = !isGeneratingAiMessage,
                modifier = Modifier.testTag("generate_ai_wake_msg_button")
            ) {
                if (isGeneratingAiMessage) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text("AI Message")
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { item ->
                val isFav = item.id in config.favoriteMessageIds
                val isSelectedCustom = config.customMessage.trim() == item.text
                WakeMessageOptionRow(
                    text = item.text,
                    badge = if (isSelectedCustom) "Active Preset" else item.style.label,
                    isFavorite = isFav,
                    isSelected = isSelectedCustom,
                    onToggleFavorite = { onToggleFavoriteMessage(item.id) },
                    onUseMessage = { onUpdateConfig(false) { it.copy(customMessage = item.text) } }
                )
            }

            if (config.cachedAiMessages.isNotEmpty()) {
                Text(
                    text = "Locally Cached AI Messages (${config.cachedAiMessages.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                config.cachedAiMessages.forEachIndexed { idx, txt ->
                    val aiId = "ai_cached_$idx"
                    val isFav = aiId in config.favoriteMessageIds
                    val isSelectedCustom = config.customMessage.trim() == txt
                    WakeMessageOptionRow(
                        text = txt,
                        badge = "AI Cached Offline",
                        isFavorite = isFav,
                        isSelected = isSelectedCustom,
                        onToggleFavorite = { onToggleFavoriteMessage(aiId) },
                        onUseMessage = { onUpdateConfig(false) { it.copy(customMessage = txt) } },
                        onDelete = { onRemoveCachedAiMessage(txt) }
                    )
                }
            }
        }

        // Snooze & Vibration
        Text("Snooze & Haptics", style = MaterialTheme.typography.titleSmall)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Snooze duration", style = MaterialTheme.typography.bodyMedium)
                Text("${config.snoozeMinutes} min", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = config.snoozeMinutes.toFloat(),
                onValueChange = { next ->
                    onUpdateConfig(false) { it.copy(snoozeMinutes = next.roundToInt().coerceIn(1, 30)) }
                },
                valueRange = 1f..30f
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Maximum snoozes", style = MaterialTheme.typography.bodyMedium)
                Text("${config.maxSnoozes}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = config.maxSnoozes.toFloat(),
                onValueChange = { next ->
                    onUpdateConfig(false) { it.copy(maxSnoozes = next.roundToInt().coerceIn(0, 5)) }
                },
                valueRange = 0f..5f,
                steps = 4
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Gentle vibration", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Vibrates gently when the alarm triggers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = config.vibrationEnabled,
                onCheckedChange = { v -> onUpdateConfig(false) { it.copy(vibrationEnabled = v) } }
            )
        }

        // Light Confirmation Routine
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant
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
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.LightMode, contentDescription = null, tint = nova.goldAccent)
                        Column {
                            Text("Room Light Confirmation Routine", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (hasLightSensor) {
                                    "Uses Android ambient light sensor (never uses camera)."
                                } else {
                                    "No ambient light sensor on this device — uses Manual (Unverified) fallback."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = config.lightRoutineEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateConfig(false) { it.copy(lightRoutineEnabled = enabled) }
                        },
                        modifier = Modifier.testTag("wake_light_routine_switch")
                    )
                }

                if (config.lightRoutineEnabled) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Brightness threshold", style = MaterialTheme.typography.bodyMedium)
                        Text("${config.lightThresholdLux.roundToInt()} lx", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = config.lightThresholdLux,
                        onValueChange = { lux ->
                            val snapped = ((lux / 5f).roundToInt() * 5f).coerceIn(20f, 350f)
                            onUpdateConfig(false) { it.copy(lightThresholdLux = snapped) }
                        },
                        valueRange = 20f..350f
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Confirmation duration", style = MaterialTheme.typography.bodyMedium)
                        Text("${config.lightRoutineMinutes} min", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = config.lightRoutineMinutes.toFloat(),
                        onValueChange = { mins ->
                            onUpdateConfig(false) { it.copy(lightRoutineMinutes = mins.roundToInt().coerceIn(1, 30)) }
                        },
                        valueRange = 1f..30f
                    )
                }
            }
        }

        // Gentle Synthesized Instrumental Music
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant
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
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = nova.skyAccent)
                        Column {
                            Text("Gentle Synthesized Music", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Original low-volume audio; never overrides max system volume.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = config.musicEnabled,
                        onCheckedChange = { enabled ->
                            if (!enabled) {
                                previewSynth.stop()
                                isAudioPreviewing = false
                            }
                            onUpdateConfig(false) { it.copy(musicEnabled = enabled) }
                        }
                    )
                }

                if (config.musicEnabled) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WakeMusicTrack.entries.forEach { tr ->
                            FilterChip(
                                selected = config.musicTrack == tr,
                                onClick = {
                                    previewSynth.stop()
                                    isAudioPreviewing = false
                                    onUpdateConfig(false) { it.copy(musicTrack = tr) }
                                },
                                label = { Text(tr.label) }
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Track output level", style = MaterialTheme.typography.bodyMedium)
                        Text("${config.musicVolumePercent}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = config.musicVolumePercent.toFloat(),
                        onValueChange = { pct ->
                            val clamped = pct.roundToInt().coerceIn(5, 70)
                            previewSynth.updateVolume(clamped)
                            onUpdateConfig(false) { it.copy(musicVolumePercent = clamped) }
                        },
                        valueRange = 5f..70f
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (isAudioPreviewing) {
                                    previewSynth.stop()
                                    isAudioPreviewing = false
                                } else {
                                    previewSynth.playPreview(config.musicTrack, config.musicVolumePercent)
                                    isAudioPreviewing = config.musicTrack != WakeMusicTrack.SILENT
                                }
                            },
                            enabled = config.musicTrack != WakeMusicTrack.SILENT,
                            modifier = Modifier.testTag("preview_wake_music_button")
                        ) {
                            Icon(
                                imageVector = if (isAudioPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isAudioPreviewing) "Stop Sound" else "Test Sound")
                        }
                    }
                }
            }
        }

        // Launch full alarm screen preview
        Button(
            onClick = {
                previewSynth.stop()
                isAudioPreviewing = false
                val intent = WakeAlarmActivity.createLaunchIntent(
                    context = context,
                    isPreview = true,
                    messageText = resolvedPreview.text,
                    messageStyle = resolvedPreview.style.label
                )
                context.startActivity(intent)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("preview_wake_alarm_screen_button")
        ) {
            Icon(Icons.Rounded.Visibility, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Preview Alarm & Light Routine Screen", fontWeight = FontWeight.Bold)
        }
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = config.hour,
            initialMinute = config.minute,
            is24Hour = DateFormat.is24HourFormat(context)
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Wake-Up Time") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                Button(
                    onClick = {
                        showTimePicker = false
                        onUpdateConfig(true) {
                            it.copy(hour = pickerState.hour, minute = pickerState.minute)
                        }
                    }
                ) {
                    Text("Set Time")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun WakeMessageOptionRow(
    text: String,
    badge: String,
    isFavorite: Boolean,
    isSelected: Boolean,
    onToggleFavorite: () -> Unit,
    onUseMessage: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val nova = MaterialTheme.novaColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = if (isSelected) nova.skySoft else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isSelected) nova.skyAccent else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) nova.onSkySoft else MaterialTheme.colorScheme.primary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = if (isFavorite) "Remove favorite" else "Favorite message",
                            tint = if (isFavorite) nova.goldAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onUseMessage) {
                        Text(if (isSelected) "Selected" else "Use")
                    }
                    if (onDelete != null) {
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove cached AI message",
                                tint = nova.coralAccent
                            )
                        }
                    }
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = if (isSelected) nova.onSkySoft else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
