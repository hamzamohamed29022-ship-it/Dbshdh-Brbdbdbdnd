package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.ConfidenceLevel
import com.example.data.model.DecisionStatus
import com.example.data.model.DecisionType
import com.example.data.model.MechanicsType
import com.example.data.model.MesocyclePhase
import com.example.data.model.MovementPattern
import com.example.data.model.MuscleGroup
import com.example.data.model.SetType
import com.example.data.model.SpecializationLevel

/**
 * secondaryMusclesEncoded stores "MUSCLE_NAME:multiplier|MUSCLE_NAME:multiplier"
 * requiredEquipmentEncoded stores "BARBELL|BENCH"
 */
@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val primaryMuscle: String,
    val secondaryMusclesEncoded: String = "",
    val movementPattern: String,
    val mechanicsType: String,
    val requiredEquipmentEncoded: String,
    val substituteGroup: String,
    val axialFatigueFactor: Double = 1.0,
    val defaultRepMin: Int = 8,
    val defaultRepMax: Int = 12,
    val defaultRestSeconds: Int = 120,
    val weightIncrementKg: Double = 2.5,
    val microplateStepKg: Double? = null,
    val isUnilateral: Boolean = false,
    val calibrationNotes: String = "",
    val executionCues: String = "",
    val isCustom: Boolean = false
) {
    /**
     * Exact smallest realistic load increment for this machine/exercise at the user's gym.
     */
    fun effectiveStepKg(): Double =
        (microplateStepKg?.takeIf { it > 0.0 } ?: weightIncrementKg).coerceAtLeast(0.25)

    fun primaryMuscleGroup(): MuscleGroup =
        MuscleGroup.fromNameOrNull(primaryMuscle) ?: MuscleGroup.CHEST

    fun secondaryMuscles(): Map<MuscleGroup, Double> {
        if (secondaryMusclesEncoded.isBlank()) return emptyMap()
        return secondaryMusclesEncoded.split("|").mapNotNull { entry ->
            val parts = entry.split(":")
            if (parts.size == 2) {
                val muscle = MuscleGroup.fromNameOrNull(parts[0])
                val weight = parts[1].toDoubleOrNull()
                if (muscle != null && weight != null && weight > 0.0) muscle to weight else null
            } else null
        }.toMap()
    }

    fun requiredEquipment(): Set<String> {
        if (requiredEquipmentEncoded.isBlank()) return emptySet()
        return requiredEquipmentEncoded.split("|").filter { it.isNotBlank() }.toSet()
    }

    fun pattern(): MovementPattern =
        MovementPattern.entries.find { it.name == movementPattern } ?: MovementPattern.HORIZONTAL_PUSH

    fun mechanics(): MechanicsType =
        MechanicsType.entries.find { it.name == mechanicsType } ?: MechanicsType.COMPOUND

    fun benefitsFromStraps(): Boolean {
        val pat = pattern()
        val pm = primaryMuscleGroup()
        return pat == MovementPattern.VERTICAL_PULL ||
            pat == MovementPattern.HORIZONTAL_PULL ||
            pm == MuscleGroup.LATS ||
            pm == MuscleGroup.UPPER_BACK ||
            pm == MuscleGroup.TRAPS
    }
}

@Entity(tableName = "equipment_availability")
data class EquipmentAvailabilityEntity(
    @PrimaryKey val equipmentType: String,
    val isAvailable: Boolean = true
)

@Entity(tableName = "muscle_targets")
data class MuscleTargetEntity(
    @PrimaryKey val muscleGroup: String,
    val customMev: Double,
    val customMav: Double,
    val customMrv: Double,
    val specialization: String = SpecializationLevel.BALANCED.name
) {
    fun muscle(): MuscleGroup = MuscleGroup.fromNameOrNull(muscleGroup) ?: MuscleGroup.CHEST

    fun specializationLevel(): SpecializationLevel =
        SpecializationLevel.entries.find { it.name == specialization } ?: SpecializationLevel.BALANCED

    fun effectiveMev(): Double = (customMev * specializationLevel().mevMultiplier).coerceAtLeast(1.0)
    fun effectiveMav(): Double = (customMav * specializationLevel().mavMultiplier).coerceAtLeast(effectiveMev() + 1.0)
    fun effectiveMrv(): Double = (customMrv * specializationLevel().mrvMultiplier).coerceAtLeast(effectiveMav() + 2.0)
}

