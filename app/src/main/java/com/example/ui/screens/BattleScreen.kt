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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.AppLanguage
import com.example.model.PseudoRivalProfile
import com.example.model.ReadingRoomFilter
import com.example.rivals.PseudoRivalSimulationEngine
import com.example.ui.components.DuoCard
import com.example.ui.components.DuoStatPill
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaCharacter
import com.example.ui.components.ReadingRoomDeskCard
import com.example.ui.components.formatMinutesCompact
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.novaColors
import com.example.viewmodel.FocusSessionState
import com.example.viewmodel.StudyDashboardData

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BattleScreen(
    data: StudyDashboardData,
    onOpenFocusHub: () -> Unit,
    onNovaTapped: () -> Unit,
    modifier: Modifier = Modifier,
    pseudoRivals: List<PseudoRivalProfile> = emptyList(),
    focusState: FocusSessionState = FocusSessionState(),
    onStartFocus: (subjectId: String, subjectName: String, topicTitle: String, durationMinutes: Int) -> Unit = { _, _, _, _ ->
        onOpenFocusHub()
    },
    onSaveRival: (PseudoRivalProfile) -> Unit = {},
    onTogglePauseRival: (PseudoRivalProfile) -> Unit = {},
    onResetRivalHistory: (PseudoRivalProfile) -> Unit = {},
    onArchiveRival: (PseudoRivalProfile, Boolean) -> Unit = { _, _ -> },
    onDeleteRival: (String) -> Unit = {},
    onAddStarterRivals: () -> Unit = {}
) {
    val nova = MaterialTheme.novaColors
    val lang = AppLanguage.fromWire(data.profile.preferredLanguage)
    val strings = NovaStrings.get(lang)
    val lifecycleOwner = LocalLifecycleOwner.current

    var isRoomResumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isRoomResumed = event == Lifecycle.Event.ON_RESUME || event == Lifecycle.Event.ON_START
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var selectedFilter by rememberSaveable { mutableStateOf(ReadingRoomFilter.TODAY) }
    var selectedSubjectFilter by rememberSaveable { mutableStateOf("") }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var editingRival by remember { mutableStateOf<PseudoRivalProfile?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var rivalPendingDelete by remember { mutableStateOf<PseudoRivalProfile?>(null) }

    val availableSubjects = remember(data.subjects, pseudoRivals) {
        (data.subjects.map { it.name } + pseudoRivals.flatMap { it.subjectList() })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }
    val activeSubjectFilter = selectedSubjectFilter.ifBlank { availableSubjects.firstOrNull().orEmpty() }

    val activeFocusMinutes = (focusState.elapsedSeconds / 60L).toInt()
    val participants = remember(data, pseudoRivals, selectedFilter, activeSubjectFilter, focusState) {
        PseudoRivalSimulationEngine.buildReadingRoomParticipants(
            data = data,
            rivals = pseudoRivals,
            filter = selectedFilter,
            selectedSubjectFilter = if (selectedFilter == ReadingRoomFilter.BY_SUBJECT) activeSubjectFilter else null,
            isUserFocusing = focusState.isActive && focusState.isRunning,
            activeFocusSubject = focusState.subjectName,
            activeFocusElapsedMin = activeFocusMinutes,
            activeFocusTargetMin = focusState.targetMinutes
        )
    }

    val rivalsById = remember(pseudoRivals) { pseudoRivals.associateBy { it.id } }
    val userEntry = participants.firstOrNull { it.isCurrentUser }
    val leader = participants.firstOrNull()
    val aboveUser = if (userEntry != null && userEntry.rank > 1) {
        participants.getOrNull(userEntry.rank - 2)
    } else null
    val activeRivalsCount = pseudoRivals.count { !it.archived }
    val archivedRivals = pseudoRivals.filter { it.archived }
    val animateDeskLamps = isRoomResumed && !data.profile.reducedMotionEnabled

    val defaultSubject = data.todaySubjects.firstOrNull() ?: data.subjects.firstOrNull()
    val firstOpenTopic = data.todayTopics.firstOrNull { !it.completed }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("battle_screen"),
        color = nova.readingRoomBg
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWide = maxWidth >= 720.dp

            Column(
                modifier = Modifier
                    .widthIn(max = 1040.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header & + ADD RIVAL CTA
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (lang == AppLanguage.BN) "স্টাডি রিডিং রুম" else strings.battleTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Private YPT-Style Study Room • $activeRivalsCount Simulated Competitor${if (activeRivalsCount == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.testTag("add_rival_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ADD RIVAL", fontWeight = FontWeight.ExtraBold)
                    }
                }

                // Cozy Reading Room Central NOVA Desk & Clarity Banner
                DuoCard(
                    containerColor = nova.readingRoomDeskSurface,
                    borderColor = nova.goldAccent,
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        NovaCharacter(
                            state = if (focusState.isActive && focusState.isRunning) NovaAnimState.STUDYING else NovaAnimState.MOTIVATING,
                            size = 80.dp,
                            reducedMotion = !animateDeskLamps,
                            companionName = data.profile.companionName,
                            onTap = onNovaTapped
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = nova.purpleSoft
                                ) {
                                    Text(
                                        text = "PSEUDO RIVAL • AI SIMULATION",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = nova.onPurpleSoft,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                DuoStatPill(
                                    icon = Icons.Rounded.Lightbulb,
                                    value = "${participants.count { it.status.name == "STUDYING" }} lit",
                                    tint = nova.goldAccent
                                )
                            }
                            Text(
                                text = when {
                                    userEntry != null && userEntry.rank == 1 && activeRivalsCount > 0 ->
                                        "YOU — RANK #1! Leading your private room (${userEntry.scorePoints} fair pts)."
                                    userEntry != null && aboveUser != null ->
                                        "YOU — RANK #${userEntry.rank} • ${aboveUser.scorePoints - userEntry.scorePoints} pts (${formatMinutesCompact((aboveUser.periodStudiedMinutes - userEntry.periodStudiedMinutes).coerceAtLeast(0))}) behind ${aboveUser.displayName}"
                                    else -> "Your private study desk is ready. Start a Focus sprint anytime."
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Healthy human limits active (max 9h/day, rest & breaks included). Scoring uses diminishing returns beyond 4h so sustainable deep work wins.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Rank-Gap Quick Strip
                    if (userEntry != null && leader != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (userEntry.rank == 1) nova.greenSoft else nova.skySoft,
                            border = BorderStroke(1.dp, if (userEntry.rank == 1) nova.greenAccent else nova.skyAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        imageVector = Icons.Rounded.EmojiEvents,
                                        contentDescription = null,
                                        tint = if (userEntry.rank == 1) nova.onGreenSoft else nova.onSkySoft,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Your Rank: #${userEntry.rank} of ${participants.size}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (userEntry.rank == 1) nova.onGreenSoft else nova.onSkySoft
                                    )
                                }
                                Text(
                                    text = "${formatMinutesCompact(userEntry.periodStudiedMinutes)} • ${userEntry.scorePoints} pts",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (userEntry.rank == 1) nova.onGreenSoft else nova.onSkySoft
                                )
                            }
                        }
                    }
                }

                // Period Filter Row
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReadingRoomFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("room_filter_${filter.name}")
                        )
                    }
                }

                if (selectedFilter == ReadingRoomFilter.BY_SUBJECT && availableSubjects.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        availableSubjects.forEach { subj ->
                            FilterChip(
                                selected = activeSubjectFilter.equals(subj, ignoreCase = true),
                                onClick = { selectedSubjectFilter = subj },
                                label = { Text(subj) }
                            )
                        }
                    }
                }

                // Empty State Helper (when user hasn't added any pseudo rivals yet)
                if (activeRivalsCount == 0) {
                    DuoCard(
                        containerColor = MaterialTheme.colorScheme.surface,
                        borderColor = nova.skyAccent
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.GroupAdd, contentDescription = null, tint = nova.skyAccent, modifier = Modifier.size(30.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Build Your Private Study Room", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Add custom AI-simulated study peers with names, goals, and realistic human schedules — or load 3 balanced starters.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onAddStarterRivals,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_starter_rivals_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add 3 Starter Rivals")
                            }
                            Button(
                                onClick = { showAddDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Create Custom")
                            }
                        }
                    }
                }

                // Desks Grid (1 column on phones, 2 columns on tablets)
                if (isWide) {
                    participants.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            pair.forEach { participant ->
                                ReadingRoomDeskCard(
                                    participant = participant,
                                    rivalProfile = rivalsById[participant.id],
                                    animateLamp = animateDeskLamps,
                                    isUserFocusRunning = focusState.isActive && focusState.isRunning,
                                    onStartUserFocus = {
                                        onStartFocus(
                                            defaultSubject?.id ?: "general_focus",
                                            defaultSubject?.name ?: "Focused Study",
                                            firstOpenTopic?.topicTitle ?: "",
                                            firstOpenTopic?.estimatedMinutes?.toInt() ?: 25
                                        )
                                    },
                                    onEditRival = { editingRival = it },
                                    onTogglePauseRival = onTogglePauseRival,
                                    onResetRivalHistory = onResetRivalHistory,
                                    onToggleArchiveRival = { onArchiveRival(it, !it.archived) },
                                    onDeleteRival = { rivalPendingDelete = it },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    participants.forEach { participant ->
                        ReadingRoomDeskCard(
                            participant = participant,
                            rivalProfile = rivalsById[participant.id],
                            animateLamp = animateDeskLamps,
                            isUserFocusRunning = focusState.isActive && focusState.isRunning,
                            onStartUserFocus = {
                                onStartFocus(
                                    defaultSubject?.id ?: "general_focus",
                                    defaultSubject?.name ?: "Focused Study",
                                    firstOpenTopic?.topicTitle ?: "",
                                    firstOpenTopic?.estimatedMinutes?.toInt() ?: 25
                                )
                            },
                            onEditRival = { editingRival = it },
                            onTogglePauseRival = onTogglePauseRival,
                            onResetRivalHistory = onResetRivalHistory,
                            onToggleArchiveRival = { onArchiveRival(it, !it.archived) },
                            onDeleteRival = { rivalPendingDelete = it },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Archived Rivals Drawer
                if (archivedRivals.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showArchived = !showArchived }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Archived Pseudo Rivals (${archivedRivals.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (showArchived) "Hide" else "Show",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = nova.skyAccent
                                )
                            }
                            if (showArchived) {
                                archivedRivals.forEach { arch ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${arch.displayName} (Archived)", style = MaterialTheme.typography.bodyMedium)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(onClick = { onArchiveRival(arch, false) }) { Text("Restore") }
                                            TextButton(onClick = { rivalPendingDelete = arch }) {
                                                Text("Delete", color = nova.coralAccent)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Isolation & Transparency Footnote
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = nova.greenAccent, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Private simulation only: pseudo rivals never affect your official League XP or real human rankings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showAddDialog || editingRival != null) {
        AddEditRivalDialog(
            initial = editingRival,
            userId = data.profile.userId,
            onDismiss = {
                showAddDialog = false
                editingRival = null
            },
            onSave = { saved ->
                onSaveRival(saved)
                showAddDialog = false
                editingRival = null
            },
            onDelete = { toDelete ->
                editingRival = null
                onDeleteRival(toDelete.id)
            }
        )
    }

    rivalPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { rivalPendingDelete = null },
            title = { Text("Delete ${pending.displayName}?") },
            text = { Text("This removes the simulated pseudo rival from your private reading room.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteRival(pending.id)
                        rivalPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { rivalPendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}
