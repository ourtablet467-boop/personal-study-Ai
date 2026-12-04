package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.FocusOutcome
import com.example.model.StudySubject
import com.example.ui.components.SectionHeader
import com.example.ui.components.SproutCard
import com.example.ui.components.SubjectColorDot
import com.example.ui.components.subjectColorAt
import com.example.viewmodel.DayConsistencyPoint
import com.example.viewmodel.StudyDashboardData
import com.example.viewmodel.SubjectProgressSummary
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun ProgressScreen(
    data: StudyDashboardData,
    onLogManualSession: (String, String, String, Int, Int, FocusOutcome, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showLogDialog by remember { mutableStateOf(false) }
    var historyFilter by remember { mutableStateOf("ALL") }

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
            // Header + Action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Study Progress",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Honest overview of your recorded sessions, consistency, and setbacks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showLogDialog = true },
                    modifier = Modifier.testTag("log_manual_session_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Log Session")
                }
            }

            // 4 Clean KPI tiles
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    KpiStatTile(
                        icon = Icons.Rounded.Timer,
                        label = "Studied This Week",
                        value = formatMinutesCompact(data.totalStudiedMinutesThisWeek),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatTile(
                        icon = Icons.Rounded.CheckCircle,
                        label = "Completed Targets",
                        value = "${data.completedTopicsCount} / ${data.totalTopicsCount}",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatTile(
                        icon = Icons.Rounded.NotificationsOff,
                        label = "Distraction Time",
                        value = "${data.totalDistractionMinutesThisWeek}m",
                        accent = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatTile(
                        icon = Icons.Rounded.LocalFireDepartment,
                        label = "Active Streak",
                        value = "${data.currentStreakDays}d",
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        KpiStatTile(
                            icon = Icons.Rounded.Timer,
                            label = "Studied Week",
                            value = formatMinutesCompact(data.totalStudiedMinutesThisWeek),
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatTile(
                            icon = Icons.Rounded.CheckCircle,
                            label = "Targets Done",
                            value = "${data.completedTopicsCount}/${data.totalTopicsCount}",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        KpiStatTile(
                            icon = Icons.Rounded.NotificationsOff,
                            label = "Distractions",
                            value = "${data.totalDistractionMinutesThisWeek}m",
                            accent = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatTile(
                            icon = Icons.Rounded.LocalFireDepartment,
                            label = "Streak",
                            value = "${data.currentStreakDays}d",
                            accent = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1.05f),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        PlannedVsActualCard(subjectProgress = data.subjectProgress)
                        WeeklyConsistencyCard(
                            consistency = data.weeklyConsistency,
                            dailyTargetMinutes = data.todayTargetMinutes
                        )
                    }
                    HistoryAndSetbacksCard(
                        data = data,
                        selectedFilter = historyFilter,
                        onSelectFilter = { historyFilter = it },
                        modifier = Modifier.weight(0.95f)
                    )
                }
            } else {
                PlannedVsActualCard(subjectProgress = data.subjectProgress)
                WeeklyConsistencyCard(
                    consistency = data.weeklyConsistency,
                    dailyTargetMinutes = data.todayTargetMinutes
                )
                HistoryAndSetbacksCard(
                    data = data,
                    selectedFilter = historyFilter,
                    onSelectFilter = { historyFilter = it },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showLogDialog) {
        LogManualSessionDialog(
            subjects = data.subjects,
            onDismiss = { showLogDialog = false },
            onConfirm = { subId, subName, topic, studied, distracted, outcome, note ->
                onLogManualSession(subId, subName, topic, studied, distracted, outcome, note)
                showLogDialog = false
            }
        )
    }
}

@Composable
private fun KpiStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    SproutCard(modifier = modifier, contentPadding = 16.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = accent.copy(alpha = 0.12f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp)
                )
            }
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PlannedVsActualCard(
    subjectProgress: List<SubjectProgressSummary>
) {
    SproutCard {
        SectionHeader(
            title = "Planned vs Actual Time",
            subtitle = "Weekly target vs recorded study minutes by subject"
        )

        if (subjectProgress.isEmpty()) {
            EmptyChartNote(
                text = "Add subjects in Weekly Plan and record focus sessions to compare planned vs actual hours."
            )
        } else {
            val maxMinutes = subjectProgress.maxOf {
                max(it.plannedWeeklyMinutes, it.actualWeeklyMinutes)
            }.coerceAtLeast(60)
            val trackColor = MaterialTheme.colorScheme.surfaceVariant

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                subjectProgress.forEach { item ->
                    val subjectColor = subjectColorAt(item.subject.colorIndex)
                    val plannedFraction = item.plannedWeeklyMinutes.toFloat() / maxMinutes.toFloat()
                    val actualFraction = item.actualWeeklyMinutes.toFloat() / maxMinutes.toFloat()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SubjectColorDot(colorIndex = item.subject.colorIndex, size = 10.dp)
                                Text(
                                    text = item.subject.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Text(
                                text = "${formatMinutesCompact(item.actualWeeklyMinutes)} / ${formatMinutesCompact(item.plannedWeeklyMinutes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp)
                        ) {
                            val barH = 7.dp.toPx()
                            val gap = 4.dp.toPx()
                            // Planned bar (soft track)
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(0f, 0f),
                                size = Size(size.width * plannedFraction.coerceIn(0.03f, 1f), barH),
                                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                            )
                            // Actual bar (subject color)
                            if (item.actualWeeklyMinutes > 0) {
                                drawRoundRect(
                                    color = subjectColor,
                                    topLeft = Offset(0f, barH + gap),
                                    size = Size(size.width * actualFraction.coerceIn(0.03f, 1f), barH),
                                    cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyConsistencyCard(
    consistency: List<DayConsistencyPoint>,
    dailyTargetMinutes: Int
) {
    SproutCard {
        SectionHeader(
            title = "Weekly Consistency",
            subtitle = "Daily study minutes vs ${dailyTargetMinutes}m target (dashed line)"
        )

        val maxVal = max(
            dailyTargetMinutes,
            consistency.maxOfOrNull { it.studiedMinutes } ?: 0
        ).coerceAtLeast(30)

        val primaryColor = MaterialTheme.colorScheme.primary
        val trackColor = MaterialTheme.colorScheme.surfaceVariant
        val targetLineColor = MaterialTheme.colorScheme.tertiary

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                val count = consistency.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.44f).coerceAtMost(36.dp.toPx())
                val chartHeight = size.height

                // Dashed target line
                val targetY = chartHeight * (1f - (dailyTargetMinutes.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f))
                drawLine(
                    color = targetLineColor.copy(alpha = 0.75f),
                    start = Offset(0f, targetY),
                    end = Offset(size.width, targetY),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                )

                consistency.forEachIndexed { index, point ->
                    val left = slotWidth * index + (slotWidth - barWidth) / 2f
                    // Background track
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, chartHeight),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                    if (point.studiedMinutes > 0) {
                        val ratio = (point.studiedMinutes.toFloat() / maxVal.toFloat()).coerceIn(0.05f, 1f)
                        val barH = chartHeight * ratio
                        drawRoundRect(
                            color = primaryColor,
                            topLeft = Offset(left, chartHeight - barH),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                consistency.forEach { point ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = point.day.shortLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${point.studiedMinutes}m",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryAndSetbacksCard(
    data: StudyDashboardData,
    selectedFilter: String,
    onSelectFilter: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val displayedLogs = if (selectedFilter == "SETBACKS") {
        data.setbackLogs
    } else {
        data.studyLogs
    }

    SproutCard(modifier = modifier) {
        SectionHeader(
            title = "Historical Progress & Setbacks",
            subtitle = "${data.studyLogs.size} total sessions • ${data.setbackLogs.size} setbacks"
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedFilter == "ALL",
                onClick = { onSelectFilter("ALL") },
                label = { Text("All Sessions") }
            )
            FilterChip(
                selected = selectedFilter == "SETBACKS",
                onClick = { onSelectFilter("SETBACKS") },
                label = { Text("Setbacks & Distractions") }
            )
        }

        if (displayedLogs.isEmpty()) {
            EmptyChartNote(
                text = if (selectedFilter == "SETBACKS") {
                    "No setbacks or high-distraction sessions logged."
                } else {
                    "No study sessions recorded yet. Start a focus sprint or tap Log Session to begin."
                }
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                displayedLogs.take(15).forEach { log ->
                    val outcome = FocusOutcome.fromWire(log.focusOutcome)
                    val isSetback = outcome != FocusOutcome.COMPLETED
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSetback) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = log.subjectName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = if (isSetback) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    }
                                ) {
                                    Text(
                                        text = outcome.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSetback) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${log.dateKey} • ${log.studiedMinutes}m studied • ${log.distractionMinutes}m distracted" +
                                    if (log.topicTitle.isNotBlank()) " • ${log.topicTitle}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (log.reflectionNote.isNotBlank()) {
                                Text(
                                    text = log.reflectionNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChartNote(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Insights,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogManualSessionDialog(
    subjects: List<StudySubject>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Int, Int, FocusOutcome, String) -> Unit
) {
    var selectedSubject by remember { mutableStateOf(subjects.firstOrNull()) }
    var subjectMenuExpanded by remember { mutableStateOf(false) }
    var customSubjectName by remember { mutableStateOf("General Study") }
    var topicTitle by remember { mutableStateOf("") }
    var studiedSlider by remember { mutableFloatStateOf(30f) }
    var distractionSlider by remember { mutableFloatStateOf(0f) }
    var selectedOutcome by remember { mutableStateOf(FocusOutcome.COMPLETED) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Study Session") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (subjects.isNotEmpty()) {
                    Column {
                        OutlinedButton(
                            onClick = { subjectMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(selectedSubject?.name ?: "Select Subject")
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
                } else {
                    OutlinedTextField(
                        value = customSubjectName,
                        onValueChange = { if (it.length <= 80) customSubjectName = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = topicTitle,
                    onValueChange = { if (it.length <= 120) topicTitle = it },
                    label = { Text("Topic (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Studied: ${studiedSlider.roundToInt()} min",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = studiedSlider,
                    onValueChange = { studiedSlider = (it / 5f).roundToInt() * 5f },
                    valueRange = 5f..180f
                )

                Text(
                    text = "Distraction duration: ${distractionSlider.roundToInt()} min",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = distractionSlider,
                    onValueChange = { distractionSlider = (it / 5f).roundToInt() * 5f },
                    valueRange = 0f..90f
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FocusOutcome.entries.forEach { outcome ->
                        FilterChip(
                            selected = selectedOutcome == outcome,
                            onClick = { selectedOutcome = outcome },
                            label = { Text(outcome.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 300) note = it },
                    label = { Text("Reflection note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val subId = selectedSubject?.id ?: "general_focus"
                    val subName = selectedSubject?.name ?: customSubjectName.trim().ifBlank { "General Study" }
                    onConfirm(
                        subId,
                        subName,
                        topicTitle.trim(),
                        studiedSlider.roundToInt().coerceIn(1, 720),
                        distractionSlider.roundToInt().coerceIn(0, 360),
                        selectedOutcome,
                        note.trim()
                    )
                },
                modifier = Modifier.testTag("confirm_log_session_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun formatMinutesCompact(minutes: Int): String {
    if (minutes < 60) return "${minutes}m"
    val h = minutes / 60
    val m = minutes % 60
    return if (m == 0) "${h}h" else "${h}h ${m}m"
}
