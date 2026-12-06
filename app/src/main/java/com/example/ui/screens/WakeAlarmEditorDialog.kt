package com.example.ui.screens

import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.alarm.WakeAlarmActivity
import com.example.alarm.WakeAlarmConfig
import com.example.alarm.WakeAlarmMessages
import com.example.alarm.WakeAudioUriHelper
import com.example.alarm.WakeLightSensorReader
import com.example.alarm.WakeMessageStyle
import com.example.alarm.WakeMusicSynthesizer
import com.example.alarm.WakeMusicTrack
import com.example.model.AppLanguage
import com.example.model.DayOfWeekKey
import com.example.ui.theme.novaColors
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WakeAlarmEditorDialog(
    initialConfig: WakeAlarmConfig,
    isNewAlarm: Boolean,
    isGeneratingAiMessage: Boolean,
    onSave: (WakeAlarmConfig) -> Unit,
    onDismiss: () -> Unit,
    onToggleFavoriteMessage: (alarmId: String, msgId: String) -> Unit,
    onGenerateAiMessage: (alarmId: String) -> Unit,
    onRemoveCachedAiMessage: (alarmId: String, msgText: String) -> Unit
) {
    val context = LocalContext.current
    val nova = MaterialTheme.novaColors
    var draft by remember(initialConfig.alarmId) { mutableStateOf(initialConfig) }
    var showTimePicker by remember { mutableStateOf(false) }

    // Separate preview state so only one preview audio plays at a time
    var activePreviewKind by remember { mutableStateOf<String?>(null) } // "alarm" | "music" | null
    val previewSynth = remember(context) { WakeMusicSynthesizer(context.applicationContext) }
    val hasLightSensor = remember(context) { WakeLightSensorReader.hasAmbientLightSensor(context) }

    DisposableEffect(previewSynth) {
        onDispose {
            previewSynth.stop()
            activePreviewKind = null
        }
    }

    // Zero-permission SAF OpenDocument audio pickers
    val alarmSoundPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            WakeAudioUriHelper.persistReadPermission(context, uri)
            val display = WakeAudioUriHelper.resolveDisplayName(context, uri, "Custom Alarm Audio")
            previewSynth.stop()
            activePreviewKind = null
            draft = draft.copy(
                alarmSoundUri = uri.toString(),
                alarmSoundName = display
            )
        }
    }

    val studyMusicPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            WakeAudioUriHelper.persistReadPermission(context, uri)
            val display = WakeAudioUriHelper.resolveDisplayName(context, uri, "Custom Study Music")
            previewSynth.stop()
            activePreviewKind = null
            draft = draft.copy(
                musicEnabled = true,
                studyMusicUri = uri.toString(),
                studyMusicName = display
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .testTag("wake_alarm_editor_dialog"),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isNewAlarm) "Add Study Alarm" else "Edit Alarm",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close editor")
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Enable + Time + Label
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                                text = draft.formattedTime(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        OutlinedTextField(
                            value = draft.label,
                            onValueChange = { next ->
                                if (next.length <= 60) draft = draft.copy(label = next)
                            },
                            label = { Text("Alarm label") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("wake_alarm_label_input")
                        )
                    }

                    Text("Repeat Days", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DayOfWeekKey.entries.forEach { day ->
                            val selected = day in draft.repeatDays
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val nextDays = if (day in draft.repeatDays) {
                                        draft.repeatDays - day
                                    } else {
                                        draft.repeatDays + day
                                    }
                                    draft = draft.copy(repeatDays = nextDays)
                                },
                                label = { Text(day.shortLabel) },
                                modifier = Modifier.testTag("wake_day_${day.name}")
                            )
                        }
                        FilterChip(
                            selected = draft.repeatDays.isEmpty(),
                            onClick = { draft = draft.copy(repeatDays = emptySet()) },
                            label = { Text("One-Shot") }
                        )
                    }

                    // 1. Alarm Sound Section (SAF Device Audio + Default Chimes)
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
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = nova.goldAccent)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Alarm Ringtone Audio", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = draft.alarmSoundName.ifBlank { "Default Soft Chimes" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { alarmSoundPicker.launch(arrayOf("audio/*")) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("pick_alarm_audio_button")
                                ) {
                                    Text("Choose Device Audio")
                                }
                                if (draft.alarmSoundUri.isNotBlank()) {
                                    TextButton(
                                        onClick = {
                                            previewSynth.stop()
                                            activePreviewKind = null
                                            draft = draft.copy(
                                                alarmSoundUri = "",
                                                alarmSoundName = "Default Soft Chimes"
                                            )
                                        }
                                    ) {
                                        Text("Use Default")
                                    }
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Alarm volume", style = MaterialTheme.typography.bodyMedium)
                                Text("${draft.alarmVolumePercent}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                            Slider(
                                value = draft.alarmVolumePercent.toFloat(),
                                onValueChange = { pct ->
                                    val clamped = pct.roundToInt().coerceIn(5, 80)
                                    if (activePreviewKind == "alarm") previewSynth.updateVolume(clamped)
                                    draft = draft.copy(alarmVolumePercent = clamped)
                                },
                                valueRange = 5f..80f
                            )

                            OutlinedButton(
                                onClick = {
                                    if (activePreviewKind == "alarm") {
                                        previewSynth.stop()
                                        activePreviewKind = null
                                    } else {
                                        previewSynth.playPreview(
                                            track = WakeMusicTrack.DAWN_CHIMES,
                                            volumePercent = draft.alarmVolumePercent,
                                            customUriString = draft.alarmSoundUri,
                                            isAlertRingMode = true
                                        )
                                        activePreviewKind = "alarm"
                                    }
                                },
                                modifier = Modifier.testTag("preview_alarm_audio_button")
                            ) {
                                Icon(
                                    imageVector = if (activePreviewKind == "alarm") Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (activePreviewKind == "alarm") "Stop Alarm Preview" else "Preview Alarm Audio")
                            }
                        }
                    }

                    // 2. Study Music Section (SAF Device Audio OR Synthesized Track)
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
                                        Text("Wake-Routine Study Music", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = if (draft.studyMusicName.isNotBlank()) {
                                                "Custom: ${draft.studyMusicName}"
                                            } else {
                                                "Built-in: ${draft.musicTrack.label}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = draft.musicEnabled,
                                    onCheckedChange = { enabled ->
                                        if (!enabled && activePreviewKind == "music") {
                                            previewSynth.stop()
                                            activePreviewKind = null
                                        }
                                        draft = draft.copy(musicEnabled = enabled)
                                    }
                                )
                            }

                            if (draft.musicEnabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { studyMusicPicker.launch(arrayOf("audio/*")) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("pick_study_music_button")
                                    ) {
                                        Text("Pick Device Study Music")
                                    }
                                    if (draft.studyMusicUri.isNotBlank()) {
                                        TextButton(
                                            onClick = {
                                                previewSynth.stop()
                                                activePreviewKind = null
                                                draft = draft.copy(studyMusicUri = "", studyMusicName = "")
                                            }
                                        ) {
                                            Text("Clear")
                                        }
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    WakeMusicTrack.entries.forEach { tr ->
                                        FilterChip(
                                            selected = draft.studyMusicUri.isBlank() && draft.musicTrack == tr,
                                            onClick = {
                                                previewSynth.stop()
                                                activePreviewKind = null
                                                draft = draft.copy(
                                                    musicTrack = tr,
                                                    studyMusicUri = "",
                                                    studyMusicName = ""
                                                )
                                            },
                                            label = { Text(tr.label) }
                                        )
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Study music volume", style = MaterialTheme.typography.bodyMedium)
                                    Text("${draft.musicVolumePercent}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                                Slider(
                                    value = draft.musicVolumePercent.toFloat(),
                                    onValueChange = { pct ->
                                        val clamped = pct.roundToInt().coerceIn(5, 70)
                                        if (activePreviewKind == "music") previewSynth.updateVolume(clamped)
                                        draft = draft.copy(musicVolumePercent = clamped)
                                    },
                                    valueRange = 5f..70f
                                )

                                OutlinedButton(
                                    onClick = {
                                        if (activePreviewKind == "music") {
                                            previewSynth.stop()
                                            activePreviewKind = null
                                        } else {
                                            previewSynth.playPreview(
                                                track = draft.musicTrack,
                                                volumePercent = draft.musicVolumePercent,
                                                customUriString = draft.studyMusicUri,
                                                isAlertRingMode = false
                                            )
                                            activePreviewKind = "music"
                                        }
                                    },
                                    enabled = draft.studyMusicUri.isNotBlank() || draft.musicTrack != WakeMusicTrack.SILENT,
                                    modifier = Modifier.testTag("preview_wake_music_button")
                                ) {
                                    Icon(
                                        imageVector = if (activePreviewKind == "music") Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (activePreviewKind == "music") "Stop Music Preview" else "Preview Study Music")
                                }
                            }
                        }
                    }

                    // 3. Light Routine Section (25 min default)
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
                                        Text("Continuous Light Routine", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = if (hasLightSensor) {
                                                "Requires room light >= threshold; pauses & reminds if dark"
                                            } else {
                                                "No light sensor found — uses Manual (Unverified) timer"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = draft.lightRoutineEnabled,
                                    onCheckedChange = { draft = draft.copy(lightRoutineEnabled = it) },
                                    modifier = Modifier.testTag("wake_light_routine_switch")
                                )
                            }

                            if (draft.lightRoutineEnabled) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Brightness threshold", style = MaterialTheme.typography.bodyMedium)
                                    Text("${draft.lightThresholdLux.roundToInt()} lx", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                                Slider(
                                    value = draft.lightThresholdLux,
                                    onValueChange = { lux ->
                                        val snapped = ((lux / 5f).roundToInt() * 5f).coerceIn(20f, 350f)
                                        draft = draft.copy(lightThresholdLux = snapped)
                                    },
                                    valueRange = 20f..350f
                                )

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Routine duration (recommended: 25 min)", style = MaterialTheme.typography.bodyMedium)
                                    Text("${draft.lightRoutineMinutes} min", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                                Slider(
                                    value = draft.lightRoutineMinutes.toFloat(),
                                    onValueChange = { mins ->
                                        draft = draft.copy(lightRoutineMinutes = mins.roundToInt().coerceIn(1, 30))
                                    },
                                    valueRange = 1f..30f
                                )
                            }
                        }
                    }

                    // 4. Snooze, Vibration, Language & Personality
                    Text("Snooze & Haptics", style = MaterialTheme.typography.titleSmall)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Snooze length", style = MaterialTheme.typography.bodyMedium)
                        Text("${draft.snoozeMinutes} min", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = draft.snoozeMinutes.toFloat(),
                        onValueChange = { draft = draft.copy(snoozeMinutes = it.roundToInt().coerceIn(1, 30)) },
                        valueRange = 1f..30f
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Max snoozes (0 = Disabled default)", style = MaterialTheme.typography.bodyMedium)
                        Text("${draft.maxSnoozes}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = draft.maxSnoozes.toFloat(),
                        onValueChange = { draft = draft.copy(maxSnoozes = it.roundToInt().coerceIn(0, 5)) },
                        valueRange = 0f..5f,
                        steps = 4
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Gentle vibration", style = MaterialTheme.typography.titleSmall)
                        Switch(
                            checked = draft.vibrationEnabled,
                            onCheckedChange = { draft = draft.copy(vibrationEnabled = it) }
                        )
                    }

                    // Language, Personality & Message library
                    Text("Wake Message Language & Personality", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = draft.language == lang,
                                onClick = { draft = draft.copy(language = lang) },
                                label = { Text(lang.displayLabel) }
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WakeMessageStyle.entries.forEach { st ->
                            FilterChip(
                                selected = draft.style == st,
                                onClick = { draft = draft.copy(style = st) },
                                label = { Text(if (draft.language == AppLanguage.BN) st.bnLabel else st.label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = draft.customMessage,
                        onValueChange = { next ->
                            if (next.length <= 300) draft = draft.copy(customMessage = next)
                        },
                        label = { Text("Custom wake message (blank rotates presets & favorites)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Preset & Favorite Messages", style = MaterialTheme.typography.titleSmall)
                        if (!isNewAlarm) {
                            OutlinedButton(
                                onClick = { onGenerateAiMessage(draft.alarmId) },
                                enabled = !isGeneratingAiMessage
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
                    }

                    val presets = remember(draft.style, draft.language) {
                        WakeAlarmMessages.libraryFor(draft.style, draft.language)
                    }
                    presets.take(3).forEach { item ->
                        val isFav = item.id in draft.favoriteMessageIds
                        val isSelectedCustom = draft.customMessage.trim() == item.text
                        WakeMessageOptionRow(
                            text = item.text,
                            badge = if (isSelectedCustom) "Active" else item.style.label,
                            isFavorite = isFav,
                            isSelected = isSelectedCustom,
                            onToggleFavorite = {
                                val nextFavs = if (isFav) draft.favoriteMessageIds - item.id else draft.favoriteMessageIds + item.id
                                draft = draft.copy(favoriteMessageIds = nextFavs)
                                if (!isNewAlarm) onToggleFavoriteMessage(draft.alarmId, item.id)
                            },
                            onUseMessage = { draft = draft.copy(customMessage = item.text) }
                        )
                    }

                    if (draft.cachedAiMessages.isNotEmpty()) {
                        draft.cachedAiMessages.forEachIndexed { idx, txt ->
                            val aiId = "ai_cached_$idx"
                            val isFav = aiId in draft.favoriteMessageIds
                            val isSelectedCustom = draft.customMessage.trim() == txt
                            WakeMessageOptionRow(
                                text = txt,
                                badge = "AI Cached",
                                isFavorite = isFav,
                                isSelected = isSelectedCustom,
                                onToggleFavorite = {
                                    val nextFavs = if (isFav) draft.favoriteMessageIds - aiId else draft.favoriteMessageIds + aiId
                                    draft = draft.copy(favoriteMessageIds = nextFavs)
                                    if (!isNewAlarm) onToggleFavoriteMessage(draft.alarmId, aiId)
                                },
                                onUseMessage = { draft = draft.copy(customMessage = txt) },
                                onDelete = {
                                    draft = draft.copy(cachedAiMessages = draft.cachedAiMessages.filterNot { it == txt })
                                    if (!isNewAlarm) onRemoveCachedAiMessage(draft.alarmId, txt)
                                }
                            )
                        }
                    }

                    // Preview Full Wake Screen
                    val resolvedPreview = remember(draft) { WakeAlarmMessages.resolveAlarmMessageOffline(draft) }
                    OutlinedButton(
                        onClick = {
                            previewSynth.stop()
                            activePreviewKind = null
                            val intent = WakeAlarmActivity.createLaunchIntent(
                                context = context,
                                alarmId = draft.alarmId,
                                isPreview = true,
                                messageText = resolvedPreview.text,
                                messageStyle = resolvedPreview.style.label
                            )
                            context.startActivity(intent)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("preview_wake_alarm_screen_button")
                    ) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Preview Alarm & Light Screen")
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Footer Save/Cancel buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            previewSynth.stop()
                            onSave(draft)
                        },
                        modifier = Modifier.testTag("save_wake_alarm_button")
                    ) {
                        Text(if (isNewAlarm) "Save Alarm" else "Update Alarm")
                    }
                }
            }
        }
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = draft.hour,
            initialMinute = draft.minute,
            is24Hour = DateFormat.is24HourFormat(context)
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Alarm Time") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                Button(
                    onClick = {
                        showTimePicker = false
                        draft = draft.copy(hour = pickerState.hour, minute = pickerState.minute)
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
fun WakeMessageOptionRow(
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
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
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
