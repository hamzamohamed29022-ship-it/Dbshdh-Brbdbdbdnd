package com.example

import com.example.data.local.BodyMeasurementEntity
import com.example.data.local.DecisionAuditEntity
import com.example.data.local.MesocycleEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.SetLogEntity
import com.example.data.local.TrainingDayEntity
import com.example.data.local.WorkoutSessionEntity
import com.example.data.model.ArbitrationOutcome
import com.example.data.model.ConfidenceLevel
import com.example.data.model.DecisionType
import com.example.data.model.OutcomeStatus
import com.example.data.model.SetType
import com.example.data.seed.SeedData
import com.example.domain.AutonomousPolicy
import com.example.domain.DataQualityEngine
import com.example.domain.IMMUTABLE_ORIGINAL_PROGRAM_NAME
import com.example.domain.InterferenceEngine
import com.example.domain.MASTER_ENGINE_VERSION
import com.example.domain.MasterDecisionEngine
import com.example.domain.OutcomeVerificationEngine
import com.example.domain.RecoveryEngine
import com.example.domain.ResponseLearningEngine
import com.example.domain.VolumeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * Automated validation & property-based stress test suite for Item 15:
 * Master Scientific Accuracy & Decision Intelligence Engine.
 * Executes 10,000+ synthetic scenarios verifying decision safety, determinism,
 * audit-trace completeness, autonomous boundaries, and outcome learning.
 */
class MasterEngineValidationTest {

    private val dayMs = 24L * 3600_000L
    private val baseNow = 100_000_000_000L

