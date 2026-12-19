package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import android.net.Uri
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.BodyMeasurementEntity
import com.example.data.local.ProgressPhotoEntity
import com.example.data.model.MuscleGroup
import com.example.ui.components.BarTrendChart
import com.example.ui.components.DashCard
import com.example.ui.components.LineTrendChart
import com.example.ui.components.MetricTile
import com.example.ui.components.ReadinessRing
import com.example.ui.components.StatusPill
import com.example.ui.components.VTaperSilhouetteCanvas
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
import com.example.ui.theme.VoltMint
import com.example.ui.theme.monoMetricStyle
import com.example.ui.viewmodel.MainUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AnalyticsScreen(
    state: MainUiState,
    onSaveMeasurement: (BodyMeasurementEntity) -> Unit,
    onDeleteMeasurement: (Long) -> Unit,
    onSaveProgressPhoto: (Uri, String, String) -> Unit,
    onUpdateProgressPhoto: (ProgressPhotoEntity) -> Unit,
    onDeleteProgressPhoto: (ProgressPhotoEntity) -> Unit,
    onSetProjectionHorizonWeeks: (Int) -> Unit = {}
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Volume", "Recovery", "V-Taper", "Photos", "Reports")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Analytics & Reports", style = MaterialTheme.typography.headlineMedium, color = InkPrimary)
            Text("Statistical hypertrophy diagnostics computed locally", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
        }
        ScrollableTabRow(
            selectedTabIndex = tabIndex,
            containerColor = ObsidianBg,
            contentColor = EmeraldPrimary,
            edgePadding = 12.dp
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(selected = tabIndex == idx, onClick = { tabIndex = idx }, text = { Text(title, maxLines = 1) })
            }
        }
        when (tabIndex) {
            0 -> VolumeAnalysisTab(state)
            1 -> RecoveryAnalysisTab(state)
            2 -> VTaperTab(state, onSaveMeasurement, onDeleteMeasurement)
            3 -> ProgressPhotosTab(state, onSaveProgressPhoto, onUpdateProgressPhoto, onDeleteProgressPhoto)
            4 -> ReportsAndTrendsTab(state, onSaveMeasurement, onSetProjectionHorizonWeeks)
        }
    }
}

@Composable
private fun VolumeAnalysisTab(state: MainUiState) {
    val totalDirect = state.volumeReports.sumOf { it.directSets }
    val totalIndirect = state.volumeReports.sumOf { it.indirectSets }
    val optimal = state.volumeReports.count { it.zone.label == "MAV Optimal" }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("Direct Sets", fmtOne(totalDirect), "Primary stimulus", VoltMint, Modifier.weight(1f))
                MetricTile("Indirect", fmtOne(totalIndirect), "Fractional (${state.prefs.indirectVolumeWeight}×)", StatusCyan, Modifier.weight(1f))
                MetricTile("In MAV", "$optimal/${state.volumeReports.size}", "Last 7 days", EmeraldPrimary, Modifier.weight(1f))
            }
        }
        item {
            Text(
                "Measured sets × fractional credit model (indirect muscles weighted ${state.prefs.indirectVolumeWeight}×). MEV/MAV/MRV ranges are sports-science estimates, not lab measurements.",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted
            )
        }
        item {
            Text("DIRECT + INDIRECT VS MEV / MAV / MRV", style = MaterialTheme.typography.labelSmall, color = InkMuted)
        }
        items(state.volumeReports, key = { it.muscle.name }) { report ->
            DashCard(contentPadding = PaddingValues(14.dp)) {
                VolumeLandmarkBar(report = report)
            }
        }
    }
}

