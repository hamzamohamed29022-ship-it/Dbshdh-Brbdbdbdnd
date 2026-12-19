package com.example.domain

import com.example.data.local.ExerciseEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.SetLogEntity
import com.example.data.local.WorkoutSessionEntity
import com.example.data.model.ConfidenceLevel
import com.example.data.model.EquipmentType
import kotlin.math.abs
import kotlin.math.roundToInt

enum class DataIssueSeverity(val label: String) {
    WARNING("Warning"),
    CRITICAL("Critical")
}

enum class DataIssueType(val label: String) {
    ILLOGICAL_VALUE("Illogical Log"),
    OUTLIER_WEIGHT_OR_REPS("Outlier"),
    INCOMPLETE_SESSION("Incomplete Session"),
    DUPLICATE_RECORD("Duplicate Workout"),
    MEASUREMENT_ANOMALY("Measurement Fluctuation")
}

data class DataQualityIssue(
    val type: DataIssueType,
    val severity: DataIssueSeverity,
    val title: String,
    val detail: String,
    val sessionId: Long? = null,
    val setLogId: Long? = null,
    val exerciseId: Long? = null
)

data class DataQualityReport(
    val scorePercent: Int,
    val reliability: ConfidenceLevel,
    val issues: List<DataQualityIssue>,
    val flaggedSetIds: Set<Long>,
    val incompleteSessionIds: Set<Long>,
    val summaryLabel: String,
    val completedSessionsCount: Int = 0
) {
    val logicalIssuesCount: Int get() = issues.count { it.type == DataIssueType.ILLOGICAL_VALUE }
    val outlierIssuesCount: Int get() = issues.count { it.type == DataIssueType.OUTLIER_WEIGHT_OR_REPS }
    val incompleteSessionsCount: Int get() = issues.count { it.type == DataIssueType.INCOMPLETE_SESSION }
    val criticalIssuesCount: Int get() = issues.count { it.severity == DataIssueSeverity.CRITICAL }
}

/**
 * Deterministic data-quality auditor.
 * Detects illogical logs, statistical outliers against each lift's own history,
 * and incomplete/abandoned sessions so the coach never makes strong decisions
 * on corrupted or partial data.
 */
object DataQualityEngine {

    private const val SIX_HOURS_MS = 6L * 3600_000L
    private const val ONE_MINUTE_MS = 60_000L

    fun empty(): DataQualityReport = DataQualityReport(
        scorePercent = 0,
        reliability = ConfidenceLevel.LOW,
        issues = emptyList(),
        flaggedSetIds = emptySet(),
        incompleteSessionIds = emptySet(),
        summaryLabel = "No logged sessions yet",
        completedSessionsCount = 0
    )

