package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.WeightUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "hypertrophy_coach_prefs"
)

data class UserPrefs(
    val weightUnit: WeightUnit = WeightUnit.KG,
    val defaultRestSeconds: Int = 120,
    val hapticsEnabled: Boolean = true,
    val indirectVolumeWeight: Double = 0.5,
    val autoStartRestTimer: Boolean = true,
    val targetShoulderToWaist: Double = 1.618,
    val sampleHistoryHintDismissed: Boolean = false,
    val lastBackupExportMillis: Long = 0L,
    val lastBackupSessionCount: Int = 0,
    val autonomousModeEnabled: Boolean = false,
    val protectOriginalProgram: Boolean = true
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
        val DEFAULT_REST_SECONDS = intPreferencesKey("default_rest_seconds")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val INDIRECT_VOLUME_WEIGHT = doublePreferencesKey("indirect_volume_weight")
        val AUTO_START_REST_TIMER = booleanPreferencesKey("auto_start_rest_timer")
        val TARGET_SWR = doublePreferencesKey("target_shoulder_to_waist")
        val SAMPLE_HINT_DISMISSED = booleanPreferencesKey("sample_hint_dismissed")
        val LAST_BACKUP_EXPORT_MILLIS = longPreferencesKey("last_backup_export_millis")
        val LAST_BACKUP_SESSION_COUNT = intPreferencesKey("last_backup_session_count")
        val AUTONOMOUS_MODE_ENABLED = booleanPreferencesKey("autonomous_mode_enabled")
        val PROTECT_ORIGINAL_PROGRAM = booleanPreferencesKey("protect_original_program")
    }

    val userPrefs: Flow<UserPrefs> = context.dataStore.data.map { prefs ->
        val unitStr = prefs[Keys.WEIGHT_UNIT] ?: WeightUnit.KG.name
        UserPrefs(
            weightUnit = WeightUnit.entries.find { it.name == unitStr } ?: WeightUnit.KG,
            defaultRestSeconds = prefs[Keys.DEFAULT_REST_SECONDS] ?: 120,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            indirectVolumeWeight = prefs[Keys.INDIRECT_VOLUME_WEIGHT] ?: 0.5,
            autoStartRestTimer = prefs[Keys.AUTO_START_REST_TIMER] ?: true,
            targetShoulderToWaist = prefs[Keys.TARGET_SWR] ?: 1.618,
            sampleHistoryHintDismissed = prefs[Keys.SAMPLE_HINT_DISMISSED] ?: false,
            lastBackupExportMillis = prefs[Keys.LAST_BACKUP_EXPORT_MILLIS] ?: 0L,
            lastBackupSessionCount = prefs[Keys.LAST_BACKUP_SESSION_COUNT] ?: 0,
            autonomousModeEnabled = prefs[Keys.AUTONOMOUS_MODE_ENABLED] ?: false,
            protectOriginalProgram = prefs[Keys.PROTECT_ORIGINAL_PROGRAM] ?: true
        )
    }

    suspend fun setWeightUnit(unit: WeightUnit) {
        context.dataStore.edit { it[Keys.WEIGHT_UNIT] = unit.name }
    }

    suspend fun setDefaultRestSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_REST_SECONDS] = seconds.coerceIn(30, 300) }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setIndirectVolumeWeight(factor: Double) {
        context.dataStore.edit { it[Keys.INDIRECT_VOLUME_WEIGHT] = factor.coerceIn(0.25, 0.75) }
    }

    suspend fun setAutoStartRestTimer(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_START_REST_TIMER] = enabled }
    }

    suspend fun setTargetShoulderToWaist(ratio: Double) {
        context.dataStore.edit { it[Keys.TARGET_SWR] = ratio.coerceIn(1.35, 1.85) }
    }

    suspend fun setSampleHintDismissed(dismissed: Boolean) {
        context.dataStore.edit { it[Keys.SAMPLE_HINT_DISMISSED] = dismissed }
    }

    suspend fun markBackupExported(timestampMillis: Long, sessionCount: Int) {
        context.dataStore.edit {
            it[Keys.LAST_BACKUP_EXPORT_MILLIS] = timestampMillis
            it[Keys.LAST_BACKUP_SESSION_COUNT] = sessionCount
        }
    }

    suspend fun setAutonomousModeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTONOMOUS_MODE_ENABLED] = enabled }
    }

    suspend fun setProtectOriginalProgram(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PROTECT_ORIGINAL_PROGRAM] = enabled }
    }
}
