package com.example.domain

import com.example.data.local.CoachDecisionEntity
import com.example.data.local.ExerciseEntity
import com.example.data.local.MesocycleEntity
import com.example.data.local.MuscleTargetEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.SetLogEntity
import com.example.data.local.TrainingDayEntity
import com.example.data.local.WorkoutSessionEntity
import com.example.data.model.ConfidenceLevel
import com.example.data.model.DecisionStatus
import com.example.data.model.DecisionType
import com.example.data.model.MuscleGroup
import com.example.data.model.WEEKDAY_LABELS
import kotlin.math.roundToInt

data class SubstitutionRecommendation(
    val candidate: ExerciseEntity,
    val matchScore: Int,
    val reason: String
)

data class SimulationResult(
    val volumeReports: List<MuscleVolumeReport>,
    val overlapConflicts: List<OverlapConflict>,
    val totalWeeklySets: Int,
    val avgAxialFatigue: Double,
    val estimatedWeeklyDurationMinutes: Int,
    val optimalMusclesCount: Int,
    val overMrvMusclesCount: Int,
    val vTaperFocusPercent: Int
)

data class TrainingReportSummary(
    val completedSessions: Int,
    val totalWorkingSets: Int,
    val totalTonnageKg: Double,
    val avgRir: Double,
    val avgExecutionQuality: Double,
    val currentStreakWeeks: Int,
    val topProgressedExercises: List<Pair<String, Double>>, // name -> e1RM % delta
    val plateauedExercises: List<String>,
    val weeklyTonnageHistory: List<Pair<String, Double>>
)

object ProgressionEngine {

