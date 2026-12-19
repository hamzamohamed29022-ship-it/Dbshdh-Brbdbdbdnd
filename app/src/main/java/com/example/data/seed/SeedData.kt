package com.example.data.seed

import com.example.data.local.BodyMeasurementEntity
import com.example.data.local.EquipmentAvailabilityEntity
import com.example.data.local.ExerciseEntity
import com.example.data.local.HypertrophyDao
import com.example.data.local.MesocycleEntity
import com.example.data.local.MuscleTargetEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.SetLogEntity
import com.example.data.local.TrainingDayEntity
import com.example.data.local.WorkoutSessionEntity
import com.example.data.model.EquipmentType
import com.example.data.model.MechanicsType
import com.example.data.model.MesocyclePhase
import com.example.data.model.MovementPattern
import com.example.data.model.MuscleGroup
import com.example.data.model.SetType
import com.example.data.model.SpecializationLevel
import kotlin.math.round

object SeedData {

    /**
     * Defaults reflect the user's exact gym equipment:
     * Machines, Cable Station(s), Dumbbells (for Hammer Curls), and Smith Machine are AVAILABLE.
     * Barbell, Adjustable Bench (standalone free-weight), Pull-Up Bar, and Dip Bars default to UNAVAILABLE
     * so the engine never recommends them unless the user explicitly enables them.
     */
    fun defaultEquipment(): List<EquipmentAvailabilityEntity> {
        val ownedByDefault = setOf(
            EquipmentType.MACHINE,
            EquipmentType.CABLE,
            EquipmentType.DUMBBELL,
            EquipmentType.SMITH_MACHINE,
            EquipmentType.BODYWEIGHT
        )
        return EquipmentType.entries.map {
            EquipmentAvailabilityEntity(it.name, isAvailable = it in ownedByDefault)
        }
    }

    fun defaultMuscleTargets(): List<MuscleTargetEntity> =
        MuscleGroup.entries.map { mg ->
            val spec = when (mg) {
                MuscleGroup.LATS, MuscleGroup.LATERAL_DELTS -> SpecializationLevel.PRIORITY
                else -> SpecializationLevel.BALANCED
            }
            MuscleTargetEntity(
                muscleGroup = mg.name,
                customMev = mg.defaultMev,
                customMav = mg.defaultMav,
                customMrv = mg.defaultMrv,
                specialization = spec.name
            )
        }

    private fun ex(
        name: String,
        primary: MuscleGroup,
        secondary: Map<MuscleGroup, Double>,
        pattern: MovementPattern,
        mechanics: MechanicsType,
        equipment: List<EquipmentType>,
        subGroup: String,
        axial: Double,
        repMin: Int,
        repMax: Int,
        restSec: Int,
        incKg: Double,
        cues: String,
        microKg: Double? = null,
        unilateral: Boolean = false,
        calibrationNote: String = ""
    ): ExerciseEntity = ExerciseEntity(
        name = name,
        primaryMuscle = primary.name,
        secondaryMusclesEncoded = secondary.entries.joinToString("|") { "${it.key.name}:${it.value}" },
        movementPattern = pattern.name,
        mechanicsType = mechanics.name,
        requiredEquipmentEncoded = equipment.joinToString("|") { it.name },
        substituteGroup = subGroup,
        axialFatigueFactor = axial,
        defaultRepMin = repMin,
        defaultRepMax = repMax,
        defaultRestSeconds = restSec,
        weightIncrementKg = incKg,
        microplateStepKg = microKg,
        isUnilateral = unilateral,
        calibrationNotes = calibrationNote,
        executionCues = cues
    )

