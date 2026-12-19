package com.example.domain

import com.example.data.local.CoachDecisionEntity
import com.example.data.local.DecisionAuditEntity
import com.example.data.local.ExerciseEntity
import com.example.data.local.MesocycleEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.SetLogEntity
import com.example.data.local.TrainingDayEntity
import com.example.data.local.WorkoutSessionEntity
import com.example.data.model.ArbitrationOutcome
import com.example.data.model.ConfidenceLevel
import com.example.data.model.DecisionStatus
import com.example.data.model.DecisionType
import com.example.data.model.EvidenceKind
import java.util.Locale
import kotlin.math.roundToInt

const val MASTER_ENGINE_VERSION = "2.0.0-deterministic"
const val IMMUTABLE_ORIGINAL_PROGRAM_NAME = "Personal 5-Day Upper-Body"

data class ConfidenceBreakdown(
    val trendConfidence: ConfidenceLevel,
    val interventionConfidence: ConfidenceLevel,
    val independentAxesAgreeing: Int,
    val independentAxesTotal: Int,
    val sampleSessions: Int,
    val uncertaintyReasons: List<String>
)

data class ArbitratedDecision(
    val decision: CoachDecisionEntity,
    val audit: DecisionAuditEntity,
    val outcome: ArbitrationOutcome,
    val confidenceBreakdown: ConfidenceBreakdown,
    val canAutoApply: Boolean,
    val autoApplyBlockedReason: String?
)

/**
 * Autonomous execution safety boundaries.
 * - Never mutates the immutable original 5-day program structure silently.
 * - Never swaps exercises, changes frequency, or triggers major volume drops autonomously.
 * - Only reversible micro-progression (LOAD_INCREASE / REP_TARGET_BUMP) with >= HIGH
 *   intervention confidence and clean data is eligible.
 */
object AutonomousPolicy {

    fun evaluateEligibility(
        decisionType: DecisionType,
        interventionConfidence: ConfidenceLevel,
        dataReliability: ConfidenceLevel,
        isOriginalImmutableProgram: Boolean,
        autonomousModeEnabled: Boolean,
        protectOriginalProgram: Boolean
    ): Pair<Boolean, String?> {
        if (!autonomousModeEnabled) return false to "Autonomous mode disabled (approval required)"
        if (decisionType !in setOf(DecisionType.LOAD_INCREASE, DecisionType.REP_TARGET_BUMP)) {
            return false to "${decisionType.displayName} always requires explicit user approval"
        }
        if (interventionConfidence.rank < ConfidenceLevel.HIGH.rank) {
            return false to "Intervention confidence (${interventionConfidence.displayName}) below HIGH threshold"
        }
        if (dataReliability.rank < ConfidenceLevel.HIGH.rank) {
            return false to "Data reliability (${dataReliability.displayName}) below HIGH threshold"
        }
        if (isOriginalImmutableProgram && protectOriginalProgram) {
            return false to "Original 5-day program lock enabled"
        }
        return true to null
    }
}

/**
 * Centralized Master Scientific Accuracy & Decision Arbitration Engine.
 * Orchestrates all specialized sub-engines into one conflict-free, deterministic,
 * fully auditable decision per programmed exercise.
 */
object MasterDecisionEngine {

