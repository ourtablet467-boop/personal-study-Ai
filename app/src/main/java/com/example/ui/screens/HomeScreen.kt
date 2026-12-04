package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.core.DateUtils
import com.example.model.AiStreamState
import com.example.model.CompanionMood
import com.example.model.StudySubject
import com.example.model.StudyTopic
import com.example.ui.components.SectionHeader
import com.example.ui.components.SproutCard
import com.example.ui.components.SproutMascot
import com.example.ui.components.SubjectColorDot
import com.example.ui.components.subjectColorAt
import com.example.viewmodel.StudyDashboardData

@Composable
fun HomeScreen(
    data: StudyDashboardData,
    homeAiState: AiStreamState,
    displayedMood: CompanionMood,
    onCycleMascotMood: () -> Unit,
    onRefreshAiNudge: () -> Unit,
    onStartFocus: (subjectId: String, subjectName: String, topicTitle: String, durationMinutes: Int) -> Unit,
    onToggleTopic: (StudyTopic) -> Unit,
    onNavigateToPlan: () -> Unit,
    onRequestInitialNudge: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(data.profile.userId, data.subjects.size, data.todayStudiedMinutes) {
        onRequestInitialNudge()
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 760.dp
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .widthIn(max = 1120.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    HomeCompanionHeroCard(
                        data = data,
                        homeAiState = homeAiState,
                        displayedMood = displayedMood,
                        onCycleMascotMood = onCycleMascotMood,
                        onRefreshAiNudge = onRefreshAiNudge,
                        onStartFocus = onStartFocus,
                        modifier = Modifier.weight(1.05f)
                    )
                    HomeTodayPlanCard(
                        data = data,
                        onToggleTopic = onToggleTopic,
                        onStartFocus = onStartFocus,
                        onNavigateToPlan = onNavigateToPlan,
                        modifier = Modifier.weight(0.95f)
                    )
                }
            } else {
                HomeCompanionHeroCard(
                    data = data,
                    homeAiState = homeAiState,
                    displayedMood = displayedMood,
                    onCycleMascotMood = onCycleMascotMood,
                    onRefreshAiNudge = onRefreshAiNudge,
                    onStartFocus = onStartFocus,
                    modifier = Modifier.fillMaxWidth()
                )
                HomeTodayPlanCard(
                    data = data,
                    onToggleTopic = onToggleTopic,
                    onStartFocus = onStartFocus,
                    onNavigateToPlan = onNavigateToPlan,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun HomeCompanionHeroCard(
    data: StudyDashboardData,
    homeAiState: AiStreamState,
    displayedMood: CompanionMood,
    onCycleMascotMood: () -> Unit,
    onRefreshAiNudge: () -> Unit,
    onStartFocus: (subjectId: String, subjectName: String, topicTitle: String, durationMinutes: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val progressRatio = (data.todayStudiedMinutes.toFloat() / data.todayTargetMinutes.toFloat())
        .coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progressRatio,
        animationSpec = tween(durationMillis = 500),
        label = "daily_progress"
    )
    val defaultSubject = data.todaySubjects.firstOrNull() ?: data.subjects.firstOrNull()
    val firstOpenTopic = data.todayTopics.firstOrNull { !it.completed }

    SproutCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = "Study streak",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${data.currentStreakDays} day streak",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }

                Text(
                    text = "${DateUtils.greetingPrefix()}, ${data.profile.displayName}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${data.todayDayKey.fullLabel} • Today's target: ${data.todayTargetMinutes} min",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SproutMascot(
                    mood = displayedMood,
                    size = 112.dp,
                    reducedMotion = data.profile.reducedMotionEnabled,
                    companionName = data.profile.companionName,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(onClick = onCycleMascotMood)
                        .testTag("home_mascot")
                )
                Text(
                    text = "${data.profile.companionName} • ${displayedMood.name.lowercase().replaceFirstChar { it.uppercase() }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Small AI accountability message
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                val messageText = when (homeAiState) {
                    AiStreamState.Idle -> "Tap refresh for a quick accountability note from ${data.profile.companionName}."
                    AiStreamState.Loading -> "${data.profile.companionName} is thinking..."
                    is AiStreamState.Streaming -> homeAiState.text
                    is AiStreamState.Success -> homeAiState.text
                    is AiStreamState.Error -> homeAiState.message
                }
                Text(
                    text = messageText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (homeAiState is AiStreamState.Error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onRefreshAiNudge,
                    modifier = Modifier.testTag("refresh_home_ai_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh companion message",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Today's study progress indicator
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Today's study progress",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${data.todayStudiedMinutes} / ${data.todayTargetMinutes} min",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(MaterialTheme.shapes.small),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        // One prominent Start Focus button
        Button(
            onClick = {
                onStartFocus(
                    defaultSubject?.id ?: "general_focus",
                    defaultSubject?.name ?: "Focused Study",
                    firstOpenTopic?.topicTitle ?: "",
                    firstOpenTopic?.estimatedMinutes?.toInt() ?: 25
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .testTag("start_focus_button"),
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (defaultSubject != null) {
                    "Start Focus • ${defaultSubject.name}"
                } else {
                    "Start Focus"
                },
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeTodayPlanCard(
    data: StudyDashboardData,
    onToggleTopic: (StudyTopic) -> Unit,
    onStartFocus: (subjectId: String, subjectName: String, topicTitle: String, durationMinutes: Int) -> Unit,
    onNavigateToPlan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val subjectById = data.subjects.associateBy { it.id }

    SproutCard(modifier = modifier) {
        SectionHeader(
            title = "Today's Planned Subjects",
            subtitle = "${data.todayTopics.count { it.completed }} of ${data.todayTopics.size} tasks completed"
        )

        if (data.todaySubjects.isEmpty() && data.todayTopics.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "Nothing scheduled for ${data.todayDayKey.fullLabel} yet.",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Add subjects and topics in Weekly Plan to organize your day.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onNavigateToPlan,
                        modifier = Modifier.testTag("home_open_plan_button")
                    ) {
                        Text("Open Weekly Plan")
                    }
                }
            }
        } else {
            if (data.todaySubjects.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    data.todaySubjects.forEach { subject ->
                        TodaySubjectPill(subject = subject)
                    }
                }
            }

            if (data.todayTopics.isEmpty()) {
                Text(
                    text = "Subjects are scheduled for today. Add chapter topics in Weekly Plan to check them off here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    data.todayTopics.forEach { topic ->
                        val parent = subjectById[topic.subjectId]
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = if (topic.completed) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Checkbox(
                                    checked = topic.completed,
                                    onCheckedChange = { onToggleTopic(topic) },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("home_topic_checkbox_${topic.id}")
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = topic.topicTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        textDecoration = if (topic.completed) TextDecoration.LineThrough else null,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val subLine = listOfNotNull(
                                        parent?.name,
                                        topic.chapterTitle.takeIf { it.isNotBlank() },
                                        "${topic.estimatedMinutes}m"
                                    ).joinToString(" • ")
                                    Text(
                                        text = subLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!topic.completed) {
                                    IconButton(
                                        onClick = {
                                            onStartFocus(
                                                parent?.id ?: topic.subjectId,
                                                parent?.name ?: "Study Session",
                                                topic.topicTitle,
                                                topic.estimatedMinutes.toInt()
                                            )
                                        },
                                        modifier = Modifier.testTag("home_topic_focus_${topic.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Focus on ${topic.topicTitle}",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodaySubjectPill(subject: StudySubject) {
    val accent = subjectColorAt(subject.colorIndex)
    Surface(
        shape = MaterialTheme.shapes.small,
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SubjectColorDot(colorIndex = subject.colorIndex, size = 10.dp)
            Text(
                text = subject.name,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
