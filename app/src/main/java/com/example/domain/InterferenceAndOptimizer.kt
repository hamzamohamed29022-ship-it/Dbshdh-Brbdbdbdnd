package com.example.domain

import com.example.data.local.ExerciseEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.TrainingDayEntity
import com.example.data.model.MechanicsType
import com.example.data.model.MovementPattern
import com.example.data.model.MuscleGroup
import com.example.data.model.WEEKDAY_LABELS
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

enum class InterferenceScope(val label: String) {
    CROSS_DAY("Cross-Day"),
    INTRA_SESSION("Intra-Session")
}

data class CrossDayInterferenceItem(
    val sourceDayDow: Int,
    val targetDayDow: Int,
    val sourceDayName: String,
    val targetDayName: String,
    val dayGap: Int, // 1 = consecutive, 2 = one rest day between
    val muscle: MuscleGroup,
    val residualFatigueScore: Double, // 0..100 modeled carryover
    val estimatedPerfPenaltyPct: Double, // 0..22% modeled output reduction
    val severity: OverlapSeverity
) {
    val pairLabel: String
        get() = "${WEEKDAY_LABELS.getOrElse(sourceDayDow) { "?" }} → ${WEEKDAY_LABELS.getOrElse(targetDayDow) { "?" }}"
}

data class IntraExerciseInterference(
    val earlierExerciseName: String,
    val laterExerciseName: String,
    val earlierPlannedId: Long,
    val laterPlannedId: Long,
    val interferenceScore: Double,
    val estimatedPerfPenaltyPct: Double,
    val reason: String
)

data class SessionInterferenceReport(
    val trainingDayId: Long,
    val dayName: String,
    val totalScore: Double,
    val estimatedAvgPenaltyPct: Double,
    val estimatedPeakPenaltyPct: Double,
    val pairwiseIssues: List<IntraExerciseInterference>,
    val perExercisePenaltyPct: Map<Long, Double>
)

data class WeeklyInterferenceSummary(
    val crossDayItems: List<CrossDayInterferenceItem>,
    val sessionReports: Map<Long, SessionInterferenceReport>,
    val totalCrossDayScore: Double,
    val totalIntraSessionScore: Double,
    val avgEstimatedPerfPenaltyPct: Double,
    val highRiskCount: Int
)

data class OptimizedExerciseSlot(
    val planned: PlannedExerciseEntity,
    val exerciseName: String,
    val originalIndex: Int,
    val optimizedIndex: Int,
    val originalRestSeconds: Int,
    val recommendedRestSeconds: Int,
    val penaltyBeforePct: Double,
    val penaltyAfterPct: Double,
    val rationale: String
)

data class SessionOptimizationResult(
    val trainingDayId: Long,
    val dayName: String,
    val originalOrder: List<PlannedExerciseEntity>,
    val optimizedOrder: List<PlannedExerciseEntity>,
    val slots: List<OptimizedExerciseSlot>,
    val beforeInterferenceScore: Double,
    val afterInterferenceScore: Double,
    val beforeAvgPenaltyPct: Double,
    val afterAvgPenaltyPct: Double,
    val scoreReductionPct: Double,
    val estimatedPerfGainPct: Double,
    val volumeAlerts: List<String>,
    val hasChanges: Boolean
)

/**
 * Deterministic computational engine for modeling cross-day residual fatigue
 * interference and intra-session exercise ordering interference.
 * All performance penalties are modeled estimates, not direct lab measurements.
 */
object InterferenceEngine {

