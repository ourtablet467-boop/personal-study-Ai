package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.core.OfflinePendingFocusRecord
import com.example.model.DevicePermissionStatus
import com.example.model.DevicePlatform
import com.example.model.DeviceRegistration
import com.example.model.FocusSessionLease
import com.example.model.FocusSessionStatus
import com.example.model.SyncStatus
import com.example.ui.components.FocusSessionDialog
import com.example.ui.screens.DevicesAndSyncScreen
import com.example.ui.theme.SproutTheme
import com.example.viewmodel.FocusSessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EcosystemSyncAndLeaseTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun focusSessionLeaseHelpersEvaluateExpiryOwnershipAndElapsedCorrectly() {
        val now = 1_000_000L
        val activeOtherLease = FocusSessionLease(
            sessionId = "s_web_1",
            subjectName = "Physics",
            status = FocusSessionStatus.ACTIVE.name,
            accumulatedSeconds = 120L,
            lastHeartbeatAt = now - 30_000L,
            leaseExpiresAt = now + 60_000L,
            ownerDeviceId = "web_desk_1",
            ownerPlatform = DevicePlatform.WEB_DESK.name
        )

        assertFalse(activeOtherLease.isTerminal())
        assertFalse(activeOtherLease.isExpired(now))
        assertTrue(activeOtherLease.isHeldByOtherDevice("android_1", now))
        assertFalse(activeOtherLease.isHeldByOtherDevice("web_desk_1", now))
        assertEquals(150L, activeOtherLease.computeLiveElapsedSeconds(now))

        val expiredLease = activeOtherLease.copy(leaseExpiresAt = now - 1L)
        assertTrue(expiredLease.isExpired(now))
        assertFalse(expiredLease.isHeldByOtherDevice("android_1", now))

        val completedLease = activeOtherLease.copy(status = FocusSessionStatus.COMPLETED.name)
        assertTrue(completedLease.isTerminal())
        assertEquals(120L, completedLease.computeLiveElapsedSeconds(now))
    }

    @Test
    @Config(sdk = [36], qualifiers = "w600dp-h1600dp")
    fun devicesAndSyncScreenDisplaysAllFourPlatformsAndActionsWork() {
        val now = System.currentTimeMillis()
        val devices = listOf(
            DeviceRegistration(
                id = "android_1",
                deviceId = "android_1",
                platform = DevicePlatform.ANDROID.name,
                deviceName = "Pixel Tablet",
                monitoringEnabled = true,
                shieldEnabled = true,
                permissionStatus = DevicePermissionStatus.GRANTED.name,
                lastSeenAt = now
            ),
            DeviceRegistration(
                id = "web_1",
                deviceId = "web_1",
                platform = DevicePlatform.WEB_DESK.name,
                deviceName = "Study Desk Chrome",
                permissionStatus = DevicePermissionStatus.GRANTED.name,
                lastSeenAt = now
            ),
            DeviceRegistration(
                id = "ext_1",
                deviceId = "ext_1",
                platform = DevicePlatform.BROWSER.name,
                deviceName = "Chrome Extension",
                monitoringEnabled = true,
                monitoringPaused = true,
                lastSeenAt = now
            ),
            DeviceRegistration(
                id = "win_1",
                deviceId = "win_1",
                platform = DevicePlatform.WINDOWS.name,
                deviceName = "Workstation PC",
                revokedAt = now - 5000L,
                lastSeenAt = now - 10_000L
            )
        )

        val remoteLease = FocusSessionLease(
            sessionId = "s_desk_99",
            subjectName = "Higher Math",
            targetMinutes = 45L,
            status = FocusSessionStatus.ACTIVE.name,
            accumulatedSeconds = 600L,
            lastHeartbeatAt = now,
            leaseExpiresAt = now + 90_000L,
            ownerDeviceId = "web_1",
            ownerPlatform = DevicePlatform.WEB_DESK.name,
            ownerDeviceName = "Study Desk Chrome"
        )

        var transferredId = ""
        var reconciledClicked = false
        var renamedPair: Pair<String, String>? = null
        var revokedId = ""

        composeTestRule.setContent {
            SproutTheme {
                DevicesAndSyncScreen(
                    devices = devices,
                    localDeviceId = "android_1",
                    activeFocusLease = remoteLease,
                    offlinePendingSessions = listOf(
                        OfflinePendingFocusRecord(
                            sessionId = "off_1",
                            subjectId = "math",
                            subjectName = "Calculus",
                            topicTitle = "",
                            dateKey = "2026-12-05",
                            studiedMinutes = 20,
                            distractionMinutes = 0,
                            durationSeconds = 1200L,
                            outcomeName = "COMPLETED",
                            statusName = "COMPLETED",
                            reflectionNote = "",
                            startedEpochMs = now - 1_200_000L,
                            endedEpochMs = now,
                            deviceId = "android_1"
                        )
                    ),
                    syncStatus = SyncStatus.SYNCED,
                    wakeAlarmPrimaryDeviceId = "android_1",
                    onTransferLeaseHere = { transferredId = it.sessionId },
                    onReconcileOfflineNow = { reconciledClicked = true },
                    onRenameDevice = { id, name -> renamedPair = id to name },
                    onRevokeDevice = { revokedId = it },
                    onRemoveDevice = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("devices_sync_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Pixel Tablet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Study Desk Chrome").assertIsDisplayed()
        composeTestRule.onNodeWithText("Chrome Extension").assertIsDisplayed()
        composeTestRule.onNodeWithText("Workstation PC").assertIsDisplayed()
        composeTestRule.onNodeWithText("Revoked").assertIsDisplayed()
        composeTestRule.onNodeWithText("Monitoring Paused").assertIsDisplayed()

        composeTestRule.onNodeWithTag("devices_transfer_lease_button").performClick()
        assertEquals("s_desk_99", transferredId)

        composeTestRule.onNodeWithTag("devices_reconcile_offline_button").performClick()
        assertTrue(reconciledClicked)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithTag("device_rename_web_1").performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.onNodeWithTag("rename_device_input").performTextInput(" 2")
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.onNodeWithTag("confirm_rename_device_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        assertEquals("web_1", renamedPair?.first)
        assertTrue(renamedPair?.second?.contains("2") == true)

        composeTestRule.onNodeWithTag("device_revoke_ext_1").performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.onNodeWithTag("confirm_revoke_device_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        assertEquals("ext_1", revokedId)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h900dp")
    fun focusSessionDialogDisplaysOfflineSyncPendingBadge() {
        composeTestRule.setContent {
            SproutTheme {
                FocusSessionDialog(
                    state = FocusSessionState(
                        sessionId = "off_focus",
                        isActive = true,
                        isRunning = true,
                        status = FocusSessionStatus.ACTIVE,
                        subjectId = "phy",
                        subjectName = "Physics",
                        targetMinutes = 25,
                        elapsedSeconds = 120L,
                        isOfflineOnly = true
                    ),
                    companionName = "NOVA",
                    reducedMotion = true,
                    onToggleRunning = {},
                    onAddDistraction = {},
                    onFinish = { _, _, _ -> },
                    onCancelSession = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("focus_offline_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("Offline • Sync Pending").assertIsDisplayed()
    }
}
