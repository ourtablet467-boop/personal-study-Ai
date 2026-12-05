package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.DateUtils
import com.example.model.AcademicRecord
import com.example.model.AcademicValidation
import com.example.model.MemoryCategory
import com.example.model.PersonalMemory

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditMemoryDialog(
    initial: PersonalMemory? = null,
    onDismiss: () -> Unit,
    onSave: (category: MemoryCategory, title: String, content: String) -> Unit
) {
    var category by remember {
        mutableStateOf(MemoryCategory.fromWire(initial?.category))
    }
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember { mutableStateOf(initial?.content.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Know Me Memory" else "Edit Memory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Category", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MemoryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("Short label (e.g., Coaching Time)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_title_input")
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { if (it.length <= 400) content = it },
                    label = { Text("Details NOVA should remember") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_content_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(category, title.trim(), content.trim()) },
                enabled = title.trim().isNotEmpty() && content.trim().isNotEmpty(),
                modifier = Modifier.testTag("confirm_save_memory_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun EditAcademicRecordDialog(
    initial: AcademicRecord? = null,
    onDismiss: () -> Unit,
    onSave: (examTitle: String, subjectName: String, examDateKey: String, marks: Double, maxMarks: Double, notes: String) -> Unit
) {
    var examTitle by remember { mutableStateOf(initial?.examTitle.orEmpty()) }
    var subjectName by remember { mutableStateOf(initial?.subjectName.orEmpty()) }
    var dateKey by remember { mutableStateOf(initial?.examDateKey?.ifBlank { DateUtils.todayDateKey() } ?: DateUtils.todayDateKey()) }
    var marksText by remember { mutableStateOf(initial?.marks?.toString().orEmpty()) }
    var maxMarksText by remember { mutableStateOf(initial?.maxMarks?.toString() ?: "100") }
    var notes by remember { mutableStateOf(initial?.topicNotes.orEmpty()) }

    val parsedMarks = marksText.toDoubleOrNull() ?: -1.0
    val parsedMax = maxMarksText.toDoubleOrNull() ?: 0.0
    val validationError = AcademicValidation.validateAcademicRecord(
        examTitle = examTitle,
        subjectName = subjectName,
        examDateKey = dateKey,
        marks = parsedMarks,
        maxMarks = parsedMax
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Log Exam Record" else "Edit Exam Record") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = examTitle,
                    onValueChange = { if (it.length <= 100) examTitle = it },
                    label = { Text("Exam title (e.g., Physics CT-3)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exam_title_input")
                )
                OutlinedTextField(
                    value = subjectName,
                    onValueChange = { if (it.length <= 80) subjectName = it },
                    label = { Text("Subject (e.g., Physics 1st Paper)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exam_subject_input")
                )
                OutlinedTextField(
                    value = dateKey,
                    onValueChange = { if (it.length <= 10) dateKey = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = marksText,
                        onValueChange = { if (it.length <= 8) marksText = it },
                        label = { Text("Marks") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("exam_marks_input")
                    )
                    OutlinedTextField(
                        value = maxMarksText,
                        onValueChange = { if (it.length <= 8) maxMarksText = it },
                        label = { Text("Out of") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("exam_max_marks_input")
                    )
                }
                if (validationError != null && (examTitle.isNotBlank() || marksText.isNotBlank())) {
                    Text(
                        text = validationError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 300) notes = it },
                    label = { Text("Topics / weak areas (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        examTitle.trim(),
                        subjectName.trim(),
                        dateKey.trim(),
                        parsedMarks,
                        parsedMax,
                        notes.trim()
                    )
                },
                enabled = validationError == null,
                modifier = Modifier.testTag("confirm_save_exam_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
