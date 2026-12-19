package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.backup.BackupExportManager
import com.example.data.backup.BackupValidationReport
import com.example.data.backup.ChecksumStatus
import com.example.data.backup.FullBackupArchive
import com.example.data.backup.SchemaCompatStatus
import com.example.data.local.ExerciseEntity
import com.example.data.model.EquipmentType
import com.example.data.model.MechanicsType
import com.example.data.model.MovementPattern
import com.example.data.model.MuscleGroup
import com.example.data.model.WeightUnit
import com.example.data.seed.SeedData
import com.example.ui.components.CompactStepperRow
import com.example.ui.components.DashCard
import com.example.ui.components.StatusPill
import kotlin.math.roundToInt
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnEmeraldDark
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberDim
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusCoralDim
import com.example.ui.theme.StatusCyan
import com.example.ui.theme.StatusCyanDim
import com.example.ui.theme.VoltMint
import com.example.ui.viewmodel.MainUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryAndSettingsScreen(
    state: MainUiState,
    onSaveCustomExercise: (ExerciseEntity) -> Unit,
    onUpdateExerciseCalibration: (ExerciseEntity) -> Unit,
    onDeleteCustomExercise: (ExerciseEntity) -> Unit,
    onToggleEquipment: (String, Boolean) -> Unit,
    onSetUnit: (WeightUnit) -> Unit,
    onSetRestSeconds: (Int) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onSetAutoRest: (Boolean) -> Unit,
    onSetIndirectScale: (Double) -> Unit,
    onSetTargetSwr: (Double) -> Unit,
    onLoadSample: () -> Unit,
    onResetAll: () -> Unit,
    generateBackupJson: suspend () -> String,
    generateEncryptedBackupJson: suspend (String) -> Result<String>,
    inspectBackupJson: suspend (String, String?) -> Result<Pair<FullBackupArchive, BackupValidationReport>>,
    applyValidatedBackup: suspend (FullBackupArchive) -> Result<String>,
    generateWorkoutsCsv: suspend () -> String,
    generateMeasurementsCsv: suspend () -> String,
    generateTrainingReportText: suspend () -> String,
    onNotifyExport: (String) -> Unit,
    onSetAutonomousMode: (Boolean) -> Unit = {},
    onSetProtectOriginalProgram: (Boolean) -> Unit = {},
    initialTabIndex: Int = 0
) {
    var tabIndex by remember { mutableStateOf(initialTabIndex) }
    LaunchedEffect(initialTabIndex) {
        if (initialTabIndex in 0..2) tabIndex = initialTabIndex
    }
    val tabs = listOf("Exercises", "Equipment", "Backup & Prefs")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Library & Settings", style = MaterialTheme.typography.headlineMedium, color = InkPrimary)
            Text("${state.exercises.size} movements · Local backup & CSV export", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
        }
        TabRow(selectedTabIndex = tabIndex, containerColor = ObsidianBg, contentColor = EmeraldPrimary) {
            tabs.forEachIndexed { idx, title ->
                Tab(selected = tabIndex == idx, onClick = { tabIndex = idx }, text = { Text(title, maxLines = 1) })
            }
        }
        when (tabIndex) {
            0 -> ExerciseDatabaseTab(state, onSaveCustomExercise, onUpdateExerciseCalibration, onDeleteCustomExercise)
            1 -> EquipmentTab(state, onToggleEquipment)
            2 -> DataAndPrefsTab(
                state = state,
                onSetUnit = onSetUnit,
                onSetRestSeconds = onSetRestSeconds,
                onSetHaptics = onSetHaptics,
                onSetAutoRest = onSetAutoRest,
                onSetIndirectScale = onSetIndirectScale,
                onSetTargetSwr = onSetTargetSwr,
                onLoadSample = onLoadSample,
                onResetAll = onResetAll,
                generateBackupJson = generateBackupJson,
                generateEncryptedBackupJson = generateEncryptedBackupJson,
                inspectBackupJson = inspectBackupJson,
                applyValidatedBackup = applyValidatedBackup,
                generateWorkoutsCsv = generateWorkoutsCsv,
                generateMeasurementsCsv = generateMeasurementsCsv,
                generateTrainingReportText = generateTrainingReportText,
                onNotifyExport = onNotifyExport,
                onSetAutonomousMode = onSetAutonomousMode,
                onSetProtectOriginalProgram = onSetProtectOriginalProgram
            )
        }
    }
}

