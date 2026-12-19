package com.example.domain

import com.example.data.local.BodyMeasurementEntity
import com.example.data.local.ExerciseEntity
import com.example.data.local.MuscleTargetEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.SetLogEntity
import com.example.data.local.TrainingDayEntity
import com.example.data.model.MuscleGroup
import com.example.data.model.SpecializationLevel
import com.example.data.model.WEEKDAY_LABELS
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

enum class VolumeZone(val label: String) {
    MAINTENANCE("Below MEV"),
    OPTIMAL("MAV Optimal"),
    HIGH("Near MRV"),
    OVERREACHING("Over MRV")
}

data class MuscleVolumeReport(
    val muscle: MuscleGroup,
    val directSets: Double,
    val indirectSets: Double,
    val mev: Double,
    val mav: Double,
    val mrv: Double,
    val specialization: SpecializationLevel
) {
    val totalEffectiveSets: Double get() = directSets + indirectSets
    val progressToMrv: Float get() = if (mrv > 0) (totalEffectiveSets / mrv).toFloat().coerceIn(0f, 1.35f) else 0f
    val zone: VolumeZone
        get() = when {
            totalEffectiveSets < mev -> VolumeZone.MAINTENANCE
            totalEffectiveSets <= mav -> VolumeZone.OPTIMAL
            totalEffectiveSets <= mrv -> VolumeZone.HIGH
            else -> VolumeZone.OVERREACHING
        }
}

data class MuscleRecoveryState(
    val muscle: MuscleGroup,
    val fatigueScore: Double, // 0..100
    val readinessPercent: Int, // 0..100
    val estimatedHoursToReady: Int,
    val lastTrainedHoursAgo: Double?
)

data class RecoverySnapshot(
    val muscleStates: List<MuscleRecoveryState>,
    val systemicReadinessPercent: Int,
    val readyMusclesCount: Int,
    val recoveringMusclesCount: Int
)

enum class OverlapSeverity(val label: String) {
    LOW("Low"),
    MODERATE("Caution"),
    HIGH("High Risk")
}

data class OverlapConflict(
    val dayIndexA: Int,
    val dayIndexB: Int,
    val dayNameA: String,
    val dayNameB: String,
    val muscle: MuscleGroup,
    val directOverlap: Boolean,
    val score: Double,
    val severity: OverlapSeverity
) {
    val dayPairLabel: String get() = "${WEEKDAY_LABELS.getOrElse(dayIndexA) { "?" }} → ${WEEKDAY_LABELS.getOrElse(dayIndexB) { "?" }}"
}

data class VTaperMetrics(
    val latestShoulderToWaist: Double?,
    val previousShoulderToWaist: Double?,
    val latestChestToWaist: Double?,
    val targetRatio: Double,
    val progressToTargetPercent: Int,
    val latVolumeSharePercent: Double,
    val lateralDeltSharePercent: Double,
    val chestVolumeSharePercent: Double,
    val upperBackVolumeSharePercent: Double,
    val vTaperBalanceScore: Int, // 0..100
    val armSymmetryDeltaCm: Double?,
    val thighSymmetryDeltaCm: Double?,
    val limitingFactor: String
)

object HypertrophyMath {
    fun estimateOneRepMaxKg(weightKg: Double, reps: Int): Double {
        if (weightKg <= 0.0) return 0.0
        if (reps <= 1) return weightKg
        return weightKg * (1.0 + reps.coerceAtMost(30) / 30.0)
    }

    fun roundToIncrement(value: Double, increment: Double): Double {
        if (increment <= 0.0) return value
        return (value / increment).roundToInt() * increment
    }
}