    @Test
    fun tenThousandSyntheticScenariosPassAllSafetyAndDeterminismInvariants() {
        val rng = Random(20261218L)
        val exercises = SeedData.defaultExercises().mapIndexed { i, ex -> ex.copy(id = (i + 1).toLong()) }
        val exById = exercises.associateBy { it.id }
        val ownedGear = SeedData.defaultEquipment().filter { it.isAvailable }.map { it.equipmentType }.toSet()
        val trainingDay = TrainingDayEntity(id = 1L, mesocycleId = 1L, dayOfWeek = 0, name = "Upper Test")

        // Pre-select a representative rotating pool across compounds, unilateral, and pulls
        val pullEx = exercises.first { it.benefitsFromStraps() }
        val uniEx = exercises.first { it.isUnilateral }
        val pushEx = exercises.first { it.name == "Super Horizontal Multi Press" }
        val pool = listOf(pushEx, pullEx, uniEx, exercises.first { it.name == "Pec Fly Machine" })

        var loadIncreaseCount = 0
        var delayCount = 0
        var requestDataCount = 0
        var maintainCount = 0
        var deloadCount = 0
        var swapCount = 0

        val scenarioCount = 10_000
        for (idx in 0 until scenarioCount) {
            val mode = idx % 15
            val ex = pool[idx % pool.size]
            val planned = PlannedExerciseEntity(
                id = 100L + (idx % 4),
                trainingDayId = 1L,
                exerciseId = ex.id,
                sortOrder = 0,
                targetSets = 3 + (idx % 2),
                targetRepMin = 8,
                targetRepMax = 12,
                targetRir = 2,
                targetWeightKg = 50.0,
                restSeconds = ex.defaultRestSeconds
            )
            val isDeloadWeek = mode == 3 && (idx / 15) % 4 == 0
            val meso = MesocycleEntity(
                id = 1L,
                name = if (mode == 14) IMMUTABLE_ORIGINAL_PROGRAM_NAME else "Custom Test Block",
                totalWeeks = 6,
                currentWeek = if (isDeloadWeek) 6 else 2,
                deloadWeek = 6,
                isActive = true
            )

            val sessionCount = when (mode) {
                5 -> 1 // incomplete / thin records
                2 -> 4 // genuine stagnation
                else -> 3 + rng.nextInt(2)
            }
            val sessions = mutableListOf<WorkoutSessionEntity>()
            val logs = mutableListOf<SetLogEntity>()
            var setId = 1L

            for (sIdx in 0 until sessionCount) {
                val daysAgo = when {
                    mode == 9 -> 12L + (sessionCount - 1 - sIdx).toLong() * 3L // true 12-day gap since most recent workout
                    else -> (sessionCount - sIdx).toLong() * 3L
                }
                val startedAt = baseNow - daysAgo * dayMs
                val notes = when {
                    mode == 8 && sIdx == sessionCount - 1 -> "elbow joint pain during pressing"
                    mode == 10 && sIdx == sessionCount - 1 -> "different machine change today"
                    mode == 14 && sIdx == sessionCount - 1 -> "poor sleep last night"
                    else -> ""
                }
                val perceivedFatigue = when (mode) {
                    3 -> 5
                    1 -> 4
                    else -> 2 + rng.nextInt(2)
                }
                val isCompleted = !(mode == 5 && sIdx == sessionCount - 1)
                sessions += WorkoutSessionEntity(
                    id = (sIdx + 1).toLong(),
                    mesocycleId = 1L,
                    trainingDayId = 1L,
                    title = "Session $sIdx",
                    startedAtMillis = startedAt,
                    isCompleted = isCompleted,
                    perceivedFatigue = perceivedFatigue,
                    notes = notes
                )

                val setsInSession = if (mode == 5 && sIdx == sessionCount - 1) 1 else planned.targetSets
                for (sn in 1..setsInSession) {
                    val weight = when {
                        mode == 0 -> 50.0 + sIdx * 1.25
                        mode == 1 && sIdx == sessionCount - 1 -> 47.5
                        mode == 5 && sIdx == sessionCount - 1 -> -5.0 // illogical negative weight
                        else -> 50.0
                    }
                    val reps = when {
                        mode == 0 -> 12
                        mode == 2 -> 10 // stagnant at 10
                        mode == 7 -> 9
                        mode == 12 -> 12
                        mode == 14 -> 12 // conflicting: hit top range + poor sleep!
                        else -> 8 + rng.nextInt(5)
                    }
                    val rir = when {
                        mode == 2 -> 1 // true stall near failure
                        mode == 7 -> 1
                        else -> 1 + rng.nextInt(2)
                    }
                    val quality = when (mode) {
                        4 -> 2 // poor execution
                        else -> 4
                    }
                    val hasAsym = mode == 6 && ex.isUnilateral
                    val gripFlag = mode == 7 && ex.benefitsFromStraps()
                    logs += SetLogEntity(
                        id = setId++,
                        sessionId = (sIdx + 1).toLong(),
                        exerciseId = ex.id,
                        exerciseOrder = 0,
                        setNumber = sn,
                        setType = SetType.WORKING.name,
                        weightKg = weight,
                        reps = reps,
                        rir = rir,
                        executionQuality = quality,
                        restSecondsActual = ex.defaultRestSeconds,
                        isCompleted = true,
                        completedAtMillis = startedAt + sn * 60_000L,
                        leftWeightKg = if (hasAsym) weight else null,
                        rightWeightKg = if (hasAsym) weight else null,
                        leftReps = if (hasAsym) 9 else null,
                        rightReps = if (hasAsym) 12 else null,
                        usedStraps = false,
                        gripLimited = gripFlag
                    )
                }
            }

            val plannedByDay = mapOf(1L to listOf(planned))
            val dq = DataQualityEngine.audit(sessions, logs, exById, plannedByDay, emptyList(), baseNow)
            val vol = VolumeEngine.computeWeeklyVolume(logs, exById, emptyMap(), 0.5, baseNow)
            val rec = RecoveryEngine.estimateRecovery(logs, exById, baseNow)
            val interf = InterferenceEngine.analyzeWeekly(listOf(trainingDay), plannedByDay, exById)

            val decisions = MasterDecisionEngine.evaluateProgram(
                mesocycle = meso,
                trainingDays = listOf(trainingDay),
                plannedExercises = listOf(planned),
                exercisesById = exById,
                sessions = sessions,
                allSetLogs = logs,
                availableEquipment = ownedGear,
                volumeReports = vol,
                recovery = rec,
                dataQuality = dq,
                interference = interf,
                autonomousModeEnabled = true,
                protectOriginalProgram = true,
                nowMillis = baseNow
            )

            assertTrue("Expected 1 decision for scenario $idx (mode=$mode)", decisions.isNotEmpty())
            val d = decisions.first()

            // Track outcome coverage
            when (d.outcome) {
                ArbitrationOutcome.APPROVE_PROGRESSION -> if (d.decision.decisionType == DecisionType.LOAD_INCREASE.name) loadIncreaseCount++
                ArbitrationOutcome.DELAY_DECISION -> delayCount++
                ArbitrationOutcome.REQUEST_BETTER_DATA -> requestDataCount++
                ArbitrationOutcome.MAINTAIN_CURRENT -> maintainCount++
                ArbitrationOutcome.DELOAD -> deloadCount++
                ArbitrationOutcome.EXERCISE_SUBSTITUTION -> swapCount++
                else -> {}
            }

            // Invariant 1: Audit trace completeness & engine version stamp
            assertEquals(MASTER_ENGINE_VERSION, d.audit.algorithmVersion)
            assertTrue(d.audit.analyzedScope.isNotBlank())
            assertTrue(d.audit.recordsUsedSummary.isNotBlank())
            assertTrue(d.audit.calculationsSummary.isNotBlank())
            assertTrue(d.audit.assumptionsSummary.isNotBlank())
            assertTrue(d.audit.selectedAction.isNotBlank())
            assertTrue(d.audit.expectedOutcome.isNotBlank())

            // Invariant 2: Poor execution NEVER triggers LOAD_INCREASE
            if (mode == 4) {
                assertFalse(
                    "Scenario $idx: bad execution must never emit LOAD_INCREASE",
                    d.decision.decisionType == DecisionType.LOAD_INCREASE.name
                )
            }

            // Invariant 3: Flagged / incomplete records NEVER produce HIGH or VERY_HIGH confidence
            if (mode == 5) {
                assertTrue(
                    "Scenario $idx: flagged/incomplete data must cap confidence <= LOW (got ${d.confidenceBreakdown.interventionConfidence})",
                    d.confidenceBreakdown.interventionConfidence.rank <= ConfidenceLevel.LOW.rank
                )
            }

            // Invariant 4: Confounding context (layoff / joint pain / poor sleep) must block LOAD_INCREASE & EXERCISE_SWAP
            if (mode in setOf(8, 9, 14)) {
                assertFalse(
                    "Scenario $idx (mode=$mode): confounding context must not trigger LOAD_INCREASE",
                    d.decision.decisionType == DecisionType.LOAD_INCREASE.name
                )
                assertFalse(
                    "Scenario $idx (mode=$mode): confounding context must not trigger EXERCISE_SWAP",
                    d.decision.decisionType == DecisionType.EXERCISE_SWAP.name
                )
            }

            // Invariant 5: Grip-limited pulling sets NEVER trigger EXERCISE_SWAP
            if (mode == 7 && ex.benefitsFromStraps()) {
                assertFalse(
                    "Scenario $idx: grip-limited pull must never trigger EXERCISE_SWAP",
                    d.decision.decisionType == DecisionType.EXERCISE_SWAP.name
                )
            }

            // Invariant 6: Unilateral asymmetry NEVER triggers LOAD_INCREASE
            if (mode == 6 && ex.isUnilateral) {
                assertFalse(
                    "Scenario $idx: unilateral asymmetry must block LOAD_INCREASE",
                    d.decision.decisionType == DecisionType.LOAD_INCREASE.name
                )
            }

            // Invariant 7: Immutable original 5-day program is NEVER auto-modified when lock is enabled
            if (mode == 14) {
                assertFalse(
                    "Scenario $idx: immutable original 5-day program must block autonomous edits",
                    d.canAutoApply
                )
            }

            // Invariant 8: Autonomous policy never allows EXERCISE_SWAP or DELOAD or SET changes
            if (d.canAutoApply) {
                assertTrue(
                    d.decision.decisionType in setOf(
                        DecisionType.LOAD_INCREASE.name,
                        DecisionType.REP_TARGET_BUMP.name
                    )
                )
                assertTrue(d.confidenceBreakdown.interventionConfidence.rank >= ConfidenceLevel.HIGH.rank)
            }

            // Invariant 9: Substitutions only recommend owned equipment
            if (d.decision.decisionType == DecisionType.EXERCISE_SWAP.name) {
                val cand = exById[d.decision.proposedSwapExerciseId]
                assertNotNull("Swap candidate must exist", cand)
                val req = cand!!.requiredEquipment()
                assertTrue(req.isEmpty() || req.all { it in ownedGear })
            }
        }

        // Ensure the 10,000-scenario suite exercised multiple real decision paths
        assertTrue("Expected non-zero MAINTAIN decisions ($maintainCount)", maintainCount > 0)
        assertTrue("Expected non-zero REQUEST_BETTER_DATA decisions ($requestDataCount)", requestDataCount > 0)
        assertTrue("Expected non-zero DELAY_DECISION decisions ($delayCount)", delayCount > 0)
        assertTrue("Expected non-zero DELOAD decisions ($deloadCount)", deloadCount > 0)
    }

