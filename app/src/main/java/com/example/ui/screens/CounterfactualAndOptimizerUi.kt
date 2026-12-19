package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ExerciseEntity
import com.example.data.model.WEEKDAY_LABELS
import com.example.domain.CounterfactualChange
import com.example.domain.CounterfactualResult
import com.example.domain.CounterfactualVerdict
import com.example.domain.SessionOptimizationResult
import com.example.domain.SubstitutionRecommendation
import com.example.ui.components.DashCard
import com.example.ui.components.MetricTile
import com.example.ui.components.StatusPill
import com.example.ui.components.fmtOne
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OnEmeraldDark
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberDim
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusCoralDim
import com.example.ui.theme.StatusCyan
import com.example.ui.theme.StatusCyanDim
import com.example.ui.theme.VoltMint
import com.example.ui.viewmodel.MainUiState
import java.util.Locale

@Composable
fun SessionOptimizerDialog(
    result: SessionOptimizationResult,
    onDismiss: () -> Unit,
    onApply: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Tune, contentDescription = null, tint = VoltMint, modifier = Modifier.size(20.dp))
                Column {
                    Text("Session Optimizer", color = InkPrimary)
                    Text(result.dayName, style = MaterialTheme.typography.bodySmall, color = VoltMint)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Deterministic 2-opt ordering + rest calibration. Preview before applying — every change saves an undo snapshot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetricTile(
                        label = "Interference",
                        value = "${fmtOne(result.beforeInterferenceScore)}→${fmtOne(result.afterInterferenceScore)}",
                        subtext = if (result.scoreReductionPct > 0.5) "-${fmtOne(result.scoreReductionPct)}%" else "Optimal",
                        accent = if (result.afterInterferenceScore < result.beforeInterferenceScore) VoltMint else StatusCyan,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Est. Gain",
                        value = "+${fmtOne(result.estimatedPerfGainPct)}%",
                        subtext = "Retention est.",
                        accent = if (result.estimatedPerfGainPct > 0.2) VoltMint else InkPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (result.volumeAlerts.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(StatusAmberDim.copy(alpha = 0.55f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Single-Session Volume Alerts", style = MaterialTheme.typography.labelMedium, color = StatusAmber)
                        result.volumeAlerts.forEach { alert ->
                            Text("• $alert", style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                        }
                    }
                }
                if (!result.hasChanges) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(EmeraldContainer.copy(alpha = 0.45f))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = VoltMint, modifier = Modifier.size(18.dp))
                        Text(
                            "Current exercise order and rest intervals are already well-balanced.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkPrimary
                        )
                    }
                }
                result.slots.forEach { slot ->
                    val changed = slot.originalIndex != slot.optimizedIndex || slot.originalRestSeconds != slot.recommendedRestSeconds
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (changed) EmeraldContainer.copy(alpha = 0.28f) else GraphiteElevated)
                            .border(
                                1.dp,
                                if (changed) EmeraldPrimary.copy(alpha = 0.45f) else HairlineBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${slot.optimizedIndex + 1}. ${slot.exerciseName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (changed) {
                                StatusPill("Changed", VoltMint, EmeraldContainer)
                            }
                        }
                        Text(slot.rationale, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        if (slot.penaltyBeforePct > 0.1 || slot.penaltyAfterPct > 0.1) {
                            Text(
                                "Modeled penalty: ${fmtOne(slot.penaltyBeforePct)}% → ${fmtOne(slot.penaltyAfterPct)}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (slot.penaltyAfterPct < slot.penaltyBeforePct) VoltMint else InkMuted
                            )
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        confirmButton = {
            Button(
                onClick = onApply,
                enabled = result.hasChanges,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark),
                modifier = Modifier.testTag("apply_optimized_session_button")
            ) { Text("Apply Plan") }
        }
    )
}

@Composable
fun CounterfactualLabCard(
    state: MainUiState,
    simulateCounterfactual: (List<CounterfactualChange>) -> CounterfactualResult,
    onApplyScenario: (CounterfactualResult) -> Unit,
    getSubstitutions: (ExerciseEntity) -> List<SubstitutionRecommendation>
) {
    val activeChanges = remember { mutableStateListOf<CounterfactualChange>() }
    val programmedExercises = remember(state.activeDays, state.plannedByDayId, state.exercisesById) {
        val ids = state.activeDays.filter { !it.isRestDay }
            .flatMap { state.plannedByDayId[it.id].orEmpty() }
            .map { it.exerciseId }
            .distinct()
        ids.mapNotNull { state.exercisesById[it] }.sortedBy { it.name }
    }

    var showSetDialog by remember { mutableStateOf(false) }
    var showSwapDialog by remember { mutableStateOf(false) }
    var showDayShiftDialog by remember { mutableStateOf(false) }
    var showApplyConfirm by remember { mutableStateOf(false) }

    val result = remember(
        activeChanges.toList(),
        state.activeDays,
        state.plannedByDayId,
        state.exercisesById,
        state.muscleTargets,
        state.prefs.indirectVolumeWeight
    ) {
        simulateCounterfactual(activeChanges.toList())
    }

    val verdictColor = when (result.verdict) {
        CounterfactualVerdict.IMPROVEMENT -> VoltMint
        CounterfactualVerdict.TRADEOFF -> StatusCyan
        CounterfactualVerdict.HIGHER_RISK -> StatusCoral
        CounterfactualVerdict.NEUTRAL -> InkMuted
    }
    val verdictBg = when (result.verdict) {
        CounterfactualVerdict.IMPROVEMENT -> EmeraldContainer
        CounterfactualVerdict.TRADEOFF -> StatusCyanDim
        CounterfactualVerdict.HIGHER_RISK -> StatusCoralDim
        CounterfactualVerdict.NEUTRAL -> GraphiteElevated
    }

    DashCard(borderColor = verdictColor.copy(alpha = 0.45f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Counterfactual What-If Lab", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Text(
                    "Test set increases, swaps, or day shifts without modifying your active program.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
            StatusPill(result.verdict.label, verdictColor, verdictBg)
        }

        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = { showSetDialog = true },
                modifier = Modifier.weight(1f).height(48.dp).testTag("cf_add_set_change"),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
            ) {
                Text("± Sets", style = MaterialTheme.typography.labelMedium, color = VoltMint, maxLines = 1)
            }
            OutlinedButton(
                onClick = { showSwapDialog = true },
                modifier = Modifier.weight(1f).height(48.dp).testTag("cf_add_swap_change"),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp), tint = StatusCyan)
                Spacer(Modifier.width(3.dp))
                Text("Swap", style = MaterialTheme.typography.labelMedium, color = StatusCyan, maxLines = 1)
            }
            OutlinedButton(
                onClick = { showDayShiftDialog = true },
                modifier = Modifier.weight(1f).height(48.dp).testTag("cf_add_day_shift"),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
            ) {
                Text("Shift Day", style = MaterialTheme.typography.labelMedium, color = InkPrimary, maxLines = 1)
            }
        }

        if (activeChanges.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            activeChanges.forEachIndexed { idx, ch ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(GraphiteElevated)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(ch.summaryLabel, style = MaterialTheme.typography.bodySmall, color = InkPrimary, modifier = Modifier.weight(1f))
                    IconButton(onClick = { activeChanges.removeAt(idx) }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove hypothetical change", tint = InkMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricTile(
                    label = "Sets Δ",
                    value = "${if (result.totalSetsDelta >= 0) "+" else ""}${result.totalSetsDelta}",
                    subtext = "${if (result.durationMinutesDelta >= 0) "+" else ""}${result.durationMinutesDelta} min/wk",
                    accent = InkPrimary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Cross-Day",
                    value = "${if (result.crossDayInterferenceDelta >= 0) "+" else ""}${fmtOne(result.crossDayInterferenceDelta)}",
                    subtext = "Fatigue risk",
                    accent = when {
                        result.crossDayInterferenceDelta < -1.0 -> VoltMint
                        result.crossDayInterferenceDelta > 2.0 -> StatusCoral
                        else -> InkPrimary
                    },
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Penalty Δ",
                    value = "${if (result.avgPerfPenaltyDeltaPct >= 0) "+" else ""}${String.format(Locale.US, "%.1f", result.avgPerfPenaltyDeltaPct)}%",
                    subtext = "V-Taper ${if (result.vTaperFocusDelta >= 0) "+" else ""}${result.vTaperFocusDelta}%",
                    accent = when {
                        result.avgPerfPenaltyDeltaPct < -0.3 -> VoltMint
                        result.avgPerfPenaltyDeltaPct > 1.0 -> StatusCoral
                        else -> StatusCyan
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(result.explanation, style = MaterialTheme.typography.bodySmall, color = verdictColor)

            if (result.affectedMuscles.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                result.affectedMuscles.take(6).forEach { row ->
                    val sign = if (row.deltaSets >= 0) "+" else ""
                    val shiftText = if (row.beforeZone != row.afterZone) " · ${row.beforeZone.label} → ${row.afterZone.label}" else ""
                    Text(
                        "• ${row.muscle.displayName}: ${fmtOne(row.beforeSets)} → ${fmtOne(row.afterSets)} sets ($sign${fmtOne(row.deltaSets)})$shiftText",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (row.afterZone.label == "Over MRV") StatusCoral else InkSecondary
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { activeChanges.clear() },
                    modifier = Modifier.weight(0.8f).height(48.dp)
                ) { Text("Clear", color = InkSecondary) }
                Button(
                    onClick = { showApplyConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark),
                    modifier = Modifier.weight(1.2f).height(48.dp).testTag("apply_counterfactual_button")
                ) { Text("Apply Scenario", fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (showSetDialog && programmedExercises.isNotEmpty()) {
        var selectedEx by remember { mutableStateOf(programmedExercises.first()) }
        var delta by remember { mutableIntStateOf(1) }
        AlertDialog(
            onDismissRequest = { showSetDialog = false },
            containerColor = GraphiteSurface,
            title = { Text("Simulate Set Change", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        programmedExercises.forEach { ex ->
                            val sel = ex.id == selectedEx.id
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) EmeraldContainer else GraphiteElevated)
                                    .border(1.dp, if (sel) EmeraldPrimary else HairlineBorder, RoundedCornerShape(8.dp))
                                    .clickable { selectedEx = ex }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(ex.name, style = MaterialTheme.typography.labelSmall, color = if (sel) VoltMint else InkSecondary, maxLines = 1)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { delta = (delta - 1).coerceAtLeast(-3) }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease sets delta", tint = InkSecondary)
                        }
                        Text(
                            "${if (delta >= 0) "+" else ""}$delta set${if (kotlin.math.abs(delta) == 1) "" else "s"} per session",
                            style = MaterialTheme.typography.titleSmall,
                            color = VoltMint
                        )
                        IconButton(onClick = { delta = (delta + 1).coerceAtMost(4) }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase sets delta", tint = EmeraldPrimary)
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showSetDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        if (delta != 0) {
                            activeChanges.add(CounterfactualChange.SetDelta(selectedEx.id, selectedEx.name, delta))
                        }
                        showSetDialog = false
                    },
                    enabled = delta != 0,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Add to Simulation") }
            }
        )
    }

    if (showSwapDialog && programmedExercises.isNotEmpty()) {
        var sourceEx by remember { mutableStateOf(programmedExercises.first()) }
        val subs = remember(sourceEx) { getSubstitutions(sourceEx) }
        var targetEx by remember(subs) { mutableStateOf(subs.firstOrNull()?.candidate) }
        AlertDialog(
            onDismissRequest = { showSwapDialog = false },
            containerColor = GraphiteSurface,
            title = { Text("Simulate Exercise Swap", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Replace:", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        programmedExercises.forEach { ex ->
                            val sel = ex.id == sourceEx.id
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) EmeraldContainer else GraphiteElevated)
                                    .clickable { sourceEx = ex }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) { Text(ex.name, style = MaterialTheme.typography.labelSmall, color = if (sel) VoltMint else InkSecondary, maxLines = 1) }
                        }
                    }
                    Text("With owned substitute:", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    if (subs.isEmpty()) {
                        Text("No matching owned-equipment substitutes available.", style = MaterialTheme.typography.bodySmall, color = StatusAmber)
                    } else {
                        subs.forEach { sub ->
                            val sel = targetEx?.id == sub.candidate.id
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) EmeraldContainer.copy(alpha = 0.45f) else GraphiteElevated)
                                    .clickable { targetEx = sub.candidate }
                                    .padding(8.dp)
                            ) {
                                Text("${sub.candidate.name} (${sub.matchScore}%)", style = MaterialTheme.typography.labelMedium, color = if (sel) VoltMint else InkPrimary)
                                Text(sub.reason, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            }
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showSwapDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        targetEx?.let { dst ->
                            activeChanges.add(CounterfactualChange.ExerciseSwap(sourceEx.id, sourceEx.name, dst.id, dst.name))
                        }
                        showSwapDialog = false
                    },
                    enabled = targetEx != null,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Add Swap") }
            }
        )
    }

    if (showDayShiftDialog) {
        var dowA by remember { mutableIntStateOf(0) }
        var dowB by remember { mutableIntStateOf(2) }
        AlertDialog(
            onDismissRequest = { showDayShiftDialog = false },
            containerColor = GraphiteSurface,
            title = { Text("Simulate Schedule Shift", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Swap two weekdays to test frequency & recovery spacing:", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    Text("Day A", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WEEKDAY_LABELS.forEachIndexed { idx, lbl ->
                            val sel = dowA == idx
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) EmeraldPrimary else GraphiteElevated)
                                    .clickable { dowA = idx }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) { Text(lbl, style = MaterialTheme.typography.labelSmall, color = if (sel) OnEmeraldDark else InkSecondary) }
                        }
                    }
                    Text("Swap with Day B", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WEEKDAY_LABELS.forEachIndexed { idx, lbl ->
                            val sel = dowB == idx
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) StatusCyan else GraphiteElevated)
                                    .clickable { dowB = idx }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) { Text(lbl, style = MaterialTheme.typography.labelSmall, color = if (sel) OnEmeraldDark else InkSecondary) }
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showDayShiftDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        if (dowA != dowB) {
                            activeChanges.add(CounterfactualChange.DayShift(dowA, dowB))
                        }
                        showDayShiftDialog = false
                    },
                    enabled = dowA != dowB,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Add Shift") }
            }
        )
    }

    if (showApplyConfirm) {
        AlertDialog(
            onDismissRequest = { showApplyConfirm = false },
            containerColor = GraphiteSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = StatusAmber)
                    Text("Apply Simulated Scenario?", color = InkPrimary)
                }
            },
            text = {
                Text(
                    "This applies ${activeChanges.size} change(s) to your active program. Rollback snapshots are saved automatically for changed lifts so you can undo anytime.",
                    color = InkSecondary
                )
            },
            dismissButton = { TextButton(onClick = { showApplyConfirm = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onApplyScenario(result)
                        activeChanges.clear()
                        showApplyConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Confirm & Apply") }
            }
        )
    }
}