object VolumeEngine {
    /**
     * Computes direct and indirect fractional weekly volume from completed sets
     * inside the rolling last-7-days window (or all sets passed if cutoffMillis == null).
     */
    fun computeWeeklyVolume(
        setLogs: List<SetLogEntity>,
        exercisesById: Map<Long, ExerciseEntity>,
        targetsByMuscle: Map<MuscleGroup, MuscleTargetEntity>,
        indirectScale: Double = 0.5,
        nowMillis: Long = System.currentTimeMillis(),
        windowDays: Int = 7
    ): List<MuscleVolumeReport> {
        val cutoff = nowMillis - windowDays * 24L * 3600_000L
        val direct = mutableMapOf<MuscleGroup, Double>()
        val indirect = mutableMapOf<MuscleGroup, Double>()

        setLogs.asSequence()
            .filter { it.isCompleted && it.completedAtMillis >= cutoff && it.type().countsForVolume }
            .forEach { set ->
                val ex = exercisesById[set.exerciseId] ?: return@forEach
                val primary = ex.primaryMuscleGroup()
                direct[primary] = (direct[primary] ?: 0.0) + 1.0
                ex.secondaryMuscles().forEach { (muscle, multiplier) ->
                    val scaled = multiplier * (indirectScale / 0.5)
                    indirect[muscle] = (indirect[muscle] ?: 0.0) + scaled
                }
            }

        return MuscleGroup.entries.map { mg ->
            val target = targetsByMuscle[mg]
            val spec = target?.specializationLevel() ?: SpecializationLevel.BALANCED
            val mev = target?.effectiveMev() ?: (mg.defaultMev * spec.mevMultiplier)
            val mav = target?.effectiveMav() ?: (mg.defaultMav * spec.mavMultiplier)
            val mrv = target?.effectiveMrv() ?: (mg.defaultMrv * spec.mrvMultiplier)
            MuscleVolumeReport(
                muscle = mg,
                directSets = (direct[mg] ?: 0.0),
                indirectSets = (indirect[mg] ?: 0.0),
                mev = mev,
                mav = mav,
                mrv = mrv,
                specialization = spec
            )
        }
    }

    /**
     * Computes planned weekly direct + indirect sets from a program template.
     */
    fun computePlannedWeeklyVolume(
        plannedExercises: List<PlannedExerciseEntity>,
        exercisesById: Map<Long, ExerciseEntity>,
        targetsByMuscle: Map<MuscleGroup, MuscleTargetEntity>,
        indirectScale: Double = 0.5
    ): List<MuscleVolumeReport> {
        val direct = mutableMapOf<MuscleGroup, Double>()
        val indirect = mutableMapOf<MuscleGroup, Double>()

        plannedExercises.forEach { planned ->
            val ex = exercisesById[planned.exerciseId] ?: return@forEach
            val sets = planned.targetSets.toDouble()
            val primary = ex.primaryMuscleGroup()
            direct[primary] = (direct[primary] ?: 0.0) + sets
            ex.secondaryMuscles().forEach { (muscle, multiplier) ->
                val scaled = multiplier * (indirectScale / 0.5)
                indirect[muscle] = (indirect[muscle] ?: 0.0) + sets * scaled
            }
        }

        return MuscleGroup.entries.map { mg ->
            val target = targetsByMuscle[mg]
            val spec = target?.specializationLevel() ?: SpecializationLevel.BALANCED
            val mev = target?.effectiveMev() ?: (mg.defaultMev * spec.mevMultiplier)
            val mav = target?.effectiveMav() ?: (mg.defaultMav * spec.mavMultiplier)
            val mrv = target?.effectiveMrv() ?: (mg.defaultMrv * spec.mrvMultiplier)
            MuscleVolumeReport(
                muscle = mg,
                directSets = direct[mg] ?: 0.0,
                indirectSets = indirect[mg] ?: 0.0,
                mev = mev,
                mav = mav,
                mrv = mrv,
                specialization = spec
            )
        }
    }
}

