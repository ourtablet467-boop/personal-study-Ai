package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.DisciplineTrendReport
import com.example.core.ThirtyDayPoint
import com.example.core.TrendDirection
import com.example.model.ActivityEventSource
import com.example.model.FocusOutcome
import com.example.model.StudySubject
import com.example.ui.components.NovaAnimState
import com.example.ui.components.NovaCharacter
import com.example.ui.components.NovaReactionState
import com.example.ui.components.SectionHeader
import com.example.ui.components.SproutCard
import com.example.ui.components.SubjectColorDot
import com.example.ui.components.subjectColorAt
import com.example.viewmodel.DayConsistencyPoint
import com.example.viewmodel.PlatformStatusSnapshot
import com.example.viewmodel.StudyDashboardData
import com.example.viewmodel.SubjectProgressSummary
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun ProgressScreen(
    data: StudyDashboardData,
    platformStatus: PlatformStatusSnapshot,
    onLogManualSession: (String, String, String, Int, Int, FocusOutcome, String) -> Unit,
    modifier: Modifier = Modifier,
    novaReactionState: NovaReactionState = NovaReactionState(activeState = NovaAnimState.IDLE),
    onNovaTapped: () -> Unit = {}
) {
    var showLogDialog by remember { mutableStateOf(false) }
    var timelineFilter by remember { mutableStateOf("ALL") }
    var selectedPeriod by remember { mutableStateOf("WEEK") }

    val periodMinutes = remember(data, selectedPeriod) {
        when (selectedPeriod) {
            "DAY" -> data.todayStudiedMinutes
            "WEEK" -> data.totalStudiedMinutesThisWeek
            "MONTH" -> data.analytics.thirtyDayPoints.sumOf { it.studiedMinutes }
            else -> (data.studyLogs.sumOf { it.effectiveStudySeconds() } / 60L).toInt()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("statistics_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 780.dp
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .widthIn(max = 1120.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Statistics",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${formatMinutesCompact(periodMinutes)} total (${selectedPeriod.lowercase()}) • Verified focus, manual logs & cross-device telemetry.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Button(
                    onClick = { showLogDialog = true },
                    modifier = Modifier.testTag("log_manual_session_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Log Session")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("DAY" to "Day", "WEEK" to "Week", "MONTH" to "Month", "YEAR" to "Year").forEach { (key, label) ->
                    FilterChip(
                        selected = selectedPeriod == key,
                        onClick = { selectedPeriod = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("stats_period_$key")
                    )
                }
            }

            if (!platformStatus.hasUsagePermission || !data.profile.activityMonitorHookEnabled || platformStatus.isMonitoringPaused) {
                val bannerText = when {
                    !data.profile.activityMonitorHookEnabled ->
                        "Android foreground activity monitoring is turned off. Only verified focus timer sprints, manual logs, and any synced desktop/browser events are shown."
                    !platformStatus.hasUsagePermission ->
                        "Android Usage Access permission is not granted yet. Enable it in Settings to collect verified device usage."
                    else ->
                        "Android activity monitoring is currently paused."
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    KpiStatTile(
                        icon = Icons.Rounded.Timer,
                        label = "Week (${formatMinutesCompact(data.analytics.verifiedStudyMinutesWeek)} timer • ${formatMinutesCompact(data.analytics.manualStudyMinutesWeek)} manual)",
                        value = formatMinutesCompact(data.totalStudiedMinutesThisWeek),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1.2f)
                    )
                    KpiStatTile(
                        icon = Icons.Rounded.CheckCircle,
                        label = "Completed Targets",
                        value = "${data.completedTopicsCount} / ${data.totalTopicsCount}",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(0.9f)
                    )
                    KpiStatTile(
                        icon = Icons.Rounded.NotificationsOff,
                        label = "Distractions (${data.analytics.deviceDistractionMinutesWeek}m device)",
                        value = "${data.totalDistractionMinutesThisWeek + data.analytics.deviceDistractionMinutesWeek}m",
                        accent = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatTile(
                        icon = Icons.Rounded.LocalFireDepartment,
                        label = "Active Streak",
                        value = "${data.currentStreakDays}d",
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(0.8f)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        KpiStatTile(
                            icon = Icons.Rounded.Timer,
                            label = "Studied Week",
                            value = formatMinutesCompact(data.totalStudiedMinutesThisWeek),
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatTile(
                            icon = Icons.Rounded.CheckCircle,
                            label = "Targets Done",
                            value = "${data.completedTopicsCount}/${data.totalTopicsCount}",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        KpiStatTile(
                            icon = Icons.Rounded.NotificationsOff,
                            label = "Distractions",
                            value = "${data.totalDistractionMinutesThisWeek + data.analytics.deviceDistractionMinutesWeek}m",
                            accent = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatTile(
                            icon = Icons.Rounded.LocalFireDepartment,
                            label = "Streak",
                            value = "${data.currentStreakDays}d",
                            accent = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            DisciplineTrendCard(
                trend = data.analytics.trendReport,
                companionName = data.profile.companionName,
                reducedMotion = data.profile.reducedMotionEnabled,
                novaReactionState = novaReactionState,
                onNovaTapped = onNovaTapped
            )

            ThirtyDayPerformanceCard(
                points = data.analytics.thirtyDayPoints,
                dailyTargetMinutes = data.todayTargetMinutes
            )

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1.05f),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        PlannedVsActualCard(subjectProgress = data.subjectProgress)
                        WeeklyConsistencyCard(
                            consistency = data.weeklyConsistency,
                            dailyTargetMinutes = data.todayTargetMinutes
                        )
                    }
                    ActivityTimelineCard(
                        data = data,
                        selectedFilter = timelineFilter,
                        onSelectFilter = { timelineFilter = it },
                        modifier = Modifier.weight(0.95f)
                    )
                }
            } else {
                PlannedVsActualCard(subjectProgress = data.subjectProgress)
                WeeklyConsistencyCard(
                    consistency = data.weeklyConsistency,
                    dailyTargetMinutes = data.todayTargetMinutes
                )
                ActivityTimelineCard(
                    data = data,
                    selectedFilter = timelineFilter,
                    onSelectFilter = { timelineFilter = it },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showLogDialog) {
        LogManualSessionDialog(
            subjects = data.subjects,
            onDismiss = { showLogDialog = false },
            onConfirm = { subId, subName, topic, studied, distracted, outcome, note ->
                onLogManualSession(subId, subName, topic, studied, distracted, outcome, note)
                showLogDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DisciplineTrendCard(
    trend: DisciplineTrendReport,
    companionName: String,
    reducedMotion: Boolean,
    novaReactionState: NovaReactionState,
    onNovaTapped: () -> Unit
) {
    val badgeColor = when (trend.trendDirection) {
        TrendDirection.IMPROVING -> MaterialTheme.colorScheme.primaryContainer
        TrendDirection.STEADY -> MaterialTheme.colorScheme.secondaryContainer
        TrendDirection.SLIPPING -> MaterialTheme.colorScheme.errorContainer
        TrendDirection.NO_DATA -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeTextColor = when (trend.trendDirection) {
        TrendDirection.IMPROVING -> MaterialTheme.colorScheme.onPrimaryContainer
        TrendDirection.STEADY -> MaterialTheme.colorScheme.onSecondaryContainer
        TrendDirection.SLIPPING -> MaterialTheme.colorScheme.onErrorContainer
        TrendDirection.NO_DATA -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val trendNovaState = if (novaReactionState.isTransient) {
        novaReactionState.activeState
    } else {
        when (trend.trendDirection) {
            TrendDirection.IMPROVING -> NovaAnimState.CELEBRATING
            TrendDirection.STEADY -> NovaAnimState.MOTIVATING
            TrendDirection.SLIPPING -> if (trend.consecutiveMissedTargetDays >= 2) NovaAnimState.DISAPPOINTED else NovaAnimState.MOTIVATING
            TrendDirection.NO_DATA -> NovaAnimState.GREETING
        }
    }
    val trendNovaNote = if (novaReactionState.isTransient && novaReactionState.caption.isNotBlank()) {
        novaReactionState.caption
    } else {
        when (trend.trendDirection) {
            TrendDirection.IMPROVING -> "$companionName: 7-day discipline is rising. Keep stacking consistent blocks."
            TrendDirection.STEADY -> "$companionName: Steady rhythm this week — one extra sprint pushes you higher."
            TrendDirection.SLIPPING -> "$companionName: Pace dipped vs last week. Pick one lagging subject for a 20m reset."
            TrendDirection.NO_DATA -> "$companionName: Log your first focus sprint to start tracking real progress."
        }
    }

    SproutCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NovaCharacter(
                    state = trendNovaState,
                    size = 64.dp,
                    reducedMotion = reducedMotion,
                    companionName = companionName,
                    reactionKey = novaReactionState.reactionKey,
                    onTap = onNovaTapped,
                    modifier = Modifier.testTag("progress_nova_mascot")
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SectionHeader(
                        title = "Discipline & Consistency Trajectory",
                        subtitle = "Comparing last 7 days (${formatMinutesCompact(trend.recent7DayMinutes)}) vs prior 7 days (${formatMinutesCompact(trend.prior7DayMinutes)})"
                    )
                    Text(
                        text = trendNovaNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(shape = MaterialTheme.shapes.small, color = badgeColor) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = badgeTextColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = trend.trendDirection.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = badgeTextColor
                    )
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TrendPill("7d Target Hit Rate", "${trend.consistency7DayPercent}%")
            TrendPill("30d Target Hit Rate", "${trend.consistency30DayPercent}%")
            TrendPill(
                "Week-over-Week",
                if (trend.weeklyDeltaPercent >= 0) "+${trend.weeklyDeltaPercent}%" else "${trend.weeklyDeltaPercent}%"
            )
            TrendPill("Setback Recoveries", "${trend.recoveryCountAfterSetbacks}")
            if (trend.consecutiveMissedTargetDays > 0) {
                TrendPill("Missed Streak", "${trend.consecutiveMissedTargetDays}d", isWarning = true)
            }
        }

        if (trend.laggingSubjects.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Subjects Falling Behind Weekly Pace",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    trend.laggingSubjects.take(3).forEach { deficit ->
                        Text(
                            text = "• ${deficit.subjectName}: ${formatMinutesCompact(deficit.actualWeeklyMinutes)} logged vs ${formatMinutesCompact(deficit.plannedWeeklyMinutes)} weekly plan (-${deficit.deficitMinutes}m behind pace)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendPill(label: String, value: String, isWarning: Boolean = false) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (isWarning) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = if (isWarning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isWarning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ThirtyDayPerformanceCard(
    points: List<ThirtyDayPoint>,
    dailyTargetMinutes: Int
) {
    SproutCard {
        val total30Min = points.sumOf { it.studiedMinutes }
        val activeDays30 = points.count { it.studiedMinutes > 0 }
        SectionHeader(
            title = "30-Day Study Performance",
            subtitle = "${formatMinutesCompact(total30Min)} logged across $activeDays30 active days • Dashed line: ${dailyTargetMinutes}m target"
        )

        val maxVal = max(
            dailyTargetMinutes,
            points.maxOfOrNull { it.studiedMinutes } ?: 0
        ).coerceAtLeast(30)

        val primaryColor = MaterialTheme.colorScheme.primary
        val manualColor = MaterialTheme.colorScheme.tertiary
        val trackColor = MaterialTheme.colorScheme.surfaceVariant
        val targetLineColor = MaterialTheme.colorScheme.error

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                val count = points.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.62f).coerceIn(3.dp.toPx(), 16.dp.toPx())
                val chartHeight = size.height

                val targetY = chartHeight * (1f - (dailyTargetMinutes.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f))
                drawLine(
                    color = targetLineColor.copy(alpha = 0.65f),
                    start = Offset(0f, targetY),
                    end = Offset(size.width, targetY),
                    strokeWidth = 1.8.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )

                points.forEachIndexed { index, point ->
                    val left = slotWidth * index + (slotWidth - barWidth) / 2f
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, chartHeight),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    if (point.studiedMinutes > 0) {
                        val totalRatio = (point.studiedMinutes.toFloat() / maxVal.toFloat()).coerceIn(0.04f, 1f)
                        val barH = chartHeight * totalRatio
                        val barColor = if (point.verifiedFocusMinutes > 0) primaryColor else manualColor
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, chartHeight - barH),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
            }

            if (points.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = points.first().shortDateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = points[points.size / 2].shortDateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Today (${points.last().shortDateLabel})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun KpiStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    SproutCard(modifier = modifier, contentPadding = 16.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = accent.copy(alpha = 0.12f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp)
                )
            }
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PlannedVsActualCard(subjectProgress: List<SubjectProgressSummary>) {
    SproutCard {
        SectionHeader(
            title = "Planned vs Actual Time",
            subtitle = "Weekly target vs recorded study minutes by subject"
        )

        if (subjectProgress.isEmpty()) {
            EmptyChartNote(
                text = "Add subjects in Weekly Plan and record focus sessions to compare planned vs actual hours."
            )
        } else {
            val maxMinutes = subjectProgress.maxOf {
                max(it.plannedWeeklyMinutes, it.actualWeeklyMinutes)
            }.coerceAtLeast(60)
            val trackColor = MaterialTheme.colorScheme.surfaceVariant

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                subjectProgress.forEach { item ->
                    val subjectColor = subjectColorAt(item.subject.colorIndex)
                    val plannedFraction = item.plannedWeeklyMinutes.toFloat() / maxMinutes.toFloat()
                    val actualFraction = item.actualWeeklyMinutes.toFloat() / maxMinutes.toFloat()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SubjectColorDot(colorIndex = item.subject.colorIndex, size = 10.dp)
                                Text(
                                    text = item.subject.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Text(
                                text = "${formatMinutesCompact(item.actualWeeklyMinutes)} / ${formatMinutesCompact(item.plannedWeeklyMinutes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp)
                        ) {
                            val barH = 7.dp.toPx()
                            val gap = 4.dp.toPx()
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(0f, 0f),
                                size = Size(size.width * plannedFraction.coerceIn(0.03f, 1f), barH),
                                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                            )
                            if (item.actualWeeklyMinutes > 0) {
                                drawRoundRect(
                                    color = subjectColor,
                                    topLeft = Offset(0f, barH + gap),
                                    size = Size(size.width * actualFraction.coerceIn(0.03f, 1f), barH),
                                    cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyConsistencyCard(
    consistency: List<DayConsistencyPoint>,
    dailyTargetMinutes: Int
) {
    SproutCard {
        SectionHeader(
            title = "Weekly Consistency",
            subtitle = "Daily study minutes vs ${dailyTargetMinutes}m target"
        )

        val maxVal = max(
            dailyTargetMinutes,
            consistency.maxOfOrNull { it.studiedMinutes } ?: 0
        ).coerceAtLeast(30)

        val primaryColor = MaterialTheme.colorScheme.primary
        val trackColor = MaterialTheme.colorScheme.surfaceVariant
        val targetLineColor = MaterialTheme.colorScheme.tertiary

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                val count = consistency.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.44f).coerceAtMost(36.dp.toPx())
                val chartHeight = size.height

                val targetY = chartHeight * (1f - (dailyTargetMinutes.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f))
                drawLine(
                    color = targetLineColor.copy(alpha = 0.75f),
                    start = Offset(0f, targetY),
                    end = Offset(size.width, targetY),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                )

                consistency.forEachIndexed { index, point ->
                    val left = slotWidth * index + (slotWidth - barWidth) / 2f
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, chartHeight),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                    if (point.studiedMinutes > 0) {
                        val ratio = (point.studiedMinutes.toFloat() / maxVal.toFloat()).coerceIn(0.05f, 1f)
                        val barH = chartHeight * ratio
                        drawRoundRect(
                            color = primaryColor,
                            topLeft = Offset(left, chartHeight - barH),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                consistency.forEach { point ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = point.day.shortLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${point.studiedMinutes}m",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityTimelineCard(
    data: StudyDashboardData,
    selectedFilter: String,
    onSelectFilter: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val displayed = when (selectedFilter) {
        "VERIFIED" -> data.analytics.timeline.filter { it.isVerified }
        "MANUAL" -> data.analytics.timeline.filter { it.source == ActivityEventSource.MANUAL }
        "SETBACKS" -> data.analytics.timeline.filter {
            it.categoryLabel == "Distraction" || it.categoryLabel == "Blocked" ||
                it.subtitle.contains("Setback") || it.subtitle.contains("Interrupted")
        }
        else -> data.analytics.timeline
    }

    SproutCard(modifier = modifier) {
        SectionHeader(
            title = "Cross-Device Timeline & Setbacks",
            subtitle = "${data.studyLogs.size} study logs • ${data.activityEvents.size} synced device/browser events"
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedFilter == "ALL",
                onClick = { onSelectFilter("ALL") },
                label = { Text("All") }
            )
            FilterChip(
                selected = selectedFilter == "VERIFIED",
                onClick = { onSelectFilter("VERIFIED") },
                label = { Text("Verified") }
            )
            FilterChip(
                selected = selectedFilter == "MANUAL",
                onClick = { onSelectFilter("MANUAL") },
                label = { Text("Manual") }
            )
            FilterChip(
                selected = selectedFilter == "SETBACKS",
                onClick = { onSelectFilter("SETBACKS") },
                label = { Text("Setbacks") }
            )
        }

        if (displayed.isEmpty()) {
            EmptyChartNote(
                text = "No matching activity records yet. Start a Focus sprint, log a session, or enable monitoring."
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                displayed.take(18).forEach { item ->
                    val isWarning = item.categoryLabel == "Distraction" || item.categoryLabel == "Blocked" ||
                        item.subtitle.contains("Setback")
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = if (isWarning) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isWarning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = if (item.isVerified) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    }
                                ) {
                                    Text(
                                        text = item.source.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isVerified) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            val durMin = item.durationSeconds / 60L
                            val durLabel = if (durMin > 0L) "${durMin}m" else "${item.durationSeconds}s"
                            Text(
                                text = "${item.dateKey} • $durLabel • ${item.subtitle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isWarning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChartNote(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Insights,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogManualSessionDialog(
    subjects: List<StudySubject>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Int, Int, FocusOutcome, String) -> Unit
) {
    var selectedSubject by remember { mutableStateOf(subjects.firstOrNull()) }
    var subjectMenuExpanded by remember { mutableStateOf(false) }
    var customSubjectName by remember { mutableStateOf("General Study") }
    var topicTitle by remember { mutableStateOf("") }
    var studiedSlider by remember { mutableFloatStateOf(30f) }
    var distractionSlider by remember { mutableFloatStateOf(0f) }
    var selectedOutcome by remember { mutableStateOf(FocusOutcome.COMPLETED) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Manual Session") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (subjects.isNotEmpty()) {
                    Column {
                        OutlinedButton(
                            onClick = { subjectMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(selectedSubject?.name ?: "Select Subject")
                        }
                        DropdownMenu(
                            expanded = subjectMenuExpanded,
                            onDismissRequest = { subjectMenuExpanded = false }
                        ) {
                            subjects.forEach { sub ->
                                DropdownMenuItem(
                                    text = { Text(sub.name) },
                                    onClick = {
                                        selectedSubject = sub
                                        subjectMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = customSubjectName,
                        onValueChange = { if (it.length <= 80) customSubjectName = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = topicTitle,
                    onValueChange = { if (it.length <= 120) topicTitle = it },
                    label = { Text("Topic (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Studied: ${studiedSlider.roundToInt()} min (logged as Manual)",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = studiedSlider,
                    onValueChange = { studiedSlider = (it / 5f).roundToInt() * 5f },
                    valueRange = 5f..180f
                )

                Text(
                    text = "Distraction duration: ${distractionSlider.roundToInt()} min",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = distractionSlider,
                    onValueChange = { distractionSlider = (it / 5f).roundToInt() * 5f },
                    valueRange = 0f..90f
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FocusOutcome.entries.forEach { outcome ->
                        FilterChip(
                            selected = selectedOutcome == outcome,
                            onClick = { selectedOutcome = outcome },
                            label = { Text(outcome.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 300) note = it },
                    label = { Text("Reflection note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val subId = selectedSubject?.id ?: "general_focus"
                    val subName = selectedSubject?.name ?: customSubjectName.trim().ifBlank { "General Study" }
                    onConfirm(
                        subId,
                        subName,
                        topicTitle.trim(),
                        studiedSlider.roundToInt().coerceIn(1, 720),
                        distractionSlider.roundToInt().coerceIn(0, 360),
                        selectedOutcome,
                        note.trim()
                    )
                },
                modifier = Modifier.testTag("confirm_log_session_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun formatMinutesCompact(minutes: Int): String {
    if (minutes < 60) return "${minutes}m"
    val h = minutes / 60
    val m = minutes % 60
    return if (m == 0) "${h}h" else "${h}h ${m}m"
}
