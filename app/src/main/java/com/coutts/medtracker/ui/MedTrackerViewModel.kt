package com.coutts.medtracker.ui

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.coutts.medtracker.AppContainer
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.alarm.NotificationHelper
import com.coutts.medtracker.alarm.ReminderSchedulerContract
import com.coutts.medtracker.data.MedicationRepository
import com.coutts.medtracker.data.TodayDashboardData
import com.coutts.medtracker.data.UndoDoseTarget
import com.coutts.medtracker.data.backup.ImportMode
import com.coutts.medtracker.data.backup.MedTrackerBackupSerializer
import com.coutts.medtracker.data.csv.MedicationCsvManager
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.model.ScheduledDoseItem
import com.coutts.medtracker.data.model.TodayDoseItem
import com.coutts.medtracker.domain.CalendarMissedDoseItem
import com.coutts.medtracker.domain.DayAdherenceReport
import com.coutts.medtracker.domain.DoseIntakeTimeChoice
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.domain.model.AppRegion
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.ui.components.ReleaseChangelog
import com.coutts.medtracker.ui.settings.AppThemeMode
import com.coutts.medtracker.ui.settings.ThemePreferences
import com.coutts.medtracker.ui.settings.ThemePreferencesStore
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import com.coutts.medtracker.widget.WidgetRefresherContract
import com.coutts.medtracker.widget.WidgetStyleConfig
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PermissionStatus(
  val hasNotificationPermission: Boolean = true,
  val canScheduleExactAlarms: Boolean = true,
  val canPromoteLiveUpdates: Boolean = false,
)

data class SnackbarFeedback(
  val id: Long,
  val message: String,
  val undoTargets: List<UndoDoseTarget> = emptyList(),
)

data class MedTrackerUiState(
  val isLoading: Boolean = true,
  val isDataTransferInProgress: Boolean = false,
  val dashboard: TodayDashboardData =
    TodayDashboardData(
      date = LocalDate.now(),
      scheduledDoses = emptyList(),
      asNeededMedications = emptyList(),
      asNeededTakenCountToday = emptyMap(),
      lowStockMedications = emptyList(),
      totalMedicationsCount = 0,
    ),
  val allMedications: List<MedicationEntity> = emptyList(),
  val permissions: PermissionStatus = PermissionStatus(),
  val themePreferences: ThemePreferences = ThemePreferences(),
  val snackbarFeedback: SnackbarFeedback? = null,
) {
  val statusMessage: String?
    get() = snackbarFeedback?.message

  val shouldShowReleaseSheet: Boolean
    get() =
      !isLoading &&
        ReleaseChangelog.shouldShowReleaseSheet(
          loadedFromDisk = themePreferences.loadedFromDisk,
          lastSeenVersionCode = themePreferences.lastSeenVersionCode,
          currentVersionCode = BuildConfig.VERSION_CODE,
        )

  val isFirstInstall: Boolean
    get() = themePreferences.lastSeenVersionCode == 0
}