    fun analyzeWeekly(
        trainingDays: List<TrainingDayEntity>,
        plannedByDayId: Map<Long, List<PlannedExerciseEntity>>,
        exercisesById: Map<Long, ExerciseEntity>
    ): WeeklyInterferenceSummary {
        val dayByDow = trainingDays.associateBy { it.dayOfWeek }
        val crossDayItems = mutableListOf<CrossDayInterferenceItem>()

        // 1. Cross-day residual fatigue propagation across 1-day and 2-day gaps (circular week)
        for (sourceDow in 0..6) {
            val sourceDay = dayByDow[sourceDow] ?: continue
            if (sourceDay.isRestDay) continue
            val sourcePlanned = plannedByDayId[sourceDay.id].orEmpty()
            if (sourcePlanned.isEmpty()) continue

            val sourceMuscleDose = computeDayFatigueDose(sourcePlanned, exercisesById)
            for (gap in 1..2) {
                val targetDow = (sourceDow + gap) % 7
                val targetDay = dayByDow[targetDow] ?: continue
                if (targetDay.isRestDay) continue
                val targetPlanned = plannedByDayId[targetDay.id].orEmpty()
                if (targetPlanned.isEmpty()) continue

                val targetDirectOrHigh = computeDayPrimaryDemand(targetPlanned, exercisesById)
                val hoursBetween = gap * 24.0

                targetDirectOrHigh.forEach { (muscle, targetDemand) ->
                    val dose = sourceMuscleDose[muscle] ?: return@forEach
                    if (dose <= 0.0 || targetDemand < 1.5) return@forEach

                    val halfLifeHours = muscle.baseRecoveryHours * 0.5
                    val lambda = ln(2.0) / halfLifeHours
                    val residual = (dose * exp(-lambda * hoursBetween)).coerceIn(0.0, 100.0)

                    // Only report meaningful carryover
                    val threshold = if (gap == 1) 10.0 else 18.0
                    if (residual >= threshold) {
                        val penalty = (residual * 0.22 * (targetDemand / 6.0).coerceIn(0.6, 1.35))
                            .coerceIn(0.0, 22.0)
                        val severity = when {
                            residual >= 34.0 || penalty >= 7.5 -> OverlapSeverity.HIGH
                            residual >= 20.0 || penalty >= 4.0 -> OverlapSeverity.MODERATE
                            else -> OverlapSeverity.LOW
                        }
                        crossDayItems += CrossDayInterferenceItem(
                            sourceDayDow = sourceDow,
                            targetDayDow = targetDow,
                            sourceDayName = sourceDay.name,
                            targetDayName = targetDay.name,
                            dayGap = gap,
                            muscle = muscle,
                            residualFatigueScore = residual,
                            estimatedPerfPenaltyPct = penalty,
                            severity = severity
                        )
                    }
                }
            }
        }

        // 2. Intra-session exercise-to-exercise interference for every training day
        val sessionReports = trainingDays
            .filter { !it.isRestDay }
            .associate { day ->
                day.id to analyzeSession(day, plannedByDayId[day.id].orEmpty(), exercisesById)
            }

        val totalCross = crossDayItems.sumOf { it.residualFatigueScore }
        val totalIntra = sessionReports.values.sumOf { it.totalScore }

        val allPenalties = buildList {
            crossDayItems.forEach { add(it.estimatedPerfPenaltyPct) }
            sessionReports.values.forEach { if (it.estimatedAvgPenaltyPct > 0.0) add(it.estimatedAvgPenaltyPct) }
        }
        val avgPenalty = if (allPenalties.isEmpty()) 0.0 else allPenalties.average()
        val highCount = crossDayItems.count { it.severity == OverlapSeverity.HIGH } +
            sessionReports.values.sumOf { r -> r.pairwiseIssues.count { it.estimatedPerfPenaltyPct >= 6.0 } }

        return WeeklyInterferenceSummary(
            crossDayItems = crossDayItems.sortedByDescending { it.residualFatigueScore },
            sessionReports = sessionReports,
            totalCrossDayScore = totalCross,
            totalIntraSessionScore = totalIntra,
            avgEstimatedPerfPenaltyPct = avgPenalty,
            highRiskCount = highCount
        )
    }