    fun audit(
        sessions: List<WorkoutSessionEntity>,
        setLogs: List<SetLogEntity>,
        exercisesById: Map<Long, ExerciseEntity>,
        plannedByDayId: Map<Long, List<PlannedExerciseEntity>>,
        measurements: List<com.example.data.local.BodyMeasurementEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): DataQualityReport {
        val completedSessions = sessions.filter { it.isCompleted }
        if (sessions.isEmpty() && setLogs.isEmpty() && measurements.isEmpty()) return empty()

        val issues = mutableListOf<DataQualityIssue>()
        val flaggedSetIds = mutableSetOf<Long>()
        val incompleteSessionIds = mutableSetOf<Long>()
        val logicallyFlaggedSetIds = mutableSetOf<Long>()

        val setsBySession = setLogs.groupBy { it.sessionId }

        // 1. Illogical set logs
        setLogs.forEach { set ->
            val ex = exercisesById[set.exerciseId]
            val exName = ex?.name ?: "Exercise #${set.exerciseId}"
            val isBodyweightOnly = ex != null &&
                ex.requiredEquipment().let { it.isEmpty() || it == setOf(EquipmentType.BODYWEIGHT.name) }

            val setProblems = mutableListOf<Pair<DataIssueSeverity, String>>()

            if (set.weightKg < 0.0 ||
                (set.leftWeightKg != null && set.leftWeightKg < 0.0) ||
                (set.rightWeightKg != null && set.rightWeightKg < 0.0)
            ) {
                setProblems += DataIssueSeverity.CRITICAL to "Negative weight logged"
            } else if (set.isCompleted && set.type().countsForVolume && set.weightKg == 0.0 && !isBodyweightOnly) {
                setProblems += DataIssueSeverity.WARNING to "Zero working weight on weighted lift"
            }

            if (set.isCompleted) {
                if (set.reps <= 0 || set.reps > 40) {
                    setProblems += DataIssueSeverity.CRITICAL to "Implausible reps (${set.reps})"
                }
                if (set.leftReps != null && (set.leftReps <= 0 || set.leftReps > 40)) {
                    setProblems += DataIssueSeverity.CRITICAL to "Implausible Left reps (${set.leftReps})"
                }
                if (set.rightReps != null && (set.rightReps <= 0 || set.rightReps > 40)) {
                    setProblems += DataIssueSeverity.CRITICAL to "Implausible Right reps (${set.rightReps})"
                }
                if (set.rir !in 0..5) {
                    setProblems += DataIssueSeverity.WARNING to "RIR out of 0–5 range (${set.rir})"
                }
                if (set.executionQuality !in 1..5) {
                    setProblems += DataIssueSeverity.WARNING to "Quality out of 1–5 range (${set.executionQuality})"
                }
                if (set.completedAtMillis > nowMillis + ONE_MINUTE_MS) {
                    setProblems += DataIssueSeverity.CRITICAL to "Future timestamp on completed set"
                }
                if (set.restSecondsActual != 0 && set.restSecondsActual !in 10..900) {
                    setProblems += DataIssueSeverity.WARNING to "Unusual rest period (${set.restSecondsActual}s)"
                }
            }

            if (setProblems.isNotEmpty()) {
                val maxSeverity = if (setProblems.any { it.first == DataIssueSeverity.CRITICAL }) {
                    DataIssueSeverity.CRITICAL
                } else DataIssueSeverity.WARNING
                logicallyFlaggedSetIds += set.id
                flaggedSetIds += set.id
                issues += DataQualityIssue(
                    type = DataIssueType.ILLOGICAL_VALUE,
                    severity = maxSeverity,
                    title = "$exName (Set ${set.setNumber})",
                    detail = setProblems.joinToString(" · ") { it.second },
                    sessionId = set.sessionId,
                    setLogId = set.id,
                    exerciseId = set.exerciseId
                )
            }
        }

        // 2. Statistical weight/rep outliers per exercise vs historical median e1RM
        val cleanWorkingSets = setLogs.filter {
            it.isCompleted && it.type().countsForVolume && it.id !in logicallyFlaggedSetIds && it.weightKg > 0.0
        }
        cleanWorkingSets.groupBy { it.exerciseId }.forEach { (exerciseId, exSets) ->
            if (exSets.size < 3) return@forEach
            val exName = exercisesById[exerciseId]?.name ?: "Exercise #$exerciseId"
            val e1rms = exSets.map { HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps) }
            val medianE1rm = median(e1rms)
            val medianWeight = median(exSets.map { it.weightKg })
            val medianReps = median(exSets.map { it.reps.toDouble() })
            if (medianE1rm <= 0.0) return@forEach

            exSets.forEach { set ->
                val setE1rm = HypertrophyMath.estimateOneRepMaxKg(set.weightKg, set.reps)
                val ratio = setE1rm / medianE1rm
                val meaningfulDelta = abs(set.weightKg - medianWeight) >= 2.5 || abs(set.reps - medianReps) >= 6.0
                if (meaningfulDelta && (ratio > 1.45 || ratio < 0.55)) {
                    flaggedSetIds += set.id
                    val pct = ((ratio - 1.0) * 100.0).roundToInt()
                    val sign = if (pct >= 0) "+" else ""
                    issues += DataQualityIssue(
                        type = DataIssueType.OUTLIER_WEIGHT_OR_REPS,
                        severity = if (ratio > 1.75 || ratio < 0.40) DataIssueSeverity.CRITICAL else DataIssueSeverity.WARNING,
                        title = "Outlier: $exName (Set ${set.setNumber})",
                        detail = "${formatNum(set.weightKg)} kg × ${set.reps} ($sign$pct% vs median e1RM ${formatNum(medianE1rm)} kg)",
                        sessionId = set.sessionId,
                        setLogId = set.id,
                        exerciseId = exerciseId
                    )
                }
            }
        }

