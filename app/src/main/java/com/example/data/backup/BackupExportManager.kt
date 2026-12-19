package com.example.data.backup

import com.example.data.local.BodyMeasurementEntity
import com.example.data.local.CoachDecisionEntity
import com.example.data.local.DecisionAuditEntity
import com.example.data.local.EquipmentAvailabilityEntity
import com.example.data.local.ExerciseEntity
import com.example.data.local.MesocycleEntity
import com.example.data.local.MuscleTargetEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.ProgressPhotoEntity
import com.example.data.local.RollbackSnapshotEntity
import com.example.data.local.SetLogEntity
import com.example.data.local.TrainingDayEntity
import com.example.data.local.WorkoutSessionEntity
import com.example.data.model.WeightUnit
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

const val CURRENT_BACKUP_SCHEMA_VERSION = 2
const val CURRENT_DB_SCHEMA_VERSION = 4
const val ENCRYPTED_BACKUP_FORMAT = "SHC_ENCRYPTED_V1"

data class FullBackupArchive(
    val schemaVersion: Int = CURRENT_BACKUP_SCHEMA_VERSION,
    val dbSchemaVersion: Int = CURRENT_DB_SCHEMA_VERSION,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val appName: String = "Smart Hypertrophy Coach",
    val payloadChecksumSha256: String = "",
    val exercises: List<ExerciseEntity> = emptyList(),
    val equipment: List<EquipmentAvailabilityEntity> = emptyList(),
    val muscleTargets: List<MuscleTargetEntity> = emptyList(),
    val mesocycles: List<MesocycleEntity> = emptyList(),
    val trainingDays: List<TrainingDayEntity> = emptyList(),
    val plannedExercises: List<PlannedExerciseEntity> = emptyList(),
    val sessions: List<WorkoutSessionEntity> = emptyList(),
    val setLogs: List<SetLogEntity> = emptyList(),
    val measurements: List<BodyMeasurementEntity> = emptyList(),
    val decisions: List<CoachDecisionEntity> = emptyList(),
    val snapshots: List<RollbackSnapshotEntity> = emptyList(),
    val progressPhotos: List<ProgressPhotoEntity> = emptyList(),
    val decisionAudits: List<DecisionAuditEntity> = emptyList()
)

data class EncryptedBackupEnvelope(
    val format: String = ENCRYPTED_BACKUP_FORMAT,
    val kdf: String = "PBKDF2WithHmacSHA256",
    val iterations: Int = 120_000,
    val saltHex: String,
    val ivHex: String,
    val ciphertextHex: String
)

enum class ChecksumStatus(val label: String) {
    VERIFIED("SHA-256 Verified"),
    MISSING_LEGACY("Legacy (No Checksum)"),
    MISMATCH("Checksum Mismatch")
}

enum class SchemaCompatStatus(val label: String) {
    COMPATIBLE("Compatible"),
    LEGACY_UPGRADE("Older Version (Auto-Upgrade)"),
    NEWER_UNSUPPORTED("Newer Version Conflict")
}

data class BackupValidationReport(
    val isValid: Boolean,
    val checksumStatus: ChecksumStatus,
    val schemaStatus: SchemaCompatStatus,
    val warnings: List<String>,
    val errors: List<String>,
    val archiveSchemaVersion: Int,
    val archiveDbVersion: Int,
    val exercisesCount: Int,
    val sessionsCount: Int,
    val setLogsCount: Int,
    val measurementsCount: Int,
    val photosCount: Int,
    val exportedAtMillis: Long,
    val wasEncrypted: Boolean = false
)

object BackupExportManager {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val backupAdapter = moshi.adapter(FullBackupArchive::class.java).indent("  ")
    private val canonicalBackupAdapter = moshi.adapter(FullBackupArchive::class.java)
    private val encryptedAdapter = moshi.adapter(EncryptedBackupEnvelope::class.java).indent("  ")
    val plannedExerciseAdapter = moshi.adapter(PlannedExerciseEntity::class.java)
    val muscleTargetAdapter = moshi.adapter(MuscleTargetEntity::class.java)

    private const val PBKDF2_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128