    fun analyzeSession(
        day: TrainingDayEntity,
        plannedList: List<PlannedExerciseEntity>,
        exercisesById: Map<Long, ExerciseEntity>
    ): SessionInterferenceReport {
        val ordered = plannedList.sortedBy { it.sortOrder }
        if (ordered.size <= 1) {
            return SessionInterferenceReport(
                trainingDayId = day.id,
                dayName = day.name,
                totalScore = 0.0,
                estimatedAvgPenaltyPct = 0.0,
                estimatedPeakPenaltyPct = 0.0,
                pairwiseIssues = emptyList(),
                perExercisePenaltyPct = ordered.associate { it.id to 0.0 }
            )
        }

        val pairIssues = mutableListOf<IntraExerciseInterference>()
        val perExPenalty = ordered.associate { it.id to 0.0 }.toMutableMap()
        var totalScore = 0.0

        for (i in ordered.indices) {
            val later = ordered[i]
            val laterEx = exercisesById[later.exerciseId] ?: continue
            var accumulatedPenalty = 0.0

            for (j in 0 until i) {
                val earlier = ordered[j]
                val earlierEx = exercisesById[earlier.exerciseId] ?: continue
                val distance = i - j
                val proximityFactor = 1.0 / (1.0 + (distance - 1) * 0.28)
                val restRelief = (earlier.restSeconds / 120.0).coerceIn(0.65, 1.45)

                val (score, reason) = computePairInterference(earlier, earlierEx, later, laterEx)
                val adjustedScore = (score * proximityFactor) / restRelief
                if (adjustedScore >= 2.2) {
                    val penalty = (adjustedScore * 0.55).coerceIn(0.0, 14.0)
                    accumulatedPenalty += penalty
                    totalScore += adjustedScore
                    pairIssues += IntraExerciseInterference(
                        earlierExerciseName = earlierEx.name,
                        laterExerciseName = laterEx.name,
                        earlierPlannedId = earlier.id,
                        laterPlannedId = later.id,
                        interferenceScore = adjustedScore,
                        estimatedPerfPenaltyPct = penalty,
                        reason = reason
                    )
                }
            }
            perExPenalty[later.id] = accumulatedPenalty.coerceAtMost(24.0)
        }

        val values = perExPenalty.values.toList()
        return SessionInterferenceReport(
            trainingDayId = day.id,
            dayName = day.name,
            totalScore = totalScore,
            estimatedAvgPenaltyPct = if (values.isEmpty()) 0.0 else values.average(),
            estimatedPeakPenaltyPct = values.maxOrNull() ?: 0.0,
            pairwiseIssues = pairIssues.sortedByDescending { it.interferenceScore },
            perExercisePenaltyPct = perExPenalty
        )
    }

