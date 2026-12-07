package com.coutts.medtracker.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.coutts.medtracker.data.backup.ImportMode
import com.coutts.medtracker.data.csv.MedicationCsvManager
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.domain.model.LocalAppRegion
import com.coutts.medtracker.ui.calendar.CalendarScreen
import com.coutts.medtracker.ui.components.MedTrackerContainedLoadingIndicator
import com.coutts.medtracker.ui.components.WhatsNewSheet
import com.coutts.medtracker.ui.components.rememberDebouncedLoadingVisibility
import com.coutts.medtracker.ui.navigation.AdaptiveMedTrackerScaffold
import com.coutts.medtracker.ui.navigation.MedTrackerDestination
import com.coutts.medtracker.ui.navigation.rememberMedTrackerAdaptiveSpec
import com.coutts.medtracker.ui.screens.AddEditMedicationScreen
import com.coutts.medtracker.ui.screens.MedicationsScreen
import com.coutts.medtracker.ui.screens.TodayDashboardScreen
import com.coutts.medtracker.ui.settings.SettingsScreen
import com.coutts.medtracker.ui.util.PermissionHelper

private sealed interface AppScreenRoute {
  val peerIndex: Int
  val isHierarchicalChild: Boolean

  data class TopLevelTab(val destination: MedTrackerDestination) : AppScreenRoute {
    override val peerIndex: Int
      get() = destination.ordinal
    override val isHierarchicalChild: Boolean
      get() = false
  }

  data object Settings : AppScreenRoute {
    override val peerIndex: Int
      get() = MedTrackerDestination.entries.size
    override val isHierarchicalChild: Boolean
      get() = false
  }

  data class AddEditMedication(
    val editingMedicationId: Long?,
    val prefilledName: String,
    val prefilledDosage: String,
  ) : AppScreenRoute {
    override val peerIndex: Int
      get() = MedTrackerDestination.entries.size + 1
    override val isHierarchicalChild: Boolean
      get() = true
  }
}

