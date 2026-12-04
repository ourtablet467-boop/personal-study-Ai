package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.CompanionMood
import com.example.model.FocusOutcome
import com.example.viewmodel.FocusSessionState

@Composable
fun FocusSessionDialog(
    state: FocusSessionState,
    companionName: String,
    onToggleRunning: () -> Unit,
    onAddDistraction: () -> Unit,
    onFinish: (FocusOutcome, String) -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isActive) return

    var reflectionNote by remember { mutableStateOf("") }
    val targetSeconds = (state.targetMinutes * 60).coerceAtLeast(60)
    val progress = (state.elapsedSeconds.toFloat() / targetSeconds.toFloat()).coerceIn(0f, 1f)
    val minutes = state.elapsedSeconds / 60
    val seconds = state.elapsedSeconds % 60
    val timeLabel = "%02d:%02d".format(minutes, seconds)

    val mascotMood = when {
        state.distractionMinutes >= 5 -> CompanionMood.DISAPPOINTED
        !state.isRunning -> CompanionMood.IDLE
        progress >= 1f -> CompanionMood.CELEBRATING
        else -> CompanionMood.HAPPY
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.subjectName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (state.topicTitle.isNotBlank()) {
                            Text(
                                text = state.topicTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_focus_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel focus session"
                        )
                    }
                }

                SproutMascot(
                    mood = mascotMood,
                    size = 112.dp
                )

                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary
                )

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Text(
                    text = "$companionName is focusing with you • Target ${state.targetMinutes}m • Distractions: ${state.distractionMinutes}m",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(
                        onClick = onToggleRunning,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("focus_pause_resume_button")
                    ) {
                        Icon(
                            imageVector = if (state.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (state.isRunning) "Pause" else "Resume")
                    }

                    OutlinedButton(
                        onClick = onAddDistraction,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("focus_add_distraction_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("+1m Distracted")
                    }
                }

                OutlinedTextField(
                    value = reflectionNote,
                    onValueChange = { if (it.length <= 300) reflectionNote = it },
                    label = { Text("Quick reflection (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        onClick = { onFinish(FocusOutcome.SETBACK, reflectionNote) },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("focus_log_setback_button"),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Log Setback")
                    }

                    Button(
                        onClick = { onFinish(FocusOutcome.COMPLETED, reflectionNote) },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp)
                            .testTag("focus_complete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Complete & Save")
                    }
                }
            }
        }
    }
}
