package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.model.DayOfWeekKey
import com.example.model.StudySubject
import com.example.model.StudyTopic
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaCharacter
import com.example.ui.components.NovaReactionState
import com.example.ui.components.SectionHeader
import com.example.ui.components.SproutCard
import com.example.ui.components.SubjectColorDot
import com.example.ui.components.SubjectColorPickerRow
import com.example.viewmodel.StudyDashboardData
import kotlin.math.roundToInt

@Composable
fun WeeklyPlanScreen(
    data: StudyDashboardData,
    onAddSubject: (String, Int, Double, List<DayOfWeekKey>) -> Unit,
    onDeleteSubject: (StudySubject, List<StudyTopic>) -> Unit,
    onAddTopic: (String, String, String, DayOfWeekKey, Int) -> Unit,
    onToggleTopicCompleted: (StudyTopic) -> Unit,
    onDeleteTopic: (String) -> Unit,
    onLoadSamplePlan: () -> Unit,
    modifier: Modifier = Modifier,
    novaReactionState: NovaReactionState = NovaReactionState(activeState = NovaAnimState.MOTIVATING),
    onNovaTapped: () -> Unit = {}
) {
    var selectedDayFilter by remember { mutableStateOf<DayOfWeekKey?>(null) }
    var showAddSubjectDialog by remember { mutableStateOf(false) }
    var showAddTopicDialog by remember { mutableStateOf(false) }

    val totalPlannedHours = data.subjects.sumOf { it.weeklyTargetHours }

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
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Header Summary Bar with reactive NOVA
            SproutCard(contentPadding = 20.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        NovaCharacter(
                            state = if (novaReactionState.isTransient) {
                                novaReactionState.activeState
                            } else if (data.subjects.isEmpty()) {
                                NovaAnimState.GREETING
                            } else {
                                novaReactionState.activeState
                            },
                            size = 64.dp,
                            reducedMotion = data.profile.reducedMotionEnabled,
                            companionName = data.profile.companionName,
                            reactionKey = novaReactionState.reactionKey,
                            onTap = onNovaTapped,
                            modifier = Modifier.testTag("weekly_plan_nova_mascot")
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Weekly Study Plan",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Assigned: ${"%.1f".format(totalPlannedHours)}h / ${data.profile.weeklyTargetHours}h weekly goal • Daily target ${data.todayTargetMinutes}m",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (novaReactionState.isTransient && novaReactionState.caption.isNotBlank()) {
                                Text(
                                    text = "${data.profile.companionName}: ${novaReactionState.caption}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showAddSubjectDialog = true },
                            modifier = Modifier.testTag("add_subject_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Subject")
                        }
                        Button(
                            onClick = { showAddTopicDialog = true },
                            enabled = data.subjects.isNotEmpty(),
                            modifier = Modifier.testTag("add_topic_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Topic")
                        }
                    }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    SubjectsPane(
                        data = data,
                        onDeleteSubject = onDeleteSubject,
                        onOpenAddSubject = { showAddSubjectDialog = true },
                        onLoadSamplePlan = onLoadSamplePlan,
                        modifier = Modifier.weight(0.42f)
                    )
                    TopicsPane(
                        data = data,
                        selectedDayFilter = selectedDayFilter,
                        onSelectDayFilter = { selectedDayFilter = it },
                        onToggleTopicCompleted = onToggleTopicCompleted,
                        onDeleteTopic = onDeleteTopic,
                        modifier = Modifier.weight(0.58f)
                    )
                }
            } else {
                SubjectsPane(
                    data = data,
                    onDeleteSubject = onDeleteSubject,
                    onOpenAddSubject = { showAddSubjectDialog = true },
                    onLoadSamplePlan = onLoadSamplePlan,
                    modifier = Modifier.fillMaxWidth()
                )
                TopicsPane(
                    data = data,
                    selectedDayFilter = selectedDayFilter,
                    onSelectDayFilter = { selectedDayFilter = it },
                    onToggleTopicCompleted = onToggleTopicCompleted,
                    onDeleteTopic = onDeleteTopic,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showAddSubjectDialog) {
        AddSubjectDialog(
            onDismiss = { showAddSubjectDialog = false },
            onConfirm = { name, colorIdx, hours, days ->
                onAddSubject(name, colorIdx, hours, days)
                showAddSubjectDialog = false
            }
        )
    }

    if (showAddTopicDialog && data.subjects.isNotEmpty()) {
        AddTopicDialog(
            subjects = data.subjects,
            defaultDay = selectedDayFilter ?: data.todayDayKey,
            onDismiss = { showAddTopicDialog = false },
            onConfirm = { subId, chapter, topic, day, mins ->
                onAddTopic(subId, chapter, topic, day, mins)
                showAddTopicDialog = false
            }
        )
    }
}

@Composable
private fun SubjectsPane(
    data: StudyDashboardData,
    onDeleteSubject: (StudySubject, List<StudyTopic>) -> Unit,
    onOpenAddSubject: () -> Unit,
    onLoadSamplePlan: () -> Unit,
    modifier: Modifier = Modifier
) {
    SproutCard(modifier = modifier) {
        SectionHeader(
            title = "Subjects",
            subtitle = "${data.subjects.size} active in your weekly plan"
        )

        if (data.subjects.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Book,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        text = "No subjects yet",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Create your own subjects or add a clearly labeled starter sample plan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onOpenAddSubject) {
                            Text("Add Subject")
                        }
                        OutlinedButton(
                            onClick = onLoadSamplePlan,
                            modifier = Modifier.testTag("load_sample_plan_button")
                        ) {
                            Text("Starter Sample")
                        }
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                data.subjects.forEach { subject ->
                    val subjectTopics = data.topics.filter { it.subjectId == subject.id }
                    val completedCount = subjectTopics.count { it.completed }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SubjectColorDot(colorIndex = subject.colorIndex, size = 14.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = subject.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val daysText = if (subject.plannedDays.isEmpty()) {
                                    "Flexible days"
                                } else {
                                    subject.plannedDays.joinToString(", ") {
                                        DayOfWeekKey.fromWire(it).shortLabel
                                    }
                                }
                                Text(
                                    text = "${"%.1f".format(subject.weeklyTargetHours)}h/wk • $daysText • $completedCount/${subjectTopics.size} tasks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onDeleteSubject(subject, data.topics) },
                                modifier = Modifier.testTag("delete_subject_${subject.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete ${subject.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopicsPane(
    data: StudyDashboardData,
    selectedDayFilter: DayOfWeekKey?,
    onSelectDayFilter: (DayOfWeekKey?) -> Unit,
    onToggleTopicCompleted: (StudyTopic) -> Unit,
    onDeleteTopic: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val subjectById = data.subjects.associateBy { it.id }
    val filteredTopics = if (selectedDayFilter == null) {
        data.topics
    } else {
        data.topics.filter { DayOfWeekKey.fromWire(it.dayOfWeek) == selectedDayFilter }
    }

    SproutCard(modifier = modifier) {
        SectionHeader(
            title = "Chapters & Topics",
            subtitle = "${filteredTopics.count { it.completed }} of ${filteredTopics.size} completed"
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedDayFilter == null,
                onClick = { onSelectDayFilter(null) },
                label = { Text("All") }
            )
            DayOfWeekKey.entries.forEach { day ->
                FilterChip(
                    selected = selectedDayFilter == day,
                    onClick = { onSelectDayFilter(day) },
                    label = { Text(day.shortLabel) }
                )
            }
        }

        if (filteredTopics.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = if (data.subjects.isEmpty()) {
                        "Add a subject first, then break it into chapters and study topics."
                    } else {
                        "No topics scheduled for this filter yet. Tap + Topic to add one."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredTopics.forEach { topic ->
                    val subject = subjectById[topic.subjectId]
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = if (topic.completed) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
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
                                onCheckedChange = { onToggleTopicCompleted(topic) },
                                modifier = Modifier.testTag("topic_checkbox_${topic.id}")
                            )
                            if (subject != null) {
                                SubjectColorDot(colorIndex = subject.colorIndex, size = 10.dp)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = topic.topicTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    textDecoration = if (topic.completed) TextDecoration.LineThrough else null,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val chapterPart = topic.chapterTitle.takeIf { it.isNotBlank() } ?: "General"
                                val dayPart = DayOfWeekKey.fromWire(topic.dayOfWeek).shortLabel
                                Text(
                                    text = "${subject?.name ?: "Subject"} • $chapterPart • $dayPart • ${topic.estimatedMinutes}m",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onDeleteTopic(topic.id) },
                                modifier = Modifier.testTag("delete_topic_${topic.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete topic",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddSubjectDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, Int, Double, List<DayOfWeekKey>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var colorIndex by remember { mutableIntStateOf(0) }
    var hoursSlider by remember { mutableFloatStateOf(4f) }
    var selectedDays by remember { mutableStateOf(setOf(DayOfWeekKey.today())) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Subject") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 80) name = it },
                    label = { Text("Subject name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subject_name_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Weekly study hours: ${"%.1f".format(hoursSlider.toDouble())}h",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = hoursSlider,
                        onValueChange = { hoursSlider = (it * 2f).roundToInt() / 2f },
                        valueRange = 0.5f..20f
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Color tag", style = MaterialTheme.typography.labelLarge)
                    SubjectColorPickerRow(
                        selectedIndex = colorIndex,
                        onSelect = { colorIndex = it }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Planned days", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DayOfWeekKey.entries.forEach { day ->
                            val active = day in selectedDays
                            FilterChip(
                                selected = active,
                                onClick = {
                                    selectedDays = if (active) selectedDays - day else selectedDays + day
                                },
                                label = { Text(day.shortLabel) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        name.trim(),
                        colorIndex,
                        hoursSlider.toDouble(),
                        selectedDays.toList().sortedBy { it.ordinal }
                    )
                },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.testTag("confirm_add_subject_button")
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddTopicDialog(
    subjects: List<StudySubject>,
    defaultDay: DayOfWeekKey,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, DayOfWeekKey, Int) -> Unit
) {
    var selectedSubject by remember { mutableStateOf(subjects.first()) }
    var subjectMenuExpanded by remember { mutableStateOf(false) }
    var chapterTitle by remember { mutableStateOf("") }
    var topicTitle by remember { mutableStateOf("") }
    var selectedDay by remember { mutableStateOf(defaultDay) }
    var minutesSlider by remember { mutableFloatStateOf(30f) }

    val trimmedTopic = topicTitle.trim()
    val trimmedChapter = chapterTitle.trim()
    val chapterOverLimit = trimmedChapter.length > 300
    val topicOverLimit = trimmedTopic.length > 500
    val blankTopicAttempted = topicTitle.isNotEmpty() && trimmedTopic.isEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .widthIn(max = 560.dp),
        title = { Text("Add Chapter & Topic") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column {
                    OutlinedButton(
                        onClick = { subjectMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SubjectColorDot(colorIndex = selectedSubject.colorIndex, size = 10.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(selectedSubject.name)
                    }
                    DropdownMenu(
                        expanded = subjectMenuExpanded,
                        onDismissRequest = { subjectMenuExpanded = false }
                    ) {
                        subjects.forEach { sub ->
                            DropdownMenuItem(
                                text = { Text(sub.name) },
                                onClick = {
                                    selectedSubject = sub
                                    subjectMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = chapterTitle,
                    onValueChange = { chapterTitle = it },
                    label = { Text("Chapter (optional)") },
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    isError = chapterOverLimit,
                    supportingText = {
                        Text(
                            text = if (chapterOverLimit) {
                                "Max 300 characters (${trimmedChapter.length}/300)"
                            } else {
                                "Supports multi-line chapter notes • ${trimmedChapter.length}/300"
                            },
                            color = if (chapterOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_topic_chapter_input")
                )

                OutlinedTextField(
                    value = topicTitle,
                    onValueChange = { topicTitle = it },
                    label = { Text("Topic / task title") },
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    isError = topicOverLimit || blankTopicAttempted,
                    supportingText = {
                        Text(
                            text = when {
                                topicOverLimit -> "Max 500 characters (${trimmedTopic.length}/500)"
                                blankTopicAttempted -> "Topic title cannot be blank • ${trimmedTopic.length}/500"
                                else -> "Full topic description supported • ${trimmedTopic.length}/500"
                            },
                            color = if (topicOverLimit || blankTopicAttempted) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("topic_title_input")
                )

                if (chapterOverLimit || topicOverLimit || blankTopicAttempted) {
                    Text(
                        text = when {
                            topicOverLimit -> "Topic title exceeds 500 characters (${trimmedTopic.length}/500)."
                            chapterOverLimit -> "Chapter title exceeds 300 characters (${trimmedChapter.length}/300)."
                            else -> "Please enter a non-blank topic title."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("topic_validation_error")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Estimated time: ${minutesSlider.roundToInt()} min",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = minutesSlider,
                        onValueChange = { minutesSlider = (it / 5f).roundToInt() * 5f },
                        valueRange = 10f..180f
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DayOfWeekKey.entries.forEach { day ->
                        FilterChip(
                            selected = selectedDay == day,
                            onClick = { selectedDay = day },
                            label = { Text(day.shortLabel) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        selectedSubject.id,
                        trimmedChapter,
                        trimmedTopic,
                        selectedDay,
                        minutesSlider.roundToInt().coerceIn(5, 480)
                    )
                },
                enabled = trimmedTopic.isNotEmpty() && !chapterOverLimit && !topicOverLimit,
                modifier = Modifier.testTag("confirm_add_topic_button")
            ) {
                Text("Add Topic")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
