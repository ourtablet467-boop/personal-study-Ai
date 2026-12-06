package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.AiGuardSnapshot
import com.example.model.AiStreamState
import com.example.model.CompanionMessage
import com.example.model.CompanionMood
import com.example.model.MessageSender
import com.example.model.MessageType
import com.example.model.PersonalityIntensity
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaCharacter
import com.example.ui.components.NovaReactionState
import com.example.ui.components.SproutCard
import com.example.ui.components.toNovaAnimState
import com.example.viewmodel.StudyDashboardData

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiCompanionScreen(
    data: StudyDashboardData,
    aiStreamState: AiStreamState,
    displayedMood: CompanionMood,
    aiGuardSnapshot: AiGuardSnapshot?,
    onSendMessage: (String, MessageType) -> Unit,
    onNightlyCheckIn: () -> Unit,
    onWeeklyAnalysis: () -> Unit,
    onClearChat: (List<CompanionMessage>) -> Unit,
    modifier: Modifier = Modifier,
    novaReactionState: NovaReactionState = NovaReactionState(activeState = displayedMood.toNovaAnimState()),
    onNovaTapped: () -> Unit = {}
) {
    var inputText by remember { mutableStateOf("") }
    val isBusy = aiStreamState is AiStreamState.Loading || aiStreamState is AiStreamState.Streaming
    val activeNovaState = if (isBusy) NovaAnimState.THINKING else novaReactionState.activeState
    val personality = PersonalityIntensity.fromWire(data.profile.personalityIntensity)
    val reducedMotion = data.profile.reducedMotionEnabled

    val listState = rememberLazyListState()
    LaunchedEffect(data.companionMessages.size, aiStreamState) {
        val count = data.companionMessages.size
        if (count > 0) {
            listState.animateScrollToItem(count - 1)
        }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 780.dp

        Row(
            modifier = Modifier
                .widthIn(max = 1120.dp)
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            if (isWide) {
                SproutCard(
                    modifier = Modifier
                        .width(320.dp)
                        .fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NovaCharacter(
                            state = activeNovaState,
                            size = 136.dp,
                            reducedMotion = reducedMotion,
                            companionName = data.profile.companionName,
                            reactionKey = novaReactionState.reactionKey,
                            onTap = onNovaTapped,
                            modifier = Modifier.testTag("companion_nova_mascot")
                        )
                        Text(
                            text = "${data.profile.companionName} • ${activeNovaState.displayLabel}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isBusy) "Thinking with live Gemini AI..." else "${personality.label} accountability • Live Gemini AI",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Live Academic Context",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "• ${data.subjects.size} planned subjects\n• ${data.todayStudiedMinutes}/${data.todayTargetMinutes}m today\n• ${data.analytics.trendReport.consistency7DayPercent}% 7d consistency (${data.analytics.trendReport.trendDirection.label})\n• ${data.completedTopicsCount}/${data.totalTopicsCount} topics done",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (aiGuardSnapshot != null) {
                                Text(
                                    text = "AI calls today: ${aiGuardSnapshot.callsUsedToday}/${aiGuardSnapshot.dailyLimit}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onNightlyCheckIn,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("nightly_checkin_button")
                    ) {
                        Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Nightly Check-in")
                    }

                    OutlinedButton(
                        onClick = onWeeklyAnalysis,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("weekly_analysis_button")
                    ) {
                        Icon(Icons.Rounded.Insights, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Weekly Analysis")
                    }

                    OutlinedButton(
                        onClick = {
                            onSendMessage(
                                "Give me an honest motivation nudge based on my progress and setbacks this week.",
                                MessageType.MOTIVATION
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Motivate Me")
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (data.companionMessages.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { onClearChat(data.companionMessages) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clear_chat_button")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Clear Chat")
                        }
                    }
                }
            }

            // Chat conversation pane
            SproutCard(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentPadding = 18.dp
            ) {
                if (!isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            NovaCharacter(
                                state = activeNovaState,
                                size = 62.dp,
                                reducedMotion = reducedMotion,
                                companionName = data.profile.companionName,
                                reactionKey = novaReactionState.reactionKey,
                                onTap = onNovaTapped
                            )
                            Column {
                                Text(
                                    text = data.profile.companionName,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "${data.todayStudiedMinutes}/${data.todayTargetMinutes}m today • ${personality.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = onWeeklyAnalysis,
                                enabled = !isBusy
                            ) {
                                Text("Analyze")
                            }
                            OutlinedButton(
                                onClick = onNightlyCheckIn,
                                enabled = !isBusy,
                                modifier = Modifier.testTag("nightly_checkin_button_compact")
                            ) {
                                Text("Check-in")
                            }
                        }
                    }
                }

                // Quick accountability prompts (no quizzes/exams)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AssistChip(
                        onClick = {
                            onSendMessage("Review my 7-day consistency and lagging subjects.", MessageType.CHAT)
                        },
                        enabled = !isBusy,
                        label = { Text("Review my week") }
                    )
                    AssistChip(
                        onClick = {
                            onSendMessage("Help me recover from a distraction or setback today.", MessageType.CHAT)
                        },
                        enabled = !isBusy,
                        label = { Text("Recover from setback") }
                    )
                    AssistChip(
                        onClick = {
                            onSendMessage("What should my next 25-minute focus block be?", MessageType.CHAT)
                        },
                        enabled = !isBusy,
                        label = { Text("Next focus step") }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (data.companionMessages.isEmpty() && aiStreamState is AiStreamState.Idle) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            NovaCharacter(
                                state = NovaAnimState.GREETING,
                                size = 112.dp,
                                reducedMotion = reducedMotion,
                                companionName = data.profile.companionName,
                                reactionKey = novaReactionState.reactionKey,
                                onTap = onNovaTapped
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Hi ${data.profile.displayName}! I'm ${data.profile.companionName}.",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Ask me to check in on what you studied, inspect weekly trends, or help recover from distractions.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(data.companionMessages, key = { it.id }) { msg ->
                                ChatBubble(message = msg)
                            }
                            if (aiStreamState is AiStreamState.Loading) {
                                item(key = "loading_bubble") {
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Text(
                                                text = "${data.profile.companionName} is thinking...",
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                }
                            } else if (aiStreamState is AiStreamState.Streaming) {
                                item(key = "streaming_bubble") {
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Text(
                                            text = aiStreamState.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (aiStreamState is AiStreamState.Error) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = aiStreamState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { if (it.length <= 1000) inputText = it },
                        placeholder = { Text("Message ${data.profile.companionName}...") },
                        maxLines = 3,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("companion_input"),
                        shape = MaterialTheme.shapes.medium
                    )
                    FilledIconButton(
                        onClick = {
                            val text = inputText.trim()
                            if (text.isNotEmpty()) {
                                inputText = ""
                                onSendMessage(text, MessageType.CHAT)
                            }
                        },
                        enabled = inputText.isNotBlank() && !isBusy,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("send_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send message"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(message: CompanionMessage) {
    val isUser = message.sender == MessageSender.USER.name
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp),
            shape = MaterialTheme.shapes.medium,
            color = if (isUser) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Text(
                text = message.message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isUser) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}