    /**
     * Exact gym equipment and exercise library specified by the user.
     * Note: shared machines (Multi Flight, Cable Station) map to multiple exercises without assuming separate stations.
     */
    fun defaultExercises(): List<ExerciseEntity> = listOf(
        // ================= CHEST (Exact User Library) =================
        ex("Super Horizontal Multi Press", MuscleGroup.CHEST, mapOf(MuscleGroup.TRICEPS to 0.5, MuscleGroup.FRONT_DELTS to 0.45),
            MovementPattern.HORIZONTAL_PUSH, MechanicsType.COMPOUND, listOf(EquipmentType.MACHINE),
            "chest_press_mid", 0.9, 8, 12, 180, 2.5, "Pinned upper back, full controlled stretch, drive handles together through lockout."),
        ex("Incline Chest Press Circular", MuscleGroup.CHEST, mapOf(MuscleGroup.FRONT_DELTS to 0.5, MuscleGroup.TRICEPS to 0.45),
            MovementPattern.HORIZONTAL_PUSH, MechanicsType.COMPOUND, listOf(EquipmentType.MACHINE),
            "chest_press_incline", 0.85, 8, 12, 150, 2.5, "Converging circular arc targets clavicular upper chest; pause 1s in stretch."),
        ex("Super Vertical Chest Press", MuscleGroup.CHEST, mapOf(MuscleGroup.FRONT_DELTS to 0.5, MuscleGroup.TRICEPS to 0.5),
            MovementPattern.HORIZONTAL_PUSH, MechanicsType.COMPOUND, listOf(EquipmentType.MACHINE),
            "chest_press_incline", 0.9, 8, 12, 180, 2.5, "High-stability upright press biasing upper/mid pec fibers with smooth eccentric."),
        ex("Super Declined Chest Press", MuscleGroup.CHEST, mapOf(MuscleGroup.TRICEPS to 0.55, MuscleGroup.FRONT_DELTS to 0.35),
            MovementPattern.HORIZONTAL_PUSH, MechanicsType.COMPOUND, listOf(EquipmentType.MACHINE),
            "chest_press_mid", 0.85, 8, 12, 150, 2.5, "Biases costal/lower sternal chest; keep shoulders depressed away from ears."),
        ex("Power Smith Machine Dual System", MuscleGroup.CHEST, mapOf(MuscleGroup.TRICEPS to 0.5, MuscleGroup.FRONT_DELTS to 0.45),
            MovementPattern.HORIZONTAL_PUSH, MechanicsType.COMPOUND, listOf(EquipmentType.SMITH_MACHINE),
            "chest_press_mid", 0.95, 8, 12, 150, 2.5, "Fixed dual-track path for deep pec stretch and reliable near-failure pressing."),
        ex("Power Smith Dual System Upper", MuscleGroup.CHEST, mapOf(MuscleGroup.FRONT_DELTS to 0.55, MuscleGroup.TRICEPS to 0.45),
            MovementPattern.HORIZONTAL_PUSH, MechanicsType.COMPOUND, listOf(EquipmentType.SMITH_MACHINE),
            "chest_press_incline", 0.95, 8, 12, 150, 2.5, "Set bench to incline angle under dual track; focus on upper chest stretch & control."),
        ex("Pec Fly Machine", MuscleGroup.CHEST, mapOf(MuscleGroup.FRONT_DELTS to 0.2),
            MovementPattern.HORIZONTAL_PUSH, MechanicsType.ISOLATION, listOf(EquipmentType.MACHINE),
            "chest_fly", 0.5, 8, 12, 90, 2.5, "Keep chest proud against pad, sweep elbows wide into controlled stretch, squeeze inward."),
        ex("Chest Fly Machine", MuscleGroup.CHEST, mapOf(MuscleGroup.FRONT_DELTS to 0.2),
            MovementPattern.HORIZONTAL_PUSH, MechanicsType.ISOLATION, listOf(EquipmentType.MACHINE),
            "chest_fly", 0.5, 8, 12, 90, 2.5, "Consistent arm arc with soft elbow bend; avoid shrugging traps at contraction."),
        ex("Super Lower Chest Flight Machine", MuscleGroup.CHEST, mapOf(MuscleGroup.FRONT_DELTS to 0.2),
            MovementPattern.HORIZONTAL_PUSH, MechanicsType.ISOLATION, listOf(EquipmentType.MACHINE),
            "chest_fly", 0.5, 8, 12, 90, 2.5, "Angle handles downward to bias lower sternal pec fibers without shoulder roll."),
        ex("Pectoral Machine", MuscleGroup.CHEST, mapOf(MuscleGroup.FRONT_DELTS to 0.2),
            MovementPattern.HORIZONTAL_PUSH, MechanicsType.ISOLATION, listOf(EquipmentType.MACHINE),
            "chest_fly", 0.48, 8, 12, 90, 2.5, "Smooth continuous tension fly pattern; control the 2–3s eccentric."),

        // ================= BACK (Exact User Library + Cable Station) =================
        ex("Lat Pulldown", MuscleGroup.LATS, mapOf(MuscleGroup.BICEPS to 0.5, MuscleGroup.UPPER_BACK to 0.45, MuscleGroup.FOREARMS to 0.25),
            MovementPattern.VERTICAL_PULL, MechanicsType.COMPOUND, listOf(EquipmentType.CABLE),
            "v_pull", 0.85, 8, 12, 180, 2.5, "Shared cable station. Initiate with scapular depression, drive elbows straight down to torso."),
        ex("Super Low Row", MuscleGroup.LATS, mapOf(MuscleGroup.UPPER_BACK to 0.5, MuscleGroup.BICEPS to 0.45, MuscleGroup.REAR_DELTS to 0.3),
            MovementPattern.HORIZONTAL_PULL, MechanicsType.COMPOUND, listOf(EquipmentType.MACHINE),
            "h_pull_lat", 0.85, 8, 12, 150, 2.5, "Keep elbows tucked tightly near ribs and drive handles toward lower abdomen/hips."),
        ex("Super High Row", MuscleGroup.UPPER_BACK, mapOf(MuscleGroup.LATS to 0.55, MuscleGroup.REAR_DELTS to 0.45, MuscleGroup.BICEPS to 0.4, MuscleGroup.TRAPS to 0.35),
            MovementPattern.HORIZONTAL_PULL, MechanicsType.COMPOUND, listOf(EquipmentType.MACHINE),
            "h_pull_upper", 0.85, 8, 12, 150, 2.5, "Pull high and wide along upper back angle; full protraction stretch at top."),
        ex("Super Rowing", MuscleGroup.UPPER_BACK, mapOf(MuscleGroup.LATS to 0.5, MuscleGroup.TRAPS to 0.4, MuscleGroup.REAR_DELTS to 0.4, MuscleGroup.BICEPS to 0.35),
            MovementPattern.HORIZONTAL_PULL, MechanicsType.COMPOUND, listOf(EquipmentType.MACHINE),
            "h_pull_upper", 0.85, 8, 12, 150, 2.5, "Brace chest solidly against pad; drive elbows backward for rhomboids and mid traps."),
        ex("Super Power Row", MuscleGroup.LATS, mapOf(MuscleGroup.UPPER_BACK to 0.55, MuscleGroup.BICEPS to 0.4, MuscleGroup.REAR_DELTS to 0.35),
            MovementPattern.HORIZONTAL_PULL, MechanicsType.COMPOUND, listOf(EquipmentType.MACHINE),
            "h_pull_lat", 0.9, 8, 12, 150, 2.5, "Heavy supported rowing arc maximizing lat width & mid-back density."),
        ex("Panatta T-Bar Row", MuscleGroup.UPPER_BACK, mapOf(MuscleGroup.LATS to 0.55, MuscleGroup.REAR_DELTS to 0.45, MuscleGroup.TRAPS to 0.45, MuscleGroup.BICEPS to 0.4),
            MovementPattern.HORIZONTAL_PULL, MechanicsType.COMPOUND, listOf(EquipmentType.MACHINE),
            "h_pull_upper", 0.9, 8, 12, 180, 2.5, "Chest-supported Panatta leverage path; pause 1s at peak scapular retraction.",
            microKg = 1.25, unilateral = true, calibrationNote = "Accepts 1.25 kg micro-plates"),
        ex("Standing T-Bar Row", MuscleGroup.UPPER_BACK, mapOf(MuscleGroup.LATS to 0.55, MuscleGroup.ERECTORS to 0.65, MuscleGroup.TRAPS to 0.4, MuscleGroup.BICEPS to 0.4),
            MovementPattern.HORIZONTAL_PULL, MechanicsType.COMPOUND, listOf(EquipmentType.MACHINE),
            "h_pull_upper", 1.35, 8, 12, 180, 2.5, "Brace trunk firmly at ~45°; pull smoothly without hip heave.",
            microKg = 1.25),
        ex("Cable Row", MuscleGroup.UPPER_BACK, mapOf(MuscleGroup.LATS to 0.5, MuscleGroup.REAR_DELTS to 0.35, MuscleGroup.BICEPS to 0.4),
            MovementPattern.HORIZONTAL_PULL, MechanicsType.COMPOUND, listOf(EquipmentType.CABLE),
            "h_pull_upper", 0.8, 8, 12, 150, 2.5, "Shared cable station. Maintain tall spine, smooth stretch forward and controlled squeeze.",
            calibrationNote = "Cable stack 2.5 kg step"),

        // ================= SHOULDERS (Shared Multi Flight + Cable Station) =================
        ex("Shoulder Press Machine", MuscleGroup.FRONT_DELTS, mapOf(MuscleGroup.LATERAL_DELTS to 0.5, MuscleGroup.TRICEPS to 0.5),
            MovementPattern.VERTICAL_PUSH, MechanicsType.COMPOUND, listOf(EquipmentType.MACHINE),
            "v_push", 0.9, 8, 12, 180, 2.5, "Ribs stacked down, press in scapular plane cleanly to near-lockout.",
            unilateral = true),
        ex("Standing Multi Flight Lateral Raise", MuscleGroup.LATERAL_DELTS, mapOf(MuscleGroup.TRAPS to 0.2),
            MovementPattern.SHOULDER_ISOLATION, MechanicsType.ISOLATION, listOf(EquipmentType.MACHINE),
            "lat_raise", 0.45, 8, 12, 90, 2.5, "Shared Multi Flight machine. Drive arms out in scapular plane; minimize trap shrug.",
            microKg = 1.25, unilateral = true),
        ex("Standing Multi Flight Front Raise", MuscleGroup.FRONT_DELTS, mapOf(MuscleGroup.LATERAL_DELTS to 0.25, MuscleGroup.CHEST to 0.2),
            MovementPattern.SHOULDER_ISOLATION, MechanicsType.ISOLATION, listOf(EquipmentType.MACHINE),
            "front_raise", 0.45, 8, 12, 90, 2.5, "Shared Multi Flight machine configured for front raise; control lowering to full tension.",
            microKg = 1.25, unilateral = true),
        ex("Cable Lateral Raise", MuscleGroup.LATERAL_DELTS, mapOf(MuscleGroup.TRAPS to 0.2),
            MovementPattern.SHOULDER_ISOLATION, MechanicsType.ISOLATION, listOf(EquipmentType.CABLE),
            "lat_raise", 0.45, 8, 12, 90, 2.5, "Shared cable station. Pulley at wrist height provides strong lengthened-range tension.",
            microKg = 1.25, unilateral = true, calibrationNote = "Cable micro-plate 1.25 kg"),
        ex("Cable Rear Delt Reverse Fly", MuscleGroup.REAR_DELTS, mapOf(MuscleGroup.UPPER_BACK to 0.4, MuscleGroup.TRAPS to 0.25),
            MovementPattern.SHOULDER_ISOLATION, MechanicsType.ISOLATION, listOf(EquipmentType.CABLE),
            "rear_delt", 0.42, 8, 12, 90, 2.5, "Shared cable station. Sweep hands outward wide rather than pinching shoulder blades early.",
            microKg = 1.25, unilateral = true),
        ex("Cable Face Pull", MuscleGroup.REAR_DELTS, mapOf(MuscleGroup.UPPER_BACK to 0.45, MuscleGroup.TRAPS to 0.4),
            MovementPattern.SHOULDER_ISOLATION, MechanicsType.ISOLATION, listOf(EquipmentType.CABLE),
            "rear_delt", 0.45, 8, 12, 90, 2.5, "Shared cable station. Pull rope toward forehead with thumbs rotating backward."),

        // ================= BICEPS & TRICEPS (Machines + Cable Station + Dumbbells) =================
        ex("Curling Machine", MuscleGroup.BICEPS, mapOf(MuscleGroup.FOREARMS to 0.3),
            MovementPattern.ARM_FLEXION, MechanicsType.ISOLATION, listOf(EquipmentType.MACHINE),
            "bicep_curl", 0.42, 8, 12, 90, 2.5, "Triceps pressed flush onto pad; controlled full extension and peak curl squeeze."),
        ex("Alternate Curling Machine", MuscleGroup.BICEPS, mapOf(MuscleGroup.FOREARMS to 0.3),
            MovementPattern.ARM_FLEXION, MechanicsType.ISOLATION, listOf(EquipmentType.MACHINE),
            "bicep_curl", 0.42, 8, 12, 90, 2.5, "Unilateral alternating reps allow left/right balance tracking and strict isolation.",
            microKg = 1.25, unilateral = true),
        ex("Cable Reverse Curl", MuscleGroup.FOREARMS, mapOf(MuscleGroup.BICEPS to 0.65),
            MovementPattern.ARM_FLEXION, MechanicsType.ISOLATION, listOf(EquipmentType.CABLE),
            "hammer_curl", 0.4, 8, 12, 90, 2.5, "Shared cable station. Pronated overhand grip targets brachioradialis and brachialis.",
            microKg = 1.25),
        ex("Dumbbell Hammer Curl", MuscleGroup.BICEPS, mapOf(MuscleGroup.FOREARMS to 0.6),
            MovementPattern.ARM_FLEXION, MechanicsType.ISOLATION, listOf(EquipmentType.DUMBBELL),
            "hammer_curl", 0.45, 8, 12, 90, 1.0, "Free-weight dumbbells. Neutral thumb-up grip emphasizing brachialis & forearm thickness.",
            unilateral = true),
        ex("Cable Triceps Pushdown", MuscleGroup.TRICEPS, emptyMap(),
            MovementPattern.ARM_EXTENSION, MechanicsType.ISOLATION, listOf(EquipmentType.CABLE),
            "tri_pushdown", 0.4, 8, 12, 90, 2.5, "Shared cable station. Lock elbows beside ribs, drive cleanly to full lockout."),
        ex("Cable Triceps Rope Pushdown", MuscleGroup.TRICEPS, emptyMap(),
            MovementPattern.ARM_EXTENSION, MechanicsType.ISOLATION, listOf(EquipmentType.CABLE),
            "tri_pushdown", 0.4, 8, 12, 90, 2.5, "Shared cable station. Split rope handles outward at bottom contraction."),
        ex("Cable Overhead Triceps Extension", MuscleGroup.TRICEPS, emptyMap(),
            MovementPattern.ARM_EXTENSION, MechanicsType.ISOLATION, listOf(EquipmentType.CABLE),
            "tri_overhead", 0.45, 8, 12, 90, 2.5, "Shared cable station. Deep overhead stretch biases the long head of the triceps."),

        // ================= ABS (Exact User Library) =================
        ex("Abdominal Crunch", MuscleGroup.ABS, emptyMap(),
            MovementPattern.CORE_FLEXION, MechanicsType.ISOLATION, listOf(EquipmentType.MACHINE),
            "ab_flex", 0.4, 8, 12, 60, 2.5, "Flex lumbar spine bringing ribs toward pelvis; avoid pulling with hip flexors."),
        ex("Upper Abdominal", MuscleGroup.ABS, emptyMap(),
            MovementPattern.CORE_FLEXION, MechanicsType.ISOLATION, listOf(EquipmentType.MACHINE),
            "ab_flex", 0.4, 8, 12, 60, 2.5, "Short controlled thoracic flexion crunch focusing on upper rectus abdominis."),
        ex("Total Core Crunch Machine", MuscleGroup.ABS, emptyMap(),
            MovementPattern.CORE_FLEXION, MechanicsType.ISOLATION, listOf(EquipmentType.MACHINE),
            "ab_flex", 0.45, 8, 12, 60, 2.5, "Full exhale on crunch peak, slow 2s negative keeping abdominal wall under load."),

        // ================= OPTIONAL / UNOWNED BY DEFAULT (Only shown if user enables Barbell/etc.) =================
        ex("Barbell Bench Press", MuscleGroup.CHEST, mapOf(MuscleGroup.TRICEPS to 0.5, MuscleGroup.FRONT_DELTS to 0.5),
            MovementPattern.HORIZONTAL_PUSH, MechanicsType.COMPOUND, listOf(EquipmentType.BARBELL, EquipmentType.BENCH),
            "chest_press_mid", 1.25, 6, 10, 180, 2.5, "Requires Barbell & Bench (enable in Equipment if added)."),
        ex("Barbell Back Squat", MuscleGroup.QUADS, mapOf(MuscleGroup.GLUTES to 0.55, MuscleGroup.ERECTORS to 0.65),
            MovementPattern.SQUAT, MechanicsType.COMPOUND, listOf(EquipmentType.BARBELL),
            "squat_compound", 1.75, 6, 10, 210, 2.5, "Requires Barbell (disabled by default for upper-body gym setup)."),
        ex("Weighted Pull-Up", MuscleGroup.LATS, mapOf(MuscleGroup.BICEPS to 0.5, MuscleGroup.UPPER_BACK to 0.5),
            MovementPattern.VERTICAL_PULL, MechanicsType.COMPOUND, listOf(EquipmentType.PULLUP_BAR),
            "v_pull", 1.15, 6, 10, 180, 2.5, "Requires Pull-Up Bar (enable in Equipment if added)."),
        ex("Weighted Chest Dip", MuscleGroup.CHEST, mapOf(MuscleGroup.TRICEPS to 0.6, MuscleGroup.FRONT_DELTS to 0.5),
            MovementPattern.HORIZONTAL_PUSH, MechanicsType.COMPOUND, listOf(EquipmentType.DIP_BARS),
            "chest_press_mid", 1.15, 8, 12, 150, 2.5, "Requires Dip Bars (enable in Equipment if added).")
    )

