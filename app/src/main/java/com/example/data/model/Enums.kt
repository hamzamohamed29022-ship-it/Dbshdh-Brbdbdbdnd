package com.example.data.model

enum class MuscleGroup(
    val displayName: String,
    val shortName: String,
    val defaultMev: Double,
    val defaultMav: Double,
    val defaultMrv: Double,
    val baseRecoveryHours: Double,
    val isVTaperKey: Boolean = false,
    val isUpperBody: Boolean = true
) {
    LATS("Lats", "LAT", 8.0, 14.0, 22.0, 48.0, isVTaperKey = true),
    UPPER_BACK("Upper Back", "UBK", 6.0, 12.0, 20.0, 48.0, isVTaperKey = true),
    LATERAL_DELTS("Lateral Delts", "LDL", 8.0, 16.0, 24.0, 36.0, isVTaperKey = true),
    REAR_DELTS("Rear Delts", "RDL", 6.0, 12.0, 20.0, 36.0, isVTaperKey = true),
    FRONT_DELTS("Front Delts", "FDL", 2.0, 8.0, 14.0, 40.0),
    CHEST("Chest", "CHS", 8.0, 14.0, 20.0, 56.0, isVTaperKey = true),
    BICEPS("Biceps", "BIC", 6.0, 12.0, 18.0, 36.0),
    TRICEPS("Triceps", "TRI", 6.0, 12.0, 18.0, 40.0),
    FOREARMS("Forearms", "FRM", 2.0, 8.0, 14.0, 32.0),
    TRAPS("Traps", "TRP", 2.0, 8.0, 16.0, 44.0),
    QUADS("Quads", "QDS", 8.0, 14.0, 20.0, 72.0, isUpperBody = false),
    HAMSTRINGS("Hamstrings", "HAM", 6.0, 12.0, 18.0, 72.0, isUpperBody = false),
    GLUTES("Glutes", "GLT", 4.0, 10.0, 16.0, 64.0, isUpperBody = false),
    CALVES("Calves", "CLV", 6.0, 12.0, 18.0, 36.0, isUpperBody = false),
    ABS("Abs", "ABS", 4.0, 10.0, 18.0, 36.0, isUpperBody = false),
    ERECTORS("Spinal Erectors", "ERC", 2.0, 6.0, 12.0, 72.0, isUpperBody = false);

    companion object {
        fun fromNameOrNull(name: String): MuscleGroup? = entries.find { it.name == name }
    }
}

enum class EquipmentType(val displayName: String) {
    BARBELL("Barbell"),
    DUMBBELL("Dumbbell"),
    CABLE("Cable"),
    MACHINE("Machine"),
    BODYWEIGHT("Bodyweight"),
    PULLUP_BAR("Pull-Up Bar"),
    BENCH("Adjustable Bench"),
    EZ_BAR("EZ Bar"),
    SMITH_MACHINE("Smith Machine"),
    DIP_BARS("Dip Bars")
}

enum class MovementPattern(val displayName: String) {
    HORIZONTAL_PUSH("Horizontal Push"),
    VERTICAL_PUSH("Vertical Push"),
    HORIZONTAL_PULL("Horizontal Pull"),
    VERTICAL_PULL("Vertical Pull"),
    HIP_HINGE("Hip Hinge"),
    SQUAT("Squat"),
    LUNGE("Single-Leg"),
    SHOULDER_ISOLATION("Lateral / Rear Raise"),
    ARM_FLEXION("Elbow Flexion"),
    ARM_EXTENSION("Elbow Extension"),
    CALF_EXTENSION("Calf Extension"),
    CORE_FLEXION("Core Flexion"),
    LEG_ISOLATION("Leg Isolation")
}

enum class MechanicsType(val displayName: String) {
    COMPOUND("Compound"),
    ISOLATION("Isolation")
}

enum class MesocyclePhase(val displayName: String, val targetRirOffset: Int) {
    ACCUMULATION("Accumulation", 0),
    INTENSIFICATION("Intensification", -1),
    DELOAD("Deload", 2)
}