        // 3. Incomplete / stale sessions
        sessions.forEach { session ->
            val sessionWorkingDone = setsBySession[session.id].orEmpty()
                .count { it.isCompleted && it.type().countsForVolume }

            if (!session.isCompleted) {
                val ageMs = nowMillis - session.startedAtMillis
                if (ageMs > SIX_HOURS_MS) {
                    incompleteSessionIds += session.id
                    val hours = (ageMs / 3600_000L).coerceAtLeast(6L)
                    issues += DataQualityIssue(
                        type = DataIssueType.INCOMPLETE_SESSION,
                        severity = DataIssueSeverity.WARNING,
                        title = "Unclosed session: ${session.title}",
                        detail = "Open for ${hours}h with $sessionWorkingDone completed working sets",
                        sessionId = session.id
                    )
                }
            } else {
                if (sessionWorkingDone == 0) {
                    incompleteSessionIds += session.id
                    issues += DataQualityIssue(
                        type = DataIssueType.INCOMPLETE_SESSION,
                        severity = DataIssueSeverity.CRITICAL,
                        title = "Empty completed session: ${session.title}",
                        detail = "Marked finished with 0 completed working sets",
                        sessionId = session.id
                    )
                } else {
                    val plannedSetsCount = session.trainingDayId
                        ?.let { plannedByDayId[it].orEmpty() }
                        ?.sumOf { it.targetSets } ?: 0
                    if (plannedSetsCount >= 2 && sessionWorkingDone * 2 < plannedSetsCount) {
                        incompleteSessionIds += session.id
                        issues += DataQualityIssue(
                            type = DataIssueType.INCOMPLETE_SESSION,
                            severity = DataIssueSeverity.WARNING,
                            title = "Incomplete session: ${session.title}",
                            detail = "Logged $sessionWorkingDone of $plannedSetsCount planned sets (< 50%)",
                            sessionId = session.id
                        )
                    }
                }
            }
        }

        // 3b. Duplicate completed workout detection (same title/day started within 20 min with identical working set count)
        val sortedCompleted = completedSessions.sortedBy { it.startedAtMillis }
        for (i in 1 until sortedCompleted.size) {
            val prev = sortedCompleted[i - 1]
            val curr = sortedCompleted[i]
            val dtMin = abs(curr.startedAtMillis - prev.startedAtMillis) / 60_000L
            val sameDay = (prev.trainingDayId != null && prev.trainingDayId == curr.trainingDayId) ||
                prev.title.equals(curr.title, ignoreCase = true)
            val prevSets = setsBySession[prev.id].orEmpty().count { it.isCompleted && it.type().countsForVolume }
            val currSets = setsBySession[curr.id].orEmpty().count { it.isCompleted && it.type().countsForVolume }
            if (sameDay && dtMin <= 20L && prevSets > 0 && prevSets == currSets) {
                incompleteSessionIds += curr.id
                issues += DataQualityIssue(
                    type = DataIssueType.DUPLICATE_RECORD,
                    severity = DataIssueSeverity.WARNING,
                    title = "Possible duplicate: ${curr.title}",
                    detail = "Started ${dtMin}m after an identical session ($currSets working sets) — excluded from trend math until reviewed",
                    sessionId = curr.id
                )
            }
        }

