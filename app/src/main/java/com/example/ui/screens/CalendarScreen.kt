package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.DateUtils
import com.example.model.CalendarStudyEvent
import com.example.model.DDayCountdown
import com.example.model.StudyLog
import com.example.model.StudySubject
import com.example.ui.components.DuoCard
import com.example.ui.theme.novaColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    studyLogs: List<StudyLog>,
    calendarEvents: List<CalendarStudyEvent>,
    ddays: List<DDayCountdown>,
    subjects: List<StudySubject>,
    onAddEvent: (title: String, dateKey: String, subjectId: String, durationMin: Int, eventType: String) -> Unit,
    onToggleEvent: (CalendarStudyEvent) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onAddDDay: (title: String, targetDateKey: String, isPrimary: Boolean) -> Unit,
    onDeleteDDay: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val nova = MaterialTheme.novaColors
    var monthOffset by remember { mutableIntStateOf(0) }
    var selectedDateKey by remember { mutableStateOf(DateUtils.todayDateKey()) }
    var showAddEventDialog by remember { mutableStateOf(false) }
    var showAddDDayDialog by remember { mutableStateOf(false) }

    val monthCal = remember(monthOffset) {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
    }
    val monthTitle = remember(monthCal.timeInMillis) {
        SimpleDateFormat("MMMM yyyy", Locale.US).format(monthCal.time)
    }
    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOffset = (monthCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY + 7) % 7
    val year = monthCal.get(Calendar.YEAR)
    val monthOneBased = monthCal.get(Calendar.MONTH) + 1

    val minutesByDate = remember(studyLogs) {
        studyLogs.groupBy { it.dateKey }.mapValues { (_, list) ->
            (list.sumOf { it.effectiveStudySeconds() } / 60L).toInt()
        }
    }

    val dayLogs = remember(studyLogs, selectedDateKey) {
        studyLogs.filter { it.dateKey == selectedDateKey }
    }
    val dayEvents = remember(calendarEvents, selectedDateKey) {
        calendarEvents.filter { it.dateKey == selectedDateKey }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("calendar_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Study Calendar & D-Day",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Monthly focus heatmap, scheduled blocks & exam countdowns.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showAddDDayDialog = true }) {
                        Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("D-Day")
                    }
                    Button(
                        onClick = { showAddEventDialog = true },
                        modifier = Modifier.testTag("calendar_add_event_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Event")
                    }
                }
            }

            // D-Day pills strip
            if (ddays.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ddays.forEach { dd ->
                        val diff = computeDaysRemaining(dd.targetDateKey)
                        val label = when {
                            diff == 0L -> "D-Day"
                            diff > 0L -> "D-$diff"
                            else -> "D+${-diff}"
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold)
                                Text("${dd.title} (${dd.targetDateKey})", style = MaterialTheme.typography.bodySmall)
                                IconButton(
                                    onClick = { onDeleteDDay(dd.id) },
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete D-Day", modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Monthly Heatmap Card
            DuoCard(borderColor = MaterialTheme.colorScheme.outlineVariant) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { monthOffset-- }) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous Month")
                        }
                        Text(monthTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { monthOffset++ }) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Next Month")
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                            Text(
                                text = d,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    val totalCells = firstDayOffset + daysInMonth
                    val rows = (totalCells + 6) / 7
                    for (r in 0 until rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (c in 0 until 7) {
                                val cellIdx = r * 7 + c
                                val dayNum = cellIdx - firstDayOffset + 1
                                if (dayNum in 1..daysInMonth) {
                                    val dateKey = String.format(Locale.US, "%04d-%02d-%02d", year, monthOneBased, dayNum)
                                    val mins = minutesByDate[dateKey] ?: 0
                                    val isSelected = selectedDateKey == dateKey
                                    val heatBg = when {
                                        mins >= 240 -> MaterialTheme.colorScheme.primary
                                        mins >= 120 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.68f)
                                        mins >= 30 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
                                        mins > 0 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(heatBg)
                                            .clickable { selectedDateKey = dateKey }
                                            .padding(2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = androidx.compose.ui.graphics.Color.Transparent,
                                            border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface) else null,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "$dayNum",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (mins >= 120) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Selected Day Details
            DuoCard(borderColor = MaterialTheme.colorScheme.outlineVariant) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(
                            text = "$selectedDateKey • ${(minutesByDate[selectedDateKey] ?: 0)}m studied",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (dayEvents.isEmpty() && dayLogs.isEmpty()) {
                        Text(
                            text = "No scheduled blocks or focus sessions logged on $selectedDateKey.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        dayEvents.forEach { ev ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Checkbox(checked = ev.completed, onCheckedChange = { onToggleEvent(ev) })
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ev.title, style = MaterialTheme.typography.titleSmall)
                                        Text("${ev.eventType} • ${ev.durationMinutes}m", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { onDeleteEvent(ev.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete event", tint = nova.coralAccent)
                                    }
                                }
                            }
                        }
                        dayLogs.forEach { log ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Event, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                        Text(log.subjectName.ifBlank { "Study Session" }, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    Text(
                                        text = "${(log.effectiveStudySeconds() / 60L)}m",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddEventDialog) {
        var title by remember { mutableStateOf("") }
        var duration by remember { mutableStateOf("60") }
        var selectedType by remember { mutableStateOf("STUDY_BLOCK") }
        var selectedSubId by remember { mutableStateOf(subjects.firstOrNull()?.id.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showAddEventDialog = false },
            title = { Text("Add Event on $selectedDateKey") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title (e.g. Physics Mock Exam)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = duration,
                        onValueChange = { if (it.all { ch -> ch.isDigit() }) duration = it },
                        label = { Text("Duration (minutes)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("STUDY_BLOCK", "EXAM", "DEADLINE").forEach { t ->
                            FilterChip(
                                selected = selectedType == t,
                                onClick = { selectedType = t },
                                label = { Text(t) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onAddEvent(
                                title.trim(),
                                selectedDateKey,
                                selectedSubId,
                                duration.toIntOrNull()?.coerceIn(10, 600) ?: 60,
                                selectedType
                            )
                            showAddEventDialog = false
                        }
                    },
                    enabled = title.isNotBlank()
                ) {
                    Text("Save")
                }
            },
            dismissButton = { TextButton(onClick = { showAddEventDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddDDayDialog) {
        var title by remember { mutableStateOf("HSC 2027") }
        var targetDate by remember { mutableStateOf(selectedDateKey) }
        AlertDialog(
            onDismissRequest = { showAddDDayDialog = false },
            title = { Text("Add D-Day Countdown") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Exam / Milestone Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = targetDate,
                        onValueChange = { targetDate = it },
                        label = { Text("Target Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank() && targetDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                            onAddDDay(title.trim(), targetDate.trim(), ddays.isEmpty())
                            showAddDDayDialog = false
                        }
                    },
                    enabled = title.isNotBlank()
                ) {
                    Text("Add D-Day")
                }
            },
            dismissButton = { TextButton(onClick = { showAddDDayDialog = false }) { Text("Cancel") } }
        )
    }
}

fun computeDaysRemaining(dateKey: String): Long {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val target = runCatching { sdf.parse(dateKey)?.time }.getOrNull() ?: return 0L
    val today = runCatching { sdf.parse(DateUtils.todayDateKey())?.time }.getOrNull() ?: System.currentTimeMillis()
    return (target - today) / 86_400_000L
}