    suspend fun ensureBaseSeeded(dao: HypertrophyDao) {
        if (dao.countExercises() > 0) return

        dao.upsertEquipmentList(defaultEquipment())
        dao.upsertMuscleTargets(defaultMuscleTargets())
        val insertedIds = dao.insertExercises(defaultExercises())
        if (insertedIds.isEmpty()) return

        val idByName = dao.getAllExercisesOnce().associate { it.name to it.id }

        // User's EXACT Established 5-Day Upper-Body Hypertrophy Program (Active by default — NEVER rewritten automatically!)
        val personalMesoId = dao.insertMesocycle(
            MesocycleEntity(
                name = "Personal 5-Day Upper-Body",
                description = "Exact preloaded personal program. Preserves all exercises, sets, reps (8–12), rest periods, and order untouched unless you explicitly approve changes.",
                totalWeeks = 6,
                currentWeek = 1,
                deloadWeek = 6,
                phase = MesocyclePhase.ACCUMULATION.name,
                baseTargetRir = 2,
                isActive = true
            )
        )
        seedExactPersonalProgram(dao, personalMesoId, idByName)
    }

    private data class PlannedSpec(
        val name: String,
        val sets: Int,
        val repMin: Int,
        val repMax: Int,
        val restSec: Int,
        val startWeightKg: Double,
        val notes: String = ""
    )