        // 3c. Suspicious body measurement fluctuations (e.g., waist/shoulder jump > 8 cm or bodyweight > 5% in < 72h)
        val sortedMeas = measurements.sortedBy { it.recordedAtMillis }
        for (i in 1 until sortedMeas.size) {
            val prev = sortedMeas[i - 1]
            val curr = sortedMeas[i]
            val dtHours = (curr.recordedAtMillis - prev.recordedAtMillis) / 3600_000.0
            if (dtHours in 0.0..72.0) {
                if (prev.waistCm != null && curr.waistCm != null && abs(curr.waistCm - prev.waistCm) >= 8.0) {
                    issues += DataQualityIssue(
                        type = DataIssueType.MEASUREMENT_ANOMALY,
                        severity = DataIssueSeverity.WARNING,
                        title = "Waist measurement jump",
                        detail = "${formatNum(prev.waistCm)} → ${formatNum(curr.waistCm)} cm within ${dtHours.roundToInt()}h"
                    )
                }
                if (prev.shouldersCm != null && curr.shouldersCm != null && abs(curr.shouldersCm - prev.shouldersCm) >= 8.0) {
                    issues += DataQualityIssue(
                        type = DataIssueType.MEASUREMENT_ANOMALY,
                        severity = DataIssueSeverity.WARNING,
                        title = "Shoulder measurement jump",
                        detail = "${formatNum(prev.shouldersCm)} → ${formatNum(curr.shouldersCm)} cm within ${dtHours.roundToInt()}h"
                    )
                }
                if (prev.bodyWeightKg != null && curr.bodyWeightKg != null && prev.bodyWeightKg > 0.0) {
                    val pct = abs(curr.bodyWeightKg - prev.bodyWeightKg) / prev.bodyWeightKg * 100.0
                    if (pct >= 5.0) {
                        issues += DataQualityIssue(
                            type = DataIssueType.MEASUREMENT_ANOMALY,
                            severity = DataIssueSeverity.WARNING,
                            title = "Bodyweight spike",
                            detail = "${formatNum(prev.bodyWeightKg)} → ${formatNum(curr.bodyWeightKg)} kg (${String.format(java.util.Locale.US, "%.1f", pct)}%) in ${dtHours.roundToInt()}h"
                        )
                    }
                }
            }
        }

        // 4. Overall Reliability Score & 5-Tier Classification
        val criticalCount = issues.count { it.severity == DataIssueSeverity.CRITICAL }
        val warningCount = issues.count { it.severity == DataIssueSeverity.WARNING }
        val rawScore = 100 - (criticalCount * 14) - (warningCount * 6)
        val scorePercent = rawScore.coerceIn(0, 100)

        val reliability = when {
            completedSessions.isEmpty() -> ConfidenceLevel.VERY_LOW
            criticalCount >= 2 || scorePercent < 45 -> ConfidenceLevel.VERY_LOW
            scorePercent < 65 || criticalCount >= 1 -> ConfidenceLevel.LOW
            scorePercent >= 92 && criticalCount == 0 && completedSessions.size >= 6 -> ConfidenceLevel.VERY_HIGH
            scorePercent >= 85 && criticalCount == 0 && completedSessions.size >= 3 -> ConfidenceLevel.HIGH
            else -> ConfidenceLevel.MODERATE
        }

        val summaryLabel = when {
            completedSessions.isEmpty() -> "Insufficient history (log workouts)"
            issues.isEmpty() && completedSessions.size < 3 -> "Clean data · ${completedSessions.size}/3 sessions for High"
            issues.isEmpty() -> "Clean & verified across ${completedSessions.size} sessions"
            criticalCount > 0 -> "$criticalCount critical & $warningCount warning${if (warningCount == 1) "" else "s"} flagged"
            else -> "$warningCount minor data warning${if (warningCount == 1) "" else "s"} flagged"
        }

        return DataQualityReport(
            scorePercent = scorePercent,
            reliability = reliability,
            issues = issues.sortedByDescending { it.severity == DataIssueSeverity.CRITICAL },
            flaggedSetIds = flaggedSetIds,
            incompleteSessionIds = incompleteSessionIds,
            summaryLabel = summaryLabel,
            completedSessionsCount = completedSessions.size
        )
    }

    /**
     * Per-exercise reliability level used to downgrade coaching decision confidence
     * when a lift's recent data contains anomalies, incomplete sessions, or thin history.
     */
    fun reliabilityForExercise(
        exerciseId: Long,
        setLogs: List<SetLogEntity>,
        report: DataQualityReport
    ): ConfidenceLevel {
        val exWorking = setLogs.filter { it.isCompleted && it.type().countsForVolume && it.exerciseId == exerciseId }
        val sessionIds = exWorking.map { it.sessionId }.toSet()
        val hasFlaggedSet = exWorking.any { it.id in report.flaggedSetIds }
        val hasIncompleteSession = sessionIds.any { it in report.incompleteSessionIds }
        return when {
            hasFlaggedSet || hasIncompleteSession || exWorking.isEmpty() -> ConfidenceLevel.LOW
            sessionIds.size < 2 || report.reliability == ConfidenceLevel.LOW -> ConfidenceLevel.MODERATE
            else -> report.reliability
        }
    }

    private fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    private fun formatNum(v: Double): String =
        if (v % 1.0 == 0.0) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)
}