    private fun computePairInterference(
        earlier: PlannedExerciseEntity,
        earlierEx: ExerciseEntity,
        later: PlannedExerciseEntity,
        laterEx: ExerciseEntity
    ): Pair<Double, String> {
        var score = 0.0
        val reasons = mutableListOf<String>()

        val earlierPrimary = earlierEx.primaryMuscleGroup()
        val laterPrimary = laterEx.primaryMuscleGroup()
        val earlierSec = earlierEx.secondaryMuscles()
        val laterSec = laterEx.secondaryMuscles()
        val setScale = (earlier.targetSets / 3.0).coerceIn(0.6, 1.6)

        // 1. Isolation pre-fatiguing a later compound's primary or key synergist (worst case!)
        if (earlierEx.mechanics() == MechanicsType.ISOLATION && laterEx.mechanics() == MechanicsType.COMPOUND) {
            if (earlierPrimary == laterPrimary) {
                score += 11.0 * setScale
                reasons += "${earlierPrimary.shortName} pre-fatigued before compound"
            }
            val secWeight = laterSec[earlierPrimary] ?: 0.0
            if (secWeight >= 0.25) {
                score += 9.5 * secWeight * 2.0 * setScale
                reasons += "${earlierPrimary.shortName} synergist pre-fatigued before ${laterEx.name}"
            }
        }

        // 2. Heavy compound stacking with shared prime mover or synergist
        if (earlierEx.mechanics() == MechanicsType.COMPOUND && laterEx.mechanics() == MechanicsType.COMPOUND) {
            if (earlierPrimary == laterPrimary) {
                score += 4.5 * setScale
                reasons += "Back-to-back ${earlierPrimary.shortName} compounds"
            }
            val sharedSec = earlierSec.keys.intersect(laterSec.keys)
            if (sharedSec.isNotEmpty()) {
                score += 2.2 * sharedSec.size * setScale
                reasons += "Shared ${sharedSec.first().shortName} fatigue"
            }
        }

        // 3. Grip/forearm spillover onto later pulling compounds
        if (laterEx.benefitsFromStraps() && laterEx.mechanics() == MechanicsType.COMPOUND) {
            if (earlierPrimary == MuscleGroup.FOREARMS || earlierPrimary == MuscleGroup.BICEPS) {
                score += 8.0 * setScale
                reasons += "Forearm/arm fatigue before heavy pull"
            } else if (earlierEx.benefitsFromStraps()) {
                score += 2.8 * setScale
                reasons += "Cumulative grip fatigue carryover"
            }
        }

        // 4. Core / axial exhaustion placed before high-axial compounds
        if (earlierPrimary == MuscleGroup.ABS && laterEx.axialFatigueFactor >= 1.0) {
            score += 7.5 * setScale
            reasons += "Abs fatigued before stabilizing compound"
        }

        // 5. High axial compound placed late after exhausting axial work
        if (earlierEx.axialFatigueFactor >= 1.0 && laterEx.axialFatigueFactor >= 1.0) {
            score += 2.5 * earlierEx.axialFatigueFactor * laterEx.axialFatigueFactor
            if (reasons.isEmpty()) reasons += "Systemic/axial fatigue carryover"
        }

        // 6. Reverse priority: small/short isolation before bigger multi-joint movement
        if (earlierEx.primaryMuscleGroup() in setOf(MuscleGroup.ABS, MuscleGroup.FOREARMS, MuscleGroup.REAR_DELTS) &&
            laterEx.mechanics() == MechanicsType.COMPOUND
        ) {
            score += 3.5
            if (reasons.isEmpty()) reasons += "Accessory placed ahead of compound"
        }

        return score to (reasons.firstOrNull() ?: "Overlapping fatigue")
    }

    private fun computeDayFatigueDose(
        planned: List<PlannedExerciseEntity>,
        exercisesById: Map<Long, ExerciseEntity>
    ): Map<MuscleGroup, Double> {
        val dose = mutableMapOf<MuscleGroup, Double>()
        planned.forEach { p ->
            val ex = exercisesById[p.exerciseId] ?: return@forEach
            val effortWeight = when {
                p.targetRir <= 0 -> 1.45
                p.targetRir == 1 -> 1.2
                p.targetRir == 2 -> 1.0
                else -> 0.8
            }
            val axialWeight = 0.75 + ex.axialFatigueFactor * 0.25
            val base = p.targetSets * 12.5 * effortWeight * axialWeight
            val pm = ex.primaryMuscleGroup()
            dose[pm] = (dose[pm] ?: 0.0) + base
            ex.secondaryMuscles().forEach { (m, mult) ->
                dose[m] = (dose[m] ?: 0.0) + base * mult
            }
        }
        return dose
    }

