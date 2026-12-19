package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.backup.BackupExportManager
import com.example.data.backup.BackupValidationReport
import com.example.data.backup.FullBackupArchive
import com.example.data.local.BodyMeasurementEntity
import com.example.data.local.CoachDecisionEntity
import com.example.data.local.DecisionAuditEntity
import com.example.data.local.EquipmentAvailabilityEntity
import com.example.data.local.ExerciseEntity
import com.example.data.local.HypertrophyDatabase
import com.example.data.local.MesocycleEntity
import com.example.data.local.MuscleTargetEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.ProgressPhotoEntity
import com.example.data.local.RollbackSnapshotEntity
import com.example.data.local.SetLogEntity
import com.example.data.local.TrainingDayEntity
import com.example.data.local.WorkoutSessionEntity
import com.example.data.model.DecisionStatus
import com.example.data.model.DecisionType
import com.example.data.model.MesocyclePhase
import com.example.data.model.MuscleGroup
import com.example.data.model.OutcomeStatus
import com.example.data.model.SetType
import com.example.data.model.SpecializationLevel
import com.example.data.model.WeightUnit
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserPrefs
import com.example.data.seed.SeedData
import com.example.domain.DataQualityEngine
import com.example.domain.InterferenceEngine
import com.example.domain.MasterDecisionEngine
import com.example.domain.OutcomeVerificationEngine
import com.example.domain.RecoveryEngine
import com.example.domain.VolumeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class HypertrophyRepository(
    private val db: HypertrophyDatabase,
    private val prefsRepo: UserPreferencesRepository
) {
    private val dao = db.hypertrophyDao()

    val userPrefs: Flow<UserPrefs> = prefsRepo.userPrefs
    val exercises: Flow<List<ExerciseEntity>> = dao.observeAllExercises()
    val equipment: Flow<List<EquipmentAvailabilityEntity>> = dao.observeEquipment()
    val muscleTargets: Flow<List<MuscleTargetEntity>> = dao.observeMuscleTargets()
    val mesocycles: Flow<List<MesocycleEntity>> = dao.observeMesocycles()
    val trainingDays: Flow<List<TrainingDayEntity>> = dao.observeAllTrainingDays()
    val plannedExercises: Flow<List<PlannedExerciseEntity>> = dao.observeAllPlannedExercises()
    val sessions: Flow<List<WorkoutSessionEntity>> = dao.observeAllSessions()
    val activeSession: Flow<WorkoutSessionEntity?> = dao.observeActiveSession()
    val setLogs: Flow<List<SetLogEntity>> = dao.observeAllSetLogs()
    val measurements: Flow<List<BodyMeasurementEntity>> = dao.observeAllMeasurements()
    val decisions: Flow<List<CoachDecisionEntity>> = dao.observeAllDecisions()
    val pendingDecisions: Flow<List<CoachDecisionEntity>> = dao.observePendingDecisions()
    val rollbackSnapshots: Flow<List<RollbackSnapshotEntity>> = dao.observeRollbackSnapshots()
    val progressPhotos: Flow<List<ProgressPhotoEntity>> = dao.observeAllProgressPhotos()
    val decisionAudits: Flow<List<DecisionAuditEntity>> = dao.observeAllDecisionAudits()

    fun observeSetLogsForSession(sessionId: Long): Flow<List<SetLogEntity>> =
        dao.observeSetLogsForSession(sessionId)

    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        SeedData.ensureBaseSeeded(dao)
    }

    suspend fun loadSampleHistory() = withContext(Dispatchers.IO) {
        if (dao.countSessions() == 0) {
            SeedData.loadSampleSixWeekHistory(dao)
            runCoachAnalysis()
        }
    }

    // Preferences
    suspend fun setWeightUnit(unit: WeightUnit) = prefsRepo.setWeightUnit(unit)
    suspend fun setDefaultRestSeconds(seconds: Int) = prefsRepo.setDefaultRestSeconds(seconds)
    suspend fun setHapticsEnabled(enabled: Boolean) = prefsRepo.setHapticsEnabled(enabled)
    suspend fun setIndirectVolumeWeight(factor: Double) = prefsRepo.setIndirectVolumeWeight(factor)
    suspend fun setAutoStartRestTimer(enabled: Boolean) = prefsRepo.setAutoStartRestTimer(enabled)
    suspend fun setTargetShoulderToWaist(ratio: Double) = prefsRepo.setTargetShoulderToWaist(ratio)
    suspend fun setAutonomousModeEnabled(enabled: Boolean) = prefsRepo.setAutonomousModeEnabled(enabled)
    suspend fun setProtectOriginalProgram(enabled: Boolean) = prefsRepo.setProtectOriginalProgram(enabled)

    // Exercises & Equipment
    suspend fun saveExercise(exercise: ExerciseEntity): Long = withContext(Dispatchers.IO) {
        dao.insertExercise(exercise)
    }

    suspend fun deleteExercise(exercise: ExerciseEntity) = withContext(Dispatchers.IO) {
        dao.deleteExercise(exercise)
    }

    suspend fun setEquipmentAvailable(equipmentType: String, available: Boolean) = withContext(Dispatchers.IO) {
        dao.upsertEquipment(EquipmentAvailabilityEntity(equipmentType, available))
    }

    // Muscle Specialization & Landmarks
    suspend fun updateMuscleTarget(
        muscle: MuscleGroup,
        mev: Double,
        mav: Double,
        mrv: Double,
        specialization: SpecializationLevel
    ) = withContext(Dispatchers.IO) {
        val current = dao.getMuscleTarget(muscle.name)
        val updated = MuscleTargetEntity(
            muscleGroup = muscle.name,
            customMev = mev.coerceIn(1.0, 20.0),
            customMav = mav.coerceIn(mev + 1.0, 28.0),
            customMrv = mrv.coerceIn(mav + 1.0, 36.0),
            specialization = specialization.name
        )
        db.withTransaction {
            if (current != null) {
                dao.insertSnapshot(
                    RollbackSnapshotEntity(
                        label = "Specialization: ${muscle.displayName} → ${specialization.displayName}",
                        entityType = "MUSCLE_TARGET",
                        entityId = 0L,
                        beforeJson = BackupExportManager.muscleTargetAdapter.toJson(current),
                        afterJson = BackupExportManager.muscleTargetAdapter.toJson(updated)
                    )
                )
            }
            dao.upsertMuscleTarget(updated)
        }
    }

    // Mesocycle & Program Management
    suspend fun setActiveMesocycle(id: Long) = withContext(Dispatchers.IO) {
        dao.setActiveMesocycle(id)
    }

    suspend fun updateMesocycleMeta(
        id: Long,
        name: String,
        totalWeeks: Int,
        currentWeek: Int,
        deloadWeek: Int,
        phase: MesocyclePhase,
        baseTargetRir: Int
    ) = withContext(Dispatchers.IO) {
        val existing = dao.getMesocycleById(id) ?: return@withContext
        dao.updateMesocycle(
            existing.copy(
                name = name.ifBlank { existing.name },
                totalWeeks = totalWeeks.coerceIn(3, 16),
                currentWeek = currentWeek.coerceIn(1, totalWeeks.coerceIn(3, 16)),
                deloadWeek = deloadWeek.coerceIn(3, totalWeeks.coerceIn(3, 16)),
                phase = phase.name,
                baseTargetRir = baseTargetRir.coerceIn(0, 4)
            )
        )
    }

    suspend fun createMesocycle(name: String, totalWeeks: Int, deloadWeek: Int, baseRir: Int): Long =
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val id = dao.insertMesocycle(
                    MesocycleEntity(
                        name = name.ifBlank { "Custom Mesocycle" },
                        description = "Custom hypertrophy training block",
                        totalWeeks = totalWeeks.coerceIn(3, 16),
                        currentWeek = 1,
                        deloadWeek = deloadWeek.coerceIn(3, totalWeeks.coerceIn(3, 16)),
                        phase = MesocyclePhase.ACCUMULATION.name,
                        baseTargetRir = baseRir.coerceIn(0, 4),
                        isActive = true
                    )
                )
                dao.setActiveMesocycle(id)
                val labels = listOf("Day 1", "Day 2", "Rest", "Day 4", "Day 5", "Rest", "Rest")
                labels.forEachIndexed { idx, lbl ->
                    dao.insertTrainingDay(
                        TrainingDayEntity(
                            mesocycleId = id,
                            dayOfWeek = idx,
                            name = lbl,
                            isRestDay = lbl == "Rest",
                            focusTag = if (lbl == "Rest") "Recovery" else "Hypertrophy"
                        )
                    )
                }
                id
            }
        }

    suspend fun updateTrainingDay(day: TrainingDayEntity) = withContext(Dispatchers.IO) {
        dao.updateTrainingDay(day)
    }

    suspend fun addPlannedExercise(
        dayId: Long,
        exerciseId: Long,
        sets: Int = 3,
        repMin: Int = 8,
        repMax: Int = 12,
        rir: Int = 2,
        weightKg: Double = 40.0,
        restSeconds: Int = 120
    ) = withContext(Dispatchers.IO) {
        val current = dao.getAllPlannedExercisesOnce().filter { it.trainingDayId == dayId }
        dao.insertPlannedExercise(
            PlannedExerciseEntity(
                trainingDayId = dayId,
                exerciseId = exerciseId,
                sortOrder = current.size,
                targetSets = sets.coerceIn(1, 10),
                targetRepMin = repMin.coerceIn(3, 30),
                targetRepMax = repMax.coerceIn(repMin, 35),
                targetRir = rir.coerceIn(0, 5),
                targetWeightKg = weightKg.coerceAtLeast(0.0),
                restSeconds = restSeconds.coerceIn(30, 300)
            )
        )
    }

    suspend fun updatePlannedExercise(item: PlannedExerciseEntity) = withContext(Dispatchers.IO) {
        val before = dao.getPlannedExerciseById(item.id)
        db.withTransaction {
            if (before != null) {
                dao.insertSnapshot(
                    RollbackSnapshotEntity(
                        label = "Edited programmed exercise",
                        entityType = "PLANNED_EXERCISE",
                        entityId = item.id,
                        beforeJson = BackupExportManager.plannedExerciseAdapter.toJson(before),
                        afterJson = BackupExportManager.plannedExerciseAdapter.toJson(item)
                    )
                )
            }
            dao.updatePlannedExercise(item)
        }
    }

    suspend fun deletePlannedExercise(id: Long) = withContext(Dispatchers.IO) {
        dao.deletePlannedExerciseById(id)
    }

    suspend fun movePlannedExercise(plannedId: Long, direction: Int) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val item = dao.getPlannedExerciseById(plannedId) ?: return@withTransaction
            val dayList = dao.getAllPlannedExercisesOnce()
                .filter { it.trainingDayId == item.trainingDayId }
                .sortedBy { it.sortOrder }
                .toMutableList()
            val idx = dayList.indexOfFirst { it.id == plannedId }
            val targetIdx = idx + direction
            if (idx < 0 || targetIdx !in dayList.indices) return@withTransaction
            val temp = dayList[idx]
            dayList[idx] = dayList[targetIdx]
            dayList[targetIdx] = temp
            dayList.forEachIndexed { order, p ->
                dao.updatePlannedExercise(p.copy(sortOrder = order))
            }
        }
    }

    suspend fun swapPlannedExercise(plannedId: Long, newExerciseId: Long) = withContext(Dispatchers.IO) {
        val existing = dao.getPlannedExerciseById(plannedId) ?: return@withContext
        val newEx = dao.getExerciseById(newExerciseId) ?: return@withContext
        val updated = existing.copy(
            exerciseId = newExerciseId,
            targetRepMin = newEx.defaultRepMin,
            targetRepMax = newEx.defaultRepMax,
            restSeconds = newEx.defaultRestSeconds
        )
        db.withTransaction {
            dao.insertSnapshot(
                RollbackSnapshotEntity(
                    label = "Swapped exercise → ${newEx.name}",
                    entityType = "PLANNED_EXERCISE",
                    entityId = existing.id,
                    beforeJson = BackupExportManager.plannedExerciseAdapter.toJson(existing),
                    afterJson = BackupExportManager.plannedExerciseAdapter.toJson(updated)
                )
            )
            dao.updatePlannedExercise(updated)
        }
    }

    suspend fun applyOptimizedDay(
        dayName: String,
        optimizedOrder: List<PlannedExerciseEntity>
    ): Int = withContext(Dispatchers.IO) {
        var changedCount = 0
        db.withTransaction {
            optimizedOrder.forEach { target ->
                val before = dao.getPlannedExerciseById(target.id) ?: return@forEach
                if (before.sortOrder != target.sortOrder || before.restSeconds != target.restSeconds) {
                    dao.insertSnapshot(
                        RollbackSnapshotEntity(
                            label = "Optimize $dayName: order/rest",
                            entityType = "PLANNED_EXERCISE",
                            entityId = before.id,
                            beforeJson = BackupExportManager.plannedExerciseAdapter.toJson(before),
                            afterJson = BackupExportManager.plannedExerciseAdapter.toJson(target)
                        )
                    )
                    dao.updatePlannedExercise(target)
                    changedCount++
                }
            }
        }
        changedCount
    }

    suspend fun applyCounterfactualScenario(
        projectedDays: List<TrainingDayEntity>,
        projectedPlannedByDayId: Map<Long, List<PlannedExerciseEntity>>,
        summaryLabel: String
    ): Int = withContext(Dispatchers.IO) {
        var changedCount = 0
        db.withTransaction {
            projectedDays.forEach { day ->
                dao.updateTrainingDay(day)
            }
            projectedPlannedByDayId.values.flatten().forEach { target ->
                val before = dao.getPlannedExerciseById(target.id) ?: return@forEach
                if (before != target) {
                    dao.insertSnapshot(
                        RollbackSnapshotEntity(
                            label = "Scenario: $summaryLabel",
                            entityType = "PLANNED_EXERCISE",
                            entityId = before.id,
                            beforeJson = BackupExportManager.plannedExerciseAdapter.toJson(before),
                            afterJson = BackupExportManager.plannedExerciseAdapter.toJson(target)
                        )
                    )
                    dao.updatePlannedExercise(target)
                    changedCount++
                }
            }
        }
        changedCount
    }

    // Workout Logging
    suspend fun startSessionFromDay(day: TrainingDayEntity): Long = withContext(Dispatchers.IO) {
        val existingActive = dao.getAllSessionsOnce().firstOrNull { !it.isCompleted }
        if (existingActive != null) return@withContext existingActive.id

        db.withTransaction {
            val sessionId = dao.insertSession(
                WorkoutSessionEntity(
                    mesocycleId = day.mesocycleId,
                    trainingDayId = day.id,
                    title = day.name,
                    startedAtMillis = System.currentTimeMillis(),
                    isCompleted = false
                )
            )
            val planned = dao.getAllPlannedExercisesOnce().filter { it.trainingDayId == day.id }
                .sortedBy { it.sortOrder }
            val setsToInsert = mutableListOf<SetLogEntity>()
            planned.forEachIndexed { exIdx, p ->
                val recent = dao.getRecentSetsForExercise(p.exerciseId, limit = 10)
                val lastWeight = recent.firstOrNull()?.weightKg ?: p.targetWeightKg
                for (s in 1..p.targetSets) {
                    setsToInsert.add(
                        SetLogEntity(
                            sessionId = sessionId,
                            exerciseId = p.exerciseId,
                            exerciseOrder = exIdx,
                            setNumber = s,
                            setType = SetType.WORKING.name,
                            weightKg = p.targetWeightKg.takeIf { it > 0 } ?: lastWeight,
                            reps = p.targetRepMin,
                            rir = p.targetRir,
                            executionQuality = 4,
                            restSecondsActual = p.restSeconds,
                            isCompleted = false
                        )
                    )
                }
            }
            dao.insertSetLogs(setsToInsert)
            sessionId
        }
    }

    suspend fun startBlankSession(title: String = "Freestyle Session"): Long = withContext(Dispatchers.IO) {
        val existingActive = dao.getAllSessionsOnce().firstOrNull { !it.isCompleted }
        if (existingActive != null) return@withContext existingActive.id
        dao.insertSession(
            WorkoutSessionEntity(
                title = title,
                startedAtMillis = System.currentTimeMillis(),
                isCompleted = false
            )
        )
    }

    suspend fun addExerciseToSession(sessionId: Long, exerciseId: Long) = withContext(Dispatchers.IO) {
        val ex = dao.getExerciseById(exerciseId) ?: return@withContext
        val currentSets = dao.getSetLogsForSessionOnce(sessionId)
        val nextOrder = (currentSets.maxOfOrNull { it.exerciseOrder } ?: -1) + 1
        val recent = dao.getRecentSetsForExercise(exerciseId, limit = 5).firstOrNull()
        val startWeight = recent?.weightKg ?: 20.0
        val newSets = (1..3).map { s ->
            SetLogEntity(
                sessionId = sessionId,
                exerciseId = exerciseId,
                exerciseOrder = nextOrder,
                setNumber = s,
                setType = SetType.WORKING.name,
                weightKg = startWeight,
                reps = ex.defaultRepMin,
                rir = 2,
                executionQuality = 4,
                restSecondsActual = ex.defaultRestSeconds,
                isCompleted = false
            )
        }
        dao.insertSetLogs(newSets)
    }

    suspend fun addSetToExerciseInSession(sessionId: Long, exerciseId: Long) = withContext(Dispatchers.IO) {
        val currentSets = dao.getSetLogsForSessionOnce(sessionId).filter { it.exerciseId == exerciseId }
        val last = currentSets.maxByOrNull { it.setNumber }
        dao.insertSetLog(
            SetLogEntity(
                sessionId = sessionId,
                exerciseId = exerciseId,
                exerciseOrder = last?.exerciseOrder ?: 0,
                setNumber = (last?.setNumber ?: 0) + 1,
                setType = SetType.WORKING.name,
                weightKg = last?.weightKg ?: 20.0,
                reps = last?.reps ?: 10,
                rir = last?.rir ?: 2,
                executionQuality = 4,
                restSecondsActual = last?.restSecondsActual ?: 120,
                isCompleted = false
            )
        )
    }

    suspend fun updateSetLog(setLog: SetLogEntity) = withContext(Dispatchers.IO) {
        dao.updateSetLog(setLog)
    }

    suspend fun deleteSetLog(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteSetLogById(id)
    }

    suspend fun removeExerciseFromSession(sessionId: Long, exerciseId: Long) = withContext(Dispatchers.IO) {
        dao.deleteSetLogsForExerciseInSession(sessionId, exerciseId)
    }

    suspend fun swapExerciseInActiveSession(sessionId: Long, oldExerciseId: Long, newExerciseId: Long) =
        withContext(Dispatchers.IO) {
            val newEx = dao.getExerciseById(newExerciseId) ?: return@withContext
            val oldSets = dao.getSetLogsForSessionOnce(sessionId)
                .filter { it.exerciseId == oldExerciseId }
                .sortedBy { it.setNumber }
            val slotOrder = oldSets.minOfOrNull { it.exerciseOrder } ?: 0
            val count = oldSets.size.coerceAtLeast(3)
            val recent = dao.getRecentSetsForExercise(newExerciseId, limit = 5).firstOrNull()
            val startWeight = recent?.weightKg ?: 20.0
            db.withTransaction {
                dao.deleteSetLogsForExerciseInSession(sessionId, oldExerciseId)
                val replacementSets = (1..count).map { s ->
                    SetLogEntity(
                        sessionId = sessionId,
                        exerciseId = newExerciseId,
                        exerciseOrder = slotOrder,
                        setNumber = s,
                        setType = SetType.WORKING.name,
                        weightKg = startWeight,
                        reps = newEx.defaultRepMin,
                        rir = 2,
                        executionQuality = 4,
                        restSecondsActual = newEx.defaultRestSeconds,
                        isCompleted = false
                    )
                }
                dao.insertSetLogs(replacementSets)
            }
        }

    suspend fun discardSession(sessionId: Long) = withContext(Dispatchers.IO) {
        dao.deleteSessionById(sessionId)
    }

    suspend fun deleteSession(sessionId: Long) = withContext(Dispatchers.IO) {
        dao.deleteSessionById(sessionId)
    }

    suspend fun finishSession(sessionId: Long, perceivedFatigue: Int, notes: String): Int =
        withContext(Dispatchers.IO) {
            val session = dao.getSessionById(sessionId) ?: return@withContext 0
            dao.updateSession(
                session.copy(
                    isCompleted = true,
                    finishedAtMillis = System.currentTimeMillis(),
                    perceivedFatigue = perceivedFatigue.coerceIn(1, 5),
                    notes = notes
                )
            )
            runCoachAnalysis()
        }

    // Coach Decisions, Master Arbitration, Audit Trail, Autonomous Guardrails & Outcome Learning
    suspend fun runCoachAnalysis(): Int = withContext(Dispatchers.IO) {
        val prefs = prefsRepo.userPrefs.first()
        val mesos = dao.getMesocyclesOnce()
        val activeMeso = mesos.firstOrNull { it.isActive } ?: mesos.firstOrNull()
        val days = if (activeMeso != null) dao.getTrainingDaysOnce(activeMeso.id) else emptyList()
        val dayIds = days.map { it.id }.toSet()
        val planned = dao.getAllPlannedExercisesOnce().filter { it.trainingDayId in dayIds }
        val exercisesById = dao.getAllExercisesOnce().associateBy { it.id }
        val sessions = dao.getAllSessionsOnce()
        val measurements = dao.getAllMeasurementsOnce()
        val allPlanned = dao.getAllPlannedExercisesOnce()
        val plannedByDay = allPlanned.groupBy { it.trainingDayId }
        val allSets = dao.getAllSetLogsOnce()
        val targetsByMuscle = dao.getMuscleTargetsOnce().associateBy { it.muscle() }
        val availEquip = dao.getEquipmentOnce().filter { it.isAvailable }.map { it.equipmentType }.toSet()
        val existingAudits = dao.getAllDecisionAuditsOnce()

        val dataQuality = DataQualityEngine.audit(sessions, allSets, exercisesById, plannedByDay, measurements)
        val vol = VolumeEngine.computeWeeklyVolume(allSets, exercisesById, targetsByMuscle, prefs.indirectVolumeWeight)
        val rec = RecoveryEngine.estimateRecovery(allSets, exercisesById)
        val interference = InterferenceEngine.analyzeWeekly(days, plannedByDay, exercisesById)

        // Step A: Verify outcomes of previously approved/autonomous decisions against subsequent clean sessions
        val verifiedUpdates = OutcomeVerificationEngine.verifyAudits(existingAudits, allSets, dataQuality)
        verifiedUpdates.forEach { dao.updateDecisionAudit(it) }

        // Step B: Run centralized Master Decision Arbitration Engine
        val arbitrated = MasterDecisionEngine.evaluateProgram(
            mesocycle = activeMeso,
            trainingDays = days,
            plannedExercises = planned,
            exercisesById = exercisesById,
            sessions = sessions,
            allSetLogs = allSets,
            availableEquipment = availEquip,
            volumeReports = vol,
            recovery = rec,
            dataQuality = dataQuality,
            interference = interference,
            existingAudits = existingAudits,
            autonomousModeEnabled = prefs.autonomousModeEnabled,
            protectOriginalProgram = prefs.protectOriginalProgram
        )

        var appliedCount = 0
        db.withTransaction {
            arbitrated.forEach { item ->
                val d = item.decision
                if (d.targetPlannedExerciseId != null) {
                    dao.clearDuplicatePendingDecisions(d.targetPlannedExerciseId, d.decisionType)
                }
                val newDecisionId = dao.insertDecision(d)
                val auditWithId = item.audit.copy(
                    decisionId = newDecisionId,
                    wasAutonomous = item.canAutoApply
                )
                dao.insertDecisionAudit(auditWithId)
                if (item.canAutoApply) {
                    applyDecisionInternal(newDecisionId, null, null, null, null, autonomous = true)
                    appliedCount++
                }
            }
        }
        arbitrated.size
    }

    private suspend fun applyDecisionInternal(
        decisionId: Long,
        overrideWeightKg: Double?,
        overrideRepsMin: Int?,
        overrideRepsMax: Int?,
        overrideSets: Int?,
        autonomous: Boolean
    ) {
        val decision = dao.getDecisionById(decisionId) ?: return
        if (decision.statusEnum() != DecisionStatus.PENDING) return

        val appliedWeight = overrideWeightKg ?: decision.proposedWeightKg
        val appliedRepMin = overrideRepsMin ?: decision.proposedRepsMin
        val appliedRepMax = overrideRepsMax ?: decision.proposedRepsMax
        val appliedSets = overrideSets ?: decision.proposedSets

        var snapshotId: Long? = null
        val plannedId = decision.targetPlannedExerciseId
        if (plannedId != null) {
            val planned = dao.getPlannedExerciseById(plannedId)
            if (planned != null) {
                val updated = when (decision.typeEnum()) {
                    DecisionType.LOAD_INCREASE, DecisionType.REP_TARGET_BUMP -> planned.copy(
                        targetWeightKg = appliedWeight ?: planned.targetWeightKg,
                        targetRepMin = appliedRepMin ?: planned.targetRepMin,
                        targetRepMax = appliedRepMax ?: planned.targetRepMax
                    )
                    DecisionType.ADD_SET, DecisionType.REDUCE_SET -> planned.copy(
                        targetSets = (appliedSets ?: planned.targetSets).coerceIn(1, 10)
                    )
                    DecisionType.DELOAD_ADJUSTMENT -> planned.copy(
                        targetWeightKg = appliedWeight ?: planned.targetWeightKg,
                        targetSets = (appliedSets ?: planned.targetSets).coerceIn(1, 10),
                        targetRir = 4
                    )
                    DecisionType.EXERCISE_SWAP -> {
                        val newExId = decision.proposedSwapExerciseId
                        if (newExId != null) {
                            val newEx = dao.getExerciseById(newExId)
                            planned.copy(
                                exerciseId = newExId,
                                targetRepMin = newEx?.defaultRepMin ?: planned.targetRepMin,
                                targetRepMax = newEx?.defaultRepMax ?: planned.targetRepMax,
                                restSeconds = newEx?.defaultRestSeconds ?: planned.restSeconds
                            )
                        } else planned
                    }
                    DecisionType.VOLUME_ALERT,
                    DecisionType.MAINTAIN,
                    DecisionType.DELAY_DECISION,
                    DecisionType.REQUEST_DATA -> planned
                }
                if (updated != planned) {
                    val editedSuffix = when {
                        autonomous -> " (Auto)"
                        overrideWeightKg != null || overrideRepsMin != null || overrideRepsMax != null || overrideSets != null -> " (Edited)"
                        else -> ""
                    }
                    snapshotId = dao.insertSnapshot(
                        RollbackSnapshotEntity(
                            label = decision.title + editedSuffix,
                            entityType = "PLANNED_EXERCISE",
                            entityId = planned.id,
                            beforeJson = BackupExportManager.plannedExerciseAdapter.toJson(planned),
                            afterJson = BackupExportManager.plannedExerciseAdapter.toJson(updated)
                        )
                    )
                    dao.updatePlannedExercise(updated)
                }
            }
        }
        dao.updateDecision(
            decision.copy(
                status = DecisionStatus.APPROVED.name,
                resolvedAtMillis = System.currentTimeMillis(),
                proposedWeightKg = appliedWeight,
                proposedRepsMin = appliedRepMin,
                proposedRepsMax = appliedRepMax,
                proposedSets = appliedSets,
                rollbackSnapshotId = snapshotId
            )
        )
    }

    suspend fun approveDecision(
        decisionId: Long,
        overrideWeightKg: Double? = null,
        overrideRepsMin: Int? = null,
        overrideRepsMax: Int? = null,
        overrideSets: Int? = null
    ) = withContext(Dispatchers.IO) {
        db.withTransaction {
            applyDecisionInternal(
                decisionId = decisionId,
                overrideWeightKg = overrideWeightKg,
                overrideRepsMin = overrideRepsMin,
                overrideRepsMax = overrideRepsMax,
                overrideSets = overrideSets,
                autonomous = false
            )
        }
    }

    suspend fun dismissDecision(decisionId: Long) = withContext(Dispatchers.IO) {
        val d = dao.getDecisionById(decisionId) ?: return@withContext
        dao.updateDecision(
            d.copy(
                status = DecisionStatus.DISMISSED.name,
                resolvedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun rollbackSnapshot(snapshotId: Long): Boolean = withContext(Dispatchers.IO) {
        db.withTransaction {
            val snap = dao.getSnapshotById(snapshotId) ?: return@withTransaction false
            if (snap.isRolledBack) return@withTransaction false
            when (snap.entityType) {
                "PLANNED_EXERCISE" -> {
                    val before = BackupExportManager.plannedExerciseAdapter.fromJson(snap.beforeJson)
                        ?: return@withTransaction false
                    dao.updatePlannedExercise(before)
                }
                "MUSCLE_TARGET" -> {
                    val before = BackupExportManager.muscleTargetAdapter.fromJson(snap.beforeJson)
                        ?: return@withTransaction false
                    dao.upsertMuscleTarget(before)
                }
                else -> return@withTransaction false
            }
            dao.updateSnapshot(snap.copy(isRolledBack = true))
            val linkedDecision = dao.getAllDecisionsOnce().firstOrNull { it.rollbackSnapshotId == snapshotId }
            if (linkedDecision != null) {
                dao.updateDecision(linkedDecision.copy(status = DecisionStatus.ROLLED_BACK.name))
                dao.getAuditForDecision(linkedDecision.id)?.let { audit ->
                    dao.updateDecisionAudit(
                        audit.copy(
                            outcomeStatus = OutcomeStatus.REVERTED.name,
                            actualOutcome = "Change rolled back by user.",
                            outcomeVerifiedAtMillis = System.currentTimeMillis()
                        )
                    )
                }
            }
            true
        }
    }

    // Body Measurements
    suspend fun saveMeasurement(m: BodyMeasurementEntity) = withContext(Dispatchers.IO) {
        dao.insertMeasurement(m)
    }

    suspend fun deleteMeasurement(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteMeasurementById(id)
    }

    // Progress Photos (stored locally in app-private storage)
    suspend fun saveProgressPhoto(photo: ProgressPhotoEntity): Long = withContext(Dispatchers.IO) {
        dao.insertProgressPhoto(photo)
    }

    suspend fun updateProgressPhoto(photo: ProgressPhotoEntity) = withContext(Dispatchers.IO) {
        dao.updateProgressPhoto(photo)
    }

    suspend fun deleteProgressPhoto(photo: ProgressPhotoEntity) = withContext(Dispatchers.IO) {
        runCatching { java.io.File(photo.filePath).delete() }
        dao.deleteProgressPhotoById(photo.id)
    }

    // Backup / Restore / Export
    private suspend fun buildCurrentArchive(): FullBackupArchive = FullBackupArchive(
        exercises = dao.getAllExercisesOnce(),
        equipment = dao.getEquipmentOnce(),
        muscleTargets = dao.getMuscleTargetsOnce(),
        mesocycles = dao.getMesocyclesOnce(),
        trainingDays = dao.getAllTrainingDaysOnce(),
        plannedExercises = dao.getAllPlannedExercisesOnce(),
        sessions = dao.getAllSessionsOnce(),
        setLogs = dao.getAllSetLogsOnce(),
        measurements = dao.getAllMeasurementsOnce(),
        decisions = dao.getAllDecisionsOnce(),
        snapshots = dao.getAllSnapshotsOnce(),
        progressPhotos = dao.getAllProgressPhotosOnce(),
        decisionAudits = dao.getAllDecisionAuditsOnce()
    )

    suspend fun exportFullBackupJson(): String = withContext(Dispatchers.IO) {
        val archive = buildCurrentArchive()
        val json = BackupExportManager.encodeBackupJson(archive)
        prefsRepo.markBackupExported(
            timestampMillis = System.currentTimeMillis(),
            sessionCount = archive.sessions.count { it.isCompleted }
        )
        json
    }

    suspend fun exportEncryptedBackupJson(password: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val archive = buildCurrentArchive()
            val encrypted = BackupExportManager.encodeEncryptedBackupJson(archive, password)
            prefsRepo.markBackupExported(
                timestampMillis = System.currentTimeMillis(),
                sessionCount = archive.sessions.count { it.isCompleted }
            )
            encrypted
        }
    }

    suspend fun inspectBackupJson(
        json: String,
        password: String? = null
    ): Result<Pair<FullBackupArchive, BackupValidationReport>> = withContext(Dispatchers.IO) {
        runCatching {
            val isEncrypted = BackupExportManager.isEncryptedBackupJson(json)
            val archive = if (isEncrypted) {
                val pwd = password ?: error("PASSWORD_REQUIRED")
                BackupExportManager.decodeEncryptedBackupJson(json, pwd).getOrThrow()
            } else {
                BackupExportManager.decodeBackupJson(json).getOrThrow()
            }
            val report = BackupExportManager.validateArchive(archive, wasEncrypted = isEncrypted)
            archive to report
        }
    }

    suspend fun applyValidatedBackup(archive: FullBackupArchive): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            db.withTransaction {
                dao.clearSnapshots()
                dao.clearDecisions()
                dao.clearMeasurements()
                dao.clearSetLogs()
                dao.clearSessions()
                dao.clearPlannedExercises()
                dao.clearTrainingDays()
                dao.clearMesocycles()
                dao.clearMuscleTargets()
                dao.clearEquipment()
                dao.clearProgressPhotos()
                dao.clearDecisionAudits()
                dao.clearExercises()

                dao.insertExercises(archive.exercises)
                dao.upsertEquipmentList(archive.equipment)
                dao.upsertMuscleTargets(archive.muscleTargets)
                archive.mesocycles.forEach { dao.insertMesocycle(it) }
                archive.trainingDays.forEach { dao.insertTrainingDay(it) }
                dao.insertPlannedExercises(archive.plannedExercises)
                archive.sessions.forEach { dao.insertSession(it) }
                dao.insertSetLogs(archive.setLogs)
                archive.measurements.forEach { dao.insertMeasurement(it) }
                dao.insertDecisions(archive.decisions)
                archive.snapshots.forEach { dao.insertSnapshot(it) }
                archive.progressPhotos.forEach { dao.insertProgressPhoto(it) }
                dao.insertDecisionAudits(archive.decisionAudits)
            }
            "Restored ${archive.sessions.size} workouts, ${archive.exercises.size} exercises, and ${archive.measurements.size} measurements."
        }
    }

    suspend fun restoreFromBackupJson(json: String): Result<String> = withContext(Dispatchers.IO) {
        val inspected = inspectBackupJson(json)
        if (inspected.isFailure) return@withContext Result.failure(inspected.exceptionOrNull()!!)
        val (archive, report) = inspected.getOrThrow()
        if (!report.isValid) {
            return@withContext Result.failure(IllegalStateException(report.errors.joinToString(" ")))
        }
        applyValidatedBackup(archive)
    }

    suspend fun exportWorkoutsCsv(unit: WeightUnit): String = withContext(Dispatchers.IO) {
        BackupExportManager.buildWorkoutsCsv(
            sessions = dao.getAllSessionsOnce(),
            setLogs = dao.getAllSetLogsOnce(),
            exercises = dao.getAllExercisesOnce(),
            unit = unit
        )
    }

    suspend fun exportMeasurementsCsv(unit: WeightUnit): String = withContext(Dispatchers.IO) {
        BackupExportManager.buildMeasurementsCsv(
            measurements = dao.getAllMeasurementsOnce(),
            unit = unit
        )
    }

    suspend fun exportTrainingReportText(unit: WeightUnit): String = withContext(Dispatchers.IO) {
        val prefs = prefsRepo.userPrefs.first()
        val mesos = dao.getMesocyclesOnce()
        val active = mesos.firstOrNull { it.isActive } ?: mesos.firstOrNull()
        val exercisesById = dao.getAllExercisesOnce().associateBy { it.id }
        val sessions = dao.getAllSessionsOnce()
        val sets = dao.getAllSetLogsOnce()
        val measurements = dao.getAllMeasurementsOnce()
        val targets = dao.getMuscleTargetsOnce().associateBy { it.muscle() }
        val days = if (active != null) dao.getTrainingDaysOnce(active.id) else emptyList()
        val plannedByDay = dao.getAllPlannedExercisesOnce().groupBy { it.trainingDayId }

        val dataQuality = DataQualityEngine.audit(sessions, sets, exercisesById, plannedByDay)
        val vol = VolumeEngine.computeWeeklyVolume(sets, exercisesById, targets, prefs.indirectVolumeWeight)
        val rec = RecoveryEngine.estimateRecovery(sets, exercisesById)
        val vTaper = com.example.domain.VTaperEngine.analyze(measurements, vol, prefs.targetShoulderToWaist)
        val report = com.example.domain.ReportEngine.buildReport(sessions, sets, exercisesById)
        val overlaps = com.example.domain.OverlapEngine.analyzeWeeklyOverlap(days, plannedByDay, exercisesById)

        buildString {
            appendLine("SMART HYPERTROPHY COACH — TRAINING REPORT")
            appendLine("Generated locally (deterministic analytics, offline)")
            appendLine("====================================================")
            active?.let {
                appendLine("Active Mesocycle: ${it.name} (Week ${it.currentWeek}/${it.totalWeeks}, ${it.currentPhase().displayName})")
            }
            appendLine("Data Reliability: ${dataQuality.reliability.displayName} (${dataQuality.scorePercent}%) — ${dataQuality.summaryLabel}")
            appendLine("Completed Sessions: ${report.completedSessions}")
            appendLine("Total Working Sets: ${report.totalWorkingSets}")
            appendLine("Total Tonnage: ${String.format(java.util.Locale.US, "%.0f", unit.fromKg(report.totalTonnageKg))} ${unit.symbol}")
            appendLine("Avg RIR: ${String.format(java.util.Locale.US, "%.2f", report.avgRir)} | Avg Quality: ${String.format(java.util.Locale.US, "%.2f", report.avgExecutionQuality)}/5")
            appendLine("Active Streak: ${report.currentStreakWeeks} weeks")
            appendLine("Systemic Readiness: ${rec.systemicReadinessPercent}%")
            appendLine()
            appendLine("V-TAPER ANALYTICS")
            appendLine("Shoulder:Waist Ratio: ${vTaper.latestShoulderToWaist?.let { String.format(java.util.Locale.US, "%.3f", it) } ?: "N/A"} (Goal ${String.format(java.util.Locale.US, "%.2f", vTaper.targetRatio)})")
            appendLine("Chest:Waist Ratio: ${vTaper.latestChestToWaist?.let { String.format(java.util.Locale.US, "%.3f", it) } ?: "N/A"}")
            appendLine("Balance Score: ${vTaper.vTaperBalanceScore}/100 | Limiting Factor: ${vTaper.limitingFactor}")
            appendLine()
            appendLine("WEEKLY EFFECTIVE VOLUME (DIRECT + INDIRECT)")
            vol.forEach { m ->
                appendLine(
                    String.format(
                        java.util.Locale.US,
                        "- %-16s %4.1fd + %4.1fi = %4.1f  [MEV %.1f / MAV %.1f / MRV %.1f]  (%s)",
                        m.muscle.displayName, m.directSets, m.indirectSets, m.totalEffectiveSets, m.mev, m.mav, m.mrv, m.zone.label
                    )
                )
            }
            appendLine()
            appendLine("TOP PROGRESSING LIFTS (e1RM %)")
            if (report.topProgressedExercises.isEmpty()) appendLine("- Not enough multi-session data yet")
            else report.topProgressedExercises.forEach { (n, p) ->
                appendLine(String.format(java.util.Locale.US, "- %s: %+.1f%%", n, p))
            }
            appendLine()
            appendLine("PLATEAU WATCHLIST")
            if (report.plateauedExercises.isEmpty()) appendLine("- None detected")
            else report.plateauedExercises.forEach { appendLine("- $it") }
            appendLine()
            appendLine("CONSECUTIVE-DAY OVERLAP RISKS")
            if (overlaps.isEmpty()) appendLine("- Clean recovery spacing across week")
            else overlaps.forEach { o ->
                appendLine("- ${o.muscle.displayName}: ${o.dayPairLabel} (${o.severity.label}, ${if (o.directOverlap) "direct" else "indirect"})")
            }
        }
    }

    suspend fun resetAllData() = withContext(Dispatchers.IO) {
        db.withTransaction {
            dao.clearSnapshots()
            dao.clearDecisions()
            dao.clearMeasurements()
            dao.clearSetLogs()
            dao.clearSessions()
            dao.clearPlannedExercises()
            dao.clearTrainingDays()
            dao.clearMesocycles()
            dao.clearMuscleTargets()
            dao.clearEquipment()
            dao.clearProgressPhotos()
            dao.clearDecisionAudits()
            dao.clearExercises()
        }
        SeedData.ensureBaseSeeded(dao)
    }
}