    private suspend fun insertDay(
        dao: HypertrophyDao,
        mesoId: Long,
        dow: Int,
        name: String,
        focus: String,
        isRest: Boolean,
        idByName: Map<String, Long>,
        items: List<PlannedSpec>
    ) {
        val dayId = dao.insertTrainingDay(
            TrainingDayEntity(
                mesocycleId = mesoId,
                dayOfWeek = dow,
                name = name,
                isRestDay = isRest,
                focusTag = focus
            )
        )
        if (!isRest) {
            val planned = items.mapIndexedNotNull { idx, item ->
                val exId = idByName[item.name] ?: return@mapIndexedNotNull null
                PlannedExerciseEntity(
                    trainingDayId = dayId,
                    exerciseId = exId,
                    sortOrder = idx,
                    targetSets = item.sets,
                    targetRepMin = item.repMin,
                    targetRepMax = item.repMax,
                    targetRir = 2,
                    targetWeightKg = item.startWeightKg,
                    restSeconds = item.restSec,
                    notes = item.notes
                )
            }
            dao.insertPlannedExercises(planned)
        }
    }

    /**
     * Exact 7-day weekly schedule matching Section 11 verbatim:
     * Day 1 (Mon): Workout 1 — Chest, Lateral Delts, Triceps
     * Day 2 (Tue): Workout 2 — Back Width, Rear Delts, Biceps
     * Day 3 (Wed): Rest
     * Day 4 (Thu): Workout 3 — Shoulders, Arms, Abs
     * Day 5 (Fri): Workout 4 — Upper Chest, Back Width, Lateral Delts, Abs
     * Day 6 (Sat): Workout 5 — Traps, Front Delts, Upper Chest, Arms
     * Day 7 (Sun): Rest
     */
    private suspend fun seedExactPersonalProgram(
        dao: HypertrophyDao,
        mesoId: Long,
        idByName: Map<String, Long>
    ) {
        // Day 1: Workout 1
        insertDay(
            dao, mesoId, 0,
            "Workout 1 — Chest, Lateral Delts, Triceps",
            "Chest · Lateral Delts · Triceps",
            false, idByName,
            listOf(
                PlannedSpec("Super Horizontal Multi Press", 3, 8, 12, 180, 70.0),
                PlannedSpec("Incline Chest Press Circular", 3, 8, 12, 150, 60.0),
                PlannedSpec("Shoulder Press Machine", 3, 8, 12, 180, 50.0),
                PlannedSpec("Pec Fly Machine", 4, 8, 12, 90, 55.0),
                PlannedSpec("Standing Multi Flight Lateral Raise", 3, 8, 12, 90, 20.0, "Perform a drop set on the final lateral raise set."),
                PlannedSpec("Cable Triceps Pushdown", 4, 8, 12, 90, 30.0),
                PlannedSpec("Abdominal Crunch", 3, 8, 12, 60, 40.0)
            )
        )

        // Day 2: Workout 2
        insertDay(
            dao, mesoId, 1,
            "Workout 2 — Back Width, Rear Delts, Biceps",
            "Back Width · Rear Delts · Biceps",
            false, idByName,
            listOf(
                PlannedSpec("Lat Pulldown", 3, 8, 12, 180, 65.0),
                PlannedSpec("Super Low Row", 2, 8, 12, 150, 60.0),
                PlannedSpec("Panatta T-Bar Row", 3, 8, 12, 180, 55.0),
                PlannedSpec("Super High Row", 2, 8, 12, 150, 60.0),
                PlannedSpec("Cable Rear Delt Reverse Fly", 4, 8, 12, 90, 12.5),
                PlannedSpec("Curling Machine", 3, 8, 12, 90, 35.0),
                PlannedSpec("Upper Abdominal", 3, 8, 12, 60, 35.0)
            )
        )

        // Day 3: Rest
        insertDay(dao, mesoId, 2, "Rest Day", "Recovery", true, idByName, emptyList())

        // Day 4: Workout 3
        insertDay(
            dao, mesoId, 3,
            "Workout 3 — Shoulders, Arms, Abs",
            "Shoulders · Arms · Abs",
            false, idByName,
            listOf(
                PlannedSpec("Shoulder Press Machine", 3, 8, 12, 180, 50.0),
                PlannedSpec("Standing Multi Flight Lateral Raise", 4, 8, 12, 90, 20.0, "Perform a drop set on the final lateral raise set."),
                PlannedSpec("Cable Rear Delt Reverse Fly", 3, 8, 12, 90, 12.5),
                PlannedSpec("Alternate Curling Machine", 4, 8, 12, 90, 30.0),
                PlannedSpec("Cable Overhead Triceps Extension", 3, 8, 12, 90, 27.5),
                PlannedSpec("Cable Reverse Curl", 3, 8, 12, 90, 22.5),
                PlannedSpec("Total Core Crunch Machine", 3, 8, 12, 60, 45.0)
            )
        )

        // Day 5: Workout 4
        insertDay(
            dao, mesoId, 4,
            "Workout 4 — Upper Chest, Back Width, Lateral Delts, Abs",
            "Upper Chest · Back Width · Delts",
            false, idByName,
            listOf(
                PlannedSpec("Super Vertical Chest Press", 3, 8, 12, 180, 65.0),
                PlannedSpec("Chest Fly Machine", 4, 8, 12, 90, 55.0),
                PlannedSpec("Lat Pulldown", 3, 8, 12, 180, 65.0),
                PlannedSpec("Super Power Row", 2, 8, 12, 150, 65.0),
                PlannedSpec("Cable Lateral Raise", 4, 8, 12, 90, 10.0, "Perform a drop set on the final lateral raise set."),
                PlannedSpec("Cable Rear Delt Reverse Fly", 3, 8, 12, 90, 12.5),
                PlannedSpec("Abdominal Crunch", 3, 8, 12, 60, 40.0)
            )
        )

        // Day 6: Workout 5
        insertDay(
            dao, mesoId, 5,
            "Workout 5 — Traps, Front Delts, Upper Chest, Arms",
            "Traps · Front Delts · Upper Chest · Arms",
            false, idByName,
            listOf(
                PlannedSpec("Power Smith Dual System Upper", 3, 8, 12, 150, 60.0),
                PlannedSpec("Super Rowing", 3, 8, 12, 150, 60.0),
                PlannedSpec("Cable Row", 2, 8, 12, 150, 55.0),
                PlannedSpec("Cable Face Pull", 3, 8, 12, 90, 22.5),
                PlannedSpec("Standing Multi Flight Front Raise", 4, 8, 12, 90, 17.5),
                PlannedSpec("Dumbbell Hammer Curl", 3, 8, 12, 90, 14.0),
                PlannedSpec("Cable Triceps Rope Pushdown", 4, 8, 12, 90, 27.5)
            )
        )

        // Day 7: Rest
        insertDay(dao, mesoId, 6, "Rest Day", "Full systemic recovery", true, idByName, emptyList())
    }