@Composable
private fun ExerciseDatabaseTab(
    state: MainUiState,
    onSaveCustom: (ExerciseEntity) -> Unit,
    onUpdateCalibration: (ExerciseEntity) -> Unit,
    onDeleteCustom: (ExerciseEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filterMuscle by remember { mutableStateOf<MuscleGroup?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var calibratingExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    val filtered = remember(query, filterMuscle, state.exercises) {
        state.exercises.filter { ex ->
            val qOk = query.isBlank() || ex.name.contains(query, ignoreCase = true)
            val mOk = filterMuscle == null || ex.primaryMuscle == filterMuscle?.name
            qOk && mOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search exercises") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark),
                    modifier = Modifier.height(52.dp).testTag("add_custom_exercise_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add custom exercise")
                }
            }
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MuscleFilterChip("All", filterMuscle == null) { filterMuscle = null }
                MuscleGroup.entries.forEach { mg ->
                    MuscleFilterChip(mg.displayName, filterMuscle == mg) { filterMuscle = mg }
                }
            }
        }
        items(filtered, key = { it.id }) { ex ->
            val eqOk = ex.requiredEquipment().isEmpty() || ex.requiredEquipment().all { it in state.availableEquipmentSet }
            DashCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(ex.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            if (ex.isCustom) StatusPill("CUSTOM", VoltMint, EmeraldContainer)
                        }
                        Text(
                            "${ex.primaryMuscleGroup().displayName} · ${ex.mechanics().displayName} · ±${String.format(Locale.US, "%.2f", ex.effectiveStepKg()).trimEnd('0').trimEnd('.')} kg" +
                                (if (ex.isUnilateral) " · L/R" else ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusCyan
                        )
                        if (ex.calibrationNotes.isNotBlank()) {
                            Text(ex.calibrationNotes, style = MaterialTheme.typography.labelSmall, color = VoltMint)
                        }
                        if (ex.executionCues.isNotBlank()) {
                            Text(ex.executionCues, style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        StatusPill(
                            text = if (eqOk) "Gear OK" else "No Gear",
                            color = if (eqOk) VoltMint else StatusCoral,
                            backgroundColor = if (eqOk) EmeraldContainer else GraphiteElevated
                        )
                        Row {
                            IconButton(onClick = { calibratingExercise = ex }) {
                                Icon(Icons.Rounded.Tune, contentDescription = "Calibrate machine weights", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                            }
                            if (ex.isCustom) {
                                IconButton(onClick = { onDeleteCustom(ex) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete custom exercise", tint = StatusCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateExerciseDialog(
            onDismiss = { showCreateDialog = false },
            onSave = {
                onSaveCustom(it)
                showCreateDialog = false
            }
        )
    }

    calibratingExercise?.let { target ->
        CalibrateExerciseDialog(
            exercise = target,
            onDismiss = { calibratingExercise = null },
            onSave = { updated ->
                onUpdateCalibration(updated)
                calibratingExercise = null
            }
        )
    }
}

@Composable
private fun MuscleFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(100.dp))
            .background(if (selected) EmeraldContainer else GraphiteSurface)
            .border(1.dp, if (selected) EmeraldPrimary else HairlineBorder, RoundedCornerShape(100.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) VoltMint else InkSecondary)
    }
}

@Composable
private fun EquipmentTab(
    state: MainUiState,
    onToggleEquipment: (String, Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            DashCard {
                Text("Gym Equipment Profile", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Text(
                    "Toggle owned equipment. Shared stations (Multi Flight & Cable Station) map to multiple exercises without assuming separate machines. Substitutions and pickers strictly avoid disabled gear.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
        }
        items(EquipmentType.entries, key = { it.name }) { eq ->
            val available = eq.name in state.availableEquipmentSet
            DashCard(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                onClick = { onToggleEquipment(eq.name, !available) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(eq.displayName, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                    Switch(
                        checked = available,
                        onCheckedChange = { onToggleEquipment(eq.name, it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldPrimary, checkedThumbColor = OnEmeraldDark)
                    )
                }
            }
        }
    }
}

@Composable
private fun DataAndPrefsTab(
    state: MainUiState,
    onSetUnit: (WeightUnit) -> Unit,
    onSetRestSeconds: (Int) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onSetAutoRest: (Boolean) -> Unit,
    onSetIndirectScale: (Double) -> Unit,
    onSetTargetSwr: (Double) -> Unit,
    onLoadSample: () -> Unit,
    onResetAll: () -> Unit,
    generateBackupJson: suspend () -> String,
    generateEncryptedBackupJson: suspend (String) -> Result<String>,
    inspectBackupJson: suspend (String, String?) -> Result<Pair<FullBackupArchive, BackupValidationReport>>,
    applyValidatedBackup: suspend (FullBackupArchive) -> Result<String>,
    generateWorkoutsCsv: suspend () -> String,
    generateMeasurementsCsv: suspend () -> String,
    generateTrainingReportText: suspend () -> String,
    onNotifyExport: (String) -> Unit,
    onSetAutonomousMode: (Boolean) -> Unit = {},
    onSetProtectOriginalProgram: (Boolean) -> Unit = {}
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US) }
    var showResetConfirm by remember { mutableStateOf(false) }

    // Encrypted export flow state
    var showEncryptPasswordDialog by remember { mutableStateOf(false) }
    var pendingEncryptedPayload by remember { mutableStateOf<String?>(null) }

    // Restore inspection flow state
    var pendingEncryptedRestoreRaw by remember { mutableStateOf<String?>(null) }
    var restorePasswordError by remember { mutableStateOf<String?>(null) }
    var inspectedBackup by remember { mutableStateOf<Pair<FullBackupArchive, BackupValidationReport>?>(null) }
    var restoreParseError by remember { mutableStateOf<String?>(null) }

    val saveJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val json = generateBackupJson()
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
                onNotifyExport("Verified JSON Backup")
            }
        }
    }
    val saveEncryptedLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val payload = pendingEncryptedPayload
        pendingEncryptedPayload = null
        if (uri != null && payload != null) {
            scope.launch {
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                }
                onNotifyExport("Encrypted Backup (.enc.json)")
            }
        }
    }
    val openJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val json = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
                if (json.isNullOrBlank()) {
                    restoreParseError = "Selected file is empty or unreadable."
                } else if (BackupExportManager.isEncryptedBackupJson(json)) {
                    restorePasswordError = null
                    pendingEncryptedRestoreRaw = json
                } else {
                    val res = inspectBackupJson(json, null)
                    res.onSuccess { inspectedBackup = it }
                        .onFailure { restoreParseError = it.message ?: "Backup could not be parsed." }
                }
            }
        }
    }
    val saveWorkoutsCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                val csv = generateWorkoutsCsv()
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                }
                onNotifyExport("Workouts CSV")
            }
        }
    }
    val saveMeasCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                val csv = generateMeasurementsCsv()
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                }
                onNotifyExport("Measurements CSV")
            }
        }
    }
    val saveReportTxtLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            scope.launch {
                val text = generateTrainingReportText()
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
                onNotifyExport("Training Report")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DashCard {
                Text("Training Preferences", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeightUnit.entries.forEach { u ->
                        val sel = state.prefs.weightUnit == u
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) EmeraldPrimary else GraphiteElevated)
                                .clickable { onSetUnit(u) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Units: ${u.symbol.uppercase(Locale.US)}", style = MaterialTheme.typography.labelLarge, color = if (sel) OnEmeraldDark else InkSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                CompactStepperRow(
                    "Default Rest",
                    "${state.prefs.defaultRestSeconds}s",
                    { onSetRestSeconds(state.prefs.defaultRestSeconds - 15) },
                    { onSetRestSeconds(state.prefs.defaultRestSeconds + 15) }
                )
                Spacer(Modifier.height(8.dp))
                CompactStepperRow(
                    "Indirect Set Factor",
                    String.format(Locale.US, "%.2f×", state.prefs.indirectVolumeWeight),
                    { onSetIndirectScale(state.prefs.indirectVolumeWeight - 0.25) },
                    { onSetIndirectScale(state.prefs.indirectVolumeWeight + 0.25) }
                )
                Spacer(Modifier.height(8.dp))
                CompactStepperRow(
                    "Target V-Taper S:W",
                    String.format(Locale.US, "%.2f", state.prefs.targetShoulderToWaist),
                    { onSetTargetSwr(state.prefs.targetShoulderToWaist - 0.02) },
                    { onSetTargetSwr(state.prefs.targetShoulderToWaist + 0.02) }
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-start rest timer on set check", style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
                    Switch(checked = state.prefs.autoStartRestTimer, onCheckedChange = onSetAutoRest)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Haptic alert when rest finishes", style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
                    Switch(checked = state.prefs.hapticsEnabled, onCheckedChange = onSetHaptics)
                }
            }
        }
        item {
            DashCard(borderColor = StatusCyan.copy(alpha = 0.4f)) {
                Text("Decision Engine & Autonomous Boundaries", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Text(
                    "Master Engine v2.0.0-deterministic · Every action generates a 13-point audit trace and rollback snapshot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lock Original 5-Day Program", style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
                        Text("Prevents autonomous edits to \"Personal 5-Day Upper-Body\".", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    }
                    Switch(checked = state.prefs.protectOriginalProgram, onCheckedChange = onSetProtectOriginalProgram)
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bounded Autonomous Progression", style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
                        Text("Only HIGH/VERY_HIGH load & rep bumps with clean data auto-apply. Swaps, deloads & set changes always require approval.", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    }
                    Switch(checked = state.prefs.autonomousModeEnabled, onCheckedChange = onSetAutonomousMode)
                }
            }
        }
        item {
            DashCard(
                containerColor = if (state.isBackupOverdue) StatusAmberDim.copy(alpha = 0.4f) else EmeraldContainer.copy(alpha = 0.35f),
                borderColor = (if (state.isBackupOverdue) StatusAmber else EmeraldPrimary).copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            if (state.isBackupOverdue) Icons.Rounded.WarningAmber else Icons.Rounded.VerifiedUser,
                            contentDescription = "Backup protection status",
                            tint = if (state.isBackupOverdue) StatusAmber else VoltMint,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Storage Persistence & Safety", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    }
                    StatusPill(
                        text = if (state.isBackupOverdue) "Backup Due" else "Protected",
                        color = if (state.isBackupOverdue) StatusAmber else VoltMint,
                        backgroundColor = if (state.isBackupOverdue) StatusAmberDim else EmeraldContainer
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (state.prefs.lastBackupExportMillis > 0L) {
                        "Last export: ${dateFmt.format(Date(state.prefs.lastBackupExportMillis))} (${state.prefs.lastBackupSessionCount} sessions recorded)."
                    } else {
                        "No backup exported yet."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = InkPrimary
                )
                state.backupReminderReason?.let { reason ->
                    Text(reason, style = MaterialTheme.typography.labelSmall, color = StatusAmber, modifier = Modifier.padding(top = 2.dp))
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Native Android Room SQLite is already persistent (not auto-evicted like browser IndexedDB). However, uninstalling the app or clearing app storage permanently deletes local workouts and private photos — keep regular exported backups.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
        }
        item {
            DashCard {
                Text("Offline Backup, Encryption & Export", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Text("SHA-256 verified · Pre-restore integrity & version conflict checks · Zero broad storage permissions.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { showEncryptPasswordDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_encrypted_backup_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export Encrypted Backup (.enc.json)", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { saveJsonLauncher.launch("hypertrophy_coach_backup.json") },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_json_backup_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export Verified Plain JSON Backup", color = VoltMint)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { openJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("restore_backup_button")
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Inspect & Restore Backup (.json / .enc.json)")
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { saveWorkoutsCsvLauncher.launch("hypertrophy_workouts.csv") },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Workouts CSV")
                    }
                    OutlinedButton(
                        onClick = { saveMeasCsvLauncher.launch("hypertrophy_measurements.csv") },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Body CSV")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { saveReportTxtLauncher.launch("hypertrophy_training_report.txt") },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export Training Report (.txt)", color = VoltMint)
                }
            }
        }
        item {
            DashCard {
                Text("Database Utilities", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Spacer(Modifier.height(8.dp))
                if (state.sessions.isEmpty()) {
                    OutlinedButton(
                        onClick = onLoadSample,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Load 6-Week Sample Training History", color = VoltMint)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Reset Local Database", color = StatusCoral)
                }
            }
        }
        item {
            DashCard {
                Text("100% Local & Offline", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "All workouts, programs, measurements, progress photos, and coaching decisions stay strictly on your device. No accounts, no cloud backend, no AI APIs, and no network traffic required. Encrypted backups use AES-256-GCM + PBKDF2 with your password (never stored or recoverable if lost).",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = GraphiteSurface,
            title = { Text("Reset all local data?", color = InkPrimary) },
            text = {
                Text(
                    "This will permanently delete all ${state.sessions.size} logged workouts, ${state.measurements.size} check-ins, ${state.progressPhotos.size} local photo records, and custom programs. Export an encrypted or verified JSON backup first if you want to keep your history.",
                    color = InkSecondary
                )
            },
            dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    onResetAll()
                }) { Text("Delete & Reset", color = StatusCoral) }
            }
        )
    }

    if (showEncryptPasswordDialog) {
        EncryptBackupPasswordDialog(
            onDismiss = { showEncryptPasswordDialog = false },
            onConfirm = { password ->
                scope.launch {
                    val result = generateEncryptedBackupJson(password)
                    result.onSuccess { encryptedJson ->
                        pendingEncryptedPayload = encryptedJson
                        showEncryptPasswordDialog = false
                        saveEncryptedLauncher.launch("hypertrophy_coach_backup.enc.json")
                    }.onFailure { err ->
                        restoreParseError = err.message ?: "Encryption failed."
                        showEncryptPasswordDialog = false
                    }
                }
            }
        )
    }

    pendingEncryptedRestoreRaw?.let { rawEncrypted ->
        DecryptBackupPasswordDialog(
            errorMessage = restorePasswordError,
            onDismiss = {
                pendingEncryptedRestoreRaw = null
                restorePasswordError = null
            },
            onConfirm = { password ->
                scope.launch {
                    val res = inspectBackupJson(rawEncrypted, password)
                    res.onSuccess { pair ->
                        pendingEncryptedRestoreRaw = null
                        restorePasswordError = null
                        inspectedBackup = pair
                    }.onFailure { err ->
                        restorePasswordError = err.message ?: "Incorrect password or corrupted file."
                    }
                }
            }
        )
    }

    inspectedBackup?.let { (archive, validation) ->
        PreRestoreInspectionDialog(
            report = validation,
            currentSessionsCount = state.sessions.size,
            onDismiss = { inspectedBackup = null },
            onConfirmRestore = {
                scope.launch {
                    applyValidatedBackup(archive)
                    inspectedBackup = null
                }
            }
        )
    }

    restoreParseError?.let { errMsg ->
        AlertDialog(
            onDismissRequest = { restoreParseError = null },
            containerColor = GraphiteSurface,
            title = { Text("Backup Issue", color = StatusCoral) },
            text = { Text(errMsg, color = InkSecondary) },
            confirmButton = {
                TextButton(onClick = { restoreParseError = null }) { Text("OK", color = VoltMint) }
            }
        )
    }
}

@Composable
private fun EncryptBackupPasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pwd by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val error = when {
        pwd.isNotEmpty() && pwd.length < 6 -> "Use at least 6 characters."
        confirm.isNotEmpty() && pwd != confirm -> "Passwords do not match."
        else -> null
    }
    val canSubmit = pwd.length >= 6 && pwd == confirm

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = VoltMint, modifier = Modifier.size(20.dp))
                Text("Encrypt Backup", color = InkPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Your backup will be encrypted locally using AES-256-GCM. Remember this password — it is never saved anywhere and cannot be recovered.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    label = { Text("Password (min 6 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    label = { Text("Confirm password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = StatusCoral)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = { onConfirm(pwd) },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
            ) { Text("Encrypt & Save") }
        }
    )
}

