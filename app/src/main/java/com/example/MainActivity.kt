package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.LibraryAndSettingsScreen
import com.example.ui.screens.ProgramScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.WorkoutLoggerScreen
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.HypertrophyCoachTheme
import com.example.ui.theme.InkMuted
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.VoltMint
import com.example.ui.viewmodel.HypertrophyViewModel

private enum class AppTab(
    val route: String,
    val label: String,
    val iconSelected: ImageVector,
    val iconUnselected: ImageVector
) {
    TODAY("today", "Today", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    LOG("log", "Log", Icons.Rounded.FitnessCenter, Icons.Outlined.FitnessCenter),
    PROGRAM("program", "Program", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    ANALYTICS("analytics", "Analytics", Icons.Rounded.Analytics, Icons.Outlined.Analytics),
    LIBRARY("library", "Library", Icons.Rounded.Tune, Icons.Outlined.Tune)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HypertrophyCoachTheme {
                HypertrophyCoachApp()
            }
        }
    }
}

@Composable
private fun HypertrophyCoachApp(vm: HypertrophyViewModel = viewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val restTimer by vm.restTimer.collectAsStateWithLifecycle()
    val statusMessage by vm.statusMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(AppTab.TODAY) }
    var libraryInitialTab by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearStatusMessage()
        }
    }

    if (currentTab != AppTab.TODAY) {
        BackHandler { currentTab = AppTab.TODAY }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = GraphiteSurface) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val showPendingBadge = tab == AppTab.TODAY && state.pendingDecisions.isNotEmpty()
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (showPendingBadge) {
                                                Badge(containerColor = EmeraldPrimary) {
                                                    Text("${state.pendingDecisions.size}")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.iconSelected else tab.iconUnselected,
                                            contentDescription = tab.label
                                        )
                                    }
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = VoltMint,
                                    selectedTextColor = VoltMint,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = InkMuted,
                                    unselectedTextColor = InkMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = GraphiteSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.iconSelected else tab.iconUnselected,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = VoltMint,
                                    selectedTextColor = VoltMint,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = InkMuted,
                                    unselectedTextColor = InkMuted
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        AppTab.TODAY -> TodayScreen(
                            state = state,
                            onStartWorkout = {
                                val today = state.todayDay
                                if (state.activeSession == null && today != null && !today.isRestDay) {
                                    vm.startWorkoutFromDay(today) { currentTab = AppTab.LOG }
                                } else {
                                    currentTab = AppTab.LOG
                                }
                            },
                            onOpenAnalytics = { currentTab = AppTab.ANALYTICS },
                            onOpenProgram = { currentTab = AppTab.PROGRAM },
                            onApproveDecision = vm::approveDecision,
                            onDismissDecision = vm::dismissDecision,
                            onRollbackSnapshot = vm::rollbackSnapshot,
                            onRunAnalysis = vm::runAnalysisNow,
                            onLoadSampleData = vm::loadSixWeekSampleHistory,
                            onOpenBackupSettings = {
                                libraryInitialTab = 2
                                currentTab = AppTab.LIBRARY
                            }
                        )
                        AppTab.LOG -> WorkoutLoggerScreen(
                            state = state,
                            restTimer = restTimer,
                            onStartDay = { vm.startWorkoutFromDay(it) },
                            onStartBlank = { vm.startBlankWorkout() },
                            onAddExercise = vm::addExerciseToActiveSession,
                            onAddSet = vm::addSetToActiveExercise,
                            onUpdateSet = vm::updateSetLog,
                            onDeleteSet = vm::deleteSetLog,
                            onRemoveExercise = vm::removeExerciseFromActiveSession,
                            onSwapExercise = vm::swapExerciseInActiveSession,
                            onDeleteCompletedSession = vm::deleteCompletedSession,
                            onDiscardSession = vm::discardActiveSession,
                            onFinishSession = { fatigue, notes ->
                                vm.finishActiveSession(fatigue, notes) {
                                    currentTab = AppTab.TODAY
                                }
                            },
                            onStartTimer = vm::startRestTimer,
                            onAdjustTimer = vm::adjustRestTimer,
                            onStopTimer = vm::stopRestTimer,
                            getSubstitutions = vm::getSubstitutionsFor
                        )
                        AppTab.PROGRAM -> ProgramScreen(
                            state = state,
                            onSetActiveMeso = vm::setActiveMesocycle,
                            onCreateMeso = vm::createMesocycle,
                            onUpdateMesoMeta = vm::updateMesocycleMeta,
                            onUpdateDay = vm::updateTrainingDay,
                            onAddPlanned = vm::addPlannedExercise,
                            onUpdatePlanned = vm::updatePlannedExercise,
                            onDeletePlanned = vm::deletePlannedExercise,
                            onMovePlanned = vm::movePlannedExercise,
                            onSwapPlanned = vm::swapPlannedExercise,
                            onUpdateSpecialization = vm::updateMuscleSpecialization,
                            onStartDay = { day ->
                                vm.startWorkoutFromDay(day) { currentTab = AppTab.LOG }
                            },
                            getSubstitutions = vm::getSubstitutionsFor,
                            onOptimizeDay = vm::optimizeTrainingDay,
                            onApplyOptimizedDay = vm::applyOptimizedDay,
                            simulateCounterfactual = vm::simulateCounterfactual,
                            onApplyCounterfactualScenario = vm::applyCounterfactualScenario
                        )
                        AppTab.ANALYTICS -> AnalyticsScreen(
                            state = state,
                            onSaveMeasurement = vm::saveMeasurement,
                            onDeleteMeasurement = vm::deleteMeasurement,
                            onSaveProgressPhoto = vm::saveProgressPhotoFromUri,
                            onUpdateProgressPhoto = vm::updateProgressPhoto,
                            onDeleteProgressPhoto = vm::deleteProgressPhoto,
                            onSetProjectionHorizonWeeks = vm::setProjectionHorizonWeeks
                        )
                        AppTab.LIBRARY -> LibraryAndSettingsScreen(
                            state = state,
                            onSaveCustomExercise = vm::saveCustomExercise,
                            onUpdateExerciseCalibration = vm::updateExerciseCalibration,
                            onDeleteCustomExercise = vm::deleteCustomExercise,
                            onToggleEquipment = vm::toggleEquipment,
                            onSetUnit = vm::setWeightUnit,
                            onSetRestSeconds = vm::setDefaultRestSeconds,
                            onSetHaptics = vm::setHapticsEnabled,
                            onSetAutoRest = vm::setAutoStartRestTimer,
                            onSetIndirectScale = vm::setIndirectVolumeWeight,
                            onSetTargetSwr = vm::setTargetShoulderToWaist,
                            onLoadSample = vm::loadSixWeekSampleHistory,
                            onResetAll = vm::resetAllData,
                            generateBackupJson = vm::generateFullBackupJson,
                            generateEncryptedBackupJson = vm::generateEncryptedBackupJson,
                            inspectBackupJson = vm::inspectBackupJson,
                            applyValidatedBackup = vm::applyValidatedBackup,
                            generateWorkoutsCsv = vm::generateWorkoutsCsv,
                            generateMeasurementsCsv = vm::generateMeasurementsCsv,
                            generateTrainingReportText = vm::generateTrainingReportText,
                            onNotifyExport = vm::notifyExportSuccess,
                            onSetAutonomousMode = vm::setAutonomousModeEnabled,
                            onSetProtectOriginalProgram = vm::setProtectOriginalProgram,
                            initialTabIndex = libraryInitialTab
                        )
                    }
                }
            }
        }
    }
}
