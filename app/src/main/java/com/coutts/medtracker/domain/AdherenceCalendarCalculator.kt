package com.coutts.medtracker.domain

import com.coutts.medtracker.data.MedicationRepository
import com.coutts.medtracker.data.model.DoseLogEntity
import com.coutts.medtracker.data.model.DoseStatus
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.schedule.ScheduleCalculator
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.abs

enum class DoseIntakeTimeChoice {
  TAKEN_ON_TIME,
  TAKEN_NOW,
}

enum class DayAdherenceStatus {
  ALL_TAKEN,
  HAS_MISSED_OR_SKIPPED,
  NONE,
}

data class CalendarMissedDoseItem(
  val medication: MedicationEntity,
  val scheduledDate: String,
  val scheduledTime: String,
  val scheduledEpochMillis: Long,
  val isSkipped: Boolean,
)

data class CalendarTakenDoseItem(
  val medication: MedicationEntity?,
  val medicationName: String,
  val dosage: String,
  val scheduledDate: String,
  val scheduledTime: String,
  val scheduledEpochMillis: Long,
  val actionAtEpochMillis: Long,
  val isPrn: Boolean,
) {
  fun intakeSummary(
    zoneId: ZoneId = ZoneId.systemDefault(),
    formatter: SystemDateTimeFormatter = SystemDateTimeFormatter(Locale.UK, is24Hour = true),
  ): String {
    val loggedClock24h = AdherenceCalendarCalculator.formatClock24h(actionAtEpochMillis, zoneId)
    val loggedDisplay = formatter.formatEpochTime(actionAtEpochMillis, zoneId)
    if (isPrn) {
      return "As-needed (PRN) • Taken at $loggedDisplay"
    }
    val scheduledDisplay = formatter.formatTime(scheduledTime)
    val isOnTime =
      abs(actionAtEpochMillis - scheduledEpochMillis) <= 5L * 60_000L ||
        (loggedClock24h == scheduledTime &&
          Instant.ofEpochMilli(actionAtEpochMillis).atZone(zoneId).toLocalDate().toString() ==
            scheduledDate)
    return if (isOnTime) {
      "Scheduled $scheduledDisplay • Taken on time"
    } else {
      "Scheduled $scheduledDisplay • Taken at $loggedDisplay"
    }
  }
}

data class DayAdherenceReport(
  val date: LocalDate,
  val status: DayAdherenceStatus,
  val totalScheduledCount: Int,
  val takenScheduledCount: Int,
  val missedOrSkippedCount: Int,
  val missedDoses: List<CalendarMissedDoseItem>,
  val takenDoses: List<CalendarTakenDoseItem>,
)

object AdherenceCalendarCalculator {
  const val OVERDUE_GRACE_MILLIS: Long = 15L * 60_000L
  private val CLOCK_24H_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", Locale.US)

  fun formatClock24h(
    epochMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): String {
    return Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(CLOCK_24H_FORMATTER)
  }

