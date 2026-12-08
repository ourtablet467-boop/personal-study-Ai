package com.example.shield

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.MainActivity
import com.example.R
import com.example.ui.theme.SproutTheme

class FocusShieldActivity : ComponentActivity() {

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
        const val EXTRA_BLOCKED_LABEL = "extra_blocked_label"
        const val EXTRA_SUBJECT_NAME = "extra_subject_name"
    }

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val blockedLabel = intent.getStringExtra(EXTRA_BLOCKED_LABEL)
            ?.takeIf { it.isNotBlank() } ?: "Blocked App"
        val subjectName = intent.getStringExtra(EXTRA_SUBJECT_NAME)
            ?.takeIf { it.isNotBlank() } ?: "Focused Study"
        val allowedAppsManager = AllowedAppsManager(this)
        val initialSettings = allowedAppsManager.loadSettings()
        val allowedApps = allowedAppsManager.resolveAllowedApps(
            apps = allowedAppsManager.queryLaunchableApps(),
            allowedPackages = initialSettings.allowedPackages
        )

        setContent {
            var showReturnButton by remember { mutableStateOf(initialSettings.showReturnButton) }

            SproutTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 560.dp)
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color(0xFFFF8F3D),
                                modifier = Modifier.size(34.dp)
                            )

                            Text(
                                text = "During study time recording, only allowed apps can be used.",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFFF3F5F8),
                                textAlign = TextAlign.Center
                            )

                            Text(
                                text = "$blockedLabel paused while studying $subjectName",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF9EA6B3),
                                textAlign = TextAlign.Center
                            )

                            // Allowed apps + NOVA launcher grid (matching sleek OLED shield)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                allowedApps.forEach { app ->
                                    AllowedAppLauncherTile(
                                        label = app.label,
                                        bitmap = remember(app.packageName) {
                                            app.iconDrawable?.let { d ->
                                                runCatching { d.toBitmap(96, 96).asImageBitmap() }.getOrNull()
                                            }
                                        },
                                        onClick = { allowedAppsManager.launchAllowedApp(app.packageName) }
                                    )
                                }

                                AllowedAppLauncherTile(
                                    label = getString(R.string.app_name),
                                    bitmap = null,
                                    onClick = {
                                        val backToStudy = Intent(this@FocusShieldActivity, MainActivity::class.java).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                        }
                                        startActivity(backToStudy)
                                        finish()
                                    }
                                )
                            }
                        }

                        // Bottom action bar ("BACK TO PREVIOUS SCREEN" + "Show return button")
                        Surface(
                            modifier = Modifier
                                .widthIn(max = 560.dp)
                                .fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF14171C),
                            border = BorderStroke(1.dp, Color(0xFF262B35))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val backToStudy = Intent(this@FocusShieldActivity, MainActivity::class.java).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                        }
                                        startActivity(backToStudy)
                                        finish()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFFF8F3D),
                                        contentColor = Color(0xFF1A1006)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("shield_return_to_study_button")
                                ) {
                                    Text(
                                        text = "BACK TO PREVIOUS SCREEN",
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable {
                                            val next = !showReturnButton
                                            showReturnButton = next
                                            allowedAppsManager.updateSettings { it.copy(showReturnButton = next) }
                                        }
                                    ) {
                                        Checkbox(
                                            checked = showReturnButton,
                                            onCheckedChange = { checked ->
                                                showReturnButton = checked
                                                allowedAppsManager.updateSettings { it.copy(showReturnButton = checked) }
                                            }
                                        )
                                        Text(
                                            text = "Show return button",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF9EA6B3)
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            FocusShieldStateHolder.grantEmergencyBypass(120_000L)
                                            finish()
                                        },
                                        modifier = Modifier.testTag("shield_bypass_button")
                                    ) {
                                        Text("2m Bypass")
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

@Composable
private fun AllowedAppLauncherTile(
    label: String,
    bitmap: androidx.compose.ui.graphics.ImageBitmap?,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .widthIn(max = 84.dp)
            .clickable(onClick = onClick)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF14171C),
            border = BorderStroke(1.dp, Color(0xFF2B313D)),
            modifier = Modifier.size(56.dp)
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = label,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = label,
                    tint = Color(0xFFFF8F3D),
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFF3F5F8),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