@Composable
fun MedTrackerApp(
  viewModel: MedTrackerViewModel,
  windowWidthSizeClass: WindowWidthSizeClass? = null,
  pendingRestockMedicationId: Long? = null,
  onPendingRestockHandled: () -> Unit = {},
  pendingPrnWarningMedicationId: Long? = null,
  onPendingPrnWarningHandled: () -> Unit = {},
  pendingOpenOcrScanner: Boolean = false,
  onPendingOpenOcrScannerHandled: () -> Unit = {},
  onSystemPickerActiveChange: (Boolean) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val appContentResolver = remember(context) { context.applicationContext.contentResolver }
  val latestOnSystemPickerActiveChange by rememberUpdatedState(onSystemPickerActiveChange)
  val adaptiveSpec = rememberMedTrackerAdaptiveSpec(windowWidthSizeClass = windowWidthSizeClass)
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val displayedCalendarMonth by viewModel.calendarYearMonth.collectAsStateWithLifecycle()
  val calendarMonthReports by viewModel.calendarMonthReports.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  // Preserves the active core tab (TODAY, CALENDAR, MEDICATIONS) while Settings or Editor is open
  var selectedDestination by rememberSaveable { mutableStateOf(MedTrackerDestination.TODAY) }
  var isSettingsOpen by rememberSaveable { mutableStateOf(false) }
  var isEditorOpen by rememberSaveable { mutableStateOf(false) }
  var editingMedicationId by rememberSaveable { mutableStateOf<Long?>(null) }
  var editorPrefilledName by rememberSaveable { mutableStateOf("") }
  var editorPrefilledDosage by rememberSaveable { mutableStateOf("") }
  var activeRestockMedId by rememberSaveable { mutableStateOf<Long?>(null) }
  var activePrnWarningMedId by rememberSaveable { mutableStateOf<Long?>(null) }
  var activeOpenOcrScanner by rememberSaveable { mutableStateOf(false) }

  val closeEditor = {
    isEditorOpen = false
    editingMedicationId = null
    editorPrefilledName = ""
    editorPrefilledDosage = ""
  }

  BackHandler(enabled = isEditorOpen) {
    closeEditor()
  }

  BackHandler(enabled = isSettingsOpen && !isEditorOpen) {
    isSettingsOpen = false
  }

  LaunchedEffect(pendingRestockMedicationId) {
    if (pendingRestockMedicationId != null && pendingRestockMedicationId > 0L) {
      closeEditor()
      isSettingsOpen = false
      selectedDestination = MedTrackerDestination.MEDICATIONS
      activeRestockMedId = pendingRestockMedicationId
      onPendingRestockHandled()
    }
  }

  LaunchedEffect(pendingPrnWarningMedicationId) {
    if (pendingPrnWarningMedicationId != null && pendingPrnWarningMedicationId > 0L) {
      closeEditor()
      isSettingsOpen = false
      selectedDestination = MedTrackerDestination.TODAY
      activePrnWarningMedId = pendingPrnWarningMedicationId
      onPendingPrnWarningHandled()
    }
  }

  LaunchedEffect(pendingOpenOcrScanner) {
    if (pendingOpenOcrScanner) {
      closeEditor()
      isSettingsOpen = false
      selectedDestination = MedTrackerDestination.MEDICATIONS
      activeOpenOcrScanner = true
      onPendingOpenOcrScannerHandled()
    }
  }

  var hasRequestedNotificationRuntimeOnce by rememberSaveable { mutableStateOf(false) }
  var runtimePromptLaunchElapsedMs by remember { mutableLongStateOf(0L) }
  var pendingImportMode by rememberSaveable { mutableStateOf(ImportMode.REPLACE_ALL) }
  var pendingReplaceImportUriString by rememberSaveable { mutableStateOf<String?>(null) }

  // Unconditionally registered at top level of MedTrackerApp Composable so SAF & permission
  // results are never dropped across route animations, loading states, or Activity recreation.
  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
      latestOnSystemPickerActiveChange(false)
      val elapsedMs = SystemClock.elapsedRealtime() - runtimePromptLaunchElapsedMs
      viewModel.refreshPermissionStatuses()
      if (
        !isGranted &&
          elapsedMs in 0L..250L &&
          !PermissionHelper.shouldShowPostNotificationsRationale(context)
      ) {
        PermissionHelper.openNotificationSettingsSafe(context)
      }
    }

  val importCsvLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
      latestOnSystemPickerActiveChange(false)
      if (uri != null) {
        viewModel.importMedicationsFromCsvUri(appContentResolver, uri)
      }
    }

  val restoreJsonLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
      latestOnSystemPickerActiveChange(false)
      if (uri != null) {
        if (pendingImportMode == ImportMode.REPLACE_ALL && uiState.allMedications.isNotEmpty()) {
          pendingReplaceImportUriString = uri.toString()
        } else {
          viewModel.importBackupFromUri(appContentResolver, uri, pendingImportMode)
        }
      }
    }

  val exportJsonLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
      latestOnSystemPickerActiveChange(false)
      if (uri != null) {
        viewModel.exportBackupToUri(appContentResolver, uri)
      }
    }

  val exportMedicationsCsvLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri: Uri? ->
      latestOnSystemPickerActiveChange(false)
      if (uri != null) {
        viewModel.exportMedicationsCsvToUri(appContentResolver, uri)
      }
    }

  val exportCsvTemplateLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri: Uri? ->
      latestOnSystemPickerActiveChange(false)
      if (uri != null) {
        viewModel.exportSampleCsvTemplateToUri(appContentResolver, uri)
      }
    }

  val launchSafContractSafe: (() -> Unit) -> Unit = { launchAction ->
    latestOnSystemPickerActiveChange(true)
    runCatching {
      launchAction()
    }.onFailure { error ->
      latestOnSystemPickerActiveChange(false)
      viewModel.showUserMessage(
        "Unable to open system file picker: ${error.localizedMessage ?: "No document provider available"}",
      )
    }
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.refreshPermissionStatuses()
  }

  LaunchedEffect(uiState.snackbarFeedback?.id) {
    val feedback = uiState.snackbarFeedback ?: return@LaunchedEffect
    if (feedback.message.isNotBlank()) {
      snackbarHostState.currentSnackbarData?.dismiss()
      val result =
        snackbarHostState.showSnackbar(
          message = feedback.message,
          actionLabel = if (feedback.undoTargets.isNotEmpty()) "Undo" else null,
          duration = SnackbarDuration.Short,
        )
      viewModel.clearStatusMessage()
      if (result == SnackbarResult.ActionPerformed && feedback.undoTargets.isNotEmpty()) {
        viewModel.undoDoseTargets(feedback.undoTargets)
      }
    }
  }

  val openNotificationPermissionFlow = {
    if (PermissionHelper.hasNotificationPermission(context)) {
      viewModel.refreshPermissionStatuses()
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val shouldShowRationale = PermissionHelper.shouldShowPostNotificationsRationale(context)
      if (hasRequestedNotificationRuntimeOnce && !shouldShowRationale) {
        PermissionHelper.openNotificationSettingsSafe(context)
      } else {
        hasRequestedNotificationRuntimeOnce = true
        runtimePromptLaunchElapsedMs = SystemClock.elapsedRealtime()
        runCatching {
          notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }.onFailure {
          PermissionHelper.openNotificationSettingsSafe(context)
        }
      }
    } else {
      PermissionHelper.openNotificationSettingsSafe(context)
    }
    Unit
  }

  val openExactAlarmSettingsFlow = {
    PermissionHelper.openExactAlarmSettingsSafe(context) {
      viewModel.refreshPermissionStatuses()
    }
  }

  val showAddMedicationFab =
    selectedDestination == MedTrackerDestination.TODAY ||
      selectedDestination == MedTrackerDestination.MEDICATIONS

  val activeRoute: AppScreenRoute =
    when {
      isEditorOpen ->
        AppScreenRoute.AddEditMedication(
          editingMedicationId = editingMedicationId,
          prefilledName = editorPrefilledName,
          prefilledDosage = editorPrefilledDosage,
        )
      isSettingsOpen -> AppScreenRoute.Settings
      else -> AppScreenRoute.TopLevelTab(selectedDestination)
    }

  // M3 Expressive < 200ms instant rule: suppress loading flash on fast local Room reads
  val showDebouncedInitialLoader = rememberDebouncedLoadingVisibility(uiState.isLoading)

  val defaultSpatialOffsetSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
  val defaultSpatialFloatSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
  val defaultEffectsFloatSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
  val fastEffectsFloatSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

  CompositionLocalProvider(LocalAppRegion provides uiState.themePreferences.appRegion) {
    AdaptiveMedTrackerScaffold(
      adaptiveSpec = adaptiveSpec,
      selectedDestination = selectedDestination,
      onSelectDestination = { destination ->
        closeEditor()
        isSettingsOpen = false
        selectedDestination = destination
      },
      showBottomAddFabOnCompact = showAddMedicationFab,
      onAddMedicationClick = {
        editingMedicationId = null
        editorPrefilledName = ""
        editorPrefilledDosage = ""
        isEditorOpen = true
      },
      snackbarHostState = snackbarHostState,
      hideNavigationChrome = isSettingsOpen || isEditorOpen,
      modifier = modifier,
    ) {
      if (uiState.isLoading) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          if (showDebouncedInitialLoader) {
            MedTrackerContainedLoadingIndicator(
              accessibilityLabel = "Loading medications",
            )
          }
        }
      } else {
        AnimatedContent(
          targetState = activeRoute,
          transitionSpec = {
            when {
              // Forward push into hierarchical AddEditMedicationScreen
              targetState.isHierarchicalChild && !initialState.isHierarchicalChild -> {
                (
                  scaleIn(
                    initialScale = 0.94f,
                    animationSpec = defaultSpatialFloatSpec,
                  ) +
                    slideInVertically(animationSpec = defaultSpatialOffsetSpec) { fullHeight ->
                      (fullHeight * 0.10f).toInt()
                    } +
                    fadeIn(animationSpec = fastEffectsFloatSpec)
                  )
                  .togetherWith(
                    scaleOut(
                      targetScale = 0.96f,
                      animationSpec = defaultSpatialFloatSpec,
                    ) + fadeOut(animationSpec = defaultEffectsFloatSpec),
                  )
              }
              // Predictive-back-safe pop exit from AddEditMedicationScreen
              initialState.isHierarchicalChild && !targetState.isHierarchicalChild -> {
                (
                  scaleIn(
                    initialScale = 0.96f,
                    animationSpec = defaultSpatialFloatSpec,
                  ) + fadeIn(animationSpec = defaultEffectsFloatSpec)
                  )
                  .togetherWith(
                    scaleOut(
                      targetScale = 0.94f,
                      animationSpec = defaultSpatialFloatSpec,
                    ) +
                      slideOutVertically(animationSpec = defaultSpatialOffsetSpec) { fullHeight ->
                        (fullHeight * 0.10f).toInt()
                      } +
                      fadeOut(animationSpec = fastEffectsFloatSpec),
                  )
              }
              // Peer-level top-level destinations (+/- 12% directional slide + zero-overshoot fade)
              targetState.peerIndex >= initialState.peerIndex -> {
                (
                  slideInHorizontally(animationSpec = defaultSpatialOffsetSpec) { fullWidth ->
                    (fullWidth * 0.12f).toInt()
                  } + fadeIn(animationSpec = defaultEffectsFloatSpec)
                  )
                  .togetherWith(
                    slideOutHorizontally(animationSpec = defaultSpatialOffsetSpec) { fullWidth ->
                      -(fullWidth * 0.12f).toInt()
                    } + fadeOut(animationSpec = defaultEffectsFloatSpec),
                  )
              }
              else -> {
                (
                  slideInHorizontally(animationSpec = defaultSpatialOffsetSpec) { fullWidth ->
                    -(fullWidth * 0.12f).toInt()
                  } + fadeIn(animationSpec = defaultEffectsFloatSpec)
                  )
                  .togetherWith(
                    slideOutHorizontally(animationSpec = defaultSpatialOffsetSpec) { fullWidth ->
                      (fullWidth * 0.12f).toInt()
                    } + fadeOut(animationSpec = defaultEffectsFloatSpec),
                  )
              }
            }
          },
          label = "ExpressivePageTransition",
        ) { route ->
          when (route) {
            is AppScreenRoute.AddEditMedication -> {
              val targetMedication =
                route.editingMedicationId?.let { id ->
                  uiState.allMedications.firstOrNull { it.id == id }
                }
              AddEditMedicationScreen(
                initialMedication = targetMedication,
                prefilledName = route.prefilledName,
                prefilledDosage = route.prefilledDosage,
                onDismiss = closeEditor,
                onSave = { savedMedication ->
                  viewModel.saveMedication(savedMedication)
                  closeEditor()
                },
                onSaveMultiple = { scannedMedications ->
                  viewModel.saveMultipleMedications(scannedMedications)
                  closeEditor()
                },
              )
            }
            AppScreenRoute.Settings -> {
              SettingsScreen(
                medicationsCount = uiState.allMedications.size,
                permissions = uiState.permissions,
                themePreferences = uiState.themePreferences,
                isDataTransferInProgress = uiState.isDataTransferInProgress,
                onThemeModeChange = viewModel::setThemeMode,
                onPureBlackOledChange = viewModel::setPureBlackOled,
                onUseDynamicColorChange = viewModel::setUseDynamicColor,
                onUseDyslexicFontChange = viewModel::setUseDyslexicFont,
                onLowStockAlertsChange = viewModel::setLowStockAlertsEnabled,
                onRequireBiometricUnlockChange = viewModel::setRequireBiometricUnlock,
                onHideMedicationNamesChange = viewModel::setHideMedicationNamesOnExternalSurfaces,
                onRepeatPrescriptionUrlChange = viewModel::setRepeatPrescriptionUrl,
                onAppRegionChange = viewModel::setAppRegion,
                onWidgetStyleChange = { config -> viewModel.saveWidgetStyle(context, config) },
                onImportCsvUriSelected = { uri ->
                  viewModel.importMedicationsFromCsvUri(appContentResolver, uri)
                },
                onExportMedicationsCsvUriSelected = { uri ->
                  viewModel.exportMedicationsCsvToUri(appContentResolver, uri)
                },
                onExportSampleCsvUriSelected = { uri ->
                  viewModel.exportSampleCsvTemplateToUri(appContentResolver, uri)
                },
                onExportUriSelected = { uri ->
                  viewModel.exportBackupToUri(appContentResolver, uri)
                },
                onImportUriSelected = { uri, mode ->
                  viewModel.importBackupFromUri(appContentResolver, uri, mode)
                },
                onLaunchImportCsv = {
                  launchSafContractSafe {
                    importCsvLauncher.launch(MedicationCsvManager.CSV_OPEN_DOCUMENT_MIME_TYPES)
                  }
                },
                onLaunchImportJson = { mode ->
                  pendingImportMode = mode
                  launchSafContractSafe {
                    restoreJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                  }
                },
                onLaunchExportJson = { suggestedFileName ->
                  launchSafContractSafe {
                    exportJsonLauncher.launch(suggestedFileName)
                  }
                },
                onLaunchExportMedicationsCsv = { suggestedFileName ->
                  launchSafContractSafe {
                    exportMedicationsCsvLauncher.launch(suggestedFileName)
                  }
                },
                onLaunchExportSampleCsv = { suggestedFileName ->
                  launchSafContractSafe {
                    exportCsvTemplateLauncher.launch(suggestedFileName)
                  }
                },
                onTriggerTestAlarm = viewModel::triggerTestAlarmInThreeSeconds,
                onRequestNotificationPermission = openNotificationPermissionFlow,
                onOpenExactAlarmSettings = openExactAlarmSettingsFlow,
                onRefreshPermissions = viewModel::refreshPermissionStatuses,
                onNavigateBack = { isSettingsOpen = false },
              )
            }
            is AppScreenRoute.TopLevelTab -> {
              val openSettings = { isSettingsOpen = true }
              when (route.destination) {
                MedTrackerDestination.TODAY -> {
                  TodayDashboardScreen(
                    dashboard = uiState.dashboard,
                    permissions = uiState.permissions,
                    onTakeDose = { item -> viewModel.takeDose(item) },
                    onTakeDoseWithChoice = viewModel::takeDose,
                    onSnoozeDose = { item -> viewModel.snoozeDose(item) },
                    onSnoozeDoseWithMinutes = viewModel::snoozeDose,
                    onUndoTakeDose = viewModel::undoTakeDose,
                    onSkipDose = viewModel::skipDose,
                    onTakeAllInTimeSlot = { time, doses -> viewModel.takeAllInTimeSlot(time, doses) },
                    onTakeAllInTimeSlotWithChoice = viewModel::takeAllInTimeSlot,
                    onSnoozeTimeSlot = { dateStr, timeStr ->
                      viewModel.snoozeTimeSlot(dateStr, timeStr, snoozeMinutes = 30)
                    },
                    onLogPrnDose = viewModel::logAsNeededDose,
                    onRefillMedication = viewModel::refillMedication,
                    onAddMedicationClick = {
                      editingMedicationId = null
                      editorPrefilledName = ""
                      editorPrefilledDosage = ""
                      isEditorOpen = true
                    },
                    onOpenMedicationsTab = {
                      selectedDestination = MedTrackerDestination.MEDICATIONS
                    },
                    onRequestNotificationPermission = openNotificationPermissionFlow,
                    onOpenExactAlarmSettings = openExactAlarmSettingsFlow,
                    onOpenSettingsClick = openSettings,
                    onRefreshPermissions = viewModel::refreshPermissionStatuses,
                    initialPrnWarningMedicationId = activePrnWarningMedId,
                    onInitialPrnWarningConsumed = { activePrnWarningMedId = null },
                  )
                }
                MedTrackerDestination.CALENDAR -> {
                  CalendarScreen(
                    displayedMonth = displayedCalendarMonth,
                    monthReports = calendarMonthReports,
                    onPreviousMonth = viewModel::previousCalendarMonth,
                    onNextMonth = viewModel::nextCalendarMonth,
                    onMarkMissedDoseTaken = viewModel::markCalendarMissedDoseTaken,
                    onOpenSettingsClick = openSettings,
                  )
                }
                MedTrackerDestination.MEDICATIONS -> {
                  MedicationsScreen(
                    medications = uiState.allMedications,
                    recentTakenLogs = uiState.dashboard.recentTakenLogs,
                    repeatPrescriptionUrl = uiState.themePreferences.repeatPrescriptionUrl,
                    initialRestockMedicationId = activeRestockMedId,
                    onInitialRestockConsumed = { activeRestockMedId = null },
                    initialOpenOcrScanner = activeOpenOcrScanner,
                    onInitialOpenOcrScannerConsumed = { activeOpenOcrScanner = false },
                    onAddMedicationClick = {
                      editingMedicationId = null
                      editorPrefilledName = ""
                      editorPrefilledDosage = ""
                      isEditorOpen = true
                    },
                    onEditMedication = { med: MedicationEntity ->
                      editingMedicationId = med.id
                      editorPrefilledName = ""
                      editorPrefilledDosage = ""
                      isEditorOpen = true
                    },
                    onDeleteMedication = viewModel::deleteMedication,
                    onRefillMedication = viewModel::refillMedication,
                    onAddScannedMedications = viewModel::saveMultipleMedications,
                    onOpenAddWithScannedLine = { scannedName, scannedDosage ->
                      editingMedicationId = null
                      editorPrefilledName = scannedName
                      editorPrefilledDosage = scannedDosage
                      isEditorOpen = true
                    },
                    onOpenSettingsClick = openSettings,
                  )
                }
              }
            }
          }
        }
      }
    }

    if (!isEditorOpen && uiState.shouldShowReleaseSheet) {
      WhatsNewSheet(
        isFirstInstall = uiState.isFirstInstall,
        onDismissAndMarkSeen = {
          viewModel.markReleaseSheetSeen()
        },
        onSetRepeatPrescriptionUrlClick = {
          viewModel.markReleaseSheetSeen()
          isSettingsOpen = true
        },
      )
    }

    val pendingReplaceImportUri =
      pendingReplaceImportUriString?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
    pendingReplaceImportUri?.let { targetUri ->
      AlertDialog(
        onDismissRequest = { pendingReplaceImportUriString = null },
        title = { Text("Replace Existing Data?") },
        text = {
          Text(
            "Restoring in Replace mode will remove your current ${uiState.allMedications.size} ${AppFlavorConfig.itemPlural} and restore the contents of the selected JSON backup file.",
          )
        },
        confirmButton = {
          Button(
            onClick = {
              viewModel.importBackupFromUri(appContentResolver, targetUri, ImportMode.REPLACE_ALL)
              pendingReplaceImportUriString = null
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Replace & Restore")
          }
        },
        dismissButton = {
          TextButton(
            onClick = { pendingReplaceImportUriString = null },
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Cancel")
          }
        },
      )
    }
  }
}