  fun isDoseOverdueOrRetroactive(
    scheduledEpochMillis: Long,
    scheduledDate: String,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Boolean {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    val parsedDate = runCatching { LocalDate.parse(scheduledDate) }.getOrNull()
    if (parsedDate != null && parsedDate.isBefore(today)) {
      return true
    }
    return nowMillis > scheduledEpochMillis + OVERDUE_GRACE_MILLIS
  }

  /**
   * Builds a week calendar cell list (`null` for leading/trailing padding cells) starting on
   * [firstDayOfWeek] (e.g., [DayOfWeek.MONDAY] in UK/Europe or [DayOfWeek.SUNDAY] in US/Canada).
   */
  fun buildMonthGrid(
    yearMonth: YearMonth,
    firstDayOfWeek: DayOfWeek,
  ): List<LocalDate?> {
    val firstDay = yearMonth.atDay(1)
    val leadingBlanks = (firstDay.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    val totalDays = yearMonth.lengthOfMonth()
    val rawCount = leadingBlanks + totalDays
    val trailingBlanks = (7 - (rawCount % 7)) % 7

    return buildList(rawCount + trailingBlanks) {
      repeat(leadingBlanks) { add(null) }
      for (day in 1..totalDays) {
        add(yearMonth.atDay(day))
      }
      repeat(trailingBlanks) { add(null) }
    }
  }

  /**
   * Builds a localized month calendar cell list using `WeekFields.of(locale).firstDayOfWeek`.
   */
  fun buildLocalizedMonthGrid(
    yearMonth: YearMonth,
    locale: Locale = Locale.getDefault(),
  ): List<LocalDate?> {
    return buildMonthGrid(yearMonth, WeekFields.of(locale).firstDayOfWeek)
  }

  /**
   * Builds a Monday-first week calendar cell list (`null` for leading/trailing padding cells).
   */
  fun buildMondayFirstMonthGrid(yearMonth: YearMonth): List<LocalDate?> {
    return buildMonthGrid(yearMonth, DayOfWeek.MONDAY)
  }

  fun evaluateMonth(
    yearMonth: YearMonth,
    medications: List<MedicationEntity>,
    logsInMonth: List<DoseLogEntity>,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Map<LocalDate, DayAdherenceReport> {
    val logsByDate = logsInMonth.groupBy { it.scheduledDate }
    val result = linkedMapOf<LocalDate, DayAdherenceReport>()
    for (day in 1..yearMonth.lengthOfMonth()) {
      val date = yearMonth.atDay(day)
      result[date] =
        evaluateDate(
          date = date,
          medications = medications,
          logsForDate = logsByDate[date.toString()].orEmpty(),
          nowMillis = nowMillis,
          zoneId = zoneId,
        )
    }
    return result
  }

  fun evaluateDate(
    date: LocalDate,
    medications: List<MedicationEntity>,
    logsForDate: List<DoseLogEntity>,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): DayAdherenceReport {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    if (date.isAfter(today)) {
      return DayAdherenceReport(
        date = date,
        status = DayAdherenceStatus.NONE,
        totalScheduledCount = 0,
        takenScheduledCount = 0,
        missedOrSkippedCount = 0,
        missedDoses = emptyList(),
        takenDoses = emptyList(),
      )
    }

    val dateStr = date.toString()
    val medById = medications.associateBy { it.id }
    val scheduledLogLookup =
      logsForDate
        .filterNot { it.scheduledTime.startsWith(MedicationRepository.PRN_PREFIX) }
        .associateBy { "${it.medicationId}|${it.scheduledTime}" }

    var totalScheduled = 0
    var takenScheduled = 0
    var missedOrSkipped = 0
    val missedList = mutableListOf<CalendarMissedDoseItem>()
    val takenList = mutableListOf<CalendarTakenDoseItem>()

    val sortedMeds =
      medications.sortedWith(
        compareBy<MedicationEntity> { it.name.lowercase(Locale.ROOT) }.thenBy { it.id },
      )

    for (med in sortedMeds) {
      if (!med.isActive || med.frequencyType == FrequencyType.AS_NEEDED) continue
      if (!med.isScheduledForDay(date.dayOfWeek)) continue

      val createdMillis = med.effectiveCreatedAtMillis()
      val createdDate =
        if (createdMillis > 0L) {
          Instant.ofEpochMilli(createdMillis).atZone(zoneId).toLocalDate()
        } else {
          LocalDate.MIN
        }

      for (slot in med.scheduledTimes) {
        val explicitLog = scheduledLogLookup["${med.id}|$slot"]
        // Never falsely report missed doses for calendar dates strictly before medication creation
        if (date.isBefore(createdDate) && explicitLog == null) {
          continue
        }

        totalScheduled++
        val scheduledMillis =
          explicitLog?.scheduledEpochMillis
            ?: ScheduleCalculator.scheduledEpochForDateAndTime(dateStr, slot, zoneId)

        when (explicitLog?.status) {
          DoseStatus.TAKEN -> {
            takenScheduled++
            takenList.add(
              CalendarTakenDoseItem(
                medication = med,
                medicationName = med.name,
                dosage = med.dosage,
                scheduledDate = dateStr,
                scheduledTime = slot,
                scheduledEpochMillis = scheduledMillis,
                actionAtEpochMillis = explicitLog.actionAtEpochMillis,
                isPrn = false,
              ),
            )
          }
          DoseStatus.SKIPPED -> {
            missedOrSkipped++
            missedList.add(
              CalendarMissedDoseItem(
                medication = med,
                scheduledDate = dateStr,
                scheduledTime = slot,
                scheduledEpochMillis = scheduledMillis,
                isSkipped = true,
              ),
            )
          }
          else -> {
            val effectiveDueMillis = explicitLog?.snoozedUntilEpochMillis ?: scheduledMillis
            val isMissedNow =
              date.isBefore(today) || nowMillis > effectiveDueMillis + OVERDUE_GRACE_MILLIS
            if (isMissedNow) {
              missedOrSkipped++
              missedList.add(
                CalendarMissedDoseItem(
                  medication = med,
                  scheduledDate = dateStr,
                  scheduledTime = slot,
                  scheduledEpochMillis = scheduledMillis,
                  isSkipped = false,
                ),
              )
            }
          }
        }
      }
    }

    // Include PRN doses logged on this date under Taken Doses
    val prnTakenLogs =
      logsForDate.filter {
        it.status == DoseStatus.TAKEN && it.scheduledTime.startsWith(MedicationRepository.PRN_PREFIX)
      }
    for (prnLog in prnTakenLogs) {
      val med = medById[prnLog.medicationId]
      takenList.add(
        CalendarTakenDoseItem(
          medication = med,
          medicationName = med?.name ?: "Medication",
          dosage = med?.dosage.orEmpty(),
          scheduledDate = dateStr,
          scheduledTime = prnLog.scheduledTime,
          scheduledEpochMillis = prnLog.scheduledEpochMillis,
          actionAtEpochMillis = prnLog.actionAtEpochMillis,
          isPrn = true,
        ),
      )
    }

    val sortedMissed =
      missedList.sortedWith(
        compareBy<CalendarMissedDoseItem> { it.scheduledTime }
          .thenBy { it.medication.name.lowercase(Locale.ROOT) },
      )
    val sortedTaken =
      takenList.sortedWith(
        compareBy<CalendarTakenDoseItem> { it.isPrn }
          .thenBy { if (it.isPrn) "" else it.scheduledTime }
          .thenBy { it.actionAtEpochMillis },
      )

    val dayStatus =
      when {
        missedOrSkipped > 0 -> DayAdherenceStatus.HAS_MISSED_OR_SKIPPED
        totalScheduled > 0 && takenScheduled == totalScheduled -> DayAdherenceStatus.ALL_TAKEN
        else -> DayAdherenceStatus.NONE
      }

    return DayAdherenceReport(
      date = date,
      status = dayStatus,
      totalScheduledCount = totalScheduled,
      takenScheduledCount = takenScheduled,
      missedOrSkippedCount = missedOrSkipped,
      missedDoses = sortedMissed,
      takenDoses = sortedTaken,
    )
  }
}
