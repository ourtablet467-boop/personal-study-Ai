package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.LeaderboardTier
import com.example.ui.components.DuoCard
import com.example.ui.components.DuoIconBadge
import com.example.ui.components.DuoProgressBar
import com.example.ui.components.DuoStatPill
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.NovaGold
import com.example.ui.theme.NovaGoldSoft
import com.example.ui.theme.NovaGreen
import com.example.ui.theme.NovaGreenSoft
import com.example.ui.theme.NovaOrange
import com.example.ui.theme.NovaPurple
import com.example.ui.theme.NovaPurpleSoft
import com.example.ui.theme.NovaSky
import com.example.viewmodel.StudyDashboardData

@Composable
fun LeaderboardScreen(
    data: StudyDashboardData,
    modifier: Modifier = Modifier
) {
    val lang = AppLanguage.fromWire(data.profile.preferredLanguage)
    val strings = NovaStrings.get(lang)
    // Honest XP derived strictly from verified study minutes, completed topics, and saved XP
    val derivedXp = (data.profile.xpPoints.toInt() + data.totalStudiedMinutesThisWeek * 2 + data.completedTopicsCount * 20)
        .coerceAtLeast(0)
    val currentTier = LeaderboardTier.forXp(derivedXp)
    val nextTier = LeaderboardTier.entries.firstOrNull { it.minXp > derivedXp }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("leaderboard_screen"),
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
                    text = strings.leaderboardTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                DuoStatPill(
                    icon = Icons.Rounded.EmojiEvents,
                    value = currentTier.title,
                    tint = NovaGold
                )
            }

            DuoCard(borderColor = NovaGold) {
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
                    Surface(shape = RoundedCornerShape(10.dp), color = NovaPurpleSoft) {
                        Text(
                            text = "PART 4 Live",
                            style = MaterialTheme.typography.labelMedium,
                            color = NovaPurple,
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
                    fillColor = NovaGold,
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
                        tint = NovaGreen,
                        modifier = Modifier.weight(1f)
                    )
                    DuoStatPill(
                        icon = Icons.Rounded.LocalFireDepartment,
                        value = "${data.currentStreakDays}d",
                        label = "Streak",
                        tint = NovaOrange,
                        modifier = Modifier.weight(1f)
                    )
                    DuoStatPill(
                        icon = Icons.Rounded.AutoAwesome,
                        value = "$derivedXp",
                        label = "XP",
                        tint = NovaSky,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Text(
                text = "7-Tier League Ladder (No Fake Rivals)",
                style = MaterialTheme.typography.titleMedium
            )

            LeaderboardTier.entries.forEach { tier ->
                val isCurrent = tier == currentTier
                val tierAccent = when (tier) {
                    LeaderboardTier.IRON -> Color(0xFF788596)
                    LeaderboardTier.BRONZE -> Color(0xFFC67D3B)
                    LeaderboardTier.SILVER -> Color(0xFF94A3B8)
                    LeaderboardTier.GOLD -> NovaGold
                    LeaderboardTier.DIAMOND -> NovaSky
                    LeaderboardTier.PLATINUM -> NovaGreen
                    LeaderboardTier.INFINITY -> NovaPurple
                }
                DuoCard(
                    containerColor = if (isCurrent) NovaGoldSoft.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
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
                            backgroundColor = tierAccent.copy(alpha = 0.14f),
                            size = 40.dp,
                            iconSize = 22.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${tier.title} League",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${tier.badgeTag} • ${tier.minXp}+ verified XP",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isCurrent) {
                            Surface(shape = RoundedCornerShape(8.dp), color = NovaGreenSoft) {
                                Text(
                                    text = "YOU",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NovaGreen,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "PART 4 league",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
