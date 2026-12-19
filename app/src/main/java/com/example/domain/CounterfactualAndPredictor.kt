package com.example.domain

import com.example.data.local.ExerciseEntity
import com.example.data.local.MuscleTargetEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.SetLogEntity
import com.example.data.local.TrainingDayEntity
import com.example.data.local.WorkoutSessionEntity
import com.example.data.model.ConfidenceLevel
import com.example.data.model.MuscleGroup
import com.example.data.model.WEEKDAY_LABELS
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

sealed class CounterfactualChange {
    abstract val summaryLabel: String

    data class SetDelta(
        val exerciseId: Long,
        val exerciseName: String,
        val deltaSets: Int
    ) : CounterfactualChange() {
        override val summaryLabel: String
            get() = "${if (deltaSets >= 0) "+" else ""}$deltaSets sets/session on $exerciseName"
    }

    data class ExerciseSwap(
        val fromExerciseId: Long,
        val fromName: String,
        val toExerciseId: Long,
        val toName: String
    ) : CounterfactualChange() {
        override val summaryLabel: String
            get() = "Swap $fromName → $toName"
    }

    data class DayShift(
        val fromDayOfWeek: Int,
        val toDayOfWeek: Int
    ) : CounterfactualChange() {
        override val summaryLabel: String
            get() = "Swap ${WEEKDAY_LABELS.getOrElse(fromDayOfWeek) { "?" }} ↔ ${WEEKDAY_LABELS.getOrElse(toDayOfWeek) { "?" }}"
    }
}

data class CounterfactualMuscleDelta(
    val muscle: MuscleGroup,
    val beforeSets: Double,
    val afterSets: Double,
    val beforeZone: VolumeZone,
    val afterZone: VolumeZone
) {
    val deltaSets: Double get() = afterSets - beforeSets
}

enum class CounterfactualVerdict(val label: String) {
    IMPROVEMENT("Net Improvement"),
    TRADEOFF("Balanced Trade-off"),
    HIGHER_RISK("Higher Fatigue Risk"),
    NEUTRAL("No Change")
}

data class CounterfactualResult(
    val appliedChanges: List<CounterfactualChange>,
    val baselineSim: SimulationResult,
    val projectedSim: SimulationResult,
    val baselineInterference: WeeklyInterferenceSummary,
    val projectedInterference: WeeklyInterferenceSummary,
    val totalSetsDelta: Int,
    val durationMinutesDelta: Int,
    val avgAxialDelta: Double,
    val crossDayInterferenceDelta: Double,
    val intraSessionInterferenceDelta: Double,
    val avgPerfPenaltyDeltaPct: Double,
    val vTaperFocusDelta: Int,
    val affectedMuscles: List<CounterfactualMuscleDelta>,
    val verdict: CounterfactualVerdict,
    val explanation: String,
    val projectedDays: List<TrainingDayEntity>,
    val projectedPlannedByDayId: Map<Long, List<PlannedExerciseEntity>>
)

/**
 * Deterministic what-if simulator: clones the active weekly program in memory,
 * applies hypothetical set/swap/day-shift edits, and reports exact deltas in
 * effective volume, MRV status, interference risk, and modeled performance penalty.
 */
object CounterfactualSimulatorEngine {

