package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ai.AiProviderManager
import com.example.model.AiProviderKind
import com.example.model.AiProviderSlotMeta
import com.example.model.AiTaskType
import com.example.ui.components.DuoCard
import com.example.ui.theme.novaColors
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiProvidersSectionCard(
    slots: List<AiProviderSlotMeta>,
    manualOverrideSlotId: String,
    onUpsertSlot: (
        slotId: String,
        label: String,
        providerKind: AiProviderKind,
        modelName: String,
        baseUrl: String,
        apiKeyPlaintext: String?,
        enabled: Boolean,
        priorityOrder: Int,
        assignedTasks: Set<AiTaskType>,
        projectGroupTag: String
    ) -> Unit,
    onDeleteSlot: (String) -> Unit,
    onClearCooldown: (String) -> Unit,
    onSetManualOverride: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val nova = MaterialTheme.novaColors
    var editingSlot by remember { mutableStateOf<AiProviderSlotMeta?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    DuoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_providers_section_card"),
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            text = "Multi-Key AI Router (${slots.size}/${AiProviderManager.MAX_SLOTS} Slots)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Android Keystore AES-256 encrypted locally. Auto-rotates models & keys on 429/5xx, falling back to Firebase AI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Button(
                    onClick = { showCreateDialog = true },
                    enabled = slots.size < AiProviderManager.MAX_SLOTS,
                    modifier = Modifier.testTag("add_ai_slot_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Key")
                }
            }

            // Honest Gemini Project Quota Disclosure
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = nova.goldSoft,
                border = BorderStroke(1.dp, nova.goldAccent.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = nova.onGoldSoft, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Quota note: Multiple Gemini API keys created under the SAME Google Cloud project share the same project quota. Add keys from separate Google projects or mix OpenAI-compatible slots for true capacity scaling.",
                        style = MaterialTheme.typography.bodySmall,
                        color = nova.onGoldSoft
                    )
                }
            }

            if (slots.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No custom API keys stored yet. NOVA is using built-in Firebase AI Logic + App Check automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                val nowMs = System.currentTimeMillis()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    slots.forEach { slot ->
                        val inCooldown = slot.isInCooldown(nowMs)
                        val isOverride = manualOverrideSlotId == slot.slotId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (isOverride) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_slot_row_${slot.slotId}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                                            Text(
                                                text = "#${slot.priorityOrder + 1} ${slot.label}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (isOverride) {
                                                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                                    Text(
                                                        text = "PINNED",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "${slot.providerKind.label} • ${slot.modelName} • Key ${slot.maskedKeyPreview}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Tasks: ${slot.assignedTasks.joinToString(", ") { it.displayName }} • OK ${slot.successCount} / Fail ${slot.failureCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (inCooldown) {
                                            val remSec = ((slot.cooldownUntilMs - nowMs) / 1000L).coerceAtLeast(1L)
                                            Text(
                                                text = "Cooldown ${remSec}s • ${slot.lastError}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = { editingSlot = slot }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit AI slot")
                                        }
                                        IconButton(onClick = { onDeleteSlot(slot.slotId) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete AI slot", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }

                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = isOverride,
                                        onClick = {
                                            onSetManualOverride(if (isOverride) "" else slot.slotId)
                                        },
                                        label = { Text(if (isOverride) "Primary Override Active" else "Pin as Primary") }
                                    )
                                    if (inCooldown) {
                                        OutlinedButton(onClick = { onClearCooldown(slot.slotId) }) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Clear Cooldown")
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

    if (showCreateDialog || editingSlot != null) {
        AiSlotEditorDialog(
            initial = editingSlot,
            nextPriority = slots.size,
            onDismiss = {
                showCreateDialog = false
                editingSlot = null
            },
            onSave = { id, label, kind, model, url, keyPlain, enabled, priority, tasks, tag ->
                onUpsertSlot(id, label, kind, model, url, keyPlain, enabled, priority, tasks, tag)
                showCreateDialog = false
                editingSlot = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiSlotEditorDialog(
    initial: AiProviderSlotMeta?,
    nextPriority: Int,
    onDismiss: () -> Unit,
    onSave: (
        slotId: String,
        label: String,
        providerKind: AiProviderKind,
        modelName: String,
        baseUrl: String,
        apiKeyPlaintext: String?,
        enabled: Boolean,
        priorityOrder: Int,
        assignedTasks: Set<AiTaskType>,
        projectGroupTag: String
    ) -> Unit
) {
    var providerKind by remember { mutableStateOf(initial?.providerKind ?: AiProviderKind.GEMINI) }
    var label by remember { mutableStateOf(initial?.label ?: "Gemini Slot ${nextPriority + 1}") }
    var modelName by remember { mutableStateOf(initial?.modelName ?: providerKind.defaultModel) }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: providerKind.defaultEndpoint) }
    var apiKey by remember { mutableStateOf("") }
    var enabled by remember { mutableStateOf(initial?.enabled ?: true) }
    var priority by remember { mutableIntStateOf(initial?.priorityOrder ?: nextPriority.coerceIn(0, 9)) }
    var assignedTasks by remember { mutableStateOf(initial?.assignedTasks ?: AiTaskType.entries.toSet()) }
    var projectTag by remember { mutableStateOf(initial?.projectGroupTag ?: "") }

    val hasExistingKey = initial?.hasStoredKey == true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add AI Provider Key" else "Edit AI Slot") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Provider", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiProviderKind.entries.forEach { kind ->
                        FilterChip(
                            selected = providerKind == kind,
                            onClick = {
                                providerKind = kind
                                if (initial == null) {
                                    modelName = kind.defaultModel
                                    baseUrl = kind.defaultEndpoint
                                }
                            },
                            label = { Text(kind.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= 60) label = it },
                    label = { Text("Slot Label (e.g. Project A Flash)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ai_slot_label_input")
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(if (hasExistingKey) "Replace API Key (blank keeps existing)" else "API Key (stored Keystore-encrypted)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ai_slot_key_input")
                )

                OutlinedTextField(
                    value = modelName,
                    onValueChange = { if (it.length <= 100) modelName = it },
                    label = { Text("Model ID (e.g. gemini-2.5-flash / gpt-4o-mini)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { if (it.length <= 200) baseUrl = it },
                    label = { Text("Endpoint Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = projectTag,
                    onValueChange = { if (it.length <= 40) projectTag = it },
                    label = { Text("Project Group Tag (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Routed Tasks", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiTaskType.entries.forEach { task ->
                        val selected = task in assignedTasks
                        FilterChip(
                            selected = selected,
                            onClick = {
                                assignedTasks = if (selected && assignedTasks.size > 1) {
                                    assignedTasks - task
                                } else {
                                    assignedTasks + task
                                }
                            },
                            label = { Text(task.displayName) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Priority Order: #${priority + 1}", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { priority = (priority - 1).coerceAtLeast(0) }) { Text("-") }
                        OutlinedButton(onClick = { priority = (priority + 1).coerceAtMost(9) }) { Text("+") }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Slot Enabled", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val slotId = initial?.slotId ?: "slot_${UUID.randomUUID().toString().take(8)}"
                    onSave(
                        slotId,
                        label,
                        providerKind,
                        modelName,
                        baseUrl,
                        apiKey.ifBlank { null },
                        enabled,
                        priority,
                        assignedTasks,
                        projectTag
                    )
                },
                enabled = hasExistingKey || apiKey.isNotBlank(),
                modifier = Modifier.testTag("save_ai_slot_button")
            ) {
                Text("Save Slot")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
