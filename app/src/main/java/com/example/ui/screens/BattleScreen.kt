package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.AppLanguage
import com.example.model.PseudoRivalProfile
import com.example.model.PseudoRivalStatus
import com.example.model.ReadingRoomFilter
import com.example.model.StudyChallengeItem
import com.example.rivals.PseudoRivalSimulationEngine
import com.example.ui.components.DuoCard
import com.example.ui.components.DuoStatPill
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaCharacter
import com.example.ui.components.ReadingRoomDeskCard
import com.example.ui.components.formatMinutesCompact
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.NovaFocusAmber
import com.example.ui.theme.NovaTimerRowStyle
import com.example.ui.theme.novaColors
import com.example.viewmodel.FocusSessionState
import com.example.viewmodel.StudyDashboardData
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BattleScreen(
    data: StudyDashboardData,
    onOpenFocusHub: () -> Unit,
    onNovaTapped: () -> Unit,
    modifier: Modifier = Modifier,
    pseudoRivals: List<PseudoRivalProfile> = emptyList(),
    focusState: FocusSessionState = FocusSessionState(),
    challenges: List<StudyChallengeItem> = emptyList(),
    onStartFocus: (subjectId: String, subjectName: String, topicTitle: String, durationMinutes: Int) -> Unit = { _, _, _, _ ->
        onOpenFocusHub()
    },
    onSaveRival: (PseudoRivalProfile) -> Unit = {},
    onTogglePauseRival: (PseudoRivalProfile) -> Unit = {},
    onResetRivalHistory: (PseudoRivalProfile) -> Unit = {},
    onArchiveRival: (PseudoRivalProfile, Boolean) -> Unit = { _, _ -> },
    onDeleteRival: (String) -> Unit = {},
    onAddStarterRivals: () -> Unit = {},
    onToggleJoinChallenge: (StudyChallengeItem) -> Unit = {},
    onAddCustomChallenge: (title: String, category: String, targetValue: Int) -> Unit = { _, _, _ -> }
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

    // Live 1s heartbeat while Battle screen is visible so timers tick authentically
    var roomTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(isRoomResumed) {
        while (isRoomResumed) {
            delay(1_000L)
            roomTick++
        }
    }

    var battleSubTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Room, 1 = Rankings, 2 = Challenges
    var selectedFilter by rememberSaveable { mutableStateOf(ReadingRoomFilter.TODAY) }
    var selectedSubjectFilter by rememberSaveable { mutableStateOf("") }
    var camRankOnly by rememberSaveable { mutableStateOf(false) }
    var showFairPlayBanner by rememberSaveable { mutableStateOf(true) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var editingRival by remember { mutableStateOf<PseudoRivalProfile?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showAddChallengeDialog by remember { mutableStateOf(false) }
    var rivalPendingDelete by remember { mutableStateOf<PseudoRivalProfile?>(null) }

    val availableSubjects = remember(data.subjects, pseudoRivals) {
        (data.subjects.map { it.name } + pseudoRivals.flatMap { it.subjectList() })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }
    val activeSubjectFilter = selectedSubjectFilter.ifBlank { availableSubjects.firstOrNull().orEmpty() }

    val activeFocusMinutes = (focusState.elapsedSeconds / 60L).toInt()
    val participants = remember(data, pseudoRivals, selectedFilter, activeSubjectFilter, focusState, roomTick) {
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
                            text = if (lang == AppLanguage.BN) "স্টাডি রিডিং রুম ও র‍্যাংক" else strings.battleTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${participants.count { it.status == PseudoRivalStatus.STUDYING }} studying live • $activeRivalsCount AI Sim peers",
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

                // Segmented Battle Modes: Room | Rankings | Challenges
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Room", "Rankings", "Challenges").forEachIndexed { idx, label ->
                        FilterChip(
                            selected = battleSubTab == idx,
                            onClick = { battleSubTab = idx },
                            label = { Text(label) },
                            modifier = Modifier.testTag("battle_subtab_$idx")
                        )
                    }
                }

                if (battleSubTab == 0) {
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
                                size = 76.dp,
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
                                    Surface(shape = RoundedCornerShape(8.dp), color = nova.purpleSoft) {
                                        Text(
                                            text = "LIVE STUDY ROOM • AI SIM",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = nova.onPurpleSoft,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    DuoStatPill(
                                        icon = Icons.Rounded.Lightbulb,
                                        value = "${participants.count { it.status == PseudoRivalStatus.STUDYING }} lit",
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

                    // Desks Grid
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
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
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
                } else if (battleSubTab == 1) {
                    // YPT-Inspired Total Rankings (Day / Week / Month, Top 3 Medals, Cam rank, Fair-play notice)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("battle_rankings_view"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    ReadingRoomFilter.TODAY to "Day",
                                    ReadingRoomFilter.THIS_WEEK to "Week",
                                    ReadingRoomFilter.OVERALL to "Month"
                                ).forEach { (flt, lbl) ->
                                    FilterChip(
                                        selected = selectedFilter == flt,
                                        onClick = { selectedFilter = flt },
                                        label = { Text(lbl) }
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { camRankOnly = !camRankOnly }
                            ) {
                                Checkbox(checked = camRankOnly, onCheckedChange = { camRankOnly = it })
                                Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(16.dp), tint = NovaFocusAmber)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Cam rank", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        // Top 3 Medals Strip
                        val top3 = participants.take(3)
                        if (top3.isNotEmpty()) {
                            DuoCard(borderColor = MaterialTheme.colorScheme.outlineVariant) {
                                Text("Top 3", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    top3.forEachIndexed { idx, p ->
                                        val medalColor = when (idx) {
                                            0 -> Color(0xFFFACC15) // Gold
                                            1 -> Color(0xFFD1D5DB) // Silver
                                            else -> Color(0xFFD97706) // Bronze
                                        }
                                        val secs = p.periodStudiedMinutes.toLong() * 60L +
                                            if (p.status == PseudoRivalStatus.STUDYING) (roomTick % 60).toLong() else 0L
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = medalColor,
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "${idx + 1}",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color(0xFF111318)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = p.displayName,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = formatHms(secs),
                                                style = NovaTimerRowStyle.copy(color = NovaFocusAmber, fontSize = MaterialTheme.typography.labelMedium.fontSize)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Rank bars
                        val maxPeriodMin = (participants.maxOfOrNull { it.periodStudiedMinutes } ?: 60).coerceAtLeast(1)
                        val rankList = if (camRankOnly) {
                            participants.filter { it.isCurrentUser || it.status == PseudoRivalStatus.STUDYING }
                        } else participants

                        rankList.forEach { p ->
                            val secs = p.periodStudiedMinutes.toLong() * 60L +
                                if (p.status == PseudoRivalStatus.STUDYING) (roomTick % 60).toLong() else 0L
                            val ratio = (p.periodStudiedMinutes.toFloat() / maxPeriodMin.toFloat()).coerceIn(0.05f, 1f)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, if (p.isCurrentUser) NovaFocusAmber else MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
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
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = CircleShape,
                                                color = Color.Transparent,
                                                border = BorderStroke(1.5.dp, if (p.rank <= 3) NovaFocusAmber else MaterialTheme.colorScheme.outline),
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text("${p.rank}", style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                            Column {
                                                Text(
                                                    text = p.goalNote.ifBlank { if (p.isCurrentUser) "You" else "AI Sim Peer" },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NovaFocusAmber
                                                )
                                                Text(p.displayName, style = MaterialTheme.typography.titleSmall)
                                            }
                                        }
                                        Text(
                                            text = formatHms(secs),
                                            style = NovaTimerRowStyle.copy(color = MaterialTheme.colorScheme.onSurface)
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        color = NovaFocusAmber,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                    )
                                }
                            }
                        }

                        if (showFairPlayBanner) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "* Study times that exceed 9 hours in a single session or total more than 20 hours in a day won't be included in the ranking.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { showFairPlayBanner = false }) { Text("OK") }
                                }
                            }
                        }
                    }
                } else {
                    // Challenges Section (Official + Personal Study Challenges)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("battle_challenges_view"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Official & Personal Challenges", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Button(onClick = { showAddChallengeDialog = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("New")
                            }
                        }
                        val displayChallenges = remember(challenges) {
                            if (challenges.isNotEmpty()) challenges else defaultStudyChallenges()
                        }
                        displayChallenges.forEach { ch ->
                            val ratio = if (ch.targetValue > 0) (ch.currentProgress.toFloat() / ch.targetValue.toFloat()).coerceIn(0f, 1f) else 0f
                            DuoCard(borderColor = if (ch.joined) NovaFocusAmber else MaterialTheme.colorScheme.outlineVariant) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ch.title, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = "${ch.category} • ${ch.description}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (ch.joined) {
                                            OutlinedButton(onClick = { onToggleJoinChallenge(ch) }) {
                                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp), tint = NovaFocusAmber)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Joined")
                                            }
                                        } else {
                                            Button(onClick = { onToggleJoinChallenge(ch) }) { Text("Join") }
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        color = NovaFocusAmber,
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                    )
                                }
                            }
                        }
                    }
                }

                // Archived Rivals Drawer
                if (archivedRivals.isNotEmpty() && battleSubTab == 0) {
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
                                Text("Archived Pseudo Rivals (${archivedRivals.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(if (showArchived) "Hide" else "Show", style = MaterialTheme.typography.labelLarge, color = nova.skyAccent)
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
                                            TextButton(onClick = { rivalPendingDelete = arch }) { Text("Delete", color = nova.coralAccent) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = nova.greenAccent, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Private simulation only: AI Sim rivals are clearly labeled and separate from verified statistics.",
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

    if (showAddChallengeDialog) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("STUDY_PLAN") }
        var target by remember { mutableStateOf("7") }
        AlertDialog(
            onDismissRequest = { showAddChallengeDialog = false },
            title = { Text("Create Study Challenge") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Challenge Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = target, onValueChange = { if (it.all { c -> c.isDigit() }) target = it }, label = { Text("Target (days)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("WAKE_UP", "SIT_DOWN", "CAM_STUDY", "STUDY_PLAN").forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onAddCustomChallenge(title.trim(), category, target.toIntOrNull()?.coerceIn(1, 365) ?: 7)
                            showAddChallengeDialog = false
                        }
                    },
                    enabled = title.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAddChallengeDialog = false }) { Text("Cancel") } }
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

private fun defaultStudyChallenges(): List<StudyChallengeItem> = listOf(
    StudyChallengeItem(id = "ch_wake", title = "5:30 AM Dawn Light Wake-Up", category = "WAKE_UP", description = "Complete 25m morning light routine on 7 consecutive days", targetValue = 7),
    StudyChallengeItem(id = "ch_sit", title = "7-Day Sit-Down Streak", category = "SIT_DOWN", description = "Log at least 120m verified focus daily", targetValue = 7),
    StudyChallengeItem(id = "ch_cam", title = "Cam Study Deep Focus", category = "CAM_STUDY", description = "Complete 5 camera-preview focus blocks", targetValue = 5),
    StudyChallengeItem(id = "ch_plan", title = "HSC Weekly Plan Finisher", category = "STUDY_PLAN", description = "Close 10 scheduled syllabus topics", targetValue = 10)
)