    fun simulate(
        baseDays: List<TrainingDayEntity>,
        basePlannedByDayId: Map<Long, List<PlannedExerciseEntity>>,
        changes: List<CounterfactualChange>,
        exercisesById: Map<Long, ExerciseEntity>,
        targetsByMuscle: Map<MuscleGroup, MuscleTargetEntity>,
        indirectScale: Double = 0.5
    ): CounterfactualResult {
        val baselineSim = ProgramSimulator.simulate(
            draftDays = baseDays,
            draftPlannedByDay = basePlannedByDayId,
            exercisesById = exercisesById,
            targetsByMuscle = targetsByMuscle,
            indirectScale = indirectScale
        )
        val baselineInterference = InterferenceEngine.analyzeWeekly(baseDays, basePlannedByDayId, exercisesById)

        // Deep-copy schedule state in memory
        val draftDays = baseDays.map { it.copy() }.toMutableList()
        val draftPlanned = basePlannedByDayId
            .mapValues { (_, list) -> list.map { it.copy() }.toMutableList() }
            .toMutableMap()

        changes.forEach { change ->
            when (change) {
                is CounterfactualChange.SetDelta -> {
                    draftPlanned.values.forEach { list ->
                        for (idx in list.indices) {
                            val item = list[idx]
                            if (item.exerciseId == change.exerciseId) {
                                list[idx] = item.copy(targetSets = (item.targetSets + change.deltaSets).coerceIn(1, 10))
                            }
                        }
                    }
                }
                is CounterfactualChange.ExerciseSwap -> {
                    val targetEx = exercisesById[change.toExerciseId]
                    draftPlanned.values.forEach { list ->
                        for (idx in list.indices) {
                            val item = list[idx]
                            if (item.exerciseId == change.fromExerciseId) {
                                list[idx] = item.copy(
                                    exerciseId = change.toExerciseId,
                                    targetRepMin = targetEx?.defaultRepMin ?: item.targetRepMin,
                                    targetRepMax = targetEx?.defaultRepMax ?: item.targetRepMax,
                                    restSeconds = targetEx?.defaultRestSeconds ?: item.restSeconds
                                )
                            }
                        }
                    }
                }
                is CounterfactualChange.DayShift -> {
                    if (change.fromDayOfWeek == change.toDayOfWeek) return@forEach
                    val dayAIdx = draftDays.indexOfFirst { it.dayOfWeek == change.fromDayOfWeek }
                    val dayBIdx = draftDays.indexOfFirst { it.dayOfWeek == change.toDayOfWeek }
                    if (dayAIdx >= 0 && dayBIdx >= 0) {
                        val dayA = draftDays[dayAIdx]
                        val dayB = draftDays[dayBIdx]
                        // Swap their weekday slots
                        draftDays[dayAIdx] = dayA.copy(dayOfWeek = dayB.dayOfWeek)
                        draftDays[dayBIdx] = dayB.copy(dayOfWeek = dayA.dayOfWeek)
                    }
                }
            }
        }

        val sortedDays = draftDays.sortedBy { it.dayOfWeek }
        val finalPlanned = draftPlanned.mapValues { (_, list) -> list.toList() }

        val projectedSim = ProgramSimulator.simulate(
            draftDays = sortedDays,
            draftPlannedByDay = finalPlanned,
            exercisesById = exercisesById,
            targetsByMuscle = targetsByMuscle,
            indirectScale = indirectScale
        )
        val projectedInterference = InterferenceEngine.analyzeWeekly(sortedDays, finalPlanned, exercisesById)

        val baseVolByMuscle = baselineSim.volumeReports.associateBy { it.muscle }
        val projVolByMuscle = projectedSim.volumeReports.associateBy { it.muscle }
        val affectedMuscles = MuscleGroup.entries.mapNotNull { mg ->
            val b = baseVolByMuscle[mg] ?: return@mapNotNull null
            val p = projVolByMuscle[mg] ?: return@mapNotNull null
            if (abs(p.totalEffectiveSets - b.totalEffectiveSets) >= 0.05 || p.zone != b.zone) {
                CounterfactualMuscleDelta(
                    muscle = mg,
                    beforeSets = b.totalEffectiveSets,
                    afterSets = p.totalEffectiveSets,
                    beforeZone = b.zone,
                    afterZone = p.zone
                )
            } else null
        }.sortedByDescending { abs(it.deltaSets) }

        val totalSetsDelta = projectedSim.totalWeeklySets - baselineSim.totalWeeklySets
        val durationDelta = projectedSim.estimatedWeeklyDurationMinutes - baselineSim.estimatedWeeklyDurationMinutes
        val avgAxialDelta = projectedSim.avgAxialFatigue - baselineSim.avgAxialFatigue
        val crossDelta = projectedInterference.totalCrossDayScore - baselineInterference.totalCrossDayScore
        val intraDelta = projectedInterference.totalIntraSessionScore - baselineInterference.totalIntraSessionScore
        val penaltyDelta = projectedInterference.avgEstimatedPerfPenaltyPct - baselineInterference.avgEstimatedPerfPenaltyPct
        val vTaperDelta = projectedSim.vTaperFocusPercent - baselineSim.vTaperFocusPercent
        val optimalDelta = projectedSim.optimalMusclesCount - baselineSim.optimalMusclesCount
        val overMrvDelta = projectedSim.overMrvMusclesCount - baselineSim.overMrvMusclesCount

        val verdict = when {
            changes.isEmpty() -> CounterfactualVerdict.NEUTRAL
            overMrvDelta > 0 || penaltyDelta >= 1.5 -> CounterfactualVerdict.HIGHER_RISK
            (optimalDelta > 0 && overMrvDelta <= 0 && penaltyDelta <= 0.5) ||
                (penaltyDelta <= -0.8 && overMrvDelta <= 0) ||
                (crossDelta <= -8.0 && overMrvDelta <= 0) -> CounterfactualVerdict.IMPROVEMENT
            else -> CounterfactualVerdict.TRADEOFF
        }

        val explanation = when (verdict) {
            CounterfactualVerdict.NEUTRAL -> "Add a set change, exercise swap, or weekday shift to preview impacts."
            CounterfactualVerdict.IMPROVEMENT -> buildString {
                append("Scenario improves recovery/stimulus balance")
                if (optimalDelta > 0) append(" (+$optimalDelta muscle${if (optimalDelta == 1) "" else "s"} in MAV)")
                if (crossDelta < -1.0) append(", cross-day interference ${String.format("%.1f", crossDelta)}")
                if (penaltyDelta < -0.2) append(", est. penalty ${String.format("%.1f", penaltyDelta)}%")
                append(".")
            }
            CounterfactualVerdict.HIGHER_RISK -> buildString {
                append("Caution: ")
                if (overMrvDelta > 0) append("pushes +$overMrvDelta muscle(s) over MRV")
                if (penaltyDelta >= 1.5) {
                    if (overMrvDelta > 0) append(" and ")
                    append("raises modeled fatigue penalty by +${String.format("%.1f", penaltyDelta)}%")
                }
                append(".")
            }
            CounterfactualVerdict.TRADEOFF -> "Mixed trade-off: volume shifts by ${if (totalSetsDelta >= 0) "+" else ""}$totalSetsDelta sets/wk (${if (durationDelta >= 0) "+" else ""}$durationDelta min) with minor fatigue impact."
        }

        return CounterfactualResult(
            appliedChanges = changes,
            baselineSim = baselineSim,
            projectedSim = projectedSim,
            baselineInterference = baselineInterference,
            projectedInterference = projectedInterference,
            totalSetsDelta = totalSetsDelta,
            durationMinutesDelta = durationDelta,
            avgAxialDelta = avgAxialDelta,
            crossDayInterferenceDelta = crossDelta,
            intraSessionInterferenceDelta = intraDelta,
            avgPerfPenaltyDeltaPct = penaltyDelta,
            vTaperFocusDelta = vTaperDelta,
            affectedMuscles = affectedMuscles,
            verdict = verdict,
            explanation = explanation,
            projectedDays = sortedDays,
            projectedPlannedByDayId = finalPlanned
        )
    }
}