    private fun computeDayPrimaryDemand(
        planned: List<PlannedExerciseEntity>,
        exercisesById: Map<Long, ExerciseEntity>
    ): Map<MuscleGroup, Double> {
        val demand = mutableMapOf<MuscleGroup, Double>()
        planned.forEach { p ->
            val ex = exercisesById[p.exerciseId] ?: return@forEach
            val pm = ex.primaryMuscleGroup()
            demand[pm] = (demand[pm] ?: 0.0) + p.targetSets.toDouble()
            ex.secondaryMuscles().forEach { (m, mult) ->
                if (mult >= 0.4) {
                    demand[m] = (demand[m] ?: 0.0) + p.targetSets * mult
                }
            }
        }
        return demand
    }
}

/**
 * Deterministic intra-session optimizer.
 * Reorders exercises using priority + pairwise 2-opt interference minimization,
 * recommends evidence-based rest durations, and flags excessive single-session sets.
 * Never mutates the database automatically — returns an explicit Before/After plan.
 */
object SessionOptimizerEngine {

    fun optimizeDay(
        day: TrainingDayEntity,
        plannedList: List<PlannedExerciseEntity>,
        exercisesById: Map<Long, ExerciseEntity>
    ): SessionOptimizationResult {
        val original = plannedList.sortedBy { it.sortOrder }
        val beforeReport = InterferenceEngine.analyzeSession(day, original, exercisesById)

        if (original.size <= 1) {
            return SessionOptimizationResult(
                trainingDayId = day.id,
                dayName = day.name,
                originalOrder = original,
                optimizedOrder = original,
                slots = original.mapIndexed { idx, p ->
                    val ex = exercisesById[p.exerciseId]
                    OptimizedExerciseSlot(
                        planned = p,
                        exerciseName = ex?.name ?: "Exercise",
                        originalIndex = idx,
                        optimizedIndex = idx,
                        originalRestSeconds = p.restSeconds,
                        recommendedRestSeconds = p.restSeconds,
                        penaltyBeforePct = 0.0,
                        penaltyAfterPct = 0.0,
                        rationale = "Single exercise session"
                    )
                },
                beforeInterferenceScore = 0.0,
                afterInterferenceScore = 0.0,
                beforeAvgPenaltyPct = 0.0,
                afterAvgPenaltyPct = 0.0,
                scoreReductionPct = 0.0,
                estimatedPerfGainPct = 0.0,
                volumeAlerts = emptyList(),
                hasChanges = false
            )
        }

        val originalIndexById = original.mapIndexed { idx, p -> p.id to idx }.toMap()

        // Step 1: Initial deterministic priority sort (compounds/high-axial early, abs/arms/rear-delts late)
        var candidate = original.sortedByDescending { priorityScore(exercisesById[it.exerciseId]) }
            .toMutableList()

        // Step 2: Deterministic pairwise swap search minimizing interference + mild priority inversion cost
        fun objectiveCost(order: List<PlannedExerciseEntity>): Double {
            val numbered = order.mapIndexed { idx, p -> p.copy(sortOrder = idx) }
            val report = InterferenceEngine.analyzeSession(day, numbered, exercisesById)
            var priorityPenalty = 0.0
            for (i in numbered.indices) {
                for (j in i + 1 until numbered.size) {
                    val pEarlier = priorityScore(exercisesById[numbered[i].exerciseId])
                    val pLater = priorityScore(exercisesById[numbered[j].exerciseId])
                    if (pLater > pEarlier + 6.0) {
                        priorityPenalty += (pLater - pEarlier) * 0.22
                    }
                }
            }
            return report.totalScore + priorityPenalty
        }

        var bestCost = objectiveCost(candidate)
        var improved = true
        var pass = 0
        while (improved && pass < 10) {
            improved = false
            pass++
            for (i in 0 until candidate.size - 1) {
                for (j in i + 1 until candidate.size) {
                    val trial = candidate.toMutableList()
                    val tmp = trial[i]
                    trial[i] = trial[j]
                    trial[j] = tmp
                    val trialCost = objectiveCost(trial)
                    if (trialCost < bestCost - 0.15) {
                        candidate = trial
                        bestCost = trialCost
                        improved = true
                    }
                }
            }
        }

        // Step 3: Recommend calibrated rest intervals (keep existing if already adequate)
        val optimizedWithRest = candidate.mapIndexed { idx, p ->
            val ex = exercisesById[p.exerciseId]
            val recommendedRest = recommendRestSeconds(p, ex, idx, candidate, exercisesById)
            p.copy(sortOrder = idx, restSeconds = recommendedRest)
        }

        val afterReport = InterferenceEngine.analyzeSession(day, optimizedWithRest, exercisesById)

        // Keep original order if optimization yields zero meaningful gain AND rest didn't change
        val orderChanged = optimizedWithRest.map { it.id } != original.map { it.id }
        val restChanged = optimizedWithRest.zip(
            original.associateBy { it.id }.let { map -> optimizedWithRest.map { map[it.id]?.restSeconds ?: it.restSeconds } }
        ).any { (newP, oldRest) -> newP.restSeconds != oldRest }

        val shouldKeepOriginal = afterReport.totalScore > beforeReport.totalScore + 0.05
        val finalOrder = if (shouldKeepOriginal) {
            original.mapIndexed { idx, p ->
                val ex = exercisesById[p.exerciseId]
                val recRest = recommendRestSeconds(p, ex, idx, original, exercisesById)
                p.copy(sortOrder = idx, restSeconds = recRest)
            }
        } else optimizedWithRest

        val finalReport = if (shouldKeepOriginal) {
            InterferenceEngine.analyzeSession(day, finalOrder, exercisesById)
        } else afterReport

        val originalById = original.associateBy { it.id }
        val slots = finalOrder.mapIndexed { newIdx, p ->
            val orig = originalById[p.id] ?: p
            val origIdx = originalIndexById[p.id] ?: newIdx
            val ex = exercisesById[p.exerciseId]
            val reason = buildSlotRationale(ex, origIdx, newIdx, orig.restSeconds, p.restSeconds)
            OptimizedExerciseSlot(
                planned = p,
                exerciseName = ex?.name ?: "Exercise",
                originalIndex = origIdx,
                optimizedIndex = newIdx,
                originalRestSeconds = orig.restSeconds,
                recommendedRestSeconds = p.restSeconds,
                penaltyBeforePct = beforeReport.perExercisePenaltyPct[p.id] ?: 0.0,
                penaltyAfterPct = finalReport.perExercisePenaltyPct[p.id] ?: 0.0,
                rationale = reason
            )
        }

        // Step 4: Single-session volume / junk-volume alerts
        val volumeAlerts = mutableListOf<String>()
        val setsByMuscle = mutableMapOf<MuscleGroup, Int>()
        finalOrder.forEach { p ->
            val ex = exercisesById[p.exerciseId] ?: return@forEach
            val mg = ex.primaryMuscleGroup()
            setsByMuscle[mg] = (setsByMuscle[mg] ?: 0) + p.targetSets
        }
        setsByMuscle.forEach { (mg, sets) ->
            if (sets > 10) {
                volumeAlerts += "${mg.displayName}: $sets direct sets in one session (>10 may cause diminishing returns / junk volume)."
            }
        }

        val scoreRedPct = if (beforeReport.totalScore > 0.1) {
            (((beforeReport.totalScore - finalReport.totalScore) / beforeReport.totalScore) * 100.0).coerceIn(-100.0, 100.0)
        } else 0.0
        val perfGainPct = (beforeReport.estimatedAvgPenaltyPct - finalReport.estimatedAvgPenaltyPct).coerceAtLeast(0.0)
        val hasChanges = finalOrder.map { it.id } != original.map { it.id } ||
            finalOrder.any { p -> p.restSeconds != (originalById[p.id]?.restSeconds ?: p.restSeconds) }

        return SessionOptimizationResult(
            trainingDayId = day.id,
            dayName = day.name,
            originalOrder = original,
            optimizedOrder = finalOrder,
            slots = slots,
            beforeInterferenceScore = beforeReport.totalScore,
            afterInterferenceScore = finalReport.totalScore,
            beforeAvgPenaltyPct = beforeReport.estimatedAvgPenaltyPct,
            afterAvgPenaltyPct = finalReport.estimatedAvgPenaltyPct,
            scoreReductionPct = scoreRedPct,
            estimatedPerfGainPct = perfGainPct,
            volumeAlerts = volumeAlerts,
            hasChanges = hasChanges
        )
    }