    fun computeArchiveChecksumSha256(archive: FullBackupArchive): String {
        val canonicalJson = canonicalBackupAdapter.toJson(archive.copy(payloadChecksumSha256 = ""))
        val digest = MessageDigest.getInstance("SHA-256").digest(canonicalJson.toByteArray(Charsets.UTF_8))
        return bytesToHex(digest)
    }

    fun stampArchive(archive: FullBackupArchive): FullBackupArchive {
        val normalized = archive.copy(
            schemaVersion = CURRENT_BACKUP_SCHEMA_VERSION,
            dbSchemaVersion = CURRENT_DB_SCHEMA_VERSION,
            payloadChecksumSha256 = ""
        )
        return normalized.copy(payloadChecksumSha256 = computeArchiveChecksumSha256(normalized))
    }

    fun encodeBackupJson(archive: FullBackupArchive): String =
        backupAdapter.toJson(stampArchive(archive))

    fun isEncryptedBackupJson(json: String): Boolean {
        val trimmed = json.trimStart()
        if (!trimmed.startsWith("{")) return false
        return runCatching {
            val env = encryptedAdapter.fromJson(json)
            env != null && env.format == ENCRYPTED_BACKUP_FORMAT && env.ciphertextHex.isNotBlank()
        }.getOrDefault(false)
    }

    fun encodeEncryptedBackupJson(archive: FullBackupArchive, password: String): String {
        require(password.length >= 6) { "Encryption password must be at least 6 characters." }
        val plainJson = encodeBackupJson(archive)
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }

        val (kdfUsed, secretKey) = deriveKey(password, salt, PBKDF2_ITERATIONS, preferredAlgorithm = "PBKDF2WithHmacSHA256")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        val envelope = EncryptedBackupEnvelope(
            format = ENCRYPTED_BACKUP_FORMAT,
            kdf = kdfUsed,
            iterations = PBKDF2_ITERATIONS,
            saltHex = bytesToHex(salt),
            ivHex = bytesToHex(iv),
            ciphertextHex = bytesToHex(ciphertext)
        )
        return encryptedAdapter.toJson(envelope)
    }

    fun decodeEncryptedBackupJson(encryptedJson: String, password: String): Result<FullBackupArchive> = runCatching {
        require(password.isNotEmpty()) { "Password is required to decrypt this backup." }
        val env = encryptedAdapter.fromJson(encryptedJson)
            ?: error("Encrypted backup envelope could not be parsed.")
        if (env.format != ENCRYPTED_BACKUP_FORMAT) error("Unsupported encrypted backup format.")
        if (env.iterations < 10_000 || env.iterations > 1_000_000) error("Invalid key derivation iterations.")

        val salt = hexToBytes(env.saltHex)
        val iv = hexToBytes(env.ivHex)
        val ciphertext = hexToBytes(env.ciphertextHex)

        val (_, secretKey) = deriveKey(password, salt, env.iterations, preferredAlgorithm = env.kdf, strictAlgorithm = true)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = try {
            cipher.doFinal(ciphertext)
        } catch (e: AEADBadTagException) {
            error("Incorrect password or corrupted encrypted backup.")
        }
        decodeBackupJson(String(plainBytes, Charsets.UTF_8)).getOrThrow()
    }

    fun decodeBackupJson(json: String): Result<FullBackupArchive> = runCatching {
        if (isEncryptedBackupJson(json)) {
            error("This backup is password-encrypted. Please enter the decryption password.")
        }
        val archive = backupAdapter.fromJson(json)
            ?: error("Backup file could not be parsed.")
        if (archive.schemaVersion < 1) error("Unsupported backup schema version.")
        archive
    }

    fun validateArchive(
        archive: FullBackupArchive,
        currentSchemaVersion: Int = CURRENT_BACKUP_SCHEMA_VERSION,
        currentDbVersion: Int = CURRENT_DB_SCHEMA_VERSION,
        wasEncrypted: Boolean = false
    ): BackupValidationReport {
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<String>()

        // 1. Checksum integrity verification
        val checksumStatus = when {
            archive.payloadChecksumSha256.isBlank() -> {
                warnings += "Legacy backup has no SHA-256 checksum; payload integrity could not be cryptographically verified."
                ChecksumStatus.MISSING_LEGACY
            }
            archive.payloadChecksumSha256.equals(computeArchiveChecksumSha256(archive), ignoreCase = true) -> {
                ChecksumStatus.VERIFIED
            }
            else -> {
                errors += "SHA-256 checksum mismatch: file may have been modified or corrupted."
                ChecksumStatus.MISMATCH
            }
        }

        // 2. Schema / Database version conflict detection
        val schemaStatus = when {
            archive.schemaVersion > currentSchemaVersion || archive.dbSchemaVersion > currentDbVersion -> {
                errors += "Backup was created by a newer app/database version (schema v${archive.schemaVersion}/DB v${archive.dbSchemaVersion} vs current v$currentSchemaVersion/DB v$currentDbVersion). Update the app before restoring to avoid data loss."
                SchemaCompatStatus.NEWER_UNSUPPORTED
            }
            archive.schemaVersion < currentSchemaVersion || archive.dbSchemaVersion < currentDbVersion -> {
                warnings += "Older backup format (schema v${archive.schemaVersion}/DB v${archive.dbSchemaVersion}). Missing newer fields will receive safe defaults."
                SchemaCompatStatus.LEGACY_UPGRADE
            }
            else -> SchemaCompatStatus.COMPATIBLE
        }

        // 3. Structural sanity checks
        if (archive.exercises.isEmpty()) {
            errors += "Backup archive contains no exercises."
        }

        // 4. Duplicate primary keys
        fun checkDup(label: String, ids: List<Long>) {
            val dupes = ids.size - ids.distinct().size
            if (dupes > 0) errors += "$label table has $dupes duplicate ID(s)."
        }
        checkDup("exercises", archive.exercises.map { it.id })
        checkDup("mesocycles", archive.mesocycles.map { it.id })
        checkDup("trainingDays", archive.trainingDays.map { it.id })
        checkDup("plannedExercises", archive.plannedExercises.map { it.id })
        checkDup("sessions", archive.sessions.map { it.id })
        checkDup("setLogs", archive.setLogs.map { it.id })
        checkDup("measurements", archive.measurements.map { it.id })
        checkDup("progressPhotos", archive.progressPhotos.map { it.id })

        // 5. Referential integrity checks
        val exIds = archive.exercises.map { it.id }.toSet()
        val mesoIds = archive.mesocycles.map { it.id }.toSet()
        val dayIds = archive.trainingDays.map { it.id }.toSet()
        val sessionIds = archive.sessions.map { it.id }.toSet()

        val orphanDays = archive.trainingDays.count { it.mesocycleId !in mesoIds }
        if (orphanDays > 0) warnings += "$orphanDays training day(s) reference missing mesocycles."

        val orphanPlanned = archive.plannedExercises.count { it.trainingDayId !in dayIds || it.exerciseId !in exIds }
        if (orphanPlanned > 0) warnings += "$orphanPlanned planned exercise(s) reference missing days or exercises."

        val orphanSets = archive.setLogs.count { it.sessionId !in sessionIds || it.exerciseId !in exIds }
        if (orphanSets > 0) warnings += "$orphanSets logged set(s) reference missing sessions or exercises."

        if (archive.progressPhotos.isNotEmpty()) {
            warnings += "Photo metadata is restored, but local image files live privately on the original device."
        }

        return BackupValidationReport(
            isValid = errors.isEmpty(),
            checksumStatus = checksumStatus,
            schemaStatus = schemaStatus,
            warnings = warnings,
            errors = errors,
            archiveSchemaVersion = archive.schemaVersion,
            archiveDbVersion = archive.dbSchemaVersion,
            exercisesCount = archive.exercises.size,
            sessionsCount = archive.sessions.size,
            setLogsCount = archive.setLogs.size,
            measurementsCount = archive.measurements.size,
            photosCount = archive.progressPhotos.size,
            exportedAtMillis = archive.exportedAtMillis,
            wasEncrypted = wasEncrypted
        )
    }

    private fun deriveKey(
        password: String,
        salt: ByteArray,
        iterations: Int,
        preferredAlgorithm: String,
        strictAlgorithm: Boolean = false
    ): Pair<String, SecretKeySpec> {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(preferredAlgorithm)
            preferredAlgorithm to SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
        } catch (e: NoSuchAlgorithmException) {
            if (strictAlgorithm) throw e
            val fallback = "PBKDF2WithHmacSHA1"
            val factory = SecretKeyFactory.getInstance(fallback)
            fallback to SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    fun bytesToHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = HEX_CHARS[v ushr 4]
            out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(out)
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "Invalid hex encoding length." }
        val out = ByteArray(clean.length / 2)
        var i = 0
        while (i < clean.length) {
            val hi = clean[i].digitToInt(16)
            val lo = clean[i + 1].digitToInt(16)
            out[i / 2] = ((hi shl 4) + lo).toByte()
            i += 2
        }
        return out
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n')
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    fun buildWorkoutsCsv(
        sessions: List<WorkoutSessionEntity>,
        setLogs: List<SetLogEntity>,
        exercises: List<ExerciseEntity>,
        unit: WeightUnit
    ): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val exMap = exercises.associateBy { it.id }
        val sessionMap = sessions.associateBy { it.id }
        val sb = StringBuilder()
        sb.appendLine("date,session_title,exercise,primary_muscle,set_number,set_type,weight_${unit.symbol},reps,left_weight_${unit.symbol},right_weight_${unit.symbol},left_reps,right_reps,used_straps,grip_limited,rir,quality,rest_sec,e1rm_${unit.symbol}")
        setLogs.filter { it.isCompleted }.sortedBy { it.completedAtMillis }.forEach { set ->
            val session = sessionMap[set.sessionId]
            val ex = exMap[set.exerciseId]
            val weightUnitVal = unit.fromKg(set.weightKg)
            val e1rmKg = if (set.reps <= 1) set.weightKg else set.weightKg * (1.0 + set.reps / 30.0)
            val e1rmUnitVal = unit.fromKg(e1rmKg)
            val lw = set.leftWeightKg?.let { String.format(Locale.US, "%.2f", unit.fromKg(it)) } ?: ""
            val rw = set.rightWeightKg?.let { String.format(Locale.US, "%.2f", unit.fromKg(it)) } ?: ""
            sb.appendLine(
                listOf(
                    csvEscape(dateFmt.format(Date(set.completedAtMillis))),
                    csvEscape(session?.title ?: "Workout"),
                    csvEscape(ex?.name ?: "Exercise #${set.exerciseId}"),
                    csvEscape(ex?.primaryMuscleGroup()?.displayName ?: ""),
                    set.setNumber.toString(),
                    set.setType,
                    String.format(Locale.US, "%.2f", weightUnitVal),
                    set.reps.toString(),
                    lw,
                    rw,
                    set.leftReps?.toString() ?: "",
                    set.rightReps?.toString() ?: "",
                    set.usedStraps.toString(),
                    set.gripLimited.toString(),
                    set.rir.toString(),
                    set.executionQuality.toString(),
                    set.restSecondsActual.toString(),
                    String.format(Locale.US, "%.2f", e1rmUnitVal)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun buildMeasurementsCsv(measurements: List<BodyMeasurementEntity>, unit: WeightUnit): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("date,bodyweight_${unit.symbol},shoulders_cm,chest_cm,waist_cm,shoulder_waist_ratio,chest_waist_ratio,left_arm_cm,right_arm_cm,left_thigh_cm,right_thigh_cm,calves_cm,neck_cm,notes")
        measurements.sortedBy { it.recordedAtMillis }.forEach { m ->
            fun fmt(v: Double?): String = v?.let { String.format(Locale.US, "%.2f", it) } ?: ""
            val bw = m.bodyWeightKg?.let { unit.fromKg(it) }
            sb.appendLine(
                listOf(
                    dateFmt.format(Date(m.recordedAtMillis)),
                    fmt(bw),
                    fmt(m.shouldersCm),
                    fmt(m.chestCm),
                    fmt(m.waistCm),
                    fmt(m.shoulderToWaistRatio()),
                    fmt(m.chestToWaistRatio()),
                    fmt(m.leftArmCm),
                    fmt(m.rightArmCm),
                    fmt(m.leftThighCm),
                    fmt(m.rightThighCm),
                    fmt(m.calvesCm),
                    fmt(m.neckCm),
                    csvEscape(m.notes)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }
}