data class ForecastPoint(
    val weekOffset: Int, // 0 = current baseline, 1..H = projected future week
    val label: String,
    val p15: Double, // Conservative lower bound
    val p50: Double, // Median damped projection
    val p85: Double  // Optimistic upper bound
)

data class ExerciseLongTermForecast(
    val exerciseId: Long,
    val exerciseName: String,
    val primaryMuscle: MuscleGroup,
    val baselineE1rmKg: Double,
    val slopeKgPerWeek: Double,
    val rSquared: Double,
    val sampleSessions: Int,
    val uncertaintyLevel: ConfidenceLevel,
    val points: List<ForecastPoint>,
    val weeklyTonnageScale: Double
) {
    val finalMedianKg: Double get() = points.lastOrNull()?.p50 ?: baselineE1rmKg
    val finalLowKg: Double get() = points.lastOrNull()?.p15 ?: baselineE1rmKg
    val finalHighKg: Double get() = points.lastOrNull()?.p85 ?: baselineE1rmKg
    val projectedMedianPctGain: Double
        get() = if (baselineE1rmKg > 0.0) ((finalMedianKg - baselineE1rmKg) / baselineE1rmKg) * 100.0 else 0.0
}

data class LongTermProjectionReport(
    val horizonWeeks: Int,
    val exerciseForecasts: List<ExerciseLongTermForecast>,
    val aggregateVolumePoints: List<ForecastPoint>,
    val overallUncertainty: ConfidenceLevel,
    val dataQualityMultiplier: Double,
    val scientificDisclaimer: String
)

