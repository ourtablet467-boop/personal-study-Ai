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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.ai.AiGuardSnapshot
import com.example.core.DateUtils
import com.example.model.AccountabilityMode
import com.example.model.AiStreamState
import com.example.model.AppLanguage
import com.example.model.CompanionMessage
import com.example.model.CompanionMood
import com.example.model.MessageType
import com.example.model.StudySubject
import com.example.model.StudyTopic
import com.example.ui.components.DuoCard
import com.example.ui.components.DuoProgressBar
import com.example.ui.components.DuoStatPill
import com.example.ui.components.DuoTactileButton
import com.example.ui.components.NovaCharacter
import com.example.ui.components.NovaReactionState
import com.example.ui.components.NovaSceneType
import com.example.ui.components.SubjectColorDot
import com.example.ui.components.subjectColorAt
import com.example.ui.components.toNovaAnimState
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.novaColors
import com.example.viewmodel.StudyDashboardData

@OptIn(ExperimentalLayoutApi::class)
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
    modifier: Modifier = Modifier,
    novaReactionState: NovaReactionState = NovaReactionState(activeState = displayedMood.toNovaAnimState()),
    onLaunchFullScreenScene: (NovaSceneType) -> Unit = {},
    onToggleLanguage: (AppLanguage) -> Unit = {},
    onOpenProfileTab: () -> Unit = {},
    companionAiState: AiStreamState = AiStreamState.Idle,
    aiGuardSnapshot: AiGuardSnapshot? = null,
    onSendCompanionMessage: (String, MessageType) -> Unit = { _, _ -> },
    onNightlyCheckIn: () -> Unit = {},
    onWeeklyAnalysis: () -> Unit = {},
    onClearChat: (List<CompanionMessage>) -> Unit = {}
) {
    var showAiChatSheet by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = showAiChatSheet) {
        showAiChatSheet = false
    }

    if (showAiChatSheet) {
        Column(modifier = modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showAiChatSheet = false }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back Home")
                    }
                    Text(
                        text = "${data.profile.companionName} Companion",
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
                onNovaTapped = onCycleMascotMood,
                modifier = Modifier.weight(1f)
            )
        }
        return
    }

    LaunchedEffect(data.profile.userId, data.subjects.size, data.todayStudiedMinutes) {
        onRequestInitialNudge()
    }

    val lang = AppLanguage.fromWire(data.profile.preferredLanguage)
    val strings = NovaStrings.get(lang)
    val nextLang = if (lang == AppLanguage.EN) AppLanguage.BN else AppLanguage.EN

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 780.dp
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .widthIn(max = 1120.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val nova = MaterialTheme.novaColors
            // Top Duolingo-style Status Bar (Streak, XP/Progress, Completeness, Language toggle)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DuoStatPill(
                    icon = Icons.Rounded.LocalFireDepartment,
                    value = "${data.currentStreakDays}",
                    label = strings.streakUnit,
                    tint = nova.orangeAccent,
                    modifier = Modifier.weight(1f)
                )
                DuoStatPill(
                    icon = Icons.Rounded.Bolt,
                    value = "${data.todayStudiedMinutes}/${data.todayTargetMinutes}m",
                    tint = nova.greenAccent,
                    modifier = Modifier.weight(1f)
                )
                DuoStatPill(
                    icon = Icons.Rounded.School,
                    value = "${data.profileCompletenessPercent}%",
                    tint = nova.skyAccent,
                    modifier = Modifier
                        .clickable { onOpenProfileTab() }
                        .testTag("home_completeness_pill")
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .clickable { onToggleLanguage(nextLang) }
                        .testTag("home_language_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Translate, contentDescription = "Switch language", tint = nova.purpleAccent, modifier = Modifier.size(16.dp))
                        Text(lang.code, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    HomeNovaHeroCard(
                        data = data,
                        homeAiState = homeAiState,
                        novaReactionState = novaReactionState,
                        onCycleMascotMood = onCycleMascotMood,
                        onRefreshAiNudge = onRefreshAiNudge,
                        onStartFocus = onStartFocus,
                        onOpenAiChat = { showAiChatSheet = true },
                        onLaunchFullScreenScene = onLaunchFullScreenScene,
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
                HomeNovaHeroCard(
                    data = data,
                    homeAiState = homeAiState,
                    novaReactionState = novaReactionState,
                    onCycleMascotMood = onCycleMascotMood,
                    onRefreshAiNudge = onRefreshAiNudge,
                    onStartFocus = onStartFocus,
                    onOpenAiChat = { showAiChatSheet = true },
                    onLaunchFullScreenScene = onLaunchFullScreenScene,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeNovaHeroCard(
    data: StudyDashboardData,
    homeAiState: AiStreamState,
    novaReactionState: NovaReactionState,
    onCycleMascotMood: () -> Unit,
    onRefreshAiNudge: () -> Unit,
    onStartFocus: (subjectId: String, subjectName: String, topicTitle: String, durationMinutes: Int) -> Unit,
    onOpenAiChat: () -> Unit,
    onLaunchFullScreenScene: (NovaSceneType) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = AppLanguage.fromWire(data.profile.preferredLanguage)
    val strings = NovaStrings.get(lang)
    val mode = AccountabilityMode.fromWire(data.profile.accountabilityMode)
    val progressRatio = (data.todayStudiedMinutes.toFloat() / data.todayTargetMinutes.toFloat()).coerceIn(0f, 1f)
    val defaultSubject = data.todaySubjects.firstOrNull() ?: data.subjects.firstOrNull()
    val firstOpenTopic = data.todayTopics.firstOrNull { !it.completed }

    val nova = MaterialTheme.novaColors
    DuoCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(shape = RoundedCornerShape(10.dp), color = nova.greenSoft) {
                    Text(
                        text = "${data.profile.academicLevel} ${data.profile.examYear} • ${mode.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = nova.onGreenSoft,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = "${DateUtils.greetingPrefix()}, ${data.profile.displayName}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${data.todayDayKey.fullLabel} • ${strings.todayTargetLabel}: ${data.todayTargetMinutes}m",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                NovaCharacter(
                    state = novaReactionState.activeState,
                    size = 112.dp,
                    reducedMotion = data.profile.reducedMotionEnabled,
                    companionName = data.profile.companionName,
                    reactionKey = novaReactionState.reactionKey,
                    onTap = onCycleMascotMood,
                    modifier = Modifier.testTag("home_mascot")
                )
                Text(
                    text = "${data.profile.companionName} • ${novaReactionState.activeState.displayLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = nova.skyAccent,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Concise Speech Bubble / AI Nudge
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = nova.goldAccent, modifier = Modifier.size(18.dp))
                val msg = when (homeAiState) {
                    AiStreamState.Idle -> novaReactionState.caption
                    AiStreamState.Loading -> "${data.profile.companionName} thinking..."
                    is AiStreamState.Streaming -> homeAiState.text
                    is AiStreamState.Success -> homeAiState.text
                    is AiStreamState.Error -> homeAiState.message
                }
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (homeAiState is AiStreamState.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onRefreshAiNudge,
                    modifier = Modifier.testTag("refresh_home_ai_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh nudge", tint = nova.skyAccent)
                }
            }
        }

        // Interactive Level C Full-Screen Scene Preview + Direct AI Chat row
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilterChip(
                selected = false,
                onClick = onOpenAiChat,
                leadingIcon = { Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Ask NOVA") },
                modifier = Modifier.testTag("home_open_ai_chat_chip")
            )
            FilterChip(
                selected = false,
                onClick = { onLaunchFullScreenScene(NovaSceneType.MOTIVATION) },
                label = { Text("Boost Stage") },
                modifier = Modifier.testTag("home_stage_boost_chip")
            )
            FilterChip(
                selected = false,
                onClick = { onLaunchFullScreenScene(NovaSceneType.WEEKLY_REVIEW) },
                label = { Text("Weekly Stage") }
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(strings.todayTargetLabel, style = MaterialTheme.typography.labelLarge)
                Text("${data.todayStudiedMinutes}/${data.todayTargetMinutes}m", style = MaterialTheme.typography.labelLarge, color = nova.greenAccent)
            }
            DuoProgressBar(progress = progressRatio, height = 14.dp)
        }

        DuoTactileButton(
            onClick = {
                onStartFocus(
                    defaultSubject?.id ?: "general_focus",
                    defaultSubject?.name ?: "Focused Study",
                    firstOpenTopic?.topicTitle ?: "",
                    firstOpenTopic?.estimatedMinutes?.toInt() ?: 25
                )
            },
            containerColor = nova.actionGreenBg,
            shadowColor = nova.actionGreenShadow,
            contentColor = nova.actionGreenText,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("start_focus_button")
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
            Text(
                text = if (defaultSubject != null) " ${strings.startFocus} • ${defaultSubject.name}" else " ${strings.startFocus}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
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

    DuoCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Today's Plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "${data.todayTopics.count { it.completed }}/${data.todayTopics.size} tasks completed",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(onClick = onNavigateToPlan) {
                Text("Planner")
            }
        }

        if (data.todaySubjects.isEmpty() && data.todayTopics.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = MaterialTheme.novaColors.skyAccent, modifier = Modifier.size(28.dp))
                    Text("No tasks for ${data.todayDayKey.fullLabel}", style = MaterialTheme.typography.titleSmall)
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
                    data.todaySubjects.forEach { TodaySubjectPill(it) }
                }
            }

            val nova = MaterialTheme.novaColors
            data.todayTopics.forEach { topic ->
                val parent = subjectById[topic.subjectId]
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (topic.completed) nova.greenSoft.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = topic.completed,
                            onCheckedChange = { onToggleTopic(topic) },
                            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.testTag("home_topic_checkbox_${topic.id}")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = topic.topicTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (topic.completed) TextDecoration.LineThrough else null
                            )
                            Text(
                                text = listOfNotNull(parent?.name, "${topic.estimatedMinutes}m").joinToString(" • "),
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
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Focus on ${topic.topicTitle}", tint = nova.greenAccent)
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
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SubjectColorDot(colorIndex = subject.colorIndex, size = 10.dp)
            Text(text = subject.name, style = MaterialTheme.typography.labelLarge)
        }
    }
}
