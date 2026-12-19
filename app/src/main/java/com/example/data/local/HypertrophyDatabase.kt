package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ExerciseEntity::class,
        EquipmentAvailabilityEntity::class,
        MuscleTargetEntity::class,
        MesocycleEntity::class,
        TrainingDayEntity::class,
        PlannedExerciseEntity::class,
        WorkoutSessionEntity::class,
        SetLogEntity::class,
        BodyMeasurementEntity::class,
        CoachDecisionEntity::class,
        RollbackSnapshotEntity::class,
        ProgressPhotoEntity::class,
        DecisionAuditEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class HypertrophyDatabase : RoomDatabase() {
    abstract fun hypertrophyDao(): HypertrophyDao

    companion object {
        @Volatile
        private var INSTANCE: HypertrophyDatabase? = null

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN microplateStepKg REAL")
                db.execSQL("ALTER TABLE exercises ADD COLUMN isUnilateral INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE exercises ADD COLUMN calibrationNotes TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE set_logs ADD COLUMN leftWeightKg REAL")
                db.execSQL("ALTER TABLE set_logs ADD COLUMN rightWeightKg REAL")
                db.execSQL("ALTER TABLE set_logs ADD COLUMN leftReps INTEGER")
                db.execSQL("ALTER TABLE set_logs ADD COLUMN rightReps INTEGER")
                db.execSQL("ALTER TABLE set_logs ADD COLUMN usedStraps INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE set_logs ADD COLUMN gripLimited INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS progress_photos (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        recordedAtMillis INTEGER NOT NULL,
                        filePath TEXT NOT NULL,
                        angleTag TEXT NOT NULL,
                        bodyWeightKgSnapshot REAL,
                        shoulderSpanNormalized REAL,
                        waistSpanNormalized REAL,
                        notes TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_progress_photos_recordedAtMillis ON progress_photos(recordedAtMillis)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS decision_audit_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        decisionId INTEGER NOT NULL,
                        exerciseId INTEGER,
                        muscleGroup TEXT,
                        createdAtMillis INTEGER NOT NULL,
                        algorithmVersion TEXT NOT NULL,
                        arbitrationOutcome TEXT NOT NULL,
                        trendConfidence TEXT NOT NULL,
                        interventionConfidence TEXT NOT NULL,
                        evidenceReliabilityScore INTEGER NOT NULL,
                        wasAutonomous INTEGER NOT NULL,
                        analyzedScope TEXT NOT NULL,
                        recordsUsedSummary TEXT NOT NULL,
                        recordsExcludedSummary TEXT NOT NULL,
                        calculationsSummary TEXT NOT NULL,
                        assumptionsSummary TEXT NOT NULL,
                        historicalComparison TEXT NOT NULL,
                        detectedTrend TEXT NOT NULL,
                        alternativeExplanations TEXT NOT NULL,
                        selectedAction TEXT NOT NULL,
                        competingActionsRejected TEXT NOT NULL,
                        uncertaintyNotes TEXT NOT NULL,
                        expectedOutcome TEXT NOT NULL,
                        baselineE1rmKg REAL,
                        baselineAvgReps REAL,
                        baselineAvgQuality REAL,
                        actualOutcome TEXT NOT NULL,
                        outcomeStatus TEXT NOT NULL,
                        outcomeVerifiedAtMillis INTEGER,
                        postDecisionSessionsCount INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_decision_audit_logs_decisionId ON decision_audit_logs(decisionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_decision_audit_logs_exerciseId ON decision_audit_logs(exerciseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_decision_audit_logs_createdAtMillis ON decision_audit_logs(createdAtMillis)")
            }
        }

        fun getInstance(context: Context): HypertrophyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HypertrophyDatabase::class.java,
                    "smart_hypertrophy_coach.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