/**
 * Deterministic multi-mesocycle performance & training-volume trajectory predictor.
 * Uses OLS regression on clean historical e1RM with diminishing-returns damping
 * and widening uncertainty cones (P15 / P50 / P85). Explicitly does NOT promise
 * guaranteed actual biological muscle growth from workout logs alone.
 */
object LongTermPredictorEngine {

    private const val WEEK_MS = 7L * 24L * 3600_000L
    const val DISCLAIMER =
        "Modeled performance & training-volume envelopes only — NOT guaranteed biological muscle growth. Actual hypertrophy depends on unobserved factors (nutrition, sleep, stress, genetics, and adherence)."

    fun predict(
        sessions: List<WorkoutSessionEntity>,
        setLogs: List<SetLogEntity>,
        exercisesById: Map<Long, ExerciseEntity>,
        volumeReports: List<MuscleVolumeReport>,
        dataQuality: DataQualityReport,
        horizonWeeks: Int = 16,
        nowMillis: Long = System.currentTimeMillis()
    ): LongTermProjectionReport {
        val safeHorizon = horizonWeeks.coerceIn(8, 36)
        val qualityMult = when (dataQuality.reliability) {
            ConfidenceLevel.VERY_HIGH -> 0.90
            ConfidenceLevel.HIGH -> 1.0
            ConfidenceLevel.MODERATE -> 1.35
            ConfidenceLevel.LOW -> 1.80
            ConfidenceLevel.VERY_LOW -> 2.15
        }

        val flaggedSetIds = dataQuality.flaggedSetIds
        val cleanWorking = setLogs.filter {
            it.isCompleted && it.type().countsForVolume && it.id !in flaggedSetIds && it.weightKg > 0.0
        }
        val volumeByMuscle = volumeReports.associateBy { it.muscle }

        val forecasts = cleanWorking.groupBy { it.exerciseId }.mapNotNull { (exId, exSets) ->
            val ex = exercisesById[exId] ?: return@mapNotNull null
            val bySession = exSets.groupBy { it.sessionId }
                .entries
                .map { (_, list) ->
                    val ts = list.maxOf { it.completedAtMillis }
                    val bestE1rm = list.maxOf { HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps) }
                    ts to bestE1rm
                }
                .sortedBy { it.first }

            if (bySession.size < 2) return@mapNotNull null

            val firstTs = bySession.first().first
            val xs = bySession.map { ((it.first - firstTs).coerceAtLeast(0L)).toDouble() / WEEK_MS.toDouble() }
            val ys = bySession.map { it.second }
            val xSpan = xs.last() - xs.first()

            // Guard against 2 sessions logged on the same day causing runaway slope
            val effectiveXs = if (xSpan < 0.25) {
                List(xs.size) { i -> i.toDouble() }
            } else xs

            val ols = fitOls(effectiveXs, ys)
            val baseline = ys.last()
            if (baseline <= 0.0) return@mapNotNull null

            // Cap unrealistic short-term slopes (e.g., max +3.0% / wk, min -1.0% / wk)
            val maxSlope = baseline * 0.030
            val minSlope = -baseline * 0.010
            val clampedSlope = ols.slope.coerceIn(minSlope, maxSlope)

            val volZone = volumeByMuscle[ex.primaryMuscleGroup()]?.zone
            val volumeFactor = when (volZone) {
                VolumeZone.OPTIMAL -> 1.05
                VolumeZone.HIGH -> 0.96
                VolumeZone.MAINTENANCE -> 0.85
                VolumeZone.OVERREACHING -> 0.72
                null -> 1.0
            }

            // Sample-count + R² + data-quality uncertainty calibration
            val n = bySession.size
            val thinSamplePenalty = sqrt(1.0 + 3.0 / n.toDouble())
            val baseRelStd = max(
                if (baseline > 0.0) ols.residualStdErr / baseline else 0.04,
                0.018
            )
            val combinedWeeklySigma = (baseRelStd * thinSamplePenalty * qualityMult).coerceIn(0.025, 0.14)

            val stepWeeks = if (safeHorizon <= 16) 4 else 6
            val checkpoints = buildList {
                add(0)
                var w = stepWeeks
                while (w < safeHorizon) {
                    add(w)
                    w += stepWeeks
                }
                if (last() != safeHorizon) add(safeHorizon)
            }

            // Compute cumulative damped gain up to each checkpoint
            val points = checkpoints.map { wk ->
                var cumulativeGain = 0.0
                for (t in 1..wk) {
                    // Hyperbolic diminishing returns as weeks progress
                    val damping = 1.0 / (1.0 + 0.08 * t)
                    cumulativeGain += clampedSlope * volumeFactor * damping
                }
                val median = (baseline + cumulativeGain).coerceAtLeast(baseline * 0.75)
                // Widening P15 / P85 uncertainty band (~1.04 * sigma * sqrt(wk))
                val spreadKg = median * combinedWeeklySigma * sqrt(wk.toDouble()) * 0.78
                val low = (median - spreadKg).coerceAtLeast(baseline * 0.70)
                val high = (median + spreadKg).coerceAtLeast(median)
                ForecastPoint(
                    weekOffset = wk,
                    label = if (wk == 0) "Now" else "+${wk}w",
                    p15 = low,
                    p50 = median,
                    p85 = high
                )
            }

            val exUncertainty = when {
                dataQuality.reliability.rank <= ConfidenceLevel.LOW.rank || n < 3 -> ConfidenceLevel.LOW
                n >= 5 && ols.rSquared >= 0.45 && dataQuality.reliability.rank >= ConfidenceLevel.HIGH.rank -> ConfidenceLevel.HIGH
                else -> ConfidenceLevel.MODERATE
            }

            ExerciseLongTermForecast(
                exerciseId = exId,
                exerciseName = ex.name,
                primaryMuscle = ex.primaryMuscleGroup(),
                baselineE1rmKg = baseline,
                slopeKgPerWeek = clampedSlope,
                rSquared = ols.rSquared,
                sampleSessions = n,
                uncertaintyLevel = exUncertainty,
                points = points,
                weeklyTonnageScale = volumeFactor
            )
        }.sortedByDescending { it.sampleSessions }