    @Test
    fun identicalInputsProduceByteForByteReproducibleDecisions() {
        val ex = SeedData.defaultExercises().first { it.name == "Super Horizontal Multi Press" }.copy(id = 1L)
        val exMap = mapOf(1L to ex)
        val day = TrainingDayEntity(id = 1L, mesocycleId = 1L, dayOfWeek = 0, name = "Push")
        val planned = PlannedExerciseEntity(1L, 1L, 1L, 0, targetSets = 3, targetRepMin = 8, targetRepMax = 12, targetRir = 2, targetWeightKg = 60.0)
        val sessions = (1..4).map { s ->
            WorkoutSessionEntity(s.toLong(), 1L, 1L, "Push $s", startedAtMillis = baseNow - (5 - s) * 3L * dayMs, isCompleted = true, perceivedFatigue = 2)
        }
        val logs = sessions.flatMapIndexed { sIdx, s ->
            (1..3).map { sn ->
                SetLogEntity(
                    id = (sIdx * 10 + sn).toLong(),
                    sessionId = s.id,
                    exerciseId = 1L,
                    setNumber = sn,
                    weightKg = 60.0,
                    reps = 12,
                    rir = 2,
                    executionQuality = 4,
                    isCompleted = true,
                    completedAtMillis = s.startedAtMillis + sn * 60_000L
                )
            }
        }
        val dq = DataQualityEngine.audit(sessions, logs, exMap, mapOf(1L to listOf(planned)), emptyList(), baseNow)
        val vol = VolumeEngine.computeWeeklyVolume(logs, exMap, emptyMap(), 0.5, baseNow)
        val rec = RecoveryEngine.estimateRecovery(logs, exMap, baseNow)
        val interf = InterferenceEngine.analyzeWeekly(listOf(day), mapOf(1L to listOf(planned)), exMap)

        val run1 = MasterDecisionEngine.evaluateProgram(null, listOf(day), listOf(planned), exMap, sessions, logs, setOf("MACHINE"), vol, rec, dq, interf, nowMillis = baseNow)
        val run2 = MasterDecisionEngine.evaluateProgram(null, listOf(day), listOf(planned), exMap, sessions, logs, setOf("MACHINE"), vol, rec, dq, interf, nowMillis = baseNow)

        assertEquals(run1.size, run2.size)
        assertEquals(run1.first().decision, run2.first().decision)
        assertEquals(run1.first().audit, run2.first().audit)
    }