@Entity(tableName = "mesocycles")
data class MesocycleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val totalWeeks: Int = 6,
    val currentWeek: Int = 1,
    val deloadWeek: Int = 6,
    val phase: String = MesocyclePhase.ACCUMULATION.name,
    val baseTargetRir: Int = 2,
    val startDateMillis: Long = System.currentTimeMillis(),
    val isActive: Boolean = false
) {
    fun currentPhase(): MesocyclePhase =
        if (currentWeek == deloadWeek) MesocyclePhase.DELOAD
        else MesocyclePhase.entries.find { it.name == phase } ?: MesocyclePhase.ACCUMULATION

    fun prescribedRirForWeek(week: Int = currentWeek): Int = when {
        week == deloadWeek -> 4
        week <= 2 -> baseTargetRir.coerceIn(1, 3)
        week == totalWeeks - 1 -> (baseTargetRir - 1).coerceAtLeast(0)
        else -> (baseTargetRir - 1).coerceAtLeast(1)
    }
}

@Entity(
    tableName = "training_days",
    foreignKeys = [
        ForeignKey(
            entity = MesocycleEntity::class,
            parentColumns = ["id"],
            childColumns = ["mesocycleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mesocycleId")]
)
data class TrainingDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mesocycleId: Long,
    val dayOfWeek: Int, // 0 = Mon .. 6 = Sun
    val name: String,
    val isRestDay: Boolean = false,
    val focusTag: String = ""
)

@Entity(
    tableName = "planned_exercises",
    foreignKeys = [
        ForeignKey(
            entity = TrainingDayEntity::class,
            parentColumns = ["id"],
            childColumns = ["trainingDayId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("trainingDayId"), Index("exerciseId")]
)
data class PlannedExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trainingDayId: Long,
    val exerciseId: Long,
    val sortOrder: Int,
    val targetSets: Int = 3,
    val targetRepMin: Int = 8,
    val targetRepMax: Int = 12,
    val targetRir: Int = 2,
    val targetWeightKg: Double = 40.0,
    val restSeconds: Int = 120,
    val notes: String = ""
)

@Entity(
    tableName = "workout_sessions",
    indices = [Index("startedAtMillis"), Index("trainingDayId")]
)
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mesocycleId: Long? = null,
    val trainingDayId: Long? = null,
    val title: String,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val finishedAtMillis: Long? = null,
    val isCompleted: Boolean = false,
    val perceivedFatigue: Int = 3, // 1-5
    val notes: String = ""
)

@Entity(
    tableName = "set_logs",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index("exerciseId")]
)
data class SetLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: Long,
    val exerciseOrder: Int = 0,
    val setNumber: Int,
    val setType: String = SetType.WORKING.name,
    val weightKg: Double,
    val reps: Int,
    val rir: Int = 2,
    val executionQuality: Int = 4, // 1-5
    val restSecondsActual: Int = 120,
    val isCompleted: Boolean = false,
    val completedAtMillis: Long = System.currentTimeMillis(),
    val leftWeightKg: Double? = null,
    val rightWeightKg: Double? = null,
    val leftReps: Int? = null,
    val rightReps: Int? = null,
    val usedStraps: Boolean = false,
    val gripLimited: Boolean = false
) {
    fun type(): SetType = SetType.entries.find { it.name == setType } ?: SetType.WORKING

    fun hasUnilateralData(): Boolean =
        leftReps != null || rightReps != null || leftWeightKg != null || rightWeightKg != null

    fun effectiveMinReps(): Int =
        if (leftReps != null && rightReps != null) minOf(leftReps, rightReps) else reps

    fun asymmetryRepDelta(): Int =
        if (leftReps != null && rightReps != null) kotlin.math.abs(leftReps - rightReps) else 0

    fun asymmetryWeightDeltaKg(): Double =
        if (leftWeightKg != null && rightWeightKg != null) kotlin.math.abs(leftWeightKg - rightWeightKg) else 0.0

    fun hasSignificantAsymmetry(): Boolean {
        val repGap = asymmetryRepDelta()
        val lw = leftWeightKg ?: weightKg
        val rw = rightWeightKg ?: weightKg
        val maxW = maxOf(lw, rw)
        val wGapPct = if (maxW > 0.0) (kotlin.math.abs(lw - rw) / maxW) * 100.0 else 0.0
        return repGap >= 2 || wGapPct >= 5.0
    }
}

