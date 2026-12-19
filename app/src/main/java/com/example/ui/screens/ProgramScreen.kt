package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ExerciseEntity
import com.example.data.local.MesocycleEntity
import com.example.data.local.PlannedExerciseEntity
import com.example.data.local.TrainingDayEntity
import com.example.data.model.MesocyclePhase
import com.example.data.model.MuscleGroup
import com.example.data.model.SpecializationLevel
import com.example.data.model.WEEKDAY_LABELS
import com.example.domain.CounterfactualChange
import com.example.domain.CounterfactualResult
import com.example.domain.OverlapSeverity
import com.example.domain.SessionOptimizationResult
import com.example.domain.SubstitutionRecommendation
import com.example.ui.components.CompactStepperRow
import com.example.ui.components.DashCard
import com.example.ui.components.MetricTile
import com.example.ui.components.StatusPill
import com.example.ui.components.VolumeLandmarkBar
import com.example.ui.components.fmtOne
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
import java.util.Locale

@Composable
fun ProgramScreen(
    state: MainUiState,
    onSetActiveMeso: (Long) -> Unit,
    onCreateMeso: (String, Int, Int, Int) -> Unit,
    onUpdateMesoMeta: (Long, String, Int, Int, Int, MesocyclePhase, Int) -> Unit,
    onUpdateDay: (TrainingDayEntity) -> Unit,
    onAddPlanned: (Long, Long, Int, Int, Int, Int, Double) -> Unit,
    onUpdatePlanned: (PlannedExerciseEntity) -> Unit,
    onDeletePlanned: (Long) -> Unit,
    onMovePlanned: (Long, Int) -> Unit,
    onSwapPlanned: (Long, Long) -> Unit,
    onUpdateSpecialization: (MuscleGroup, Double, Double, Double, SpecializationLevel) -> Unit,
    onStartDay: (TrainingDayEntity) -> Unit,
    getSubstitutions: (ExerciseEntity) -> List<SubstitutionRecommendation>,
    onOptimizeDay: (TrainingDayEntity) -> SessionOptimizationResult = { day ->
        com.example.domain.SessionOptimizerEngine.optimizeDay(day, state.plannedByDayId[day.id].orEmpty(), state.exercisesById)
    },
    onApplyOptimizedDay: (SessionOptimizationResult) -> Unit = {},
    simulateCounterfactual: (List<CounterfactualChange>) -> CounterfactualResult = { changes ->
        com.example.domain.CounterfactualSimulatorEngine.simulate(
            state.activeDays, state.plannedByDayId, changes, state.exercisesById,
            state.muscleTargets.associateBy { it.muscle() }, state.prefs.indirectVolumeWeight
        )
    },
    onApplyCounterfactualScenario: (CounterfactualResult) -> Unit = {}
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Schedule", "Mesos", "What-If", "Interference")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Program & Mesocycle", style = MaterialTheme.typography.headlineMedium, color = InkPrimary)
            Text(
                state.activeMesocycle?.let { "${it.name} · Week ${it.currentWeek} of ${it.totalWeeks}" } ?: "Configure your weekly hypertrophy plan",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )
        }
        TabRow(selectedTabIndex = tabIndex, containerColor = ObsidianBg, contentColor = EmeraldPrimary) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = tabIndex == idx,
                    onClick = { tabIndex = idx },
                    text = { Text(title, maxLines = 1) }
                )
            }
        }

        when (tabIndex) {
            0 -> ScheduleEditorTab(
                state = state,
                onUpdateDay = onUpdateDay,
                onAddPlanned = onAddPlanned,
                onUpdatePlanned = onUpdatePlanned,
                onDeletePlanned = onDeletePlanned,
                onMovePlanned = onMovePlanned,
                onSwapPlanned = onSwapPlanned,
                onStartDay = onStartDay,
                getSubstitutions = getSubstitutions,
                onOptimizeDay = onOptimizeDay,
                onApplyOptimizedDay = onApplyOptimizedDay
            )
            1 -> MesocycleManagerTab(
                state = state,
                onSetActiveMeso = onSetActiveMeso,
                onCreateMeso = onCreateMeso,
                onUpdateMesoMeta = onUpdateMesoMeta
            )
            2 -> ProgramSimulatorTab(
                state = state,
                onUpdateSpecialization = onUpdateSpecialization,
                simulateCounterfactual = simulateCounterfactual,
                onApplyCounterfactualScenario = onApplyCounterfactualScenario,
                getSubstitutions = getSubstitutions
            )
            3 -> OverlapAnalysisTab(
                state = state,
                onOptimizeDay = onOptimizeDay,
                onApplyOptimizedDay = onApplyOptimizedDay
            )
        }
    }
}

