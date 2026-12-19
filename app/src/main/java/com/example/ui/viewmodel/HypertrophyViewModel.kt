package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.model.MesocyclePhase
import com.example.data.model.MuscleGroup
import com.example.data.model.SpecializationLevel
import com.example.data.model.WeightUnit
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserPrefs
import com.example.data.backup.BackupValidationReport
import com.example.data.backup.FullBackupArchive
import com.example.data.repository.HypertrophyRepository
import com.example.domain.CounterfactualChange
import com.example.domain.CounterfactualResult
import com.example.domain.CounterfactualSimulatorEngine
import com.example.domain.DataQualityEngine
import com.example.domain.DataQualityReport
import com.example.domain.GripFatigueEngine
import com.example.domain.GripFatigueLevel
import com.example.domain.GripFatigueSnapshot
import com.example.domain.InterferenceEngine
import com.example.domain.LongTermPredictorEngine
import com.example.domain.LongTermProjectionReport
import com.example.domain.MuscleVolumeReport
import com.example.domain.OverlapConflict
import com.example.domain.OverlapEngine
import com.example.domain.ProgramSimulator
import com.example.domain.ProgressionEngine
import com.example.domain.RecoveryEngine
import com.example.domain.RecoverySnapshot
import com.example.domain.ReportEngine
import com.example.domain.IndividualResponseProfile
import com.example.domain.OutcomeAccuracySummary
import com.example.domain.OutcomeVerificationEngine
import com.example.domain.ResponseLearningEngine
import com.example.domain.SessionOptimizationResult
import com.example.domain.SessionOptimizerEngine
import com.example.domain.SimulationResult
import com.example.domain.SubstitutionRecommendation
import com.example.domain.TrainingReportSummary
import com.example.domain.VTaperEngine
import com.example.domain.VTaperMetrics
import com.example.domain.VolumeEngine
import com.example.domain.WeeklyInterferenceSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class RestTimerState(
    val isRunning: Boolean = false,
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 120
)

data class MainUiState(
    val isReady: Boolean = false,
    val prefs: UserPrefs = UserPrefs(),
    val exercises: List<ExerciseEntity> = emptyList(),
    val exercisesById: Map<Long, ExerciseEntity> = emptyMap(),
    val equipment: List<EquipmentAvailabilityEntity> = emptyList(),
    val availableEquipmentSet: Set<String> = emptySet(),
    val muscleTargets: List<MuscleTargetEntity> = emptyList(),
    val mesocycles: List<MesocycleEntity> = emptyList(),
    val activeMesocycle: MesocycleEntity? = null,
    val allTrainingDays: List<TrainingDayEntity> = emptyList(),
    val activeDays: List<TrainingDayEntity> = emptyList(),
    val todayDay: TrainingDayEntity? = null,
    val allPlannedExercises: List<PlannedExerciseEntity> = emptyList(),
    val plannedByDayId: Map<Long, List<PlannedExerciseEntity>> = emptyMap(),
    val sessions: List<WorkoutSessionEntity> = emptyList(),
    val activeSession: WorkoutSessionEntity? = null,
    val allSetLogs: List<SetLogEntity> = emptyList(),
    val activeSessionSets: List<SetLogEntity> = emptyList(),
    val measurements: List<BodyMeasurementEntity> = emptyList(),
    val decisions: List<CoachDecisionEntity> = emptyList(),
    val pendingDecisions: List<CoachDecisionEntity> = emptyList(),
    val decisionAudits: List<DecisionAuditEntity> = emptyList(),
    val decisionAuditsByDecisionId: Map<Long, DecisionAuditEntity> = emptyMap(),
    val outcomeSummary: OutcomeAccuracySummary = OutcomeAccuracySummary(),
    val responseProfiles: List<IndividualResponseProfile> = emptyList(),
    val snapshots: List<RollbackSnapshotEntity> = emptyList(),
    val progressPhotos: List<ProgressPhotoEntity> = emptyList(),
    val activeGripFatigue: GripFatigueSnapshot = GripFatigueSnapshot(0, GripFatigueLevel.FRESH, 0, 0, 0),
    val volumeReports: List<MuscleVolumeReport> = emptyList(),
    val recovery: RecoverySnapshot = RecoverySnapshot(emptyList(), 100, MuscleGroup.entries.size, 0),
    val overlapConflicts: List<OverlapConflict> = emptyList(),
    val vTaper: VTaperMetrics = VTaperMetrics(null, null, null, 1.618, 0, 0.0, 0.0, 0.0, 0.0, 0, null, null, ""),
    val report: TrainingReportSummary = TrainingReportSummary(0, 0, 0.0, 0.0, 0.0, 0, emptyList(), emptyList(), emptyList()),
    val dataQuality: DataQualityReport = DataQualityEngine.empty(),
    val interferenceSummary: WeeklyInterferenceSummary = WeeklyInterferenceSummary(emptyList(), emptyMap(), 0.0, 0.0, 0.0, 0),
    val longTermProjection: LongTermProjectionReport = LongTermProjectionReport(16, emptyList(), emptyList(), com.example.data.model.ConfidenceLevel.LOW, 1.8, LongTermPredictorEngine.DISCLAIMER),
    val projectionHorizonWeeks: Int = 16,
    val isBackupOverdue: Boolean = false,
    val backupReminderReason: String? = null,
    val programSimulation: SimulationResult? = null
)

class HypertrophyViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = HypertrophyRepository(
        db = HypertrophyDatabase.getInstance(application),
        prefsRepo = UserPreferencesRepository(application)
    )

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _projectionHorizonWeeks = MutableStateFlow(16)

    private val _restTimer = MutableStateFlow(RestTimerState())
    val restTimer: StateFlow<RestTimerState> = _restTimer.asStateFlow()
    private var timerJob: Job? = null

    init {
        viewModelScope.launch {
            repo.ensureInitialized()
        }
    }

    private val coreA = combine(
        repo.userPrefs,
        repo.exercises,
        repo.equipment,
        repo.muscleTargets,
        repo.mesocycles
    ) { prefs, ex, eq, mt, meso -> CoreA(prefs, ex, eq, mt, meso) }

    private val coreB = combine(
        repo.trainingDays,
        repo.plannedExercises,
        repo.sessions,
        repo.setLogs,
        repo.measurements
    ) { days, planned, sessions, sets, meas -> CoreB(days, planned, sessions, sets, meas) }

    private val coreC = combine(
        repo.decisions,
        repo.rollbackSnapshots,
        repo.progressPhotos,
        _projectionHorizonWeeks,
        repo.decisionAudits
    ) { dec, snaps, photos, horizon, audits -> CoreC(dec, snaps, photos, horizon, audits) }

    val uiState: StateFlow<MainUiState> = combine(coreA, coreB, coreC) { a, b, c ->
        val decisions = c.decisions
        val snapshots = c.snapshots
        val photos = c.photos
        val horizonWeeks = c.horizonWeeks
        val audits = c.audits
        val exById = a.exercises.associateBy { it.id }
        val availEq = a.equipment.filter { it.isAvailable }.map { it.equipmentType }.toSet()
        val activeMeso = a.mesocycles.firstOrNull { it.isActive } ?: a.mesocycles.firstOrNull()
        val activeDays = if (activeMeso != null) {
            b.days.filter { it.mesocycleId == activeMeso.id }.sortedBy { it.dayOfWeek }
        } else emptyList()

        val cal = Calendar.getInstance()
        val dowIndex = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Mon=0 .. Sun=6
        val todayDay = activeDays.find { it.dayOfWeek == dowIndex } ?: activeDays.firstOrNull { !it.isRestDay }

        val plannedByDay = b.planned.groupBy { it.trainingDayId }.mapValues { (_, list) -> list.sortedBy { it.sortOrder } }
        val activeSession = b.sessions.firstOrNull { !it.isCompleted }
        val activeSets = if (activeSession != null) {
            b.sets.filter { it.sessionId == activeSession.id }.sortedWith(compareBy({ it.exerciseOrder }, { it.setNumber }))
        } else emptyList()
        val gripSnapshot = GripFatigueEngine.estimateSessionGripFatigue(activeSets, exById)

        val targetsByMuscle = a.muscleTargets.associateBy { it.muscle() }
        val volReports = VolumeEngine.computeWeeklyVolume(
            setLogs = b.sets,
            exercisesById = exById,
            targetsByMuscle = targetsByMuscle,
            indirectScale = a.prefs.indirectVolumeWeight
        )
        val recovery = RecoveryEngine.estimateRecovery(b.sets, exById)
        val overlaps = OverlapEngine.analyzeWeeklyOverlap(activeDays, plannedByDay, exById)
        val vTaper = VTaperEngine.analyze(b.measurements, volReports, a.prefs.targetShoulderToWaist)
        val report = ReportEngine.buildReport(b.sessions, b.sets, exById)
        val dataQuality = DataQualityEngine.audit(b.sessions, b.sets, exById, plannedByDay, b.measurements)
        val liveAudits = OutcomeVerificationEngine.verifyAndMerge(audits, b.sets, dataQuality)
        val outcomeSummary = OutcomeVerificationEngine.summarize(liveAudits, b.sets, dataQuality)
        val responseProfiles = ResponseLearningEngine.buildProfiles(b.sets, exById, dataQuality, liveAudits)
        val interference = InterferenceEngine.analyzeWeekly(activeDays, plannedByDay, exById)
        val longTermProjection = LongTermPredictorEngine.predict(
            sessions = b.sessions,
            setLogs = b.sets,
            exercisesById = exById,
            volumeReports = volReports,
            dataQuality = dataQuality,
            horizonWeeks = horizonWeeks
        )
        val sim = ProgramSimulator.simulate(activeDays, plannedByDay, exById, targetsByMuscle, a.prefs.indirectVolumeWeight)

        val nowMs = System.currentTimeMillis()
        val completedCount = b.sessions.count { it.isCompleted }
        val fourteenDaysMs = 14L * 24L * 3600_000L
        val unsavedSessions = (completedCount - a.prefs.lastBackupSessionCount).coerceAtLeast(0)
        val backupReason = when {
            completedCount == 0 -> null
            a.prefs.lastBackupExportMillis == 0L -> "No backup exported yet ($completedCount workout${if (completedCount == 1) "" else "s"} at risk if app is removed)"
            nowMs - a.prefs.lastBackupExportMillis >= fourteenDaysMs -> {
                val days = ((nowMs - a.prefs.lastBackupExportMillis) / (24L * 3600_000L)).toInt()
                "Last backup was $days days ago"
            }
            unsavedSessions > 0 -> "$unsavedSessions new workout${if (unsavedSessions == 1) "" else "s"} since last backup"
            else -> null
        }

        MainUiState(
            isReady = true,
            prefs = a.prefs,
            exercises = a.exercises,
            exercisesById = exById,
            equipment = a.equipment,
            availableEquipmentSet = availEq,
            muscleTargets = a.muscleTargets,
            mesocycles = a.mesocycles,
            activeMesocycle = activeMeso,
            allTrainingDays = b.days,
            activeDays = activeDays,
            todayDay = todayDay,
            allPlannedExercises = b.planned,
            plannedByDayId = plannedByDay,
            sessions = b.sessions,
            activeSession = activeSession,
            allSetLogs = b.sets,
            activeSessionSets = activeSets,
            measurements = b.measurements,
            decisions = decisions,
            pendingDecisions = decisions.filter { it.status == "PENDING" },
            decisionAudits = liveAudits,
            decisionAuditsByDecisionId = liveAudits.associateBy { it.decisionId },
            outcomeSummary = outcomeSummary,
            responseProfiles = responseProfiles,
            snapshots = snapshots,
            progressPhotos = photos,
            activeGripFatigue = gripSnapshot,
            volumeReports = volReports,
            recovery = recovery,
            overlapConflicts = overlaps,
            vTaper = vTaper,
            report = report,
            dataQuality = dataQuality,
            interferenceSummary = interference,
            longTermProjection = longTermProjection,
            projectionHorizonWeeks = horizonWeeks,
            isBackupOverdue = backupReason != null,
            backupReminderReason = backupReason,
            programSimulation = sim
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainUiState())

    private data class CoreA(
        val prefs: UserPrefs,
        val exercises: List<ExerciseEntity>,
        val equipment: List<EquipmentAvailabilityEntity>,
        val muscleTargets: List<MuscleTargetEntity>,
        val mesocycles: List<MesocycleEntity>
    )

    private data class CoreB(
        val days: List<TrainingDayEntity>,
        val planned: List<PlannedExerciseEntity>,
        val sessions: List<WorkoutSessionEntity>,
        val sets: List<SetLogEntity>,
        val measurements: List<BodyMeasurementEntity>
    )

    private data class CoreC(
        val decisions: List<CoachDecisionEntity>,
        val snapshots: List<RollbackSnapshotEntity>,
        val photos: List<ProgressPhotoEntity>,
        val horizonWeeks: Int,
        val audits: List<DecisionAuditEntity>
    )

    fun clearStatusMessage() { _statusMessage.value = null }
    private fun postMessage(msg: String) { _statusMessage.value = msg }

    // Rest Timer
    fun startRestTimer(seconds: Int) {
        timerJob?.cancel()
        val target = seconds.coerceIn(15, 420)
        _restTimer.value = RestTimerState(isRunning = true, remainingSeconds = target, totalSeconds = target)
        timerJob = viewModelScope.launch {
            while (_restTimer.value.remainingSeconds > 0 && _restTimer.value.isRunning) {
                delay(1000L)
                _restTimer.value = _restTimer.value.copy(
                    remainingSeconds = (_restTimer.value.remainingSeconds - 1).coerceAtLeast(0)
                )
            }
            if (_restTimer.value.remainingSeconds == 0 && _restTimer.value.isRunning) {
                _restTimer.value = _restTimer.value.copy(isRunning = false)
                triggerHapticPulse()
                postMessage("Rest complete — ready for next working set.")
            }
        }
    }

    fun adjustRestTimer(deltaSeconds: Int) {
        val current = _restTimer.value
        val next = (current.remainingSeconds + deltaSeconds).coerceAtLeast(0)
        _restTimer.value = current.copy(remainingSeconds = next, totalSeconds = maxOf(current.totalSeconds, next))
    }

    fun stopRestTimer() {
        timerJob?.cancel()
        _restTimer.value = RestTimerState(isRunning = false, remainingSeconds = 0, totalSeconds = uiState.value.prefs.defaultRestSeconds)
    }

    private fun triggerHapticPulse() {
        if (!uiState.value.prefs.hapticsEnabled) return
        val ctx = getApplication<Application>()
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                it.vibrate(VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                it.vibrate(180L)
            }
        }
    }

    // Session Logging Actions
    fun startWorkoutFromDay(day: TrainingDayEntity, onStarted: () -> Unit = {}) {
        viewModelScope.launch {
            repo.startSessionFromDay(day)
            onStarted()
        }
    }

    fun startBlankWorkout(onStarted: () -> Unit = {}) {
        viewModelScope.launch {
            repo.startBlankSession("Freestyle Hypertrophy")
            onStarted()
        }
    }

    fun addExerciseToActiveSession(exerciseId: Long) {
        val s = uiState.value.activeSession ?: return
        viewModelScope.launch {
            repo.addExerciseToSession(s.id, exerciseId)
        }
    }

    fun addSetToActiveExercise(exerciseId: Long) {
        val s = uiState.value.activeSession ?: return
        viewModelScope.launch {
            repo.addSetToExerciseInSession(s.id, exerciseId)
        }
    }

    fun updateSetLog(setLog: SetLogEntity, completedNow: Boolean = false) {
        viewModelScope.launch {
            repo.updateSetLog(setLog)
            if (completedNow && uiState.value.prefs.autoStartRestTimer) {
                startRestTimer(setLog.restSecondsActual.takeIf { it > 0 } ?: uiState.value.prefs.defaultRestSeconds)
            }
        }
    }

    fun deleteSetLog(id: Long) {
        viewModelScope.launch { repo.deleteSetLog(id) }
    }

    fun removeExerciseFromActiveSession(exerciseId: Long) {
        val s = uiState.value.activeSession ?: return
        viewModelScope.launch { repo.removeExerciseFromSession(s.id, exerciseId) }
    }

    fun swapExerciseInActiveSession(oldExerciseId: Long, newExerciseId: Long) {
        val s = uiState.value.activeSession ?: return
        viewModelScope.launch {
            repo.swapExerciseInActiveSession(s.id, oldExerciseId, newExerciseId)
            postMessage("Exercise swapped (kept slot order & set count).")
        }
    }

    fun deleteCompletedSession(sessionId: Long) {
        viewModelScope.launch {
            repo.deleteSession(sessionId)
            postMessage("Workout session deleted.")
        }
    }

    fun discardActiveSession() {
        val s = uiState.value.activeSession ?: return
        viewModelScope.launch {
            stopRestTimer()
            repo.discardSession(s.id)
            postMessage("Active session discarded.")
        }
    }

    fun finishActiveSession(perceivedFatigue: Int, notes: String, onDone: (Int) -> Unit = {}) {
        val s = uiState.value.activeSession ?: return
        viewModelScope.launch {
            stopRestTimer()
            val newProposals = repo.finishSession(s.id, perceivedFatigue, notes)
            postMessage("Session saved. $newProposals coach update${if (newProposals == 1) "" else "s"} ready for review.")
            onDone(newProposals)
        }
    }

    // Coach Decisions & Rollback
    fun runAnalysisNow() {
        viewModelScope.launch {
            val count = repo.runCoachAnalysis()
            postMessage("Deterministic analysis complete: $count recommendation${if (count == 1) "" else "s"} queued.")
        }
    }

    fun approveDecision(
        id: Long,
        overrideWeightKg: Double? = null,
        overrideRepsMin: Int? = null,
        overrideRepsMax: Int? = null,
        overrideSets: Int? = null
    ) {
        viewModelScope.launch {
            repo.approveDecision(id, overrideWeightKg, overrideRepsMin, overrideRepsMax, overrideSets)
            postMessage("Approved & applied. Rollback snapshot saved.")
        }
    }

    fun dismissDecision(id: Long) {
        viewModelScope.launch {
            repo.dismissDecision(id)
            postMessage("Recommendation dismissed.")
        }
    }

    fun rollbackSnapshot(snapshotId: Long) {
        viewModelScope.launch {
            val ok = repo.rollbackSnapshot(snapshotId)
            postMessage(if (ok) "Rolled back to previous state." else "Snapshot already rolled back.")
        }
    }

    // Program & Mesocycle Actions
    fun setActiveMesocycle(id: Long) {
        viewModelScope.launch {
            repo.setActiveMesocycle(id)
            postMessage("Switched active mesocycle.")
        }
    }

    fun createMesocycle(name: String, totalWeeks: Int, deloadWeek: Int, baseRir: Int) {
        viewModelScope.launch {
            repo.createMesocycle(name, totalWeeks, deloadWeek, baseRir)
            postMessage("Created mesocycle \"$name\".")
        }
    }

    fun updateMesocycleMeta(
        id: Long,
        name: String,
        totalWeeks: Int,
        currentWeek: Int,
        deloadWeek: Int,
        phase: MesocyclePhase,
        baseTargetRir: Int
    ) {
        viewModelScope.launch {
            repo.updateMesocycleMeta(id, name, totalWeeks, currentWeek, deloadWeek, phase, baseTargetRir)
            postMessage("Mesocycle updated.")
        }
    }

    fun updateTrainingDay(day: TrainingDayEntity) {
        viewModelScope.launch { repo.updateTrainingDay(day) }
    }

    fun addPlannedExercise(dayId: Long, exerciseId: Long, sets: Int, repMin: Int, repMax: Int, rir: Int, weightKg: Double) {
        viewModelScope.launch {
            repo.addPlannedExercise(dayId, exerciseId, sets, repMin, repMax, rir, weightKg)
            postMessage("Added exercise to day.")
        }
    }

    fun updatePlannedExercise(item: PlannedExerciseEntity) {
        viewModelScope.launch { repo.updatePlannedExercise(item) }
    }

    fun deletePlannedExercise(id: Long) {
        viewModelScope.launch { repo.deletePlannedExercise(id) }
    }

    fun movePlannedExercise(id: Long, direction: Int) {
        viewModelScope.launch { repo.movePlannedExercise(id, direction) }
    }

    fun swapPlannedExercise(plannedId: Long, newExerciseId: Long) {
        viewModelScope.launch {
            repo.swapPlannedExercise(plannedId, newExerciseId)
            postMessage("Exercise swapped (snapshot saved).")
        }
    }

    fun optimizeTrainingDay(day: TrainingDayEntity): SessionOptimizationResult {
        val state = uiState.value
        val planned = state.plannedByDayId[day.id].orEmpty()
        return SessionOptimizerEngine.optimizeDay(day, planned, state.exercisesById)
    }

    fun applyOptimizedDay(result: SessionOptimizationResult) {
        viewModelScope.launch {
            val count = repo.applyOptimizedDay(result.dayName, result.optimizedOrder)
            postMessage(
                if (count > 0) "Applied optimized ${result.dayName} ($count changes, undo snapshots saved)."
                else "Session order and rest intervals are already optimal."
            )
        }
    }

    fun simulateCounterfactual(changes: List<CounterfactualChange>): CounterfactualResult {
        val state = uiState.value
        val targetsByMuscle = state.muscleTargets.associateBy { it.muscle() }
        return CounterfactualSimulatorEngine.simulate(
            baseDays = state.activeDays,
            basePlannedByDayId = state.plannedByDayId,
            changes = changes,
            exercisesById = state.exercisesById,
            targetsByMuscle = targetsByMuscle,
            indirectScale = state.prefs.indirectVolumeWeight
        )
    }

    fun applyCounterfactualScenario(result: CounterfactualResult) {
        viewModelScope.launch {
            val label = result.appliedChanges.joinToString(", ") { it.summaryLabel }.take(48)
            val count = repo.applyCounterfactualScenario(result.projectedDays, result.projectedPlannedByDayId, label)
            postMessage("Scenario applied ($count lift${if (count == 1) "" else "s"} updated, rollback snapshots saved).")
        }
    }

    fun setProjectionHorizonWeeks(weeks: Int) {
        _projectionHorizonWeeks.value = weeks.coerceIn(8, 36)
    }

    fun updateMuscleSpecialization(
        muscle: MuscleGroup,
        mev: Double,
        mav: Double,
        mrv: Double,
        specialization: SpecializationLevel
    ) {
        viewModelScope.launch {
            repo.updateMuscleTarget(muscle, mev, mav, mrv, specialization)
            postMessage("${muscle.displayName} set to ${specialization.displayName}.")
        }
    }

    fun getSubstitutionsFor(exercise: ExerciseEntity): List<SubstitutionRecommendation> {
        val state = uiState.value
        return ProgressionEngine.findBestSubstitutions(
            source = exercise,
            allExercises = state.exercises,
            availableEquipment = state.availableEquipmentSet,
            excludeId = exercise.id
        )
    }

    // Measurements
    fun saveMeasurement(m: BodyMeasurementEntity) {
        viewModelScope.launch {
            repo.saveMeasurement(m)
            postMessage("Body measurements recorded.")
        }
    }

    fun deleteMeasurement(id: Long) {
        viewModelScope.launch { repo.deleteMeasurement(id) }
    }

    // Progress Photos (local app-private storage, zero broad permissions)
    fun saveProgressPhotoFromUri(uri: android.net.Uri, angleTag: String, notes: String) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val savedPath = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val dir = java.io.File(ctx.filesDir, "progress_photos").apply { mkdirs() }
                    val file = java.io.File(dir, "photo_${System.currentTimeMillis()}.jpg")
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Could not read selected image.")
                    file.absolutePath
                }.getOrNull()
            }
            if (savedPath != null) {
                val latestWeight = uiState.value.measurements.maxByOrNull { it.recordedAtMillis }?.bodyWeightKg
                repo.saveProgressPhoto(
                    ProgressPhotoEntity(
                        filePath = savedPath,
                        angleTag = angleTag,
                        bodyWeightKgSnapshot = latestWeight,
                        notes = notes.trim()
                    )
                )
                postMessage("Saved progress photo locally on device.")
            } else {
                postMessage("Failed to import photo locally.")
            }
        }
    }

    fun updateProgressPhoto(photo: ProgressPhotoEntity) {
        viewModelScope.launch {
            repo.updateProgressPhoto(photo)
            postMessage("Saved visual proportion guides locally.")
        }
    }

    fun deleteProgressPhoto(photo: ProgressPhotoEntity) {
        viewModelScope.launch {
            repo.deleteProgressPhoto(photo)
            postMessage("Progress photo deleted from device.")
        }
    }

    // Library & Equipment
    fun saveCustomExercise(exercise: ExerciseEntity) {
        viewModelScope.launch {
            repo.saveExercise(exercise)
            postMessage("Saved \"${exercise.name}\" to exercise database.")
        }
    }

    fun updateExerciseCalibration(exercise: ExerciseEntity) {
        viewModelScope.launch {
            repo.saveExercise(exercise)
            postMessage("Calibrated \"${exercise.name}\" (${exercise.effectiveStepKg()} kg step${if (exercise.isUnilateral) ", L/R" else ""}).")
        }
    }

    fun deleteCustomExercise(exercise: ExerciseEntity) {
        viewModelScope.launch { repo.deleteExercise(exercise) }
    }

    fun toggleEquipment(equipmentType: String, available: Boolean) {
        viewModelScope.launch { repo.setEquipmentAvailable(equipmentType, available) }
    }

    // Preferences
    fun setWeightUnit(unit: WeightUnit) { viewModelScope.launch { repo.setWeightUnit(unit) } }
    fun setDefaultRestSeconds(seconds: Int) { viewModelScope.launch { repo.setDefaultRestSeconds(seconds) } }
    fun setHapticsEnabled(enabled: Boolean) { viewModelScope.launch { repo.setHapticsEnabled(enabled) } }
    fun setIndirectVolumeWeight(factor: Double) { viewModelScope.launch { repo.setIndirectVolumeWeight(factor) } }
    fun setAutoStartRestTimer(enabled: Boolean) { viewModelScope.launch { repo.setAutoStartRestTimer(enabled) } }
    fun setTargetShoulderToWaist(ratio: Double) { viewModelScope.launch { repo.setTargetShoulderToWaist(ratio) } }
    fun setAutonomousModeEnabled(enabled: Boolean) { viewModelScope.launch { repo.setAutonomousModeEnabled(enabled) } }
    fun setProtectOriginalProgram(enabled: Boolean) { viewModelScope.launch { repo.setProtectOriginalProgram(enabled) } }

    // Sample Data, Backup, Restore & Export
    fun loadSixWeekSampleHistory() {
        viewModelScope.launch {
            repo.loadSampleHistory()
            postMessage("Loaded 6-week sample training & V-Taper history.")
        }
    }

    fun resetAllData() {
        viewModelScope.launch {
            repo.resetAllData()
            postMessage("Reset complete. Starter programs restored.")
        }
    }

    suspend fun generateFullBackupJson(): String = repo.exportFullBackupJson()
    suspend fun generateEncryptedBackupJson(password: String): Result<String> =
        repo.exportEncryptedBackupJson(password)

    suspend fun inspectBackupJson(
        json: String,
        password: String? = null
    ): Result<Pair<FullBackupArchive, BackupValidationReport>> =
        repo.inspectBackupJson(json, password)

    suspend fun applyValidatedBackup(archive: FullBackupArchive): Result<String> {
        val result = repo.applyValidatedBackup(archive)
        result.onSuccess { postMessage(it) }
            .onFailure { postMessage("Restore failed: ${it.message}") }
        return result
    }

    suspend fun restoreFromBackupJson(json: String): Result<String> {
        val result = repo.restoreFromBackupJson(json)
        result.onSuccess { postMessage(it) }
            .onFailure { postMessage("Restore failed: ${it.message}") }
        return result
    }

    suspend fun generateWorkoutsCsv(): String = repo.exportWorkoutsCsv(uiState.value.prefs.weightUnit)
    suspend fun generateMeasurementsCsv(): String = repo.exportMeasurementsCsv(uiState.value.prefs.weightUnit)
    suspend fun generateTrainingReportText(): String = repo.exportTrainingReportText(uiState.value.prefs.weightUnit)
    fun notifyExportSuccess(label: String) { postMessage("$label exported successfully.") }
}
