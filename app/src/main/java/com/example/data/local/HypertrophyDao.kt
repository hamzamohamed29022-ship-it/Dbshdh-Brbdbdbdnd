package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HypertrophyDao {

    // Exercises
    @Query("SELECT * FROM exercises ORDER BY primaryMuscle, name")
    fun observeAllExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY primaryMuscle, name")
    suspend fun getAllExercisesOnce(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getExerciseById(id: Long): ExerciseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercise(exercise: ExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercises(exercises: List<ExerciseEntity>): List<Long>

    @Update
    suspend fun updateExercise(exercise: ExerciseEntity)

    @Delete
    suspend fun deleteExercise(exercise: ExerciseEntity)

    // Equipment
    @Query("SELECT * FROM equipment_availability ORDER BY equipmentType")
    fun observeEquipment(): Flow<List<EquipmentAvailabilityEntity>>

    @Query("SELECT * FROM equipment_availability ORDER BY equipmentType")
    suspend fun getEquipmentOnce(): List<EquipmentAvailabilityEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEquipment(item: EquipmentAvailabilityEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEquipmentList(items: List<EquipmentAvailabilityEntity>)

    // Muscle Targets
    @Query("SELECT * FROM muscle_targets")
    fun observeMuscleTargets(): Flow<List<MuscleTargetEntity>>

    @Query("SELECT * FROM muscle_targets")
    suspend fun getMuscleTargetsOnce(): List<MuscleTargetEntity>

    @Query("SELECT * FROM muscle_targets WHERE muscleGroup = :muscleGroup")
    suspend fun getMuscleTarget(muscleGroup: String): MuscleTargetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMuscleTarget(target: MuscleTargetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMuscleTargets(targets: List<MuscleTargetEntity>)

    // Mesocycles
    @Query("SELECT * FROM mesocycles ORDER BY isActive DESC, startDateMillis DESC")
    fun observeMesocycles(): Flow<List<MesocycleEntity>>

    @Query("SELECT * FROM mesocycles ORDER BY isActive DESC, startDateMillis DESC")
    suspend fun getMesocyclesOnce(): List<MesocycleEntity>

    @Query("SELECT * FROM mesocycles WHERE id = :id")
    suspend fun getMesocycleById(id: Long): MesocycleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMesocycle(mesocycle: MesocycleEntity): Long

    @Update
    suspend fun updateMesocycle(mesocycle: MesocycleEntity)

    @Query("DELETE FROM mesocycles WHERE id = :id")
    suspend fun deleteMesocycleById(id: Long)

    @Query("UPDATE mesocycles SET isActive = CASE WHEN id = :activeId THEN 1 ELSE 0 END")
    suspend fun setActiveMesocycle(activeId: Long)

    // Training Days
    @Query("SELECT * FROM training_days ORDER BY mesocycleId, dayOfWeek")
    fun observeAllTrainingDays(): Flow<List<TrainingDayEntity>>

    @Query("SELECT * FROM training_days WHERE mesocycleId = :mesocycleId ORDER BY dayOfWeek")
    fun observeTrainingDays(mesocycleId: Long): Flow<List<TrainingDayEntity>>

    @Query("SELECT * FROM training_days WHERE mesocycleId = :mesocycleId ORDER BY dayOfWeek")
    suspend fun getTrainingDaysOnce(mesocycleId: Long): List<TrainingDayEntity>

    @Query("SELECT * FROM training_days ORDER BY mesocycleId, dayOfWeek")
    suspend fun getAllTrainingDaysOnce(): List<TrainingDayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrainingDay(day: TrainingDayEntity): Long

    @Update
    suspend fun updateTrainingDay(day: TrainingDayEntity)

    @Query("DELETE FROM training_days WHERE mesocycleId = :mesocycleId")
    suspend fun deleteTrainingDaysForMesocycle(mesocycleId: Long)

    // Planned Exercises
    @Query("SELECT * FROM planned_exercises ORDER BY trainingDayId, sortOrder")
    fun observeAllPlannedExercises(): Flow<List<PlannedExerciseEntity>>

    @Query("SELECT * FROM planned_exercises WHERE trainingDayId = :dayId ORDER BY sortOrder")
    fun observePlannedExercisesForDay(dayId: Long): Flow<List<PlannedExerciseEntity>>

    @Query("SELECT * FROM planned_exercises WHERE id = :id")
    suspend fun getPlannedExerciseById(id: Long): PlannedExerciseEntity?

    @Query("SELECT * FROM planned_exercises ORDER BY trainingDayId, sortOrder")
    suspend fun getAllPlannedExercisesOnce(): List<PlannedExerciseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlannedExercise(item: PlannedExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlannedExercises(items: List<PlannedExerciseEntity>)

    @Update
    suspend fun updatePlannedExercise(item: PlannedExerciseEntity)

    @Query("DELETE FROM planned_exercises WHERE id = :id")
    suspend fun deletePlannedExerciseById(id: Long)

    @Query("DELETE FROM planned_exercises WHERE trainingDayId = :dayId")
    suspend fun deletePlannedExercisesForDay(dayId: Long)

    // Workout Sessions
    @Query("SELECT * FROM workout_sessions ORDER BY startedAtMillis DESC")
    fun observeAllSessions(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE isCompleted = 0 ORDER BY startedAtMillis DESC LIMIT 1")
    fun observeActiveSession(): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    suspend fun getSessionById(id: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions ORDER BY startedAtMillis DESC")
    suspend fun getAllSessionsOnce(): List<WorkoutSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Query("DELETE FROM workout_sessions WHERE id = :id")
    suspend fun deleteSessionById(id: Long)

    // Set Logs
    @Query("SELECT * FROM set_logs ORDER BY completedAtMillis DESC")
    fun observeAllSetLogs(): Flow<List<SetLogEntity>>

    @Query("SELECT * FROM set_logs WHERE sessionId = :sessionId ORDER BY exerciseOrder, setNumber")
    fun observeSetLogsForSession(sessionId: Long): Flow<List<SetLogEntity>>

    @Query("SELECT * FROM set_logs WHERE sessionId = :sessionId ORDER BY exerciseOrder, setNumber")
    suspend fun getSetLogsForSessionOnce(sessionId: Long): List<SetLogEntity>

    @Query("SELECT * FROM set_logs ORDER BY completedAtMillis ASC")
    suspend fun getAllSetLogsOnce(): List<SetLogEntity>

    @Query("SELECT * FROM set_logs WHERE exerciseId = :exerciseId AND isCompleted = 1 ORDER BY completedAtMillis DESC LIMIT :limit")
    suspend fun getRecentSetsForExercise(exerciseId: Long, limit: Int = 40): List<SetLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSetLog(setLog: SetLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSetLogs(setLogs: List<SetLogEntity>)

    @Update
    suspend fun updateSetLog(setLog: SetLogEntity)

    @Query("DELETE FROM set_logs WHERE id = :id")
    suspend fun deleteSetLogById(id: Long)

    @Query("DELETE FROM set_logs WHERE sessionId = :sessionId AND exerciseId = :exerciseId")
    suspend fun deleteSetLogsForExerciseInSession(sessionId: Long, exerciseId: Long)

    // Measurements
    @Query("SELECT * FROM body_measurements ORDER BY recordedAtMillis DESC")
    fun observeAllMeasurements(): Flow<List<BodyMeasurementEntity>>

    @Query("SELECT * FROM body_measurements ORDER BY recordedAtMillis ASC")
    suspend fun getAllMeasurementsOnce(): List<BodyMeasurementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeasurement(measurement: BodyMeasurementEntity): Long

    @Update
    suspend fun updateMeasurement(measurement: BodyMeasurementEntity)

    @Query("DELETE FROM body_measurements WHERE id = :id")
    suspend fun deleteMeasurementById(id: Long)

    // Coach Decisions
    @Query("SELECT * FROM coach_decisions ORDER BY createdAtMillis DESC")
    fun observeAllDecisions(): Flow<List<CoachDecisionEntity>>

    @Query("SELECT * FROM coach_decisions WHERE status = 'PENDING' ORDER BY createdAtMillis DESC")
    fun observePendingDecisions(): Flow<List<CoachDecisionEntity>>

    @Query("SELECT * FROM coach_decisions WHERE id = :id")
    suspend fun getDecisionById(id: Long): CoachDecisionEntity?

    @Query("SELECT * FROM coach_decisions ORDER BY createdAtMillis DESC")
    suspend fun getAllDecisionsOnce(): List<CoachDecisionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDecision(decision: CoachDecisionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDecisions(decisions: List<CoachDecisionEntity>)

    @Update
    suspend fun updateDecision(decision: CoachDecisionEntity)

    @Query("DELETE FROM coach_decisions WHERE status = 'PENDING' AND targetPlannedExerciseId = :plannedId AND decisionType = :type")
    suspend fun clearDuplicatePendingDecisions(plannedId: Long, type: String)

    // Rollback Snapshots
    @Query("SELECT * FROM rollback_snapshots ORDER BY createdAtMillis DESC")
    fun observeRollbackSnapshots(): Flow<List<RollbackSnapshotEntity>>

    @Query("SELECT * FROM rollback_snapshots WHERE id = :id")
    suspend fun getSnapshotById(id: Long): RollbackSnapshotEntity?

    @Query("SELECT * FROM rollback_snapshots ORDER BY createdAtMillis DESC")
    suspend fun getAllSnapshotsOnce(): List<RollbackSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: RollbackSnapshotEntity): Long

    @Update
    suspend fun updateSnapshot(snapshot: RollbackSnapshotEntity)

    // Counts & Cleanup for restore
    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun countExercises(): Int

    @Query("SELECT COUNT(*) FROM workout_sessions")
    suspend fun countSessions(): Int

    @Query("DELETE FROM rollback_snapshots")
    suspend fun clearSnapshots()

    @Query("DELETE FROM coach_decisions")
    suspend fun clearDecisions()

    @Query("DELETE FROM body_measurements")
    suspend fun clearMeasurements()

    @Query("DELETE FROM set_logs")
    suspend fun clearSetLogs()

    @Query("DELETE FROM workout_sessions")
    suspend fun clearSessions()

    @Query("DELETE FROM planned_exercises")
    suspend fun clearPlannedExercises()

    @Query("DELETE FROM training_days")
    suspend fun clearTrainingDays()

    @Query("DELETE FROM mesocycles")
    suspend fun clearMesocycles()

    @Query("DELETE FROM muscle_targets")
    suspend fun clearMuscleTargets()

    @Query("DELETE FROM equipment_availability")
    suspend fun clearEquipment()

    // Progress Photos (stored locally in app-private storage)
    @Query("SELECT * FROM progress_photos ORDER BY recordedAtMillis DESC")
    fun observeAllProgressPhotos(): Flow<List<ProgressPhotoEntity>>

    @Query("SELECT * FROM progress_photos ORDER BY recordedAtMillis DESC")
    suspend fun getAllProgressPhotosOnce(): List<ProgressPhotoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgressPhoto(photo: ProgressPhotoEntity): Long

    @Update
    suspend fun updateProgressPhoto(photo: ProgressPhotoEntity)

    @Query("DELETE FROM progress_photos WHERE id = :id")
    suspend fun deleteProgressPhotoById(id: Long)

    @Query("DELETE FROM progress_photos")
    suspend fun clearProgressPhotos()

    // Decision Audit Logs (Master Decision Intelligence transparency & outcome verification)
    @Query("SELECT * FROM decision_audit_logs ORDER BY createdAtMillis DESC")
    fun observeAllDecisionAudits(): Flow<List<DecisionAuditEntity>>

    @Query("SELECT * FROM decision_audit_logs ORDER BY createdAtMillis DESC")
    suspend fun getAllDecisionAuditsOnce(): List<DecisionAuditEntity>

    @Query("SELECT * FROM decision_audit_logs WHERE decisionId = :decisionId LIMIT 1")
    suspend fun getAuditForDecision(decisionId: Long): DecisionAuditEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDecisionAudit(audit: DecisionAuditEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDecisionAudits(audits: List<DecisionAuditEntity>)

    @Update
    suspend fun updateDecisionAudit(audit: DecisionAuditEntity)

    @Query("DELETE FROM decision_audit_logs")
    suspend fun clearDecisionAudits()

    @Query("DELETE FROM exercises")
    suspend fun clearExercises()
}