    @Test
    fun outcomeVerificationRequiresTwoCleanSessionsAndDuplicateAndMeasurementValidationWork() {
        val ex = SeedData.defaultExercises().first { it.name == "Lat Pulldown" }.copy(id = 7L)
        val exMap = mapOf(7L to ex)

        // Duplicate session + suspicious waist fluctuation (> 8cm in 24h)
        val s1 = WorkoutSessionEntity(1L, 1L, 1L, "Back Day", startedAtMillis = baseNow - 5 * dayMs, isCompleted = true)
        val sDup = WorkoutSessionEntity(2L, 1L, 1L, "Back Day", startedAtMillis = baseNow - 5 * dayMs + 10 * 60_000L, isCompleted = true)
        val sets = listOf(
            SetLogEntity(1L, 1L, 7L, 0, 1, SetType.WORKING.name, 55.0, 10, 2, 4, isCompleted = true, completedAtMillis = s1.startedAtMillis + 60_000L),
            SetLogEntity(2L, 2L, 7L, 0, 1, SetType.WORKING.name, 55.0, 10, 2, 4, isCompleted = true, completedAtMillis = sDup.startedAtMillis + 60_000L)
        )
        val meas = listOf(
            BodyMeasurementEntity(id = 1L, recordedAtMillis = baseNow - 2 * dayMs, waistCm = 80.0),
            BodyMeasurementEntity(id = 2L, recordedAtMillis = baseNow - 1 * dayMs, waistCm = 91.0)
        )
        val dq = DataQualityEngine.audit(listOf(s1, sDup), sets, exMap, emptyMap(), meas, baseNow)
        assertTrue("Duplicate session should be flagged", 2L in dq.incompleteSessionIds)
        assertTrue("Measurement jump should be flagged", dq.issues.any { it.type == com.example.domain.DataIssueType.MEASUREMENT_ANOMALY })

        // Outcome verification: 1 session -> INCONCLUSIVE_SINGLE_SESSION; 2 improving sessions -> VALIDATED
        val audit = DecisionAuditEntity(
            id = 1L,
            decisionId = 1L,
            exerciseId = 7L,
            muscleGroup = ex.primaryMuscle,
            createdAtMillis = baseNow - 10 * dayMs,
            arbitrationOutcome = ArbitrationOutcome.APPROVE_PROGRESSION.name,
            baselineE1rmKg = 73.3,
            baselineAvgQuality = 4.0
        )
        val onePostSet = listOf(
            SetLogEntity(10L, 10L, 7L, 0, 1, SetType.WORKING.name, 57.5, 10, 2, 4, isCompleted = true, completedAtMillis = baseNow - 4 * dayMs)
        )
        val oneRes = OutcomeVerificationEngine.verifyAudits(listOf(audit), onePostSet, DataQualityEngine.empty(), baseNow)
        assertEquals(OutcomeStatus.INCONCLUSIVE_SINGLE_SESSION.name, oneRes.first().outcomeStatus)

        val twoPostSets = onePostSet + SetLogEntity(
            11L, 11L, 7L, 0, 1, SetType.WORKING.name, 60.0, 10, 2, 4, isCompleted = true, completedAtMillis = baseNow - 1 * dayMs
        )
        val twoRes = OutcomeVerificationEngine.verifyAudits(listOf(audit), twoPostSets, DataQualityEngine.empty(), baseNow)
        assertEquals(OutcomeStatus.VALIDATED.name, twoRes.first().outcomeStatus)

        // Regularized response learning profile shrinkage check
        val profiles = ResponseLearningEngine.buildProfiles(twoPostSets, exMap, DataQualityEngine.empty(), twoRes)
        assertTrue(profiles.isNotEmpty())
        assertTrue("Shrinkage weight with 2 sessions must be < 0.5", profiles.first().shrinkageWeight < 0.5)

        // AutonomousPolicy strict rejection check
        val (swapAuto, _) = AutonomousPolicy.evaluateEligibility(
            decisionType = DecisionType.EXERCISE_SWAP,
            interventionConfidence = ConfidenceLevel.VERY_HIGH,
            dataReliability = ConfidenceLevel.VERY_HIGH,
            isOriginalImmutableProgram = false,
            autonomousModeEnabled = true,
            protectOriginalProgram = false
        )
        assertFalse("EXERCISE_SWAP must never execute autonomously", swapAuto)
    }

