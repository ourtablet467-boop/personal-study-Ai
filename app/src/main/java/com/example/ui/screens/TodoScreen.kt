package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.core.DateUtils
import com.example.model.StudySubject
import com.example.model.TodoItem
import com.example.ui.components.DuoCard
import com.example.ui.components.SubjectColorDot
import com.example.ui.theme.novaColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodoScreen(
    todos: List<TodoItem>,
    subjects: List<StudySubject>,
    onAddTodo: (title: String, subjectId: String, subjectName: String, dueDateKey: String) -> Unit,
    onToggleTodo: (TodoItem) -> Unit,
    onDeleteTodo: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val nova = MaterialTheme.novaColors
    var newTitle by remember { mutableStateOf("") }
    var selectedSubjectId by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") }

    val subjectById = remember(subjects) { subjects.associateBy { it.id } }
    val filteredTodos = remember(todos, filterMode) {
        when (filterMode) {
            "OPEN" -> todos.filter { !it.completed }
            "DONE" -> todos.filter { it.completed }
            else -> todos
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("todo_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 880.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "To-Do Checklists",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${todos.count { !it.completed }} open • ${todos.count { it.completed }} done (synced across devices)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quick add box
            DuoCard(borderColor = MaterialTheme.colorScheme.outlineVariant) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newTitle,
                            onValueChange = { if (it.length <= 140) newTitle = it },
                            placeholder = { Text("Add a chapter, past paper, or revision task...") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("todo_title_input")
                        )
                        Button(
                            onClick = {
                                val clean = newTitle.trim()
                                if (clean.isNotEmpty()) {
                                    val sub = subjectById[selectedSubjectId]
                                    onAddTodo(
                                        clean,
                                        sub?.id ?: "",
                                        sub?.name ?: "General",
                                        DateUtils.todayDateKey()
                                    )
                                    newTitle = ""
                                }
                            },
                            enabled = newTitle.isNotBlank(),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("add_todo_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add To-Do")
                        }
                    }

                    if (subjects.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = selectedSubjectId.isBlank(),
                                onClick = { selectedSubjectId = "" },
                                label = { Text("General") }
                            )
                            subjects.forEach { subj ->
                                FilterChip(
                                    selected = selectedSubjectId == subj.id,
                                    onClick = { selectedSubjectId = subj.id },
                                    leadingIcon = { SubjectColorDot(colorIndex = subj.colorIndex, size = 8.dp) },
                                    label = { Text(subj.name) }
                                )
                            }
                        }
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All (${todos.size})", "OPEN" to "Open (${todos.count { !it.completed }})", "DONE" to "Done (${todos.count { it.completed }})").forEach { (key, label) ->
                    FilterChip(
                        selected = filterMode == key,
                        onClick = { filterMode = key },
                        label = { Text(label) }
                    )
                }
            }

            if (filteredTodos.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Text(
                            text = "No To-Do tasks here yet.",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Tasks created on Walpad 8G or HP EliteBook NOVA Desk appear live on both devices.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredTodos.forEach { item ->
                        val sub = subjectById[item.subjectId]
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleTodo(item) }
                                .testTag("todo_item_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Checkbox(
                                    checked = item.completed,
                                    onCheckedChange = { onToggleTodo(item) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        textDecoration = if (item.completed) TextDecoration.LineThrough else null,
                                        color = if (item.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (sub != null) {
                                            SubjectColorDot(colorIndex = sub.colorIndex, size = 8.dp)
                                        }
                                        Text(
                                            text = listOfNotNull(
                                                item.subjectName.ifBlank { "General" },
                                                item.dueDateKey.ifBlank { null }
                                            ).joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteTodo(item.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete To-Do", tint = nova.coralAccent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