    /**
     * Generates deterministic, explainable coaching decisions after a workout or on demand.
     * Rules:
     * 1. Deload phase -> suggest 15% weight reduction and -1 set if above maintenance.
     * 2. Double progression: if all working sets hit top of rep range with RIR >= target-1
     *    and execution quality >= 3.5 -> recommend load increase.
     * 3. Rep progression: if average reps are inside range and execution quality >= 3.5
     *    with RIR <= target -> recommend +1 rep target.
     * 4. Plateau detection: 3+ distinct recent sessions with flat/declining best e1RM
     *    -> recommend evidence-based equipment-aware exercise swap.
     */
    fun generateDecisionsForProgram(
        mesocycle: MesocycleEntity?,
        plannedExercises: List<PlannedExerciseEntity>,
        exercisesById: Map<Long, ExerciseEntity>,
        allSetLogs: List<SetLogEntity>,
        availableEquipment: Set<String>,
        volumeReports: List<MuscleVolumeReport>,
        recovery: RecoverySnapshot,
        dataQuality: DataQualityReport? = null
    ): List<CoachDecisionEntity> {
        val decisions = mutableListOf<CoachDecisionEntity>()
        val completedSets = allSetLogs.filter { it.isCompleted && it.type().countsForVolume }
        val flaggedSetIds = dataQuality?.flaggedSetIds.orEmpty()
        val incompleteSessionIds = dataQuality?.incompleteSessionIds.orEmpty()
        val isDeload = mesocycle != null && mesocycle.currentWeek == mesocycle.deloadWeek

        plannedExercises.forEach { planned ->
            val ex = exercisesById[planned.exerciseId] ?: return@forEach
            val exAllSets = completedSets.filter { it.exerciseId == ex.id }
            if (exAllSets.isEmpty()) return@forEach

            // Check the raw latest session first so we can guard against anomalous or incomplete logs
            val rawLatestSessionEntry = exAllSets.groupBy { it.sessionId }
                .entries
                .maxByOrNull { (_, list) -> list.maxOf { it.completedAtMillis } }
                ?: return@forEach
            val rawLatestSessionId = rawLatestSessionEntry.key
            val rawLatestHadFlags = rawLatestSessionEntry.value.any { it.id in flaggedSetIds }
            val latestSessionIncomplete = rawLatestSessionId in incompleteSessionIds

            // Exclude flagged/illogical/outlier sets from e1RM and progression math
            val cleanExSets = exAllSets.filter { it.id !in flaggedSetIds }
            if (cleanExSets.isEmpty()) {
                decisions.add(
                    CoachDecisionEntity(
                        decisionType = DecisionType.VOLUME_ALERT.name,
                        status = DecisionStatus.PENDING.name,
                        title = "Review flagged log: ${ex.name}",
                        summary = "Strong recommendation paused · check weight/reps",
                        rationale = "Data Quality Engine flagged the logged sets for ${ex.name} as illogical or extreme outliers. Progression and swap decisions are paused until clean sets are logged.",
                        confidence = ConfidenceLevel.LOW.name,
                        targetPlannedExerciseId = planned.id,
                        targetExerciseId = ex.id,
                        targetMuscleGroup = ex.primaryMuscle
                    )
                )
                return@forEach
            }

            val bySession = cleanExSets.groupBy { it.sessionId }
                .entries
                .sortedByDescending { (_, list) -> list.maxOf { it.completedAtMillis } }
            val latestSessionSets = bySession.first().value
            val latestSessionId = latestSessionSets.first().sessionId
            val allLatestSetsFlagged = rawLatestSessionEntry.value.all { it.id in flaggedSetIds }

            val exReliability = dataQuality?.let {
                DataQualityEngine.reliabilityForExercise(ex.id, exAllSets, it)
            } ?: ConfidenceLevel.HIGH

            fun capConfidence(base: ConfidenceLevel): ConfidenceLevel {
                if (rawLatestHadFlags || latestSessionIncomplete || exReliability == ConfidenceLevel.LOW) {
                    return ConfidenceLevel.LOW
                }
                return when {
                    exReliability == ConfidenceLevel.MODERATE && base == ConfidenceLevel.HIGH -> ConfidenceLevel.MODERATE
                    else -> base
                }
            }

            val avgQuality = latestSessionSets.map { it.executionQuality }.average()
            val avgRir = latestSessionSets.map { it.rir }.average()
            val minReps = latestSessionSets.minOf { it.effectiveMinReps() }
            val avgReps = latestSessionSets.map { it.effectiveMinReps() }.average()
            val currentBestE1rm = latestSessionSets.maxOf { HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps) }
            val muscleReadiness = recovery.muscleStates.find { it.muscle == ex.primaryMuscleGroup() }?.readinessPercent ?: 100
            val muscleVol = volumeReports.find { it.muscle == ex.primaryMuscleGroup() }
            val stepKg = ex.effectiveStepKg()

            // Unilateral L/R check: if Left or Right lagged behind or had significant strength/rep gap, block load jumps
            val hasUnilateralAsymmetry = latestSessionSets.any { it.hasUnilateralData() && it.hasSignificantAsymmetry() }
            val maxRepGap = latestSessionSets.maxOfOrNull { it.asymmetryRepDelta() } ?: 0

            // Grip fatigue / Lifting Straps check for pulling movements
            val allSetsInLatestSession = cleanExSets.filter { it.sessionId == latestSessionId }
            val sessionGrip = GripFatigueEngine.estimateSessionGripFatigue(
                completedSets.filter { it.sessionId == latestSessionId && it.id !in flaggedSetIds },
                exercisesById
            )
            val gripWasLimiter = ex.benefitsFromStraps() && (
                latestSessionSets.any { it.gripLimited } ||
                    (latestSessionSets.none { it.usedStraps } && sessionGrip.fatiguePercent >= 70)
                )

            // Guard: if the most recent session was completely flagged or incomplete, do not make strong load/swap decisions
            if (allLatestSetsFlagged || latestSessionIncomplete) {
                val reason = if (allLatestSetsFlagged) {
                    "all sets in the latest session were flagged as illogical or statistical outliers"
                } else {
                    "the latest session was incomplete (< 50% of planned sets or unclosed)"
                }
                decisions.add(
                    CoachDecisionEntity(
                        decisionType = DecisionType.VOLUME_ALERT.name,
                        status = DecisionStatus.PENDING.name,
                        title = "Low reliability: ${ex.name}",
                        summary = "Hold ${formatNum(planned.targetWeightKg)} kg · verify latest log",
                        rationale = "Progression Engine paused load increases and swaps because $reason. Complete a clean session before acting on recommendations.",
                        confidence = ConfidenceLevel.LOW.name,
                        targetPlannedExerciseId = planned.id,
                        targetExerciseId = ex.id,
                        targetMuscleGroup = ex.primaryMuscle
                    )
                )
                return@forEach
            }

            if (isDeload) {
                val deloadWeight = HypertrophyMath.roundToIncrement(planned.targetWeightKg * 0.85, stepKg)
                val deloadSets = (planned.targetSets - 1).coerceAtLeast(2)
                decisions.add(
                    CoachDecisionEntity(
                        decisionType = DecisionType.DELOAD_ADJUSTMENT.name,
                        status = DecisionStatus.PENDING.name,
                        title = "Deload: ${ex.name}",
                        summary = "Drop to ${formatNum(deloadWeight)} kg × $deloadSets sets (4 RIR)",
                        rationale = "Active mesocycle is in Deload Week ${mesocycle?.currentWeek}. Reducing load by ~15% (calibrated to ${formatNum(stepKg)} kg step) and cutting 1 set dissipates accumulated systemic fatigue.",
                        confidence = capConfidence(ConfidenceLevel.HIGH).name,
                        targetPlannedExerciseId = planned.id,
                        targetExerciseId = ex.id,
                        targetMuscleGroup = ex.primaryMuscle,
                        proposedWeightKg = deloadWeight,
                        proposedSets = deloadSets
                    )
                )
                return@forEach
            }

            // Plateau detection: >= 3 clean sessions, best e1RM gain <= 0.8% over latest vs oldest of last 3
            // GUARD: If grip was the limiting factor on a bare-hand pulling lift OR data quality is flagged, DO NOT swap!
            if (bySession.size >= 3 && !rawLatestHadFlags) {
                val lastThree = bySession.take(3)
                val e1rms = lastThree.map { (_, sets) ->
                    sets.maxOf { HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps) }
                }
                val newest = e1rms[0]
                val oldest = e1rms[2]
                val pctChange = if (oldest > 0) ((newest - oldest) / oldest) * 100.0 else 0.0
                if (pctChange <= 0.8 && avgRir <= 1.2) {
                    if (gripWasLimiter) {
                        decisions.add(
                            CoachDecisionEntity(
                                decisionType = DecisionType.VOLUME_ALERT.name,
                                status = DecisionStatus.PENDING.name,
                                title = "Grip limited: ${ex.name}",
                                summary = "Keep exercise & use Lifting Straps next session",
                                rationale = "Recent e1RM stalled (${String.format("%.1f", pctChange)}%), but grip/forearm fatigue (${sessionGrip.fatiguePercent}%${if (latestSessionSets.any { it.gripLimited }) ", marked Grip Limited" else ""}) confounded the pulling sets without straps. Do not swap back exercise yet — add Lifting Straps to verify true back strength.",
                                confidence = capConfidence(ConfidenceLevel.HIGH).name,
                                targetPlannedExerciseId = planned.id,
                                targetExerciseId = ex.id,
                                targetMuscleGroup = ex.primaryMuscle
                            )
                        )
                        return@forEach
                    }
                    val swap = findBestSubstitutions(ex, exercisesById.values.toList(), availableEquipment, ex.id).firstOrNull()
                    if (swap != null) {
                        val baseConf = if (swap.matchScore >= 80) ConfidenceLevel.HIGH else ConfidenceLevel.MODERATE
                        decisions.add(
                            CoachDecisionEntity(
                                decisionType = DecisionType.EXERCISE_SWAP.name,
                                status = DecisionStatus.PENDING.name,
                                title = "Plateau detected: ${ex.name}",
                                summary = "Swap to ${swap.candidate.name} (${swap.matchScore}% match)",
                                rationale = "Over the last 3 clean exposures, e1RM changed by ${String.format("%.1f", pctChange)}% at avg ${String.format("%.1f", avgRir)} RIR (quality ${String.format("%.1f", avgQuality)}/5). ${swap.reason}",
                                confidence = capConfidence(baseConf).name,
                                targetPlannedExerciseId = planned.id,
                                targetExerciseId = ex.id,
                                targetMuscleGroup = ex.primaryMuscle,
                                proposedSwapExerciseId = swap.candidate.id
                            )
                        )
                        return@forEach
                    }
                }
            }

