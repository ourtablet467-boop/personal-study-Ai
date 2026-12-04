package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.SectionHeader
import com.example.ui.components.SproutCard
import com.example.viewmodel.StudyDashboardData
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    data: StudyDashboardData,
    userEmail: String?,
    onSaveSettings: (
        displayName: String,
        companionName: String,
        dailyTargetMinutes: Int,
        weeklyTargetHours: Int,
        nightlyCheckInHour: Int,
        nightlyCheckInMinute: Int,
        focusReminderEnabled: Boolean,
        appBlockHookEnabled: Boolean,
        activityMonitorHookEnabled: Boolean
    ) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = data.profile

    var displayName by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var companionName by remember(profile.companionName) { mutableStateOf(profile.companionName) }
    var dailyMinutes by remember(profile.dailyTargetMinutes) {
        mutableFloatStateOf(profile.dailyTargetMinutes.toFloat().coerceIn(15f, 360f))
    }
    var weeklyHours by remember(profile.weeklyTargetHours) {
        mutableFloatStateOf(profile.weeklyTargetHours.toFloat().coerceIn(1f, 60f))
    }
    var checkInHour by remember(profile.nightlyCheckInHour) {
        mutableIntStateOf(profile.nightlyCheckInHour.toInt().coerceIn(0, 23))
    }
    var checkInMinute by remember(profile.nightlyCheckInMinute) {
        mutableIntStateOf(profile.nightlyCheckInMinute.toInt().coerceIn(0, 59))
    }
    var focusReminderEnabled by remember(profile.focusReminderEnabled) {
        mutableStateOf(profile.focusReminderEnabled)
    }
    var appBlockHookEnabled by remember(profile.appBlockHookEnabled) {
        mutableStateOf(profile.appBlockHookEnabled)
    }
    var activityMonitorHookEnabled by remember(profile.activityMonitorHookEnabled) {
        mutableStateOf(profile.activityMonitorHookEnabled)
    }

    LaunchedEffect(profile) {
        displayName = profile.displayName
        companionName = profile.companionName
        dailyMinutes = profile.dailyTargetMinutes.toFloat().coerceIn(15f, 360f)
        weeklyHours = profile.weeklyTargetHours.toFloat().coerceIn(1f, 60f)
        checkInHour = profile.nightlyCheckInHour.toInt().coerceIn(0, 23)
        checkInMinute = profile.nightlyCheckInMinute.toInt().coerceIn(0, 59)
        focusReminderEnabled = profile.focusReminderEnabled
        appBlockHookEnabled = profile.appBlockHookEnabled
        activityMonitorHookEnabled = profile.activityMonitorHookEnabled
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            SproutCard {
                SectionHeader(
                    title = "Personal & Companion",
                    subtitle = "Customize how your companion greets and supports you"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { if (it.length <= 60) displayName = it },
                        label = { Text("Your name") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_display_name_input"),
                        shape = MaterialTheme.shapes.medium
                    )
                    OutlinedTextField(
                        value = companionName,
                        onValueChange = { if (it.length <= 30) companionName = it },
                        label = { Text("Companion name") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_companion_name_input"),
                        shape = MaterialTheme.shapes.medium
                    )
                }
            }

            SproutCard {
                SectionHeader(
                    title = "Study Targets",
                    subtitle = "Set realistic daily and weekly expectations"
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Daily study target", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${dailyMinutes.roundToInt()} min/day",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = dailyMinutes,
                        onValueChange = { dailyMinutes = (it / 15f).roundToInt() * 15f },
                        valueRange = 15f..360f
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Weekly study target", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${weeklyHours.roundToInt()} hours/week",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = weeklyHours,
                        onValueChange = { weeklyHours = it.roundToInt().toFloat() },
                        valueRange = 1f..60f
                    )
                }
            }

            SproutCard {
                SectionHeader(
                    title = "Check-in & Future Module Readiness",
                    subtitle = "Preferences saved in Firestore for upcoming Android system modules"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Nightly Check-in Time", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Preferred time: %02d:%02d".format(checkInHour, checkInMinute),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { checkInHour = (checkInHour + 23) % 24 }) {
                            Text("-1h")
                        }
                        OutlinedButton(onClick = { checkInHour = (checkInHour + 1) % 24 }) {
                            Text("+1h")
                        }
                    }
                }

                SettingsToggleRow(
                    title = "Nightly check-in reminder preference",
                    subtitle = "Prepares schedule hook for notification scheduling module (Phase 2).",
                    checked = focusReminderEnabled,
                    onCheckedChange = { focusReminderEnabled = it }
                )

                SettingsToggleRow(
                    title = "Activity monitoring readiness",
                    subtitle = "Stores opt-in preference for future UsageStats monitoring module (not active in Phase 1).",
                    checked = activityMonitorHookEnabled,
                    onCheckedChange = { activityMonitorHookEnabled = it }
                )

                SettingsToggleRow(
                    title = "Focus app-blocking readiness",
                    subtitle = "Stores opt-in preference for future focus shield module (not active in Phase 1).",
                    checked = appBlockHookEnabled,
                    onCheckedChange = { appBlockHookEnabled = it }
                )

                Button(
                    onClick = {
                        onSaveSettings(
                            displayName,
                            companionName,
                            dailyMinutes.roundToInt(),
                            weeklyHours.roundToInt(),
                            checkInHour,
                            checkInMinute,
                            focusReminderEnabled,
                            appBlockHookEnabled,
                            activityMonitorHookEnabled
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_settings_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save Preferences")
                }
            }

            SproutCard {
                SectionHeader(
                    title = "Account",
                    subtitle = userEmail ?: "Signed in with Google"
                )
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cloud Sync Active",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Your weekly plan, study logs, and companion context sync via Firebase.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        OutlinedButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
