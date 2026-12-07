package com.coutts.medtracker.data.schedule

import com.coutts.medtracker.data.model.DoseLogEntity
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.model.TodayDoseItem
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object ScheduleCalculator {
  private val TIME_24H_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

  fun parseTimeOrNull(time24h: String): LocalTime? {
    return runCatching { LocalTime.parse(time24h.trim(), TIME_24H_FORMATTER) }.getOrNull()
  }

  fun formatLocalTime24h(hour: Int, minute: Int): String {
    return String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
  }

  fun formatTimeDisplay(
    time24h: String,
    formatter: SystemDateTimeFormatter = SystemDateTimeFormatter(),
  ): String {
    return formatter.formatTime(time24h)
  }

  fun formatEpochTimeDisplay(
    epochMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
    formatter: SystemDateTimeFormatter = SystemDateTimeFormatter(),
  ): String {
    return formatter.formatEpochTime(epochMillis, zoneId)
  }

  fun formatDateHeading(
    date: LocalDate,
    formatter: SystemDateTimeFormatter = SystemDateTimeFormatter(),
  ): String {
    return formatter.formatHeaderDate(date)
  }

  fun scheduledEpochForDateAndTime(
    dateString: String,
    time24h: String,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Long {
    val localDate = runCatching { LocalDate.parse(dateString) }.getOrElse { LocalDate.now(zoneId) }
    val localTime = parseTimeOrNull(time24h) ?: LocalTime.of(8, 0)
    return ZonedDateTime.of(localDate, localTime, zoneId).toInstant().toEpochMilli()
  }

  /**
   * Computes the exact next epoch millis strictly after [now] when [medication] should trigger for [time24h].
   * Returns null if the medication is inactive, PRN, has invalid time, or has zero active days selected.
   */
  fun computeNextTriggerMillis(
    medication: MedicationEntity,
    time24h: String,
    now: ZonedDateTime = ZonedDateTime.now(),
  ): Long? {
    if (!medication.isActive) return null
    val targetTime = parseTimeOrNull(time24h) ?: return null

    for (dayOffset in 0..7) {
      val candidateDate = now.toLocalDate().plusDays(dayOffset.toLong())
      if (!medication.isScheduledForDay(candidateDate.dayOfWeek)) continue

      val candidateDateTime = ZonedDateTime.of(candidateDate, targetTime, now.zone)
      if (candidateDateTime.isAfter(now)) {
        return candidateDateTime.toInstant().toEpochMilli()
      }
    }
    return null
  }

  fun buildTodaySchedule(
    medications: List<MedicationEntity>,
    logsForToday: List<DoseLogEntity>,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): List<TodayDoseItem> {
    val todayString = today.toString()
    val logLookup = logsForToday.associateBy { "${it.medicationId}|${it.scheduledTime}" }

    val items = mutableListOf<TodayDoseItem>()
    for (medication in medications) {
      if (!medication.isScheduledForDay(today.dayOfWeek)) continue
      for (timeSlot in medication.scheduledTimes) {
        val scheduledMillis = scheduledEpochForDateAndTime(todayString, timeSlot, zoneId)
        val matchingLog = logLookup["${medication.id}|$timeSlot"]
        items.add(
          TodayDoseItem(
            medication = medication,
            scheduledDate = todayString,
            scheduledTime = timeSlot,
            scheduledEpochMillis = scheduledMillis,
            log = matchingLog,
          ),
        )
      }
    }

    return items.sortedWith(
      compareBy<TodayDoseItem> { it.scheduledTime }
        .thenBy { it.medication.name.lowercase(Locale.ROOT) },
    )
  }
}