@OptIn(ExperimentalCoroutinesApi::class)
class MedTrackerViewModel(
  private val repository: MedicationRepository,
  private val alarmScheduler: ReminderSchedulerContract,
  private val notificationHelper: NotificationHelper,
  private val liveDoseNotificationManager: LiveDoseNotificationManager,
  private val themePreferencesStore: ThemePreferencesStore,
  private val widgetRefresher: WidgetRefresherContract = WidgetRefresherContract {},
  private val dateTimeFormatterProvider: () -> SystemDateTimeFormatter = {
    SystemDateTimeFormatter()
  },
) : ViewModel() {

  private val feedbackCounter = AtomicLong(1L)

  private val permissionState =
    MutableStateFlow(
      PermissionStatus(
        hasNotificationPermission = notificationHelper.hasNotificationPermission(),
        canScheduleExactAlarms = alarmScheduler.canScheduleExactAlarms(),
        canPromoteLiveUpdates = liveDoseNotificationManager.canPostPromotedNotifications(),
      ),
    )

  private val snackbarFeedbackFlow = MutableStateFlow<SnackbarFeedback?>(null)
  private val dataTransferCountFlow = MutableStateFlow(0)

  private val _calendarYearMonth = MutableStateFlow(YearMonth.now())
  val calendarYearMonth: StateFlow<YearMonth> = _calendarYearMonth.asStateFlow()

  val calendarMonthReports: StateFlow<Map<LocalDate, DayAdherenceReport>> =
    _calendarYearMonth
      .flatMapLatest { yearMonth -> repository.observeCalendarMonth(yearMonth) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyMap(),
      )

  private val baseUiStateFlow =
    combine(
      repository.observeTodayDashboard(),
      repository.observeAllMedications(),
      permissionState,
      themePreferencesStore.themePreferencesFlow,
      snackbarFeedbackFlow,
    ) { dashboard, allMedications, permissions, themePreferences, feedback ->
      MedTrackerUiState(
        isLoading = false,
        dashboard = dashboard,
        allMedications = allMedications,
        permissions = permissions,
        themePreferences = themePreferences,
        snackbarFeedback = feedback,
      )
    }

  val uiState: StateFlow<MedTrackerUiState> =
    combine(
      baseUiStateFlow,
      dataTransferCountFlow,
    ) { baseState, activeTransfers ->
      baseState.copy(isDataTransferInProgress = activeTransfers > 0)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = MedTrackerUiState(),
    )

  private fun postFeedback(
    message: String,
    undoTargets: List<UndoDoseTarget> = emptyList(),
  ) {
    snackbarFeedbackFlow.value =
      SnackbarFeedback(
        id = feedbackCounter.getAndIncrement(),
        message = message,
        undoTargets = undoTargets,
      )
  }

  fun setThemeMode(mode: AppThemeMode) {
    viewModelScope.launch {
      themePreferencesStore.setThemeMode(mode)
      runCatching { widgetRefresher.refreshWidgets() }
    }
  }

  fun setPureBlackOled(enabled: Boolean) {
    viewModelScope.launch {
      themePreferencesStore.setPureBlackOled(enabled)
      runCatching { widgetRefresher.refreshWidgets() }
    }
  }

  fun setUseDynamicColor(enabled: Boolean) {
    viewModelScope.launch {
      themePreferencesStore.setUseDynamicColor(enabled)
      runCatching { widgetRefresher.refreshWidgets() }
    }
  }

  fun setUseDyslexicFont(enabled: Boolean) {
    viewModelScope.launch {
      themePreferencesStore.setUseDyslexicFont(enabled)
    }
  }

  fun setRequireBiometricUnlock(enabled: Boolean) {
    viewModelScope.launch {
      themePreferencesStore.setRequireBiometricUnlock(enabled)
      postFeedback(
        message =
          if (enabled) {
            "Biometric privacy lock enabled."
          } else {
            "Biometric privacy lock turned off."
          },
      )
    }
  }

  fun setHideMedicationNamesOnExternalSurfaces(enabled: Boolean) {
    viewModelScope.launch {
      themePreferencesStore.setHideMedicationNamesOnExternalSurfaces(enabled)
      runCatching { widgetRefresher.refreshWidgets() }
      runCatching { repository.syncDynamicShortcuts() }
      runCatching { repository.syncActiveLiveUpdates() }
      postFeedback(
        message =
          if (enabled) {
            "Medication names masked on widgets & lock screen."
          } else {
            "Medication names shown on widgets & lock screen."
          },
      )
    }
  }

  fun setRepeatPrescriptionUrl(rawUrl: String) {
    viewModelScope.launch {
      val normalized =
        com.coutts.medtracker.ui.util.ExternalLinkOpener.normalizeRepeatPrescriptionUrl(rawUrl)
      themePreferencesStore.setRepeatPrescriptionUrl(normalized)
      postFeedback(
        message =
          if (normalized.isEmpty()) {
            "Cleared repeat prescription website."
          } else {
            "Saved repeat prescription website."
          },
      )
    }
  }

  fun setLowStockAlertsEnabled(enabled: Boolean) {
    viewModelScope.launch {
      themePreferencesStore.setLowStockAlertsEnabled(enabled)
    }
  }

  fun setAppRegion(region: AppRegion) {
    viewModelScope.launch {
      themePreferencesStore.setAppRegion(region)
      postFeedback(message = "Region set to ${region.label}.")
    }
  }

  fun markReleaseSheetSeen(versionCode: Int = BuildConfig.VERSION_CODE) {
    viewModelScope.launch {
      themePreferencesStore.setLastSeenVersionCode(versionCode)
    }
  }

  fun saveWidgetStyle(
    context: android.content.Context,
    config: WidgetStyleConfig,
  ) {
    viewModelScope.launch {
      themePreferencesStore.updateWidgetStyle(config)
      runCatching {
        com.coutts.medtracker.widget.applyWidgetStyleToAllInstances(
          context = context.applicationContext,
          preset = config.shapePreset,
          bgStyle = config.backgroundStyle,
        )
      }
      postFeedback(message = "Updated home screen widget to ${config.shapePreset.label}.")
    }
  }

  fun previousCalendarMonth() {
    _calendarYearMonth.update { it.minusMonths(1) }
  }

  fun nextCalendarMonth() {
    _calendarYearMonth.update { it.plusMonths(1) }
  }

  fun refreshPermissionStatuses() {
    val previous = permissionState.value
    val updated =
      PermissionStatus(
        hasNotificationPermission = notificationHelper.hasNotificationPermission(),
        canScheduleExactAlarms = alarmScheduler.canScheduleExactAlarms(),
        canPromoteLiveUpdates = liveDoseNotificationManager.canPostPromotedNotifications(),
      )
    permissionState.value = updated

    val newlyGrantedExactAlarms =
      !previous.canScheduleExactAlarms && updated.canScheduleExactAlarms
    val newlyGrantedNotifications =
      !previous.hasNotificationPermission && updated.hasNotificationPermission

    if (newlyGrantedExactAlarms || newlyGrantedNotifications) {
      viewModelScope.launch {
        repository.rescheduleAllActiveAlarms()
        repository.syncActiveLiveUpdates()
        runCatching { widgetRefresher.refreshWidgets() }
      }
    }
  }

  fun clearStatusMessage() {
    snackbarFeedbackFlow.value = null
  }

  fun takeDose(
    item: TodayDoseItem,
    intakeChoice: DoseIntakeTimeChoice = DoseIntakeTimeChoice.TAKEN_NOW,
  ) {
    viewModelScope.launch {
      liveDoseNotificationManager.dismissLiveDose()
      repository.markDoseTaken(
        medicationId = item.medication.id,
        scheduledDate = item.scheduledDate,
        scheduledTime = item.scheduledTime,
        intakeChoice = intakeChoice,
      )
      notificationHelper.cancelDoseNotification(
        medicationId = item.medication.id,
        scheduledDate = item.scheduledDate,
        scheduledTime = item.scheduledTime,
      )
      if (
        repository
          .getPendingMedicationsForTimeSlot(item.scheduledDate, item.scheduledTime)
          .isEmpty()
      ) {
        notificationHelper.cancelSlotNotification(item.scheduledDate, item.scheduledTime)
      }
      postFeedback(
        message = "Marked ${item.medication.name} taken",
        undoTargets =
          listOf(
            UndoDoseTarget(
              medicationId = item.medication.id,
              scheduledDate = item.scheduledDate,
              scheduledTime = item.scheduledTime,
            ),
          ),
      )
    }
  }

  fun takeAllInTimeSlot(
    scheduledTime: String,
    doses: List<ScheduledDoseItem>,
    intakeChoice: DoseIntakeTimeChoice = DoseIntakeTimeChoice.TAKEN_NOW,
  ) {
    viewModelScope.launch {
      val pendingDoses = doses.filter { !it.isCompletedOrSkipped }
      if (pendingDoses.isEmpty()) return@launch

      liveDoseNotificationManager.dismissLiveDose()
      val loggedCount =
        repository.markTimeSlotDosesTaken(
          doses = pendingDoses,
          intakeChoice = intakeChoice,
        )
      pendingDoses
        .map { it.scheduledDate to it.scheduledTime }
        .distinct()
        .forEach { (dateStr, timeStr) ->
          notificationHelper.cancelSlotNotification(dateStr, timeStr)
        }
      pendingDoses.forEach { item ->
        notificationHelper.cancelDoseNotification(
          medicationId = item.medication.id,
          scheduledDate = item.scheduledDate,
          scheduledTime = item.scheduledTime,
        )
      }
      if (loggedCount > 0) {
        val displayTime = dateTimeFormatterProvider().formatTime(scheduledTime)
        val noun =
          if (loggedCount == 1) AppFlavorConfig.itemSingular else AppFlavorConfig.itemPlural
        postFeedback(
          message = "Marked $loggedCount $displayTime $noun taken",
          undoTargets =
            pendingDoses.map {
              UndoDoseTarget(
                medicationId = it.medication.id,
                scheduledDate = it.scheduledDate,
                scheduledTime = it.scheduledTime,
              )
            },
        )
      }
    }
  }

  fun markCalendarMissedDoseTaken(
    missedItem: CalendarMissedDoseItem,
    intakeChoice: DoseIntakeTimeChoice,
  ) {
    viewModelScope.launch {
      liveDoseNotificationManager.dismissLiveDose()
      repository.markDoseTaken(
        medicationId = missedItem.medication.id,
        scheduledDate = missedItem.scheduledDate,
        scheduledTime = missedItem.scheduledTime,
        intakeChoice = intakeChoice,
      )
      notificationHelper.cancelDoseNotification(
        medicationId = missedItem.medication.id,
        scheduledDate = missedItem.scheduledDate,
        scheduledTime = missedItem.scheduledTime,
      )
      val timingLabel =
        if (intakeChoice == DoseIntakeTimeChoice.TAKEN_ON_TIME) {
          "on time (${dateTimeFormatterProvider().formatTime(missedItem.scheduledTime)})"
        } else {
          "now"
        }
      postFeedback(
        message = "Logged ${missedItem.medication.name} as taken $timingLabel",
        undoTargets =
          listOf(
            UndoDoseTarget(
              medicationId = missedItem.medication.id,
              scheduledDate = missedItem.scheduledDate,
              scheduledTime = missedItem.scheduledTime,
            ),
          ),
      )
    }
  }

  fun undoDoseTargets(targets: List<UndoDoseTarget>) {
    viewModelScope.launch {
      repository.undoMultipleDosesTaken(targets)
      val restoredLabel =
        if (targets.size == 1) "Restored dose to pending." else "Restored ${targets.size} doses to pending."
      postFeedback(message = restoredLabel)
    }
  }

  fun skipDose(item: TodayDoseItem) {
    viewModelScope.launch {
      liveDoseNotificationManager.dismissLiveDose()
      repository.markDoseSkipped(
        medicationId = item.medication.id,
        scheduledDate = item.scheduledDate,
        scheduledTime = item.scheduledTime,
      )
      notificationHelper.cancelDoseNotification(
        medicationId = item.medication.id,
        scheduledDate = item.scheduledDate,
        scheduledTime = item.scheduledTime,
      )
      val displayTime = dateTimeFormatterProvider().formatTime(item.scheduledTime)
      postFeedback(
        message = "Skipped ${item.medication.name} ($displayTime)",
        undoTargets =
          listOf(
            UndoDoseTarget(
              medicationId = item.medication.id,
              scheduledDate = item.scheduledDate,
              scheduledTime = item.scheduledTime,
            ),
          ),
      )
    }
  }

  fun undoTakeDose(item: TodayDoseItem) {
    viewModelScope.launch {
      repository.undoDoseTaken(
        medicationId = item.medication.id,
        scheduledDate = item.scheduledDate,
        scheduledTime = item.scheduledTime,
      )
      postFeedback(message = "Restored ${item.medication.name} dose to pending.")
    }
  }

  fun snoozeDose(item: TodayDoseItem, snoozeMinutes: Int = 15) {
    viewModelScope.launch {
      repository.snoozeDose(
        medicationId = item.medication.id,
        scheduledDate = item.scheduledDate,
        scheduledTime = item.scheduledTime,
        snoozeMinutes = snoozeMinutes,
      )
      notificationHelper.cancelDoseNotification(
        medicationId = item.medication.id,
        scheduledDate = item.scheduledDate,
        scheduledTime = item.scheduledTime,
      )
      val durationLabel =
        when (snoozeMinutes) {
          60 -> "1 hour"
          120 -> "2 hours"
          else -> "$snoozeMinutes minutes"
        }
      postFeedback(message = "Snoozed ${item.medication.name} for $durationLabel.")
    }
  }

  fun snoozeTimeSlot(
    scheduledDate: String,
    scheduledTime: String,
    snoozeMinutes: Int = 30,
  ) {
    viewModelScope.launch {
      liveDoseNotificationManager.dismissLiveDose()
      val pendingMeds = repository.getPendingMedicationsForTimeSlot(scheduledDate, scheduledTime)
      val snoozedCount =
        repository.snoozeTimeSlot(
          scheduledDate = scheduledDate,
          scheduledTime = scheduledTime,
          snoozeMinutes = snoozeMinutes,
        )
      notificationHelper.cancelSlotNotification(scheduledDate, scheduledTime)
      pendingMeds.forEach { med ->
        notificationHelper.cancelDoseNotification(
          medicationId = med.id,
          scheduledDate = scheduledDate,
          scheduledTime = scheduledTime,
        )
      }
      if (snoozedCount > 0) {
        val displayTime = dateTimeFormatterProvider().formatTime(scheduledTime)
        postFeedback(message = "Delayed $displayTime slot by $snoozeMinutes minutes.")
      }
    }
  }

  fun logAsNeededDose(medication: MedicationEntity) {
    viewModelScope.launch {
      repository.logAsNeededDoseTaken(medication.id)
      postFeedback(
        message =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Logged serving of ${medication.name}."
          } else {
            "Logged as-needed dose of ${medication.name}."
          },
      )
    }
  }

  fun saveMedication(medication: MedicationEntity) {
    viewModelScope.launch {
      val isEdit = medication.id > 0L
      repository.saveMedication(medication)
      repository.syncDynamicShortcuts()
      postFeedback(
        message = if (isEdit) "Updated ${medication.name}." else "Added ${medication.name}.",
      )
    }
  }

  fun saveMultipleMedications(medications: List<MedicationEntity>) {
    if (medications.isEmpty()) return
    viewModelScope.launch {
      medications.forEach { med ->
        repository.saveMedication(med)
      }
      repository.syncDynamicShortcuts()
      val noun =
        if (medications.size == 1) AppFlavorConfig.itemSingular else AppFlavorConfig.itemPlural
      postFeedback(message = "Added ${medications.size} scanned $noun.")
    }
  }

  fun deleteMedication(medication: MedicationEntity) {
    viewModelScope.launch {
      repository.deleteMedication(medication)
      postFeedback(message = "Deleted ${medication.name}.")
    }
  }

  fun refillMedication(medication: MedicationEntity, addedPills: Int) {
    viewModelScope.launch {
      repository.refillMedication(medication.id, addedPills)
      val unitNoun =
        when {
          AppFlavorConfig.isSupplementFlavor -> "servings"
          medication.isInhaler -> "puffs"
          else -> "pills"
        }
      postFeedback(message = "Added $addedPills $unitNoun to ${medication.name}.")
    }
  }

  private fun calmTransferErrorMessage(
    prefix: String,
    error: Throwable,
    fallback: String,
  ): String {
    val raw =
      error.localizedMessage
        ?.lineSequence()
        ?.firstOrNull { it.isNotBlank() }
        ?.replace(Regex("\\s+"), " ")
        ?.trim()
    val cleanReason =
      when {
        raw.isNullOrBlank() -> fallback
        raw.contains("Unexpected JSON token", ignoreCase = true) ||
          raw.contains("Expected JsonObject", ignoreCase = true) -> "Invalid JSON backup format."
        raw.length > 90 -> raw.take(87).trimEnd() + "…"
        else -> raw
      }
    return "$prefix: $cleanReason"
  }

  fun showUserMessage(message: String) {
    postFeedback(message = message)
  }

  fun importMedicationsFromCsvUri(contentResolver: ContentResolver, uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      dataTransferCountFlow.update { it + 1 }
      try {
        val rawCsv = MedicationCsvManager.readCsvFromUri(contentResolver, uri)
        val summary = repository.importMedicationsFromCsv(rawCsv)
        postFeedback(message = summary.formatMessage())
      } catch (ce: CancellationException) {
        throw ce
      } catch (error: Throwable) {
        postFeedback(
          message = calmTransferErrorMessage("CSV import failed", error, "Invalid CSV file"),
        )
      } finally {
        dataTransferCountFlow.update { (it - 1).coerceAtLeast(0) }
      }
    }
  }

  fun exportMedicationsCsvToUri(contentResolver: ContentResolver, uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      dataTransferCountFlow.update { it + 1 }
      try {
        val medicationsCsv = repository.exportMedicationsCsv()
        MedicationCsvManager.writeCsvToUri(contentResolver, uri, medicationsCsv)
        postFeedback(message = "Exported ${AppFlavorConfig.itemPlural} list to CSV.")
      } catch (ce: CancellationException) {
        throw ce
      } catch (error: Throwable) {
        postFeedback(
          message = calmTransferErrorMessage("CSV export failed", error, "Unable to write file"),
        )
      } finally {
        dataTransferCountFlow.update { (it - 1).coerceAtLeast(0) }
      }
    }
  }

  fun exportSampleCsvTemplateToUri(contentResolver: ContentResolver, uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      dataTransferCountFlow.update { it + 1 }
      try {
        val sampleCsv = MedicationCsvManager.generateSampleTemplateCsv()
        MedicationCsvManager.writeCsvToUri(contentResolver, uri, sampleCsv)
        postFeedback(message = "Exported sample CSV template.")
      } catch (ce: CancellationException) {
        throw ce
      } catch (error: Throwable) {
        postFeedback(
          message = calmTransferErrorMessage("Template export failed", error, "Unable to write file"),
        )
      } finally {
        dataTransferCountFlow.update { (it - 1).coerceAtLeast(0) }
      }
    }
  }

  fun exportBackupToUri(contentResolver: ContentResolver, uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      dataTransferCountFlow.update { it + 1 }
      try {
        val jsonContent = repository.exportBackupJson()
        MedTrackerBackupSerializer.writeJsonToUri(contentResolver, uri, jsonContent)
        postFeedback(message = "Backup exported to JSON file.")
      } catch (ce: CancellationException) {
        throw ce
      } catch (error: Throwable) {
        postFeedback(
          message = calmTransferErrorMessage("Export failed", error, "Unable to write backup file"),
        )
      } finally {
        dataTransferCountFlow.update { (it - 1).coerceAtLeast(0) }
      }
    }
  }

  fun importBackupFromUri(
    contentResolver: ContentResolver,
    uri: Uri,
    mode: ImportMode,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      dataTransferCountFlow.update { it + 1 }
      try {
        val rawJson = MedTrackerBackupSerializer.readJsonFromUri(contentResolver, uri)
        val summary = repository.importBackupJson(rawJson, mode)
        val itemWord =
          if (summary.medicationsImported == 1) {
            AppFlavorConfig.itemSingular
          } else {
            AppFlavorConfig.itemPlural
          }
        val logWord =
          if (summary.doseLogsImported == 1) {
            "${AppFlavorConfig.doseSingular} log"
          } else {
            "${AppFlavorConfig.doseSingular} logs"
          }
        postFeedback(
          message =
            "Imported ${summary.medicationsImported} $itemWord and ${summary.doseLogsImported} $logWord.",
        )
      } catch (ce: CancellationException) {
        throw ce
      } catch (error: Throwable) {
        postFeedback(
          message = calmTransferErrorMessage("Import failed", error, "Invalid backup JSON"),
        )
      } finally {
        dataTransferCountFlow.update { (it - 1).coerceAtLeast(0) }
      }
    }
  }

  fun triggerTestAlarmInThreeSeconds() {
    viewModelScope.launch {
      val targetMed =
        uiState.value.allMedications.firstOrNull { it.isActive }
          ?: uiState.value.allMedications.firstOrNull()
      if (targetMed == null) {
        postFeedback(message = "Add at least one ${AppFlavorConfig.itemSingular} first to test reminders.")
        return@launch
      }
      val today = LocalDate.now().toString()
      val timeSlot =
        targetMed.scheduledTimes.firstOrNull()
          ?: LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
      alarmScheduler.scheduleImmediateTestAlarm(
        medicationId = targetMed.id,
        scheduledDate = today,
        scheduledTime = timeSlot,
        delayMillis = 3_000L,
      )
      postFeedback(
        message = "Scheduled Live Update test alarm for ${targetMed.name} in 3 seconds.",
      )
    }
  }

  companion object {
    fun factory(container: AppContainer): ViewModelProvider.Factory {
      return object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return MedTrackerViewModel(
            repository = container.repository,
            alarmScheduler = container.alarmScheduler,
            notificationHelper = container.notificationHelper,
            liveDoseNotificationManager = container.liveDoseNotificationManager,
            themePreferencesStore = container.themePreferencesRepository,
            widgetRefresher = container.widgetRefresher,
            dateTimeFormatterProvider = {
              SystemDateTimeFormatter.fromContext(container.appContext)
            },
          ) as T
        }
      }
    }
  }
}
