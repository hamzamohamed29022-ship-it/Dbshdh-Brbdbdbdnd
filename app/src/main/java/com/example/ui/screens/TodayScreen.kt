package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CoachDecisionEntity
import com.example.data.local.RollbackSnapshotEntity
import com.example.data.model.ConfidenceLevel
import com.example.data.model.DecisionStatus
import com.example.data.model.MuscleGroup
import com.example.domain.OverlapSeverity
import com.example.ui.components.DashCard
import com.example.ui.components.MetricTile
import com.example.ui.components.ReadinessRing
import com.example.ui.components.StatusPill
import com.example.ui.components.VolumeLandmarkBar
import com.example.ui.components.fmtOne
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnEmeraldDark
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberDim
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusCoralDim
import com.example.ui.theme.StatusCyan
import com.example.ui.theme.StatusCyanDim
import com.example.ui.theme.VoltMint
import com.example.ui.theme.monoMetricStyle
import com.example.ui.viewmodel.MainUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TodayScreen(
    state: MainUiState,
    onStartWorkout: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenProgram: () -> Unit,
    onApproveDecision: (Long, Double?, Int?, Int?, Int?) -> Unit,
    onDismissDecision: (Long) -> Unit,
    onRollbackSnapshot: (Long) -> Unit,
    onRunAnalysis: () -> Unit,
    onLoadSampleData: () -> Unit,
    onOpenBackupSettings: () -> Unit = {}
) {
    var showCoachSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Command Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .border(1.dp, HairlineBorder, MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_dashboard_1797651517991),
                    contentDescription = "Dark carbon dashboard backdrop",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(ObsidianBg.copy(alpha = 0.92f), ObsidianBg.copy(alpha = 0.62f))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        StatusPill(
                            text = "OFFLINE · DETERMINISTIC",
                            color = VoltMint,
                            backgroundColor = EmeraldContainer.copy(alpha = 0.85f)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Smart Hypertrophy",
                            style = MaterialTheme.typography.headlineMedium,
                            color = InkPrimary
                        )
                        Text(
                            text = state.activeMesocycle?.let {
                                "${it.name} · W${it.currentWeek}/${it.totalWeeks} (${it.currentPhase().displayName})"
                            } ?: "No active mesocycle",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${state.recovery.readyMusclesCount} Ready",
                                style = MaterialTheme.typography.labelSmall,
                                color = VoltMint
                            )
                            Text(
                                text = "${state.recovery.recoveringMusclesCount} Recovering",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.recovery.recoveringMusclesCount > 0) StatusAmber else InkMuted
                            )
                            if (state.dataQuality.completedSessionsCount > 0) {
                                val dqColor = confidenceDisplayColor(state.dataQuality.reliability)
                                Text(
                                    text = "Data ${state.dataQuality.scorePercent}% · ${state.dataQuality.reliability.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = dqColor
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    ReadinessRing(
                        percent = state.recovery.systemicReadinessPercent,
                        label = "READY",
                        size = 86.dp
                    )
                }
            }
        }

        // First-launch Sample Data Helper
        if (state.sessions.isEmpty()) {
            item {
                DashCard(
                    containerColor = EmeraldContainer.copy(alpha = 0.55f),
                    borderColor = EmeraldPrimary.copy(alpha = 0.45f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoGraph, contentDescription = null, tint = VoltMint, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ready to train or preview analytics?", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text(
                                "Start logging fresh or load 6 weeks of sample training logs & V-Taper data to explore all charts immediately.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onLoadSampleData,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("load_sample_data_button"),
                        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.6f))
                    ) {
                        Text("Load 6-Week Sample History", color = VoltMint)
                    }
                }
            }
        }

        // Active / Today's Session Card
        item {
            val active = state.activeSession
            val todayDay = state.todayDay
            val dayExercises = todayDay?.let { state.plannedByDayId[it.id].orEmpty() }.orEmpty()
            DashCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (active != null) "IN PROGRESS SESSION" else "TODAY'S PRESCRIPTION",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active != null) VoltMint else InkMuted
                    )
                    if (active != null) {
                        val done = state.activeSessionSets.count { it.isCompleted }
                        StatusPill(
                            text = "$done/${state.activeSessionSets.size} Sets",
                            color = VoltMint,
                            backgroundColor = EmeraldContainer
                        )
                    } else if (state.activeMesocycle != null) {
                        StatusPill(
                            text = "Target ${state.activeMesocycle.prescribedRirForWeek()} RIR",
                            color = StatusCyan,
                            backgroundColor = StatusCyanDim
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = active?.title ?: todayDay?.name ?: "Rest & Recovery",
                    style = MaterialTheme.typography.headlineSmall,
                    color = InkPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        active != null -> "Autosaving every set on device. Tap resume to jump back in."
                        todayDay?.isRestDay == true -> "Scheduled recovery day. You can still start a freestyle session anytime."
                        else -> "${dayExercises.size} exercises · ${dayExercises.sumOf { it.targetSets }} target working sets · ${todayDay?.focusTag.orEmpty()}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onStartWorkout,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("start_or_resume_session_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = OnEmeraldDark
                    ),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (active != null) "Resume Active Workout" else "Open Workout Logger",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Overlap Warning Banner (only if notable risks exist)
        val highOverlaps = state.overlapConflicts.filter { it.severity != OverlapSeverity.LOW }
        if (highOverlaps.isNotEmpty()) {
            val top = highOverlaps.first()
            item {
                DashCard(
                    containerColor = if (top.severity == OverlapSeverity.HIGH) StatusCoralDim.copy(alpha = 0.65f) else StatusAmberDim.copy(alpha = 0.65f),
                    borderColor = (if (top.severity == OverlapSeverity.HIGH) StatusCoral else StatusAmber).copy(alpha = 0.45f),
                    onClick = onOpenProgram
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = "Overlap risk",
                            tint = if (top.severity == OverlapSeverity.HIGH) StatusCoral else StatusAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${highOverlaps.size} Consecutive-Day Overlap${if (highOverlaps.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary
                            )
                            Text(
                                text = "${top.muscle.displayName} trained ${top.dayPairLabel} (${if (top.directOverlap) "direct" else "indirect"} overlap).",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "View overlap", tint = InkSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Data Quality Warning Card (when illogical logs, outliers, or incomplete sessions are flagged)
        if (state.dataQuality.issues.isNotEmpty()) {
            val dq = state.dataQuality
            val isCritical = dq.criticalIssuesCount > 0
            item {
                DashCard(
                    containerColor = if (isCritical) StatusCoralDim.copy(alpha = 0.55f) else StatusAmberDim.copy(alpha = 0.55f),
                    borderColor = (if (isCritical) StatusCoral else StatusAmber).copy(alpha = 0.45f),
                    onClick = onOpenAnalytics,
                    modifier = Modifier.testTag("data_quality_alert_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = "Data quality alert",
                            tint = if (isCritical) StatusCoral else StatusAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Data Reliability ${dq.scorePercent}% (${dq.reliability.displayName})",
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary
                            )
                            Text(
                                text = "${dq.summaryLabel}. Strong coach changes paused on flagged lifts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Inspect data quality", tint = InkSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Backup Protection Reminder Card
        if (state.isBackupOverdue && state.backupReminderReason != null) {
            item {
                DashCard(
                    containerColor = StatusCyanDim.copy(alpha = 0.42f),
                    borderColor = StatusCyan.copy(alpha = 0.40f),
                    onClick = onOpenBackupSettings,
                    modifier = Modifier.testTag("backup_reminder_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.VerifiedUser,
                            contentDescription = "Backup reminder",
                            tint = StatusCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Backup Recommended", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text(
                                text = "${state.backupReminderReason}. Tap to export a verified or encrypted backup.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Open backup settings", tint = InkSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // KPI Grid
        item {
            val totalSets = state.volumeReports.sumOf { it.totalEffectiveSets }
            val swrText = state.vTaper.latestShoulderToWaist?.let { String.format(Locale.US, "%.2f", it) } ?: "—"
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Weekly Sets",
                    value = fmtOne(totalSets),
                    subtext = "Direct + indirect",
                    accent = VoltMint,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "V-Taper S:W",
                    value = swrText,
                    subtext = "Goal ${String.format(Locale.US, "%.2f", state.vTaper.targetRatio)}",
                    accent = if (state.vTaper.latestShoulderToWaist != null) StatusCyan else InkMuted,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Streak",
                    value = "${state.report.currentStreakWeeks}w",
                    subtext = "${state.report.completedSessions} logged",
                    accent = InkPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Coach Approvals & Decision History Card
        item {
            DashCard(
                onClick = { showCoachSheet = true },
                modifier = Modifier.testTag("coach_inbox_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(22.dp))
                        Column {
                            Text("Coach Approvals & History", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                            Text(
                                text = "Explicit approval before changes · One-tap rollback",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                    }
                    StatusPill(
                        text = "${state.pendingDecisions.size} Pending",
                        color = if (state.pendingDecisions.isNotEmpty()) StatusAmber else InkMuted,
                        backgroundColor = if (state.pendingDecisions.isNotEmpty()) StatusAmberDim else GraphiteElevated
                    )
                }

                Spacer(Modifier.height(12.dp))
                val preview = state.pendingDecisions.take(2)
                if (preview.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "No pending proposals. Tap Run Analysis after logging workouts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onRunAnalysis) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Analyze")
                        }
                    }
                } else {
                    preview.forEach { d ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(GraphiteElevated)
                                .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Text(d.title, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text(d.summary, style = MaterialTheme.typography.bodySmall, color = VoltMint)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onApproveDecision(d.id, null, null, null, null) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.height(48.dp)
                                ) { Text("Approve") }
                                OutlinedButton(
                                    onClick = { onDismissDecision(d.id) },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.height(48.dp)
                                ) { Text("Dismiss", color = InkSecondary) }
                            }
                        }
                    }
                    TextButton(
                        onClick = { showCoachSheet = true },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Open Full Inbox & Undo Log")
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // V-Taper Priority Volume Snapshot
        item {
            DashCard(onClick = onOpenAnalytics) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("V-Taper Volume Snapshot", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                        Text("Direct (green) + Indirect (cyan) · 7-day rolling", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                    StatusPill(
                        text = "${state.vTaper.vTaperBalanceScore} Score",
                        color = VoltMint,
                        backgroundColor = EmeraldContainer
                    )
                }
                Spacer(Modifier.height(12.dp))
                val keyGroups = listOf(MuscleGroup.LATS, MuscleGroup.LATERAL_DELTS, MuscleGroup.UPPER_BACK, MuscleGroup.CHEST)
                keyGroups.forEach { mg ->
                    val r = state.volumeReports.find { it.muscle == mg }
                    if (r != null) {
                        VolumeLandmarkBar(report = r, modifier = Modifier.padding(vertical = 5.dp))
                    }
                }
            }
        }
    }

    if (showCoachSheet) {
        CoachInboxSheet(
            pending = state.pendingDecisions,
            history = state.decisions.filter { it.status != DecisionStatus.PENDING.name },
            auditsByDecisionId = state.decisionAuditsByDecisionId,
            snapshots = state.snapshots,
            unit = state.prefs.weightUnit,
            onDismissSheet = { showCoachSheet = false },
            onApprove = onApproveDecision,
            onDismissDecision = onDismissDecision,
            onRollback = onRollbackSnapshot,
            onRunAnalysis = onRunAnalysis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoachInboxSheet(
    pending: List<CoachDecisionEntity>,
    history: List<CoachDecisionEntity>,
    auditsByDecisionId: Map<Long, com.example.data.local.DecisionAuditEntity>,
    snapshots: List<RollbackSnapshotEntity>,
    unit: com.example.data.model.WeightUnit,
    onDismissSheet: () -> Unit,
    onApprove: (Long, Double?, Int?, Int?, Int?) -> Unit,
    onDismissDecision: (Long) -> Unit,
    onRollback: (Long) -> Unit,
    onRunAnalysis: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingDecision by remember { mutableStateOf<CoachDecisionEntity?>(null) }
    var inspectingDecision by remember { mutableStateOf<CoachDecisionEntity?>(null) }
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    ModalBottomSheet(
        onDismissRequest = onDismissSheet,
        sheetState = sheetState,
        containerColor = GraphiteSurface,
        contentColor = InkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Coach Inbox & Audit Log", style = MaterialTheme.typography.headlineSmall, color = InkPrimary)
                IconButton(onClick = onDismissSheet) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close inbox", tint = InkSecondary)
                }
            }
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = GraphiteSurface,
                contentColor = EmeraldPrimary
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Pending (${pending.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("History (${snapshots.size})") }
                )
            }
            Spacer(Modifier.height(12.dp))

            if (selectedTab == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Deterministic progression & plateau rules",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                    TextButton(onClick = onRunAnalysis) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Re-run Engine")
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (pending.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(36.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("All caught up", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                            Text("Log more sessions or tap Re-run Engine to evaluate fresh recommendations.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.height(420.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(pending, key = { it.id }) { d ->
                            var expanded by remember { mutableStateOf(false) }
                            val confColor = confidenceDisplayColor(d.confidenceEnum())
                            val audit = auditsByDecisionId[d.id]
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(GraphiteElevated)
                                    .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
                                    .clickable { expanded = !expanded }
                                    .padding(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(d.typeEnum().displayName, EmeraldPrimary, EmeraldContainer)
                                    StatusPill("${d.confidenceEnum().displayName} conf.", confColor, GraphiteSurface)
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(d.title, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                Text(d.summary, style = monoMetricStyle(14f, FontWeight.SemiBold), color = VoltMint)
                                AnimatedVisibility(visible = expanded || pending.size <= 3) {
                                    Text(
                                        text = d.rationale,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                TextButton(
                                    onClick = { inspectingDecision = d },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(
                                        if (audit != null) "Inspect 13-Point Trace (${audit.algorithmVersion})" else "Inspect Decision Trace",
                                        color = StatusCyan,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onApprove(d.id, null, null, null, null) },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) { Text("Approve") }
                                    if (d.proposedWeightKg != null || d.proposedSets != null) {
                                        OutlinedButton(
                                            onClick = { editingDecision = d },
                                            modifier = Modifier.weight(0.65f).height(48.dp)
                                        ) { Text("Edit", color = VoltMint) }
                                    }
                                    OutlinedButton(
                                        onClick = { onDismissDecision(d.id) },
                                        modifier = Modifier.weight(0.75f).height(48.dp)
                                    ) { Text("Dismiss", color = InkSecondary) }
                                }
                            }
                        }
                    }
                }
            } else {
                if (snapshots.isEmpty() && history.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = InkMuted, modifier = Modifier.size(36.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("No change history yet", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                            Text("Every approved decision or specialization change creates a rollback snapshot.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.height(420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(snapshots, key = { it.id }) { snap ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(GraphiteElevated)
                                    .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(snap.label, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                    Text(
                                        "${dateFmt.format(Date(snap.createdAtMillis))} · ${snap.entityType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkMuted
                                    )
                                }
                                if (snap.isRolledBack) {
                                    StatusPill("Rolled Back", InkMuted, GraphiteSurface)
                                } else {
                                    OutlinedButton(
                                        onClick = { onRollback(snap.id) },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp), tint = StatusAmber)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Undo", color = StatusAmber)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingDecision?.let { d ->
        var weightKg by remember(d.id) { mutableStateOf(d.proposedWeightKg) }
        var sets by remember(d.id) { mutableStateOf(d.proposedSets) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editingDecision = null },
            containerColor = GraphiteSurface,
            title = { Text("Edit Before Approving", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(d.title, style = MaterialTheme.typography.titleSmall, color = VoltMint)
                    weightKg?.let { w ->
                        com.example.ui.components.CompactStepperRow(
                            label = "Weight (${unit.symbol})",
                            valueText = fmtOne(unit.fromKg(w)),
                            onDecrement = { weightKg = (w - 2.5).coerceAtLeast(0.0) },
                            onIncrement = { weightKg = w + 2.5 }
                        )
                    }
                    sets?.let { s ->
                        com.example.ui.components.CompactStepperRow(
                            label = "Working Sets",
                            valueText = "$s",
                            onDecrement = { sets = (s - 1).coerceAtLeast(1) },
                            onIncrement = { sets = (s + 1).coerceAtMost(10) }
                        )
                    }
                }
            },
            dismissButton = { TextButton(onClick = { editingDecision = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onApprove(d.id, weightKg, d.proposedRepsMin, d.proposedRepsMax, sets)
                        editingDecision = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Approve Edited") }
            }
        )
    }

    inspectingDecision?.let { d ->
        DecisionInspectionDialog(
            decision = d,
            audit = auditsByDecisionId[d.id],
            onDismiss = { inspectingDecision = null }
        )
    }
}
