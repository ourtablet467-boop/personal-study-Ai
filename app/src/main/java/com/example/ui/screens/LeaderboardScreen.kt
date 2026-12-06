package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.LeaderboardTier
import com.example.model.PseudoRivalProfile
import com.example.model.ReadingRoomFilter
import com.example.rivals.PseudoRivalSimulationEngine
import com.example.ui.components.DuoCard
import com.example.ui.components.DuoIconBadge
import com.example.ui.components.DuoProgressBar
import com.example.ui.components.DuoStatPill
import com.example.ui.components.RivalAvatarBadge
import com.example.ui.components.formatMinutesCompact
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.novaColors
import com.example.viewmodel.FocusSessionState
import com.example.viewmodel.StudyDashboardData

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeaderboardScreen(
    data: StudyDashboardData,
    modifier: Modifier = Modifier,
    pseudoRivals: List<PseudoRivalProfile> = emptyList(),
    focusState: FocusSessionState = FocusSessionState(),
    onNavigateToBattleRoom: () -> Unit = {}
) {
    val nova = MaterialTheme.novaColors
    val lang = AppLanguage.fromWire(data.profile.preferredLanguage)
    val strings = NovaStrings.get(lang)
    // Honest XP derived strictly from verified study minutes, completed topics, and saved XP
    val derivedXp = (data.profile.xpPoints.toInt() + data.totalStudiedMinutesThisWeek * 2 + data.completedTopicsCount * 20)
        .coerceAtLeast(0)
    val currentTier = LeaderboardTier.forXp(derivedXp)
    val nextTier = LeaderboardTier.entries.firstOrNull { it.minXp > derivedXp }

    // Segmented Views: 0 = Real User Rankings, 1 = My Pseudo Rivals, 2 = Real Study Groups
    var selectedSection by rememberSaveable { mutableIntStateOf(0) }
    var rivalPeriodFilter by rememberSaveable { mutableStateOf(ReadingRoomFilter.TODAY) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("leaderboard_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 920.dp)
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
                    text = strings.leaderboardTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                DuoStatPill(
                    icon = Icons.Rounded.EmojiEvents,
                    value = currentTier.title,
                    tint = nova.goldAccent
                )
            }

            // Strictly Separated Ranking Section Selector
            val sections = listOf(
                "Real User Rankings" to "leaderboard_tab_real",
                "My Pseudo Rivals" to "leaderboard_tab_rivals",
                "Real Study Groups" to "leaderboard_tab_groups"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                sections.forEachIndexed { idx, (label, tag) ->
                    val active = selectedSection == idx
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedSection = idx }
                            .testTag(tag),
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) {
                            if (idx == 1) nova.purpleSoft else nova.greenSoft
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = BorderStroke(
                            1.5.dp,
                            if (active) {
                                if (idx == 1) nova.purpleAccent else nova.greenAccent
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        )
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (active) {
                                if (idx == 1) nova.onPurpleSoft else nova.onGreenSoft
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            when (selectedSection) {
                // SECTION 0: Real User Rankings (Verified XP & 7-Tier League Ladder - strictly zero pseudo rivals)
                0 -> {
                    DuoCard(borderColor = nova.goldAccent) {
                        Image(
                            painter = painterResource(id = R.drawable.img_nova_trophy_1796463434195),
                            contentDescription = "NOVA League Trophy",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${data.profile.displayName} • ${currentTier.title} Tier",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = if (nextTier != null) {
                                        "$derivedXp XP • ${nextTier.minXp - derivedXp} XP to ${nextTier.title}"
                                    } else {
                                        "$derivedXp XP • Top Infinity Tier"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(shape = RoundedCornerShape(10.dp), color = nova.greenSoft) {
                                Text(
                                    text = "Verified Only",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = nova.onGreenSoft,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        val progressToNext = if (nextTier != null) {
                            val base = currentTier.minXp
                            val span = (nextTier.minXp - base).coerceAtLeast(1)
                            ((derivedXp - base).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                        DuoProgressBar(
                            progress = progressToNext,
                            fillColor = nova.goldAccent,
                            highlightColor = Color(0xFFFFE566)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DuoStatPill(
                                icon = Icons.Rounded.Timer,
                                value = "${data.totalStudiedMinutesThisWeek}m",
                                label = "Week",
                                tint = nova.greenAccent,
                                modifier = Modifier.weight(1f)
                            )
                            DuoStatPill(
                                icon = Icons.Rounded.LocalFireDepartment,
                                value = "${data.currentStreakDays}d",
                                label = "Streak",
                                tint = nova.orangeAccent,
                                modifier = Modifier.weight(1f)
                            )
                            DuoStatPill(
                                icon = Icons.Rounded.AutoAwesome,
                                value = "$derivedXp",
                                label = "XP",
                                tint = nova.skyAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = "7-Tier League Ladder (No Fake Rivals)",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("leaderboard_real_ladder")
                    )

                    LeaderboardTier.entries.forEach { tier ->
                        val isCurrent = tier == currentTier
                        val tierAccent = when (tier) {
                            LeaderboardTier.IRON -> if (nova.isDark) Color(0xFFA6B8CA) else Color(0xFF475569)
                            LeaderboardTier.BRONZE -> if (nova.isDark) Color(0xFFE59A54) else Color(0xFF8C490E)
                            LeaderboardTier.SILVER -> if (nova.isDark) Color(0xFFB8CADB) else Color(0xFF475A6E)
                            LeaderboardTier.GOLD -> nova.goldAccent
                            LeaderboardTier.DIAMOND -> nova.skyAccent
                            LeaderboardTier.PLATINUM -> nova.greenAccent
                            LeaderboardTier.INFINITY -> nova.purpleAccent
                        }
                        DuoCard(
                            containerColor = if (isCurrent) nova.goldSoft else MaterialTheme.colorScheme.surface,
                            borderColor = if (isCurrent) tierAccent else MaterialTheme.colorScheme.outlineVariant,
                            contentPadding = 12.dp,
                            bottomLipDp = if (isCurrent) 3.dp else 2.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DuoIconBadge(
                                    icon = if (derivedXp >= tier.minXp) Icons.Rounded.EmojiEvents else Icons.Rounded.Lock,
                                    tint = tierAccent,
                                    backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                                    size = 40.dp,
                                    iconSize = 22.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${tier.title} League",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isCurrent) nova.onGoldSoft else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${tier.badgeTag} • ${tier.minXp}+ verified XP",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isCurrent) nova.onGoldSoft else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isCurrent) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = nova.greenSoft) {
                                        Text(
                                            text = "YOU",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = nova.onGreenSoft,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Locked league tier",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // SECTION 1: My Pseudo Rivals (Private AI Simulation Ranking)
                1 -> {
                    DuoCard(borderColor = nova.purpleAccent) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DuoIconBadge(
                                icon = Icons.Rounded.Psychology,
                                tint = nova.purpleAccent,
                                backgroundColor = nova.purpleSoft
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Private Pseudo Rivals Standings",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Simulated competitors only. Never mixed with real human rankings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ReadingRoomFilter.TODAY,
                                ReadingRoomFilter.THIS_WEEK,
                                ReadingRoomFilter.OVERALL
                            ).forEach { f ->
                                FilterChip(
                                    selected = rivalPeriodFilter == f,
                                    onClick = { rivalPeriodFilter = f },
                                    label = { Text(f.label) }
                                )
                            }
                        }
                    }

                    val activeRivals = pseudoRivals.filter { !it.archived }
                    if (activeRivals.isEmpty()) {
                        DuoCard {
                            Text("No active pseudo rivals yet.", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Create custom simulated study peers or add 3 starters in the Battle Reading Room.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = onNavigateToBattleRoom) {
                                Text("Open Reading Room")
                            }
                        }
                    } else {
                        val standings = remember(data, pseudoRivals, rivalPeriodFilter, focusState) {
                            PseudoRivalSimulationEngine.buildReadingRoomParticipants(
                                data = data,
                                rivals = pseudoRivals,
                                filter = rivalPeriodFilter,
                                isUserFocusing = focusState.isActive && focusState.isRunning,
                                activeFocusSubject = focusState.subjectName,
                                activeFocusElapsedMin = (focusState.elapsedSeconds / 60L).toInt(),
                                activeFocusTargetMin = focusState.targetMinutes
                            )
                        }
                        standings.forEach { entry ->
                            DuoCard(
                                containerColor = if (entry.isCurrentUser) nova.greenSoft else MaterialTheme.colorScheme.surface,
                                borderColor = if (entry.isCurrentUser) nova.greenAccent else MaterialTheme.colorScheme.outlineVariant,
                                contentPadding = 12.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "#${entry.rank}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = when {
                                            entry.isCurrentUser -> nova.onGreenSoft
                                            entry.rank == 1 -> nova.goldAccent
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    RivalAvatarBadge(
                                        style = entry.avatarStyle,
                                        themeIndex = entry.colorThemeIndex,
                                        status = entry.status,
                                        size = 40.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = entry.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (entry.isCurrentUser) nova.onGreenSoft else MaterialTheme.colorScheme.onSurface
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (entry.isCurrentUser) nova.greenSoft else nova.purpleSoft,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (entry.isCurrentUser) nova.greenAccent else nova.purpleAccent
                                                )
                                            ) {
                                                Text(
                                                    text = if (entry.isCurrentUser) "YOU" else "PSEUDO RIVAL",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (entry.isCurrentUser) nova.onGreenSoft else nova.onPurpleSoft,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${formatMinutesCompact(entry.periodStudiedMinutes)} • ${entry.streakDays}d streak",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (entry.isCurrentUser) nova.onGreenSoft else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "${entry.scorePoints} pts",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (entry.isCurrentUser) nova.onGreenSoft else nova.skyAccent
                                    )
                                }
                            }
                        }
                    }
                }

                // SECTION 2: Real Study Groups (Honest Empty State — zero fake cohorts/humans)
                else -> {
                    DuoCard(borderColor = nova.skyAccent) {
                        DuoIconBadge(
                            icon = Icons.Rounded.Groups,
                            tint = nova.skyAccent,
                            backgroundColor = nova.skySoft
                        )
                        Text(
                            text = "Real Study Groups",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "You haven't joined any real-human study group yet. Invite-only HSC cohorts connect here once shared groups are created — NOVA never fabricates fake real users.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = nova.greenAccent, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Meanwhile, you can practice against your private AI-simulated Pseudo Rivals in the Battle Reading Room.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(onClick = onNavigateToBattleRoom) {
                            Text("Go to Battle Reading Room")
                        }
                    }
                }
            }
        }
    }
}