@Composable
private fun RecoveryAnalysisTab(state: MainUiState) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DashCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Systemic Readiness", style = MaterialTheme.typography.titleLarge, color = InkPrimary)
                        Text(
                            "Modeled estimate: exponential decay weighted by logged sets, RIR, and axial fatigue (not biometric recovery).",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatusPill("${state.recovery.readyMusclesCount} Ready (≥80%)", VoltMint, EmeraldContainer)
                            StatusPill("${state.recovery.recoveringMusclesCount} Fatigued", StatusAmber, StatusAmberDim)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    ReadinessRing(percent = state.recovery.systemicReadinessPercent, label = "ESTIMATE")
                }
            }
        }
        items(state.recovery.muscleStates.sortedBy { it.readinessPercent }, key = { it.muscle.name }) { m ->
            val color = when {
                m.readinessPercent >= 80 -> EmeraldPrimary
                m.readinessPercent >= 60 -> StatusAmber
                else -> StatusCoral
            }
            DashCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(m.muscle.displayName, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                        Text(
                            text = m.lastTrainedHoursAgo?.let {
                                "Last hit ${fmtOne(it)}h ago · ${if (m.estimatedHoursToReady > 0) "${m.estimatedHoursToReady}h to full" else "Ready to train"}"
                            } ?: "Fresh · No recent sets in 10d window",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted
                        )
                    }
                    Text("${m.readinessPercent}%", style = monoMetricStyle(17f), color = color)
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (m.readinessPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = color,
                    trackColor = GraphiteElevated
                )
            }
        }
    }
}