    fun evaluateProgram(
        mesocycle: MesocycleEntity?,
        trainingDays: List<TrainingDayEntity>,
        plannedExercises: List<PlannedExerciseEntity>,
        exercisesById: Map<Long, ExerciseEntity>,
        sessions: List<WorkoutSessionEntity>,
        allSetLogs: List<SetLogEntity>,
        availableEquipment: Set<String>,
        volumeReports: List<MuscleVolumeReport>,
        recovery: RecoverySnapshot,
        dataQuality: DataQualityReport,
        interference: WeeklyInterferenceSummary,
        existingAudits: List<DecisionAuditEntity> = emptyList(),
        autonomousModeEnabled: Boolean = false,
        protectOriginalProgram: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ArbitratedDecision> {
        val isOriginalProgram = mesocycle?.name == IMMUTABLE_ORIGINAL_PROGRAM_NAME
        val completedSets = allSetLogs.filter { it.isCompleted && it.type().countsForVolume }
        val flaggedIds = dataQuality.flaggedSetIds
        val incompleteSessionIds = dataQuality.incompleteSessionIds
        val responseProfiles = ResponseLearningEngine.buildProfiles(allSetLogs, exercisesById, dataQuality, existingAudits)
            .associateBy { it.muscle }
        val isDeloadWeek = mesocycle != null && mesocycle.currentWeek == mesocycle.deloadWeek
        val plannedByDay = plannedExercises.groupBy { it.trainingDayId }

        val results = mutableListOf<ArbitratedDecision>()

        // Stable deterministic ordering by trainingDayId, sortOrder, plannedId
        val sortedPlanned = plannedExercises.sortedWith(compareBy({ it.trainingDayId }, { it.sortOrder }, { it.id }))

        for (planned in sortedPlanned) {
            val ex = exercisesById[planned.exerciseId] ?: continue
            val exRawSets = completedSets.filter { it.exerciseId == ex.id }
            if (exRawSets.isEmpty()) continue

            val rawSessions = exRawSets.groupBy { it.sessionId }
                .entries
                .sortedByDescending { (_, list) -> list.maxOf { it.completedAtMillis } }
            val rawLatestSessionId = rawSessions.first().key
            val rawLatestSets = rawSessions.first().value
            val latestHadFlagged = rawLatestSets.any { it.id in flaggedIds }
            val allLatestFlagged = rawLatestSets.all { it.id in flaggedIds }
            val latestIncomplete = rawLatestSessionId in incompleteSessionIds

            val excludedCount = exRawSets.count { it.id in flaggedIds || it.sessionId in incompleteSessionIds }
            val cleanSets = exRawSets.filter { it.id !in flaggedIds && it.sessionId !in incompleteSessionIds }
            val cleanSessions = cleanSets.groupBy { it.sessionId }
                .entries
                .sortedByDescending { (_, list) -> list.maxOf { it.completedAtMillis } }
                .map { it.key to it.value }

            val latestCleanSets = cleanSessions.firstOrNull()?.second.orEmpty()
            val context = TrainingContextEngine.analyze(
                sessions = sessions.filter { it.isCompleted },
                exerciseSetsForLatestSession = rawLatestSets,
                nowMillis = nowMillis
            )
            val effectiveness = ExerciseEffectivenessEngine.evaluate(ex, cleanSessions, context)
            val profile = responseProfiles[ex.primaryMuscleGroup()]
            val muscleReadiness = recovery.muscleStates.find { it.muscle == ex.primaryMuscleGroup() }?.readinessPercent ?: 100
            val muscleVol = volumeReports.find { it.muscle == ex.primaryMuscleGroup() }
            val sessionGrip = GripFatigueEngine.estimateSessionGripFatigue(
                completedSets.filter { it.sessionId == rawLatestSessionId && it.id !in flaggedIds },
                exercisesById
            )
            val dayInterference = interference.sessionReports[planned.trainingDayId]
            val slotPenaltyPct = dayInterference?.perExercisePenaltyPct?.get(planned.id) ?: 0.0
            val stepKg = ex.effectiveStepKg()

            // Multi-indicator fatigue warning count (independent signals — NOT correlated proxies!)
            val fatigueWarnings = buildList {
                if (muscleReadiness < 60) add("low muscle readiness ($muscleReadiness%)")
                if (muscleVol != null && muscleVol.zone == VolumeZone.OVERREACHING) add("volume above MRV (${fmt1(muscleVol.totalEffectiveSets)}/${fmt1(muscleVol.mrv)})")
                if (context.latestPerceivedFatigue != null && context.latestPerceivedFatigue >= 4) add("high session fatigue (${context.latestPerceivedFatigue}/5)")
                if (context.reportedPoorSleepOrIllness) add("poor sleep / illness note")
                if (slotPenaltyPct >= 6.0) add("high intra-session interference (${fmt1(slotPenaltyPct)}%)")
            }

            // Unilateral & grip checks on latest clean sets
            val activeSetsForChecks = if (latestCleanSets.isNotEmpty()) latestCleanSets else rawLatestSets
            val hasAsymmetry = activeSetsForChecks.any { it.hasUnilateralData() && it.hasSignificantAsymmetry() }
            val maxRepGap = activeSetsForChecks.maxOfOrNull { it.asymmetryRepDelta() } ?: 0
            val gripLimited = ex.benefitsFromStraps() && (
                activeSetsForChecks.any { it.gripLimited } ||
                    (activeSetsForChecks.none { it.usedStraps } && sessionGrip.fatiguePercent >= 70)
                )

            // Key set-level performance metrics
            val avgQuality = activeSetsForChecks.map { it.executionQuality }.average()
            val avgRir = activeSetsForChecks.map { it.rir }.average()
            val minReps = activeSetsForChecks.minOf { it.effectiveMinReps() }
            val avgReps = activeSetsForChecks.map { it.effectiveMinReps() }.average()
            val bestE1rm = activeSetsForChecks.maxOf { HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps) }
            val repConsistencyCv = coefficientOfVariation(activeSetsForChecks.map { it.effectiveMinReps().toDouble() })
            val qualityPoor = avgQuality < 3.5

            // De-correlated independent indicator axes for confidence calculation
            // Axis 1: Performance trend (e1RM/reps grouped as ONE axis to avoid double counting!)
            // Axis 2: Execution quality stability
            // Axis 3: Recovery & systemic fatigue alignment
            // Axis 4: Historical volume & response alignment
            val hitTopRange = minReps >= planned.targetRepMax || (avgReps >= planned.targetRepMax - 0.3 && avgRir >= planned.targetRir)
            val perfAxisGood = if (cleanSessions.size >= 2) effectiveness.e1rmTrendPct >= -0.5 else hitTopRange
            val qualityAxisGood = avgQuality >= 3.5
            val recoveryAxisGood = muscleReadiness >= 68 && !context.reportedPoorSleepOrIllness
            val volumeAxisGood = muscleVol == null || muscleVol.zone != VolumeZone.OVERREACHING

            val conf = computeConfidence(
                cleanSessionCount = cleanSessions.size,
                latestHadFlagged = latestHadFlagged,
                allLatestFlagged = allLatestFlagged,
                latestIncomplete = latestIncomplete,
                dataReliability = dataQuality.reliability,
                cv = repConsistencyCv,
                axesAgreeing = listOf(perfAxisGood, qualityAxisGood, recoveryAxisGood, volumeAxisGood).count { it },
                axesTotal = 4,
                hasConfoundingContext = context.hasConfoundingContext
            )

            // Record provenance summaries (strictly distinguishing measured/recorded/calculated/estimated)
            val scope = "${ex.name} (${ex.primaryMuscleGroup().displayName}) · ${planned.targetSets}×${planned.targetRepMin}–${planned.targetRepMax} @ ${fmt1(planned.targetWeightKg)} kg"
            val usedSummary = "[${EvidenceKind.USER_RECORDED.displayName}] ${cleanSets.size} clean sets across ${cleanSessions.size} sessions; " +
                "[${EvidenceKind.CALCULATED.displayName}] Epley e1RM=${fmt1(bestE1rm)} kg; " +
                "[${EvidenceKind.STATISTICALLY_ESTIMATED.displayName}] Readiness=$muscleReadiness%, Grip=${sessionGrip.fatiguePercent}%"
            val excludedSummary = if (excludedCount == 0 && !latestIncomplete) {
                "0 records excluded (all logged sets passed validation)."
            } else {
                "$excludedCount flagged/incomplete set(s) excluded from progression math" +
                    if (latestIncomplete) " (latest session marked incomplete or duplicate)." else "."
            }
            val calcSummary = "Step=${fmt1(stepKg)} kg (gym-calibrated), avgReps=${fmt1(avgReps)}, minReps=$minReps, avgRIR=${fmt1(avgRir)}, " +
                "avgQuality=${fmt1(avgQuality)}/5, repCV=${fmt1(repConsistencyCv * 100)}%, e1RMΔ=${fmtSigned(effectiveness.e1rmTrendPct)}%, " +
                "interferPenalty=${fmt1(slotPenaltyPct)}%"
            val assumptions = "Configurable priors: indirectSetFactor=${muscleVol?.let { if (it.directSets > 0) "configured" else "0.5×" } ?: "0.5×"}; " +
                "minQualityForLoadJump=3.5/5; stagnationThreshold<=0.8% over ≥3 clean sessions; " +
                "deloadRequires>=3 independent fatigue signals (never 1 bad workout); " +
                "responseShrinkageK=5.0 pseudo-sessions."
            val histComparison = when {
                cleanSessions.size >= 3 -> "Compared latest clean e1RM (${fmt1(bestE1rm)} kg) vs 3-session window (${fmtSigned(effectiveness.e1rmTrendPct)}%)."
                cleanSessions.size == 2 -> "Compared latest vs previous clean session (${fmtSigned(effectiveness.e1rmTrendPct)}%)."
                else -> "Only ${cleanSessions.size} clean session available — no multi-session baseline yet."
            }
            val detectedTrend = when {
                cleanSessions.size < 2 -> "Insufficient clean history for trend"
                effectiveness.isPersistentlyStagnant -> "Stagnating (${fmtSigned(effectiveness.e1rmTrendPct)}% across ${cleanSessions.size} sessions)"
                effectiveness.e1rmTrendPct >= 1.0 -> "Upward (${fmtSigned(effectiveness.e1rmTrendPct)}%)"
                effectiveness.e1rmTrendPct <= -1.5 -> "Declining (${fmtSigned(effectiveness.e1rmTrendPct)}%)"
                else -> "Stable / consolidating (${fmtSigned(effectiveness.e1rmTrendPct)}%)"
            }
            val altExplanations = buildList {
                if (gripLimited) add("Forearm/grip fatigue (${sessionGrip.fatiguePercent}%) may mask target back capacity")
                if (hasAsymmetry) add("Unilateral L/R gap ($maxRepGap reps) limits safe bilateral load increase")
                if (context.reportedPoorSleepOrIllness) add("Low sleep/illness may cause temporary output drop")
                if (context.reportedJointDiscomfort) add("Joint discomfort may restrict force output or ROM")
                if (context.hasExtendedGap) add("Layoff gap (${context.daysSinceLastCompletedSession?.toInt()}d) reduces transient performance")
                if (slotPenaltyPct >= 4.0) add("Earlier exercises created ~${fmt1(slotPenaltyPct)}% modeled interference penalty")
                if (isEmpty()) add("Normal day-to-day biological fluctuation remains possible")
            }.joinToString("; ")

            // =========================
            // CENTRALIZED ARBITRATION
            // =========================
            val rejected = mutableListOf<String>()
            val outcome: ArbitrationOutcome
            val decisionType: DecisionType
            val title: String
            val summary: String
            val rationale: String
            var propWeight: Double? = null
            var propRepMin: Int? = null
            var propRepMax: Int? = null
            var propSets: Int? = null
            var propSwapId: Long? = null
            val expectedOutcome: String

            // Priority 1: Corrupted / Incomplete / Flagged Data Gate
            if (cleanSets.isEmpty() || allLatestFlagged || latestIncomplete) {
                outcome = ArbitrationOutcome.REQUEST_BETTER_DATA
                decisionType = DecisionType.REQUEST_DATA
                title = "Verify log: ${ex.name}"
                summary = "Hold ${fmt1(planned.targetWeightKg)} kg · clean data needed"
                rationale = "Data Validation Engine intercepted this decision because " +
                    when {
                        cleanSets.isEmpty() || allLatestFlagged -> "latest logged sets were flagged as illogical or statistical outliers."
                        else -> "the latest session was incomplete or flagged as a possible duplicate."
                    } + " No load jump or swap will be issued on unreliable records."
                rejected += "LOAD_INCREASE rejected (unreliable data)"
                rejected += "EXERCISE_SWAP rejected (cannot prove stagnation from bad records)"
                expectedOutcome = "Obtain 1–2 clean, validated sessions before adjusting targets."
            }
            // Priority 2: Scheduled Deload Week OR Multi-Indicator Overreaching (>= 3 independent warnings)
            else if (isDeloadWeek || fatigueWarnings.size >= 3) {
                outcome = ArbitrationOutcome.DELOAD
                decisionType = DecisionType.DELOAD_ADJUSTMENT
                val dropW = HypertrophyMath.roundToIncrement(planned.targetWeightKg * 0.85, stepKg)
                val dropSets = (planned.targetSets - 1).coerceAtLeast(2)
                propWeight = dropW
                propSets = dropSets
                title = if (isDeloadWeek) "Deload week: ${ex.name}" else "Fatigue deload: ${ex.name}"
                summary = "${fmt1(dropW)} kg × $dropSets sets (4 RIR)"
                rationale = if (isDeloadWeek) {
                    "Mesocycle is in scheduled Deload Week ${mesocycle?.currentWeek}. Dropping load ~15% (calibrated step ${fmt1(stepKg)} kg) dissipates accumulated fatigue."
                } else {
                    "${fatigueWarnings.size} independent fatigue indicators triggered (${fatigueWarnings.joinToString(", ")}). A single poor workout never triggers deload — multiple convergent warnings justified this reduction."
                }
                rejected += "LOAD_INCREASE rejected (systemic/local fatigue conflict)"
                rejected += "ADD_SET rejected (would worsen recovery deficit)"
                expectedOutcome = "Restore readiness & execution quality over the next 2 clean sessions."
            }
            // Priority 3: Confounding Context (poor sleep/illness/layoff/joint pain) -> Delay major decisions
            else if (context.reportedPoorSleepOrIllness || context.hasExtendedGap || context.reportedJointDiscomfort) {
                outcome = ArbitrationOutcome.DELAY_DECISION
                decisionType = DecisionType.DELAY_DECISION
                title = "Hold & re-assess: ${ex.name}"
                summary = "Maintain ${fmt1(planned.targetWeightKg)} kg · context confounded"
                rationale = "Training Context Engine detected: ${context.notesSummary}. Major changes are delayed until a normal-context session confirms your true baseline."
                rejected += "LOAD_INCREASE rejected (confounded by sleep/illness/gap/pain)"
                rejected += "EXERCISE_SWAP rejected (do not blame exercise during temporary context dip)"
                expectedOutcome = "Maintain stable stimulus and re-evaluate after next normal session."
            }
            // Priority 4: Overreaching Volume -> Reduce 1 Set
            else if (muscleVol != null && muscleVol.zone == VolumeZone.OVERREACHING && planned.targetSets > 2) {
                outcome = ArbitrationOutcome.REDUCE_WORKLOAD
                decisionType = DecisionType.REDUCE_SET
                propSets = planned.targetSets - 1
                title = "Trim volume: ${ex.name}"
                summary = "${planned.targetSets} → ${planned.targetSets - 1} working sets"
                rationale = "${ex.primaryMuscleGroup().displayName} reached ${fmt1(muscleVol.totalEffectiveSets)} effective sets (MRV ${fmt1(muscleVol.mrv)}). Trimming 1 set restores stimulus-to-fatigue ratio."
                rejected += "ADD_SET rejected (already over MRV)"
                if (hitTopRange) rejected += "LOAD_INCREASE deferred until volume returns below MRV"
                expectedOutcome = "Lower fatigue accumulation while preserving strength output across next 2 sessions."
            }
            // Priority 5: Poor Execution Quality Gate (NEVER reward sloppy technique with load!)
            else if (qualityPoor) {
                outcome = ArbitrationOutcome.MAINTAIN_CURRENT
                decisionType = DecisionType.MAINTAIN
                title = "Clean up form: ${ex.name}"
                summary = "Hold ${fmt1(planned.targetWeightKg)} kg · quality ${fmt1(avgQuality)}/5"
                rationale = "Technique Quality Engine blocked progression because average execution quality (${fmt1(avgQuality)}/5) is below the 3.5/5 safety threshold."
                rejected += "LOAD_INCREASE rejected (never reward deteriorating technique)"
                rejected += "ADD_SET rejected (more sets of poor quality increase injury/fatigue cost)"
                expectedOutcome = "Lift average execution quality to >= 3.5/5 at current weight over 2 sessions."
            }
            // Priority 6: Unilateral Asymmetry Gate
            else if (hasAsymmetry) {
                outcome = ArbitrationOutcome.MAINTAIN_CURRENT
                decisionType = DecisionType.MAINTAIN
                propWeight = planned.targetWeightKg
                propRepMin = planned.targetRepMin
                propRepMax = planned.targetRepMax
                title = "Balance L/R sides: ${ex.name}"
                summary = "Hold ${fmt1(planned.targetWeightKg)} kg · ${maxRepGap}-rep L/R gap"
                rationale = "Unilateral Engine detected significant Left/Right disparity. The weaker side constrains bilateral progression until both sides match cleanly."
                rejected += "LOAD_INCREASE rejected (asymmetry exceeds safe threshold)"
                expectedOutcome = "Close L/R gap to <= 1 rep across 2 clean sessions."
            }
            // Priority 7: Persistent Stagnation -> Grip check OR Equipment-Matched Swap
            else if (effectiveness.isPersistentlyStagnant && cleanSessions.size >= 3) {
                if (gripLimited) {
                    outcome = ArbitrationOutcome.MAINTAIN_CURRENT
                    decisionType = DecisionType.VOLUME_ALERT
                    title = "Grip limited: ${ex.name}"
                    summary = "Keep lift · use Lifting Straps next session"
                    rationale = "Performance plateaued (${fmtSigned(effectiveness.e1rmTrendPct)}%), but grip fatigue (${sessionGrip.fatiguePercent}%) confounded pulling sets without straps. Do not misclassify grip failure as back stagnation."
                    rejected += "EXERCISE_SWAP rejected (grip limitation confounded target muscle)"
                    expectedOutcome = "Re-test pulling output with Lifting Straps across 2 sessions."
                } else {
                    val swap = ProgressionEngine.findBestSubstitutions(ex, exercisesById.values.toList(), availableEquipment, ex.id).firstOrNull()
                    if (swap != null) {
                        outcome = ArbitrationOutcome.EXERCISE_SUBSTITUTION
                        decisionType = DecisionType.EXERCISE_SWAP
                        propSwapId = swap.candidate.id
                        title = "Swap plateaued lift: ${ex.name}"
                        summary = "Consider ${swap.candidate.name} (${swap.matchScore}% match)"
                        rationale = "Exercise Effectiveness Engine verified persistent stagnation (${fmtSigned(effectiveness.e1rmTrendPct)}% across ${cleanSessions.size} clean sessions, score ${effectiveness.overallScore.roundToInt()}/100). ${swap.reason}"
                        rejected += "LOAD_INCREASE rejected (no adaptation over 3+ clean sessions)"
                        rejected += "MAINTAIN rejected (persistent stagnation with owned equivalent alternative)"
                        expectedOutcome = "Restore upward progression on ${swap.candidate.name} within 2–3 sessions."
                    } else {
                        outcome = ArbitrationOutcome.MAINTAIN_CURRENT
                        decisionType = DecisionType.MAINTAIN
                        title = "Hold plateau: ${ex.name}"
                        summary = "No owned substitute matched — adjust stimulus"
                        rationale = "Stagnation detected (${fmtSigned(effectiveness.e1rmTrendPct)}%), but no equipment-matched alternative is currently available."
                        rejected += "EXERCISE_SWAP rejected (no compatible owned equipment)"
                        expectedOutcome = "Monitor response or unlock additional equipment in Library."
                    }
                }
            }
            // Priority 8: Flagged latest set (partial contamination) blocks strong progression
            else if (latestHadFlagged) {
                outcome = ArbitrationOutcome.MAINTAIN_CURRENT
                decisionType = DecisionType.VOLUME_ALERT
                title = "Hold (anomaly): ${ex.name}"
                summary = "Repeat ${fmt1(planned.targetWeightKg)} kg once cleanly"
                rationale = "At least one set in the latest session was flagged as an outlier/error. Remaining clean sets are held conservative before changing targets."
                rejected += "LOAD_INCREASE rejected (partial anomaly in latest session)"
                expectedOutcome = "Confirm performance on next unflagged session."
            }
            // Priority 9: Clean Double Progression Load Increase
            else if (hitTopRange && avgRir >= (planned.targetRir - 1).coerceAtLeast(0) && muscleReadiness >= 65) {
                outcome = ArbitrationOutcome.APPROVE_PROGRESSION
                decisionType = DecisionType.LOAD_INCREASE
                val newW = HypertrophyMath.roundToIncrement(planned.targetWeightKg + stepKg, stepKg)
                propWeight = newW
                propRepMin = planned.targetRepMin
                propRepMax = planned.targetRepMax
                title = "Progress load: ${ex.name}"
                summary = "${fmt1(planned.targetWeightKg)} → ${fmt1(newW)} kg (+${fmt1(stepKg)} kg)"
                rationale = "Clean double progression: hit min $minReps / avg ${fmt1(avgReps)} reps (range ${planned.targetRepMin}–${planned.targetRepMax}), RIR ${fmt1(avgRir)}, quality ${fmt1(avgQuality)}/5, readiness $muscleReadiness%. No fatigue/form/unilateral/grip conflicts detected."
                rejected += "REDUCE_WORKLOAD rejected (no multi-indicator fatigue warning)"
                rejected += "EXERCISE_SWAP rejected (lift is actively progressing)"
                expectedOutcome = "Sustain or grow e1RM (>= +0.4%) with quality >= 3.4/5 over next 2 sessions."
            }
            // Priority 10: Below MEV + High Readiness -> Add Set
            else if (muscleVol != null && muscleVol.zone == VolumeZone.MAINTENANCE && muscleReadiness >= 78 && planned.targetSets < 5 && fatigueWarnings.isEmpty()) {
                outcome = ArbitrationOutcome.APPROVE_PROGRESSION
                decisionType = DecisionType.ADD_SET
                propSets = planned.targetSets + 1
                title = "Add set: ${ex.name}"
                summary = "${planned.targetSets} → ${planned.targetSets + 1} working sets"
                rationale = "${ex.primaryMuscleGroup().displayName} is below MEV (${fmt1(muscleVol.totalEffectiveSets)}/${fmt1(muscleVol.mev)}) with $muscleReadiness% readiness and zero fatigue warnings."
                rejected += "LOAD_INCREASE rejected (rep range not yet maxed)"
                expectedOutcome = "Increase effective weekly stimulus without lowering execution quality."
            }
            // Priority 11: Mid-Range Clean Rep Target Bump
            else if (avgReps in planned.targetRepMin.toDouble()..(planned.targetRepMax - 0.5) && muscleReadiness >= 65) {
                outcome = ArbitrationOutcome.APPROVE_PROGRESSION
                decisionType = DecisionType.REP_TARGET_BUMP
                propWeight = planned.targetWeightKg
                propRepMin = planned.targetRepMin
                propRepMax = planned.targetRepMax
                title = "Target +1 rep: ${ex.name}"
                summary = "Aim ${(avgReps.roundToInt() + 1).coerceAtMost(planned.targetRepMax)} reps @ ${fmt1(planned.targetWeightKg)} kg"
                rationale = "Consistent quality (${fmt1(avgQuality)}/5) inside working range. Adding 1 clean rep builds readiness for the next ${fmt1(stepKg)} kg load jump."
                rejected += "LOAD_INCREASE rejected (rep ceiling not yet reached)"
                expectedOutcome = "Gain +1 rep at unchanged quality over next 2 clean exposures."
            }
            // Priority 12: Default Conservative Maintain (best decision is often NO change!)
            else {
                outcome = ArbitrationOutcome.MAINTAIN_CURRENT
                decisionType = DecisionType.MAINTAIN
                title = "Maintain target: ${ex.name}"
                summary = "Stay at ${fmt1(planned.targetWeightKg)} kg × ${planned.targetSets} sets"
                rationale = "Evidence does not justify increasing or reducing workload right now (readiness $muscleReadiness%, avg reps ${fmt1(avgReps)}, quality ${fmt1(avgQuality)}/5). Maintaining is the highest-value conservative decision."
                rejected += "LOAD_INCREASE rejected (insufficient signal to justify jump)"
                rejected += "REDUCE_WORKLOAD rejected (fatigue signals below reduction threshold)"
                expectedOutcome = "Accumulate cleaner exposures before modifying prescription."
            }

            // Cap confidence if intervention is stronger than observed evidence
            val finalInterventionConf = when (outcome) {
                ArbitrationOutcome.REQUEST_BETTER_DATA, ArbitrationOutcome.DELAY_DECISION ->
                    conf.interventionConfidence.atMost(ConfidenceLevel.LOW)
                ArbitrationOutcome.EXERCISE_SUBSTITUTION ->
                    if (cleanSessions.size < 4) conf.interventionConfidence.atMost(ConfidenceLevel.MODERATE) else conf.interventionConfidence
                else -> conf.interventionConfidence
            }
            val finalBreakdown = conf.copy(interventionConfidence = finalInterventionConf)

            val (canAuto, blockReason) = AutonomousPolicy.evaluateEligibility(
                decisionType = decisionType,
                interventionConfidence = finalInterventionConf,
                dataReliability = dataQuality.reliability,
                isOriginalImmutableProgram = isOriginalProgram,
                autonomousModeEnabled = autonomousModeEnabled,
                protectOriginalProgram = protectOriginalProgram
            )

            val decisionEntity = CoachDecisionEntity(
                createdAtMillis = nowMillis,
                decisionType = decisionType.name,
                status = DecisionStatus.PENDING.name,
                title = title,
                summary = summary,
                rationale = rationale,
                confidence = finalInterventionConf.name,
                targetPlannedExerciseId = planned.id,
                targetExerciseId = ex.id,
                targetMuscleGroup = ex.primaryMuscle,
                proposedWeightKg = propWeight,
                proposedRepsMin = propRepMin,
                proposedRepsMax = propRepMax,
                proposedSets = propSets,
                proposedSwapExerciseId = propSwapId
            )

            val uncertaintyNotes = buildString {
                if (finalBreakdown.uncertaintyReasons.isEmpty()) append("Low residual model uncertainty.")
                else append(finalBreakdown.uncertaintyReasons.joinToString("; "))
                profile?.let {
                    append(" | Response profile: ${it.confidence.displayName} (shrinkage ${(it.shrinkageWeight * 100).toInt()}% personal).")
                }
            }

            val auditEntity = DecisionAuditEntity(
                decisionId = 0L, // filled on insert inside repository transaction
                exerciseId = ex.id,
                muscleGroup = ex.primaryMuscle,
                createdAtMillis = nowMillis,
                algorithmVersion = MASTER_ENGINE_VERSION,
                arbitrationOutcome = outcome.name,
                trendConfidence = finalBreakdown.trendConfidence.name,
                interventionConfidence = finalBreakdown.interventionConfidence.name,
                evidenceReliabilityScore = dataQuality.scorePercent,
                wasAutonomous = false,
                analyzedScope = scope,
                recordsUsedSummary = usedSummary,
                recordsExcludedSummary = excludedSummary,
                calculationsSummary = calcSummary,
                assumptionsSummary = assumptions,
                historicalComparison = histComparison,
                detectedTrend = detectedTrend,
                alternativeExplanations = altExplanations,
                selectedAction = "${outcome.displayName}: $summary",
                competingActionsRejected = if (rejected.isEmpty()) "None conflicted." else rejected.joinToString(" | "),
                uncertaintyNotes = uncertaintyNotes,
                expectedOutcome = expectedOutcome,
                baselineE1rmKg = bestE1rm,
                baselineAvgReps = avgReps,
                baselineAvgQuality = avgQuality,
                actualOutcome = "Awaiting post-decision clean sessions.",
                outcomeStatus = "PENDING_VERIFICATION"
            )

            results += ArbitratedDecision(
                decision = decisionEntity,
                audit = auditEntity,
                outcome = outcome,
                confidenceBreakdown = finalBreakdown,
                canAutoApply = canAuto,
                autoApplyBlockedReason = blockReason
            )
        }

        // Prioritize actionable decisions first, keep conservative maintains transparent too (cap 12)
        return results
            .sortedWith(
                compareByDescending<ArbitratedDecision> {
                    when (it.outcome) {
                        ArbitrationOutcome.DELOAD -> 7
                        ArbitrationOutcome.REQUEST_BETTER_DATA -> 6
                        ArbitrationOutcome.REDUCE_WORKLOAD -> 5
                        ArbitrationOutcome.EXERCISE_SUBSTITUTION -> 4
                        ArbitrationOutcome.APPROVE_PROGRESSION -> 3
                        ArbitrationOutcome.DELAY_DECISION -> 2
                        ArbitrationOutcome.MAINTAIN_CURRENT -> 1
                    }
                }.thenByDescending { it.confidenceBreakdown.interventionConfidence.rank }
            )
            .take(12)
    }

