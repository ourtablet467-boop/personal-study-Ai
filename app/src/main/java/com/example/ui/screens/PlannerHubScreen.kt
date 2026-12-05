package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.DayOfWeekKey
import com.example.model.StudySubject
import com.example.model.StudyTopic
import com.example.ui.components.DuoCard
import com.example.ui.components.DuoIconBadge
import com.example.ui.components.DuoStatPill
import com.example.ui.components.NovaReactionState
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.NovaGreen
import com.example.ui.theme.NovaGreenSoft
import com.example.ui.theme.NovaPurple
import com.example.ui.theme.NovaPurpleSoft
import com.example.ui.theme.NovaSky
import com.example.ui.theme.NovaSkySoft
import com.example.viewmodel.StudyDashboardData

private enum class PlannerInputPreviewType {
    TAKE_PHOTO,
    UPLOAD_GALLERY
}

@Composable
fun PlannerHubScreen(
    data: StudyDashboardData,
    novaReactionState: NovaReactionState,
    onNovaTapped: () -> Unit,
    onAddSubject: (String, Int, Double, List<DayOfWeekKey>) -> Unit,
    onDeleteSubject: (StudySubject, List<StudyTopic>) -> Unit,
    onAddTopic: (String, String, String, DayOfWeekKey, Int) -> Unit,
    onToggleTopicCompleted: (StudyTopic) -> Unit,
    onDeleteTopic: (String) -> Unit,
    onLoadSamplePlan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = AppLanguage.fromWire(data.profile.preferredLanguage)
    val strings = NovaStrings.get(lang)
    var activePreviewModal by remember { mutableStateOf<PlannerInputPreviewType?>(null) }
    var showKeepQuickWriteDialog by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("planner_hub_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 780.dp
        Column(
            modifier = Modifier
                .widthIn(max = 1120.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.plannerTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                DuoStatPill(
                    icon = Icons.Rounded.AutoAwesome,
                    value = "3 Input Modes",
                    tint = NovaSky
                )
            }

            // Artwork banner + Three Independent Equal-Prominence Input Methods (PART 2 contract ready)
            DuoCard {
                Image(
                    painter = painterResource(id = R.drawable.img_nova_planner_art_1796463434174),
                    contentDescription = "NOVA Weekly Planner Desk",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Text(
                    text = if (lang == AppLanguage.BN) "সাপ্তাহিক পরিকল্পনা তৈরি করুন" else "Create Your Weekly Plan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                val cards: @Composable () -> Unit = {
                    DuoCard(
                        modifier = Modifier
                            .then(if (isWide) Modifier.weight(1f) else Modifier.fillMaxWidth())
                            .testTag("planner_take_photo_card"),
                        containerColor = NovaSkySoft.copy(alpha = 0.55f),
                        borderColor = NovaSky,
                        contentPadding = 14.dp,
                        onClick = { activePreviewModal = PlannerInputPreviewType.TAKE_PHOTO }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DuoIconBadge(
                                icon = Icons.Rounded.CameraAlt,
                                tint = NovaSky,
                                backgroundColor = MaterialTheme.colorScheme.surface
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.takePhoto,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Diary, notebook & whiteboard (PART 2)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    DuoCard(
                        modifier = Modifier
                            .then(if (isWide) Modifier.weight(1f) else Modifier.fillMaxWidth())
                            .testTag("planner_gallery_upload_card"),
                        containerColor = NovaPurpleSoft.copy(alpha = 0.55f),
                        borderColor = NovaPurple,
                        contentPadding = 14.dp,
                        onClick = { activePreviewModal = PlannerInputPreviewType.UPLOAD_GALLERY }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DuoIconBadge(
                                icon = Icons.Rounded.PhotoLibrary,
                                tint = NovaPurple,
                                backgroundColor = MaterialTheme.colorScheme.surface
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.uploadGallery,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Gallery, screenshots & PDFs (PART 2)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    DuoCard(
                        modifier = Modifier
                            .then(if (isWide) Modifier.weight(1f) else Modifier.fillMaxWidth())
                            .testTag("planner_write_plan_card"),
                        containerColor = NovaGreenSoft.copy(alpha = 0.65f),
                        borderColor = NovaGreen,
                        contentPadding = 14.dp,
                        onClick = { showKeepQuickWriteDialog = true }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DuoIconBadge(
                                icon = Icons.Rounded.EditNote,
                                tint = NovaGreen,
                                backgroundColor = MaterialTheme.colorScheme.surface
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.writePlan,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Fast Google Keep style quick entry",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        cards()
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        cards()
                    }
                }
            }

            // Live Interactive Weekly Plan Builder preserved below
            WeeklyPlanScreen(
                data = data,
                onAddSubject = onAddSubject,
                onDeleteSubject = onDeleteSubject,
                onAddTopic = onAddTopic,
                onToggleTopicCompleted = onToggleTopicCompleted,
                onDeleteTopic = onDeleteTopic,
                onLoadSamplePlan = onLoadSamplePlan,
                novaReactionState = novaReactionState,
                onNovaTapped = onNovaTapped,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(680.dp)
            )
        }
    }

    activePreviewModal?.let { previewType ->
        AlertDialog(
            onDismissRequest = { activePreviewModal = null },
            title = {
                Text(
                    text = if (previewType == PlannerInputPreviewType.TAKE_PHOTO) {
                        "Camera Capture & OCR (PART 2)"
                    } else {
                        "Gallery & File Upload (PART 2)"
                    }
                )
            },
            text = {
                Text(
                    text = if (previewType == PlannerInputPreviewType.TAKE_PHOTO) {
                        "Snap handwritten HSC diaries, notebooks, or whiteboards. Editable OCR extraction & uncertain-text confirmation ship in PART 2."
                    } else {
                        "Select existing screenshots, diary photos, or PDF routines via Android Photo & Document Picker. Unlocks in PART 2."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = { activePreviewModal = null }) { Text("Got it") }
            }
        )
    }

    if (showKeepQuickWriteDialog) {
        QuickKeepPlanDialog(
            subjects = data.subjects,
            defaultDay = data.todayDayKey,
            onDismiss = { showKeepQuickWriteDialog = false },
            onSaveLines = { lines ->
                val defaultSub = data.subjects.firstOrNull()
                if (defaultSub != null) {
                    lines.forEach { title ->
                        onAddTopic(defaultSub.id, "Quick Note", title, data.todayDayKey, 30)
                    }
                } else {
                    lines.firstOrNull()?.let { firstSubject ->
                        onAddSubject(firstSubject.take(40), 0, 4.0, listOf(data.todayDayKey))
                    }
                }
                showKeepQuickWriteDialog = false
            }
        )
    }
}

@Composable
private fun QuickKeepPlanDialog(
    subjects: List<StudySubject>,
    defaultDay: DayOfWeekKey,
    onDismiss: () -> Unit,
    onSaveLines: (List<String>) -> Unit
) {
    var noteText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EditNote, contentDescription = null, tint = NovaGreen, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Quick Keep Plan (${defaultDay.shortLabel})")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (subjects.isNotEmpty()) {
                        "Write one study item per line — added straight to ${subjects.first().name} today."
                    } else {
                        "Write your first subject name below to add it right away (multi-line Keep parser expands in PART 2)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { if (it.length <= 400) noteText = it },
                    placeholder = { Text("Vector Dot Product\nOrganic Alkene Reactions") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_keep_plan_input")
                )
            }
        },
        confirmButton = {
            val parsed = noteText.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(8)
            Button(
                onClick = { onSaveLines(parsed) },
                enabled = parsed.isNotEmpty()
            ) {
                Text("Add to Plan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