        // Aggregate weekly tonnage envelope
        val weeklyTonnage = (5 downTo 0).map { wAgo ->
            val start = nowMillis - (wAgo + 1) * WEEK_MS
            val end = nowMillis - wAgo * WEEK_MS
            cleanWorking.filter { it.completedAtMillis in start..end }.sumOf { it.weightKg * it.reps }
        }.filter { it > 0.0 }

        val baseWeeklyTonnage = weeklyTonnage.average().takeIf { !it.isNaN() && it > 0.0 }
            ?: cleanWorking.sumOf { it.weightKg * it.reps }.coerceAtLeast(0.0) / max(1, sessions.count { it.isCompleted })

        val avgPctSlope = if (forecasts.isEmpty()) 0.008 else {
            forecasts.map { f -> if (f.baselineE1rmKg > 0) f.slopeKgPerWeek / f.baselineE1rmKg else 0.0 }
                .average()
                .coerceIn(-0.005, 0.025)
        }

        val stepWeeks = if (safeHorizon <= 16) 4 else 6
        val checkpoints = buildList {
            add(0)
            var w = stepWeeks
            while (w < safeHorizon) {
                add(w)
                w += stepWeeks
            }
            if (last() != safeHorizon) add(safeHorizon)
        }
        val tonnageSigma = (0.045 * qualityMult).coerceIn(0.04, 0.14)
        val aggregateVolumePoints = if (baseWeeklyTonnage <= 0.0) emptyList() else {
            checkpoints.map { wk ->
                var cumPct = 0.0
                for (t in 1..wk) {
                    val damping = 1.0 / (1.0 + 0.09 * t)
                    cumPct += avgPctSlope * damping
                }
                val median = baseWeeklyTonnage * (1.0 + cumPct)
                val spread = median * tonnageSigma * sqrt(wk.toDouble()) * 0.72
                ForecastPoint(
                    weekOffset = wk,
                    label = if (wk == 0) "Now" else "+${wk}w",
                    p15 = (median - spread).coerceAtLeast(baseWeeklyTonnage * 0.70),
                    p50 = median,
                    p85 = median + spread
                )
            }
        }

