package com.example.domain

import com.example.data.local.DecisionAuditEntity
import com.example.data.local.ExerciseEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.SetLogEntity
import com.example.data.local.WorkoutSessionEntity
import com.example.data.model.ConfidenceLevel
import com.example.data.model.MuscleGroup
import com.example.data.model.OutcomeStatus
import kotlin.math.abs
import kotlin.math.sqrt

data class TrainingContextSnapshot(
    val daysSinceLastCompletedSession: Double?,
    val hasExtendedGap: Boolean, // >= 10 days missed
    val latestPerceivedFatigue: Int?, // 1..5
    val reportedPoorSleepOrIllness: Boolean,
    val reportedJointDiscomfort: Boolean,
    val reportedMachineChange: Boolean,
    val recentSessionCount14d: Int,
    val notesSummary: String
) {
    val hasConfoundingContext: Boolean
        get() = hasExtendedGap || reportedPoorSleepOrIllness || reportedJointDiscomfort || reportedMachineChange
}

/**
 * Extracts deterministic training context signals (missed workouts, perceived fatigue,
 * sleep/illness, joint discomfort, machine swaps) from logged session records.
 */
object TrainingContextEngine {
    private const val DAY_MS = 24L * 3600_000L

    fun analyze(
        sessions: List<WorkoutSessionEntity>,
        exerciseSetsForLatestSession: List<SetLogEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): TrainingContextSnapshot {
        val completed = sessions.filter { it.isCompleted }.sortedByDescending { it.startedAtMillis }
        val latest = completed.firstOrNull()
        val daysGap = latest?.let { ((nowMillis - it.startedAtMillis).coerceAtLeast(0L)).toDouble() / DAY_MS }
        val recent14d = completed.count { (nowMillis - it.startedAtMillis) <= 14L * DAY_MS }

        val recentNotes = completed.take(2).joinToString(" ") { it.notes.lowercase() }
        val poorSleep = recentNotes.contains("sleep") || recentNotes.contains("sick") ||
            recentNotes.contains("ill") || recentNotes.contains("exhausted") ||
            recentNotes.contains("tired") || recentNotes.contains("نوم") || recentNotes.contains("مرض")
        val jointDiscomfort = recentNotes.contains("pain") || recentNotes.contains("joint") ||
            recentNotes.contains("elbow") || recentNotes.contains("shoulder pain") ||
            recentNotes.contains("tendon") || recentNotes.contains("hurt") ||
            recentNotes.contains("ألم") || recentNotes.contains("مفصل")
        val machineChange = recentNotes.contains("machine change") || recentNotes.contains("different machine") ||
            recentNotes.contains("gym change") || recentNotes.contains("equipment change") ||
            recentNotes.contains("تغيير جهاز")

        val flags = buildList {
            if (daysGap != null && daysGap >= 10.0) add("${daysGap.toInt()}d layoff gap")
            if (poorSleep) add("poor sleep/illness note")
            if (jointDiscomfort) add("joint discomfort note")
            if (machineChange) add("machine/equipment change note")
            if (latest != null && latest.perceivedFatigue >= 4) add("high session fatigue (${latest.perceivedFatigue}/5)")
            if (exerciseSetsForLatestSession.any { it.executionQuality <= 2 }) add("poor logged execution")
        }

        return TrainingContextSnapshot(
            daysSinceLastCompletedSession = daysGap,
            hasExtendedGap = daysGap != null && daysGap >= 10.0,
            latestPerceivedFatigue = latest?.perceivedFatigue,
            reportedPoorSleepOrIllness = poorSleep,
            reportedJointDiscomfort = jointDiscomfort,
            reportedMachineChange = machineChange,
            recentSessionCount14d = recent14d,
            notesSummary = if (flags.isEmpty()) "No confounding context detected" else flags.joinToString(" · ")
        )
    }
}

data class ExerciseEffectivenessReport(
    val exerciseId: Long,
    val exerciseName: String,
    val sampleSessions: Int,
    val progressionScore: Double, // 0..100
    val qualityScore: Double,     // 0..100
    val fatigueEfficiencyScore: Double, // 0..100
    val overallScore: Double,     // 0..100
    val e1rmTrendPct: Double,
    val isPersistentlyStagnant: Boolean,
    val verdict: String
)

/**
 * Evaluates each exercise's multi-session effectiveness (progression consistency,
 * execution quality, and fatigue/axial cost). Requires >= 3 clean sessions before
 * flagging persistent stagnation.
 */
object ExerciseEffectivenessEngine {