object RecoveryEngine {
    /**
     * Exponential time-decay fatigue model:
     * Each completed working set adds stimulus fatigue weighted by proximity to failure (RIR),
     * execution quality, and exercise axial fatigue factor, decaying with muscle-specific half-life.
     */
    fun estimateRecovery(
        setLogs: List<SetLogEntity>,
        exercisesById: Map<Long, ExerciseEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): RecoverySnapshot {
        val lookbackMs = 10L * 24L * 3600_000L
        val recentSets = setLogs.filter {
            it.isCompleted && it.completedAtMillis >= (nowMillis - lookbackMs) && it.type().countsForVolume
        }

        val muscleStates = MuscleGroup.entries.map { muscle ->
            var accumulatedFatigue = 0.0
            var lastTrainedHoursAgo: Double? = null
            // Half-life roughly 50% of base recovery hours so after 1x baseRecoveryHours ~25% fatigue remains
            val decayLambda = kotlin.math.ln(2.0) / (muscle.baseRecoveryHours * 0.5)

            recentSets.forEach { set ->
                val ex = exercisesById[set.exerciseId] ?: return@forEach
                val involvement = when {
                    ex.primaryMuscleGroup() == muscle -> 1.0
                    else -> ex.secondaryMuscles()[muscle] ?: 0.0
                }
                if (involvement <= 0.0) return@forEach

                val hoursAgo = ((nowMillis - set.completedAtMillis).coerceAtLeast(0L)) / 3600_000.0
                if (lastTrainedHoursAgo == null || hoursAgo < lastTrainedHoursAgo!!) {
                    lastTrainedHoursAgo = hoursAgo
                }
                // Sets closer to failure (RIR 0) create sharply higher fatigue than RIR 4
                val effortWeight = when {
                    set.rir <= 0 -> 1.45
                    set.rir == 1 -> 1.2
                    set.rir == 2 -> 1.0
                    set.rir == 3 -> 0.8
                    else -> 0.55
                }
                val axialWeight = (0.75 + ex.axialFatigueFactor * 0.25)
                val baseSetCost = 14.5 * involvement * effortWeight * axialWeight
                accumulatedFatigue += baseSetCost * exp(-decayLambda * hoursAgo)
            }

            val cappedFatigue = accumulatedFatigue.coerceIn(0.0, 100.0)
            val readiness = (100.0 - cappedFatigue).roundToInt().coerceIn(0, 100)
            val hoursToReady = if (cappedFatigue <= 18.0) {
                0
            } else {
                // Solve cappedFatigue * exp(-lambda * t) = 18
                ((kotlin.math.ln(cappedFatigue / 18.0)) / decayLambda).roundToInt().coerceAtLeast(1)
            }

            MuscleRecoveryState(
                muscle = muscle,
                fatigueScore = cappedFatigue,
                readinessPercent = readiness,
                estimatedHoursToReady = hoursToReady,
                lastTrainedHoursAgo = lastTrainedHoursAgo
            )
        }

        val systemicReadiness = if (muscleStates.isEmpty()) 100
        else muscleStates.map { it.readinessPercent }.average().roundToInt().coerceIn(0, 100)

        return RecoverySnapshot(
            muscleStates = muscleStates,
            systemicReadinessPercent = systemicReadiness,
            readyMusclesCount = muscleStates.count { it.readinessPercent >= 80 },
            recoveringMusclesCount = muscleStates.count { it.readinessPercent < 65 }
        )
    }
}

object OverlapEngine {
    /**
     * Checks all consecutive day pairs (including Sun -> Mon wrap) for overlapping
     * direct or indirect muscle stimulus.
     */
    fun analyzeWeeklyOverlap(
        trainingDays: List<TrainingDayEntity>,
        plannedExercisesByDayId: Map<Long, List<PlannedExerciseEntity>>,
        exercisesById: Map<Long, ExerciseEntity>
    ): List<OverlapConflict> {
        val dayByDow = trainingDays.associateBy { it.dayOfWeek }
        val conflicts = mutableListOf<OverlapConflict>()

        for (dow in 0..6) {
            val nextDow = (dow + 1) % 7
            val dayA = dayByDow[dow] ?: continue
            val dayB = dayByDow[nextDow] ?: continue
            if (dayA.isRestDay || dayB.isRestDay) continue

            val loadA = computeDayMuscleLoad(plannedExercisesByDayId[dayA.id].orEmpty(), exercisesById)
            val loadB = computeDayMuscleLoad(plannedExercisesByDayId[dayB.id].orEmpty(), exercisesById)

            MuscleGroup.entries.forEach { muscle ->
                val a = loadA[muscle]
                val b = loadB[muscle]
                if (a != null && b != null && a.total >= 2.0 && b.total >= 2.0) {
                    val bothDirect = a.direct >= 2.0 && b.direct >= 2.0
                    val score = (a.total + b.total) * if (bothDirect) 1.35 else 0.75
                    val severity = when {
                        bothDirect && score >= 12.0 -> OverlapSeverity.HIGH
                        bothDirect || score >= 8.5 -> OverlapSeverity.MODERATE
                        else -> OverlapSeverity.LOW
                    }
                    if (severity != OverlapSeverity.LOW || bothDirect) {
                        conflicts.add(
                            OverlapConflict(
                                dayIndexA = dow,
                                dayIndexB = nextDow,
                                dayNameA = dayA.name,
                                dayNameB = dayB.name,
                                muscle = muscle,
                                directOverlap = bothDirect,
                                score = score,
                                severity = severity
                            )
                        )
                    }
                }
            }
        }
        return conflicts.sortedByDescending { it.score }
    }