@Composable
private fun ScheduleEditorTab(
    state: MainUiState,
    onUpdateDay: (TrainingDayEntity) -> Unit,
    onAddPlanned: (Long, Long, Int, Int, Int, Int, Double) -> Unit,
    onUpdatePlanned: (PlannedExerciseEntity) -> Unit,
    onDeletePlanned: (Long) -> Unit,
    onMovePlanned: (Long, Int) -> Unit,
    onSwapPlanned: (Long, Long) -> Unit,
    onStartDay: (TrainingDayEntity) -> Unit,
    getSubstitutions: (ExerciseEntity) -> List<SubstitutionRecommendation>,
    onOptimizeDay: (TrainingDayEntity) -> SessionOptimizationResult,
    onApplyOptimizedDay: (SessionOptimizationResult) -> Unit
) {
    var selectedDow by remember { mutableIntStateOf(0) }
    val selectedDay = state.activeDays.find { it.dayOfWeek == selectedDow } ?: state.activeDays.firstOrNull()
    val plannedList = selectedDay?.let { state.plannedByDayId[it.id].orEmpty() }.orEmpty()
    var showAddPicker by remember { mutableStateOf(false) }
    var editingPlanned by remember { mutableStateOf<PlannedExerciseEntity?>(null) }
    var swapPlanned by remember { mutableStateOf<PlannedExerciseEntity?>(null) }
    var editingDay by remember { mutableStateOf(false) }
    var optimizationPreview by remember { mutableStateOf<SessionOptimizationResult?>(null) }
    val unit = state.prefs.weightUnit

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 7-Day Selector
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WEEKDAY_LABELS.forEachIndexed { idx, label ->
                    val d = state.activeDays.find { it.dayOfWeek == idx }
                    val isSelected = selectedDow == idx
                    val isRest = d?.isRestDay == true
                    Column(
                        modifier = Modifier
                            .width(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) EmeraldPrimary else GraphiteSurface)
                            .border(1.dp, if (isSelected) EmeraldPrimary else HairlineBorder, RoundedCornerShape(12.dp))
                            .clickable { selectedDow = idx }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = if (isSelected) OnEmeraldDark else InkPrimary)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (isRest) "REST" else "${state.plannedByDayId[d?.id].orEmpty().sumOf { it.targetSets }}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) OnEmeraldDark else if (isRest) InkMuted else VoltMint
                        )
                    }
                }
            }
        }

        if (selectedDay != null) {
            item {
                DashCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(selectedDay.name, style = MaterialTheme.typography.titleLarge, color = InkPrimary)
                            Text(
                                if (selectedDay.isRestDay) "Rest / Active Recovery" else "${plannedList.size} exercises · ${plannedList.sumOf { it.targetSets }} working sets · ${selectedDay.focusTag}",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                        IconButton(onClick = { editingDay = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit day", tint = InkSecondary)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!selectedDay.isRestDay) {
                            Button(
                                onClick = { onStartDay(selectedDay) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Train Day")
                            }
                            OutlinedButton(
                                onClick = { showAddPicker = true },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Lift")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onUpdateDay(selectedDay.copy(isRestDay = false, name = "Custom Training Day")) },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("Convert to Training Day")
                            }
                        }
                    }
                    if (!selectedDay.isRestDay && plannedList.size >= 2) {
                        val dayInterference = state.interferenceSummary.sessionReports[selectedDay.id]
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { optimizationPreview = onOptimizeDay(selectedDay) },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("optimize_session_button")
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = StatusCyan)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Optimize Order & Rest" +
                                    (dayInterference?.takeIf { it.estimatedAvgPenaltyPct > 0.2 }?.let { " (est. -${fmtOne(it.estimatedAvgPenaltyPct)}% fatigue)" } ?: ""),
                                color = StatusCyan
                            )
                        }
                    }
                }
            }

            if (!selectedDay.isRestDay) {
                items(plannedList, key = { it.id }) { p ->
                    val ex = state.exercisesById[p.exerciseId]
                    DashCard(contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ex?.name ?: "Exercise", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                Text(
                                    "${p.targetSets} sets × ${p.targetRepMin}–${p.targetRepMax} reps @ ${p.targetRir} RIR · ${fmtOne(unit.fromKg(p.targetWeightKg))} ${unit.symbol}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VoltMint
                                )
                                Text(
                                    "${ex?.primaryMuscleGroup()?.displayName.orEmpty()} · Rest ${p.restSeconds}s",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkMuted
                                )
                            }
                            Row {
                                IconButton(onClick = { onMovePlanned(p.id, -1) }) {
                                    Text("↑", style = MaterialTheme.typography.titleMedium, color = InkSecondary)
                                }
                                IconButton(onClick = { onMovePlanned(p.id, 1) }) {
                                    Text("↓", style = MaterialTheme.typography.titleMedium, color = InkSecondary)
                                }
                                IconButton(onClick = { editingPlanned = p }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit prescription", tint = InkSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { swapPlanned = p }) {
                                    Icon(Icons.Rounded.SwapHoriz, contentDescription = "Swap exercise", tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { onDeletePlanned(p.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete exercise", tint = StatusCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPicker && selectedDay != null) {
        ExercisePickerDialog(
            exercises = state.exercises,
            availableEquipment = state.availableEquipmentSet,
            onDismiss = { showAddPicker = false },
            onSelect = { ex ->
                onAddPlanned(selectedDay.id, ex.id, 3, ex.defaultRepMin, ex.defaultRepMax, 2, 40.0)
                showAddPicker = false
            }
        )
    }

    if (editingDay && selectedDay != null) {
        var name by remember { mutableStateOf(selectedDay.name) }
        var focus by remember { mutableStateOf(selectedDay.focusTag) }
        var isRest by remember { mutableStateOf(selectedDay.isRestDay) }
        AlertDialog(
            onDismissRequest = { editingDay = false },
            containerColor = GraphiteSurface,
            title = { Text("Edit ${WEEKDAY_LABELS.getOrElse(selectedDay.dayOfWeek) { "Day" }}", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Day name") }, singleLine = true)
                    OutlinedTextField(value = focus, onValueChange = { focus = it }, label = { Text("Focus label") }, singleLine = true)
                    TextButton(onClick = { isRest = !isRest }) {
                        Text(if (isRest) "Status: Rest Day (tap to switch)" else "Status: Training Day (tap to mark Rest)", color = VoltMint)
                    }
                }
            },
            dismissButton = { TextButton(onClick = { editingDay = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateDay(selectedDay.copy(name = name.ifBlank { selectedDay.name }, focusTag = focus, isRestDay = isRest))
                        editingDay = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Save") }
            }
        )
    }

    editingPlanned?.let { p ->
        val ex = state.exercisesById[p.exerciseId]
        var sets by remember { mutableIntStateOf(p.targetSets) }
        var repMin by remember { mutableIntStateOf(p.targetRepMin) }
        var repMax by remember { mutableIntStateOf(p.targetRepMax) }
        var rir by remember { mutableIntStateOf(p.targetRir) }
        var weightKg by remember { mutableStateOf(p.targetWeightKg) }
        AlertDialog(
            onDismissRequest = { editingPlanned = null },
            containerColor = GraphiteSurface,
            title = { Text(ex?.name ?: "Edit Prescription", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactStepperRow("Sets", "$sets", { sets = (sets - 1).coerceAtLeast(1) }, { sets = (sets + 1).coerceAtMost(10) })
                    CompactStepperRow("Min Reps", "$repMin", { repMin = (repMin - 1).coerceAtLeast(4) }, { repMin = (repMin + 1).coerceAtMost(repMax) })
                    CompactStepperRow("Max Reps", "$repMax", { repMax = (repMax - 1).coerceAtLeast(repMin) }, { repMax = (repMax + 1).coerceAtMost(30) })
                    CompactStepperRow("Target RIR", "$rir", { rir = (rir - 1).coerceAtLeast(0) }, { rir = (rir + 1).coerceAtMost(4) })
                    CompactStepperRow(
                        "Weight (${unit.symbol})",
                        fmtOne(unit.fromKg(weightKg)),
                        { weightKg = (weightKg - (ex?.weightIncrementKg ?: 2.5)).coerceAtLeast(0.0) },
                        { weightKg += (ex?.weightIncrementKg ?: 2.5) }
                    )
                }
            },
            dismissButton = { TextButton(onClick = { editingPlanned = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdatePlanned(p.copy(targetSets = sets, targetRepMin = repMin, targetRepMax = repMax, targetRir = rir, targetWeightKg = weightKg))
                        editingPlanned = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Save Snapshot") }
            }
        )
    }

    swapPlanned?.let { p ->
        val source = state.exercisesById[p.exerciseId]
        val subs = if (source != null) getSubstitutions(source) else emptyList()
        AlertDialog(
            onDismissRequest = { swapPlanned = null },
            containerColor = GraphiteSurface,
            title = { Text("Evidence-Based Swap", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Filtered to owned gym equipment:", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    subs.forEach { rec ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(GraphiteElevated)
                                .clickable {
                                    onSwapPlanned(p.id, rec.candidate.id)
                                    swapPlanned = null
                                }
                                .padding(10.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(rec.candidate.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary, modifier = Modifier.weight(1f))
                                StatusPill("${rec.matchScore}%", VoltMint, EmeraldContainer)
                            }
                            Text(rec.reason, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { swapPlanned = null }) { Text("Close") } }
        )
    }

    optimizationPreview?.let { opt ->
        SessionOptimizerDialog(
            result = opt,
            onDismiss = { optimizationPreview = null },
            onApply = {
                onApplyOptimizedDay(opt)
                optimizationPreview = null
            }
        )
    }
}

@Composable
private fun MesocycleManagerTab(
    state: MainUiState,
    onSetActiveMeso: (Long) -> Unit,
    onCreateMeso: (String, Int, Int, Int) -> Unit,
    onUpdateMesoMeta: (Long, String, Int, Int, Int, MesocyclePhase, Int) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingMeso by remember { mutableStateOf<MesocycleEntity?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = { showCreateDialog = true },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("create_mesocycle_button"),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Create Custom Mesocycle", fontWeight = FontWeight.Bold)
            }
        }
        items(state.mesocycles, key = { it.id }) { m ->
            DashCard(borderColor = if (m.isActive) EmeraldPrimary else HairlineBorder) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                        Text(
                            "Week ${m.currentWeek}/${m.totalWeeks} · Deload W${m.deloadWeek} · ${m.currentPhase().displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = VoltMint
                        )
                    }
                    if (m.isActive) StatusPill("ACTIVE", VoltMint, EmeraldContainer)
                }
                if (m.description.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(m.description, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!m.isActive) {
                        Button(
                            onClick = { onSetActiveMeso(m.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("Activate") }
                    }
                    OutlinedButton(
                        onClick = { editingMeso = m },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Edit Block") }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var totalWeeks by remember { mutableIntStateOf(6) }
        var deloadWeek by remember { mutableIntStateOf(6) }
        var rir by remember { mutableIntStateOf(2) }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = GraphiteSurface,
            title = { Text("New Mesocycle", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Block name") }, singleLine = true)
                    CompactStepperRow("Weeks", "$totalWeeks", { totalWeeks = (totalWeeks - 1).coerceAtLeast(3) }, { totalWeeks = (totalWeeks + 1).coerceAtMost(12) })
                    CompactStepperRow("Deload Wk", "$deloadWeek", { deloadWeek = (deloadWeek - 1).coerceAtLeast(3) }, { deloadWeek = (deloadWeek + 1).coerceAtMost(totalWeeks) })
                    CompactStepperRow("Base RIR", "$rir", { rir = (rir - 1).coerceAtLeast(0) }, { rir = (rir + 1).coerceAtMost(4) })
                }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateMeso(name.ifBlank { "Custom Block" }, totalWeeks, deloadWeek, rir)
                        showCreateDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Create") }
            }
        )
    }

    editingMeso?.let { m ->
        var name by remember { mutableStateOf(m.name) }
        var curW by remember { mutableIntStateOf(m.currentWeek) }
        var totW by remember { mutableIntStateOf(m.totalWeeks) }
        var dlW by remember { mutableIntStateOf(m.deloadWeek) }
        var rir by remember { mutableIntStateOf(m.baseTargetRir) }
        var phase by remember { mutableStateOf(m.currentPhase()) }
        AlertDialog(
            onDismissRequest = { editingMeso = null },
            containerColor = GraphiteSurface,
            title = { Text("Configure Mesocycle", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    CompactStepperRow("Current Wk", "$curW", { curW = (curW - 1).coerceAtLeast(1) }, { curW = (curW + 1).coerceAtMost(totW) })
                    CompactStepperRow("Total Wks", "$totW", { totW = (totW - 1).coerceAtLeast(3) }, { totW = (totW + 1).coerceAtMost(12) })
                    CompactStepperRow("Deload Wk", "$dlW", { dlW = (dlW - 1).coerceAtLeast(3) }, { dlW = (dlW + 1).coerceAtMost(totW) })
                    CompactStepperRow("Base RIR", "$rir", { rir = (rir - 1).coerceAtLeast(0) }, { rir = (rir + 1).coerceAtMost(4) })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MesocyclePhase.entries.forEach { ph ->
                            val sel = phase == ph
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) EmeraldPrimary else GraphiteElevated)
                                    .clickable { phase = ph }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(ph.displayName.take(5), style = MaterialTheme.typography.labelSmall, color = if (sel) OnEmeraldDark else InkSecondary)
                            }
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { editingMeso = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateMesoMeta(m.id, name, totW, curW, dlW, phase, rir)
                        editingMeso = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Save") }
            }
        )
    }
}

@Composable
private fun ProgramSimulatorTab(
    state: MainUiState,
    onUpdateSpecialization: (MuscleGroup, Double, Double, Double, SpecializationLevel) -> Unit,
    simulateCounterfactual: (List<CounterfactualChange>) -> CounterfactualResult,
    onApplyCounterfactualScenario: (CounterfactualResult) -> Unit,
    getSubstitutions: (ExerciseEntity) -> List<SubstitutionRecommendation>
) {
    val sim = state.programSimulation ?: return
    var editingLandmarkMuscle by remember { mutableStateOf<MuscleGroup?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CounterfactualLabCard(
                state = state,
                simulateCounterfactual = simulateCounterfactual,
                onApplyScenario = onApplyCounterfactualScenario,
                getSubstitutions = getSubstitutions
            )
        }
        item {
            DashCard {
                Text("Live Program Simulation Preview", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Text(
                    "Deterministic projection of weekly direct + indirect sets, fatigue density, and V-Taper bias for your active schedule.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Total Sets", "${sim.totalWeeklySets}", "Est. ${sim.estimatedWeeklyDurationMinutes} min/wk", VoltMint, Modifier.weight(1f))
                    MetricTile("Axial Load", String.format(Locale.US, "%.2f", sim.avgAxialFatigue), "Per exercise", StatusCyan, Modifier.weight(1f))
                    MetricTile("V-Taper %", "${sim.vTaperFocusPercent}%", "${sim.overMrvMusclesCount} over MRV", if (sim.overMrvMusclesCount > 0) StatusCoral else EmeraldPrimary, Modifier.weight(1f))
                }
            }
        }
        item {
            Text("MUSCLE SPECIALIZATION & PROJECTED LANDMARKS", style = MaterialTheme.typography.labelSmall, color = InkMuted)
        }
        items(sim.volumeReports, key = { it.muscle.name }) { report ->
            val target = state.muscleTargets.find { it.muscleGroup == report.muscle.name }
            DashCard(contentPadding = PaddingValues(14.dp)) {
                VolumeLandmarkBar(report = report)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SpecializationLevel.entries.forEach { lvl ->
                        val selected = report.specialization == lvl
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) EmeraldContainer else GraphiteElevated)
                                .border(1.dp, if (selected) EmeraldPrimary else HairlineBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    onUpdateSpecialization(
                                        report.muscle,
                                        target?.customMev ?: report.muscle.defaultMev,
                                        target?.customMav ?: report.muscle.defaultMav,
                                        target?.customMrv ?: report.muscle.defaultMrv,
                                        lvl
                                    )
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lvl.displayName, style = MaterialTheme.typography.labelSmall, color = if (selected) VoltMint else InkSecondary)
                        }
                    }
                    IconButton(onClick = { editingLandmarkMuscle = report.muscle }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit landmarks", tint = InkSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    editingLandmarkMuscle?.let { mg ->
        val existing = state.muscleTargets.find { it.muscleGroup == mg.name }
        var mev by remember(mg) { mutableStateOf(existing?.customMev ?: mg.defaultMev) }
        var mav by remember(mg) { mutableStateOf(existing?.customMav ?: mg.defaultMav) }
        var mrv by remember(mg) { mutableStateOf(existing?.customMrv ?: mg.defaultMrv) }
        val spec = existing?.specializationLevel() ?: SpecializationLevel.BALANCED
        AlertDialog(
            onDismissRequest = { editingLandmarkMuscle = null },
            containerColor = GraphiteSurface,
            title = { Text("${mg.displayName} Landmarks", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Base weekly set thresholds before specialization multiplier (${spec.displayName}).", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    CompactStepperRow("Base MEV", fmtOne(mev), { mev = (mev - 1.0).coerceAtLeast(1.0) }, { mev = (mev + 1.0).coerceAtMost(mav - 1.0) })
                    CompactStepperRow("Base MAV", fmtOne(mav), { mav = (mav - 1.0).coerceAtLeast(mev + 1.0) }, { mav = (mav + 1.0).coerceAtMost(mrv - 1.0) })
                    CompactStepperRow("Base MRV", fmtOne(mrv), { mrv = (mrv - 1.0).coerceAtLeast(mav + 1.0) }, { mrv = (mrv + 1.0).coerceAtMost(36.0) })
                }
            },
            dismissButton = { TextButton(onClick = { editingLandmarkMuscle = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateSpecialization(mg, mev, mav, mrv, spec)
                        editingLandmarkMuscle = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Save Landmarks") }
            }
        )
    }
}

@Composable
private fun OverlapAnalysisTab(
    state: MainUiState,
    onOptimizeDay: (TrainingDayEntity) -> SessionOptimizationResult,
    onApplyOptimizedDay: (SessionOptimizationResult) -> Unit
) {
    val summary = state.interferenceSummary
    var optimizationPreview by remember { mutableStateOf<SessionOptimizationResult?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DashCard {
                Text("Training Interference Model", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Text(
                    "Models exponential residual fatigue across days (1–2d gaps + Sun→Mon wrap) and exercise-order spillover inside each session. Penalties are modeled estimates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Cross-Day", fmtOne(summary.totalCrossDayScore), "Residual fatigue", if (summary.totalCrossDayScore > 80) StatusCoral else StatusCyan, Modifier.weight(1f))
                    MetricTile("Intra-Sess", fmtOne(summary.totalIntraSessionScore), "Order spillover", if (summary.totalIntraSessionScore > 30) StatusAmber else VoltMint, Modifier.weight(1f))
                    MetricTile("Est Penalty", "${String.format(Locale.US, "%.1f", summary.avgEstimatedPerfPenaltyPct)}%", "${summary.highRiskCount} high-risk", if (summary.highRiskCount > 0) StatusCoral else VoltMint, Modifier.weight(1f))
                }
            }
        }

        item {
            Text("CROSS-DAY RESIDUAL FATIGUE INTERFERENCE", style = MaterialTheme.typography.labelSmall, color = InkMuted)
        }
        if (summary.crossDayItems.isEmpty()) {
            item {
                DashCard(containerColor = EmeraldContainer.copy(alpha = 0.4f), borderColor = EmeraldPrimary.copy(alpha = 0.4f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = VoltMint)
                        Text("Minimal cross-day residual fatigue carryover across your weekly split.", style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                    }
                }
            }
        } else {
            items(summary.crossDayItems.take(10)) { item ->
                val color = when (item.severity) {
                    OverlapSeverity.HIGH -> StatusCoral
                    OverlapSeverity.MODERATE -> StatusAmber
                    OverlapSeverity.LOW -> StatusCyan
                }
                val bg = when (item.severity) {
                    OverlapSeverity.HIGH -> StatusCoralDim
                    OverlapSeverity.MODERATE -> StatusAmberDim
                    OverlapSeverity.LOW -> StatusCyanDim
                }
                DashCard(borderColor = color.copy(alpha = 0.45f), contentPadding = PaddingValues(13.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${item.muscle.displayName} · ${item.pairLabel} (${item.dayGap}d gap)", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text(
                                "${item.sourceDayName} → ${item.targetDayName} · residual ${fmtOne(item.residualFatigueScore)} · est. -${String.format(Locale.US, "%.1f", item.estimatedPerfPenaltyPct)}% output",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                        StatusPill(item.severity.label, color, bg)
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("INTRA-SESSION EXERCISE ORDER INTERFERENCE", style = MaterialTheme.typography.labelSmall, color = InkMuted)
        }
        items(state.activeDays.filter { !it.isRestDay }, key = { it.id }) { day ->
            val rep = summary.sessionReports[day.id]
            if (rep != null) {
                DashCard(contentPadding = PaddingValues(13.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(day.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text(
                                "Score ${fmtOne(rep.totalScore)} · avg -${String.format(Locale.US, "%.1f", rep.estimatedAvgPenaltyPct)}% (peak -${String.format(Locale.US, "%.1f", rep.estimatedPeakPenaltyPct)}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                        TextButton(onClick = { optimizationPreview = onOptimizeDay(day) }) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = StatusCyan)
                            Spacer(Modifier.width(4.dp))
                            Text("Optimize", color = StatusCyan)
                        }
                    }
                    if (rep.pairwiseIssues.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        rep.pairwiseIssues.take(3).forEach { pair ->
                            Text(
                                "• ${pair.earlierExerciseName} → ${pair.laterExerciseName}: ${pair.reason} (est. -${fmtOne(pair.estimatedPerfPenaltyPct)}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pair.estimatedPerfPenaltyPct >= 5.0) StatusAmber else InkSecondary
                            )
                        }
                    } else {
                        Text("Clean exercise order.", style = MaterialTheme.typography.labelSmall, color = VoltMint)
                    }
                }
            }
        }
    }

    optimizationPreview?.let { opt ->
        SessionOptimizerDialog(
            result = opt,
            onDismiss = { optimizationPreview = null },
            onApply = {
                onApplyOptimizedDay(opt)
                optimizationPreview = null
            }
        )
    }
}