    fun evaluate(
        exercise: ExerciseEntity,
        cleanSetsBySession: List<Pair<Long, List<SetLogEntity>>>, // newest first
        context: TrainingContextSnapshot
    ): ExerciseEffectivenessReport {
        val n = cleanSetsBySession.size
        if (n == 0) {
            return ExerciseEffectivenessReport(
                exerciseId = exercise.id,
                exerciseName = exercise.name,
                sampleSessions = 0,
                progressionScore = 50.0,
                qualityScore = 50.0,
                fatigueEfficiencyScore = 50.0,
                overallScore = 50.0,
                e1rmTrendPct = 0.0,
                isPersistentlyStagnant = false,
                verdict = "Insufficient sessions"
            )
        }

        val sessionE1rms = cleanSetsBySession.map { (_, sets) ->
            sets.maxOf { HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps) }
        }
        val avgQuality = cleanSetsBySession.flatMap { it.second }.map { it.executionQuality }.average()
        val avgRir = cleanSetsBySession.take(3).flatMap { it.second }.map { it.rir }.average()

        val trendPct = if (n >= 2) {
            val newest = sessionE1rms.first()
            val windowOldest = sessionE1rms[minOf(n - 1, 2)]
            if (windowOldest > 0.0) ((newest - windowOldest) / windowOldest) * 100.0 else 0.0
        } else 0.0

        val progressionScore = when {
            n < 2 -> 50.0
            else -> (55.0 + trendPct * 8.5).coerceIn(10.0, 100.0)
        }
        val qualityScore = ((avgQuality / 5.0) * 100.0).coerceIn(0.0, 100.0)
        val axialPenalty = (exercise.axialFatigueFactor - 0.8).coerceAtLeast(0.0) * 18.0
        val jointPenalty = if (context.reportedJointDiscomfort) 20.0 else 0.0
        val fatigueEfficiency = (90.0 - axialPenalty - jointPenalty).coerceIn(15.0, 100.0)

        val overall = (progressionScore * 0.45 + qualityScore * 0.35 + fatigueEfficiency * 0.20).coerceIn(0.0, 100.0)
        val stagnant = n >= 3 && trendPct <= 0.8 && avgRir <= 1.4 && !context.hasExtendedGap

        val verdict = when {
            n < 3 -> "Building baseline ($n/3 clean sessions)"
            stagnant -> "Persistent stagnation (${String.format(java.util.Locale.US, "%+.1f", trendPct)}% over 3 sessions)"
            overall >= 78.0 -> "High effectiveness"
            overall >= 58.0 -> "Productive / acceptable"
            else -> "Low efficiency — monitor"
        }

        return ExerciseEffectivenessReport(
            exerciseId = exercise.id,
            exerciseName = exercise.name,
            sampleSessions = n,
            progressionScore = progressionScore,
            qualityScore = qualityScore,
            fatigueEfficiencyScore = fatigueEfficiency,
            overallScore = overall,
            e1rmTrendPct = trendPct,
            isPersistentlyStagnant = stagnant,
            verdict = verdict
        )
    }
}

data class IndividualResponseProfile(
    val muscle: MuscleGroup,
    val sampleSessions: Int,
    val estimatedWeeklyE1rmRatePct: Double, // Regularized (shrunk toward conservative prior)
    val shrinkageWeight: Double, // 0..1 (higher = more individual data, less prior)
    val estimatedMrvMultiplier: Double, // 0.80..1.25 personal tolerance adjustment
    val avgExecutionQuality: Double,
    val verifiedDecisionCount: Int,
    val decisionAccuracyPct: Double?, // Null when < 1 verified multi-session outcome
    val confidence: ConfidenceLevel,
    val summaryNote: String
)

/**
 * Regularized individual response learning engine.
 * Applies empirical Bayes shrinkage toward conservative population priors
 * so sparse histories (1–3 sessions) never overfit.
 */
object ResponseLearningEngine {
    private const val PRIOR_WEEKLY_PCT_GAIN = 0.55 // conservative general hypertrophy trainee prior
    private const val SHRINKAGE_K = 5.0 // pseudo-observations in prior
    private const val WEEK_MS = 7L * 24L * 3600_000L

