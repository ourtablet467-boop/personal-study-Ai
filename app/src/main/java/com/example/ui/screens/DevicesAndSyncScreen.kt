package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.OfflinePendingFocusRecord
import com.example.data.QrPairingPayload
import com.example.model.DevicePermissionStatus
import com.example.model.DevicePlatform
import com.example.model.DeviceRegistration
import com.example.model.FocusSessionLease
import com.example.model.PairingInvite
import com.example.model.PairingStatus
import com.example.model.SecurityAuditEvent
import com.example.model.SyncStatus
import com.example.model.TransportMode
import com.example.model.TrustedDevice
import com.example.security.QrCodeEncoder
import com.example.sync.TransportStatusSnapshot
import com.example.ui.components.DuoCard
import com.example.ui.components.DuoStatPill
import com.example.ui.theme.novaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DevicesAndSyncScreen(
    devices: List<DeviceRegistration>,
    localDeviceId: String,
    activeFocusLease: FocusSessionLease?,
    offlinePendingSessions: List<OfflinePendingFocusRecord>,
    syncStatus: SyncStatus,
    wakeAlarmPrimaryDeviceId: String,
    onTransferLeaseHere: (FocusSessionLease) -> Unit,
    onReconcileOfflineNow: () -> Unit,
    onRenameDevice: (deviceId: String, newName: String) -> Unit,
    onRevokeDevice: (deviceId: String) -> Unit,
    onRemoveDevice: (deviceId: String) -> Unit,
    modifier: Modifier = Modifier,
    vaultId: String = "",
    localKeyFingerprint: String = "",
    transportStatus: TransportStatusSnapshot = TransportStatusSnapshot(),
    trustedDevices: List<TrustedDevice> = emptyList(),
    pairingInvites: List<PairingInvite> = emptyList(),
    securityAuditLogs: List<SecurityAuditEvent> = emptyList(),
    activeQrPayload: QrPairingPayload? = null,
    onCreatePairingInvite: () -> Unit = {},
    onJoinWithPairingCode: (codeOrQr: String, deviceName: String) -> Unit = { _, _ -> },
    onApprovePairingClaim: (PairingInvite) -> Unit = {},
    onConnectLanManual: (host: String, port: Int) -> Unit = { _, _ -> }
) {
    var renamingDevice by remember { mutableStateOf<DeviceRegistration?>(null) }
    var renameText by remember { mutableStateOf("") }
    var revokingDevice by remember { mutableStateOf<DeviceRegistration?>(null) }
    var showPairNewDialog by remember { mutableStateOf(false) }
    var showJoinVaultDialog by remember { mutableStateOf(false) }
    var joinCodeInput by remember { mutableStateOf("") }
    var joinDeviceLabel by remember { mutableStateOf("Walpad 8G") }
    var showLanManualDialog by remember { mutableStateOf(false) }
    var lanHostInput by remember { mutableStateOf("") }
    var lanPortInput by remember { mutableStateOf("47832") }

    val nova = MaterialTheme.novaColors
    val nowMs = System.currentTimeMillis()
    val sortedDevices = remember(devices, localDeviceId) {
        devices.sortedWith(
            compareByDescending<DeviceRegistration> { it.deviceId == localDeviceId }
                .thenBy { it.isRevoked() }
                .thenByDescending { it.lastSeenAt }
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("devices_sync_screen"),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Devices & Ecosystem Sync",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Manage Walpad 8G & HP EliteBook G6 Owner Vault, LAN bridge & cryptographic keys",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DuoStatPill(
                    icon = Icons.Rounded.Devices,
                    value = "${devices.count { !it.isRevoked() }}",
                    label = "Active",
                    tint = nova.skyAccent
                )
            }

            // Hybrid Transport & Owner Vault Cryptographic Identity Card
            val transportColor = when (transportStatus.mode) {
                TransportMode.DIRECT_LAN -> nova.greenAccent
                TransportMode.DIRECT_REMOTE_PEER, TransportMode.SECURE_RELAY -> nova.skyAccent
                TransportMode.RECONNECTING -> nova.goldAccent
                TransportMode.OFFLINE -> MaterialTheme.colorScheme.error
            }
            DuoCard(
                borderColor = transportColor,
                modifier = Modifier.testTag("transport_status_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, tint = transportColor)
                            Column {
                                Text(
                                    text = "Transport: ${transportStatus.mode.label}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = transportStatus.detailMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (localKeyFingerprint.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Text(
                                        text = localKeyFingerprint.take(11),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }

                    if (vaultId.isNotBlank()) {
                        Text(
                            text = "Owner Vault: $vaultId • Hardware-backed EC P-256 identity",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onCreatePairingInvite()
                                showPairNewDialog = true
                            },
                            modifier = Modifier.testTag("pair_new_device_button")
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pair New Device (QR)")
                        }
                        OutlinedButton(
                            onClick = { showJoinVaultDialog = true },
                            modifier = Modifier.testTag("pair_existing_device_button")
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Join with Code")
                        }
                        OutlinedButton(
                            onClick = { showLanManualDialog = true },
                            modifier = Modifier.testTag("connect_lan_manual_button")
                        ) {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("LAN Peer")
                        }
                    }
                }
            }

            // Pending Pairing Approvals
            val waitingApprovals = pairingInvites.filter {
                PairingStatus.fromWire(it.status) == PairingStatus.CLAIMED && !it.isExpired(nowMs)
            }
            if (waitingApprovals.isNotEmpty()) {
                DuoCard(borderColor = nova.orangeAccent) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Pairing Approval Required",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = nova.orangeAccent
                        )
                        waitingApprovals.forEach { invite ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${invite.claimedByDeviceName} (${invite.claimedByPlatform})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Code: ${invite.inviteCode} • ECDSA proof verified ready",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { onApprovePairingClaim(invite) },
                                    modifier = Modifier.testTag("approve_pairing_${invite.inviteCode}")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Approve")
                                }
                            }
                        }
                    }
                }
            }

            // Cross-device Focus Lease Status Card
            val activeRemote = activeFocusLease?.takeIf {
                it.sessionId.isNotBlank() && !it.isTerminal() && !it.isExpired(nowMs)
            }
            DuoCard(
                borderColor = if (activeRemote != null) nova.purpleAccent else MaterialTheme.colorScheme.outlineVariant
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Shared Focus Session Lease",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (activeRemote == null) {
                            Text(
                                text = "No focus timer currently holds the cross-device lock.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val liveMinutes = activeRemote.computeLiveElapsedSeconds(nowMs) / 60L
                            val ownerDesc = if (activeRemote.ownerDeviceId == localDeviceId) {
                                "This device (${activeRemote.ownerDeviceName})"
                            } else {
                                "${activeRemote.ownerDeviceName.ifBlank { activeRemote.ownerPlatform }} (${DevicePlatform.fromWire(activeRemote.ownerPlatform).displayName})"
                            }
                            Text(
                                text = "${activeRemote.subjectName} • ${liveMinutes}m/${activeRemote.targetMinutes}m • Held by $ownerDesc",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (activeRemote != null && activeRemote.ownerDeviceId != localDeviceId) {
                        Button(
                            onClick = { onTransferLeaseHere(activeRemote) },
                            modifier = Modifier.testTag("devices_transfer_lease_button")
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Transfer Here")
                        }
                    }
                }
            }

            // Offline Pending Sync Queue Card
            if (offlinePendingSessions.isNotEmpty()) {
                DuoCard(
                    containerColor = nova.goldSoft,
                    borderColor = nova.goldAccent,
                    contentPadding = 14.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${offlinePendingSessions.size} Offline Session(s) Pending Sync",
                                style = MaterialTheme.typography.titleSmall,
                                color = nova.onGoldSoft,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Tap Reconcile Now once online to sync safely without duplicate study logs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = nova.onGoldSoft
                            )
                        }
                        OutlinedButton(
                            onClick = onReconcileOfflineNow,
                            modifier = Modifier.testTag("devices_reconcile_offline_button")
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reconcile Now")
                        }
                    }
                }
            }

            // Registered Devices List
            Text(
                text = "Registered Clients (${sortedDevices.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (sortedDevices.isEmpty()) {
                DuoCard {
                    Text(
                        text = "Only this Android device has registered locally so far. Pair your HP EliteBook G6 Windows Companion via QR code or same Google Sign-In to unify Chrome Extension & NOVA Desk.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                sortedDevices.forEach { device ->
                    val trustedMeta = trustedDevices.firstOrNull { it.deviceId == device.deviceId }
                    DeviceRegistrationCard(
                        device = device,
                        trustedMeta = trustedMeta,
                        isLocalDevice = device.deviceId == localDeviceId,
                        isPrimaryAlarmOwner = device.deviceId == wakeAlarmPrimaryDeviceId ||
                            (wakeAlarmPrimaryDeviceId.isBlank() && device.deviceId == localDeviceId),
                        localSyncStatus = syncStatus,
                        nowMs = nowMs,
                        onRenameClick = {
                            renamingDevice = device
                            renameText = device.deviceName
                        },
                        onRevokeClick = { revokingDevice = device },
                        onDeleteClick = { onRemoveDevice(device.deviceId) }
                    )
                }
            }

            if (securityAuditLogs.isNotEmpty()) {
                DuoCard(contentPadding = 14.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = nova.skyAccent)
                        Text(
                            text = "Security Audit Log (${securityAuditLogs.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    securityAuditLogs.take(5).forEach { ev ->
                        Text(
                            text = "• [${ev.eventType}] ${ev.summary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Privacy & Telemetry Policy Card
            DuoCard(
                containerColor = nova.skySoft,
                borderColor = nova.skyAccent,
                contentPadding = 14.dp
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = nova.skyAccent)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Privacy, Keystore & Anti-Double-Counting",
                            style = MaterialTheme.typography.titleSmall,
                            color = nova.onSkySoft,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "• Android private keys & AI API keys stay strictly inside Android Keystore.\n" +
                                "• Windows Companion unifies Chrome Extension & NOVA Desk under ONE HP EliteBook G6 identity.\n" +
                                "• Windows logs foreground .exe filenames only (no window titles, keystrokes, or screenshots).\n" +
                                "• Wake alarms run locally on this Android phone/tablet only.",
                            style = MaterialTheme.typography.bodySmall,
                            color = nova.onSkySoft
                        )
                    }
                }
            }
        }
    }

    if (showPairNewDialog) {
        AlertDialog(
            onDismissRequest = { showPairNewDialog = false },
            title = { Text("Pair New Device") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val payload = activeQrPayload
                    if (payload == null) {
                        Text(
                            text = "Generating signed one-time QR & pairing code...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        val qrMatrix = remember(payload.inviteCode) {
                            QrCodeEncoder.encodeText(payload.toCompactJson())
                        }
                        Box(
                            modifier = Modifier
                                .size(196.dp)
                                .background(Color.White, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val n = qrMatrix.size
                                val cell = size.width / n.toFloat()
                                for (r in 0 until n) {
                                    for (c in 0 until n) {
                                        if (qrMatrix[r][c]) {
                                            drawRect(
                                                color = Color.Black,
                                                topLeft = Offset(c * cell, r * cell),
                                                size = Size(cell + 0.4f, cell + 0.4f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Text(
                            text = payload.inviteCode,
                            style = MaterialTheme.typography.headlineSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Enter this one-time code in NOVA Desk or Windows Companion within 10 minutes. Public key challenge verification runs automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showPairNewDialog = false }) { Text("Done") }
            }
        )
    }

    if (showJoinVaultDialog) {
        AlertDialog(
            onDismissRequest = { showJoinVaultDialog = false },
            title = { Text("Join Existing Vault") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = { joinCodeInput = it },
                        label = { Text("8-char Pairing Code or QR JSON") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("join_pairing_code_input")
                    )
                    OutlinedTextField(
                        value = joinDeviceLabel,
                        onValueChange = { joinDeviceLabel = it },
                        label = { Text("This Device Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (joinCodeInput.isNotBlank()) {
                            onJoinWithPairingCode(joinCodeInput, joinDeviceLabel)
                        }
                        showJoinVaultDialog = false
                    },
                    modifier = Modifier.testTag("confirm_join_vault_button")
                ) { Text("Verify & Request Pair") }
            },
            dismissButton = {
                TextButton(onClick = { showJoinVaultDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showLanManualDialog) {
        AlertDialog(
            onDismissRequest = { showLanManualDialog = false },
            title = { Text("Connect Direct LAN Peer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter the HP EliteBook G6 local IP & port shown by Windows Companion (mDNS discovers automatically on most Wi-Fi networks).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = lanHostInput,
                        onValueChange = { lanHostInput = it },
                        label = { Text("LAN Host / IP (e.g. 192.168.1.42)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = lanPortInput,
                        onValueChange = { lanPortInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Port (default 47832)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val port = lanPortInput.toIntOrNull() ?: 47832
                        if (lanHostInput.isNotBlank()) {
                            onConnectLanManual(lanHostInput.trim(), port)
                        }
                        showLanManualDialog = false
                    }
                ) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { showLanManualDialog = false }) { Text("Cancel") }
            }
        )
    }

    val deviceToRename = renamingDevice
    if (deviceToRename != null) {
        AlertDialog(
            onDismissRequest = { renamingDevice = null },
            title = { Text("Rename Device") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { if (it.length <= 80) renameText = it },
                    label = { Text("Device label") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_device_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameText.isNotBlank()) {
                            onRenameDevice(deviceToRename.deviceId, renameText)
                        }
                        renamingDevice = null
                    },
                    modifier = Modifier.testTag("confirm_rename_device_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingDevice = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    val deviceToRevoke = revokingDevice
    if (deviceToRevoke != null) {
        AlertDialog(
            onDismissRequest = { revokingDevice = null },
            title = { Text("Revoke Device Access?") },
            text = {
                Text(
                    "Revoking '${deviceToRevoke.deviceName}' permanently blocks future telemetry writes, LAN tokens, and focus leases from that device ID."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRevokeDevice(deviceToRevoke.deviceId)
                        revokingDevice = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_revoke_device_button")
                ) {
                    Text("Revoke")
                }
            },
            dismissButton = {
                TextButton(onClick = { revokingDevice = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceRegistrationCard(
    device: DeviceRegistration,
    trustedMeta: TrustedDevice?,
    isLocalDevice: Boolean,
    isPrimaryAlarmOwner: Boolean,
    localSyncStatus: SyncStatus,
    nowMs: Long,
    onRenameClick: () -> Unit,
    onRevokeClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val nova = MaterialTheme.novaColors
    val platform = DevicePlatform.fromWire(device.platform)
    val permission = DevicePermissionStatus.fromWire(device.permissionStatus)
    val lastSyncEpoch = device.lastSyncAt?.toDate()?.time ?: device.lastSeenAt
    val staleMs = if (lastSyncEpoch > 0L) (nowMs - lastSyncEpoch).coerceAtLeast(0L) else Long.MAX_VALUE

    val permissionLabel = when (permission) {
        DevicePermissionStatus.GRANTED -> "Granted"
        DevicePermissionStatus.UNAVAILABLE -> "Permission Unavailable"
        DevicePermissionStatus.DENIED -> "Permission Denied"
    }

    val (statusLabel, statusBg, statusFg, statusIcon) = when {
        device.isRevoked() || trustedMeta?.isRevoked() == true ->
            Quad("Revoked", nova.coralSoft, nova.onCoralSoft, Icons.Rounded.Block)
        isLocalDevice && localSyncStatus == SyncStatus.PENDING_SYNC ->
            Quad("Offline / Sync Pending", nova.goldSoft, nova.onGoldSoft, Icons.Rounded.CloudSync)
        device.monitoringPaused -> Quad("Monitoring Paused", nova.goldSoft, nova.onGoldSoft, Icons.Rounded.CloudOff)
        permission != DevicePermissionStatus.GRANTED ->
            Quad(permissionLabel, nova.goldSoft, nova.onGoldSoft, Icons.Rounded.CloudOff)
        staleMs > 30 * 60_000L && !isLocalDevice ->
            Quad("Idle / Offline", nova.skySoft, nova.onSkySoft, Icons.Rounded.CloudOff)
        else -> Quad("Connected", nova.greenSoft, nova.onGreenSoft, Icons.Rounded.CloudDone)
    }

    val platformIcon: ImageVector = when (platform) {
        DevicePlatform.ANDROID -> Icons.Rounded.PhoneAndroid
        DevicePlatform.WEB_DESK -> Icons.Rounded.LaptopMac
        DevicePlatform.BROWSER -> Icons.Rounded.Public
        DevicePlatform.WINDOWS -> Icons.Rounded.Computer
    }

    val lastSeenLabel = remember(lastSyncEpoch) {
        if (lastSyncEpoch <= 0L) {
            "Not synced yet"
        } else {
            val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
            "Last seen ${fmt.format(Date(lastSyncEpoch))}"
        }
    }

    DuoCard(
        borderColor = when {
            device.isRevoked() -> nova.coralAccent
            isLocalDevice -> nova.skyAccent
            else -> MaterialTheme.colorScheme.outlineVariant
        },
        contentPadding = 14.dp,
        modifier = Modifier.testTag("device_card_${device.deviceId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = nova.skySoft
                ) {
                    Icon(
                        imageVector = platformIcon,
                        contentDescription = platform.displayName,
                        tint = nova.skyAccent,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = device.deviceName.ifBlank { platform.displayName },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (isLocalDevice) {
                            Surface(shape = RoundedCornerShape(6.dp), color = nova.skySoft) {
                                Text(
                                    text = "This Device",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = nova.onSkySoft,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${platform.displayName} • v${device.appVersion.ifBlank { "1.0.0" }} • $lastSeenLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (trustedMeta != null && trustedMeta.keyFingerprint.isNotBlank()) {
                        Text(
                            text = "Key ${trustedMeta.keyFingerprint} • ${trustedMeta.pairingMethod}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row {
                IconButton(
                    onClick = onRenameClick,
                    modifier = Modifier.testTag("device_rename_${device.deviceId}")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Rename device")
                }
                if (!device.isRevoked()) {
                    IconButton(
                        onClick = onRevokeClick,
                        modifier = Modifier.testTag("device_revoke_${device.deviceId}")
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = "Revoke device", tint = nova.coralAccent)
                    }
                }
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.testTag("device_delete_${device.deviceId}")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove device", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(shape = RoundedCornerShape(8.dp), color = statusBg) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(statusIcon, contentDescription = null, tint = statusFg, modifier = Modifier.size(14.dp))
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusFg,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Text(
                    text = if (device.monitoringEnabled && !device.monitoringPaused) "Monitor: On" else "Monitor: Off",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Text(
                    text = if (device.shieldEnabled) "Shield: On" else "Shield: Off",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            if (isPrimaryAlarmOwner && platform == DevicePlatform.ANDROID) {
                Surface(shape = RoundedCornerShape(8.dp), color = nova.purpleSoft) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = null, tint = nova.onPurpleSoft, modifier = Modifier.size(14.dp))
                        Text(
                            text = "Wake Alarm Primary",
                            style = MaterialTheme.typography.labelSmall,
                            color = nova.onPurpleSoft,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
