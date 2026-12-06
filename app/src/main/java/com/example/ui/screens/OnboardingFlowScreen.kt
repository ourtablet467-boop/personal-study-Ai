package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.AccountabilityMode
import com.example.model.AppLanguage
import com.example.model.OnboardingSubmission
import com.example.model.UserProfile
import com.example.ui.components.DuoCard
import com.example.ui.components.DuoProgressBar
import com.example.ui.components.DuoStatPill
import com.example.ui.components.DuoTactileButton
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaCharacter
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.novaColors
import kotlin.math.roundToInt

private val BD_BOARDS = listOf(
    "Dhaka", "Rajshahi", "Chattogram", "Cumilla", "Sylhet", "Jessore", "Dinajpur", "Barishal", "Mymensingh"
)

private val HSC_SCIENCE_SUBJECTS = listOf(
    "Physics", "Chemistry", "Higher Math", "Biology", "ICT", "Bangla & English"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingFlowScreen(
    profile: UserProfile,
    onComplete: (OnboardingSubmission) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var displayName by rememberSaveable { mutableStateOf(profile.displayName.takeIf { it != "Learner" } ?: "") }
    var board by rememberSaveable { mutableStateOf(profile.educationBoard.ifBlank { "Dhaka" }) }
    var collegeName by rememberSaveable { mutableStateOf(profile.collegeName) }
    var mainTarget by rememberSaveable { mutableStateOf(profile.mainAcademicTarget.ifBlank { "HSC 2027 Golden A+" }) }
    var admissionGoal by rememberSaveable { mutableStateOf(profile.admissionGoal) }
    var scheduleSummary by rememberSaveable { mutableStateOf(profile.collegeScheduleSummary.ifBlank { "Sun-Thu 8:00 AM - 1:30 PM" }) }
    var dailyMinutes by rememberSaveable { mutableFloatStateOf(profile.dailyTargetMinutes.toFloat().coerceIn(60f, 360f)) }
    var weeklyHours by rememberSaveable { mutableFloatStateOf(profile.weeklyTargetHours.toFloat().coerceIn(7f, 56f)) }
    var language by rememberSaveable { mutableStateOf(AppLanguage.fromWire(profile.preferredLanguage)) }
    var accountabilityMode by rememberSaveable { mutableStateOf(AccountabilityMode.fromWire(profile.accountabilityMode)) }
    var selectedSubjects by remember { mutableStateOf(setOf("Physics", "Chemistry", "Higher Math", "Biology")) }

    val strings = NovaStrings.get(language)
    val totalSteps = 6

    BackHandler(enabled = step > 0) {
        step = (step - 1).coerceAtLeast(0)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("onboarding_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top step progress bar + skip action
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (step > 0) {
                    IconButton(
                        onClick = { step-- },
                        modifier = Modifier.testTag("onboarding_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
                DuoProgressBar(
                    progress = (step + 1).toFloat() / totalSteps.toFloat(),
                    modifier = Modifier.weight(1f),
                    height = 14.dp
                )
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text(strings.skipBtn, fontWeight = FontWeight.Bold)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (step) {
                    0 -> {
                        Spacer(modifier = Modifier.height(6.dp))
                        NovaCharacter(
                            state = NovaAnimState.WELCOME_BACK,
                            size = 168.dp,
                            reducedMotion = profile.reducedMotionEnabled,
                            companionName = "NOVA",
                            modifier = Modifier.testTag("onboarding_nova_mascot")
                        )
                        val nova = MaterialTheme.novaColors
                        DuoStatPill(
                            icon = Icons.Rounded.School,
                            value = "HSC 2027 • Science • BD",
                            tint = nova.greenAccent,
                            containerColor = nova.greenSoft
                        )
                        Text(
                            text = if (language == AppLanguage.BN) "স্বাগতম! আমি NOVA" else "Meet NOVA",
                            style = MaterialTheme.typography.headlineLarge,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (language == AppLanguage.BN) {
                                "বাংলাদেশ HSC ২০২৭ বিজ্ঞান বিভাগের ব্যক্তিগত পড়াশোনার সঙ্গী।"
                            } else {
                                "Your strict, playful study partner built for HSC Science 2027."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        DuoCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Translate, contentDescription = null, tint = nova.skyAccent)
                                Text(
                                    text = if (language == AppLanguage.BN) "ভাষা বেছে নিন" else "Choose Language",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AppLanguage.entries.forEach { lang ->
                                    val selected = language == lang
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { language = lang }
                                            .testTag("onboarding_lang_${lang.code}"),
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) nova.greenSoft else MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(
                                            2.dp,
                                            if (selected) nova.greenAccent else MaterialTheme.colorScheme.outlineVariant
                                        )
                                    ) {
                                        Text(
                                            text = lang.displayLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (selected) nova.onGreenSoft else MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        NovaCharacter(
                            state = NovaAnimState.GREETING,
                            size = 112.dp,
                            reducedMotion = profile.reducedMotionEnabled,
                            companionName = "NOVA"
                        )
                        Text(
                            text = if (language == AppLanguage.BN) "একাডেমিক পরিচয়" else "Academic Identity",
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                        DuoCard(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { if (it.length <= 60) displayName = it },
                                label = { Text(if (language == AppLanguage.BN) "আপনার নাম" else "Your Name") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_name_input"),
                                shape = MaterialTheme.shapes.medium
                            )
                            OutlinedTextField(
                                value = collegeName,
                                onValueChange = { if (it.length <= 120) collegeName = it },
                                label = { Text(if (language == AppLanguage.BN) "কলেজের নাম (ঐচ্ছিক)" else "College Name (optional)") },
                                placeholder = { Text("e.g., Notre Dame / Viqarunnisa / Dhaka College") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_college_input"),
                                shape = MaterialTheme.shapes.medium
                            )
                            Text(
                                text = if (language == AppLanguage.BN) "শিক্ষা বোর্ড" else "Education Board",
                                style = MaterialTheme.typography.titleSmall
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BD_BOARDS.forEach { b ->
                                    FilterChip(
                                        selected = board == b,
                                        onClick = { board = b },
                                        label = { Text(b) }
                                    )
                                }
                            }
                        }
                    }

                    2 -> {
                        NovaCharacter(
                            state = NovaAnimState.PROUD,
                            size = 108.dp,
                            reducedMotion = profile.reducedMotionEnabled,
                            companionName = "NOVA"
                        )
                        Text(
                            text = if (language == AppLanguage.BN) "লক্ষ্য ও বিষয়সমূহ" else "Targets & Subjects",
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                        DuoCard(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = mainTarget,
                                onValueChange = { if (it.length <= 120) mainTarget = it },
                                label = { Text(if (language == AppLanguage.BN) "মূল লক্ষ্য (HSC ২০২৭)" else "Main HSC 2027 Goal") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium
                            )
                            OutlinedTextField(
                                value = admissionGoal,
                                onValueChange = { if (it.length <= 120) admissionGoal = it },
                                label = { Text(if (language == AppLanguage.BN) "ভর্তি পরীক্ষার স্বপ্ন" else "Admission Goal (BUET / Medical / DU KA)") },
                                placeholder = { Text("e.g., BUET CSE / Dhaka Medical / DU KA") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_admission_input"),
                                shape = MaterialTheme.shapes.medium
                            )
                            Text(
                                text = if (language == AppLanguage.BN) "বিজ্ঞানের বিষয় যুক্ত করুন" else "Add Science Subjects to Planner",
                                style = MaterialTheme.typography.titleSmall
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                HSC_SCIENCE_SUBJECTS.forEach { subj ->
                                    val active = subj in selectedSubjects
                                    FilterChip(
                                        selected = active,
                                        onClick = {
                                            selectedSubjects = if (active) selectedSubjects - subj else selectedSubjects + subj
                                        },
                                        label = { Text(subj) }
                                    )
                                }
                            }
                        }
                    }

                    3 -> {
                        NovaCharacter(
                            state = NovaAnimState.STUDYING,
                            size = 108.dp,
                            reducedMotion = profile.reducedMotionEnabled,
                            companionName = "NOVA"
                        )
                        Text(
                            text = if (language == AppLanguage.BN) "সময়সূচি ও টার্গেট" else "Daily Routine & Targets",
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                        val novaStep3 = MaterialTheme.novaColors
                        DuoCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = novaStep3.skyAccent)
                                Text(
                                    text = if (language == AppLanguage.BN) "কলেজ ও কোচিং সময়" else "College & Coaching Hours",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            OutlinedTextField(
                                value = scheduleSummary,
                                onValueChange = { if (it.length <= 180) scheduleSummary = it },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(if (language == AppLanguage.BN) "দৈনিক পড়ার লক্ষ্য" else "Daily study target", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${dailyMinutes.roundToInt()} min/day",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = novaStep3.greenAccent
                                )
                            }
                            Slider(
                                value = dailyMinutes,
                                onValueChange = { dailyMinutes = (it / 15f).roundToInt() * 15f },
                                valueRange = 60f..360f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(if (language == AppLanguage.BN) "সাপ্তাহিক লক্ষ্য" else "Weekly target", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${weeklyHours.roundToInt()} hrs/week",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = novaStep3.skyAccent
                                )
                            }
                            Slider(
                                value = weeklyHours,
                                onValueChange = { weeklyHours = it.roundToInt().toFloat() },
                                valueRange = 7f..56f
                            )
                        }
                    }

                    4 -> {
                        val novaMode = MaterialTheme.novaColors
                        NovaCharacter(
                            state = when (accountabilityMode) {
                                AccountabilityMode.BALANCED -> NovaAnimState.MOTIVATING
                                AccountabilityMode.STRICT -> NovaAnimState.SUSPICIOUS
                                AccountabilityMode.VERY_STRICT -> NovaAnimState.SIDE_EYE
                            },
                            size = 116.dp,
                            reducedMotion = profile.reducedMotionEnabled,
                            companionName = "NOVA"
                        )
                        Text(
                            text = if (language == AppLanguage.BN) "NOVA-এর জবাবদিহিতা মোড" else "Accountability Mode",
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                        AccountabilityMode.entries.forEach { mode ->
                            val selected = accountabilityMode == mode
                            val accent = when (mode) {
                                AccountabilityMode.BALANCED -> novaMode.skyAccent
                                AccountabilityMode.STRICT -> novaMode.orangeAccent
                                AccountabilityMode.VERY_STRICT -> novaMode.coralAccent
                            }
                            val bgTint = when (mode) {
                                AccountabilityMode.BALANCED -> novaMode.skySoft
                                AccountabilityMode.STRICT -> novaMode.orangeSoft
                                AccountabilityMode.VERY_STRICT -> novaMode.coralSoft
                            }
                            DuoCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_mode_${mode.name}"),
                                containerColor = if (selected) bgTint.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surface,
                                borderColor = if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
                                onClick = { accountabilityMode = mode }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (language == AppLanguage.BN) mode.bnLabel else mode.label,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = mode.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (selected) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accent)
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val novaDone = MaterialTheme.novaColors
                        NovaCharacter(
                            state = NovaAnimState.CELEBRATING,
                            size = 152.dp,
                            reducedMotion = profile.reducedMotionEnabled,
                            companionName = "NOVA"
                        )
                        Text(
                            text = if (language == AppLanguage.BN) "সব প্রস্তুত!" else "All Set for HSC 2027!",
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                        DuoCard(modifier = Modifier.fillMaxWidth()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DuoStatPill(
                                    icon = Icons.Rounded.School,
                                    value = "$board Board",
                                    tint = novaDone.greenAccent
                                )
                                DuoStatPill(
                                    icon = Icons.Rounded.Bolt,
                                    value = "${dailyMinutes.roundToInt()}m/day",
                                    tint = novaDone.goldAccent
                                )
                                DuoStatPill(
                                    icon = Icons.Rounded.AutoAwesome,
                                    value = accountabilityMode.label,
                                    tint = novaDone.purpleAccent
                                )
                            }
                            Text(
                                text = listOfNotNull(
                                    displayName.ifBlank { "HSC Scholar" },
                                    collegeName.takeIf { it.isNotBlank() },
                                    mainTarget.takeIf { it.isNotBlank() },
                                    admissionGoal.takeIf { it.isNotBlank() }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            val novaBtn = MaterialTheme.novaColors
            DuoTactileButton(
                onClick = {
                    if (step < totalSteps - 1) {
                        step++
                    } else {
                        onComplete(
                            OnboardingSubmission(
                                displayName = displayName.ifBlank { profile.displayName.ifBlank { "HSC Scholar" } },
                                educationBoard = board,
                                collegeName = collegeName,
                                examYear = 2027,
                                mainAcademicTarget = mainTarget,
                                admissionGoal = admissionGoal,
                                collegeScheduleSummary = scheduleSummary,
                                dailyTargetMinutes = dailyMinutes.roundToInt(),
                                weeklyTargetHours = weeklyHours.roundToInt(),
                                preferredLanguage = language,
                                accountabilityMode = accountabilityMode,
                                focusSubjectHints = selectedSubjects.toList()
                            )
                        )
                    }
                },
                containerColor = novaBtn.actionGreenBg,
                shadowColor = novaBtn.actionGreenShadow,
                contentColor = novaBtn.actionGreenText,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_next_button")
            ) {
                Text(
                    text = if (step < totalSteps - 1) strings.continueBtn else strings.finishSetupBtn,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}