    private data class DayLoad(val direct: Double, val total: Double)

    private fun computeDayMuscleLoad(
        planned: List<PlannedExerciseEntity>,
        exercisesById: Map<Long, ExerciseEntity>
    ): Map<MuscleGroup, DayLoad> {
        val direct = mutableMapOf<MuscleGroup, Double>()
        val total = mutableMapOf<MuscleGroup, Double>()
        planned.forEach { p ->
            val ex = exercisesById[p.exerciseId] ?: return@forEach
            val s = p.targetSets.toDouble()
            val pm = ex.primaryMuscleGroup()
            direct[pm] = (direct[pm] ?: 0.0) + s
            total[pm] = (total[pm] ?: 0.0) + s
            ex.secondaryMuscles().forEach { (m, w) ->
                total[m] = (total[m] ?: 0.0) + s * w
            }
        }
        return total.mapValues { (m, t) -> DayLoad(direct[m] ?: 0.0, t) }
    }
}

object VTaperEngine {
    fun analyze(
        measurements: List<BodyMeasurementEntity>,
        volumeReports: List<MuscleVolumeReport>,
        targetRatio: Double = 1.618
    ): VTaperMetrics {
        val sorted = measurements.sortedBy { it.recordedAtMillis }
        val latest = sorted.lastOrNull()
        val previous = if (sorted.size >= 2) sorted[sorted.size - 2] else null

        val swrLatest = latest?.shoulderToWaistRatio()
        val swrPrev = previous?.shoulderToWaistRatio()
        val cwrLatest = latest?.chestToWaistRatio()

        val progressToTarget = if (swrLatest != null && targetRatio > 1.0) {
            val base = 1.30
            (((swrLatest - base) / (targetRatio - base)) * 100.0).roundToInt().coerceIn(0, 100)
        } else 0

        val totalVol = volumeReports.sumOf { it.totalEffectiveSets }.coerceAtLeast(1.0)
        val latVol = volumeReports.find { it.muscle == MuscleGroup.LATS }?.totalEffectiveSets ?: 0.0
        val latDeltVol = volumeReports.find { it.muscle == MuscleGroup.LATERAL_DELTS }?.totalEffectiveSets ?: 0.0
        val chestVol = volumeReports.find { it.muscle == MuscleGroup.CHEST }?.totalEffectiveSets ?: 0.0
        val upperBackVol = volumeReports.find { it.muscle == MuscleGroup.UPPER_BACK }?.totalEffectiveSets ?: 0.0

        val latPct = (latVol / totalVol) * 100.0
        val sideDeltPct = (latDeltVol / totalVol) * 100.0
        val chestPct = (chestVol / totalVol) * 100.0
        val upperBackPct = (upperBackVol / totalVol) * 100.0

        // Score based on whether V-taper priority muscles hit optimal MAV range
        val keyMuscles = listOf(MuscleGroup.LATS, MuscleGroup.LATERAL_DELTS, MuscleGroup.UPPER_BACK, MuscleGroup.CHEST)
        val keyScores = keyMuscles.map { mg ->
            val r = volumeReports.find { it.muscle == mg }
            if (r == null || r.mav <= 0) 0.0
            else (r.totalEffectiveSets / r.mav).coerceIn(0.0, 1.15).let { ratio ->
                if (ratio <= 1.0) ratio * 100.0 else (100.0 - (ratio - 1.0) * 60.0).coerceAtLeast(70.0)
            }
        }
        val balanceScore = keyScores.average().roundToInt().coerceIn(0, 100)

        val armDelta = if (latest?.leftArmCm != null && latest.rightArmCm != null) {
            abs(latest.rightArmCm - latest.leftArmCm)
        } else null

        val thighDelta = if (latest?.leftThighCm != null && latest.rightThighCm != null) {
            abs(latest.rightThighCm - latest.leftThighCm)
        } else null

        val lowest = keyMuscles.minByOrNull { mg ->
            val r = volumeReports.find { it.muscle == mg }
            if (r == null || r.mav <= 0) 0.0 else r.totalEffectiveSets / r.mav
        }
        val limiting = when {
            swrLatest != null && swrLatest < targetRatio - 0.12 && (latest.waistCm ?: 0.0) > 84.0 ->
                "Waist circumference + ${lowest?.displayName ?: "Lateral Delts"}"
            lowest != null -> "${lowest.displayName} volume below V-Taper MAV"
            else -> "Log shoulders & waist to unlock ratio diagnostics"
        }

        return VTaperMetrics(
            latestShoulderToWaist = swrLatest,
            previousShoulderToWaist = swrPrev,
            latestChestToWaist = cwrLatest,
            targetRatio = targetRatio,
            progressToTargetPercent = progressToTarget,
            latVolumeSharePercent = latPct,
            lateralDeltSharePercent = sideDeltPct,
            chestVolumeSharePercent = chestPct,
            upperBackVolumeSharePercent = upperBackPct,
            vTaperBalanceScore = balanceScore,
            armSymmetryDeltaCm = armDelta,
            thighSymmetryDeltaCm = thighDelta,
            limitingFactor = limiting
        )
    }
}

