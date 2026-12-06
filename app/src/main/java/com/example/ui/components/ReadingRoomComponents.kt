package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.PseudoRivalProfile
import com.example.model.PseudoRivalStatus
import com.example.model.ReadingRoomParticipant
import com.example.model.RivalAvatarStyle
import com.example.ui.theme.ensureReadableTextColor
import com.example.ui.theme.novaColors

@Composable
fun RivalAvatarBadge(
    style: RivalAvatarStyle,
    themeIndex: Int,
    status: PseudoRivalStatus,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp
) {
    val nova = MaterialTheme.novaColors
    val accent = when (themeIndex.mod(6)) {
        0 -> nova.greenAccent
        1 -> nova.skyAccent
        2 -> nova.orangeAccent
        3 -> nova.coralAccent
        4 -> nova.purpleAccent
        else -> nova.goldAccent
    }
    val softBg = when (themeIndex.mod(6)) {
        0 -> nova.greenSoft
        1 -> nova.skySoft
        2 -> nova.orangeSoft
        3 -> nova.coralSoft
        4 -> nova.purpleSoft
        else -> nova.goldSoft
    }

    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = softBg,
        border = BorderStroke(2.dp, accent)
    ) {
        Canvas(modifier = Modifier.padding(6.dp)) {
            val w = this.size.width
            val h = this.size.height
            val center = Offset(w / 2f, h / 2f)
            // Desk silhouette + original avatar emblem
            drawCircle(
                color = accent.copy(alpha = 0.22f),
                radius = w * 0.44f,
                center = center
            )
            when (style) {
                RivalAvatarStyle.CYBER_OWL -> {
                    drawCircle(color = accent, radius = w * 0.28f, center = center)
                    drawCircle(color = Color.White, radius = w * 0.08f, center = Offset(w * 0.40f, h * 0.44f))
                    drawCircle(color = Color.White, radius = w * 0.08f, center = Offset(w * 0.60f, h * 0.44f))
                }
                RivalAvatarStyle.AMBER_LANTERN -> {
                    drawCircle(color = accent, radius = w * 0.26f, center = Offset(w * 0.5f, h * 0.52f))
                    drawLine(
                        color = accent,
                        start = Offset(w * 0.5f, h * 0.14f),
                        end = Offset(w * 0.5f, h * 0.28f),
                        strokeWidth = w * 0.09f,
                        cap = StrokeCap.Round
                    )
                }
                RivalAvatarStyle.SKY_NAVIGATOR -> {
                    drawCircle(color = accent, radius = w * 0.27f, center = center)
                    drawLine(
                        color = Color.White,
                        start = Offset(w * 0.34f, h * 0.56f),
                        end = Offset(w * 0.66f, h * 0.40f),
                        strokeWidth = w * 0.09f,
                        cap = StrokeCap.Round
                    )
                }
                else -> {
                    drawCircle(color = accent, radius = w * 0.28f, center = center)
                    drawCircle(color = Color.White.copy(alpha = 0.88f), radius = w * 0.10f, center = Offset(w * 0.42f, h * 0.42f))
                }
            }
            if (status == PseudoRivalStatus.STUDYING) {
                drawCircle(
                    color = Color(0xFF39D353),
                    radius = w * 0.11f,
                    center = Offset(w * 0.82f, h * 0.80f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadingRoomDeskCard(
    participant: ReadingRoomParticipant,
    rivalProfile: PseudoRivalProfile?,
    animateLamp: Boolean,
    isUserFocusRunning: Boolean,
    onStartUserFocus: () -> Unit,
    onEditRival: (PseudoRivalProfile) -> Unit,
    onTogglePauseRival: (PseudoRivalProfile) -> Unit,
    onResetRivalHistory: (PseudoRivalProfile) -> Unit,
    onToggleArchiveRival: (PseudoRivalProfile) -> Unit,
    onDeleteRival: (PseudoRivalProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val nova = MaterialTheme.novaColors
    val isStudying = participant.status == PseudoRivalStatus.STUDYING
    val glowPulse = if (animateLamp && isStudying) {
        val transition = rememberInfiniteTransition(label = "desk_lamp_${participant.id}")
        val pulse by transition.animateFloat(
            initialValue = 0.22f,
            targetValue = 0.52f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "lamp_alpha"
        )
        pulse
    } else if (isStudying) {
        0.34f
    } else {
        0f
    }

    val deskSurface = if (participant.isCurrentUser) {
        MaterialTheme.colorScheme.surface
    } else {
        nova.readingRoomDeskSurface
    }
    val borderColor = when {
        participant.isCurrentUser -> nova.greenAccent
        isStudying -> nova.goldAccent
        participant.status == PseudoRivalStatus.INACTIVE -> MaterialTheme.colorScheme.outlineVariant
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val statusChipColors = when (participant.status) {
        PseudoRivalStatus.STUDYING -> nova.greenSoft to nova.onGreenSoft
        PseudoRivalStatus.ON_BREAK -> nova.goldSoft to nova.onGoldSoft
        PseudoRivalStatus.SESSION_COMPLETED -> nova.skySoft to nova.onSkySoft
        PseudoRivalStatus.RESTING -> nova.purpleSoft to nova.onPurpleSoft
        PseudoRivalStatus.INACTIVE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    DuoCard(
        modifier = modifier.testTag(if (participant.isCurrentUser) "reading_desk_user" else "reading_desk_${participant.id}"),
        containerColor = deskSurface,
        borderColor = borderColor,
        contentPadding = 14.dp,
        bottomLipDp = if (participant.isCurrentUser || isStudying) 4.dp else 2.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (glowPulse > 0f) {
                Canvas(
                    modifier = Modifier
                        .matchParentSize()
                ) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                nova.readingRoomLampGlow.copy(alpha = glowPulse),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.16f),
                            radius = size.width * 0.55f
                        )
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Rank pill
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (participant.rank == 1) nova.goldSoft else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (participant.rank == 1) nova.goldAccent else MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "#${participant.rank}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (participant.rank == 1) nova.onGoldSoft else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    RivalAvatarBadge(
                        style = participant.avatarStyle,
                        themeIndex = participant.colorThemeIndex,
                        status = participant.status,
                        size = 44.dp
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = participant.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (participant.isCurrentUser) nova.greenSoft else nova.purpleSoft
                            ) {
                                Text(
                                    text = if (participant.isCurrentUser) "YOU" else "PSEUDO RIVAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (participant.isCurrentUser) nova.onGreenSoft else nova.onPurpleSoft,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        val subMeta = buildList {
                            if (participant.nickname.isNotBlank() && !participant.isCurrentUser) add(participant.nickname)
                            if (participant.goalNote.isNotBlank()) add(participant.goalNote)
                        }.joinToString(" • ")
                        if (subMeta.isNotBlank()) {
                            Text(
                                text = subMeta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Cozy illuminated desk lamp badge
                    Surface(
                        shape = CircleShape,
                        color = if (isStudying) nova.goldSoft else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (isStudying) nova.goldAccent else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Lightbulb,
                                contentDescription = if (isStudying) "Desk lamp lit — studying" else "Desk lamp idle",
                                tint = if (isStudying) nova.onGoldSoft else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // Live desk telemetry strip (wraps gracefully on narrow 360dp phones)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusChipColors.first
                    ) {
                        Text(
                            text = "${participant.status.label} • ${participant.activeSubject}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = statusChipColors.second,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = nova.orangeAccent, modifier = Modifier.size(15.dp))
                            Text("${participant.streakDays}d", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = formatMinutesCompact(participant.periodStudiedMinutes),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = nova.skyAccent
                        )
                        Text(
                            text = "${participant.scorePoints} pts",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Session progress bar
                val target = participant.sessionTargetMin.coerceAtLeast(1)
                val ratio = (participant.sessionElapsedMin.toFloat() / target.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = if (participant.isCurrentUser) nova.greenAccent else nova.skyAccent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = if (isStudying) {
                            "Desk block: ${participant.sessionElapsedMin}/${target}m"
                        } else {
                            "Logged today/period: ${formatMinutesCompact(participant.periodStudiedMinutes)} • ${if (participant.isPseudoRival) "AI Simulation" else "Verified Focus"}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (participant.isCurrentUser) {
                    val btnBg = nova.actionSkyBg
                    val btnText = ensureReadableTextColor(nova.actionSkyText, btnBg)
                    DuoTactileButton(
                        onClick = onStartUserFocus,
                        containerColor = btnBg,
                        shadowColor = nova.actionSkyShadow,
                        contentColor = btnText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("battle_solo_focus_button")
                    ) {
                        Icon(if (isUserFocusRunning) Icons.Rounded.Timer else Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isUserFocusRunning) "Return to Active Focus Session" else "Start Focus at Your Desk",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else if (rivalProfile != null) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { onEditRival(rivalProfile) },
                            modifier = Modifier.testTag("edit_rival_${rivalProfile.id}")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit ${rivalProfile.displayName}", tint = nova.skyAccent)
                        }
                        IconButton(
                            onClick = { onTogglePauseRival(rivalProfile) },
                            modifier = Modifier.testTag("pause_rival_${rivalProfile.id}")
                        ) {
                            Icon(
                                imageVector = if (rivalProfile.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (rivalProfile.paused) "Resume ${rivalProfile.displayName}" else "Pause ${rivalProfile.displayName}",
                                tint = nova.orangeAccent
                            )
                        }
                        IconButton(
                            onClick = { onResetRivalHistory(rivalProfile) },
                            modifier = Modifier.testTag("reset_rival_${rivalProfile.id}")
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset history for ${rivalProfile.displayName}", tint = nova.purpleAccent)
                        }
                        IconButton(
                            onClick = { onToggleArchiveRival(rivalProfile) },
                            modifier = Modifier.testTag("archive_rival_${rivalProfile.id}")
                        ) {
                            Icon(
                                imageVector = if (rivalProfile.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                contentDescription = if (rivalProfile.archived) "Restore ${rivalProfile.displayName}" else "Archive ${rivalProfile.displayName}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onDeleteRival(rivalProfile) },
                            modifier = Modifier.testTag("delete_rival_${rivalProfile.id}")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${rivalProfile.displayName}", tint = nova.coralAccent)
                        }
                    }
                }
            }
        }
    }
}

fun formatMinutesCompact(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
