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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ExerciseEntity
import com.example.data.local.SetLogEntity
import com.example.data.local.TrainingDayEntity
import com.example.data.model.SetType
import com.example.data.model.TrainingContextTag
import com.example.data.model.WeightUnit
import com.example.domain.GripFatigueLevel
import com.example.domain.SubstitutionRecommendation
import com.example.ui.components.DashCard
import com.example.ui.components.StatusPill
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
import com.example.ui.theme.monoMetricStyle
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.RestTimerState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WorkoutLoggerScreen(
    state: MainUiState,
    restTimer: RestTimerState,
    onStartDay: (TrainingDayEntity) -> Unit,
    onStartBlank: () -> Unit,
    onAddExercise: (Long) -> Unit,
    onAddSet: (Long) -> Unit,
    onUpdateSet: (SetLogEntity, Boolean) -> Unit,
    onDeleteSet: (Long) -> Unit,
    onRemoveExercise: (Long) -> Unit,
    onSwapExercise: (Long, Long) -> Unit,
    onDeleteCompletedSession: (Long) -> Unit,
    onDiscardSession: () -> Unit,
    onFinishSession: (Int, String) -> Unit,
    onStartTimer: (Int) -> Unit,
    onAdjustTimer: (Int) -> Unit,
    onStopTimer: () -> Unit,
    getSubstitutions: (ExerciseEntity) -> List<SubstitutionRecommendation>
) {
    val active = state.activeSession
    val unit = state.prefs.weightUnit
    var showAddExerciseDialog by remember { mutableStateOf(false) }
    var showFinishDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var swapTargetExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    if (active == null) {
        WorkoutLaunchpad(
            state = state,
            unit = unit,
            onStartDay = onStartDay,
            onStartBlank = onStartBlank,
            onDeleteSession = onDeleteCompletedSession
        )
        return
    }

    val grouped = remember(state.activeSessionSets) {
        state.activeSessionSets.groupBy { it.exerciseId }
            .entries
            .sortedBy { (_, sets) -> sets.minOfOrNull { it.exerciseOrder } ?: 0 }
    }
    val completedCount = state.activeSessionSets.count { it.isCompleted }
    val totalCount = state.activeSessionSets.size
    val liveTonnageKg = state.activeSessionSets.filter { it.isCompleted }.sumOf { it.weightKg * it.reps }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Live Session Top Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GraphiteSurface)
                .border(1.dp, HairlineBorder)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(active.title, style = MaterialTheme.typography.titleLarge, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "$completedCount/$totalCount sets · ${fmtOne(unit.fromKg(liveTonnageKg))} ${unit.symbol} tonnage",
                        style = MaterialTheme.typography.labelMedium,
                        color = VoltMint
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { showDiscardDialog = true }) {
                        Text("Discard", color = StatusCoral)
                    }
                    Button(
                        onClick = { showFinishDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark),
                        modifier = Modifier.height(48.dp).testTag("finish_workout_button")
                    ) {
                        Text("Finish", fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            // Rest Timer Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (restTimer.isRunning) EmeraldContainer else GraphiteElevated)
                    .border(1.dp, if (restTimer.isRunning) EmeraldPrimary else HairlineBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        Icons.Rounded.Timer,
                        contentDescription = "Rest timer",
                        tint = if (restTimer.isRunning) VoltMint else InkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    if (restTimer.isRunning) {
                        val m = restTimer.remainingSeconds / 60
                        val s = restTimer.remainingSeconds % 60
                        Text(
                            text = String.format(Locale.US, "%d:%02d", m, s),
                            style = monoMetricStyle(18f),
                            color = VoltMint
                        )
                    } else {
                        Text("Rest Timer", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                    }
                }
                if (restTimer.isRunning) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { onAdjustTimer(-15) }) { Text("-15s", color = InkPrimary) }
                        TextButton(onClick = { onAdjustTimer(15) }) { Text("+15s", color = VoltMint) }
                        TextButton(onClick = onStopTimer) { Text("Skip", color = StatusAmber) }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(60, 90, 120, 180).forEach { sec ->
                            TextButton(
                                onClick = { onStartTimer(sec) },
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) { Text("${sec}s", color = EmeraldPrimary) }
                        }
                    }
                }
            }

            // Live Grip Fatigue Meter (Forearm & Strap-Adjusted)
            val grip = state.activeGripFatigue
            if (grip.fatiguePercent > 0 || grip.bareHandPullSets > 0 || grip.strappedPullSets > 0) {
                Spacer(Modifier.height(6.dp))
                val gripColor = when (grip.level) {
                    GripFatigueLevel.FRESH -> VoltMint
                    GripFatigueLevel.MODERATE -> StatusCyan
                    GripFatigueLevel.ELEVATED -> StatusAmber
                    GripFatigueLevel.LIMITING -> StatusCoral
                }
                val gripBg = when (grip.level) {
                    GripFatigueLevel.FRESH -> EmeraldContainer
                    GripFatigueLevel.MODERATE -> StatusCyanDim
                    GripFatigueLevel.ELEVATED -> StatusAmberDim
                    GripFatigueLevel.LIMITING -> StatusCoralDim
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(gripBg.copy(alpha = 0.6f))
                        .border(1.dp, gripColor.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Grip Fatigue: ${grip.fatiguePercent}% · ${grip.level.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = gripColor
                    )
                    if (grip.bareHandPullSets > 0 || grip.strappedPullSets > 0) {
                        Text(
                            "Bare ${grip.bareHandPullSets} · Straps ${grip.strappedPullSets}",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary
                        )
                    }
                }
            }
        }

        // Scrollable Exercise Set Loggers
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (grouped.isEmpty()) {
                item {
                    DashCard {
                        Text("Empty session", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text("Tap Add Exercise below to start logging sets, reps, RIR, and execution quality.", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                }
            }
            items(grouped, key = { it.key }) { (exId, sets) ->
                val ex = state.exercisesById[exId]
                val plannedForEx = remember(active.trainingDayId, state.plannedByDayId, exId) {
                    active.trainingDayId?.let { dayId ->
                        state.plannedByDayId[dayId]?.firstOrNull { it.exerciseId == exId }
                    }
                }
                val previousBestSet = remember(state.allSetLogs, active.id, exId) {
                    val prevSets = state.allSetLogs.filter {
                        it.sessionId != active.id && it.exerciseId == exId && it.isCompleted && it.type().countsForVolume
                    }
                    val lastSessionId = prevSets.maxByOrNull { it.completedAtMillis }?.sessionId
                    if (lastSessionId == null) null
                    else prevSets.filter { it.sessionId == lastSessionId }
                        .maxByOrNull { com.example.domain.HypertrophyMath.estimateOneRepMaxKg(it.weightKg, it.reps) }
                }
                val prevSessionSetCount = remember(state.allSetLogs, active.id, exId) {
                    val prevSets = state.allSetLogs.filter {
                        it.sessionId != active.id && it.exerciseId == exId && it.isCompleted && it.type().countsForVolume
                    }
                    val lastSessionId = prevSets.maxByOrNull { it.completedAtMillis }?.sessionId
                    if (lastSessionId == null) 0 else prevSets.count { it.sessionId == lastSessionId }
                }
                var showCues by remember { mutableStateOf(false) }
                var unilateralMode by remember(ex?.id) {
                    mutableStateOf((ex?.isUnilateral == true) || sets.any { it.hasUnilateralData() })
                }
                val stepKg = ex?.effectiveStepKg() ?: 2.5
                val showStrapsControls = ex?.benefitsFromStraps() == true || ex?.primaryMuscleGroup() == com.example.data.model.MuscleGroup.FOREARMS
                DashCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ex?.name ?: "Exercise #$exId",
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                            Text(
                                text = "${ex?.primaryMuscleGroup()?.displayName.orEmpty()} · ±${fmtOne(unit.fromKg(stepKg))} ${unit.symbol}" +
                                    (plannedForEx?.let { " · ${it.targetRepMin}–${it.targetRepMax}r · ${it.restSeconds}s" } ?: ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusCyan
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (unilateralMode) EmeraldContainer else GraphiteElevated)
                                    .border(1.dp, if (unilateralMode) EmeraldPrimary else HairlineBorder, RoundedCornerShape(8.dp))
                                    .clickable { unilateralMode = !unilateralMode }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("L/R", style = MaterialTheme.typography.labelSmall, color = if (unilateralMode) VoltMint else InkMuted)
                            }
                            IconButton(onClick = { showCues = !showCues }) {
                                Icon(Icons.Rounded.Info, contentDescription = "Form cues", tint = InkSecondary, modifier = Modifier.size(18.dp))
                            }
                            if (ex != null) {
                                IconButton(onClick = { swapTargetExercise = ex }) {
                                    Icon(Icons.Rounded.SwapHoriz, contentDescription = "Swap exercise", tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                            IconButton(onClick = { onRemoveExercise(exId) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove exercise", tint = StatusCoral, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    if (previousBestSet != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Last: ${fmtOne(unit.fromKg(previousBestSet.weightKg))} ${unit.symbol} × ${previousBestSet.reps} @ ${previousBestSet.rir} RIR ($prevSessionSetCount sets)",
                            style = MaterialTheme.typography.labelSmall,
                            color = VoltMint
                        )
                    }

                    if (plannedForEx != null && plannedForEx.notes.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = plannedForEx.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(StatusAmberDim.copy(alpha = 0.55f))
                                .border(1.dp, StatusAmber.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }

                    if (showCues && ex != null && ex.executionCues.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = ex.executionCues,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(GraphiteElevated)
                                .padding(10.dp)
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    sets.forEachIndexed { idx, setLog ->
                        val copySource = if (idx > 0) sets[idx - 1] else previousBestSet
                        SetLogRow(
                            setLog = setLog,
                            unit = unit,
                            incrementKg = stepKg,
                            isUnilateralMode = unilateralMode,
                            showStrapControls = showStrapsControls,
                            copyLabel = if (idx > 0) "Copy S${sets[idx - 1].setNumber}" else if (previousBestSet != null) "Copy Last" else null,
                            onCopyPrev = copySource?.let { src ->
                                {
                                    onUpdateSet(
                                        setLog.copy(
                                            weightKg = src.weightKg,
                                            reps = src.reps,
                                            rir = src.rir,
                                            executionQuality = src.executionQuality,
                                            leftWeightKg = src.leftWeightKg,
                                            rightWeightKg = src.rightWeightKg,
                                            leftReps = src.leftReps,
                                            rightReps = src.rightReps,
                                            usedStraps = src.usedStraps
                                        ),
                                        false
                                    )
                                }
                            },
                            onUpdate = onUpdateSet,
                            onDelete = { onDeleteSet(setLog.id) }
                        )
                        Spacer(Modifier.height(8.dp))
                    }

                    OutlinedButton(
                        onClick = { onAddSet(exId) },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Set")
                    }
                }
            }

            item {
                Button(
                    onClick = { showAddExerciseDialog = true },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("add_exercise_session_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = GraphiteElevated, contentColor = VoltMint)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add Exercise to Session")
                }
            }
        }
    }

    if (showAddExerciseDialog) {
        ExercisePickerDialog(
            exercises = state.exercises,
            availableEquipment = state.availableEquipmentSet,
            onDismiss = { showAddExerciseDialog = false },
            onSelect = { ex ->
                onAddExercise(ex.id)
                showAddExerciseDialog = false
            }
        )
    }

    swapTargetExercise?.let { source ->
        val subs = remember(source.id) { getSubstitutions(source) }
        AlertDialog(
            onDismissRequest = { swapTargetExercise = null },
            containerColor = GraphiteSurface,
            title = { Text("Swap ${source.name}", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (subs.isEmpty()) {
                        Text("No matching equipment-available substitutes found.", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    } else {
                        subs.forEach { rec ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(GraphiteElevated)
                                    .clickable {
                                        onSwapExercise(source.id, rec.candidate.id)
                                        swapTargetExercise = null
                                    }
                                    .padding(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(rec.candidate.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary, modifier = Modifier.weight(1f))
                                    StatusPill("${rec.matchScore}%", VoltMint, EmeraldContainer)
                                }
                                Text(rec.reason, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { swapTargetExercise = null }) { Text("Close") }
            }
        )
    }

    if (showFinishDialog) {
        var fatigue by remember { mutableIntStateOf(3) }
        var contextTag by remember { mutableStateOf(TrainingContextTag.NORMAL) }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showFinishDialog = false },
            containerColor = GraphiteSurface,
            title = { Text("Finish & Analyze Session", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Perceived systemic fatigue (1–5)", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { lvl ->
                            val selected = fatigue == lvl
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) EmeraldPrimary else GraphiteElevated)
                                    .clickable { fatigue = lvl },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("$lvl", style = monoMetricStyle(15f), color = if (selected) OnEmeraldDark else InkPrimary)
                            }
                        }
                    }
                    Text("Session context", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TrainingContextTag.entries.forEach { tag ->
                            val selected = contextTag == tag
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(if (selected) EmeraldContainer else GraphiteElevated)
                                    .border(1.dp, if (selected) EmeraldPrimary else HairlineBorder, RoundedCornerShape(100.dp))
                                    .clickable { contextTag = tag }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    tag.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) VoltMint else InkSecondary
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Session notes (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Deterministic progression, volume, recovery, and plateau engines will run automatically and queue recommendations for your approval.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinishDialog = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFinishDialog = false
                        val taggedNotes = when {
                            contextTag == TrainingContextTag.NORMAL -> notes.trim()
                            notes.isBlank() -> "[${contextTag.displayName}]"
                            else -> "[${contextTag.displayName}] ${notes.trim()}"
                        }
                        onFinishSession(fatigue, taggedNotes)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Complete & Analyze") }
            }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = GraphiteSurface,
            title = { Text("Discard active session?", color = InkPrimary) },
            text = { Text("Logged sets inside this unfinished workout will be removed.", color = InkSecondary) },
            dismissButton = { TextButton(onClick = { showDiscardDialog = false }) { Text("Keep Logging") } },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    onDiscardSession()
                }) { Text("Discard", color = StatusCoral) }
            }
        )
    }
}

@Composable
private fun SetLogRow(
    setLog: SetLogEntity,
    unit: WeightUnit,
    incrementKg: Double,
    isUnilateralMode: Boolean,
    showStrapControls: Boolean,
    copyLabel: String?,
    onCopyPrev: (() -> Unit)?,
    onUpdate: (SetLogEntity, Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val bg = if (setLog.isCompleted) EmeraldContainer.copy(alpha = 0.55f) else GraphiteElevated
    val border = if (setLog.isCompleted) EmeraldPrimary.copy(alpha = 0.55f) else HairlineBorder

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("S${setLog.setNumber}", style = monoMetricStyle(14f), color = if (setLog.isCompleted) VoltMint else InkSecondary)
                // Toggle SetType pill
                val nextType = when (setLog.type()) {
                    SetType.WORKING -> SetType.WARMUP
                    SetType.WARMUP -> SetType.DROP
                    SetType.DROP -> SetType.MYO_REP
                    SetType.MYO_REP -> SetType.WORKING
                }
                StatusPill(
                    text = setLog.type().displayName,
                    color = if (setLog.type() == SetType.WARMUP) InkSecondary else StatusCyan,
                    backgroundColor = if (setLog.type() == SetType.WARMUP) GraphiteSurface else StatusCyanDim,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { onUpdate(setLog.copy(setType = nextType.name), false) }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (copyLabel != null && onCopyPrev != null) {
                    IconButton(onClick = onCopyPrev, modifier = Modifier.testTag("copy_prev_set_${setLog.setNumber}")) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = copyLabel,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete set", tint = InkMuted, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        val newDone = !setLog.isCompleted
                        onUpdate(
                            setLog.copy(isCompleted = newDone, completedAtMillis = System.currentTimeMillis()),
                            newDone
                        )
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (setLog.isCompleted) EmeraldPrimary else GraphiteSurface)
                            .border(1.dp, if (setLog.isCompleted) EmeraldPrimary else HairlineBorder, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = if (setLog.isCompleted) "Mark incomplete" else "Complete set",
                            tint = if (setLog.isCompleted) OnEmeraldDark else InkMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        if (isUnilateralMode) {
            val lw = setLog.leftWeightKg ?: setLog.weightKg
            val rw = setLog.rightWeightKg ?: setLog.weightKg
            val lr = setLog.leftReps ?: setLog.reps
            val rr = setLog.rightReps ?: setLog.reps
            // Left Arm / Side
            Text("LEFT SIDE", style = MaterialTheme.typography.labelSmall, color = StatusCyan)
            Spacer(Modifier.height(3.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniAdjuster(
                    label = "L ${unit.symbol.uppercase(Locale.US)}",
                    value = fmtOne(unit.fromKg(lw)),
                    onMinus = {
                        val nextL = (lw - incrementKg).coerceAtLeast(0.0)
                        onUpdate(setLog.copy(leftWeightKg = nextL, rightWeightKg = rw, leftReps = lr, rightReps = rr, weightKg = maxOf(nextL, rw), reps = minOf(lr, rr)), false)
                    },
                    onPlus = {
                        val nextL = lw + incrementKg
                        onUpdate(setLog.copy(leftWeightKg = nextL, rightWeightKg = rw, leftReps = lr, rightReps = rr, weightKg = maxOf(nextL, rw), reps = minOf(lr, rr)), false)
                    },
                    onDirectInput = { text ->
                        text.toDoubleOrNull()?.let { entered ->
                            if (entered >= 0.0) {
                                val nextL = unit.toKg(entered)
                                onUpdate(setLog.copy(leftWeightKg = nextL, rightWeightKg = rw, leftReps = lr, rightReps = rr, weightKg = maxOf(nextL, rw), reps = minOf(lr, rr)), false)
                            }
                        }
                    },
                    modifier = Modifier.weight(1.15f)
                )
                MiniAdjuster(
                    label = "L REPS",
                    value = lr.toString(),
                    onMinus = {
                        val nextLr = (lr - 1).coerceAtLeast(1)
                        onUpdate(setLog.copy(leftWeightKg = lw, rightWeightKg = rw, leftReps = nextLr, rightReps = rr, reps = minOf(nextLr, rr)), false)
                    },
                    onPlus = {
                        val nextLr = (lr + 1).coerceAtMost(50)
                        onUpdate(setLog.copy(leftWeightKg = lw, rightWeightKg = rw, leftReps = nextLr, rightReps = rr, reps = minOf(nextLr, rr)), false)
                    },
                    onDirectInput = { text ->
                        text.toIntOrNull()?.let { entered ->
                            val nextLr = entered.coerceIn(1, 50)
                            onUpdate(setLog.copy(leftWeightKg = lw, rightWeightKg = rw, leftReps = nextLr, rightReps = rr, reps = minOf(nextLr, rr)), false)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(6.dp))
            // Right Arm / Side
            Text("RIGHT SIDE", style = MaterialTheme.typography.labelSmall, color = VoltMint)
            Spacer(Modifier.height(3.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniAdjuster(
                    label = "R ${unit.symbol.uppercase(Locale.US)}",
                    value = fmtOne(unit.fromKg(rw)),
                    onMinus = {
                        val nextR = (rw - incrementKg).coerceAtLeast(0.0)
                        onUpdate(setLog.copy(leftWeightKg = lw, rightWeightKg = nextR, leftReps = lr, rightReps = rr, weightKg = maxOf(lw, nextR), reps = minOf(lr, rr)), false)
                    },
                    onPlus = {
                        val nextR = rw + incrementKg
                        onUpdate(setLog.copy(leftWeightKg = lw, rightWeightKg = nextR, leftReps = lr, rightReps = rr, weightKg = maxOf(lw, nextR), reps = minOf(lr, rr)), false)
                    },
                    onDirectInput = { text ->
                        text.toDoubleOrNull()?.let { entered ->
                            if (entered >= 0.0) {
                                val nextR = unit.toKg(entered)
                                onUpdate(setLog.copy(leftWeightKg = lw, rightWeightKg = nextR, leftReps = lr, rightReps = rr, weightKg = maxOf(lw, nextR), reps = minOf(lr, rr)), false)
                            }
                        }
                    },
                    modifier = Modifier.weight(1.15f)
                )
                MiniAdjuster(
                    label = "R REPS",
                    value = rr.toString(),
                    onMinus = {
                        val nextRr = (rr - 1).coerceAtLeast(1)
                        onUpdate(setLog.copy(leftWeightKg = lw, rightWeightKg = rw, leftReps = lr, rightReps = nextRr, reps = minOf(lr, nextRr)), false)
                    },
                    onPlus = {
                        val nextRr = (rr + 1).coerceAtMost(50)
                        onUpdate(setLog.copy(leftWeightKg = lw, rightWeightKg = rw, leftReps = lr, rightReps = nextRr, reps = minOf(lr, nextRr)), false)
                    },
                    onDirectInput = { text ->
                        text.toIntOrNull()?.let { entered ->
                            val nextRr = entered.coerceIn(1, 50)
                            onUpdate(setLog.copy(leftWeightKg = lw, rightWeightKg = rw, leftReps = lr, rightReps = nextRr, reps = minOf(lr, nextRr)), false)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            if (setLog.hasUnilateralData() && setLog.hasSignificantAsymmetry()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "L/R imbalance detected (Δ ${setLog.asymmetryRepDelta()} reps / ${fmtOne(unit.fromKg(setLog.asymmetryWeightDeltaKg()))} ${unit.symbol}) — load hold active",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusAmber
                )
            }
        } else {
            // Bilateral Weight & Reps steppers (tap center value to type exact number)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniAdjuster(
                    label = unit.symbol.uppercase(Locale.US),
                    value = fmtOne(unit.fromKg(setLog.weightKg)),
                    onMinus = { onUpdate(setLog.copy(weightKg = (setLog.weightKg - incrementKg).coerceAtLeast(0.0)), false) },
                    onPlus = { onUpdate(setLog.copy(weightKg = setLog.weightKg + incrementKg), false) },
                    onDirectInput = { text ->
                        text.toDoubleOrNull()?.let { entered ->
                            if (entered >= 0.0) {
                                onUpdate(setLog.copy(weightKg = unit.toKg(entered)), false)
                            }
                        }
                    },
                    modifier = Modifier.weight(1.15f)
                )
                MiniAdjuster(
                    label = "REPS",
                    value = setLog.reps.toString(),
                    onMinus = { onUpdate(setLog.copy(reps = (setLog.reps - 1).coerceAtLeast(1)), false) },
                    onPlus = { onUpdate(setLog.copy(reps = (setLog.reps + 1).coerceAtMost(50)), false) },
                    onDirectInput = { text ->
                        text.toIntOrNull()?.let { entered ->
                            onUpdate(setLog.copy(reps = entered.coerceIn(1, 50)), false)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (showStrapControls) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(100.dp))
                        .background(if (setLog.usedStraps) StatusCyanDim else GraphiteSurface)
                        .border(1.dp, if (setLog.usedStraps) StatusCyan else HairlineBorder, RoundedCornerShape(100.dp))
                        .clickable { onUpdate(setLog.copy(usedStraps = !setLog.usedStraps), false) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (setLog.usedStraps) "Straps: ON" else "Straps: OFF",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (setLog.usedStraps) StatusCyan else InkMuted
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(100.dp))
                        .background(if (setLog.gripLimited) StatusAmberDim else GraphiteSurface)
                        .border(1.dp, if (setLog.gripLimited) StatusAmber else HairlineBorder, RoundedCornerShape(100.dp))
                        .clickable { onUpdate(setLog.copy(gripLimited = !setLog.gripLimited), false) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (setLog.gripLimited) "Grip Limited ✓" else "Grip Limit?",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (setLog.gripLimited) StatusAmber else InkMuted
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        // RIR & Execution Quality rows
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("RIR:", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            (0..4).forEach { rirVal ->
                val selected = setLog.rir == rirVal
                val bgColor = when {
                    selected && rirVal == 0 -> StatusCoral
                    selected -> EmeraldPrimary
                    else -> GraphiteSurface
                }
                val txtColor = when {
                    selected && rirVal == 0 -> InkPrimary
                    selected -> OnEmeraldDark
                    else -> InkSecondary
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bgColor)
                        .clickable { onUpdate(setLog.copy(rir = rirVal), false) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("$rirVal", style = monoMetricStyle(12f), color = txtColor)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text("QUAL:", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            (1..5).forEach { qVal ->
                val selected = setLog.executionQuality == qVal
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                selected && qVal <= 2 -> StatusAmberDim
                                selected -> StatusCyanDim
                                else -> GraphiteSurface
                            }
                        )
                        .border(
                            1.dp,
                            if (selected) (if (qVal <= 2) StatusAmber else StatusCyan) else HairlineBorder,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onUpdate(setLog.copy(executionQuality = qVal), false) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("$qVal", style = monoMetricStyle(12f), color = if (selected) InkPrimary else InkMuted)
                }
            }
        }
    }
}

@Composable
private fun MiniAdjuster(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onDirectInput: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showInputDialog by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(GraphiteSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onMinus) {
            Text("−", style = monoMetricStyle(18f), color = InkSecondary)
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .let { if (onDirectInput != null) it.clickable { showInputDialog = true } else it }
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Text(value, style = monoMetricStyle(15f), color = InkPrimary)
        }
        IconButton(onClick = onPlus) {
            Text("+", style = monoMetricStyle(18f), color = EmeraldPrimary)
        }
    }

    if (showInputDialog && onDirectInput != null) {
        var text by remember { mutableStateOf(value) }
        AlertDialog(
            onDismissRequest = { showInputDialog = false },
            containerColor = GraphiteSurface,
            title = { Text("Set $label", color = InkPrimary) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(label) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = { TextButton(onClick = { showInputDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onDirectInput(text.trim())
                        showInputDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Apply") }
            }
        )
    }
}

@Composable
private fun WorkoutLaunchpad(
    state: MainUiState,
    unit: WeightUnit,
    onStartDay: (TrainingDayEntity) -> Unit,
    onStartBlank: () -> Unit,
    onDeleteSession: (Long) -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("EEE, MMM d", Locale.US) }
    val completedSessions = remember(state.sessions) { state.sessions.filter { it.isCompleted }.take(12) }
    var inspectingSessionId by remember { mutableStateOf<Long?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Workout Logger", style = MaterialTheme.typography.headlineMedium, color = InkPrimary)
            Text(
                "Pick a scheduled session from ${state.activeMesocycle?.name ?: "your program"} or log freestyle.",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )
        }
        item {
            Button(
                onClick = onStartBlank,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("start_freestyle_button"),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Start Freestyle Session", fontWeight = FontWeight.Bold)
            }
        }
        item {
            Text("SCHEDULED DAYS", style = MaterialTheme.typography.labelSmall, color = InkMuted)
        }
        items(state.activeDays.filter { !it.isRestDay }, key = { it.id }) { day ->
            val planned = state.plannedByDayId[day.id].orEmpty()
            DashCard(onClick = { onStartDay(day) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(day.name, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                        Text(
                            "${planned.size} exercises · ${planned.sumOf { it.targetSets }} sets · ${day.focusTag}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Start ${day.name}", tint = VoltMint)
                    }
                }
            }
        }

        if (completedSessions.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text("RECENT COMPLETED SESSIONS", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            }
            items(completedSessions, key = { it.id }) { s ->
                val sets = state.allSetLogs.filter { it.sessionId == s.id && it.isCompleted }
                val tonnage = sets.sumOf { it.weightKg * it.reps }
                DashCard(
                    contentPadding = PaddingValues(14.dp),
                    onClick = { inspectingSessionId = s.id }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                            Column {
                                Text(s.title, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                Text(
                                    "${dateFmt.format(Date(s.startedAtMillis))} · ${sets.size} sets · tap details",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkMuted
                                )
                            }
                        }
                        Text(
                            "${fmtOne(unit.fromKg(tonnage))} ${unit.symbol}",
                            style = monoMetricStyle(13f),
                            color = VoltMint
                        )
                    }
                }
            }
        }
    }

    inspectingSessionId?.let { sessionId ->
        val session = state.sessions.find { it.id == sessionId }
        if (session != null) {
            val sets = state.allSetLogs.filter { it.sessionId == sessionId && it.isCompleted }
                .sortedWith(compareBy({ it.exerciseOrder }, { it.setNumber }))
            val grouped = sets.groupBy { it.exerciseId }
            AlertDialog(
                onDismissRequest = { inspectingSessionId = null },
                containerColor = GraphiteSurface,
                title = {
                    Column {
                        Text(session.title, color = InkPrimary)
                        Text(
                            "${dateFmt.format(Date(session.startedAtMillis))} · Fatigue ${session.perceivedFatigue}/5",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                },
                text = {
                    LazyColumn(
                        modifier = Modifier.height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(grouped.entries.toList(), key = { it.key }) { (exId, exSets) ->
                            val exName = state.exercisesById[exId]?.name ?: "Exercise #$exId"
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(GraphiteElevated)
                                    .padding(10.dp)
                            ) {
                                Text(exName, style = MaterialTheme.typography.titleSmall, color = VoltMint)
                                Spacer(Modifier.height(4.dp))
                                exSets.forEach { st ->
                                    val e1rm = com.example.domain.HypertrophyMath.estimateOneRepMaxKg(st.weightKg, st.reps)
                                    Text(
                                        "S${st.setNumber}: ${fmtOne(unit.fromKg(st.weightKg))} ${unit.symbol} × ${st.reps} @ ${st.rir} RIR · Q${st.executionQuality} (e1RM ${fmtOne(unit.fromKg(e1rm))})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkPrimary
                                    )
                                }
                            }
                        }
                        if (session.notes.isNotBlank()) {
                            item {
                                Text("Notes: ${session.notes}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            }
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        onDeleteSession(sessionId)
                        inspectingSessionId = null
                    }) { Text("Delete", color = StatusCoral) }
                },
                confirmButton = {
                    TextButton(onClick = { inspectingSessionId = null }) { Text("Close") }
                }
            )
        }
    }
}

@Composable
fun ExercisePickerDialog(
    exercises: List<ExerciseEntity>,
    availableEquipment: Set<String>,
    onDismiss: () -> Unit,
    onSelect: (ExerciseEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var equipmentOnly by remember { mutableStateOf(true) }
    val filtered = remember(query, equipmentOnly, exercises, availableEquipment) {
        exercises.filter { ex ->
            val matchesQuery = query.isBlank() ||
                ex.name.contains(query, ignoreCase = true) ||
                ex.primaryMuscleGroup().displayName.contains(query, ignoreCase = true)
            val matchesEq = !equipmentOnly || ex.requiredEquipment().isEmpty() || ex.requiredEquipment().all { it in availableEquipment }
            matchesQuery && matchesEq
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        title = { Text("Select Exercise", color = InkPrimary) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search name or muscle") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { equipmentOnly = !equipmentOnly }) {
                    Text(
                        if (equipmentOnly) "Showing owned equipment only (tap to show all)"
                        else "Showing all exercises (tap to filter owned gear)",
                        style = MaterialTheme.typography.bodySmall,
                        color = VoltMint
                    )
                }
                LazyColumn(
                    modifier = Modifier.height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { ex ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(GraphiteElevated)
                                .clickable { onSelect(ex) }
                                .padding(10.dp)
                        ) {
                            Text(ex.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text(
                                "${ex.primaryMuscleGroup().displayName} · ${ex.mechanics().displayName} · ${ex.defaultRepMin}–${ex.defaultRepMax} reps",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