            // Double progression load increase check (strictly blocked by poor quality, L/R asymmetry, grip limitation, or flagged latest session)
            val hitTopRange = minReps >= planned.targetRepMax || (avgReps >= planned.targetRepMax - 0.3 && avgRir >= planned.targetRir)
            if (hitTopRange && avgQuality >= 3.5 && avgRir >= (planned.targetRir - 1).coerceAtLeast(0)) {
                if (rawLatestHadFlags) {
                    decisions.add(
                        CoachDecisionEntity(
                            decisionType = DecisionType.VOLUME_ALERT.name,
                            status = DecisionStatus.PENDING.name,
                            title = "Hold load (anomaly): ${ex.name}",
                            summary = "Hold ${formatNum(planned.targetWeightKg)} kg · flagged set ignored",
                            rationale = "One or more sets in the latest session were flagged as anomalous/outliers. Remaining clean sets hit the rep target, so repeat ${formatNum(planned.targetWeightKg)} kg once cleanly before progressing.",
                            confidence = ConfidenceLevel.LOW.name,
                            targetPlannedExerciseId = planned.id,
                            targetExerciseId = ex.id,
                            targetMuscleGroup = ex.primaryMuscle
                        )
                    )
                    return@forEach
                }
                if (hasUnilateralAsymmetry) {
                    decisions.add(
                        CoachDecisionEntity(
                            decisionType = DecisionType.REP_TARGET_BUMP.name,
                            status = DecisionStatus.PENDING.name,
                            title = "Balance L/R first: ${ex.name}",
                            summary = "Hold ${formatNum(planned.targetWeightKg)} kg · close ${maxRepGap}-rep L/R gap",
                            rationale = "Unilateral check detected asymmetry between Left and Right sides. Progression Engine holds weight steady until both sides complete ${planned.targetRepMax} clean reps equally.",
                            confidence = capConfidence(ConfidenceLevel.HIGH).name,
                            targetPlannedExerciseId = planned.id,
                            targetExerciseId = ex.id,
                            targetMuscleGroup = ex.primaryMuscle,
                            proposedWeightKg = planned.targetWeightKg,
                            proposedRepsMin = planned.targetRepMin,
                            proposedRepsMax = planned.targetRepMax
                        )
                    )
                    return@forEach
                }
                val newWeight = HypertrophyMath.roundToIncrement(
                    planned.targetWeightKg + stepKg,
                    stepKg
                )
                val baseConf = if (avgQuality >= 4.0) ConfidenceLevel.HIGH else ConfidenceLevel.MODERATE
                decisions.add(
                    CoachDecisionEntity(
                        decisionType = DecisionType.LOAD_INCREASE.name,
                        status = DecisionStatus.PENDING.name,
                        title = "Progress load: ${ex.name}",
                        summary = "${formatNum(planned.targetWeightKg)} kg → ${formatNum(newWeight)} kg (+${formatNum(stepKg)} kg)",
                        rationale = "Hit avg ${String.format("%.1f", avgReps)} reps (target ${planned.targetRepMin}–${planned.targetRepMax}) with ${String.format("%.1f", avgRir)} RIR and ${String.format("%.1f", avgQuality)}/5 quality. Matched to calibrated ${formatNum(stepKg)} kg gym increment. Estimated 1RM: ${formatNum(currentBestE1rm)} kg.",
                        confidence = capConfidence(baseConf).name,
                        targetPlannedExerciseId = planned.id,
                        targetExerciseId = ex.id,
                        targetMuscleGroup = ex.primaryMuscle,
                        proposedWeightKg = newWeight,
                        proposedRepsMin = planned.targetRepMin,
                        proposedRepsMax = planned.targetRepMax
                    )
                )
            } else if (gripWasLimiter && ex.benefitsFromStraps()) {
                decisions.add(
                    CoachDecisionEntity(
                        decisionType = DecisionType.VOLUME_ALERT.name,
                        status = DecisionStatus.PENDING.name,
                        title = "Use straps: ${ex.name}",
                        summary = "Hold load · grip fatigue ${sessionGrip.fatiguePercent}% limited back output",
                        rationale = "Grip fatigue was high or marked Grip Limited without Lifting Straps. Hold ${formatNum(planned.targetWeightKg)} kg and strap up on working sets before assessing back progression.",
                        confidence = capConfidence(ConfidenceLevel.MODERATE).name,
                        targetPlannedExerciseId = planned.id,
                        targetExerciseId = ex.id,
                        targetMuscleGroup = ex.primaryMuscle
                    )
                )
            } else if (muscleVol != null && muscleVol.zone == VolumeZone.MAINTENANCE && muscleReadiness >= 78 && planned.targetSets < 5) {
                decisions.add(
                    CoachDecisionEntity(
                        decisionType = DecisionType.ADD_SET.name,
                        status = DecisionStatus.PENDING.name,
                        title = "Add set: ${ex.name}",
                        summary = "${planned.targetSets} → ${planned.targetSets + 1} weekly working sets",
                        rationale = "${ex.primaryMuscleGroup().displayName} is at ${formatNum(muscleVol.totalEffectiveSets)} effective sets (below MEV ${formatNum(muscleVol.mev)}) with ${muscleReadiness}% recovery readiness.",
                        confidence = capConfidence(ConfidenceLevel.MODERATE).name,
                        targetPlannedExerciseId = planned.id,
                        targetExerciseId = ex.id,
                        targetMuscleGroup = ex.primaryMuscle,
                        proposedSets = planned.targetSets + 1
                    )
                )
            } else if (muscleVol != null && muscleVol.zone == VolumeZone.OVERREACHING && planned.targetSets > 2) {
                decisions.add(
                    CoachDecisionEntity(
                        decisionType = DecisionType.REDUCE_SET.name,
                        status = DecisionStatus.PENDING.name,
                        title = "Trim volume: ${ex.name}",
                        summary = "${planned.targetSets} → ${planned.targetSets - 1} working sets",
                        rationale = "${ex.primaryMuscleGroup().displayName} reached ${formatNum(muscleVol.totalEffectiveSets)} sets (MRV ${formatNum(muscleVol.mrv)}). Trimming 1 set protects recovery and stimulus quality.",
                        confidence = capConfidence(ConfidenceLevel.HIGH).name,
                        targetPlannedExerciseId = planned.id,
                        targetExerciseId = ex.id,
                        targetMuscleGroup = ex.primaryMuscle,
                        proposedSets = planned.targetSets - 1
                    )
                )
            } else if (avgReps in planned.targetRepMin.toDouble()..(planned.targetRepMax - 0.5) && avgQuality >= 3.5 && muscleReadiness >= 65) {
                decisions.add(
                    CoachDecisionEntity(
                        decisionType = DecisionType.REP_TARGET_BUMP.name,
                        status = DecisionStatus.PENDING.name,
                        title = "Target +1 rep: ${ex.name}",
                        summary = "Aim for ${(avgReps.roundToInt() + 1).coerceAtMost(planned.targetRepMax)} reps at ${formatNum(planned.targetWeightKg)} kg",
                        rationale = "Consistent execution (${String.format("%.1f", avgQuality)}/5) inside working rep range. Beat last session by 1 clean rep before jumping ${formatNum(stepKg)} kg.",
                        confidence = capConfidence(ConfidenceLevel.MODERATE).name,
                        targetPlannedExerciseId = planned.id,
                        targetExerciseId = ex.id,
                        targetMuscleGroup = ex.primaryMuscle,
                        proposedWeightKg = planned.targetWeightKg,
                        proposedRepsMin = planned.targetRepMin,
                        proposedRepsMax = planned.targetRepMax
                    )
                )
            }
        }

        return decisions.take(8)
    }

    fun findBestSubstitutions(
        source: ExerciseEntity,
        allExercises: List<ExerciseEntity>,
        availableEquipment: Set<String>,
        excludeId: Long
    ): List<SubstitutionRecommendation> {
        return allExercises.asSequence()
            .filter { it.id != excludeId }
            .filter { candidate ->
                val req = candidate.requiredEquipment()
                req.isEmpty() || req.all { it in availableEquipment }
            }
            .mapNotNull { candidate ->
                var score = 0
                val reasons = mutableListOf<String>()
                if (candidate.primaryMuscle == source.primaryMuscle) {
                    score += 45
                    reasons.add("same primary target")
                } else return@mapNotNull null

                if (candidate.substituteGroup == source.substituteGroup) {
                    score += 30
                    reasons.add("matched resistance curve")
                }
                if (candidate.movementPattern == source.movementPattern) {
                    score += 15
                }
                if (candidate.axialFatigueFactor < source.axialFatigueFactor) {
                    score += 10
                    reasons.add("lower axial fatigue (${candidate.axialFatigueFactor} vs ${source.axialFatigueFactor})")
                }
                if (candidate.mechanicsType == source.mechanicsType) {
                    score += 5
                }
                SubstitutionRecommendation(
                    candidate = candidate,
                    matchScore = score.coerceAtMost(99),
                    reason = reasons.joinToString(", ").replaceFirstChar { it.uppercase() } + "."
                )
            }
            .sortedByDescending { it.matchScore }
            .take(5)
            .toList()
    }

    private fun formatNum(v: Double): String =
        if (v % 1.0 == 0.0) v.toInt().toString() else String.format("%.1f", v)
}

