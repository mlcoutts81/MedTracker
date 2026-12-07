package com.coutts.medtracker.data

import com.coutts.medtracker.alarm.ReminderSchedulerContract
import com.coutts.medtracker.data.backup.ImportMode
import com.coutts.medtracker.data.backup.ImportSummary
import com.coutts.medtracker.data.backup.MedTrackerBackupSerializer
import com.coutts.medtracker.data.csv.CsvImportSummary
import com.coutts.medtracker.data.csv.MedicationCsvManager
import com.coutts.medtracker.data.local.DoseLogDao
import com.coutts.medtracker.data.local.MedicationDao
import com.coutts.medtracker.data.model.DoseLogEntity
import com.coutts.medtracker.data.model.DoseStatus
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.Medication
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.data.model.PillColorPreset
import com.coutts.medtracker.data.model.ScheduledDoseItem
import com.coutts.medtracker.data.model.TodayDoseItem
import com.coutts.medtracker.data.schedule.ScheduleCalculator
import com.coutts.medtracker.domain.AdherenceCalendarCalculator
import com.coutts.medtracker.domain.DayAdherenceReport
import com.coutts.medtracker.domain.DoseIntakeTimeChoice
import com.coutts.medtracker.domain.PrnSafetyEvaluator
import com.coutts.medtracker.domain.PrnSafetyStatus
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.notifications.LiveUpdateControllerContract
import com.coutts.medtracker.notifications.RefillAlertControllerContract
import com.coutts.medtracker.shortcuts.ShortcutSyncContract
import com.coutts.medtracker.widget.WidgetRefresherContract
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

data class TodayDashboardData(
  val date: LocalDate,
  val scheduledDoses: List<TodayDoseItem>,
  val asNeededMedications: List<MedicationEntity>,
  val asNeededTakenCountToday: Map<Long, Int>,
  val recentTakenLogs: List<DoseLogEntity> = emptyList(),
  val lowStockMedications: List<MedicationEntity>,
  val totalMedicationsCount: Int,
) {
  val totalScheduledCount: Int
    get() = scheduledDoses.size

  val takenScheduledCount: Int
    get() = scheduledDoses.count { it.isTaken }

  val pendingScheduledDoses: List<ScheduledDoseItem>
    get() = scheduledDoses.filter { !it.isCompletedOrSkipped }

  val pendingGroupedScheduledDoses: Map<String, List<ScheduledDoseItem>>
    get() = groupScheduledDosesByTime(pendingScheduledDoses)

  val allScheduledCompletedForToday: Boolean
    get() = totalScheduledCount > 0 && pendingScheduledDoses.isEmpty()

  val groupedScheduledDoses: Map<String, List<ScheduledDoseItem>>
    get() = groupScheduledDosesByTime(scheduledDoses)

  companion object {
    fun groupScheduledDosesByTime(
      doses: List<ScheduledDoseItem>,
    ): Map<String, List<ScheduledDoseItem>> {
      val sorted =
        doses.sortedWith(
          compareBy<ScheduledDoseItem> { it.scheduledTime }
            .thenBy { it.medication.name.lowercase(Locale.ROOT) }
            .thenBy { it.medication.id },
        )
      val grouped = linkedMapOf<String, MutableList<ScheduledDoseItem>>()
      for (dose in sorted) {
        grouped.getOrPut(dose.scheduledTime) { mutableListOf() }.add(dose)
      }
      return grouped
    }
  }
}

data class UndoDoseTarget(
  val medicationId: Long,
  val scheduledDate: String,
  val scheduledTime: String,
)

data class NextDueTimeSlotGroup(
  val scheduledDate: String,
  val scheduledTime: String,
  val scheduledTimeMillis: Long,
  val headerLabel: String,
  val isTomorrow: Boolean,
  val isAllDoneToday: Boolean,
  val isOverdue: Boolean,
  val doses: List<ScheduledDoseItem>,
) {
  val medications: List<MedicationEntity>
    get() = doses.map { it.medication }
}

data class LoggedMedicationResult(
  val medication: Medication,
  val scheduledDate: String,
  val scheduledTime: String,
)

private object NoOpLiveUpdateController : LiveUpdateControllerContract {
  override fun dismissLiveDose() = Unit

  override fun dismissLiveUpdate(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  ) = Unit

  override fun dismissAllForMedication(
    medication: Medication,
    dateString: String,
  ) = Unit

  override fun promoteOrRefreshLiveUpdate(
    medication: Medication,
    scheduledDate: String,
    scheduledTime: String,
    scheduledTimeMillis: Long,
    nowMillis: Long,
    forcePromote: Boolean,
  ) = Unit
}

private object NoOpRefillAlertController : RefillAlertControllerContract {
  override fun evaluateAndNotifyIfNeeded(
    updatedMedication: Medication,
    previousStock: Int,
  ) = Unit

  override fun dismissRefillAlert(medicationId: Long) = Unit
}