    fun buildProfiles(
        setLogs: List<SetLogEntity>,
        exercisesById: Map<Long, ExerciseEntity>,
        dataQuality: DataQualityReport,
        audits: List<DecisionAuditEntity> = emptyList()
    ): List<IndividualResponseProfile> {
        val clean = setLogs.filter {
            it.isCompleted && it.type().countsForVolume && it.id !in dataQuality.flaggedSetIds && it.weightKg > 0.0
        }

        return MuscleGroup.entries.mapNotNull { muscle ->
            val muscleSets = clean.filter { exercisesById[it.exerciseId]?.primaryMuscleGroup() == muscle }
            if (muscleSets.isEmpty()) return@mapNotNull null

            val distinctSessions = muscleSets.map { it.sessionId }.distinct().size
            val avgQuality = muscleSets.map { it.executionQuality }.average()

            // Aggregate per-exercise weekly e1RM change rates
            val rawRates = muscleSets.groupBy { it.exerciseId }.mapNotNull { (_, exSets) ->
                val bySession = exSets.groupBy { it.sessionId }
                    .entries
                    .map { (_, l) -> l.maxOf { it.completedAtMillis } to l.maxOf { HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps) } }
                    .sortedBy { it.first }
                if (bySession.size < 2) return@mapNotNull null
                val spanWeeks = ((bySession.last().first - bySession.first().first).toDouble() / WEEK_MS).coerceAtLeast(0.5)
                val first = bySession.first().second
                val last = bySession.last().second
                if (first <= 0.0) return@mapNotNull null
                (((last - first) / first) * 100.0 / spanWeeks).coerceIn(-2.5, 4.0)
            }

            val observedRate = if (rawRates.isNotEmpty()) rawRates.average() else PRIOR_WEEKLY_PCT_GAIN
            // Ridge / empirical Bayes shrinkage: weight = n / (n + k)
            val weight = distinctSessions.toDouble() / (distinctSessions.toDouble() + SHRINKAGE_K)
            val regularizedRate = weight * observedRate + (1.0 - weight) * PRIOR_WEEKLY_PCT_GAIN

            // Personal outcome verification stats
            val muscleAudits = audits.filter {
                it.muscleGroup == muscle.name &&
                    it.outcomeStatus in setOf(
                        OutcomeStatus.VALIDATED.name,
                        OutcomeStatus.PARTIAL.name,
                        OutcomeStatus.UNDERPERFORMED.name
                    )
            }
            val accuracyPct = if (muscleAudits.isNotEmpty()) {
                val hits = muscleAudits.count { it.outcomeStatus == OutcomeStatus.VALIDATED.name } +
                    muscleAudits.count { it.outcomeStatus == OutcomeStatus.PARTIAL.name } * 0.5
                (hits / muscleAudits.size.toDouble()) * 100.0
            } else null

            // Conservative personal MRV multiplier modulated by verified response & quality
            val rawMrvMult = when {
                distinctSessions < 4 -> 1.0
                regularizedRate >= 0.9 && avgQuality >= 4.0 -> 1.12
                regularizedRate < 0.15 && avgQuality < 3.4 -> 0.88
                else -> 1.0
            }
            val mrvMult = (weight * rawMrvMult + (1.0 - weight) * 1.0).coerceIn(0.82, 1.22)

            val confidence = when {
                distinctSessions < 2 || dataQuality.reliability == ConfidenceLevel.VERY_LOW -> ConfidenceLevel.VERY_LOW
                distinctSessions < 4 || dataQuality.reliability == ConfidenceLevel.LOW -> ConfidenceLevel.LOW
                distinctSessions >= 10 && rawRates.size >= 2 && dataQuality.reliability.rank >= ConfidenceLevel.HIGH.rank -> ConfidenceLevel.VERY_HIGH
                distinctSessions >= 6 && rawRates.isNotEmpty() -> ConfidenceLevel.HIGH
                else -> ConfidenceLevel.MODERATE
            }

            val note = buildString {
                if (distinctSessions < 4) append("Prior-dominant (shrinkage ${(weight * 100).toInt()}% personal). ")
                else append("Calibrated (${(weight * 100).toInt()}% personal data). ")
                if (accuracyPct != null) append("Past decisions: ${accuracyPct.toInt()}% match.")
                else append("Awaiting multi-session outcome checks.")
            }

            IndividualResponseProfile(
                muscle = muscle,
                sampleSessions = distinctSessions,
                estimatedWeeklyE1rmRatePct = regularizedRate,
                shrinkageWeight = weight,
                estimatedMrvMultiplier = mrvMult,
                avgExecutionQuality = avgQuality,
                verifiedDecisionCount = muscleAudits.size,
                decisionAccuracyPct = accuracyPct,
                confidence = confidence,
                summaryNote = note.trim()
            )
        }.sortedByDescending { it.sampleSessions }
    }
}