@Composable
private fun DecryptBackupPasswordDialog(
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pwd by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        title = { Text("Unlock Encrypted Backup", color = InkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "This file is encrypted with AES-256-GCM. Enter your password to verify its SHA-256 checksum and preview before restoring.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    label = { Text("Backup password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMessage?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = StatusCoral)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = { onConfirm(pwd) },
                enabled = pwd.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
            ) { Text("Verify") }
        }
    )
}

@Composable
private fun PreRestoreInspectionDialog(
    report: BackupValidationReport,
    currentSessionsCount: Int,
    onDismiss: () -> Unit,
    onConfirmRestore: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US) }
    val checksumColor = when (report.checksumStatus) {
        ChecksumStatus.VERIFIED -> VoltMint
        ChecksumStatus.MISSING_LEGACY -> StatusAmber
        ChecksumStatus.MISMATCH -> StatusCoral
    }
    val schemaColor = when (report.schemaStatus) {
        SchemaCompatStatus.COMPATIBLE -> VoltMint
        SchemaCompatStatus.LEGACY_UPGRADE -> StatusAmber
        SchemaCompatStatus.NEWER_UNSUPPORTED -> StatusCoral
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (report.isValid) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = if (report.isValid) VoltMint else StatusCoral,
                    modifier = Modifier.size(22.dp)
                )
                Text("Pre-Restore Integrity Check", color = InkPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Exported: ${dateFmt.format(Date(report.exportedAtMillis))}" +
                        if (report.wasEncrypted) " · Encrypted" else " · Plain JSON",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(report.checksumStatus.label, checksumColor, GraphiteElevated)
                    StatusPill(report.schemaStatus.label, schemaColor, GraphiteElevated)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(GraphiteElevated)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("Backup Contents (schema v${report.archiveSchemaVersion} / DB v${report.archiveDbVersion})", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    Text("• ${report.exercisesCount} exercises", style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                    Text("• ${report.sessionsCount} workouts (${report.setLogsCount} sets)", style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                    Text("• ${report.measurementsCount} body check-ins", style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                    if (report.photosCount > 0) {
                        Text("• ${report.photosCount} photo metadata entries", style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                    }
                }
                if (report.errors.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(StatusCoralDim.copy(alpha = 0.65f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Restore Blocked — Integrity Errors", style = MaterialTheme.typography.labelMedium, color = StatusCoral)
                        report.errors.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = InkPrimary) }
                    }
                }
                if (report.warnings.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(StatusAmberDim.copy(alpha = 0.55f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Warnings", style = MaterialTheme.typography.labelMedium, color = StatusAmber)
                        report.warnings.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = InkPrimary) }
                    }
                }
                Text(
                    "Warning: Restoring will replace all current local data ($currentSessionsCount existing workout${if (currentSessionsCount == 1) "" else "s"}).",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusCoral
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = onConfirmRestore,
                enabled = report.isValid,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
            ) { Text("Replace & Restore") }
        }
    )
}