@Composable
private fun VTaperTab(
    state: MainUiState,
    onSaveMeasurement: (BodyMeasurementEntity) -> Unit,
    onDeleteMeasurement: (Long) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    val v = state.vTaper
    val unit = state.prefs.weightUnit
    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.US) }

    val swrPoints = remember(state.measurements) {
        state.measurements.sortedBy { it.recordedAtMillis }
            .mapNotNull { m -> m.shoulderToWaistRatio()?.let { dateFmt.format(Date(m.recordedAtMillis)) to it } }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DashCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        StatusPill("V-TAPER ANALYTICS", VoltMint, EmeraldContainer)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = v.latestShoulderToWaist?.let { String.format(Locale.US, "%.3f", it) } ?: "—",
                            style = monoMetricStyle(32f),
                            color = InkPrimary
                        )
                        Text("Shoulder-to-Waist Ratio (goal ${String.format(Locale.US, "%.2f", v.targetRatio)})", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        if (v.latestShoulderToWaist != null && v.previousShoulderToWaist != null) {
                            val delta = v.latestShoulderToWaist - v.previousShoulderToWaist
                            Text(
                                text = "${if (delta >= 0) "+" else ""}${String.format(Locale.US, "%.3f", delta)} vs previous check-in",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (delta >= 0) VoltMint else StatusAmber
                            )
                        }
                    }
                    VTaperSilhouetteCanvas(currentRatio = v.latestShoulderToWaist, targetRatio = v.targetRatio)
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Chest:Waist", v.latestChestToWaist?.let { String.format(Locale.US, "%.2f", it) } ?: "—", null, StatusCyan, Modifier.weight(1f))
                    MetricTile("Balance", "${v.vTaperBalanceScore}", "MAV alignment", VoltMint, Modifier.weight(1f))
                    MetricTile("Progress", "${v.progressToTargetPercent}%", "Toward goal", EmeraldPrimary, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Text("Limiting Factor: ${v.limitingFactor}", style = MaterialTheme.typography.bodySmall, color = StatusAmber)
            }
        }

        // Aesthetic Training-Volume Breakdown (Width / Thickness / Arms — volume estimates, not muscle size)
        item {
            val widthSets = remember(state.volumeReports) {
                state.volumeReports
                    .filter { it.muscle == MuscleGroup.LATS || it.muscle == MuscleGroup.LATERAL_DELTS }
                    .sumOf { it.totalEffectiveSets }
            }
            val thicknessSets = remember(state.volumeReports) {
                state.volumeReports
                    .filter { it.muscle == MuscleGroup.UPPER_BACK || it.muscle == MuscleGroup.REAR_DELTS || it.muscle == MuscleGroup.CHEST }
                    .sumOf { it.totalEffectiveSets }
            }
            val armsSets = remember(state.volumeReports) {
                state.volumeReports
                    .filter { it.muscle == MuscleGroup.BICEPS || it.muscle == MuscleGroup.TRICEPS || it.muscle == MuscleGroup.FOREARMS }
                    .sumOf { it.totalEffectiveSets }
            }
            DashCard {
                Text("Aesthetic Focus Volume", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Text(
                    "Weekly effective-set estimates by region — not actual muscle size.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Width", fmtOne(widthSets), "Lats + Lat Delts", EmeraldPrimary, Modifier.weight(1f))
                    MetricTile("Thickness", fmtOne(thicknessSets), "U.Back/Rear/Ch", StatusCyan, Modifier.weight(1f))
                    MetricTile("Arms", fmtOne(armsSets), "Bi + Tri + Frm", VoltMint, Modifier.weight(1f))
                }
            }
        }

        // Proportion Allocation & Symmetry
        item {
            DashCard {
                Text("V-Taper Volume Share", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Spacer(Modifier.height(8.dp))
                ShareRow("Lats (Width)", v.latVolumeSharePercent, EmeraldPrimary)
                ShareRow("Lateral Delts (Frame)", v.lateralDeltSharePercent, VoltMint)
                ShareRow("Upper Back (Thickness)", v.upperBackVolumeSharePercent, StatusCyan)
                ShareRow("Chest (Upper Frame)", v.chestVolumeSharePercent, StatusAmber)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        "Arm Sym Δ",
                        v.armSymmetryDeltaCm?.let { "${String.format(Locale.US, "%.1f", it)} cm" } ?: "—",
                        "L vs R",
                        if ((v.armSymmetryDeltaCm ?: 0.0) <= 1.0) VoltMint else StatusAmber,
                        Modifier.weight(1f)
                    )
                    MetricTile(
                        "Thigh Sym Δ",
                        v.thighSymmetryDeltaCm?.let { "${String.format(Locale.US, "%.1f", it)} cm" } ?: "—",
                        "L vs R",
                        if ((v.thighSymmetryDeltaCm ?: 0.0) <= 1.5) VoltMint else StatusAmber,
                        Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            DashCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ratio Trend", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark),
                        modifier = Modifier.height(48.dp).testTag("log_measurement_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Log Check-In")
                    }
                }
                Spacer(Modifier.height(10.dp))
                LineTrendChart(
                    points = swrPoints,
                    lineColor = VoltMint,
                    valueFormatter = { String.format(Locale.US, "%.2f", it) },
                    targetReferenceLine = v.targetRatio
                )
            }
        }

        items(state.measurements, key = { it.id }) { m ->
            DashCard(contentPadding = PaddingValues(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dateFmt.format(Date(m.recordedAtMillis)), style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                        val parts = buildList {
                            m.bodyWeightKg?.let { add("${fmtOne(unit.fromKg(it))} ${unit.symbol}") }
                            m.shouldersCm?.let { add("Sh ${fmtOne(it)}cm") }
                            m.waistCm?.let { add("Waist ${fmtOne(it)}cm") }
                            m.shoulderToWaistRatio()?.let { add("S:W ${String.format(Locale.US, "%.2f", it)}") }
                        }
                        Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                    IconButton(onClick = { onDeleteMeasurement(m.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete check-in", tint = InkMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddMeasurementDialog(
            unitSymbol = unit.symbol,
            kgToUnit = unit.kgToUnit,
            onDismiss = { showAddDialog = false },
            onSave = { m ->
                onSaveMeasurement(m)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun ShareRow(label: String, percent: Double, color: androidx.compose.ui.graphics.Color) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
            Text("${String.format(Locale.US, "%.1f", percent)}%", style = MaterialTheme.typography.labelMedium, color = color)
        }
        Spacer(Modifier.height(3.dp))
        LinearProgressIndicator(
            progress = { (percent / 30.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = GraphiteElevated
        )
    }
}

@Composable
private fun ReportsAndTrendsTab(
    state: MainUiState,
    onSaveMeasurement: (BodyMeasurementEntity) -> Unit,
    onSetProjectionHorizonWeeks: (Int) -> Unit
) {
    val r = state.report
    val unit = state.prefs.weightUnit
    var chartMetric by remember { mutableIntStateOf(0) }
    val metricOptions = listOf("Weight", "Waist", "Shoulders", "Chest", "Arm")
    val dateFmt = remember { SimpleDateFormat("M/d", Locale.US) }

    val selectedSeries = remember(state.measurements, chartMetric, unit) {
        state.measurements.sortedBy { it.recordedAtMillis }.mapNotNull { m ->
            val v = when (chartMetric) {
                0 -> m.bodyWeightKg?.let { unit.fromKg(it) }
                1 -> m.waistCm
                2 -> m.shouldersCm
                3 -> m.chestCm
                else -> m.rightArmCm ?: m.leftArmCm
            }
            v?.let { dateFmt.format(Date(m.recordedAtMillis)) to it }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("Sessions", "${r.completedSessions}", "${r.totalWorkingSets} sets", VoltMint, Modifier.weight(1f))
                MetricTile("Avg RIR", String.format(Locale.US, "%.1f", r.avgRir), "Target 1–2", StatusCyan, Modifier.weight(1f))
                MetricTile("Quality", String.format(Locale.US, "%.1f", r.avgExecutionQuality), "Out of 5.0", EmeraldPrimary, Modifier.weight(1f))
            }
        }
        item {
            val dq = state.dataQuality
            val dqColor = confidenceDisplayColor(dq.reliability)
            val dqBg = confidenceContainerColor(dq.reliability)
            DashCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Data Quality & Reliability", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                        Text(dq.summaryLabel, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                    StatusPill("${dq.scorePercent}% · ${dq.reliability.displayName}", dqColor, dqBg)
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Illogical", "${dq.logicalIssuesCount}", "Range/time", if (dq.logicalIssuesCount > 0) StatusCoral else InkPrimary, Modifier.weight(1f))
                    MetricTile("Outliers", "${dq.outlierIssuesCount}", "vs median", if (dq.outlierIssuesCount > 0) StatusAmber else InkPrimary, Modifier.weight(1f))
                    MetricTile("Incomplete", "${dq.incompleteSessionsCount}", "Sessions", if (dq.incompleteSessionsCount > 0) StatusAmber else InkPrimary, Modifier.weight(1f))
                }
                if (dq.issues.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    dq.issues.take(5).forEach { issue ->
                        val ic = if (issue.severity == com.example.domain.DataIssueSeverity.CRITICAL) StatusCoral else StatusAmber
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(GraphiteElevated)
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text("${issue.type.label}: ${issue.title}", style = MaterialTheme.typography.labelMedium, color = ic)
                            Text(issue.detail, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        }
                    }
                    if (dq.issues.size > 5) {
                        Text(
                            "+ ${dq.issues.size - 5} more flagged record(s). Strong progression & swap recommendations are paused on affected lifts.",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                } else if (dq.completedSessionsCount > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "No illogical logs, outliers, or incomplete sessions detected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VoltMint
                    )
                }
            }
        }
        item {
            val proj = state.longTermProjection
            var selectedForecastIdx by remember(proj.exerciseForecasts.size) { mutableIntStateOf(0) } // 0 = Aggregate Volume, 1.. = exercise
            val horizOptions = listOf(12, 16, 24)
            val uncColor = confidenceDisplayColor(proj.overallUncertainty)
            DashCard(borderColor = StatusCyan.copy(alpha = 0.38f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Long-Term Trajectory Predictor", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                        Text("Damped OLS trend · P15 / P50 / P85 uncertainty band", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                    StatusPill(
                        "Unc: ${proj.overallUncertainty.displayName}",
                        uncColor,
                        GraphiteElevated
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    proj.scientificDisclaimer,
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusAmber
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Horizon:", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    horizOptions.forEach { wk ->
                        val sel = state.projectionHorizonWeeks == wk
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) EmeraldPrimary else GraphiteElevated)
                                .clickable { onSetProjectionHorizonWeeks(wk) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("${wk}w", style = MaterialTheme.typography.labelSmall, color = if (sel) OnEmeraldDark else InkSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val aggSel = selectedForecastIdx == 0
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (aggSel) EmeraldContainer else GraphiteElevated)
                            .border(1.dp, if (aggSel) EmeraldPrimary else HairlineBorder, RoundedCornerShape(8.dp))
                            .clickable { selectedForecastIdx = 0 }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Weekly Tonnage", style = MaterialTheme.typography.labelSmall, color = if (aggSel) VoltMint else InkSecondary)
                    }
                    proj.exerciseForecasts.take(8).forEachIndexed { idx, fc ->
                        val sel = selectedForecastIdx == idx + 1
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) EmeraldContainer else GraphiteElevated)
                                .border(1.dp, if (sel) EmeraldPrimary else HairlineBorder, RoundedCornerShape(8.dp))
                                .clickable { selectedForecastIdx = idx + 1 }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(fc.exerciseName, style = MaterialTheme.typography.labelSmall, color = if (sel) VoltMint else InkSecondary, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (selectedForecastIdx == 0 || selectedForecastIdx > proj.exerciseForecasts.size) {
                    com.example.ui.components.ProjectionBandChart(
                        points = proj.aggregateVolumePoints.map {
                            it.copy(
                                p15 = unit.fromKg(it.p15),
                                p50 = unit.fromKg(it.p50),
                                p85 = unit.fromKg(it.p85)
                            )
                        },
                        valueFormatter = { "${fmtOne(it)} ${unit.symbol}" }
                    )
                } else {
                    val fc = proj.exerciseForecasts[selectedForecastIdx - 1]
                    com.example.ui.components.ProjectionBandChart(
                        points = fc.points.map {
                            it.copy(
                                p15 = unit.fromKg(it.p15),
                                p50 = unit.fromKg(it.p50),
                                p85 = unit.fromKg(it.p85)
                            )
                        },
                        valueFormatter = { "${fmtOne(it)} ${unit.symbol}" }
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile(
                            "Rate/wk",
                            String.format(Locale.US, "%+.2f", unit.fromKg(fc.slopeKgPerWeek)),
                            "${unit.symbol}/wk raw OLS",
                            VoltMint,
                            Modifier.weight(1f)
                        )
                        MetricTile(
                            "Fit (R²)",
                            String.format(Locale.US, "%.2f", fc.rSquared),
                            "${fc.sampleSessions} sessions",
                            StatusCyan,
                            Modifier.weight(1f)
                        )
                        MetricTile(
                            "Spread",
                            "${fmtOne(unit.fromKg(fc.finalLowKg))}–${fmtOne(unit.fromKg(fc.finalHighKg))}",
                            "P15–P85 (${fc.uncertaintyLevel.displayName})",
                            StatusAmber,
                            Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        item {
            DecisionOutcomeTrackerCard(
                summary = state.outcomeSummary,
                exercisesById = state.exercisesById
            )
        }
        item {
            IndividualResponseProfilesCard(profiles = state.responseProfiles)
        }
        item {
            DashCard {
                Text("6-Week Tonnage (${unit.symbol})", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Text("Total lifted: ${fmtOne(unit.fromKg(r.totalTonnageKg))} ${unit.symbol}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                Spacer(Modifier.height(10.dp))
                BarTrendChart(
                    bars = r.weeklyTonnageHistory.map { it.first to unit.fromKg(it.second) },
                    barColor = EmeraldPrimary
                )
            }
        }
        item {
            DashCard {
                Text("Body Measurement Trends", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    metricOptions.forEachIndexed { idx, lbl ->
                        val sel = chartMetric == idx
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) EmeraldContainer else GraphiteElevated)
                                .border(1.dp, if (sel) EmeraldPrimary else HairlineBorder, RoundedCornerShape(8.dp))
                                .clickable { chartMetric = idx }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(lbl, style = MaterialTheme.typography.labelSmall, color = if (sel) VoltMint else InkSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                LineTrendChart(
                    points = selectedSeries,
                    lineColor = StatusCyan,
                    valueFormatter = { fmtOne(it) + if (chartMetric == 0) " ${unit.symbol}" else " cm" }
                )
            }
        }
        item {
            val loggedExercises = remember(state.allSetLogs, state.exercisesById) {
                state.allSetLogs.filter { it.isCompleted }
                    .map { it.exerciseId }
                    .distinct()
                    .mapNotNull { state.exercisesById[it] }
                    .sortedBy { it.name }
            }
            if (loggedExercises.isNotEmpty()) {
                var selectedExId by remember(loggedExercises) { mutableStateOf(loggedExercises.first().id) }
                val e1rmSeries = remember(state.allSetLogs, selectedExId, unit) {
                    state.allSetLogs.filter { it.isCompleted && it.exerciseId == selectedExId }
                        .groupBy { it.sessionId }
                        .entries
                        .sortedBy { (_, sets) -> sets.maxOf { it.completedAtMillis } }
                        .map { (_, sets) ->
                            val ts = sets.maxOf { it.completedAtMillis }
                            val peakKg = sets.maxOf {
                                com.example.domain.HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps)
                            }
                            dateFmt.format(Date(ts)) to unit.fromKg(peakKg)
                        }
                }
                val peak = e1rmSeries.maxOfOrNull { it.second }
                DashCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Exercise e1RM Curve", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                        peak?.let {
                            StatusPill("PR ${fmtOne(it)} ${unit.symbol}", VoltMint, EmeraldContainer)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        loggedExercises.take(14).forEach { ex ->
                            val sel = ex.id == selectedExId
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) EmeraldContainer else GraphiteElevated)
                                    .border(1.dp, if (sel) EmeraldPrimary else HairlineBorder, RoundedCornerShape(8.dp))
                                    .clickable { selectedExId = ex.id }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(ex.name, style = MaterialTheme.typography.labelSmall, color = if (sel) VoltMint else InkSecondary, maxLines = 1)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LineTrendChart(
                        points = e1rmSeries,
                        lineColor = VoltMint,
                        valueFormatter = { "${fmtOne(it)} ${unit.symbol}" }
                    )
                }
            }
        }
        item {
            DashCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = VoltMint, modifier = Modifier.size(18.dp))
                    Text("Top Progressing Lifts (e1RM Δ)", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                }
                Spacer(Modifier.height(8.dp))
                if (r.topProgressedExercises.isEmpty()) {
                    Text("Log at least 2 exposures per lift to track e1RM progression.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                } else {
                    r.topProgressedExercises.forEach { (name, pct) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(name, style = MaterialTheme.typography.bodyMedium, color = InkPrimary, modifier = Modifier.weight(1f))
                            Text(
                                "${if (pct >= 0) "+" else ""}${String.format(Locale.US, "%.1f", pct)}%",
                                style = monoMetricStyle(14f),
                                color = if (pct >= 0) VoltMint else StatusCoral
                            )
                        }
                    }
                }
            }
        }
        if (r.plateauedExercises.isNotEmpty()) {
            item {
                DashCard(containerColor = StatusCoralDim.copy(alpha = 0.5f), borderColor = StatusCoral.copy(alpha = 0.4f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = StatusCoral, modifier = Modifier.size(18.dp))
                        Text("Plateau Watchlist", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    }
                    Spacer(Modifier.height(6.dp))
                    r.plateauedExercises.forEach { name ->
                        Text("• $name — open Coach Inbox for swap suggestion", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddMeasurementDialog(
    unitSymbol: String,
    kgToUnit: Double,
    onDismiss: () -> Unit,
    onSave: (BodyMeasurementEntity) -> Unit
) {
    var weight by remember { mutableStateOf("") }
    var shoulders by remember { mutableStateOf("") }
    var chest by remember { mutableStateOf("") }
    var waist by remember { mutableStateOf("") }
    var lArm by remember { mutableStateOf("") }
    var rArm by remember { mutableStateOf("") }
    var lThigh by remember { mutableStateOf("") }
    var rThigh by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        title = { Text("Log Body Measurements", color = InkPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(weight, { weight = it }, label = { Text("Bodyweight ($unitSymbol)") }, singleLine = true)
                OutlinedTextField(shoulders, { shoulders = it }, label = { Text("Shoulders (cm)") }, singleLine = true)
                OutlinedTextField(chest, { chest = it }, label = { Text("Chest (cm)") }, singleLine = true)
                OutlinedTextField(waist, { waist = it }, label = { Text("Waist (cm)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(lArm, { lArm = it }, label = { Text("L Arm cm") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(rArm, { rArm = it }, label = { Text("R Arm cm") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(lThigh, { lThigh = it }, label = { Text("L Thigh cm") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(rThigh, { rThigh = it }, label = { Text("R Thigh cm") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = {
                    val bwKg = weight.toDoubleOrNull()?.let { it / kgToUnit }
                    onSave(
                        BodyMeasurementEntity(
                            bodyWeightKg = bwKg,
                            shouldersCm = shoulders.toDoubleOrNull(),
                            chestCm = chest.toDoubleOrNull(),
                            waistCm = waist.toDoubleOrNull(),
                            leftArmCm = lArm.toDoubleOrNull(),
                            rightArmCm = rArm.toDoubleOrNull(),
                            leftThighCm = lThigh.toDoubleOrNull(),
                            rightThighCm = rThigh.toDoubleOrNull()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
            ) { Text("Save Check-In") }
        }
    )
}