object ProgramSimulator {
    fun simulate(
        draftDays: List<TrainingDayEntity>,
        draftPlannedByDay: Map<Long, List<PlannedExerciseEntity>>,
        exercisesById: Map<Long, ExerciseEntity>,
        targetsByMuscle: Map<MuscleGroup, MuscleTargetEntity>,
        indirectScale: Double = 0.5
    ): SimulationResult {
        val allPlanned = draftPlannedByDay.values.flatten()
        val volumeReports = VolumeEngine.computePlannedWeeklyVolume(
            plannedExercises = allPlanned,
            exercisesById = exercisesById,
            targetsByMuscle = targetsByMuscle,
            indirectScale = indirectScale
        )
        val overlaps = OverlapEngine.analyzeWeeklyOverlap(
            trainingDays = draftDays,
            plannedExercisesByDayId = draftPlannedByDay,
            exercisesById = exercisesById
        )
        val totalSets = allPlanned.sumOf { it.targetSets }
        val avgAxial = if (allPlanned.isEmpty()) 0.0 else {
            allPlanned.mapNotNull { exercisesById[it.exerciseId]?.axialFatigueFactor }.average()
        }
        val estimatedSeconds = allPlanned.sumOf { p ->
            p.targetSets * (p.restSeconds + 42)
        }
        val vTaperSets = volumeReports
            .filter { it.muscle == MuscleGroup.LATS || it.muscle == MuscleGroup.LATERAL_DELTS || it.muscle == MuscleGroup.UPPER_BACK }
            .sumOf { it.totalEffectiveSets }
        val totalEffective = volumeReports.sumOf { it.totalEffectiveSets }.coerceAtLeast(1.0)

        return SimulationResult(
            volumeReports = volumeReports,
            overlapConflicts = overlaps,
            totalWeeklySets = totalSets,
            avgAxialFatigue = avgAxial,
            estimatedWeeklyDurationMinutes = (estimatedSeconds / 60.0).roundToInt(),
            optimalMusclesCount = volumeReports.count { it.zone == VolumeZone.OPTIMAL || it.zone == VolumeZone.HIGH },
            overMrvMusclesCount = volumeReports.count { it.zone == VolumeZone.OVERREACHING },
            vTaperFocusPercent = ((vTaperSets / totalEffective) * 100.0).roundToInt()
        )
    }
}