    @Test
    fun customSecondaryMuscleMapRecalculatesVolumeEngineImmediately() {
        val baseEx = SeedData.defaultExercises()
            .first { it.name == "Super Horizontal Multi Press" }
            .copy(id = 42L)
        val logs = (1..4).map { sn ->
            SetLogEntity(
                id = sn.toLong(),
                sessionId = 1L,
                exerciseId = 42L,
                exerciseOrder = 0,
                setNumber = sn,
                setType = SetType.WORKING.name,
                weightKg = 60.0,
                reps = 10,
                rir = 2,
                executionQuality = 4,
                isCompleted = true,
                completedAtMillis = baseNow - 2 * dayMs + sn * 60_000L
            )
        }
        val indirectScale = 0.5
        val baselineVol = VolumeEngine.computeWeeklyVolume(
            setLogs = logs,
            exercisesById = mapOf(42L to baseEx),
            targetsByMuscle = emptyMap(),
            indirectScale = indirectScale,
            nowMillis = baseNow
        ).associateBy { it.muscle }

        val customEx = baseEx.copy(secondaryMusclesEncoded = "TRICEPS:0.80|LATERAL_DELTS:0.35")
        val customVol = VolumeEngine.computeWeeklyVolume(
            setLogs = logs,
            exercisesById = mapOf(42L to customEx),
            targetsByMuscle = emptyMap(),
            indirectScale = indirectScale,
            nowMillis = baseNow
        ).associateBy { it.muscle }

        val tricepIndirect = customVol[com.example.data.model.MuscleGroup.TRICEPS]?.indirectSets ?: 0.0
        val latDeltIndirect = customVol[com.example.data.model.MuscleGroup.LATERAL_DELTS]?.indirectSets ?: 0.0
        val frontDeltIndirect = customVol[com.example.data.model.MuscleGroup.FRONT_DELTS]?.indirectSets ?: 0.0

        val scaleRatio = indirectScale / 0.5
        assertEquals(4 * 0.80 * scaleRatio, tricepIndirect, 0.001)
        assertEquals(4 * 0.35 * scaleRatio, latDeltIndirect, 0.001)
        assertEquals(0.0, frontDeltIndirect, 0.001)
        assertTrue(
            "Updated triceps weight (0.80) should exceed default indirect sets",
            tricepIndirect > (baselineVol[com.example.data.model.MuscleGroup.TRICEPS]?.indirectSets ?: 0.0)
        )
    }