    private fun computeConfidence(
        cleanSessionCount: Int,
        latestHadFlagged: Boolean,
        allLatestFlagged: Boolean,
        latestIncomplete: Boolean,
        dataReliability: ConfidenceLevel,
        cv: Double,
        axesAgreeing: Int,
        axesTotal: Int,
        hasConfoundingContext: Boolean
    ): ConfidenceBreakdown {
        val reasons = mutableListOf<String>()

        // Trend confidence depends on clean sample size, data reliability, and dispersion (CV)
        var trendRank = when {
            cleanSessionCount == 0 -> 0
            cleanSessionCount == 1 -> 1
            cleanSessionCount in 2..3 -> 2
            cleanSessionCount in 4..6 -> 3
            else -> 4
        }
        if (cleanSessionCount <= 2) reasons += "Thin sample ($cleanSessionCount clean session(s))"
        if (cv > 0.18) {
            trendRank = (trendRank - 1).coerceAtLeast(0)
            reasons += "High rep variance (CV=${(cv * 100).roundToInt()}%)"
        }
        if (latestHadFlagged || allLatestFlagged) {
            trendRank = minOf(trendRank, 1)
            reasons += "Latest session contains flagged set(s)"
        }
        if (latestIncomplete) {
            trendRank = minOf(trendRank, 1)
            reasons += "Latest session incomplete or duplicate"
        }
        trendRank = minOf(trendRank, dataReliability.rank)

        // Intervention confidence additionally requires de-correlated multi-axis agreement & clean context
        var intRank = trendRank
        if (axesAgreeing <= 1) {
            intRank = (intRank - 1).coerceAtLeast(0)
            reasons += "Low independent indicator agreement ($axesAgreeing/$axesTotal)"
        } else if (axesAgreeing < 3) {
            intRank = minOf(intRank, 2)
            reasons += "Mixed independent indicators ($axesAgreeing/$axesTotal)"
        }
        if (hasConfoundingContext) {
            intRank = minOf(intRank, 1)
            reasons += "Confounding training context active"
        }
        // Never allow VERY_HIGH on thin history even if correlated signals look clean
        if (cleanSessionCount < 5) {
            intRank = minOf(intRank, 3)
        }

        val toLevel = { r: Int -> ConfidenceLevel.entries.first { it.rank == r.coerceIn(0, 4) } }
        return ConfidenceBreakdown(
            trendConfidence = toLevel(trendRank),
            interventionConfidence = toLevel(intRank),
            independentAxesAgreeing = axesAgreeing,
            independentAxesTotal = axesTotal,
            sampleSessions = cleanSessionCount,
            uncertaintyReasons = reasons
        )
    }

    private fun fmt1(v: Double): String =
        if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.1f", v)

    private fun fmtSigned(v: Double): String =
        String.format(Locale.US, "%+.1f", v)
}
