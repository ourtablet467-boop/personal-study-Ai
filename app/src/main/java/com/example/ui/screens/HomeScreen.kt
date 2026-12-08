package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiGuardSnapshot
import com.example.model.AiStreamState
import com.example.model.AppLanguage
import com.example.model.CompanionMessage
import com.example.model.CompanionMood
import com.example.model.DDayCountdown
import com.example.model.MessageType
import com.example.model.StudyBookRecord
import com.example.model.StudySubject
import com.example.model.StudyTopic
import com.example.model.TransportMode
import com.example.sync.TransportStatusSnapshot
import com.example.ui.components.DuoCard
import com.example.ui.components.NovaCharacter
import com.example.ui.components.NovaReactionState
import com.example.ui.components.NovaSceneType
import com.example.ui.components.subjectColorAt
import com.example.ui.components.toNovaAnimState
import com.example.ui.theme.NovaFocusAmber
import com.example.ui.theme.NovaTimerHeroStyle
import com.example.ui.theme.NovaTimerRowStyle
import com.example.ui.theme.novaColors
import com.example.viewmodel.StudyDashboardData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    onOpenStatisticsTab: () -> Unit = {},
    onOpenDevicesSheet: () -> Unit = {},
    onOpenAlarmsSheet: () -> Unit = {},
    onOpenCalendarDDay: () -> Unit = {},
    ddays: List<DDayCountdown> = emptyList(),
    books: List<StudyBookRecord> = emptyList(),
    transportStatus: TransportStatusSnapshot = TransportStatusSnapshot(),
    activeSubjectSecondsById: Map<String, Long> = emptyMap(),
    onAddBook: (title: String, subjectName: String, totalPages: Int) -> Unit = { _, _, _ -> },
    onUpdateBookPage: (StudyBookRecord, Int) -> Unit = { _, _ -> },
    onDeleteBook: (String) -> Unit = {},
    companionAiState: AiStreamState = AiStreamState.Idle,
    aiGuardSnapshot: AiGuardSnapshot? = null,
    onSendCompanionMessage: (String, MessageType) -> Unit = { _, _ -> },
    onNightlyCheckIn: () -> Unit = {},
    onWeeklyAnalysis: () -> Unit = {},
    onClearChat: (List<CompanionMessage>) -> Unit = {}
) {
    var showAiChatSheet by rememberSaveable { mutableStateOf(false) }
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) } // 0=Timer, 1=Books, 2=Planner
    var showAddBookDialog by remember { mutableStateOf(false) }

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
    val nextLang = if (lang == AppLanguage.EN) AppLanguage.BN else AppLanguage.EN
    val primaryDDay = remember(ddays) { ddays.firstOrNull { it.isPrimary } ?: ddays.firstOrNull() }
    val dDayLabel = remember(primaryDDay) {
        if (primaryDDay == null) "D-Day"
        else {
            val diff = computeDaysRemaining(primaryDDay.targetDateKey)
            when {
                diff == 0L -> "${primaryDDay.title} • D-Day"
                diff > 0L -> "D-$diff"
                else -> "D+${-diff}"
            }
        }
    }
    val todayHeaderLabel = remember {
        SimpleDateFormat("EEE, M/d", Locale.US).format(Date())
    }
    val totalTodaySeconds = remember(data.todayStudiedMinutes, activeSubjectSecondsById) {
        val logSec = data.studyLogs.filter { it.dateKey == com.example.core.DateUtils.todayDateKey() }
            .sumOf { it.effectiveStudySeconds() }
        val activeExtra = activeSubjectSecondsById.values.sum()
        maxOf(data.todayStudiedMinutes.toLong() * 60L, logSec) + activeExtra
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Minimalist YPT-Inspired Top Bar: D-Day Pill | Date | Devices / Alarms / Profile / Lang
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .clickable { onOpenCalendarDDay() }
                        .testTag("home_dday_pill")
                ) {
                    Text(
                        text = dDayLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Text(
                    text = todayHeaderLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenDevicesSheet,
                        modifier = Modifier.testTag("home_devices_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Devices,
                            contentDescription = "Devices & Sync",
                            tint = when (transportStatus.mode) {
                                TransportMode.DIRECT_LAN -> MaterialTheme.novaColors.greenAccent
                                TransportMode.SECURE_RELAY, TransportMode.DIRECT_REMOTE_PEER -> MaterialTheme.novaColors.skyAccent
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenAlarmsSheet,
                        modifier = Modifier.testTag("home_alarms_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Alarm,
                            contentDescription = "Wake Alarms",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { onToggleLanguage(nextLang) },
                        modifier = Modifier.testTag("home_language_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = "Switch language",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenProfileTab,
                        modifier = Modifier.testTag("home_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = "Profile & Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Hero Tabular Focus Clock + Goal Progress
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formatHms(totalTodaySeconds),
                    style = NovaTimerHeroStyle.copy(color = MaterialTheme.colorScheme.onBackground),
                    modifier = Modifier.testTag("home_hero_clock")
                )
                Text(
                    text = "${data.todayStudiedMinutes}m / ${data.todayTargetMinutes}m goal • ${data.currentStreakDays}d streak",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Crisp Sub-Strip: Timer | Books | Statistics | Planner
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SubStripTab("Timer", selectedSubTab == 0) { selectedSubTab = 0 }
                SubStripTab("Books", selectedSubTab == 1) { selectedSubTab = 1 }
                SubStripTab("Statistics", false) { onOpenStatisticsTab() }
                SubStripTab("Planner", selectedSubTab == 2) { selectedSubTab = 2 }
            }

            when (selectedSubTab) {
                0 -> {
                    // Subject List with Colored Circular ▶ Buttons & Live Timers
                    if (data.subjects.isEmpty()) {
                        DuoCard(borderColor = MaterialTheme.colorScheme.outlineVariant) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("No subjects configured yet.", style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { onStartFocus("general_focus", "Focused Study", "", 25) },
                                        modifier = Modifier.testTag("start_focus_button")
                                    ) {
                                        Text("Start Quick Focus")
                                    }
                                    OutlinedButton(onClick = onNavigateToPlan) {
                                        Text("Add Subjects")
                                    }
                                }
                            }
                        }
                    } else {
                        val todayKey = com.example.core.DateUtils.todayDateKey()
                        val todaySecondsBySubject = remember(data.studyLogs, todayKey) {
                            data.studyLogs.filter { it.dateKey == todayKey }
                                .groupBy { it.subjectId }
                                .mapValues { (_, list) -> list.sumOf { it.effectiveStudySeconds() } }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            data.subjects.forEachIndexed { idx, subj ->
                                val subSec = (todaySecondsBySubject[subj.id] ?: 0L) +
                                    (activeSubjectSecondsById[subj.id] ?: 0L)
                                val nextOpenTopic = data.todayTopics.firstOrNull { it.subjectId == subj.id && !it.completed }
                                SubjectTimerRow(
                                    subject = subj,
                                    todaySeconds = subSec,
                                    subtitle = nextOpenTopic?.topicTitle.orEmpty(),
                                    isPrimaryTag = idx == 0,
                                    onStart = {
                                        onStartFocus(
                                            subj.id,
                                            subj.name,
                                            nextOpenTopic?.topicTitle.orEmpty(),
                                            nextOpenTopic?.estimatedMinutes?.toInt() ?: 25
                                        )
                                    },
                                    onEditSubject = onNavigateToPlan
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .clickable { onNavigateToPlan() }
                                    .testTag("edit_subject_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Text("Edit subject", style = MaterialTheme.typography.labelLarge)
                                }
                            }

                            OutlinedButton(
                                onClick = { showAiChatSheet = true },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("home_open_ai_chat_chip")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = NovaFocusAmber)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ask ${data.profile.companionName}")
                            }
                        }
                    }

                    // Compact NOVA Companion Nudge Bar
                    val nudgeText = when (homeAiState) {
                        AiStreamState.Idle -> novaReactionState.caption
                        AiStreamState.Loading -> "${data.profile.companionName} thinking..."
                        is AiStreamState.Streaming -> homeAiState.text
                        is AiStreamState.Success -> homeAiState.text
                        is AiStreamState.Error -> homeAiState.message
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAiChatSheet = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            NovaCharacter(
                                state = novaReactionState.activeState,
                                size = 44.dp,
                                reducedMotion = data.profile.reducedMotionEnabled,
                                companionName = data.profile.companionName,
                                reactionKey = novaReactionState.reactionKey,
                                onTap = onCycleMascotMood,
                                modifier = Modifier.testTag("home_mascot")
                            )
                            Text(
                                text = nudgeText.ifBlank { "Tap to plan your next focus block with ${data.profile.companionName}." },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = onRefreshAiNudge,
                                modifier = Modifier.testTag("refresh_home_ai_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = "Refresh nudge", tint = NovaFocusAmber, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                1 -> {
                    // Synced Books Tracker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Study Books (${books.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Button(onClick = { showAddBookDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Book")
                        }
                    }
                    if (books.isEmpty()) {
                        DuoCard(borderColor = MaterialTheme.colorScheme.outlineVariant) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = NovaFocusAmber)
                                Text(
                                    "Track textbooks & problem-set page progress across Walpad 8G and NOVA Desk.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        books.forEach { book ->
                            val pct = if (book.totalPages > 0) (book.currentPage.toFloat() / book.totalPages.toFloat()).coerceIn(0f, 1f) else 0f
                            DuoCard(borderColor = MaterialTheme.colorScheme.outlineVariant, contentPadding = 14.dp) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(book.title, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${book.subjectName.ifBlank { "General" }} • Page ${book.currentPage}/${book.totalPages}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row {
                                            OutlinedButton(onClick = { onUpdateBookPage(book, (book.currentPage + 5).coerceAtMost(book.totalPages)) }) {
                                                Text("+5p")
                                            }
                                            IconButton(onClick = { onDeleteBook(book.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete book")
                                            }
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { pct },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Today's Quick Planner Tasks Preview
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Today's Topics (${data.todayTopics.count { it.completed }}/${data.todayTopics.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(onClick = onNavigateToPlan) { Text("Weekly Plan") }
                    }
                    if (data.todayTopics.isEmpty()) {
                        DuoCard(borderColor = MaterialTheme.colorScheme.outlineVariant) {
                            Text(
                                text = "No topics scheduled for ${data.todayDayKey.fullLabel}. Tap Weekly Plan to organize subjects.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        data.todayTopics.forEach { topic ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = topic.completed,
                                        onCheckedChange = { onToggleTopic(topic) }
                                    )
                                    Text(
                                        text = topic.topicTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textDecoration = if (topic.completed) TextDecoration.LineThrough else null,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!topic.completed) {
                                        IconButton(onClick = {
                                            onStartFocus(topic.subjectId, "Focused Study", topic.topicTitle, topic.estimatedMinutes.toInt())
                                        }) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Start topic", tint = NovaFocusAmber)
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

    if (showAddBookDialog) {
        var title by remember { mutableStateOf("") }
        var subject by remember { mutableStateOf(data.subjects.firstOrNull()?.name ?: "Physics") }
        var pages by remember { mutableStateOf("250") }
        AlertDialog(
            onDismissRequest = { showAddBookDialog = false },
            title = { Text("Add Study Book") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Book Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = pages, onValueChange = { if (it.all { c -> c.isDigit() }) pages = it }, label = { Text("Total Pages") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onAddBook(title.trim(), subject.trim(), pages.toIntOrNull()?.coerceAtLeast(1) ?: 100)
                            showAddBookDialog = false
                        }
                    },
                    enabled = title.isNotBlank()
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddBookDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SubStripTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
            color = if (selected) MaterialTheme.colorScheme.onBackground else Color.Transparent,
            modifier = Modifier
                .width(24.dp)
                .height(2.dp)
        ) {}
    }
}

@Composable
private fun SubjectTimerRow(
    subject: StudySubject,
    todaySeconds: Long,
    subtitle: String,
    isPrimaryTag: Boolean,
    onStart: () -> Unit,
    onEditSubject: () -> Unit
) {
    val accent = subjectColorAt(subject.colorIndex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onStart)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = accent,
            modifier = Modifier
                .size(40.dp)
                .clickable(onClick = onStart)
                .testTag(if (isPrimaryTag) "start_focus_button" else "start_subject_${subject.id}")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Start ${subject.name}",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = subject.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Text(
            text = formatHms(todaySeconds),
            style = NovaTimerRowStyle.copy(color = MaterialTheme.colorScheme.onSurface)
        )

        IconButton(onClick = onEditSubject, modifier = Modifier.size(28.dp)) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Subject options",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