    private fun priorityScore(ex: ExerciseEntity?): Double {
        if (ex == null) return 50.0
        var score = 0.0
        score += if (ex.mechanics() == MechanicsType.COMPOUND) 60.0 else 25.0
        score += ex.axialFatigueFactor * 18.0
        score += when (ex.primaryMuscleGroup()) {
            MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES -> 14.0
            MuscleGroup.CHEST, MuscleGroup.LATS, MuscleGroup.UPPER_BACK -> 12.0
            MuscleGroup.FRONT_DELTS -> 8.0
            MuscleGroup.LATERAL_DELTS, MuscleGroup.TRAPS -> 5.0
            MuscleGroup.REAR_DELTS -> 2.0
            MuscleGroup.BICEPS, MuscleGroup.TRICEPS -> 1.0
            MuscleGroup.ERECTORS -> -4.0
            MuscleGroup.ABS, MuscleGroup.CALVES, MuscleGroup.FOREARMS -> -6.0
        }
        if (ex.pattern() == MovementPattern.CORE_FLEXION) score -= 12.0
        return score
    }

    private fun recommendRestSeconds(
        planned: PlannedExerciseEntity,
        ex: ExerciseEntity?,
        index: Int,
        fullOrder: List<PlannedExerciseEntity>,
        exercisesById: Map<Long, ExerciseEntity>
    ): Int {
        if (ex == null) return planned.restSeconds
        val isCompound = ex.mechanics() == MechanicsType.COMPOUND
        val minIdeal = when {
            isCompound && ex.axialFatigueFactor >= 1.0 -> 180
            isCompound -> 150
            ex.primaryMuscleGroup() == MuscleGroup.ABS || ex.primaryMuscleGroup() == MuscleGroup.CALVES -> 60
            else -> 90
        }
        val prevSharesMuscle = if (index > 0) {
            val prevEx = exercisesById[fullOrder[index - 1].exerciseId]
            prevEx != null && (
                prevEx.primaryMuscleGroup() == ex.primaryMuscleGroup() ||
                    prevEx.secondaryMuscles().containsKey(ex.primaryMuscleGroup())
                )
        } else false

        val adjusted = if (prevSharesMuscle && isCompound) {
            maxOf(minIdeal, planned.restSeconds + 30).coerceAtMost(210)
        } else {
            maxOf(planned.restSeconds, minIdeal)
        }
        // Round to clean 30s steps for gym usability
        return ((adjusted / 30.0).roundToInt() * 30).coerceIn(60, 240)
    }

    private fun buildSlotRationale(
        ex: ExerciseEntity?,
        oldIdx: Int,
        newIdx: Int,
        oldRest: Int,
        newRest: Int
    ): String {
        val parts = mutableListOf<String>()
        when {
            newIdx < oldIdx -> parts += "Moved up (#${oldIdx + 1}→#${newIdx + 1}) for fresher output"
            newIdx > oldIdx -> parts += "Moved later (#${oldIdx + 1}→#${newIdx + 1}) to avoid pre-fatigue"
            else -> parts += "Position optimal (#${newIdx + 1})"
        }
        if (newRest != oldRest) {
            parts += "Rest ${oldRest}s→${newRest}s"
        }
        if (ex?.mechanics() == MechanicsType.COMPOUND && newIdx == 0) {
            parts += "Priority compound"
        }
        return parts.joinToString(" · ")
    }
}
