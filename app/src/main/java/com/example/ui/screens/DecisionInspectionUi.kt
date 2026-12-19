package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CoachDecisionEntity
import com.example.data.local.DecisionAuditEntity
import com.example.data.model.ArbitrationOutcome
import com.example.data.model.ConfidenceLevel
import com.example.data.model.OutcomeStatus
import com.example.domain.IndividualResponseProfile
import com.example.domain.OutcomeAccuracySummary
import com.example.ui.components.DashCard
import com.example.ui.components.MetricTile
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberDim
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusCoralDim
import com.example.ui.theme.StatusCyan
import com.example.ui.theme.VoltMint
import com.example.ui.theme.monoMetricStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun confidenceDisplayColor(level: ConfidenceLevel): Color = when (level) {
    ConfidenceLevel.VERY_HIGH -> VoltMint
    ConfidenceLevel.HIGH -> EmeraldPrimary
    ConfidenceLevel.MODERATE -> StatusCyan
    ConfidenceLevel.LOW -> StatusAmber
    ConfidenceLevel.VERY_LOW -> StatusCoral
}

fun confidenceContainerColor(level: ConfidenceLevel): Color = when (level) {
    ConfidenceLevel.VERY_HIGH -> EmeraldContainer
    ConfidenceLevel.HIGH -> EmeraldContainer.copy(alpha = 0.75f)
    ConfidenceLevel.MODERATE -> StatusCyan.copy(alpha = 0.16f)
    ConfidenceLevel.LOW -> StatusAmberDim
    ConfidenceLevel.VERY_LOW -> StatusCoralDim
}

@Composable
fun DecisionInspectionDialog(
    decision: CoachDecisionEntity,
    audit: DecisionAuditEntity?,
    onDismiss: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    val trendConf = ConfidenceLevel.fromNameSafe(audit?.trendConfidence ?: decision.confidence)
    val intConf = ConfidenceLevel.fromNameSafe(audit?.interventionConfidence ?: decision.confidence)
    val outcomeEnum = ArbitrationOutcome.entries.find { it.name == audit?.arbitrationOutcome }
    val statusEnum = OutcomeStatus.entries.find { it.name == audit?.outcomeStatus }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        icon = { Icon(Icons.Rounded.Science, contentDescription = null, tint = VoltMint) },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Decision Scientific Trace", color = InkPrimary, style = MaterialTheme.typography.titleLarge)
                Text(
                    decision.title,
                    color = VoltMint,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (audit == null) {
                    Text(
                        "Legacy decision recorded before Master Audit Trace v2.0. Re-run Engine for full 13-point traceability.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    AuditBlock("Summary", decision.summary)
                    AuditBlock("Rationale", decision.rationale)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = outcomeEnum?.displayName ?: audit.arbitrationOutcome,
                            color = VoltMint,
                            backgroundColor = EmeraldContainer
                        )
                        StatusPill(
                            text = if (audit.wasAutonomous) "Autonomous" else "User Review",
                            color = if (audit.wasAutonomous) StatusCyan else InkSecondary,
                            backgroundColor = GraphiteElevated
                        )
                    }
                    Text(
                        "Engine ${audit.algorithmVersion} · ${dateFmt.format(Date(audit.createdAtMillis))} · Reliability ${audit.evidenceReliabilityScore}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(GraphiteElevated)
                                .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                                .padding(8.dp)
                        ) {
                            Text("Trend Confidence", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            Text(trendConf.displayName, style = MaterialTheme.typography.titleSmall, color = confidenceDisplayColor(trendConf))
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(GraphiteElevated)
                                .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                                .padding(8.dp)
                        ) {
                            Text("Intervention Conf.", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            Text(intConf.displayName, style = MaterialTheme.typography.titleSmall, color = confidenceDisplayColor(intConf))
                        }
                    }

                    AuditBlock("1. What Was Analyzed", audit.analyzedScope)
                    AuditBlock("2. Records Used & Provenance", audit.recordsUsedSummary)
                    AuditBlock("3. Records Excluded", audit.recordsExcludedSummary)
                    AuditBlock("4. Mathematical Calculations", audit.calculationsSummary)
                    AuditBlock("5. Configurable Assumptions", audit.assumptionsSummary)
                    AuditBlock("6. Historical Comparison", audit.historicalComparison)
                    AuditBlock("7. Detected Trend", audit.detectedTrend)
                    AuditBlock("8. Alternative Explanations", audit.alternativeExplanations)
                    AuditBlock("9. Selected Action", audit.selectedAction)
                    AuditBlock("10. Competing Actions Rejected", audit.competingActionsRejected)
                    AuditBlock("11. Confidence & Uncertainty", audit.uncertaintyNotes)
                    AuditBlock("12. Expected Outcome", audit.expectedOutcome)
                    AuditBlock(
                        "13. Actual Verified Result (${statusEnum?.displayName ?: audit.outcomeStatus})",
                        audit.actualOutcome.ifBlank { "Awaiting post-decision clean sessions." },
                        accent = when (statusEnum) {
                            OutcomeStatus.VALIDATED -> VoltMint
                            OutcomeStatus.PARTIAL -> StatusCyan
                            OutcomeStatus.UNDERPERFORMED, OutcomeStatus.REVERTED -> StatusAmber
                            else -> InkSecondary
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close Trace", color = VoltMint) }
        }
    )
}

@Composable
private fun AuditBlock(label: String, body: String, accent: Color = InkSecondary) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(GraphiteElevated)
            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = VoltMint, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(body.ifBlank { "—" }, style = MaterialTheme.typography.bodySmall, color = accent)
    }
}