class MedicationRepository(
  private val medicationDao: MedicationDao,
  private val doseLogDao: DoseLogDao,
  private val alarmScheduler: ReminderSchedulerContract,
  private val liveUpdateController: LiveUpdateControllerContract = NoOpLiveUpdateController,
  private val refillAlertController: RefillAlertControllerContract = NoOpRefillAlertController,
  private val widgetRefresher: WidgetRefresherContract = WidgetRefresherContract {},
  private val shortcutSyncer: ShortcutSyncContract = ShortcutSyncContract {},
  private val transactionRunner: suspend (suspend () -> Unit) -> Unit = { block -> block() },
) {
  fun observeAllMedications(): Flow<List<MedicationEntity>> =
    medicationDao.observeAllMedications()

  fun observeCalendarMonth(
    yearMonth: YearMonth,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Flow<Map<LocalDate, DayAdherenceReport>> {
    val startStr = yearMonth.atDay(1).toString()
    val endStr = yearMonth.atEndOfMonth().toString()
    return combine(
      medicationDao.observeAllMedications(),
      doseLogDao.observeLogsForDateRange(startStr, endStr),
    ) { allMeds, logsInMonth ->
      AdherenceCalendarCalculator.evaluateMonth(
        yearMonth = yearMonth,
        medications = allMeds,
        logsInMonth = logsInMonth,
        nowMillis = System.currentTimeMillis(),
        zoneId = zoneId,
      )
    }
  }

  fun observeTodayDashboard(
    date: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Flow<TodayDashboardData> {
    val dateString = date.toString()
    // Keep a generous 72h lookback in memory so live 1-minute UI tickers evaluate 24h rolling caps
    // and multi-hour cooldowns accurately even if the app stays open across midnight.
    val recentLookbackCutoff = System.currentTimeMillis() - 72L * 3_600_000L
    return combine(
      medicationDao.observeAllMedications(),
      doseLogDao.observeLogsForDate(dateString),
      doseLogDao.observeTakenLogsSince(recentLookbackCutoff),
    ) { allMeds, logsToday, recentTakenLogs ->
      val scheduledDoses =
        ScheduleCalculator.buildTodaySchedule(
          medications = allMeds,
          logsForToday = logsToday,
          today = date,
          zoneId = zoneId,
        )
      val prnMeds =
        allMeds.filter { it.isActive && it.frequencyType == FrequencyType.AS_NEEDED }
      val prnCounts =
        logsToday
          .filter { it.status == DoseStatus.TAKEN && it.scheduledTime.startsWith(PRN_PREFIX) }
          .groupingBy { it.medicationId }
          .eachCount()
      val lowStock = allMeds.filter { it.isLowStock }

      TodayDashboardData(
        date = date,
        scheduledDoses = scheduledDoses,
        asNeededMedications = prnMeds,
        asNeededTakenCountToday = prnCounts,
        recentTakenLogs = recentTakenLogs,
        lowStockMedications = lowStock,
        totalMedicationsCount = allMeds.size,
      )
    }
  }

  suspend fun evaluatePrnSafety(
    medication: Medication,
    nowMillis: Long = System.currentTimeMillis(),
  ): PrnSafetyStatus {
    return PrnSafetyEvaluator.evaluate(
      doseLogDao = doseLogDao,
      medication = medication,
      nowMillis = nowMillis,
    )
  }

  suspend fun getNextDueDose(
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): TodayDoseItem? {
    val activeMeds = medicationDao.getActiveMedicationsOnce()
    val logsToday = doseLogDao.getLogsForDateOnce(today.toString())
    val schedule =
      ScheduleCalculator.buildTodaySchedule(
        medications = activeMeds,
        logsForToday = logsToday,
        today = today,
        zoneId = zoneId,
      )
    return schedule.firstOrNull { !it.isCompletedOrSkipped }
  }

  suspend fun getNextDueTimeSlotGroup(
    today: LocalDate = LocalDate.now(),
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): NextDueTimeSlotGroup? {
    val activeMeds = medicationDao.getActiveMedicationsOnce()
    val logsToday = doseLogDao.getLogsForDateOnce(today.toString())
    val tomorrow = today.plusDays(1)
    val logsTomorrow = doseLogDao.getLogsForDateOnce(tomorrow.toString())
    return computeNextDueTimeSlotGroup(
      activeMedications = activeMeds,
      logsToday = logsToday,
      logsTomorrow = logsTomorrow,
      today = today,
      nowMillis = nowMillis,
      zoneId = zoneId,
    )
  }

  suspend fun getPendingMedicationsForTimeSlot(
    scheduledDate: String,
    scheduledTime: String,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): List<MedicationEntity> {
    val parsedDate =
      runCatching { LocalDate.parse(scheduledDate) }.getOrElse { LocalDate.now(zoneId) }
    val activeMeds = medicationDao.getActiveMedicationsOnce()
    val logsForDate = doseLogDao.getLogsForDateOnce(scheduledDate)
    return ScheduleCalculator.buildTodaySchedule(
      medications = activeMeds,
      logsForToday = logsForDate,
      today = parsedDate,
      zoneId = zoneId,
    )
      .filter { it.scheduledTime == scheduledTime && !it.isCompletedOrSkipped }
      .map { it.medication }
  }

  suspend fun markTimeSlotTakenByDateAndTime(
    scheduledDate: String,
    scheduledTime: String,
    nowMillis: Long = System.currentTimeMillis(),
    intakeChoice: DoseIntakeTimeChoice = DoseIntakeTimeChoice.TAKEN_NOW,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): List<ScheduledDoseItem> {
    val parsedDate = runCatching { LocalDate.parse(scheduledDate) }.getOrElse { LocalDate.now(zoneId) }
    val activeMeds = medicationDao.getActiveMedicationsOnce()
    val logsForDate = doseLogDao.getLogsForDateOnce(scheduledDate)
    val pendingSlotDoses =
      ScheduleCalculator.buildTodaySchedule(
        medications = activeMeds,
        logsForToday = logsForDate,
        today = parsedDate,
        zoneId = zoneId,
      ).filter { it.scheduledTime == scheduledTime && !it.isCompletedOrSkipped }

    if (pendingSlotDoses.isEmpty()) return emptyList()
    markTimeSlotDosesTaken(
      doses = pendingSlotDoses,
      nowMillis = nowMillis,
      intakeChoice = intakeChoice,
      zoneId = zoneId,
    )
    return pendingSlotDoses
  }

  suspend fun logNextDueDose(
    today: LocalDate = LocalDate.now(),
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): TodayDoseItem? {
    val nextDue = getNextDueDose(today = today, zoneId = zoneId) ?: return null
    markDoseTaken(
      medicationId = nextDue.medication.id,
      scheduledDate = nextDue.scheduledDate,
      scheduledTime = nextDue.scheduledTime,
      nowMillis = nowMillis,
      zoneId = zoneId,
    )
    return nextDue
  }

  suspend fun logSpecificMedicationDose(
    medicationId: Long,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): LoggedMedicationResult? {
    val zonedNow = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
    val today = zonedNow.toLocalDate()
    val todayStr = today.toString()

    var loggedResult: LoggedMedicationResult? = null
    var matchedScheduledSlot: String? = null
    var previousStockCount = 0

    transactionRunner {
      val med = medicationDao.getMedicationById(medicationId) ?: return@transactionRunner
      previousStockCount = med.stockCount
      val logsToday = doseLogDao.getLogsForDateOnce(todayStr)
      val nextPendingSlotForMed =
        if (med.isScheduledForDay(today.dayOfWeek)) {
          med.scheduledTimes.firstOrNull { slot ->
            logsToday.none {
              it.medicationId == medicationId &&
                it.scheduledTime == slot &&
                (it.status == DoseStatus.TAKEN || it.status == DoseStatus.SKIPPED)
            }
          }
        } else {
          null
        }

      val updatedMed =
        if (med.trackStock) {
          val doseUnits = med.effectiveUnitsPerDose
          val newRemaining = (med.remainingPillCount - doseUnits).coerceAtLeast(0)
          medicationDao.updateRemainingPills(medicationId, newRemaining)
          med.copy(remainingPillCount = newRemaining)
        } else {
          med
        }

      if (nextPendingSlotForMed != null) {
        matchedScheduledSlot = nextPendingSlotForMed
        val existingLog = doseLogDao.getLogForDose(medicationId, todayStr, nextPendingSlotForMed)
        val scheduledMillis =
          existingLog?.scheduledEpochMillis
            ?: ScheduleCalculator.scheduledEpochForDateAndTime(todayStr, nextPendingSlotForMed, zoneId)
        doseLogDao.upsertDoseLog(
          DoseLogEntity(
            id = existingLog?.id ?: 0L,
            medicationId = medicationId,
            scheduledDate = todayStr,
            scheduledTime = nextPendingSlotForMed,
            scheduledEpochMillis = scheduledMillis,
            status = DoseStatus.TAKEN,
            actionAtEpochMillis = nowMillis,
            snoozedUntilEpochMillis = null,
          ),
        )
        loggedResult =
          LoggedMedicationResult(
            medication = updatedMed,
            scheduledDate = todayStr,
            scheduledTime = nextPendingSlotForMed,
          )
      } else {
        val prnSlotKey =
          "$PRN_PREFIX${zonedNow.format(DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.US))}"
        doseLogDao.upsertDoseLog(
          DoseLogEntity(
            medicationId = medicationId,
            scheduledDate = todayStr,
            scheduledTime = prnSlotKey,
            scheduledEpochMillis = nowMillis,
            status = DoseStatus.TAKEN,
            actionAtEpochMillis = nowMillis,
          ),
        )
        loggedResult =
          LoggedMedicationResult(
            medication = updatedMed,
            scheduledDate = todayStr,
            scheduledTime = prnSlotKey,
          )
      }
    }

    matchedScheduledSlot?.let { slot ->
      alarmScheduler.cancelSnoozeAlarm(medicationId, todayStr, slot)
      liveUpdateController.dismissLiveDose()
      liveUpdateController.dismissLiveUpdate(medicationId, todayStr, slot)
    }
    loggedResult?.let { result ->
      refillAlertController.evaluateAndNotifyIfNeeded(
        updatedMedication = result.medication,
        previousStock = previousStockCount,
      )
      syncActiveLiveUpdates(nowMillis = nowMillis, zoneId = zoneId)
      widgetRefresher.refreshWidgets()
    }
    return loggedResult
  }

  suspend fun findMedicationIdByName(spokenName: String): Long? {
    val target = spokenName.trim()
    if (target.isEmpty()) return null
    val allMeds = medicationDao.getAllMedicationsOnce()
    return allMeds.firstOrNull { it.name.equals(target, ignoreCase = true) }?.id
      ?: allMeds.firstOrNull {
        it.name.contains(target, ignoreCase = true) || target.contains(it.name, ignoreCase = true)
      }?.id
  }

  suspend fun getMedicationById(id: Long): MedicationEntity? =
    medicationDao.getMedicationById(id)

  suspend fun getLogForDose(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  ): DoseLogEntity? =
    doseLogDao.getLogForDose(medicationId, scheduledDate, scheduledTime)

  suspend fun saveMedication(medication: MedicationEntity): Long {
    val todayStr = LocalDate.now().toString()
    val nowMillis = System.currentTimeMillis()
    val previous =
      if (medication.id > 0L) medicationDao.getMedicationById(medication.id) else null
    val resolvedCreatedAt =
      when {
        previous != null && previous.effectiveCreatedAtMillis() > 0L ->
          previous.effectiveCreatedAtMillis()
        medication.createdAtMillis > 0L -> medication.createdAtMillis
        medication.createdAtEpochMillis > 0L -> medication.createdAtEpochMillis
        else -> nowMillis
      }

    val resolvedNote = medication.effectiveInstructionNote
    val resolvedUnitsPerDose = medication.effectiveUnitsPerDose
    val normalized =
      medication.copy(
        name = medication.name.trim(),
        dosage = medication.dosage.trim(),
        pillsPerDose = resolvedUnitsPerDose,
        unitsPerDose = resolvedUnitsPerDose,
        remainingPillCount = medication.remainingPillCount.coerceAtLeast(0),
        lowStockThreshold = medication.lowStockThreshold.coerceAtLeast(0),
        instructions = resolvedNote,
        minIntervalHours = medication.minIntervalHours.coerceAtLeast(0f),
        maxDailyDoses = medication.maxDailyDoses.coerceAtLeast(0),
        iconType = MedicationIconType.fromRawOrDefault(medication.iconType).name,
        pillColorName = PillColorPreset.fromRawOrDefault(medication.pillColorName).name,
        instructionNote = resolvedNote,
        createdAtEpochMillis = resolvedCreatedAt,
        createdAtMillis = resolvedCreatedAt,
      )

    var savedId = normalized.id
    if (normalized.id > 0L) {
      medicationDao.updateMedication(normalized)
    } else {
      savedId = medicationDao.insertMedication(normalized)
    }

    val persisted = normalized.copy(id = savedId)
    val scheduleChanged =
      previous == null ||
        previous.isActive != persisted.isActive ||
        previous.frequencyType != persisted.frequencyType ||
        previous.scheduledTimesCsv != persisted.scheduledTimesCsv ||
        previous.daysOfWeekMask != persisted.daysOfWeekMask

    if (scheduleChanged) {
      if (previous != null) {
        liveUpdateController.dismissAllForMedication(previous, todayStr)
      }
      if (persisted.isActive && persisted.frequencyType != FrequencyType.AS_NEEDED) {
        alarmScheduler.scheduleMedicationAlarms(persisted)
      } else {
        alarmScheduler.cancelMedicationAlarms(previous ?: persisted)
      }
    }
    if (persisted.refillThreshold == 0 || persisted.stockCount > persisted.refillThreshold) {
      refillAlertController.dismissRefillAlert(persisted.id)
    }
    syncDynamicShortcuts()
    syncActiveLiveUpdates()
    widgetRefresher.refreshWidgets()
    return savedId
  }

  suspend fun deleteMedication(medication: MedicationEntity) {
    alarmScheduler.cancelMedicationAlarms(medication)
    liveUpdateController.dismissLiveDose()
    liveUpdateController.dismissAllForMedication(medication, LocalDate.now().toString())
    refillAlertController.dismissRefillAlert(medication.id)
    medicationDao.deleteMedicationById(medication.id)
    syncDynamicShortcuts()
    syncActiveLiveUpdates()
    widgetRefresher.refreshWidgets()
  }

  suspend fun refillMedication(
    medicationId: Long,
    addedPills: Int,
  ) {
    if (addedPills <= 0) return
    var shouldDismissRefillAlert = false
    transactionRunner {
      val med = medicationDao.getMedicationById(medicationId) ?: return@transactionRunner
      val updatedCount = (med.remainingPillCount + addedPills).coerceAtLeast(0)
      medicationDao.updateRemainingPills(medicationId, updatedCount)
      if (med.refillThreshold == 0 || updatedCount > med.refillThreshold) {
        shouldDismissRefillAlert = true
      }
    }
    if (shouldDismissRefillAlert) {
      refillAlertController.dismissRefillAlert(medicationId)
    }
    syncActiveLiveUpdates()
    widgetRefresher.refreshWidgets()
  }

  suspend fun markDoseTaken(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    nowMillis: Long = System.currentTimeMillis(),
    intakeChoice: DoseIntakeTimeChoice = DoseIntakeTimeChoice.TAKEN_NOW,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ) {
    markDoseTakenWithExplicitScheduleMillis(
      medicationId = medicationId,
      scheduledDate = scheduledDate,
      scheduledTime = scheduledTime,
      scheduledEpochMillis = 0L,
      nowMillis = nowMillis,
      intakeChoice = intakeChoice,
      zoneId = zoneId,
    )
  }

  suspend fun markDoseTakenWithExplicitScheduleMillis(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    scheduledEpochMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
    intakeChoice: DoseIntakeTimeChoice = DoseIntakeTimeChoice.TAKEN_NOW,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ) {
    var previousStock = 0
    var updatedMedAfterDose: MedicationEntity? = null

    transactionRunner {
      val med = medicationDao.getMedicationById(medicationId) ?: return@transactionRunner
      val existingLog = doseLogDao.getLogForDose(medicationId, scheduledDate, scheduledTime)

      if (existingLog?.status != DoseStatus.TAKEN && med.trackStock) {
        previousStock = med.stockCount
        val doseUnits = med.effectiveUnitsPerDose
        val newRemaining = (med.remainingPillCount - doseUnits).coerceAtLeast(0)
        medicationDao.updateRemainingPills(medicationId, newRemaining)
        updatedMedAfterDose = med.copy(remainingPillCount = newRemaining)
      }

      val scheduledMillis =
        when {
          scheduledEpochMillis > 0L -> scheduledEpochMillis
          existingLog != null && existingLog.scheduledEpochMillis > 0L ->
            existingLog.scheduledEpochMillis
          else -> ScheduleCalculator.scheduledEpochForDateAndTime(scheduledDate, scheduledTime, zoneId)
        }
      val effectiveActionMillis =
        when (intakeChoice) {
          DoseIntakeTimeChoice.TAKEN_ON_TIME -> scheduledMillis
          DoseIntakeTimeChoice.TAKEN_NOW -> nowMillis
        }

      doseLogDao.upsertDoseLog(
        DoseLogEntity(
          id = existingLog?.id ?: 0L,
          medicationId = medicationId,
          scheduledDate = scheduledDate,
          scheduledTime = scheduledTime,
          scheduledEpochMillis = scheduledMillis,
          status = DoseStatus.TAKEN,
          actionAtEpochMillis = effectiveActionMillis,
          snoozedUntilEpochMillis = null,
        ),
      )
    }

    alarmScheduler.cancelSnoozeAlarm(medicationId, scheduledDate, scheduledTime)
    if (getPendingMedicationsForTimeSlot(scheduledDate, scheduledTime, zoneId).isEmpty()) {
      alarmScheduler.cancelSlotSnoozeAlarm(scheduledDate, scheduledTime)
    }
    liveUpdateController.dismissLiveDose()
    liveUpdateController.dismissLiveUpdate(medicationId, scheduledDate, scheduledTime)
    updatedMedAfterDose?.let { updatedMed ->
      refillAlertController.evaluateAndNotifyIfNeeded(
        updatedMedication = updatedMed,
        previousStock = previousStock,
      )
    }
    syncActiveLiveUpdates(nowMillis = nowMillis, zoneId = zoneId)
    widgetRefresher.refreshWidgets()
  }

  suspend fun markTimeSlotDosesTaken(
    doses: List<ScheduledDoseItem>,
    nowMillis: Long = System.currentTimeMillis(),
    intakeChoice: DoseIntakeTimeChoice = DoseIntakeTimeChoice.TAKEN_NOW,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Int {
    val pendingDoses = doses.filter { !it.isCompletedOrSkipped }
    if (pendingDoses.isEmpty()) return 0

    data class StockChange(
      val updatedMed: MedicationEntity,
      val previousStock: Int,
    )

    val stockChanges = mutableListOf<StockChange>()
    val loggedTargets = mutableListOf<ScheduledDoseItem>()

    transactionRunner {
      for (item in pendingDoses) {
        val med = medicationDao.getMedicationById(item.medication.id) ?: continue
        val existingLog =
          doseLogDao.getLogForDose(
            medicationId = med.id,
            scheduledDate = item.scheduledDate,
            scheduledTime = item.scheduledTime,
          )
        if (existingLog?.status == DoseStatus.TAKEN || existingLog?.status == DoseStatus.SKIPPED) {
          continue
        }

        if (med.trackStock) {
          val previousStock = med.stockCount
          val doseUnits = med.effectiveUnitsPerDose
          val newRemaining = (med.remainingPillCount - doseUnits).coerceAtLeast(0)
          medicationDao.updateRemainingPills(med.id, newRemaining)
          val updatedMed = med.copy(remainingPillCount = newRemaining)
          stockChanges.add(StockChange(updatedMed = updatedMed, previousStock = previousStock))
        }

        val scheduledMillis =
          existingLog?.scheduledEpochMillis
            ?: ScheduleCalculator.scheduledEpochForDateAndTime(
              item.scheduledDate,
              item.scheduledTime,
              zoneId,
            )
        val effectiveActionMillis =
          when (intakeChoice) {
            DoseIntakeTimeChoice.TAKEN_ON_TIME -> scheduledMillis
            DoseIntakeTimeChoice.TAKEN_NOW -> nowMillis
          }

        doseLogDao.upsertDoseLog(
          DoseLogEntity(
            id = existingLog?.id ?: 0L,
            medicationId = med.id,
            scheduledDate = item.scheduledDate,
            scheduledTime = item.scheduledTime,
            scheduledEpochMillis = scheduledMillis,
            status = DoseStatus.TAKEN,
            actionAtEpochMillis = effectiveActionMillis,
            snoozedUntilEpochMillis = null,
          ),
        )
        loggedTargets.add(item)
      }
    }

    if (loggedTargets.isNotEmpty()) {
      liveUpdateController.dismissLiveDose()
      loggedTargets
        .map { it.scheduledDate to it.scheduledTime }
        .distinct()
        .forEach { (dateStr, timeStr) ->
          alarmScheduler.cancelSlotSnoozeAlarm(dateStr, timeStr)
        }
      for (item in loggedTargets) {
        alarmScheduler.cancelSnoozeAlarm(
          medicationId = item.medication.id,
          scheduledDate = item.scheduledDate,
          scheduledTime = item.scheduledTime,
        )
        liveUpdateController.dismissLiveUpdate(
          medicationId = item.medication.id,
          scheduledDate = item.scheduledDate,
          scheduledTime = item.scheduledTime,
        )
      }
      for (change in stockChanges) {
        refillAlertController.evaluateAndNotifyIfNeeded(
          updatedMedication = change.updatedMed,
          previousStock = change.previousStock,
        )
      }
      syncActiveLiveUpdates(nowMillis = nowMillis, zoneId = zoneId)
      widgetRefresher.refreshWidgets()
    }
    return loggedTargets.size
  }

  suspend fun markDoseSkipped(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ) {
    transactionRunner {
      val med = medicationDao.getMedicationById(medicationId) ?: return@transactionRunner
      val existingLog = doseLogDao.getLogForDose(medicationId, scheduledDate, scheduledTime)
      if (existingLog?.status == DoseStatus.TAKEN && med.trackStock) {
        val restored = med.remainingPillCount + med.effectiveUnitsPerDose
        medicationDao.updateRemainingPills(medicationId, restored)
      }
      val scheduledMillis =
        existingLog?.scheduledEpochMillis
          ?: ScheduleCalculator.scheduledEpochForDateAndTime(scheduledDate, scheduledTime, zoneId)
      doseLogDao.upsertDoseLog(
        DoseLogEntity(
          id = existingLog?.id ?: 0L,
          medicationId = medicationId,
          scheduledDate = scheduledDate,
          scheduledTime = scheduledTime,
          scheduledEpochMillis = scheduledMillis,
          status = DoseStatus.SKIPPED,
          actionAtEpochMillis = nowMillis,
          snoozedUntilEpochMillis = null,
        ),
      )
    }

    alarmScheduler.cancelSnoozeAlarm(medicationId, scheduledDate, scheduledTime)
    if (getPendingMedicationsForTimeSlot(scheduledDate, scheduledTime, zoneId).isEmpty()) {
      alarmScheduler.cancelSlotSnoozeAlarm(scheduledDate, scheduledTime)
    }
    liveUpdateController.dismissLiveDose()
    liveUpdateController.dismissLiveUpdate(medicationId, scheduledDate, scheduledTime)
    syncActiveLiveUpdates(nowMillis = nowMillis, zoneId = zoneId)
    widgetRefresher.refreshWidgets()
  }

  suspend fun undoDoseTaken(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  ) {
    var restoredAboveThreshold = false
    transactionRunner {
      val med = medicationDao.getMedicationById(medicationId) ?: return@transactionRunner
      val existingLog = doseLogDao.getLogForDose(medicationId, scheduledDate, scheduledTime)
      if (existingLog?.status == DoseStatus.TAKEN) {
        if (med.trackStock) {
          val restoredCount = med.remainingPillCount + med.effectiveUnitsPerDose
          medicationDao.updateRemainingPills(medicationId, restoredCount)
          if (med.refillThreshold == 0 || restoredCount > med.refillThreshold) {
            restoredAboveThreshold = true
          }
        }
        doseLogDao.deleteLogForDose(medicationId, scheduledDate, scheduledTime)
      } else if (existingLog?.status == DoseStatus.SKIPPED) {
        doseLogDao.deleteLogForDose(medicationId, scheduledDate, scheduledTime)
      }
    }
    if (restoredAboveThreshold) {
      refillAlertController.dismissRefillAlert(medicationId)
    }
    syncActiveLiveUpdates()
    widgetRefresher.refreshWidgets()
  }

  suspend fun undoMultipleDosesTaken(targets: List<UndoDoseTarget>) {
    if (targets.isEmpty()) return
    val medsRestoredAboveThreshold = mutableSetOf<Long>()
    transactionRunner {
      for (target in targets) {
        val med = medicationDao.getMedicationById(target.medicationId) ?: continue
        val existingLog =
          doseLogDao.getLogForDose(
            medicationId = target.medicationId,
            scheduledDate = target.scheduledDate,
            scheduledTime = target.scheduledTime,
          )
        if (existingLog?.status == DoseStatus.TAKEN) {
          if (med.trackStock) {
            val restoredCount = med.remainingPillCount + med.effectiveUnitsPerDose
            medicationDao.updateRemainingPills(target.medicationId, restoredCount)
            if (med.refillThreshold == 0 || restoredCount > med.refillThreshold) {
              medsRestoredAboveThreshold.add(target.medicationId)
            }
          }
          doseLogDao.deleteLogForDose(
            target.medicationId,
            target.scheduledDate,
            target.scheduledTime,
          )
        } else if (existingLog?.status == DoseStatus.SKIPPED) {
          doseLogDao.deleteLogForDose(
            target.medicationId,
            target.scheduledDate,
            target.scheduledTime,
          )
        }
      }
    }
    medsRestoredAboveThreshold.forEach { medId ->
      refillAlertController.dismissRefillAlert(medId)
    }
    syncActiveLiveUpdates()
    widgetRefresher.refreshWidgets()
  }

  suspend fun snoozeDoseToTargetMillis(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    snoozeUntilMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ) {
    transactionRunner {
      val med = medicationDao.getMedicationById(medicationId) ?: return@transactionRunner
      val existingLog = doseLogDao.getLogForDose(medicationId, scheduledDate, scheduledTime)
      if (existingLog?.status == DoseStatus.TAKEN) return@transactionRunner

      val scheduledMillis =
        existingLog?.scheduledEpochMillis
          ?: ScheduleCalculator.scheduledEpochForDateAndTime(scheduledDate, scheduledTime, zoneId)

      doseLogDao.upsertDoseLog(
        DoseLogEntity(
          id = existingLog?.id ?: 0L,
          medicationId = med.id,
          scheduledDate = scheduledDate,
          scheduledTime = scheduledTime,
          scheduledEpochMillis = scheduledMillis,
          status = DoseStatus.SNOOZED,
          actionAtEpochMillis = nowMillis,
          snoozedUntilEpochMillis = snoozeUntilMillis,
        ),
      )
    }
    alarmScheduler.scheduleSnoozeAlarm(
      medicationId = medicationId,
      scheduledDate = scheduledDate,
      scheduledTime = scheduledTime,
      triggerAtMillis = snoozeUntilMillis,
    )
    widgetRefresher.refreshWidgets()
  }

  suspend fun snoozeTimeSlot(
    scheduledDate: String,
    scheduledTime: String,
    snoozeMinutes: Int = 30,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Int {
    val snoozeUntilMillis = nowMillis + snoozeMinutes.coerceAtLeast(1) * 60_000L
    val parsedDate =
      runCatching { LocalDate.parse(scheduledDate) }.getOrElse { LocalDate.now(zoneId) }
    val activeMeds = medicationDao.getActiveMedicationsOnce()
    val logsForDate = doseLogDao.getLogsForDateOnce(scheduledDate)
    val pendingSlotItems =
      ScheduleCalculator.buildTodaySchedule(
        medications = activeMeds,
        logsForToday = logsForDate,
        today = parsedDate,
        zoneId = zoneId,
      ).filter { it.scheduledTime == scheduledTime && !it.isCompletedOrSkipped }

    if (pendingSlotItems.isEmpty()) return 0

    transactionRunner {
      for (item in pendingSlotItems) {
        val existingLog =
          doseLogDao.getLogForDose(item.medication.id, scheduledDate, scheduledTime)
        if (existingLog?.status == DoseStatus.TAKEN || existingLog?.status == DoseStatus.SKIPPED) {
          continue
        }
        val scheduledMillis =
          existingLog?.scheduledEpochMillis
            ?: ScheduleCalculator.scheduledEpochForDateAndTime(scheduledDate, scheduledTime, zoneId)
        doseLogDao.upsertDoseLog(
          DoseLogEntity(
            id = existingLog?.id ?: 0L,
            medicationId = item.medication.id,
            scheduledDate = scheduledDate,
            scheduledTime = scheduledTime,
            scheduledEpochMillis = scheduledMillis,
            status = DoseStatus.SNOOZED,
            actionAtEpochMillis = nowMillis,
            snoozedUntilEpochMillis = snoozeUntilMillis,
          ),
        )
      }
    }

    for (item in pendingSlotItems) {
      alarmScheduler.cancelSnoozeAlarm(item.medication.id, scheduledDate, scheduledTime)
      liveUpdateController.dismissLiveUpdate(item.medication.id, scheduledDate, scheduledTime)
    }
    alarmScheduler.scheduleSlotSnoozeAlarm(
      scheduledDate = scheduledDate,
      scheduledTime = scheduledTime,
      triggerAtMillis = snoozeUntilMillis,
    )
    liveUpdateController.dismissLiveDose()
    widgetRefresher.refreshWidgets()
    return pendingSlotItems.size
  }

  suspend fun snoozeDose(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    snoozeMinutes: Int = LiveDoseNotificationManager.SNOOZE_MINUTES,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
    dismissCurrentNotification: Boolean = false,
  ) {
    val snoozeUntilMillis = nowMillis + snoozeMinutes.coerceAtLeast(1) * 60_000L
    snoozeDoseToTargetMillis(
      medicationId = medicationId,
      scheduledDate = scheduledDate,
      scheduledTime = scheduledTime,
      snoozeUntilMillis = snoozeUntilMillis,
      nowMillis = nowMillis,
      zoneId = zoneId,
    )
    if (dismissCurrentNotification) {
      liveUpdateController.dismissLiveDose()
      liveUpdateController.dismissLiveUpdate(medicationId, scheduledDate, scheduledTime)
    } else {
      val med = medicationDao.getMedicationById(medicationId)
      if (med != null) {
        liveUpdateController.promoteOrRefreshLiveUpdate(
          medication = med,
          scheduledDate = scheduledDate,
          scheduledTime = scheduledTime,
          scheduledTimeMillis = snoozeUntilMillis,
          nowMillis = nowMillis,
          forcePromote = true,
        )
      }
    }
  }

  suspend fun logAsNeededDoseTaken(
    medicationId: Long,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ) {
    val zonedNow = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
    val dateStr = zonedNow.toLocalDate().toString()
    val prnSlotKey =
      "$PRN_PREFIX${zonedNow.format(DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.US))}"

    var previousStock = 0
    var updatedMedAfterDose: MedicationEntity? = null

    transactionRunner {
      val med = medicationDao.getMedicationById(medicationId) ?: return@transactionRunner
      if (med.trackStock) {
        previousStock = med.stockCount
        val doseUnits = med.effectiveUnitsPerDose
        val newRemaining = (med.remainingPillCount - doseUnits).coerceAtLeast(0)
        medicationDao.updateRemainingPills(medicationId, newRemaining)
        updatedMedAfterDose = med.copy(remainingPillCount = newRemaining)
      }

      doseLogDao.upsertDoseLog(
        DoseLogEntity(
          medicationId = medicationId,
          scheduledDate = dateStr,
          scheduledTime = prnSlotKey,
          scheduledEpochMillis = nowMillis,
          status = DoseStatus.TAKEN,
          actionAtEpochMillis = nowMillis,
        ),
      )
    }

    updatedMedAfterDose?.let { updatedMed ->
      refillAlertController.evaluateAndNotifyIfNeeded(
        updatedMedication = updatedMed,
        previousStock = previousStock,
      )
    }
    widgetRefresher.refreshWidgets()
  }

  private data class MedicationNaturalKey(
    val normalizedName: String,
    val normalizedDosage: String,
    val frequencyType: FrequencyType,
    val normalizedScheduleCsv: String,
    val daysOfWeekMask: Int,
    val iconType: String,
  )

  private fun MedicationEntity.toNaturalKey(): MedicationNaturalKey =
    MedicationNaturalKey(
      normalizedName = name.trim().lowercase(Locale.ROOT),
      normalizedDosage = dosage.trim().lowercase(Locale.ROOT),
      frequencyType = frequencyType,
      normalizedScheduleCsv =
        if (frequencyType == FrequencyType.AS_NEEDED) {
          ""
        } else {
          scheduledTimes.joinToString(",")
        },
      daysOfWeekMask = daysOfWeekMask,
      iconType = resolvedIconType.name,
    )

  suspend fun importMedicationsFromCsv(
    rawCsv: String,
    nowMillis: Long = System.currentTimeMillis(),
  ): CsvImportSummary =
    withContext(Dispatchers.IO) {
      val parseResult = MedicationCsvManager.parseMedicationsCsv(rawCsv, nowMillis)
      var importedOrUpdatedCount = 0

      if (parseResult.validMedications.isNotEmpty()) {
        transactionRunner {
          val existingByKey =
            medicationDao.getAllMedicationsOnce()
              .associateByTo(LinkedHashMap()) { it.toNaturalKey() }

          for (candidate in parseResult.validMedications) {
            val key = candidate.toNaturalKey()
            val existing = existingByKey[key]
            if (existing != null) {
              val merged =
                candidate.copy(
                  id = existing.id,
                  createdAtEpochMillis = existing.createdAtEpochMillis,
                  createdAtMillis = existing.createdAtMillis,
                )
              medicationDao.updateMedication(merged)
              existingByKey[key] = merged
            } else {
              val insertedId = medicationDao.insertMedication(candidate.copy(id = 0L))
              existingByKey[key] = candidate.copy(id = insertedId)
              importedOrUpdatedCount++
            }
          }
        }
        rescheduleAllActiveAlarms()
        syncDynamicShortcuts()
        syncActiveLiveUpdates()
        widgetRefresher.refreshWidgets()
      }

      CsvImportSummary(
        importedCount = importedOrUpdatedCount,
        skippedCount = parseResult.skippedRowsCount,
      )
    }

  suspend fun exportMedicationsCsv(): String =
    withContext(Dispatchers.IO) {
      val activeMedications = medicationDao.getActiveMedicationsOnce()
      MedicationCsvManager.exportMedicationsToCsv(activeMedications)
    }

  suspend fun exportBackupJson(nowMillis: Long = System.currentTimeMillis()): String =
    withContext(Dispatchers.IO) {
      val medications = medicationDao.getAllMedicationsOnce()
      val doseLogs = doseLogDao.getAllLogsOnce()
      MedTrackerBackupSerializer.encodeBackup(
        medications = medications,
        doseLogs = doseLogs,
        exportedAtEpochMillis = nowMillis,
      )
    }

  suspend fun importBackupJson(
    rawJson: String,
    mode: ImportMode,
  ): ImportSummary =
    withContext(Dispatchers.IO) {
      val payload = MedTrackerBackupSerializer.decodeBackup(rawJson).getOrThrow()
      val todayStr = LocalDate.now().toString()
      val previousMedsBeforeReplace =
        if (mode == ImportMode.REPLACE_ALL) {
          medicationDao.getAllMedicationsOnce()
        } else {
          emptyList()
        }

      var importedMedsCount = 0
      var importedLogsCount = 0

      transactionRunner {
        if (mode == ImportMode.REPLACE_ALL) {
          doseLogDao.deleteAllLogs()
          medicationDao.deleteAllMedications()
        }

        val existingByKey =
          if (mode == ImportMode.MERGE) {
            medicationDao.getAllMedicationsOnce()
              .associateByTo(LinkedHashMap()) { it.toNaturalKey() }
          } else {
            LinkedHashMap()
          }

        val oldToNewId = mutableMapOf<Long, Long>()
        for (med in payload.medications) {
          val key = med.toNaturalKey()
          val existing = existingByKey[key]
          if (existing != null) {
            val updated =
              med.copy(
                id = existing.id,
                createdAtEpochMillis = existing.createdAtEpochMillis,
                createdAtMillis = existing.createdAtMillis,
              )
            medicationDao.updateMedication(updated)
            existingByKey[key] = updated
            oldToNewId[med.id] = existing.id
          } else {
            val newId = medicationDao.insertMedication(med.copy(id = 0L))
            val inserted = med.copy(id = newId)
            existingByKey[key] = inserted
            oldToNewId[med.id] = newId
            importedMedsCount++
          }
        }

        val dedupedLogsBySlot = LinkedHashMap<Triple<Long, String, String>, DoseLogEntity>()
        for (log in payload.doseLogs) {
          val mappedMedId = oldToNewId[log.medicationId] ?: continue
          val slotKey = Triple(mappedMedId, log.scheduledDate, log.scheduledTime)
          val candidate = log.copy(id = 0L, medicationId = mappedMedId)
          val prior = dedupedLogsBySlot[slotKey]
          if (prior == null || candidate.actionAtEpochMillis >= prior.actionAtEpochMillis) {
            dedupedLogsBySlot[slotKey] = candidate
          }
        }

        val remappedLogs = dedupedLogsBySlot.values.toList()
        if (remappedLogs.isNotEmpty()) {
          doseLogDao.insertLogs(remappedLogs)
        }
        importedLogsCount = remappedLogs.size
      }

      if (mode == ImportMode.REPLACE_ALL) {
        liveUpdateController.dismissLiveDose()
        previousMedsBeforeReplace.forEach { oldMed ->
          alarmScheduler.cancelMedicationAlarms(oldMed)
          liveUpdateController.dismissAllForMedication(oldMed, todayStr)
          refillAlertController.dismissRefillAlert(oldMed.id)
        }
      }

      rescheduleAllActiveAlarms()
      syncDynamicShortcuts()
      syncActiveLiveUpdates()
      widgetRefresher.refreshWidgets()
      ImportSummary(
        medicationsImported = importedMedsCount,
        doseLogsImported = importedLogsCount,
        mode = mode,
      )
    }

  suspend fun syncActiveLiveUpdates(
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ) {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    val activeMeds = medicationDao.getActiveMedicationsOnce()
    val logsToday = doseLogDao.getLogsForDateOnce(today.toString())
    val schedule =
      ScheduleCalculator.buildTodaySchedule(
        medications = activeMeds,
        logsForToday = logsToday,
        today = today,
        zoneId = zoneId,
      )

    val candidate =
      schedule.firstOrNull { item ->
        if (item.isCompletedOrSkipped) return@firstOrNull false
        val targetMillis = item.log?.snoozedUntilEpochMillis ?: item.scheduledEpochMillis
        LiveDoseNotificationManager.isWithinLiveUpdateWindow(targetMillis, nowMillis)
      }

    if (candidate != null) {
      val targetMillis = candidate.log?.snoozedUntilEpochMillis ?: candidate.scheduledEpochMillis
      liveUpdateController.promoteOrRefreshLiveUpdate(
        medication = candidate.medication,
        scheduledDate = candidate.scheduledDate,
        scheduledTime = candidate.scheduledTime,
        scheduledTimeMillis = targetMillis,
        nowMillis = nowMillis,
      )
    } else {
      liveUpdateController.dismissLiveDose()
    }
  }

  suspend fun syncDynamicShortcuts() {
    val allMedications = medicationDao.getAllMedicationsOnce()
    shortcutSyncer.syncShortcuts(allMedications)
  }

  suspend fun rescheduleAllActiveAlarms() {
    val activeMeds = medicationDao.getActiveMedicationsOnce()
    activeMeds.forEach { med ->
      if (med.frequencyType != FrequencyType.AS_NEEDED) {
        alarmScheduler.scheduleMedicationAlarms(med)
      }
    }
  }

  companion object {
    const val PRN_PREFIX = "PRN-"

    fun computeNextDueTimeSlotGroup(
      activeMedications: List<MedicationEntity>,
      logsToday: List<DoseLogEntity>,
      logsTomorrow: List<DoseLogEntity>,
      today: LocalDate,
      nowMillis: Long = System.currentTimeMillis(),
      zoneId: ZoneId = ZoneId.systemDefault(),
    ): NextDueTimeSlotGroup? {
      val todaySchedule =
        ScheduleCalculator.buildTodaySchedule(
          medications = activeMedications,
          logsForToday = logsToday,
          today = today,
          zoneId = zoneId,
        )
      val todayPending = todaySchedule.filter { !it.isCompletedOrSkipped }
      val todayGrouped = TodayDashboardData.groupScheduledDosesByTime(todayPending)

      if (todayGrouped.isNotEmpty()) {
        val (earliestTime, slotDoses) = todayGrouped.entries.first()
        val slotScheduledMillis =
          slotDoses.firstOrNull()?.scheduledEpochMillis
            ?: ScheduleCalculator.scheduledEpochForDateAndTime(today.toString(), earliestTime, zoneId)
        val isOverdue =
          slotDoses.any { item ->
            val effectiveDueMillis = item.log?.snoozedUntilEpochMillis ?: item.scheduledEpochMillis
            nowMillis > effectiveDueMillis + AdherenceCalendarCalculator.OVERDUE_GRACE_MILLIS
          }
        val headerLabel =
          if (isOverdue) {
            "Overdue • $earliestTime"
          } else {
            "Next Reminder • $earliestTime"
          }
        return NextDueTimeSlotGroup(
          scheduledDate = today.toString(),
          scheduledTime = earliestTime,
          scheduledTimeMillis = slotScheduledMillis,
          headerLabel = headerLabel,
          isTomorrow = false,
          isAllDoneToday = false,
          isOverdue = isOverdue,
          doses = slotDoses,
        )
      }

      val tomorrow = today.plusDays(1)
      val tomorrowSchedule =
        ScheduleCalculator.buildTodaySchedule(
          medications = activeMedications,
          logsForToday = logsTomorrow,
          today = tomorrow,
          zoneId = zoneId,
        )
      val tomorrowPending = tomorrowSchedule.filter { !it.isCompletedOrSkipped }
      val tomorrowGrouped = TodayDashboardData.groupScheduledDosesByTime(tomorrowPending)
      if (tomorrowGrouped.isNotEmpty()) {
        val (earliestTomorrowTime, tomorrowSlotDoses) = tomorrowGrouped.entries.first()
        val tomorrowScheduledMillis =
          tomorrowSlotDoses.firstOrNull()?.scheduledEpochMillis
            ?: ScheduleCalculator.scheduledEpochForDateAndTime(
              tomorrow.toString(),
              earliestTomorrowTime,
              zoneId,
            )
        return NextDueTimeSlotGroup(
          scheduledDate = tomorrow.toString(),
          scheduledTime = earliestTomorrowTime,
          scheduledTimeMillis = tomorrowScheduledMillis,
          headerLabel = "Tomorrow • $earliestTomorrowTime",
          isTomorrow = true,
          isAllDoneToday = true,
          isOverdue = false,
          doses = tomorrowSlotDoses,
        )
      }

      return null
    }
  }
}
