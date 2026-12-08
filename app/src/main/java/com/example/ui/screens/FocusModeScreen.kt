package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Desk
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.FocusOutcome
import com.example.model.FocusSessionStatus
import com.example.model.FocusWhitelistSettings
import com.example.model.PseudoRivalProfile
import com.example.model.PseudoRivalStatus
import com.example.model.ReadingRoomFilter
import com.example.model.StudySubject
import com.example.rivals.PseudoRivalSimulationEngine
import com.example.shield.AllowedAppsManager
import com.example.shield.InstalledLauncherApp
import com.example.ui.theme.NovaFocusAmber
import com.example.ui.theme.NovaOledBlack
import com.example.ui.theme.NovaOledSurface
import com.example.ui.theme.NovaTimerHeroStyle
import com.example.ui.theme.NovaTimerRowStyle
import com.example.viewmodel.FocusSessionState
import com.example.viewmodel.StudyDashboardData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FocusModeScreen(
    data: StudyDashboardData,
    focusState: FocusSessionState,
    pseudoRivals: List<PseudoRivalProfile>,
    whitelistSettings: FocusWhitelistSettings,
    shieldLabel: String,
    onToggleRunning: () -> Unit,
    onSwitchSubject: (subjectId: String, subjectName: String) -> Unit,
    onAddDistraction: () -> Unit,
    onFinishSession: (FocusOutcome, FocusSessionStatus, String) -> Unit,
    onCancelSession: () -> Unit,
    onToggleCameraStudy: (Boolean) -> Unit,
    onSetShowReturnButton: (Boolean) -> Unit,
    onOpenAllowedAppsManager: () -> Unit,
    onMinimizeToDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAllowedSheet by remember { mutableStateOf(false) }
    var showFinishDialog by remember { mutableStateOf(false) }
    var showSubjectSwitcher by remember { mutableStateOf(false) }
    var cameraPermissionDeniedNotice by remember { mutableStateOf(false) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        cameraPermissionDeniedNotice = !granted
        if (granted) {
            onToggleCameraStudy(true)
        } else {
            onToggleCameraStudy(false)
        }
    }

    // 1-second ticker so Focus timer + reading room counters tick smoothly in sync
    var liveTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(focusState.isActive) {
        while (focusState.isActive) {
            delay(1_000L)
            liveTick++
        }
    }

    val allowedAppsManager = remember(context) { AllowedAppsManager(context) }
    val launchableApps by produceState<List<InstalledLauncherApp>>(initialValue = emptyList(), context) {
        value = withContext(Dispatchers.IO) { allowedAppsManager.queryLaunchableApps() }
    }
    val allowedApps = remember(launchableApps, whitelistSettings.allowedPackages) {
        allowedAppsManager.resolveAllowedApps(launchableApps, whitelistSettings.allowedPackages)
    }

    val participants = remember(data, pseudoRivals, focusState, liveTick) {
        PseudoRivalSimulationEngine.buildReadingRoomParticipants(
            data = data,
            rivals = pseudoRivals,
            filter = ReadingRoomFilter.TODAY,
            isUserFocusing = focusState.isRunning,
            activeFocusSubject = focusState.subjectName,
            activeFocusElapsedMin = (focusState.elapsedSeconds / 60L).toInt(),
            activeFocusTargetMin = focusState.targetMinutes
        )
    }

    BackHandler(enabled = true) {
        onMinimizeToDashboard()
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("focus_mode_screen"),
        color = Color.Black
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .align(Alignment.TopCenter)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top Header: Subject + Elapsed + Switcher + Camera Toggle + Minimize
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showSubjectSwitcher = true }
                    ) {
                        Text(
                            text = "${focusState.subjectName.ifBlank { "Focus" }}  ${formatHms(focusState.elapsedSeconds)}",
                            style = NovaTimerRowStyle.copy(color = Color(0xFFF3F5F8)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = "Switch subject",
                            tint = Color(0xFF9EA6B3),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (whitelistSettings.cameraStudyEnabled) {
                                    onToggleCameraStudy(false)
                                } else if (hasCameraPermission) {
                                    onToggleCameraStudy(true)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier.testTag("focus_cam_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (whitelistSettings.cameraStudyEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                contentDescription = "Toggle Cam Study local preview",
                                tint = if (whitelistSettings.cameraStudyEnabled) NovaFocusAmber else Color(0xFF9EA6B3)
                            )
                        }
                        IconButton(onClick = { showSubjectSwitcher = true }) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = "Switch subject", tint = Color(0xFF9EA6B3))
                        }
                        IconButton(onClick = onMinimizeToDashboard) {
                            Icon(Icons.Rounded.Close, contentDescription = "Minimize to Home", tint = Color(0xFF9EA6B3))
                        }
                    }
                }

                // Hero Current Focus Time Card (#14171C OLED)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = NovaOledSurface,
                    border = BorderStroke(1.dp, Color(0xFF232832)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Current focus time",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFA0A8B5)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Text(
                                        text = formatHms(focusState.elapsedSeconds),
                                        style = NovaTimerHeroStyle.copy(color = Color(0xFFF3F5F8)),
                                        modifier = Modifier.testTag("focus_hero_timer")
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = if (focusState.isRunning) Color(0xFFD6DADF) else NovaFocusAmber,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clickable(onClick = onToggleRunning)
                                            .testTag("focus_pause_resume_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (focusState.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = if (focusState.isRunning) "Pause" else "Resume",
                                                tint = NovaOledBlack,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Rounded.Desk,
                                    contentDescription = null,
                                    tint = if (focusState.isRunning) NovaFocusAmber else Color(0xFF6B7280),
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = formatHms(focusState.elapsedSeconds),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (focusState.isRunning) NovaFocusAmber else Color(0xFF6B7280)
                                )
                            }
                        }

                        if (shieldLabel.isNotBlank()) {
                            Text(
                                text = shieldLabel + if (whitelistSettings.strictWhitelistMode) " • Strict Allowed Apps" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaFocusAmber
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showFinishDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NovaFocusAmber,
                                    contentColor = Color(0xFF1A1006)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("focus_finish_save_button")
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Finish & Save", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onAddDistraction,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("+1m Distracted (${focusState.distractionMinutes}m)")
                            }
                        }
                    }
                }

                // Optional CameraX Local Preview (only when explicitly enabled + permission granted)
                if (cameraPermissionDeniedNotice) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF2B1B0E),
                        border = BorderStroke(1.dp, NovaFocusAmber.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Camera permission denied — Cam Study stays off. You can continue studying normally or grant Camera access in Android Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB780),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (whitelistSettings.cameraStudyEnabled && hasCameraPermission) {
                    CameraStudyPreviewCard(
                        onTurnOff = { onToggleCameraStudy(false) }
                    )
                }

                // Live Reading Room Grid inside Focus Mode
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = NovaOledSurface,
                    border = BorderStroke(1.dp, Color(0xFF232832)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 64.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = data.profile.admissionGoal.ifBlank { "HSC Study Hall" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFFF3F5F8)
                                )
                                val studyingCount = participants.count { it.status == PseudoRivalStatus.STUDYING }
                                Text(
                                    text = "$studyingCount studying • AI Sim room labels shown",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NovaFocusAmber
                                )
                            }
                        }

                        participants.chunked(4).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { member ->
                                    val isStudying = member.status == PseudoRivalStatus.STUDYING
                                    val isPaused = member.status == PseudoRivalStatus.ON_BREAK
                                    val isAway = member.status == PseudoRivalStatus.RESTING || member.status == PseudoRivalStatus.INACTIVE
                                    val tint = when {
                                        isStudying -> NovaFocusAmber
                                        isPaused -> Color(0xFF9EA6B3)
                                        isAway -> Color(0xFFFF8F3D).copy(alpha = 0.72f)
                                        else -> Color(0xFF6B7280)
                                    }
                                    val liveSeconds = member.periodStudiedMinutes.toLong() * 60L +
                                        if (isStudying) (liveTick % 60).toLong() else 0L

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                member.isCurrentUser && whitelistSettings.cameraStudyEnabled -> Icons.Rounded.Videocam
                                                isPaused -> Icons.Rounded.Schedule
                                                isAway -> Icons.Rounded.PhoneAndroid
                                                else -> Icons.Rounded.Desk
                                            },
                                            contentDescription = member.status.label,
                                            tint = tint,
                                            modifier = Modifier.size(30.dp)
                                        )
                                        Text(
                                            text = if (member.isCurrentUser) "You" else member.displayName.replace(" (AI Sim)", ""),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (member.isCurrentUser) Color.White else Color(0xFFD0D5DD),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = formatHms(if (member.isCurrentUser) focusState.elapsedSeconds else liveSeconds),
                                            style = NovaTimerRowStyle.copy(
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                color = tint
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                                repeat(4 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Floating bottom-right Allowed Apps pill (replacing bottom dock during focus)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = NovaOledSurface,
                border = BorderStroke(1.dp, Color(0xFF2D333E)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .clickable { showAllowedSheet = true }
                    .testTag("focus_allowed_apps_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = Color(0xFFF3F5F8), modifier = Modifier.size(16.dp))
                    Text(
                        text = "Allowed Apps",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFFF3F5F8)
                    )
                }
            }
        }
    }

    if (showAllowedSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAllowedSheet = false },
            containerColor = Color(0xFF1A1D23)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Show back button", style = MaterialTheme.typography.titleSmall, color = Color(0xFFF3F5F8))
                    Switch(
                        checked = whitelistSettings.showReturnButton,
                        onCheckedChange = onSetShowReturnButton
                    )
                }

                Text(
                    text = "* While studying, you can access other apps. Select 'Manage Allowed Apps' to customize which apps stay unlocked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFA0A8B5)
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    allowedApps.forEach { app ->
                        val bmp = remember(app.packageName) {
                            app.iconDrawable?.let { d ->
                                runCatching { d.toBitmap(96, 96).asImageBitmap() }.getOrNull()
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .width(64.dp)
                                .clickable {
                                    showAllowedSheet = false
                                    allowedAppsManager.launchAllowedApp(app.packageName)
                                }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF14171C),
                                border = BorderStroke(1.dp, Color(0xFF2D333E)),
                                modifier = Modifier.size(48.dp)
                            ) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = app.label,
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                                    )
                                } else {
                                    Icon(Icons.Rounded.Apps, contentDescription = app.label, tint = NovaFocusAmber, modifier = Modifier.padding(10.dp))
                                }
                            }
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFF3F5F8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        showAllowedSheet = false
                        onOpenAllowedAppsManager()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manage_allowed_apps_button")
                ) {
                    Text("Manage Allowed Apps")
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showSubjectSwitcher) {
        AlertDialog(
            onDismissRequest = { showSubjectSwitcher = false },
            title = { Text("Switch Active Subject") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.subjects.forEach { subj ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (subj.id == focusState.subjectId) NovaFocusAmber.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSwitchSubject(subj.id, subj.name)
                                    showSubjectSwitcher = false
                                }
                        ) {
                            Text(
                                text = subj.name,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSubjectSwitcher = false }) { Text("Close") }
            }
        )
    }

    if (showFinishDialog) {
        var selectedOutcome by remember { mutableStateOf(FocusOutcome.COMPLETED) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showFinishDialog = false },
            title = { Text("Save Focus Session") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${focusState.subjectName} • ${formatHms(focusState.elapsedSeconds)} elapsed",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FocusOutcome.entries.forEach { out ->
                            FilterChip(
                                selected = selectedOutcome == out,
                                onClick = { selectedOutcome = out },
                                label = { Text(out.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Quick reflection (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFinishDialog = false
                        val finalStatus = if (selectedOutcome == FocusOutcome.INTERRUPTED) {
                            FocusSessionStatus.CANCELLED
                        } else {
                            FocusSessionStatus.COMPLETED
                        }
                        onFinishSession(selectedOutcome, finalStatus, note.trim())
                    }
                ) {
                    Text("Save Session")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            showFinishDialog = false
                            onCancelSession()
                        }
                    ) {
                        Text("Discard")
                    }
                    TextButton(onClick = { showFinishDialog = false }) { Text("Keep Studying") }
                }
            }
        )
    }
}

@Composable
private fun CameraStudyPreviewCard(
    onTurnOff: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        val runnable = Runnable {
            runCatching {
                val cameraProvider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    preview
                )
            }
        }
        providerFuture.addListener(runnable, executor)
        onDispose {
            runCatching { providerFuture.get().unbindAll() }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = NovaOledSurface,
        border = BorderStroke(1.dp, NovaFocusAmber.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("camera_study_preview_card")
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF2B1B0E)) {
                    Text(
                        text = "CAM ON • Local Preview Only (No upload or recording)",
                        style = MaterialTheme.typography.labelSmall,
                        color = NovaFocusAmber,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                TextButton(onClick = onTurnOff) { Text("Turn Off") }
            }
            AndroidView(
                factory = { previewView },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
            )
        }
    }
}

fun formatHms(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0L)
    val h = s / 3600L
    val m = (s % 3600L) / 60L
    val remS = s % 60L
    return String.format(Locale.US, "%d:%02d:%02d", h, m, remS)
}
