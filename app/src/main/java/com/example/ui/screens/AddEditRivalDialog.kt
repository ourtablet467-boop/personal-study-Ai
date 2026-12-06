package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.DayOfWeekKey
import com.example.model.PseudoRivalPreset
import com.example.model.PseudoRivalProfile
import com.example.model.RivalAvatarStyle
import com.example.model.RivalDifficulty
import com.example.model.RivalStudyWindow
import com.example.rivals.PseudoRivalSimulationEngine
import com.example.ui.theme.novaColors
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditRivalDialog(
    initial: PseudoRivalProfile?,
    userId: String,
    onDismiss: () -> Unit,
    onSave: (PseudoRivalProfile) -> Unit,
    onDelete: ((PseudoRivalProfile) -> Unit)? = null
) {
    val nova = MaterialTheme.novaColors
    var displayName by remember(initial) { mutableStateOf(initial?.displayName ?: "") }
    var nickname by remember(initial) { mutableStateOf(initial?.nickname ?: "") }
    var avatarStyle by remember(initial) { mutableStateOf(RivalAvatarStyle.fromWire(initial?.avatarStyle)) }
    var colorIndex by remember(initial) { mutableIntStateOf((initial?.colorThemeIndex ?: 0L).toInt().coerceIn(0, 5)) }
    var bio by remember(initial) { mutableStateOf(initial?.bio ?: "") }
    var academicLevel by remember(initial) { mutableStateOf(initial?.academicLevel ?: "HSC") }
    var academicGroup by remember(initial) { mutableStateOf(initial?.academicGroup ?: "Science") }
    var examYear by remember(initial) { mutableFloatStateOf((initial?.examYear ?: 2027L).toFloat().coerceIn(2024f, 2035f)) }
    var subjectsCsv by remember(initial) { mutableStateOf(initial?.subjectsCsv ?: "Physics, Chemistry, Higher Math, Biology") }
    var strongSubjectsCsv by remember(initial) { mutableStateOf(initial?.strongSubjectsCsv ?: "Physics") }
    var weakSubjectsCsv by remember(initial) { mutableStateOf(initial?.weakSubjectsCsv ?: "Organic Chemistry") }
    var goalNote by remember(initial) { mutableStateOf(initial?.goalNote ?: "") }

    var preset by remember(initial) { mutableStateOf(PseudoRivalPreset.fromWire(initial?.preset)) }
    var difficulty by remember(initial) { mutableStateOf(RivalDifficulty.fromWire(initial?.difficulty)) }
    var studyWindow by remember(initial) { mutableStateOf(RivalStudyWindow.fromWire(initial?.preferredStudyWindow)) }
    var restDay by remember(initial) { mutableStateOf(DayOfWeekKey.entries.firstOrNull { it.name == initial?.restDayKey } ?: DayOfWeekKey.FRI) }

    var dailyMin by remember(initial) { mutableFloatStateOf((initial?.dailyTargetMinMin ?: 150L).toFloat().coerceIn(30f, 420f)) }
    var dailyMax by remember(initial) { mutableFloatStateOf((initial?.dailyTargetMaxMin ?: 240L).toFloat().coerceIn(60f, PseudoRivalSimulationEngine.MAX_HEALTHY_DAILY_MINUTES.toFloat())) }
    var weeklyHours by remember(initial) { mutableFloatStateOf((initial?.weeklyTargetHours ?: 18L).toFloat().coerceIn(1f, 56f)) }
    var sessionMin by remember(initial) { mutableFloatStateOf((initial?.sessionMinMinutes ?: 35L).toFloat().coerceIn(20f, 90f)) }
    var sessionMax by remember(initial) { mutableFloatStateOf((initial?.sessionMaxMinutes ?: 55L).toFloat().coerceIn(25f, 95f)) }
    var breakMin by remember(initial) { mutableFloatStateOf((initial?.breakMinutes ?: 10L).toFloat().coerceIn(5f, 20f)) }
    var consistency by remember(initial) { mutableFloatStateOf((initial?.consistencyPercent ?: 76L).toFloat().coerceIn(20f, 96f)) }
    var variability by remember(initial) { mutableFloatStateOf((initial?.variabilityPercent ?: 20L).toFloat().coerceIn(0f, 45f)) }

    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (initial == null) "Add Private Pseudo Rival" else "Edit Pseudo Rival",
                    fontWeight = FontWeight.ExtraBold
                )
                Surface(shape = MaterialTheme.shapes.extraSmall, color = nova.purpleSoft) {
                    Text(
                        text = "PSEUDO RIVAL • AI SIMULATION (Human-Bounded <= 9h/day)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = nova.onPurpleSoft,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { if (it.length <= 60) displayName = it },
                    label = { Text("Competitor Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rival_name_input")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nickname,
                        onValueChange = { if (it.length <= 30) nickname = it },
                        label = { Text("Nickname (optional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = goalNote,
                        onValueChange = { if (it.length <= 140) goalNote = it },
                        label = { Text("Target / Goal") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = academicLevel,
                        onValueChange = { if (it.length <= 40) academicLevel = it },
                        label = { Text("Level (e.g. HSC)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = academicGroup,
                        onValueChange = { if (it.length <= 40) academicGroup = it },
                        label = { Text("Group (e.g. Science)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                SliderLabelRow("Target Exam Year", "${examYear.roundToInt()}")
                Slider(
                    value = examYear,
                    onValueChange = { examYear = it.roundToInt().toFloat().coerceIn(2025f, 2035f) },
                    valueRange = 2025f..2035f,
                    steps = 9,
                    modifier = Modifier.testTag("rival_exam_year_slider")
                )

                OutlinedTextField(
                    value = subjectsCsv,
                    onValueChange = { if (it.length <= 240) subjectsCsv = it },
                    label = { Text("Subjects (comma-separated)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = strongSubjectsCsv,
                        onValueChange = { if (it.length <= 160) strongSubjectsCsv = it },
                        label = { Text("Strong Subject") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = weakSubjectsCsv,
                        onValueChange = { if (it.length <= 160) weakSubjectsCsv = it },
                        label = { Text("Weak Subject") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = bio,
                    onValueChange = { if (it.length <= 240) bio = it },
                    label = { Text("Short study style bio (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Personality Preset", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PseudoRivalPreset.entries.forEach { p ->
                        FilterChip(
                            selected = preset == p,
                            onClick = {
                                preset = p
                                studyWindow = p.preferredWindow
                                sessionMin = p.sessionMin.toFloat()
                                sessionMax = p.sessionMax.toFloat()
                                breakMin = p.breakMin.toFloat()
                                difficulty = p.defaultDifficulty
                                dailyMin = p.defaultDifficulty.defaultMinMinutes.toFloat()
                                dailyMax = p.defaultDifficulty.defaultMaxMinutes.toFloat()
                                weeklyHours = p.defaultDifficulty.defaultWeeklyHours.toFloat()
                                consistency = p.defaultDifficulty.defaultConsistency.toFloat()
                            },
                            label = { Text(p.label) }
                        )
                    }
                }

                Text("Difficulty", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RivalDifficulty.entries.forEach { d ->
                        FilterChip(
                            selected = difficulty == d,
                            onClick = {
                                difficulty = d
                                dailyMin = d.defaultMinMinutes.toFloat()
                                dailyMax = d.defaultMaxMinutes.toFloat()
                                weeklyHours = d.defaultWeeklyHours.toFloat()
                                consistency = d.defaultConsistency.toFloat()
                            },
                            label = { Text(d.label) }
                        )
                    }
                }

                Text("Study Window", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RivalStudyWindow.entries.forEach { w ->
                        FilterChip(
                            selected = studyWindow == w,
                            onClick = { studyWindow = w },
                            label = { Text(w.name.replace('_', ' ')) }
                        )
                    }
                }

                Text("Avatar Style", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RivalAvatarStyle.entries.forEach { av ->
                        FilterChip(
                            selected = avatarStyle == av,
                            onClick = { avatarStyle = av },
                            label = { Text(av.label) }
                        )
                    }
                }

                Text("Desk Accent Color", style = MaterialTheme.typography.labelLarge)
                val themeSwatches = listOf(
                    nova.greenAccent to "Emerald",
                    nova.skyAccent to "Sky Blue",
                    nova.orangeAccent to "Amber",
                    nova.coralAccent to "Coral",
                    nova.purpleAccent to "Violet",
                    nova.goldAccent to "Gold"
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    themeSwatches.forEachIndexed { idx, (swatchColor, swatchName) ->
                        val selected = colorIndex == idx
                        Surface(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.RadioButton,
                                    onClickLabel = "Select $swatchName desk accent"
                                ) { colorIndex = idx }
                                .semantics { contentDescription = "$swatchName accent color" }
                                .testTag("rival_color_swatch_$idx"),
                            shape = CircleShape,
                            color = swatchColor,
                            border = BorderStroke(
                                if (selected) 3.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent
                            )
                        ) {
                            if (selected) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Text("Weekly Rest Day", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeekKey.entries.forEach { d ->
                        FilterChip(
                            selected = restDay == d,
                            onClick = { restDay = d },
                            label = { Text(d.shortLabel) }
                        )
                    }
                }

                SliderLabelRow("Daily min target", "${dailyMin.roundToInt()} min")
                Slider(
                    value = dailyMin,
                    onValueChange = {
                        dailyMin = (it / 15f).roundToInt() * 15f
                        if (dailyMax < dailyMin) dailyMax = dailyMin
                    },
                    valueRange = 30f..420f
                )

                SliderLabelRow("Daily max cap (healthy <= 540m / 9h)", "${dailyMax.roundToInt()} min")
                Slider(
                    value = dailyMax,
                    onValueChange = {
                        dailyMax = ((it / 15f).roundToInt() * 15f)
                            .coerceAtLeast(dailyMin)
                            .coerceAtMost(PseudoRivalSimulationEngine.MAX_HEALTHY_DAILY_MINUTES.toFloat())
                    },
                    valueRange = 60f..PseudoRivalSimulationEngine.MAX_HEALTHY_DAILY_MINUTES.toFloat()
                )

                SliderLabelRow("Weekly target hours", "${weeklyHours.roundToInt()}h / week")
                Slider(
                    value = weeklyHours,
                    onValueChange = { weeklyHours = it.roundToInt().toFloat() },
                    valueRange = 2f..56f
                )

                SliderLabelRow("Min session length", "${sessionMin.roundToInt()} min")
                Slider(
                    value = sessionMin,
                    onValueChange = {
                        sessionMin = (it / 5f).roundToInt() * 5f
                        if (sessionMax < sessionMin) sessionMax = sessionMin
                    },
                    valueRange = 20f..90f,
                    modifier = Modifier.testTag("rival_session_min_slider")
                )

                SliderLabelRow("Max session length", "${sessionMax.roundToInt()} min")
                Slider(
                    value = sessionMax,
                    onValueChange = {
                        sessionMax = (it / 5f).roundToInt() * 5f
                        if (sessionMin > sessionMax) sessionMin = sessionMax
                    },
                    valueRange = 25f..95f,
                    modifier = Modifier.testTag("rival_session_max_slider")
                )

                SliderLabelRow("Break between sessions", "${breakMin.roundToInt()} min")
                Slider(
                    value = breakMin,
                    onValueChange = { breakMin = (it / 5f).roundToInt() * 5f },
                    valueRange = 5f..20f,
                    steps = 2,
                    modifier = Modifier.testTag("rival_break_min_slider")
                )

                SliderLabelRow("Consistency", "${consistency.roundToInt()}%")
                Slider(
                    value = consistency,
                    onValueChange = { consistency = (it / 2f).roundToInt() * 2f },
                    valueRange = 20f..96f
                )

                SliderLabelRow("Daily variability", "${variability.roundToInt()}%")
                Slider(
                    value = variability,
                    onValueChange = { variability = (it / 5f).roundToInt() * 5f },
                    valueRange = 0f..45f
                )

                if (initial != null && onDelete != null) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("dialog_delete_rival_button")
                    ) {
                        Text("Delete Competitor")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = displayName.trim()
                    if (cleanName.isNotEmpty()) {
                        val minM = dailyMin.roundToInt().toLong().coerceIn(30L, 420L)
                        val maxM = dailyMax.roundToInt().toLong().coerceIn(minM, PseudoRivalSimulationEngine.MAX_HEALTHY_DAILY_MINUTES.toLong())
                        val sMin = sessionMin.roundToInt().toLong().coerceIn(20L, 90L)
                        val sMax = sessionMax.roundToInt().toLong().coerceIn(sMin, 95L)
                        onSave(
                            (initial ?: PseudoRivalProfile(userId = userId)).copy(
                                userId = userId,
                                displayName = cleanName,
                                nickname = nickname.trim(),
                                avatarStyle = avatarStyle.name,
                                colorThemeIndex = colorIndex.toLong(),
                                bio = bio.trim(),
                                academicLevel = academicLevel.trim().ifBlank { "HSC" },
                                examYear = examYear.roundToInt().toLong(),
                                academicGroup = academicGroup.trim().ifBlank { "Science" },
                                subjectsCsv = subjectsCsv.trim().ifBlank { "Physics, Chemistry, Higher Math" },
                                strongSubjectsCsv = strongSubjectsCsv.trim(),
                                weakSubjectsCsv = weakSubjectsCsv.trim(),
                                goalNote = goalNote.trim(),
                                preset = preset.name,
                                difficulty = difficulty.name,
                                dailyTargetMinMin = minM,
                                dailyTargetMaxMin = maxM,
                                weeklyTargetHours = weeklyHours.roundToInt().toLong().coerceIn(1L, 56L),
                                preferredStudyWindow = studyWindow.name,
                                sessionMinMinutes = sMin,
                                sessionMaxMinutes = sMax,
                                breakMinutes = breakMin.roundToInt().toLong().coerceIn(5L, 20L),
                                restDayKey = restDay.name,
                                consistencyPercent = consistency.roundToInt().toLong().coerceIn(20L, 96L),
                                variabilityPercent = variability.roundToInt().toLong().coerceIn(0L, 45L)
                            )
                        )
                    }
                },
                enabled = displayName.isNotBlank(),
                modifier = Modifier.testTag("save_rival_button")
            ) {
                Text(if (initial == null) "Add to Room" else "Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (confirmDelete && initial != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${initial.displayName}?") },
            text = { Text("This removes the simulated competitor from your private study room.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete(initial)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SliderLabelRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}
