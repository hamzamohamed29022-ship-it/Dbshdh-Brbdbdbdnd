package com.example

import com.example.data.backup.BackupExportManager
import com.example.data.backup.FullBackupArchive
import com.example.data.local.BodyMeasurementEntity
import com.example.data.local.ExerciseEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.SetLogEntity
import com.example.data.local.TrainingDayEntity
import com.example.data.model.EquipmentType
import com.example.data.model.MechanicsType
import com.example.data.model.MovementPattern
import com.example.data.model.MuscleGroup
import com.example.data.model.SetType
import com.example.data.model.WeightUnit
import com.example.domain.HypertrophyMath
import com.example.domain.OverlapEngine
import com.example.domain.ProgressionEngine
import com.example.domain.RecoveryEngine
import com.example.domain.VTaperEngine
import com.example.domain.VolumeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HypertrophyEnginesTest {

    private val bench = ExerciseEntity(
        id = 1,
        name = "Barbell Bench Press",
        primaryMuscle = MuscleGroup.CHEST.name,
        secondaryMusclesEncoded = "${MuscleGroup.TRICEPS.name}:0.5|${MuscleGroup.FRONT_DELTS.name}:0.5",
        movementPattern = MovementPattern.HORIZONTAL_PUSH.name,
        mechanicsType = MechanicsType.COMPOUND.name,
        requiredEquipmentEncoded = EquipmentType.BARBELL.name,
        substituteGroup = "h_push_flat",
        axialFatigueFactor = 1.25,
        defaultRepMin = 6,
        defaultRepMax = 10,
        weightIncrementKg = 2.5
    )

    private val machineChest = ExerciseEntity(
        id = 2,
        name = "Machine Chest Press",
        primaryMuscle = MuscleGroup.CHEST.name,
        secondaryMusclesEncoded = "${MuscleGroup.TRICEPS.name}:0.5",
        movementPattern = MovementPattern.HORIZONTAL_PUSH.name,
        mechanicsType = MechanicsType.COMPOUND.name,
        requiredEquipmentEncoded = EquipmentType.MACHINE.name,
        substituteGroup = "h_push_flat",
        axialFatigueFactor = 0.85,
        defaultRepMin = 8,
        defaultRepMax = 12,
        weightIncrementKg = 2.5
    )

    @Test
    fun estimateOneRepMaxAndRounding() {
        val e1rm = HypertrophyMath.estimateOneRepMaxKg(100.0, 10)
        assertEquals(133.33, e1rm, 0.1)
        assertEquals(102.5, HypertrophyMath.roundToIncrement(101.9, 2.5), 0.001)
    }

    @Test
    fun volumeEngineCountsDirectAndIndirectFractionalSets() {
        val now = 10_000_000_000L
        val logs = (1..4).map { idx ->
            SetLogEntity(
                id = idx.toLong(),
                sessionId = 1,
                exerciseId = bench.id,
                setNumber = idx,
                setType = SetType.WORKING.name,
                weightKg = 80.0,
                reps = 10,
                rir = 2,
                isCompleted = true,
                completedAtMillis = now - 3600_000L
            )
        }
        val reports = VolumeEngine.computeWeeklyVolume(
            setLogs = logs,
            exercisesById = mapOf(bench.id to bench),
            targetsByMuscle = emptyMap(),
            indirectScale = 0.5,
            nowMillis = now
        )
        val chest = reports.first { it.muscle == MuscleGroup.CHEST }
        val triceps = reports.first { it.muscle == MuscleGroup.TRICEPS }
        assertEquals(4.0, chest.directSets, 0.001)
        assertEquals(2.0, triceps.indirectSets, 0.001)
    }

    @Test
    fun recoveryDecaysOverTime() {
        val now = 10_000_000_000L
        val recentSet = SetLogEntity(1, 1, bench.id, 0, 1, SetType.WORKING.name, 90.0, 8, rir = 0, isCompleted = true, completedAtMillis = now - 2L * 3600_000L)
        val oldSet = SetLogEntity(2, 1, bench.id, 0, 1, SetType.WORKING.name, 90.0, 8, rir = 0, isCompleted = true, completedAtMillis = now - 96L * 3600_000L)

        val recentState = RecoveryEngine.estimateRecovery(listOf(recentSet), mapOf(bench.id to bench), now)
        val oldState = RecoveryEngine.estimateRecovery(listOf(oldSet), mapOf(bench.id to bench), now)
        val chestRecent = recentState.muscleStates.first { it.muscle == MuscleGroup.CHEST }
        val chestOld = oldState.muscleStates.first { it.muscle == MuscleGroup.CHEST }
        assertTrue(chestOld.readinessPercent > chestRecent.readinessPercent)
    }

    @Test
    fun overlapDetectsConsecutiveDirectChestDays() {
        val d0 = TrainingDayEntity(id = 1, mesocycleId = 1, dayOfWeek = 0, name = "Push A")
        val d1 = TrainingDayEntity(id = 2, mesocycleId = 1, dayOfWeek = 1, name = "Push B")
        val p0 = listOf(PlannedExerciseEntity(1, 1, bench.id, 0, targetSets = 5))
        val p1 = listOf(PlannedExerciseEntity(2, 2, machineChest.id, 0, targetSets = 5))

        val conflicts = OverlapEngine.analyzeWeeklyOverlap(
            trainingDays = listOf(d0, d1),
            plannedExercisesByDayId = mapOf(1L to p0, 2L to p1),
            exercisesById = mapOf(bench.id to bench, machineChest.id to machineChest)
        )
        assertTrue(conflicts.any { it.muscle == MuscleGroup.CHEST && it.directOverlap })
    }

    @Test
    fun progressionEngineRecommendsLoadIncreaseAndSubstitutions() {
        val subs = ProgressionEngine.findBestSubstitutions(
            source = bench,
            allExercises = listOf(bench, machineChest),
            availableEquipment = setOf(EquipmentType.MACHINE.name),
            excludeId = bench.id
        )
        assertEquals(1, subs.size)
        assertEquals(machineChest.id, subs.first().candidate.id)
    }

    @Test
    fun vTaperComputesRatiosAndBackupRoundTrips() {
        val m1 = BodyMeasurementEntity(id = 1, recordedAtMillis = 1000L, shouldersCm = 124.0, chestCm = 104.0, waistCm = 80.0, leftArmCm = 38.0, rightArmCm = 38.5)
        val vTaper = VTaperEngine.analyze(listOf(m1), emptyList(), targetRatio = 1.618)
        assertEquals(1.55, vTaper.latestShoulderToWaist ?: 0.0, 0.01)
        assertEquals(0.5, vTaper.armSymmetryDeltaCm ?: 0.0, 0.01)

        val archive = FullBackupArchive(exercises = listOf(bench, machineChest), measurements = listOf(m1))
        val json = BackupExportManager.encodeBackupJson(archive)
        val decoded = BackupExportManager.decodeBackupJson(json).getOrNull()
        assertNotNull(decoded)
        assertEquals(2, decoded!!.exercises.size)

        val csv = BackupExportManager.buildMeasurementsCsv(listOf(m1), WeightUnit.KG)
        assertTrue(csv.contains("shoulder_waist_ratio"))
        assertTrue(csv.contains("124.00"))
    }

    @Test
    fun personalEquipmentAndLibraryPreloadMatchesSpec() {
        val equipment = com.example.data.seed.SeedData.defaultEquipment()
            .associate { it.equipmentType to it.isAvailable }
        assertTrue(equipment[EquipmentType.MACHINE.name] == true)
        assertTrue(equipment[EquipmentType.CABLE.name] == true)
        assertTrue(equipment[EquipmentType.DUMBBELL.name] == true)
        assertTrue(equipment[EquipmentType.SMITH_MACHINE.name] == true)
        assertTrue(equipment[EquipmentType.BODYWEIGHT.name] == true)
        assertEquals(false, equipment[EquipmentType.BARBELL.name])
        assertEquals(false, equipment[EquipmentType.BENCH.name])
        assertEquals(false, equipment[EquipmentType.PULLUP_BAR.name])
        assertEquals(false, equipment[EquipmentType.DIP_BARS.name])

        val names = com.example.data.seed.SeedData.defaultExercises().map { it.name }.toSet()
        val requiredUserLibrary = listOf(
            "Super Horizontal Multi Press", "Incline Chest Press Circular", "Super Vertical Chest Press",
            "Super Declined Chest Press", "Power Smith Machine Dual System", "Power Smith Dual System Upper",
            "Pec Fly Machine", "Chest Fly Machine", "Super Lower Chest Flight Machine", "Pectoral Machine",
            "Super Low Row", "Super High Row", "Super Rowing", "Super Power Row", "Panatta T-Bar Row",
            "Standing T-Bar Row", "Shoulder Press Machine", "Standing Multi Flight Lateral Raise",
            "Standing Multi Flight Front Raise", "Curling Machine", "Alternate Curling Machine",
            "Cable Triceps Pushdown", "Cable Triceps Rope Pushdown", "Cable Overhead Triceps Extension",
            "Cable Reverse Curl", "Dumbbell Hammer Curl", "Abdominal Crunch", "Upper Abdominal",
            "Total Core Crunch Machine", "Lat Pulldown", "Cable Row", "Cable Lateral Raise",
            "Cable Rear Delt Reverse Fly", "Cable Face Pull"
        )
        requiredUserLibrary.forEach { expected ->
            assertTrue("Missing user library exercise: $expected", expected in names)
        }
    }

    @Test
    fun exactFiveDayPersonalProgramSeedIntegrity() = kotlinx.coroutines.runBlocking {
        val fakeDao = InMemoryHypertrophyDao()
        com.example.data.seed.SeedData.ensureBaseSeeded(fakeDao)

        val mesos = fakeDao.getMesocyclesOnce()
        assertEquals(1, mesos.size)
        assertEquals("Personal 5-Day Upper-Body", mesos.first().name)
        assertTrue(mesos.first().isActive)

        val days = fakeDao.getTrainingDaysOnce(mesos.first().id).sortedBy { it.dayOfWeek }
        assertEquals(7, days.size)
        assertEquals(listOf(false, false, true, false, false, false, true), days.map { it.isRestDay })

        val exById = fakeDao.getAllExercisesOnce().associateBy { it.id }
        fun specsFor(dow: Int): List<Triple<String, Pair<Int, Int>, Pair<Int, String>>> {
            val dayId = days[dow].id
            return fakeDao.plannedExercises
                .filter { it.trainingDayId == dayId }
                .sortedBy { it.sortOrder }
                .map {
                    Triple(
                        exById[it.exerciseId]?.name ?: "",
                        it.targetSets to it.restSeconds,
                        it.targetRepMin to it.notes
                    )
                }
        }

        val w1 = specsFor(0)
        assertEquals(
            listOf(
                Triple("Super Horizontal Multi Press", 3 to 180, 8 to ""),
                Triple("Incline Chest Press Circular", 3 to 150, 8 to ""),
                Triple("Shoulder Press Machine", 3 to 180, 8 to ""),
                Triple("Pec Fly Machine", 4 to 90, 8 to ""),
                Triple("Standing Multi Flight Lateral Raise", 3 to 90, 8 to "Perform a drop set on the final lateral raise set."),
                Triple("Cable Triceps Pushdown", 4 to 90, 8 to ""),
                Triple("Abdominal Crunch", 3 to 60, 8 to "")
            ),
            w1
        )
        val w2 = specsFor(1)
        assertEquals(
            listOf(
                Triple("Lat Pulldown", 3 to 180, 8 to ""),
                Triple("Super Low Row", 2 to 150, 8 to ""),
                Triple("Panatta T-Bar Row", 3 to 180, 8 to ""),
                Triple("Super High Row", 2 to 150, 8 to ""),
                Triple("Cable Rear Delt Reverse Fly", 4 to 90, 8 to ""),
                Triple("Curling Machine", 3 to 90, 8 to ""),
                Triple("Upper Abdominal", 3 to 60, 8 to "")
            ),
            w2
        )
        val w3 = specsFor(3)
        assertEquals(
            listOf(
                Triple("Shoulder Press Machine", 3 to 180, 8 to ""),
                Triple("Standing Multi Flight Lateral Raise", 4 to 90, 8 to "Perform a drop set on the final lateral raise set."),
                Triple("Cable Rear Delt Reverse Fly", 3 to 90, 8 to ""),
                Triple("Alternate Curling Machine", 4 to 90, 8 to ""),
                Triple("Cable Overhead Triceps Extension", 3 to 90, 8 to ""),
                Triple("Cable Reverse Curl", 3 to 90, 8 to ""),
                Triple("Total Core Crunch Machine", 3 to 60, 8 to "")
            ),
            w3
        )
        val w4 = specsFor(4)
        assertEquals(
            listOf(
                Triple("Super Vertical Chest Press", 3 to 180, 8 to ""),
                Triple("Chest Fly Machine", 4 to 90, 8 to ""),
                Triple("Lat Pulldown", 3 to 180, 8 to ""),
                Triple("Super Power Row", 2 to 150, 8 to ""),
                Triple("Cable Lateral Raise", 4 to 90, 8 to "Perform a drop set on the final lateral raise set."),
                Triple("Cable Rear Delt Reverse Fly", 3 to 90, 8 to ""),
                Triple("Abdominal Crunch", 3 to 60, 8 to "")
            ),
            w4
        )
        val w5 = specsFor(5)
        assertEquals(
            listOf(
                Triple("Power Smith Dual System Upper", 3 to 150, 8 to ""),
                Triple("Super Rowing", 3 to 150, 8 to ""),
                Triple("Cable Row", 2 to 150, 8 to ""),
                Triple("Cable Face Pull", 3 to 90, 8 to ""),
                Triple("Standing Multi Flight Front Raise", 4 to 90, 8 to ""),
                Triple("Dumbbell Hammer Curl", 3 to 90, 8 to ""),
                Triple("Cable Triceps Rope Pushdown", 4 to 90, 8 to "")
            ),
            w5
        )
        fakeDao.plannedExercises.forEach { p ->
            assertEquals("Rep max should be 12 for ${exById[p.exerciseId]?.name}", 12, p.targetRepMax)
        }
    }

    @Test
    fun thousandSyntheticScenariosHoldAllSafetyInvariants() {
        val rng = java.util.Random(42L)
        val exercises = com.example.data.seed.SeedData.defaultExercises()
            .mapIndexed { idx, ex -> ex.copy(id = (idx + 1).toLong()) }
        val exById = exercises.associateBy { it.id }
        val ownedGear = com.example.data.seed.SeedData.defaultEquipment()
            .filter { it.isAvailable }
            .map { it.equipmentType }
            .toSet()
        val now = 20_000_000_000L

        repeat(1200) { scenarioIdx ->
            val isDeload = scenarioIdx % 10 == 0
            val forcePoorQuality = scenarioIdx % 7 == 0
            val subsetSize = 1 + rng.nextInt(5)
            val chosen = exercises.shuffled(rng).take(subsetSize)
            val planned = chosen.mapIndexed { idx, ex ->
                PlannedExerciseEntity(
                    id = (idx + 1).toLong(),
                    trainingDayId = 1L,
                    exerciseId = ex.id,
                    sortOrder = idx,
                    targetSets = 2 + rng.nextInt(4),
                    targetRepMin = 8,
                    targetRepMax = 12,
                    targetRir = 1 + rng.nextInt(2),
                    targetWeightKg = 20.0 + rng.nextInt(80),
                    restSeconds = ex.defaultRestSeconds
                )
            }
            val logs = mutableListOf<SetLogEntity>()
            var nextLogId = 1L
            val sessionCount = 1 + rng.nextInt(4)
            chosen.forEach { ex ->
                for (sIdx in 0 until sessionCount) {
                    val ts = now - ((sessionCount - sIdx) * 48L + rng.nextInt(24)) * 3600_000L
                    val setCount = 2 + rng.nextInt(3)
                    for (setNum in 1..setCount) {
                        val quality = if (forcePoorQuality) 1 + rng.nextInt(2) else 1 + rng.nextInt(5)
                        val weight = (10.0 + rng.nextDouble() * 110.0)
                        val reps = 5 + rng.nextInt(12)
                        val rir = rng.nextInt(5)
                        val e1rm = HypertrophyMath.estimateOneRepMaxKg(weight, reps)
                        assertTrue("e1RM invalid", !e1rm.isNaN() && !e1rm.isInfinite() && e1rm >= 0.0)
                        logs.add(
                            SetLogEntity(
                                id = nextLogId++,
                                sessionId = (sIdx + 1).toLong(),
                                exerciseId = ex.id,
                                setNumber = setNum,
                                setType = if (rng.nextInt(10) == 0) SetType.WARMUP.name else SetType.WORKING.name,
                                weightKg = weight,
                                reps = reps,
                                rir = rir,
                                executionQuality = quality,
                                isCompleted = true,
                                completedAtMillis = ts + setNum * 60_000L
                            )
                        )
                    }
                }
            }

            val volume = VolumeEngine.computeWeeklyVolume(logs, exById, emptyMap(), 0.5, now)
            volume.forEach { v ->
                assertTrue("Direct sets invalid", !v.directSets.isNaN() && v.directSets >= 0.0)
                assertTrue("Indirect sets invalid", !v.indirectSets.isNaN() && v.indirectSets >= 0.0)
                assertTrue("Total effective sets invalid", !v.totalEffectiveSets.isNaN() && v.totalEffectiveSets >= 0.0)
            }

            val recovery = RecoveryEngine.estimateRecovery(logs, exById, now)
            assertTrue(recovery.systemicReadinessPercent in 0..100)
            recovery.muscleStates.forEach { m ->
                assertTrue("Readiness out of bounds: ${m.readinessPercent}", m.readinessPercent in 0..100)
                assertTrue("Hours to ready negative", m.estimatedHoursToReady >= 0)
            }

            val meso = com.example.data.local.MesocycleEntity(
                id = 1L,
                name = "Test",
                totalWeeks = 6,
                currentWeek = if (isDeload) 6 else 2,
                deloadWeek = 6,
                isActive = true
            )
            val decisions = ProgressionEngine.generateDecisionsForProgram(
                mesocycle = meso,
                plannedExercises = planned,
                exercisesById = exById,
                allSetLogs = logs,
                availableEquipment = ownedGear,
                volumeReports = volume,
                recovery = recovery
            )
            decisions.forEach { d ->
                if (isDeload || forcePoorQuality) {
                    assertTrue(
                        "Unsafe LOAD_INCREASE emitted (deload=$isDeload, poorQuality=$forcePoorQuality)",
                        d.decisionType != com.example.data.model.DecisionType.LOAD_INCREASE.name
                    )
                }
                if (d.decisionType == com.example.data.model.DecisionType.EXERCISE_SWAP.name) {
                    val candidate = exById[d.proposedSwapExerciseId]
                    assertNotNull("Swap candidate missing", candidate)
                    val req = candidate!!.requiredEquipment()
                    assertTrue(
                        "Swap recommended unavailable equipment: ${candidate.name} requires $req",
                        req.isEmpty() || req.all { it in ownedGear }
                    )
                }
            }
        }
    }

    @Test
    fun unilateralAsymmetryBlocksLoadIncrease() {
        val altCurl = ExerciseEntity(
            id = 50,
            name = "Alternate Curling Machine",
            primaryMuscle = MuscleGroup.BICEPS.name,
            movementPattern = MovementPattern.ARM_FLEXION.name,
            mechanicsType = MechanicsType.ISOLATION.name,
            requiredEquipmentEncoded = EquipmentType.MACHINE.name,
            substituteGroup = "bicep_curl",
            isUnilateral = true,
            weightIncrementKg = 2.5,
            microplateStepKg = 1.25
        )
        val planned = PlannedExerciseEntity(id = 10, trainingDayId = 1, exerciseId = altCurl.id, sortOrder = 0, targetSets = 3, targetRepMin = 8, targetRepMax = 12, targetRir = 2, targetWeightKg = 25.0)
        val asymmetricSets = (1..3).map { s ->
            SetLogEntity(
                id = s.toLong(), sessionId = 1L, exerciseId = altCurl.id, setNumber = s,
                weightKg = 25.0, reps = 10, rir = 2, executionQuality = 4, isCompleted = true,
                leftWeightKg = 25.0, rightWeightKg = 25.0, leftReps = 10, rightReps = 12,
                completedAtMillis = 10_000_000_000L + s * 60_000L
            )
        }
        val balancedSets = (1..3).map { s ->
            SetLogEntity(
                id = s.toLong(), sessionId = 2L, exerciseId = altCurl.id, setNumber = s,
                weightKg = 25.0, reps = 12, rir = 2, executionQuality = 4, isCompleted = true,
                leftWeightKg = 25.0, rightWeightKg = 25.0, leftReps = 12, rightReps = 12,
                completedAtMillis = 10_000_000_000L + s * 60_000L
            )
        }
        val rec = RecoveryEngine.estimateRecovery(balancedSets, mapOf(altCurl.id to altCurl), 10_000_000_000L)
        val asymDecisions = ProgressionEngine.generateDecisionsForProgram(
            mesocycle = null, plannedExercises = listOf(planned), exercisesById = mapOf(altCurl.id to altCurl),
            allSetLogs = asymmetricSets, availableEquipment = setOf(EquipmentType.MACHINE.name),
            volumeReports = emptyList(), recovery = rec
        )
        assertTrue("Asymmetry must block LOAD_INCREASE", asymDecisions.none { it.decisionType == com.example.data.model.DecisionType.LOAD_INCREASE.name })

        val balDecisions = ProgressionEngine.generateDecisionsForProgram(
            mesocycle = null, plannedExercises = listOf(planned), exercisesById = mapOf(altCurl.id to altCurl),
            allSetLogs = balancedSets, availableEquipment = setOf(EquipmentType.MACHINE.name),
            volumeReports = emptyList(), recovery = rec
        )
        val inc = balDecisions.firstOrNull { it.decisionType == com.example.data.model.DecisionType.LOAD_INCREASE.name }
        assertNotNull("Balanced top-range sets should progress load", inc)
        assertEquals("Should use calibrated 1.25 kg microplate step", 26.25, inc!!.proposedWeightKg ?: 0.0, 0.001)
    }

    @Test
    fun gripFatigueEngineAdjustsForStrapsAndSuppressesFalsePlateauSwap() {
        val panattaRow = ExerciseEntity(
            id = 60, name = "Panatta T-Bar Row", primaryMuscle = MuscleGroup.UPPER_BACK.name,
            movementPattern = MovementPattern.HORIZONTAL_PULL.name, mechanicsType = MechanicsType.COMPOUND.name,
            requiredEquipmentEncoded = EquipmentType.MACHINE.name, substituteGroup = "h_pull_upper",
            weightIncrementKg = 2.5, microplateStepKg = 1.25
        )
        val altRow = panattaRow.copy(id = 61, name = "Super Rowing")
        val exMap = mapOf(panattaRow.id to panattaRow, altRow.id to altRow)

        val bareSets = (1..4).map { s ->
            SetLogEntity(id = s.toLong(), sessionId = 1L, exerciseId = panattaRow.id, setNumber = s, weightKg = 60.0, reps = 10, rir = 1, executionQuality = 4, isCompleted = true, usedStraps = false)
        }
        val strapSets = bareSets.map { it.copy(usedStraps = true) }
        val bareGrip = com.example.domain.GripFatigueEngine.estimateSessionGripFatigue(bareSets, exMap)
        val strapGrip = com.example.domain.GripFatigueEngine.estimateSessionGripFatigue(strapSets, exMap)
        assertTrue("Straps should sharply lower grip fatigue (${strapGrip.fatiguePercent} < ${bareGrip.fatiguePercent})", strapGrip.fatiguePercent < bareGrip.fatiguePercent)

        // 3 flat sessions marked gripLimited -> must NOT emit EXERCISE_SWAP
        val now = 30_000_000_000L
        val stalledGripSets = (1..3).flatMap { sess ->
            (1..3).map { s ->
                SetLogEntity(
                    id = (sess * 10 + s).toLong(), sessionId = sess.toLong(), exerciseId = panattaRow.id,
                    setNumber = s, weightKg = 60.0, reps = 10, rir = 1, executionQuality = 4,
                    isCompleted = true, usedStraps = false, gripLimited = true,
                    completedAtMillis = now - (4 - sess) * 48L * 3600_000L
                )
            }
        }
        val planned = PlannedExerciseEntity(id = 20, trainingDayId = 1, exerciseId = panattaRow.id, sortOrder = 0, targetSets = 3, targetRepMin = 8, targetRepMax = 12, targetRir = 2, targetWeightKg = 60.0)
        val decisions = ProgressionEngine.generateDecisionsForProgram(
            mesocycle = null, plannedExercises = listOf(planned), exercisesById = exMap,
            allSetLogs = stalledGripSets, availableEquipment = setOf(EquipmentType.MACHINE.name),
            volumeReports = emptyList(), recovery = RecoveryEngine.estimateRecovery(stalledGripSets, exMap, now)
        )
        assertTrue("Grip-limited pull must not recommend swapping back exercise", decisions.none { it.decisionType == com.example.data.model.DecisionType.EXERCISE_SWAP.name })
        assertTrue("Should suggest using straps", decisions.any { it.title.contains("Grip limited", ignoreCase = true) })
    }

    @Test
    fun calibratedMicroloadingAndVisualPhotoRatio() {
        val panatta = com.example.data.seed.SeedData.defaultExercises().first { it.name == "Panatta T-Bar Row" }
        assertEquals(1.25, panatta.effectiveStepKg(), 0.001)
        assertTrue(panatta.isUnilateral)

        val cableRow = com.example.data.seed.SeedData.defaultExercises().first { it.name == "Cable Row" }
        assertEquals(2.5, cableRow.effectiveStepKg(), 0.001)

        val photo = com.example.data.local.ProgressPhotoEntity(
            filePath = "/tmp/sample.jpg",
            angleTag = "FRONT",
            shoulderSpanNormalized = 0.64,
            waistSpanNormalized = 0.40
        )
        assertEquals(1.60, photo.visualShoulderToWaistRatio() ?: 0.0, 0.001)
    }

    @Test
    fun dataQualityDetectsIllogicalOutliersAndIncompleteSessions() {
        val now = 50_000_000_000L
        val exMap = mapOf(machineChest.id to machineChest)
        val planned = listOf(PlannedExerciseEntity(id = 1, trainingDayId = 10, exerciseId = machineChest.id, sortOrder = 0, targetSets = 6))

        val normalSession = com.example.data.local.WorkoutSessionEntity(
            id = 1, trainingDayId = 10, title = "Day 1", startedAtMillis = now - 3 * 3600_000L, isCompleted = true
        )
        val partialSession = com.example.data.local.WorkoutSessionEntity(
            id = 2, trainingDayId = 10, title = "Day 2", startedAtMillis = now - 2 * 3600_000L, isCompleted = true
        )
        val staleOpenSession = com.example.data.local.WorkoutSessionEntity(
            id = 3, trainingDayId = null, title = "Open", startedAtMillis = now - 10 * 3600_000L, isCompleted = false
        )
        val emptyCompletedSession = com.example.data.local.WorkoutSessionEntity(
            id = 4, trainingDayId = null, title = "Empty", startedAtMillis = now - 1 * 3600_000L, isCompleted = true
        )

        val logs = listOf(
            // 3 normal baseline sets around 60kg x 10 (e1RM ~ 80kg)
            SetLogEntity(1, 1, machineChest.id, 0, 1, SetType.WORKING.name, 60.0, 10, rir = 2, executionQuality = 4, isCompleted = true, completedAtMillis = now - 3 * 3600_000L),
            SetLogEntity(2, 1, machineChest.id, 0, 2, SetType.WORKING.name, 60.0, 10, rir = 2, executionQuality = 4, isCompleted = true, completedAtMillis = now - 3 * 3600_000L + 60_000L),
            SetLogEntity(3, 1, machineChest.id, 0, 3, SetType.WORKING.name, 62.5, 10, rir = 2, executionQuality = 4, isCompleted = true, completedAtMillis = now - 3 * 3600_000L + 120_000L),
            // Statistical outlier: 140kg x 12 (typo!)
            SetLogEntity(4, 1, machineChest.id, 0, 4, SetType.WORKING.name, 140.0, 12, rir = 2, executionQuality = 4, isCompleted = true, completedAtMillis = now - 3 * 3600_000L + 180_000L),
            // Illogical negative weight + implausible reps
            SetLogEntity(5, 2, machineChest.id, 0, 1, SetType.WORKING.name, -10.0, 65, rir = 9, executionQuality = 0, isCompleted = true, completedAtMillis = now + 3600_000L)
        )

        val report = com.example.domain.DataQualityEngine.audit(
            sessions = listOf(normalSession, partialSession, staleOpenSession, emptyCompletedSession),
            setLogs = logs,
            exercisesById = exMap,
            plannedByDayId = mapOf(10L to planned),
            nowMillis = now
        )
        assertTrue("Expected illogical value flag", report.logicalIssuesCount >= 1)
        assertTrue("Expected outlier flag", report.outlierIssuesCount >= 1)
        assertTrue("Expected incomplete sessions flagged", report.incompleteSessionsCount >= 3)
        assertTrue("Outlier set id 4 should be flagged", 4L in report.flaggedSetIds)
        assertTrue("Illogical set id 5 should be flagged", 5L in report.flaggedSetIds)
        assertTrue("Partial session 2 should be marked incomplete", 2L in report.incompleteSessionIds)
        assertTrue("Stale open session 3 should be marked incomplete", 3L in report.incompleteSessionIds)
        assertTrue("Empty completed session 4 should be marked incomplete", 4L in report.incompleteSessionIds)
        assertEquals(com.example.data.model.ConfidenceLevel.VERY_LOW, report.reliability)
    }

    @Test
    fun progressionEngineBlocksStrongDecisionsOnFlaggedOrIncompleteData() {
        val now = 60_000_000_000L
        val exMap = mapOf(machineChest.id to machineChest)
        val planned = PlannedExerciseEntity(
            id = 5, trainingDayId = 1, exerciseId = machineChest.id, sortOrder = 0,
            targetSets = 6, targetRepMin = 8, targetRepMax = 12, targetRir = 2, targetWeightKg = 60.0
        )
        val session = com.example.data.local.WorkoutSessionEntity(
            id = 1, trainingDayId = 1, title = "Day 1", startedAtMillis = now - 3600_000L, isCompleted = true
        )
        // Only 2 completed sets out of 6 planned -> incomplete session (< 50%), even though reps hit top range (12)
        val logs = (1..2).map { s ->
            SetLogEntity(
                id = s.toLong(), sessionId = 1, exerciseId = machineChest.id, setNumber = s,
                weightKg = 60.0, reps = 12, rir = 2, executionQuality = 5, isCompleted = true,
                completedAtMillis = now - 3600_000L + s * 60_000L
            )
        }
        val dq = com.example.domain.DataQualityEngine.audit(
            sessions = listOf(session),
            setLogs = logs,
            exercisesById = exMap,
            plannedByDayId = mapOf(1L to listOf(planned)),
            nowMillis = now
        )
        val decisions = ProgressionEngine.generateDecisionsForProgram(
            mesocycle = null,
            plannedExercises = listOf(planned),
            exercisesById = exMap,
            allSetLogs = logs,
            availableEquipment = setOf(EquipmentType.MACHINE.name),
            volumeReports = emptyList(),
            recovery = RecoveryEngine.estimateRecovery(logs, exMap, now),
            dataQuality = dq
        )
        assertTrue(
            "Incomplete session must block LOAD_INCREASE",
            decisions.none { it.decisionType == com.example.data.model.DecisionType.LOAD_INCREASE.name }
        )
        assertTrue(
            "Decision confidence must be downgraded to LOW",
            decisions.all { it.confidence == com.example.data.model.ConfidenceLevel.LOW.name }
        )
    }

    @Test
    fun backupChecksumIntegrityAndSchemaConflictDetection() {
        val m1 = BodyMeasurementEntity(id = 1, recordedAtMillis = 1000L, shouldersCm = 125.0, waistCm = 80.0)
        val cleanArchive = FullBackupArchive(
            exercises = listOf(bench, machineChest),
            mesocycles = listOf(com.example.data.local.MesocycleEntity(id = 1, name = "Test Meso")),
            trainingDays = listOf(TrainingDayEntity(id = 1, mesocycleId = 1, dayOfWeek = 0, name = "Day 1")),
            plannedExercises = listOf(PlannedExerciseEntity(id = 1, trainingDayId = 1, exerciseId = bench.id, sortOrder = 0)),
            measurements = listOf(m1)
        )
        val encoded = BackupExportManager.encodeBackupJson(cleanArchive)
        val decoded = BackupExportManager.decodeBackupJson(encoded).getOrThrow()
        val okReport = BackupExportManager.validateArchive(decoded)
        assertTrue(okReport.isValid)
        assertEquals(com.example.data.backup.ChecksumStatus.VERIFIED, okReport.checksumStatus)
        assertEquals(com.example.data.backup.SchemaCompatStatus.COMPATIBLE, okReport.schemaStatus)

        // Tamper payload after signing -> checksum mismatch must invalidate report
        val tampered = decoded.copy(exercises = listOf(bench))
        val badChecksumReport = BackupExportManager.validateArchive(tampered)
        assertTrue(!badChecksumReport.isValid)
        assertEquals(com.example.data.backup.ChecksumStatus.MISMATCH, badChecksumReport.checksumStatus)

        // Newer schema/DB version conflict must block restore
        val futureArchive = decoded.copy(
            schemaVersion = com.example.data.backup.CURRENT_BACKUP_SCHEMA_VERSION + 1,
            dbSchemaVersion = com.example.data.backup.CURRENT_DB_SCHEMA_VERSION + 1
        )
        val conflictReport = BackupExportManager.validateArchive(futureArchive)
        assertTrue(!conflictReport.isValid)
        assertEquals(com.example.data.backup.SchemaCompatStatus.NEWER_UNSUPPORTED, conflictReport.schemaStatus)

        // Duplicate primary key must be rejected
        val dupArchive = decoded.copy(exercises = listOf(bench, bench.copy(name = "Duplicate ID")))
        val dupReport = BackupExportManager.validateArchive(dupArchive)
        assertTrue(!dupReport.isValid)
        assertTrue(dupReport.errors.any { it.contains("duplicate", ignoreCase = true) })
    }

    @Test
    fun passwordEncryptedBackupRoundTripsAndRejectsWrongPassword() {
        val archive = FullBackupArchive(
            exercises = listOf(bench, machineChest),
            measurements = listOf(BodyMeasurementEntity(id = 1, shouldersCm = 126.0, waistCm = 79.0))
        )
        val encrypted = BackupExportManager.encodeEncryptedBackupJson(archive, "StrongGymPass1!")
        assertTrue(BackupExportManager.isEncryptedBackupJson(encrypted))
        assertTrue("Plaintext decoder must refuse encrypted envelope", BackupExportManager.decodeBackupJson(encrypted).isFailure)

        val wrongPwd = BackupExportManager.decodeEncryptedBackupJson(encrypted, "WrongPassword")
        assertTrue("Wrong password must fail GCM authentication", wrongPwd.isFailure)

        val decrypted = BackupExportManager.decodeEncryptedBackupJson(encrypted, "StrongGymPass1!").getOrThrow()
        val report = BackupExportManager.validateArchive(decrypted, wasEncrypted = true)
        assertTrue(report.isValid)
        assertTrue(report.wasEncrypted)
        assertEquals(com.example.data.backup.ChecksumStatus.VERIFIED, report.checksumStatus)
        assertEquals(2, decrypted.exercises.size)
        assertEquals(126.0, decrypted.measurements.first().shouldersCm ?: 0.0, 0.001)
    }

    @Test
    fun interferenceEngineDetectsCrossDayAndIntraSessionSpillover() {
        val pecFly = ExerciseEntity(
            id = 10,
            name = "Pec Fly Machine",
            primaryMuscle = MuscleGroup.CHEST.name,
            movementPattern = MovementPattern.HORIZONTAL_PUSH.name,
            mechanicsType = MechanicsType.ISOLATION.name,
            requiredEquipmentEncoded = EquipmentType.MACHINE.name,
            substituteGroup = "chest_fly",
            axialFatigueFactor = 0.25
        )
        val tricepsPush = ExerciseEntity(
            id = 11,
            name = "Cable Triceps Pushdown",
            primaryMuscle = MuscleGroup.TRICEPS.name,
            movementPattern = MovementPattern.ARM_EXTENSION.name,
            mechanicsType = MechanicsType.ISOLATION.name,
            requiredEquipmentEncoded = EquipmentType.CABLE.name,
            substituteGroup = "triceps_ext",
            axialFatigueFactor = 0.15
        )
        val absCrunch = ExerciseEntity(
            id = 12,
            name = "Abdominal Crunch",
            primaryMuscle = MuscleGroup.ABS.name,
            movementPattern = MovementPattern.CORE_FLEXION.name,
            mechanicsType = MechanicsType.ISOLATION.name,
            requiredEquipmentEncoded = EquipmentType.MACHINE.name,
            substituteGroup = "core_flexion",
            axialFatigueFactor = 0.2
        )
        val exMap = mapOf(
            bench.id to bench,
            machineChest.id to machineChest,
            pecFly.id to pecFly,
            tricepsPush.id to tricepsPush,
            absCrunch.id to absCrunch
        )

        // Cross-day including circular Sunday (6) -> Monday (0) wrap
        val sunDay = TrainingDayEntity(id = 101, mesocycleId = 1, dayOfWeek = 6, name = "Push Sun")
        val monDay = TrainingDayEntity(id = 102, mesocycleId = 1, dayOfWeek = 0, name = "Push Mon")
        val wedDay = TrainingDayEntity(id = 103, mesocycleId = 1, dayOfWeek = 2, name = "Rest", isRestDay = true)
        val weekly = com.example.domain.InterferenceEngine.analyzeWeekly(
            trainingDays = listOf(sunDay, monDay, wedDay),
            plannedByDayId = mapOf(
                101L to listOf(PlannedExerciseEntity(1, 101, bench.id, 0, targetSets = 5, targetRir = 1)),
                102L to listOf(PlannedExerciseEntity(2, 102, machineChest.id, 0, targetSets = 5, targetRir = 1))
            ),
            exercisesById = exMap
        )
        val chestWrap = weekly.crossDayItems.firstOrNull {
            it.sourceDayDow == 6 && it.targetDayDow == 0 && it.muscle == MuscleGroup.CHEST
        }
        assertNotNull("Expected Sun -> Mon wrap-around chest interference", chestWrap)
        assertTrue(chestWrap!!.residualFatigueScore > 0.0)
        assertTrue(chestWrap.estimatedPerfPenaltyPct > 0.0)

        // Intra-session: isolation/synergist/core before compound must score strictly higher than compound-first
        val badOrder = listOf(
            PlannedExerciseEntity(10, 101, tricepsPush.id, 0, targetSets = 4, restSeconds = 90),
            PlannedExerciseEntity(11, 101, pecFly.id, 1, targetSets = 4, restSeconds = 90),
            PlannedExerciseEntity(12, 101, absCrunch.id, 2, targetSets = 3, restSeconds = 60),
            PlannedExerciseEntity(13, 101, bench.id, 3, targetSets = 4, restSeconds = 180)
        )
        val goodOrder = listOf(
            PlannedExerciseEntity(13, 101, bench.id, 0, targetSets = 4, restSeconds = 180),
            PlannedExerciseEntity(11, 101, pecFly.id, 1, targetSets = 4, restSeconds = 90),
            PlannedExerciseEntity(10, 101, tricepsPush.id, 2, targetSets = 4, restSeconds = 90),
            PlannedExerciseEntity(12, 101, absCrunch.id, 3, targetSets = 3, restSeconds = 60)
        )
        val badReport = com.example.domain.InterferenceEngine.analyzeSession(sunDay, badOrder, exMap)
        val goodReport = com.example.domain.InterferenceEngine.analyzeSession(sunDay, goodOrder, exMap)
        assertTrue(
            "Poor order (${badReport.totalScore}) should exceed compound-first (${goodReport.totalScore})",
            badReport.totalScore > goodReport.totalScore
        )
        assertTrue(badReport.pairwiseIssues.isNotEmpty())
    }

    @Test
    fun sessionOptimizerReordersToLowerInterferenceAndFlagsHighVolume() {
        val tricepsPush = ExerciseEntity(
            id = 20,
            name = "Cable Triceps Pushdown",
            primaryMuscle = MuscleGroup.TRICEPS.name,
            movementPattern = MovementPattern.ARM_EXTENSION.name,
            mechanicsType = MechanicsType.ISOLATION.name,
            requiredEquipmentEncoded = EquipmentType.CABLE.name,
            substituteGroup = "triceps_ext",
            axialFatigueFactor = 0.15
        )
        val absCrunch = ExerciseEntity(
            id = 21,
            name = "Abdominal Crunch",
            primaryMuscle = MuscleGroup.ABS.name,
            movementPattern = MovementPattern.CORE_FLEXION.name,
            mechanicsType = MechanicsType.ISOLATION.name,
            requiredEquipmentEncoded = EquipmentType.MACHINE.name,
            substituteGroup = "core_flexion",
            axialFatigueFactor = 0.2
        )
        val pecFly = ExerciseEntity(
            id = 22,
            name = "Pec Fly Machine",
            primaryMuscle = MuscleGroup.CHEST.name,
            movementPattern = MovementPattern.HORIZONTAL_PUSH.name,
            mechanicsType = MechanicsType.ISOLATION.name,
            requiredEquipmentEncoded = EquipmentType.MACHINE.name,
            substituteGroup = "chest_fly",
            axialFatigueFactor = 0.25
        )
        val exMap = mapOf(
            bench.id to bench,
            machineChest.id to machineChest,
            tricepsPush.id to tricepsPush,
            absCrunch.id to absCrunch,
            pecFly.id to pecFly
        )
        val day = TrainingDayEntity(id = 201, mesocycleId = 1, dayOfWeek = 0, name = "Upper Chaos")
        // 4+4+4 = 12 direct chest sets (>10 triggers junk volume alert), badly ordered with abs & triceps first
        val planned = listOf(
            PlannedExerciseEntity(1, 201, absCrunch.id, 0, targetSets = 3, restSeconds = 60),
            PlannedExerciseEntity(2, 201, tricepsPush.id, 1, targetSets = 4, restSeconds = 60),
            PlannedExerciseEntity(3, 201, pecFly.id, 2, targetSets = 4, restSeconds = 60),
            PlannedExerciseEntity(4, 201, bench.id, 3, targetSets = 4, restSeconds = 90),
            PlannedExerciseEntity(5, 201, machineChest.id, 4, targetSets = 4, restSeconds = 90)
        )

        val result = com.example.domain.SessionOptimizerEngine.optimizeDay(day, planned, exMap)
        assertTrue("Optimizer should propose reordering/rest adjustments", result.hasChanges)
        assertTrue(
            "After score (${result.afterInterferenceScore}) must be <= before (${result.beforeInterferenceScore})",
            result.afterInterferenceScore <= result.beforeInterferenceScore
        )
        assertEquals(
            "Heavy barbell bench press should move to slot #1",
            bench.id,
            result.optimizedOrder.first().exerciseId
        )
        assertTrue(
            "Chest > 10 direct sets should emit volume alert",
            result.volumeAlerts.any { it.contains("Chest", ignoreCase = true) && it.contains("12") }
        )
    }

    @Test
    fun counterfactualSimulatorComputesExactDeltasWithoutMutatingBase() {
        val latPulldown = ExerciseEntity(
            id = 30,
            name = "Lat Pulldown",
            primaryMuscle = MuscleGroup.LATS.name,
            secondaryMusclesEncoded = "${MuscleGroup.BICEPS.name}:0.5",
            movementPattern = MovementPattern.VERTICAL_PULL.name,
            mechanicsType = MechanicsType.COMPOUND.name,
            requiredEquipmentEncoded = EquipmentType.CABLE.name,
            substituteGroup = "v_pull",
            axialFatigueFactor = 0.6
        )
        val exMap = mapOf(bench.id to bench, machineChest.id to machineChest, latPulldown.id to latPulldown)

        val baseDays = listOf(
            TrainingDayEntity(id = 1, mesocycleId = 1, dayOfWeek = 0, name = "Chest A"),
            TrainingDayEntity(id = 2, mesocycleId = 1, dayOfWeek = 1, name = "Chest B"),
            TrainingDayEntity(id = 3, mesocycleId = 1, dayOfWeek = 2, name = "Pull"),
            TrainingDayEntity(id = 4, mesocycleId = 1, dayOfWeek = 3, name = "Rest", isRestDay = true)
        )
        val basePlanned = mapOf(
            1L to listOf(PlannedExerciseEntity(1, 1, bench.id, 0, targetSets = 4, restSeconds = 180)),
            2L to listOf(PlannedExerciseEntity(2, 2, machineChest.id, 0, targetSets = 4, restSeconds = 150)),
            3L to listOf(PlannedExerciseEntity(3, 3, latPulldown.id, 0, targetSets = 4, restSeconds = 150))
        )
        val changes = listOf(
            com.example.domain.CounterfactualChange.SetDelta(bench.id, bench.name, 2),
            com.example.domain.CounterfactualChange.ExerciseSwap(bench.id, bench.name, machineChest.id, machineChest.name),
            com.example.domain.CounterfactualChange.DayShift(1, 3) // move Chest B behind Rest day
        )

        val sim = com.example.domain.CounterfactualSimulatorEngine.simulate(
            baseDays = baseDays,
            basePlannedByDayId = basePlanned,
            changes = changes,
            exercisesById = exMap,
            targetsByMuscle = emptyMap()
        )
        assertEquals(2, sim.totalSetsDelta)
        assertTrue(sim.affectedMuscles.any { it.muscle == MuscleGroup.CHEST && it.deltaSets > 0.0 })
        // Base inputs must remain completely unmutated
        assertEquals(4, basePlanned[1L]!!.first().targetSets)
        assertEquals(bench.id, basePlanned[1L]!!.first().exerciseId)
        assertEquals(1, baseDays.first { it.id == 2L }.dayOfWeek)
        // Moving Chest B away from Chest A should lower cross-day interference
        assertTrue("Expected cross-day interference reduction (${sim.crossDayInterferenceDelta})", sim.crossDayInterferenceDelta < 0.0)
        // Projected day 2 should now be on weekday 3
        assertEquals(3, sim.projectedDays.first { it.id == 2L }.dayOfWeek)
    }

    @Test
    fun longTermPredictorAppliesDiminishingReturnsAndWidensUncertaintyOnLowQuality() {
        val weekMs = 7L * 24L * 3600_000L
        val now = 80_000_000_000L
        val exMap = mapOf(machineChest.id to machineChest)

        val sessions = (0 until 6).map { idx ->
            com.example.data.local.WorkoutSessionEntity(
                id = (idx + 1).toLong(),
                trainingDayId = 1L,
                title = "Session $idx",
                startedAtMillis = now - (5 - idx) * weekMs,
                isCompleted = true
            )
        }
        // Linear progression of ~2.5 kg / week across 6 weeks
        val logs = sessions.mapIndexed { idx, s ->
            SetLogEntity(
                id = (idx + 1).toLong(),
                sessionId = s.id,
                exerciseId = machineChest.id,
                setNumber = 1,
                setType = SetType.WORKING.name,
                weightKg = 60.0 + idx * 2.5,
                reps = 10,
                rir = 2,
                executionQuality = 4,
                isCompleted = true,
                completedAtMillis = s.startedAtMillis + 60_000L
            )
        }
        val highQuality = com.example.domain.DataQualityReport(
            scorePercent = 95,
            reliability = com.example.data.model.ConfidenceLevel.HIGH,
            issues = emptyList(),
            flaggedSetIds = emptySet(),
            incompleteSessionIds = emptySet(),
            summaryLabel = "Clean historical data",
            completedSessionsCount = 6
        )
        val lowQuality = highQuality.copy(
            scorePercent = 40,
            reliability = com.example.data.model.ConfidenceLevel.LOW,
            summaryLabel = "Noisy / incomplete historical data"
        )

        val highPred = com.example.domain.LongTermPredictorEngine.predict(
            sessions = sessions,
            setLogs = logs,
            exercisesById = exMap,
            volumeReports = emptyList(),
            dataQuality = highQuality,
            horizonWeeks = 24,
            nowMillis = now
        )
        val lowPred = com.example.domain.LongTermPredictorEngine.predict(
            sessions = sessions,
            setLogs = logs,
            exercisesById = exMap,
            volumeReports = emptyList(),
            dataQuality = lowQuality,
            horizonWeeks = 24,
            nowMillis = now
        )

        assertTrue("Scientific disclaimer must be present", highPred.scientificDisclaimer.isNotBlank())
        val highEx = highPred.exerciseForecasts.first()
        val lowEx = lowPred.exerciseForecasts.first()

        // Bounds ordering across all checkpoints
        highEx.points.forEach { pt ->
            assertTrue("Expected p15 <= p50 <= p85 at ${pt.label}", pt.p15 <= pt.p50 && pt.p50 <= pt.p85)
        }
        // Diminishing returns: gain per week in first interval > gain per week in last interval
        val firstIntervalRate = (highEx.points[1].p50 - highEx.points[0].p50) / (highEx.points[1].weekOffset - highEx.points[0].weekOffset)
        val lastIdx = highEx.points.lastIndex
        val lastIntervalRate = (highEx.points[lastIdx].p50 - highEx.points[lastIdx - 1].p50) / (highEx.points[lastIdx].weekOffset - highEx.points[lastIdx - 1].weekOffset)
        assertTrue(
            "Expected damped progression ($firstIntervalRate > $lastIntervalRate)",
            firstIntervalRate > lastIntervalRate
        )
        // Low data quality must strictly widen the uncertainty spread (p85 - p15)
        val highSpread = highEx.finalHighKg - highEx.finalLowKg
        val lowSpread = lowEx.finalHighKg - lowEx.finalLowKg
        assertTrue("Low data quality spread ($lowSpread) must exceed high ($highSpread)", lowSpread > highSpread)
    }

    private class InMemoryHypertrophyDao : com.example.data.local.HypertrophyDao {
        private var nextId = 1L
        val exercises = mutableListOf<ExerciseEntity>()
        val equipment = mutableListOf<com.example.data.local.EquipmentAvailabilityEntity>()
        val targets = mutableListOf<com.example.data.local.MuscleTargetEntity>()
        val mesocycles = mutableListOf<com.example.data.local.MesocycleEntity>()
        val days = mutableListOf<TrainingDayEntity>()
        val plannedExercises = mutableListOf<PlannedExerciseEntity>()

        private fun <T> emptyFlow(value: T): kotlinx.coroutines.flow.Flow<T> = kotlinx.coroutines.flow.flowOf(value)

        // Exercises
        override fun observeAllExercises() = emptyFlow(exercises.toList())
        override suspend fun getAllExercisesOnce() = exercises.toList()
        override suspend fun getExerciseById(id: Long) = exercises.find { it.id == id }
        override suspend fun insertExercise(exercise: ExerciseEntity): Long {
            val id = if (exercise.id == 0L) nextId++ else exercise.id
            exercises.add(exercise.copy(id = id))
            return id
        }
        override suspend fun insertExercises(exercises: List<ExerciseEntity>): List<Long> =
            exercises.map { insertExercise(it) }
        override suspend fun updateExercise(exercise: ExerciseEntity) {}
        override suspend fun deleteExercise(exercise: ExerciseEntity) {}

        // Equipment
        override fun observeEquipment() = emptyFlow(equipment.toList())
        override suspend fun getEquipmentOnce() = equipment.toList()
        override suspend fun upsertEquipment(item: com.example.data.local.EquipmentAvailabilityEntity) {
            equipment.removeAll { it.equipmentType == item.equipmentType }
            equipment.add(item)
        }
        override suspend fun upsertEquipmentList(items: List<com.example.data.local.EquipmentAvailabilityEntity>) {
            items.forEach { upsertEquipment(it) }
        }

        // Muscle Targets
        override fun observeMuscleTargets() = emptyFlow(targets.toList())
        override suspend fun getMuscleTargetsOnce() = targets.toList()
        override suspend fun getMuscleTarget(muscleGroup: String) = targets.find { it.muscleGroup == muscleGroup }
        override suspend fun upsertMuscleTarget(target: com.example.data.local.MuscleTargetEntity) {
            targets.removeAll { it.muscleGroup == target.muscleGroup }
            targets.add(target)
        }
        override suspend fun upsertMuscleTargets(targets: List<com.example.data.local.MuscleTargetEntity>) {
            targets.forEach { upsertMuscleTarget(it) }
        }

        // Mesocycles
        override fun observeMesocycles() = emptyFlow(mesocycles.toList())
        override suspend fun getMesocyclesOnce() = mesocycles.toList()
        override suspend fun getMesocycleById(id: Long) = mesocycles.find { it.id == id }
        override suspend fun insertMesocycle(mesocycle: com.example.data.local.MesocycleEntity): Long {
            val id = if (mesocycle.id == 0L) nextId++ else mesocycle.id
            mesocycles.add(mesocycle.copy(id = id))
            return id
        }
        override suspend fun updateMesocycle(mesocycle: com.example.data.local.MesocycleEntity) {}
        override suspend fun deleteMesocycleById(id: Long) {}
        override suspend fun setActiveMesocycle(activeId: Long) {}

        // Training Days
        override fun observeAllTrainingDays() = emptyFlow(days.toList())
        override fun observeTrainingDays(mesocycleId: Long) = emptyFlow(days.filter { it.mesocycleId == mesocycleId })
        override suspend fun getTrainingDaysOnce(mesocycleId: Long) = days.filter { it.mesocycleId == mesocycleId }
        override suspend fun getAllTrainingDaysOnce() = days.toList()
        override suspend fun insertTrainingDay(day: TrainingDayEntity): Long {
            val id = if (day.id == 0L) nextId++ else day.id
            days.add(day.copy(id = id))
            return id
        }
        override suspend fun updateTrainingDay(day: TrainingDayEntity) {}
        override suspend fun deleteTrainingDaysForMesocycle(mesocycleId: Long) {
            days.removeAll { it.mesocycleId == mesocycleId }
        }

        // Planned Exercises
        override fun observeAllPlannedExercises() = emptyFlow(plannedExercises.toList())
        override fun observePlannedExercisesForDay(dayId: Long) = emptyFlow(plannedExercises.filter { it.trainingDayId == dayId })
        override suspend fun getPlannedExerciseById(id: Long) = plannedExercises.find { it.id == id }
        override suspend fun getAllPlannedExercisesOnce() = plannedExercises.toList()
        override suspend fun insertPlannedExercise(item: PlannedExerciseEntity): Long {
            val id = if (item.id == 0L) nextId++ else item.id
            plannedExercises.add(item.copy(id = id))
            return id
        }
        override suspend fun insertPlannedExercises(items: List<PlannedExerciseEntity>) {
            items.forEach { insertPlannedExercise(it) }
        }
        override suspend fun updatePlannedExercise(item: PlannedExerciseEntity) {}
        override suspend fun deletePlannedExerciseById(id: Long) {}
        override suspend fun deletePlannedExercisesForDay(dayId: Long) {
            plannedExercises.removeAll { it.trainingDayId == dayId }
        }

        // Workout Sessions
        override fun observeAllSessions() = emptyFlow(emptyList<com.example.data.local.WorkoutSessionEntity>())
        override fun observeActiveSession() = emptyFlow<com.example.data.local.WorkoutSessionEntity?>(null)
        override suspend fun getSessionById(id: Long) = null
        override suspend fun getAllSessionsOnce() = emptyList<com.example.data.local.WorkoutSessionEntity>()
        override suspend fun insertSession(session: com.example.data.local.WorkoutSessionEntity) = nextId++
        override suspend fun updateSession(session: com.example.data.local.WorkoutSessionEntity) {}
        override suspend fun deleteSessionById(id: Long) {}

        // Set Logs
        override fun observeAllSetLogs() = emptyFlow(emptyList<SetLogEntity>())
        override fun observeSetLogsForSession(sessionId: Long) = emptyFlow(emptyList<SetLogEntity>())
        override suspend fun getSetLogsForSessionOnce(sessionId: Long) = emptyList<SetLogEntity>()
        override suspend fun getAllSetLogsOnce() = emptyList<SetLogEntity>()
        override suspend fun getRecentSetsForExercise(exerciseId: Long, limit: Int) = emptyList<SetLogEntity>()
        override suspend fun insertSetLog(setLog: SetLogEntity) = nextId++
        override suspend fun insertSetLogs(setLogs: List<SetLogEntity>) {}
        override suspend fun updateSetLog(setLog: SetLogEntity) {}
        override suspend fun deleteSetLogById(id: Long) {}
        override suspend fun deleteSetLogsForExerciseInSession(sessionId: Long, exerciseId: Long) {}

        // Measurements
        override fun observeAllMeasurements() = emptyFlow(emptyList<BodyMeasurementEntity>())
        override suspend fun getAllMeasurementsOnce() = emptyList<BodyMeasurementEntity>()
        override suspend fun insertMeasurement(measurement: BodyMeasurementEntity) = nextId++
        override suspend fun updateMeasurement(measurement: BodyMeasurementEntity) {}
        override suspend fun deleteMeasurementById(id: Long) {}

        // Coach Decisions
        override fun observeAllDecisions() = emptyFlow(emptyList<com.example.data.local.CoachDecisionEntity>())
        override fun observePendingDecisions() = emptyFlow(emptyList<com.example.data.local.CoachDecisionEntity>())
        override suspend fun getDecisionById(id: Long) = null
        override suspend fun getAllDecisionsOnce() = emptyList<com.example.data.local.CoachDecisionEntity>()
        override suspend fun insertDecision(decision: com.example.data.local.CoachDecisionEntity) = nextId++
        override suspend fun insertDecisions(decisions: List<com.example.data.local.CoachDecisionEntity>) {}
        override suspend fun updateDecision(decision: com.example.data.local.CoachDecisionEntity) {}
        override suspend fun clearDuplicatePendingDecisions(plannedId: Long, type: String) {}

        // Rollback Snapshots
        override fun observeRollbackSnapshots() = emptyFlow(emptyList<com.example.data.local.RollbackSnapshotEntity>())
        override suspend fun getSnapshotById(id: Long) = null
        override suspend fun getAllSnapshotsOnce() = emptyList<com.example.data.local.RollbackSnapshotEntity>()
        override suspend fun insertSnapshot(snapshot: com.example.data.local.RollbackSnapshotEntity) = nextId++
        override suspend fun updateSnapshot(snapshot: com.example.data.local.RollbackSnapshotEntity) {}

        // Counts & Cleanup
        override suspend fun countExercises() = exercises.size
        override suspend fun countSessions() = 0
        override suspend fun clearSnapshots() {}
        override suspend fun clearDecisions() {}
        override suspend fun clearMeasurements() {}
        override suspend fun clearSetLogs() {}
        override suspend fun clearSessions() {}
        override suspend fun clearPlannedExercises() {}
        override suspend fun clearTrainingDays() {}
        override suspend fun clearMesocycles() {}
        override suspend fun clearMuscleTargets() {}
        override suspend fun clearEquipment() {}
        override fun observeAllProgressPhotos() = emptyFlow(emptyList<com.example.data.local.ProgressPhotoEntity>())
        override suspend fun getAllProgressPhotosOnce() = emptyList<com.example.data.local.ProgressPhotoEntity>()
        override suspend fun insertProgressPhoto(photo: com.example.data.local.ProgressPhotoEntity) = nextId++
        override suspend fun updateProgressPhoto(photo: com.example.data.local.ProgressPhotoEntity) {}
        override suspend fun deleteProgressPhotoById(id: Long) {}
        override suspend fun clearProgressPhotos() {}
        override fun observeAllDecisionAudits() = emptyFlow(emptyList<com.example.data.local.DecisionAuditEntity>())
        override suspend fun getAllDecisionAuditsOnce() = emptyList<com.example.data.local.DecisionAuditEntity>()
        override suspend fun getAuditForDecision(decisionId: Long) = null
        override suspend fun insertDecisionAudit(audit: com.example.data.local.DecisionAuditEntity) = nextId++
        override suspend fun insertDecisionAudits(audits: List<com.example.data.local.DecisionAuditEntity>) {}
        override suspend fun updateDecisionAudit(audit: com.example.data.local.DecisionAuditEntity) {}
        override suspend fun clearDecisionAudits() {}
        override suspend fun clearExercises() {}
    }
}