@Composable
private fun CreateExerciseDialog(
    onDismiss: () -> Unit,
    onSave: (ExerciseEntity) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var primary by remember { mutableStateOf(MuscleGroup.LATS) }
    var mechanics by remember { mutableStateOf(MechanicsType.COMPOUND) }
    var pattern by remember { mutableStateOf(MovementPattern.VERTICAL_PULL) }
    var equip by remember { mutableStateOf(EquipmentType.CABLE) }
    var cues by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        title = { Text("New Custom Exercise", color = InkPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(name, { name = it }, label = { Text("Exercise name") }, singleLine = true)
                Text("Primary Muscle", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MuscleGroup.entries.forEach { mg ->
                        MuscleFilterChip(mg.shortName, primary == mg) { primary = mg }
                    }
                }
                Text("Movement Pattern", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MovementPattern.entries.forEach { mp ->
                        MuscleFilterChip(mp.displayName, pattern == mp) { pattern = mp }
                    }
                }
                Text("Equipment Required", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EquipmentType.entries.forEach { eq ->
                        MuscleFilterChip(eq.displayName, equip == eq) { equip = eq }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MechanicsType.entries.forEach { m ->
                        val sel = mechanics == m
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) StatusCyanDim else GraphiteElevated)
                                .clickable { mechanics = m }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(m.displayName, style = MaterialTheme.typography.labelSmall, color = if (sel) StatusCyan else InkSecondary)
                        }
                    }
                }
                OutlinedTextField(cues, { cues = it }, label = { Text("Execution cues (optional)") })
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            ExerciseEntity(
                                name = name.trim(),
                                primaryMuscle = primary.name,
                                movementPattern = pattern.name,
                                mechanicsType = mechanics.name,
                                requiredEquipmentEncoded = equip.name,
                                substituteGroup = "custom_${primary.name.lowercase(Locale.US)}",
                                axialFatigueFactor = if (mechanics == MechanicsType.COMPOUND) 1.0 else 0.5,
                                executionCues = cues.trim(),
                                isCustom = true
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
            ) { Text("Save") }
        }
    )
}

