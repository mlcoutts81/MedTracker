package com.coutts.medtracker

import android.content.Intent
import com.coutts.medtracker.alarm.BootAndTimeChangeReceiver
import com.coutts.medtracker.alarm.NotificationHelper
import com.coutts.medtracker.data.NextDueTimeSlotGroup
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.model.ScheduledDoseItem
import com.coutts.medtracker.domain.AdherenceCalendarCalculator
import com.coutts.medtracker.domain.CalendarTakenDoseItem
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.tile.QuickSettingsTilePresentation
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import com.coutts.medtracker.widget.UpNextWidgetState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemDateTimeFormatterTest {

  private val sampleWednesday = LocalDate.of(2026, 12, 2)
  private val sampleDecember = YearMonth.of(2026, 12)

  @Test
  fun ukLocale_24HourTrue_formats24hClockUkDayFirstDatesAndMondayWeekStart() {
    val formatter = SystemDateTimeFormatter(locale = Locale.UK, is24Hour = true)

    assertEquals("16:00", formatter.formatTime("16:00"))
    assertEquals("08:00", formatter.formatTime("08:00"))
    assertEquals("16:00", formatter.formatTime(LocalTime.of(16, 0)))

    assertEquals("Wednesday, 2 December", formatter.formatHeaderDate(sampleWednesday))
    assertEquals("Wednesday, 2 December 2026", formatter.formatFullDate(sampleWednesday))
    assertEquals("December 2026", formatter.formatMonthYear(sampleDecember))

    assertEquals(DayOfWeek.MONDAY, formatter.firstDayOfWeek)
    assertEquals(DayOfWeek.MONDAY, formatter.orderedDaysOfWeek().first())
    assertEquals(DayOfWeek.SUNDAY, formatter.orderedDaysOfWeek().last())
    assertEquals("Mon", formatter.weekdayShortHeaders().first())
  }

  @Test
  fun ukLocale_24HourFalse_formats12hClockWhileKeepingUkDateOrderAndMondayWeekStart() {
    val formatter = SystemDateTimeFormatter(locale = Locale.UK, is24Hour = false)

    val afternoon = formatter.formatTime("16:00")
    assertTrue(
      "Expected '4:00 pm' or '4:00 PM' for UK 12h clock, got '$afternoon'",
      afternoon.equals("4:00 pm", ignoreCase = true),
    )

    val morning = formatter.formatTime("08:00")
    assertTrue(
      "Expected '8:00 am' or '8:00 AM' for UK 12h clock, got '$morning'",
      morning.equals("8:00 am", ignoreCase = true),
    )

    assertEquals("Wednesday, 2 December", formatter.formatHeaderDate(sampleWednesday))
    assertEquals("Wednesday, 2 December 2026", formatter.formatFullDate(sampleWednesday))
    assertEquals("December 2026", formatter.formatMonthYear(sampleDecember))
    assertEquals(DayOfWeek.MONDAY, formatter.firstDayOfWeek)
  }

  @Test
  fun usLocale_24HourFalse_formats12hClockUsMonthFirstDatesAndSundayWeekStart() {
    val formatter = SystemDateTimeFormatter(locale = Locale.US, is24Hour = false)

    assertEquals("4:00 PM", formatter.formatTime("16:00"))
    assertEquals("8:00 AM", formatter.formatTime("08:00"))
    assertEquals("12:00 PM", formatter.formatTime("12:00"))
    assertEquals("8:00 PM", formatter.formatTime("20:00"))

    assertEquals("Wednesday, December 2", formatter.formatHeaderDate(sampleWednesday))
    assertEquals("Wednesday, December 2, 2026", formatter.formatFullDate(sampleWednesday))
    assertEquals("December 2026", formatter.formatMonthYear(sampleDecember))

    assertEquals(DayOfWeek.SUNDAY, formatter.firstDayOfWeek)
    assertEquals(DayOfWeek.SUNDAY, formatter.orderedDaysOfWeek().first())
    assertEquals(DayOfWeek.SATURDAY, formatter.orderedDaysOfWeek().last())
    assertEquals("Sun", formatter.weekdayShortHeaders().first())
  }

  @Test
  fun localizedCalendarGrid_andTakenIntakeSummary_respectSystemLocaleAndClockFormat() {
    // 1 November 2026 is a Sunday: US grid starts immediately at index 0; UK Monday-first pads 6 cells.
    val november2026 = YearMonth.of(2026, 11)
    val usGrid = AdherenceCalendarCalculator.buildLocalizedMonthGrid(november2026, Locale.US)
    val ukGrid = AdherenceCalendarCalculator.buildLocalizedMonthGrid(november2026, Locale.UK)

    assertEquals(LocalDate.of(2026, 11, 1), usGrid[0])
    assertEquals(6, ukGrid.takeWhile { it == null }.size)
    assertEquals(LocalDate.of(2026, 11, 1), ukGrid[6])

    val utc = ZoneOffset.UTC
    val scheduledMillis = ZonedDateTime.of(2026, 12, 2, 16, 0, 0, 0, utc).toInstant().toEpochMilli()
    val takenLateMillis = ZonedDateTime.of(2026, 12, 2, 17, 15, 0, 0, utc).toInstant().toEpochMilli()

    val item =
      CalendarTakenDoseItem(
        medication = null,
        medicationName = "Vitamin D3",
        dosage = "1000 IU",
        scheduledDate = "2026-12-02",
        scheduledTime = "16:00",
        scheduledEpochMillis = scheduledMillis,
        actionAtEpochMillis = takenLateMillis,
        isPrn = false,
      )

    val uk24Formatter = SystemDateTimeFormatter(Locale.UK, is24Hour = true)
    val us12Formatter = SystemDateTimeFormatter(Locale.US, is24Hour = false)

    assertEquals(
      "Scheduled 16:00 • Taken at 17:15",
      item.intakeSummary(zoneId = utc, formatter = uk24Formatter),
    )
    assertEquals(
      "Scheduled 4:00 PM • Taken at 5:15 PM",
      item.intakeSummary(zoneId = utc, formatter = us12Formatter),
    )
  }

  @Test
  fun externalSurfaces_formatDisplayTimesIn12hOr24hWhilePreservingCanonicalStorageKeys() {
    val utc = ZoneOffset.UTC
    val dueMillis = ZonedDateTime.of(2026, 12, 2, 16, 0, 0, 0, utc).toInstant().toEpochMilli()
    val med =
      MedicationEntity(
        id = 42L,
        name = "Magnesium Glycinate",
        dosage = "400mg",
        frequencyType = FrequencyType.TWICE_DAILY,
        scheduledTimesCsv = "08:00,16:00",
        remainingPillCount = 60,
        lowStockThreshold = 10,
        instructionNote = "With dinner",
      )
    val doseItem =
      ScheduledDoseItem(
        medication = med,
        scheduledDate = "2026-12-02",
        scheduledTime = "16:00",
        scheduledEpochMillis = dueMillis,
        log = null,
      )
    val slotGroup =
      NextDueTimeSlotGroup(
        scheduledDate = "2026-12-02",
        scheduledTime = "16:00",
        scheduledTimeMillis = dueMillis,
        headerLabel = "UP NEXT",
        isTomorrow = false,
        isAllDoneToday = false,
        isOverdue = false,
        doses = listOf(doseItem),
      )

    val us12Formatter = SystemDateTimeFormatter(Locale.US, is24Hour = false)
    val uk24Formatter = SystemDateTimeFormatter(Locale.UK, is24Hour = true)

    // 1. Glance Home-Screen Widget: display timeText is localized, action parameter scheduledTime stays canonical "16:00"
    val widgetState12h = UpNextWidgetState.fromTimeSlotGroup(slotGroup, formatter = us12Formatter)
    val widgetState24h = UpNextWidgetState.fromTimeSlotGroup(slotGroup, formatter = uk24Formatter)
    assertEquals("4:00 PM", widgetState12h.timeText)
    assertEquals("16:00", widgetState12h.scheduledTime)
    assertEquals("2026-12-02", widgetState12h.scheduledDate)
    assertEquals("16:00", widgetState24h.timeText)
    assertEquals("08:00,16:00", med.scheduledTimesCsv)

    // 2. Quick Settings Tile
    val tile12h = QuickSettingsTilePresentation.fromSlotGroup(slotGroup, formatter = us12Formatter)
    assertEquals("Next • 4:00 PM", tile12h.label)

    // 3. Reminder Notification (Phone + Wear OS WearableExtender content)
    val notif12h =
      NotificationHelper.buildTimeSlotNotificationContent(
        pendingMedications = listOf(med),
        scheduledDate = "2026-12-02",
        scheduledTime = "16:00",
        formatter = us12Formatter,
      )
    assertEquals("4:00 PM • With dinner", notif12h.collapsedText)
    assertEquals(
      NotificationHelper.slotNotificationIdFor("2026-12-02", "16:00"),
      notif12h.notificationId,
    )

    // 4. Android 16 ProgressStyle Live Update metric value
    assertEquals(
      "4:00 PM",
      LiveDoseNotificationManager.formatScheduledMetricValue(
        scheduledTimeMillis = dueMillis,
        nowMillis = dueMillis - 600_000L,
        zoneId = utc,
        formatter = us12Formatter,
      ),
    )
    assertEquals(
      "OVERDUE",
      LiveDoseNotificationManager.formatScheduledMetricValue(
        scheduledTimeMillis = dueMillis,
        nowMillis = dueMillis + 60_000L,
        zoneId = utc,
        formatter = us12Formatter,
      ),
    )

    // 5. System broadcast support for live refresh on time/timezone/locale toggle
    assertTrue(BootAndTimeChangeReceiver.isSupportedSystemAction(Intent.ACTION_TIME_CHANGED))
    assertTrue(BootAndTimeChangeReceiver.isSupportedSystemAction(Intent.ACTION_TIMEZONE_CHANGED))
    assertTrue(BootAndTimeChangeReceiver.isSupportedSystemAction(Intent.ACTION_LOCALE_CHANGED))
  }
}