enum class SpecializationLevel(
    val displayName: String,
    val mevMultiplier: Double,
    val mavMultiplier: Double,
    val mrvMultiplier: Double
) {
    MAINTENANCE("Maintenance", 0.55, 0.55, 0.65),
    BALANCED("Balanced", 1.0, 1.0, 1.0),
    PRIORITY("Priority", 1.2, 1.25, 1.25)
}

enum class SetType(val displayName: String, val countsForVolume: Boolean) {
    WARMUP("Warm-up", false),
    WORKING("Working", true),
    MYO_REP("Myo-Rep", true),
    DROP("Drop Set", true)
}

enum class DecisionType(val displayName: String) {
    LOAD_INCREASE("Increase Load"),
    REP_TARGET_BUMP("Increase Reps"),
    ADD_SET("Add Working Set"),
    REDUCE_SET("Reduce Set"),
    DELOAD_ADJUSTMENT("Deload Adjustment"),
    EXERCISE_SWAP("Exercise Swap"),
    VOLUME_ALERT("Volume Landmark Alert"),
    MAINTAIN("Maintain Current"),
    DELAY_DECISION("Delay Decision"),
    REQUEST_DATA("Request Clean Data")
}

enum class DecisionStatus(val displayName: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    DISMISSED("Dismissed"),
    ROLLED_BACK("Rolled Back")
}

enum class WeightUnit(val symbol: String, val kgToUnit: Double) {
    KG("kg", 1.0),
    LB("lb", 2.20462262);

    fun fromKg(kg: Double): Double = kg * kgToUnit
    fun toKg(value: Double): Double = value / kgToUnit
}

enum class ConfidenceLevel(val displayName: String, val rank: Int) {
    VERY_LOW("Very Low", 0),
    LOW("Low", 1),
    MODERATE("Moderate", 2),
    HIGH("High", 3),
    VERY_HIGH("Very High", 4);

    fun atMost(cap: ConfidenceLevel): ConfidenceLevel = if (this.rank > cap.rank) cap else this
    fun atLeast(floor: ConfidenceLevel): ConfidenceLevel = if (this.rank < floor.rank) floor else this

    companion object {
        fun fromNameSafe(name: String): ConfidenceLevel =
            entries.find { it.name == name } ?: MODERATE
    }
}

enum class EvidenceKind(val displayName: String) {
    DIRECTLY_MEASURED("Directly Measured"),
    USER_RECORDED("User Recorded"),
    CALCULATED("Mathematically Calculated"),
    STATISTICALLY_ESTIMATED("Statistically Estimated"),
    MODEL_PREDICTION("Model Prediction"),
    UNKNOWN("Unknown")
}

enum class ArbitrationOutcome(val displayName: String) {
    APPROVE_PROGRESSION("Approve Progression"),
    MAINTAIN_CURRENT("Maintain Current"),
    REDUCE_WORKLOAD("Reduce Workload"),
    DELAY_DECISION("Delay Decision"),
    REQUEST_BETTER_DATA("Request Better Data"),
    EXERCISE_SUBSTITUTION("Exercise Substitution"),
    DELOAD("Deload")
}

enum class OutcomeStatus(val displayName: String) {
    PENDING_VERIFICATION("Awaiting Post-Decision Sessions"),
    INCONCLUSIVE_SINGLE_SESSION("Inconclusive (1 Session)"),
    VALIDATED("Validated"),
    PARTIAL("Partial Match"),
    UNDERPERFORMED("Underperformed"),
    REVERTED("Rolled Back")
}

enum class TrainingContextTag(val displayName: String) {
    NORMAL("Normal"),
    SHORT_SESSION("Short Session"),
    LOW_SLEEP("Poor Sleep"),
    ILLNESS("Illness / Low Energy"),
    EQUIPMENT_CHANGE("Machine Change")
}

val WEEKDAY_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