@Entity(
    tableName = "body_measurements",
    indices = [Index("recordedAtMillis")]
)
data class BodyMeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordedAtMillis: Long = System.currentTimeMillis(),
    val bodyWeightKg: Double? = null,
    val shouldersCm: Double? = null,
    val chestCm: Double? = null,
    val waistCm: Double? = null,
    val leftArmCm: Double? = null,
    val rightArmCm: Double? = null,
    val leftThighCm: Double? = null,
    val rightThighCm: Double? = null,
    val calvesCm: Double? = null,
    val neckCm: Double? = null,
    val notes: String = ""
) {
    fun shoulderToWaistRatio(): Double? =
        if (shouldersCm != null && waistCm != null && waistCm > 0.0) shouldersCm / waistCm else null

    fun chestToWaistRatio(): Double? =
        if (chestCm != null && waistCm != null && waistCm > 0.0) chestCm / waistCm else null
}

@Entity(
    tableName = "coach_decisions",
    indices = [Index("status"), Index("createdAtMillis")]
)
data class CoachDecisionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val resolvedAtMillis: Long? = null,
    val decisionType: String,
    val status: String = DecisionStatus.PENDING.name,
    val title: String,
    val summary: String,
    val rationale: String,
    val confidence: String = ConfidenceLevel.HIGH.name,
    val targetPlannedExerciseId: Long? = null,
    val targetExerciseId: Long? = null,
    val targetMuscleGroup: String? = null,
    val proposedWeightKg: Double? = null,
    val proposedRepsMin: Int? = null,
    val proposedRepsMax: Int? = null,
    val proposedSets: Int? = null,
    val proposedSwapExerciseId: Long? = null,
    val rollbackSnapshotId: Long? = null
) {
    fun typeEnum(): DecisionType =
        DecisionType.entries.find { it.name == decisionType } ?: DecisionType.LOAD_INCREASE

    fun statusEnum(): DecisionStatus =
        DecisionStatus.entries.find { it.name == status } ?: DecisionStatus.PENDING

    fun confidenceEnum(): ConfidenceLevel =
        ConfidenceLevel.fromNameSafe(confidence)
}

@Entity(tableName = "rollback_snapshots")
data class RollbackSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val label: String,
    val entityType: String, // "PLANNED_EXERCISE", "MUSCLE_TARGET", "MESOCYCLE_PROGRAM"
    val entityId: Long = 0,
    val beforeJson: String,
    val afterJson: String,
    val isRolledBack: Boolean = false
)

@Entity(
    tableName = "decision_audit_logs",
    indices = [Index("decisionId"), Index("exerciseId"), Index("createdAtMillis")]
)
data class DecisionAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val decisionId: Long,
    val exerciseId: Long? = null,
    val muscleGroup: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val algorithmVersion: String = "2.0.0-deterministic",
    val arbitrationOutcome: String = "MAINTAIN_CURRENT",
    val trendConfidence: String = "MODERATE",
    val interventionConfidence: String = "MODERATE",
    val evidenceReliabilityScore: Int = 0,
    val wasAutonomous: Boolean = false,
    val analyzedScope: String = "",
    val recordsUsedSummary: String = "",
    val recordsExcludedSummary: String = "",
    val calculationsSummary: String = "",
    val assumptionsSummary: String = "",
    val historicalComparison: String = "",
    val detectedTrend: String = "",
    val alternativeExplanations: String = "",
    val selectedAction: String = "",
    val competingActionsRejected: String = "",
    val uncertaintyNotes: String = "",
    val expectedOutcome: String = "",
    val baselineE1rmKg: Double? = null,
    val baselineAvgReps: Double? = null,
    val baselineAvgQuality: Double? = null,
    val actualOutcome: String = "",
    val outcomeStatus: String = "PENDING_VERIFICATION",
    val outcomeVerifiedAtMillis: Long? = null,
    val postDecisionSessionsCount: Int = 0
)

@Entity(
    tableName = "progress_photos",
    indices = [Index("recordedAtMillis")]
)
data class ProgressPhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordedAtMillis: Long = System.currentTimeMillis(),
    val filePath: String,
    val angleTag: String = "FRONT", // "FRONT", "BACK", "SIDE"
    val bodyWeightKgSnapshot: Double? = null,
    val shoulderSpanNormalized: Double? = null, // 0..1 width fraction measured by user guides
    val waistSpanNormalized: Double? = null, // 0..1 width fraction measured by user guides
    val notes: String = ""
) {
    fun visualShoulderToWaistRatio(): Double? {
        val sh = shoulderSpanNormalized ?: return null
        val wa = waistSpanNormalized ?: return null
        return if (sh > 0.0 && wa > 0.0) sh / wa else null
    }
}