enum class GripFatigueLevel(val label: String) {
    FRESH("Fresh"),
    MODERATE("Moderate"),
    ELEVATED("Elevated"),
    LIMITING("Grip Limiting")
}

data class GripFatigueSnapshot(
    val fatiguePercent: Int, // 0..100
    val level: GripFatigueLevel,
    val bareHandPullSets: Int,
    val strappedPullSets: Int,
    val gripLimitedSetsCount: Int
)

object GripFatigueEngine {
    /**
     * Estimates cumulative grip and forearm fatigue from logged sets in a session.
     * Using Lifting Straps reduces grip tax on pulling sets by ~75% so back-muscle
     * progression is not falsely penalized by forearm failure.
     */
    fun estimateSessionGripFatigue(
        sessionSets: List<SetLogEntity>,
        exercisesById: Map<Long, ExerciseEntity>
    ): GripFatigueSnapshot {
        var fatigue = 0.0
        var barePulls = 0
        var strappedPulls = 0
        var limitedCount = 0

        sessionSets.filter { it.isCompleted && it.type().countsForVolume }.forEach { set ->
            val ex = exercisesById[set.exerciseId] ?: return@forEach
            val isPull = ex.benefitsFromStraps()
            val isForearm = ex.primaryMuscleGroup() == MuscleGroup.FOREARMS
            val isDumbbell = com.example.data.model.EquipmentType.DUMBBELL.name in ex.requiredEquipment()
            val isBicep = ex.primaryMuscleGroup() == MuscleGroup.BICEPS

            val baseCost = when {
                isForearm -> 18.0
                isPull -> 12.0
                isDumbbell -> 7.0
                isBicep -> 5.5
                else -> 1.5
            }
            val effortMult = when {
                set.rir <= 0 -> 1.35
                set.rir == 1 -> 1.15
                set.rir == 2 -> 1.0
                else -> 0.75
            }
            val strapMult = if (set.usedStraps && isPull) 0.25 else 1.0
            if (isPull) {
                if (set.usedStraps) strappedPulls++ else barePulls++
            }
            if (set.gripLimited) {
                limitedCount++
                fatigue += 18.0
            }
            fatigue += baseCost * effortMult * strapMult
        }

        val capped = fatigue.roundToInt().coerceIn(0, 100)
        val level = when {
            limitedCount > 0 || capped >= 75 -> GripFatigueLevel.LIMITING
            capped >= 52 -> GripFatigueLevel.ELEVATED
            capped >= 28 -> GripFatigueLevel.MODERATE
            else -> GripFatigueLevel.FRESH
        }
        return GripFatigueSnapshot(
            fatiguePercent = capped,
            level = level,
            bareHandPullSets = barePulls,
            strappedPullSets = strappedPulls,
            gripLimitedSetsCount = limitedCount
        )
    }
}