@Composable
fun IndividualResponseProfilesCard(profiles: List<IndividualResponseProfile>) {
    DashCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = VoltMint, modifier = Modifier.size(18.dp))
                Text("Individual Response Profiles", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
            }
            StatusPill(
                text = "Regularized",
                color = StatusCyan,
                backgroundColor = StatusCyan.copy(alpha = 0.14f)
            )
        }
        Text(
            "Empirical Bayes shrinkage prevents overfitting on thin histories. Separate from guaranteed biological hypertrophy.",
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted,
            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
        )
        if (profiles.isEmpty()) {
            Text(
                "Log multiple clean sessions per muscle to calibrate individual volume tolerance and progression rates.",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                profiles.take(8).forEach { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(GraphiteElevated)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p.muscle.displayName, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text(p.summaryNote, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                String.format(Locale.US, "%+.2f%%/wk", p.estimatedWeeklyE1rmRatePct),
                                style = monoMetricStyle(12f, FontWeight.SemiBold),
                                color = if (p.estimatedWeeklyE1rmRatePct >= 0) VoltMint else StatusAmber
                            )
                            Text(
                                "MRV ×${String.format(Locale.US, "%.2f", p.estimatedMrvMultiplier)} · ${p.confidence.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = confidenceDisplayColor(p.confidence)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DecisionOutcomeTrackerCard(
    summary: OutcomeAccuracySummary,
    exercisesById: Map<Long, com.example.data.local.ExerciseEntity> = emptyMap()
) {
    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.US) }
    val rate = summary.validationRatePct
    val pillText = rate?.let { "Match ${it.toInt()}%" } ?: "Need 2+ sessions"
    val pillColor = when {
        rate == null -> InkSecondary
        rate >= 75.0 -> VoltMint
        rate >= 50.0 -> StatusCyan
        else -> StatusAmber
    }
    val pillBg = when {
        rate == null -> GraphiteElevated
        rate >= 75.0 -> EmeraldContainer
        rate >= 50.0 -> StatusCyan.copy(alpha = 0.16f)
        else -> StatusAmberDim
    }

    DashCard(borderColor = if (rate != null) EmeraldPrimary.copy(alpha = 0.35f) else HairlineBorder) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = VoltMint, modifier = Modifier.size(18.dp))
                Text("Real-World Decision Accuracy", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
            }
            StatusPill(text = pillText, color = pillColor, backgroundColor = pillBg)
        }
        Text(
            "Tracks past decisions against actual post-decision sessions (≥2 clean sessions required). Synthetic tests verify engine safety only — real accuracy is measured over weeks here.",
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted,
            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("Validated", "${summary.validatedCount}", "Confirmed", VoltMint, Modifier.weight(1f))
            MetricTile("Partial", "${summary.partialCount}", "Mixed/held", StatusCyan, Modifier.weight(1f))
            MetricTile("Missed", "${summary.underperformedCount}", "Underperf.", StatusAmber, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(GraphiteElevated)
                .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "1-Session: ${summary.inconclusiveSingleCount} · Pending: ${summary.pendingCount} · Reverted: ${summary.revertedCount}",
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary
            )
            summary.avgRealizedE1rmDeltaPct?.let { delta ->
                Text(
                    String.format(Locale.US, "Avg e1RM %+.1f%%", delta),
                    style = monoMetricStyle(11f, FontWeight.SemiBold),
                    color = if (delta >= 0.0) VoltMint else StatusAmber
                )
            }
        }
        if (summary.recentAudits.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Approve or apply recommendations from Coach Inbox, then log 2+ clean workouts per lift to compare expected vs. actual results.",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )
        } else {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                summary.recentAudits.take(5).forEach { audit ->
                    val statusEnum = OutcomeStatus.entries.find { it.name == audit.outcomeStatus }
                    val statusColor = when (statusEnum) {
                        OutcomeStatus.VALIDATED -> VoltMint
                        OutcomeStatus.PARTIAL -> StatusCyan
                        OutcomeStatus.UNDERPERFORMED -> StatusAmber
                        OutcomeStatus.REVERTED -> StatusCoral
                        else -> InkSecondary
                    }
                    val statusBg = when (statusEnum) {
                        OutcomeStatus.VALIDATED -> EmeraldContainer
                        OutcomeStatus.PARTIAL -> StatusCyan.copy(alpha = 0.14f)
                        OutcomeStatus.UNDERPERFORMED -> StatusAmberDim
                        OutcomeStatus.REVERTED -> StatusCoralDim
                        else -> GraphiteSurface
                    }
                    val exName = audit.exerciseId?.let { exercisesById[it]?.name }
                        ?: audit.muscleGroup?.replace("_", " ")?.lowercase(Locale.US)
                            ?.replaceFirstChar { it.uppercase() }
                        ?: "Program decision"

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(GraphiteElevated)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                exName,
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                text = when (statusEnum) {
                                    OutcomeStatus.PENDING_VERIFICATION -> "Pending"
                                    OutcomeStatus.INCONCLUSIVE_SINGLE_SESSION -> "1 Session"
                                    else -> statusEnum?.displayName ?: audit.outcomeStatus
                                },
                                color = statusColor,
                                backgroundColor = statusBg
                            )
                        }
                        Text(
                            "Expected: ${audit.expectedOutcome.ifBlank { audit.selectedAction }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted
                        )
                        Text(
                            "Actual: ${audit.actualOutcome.ifBlank { "Awaiting post-decision clean sessions." }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (audit.actualOutcome.isBlank()) InkSecondary else statusColor
                        )
                        Text(
                            "${dateFmt.format(Date(audit.createdAtMillis))} · ${audit.postDecisionSessionsCount} post-decision session${if (audit.postDecisionSessionsCount == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted
                        )
                    }
                }
            }
        }
    }
}

