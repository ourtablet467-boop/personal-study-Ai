package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.model.AppLanguage
import com.example.model.DayOfWeekKey
import com.example.model.StudySubject
import com.example.model.StudyTopic
import com.example.planner.ParsedPlanBatch
import com.example.planner.ParsedSubjectDraft
import com.example.planner.ParsedSubjectSpec
import com.example.planner.ParsedTopicDraft
import com.example.planner.ParsedTopicSpec
import com.example.planner.WeeklyPlanDraftParser
import com.example.planner.WeeklyPlanDraftStore
import com.example.planner.WeeklyPlanParserConfig
import com.example.ui.theme.novaColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WritePasteWeeklyPlanDialog(
    userId: String,
    subjects: List<StudySubject>,
    existingTopics: List<StudyTopic>,
    defaultDay: DayOfWeekKey,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSaveBatch: (List<ParsedSubjectSpec>, List<ParsedTopicSpec>) -> Unit,
    onSavePartialKeepOpen: ((List<ParsedSubjectSpec>, List<ParsedTopicSpec>) -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val draftStore = remember(context) { WeeklyPlanDraftStore(context.applicationContext) }
    val nova = MaterialTheme.novaColors

    var activeStep by remember { mutableIntStateOf(0) } // 0 = Write/Paste, 1 = Preview & Edit
    var noteValue by remember { mutableStateOf(TextFieldValue("")) }
    var selectedDefaultDay by remember { mutableStateOf(defaultDay) }
    var defaultSubject by remember { mutableStateOf<StudySubject?>(null) }
    var subjectMenuExpanded by remember { mutableStateOf(false) }
    var draftStatusText by remember { mutableStateOf("") }
    var hasLoadedDraft by remember { mutableStateOf(false) }
    var queuedParts by remember { mutableStateOf<List<String>>(emptyList()) }

    val undoStack = remember { mutableStateListOf<TextFieldValue>() }
    var previewBatch by remember { mutableStateOf<ParsedPlanBatch?>(null) }

    fun pushUndoAndUpdate(next: TextFieldValue) {
        val normalized = WeeklyPlanDraftParser.normalizePastedText(next.text)
        val clampedSelection = TextRange(
            start = next.selection.start.coerceIn(0, normalized.length),
            end = next.selection.end.coerceIn(0, normalized.length)
        )
        if (noteValue.text != normalized) {
            if (undoStack.size >= 25) undoStack.removeAt(0)
            undoStack.add(noteValue)
        }
        noteValue = TextFieldValue(text = normalized, selection = clampedSelection)
    }

    LaunchedEffect(userId) {
        val saved = draftStore.loadDraft(userId)
        queuedParts = saved.queuedParts
        if (saved.text.isNotBlank() && noteValue.text.isBlank()) {
            noteValue = TextFieldValue(
                text = saved.text,
                selection = TextRange(saved.text.length)
            )
            if (saved.dayWire.isNotBlank()) {
                selectedDefaultDay = DayOfWeekKey.fromWire(saved.dayWire)
            }
            draftStatusText = if (language == AppLanguage.BN) {
                "আগের খসড়া পুনরুদ্ধার করা হয়েছে"
            } else {
                "Restored saved draft"
            }
        } else if (saved.queuedParts.isNotEmpty() && noteValue.text.isBlank()) {
            val next = draftStore.popNextQueuedPart(userId)
            val remaining = draftStore.loadQueuedParts(userId)
            queuedParts = remaining
            if (!next.isNullOrBlank()) {
                noteValue = TextFieldValue(text = next, selection = TextRange(next.length))
                draftStatusText = if (language == AppLanguage.BN) {
                    "পরবর্তী অংশ লোড করা হয়েছে (${remaining.size} বাকি)"
                } else {
                    "Loaded queued part (${remaining.size} remaining)"
                }
            }
        }
        hasLoadedDraft = true
    }

    LaunchedEffect(noteValue.text, selectedDefaultDay, hasLoadedDraft) {
        if (!hasLoadedDraft) return@LaunchedEffect
        delay(350L)
        if (noteValue.text.isBlank()) {
            draftStore.clearDraft(userId)
            draftStatusText = ""
        } else {
            draftStore.saveDraft(userId, noteValue.text, selectedDefaultDay.name)
            draftStatusText = if (language == AppLanguage.BN) "খসড়া স্বয়ংক্রিয়ভাবে সংরক্ষিত" else "Draft auto-saved"
        }
    }

    val isOversized = noteValue.text.length > WeeklyPlanParserConfig.MAX_DRAFT_CHARS
    val liveParsed = remember(noteValue.text, selectedDefaultDay, defaultSubject, subjects, existingTopics) {
        WeeklyPlanDraftParser.parse(
            rawText = noteValue.text,
            existingSubjects = subjects,
            existingTopics = existingTopics,
            defaultDay = selectedDefaultDay,
            defaultSubject = defaultSubject
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .widthIn(max = 760.dp)
            .testTag("write_paste_plan_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (language == AppLanguage.BN) {
                            "সাপ্তাহিক পরিকল্পনা লিখুন বা পেস্ট করুন"
                        } else {
                            "Write or Paste Weekly Plan"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (draftStatusText.isNotBlank()) {
                    Text(
                        text = draftStatusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TabRow(selectedTabIndex = activeStep) {
                    Tab(
                        selected = activeStep == 0,
                        onClick = { activeStep = 0 },
                        text = {
                            Text(if (language == AppLanguage.BN) "১. লিখুন / পেস্ট" else "1. Write / Paste")
                        }
                    )
                    Tab(
                        selected = activeStep == 1,
                        onClick = {
                            previewBatch = liveParsed
                            activeStep = 1
                        },
                        enabled = noteValue.text.isNotBlank(),
                        text = {
                            val count = (previewBatch ?: liveParsed).activeTopicCount
                            Text(
                                if (language == AppLanguage.BN) {
                                    "২. প্রিভিউ ও সম্পাদনা ($count)"
                                } else {
                                    "2. Preview & Edit ($count)"
                                }
                            )
                        },
                        modifier = Modifier.testTag("plan_preview_tab")
                    )
                }

                if (activeStep == 0) {
                    Text(
                        text = if (language == AppLanguage.BN) {
                            "এক বা একাধিক লাইন সরাসরি লিখুন বা পেস্ট করুন (সর্বোচ্চ ২০,০০০ অক্ষর)। যেমন 'Physics: Vector 45m (Sat)' অথবা বুলেট তালিকা।"
                        } else {
                            "Type or paste multi-line study plans from Keep, Notes, WhatsApp, or Docs (up to 20,000 chars). Headings like 'Physics:' auto-group topics below them."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Action toolbar: Paste, Undo, Select All, Clear + counter
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val rawClip = clipboard.getText()?.text.orEmpty()
                                val cleanClip = WeeklyPlanDraftParser.normalizePastedText(rawClip)
                                if (cleanClip.isNotBlank()) {
                                    val sel = noteValue.selection
                                    val start = minOf(sel.start, sel.end).coerceIn(0, noteValue.text.length)
                                    val end = maxOf(sel.start, sel.end).coerceIn(0, noteValue.text.length)
                                    val prefix = noteValue.text.substring(0, start)
                                    val suffix = noteValue.text.substring(end)
                                    val separator = if (prefix.isNotEmpty() && !prefix.endsWith("\n") && start == end) "\n" else ""
                                    val combined = prefix + separator + cleanClip + suffix
                                    val cursorPos = prefix.length + separator.length + cleanClip.length
                                    pushUndoAndUpdate(TextFieldValue(combined, TextRange(cursorPos)))
                                }
                            },
                            modifier = Modifier.testTag("paste_plan_clipboard_button")
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (language == AppLanguage.BN) "পেস্ট" else "Paste")
                        }

                        OutlinedButton(
                            onClick = {
                                if (undoStack.isNotEmpty()) {
                                    noteValue = undoStack.removeAt(undoStack.lastIndex)
                                }
                            },
                            enabled = undoStack.isNotEmpty(),
                            modifier = Modifier.testTag("undo_plan_draft_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (language == AppLanguage.BN) "পূর্বাবস্থা" else "Undo")
                        }

                        OutlinedButton(
                            onClick = {
                                noteValue = noteValue.copy(selection = TextRange(0, noteValue.text.length))
                            },
                            enabled = noteValue.text.isNotEmpty(),
                            modifier = Modifier.testTag("select_all_plan_button")
                        ) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (language == AppLanguage.BN) "সব নির্বাচন" else "Select All")
                        }

                        OutlinedButton(
                            onClick = {
                                pushUndoAndUpdate(TextFieldValue(""))
                                previewBatch = null
                            },
                            enabled = noteValue.text.isNotEmpty(),
                            modifier = Modifier.testTag("clear_plan_draft_button")
                        ) {
                            Icon(Icons.Rounded.ClearAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (language == AppLanguage.BN) "মুছুন" else "Clear")
                        }
                    }

                    OutlinedTextField(
                        value = noteValue,
                        onValueChange = { incoming ->
                            pushUndoAndUpdate(incoming)
                        },
                        placeholder = {
                            Text(
                                "Physics 1st Paper:\n- Vector Dot & Cross Product 45m (Sat)\n- Projectile Motion Problem Set 1h\nChemistry:\n- Organic Alkene Reactions 30m"
                            )
                        },
                        singleLine = false,
                        minLines = 4,
                        maxLines = 8,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Default
                        ),
                        supportingText = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${liveParsed.activeTopicCount} topics • ${liveParsed.activeNewSubjectCount} new subjects detected",
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${noteValue.text.length} / ${WeeklyPlanParserConfig.MAX_DRAFT_CHARS}",
                                    color = if (isOversized) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isOversized) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_keep_plan_input")
                    )

                    if (isOversized) {
                        val safeChunks = remember(noteValue.text) {
                            WeeklyPlanDraftParser.splitDraftIntoSafeChunks(noteValue.text)
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("oversized_plan_warning_banner"),
                            shape = RoundedCornerShape(14.dp),
                            color = nova.goldSoft,
                            border = BorderStroke(1.5.dp, nova.goldAccent)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = nova.onGoldSoft)
                                    Text(
                                        text = if (language == AppLanguage.BN) {
                                            "বড় নোট (${noteValue.text.length} অক্ষর): কোনো লেখা কাটা হয়নি। ${safeChunks.size}টি নিরাপদ অংশে ভাগ করে সেভ করুন।"
                                        } else {
                                            "Large paste kept intact (${noteValue.text.length} chars, recommended max ${WeeklyPlanParserConfig.MAX_DRAFT_CHARS}). Split cleanly into ${safeChunks.size} safe drafts without losing any topic:"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = nova.onGoldSoft
                                    )
                                }
                                Button(
                                    onClick = {
                                        if (safeChunks.size > 1) {
                                            val first = safeChunks.first()
                                            val rest = safeChunks.drop(1)
                                            pushUndoAndUpdate(TextFieldValue(first, TextRange(first.length)))
                                            queuedParts = rest
                                            scope.launch {
                                                draftStore.saveQueuedParts(userId, rest)
                                            }
                                            draftStatusText = "Split into ${safeChunks.size} parts (${rest.size} queued)"
                                        }
                                    },
                                    modifier = Modifier.testTag("split_oversized_plan_button")
                                ) {
                                    Text(if (language == AppLanguage.BN) "নিরাপদ অংশে ভাগ করুন" else "Split into ${safeChunks.size} Safe Drafts")
                                }
                            }
                        }
                    }

                    if (queuedParts.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("queued_plan_parts_banner"),
                            shape = RoundedCornerShape(14.dp),
                            color = nova.skySoft,
                            border = BorderStroke(1.dp, nova.skyAccent)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${queuedParts.size} split part(s) queued safely",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = nova.onSkySoft,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                val next = draftStore.popNextQueuedPart(userId)
                                                val remaining = draftStore.loadQueuedParts(userId)
                                                queuedParts = remaining
                                                if (!next.isNullOrBlank()) {
                                                    pushUndoAndUpdate(TextFieldValue(next, TextRange(next.length)))
                                                    previewBatch = null
                                                    draftStatusText = "Loaded queued part (${remaining.size} left)"
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("load_next_queued_plan_button")
                                    ) {
                                        Text("Load Next", color = nova.onSkySoft, fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(
                                        onClick = {
                                            queuedParts = emptyList()
                                            scope.launch { draftStore.clearQueue(userId) }
                                        },
                                        modifier = Modifier.testTag("discard_queued_plan_button")
                                    ) {
                                        Text("Clear Queue", color = nova.onSkySoft)
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Fallback subject",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { subjectMenuExpanded = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(defaultSubject?.name ?: "Auto-detect / General Study")
                            }
                            DropdownMenu(
                                expanded = subjectMenuExpanded,
                                onDismissRequest = { subjectMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Auto-detect / General Study") },
                                    onClick = {
                                        defaultSubject = null
                                        subjectMenuExpanded = false
                                    }
                                )
                                subjects.forEach { sub ->
                                    DropdownMenuItem(
                                        text = { Text(sub.name) },
                                        onClick = {
                                            defaultSubject = sub
                                            subjectMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "Default day when lines omit a weekday",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DayOfWeekKey.entries.forEach { day ->
                            FilterChip(
                                selected = selectedDefaultDay == day,
                                onClick = { selectedDefaultDay = day },
                                label = { Text(day.shortLabel) }
                            )
                        }
                    }
                } else {
                    val currentBatch = previewBatch ?: liveParsed
                    val updateBatch: (ParsedPlanBatch) -> Unit = { previewBatch = it }

                    if (currentBatch.uncertainCount > 0 || currentBatch.duplicateCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = buildString {
                                        if (currentBatch.uncertainCount > 0) {
                                            append("${currentBatch.uncertainCount} item(s) flagged for review. ")
                                        }
                                        if (currentBatch.duplicateCount > 0) {
                                            append("${currentBatch.duplicateCount} duplicate(s) unchecked by default.")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    if (currentBatch.subjects.isNotEmpty()) {
                        Text(
                            text = "Detected Subjects (${currentBatch.subjects.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            currentBatch.subjects.forEach { subDraft ->
                                FilterChip(
                                    selected = subDraft.included,
                                    onClick = {
                                        if (!subDraft.alreadyExists) {
                                            updateBatch(
                                                currentBatch.copy(
                                                    subjects = currentBatch.subjects.map {
                                                        if (it.key == subDraft.key) it.copy(included = !it.included) else it
                                                    }
                                                )
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            if (subDraft.alreadyExists) "${subDraft.name} (Existing)" else "+ ${subDraft.name}"
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Text(
                        text = "Parsed Topics (${currentBatch.topics.size}) — edit any title before saving",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )

                    if (currentBatch.topics.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "No topics parsed yet. Go back to Step 1 and paste or type at least one study topic.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        currentBatch.topics.forEachIndexed { index, topicDraft ->
                            ParsedTopicEditCard(
                                draft = topicDraft,
                                onUpdate = { updated ->
                                    updateBatch(
                                        currentBatch.copy(
                                            topics = currentBatch.topics.mapIndexed { i, item ->
                                                if (i == index) updated else item
                                            }
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (activeStep == 0) {
                Button(
                    onClick = {
                        previewBatch = liveParsed
                        activeStep = 1
                    },
                    enabled = noteValue.text.isNotBlank(),
                    modifier = Modifier.testTag("parse_plan_preview_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (language == AppLanguage.BN) "প্রিভিউ ও নিশ্চিত করুন" else "Preview & Parse")
                }
            } else {
                val activeBatch = previewBatch ?: liveParsed
                val selectedTopics = activeBatch.topics.filter { it.included && it.topicTitle.isNotBlank() }
                val usedSubjectNames = selectedTopics.map { it.subjectName.trim().lowercase() }.toSet()
                val newSubjectsToSave = activeBatch.subjects
                    .filter {
                        it.included && !it.alreadyExists &&
                            (usedSubjectNames.isEmpty() || it.name.trim().lowercase() in usedSubjectNames)
                    }
                    .map { subDraft ->
                        val daysForSub = selectedTopics
                            .filter { it.subjectName.equals(subDraft.name, ignoreCase = true) }
                            .map { it.dayOfWeek }
                            .distinct()
                            .ifEmpty { listOf(selectedDefaultDay) }
                        val minsForSub = selectedTopics
                            .filter { it.subjectName.equals(subDraft.name, ignoreCase = true) }
                            .sumOf { it.estimatedMinutes }
                            .coerceAtLeast(60)
                        ParsedSubjectSpec(
                            name = subDraft.name,
                            colorIndex = subDraft.colorIndex,
                            weeklyTargetHours = (minsForSub / 60.0).coerceIn(1.0, 25.0),
                            plannedDays = daysForSub
                        )
                    }
                val topicSpecs = selectedTopics.map { item ->
                    ParsedTopicSpec(
                        subjectName = item.subjectName,
                        existingSubjectId = item.existingSubjectId,
                        chapterTitle = item.chapterTitle,
                        topicTitle = item.topicTitle,
                        dayOfWeek = item.dayOfWeek,
                        estimatedMinutes = item.estimatedMinutes
                    )
                }

                Button(
                    onClick = {
                        if (queuedParts.isNotEmpty() && onSavePartialKeepOpen != null) {
                            onSavePartialKeepOpen(newSubjectsToSave, topicSpecs)
                            scope.launch {
                                val next = draftStore.popNextQueuedPart(userId)
                                val remaining = draftStore.loadQueuedParts(userId)
                                queuedParts = remaining
                                if (!next.isNullOrBlank()) {
                                    undoStack.clear()
                                    noteValue = TextFieldValue(next, TextRange(next.length))
                                    draftStore.saveDraft(userId, next, selectedDefaultDay.name)
                                    previewBatch = null
                                    activeStep = 0
                                    draftStatusText = "Saved batch! Loaded next part (${remaining.size} queued)"
                                } else {
                                    draftStore.clearDraft(userId)
                                }
                            }
                        } else {
                            scope.launch {
                                if (queuedParts.isNotEmpty()) {
                                    val next = draftStore.popNextQueuedPart(userId)
                                    if (!next.isNullOrBlank()) {
                                        draftStore.saveDraft(userId, next, selectedDefaultDay.name)
                                    } else {
                                        draftStore.clearDraft(userId)
                                    }
                                } else {
                                    draftStore.clearDraft(userId)
                                }
                            }
                            onSaveBatch(newSubjectsToSave, topicSpecs)
                        }
                    },
                    enabled = newSubjectsToSave.isNotEmpty() || topicSpecs.isNotEmpty(),
                    modifier = Modifier.testTag("confirm_save_parsed_plan_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (queuedParts.isNotEmpty() && onSavePartialKeepOpen != null) {
                            "Save ${topicSpecs.size} & Next Part"
                        } else {
                            "Save ${topicSpecs.size} Topics"
                        }
                    )
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (activeStep == 1) {
                    TextButton(onClick = { activeStep = 0 }) {
                        Text("Back to Edit")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(if (language == AppLanguage.BN) "বাতিল" else "Cancel")
                }
            }
        }
    )
}

@Composable
private fun ParsedTopicEditCard(
    draft: ParsedTopicDraft,
    onUpdate: (ParsedTopicDraft) -> Unit
) {
    val borderColor = when {
        draft.isUncertain -> MaterialTheme.colorScheme.tertiary
        draft.isDuplicate -> MaterialTheme.colorScheme.outline
        draft.included -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (draft.included) {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        },
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = draft.included,
                    onCheckedChange = { onUpdate(draft.copy(included = it)) }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildString {
                            append(draft.subjectName)
                            if (draft.chapterTitle.isNotBlank()) append(" • ${draft.chapterTitle}")
                            append(" • ${draft.dayOfWeek.shortLabel} • ${draft.estimatedMinutes}m")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (draft.isUncertain) {
                        Text(
                            text = "Needs check: ${draft.uncertaintyReason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (draft.isDuplicate) {
                        Text(
                            text = "Matches existing planned topic",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(
                    onClick = {
                        val nextDayIdx = (draft.dayOfWeek.ordinal + 1) % DayOfWeekKey.entries.size
                        onUpdate(draft.copy(dayOfWeek = DayOfWeekKey.entries[nextDayIdx]))
                    }
                ) {
                    Text(draft.dayOfWeek.shortLabel)
                }
                TextButton(
                    onClick = {
                        val nextMins = when (draft.estimatedMinutes) {
                            15 -> 30
                            30 -> 45
                            45 -> 60
                            60 -> 90
                            else -> 15
                        }
                        onUpdate(draft.copy(estimatedMinutes = nextMins))
                    }
                ) {
                    Text("${draft.estimatedMinutes}m")
                }
            }
            OutlinedTextField(
                value = draft.topicTitle,
                onValueChange = { updated ->
                    onUpdate(
                        draft.copy(
                            topicTitle = updated.take(500),
                            isUncertain = updated.trim().length <= 2
                        )
                    )
                },
                label = { Text("Topic") },
                supportingText = if (draft.topicTitle.length >= 380) {
                    { Text("${draft.topicTitle.length} / 500 chars") }
                } else null,
                singleLine = false,
                minLines = 1,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