        val overallUncertainty = when {
            forecasts.isEmpty() || dataQuality.reliability == ConfidenceLevel.VERY_LOW -> ConfidenceLevel.VERY_LOW
            dataQuality.reliability == ConfidenceLevel.LOW -> ConfidenceLevel.LOW
            forecasts.any { it.uncertaintyLevel.rank >= ConfidenceLevel.HIGH.rank } && dataQuality.reliability.rank >= ConfidenceLevel.HIGH.rank -> ConfidenceLevel.MODERATE
            else -> ConfidenceLevel.MODERATE
        }

        return LongTermProjectionReport(
            horizonWeeks = safeHorizon,
            exerciseForecasts = forecasts,
            aggregateVolumePoints = aggregateVolumePoints,
            overallUncertainty = overallUncertainty,
            dataQualityMultiplier = qualityMult,
            scientificDisclaimer = DISCLAIMER
        )
    }

    private data class OlsFit(val slope: Double, val intercept: Double, val rSquared: Double, val residualStdErr: Double)

    private fun fitOls(xs: List<Double>, ys: List<Double>): OlsFit {
        val n = xs.size
        if (n < 2) return OlsFit(0.0, ys.firstOrNull() ?: 0.0, 0.0, 0.0)
        val meanX = xs.average()
        val meanY = ys.average()
        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for (i in 0 until n) {
            val dx = xs[i] - meanX
            val dy = ys[i] - meanY
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }
        val slope = if (sxx > 1e-9) sxy / sxx else 0.0
        val intercept = meanY - slope * meanX
        var sse = 0.0
        for (i in 0 until n) {
            val pred = slope * xs[i] + intercept
            val err = ys[i] - pred
            sse += err * err
        }
        val rSquared = if (syy > 1e-9) (1.0 - sse / syy).coerceIn(0.0, 1.0) else 0.0
        val stdErr = if (n > 2) sqrt(sse / (n - 2)) else sqrt(sse)
        return OlsFit(slope, intercept, rSquared, stdErr)
    }
}