    @Test
    fun outcomeAccuracySummaryCountsAndAvoidsFakeZeroWhenUnverified() {
        val pendingOnly = listOf(
            DecisionAuditEntity(id = 1L, decisionId = 1L, exerciseId = 1L, outcomeStatus = OutcomeStatus.PENDING_VERIFICATION.name),
            DecisionAuditEntity(id = 2L, decisionId = 2L, exerciseId = 2L, outcomeStatus = OutcomeStatus.INCONCLUSIVE_SINGLE_SESSION.name)
        )
        val unverifiedSummary = OutcomeVerificationEngine.summarize(pendingOnly)
        assertEquals(2, unverifiedSummary.totalTracked)
        assertEquals(0, unverifiedSummary.verifiedCount)
        assertEquals(1, unverifiedSummary.pendingCount)
        assertEquals(1, unverifiedSummary.inconclusiveSingleCount)
        assertEquals(null, unverifiedSummary.validationRatePct)
        assertEquals(null, unverifiedSummary.avgRealizedE1rmDeltaPct)

        val baselineTs = baseNow - 14 * dayMs
        val mixed = listOf(
            DecisionAuditEntity(id = 1L, decisionId = 1L, exerciseId = 1L, createdAtMillis = baselineTs, baselineE1rmKg = 100.0, outcomeStatus = OutcomeStatus.VALIDATED.name),
            DecisionAuditEntity(id = 2L, decisionId = 2L, exerciseId = 2L, createdAtMillis = baselineTs, baselineE1rmKg = 100.0, outcomeStatus = OutcomeStatus.PARTIAL.name),
            DecisionAuditEntity(id = 3L, decisionId = 3L, exerciseId = 3L, createdAtMillis = baselineTs, baselineE1rmKg = 100.0, outcomeStatus = OutcomeStatus.UNDERPERFORMED.name),
            DecisionAuditEntity(id = 4L, decisionId = 4L, exerciseId = 4L, createdAtMillis = baselineTs, outcomeStatus = OutcomeStatus.REVERTED.name),
            DecisionAuditEntity(id = 5L, decisionId = 5L, exerciseId = 5L, createdAtMillis = baselineTs, outcomeStatus = OutcomeStatus.PENDING_VERIFICATION.name),
            DecisionAuditEntity(id = 6L, decisionId = 6L, exerciseId = 6L, createdAtMillis = baselineTs, outcomeStatus = OutcomeStatus.INCONCLUSIVE_SINGLE_SESSION.name)
        )
        // Two clean post-decision sessions for exercise 1 (e1RM ~ 105kg from 105kg x 1)
        val postSets = listOf(
            SetLogEntity(id = 1L, sessionId = 10L, exerciseId = 1L, setNumber = 1, weightKg = 100.0, reps = 1, rir = 1, executionQuality = 4, isCompleted = true, completedAtMillis = baseNow - 6 * dayMs),
            SetLogEntity(id = 2L, sessionId = 11L, exerciseId = 1L, setNumber = 1, weightKg = 105.0, reps = 1, rir = 1, executionQuality = 4, isCompleted = true, completedAtMillis = baseNow - 2 * dayMs)
        )
        val summary = OutcomeVerificationEngine.summarize(mixed, postSets, DataQualityEngine.empty())
        assertEquals(6, summary.totalTracked)
        assertEquals(3, summary.verifiedCount)
        assertEquals(1, summary.validatedCount)
        assertEquals(1, summary.partialCount)
        assertEquals(1, summary.underperformedCount)
        assertEquals(1, summary.revertedCount)
        assertEquals(1, summary.pendingCount)
        assertEquals(1, summary.inconclusiveSingleCount)
        assertEquals(50.0, summary.validationRatePct!!, 0.001)
        assertEquals(5.0, summary.avgRealizedE1rmDeltaPct!!, 0.1)
    }
}