    /**
     * Optional sample 6-week history generator (ONLY runs when user taps "Load 6-Week Sample History").
     * Leaves the exact program structure untouched!
     */
    suspend fun loadSampleSixWeekHistory(dao: HypertrophyDao) {
        val mesos = dao.getMesocyclesOnce()
        val activeMeso = mesos.firstOrNull { it.isActive } ?: mesos.firstOrNull() ?: return
        val days = dao.getTrainingDaysOnce(activeMeso.id).filter { !it.isRestDay }
        val plannedAll = dao.getAllPlannedExercisesOnce()
        val exercisesById = dao.getAllExercisesOnce().associateBy { it.id }

        val now = System.currentTimeMillis()
        val dayMs = 24L * 60L * 60L * 1000L

        for (week in 0..4) {
            for (day in days) {
                val daysAgo = (4 - week) * 7 + (6 - day.dayOfWeek) + 1
                if (daysAgo <= 0) continue
                val startMillis = now - daysAgo * dayMs - 3600_000L
                val endMillis = startMillis + 64L * 60_000L
                val sessionId = dao.insertSession(
                    WorkoutSessionEntity(
                        mesocycleId = activeMeso.id,
                        trainingDayId = day.id,
                        title = "${day.name} (W${week + 1})",
                        startedAtMillis = startMillis,
                        finishedAtMillis = endMillis,
                        isCompleted = true,
                        perceivedFatigue = (2 + (week / 2)).coerceIn(2, 5),
                        notes = "Week ${week + 1} sample log"
                    )
                )
                val plannedForDay = plannedAll.filter { it.trainingDayId == day.id }.sortedBy { it.sortOrder }
                val logs = mutableListOf<SetLogEntity>()
                plannedForDay.forEachIndexed { exIdx, p ->
                    val ex = exercisesById[p.exerciseId] ?: return@forEachIndexed
                    val isPlateauEx = ex.name == "Cable Lateral Raise" || ex.name == "Pec Fly Machine"
                    val baseW = p.targetWeightKg
                    val progressiveWeight = when {
                        isPlateauEx -> baseW
                        else -> round((baseW + week * ex.weightIncrementKg * 0.5) * 2.0) / 2.0
                    }
                    val targetReps = when {
                        isPlateauEx && week >= 2 -> 9
                        week == 4 -> p.targetRepMax
                        else -> (p.targetRepMin + week).coerceAtMost(p.targetRepMax)
                    }
                    val rirVal = if (isPlateauEx) 0 else (p.targetRir - (if (week >= 3) 1 else 0)).coerceAtLeast(1)
                    val qVal = if (isPlateauEx && week >= 3) 3 else 4
                    for (s in 1..p.targetSets) {
                        val isDrop = p.notes.contains("drop set", ignoreCase = true) && s == p.targetSets
                        logs.add(
                            SetLogEntity(
                                sessionId = sessionId,
                                exerciseId = p.exerciseId,
                                exerciseOrder = exIdx,
                                setNumber = s,
                                setType = if (isDrop) SetType.DROP.name else SetType.WORKING.name,
                                weightKg = progressiveWeight,
                                reps = targetReps,
                                rir = rirVal,
                                executionQuality = qVal,
                                restSecondsActual = p.restSeconds,
                                isCompleted = true,
                                completedAtMillis = startMillis + (exIdx * 9 + s * 2) * 60_000L
                            )
                        )
                    }
                }
                dao.insertSetLogs(logs)
            }
        }

        val measurements = listOf(
            BodyMeasurementEntity(recordedAtMillis = now - 35L * dayMs, bodyWeightKg = 80.5, shouldersCm = 123.0, chestCm = 104.0, waistCm = 81.5, leftArmCm = 38.0, rightArmCm = 38.2, leftThighCm = 59.5, rightThighCm = 59.8, calvesCm = 38.0, neckCm = 39.0),
            BodyMeasurementEntity(recordedAtMillis = now - 28L * dayMs, bodyWeightKg = 80.8, shouldersCm = 123.7, chestCm = 104.5, waistCm = 81.3, leftArmCm = 38.2, rightArmCm = 38.4, leftThighCm = 59.7, rightThighCm = 60.0, calvesCm = 38.1, neckCm = 39.1),
            BodyMeasurementEntity(recordedAtMillis = now - 21L * dayMs, bodyWeightKg = 81.0, shouldersCm = 124.3, chestCm = 105.0, waistCm = 81.0, leftArmCm = 38.4, rightArmCm = 38.6, leftThighCm = 59.9, rightThighCm = 60.1, calvesCm = 38.1, neckCm = 39.1),
            BodyMeasurementEntity(recordedAtMillis = now - 14L * dayMs, bodyWeightKg = 81.3, shouldersCm = 125.0, chestCm = 105.6, waistCm = 80.8, leftArmCm = 38.6, rightArmCm = 38.8, leftThighCm = 60.1, rightThighCm = 60.3, calvesCm = 38.2, neckCm = 39.2),
            BodyMeasurementEntity(recordedAtMillis = now - 7L * dayMs, bodyWeightKg = 81.6, shouldersCm = 125.8, chestCm = 106.2, waistCm = 80.6, leftArmCm = 38.8, rightArmCm = 39.0, leftThighCm = 60.2, rightThighCm = 60.5, calvesCm = 38.3, neckCm = 39.3),
            BodyMeasurementEntity(recordedAtMillis = now - 1L * dayMs, bodyWeightKg = 81.9, shouldersCm = 126.4, chestCm = 106.8, waistCm = 80.4, leftArmCm = 39.0, rightArmCm = 39.2, leftThighCm = 60.4, rightThighCm = 60.6, calvesCm = 38.4, neckCm = 39.4)
        )
        measurements.forEach { dao.insertMeasurement(it) }
    }
}
