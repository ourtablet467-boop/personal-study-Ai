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
import androidx.compose.material.icons.rounded.Shield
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
import com.example.model.FocusOutcome
import com.example.model.FocusSessionStatus
import com.example.viewmodel.FocusSessionState

@Composable
fun FocusSessionDialog(
    state: FocusSessionState,
    companionName: String,
    shieldLabel: String = "",
    reducedMotion: Boolean = false,
    onToggleRunning: () -> Unit,
    onAddDistraction: () -> Unit,
    onFinish: (FocusOutcome, FocusSessionStatus, String) -> Unit,
    onCancelSession: () -> Unit
) {
    if (!state.isActive) return

    var reflectionNote by remember(state.sessionId) { mutableStateOf("") }
    val targetSeconds = (state.targetMinutes * 60L).coerceAtLeast(60L)
    val progress = (state.elapsedSeconds.toFloat() / targetSeconds.toFloat()).coerceIn(0f, 1f)
    val hours = state.elapsedSeconds / 3600L
    val minutes = (state.elapsedSeconds % 3600L) / 60L
    val seconds = state.elapsedSeconds % 60L
    val timeLabel = if (hours > 0L) {
        "%02d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }

    val novaState = when {
        state.distractionMinutes >= 5 -> NovaAnimState.FRUSTRATED
        state.distractionMinutes >= 2 -> NovaAnimState.SIDE_EYE
        !state.isRunning -> NovaAnimState.THINKING
        progress >= 1f -> NovaAnimState.CELEBRATING
        else -> NovaAnimState.STUDYING
    }

    Dialog(
        onDismissRequest = { /* Keep session explicitly paused/completed/cancelled via controls */ },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 580.dp)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        onClick = onCancelSession,
                        modifier = Modifier.testTag("close_focus_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel session without saving"
                        )
                    }
                }

                if (shieldLabel.isNotBlank() || state.isOfflineOnly) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (shieldLabel.isNotBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = shieldLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        if (state.isOfflineOnly) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = "Offline • Sync Pending",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("focus_offline_badge")
                                )
                            }
                        }
                    }
                }

                var focusTapKey by remember { mutableStateOf(0L) }
                NovaCharacter(
                    state = novaState,
                    size = 124.dp,
                    reducedMotion = reducedMotion,
                    companionName = companionName,
                    reactionKey = focusTapKey,
                    onTap = { focusTapKey += 1L },
                    modifier = Modifier.testTag("focus_nova_mascot")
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

                val wholeMin = state.elapsedSeconds / 60L
                val statusHint = if (!state.isRunning) "Paused" else if (progress >= 1f) "Target Reached" else "Focused"
                Text(
                    text = "$companionName ($statusHint) • Target ${state.targetMinutes}m • Logged ${wholeMin}m (${state.elapsedSeconds}s) • Distractions: ${state.distractionMinutes}m",
                    style = MaterialTheme.typography.bodySmall,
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = onCancelSession,
                        modifier = Modifier
                            .weight(0.8f)
                            .height(50.dp)
                            .testTag("focus_cancel_button")
                    ) {
                        Text("Cancel")
                    }

                    TextButton(
                        onClick = {
                            val outcome = if (state.distractionMinutes >= 5) FocusOutcome.SETBACK else FocusOutcome.INTERRUPTED
                            onFinish(outcome, FocusSessionStatus.INTERRUPTED, reflectionNote)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("focus_log_setback_button"),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Interrupted")
                    }

                    Button(
                        onClick = {
                            onFinish(FocusOutcome.COMPLETED, FocusSessionStatus.COMPLETED, reflectionNote)
                        },
                        modifier = Modifier
                            .weight(1.3f)
                            .height(50.dp)
                            .testTag("focus_complete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Complete")
                    }
                }
            }
        }
    }
}