object ReportEngine {
    fun buildReport(
        sessions: List<WorkoutSessionEntity>,
        setLogs: List<SetLogEntity>,
        exercisesById: Map<Long, ExerciseEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): TrainingReportSummary {
        val completedSessions = sessions.filter { it.isCompleted }
        val workingSets = setLogs.filter { it.isCompleted && it.type().countsForVolume }
        val tonnage = workingSets.sumOf { it.weightKg * it.reps }
        val avgRir = if (workingSets.isEmpty()) 0.0 else workingSets.map { it.rir }.average()
        val avgQuality = if (workingSets.isEmpty()) 0.0 else workingSets.map { it.executionQuality }.average()

        // Streak in active weeks (at least 1 completed session inside week bucket)
        val weekMs = 7L * 24L * 3600_000L
        var streak = 0
        for (w in 0..12) {
            val start = nowMillis - (w + 1) * weekMs
            val end = nowMillis - w * weekMs
            val hasSession = completedSessions.any { it.startedAtMillis in start..end }
            if (hasSession) streak++ else if (w > 0) break
        }

        // e1RM progression deltas per exercise
        val deltas = mutableListOf<Pair<String, Double>>()
        val plateaus = mutableListOf<String>()
        workingSets.groupBy { it.exerciseId }.forEach { (exId, sets) ->
            val name = exercisesById[exId]?.name ?: return@forEach
            val bySession = sets.groupBy { it.sessionId }.entries
                .sortedBy { (_, list) -> list.maxOf { it.completedAtMillis } }
            if (bySession.size >= 2) {
                val firstE1rm = bySession.first().value.maxOf { HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps) }
                val latestE1rm = bySession.last().value.maxOf { HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps) }
                if (firstE1rm > 0) {
                    val pct = ((latestE1rm - firstE1rm) / firstE1rm) * 100.0
                    deltas.add(name to pct)
                }
                if (bySession.size >= 3) {
                    val tail = bySession.takeLast(3).map { (_, l) ->
                        l.maxOf { HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps) }
                    }
                    val tailPct = if (tail.first() > 0) ((tail.last() - tail.first()) / tail.first()) * 100.0 else 0.0
                    if (tailPct <= 0.8) plateaus.add(name)
                }
            }
        }

        // Last 6 weekly tonnage buckets
        val weeklyTonnage = (5 downTo 0).map { wAgo ->
            val start = nowMillis - (wAgo + 1) * weekMs
            val end = nowMillis - wAgo * weekMs
            val wSets = workingSets.filter { it.completedAtMillis in start..end }
            val label = if (wAgo == 0) "This Wk" else "-${wAgo}w"
            label to wSets.sumOf { it.weightKg * it.reps }
        }

        return TrainingReportSummary(
            completedSessions = completedSessions.size,
            totalWorkingSets = workingSets.size,
            totalTonnageKg = tonnage,
            avgRir = avgRir,
            avgExecutionQuality = avgQuality,
            currentStreakWeeks = streak,
            topProgressedExercises = deltas.sortedByDescending { it.second }.take(5),
            plateauedExercises = plateaus.distinct().take(5),
            weeklyTonnageHistory = weeklyTonnage
        )
    }

    fun formatDayLabel(dayOfWeek: Int): String = WEEKDAY_LABELS.getOrElse(dayOfWeek) { "Day" }
}
