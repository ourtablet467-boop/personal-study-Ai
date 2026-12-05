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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.ui.components.DuoCard
import com.example.ui.components.DuoIconBadge
import com.example.ui.components.DuoStatPill
import com.example.ui.components.DuoTactileButton
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaCharacter
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.NovaGold
import com.example.ui.theme.NovaOrange
import com.example.ui.theme.NovaOrangeSoft
import com.example.ui.theme.NovaPurple
import com.example.ui.theme.NovaPurpleSoft
import com.example.ui.theme.NovaSky
import com.example.ui.theme.NovaSkyShadow
import com.example.ui.theme.NovaSkySoft
import com.example.viewmodel.StudyDashboardData

@Composable
fun BattleScreen(
    data: StudyDashboardData,
    onOpenFocusHub: () -> Unit,
    onNovaTapped: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = AppLanguage.fromWire(data.profile.preferredLanguage)
    val strings = NovaStrings.get(lang)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("battle_screen"),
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
                    text = strings.battleTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                DuoStatPill(
                    icon = Icons.Rounded.Bolt,
                    value = "PART 4",
                    tint = NovaGold
                )
            }

            DuoCard(
                containerColor = MaterialTheme.colorScheme.surface,
                borderColor = NovaPurple
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_nova_battle_crest_1796463453346),
                    contentDescription = "NOVA Study Battle Crest",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NovaCharacter(
                        state = NovaAnimState.MOTIVATING,
                        size = 76.dp,
                        reducedMotion = data.profile.reducedMotionEnabled,
                        companionName = data.profile.companionName,
                        onTap = onNovaTapped
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = NovaPurpleSoft
                        ) {
                            Text(
                                text = if (lang == AppLanguage.BN) "PART 4-এ আসছে" else "Coming in PART 4",
                                style = MaterialTheme.typography.labelMedium,
                                color = NovaPurple,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = if (lang == AppLanguage.BN) {
                                "লাইভ YPT স্টাডি রুম ও ১v১ ফোকাস ব্যাটেল"
                            } else {
                                "YPT Study Rooms & 1v1 Sprints"
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (lang == AppLanguage.BN) {
                                "এখনই সোলো ফোকাস স্ট্রিকের মাধ্যমে আপনার বেস প্রস্তুত রাখুন।"
                            } else {
                                "Zero fake opponents — build real focus streaks today."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DuoCard(modifier = Modifier.weight(1f), contentPadding = 14.dp) {
                    DuoIconBadge(
                        icon = Icons.Rounded.SportsEsports,
                        tint = NovaOrange,
                        backgroundColor = NovaOrangeSoft
                    )
                    Text("1v1 Focus Duel", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Matched real-time study timer sprints.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DuoCard(modifier = Modifier.weight(1f), contentPadding = 14.dp) {
                    DuoIconBadge(
                        icon = Icons.Rounded.Groups,
                        tint = NovaSky,
                        backgroundColor = NovaSkySoft
                    )
                    Text("HSC Squad Rooms", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Silent YPT accountability desks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            DuoCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Your Verified Readiness",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${data.totalStudiedMinutesThisWeek}m studied this week • ${data.currentStreakDays}d streak",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DuoStatPill(
                        icon = Icons.Rounded.LocalFireDepartment,
                        value = "${data.currentStreakDays}d",
                        tint = NovaOrange
                    )
                }
                DuoTactileButton(
                    onClick = onOpenFocusHub,
                    containerColor = NovaSky,
                    shadowColor = NovaSkyShadow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("battle_solo_focus_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Text("  Train in Focus Studio", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