private fun encodeSecondaryMuscles(map: Map<MuscleGroup, Double>): String =
    map.entries
        .filter { it.value > 0.0 }
        .sortedBy { it.key.displayName }
        .joinToString("|") { (muscle, weight) ->
            val clamped = weight.coerceIn(0.05, 1.0)
            "${muscle.name}:${String.format(Locale.US, "%.2f", clamped)}"
        }

@Composable
private fun CalibrateExerciseDialog(
    exercise: ExerciseEntity,
    onDismiss: () -> Unit,
    onSave: (ExerciseEntity) -> Unit
) {
    var baseStepText by remember(exercise.id) { mutableStateOf(exercise.weightIncrementKg.toString()) }
    var microStepText by remember(exercise.id) { mutableStateOf(exercise.microplateStepKg?.toString().orEmpty()) }
    var isUnilateral by remember(exercise.id) { mutableStateOf(exercise.isUnilateral) }
    var note by remember(exercise.id) { mutableStateOf(exercise.calibrationNotes) }
    var secondaryWeights by remember(exercise.id) { mutableStateOf(exercise.secondaryMuscles()) }
    var showAddMusclePicker by remember(exercise.id) { mutableStateOf(false) }

    val primaryMuscle = remember(exercise.primaryMuscle) { exercise.primaryMuscleGroup() }
    val defaultSecondary = remember(exercise.name) {
        SeedData.defaultExercises().find { it.name == exercise.name }?.secondaryMuscles().orEmpty()
    }
    val hasModifiedMap = remember(secondaryWeights, defaultSecondary) {
        encodeSecondaryMuscles(secondaryWeights) != encodeSecondaryMuscles(defaultSecondary)
    }
    val availableMusclesToAdd = remember(primaryMuscle, secondaryWeights) {
        MuscleGroup.entries.filter { it != primaryMuscle && it !in secondaryWeights.keys }
    }
    val presets = listOf(0.5, 1.0, 1.25, 2.0, 2.5, 5.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        title = {
            Column {
                Text("Calibrate Machine & Map", color = InkPrimary)
                Text(exercise.name, style = MaterialTheme.typography.bodySmall, color = VoltMint)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Set exact weight increments available at your gym so progression suggestions never recommend nonexistent weights.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                Text("Base pin / plate step (kg)", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { p ->
                        val active = baseStepText.toDoubleOrNull() == p
                        MuscleFilterChip("$p kg", active) { baseStepText = p.toString() }
                    }
                }
                OutlinedTextField(
                    value = baseStepText,
                    onValueChange = { baseStepText = it },
                    label = { Text("Base increment (kg)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = microStepText,
                    onValueChange = { microStepText = it },
                    label = { Text("Smallest add-on microplate (kg, optional)") },
                    placeholder = { Text("e.g., 1.25 for Panatta or cable") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Unilateral L/R tracking", style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
                        Text("Default to Left & Right inputs when logging", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    }
                    Switch(
                        checked = isUnilateral,
                        onCheckedChange = { isUnilateral = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldPrimary, checkedThumbColor = OnEmeraldDark)
                    )
                }

                // Secondary Muscle Map Calibration
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Secondary Muscle Map",
                        style = MaterialTheme.typography.titleSmall,
                        color = InkPrimary
                    )
                    if (hasModifiedMap) {
                        TextButton(
                            onClick = { secondaryWeights = defaultSecondary },
                            modifier = Modifier.testTag("reset_muscle_map_button")
                        ) {
                            Text("Reset Map", style = MaterialTheme.typography.labelSmall, color = StatusCyan)
                        }
                    }
                }
                Text(
                    "User-calibrated biomechanical estimate (0.05–1.00). Immediately updates weekly indirect volume, recovery, and interference math (not EMG).",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
                StatusPill(
                    text = "Primary: ${primaryMuscle.displayName} (1.00×)",
                    color = VoltMint,
                    backgroundColor = EmeraldContainer
                )
                if (secondaryWeights.isEmpty()) {
                    Text(
                        "No secondary muscles assigned (direct stimulus only).",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        secondaryWeights.entries.sortedBy { it.key.displayName }.forEach { (muscle, weight) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(GraphiteElevated)
                                    .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                                    .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    muscle.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        val next = (((weight - 0.05) * 20.0).roundToInt() / 20.0).coerceIn(0.05, 1.0)
                                        secondaryWeights = secondaryWeights.toMutableMap().apply { put(muscle, next) }
                                    }
                                ) {
                                    Text("−", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                }
                                Text(
                                    String.format(Locale.US, "%.2f×", weight),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VoltMint,
                                    fontWeight = FontWeight.SemiBold
                                )
                                IconButton(
                                    onClick = {
                                        val next = (((weight + 0.05) * 20.0).roundToInt() / 20.0).coerceIn(0.05, 1.0)
                                        secondaryWeights = secondaryWeights.toMutableMap().apply { put(muscle, next) }
                                    }
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase ${muscle.displayName} factor", tint = VoltMint, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        secondaryWeights = secondaryWeights.toMutableMap().apply { remove(muscle) }
                                    }
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove ${muscle.displayName}", tint = StatusCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                if (availableMusclesToAdd.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showAddMusclePicker = !showAddMusclePicker },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("toggle_add_secondary_muscle_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (showAddMusclePicker) "Hide Muscle List" else "Add Secondary Muscle")
                    }
                    if (showAddMusclePicker) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            availableMusclesToAdd.forEach { m ->
                                MuscleFilterChip(m.displayName, false) {
                                    secondaryWeights = secondaryWeights.toMutableMap().apply { put(m, 0.35) }
                                    showAddMusclePicker = false
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Calibration note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = {
                    val baseStep = (baseStepText.toDoubleOrNull() ?: exercise.weightIncrementKg).coerceIn(0.25, 20.0)
                    val microStep = microStepText.toDoubleOrNull()?.takeIf { it > 0.0 }?.coerceIn(0.25, 10.0)
                    onSave(
                        exercise.copy(
                            secondaryMusclesEncoded = encodeSecondaryMuscles(secondaryWeights),
                            weightIncrementKg = baseStep,
                            microplateStepKg = microStep,
                            isUnilateral = isUnilateral,
                            calibrationNotes = note.trim()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark),
                modifier = Modifier.testTag("save_calibration_button")
            ) { Text("Save Calibration") }
        }
    )
}