data class OutcomeAccuracySummary(
    val totalTracked: Int = 0,
    val validatedCount: Int = 0,
    val partialCount: Int = 0,
    val underperformedCount: Int = 0,
    val inconclusiveSingleCount: Int = 0,
    val pendingCount: Int = 0,
    val revertedCount: Int = 0,
    val validationRatePct: Double? = null,
    val avgRealizedE1rmDeltaPct: Double? = null,
    val recentAudits: List<DecisionAuditEntity> = emptyList()
) {
    val verifiedCount: Int
        get() = validatedCount + partialCount + underperformedCount
}

/**
 * Evaluates approved or autonomously applied decisions against actual subsequent
 * clean sessions. Deliberately requires >= 2 post-decision clean sessions before
 * marking a decision VALIDATED or UNDERPERFORMED.
 */
object OutcomeVerificationEngine {

    private fun verifySingleAudit(
        audit: DecisionAuditEntity,
        allSetLogs: List<SetLogEntity>,
        flagged: Set<Long>,
        nowMillis: Long
    ): DecisionAuditEntity? {
        val exId = audit.exerciseId ?: return null
        if (audit.outcomeStatus == OutcomeStatus.REVERTED.name) return null

        val postSets = allSetLogs.filter {
            it.exerciseId == exId &&
                it.isCompleted &&
                it.type().countsForVolume &&
                it.id !in flagged &&
                it.completedAtMillis > audit.createdAtMillis
        }
        val bySession = postSets.groupBy { it.sessionId }
            .entries
            .sortedBy { (_, list) -> list.maxOf { it.completedAtMillis } }

        if (bySession.isEmpty()) return null
        val sessionCount = bySession.size

        val latestE1rm = bySession.last().value.maxOf { HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps) }
        val latestAvgQuality = bySession.last().value.map { it.executionQuality }.average()
        val baselineE1rm = audit.baselineE1rmKg ?: latestE1rm
        val deltaPct = if (baselineE1rm > 0.0) ((latestE1rm - baselineE1rm) / baselineE1rm) * 100.0 else 0.0

        val (status, actualSummary) = when {
            sessionCount < 2 -> OutcomeStatus.INCONCLUSIVE_SINGLE_SESSION to
                "1 post-decision session logged (e1RM ${String.format(java.util.Locale.US, "%+.1f", deltaPct)}%, quality ${String.format(java.util.Locale.US, "%.1f", latestAvgQuality)}/5). Waiting for a 2nd clean session before confirming."
            audit.arbitrationOutcome == com.example.data.model.ArbitrationOutcome.APPROVE_PROGRESSION.name -> {
                when {
                    deltaPct >= 0.4 && latestAvgQuality >= 3.4 -> OutcomeStatus.VALIDATED to
                        "Validated across $sessionCount sessions: e1RM ${String.format(java.util.Locale.US, "%+.1f", deltaPct)}%, quality ${String.format(java.util.Locale.US, "%.1f", latestAvgQuality)}/5."
                    deltaPct >= -0.8 -> OutcomeStatus.PARTIAL to
                        "Partial match across $sessionCount sessions: e1RM ${String.format(java.util.Locale.US, "%+.1f", deltaPct)}%, maintained output."
                    else -> OutcomeStatus.UNDERPERFORMED to
                        "Underperformed across $sessionCount sessions: e1RM ${String.format(java.util.Locale.US, "%+.1f", deltaPct)}%. Consider reviewing recovery/load."
                }
            }
            audit.arbitrationOutcome in setOf(
                com.example.data.model.ArbitrationOutcome.REDUCE_WORKLOAD.name,
                com.example.data.model.ArbitrationOutcome.DELOAD.name
            ) -> {
                if (latestAvgQuality >= (audit.baselineAvgQuality ?: 3.0) - 0.1 && deltaPct >= -2.5) {
                    OutcomeStatus.VALIDATED to
                        "Recovery adjustment preserved quality (${String.format(java.util.Locale.US, "%.1f", latestAvgQuality)}/5) across $sessionCount sessions."
                } else {
                    OutcomeStatus.PARTIAL to
                        "Mixed recovery response across $sessionCount sessions (e1RM ${String.format(java.util.Locale.US, "%+.1f", deltaPct)}%)."
                }
            }
            else -> {
                if (abs(deltaPct) <= 4.0) OutcomeStatus.VALIDATED to
                    "Held steady as expected across $sessionCount sessions (e1RM ${String.format(java.util.Locale.US, "%+.1f", deltaPct)}%)."
                else OutcomeStatus.PARTIAL to
                    "Observed shift of ${String.format(java.util.Locale.US, "%+.1f", deltaPct)}% across $sessionCount sessions."
            }
        }

