package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.model.DevicePlatform
import com.example.model.FocusOutcome
import com.example.model.FocusSessionLease
import com.example.shield.FocusShieldStatusMode
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import com.example.ui.components.DuoCard
import com.example.ui.components.DuoProgressBar
import com.example.ui.components.DuoStatPill
import com.example.ui.components.DuoTactileButton
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaCharacter
import com.example.ui.components.NovaReactionState
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.novaColors
import com.example.viewmodel.PlatformStatusSnapshot
import com.example.viewmodel.StudyDashboardData

private val DURATION_PRESETS = listOf(15, 25, 45, 60, 90)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusHubScreen(
    data: StudyDashboardData,
    platformStatus: PlatformStatusSnapshot,
    novaReactionState: NovaReactionState,
    onNovaTapped: () -> Unit,
    onStartFocus: (subjectId: String, subjectName: String, topicTitle: String, durationMinutes: Int) -> Unit,
    onLogManualSession: (String, String, String, Int, Int, FocusOutcome, String) -> Unit,
    modifier: Modifier = Modifier,
    activeFocusLease: FocusSessionLease? = null,
    localDeviceId: String = "android_device",
    onTransferLeaseHere: (FocusSessionLease) -> Unit = {}
) {
    var showFullProgress by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = showFullProgress) {
        showFullProgress = false
    }

    if (showFullProgress) {
        Column(modifier = modifier.fillMaxSize()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showFullProgress = false },
                        modifier = Modifier.testTag("focus_progress_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Focus Studio")
                    }
                    Text(
                        text = "30-Day Progress & Logs",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            ProgressScreen(
                data = data,
                platformStatus = platformStatus,
                onLogManualSession = onLogManualSession,
                novaReactionState = novaReactionState,
                onNovaTapped = onNovaTapped,
                modifier = Modifier.weight(1f)
            )
        }
        return
    }

    val lang = AppLanguage.fromWire(data.profile.preferredLanguage)
    val strings = NovaStrings.get(lang)
    var selectedSubjectId by remember(data.subjects) {
        mutableStateOf(data.todaySubjects.firstOrNull()?.id ?: data.subjects.firstOrNull()?.id ?: "general_focus")
    }
    var selectedDurationMin by rememberSaveable { mutableIntStateOf(25) }

    val selectedSubject = data.subjects.firstOrNull { it.id == selectedSubjectId }
    val selectedSubjectName = selectedSubject?.name ?: "Focused Study"
    val nextOpenTopic = data.todayTopics.firstOrNull { !it.completed && it.subjectId == selectedSubjectId }
        ?: data.todayTopics.firstOrNull { !it.completed }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("focus_hub_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 880.dp)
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
                Text(
                    text = strings.focusHubTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                OutlinedButton(
                    onClick = { showFullProgress = true },
                    modifier = Modifier.testTag("focus_open_analytics_button")
                ) {
                    Icon(Icons.Rounded.Insights, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Analytics & Logs")
                }
            }

            val nova = MaterialTheme.novaColors
            DuoCard(borderColor = nova.skyAccent) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_nova_focus_desk_1796463437509),
                        contentDescription = "Focus Study Desk",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(155.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NovaCharacter(
                        state = NovaAnimState.STUDYING,
                        size = 76.dp,
                        reducedMotion = data.profile.reducedMotionEnabled,
                        companionName = data.profile.companionName,
                        onTap = onNovaTapped
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${data.todayStudiedMinutes} / ${data.todayTargetMinutes} min today",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        DuoProgressBar(
                            progress = (data.todayStudiedMinutes.toFloat() / data.todayTargetMinutes.toFloat()).coerceIn(0f, 1f),
                            height = 14.dp
                        )
                    }
                }
            }

            val remoteLease = activeFocusLease?.takeIf {
                it.isHeldByOtherDevice(localDeviceId)
            }
            if (remoteLease != null) {
                DuoCard(
                    containerColor = nova.purpleSoft,
                    borderColor = nova.purpleAccent,
                    contentPadding = 14.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Active on ${remoteLease.ownerDeviceName.ifBlank { DevicePlatform.fromWire(remoteLease.ownerPlatform).displayName }}",
                                style = MaterialTheme.typography.titleSmall,
                                color = nova.onPurpleSoft,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${remoteLease.subjectName} • ${remoteLease.computeLiveElapsedSeconds() / 60L}m elapsed",
                                style = MaterialTheme.typography.bodySmall,
                                color = nova.onPurpleSoft
                            )
                        }
                        Button(
                            onClick = { onTransferLeaseHere(remoteLease) },
                            modifier = Modifier.testTag("focus_hub_transfer_here_button")
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Transfer Here")
                        }
                    }
                }
            }

            DuoCard {
                Text(
                    text = if (lang == AppLanguage.BN) "বিষয় ও সময় নির্বাচন করুন" else "Pick Subject & Sprint Length",
                    style = MaterialTheme.typography.titleMedium
                )
                if (data.subjects.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        data.subjects.forEach { subject ->
                            FilterChip(
                                selected = selectedSubjectId == subject.id,
                                onClick = { selectedSubjectId = subject.id },
                                label = { Text(subject.name) }
                            )
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DURATION_PRESETS.forEach { mins ->
                        FilterChip(
                            selected = selectedDurationMin == mins,
                            onClick = { selectedDurationMin = mins },
                            label = { Text("${mins}m") }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val shieldText = when (platformStatus.shieldMode) {
                        FocusShieldStatusMode.ARMED_HARD -> "Shield Armed"
                        FocusShieldStatusMode.SOFT_BLOCK -> "Soft Block"
                        FocusShieldStatusMode.BYPASSED -> "Bypassed"
                        FocusShieldStatusMode.DISARMED -> if (data.profile.appBlockHookEnabled) "Standby" else "Shield Off"
                    }
                    DuoStatPill(
                        icon = Icons.Rounded.Shield,
                        value = shieldText,
                        tint = nova.skyAccent,
                        containerColor = nova.skySoft,
                        modifier = Modifier.weight(1f)
                    )
                    DuoStatPill(
                        icon = Icons.Rounded.Timer,
                        value = "${selectedDurationMin}m",
                        label = selectedSubjectName,
                        tint = nova.goldAccent,
                        containerColor = nova.greenSoft,
                        modifier = Modifier.weight(1f)
                    )
                }

                DuoTactileButton(
                    onClick = {
                        onStartFocus(
                            selectedSubject?.id ?: "general_focus",
                            selectedSubjectName,
                            nextOpenTopic?.topicTitle ?: "",
                            selectedDurationMin
                        )
                    },
                    containerColor = nova.actionGreenBg,
                    shadowColor = nova.actionGreenShadow,
                    contentColor = nova.actionGreenText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("focus_hub_start_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Text(
                        text = "  ${strings.startFocus} • ${selectedDurationMin}m",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}