        return if (status.name != audit.outcomeStatus || sessionCount != audit.postDecisionSessionsCount) {
            audit.copy(
                outcomeStatus = status.name,
                actualOutcome = actualSummary,
                postDecisionSessionsCount = sessionCount,
                outcomeVerifiedAtMillis = nowMillis
            )
        } else null
    }

    fun verifyAudits(
        audits: List<DecisionAuditEntity>,
        allSetLogs: List<SetLogEntity>,
        dataQuality: DataQualityReport,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DecisionAuditEntity> {
        val flagged = dataQuality.flaggedSetIds
        return audits.mapNotNull { audit -> verifySingleAudit(audit, allSetLogs, flagged, nowMillis) }
    }

    fun verifyAndMerge(
        audits: List<DecisionAuditEntity>,
        allSetLogs: List<SetLogEntity>,
        dataQuality: DataQualityReport,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DecisionAuditEntity> {
        val flagged = dataQuality.flaggedSetIds
        return audits.map { audit -> verifySingleAudit(audit, allSetLogs, flagged, nowMillis) ?: audit }
    }

    /**
     * Aggregates real-world post-decision outcome statuses across logged weeks.
     * Deliberately returns null validationRatePct when no decision has reached
     * multi-session verification (>= 2 clean sessions), avoiding fabricated 0% metrics.
     */
    fun summarize(
        audits: List<DecisionAuditEntity>,
        allSetLogs: List<SetLogEntity> = emptyList(),
        dataQuality: DataQualityReport = DataQualityEngine.empty()
    ): OutcomeAccuracySummary {
        if (audits.isEmpty()) return OutcomeAccuracySummary()

        var validated = 0
        var partial = 0
        var underperformed = 0
        var inconclusive = 0
        var pending = 0
        var reverted = 0
        val flagged = dataQuality.flaggedSetIds
        val realizedDeltas = mutableListOf<Double>()

        for (audit in audits) {
            when (audit.outcomeStatus) {
                OutcomeStatus.VALIDATED.name -> validated++
                OutcomeStatus.PARTIAL.name -> partial++
                OutcomeStatus.UNDERPERFORMED.name -> underperformed++
                OutcomeStatus.INCONCLUSIVE_SINGLE_SESSION.name -> inconclusive++
                OutcomeStatus.REVERTED.name -> reverted++
                else -> pending++
            }

            if (
                audit.outcomeStatus in setOf(
                    OutcomeStatus.VALIDATED.name,
                    OutcomeStatus.PARTIAL.name,
                    OutcomeStatus.UNDERPERFORMED.name
                ) && audit.exerciseId != null && (audit.baselineE1rmKg ?: 0.0) > 0.0
            ) {
                val baseline = audit.baselineE1rmKg!!
                val postBySession = allSetLogs.filter {
                    it.exerciseId == audit.exerciseId &&
                        it.isCompleted &&
                        it.type().countsForVolume &&
                        it.id !in flagged &&
                        it.completedAtMillis > audit.createdAtMillis
                }.groupBy { it.sessionId }
                    .entries
                    .sortedBy { (_, list) -> list.maxOf { it.completedAtMillis } }

                if (postBySession.size >= 2) {
                    val latestE1rm = postBySession.last().value.maxOf {
                        HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps)
                    }
                    realizedDeltas += ((latestE1rm - baseline) / baseline) * 100.0
                }
            }
        }

        val verified = validated + partial + underperformed
        val ratePct = if (verified > 0) {
            ((validated + partial * 0.5) / verified.toDouble()) * 100.0
        } else null

        val avgDelta = if (realizedDeltas.isNotEmpty()) realizedDeltas.average() else null
        val recent = audits.sortedByDescending { it.outcomeVerifiedAtMillis ?: it.createdAtMillis }.take(8)

        return OutcomeAccuracySummary(
            totalTracked = audits.size,
            validatedCount = validated,
            partialCount = partial,
            underperformedCount = underperformed,
            inconclusiveSingleCount = inconclusive,
            pendingCount = pending,
            revertedCount = reverted,
            validationRatePct = ratePct,
            avgRealizedE1rmDeltaPct = avgDelta,
            recentAudits = recent
        )
    }
}

/**
 * Helper math for de-correlated dispersion/consistency calculation.
 */
internal fun coefficientOfVariation(values: List<Double>): Double {
    if (values.size < 2) return 0.0
    val mean = values.average()
    if (abs(mean) < 1e-6) return 0.0
    val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
    return sqrt(variance) / abs(mean)
}
