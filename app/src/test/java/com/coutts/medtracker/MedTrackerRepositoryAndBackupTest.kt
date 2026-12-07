package com.coutts.medtracker

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.coutts.medtracker.alarm.ReminderSchedulerContract
import com.coutts.medtracker.data.MedicationRepository
import com.coutts.medtracker.data.UndoDoseTarget
import com.coutts.medtracker.data.backup.ImportMode
import com.coutts.medtracker.data.csv.MedicationCsvManager
import com.coutts.medtracker.data.local.DoseLogDao
import com.coutts.medtracker.data.local.MedicationDao
import com.coutts.medtracker.data.model.DoseLogEntity
import com.coutts.medtracker.data.model.DoseStatus
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.Medication
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.data.schedule.ScheduleCalculator
import com.coutts.medtracker.domain.AdherenceCalendarCalculator
import com.coutts.medtracker.domain.DayAdherenceStatus
import com.coutts.medtracker.domain.DoseIntakeTimeChoice
import com.coutts.medtracker.domain.PrnSafetyEvaluator
import com.coutts.medtracker.domain.ScheduleTimeGenerator
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.notifications.LiveUpdateControllerContract
import com.coutts.medtracker.notifications.RefillAlertControllerContract
import com.coutts.medtracker.notifications.RefillAlertManager
import com.coutts.medtracker.shortcuts.DynamicShortcutHelper
import com.coutts.medtracker.shortcuts.ShortcutSyncContract
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.ui.components.MedicationTypeIcons
import com.coutts.medtracker.ui.inventory.shouldShowLowStockWarning
import com.coutts.medtracker.ui.navigation.MedTrackerDestination
import com.coutts.medtracker.ui.settings.AppThemeMode
import com.coutts.medtracker.ui.settings.ThemePreferencesRepository
import com.coutts.medtracker.ui.theme.GoogleSansFlexFamily
import com.coutts.medtracker.ui.theme.Typography
import com.coutts.medtracker.ui.theme.withPureOledBlack
import com.coutts.medtracker.widget.PolygonBitmapRenderer
import com.coutts.medtracker.widget.UpNextWidgetState
import com.coutts.medtracker.widget.WidgetBackgroundStyle
import com.coutts.medtracker.widget.WidgetRefresherContract
import com.coutts.medtracker.widget.WidgetShapePreset
import com.coutts.medtracker.widget.WidgetSizeTier
import com.coutts.medtracker.widget.WidgetStyleConfig
import com.coutts.medtracker.widget.computeSafeContentPadding
import com.coutts.medtracker.widget.resolveWidgetSizeTier
import java.io.File
import java.nio.file.Files
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MedTrackerRepositoryAndBackupTest {

  private lateinit var medicationDao: InMemoryMedicationDao
  private lateinit var doseLogDao: InMemoryDoseLogDao
  private lateinit var fakeScheduler: FakeReminderScheduler
  private lateinit var fakeLiveUpdates: FakeLiveUpdateController
  private lateinit var fakeRefillAlerts: FakeRefillAlertController
  private var widgetRefreshCount: Int = 0
  private var lastSyncedShortcutMedications: List<Medication> = emptyList()
  private var shortcutSyncCount: Int = 0
  private lateinit var repository: MedicationRepository

  @Before
  fun setUp() {
    medicationDao = InMemoryMedicationDao()
    doseLogDao = InMemoryDoseLogDao()
    fakeScheduler = FakeReminderScheduler()
    fakeLiveUpdates = FakeLiveUpdateController()
    fakeRefillAlerts = FakeRefillAlertController()
    widgetRefreshCount = 0
    lastSyncedShortcutMedications = emptyList()
    shortcutSyncCount = 0
    repository =
      MedicationRepository(
        medicationDao = medicationDao,
        doseLogDao = doseLogDao,
        alarmScheduler = fakeScheduler,
        liveUpdateController = fakeLiveUpdates,
        refillAlertController = fakeRefillAlerts,
        widgetRefresher = WidgetRefresherContract { widgetRefreshCount++ },
        shortcutSyncer =
          ShortcutSyncContract { meds ->
            shortcutSyncCount++
            lastSyncedShortcutMedications = meds
          },
      )
  }

  @Test
  fun scheduleTimeGenerator_generatesWakingDefaults_preservesCustomizedTimes_andFormatsPrescriptionSummary() = runTest {
    assertEquals(listOf("08:00"), ScheduleTimeGenerator.defaultTimesForCount(1))
    assertEquals(listOf("08:00", "20:00"), ScheduleTimeGenerator.defaultTimesForCount(2))
    assertEquals(listOf("08:00", "14:00", "20:00"), ScheduleTimeGenerator.defaultTimesForCount(3))
    assertEquals(listOf("08:00", "12:00", "16:00", "20:00"), ScheduleTimeGenerator.defaultTimesForCount(4))
    assertEquals(listOf("08:00", "11:30", "15:00", "18:30", "22:00"), ScheduleTimeGenerator.defaultTimesForCount(5))

    // Clamped to 1..12 with 15-minute waking-hour rounding
    assertEquals(1, ScheduleTimeGenerator.clampTimesDaily(0))
    assertEquals(12, ScheduleTimeGenerator.clampTimesDaily(25))
    val twelveSlots = ScheduleTimeGenerator.defaultTimesForCount(12)
    assertEquals(12, twelveSlots.distinct().size)
    assertEquals("08:00", twelveSlots.first())
    assertEquals("22:00", twelveSlots.last())

    // Stepping untouched 3x -> 4x switches cleanly to 08:00, 12:00, 16:00, 20:00
    val steppedTo4 =
      ScheduleTimeGenerator.resizeScheduleTimes(
        currentTimes = listOf("08:00", "14:00", "20:00"),
        targetCount = 4,
      )
    assertEquals(listOf("08:00", "12:00", "16:00", "20:00"), steppedTo4)

    // Customizing earlier times and increasing/decreasing preserves customized entries
    val customized2 = listOf("07:30", "13:15")
    val expandedTo3 = ScheduleTimeGenerator.resizeScheduleTimes(customized2, targetCount = 3)
    assertEquals(3, expandedTo3.size)
    assertEquals("07:30", expandedTo3[0])
    assertEquals("13:15", expandedTo3[1])

    val trimmedBackTo2 = ScheduleTimeGenerator.resizeScheduleTimes(expandedTo3, targetCount = 2)
    assertEquals(listOf("07:30", "13:15"), trimmedBackTo2)

    // Verify natural UK prescription display copy and alarm/widget sync on save
    val onceDailyMed =
      MedicationEntity(
        name = "Amlodipine",
        dosage = "5 mg",
        scheduledTimesCsv = "08:00",
        remainingPillCount = 28,
      )
    assertEquals("Once daily", onceDailyMed.frequencySummary())

    val fourTimesMed =
      MedicationEntity(
        name = "Flucloxacillin",
        dosage = "500 mg",
        frequencyType = FrequencyType.THREE_TIMES_DAILY,
        scheduledTimesCsv = steppedTo4.joinToString(","),
        remainingPillCount = 28,
      )
    assertEquals("4 times daily", fourTimesMed.frequencySummary())

    val refreshesBeforeSave = widgetRefreshCount
    val savedId = repository.saveMedication(fourTimesMed)
    assertTrue(fakeScheduler.scheduledMedicationIds.contains(savedId))
    assertTrue(widgetRefreshCount > refreshesBeforeSave)
  }

  @Test
  fun prnSafetyEvaluator_enforcesMinIntervalCooldown_andRolling24hMaxDoses() = runTest {
    val zone = ZoneId.of("UTC")
    val baseTime =
      ZonedDateTime.of(LocalDate.of(2026, 11, 18), LocalTime.of(13, 30), zone)
        .toInstant()
        .toEpochMilli()

    val medId =
      repository.saveMedication(
        MedicationEntity(
          name = "Paracetamol",
          dosage = "500 mg",
          frequencyType = FrequencyType.AS_NEEDED,
          remainingPillCount = 32,
          minIntervalHours = 4.0f,
          maxDailyDoses = 4,
        ),
      )
    val med = repository.getMedicationById(medId)!!

    val initialStatus = repository.evaluatePrnSafety(med, nowMillis = baseTime)
    assertTrue(initialStatus.isSafeToTake)
    assertNull(initialStatus.lastTakenMillis)

    repository.logAsNeededDoseTaken(medId, nowMillis = baseTime, zoneId = zone)

    val checkDuringCooldown = baseTime + (105L * 60_000L)
    val cooldownStatus = repository.evaluatePrnSafety(med, nowMillis = checkDuringCooldown)
    assertFalse(cooldownStatus.isSafeToTake)
    assertEquals("2h 15m", PrnSafetyEvaluator.formatDurationHoursMinutes(cooldownStatus.remainingCooldownMillis))
    assertEquals("17:30", PrnSafetyEvaluator.formatClockTime24h(cooldownStatus.nextSafeTimeMillis!!, zone))

    repository.logAsNeededDoseTaken(medId, nowMillis = baseTime + 5L * 3_600_000L, zoneId = zone)
    repository.logAsNeededDoseTaken(medId, nowMillis = baseTime + 10L * 3_600_000L, zoneId = zone)
    repository.logAsNeededDoseTaken(medId, nowMillis = baseTime + 15L * 3_600_000L, zoneId = zone)

    val capReachedStatus = repository.evaluatePrnSafety(med, nowMillis = baseTime + 20L * 3_600_000L)
    assertFalse(capReachedStatus.isSafeToTake)
    assertEquals(4, capReachedStatus.dosesTakenLast24h)
    assertTrue(capReachedStatus.isDailyLimitReached)

    val afterWindowStatus =
      repository.evaluatePrnSafety(med, nowMillis = baseTime + 24L * 3_600_000L + 60_000L)
    assertTrue(afterWindowStatus.isSafeToTake)
    assertEquals(3, afterWindowStatus.dosesTakenLast24h)
  }

  @Test
  fun csvImport_supportsOptionalPrnSafetyColumns_andRemainsCompatibleWithLegacy7ColumnCsv() = runTest {
    val sampleCsv = MedicationCsvManager.generateSampleTemplateCsv()
    val sampleResult = MedicationCsvManager.parseMedicationsCsv(sampleCsv)
    assertEquals(2, sampleResult.validMedications.size)
    if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
      assertEquals(0.0f, sampleResult.validMedications[1].minIntervalHours, 0.001f)
      assertEquals(0, sampleResult.validMedications[1].maxDailyDoses)
    } else {
      assertEquals(6.0f, sampleResult.validMedications[1].minIntervalHours, 0.001f)
      assertEquals(4, sampleResult.validMedications[1].maxDailyDoses)
    }

    val legacy7ColumnCsv =
      """
      name,dosage,instructions,scheduleTimes,stockCount,refillThreshold,isAsNeeded
      Lisinopril,10 mg,"Take morning, with water",08:00,30,5,false
      Metformin,500 mg,"Take with breakfast, dinner",08:00;20:00,60,10,false
      Atorvastatin,20 mg,Before bed,21:30,28,5,false
      Ibuprofen,200 mg,"As needed, after food",,24,4,true
      Levothyroxine,50 mcg,Empty stomach,7:00,90,14,false
      Cetirizine,10 mg,"Spring ""allergy"" relief",09:00,14,3,false
      ,10 mg,Missing name invalid row,08:00,10,5,false
      """.trimIndent()

    val summary = repository.importMedicationsFromCsv(legacy7ColumnCsv)
    assertEquals(6, summary.importedCount)
    assertEquals(1, summary.skippedCount)
  }

  @Test
  fun liveDoseNotification_formatsMetric1TimeOrOverdue_andDismissesOnTakeOrSkip() = runTest {
    val zone = ZoneId.of("UTC")
    val dueZoned = ZonedDateTime.of(LocalDate.of(2026, 11, 18), LocalTime.of(8, 30), zone)
    val dueMillis = dueZoned.toInstant().toEpochMilli()

    assertEquals(
      "08:30",
      LiveDoseNotificationManager.formatScheduledMetricValue(dueMillis, dueMillis - 60_000L, zone),
    )
    assertEquals(
      "OVERDUE",
      LiveDoseNotificationManager.formatScheduledMetricValue(dueMillis, dueMillis + 1_000L, zone),
    )

    val medId =
      repository.saveMedication(
        MedicationEntity(
          name = "Metoprolol",
          dosage = "25 mg",
          frequencyType = FrequencyType.TWICE_DAILY,
          scheduledTimesCsv = "08:30,20:30",
          remainingPillCount = 30,
        ),
      )

    repository.syncActiveLiveUpdates(nowMillis = dueMillis - 15L * 60_000L, zoneId = zone)
    assertTrue(fakeLiveUpdates.isLiveDoseVisible)

    repository.markDoseSkipped(medId, "2026-11-18", "08:30", nowMillis = dueMillis - 10L * 60_000L, zoneId = zone)
    assertFalse(fakeLiveUpdates.isLiveDoseVisible)
  }

  @Test
  fun refillAlertManager_firesOnThresholdCrossingAndZero_andDismissesOnRestock() = runTest {
    val medId =
      repository.saveMedication(
        MedicationEntity(
          name = "Eliquis",
          dosage = "5 mg",
          frequencyType = FrequencyType.TWICE_DAILY,
          scheduledTimesCsv = "08:00,20:00",
          remainingPillCount = 6,
          lowStockThreshold = 5,
        ),
      )

    repository.markDoseTaken(medId, "2026-11-18", "08:00", nowMillis = 1_700_000_000_000L)
    assertEquals(1, fakeRefillAlerts.firedAlerts.size)

    repository.refillMedication(medId, addedPills = 30)
    assertEquals(35, repository.getMedicationById(medId)?.stockCount)
    assertTrue(fakeRefillAlerts.dismissedMedicationIds.contains(medId))
  }

  @Test
  fun dynamicShortcutSelection_respectsMaxMinusOne_andPrioritizesScheduledBeforePrn() {
    val meds =
      listOf(
        MedicationEntity(
          id = 1L,
          name = "Ibuprofen",
          dosage = "200 mg",
          frequencyType = FrequencyType.AS_NEEDED,
          remainingPillCount = 20,
          isActive = true,
        ),
        MedicationEntity(
          id = 4L,
          name = "Lisinopril",
          dosage = "10 mg",
          frequencyType = FrequencyType.ONCE_DAILY,
          scheduledTimesCsv = "08:00",
          remainingPillCount = 30,
          isActive = true,
        ),
      )

    val selected = DynamicShortcutHelper.selectMedicationsForShortcuts(meds, maxShortcutCountPerActivity = 4)
    assertEquals(listOf("Lisinopril", "Ibuprofen"), selected.map { it.name })
  }

  @Test
  fun scheduleCalculator_computesNextTriggerAcrossSpecificDaysMask() {
    val zone = ZoneId.of("UTC")
    val fridayOnlyMed =
      MedicationEntity(
        id = 7L,
        name = "Vitamin D",
        dosage = "5000 IU",
        frequencyType = FrequencyType.SPECIFIC_DAYS,
        scheduledTimesCsv = "09:30",
        daysOfWeekMask = MedicationEntity.dayBit(DayOfWeek.FRIDAY),
        remainingPillCount = 12,
      )
    val wednesdayMorning =
      ZonedDateTime.of(LocalDate.of(2026, 11, 18), LocalTime.of(10, 0), zone)

    val nextMillis =
      ScheduleCalculator.computeNextTriggerMillis(
        medication = fridayOnlyMed,
        time24h = "09:30",
        now = wednesdayMorning,
      )
    val expectedFriday =
      ZonedDateTime.of(LocalDate.of(2026, 11, 20), LocalTime.of(9, 30), zone)
        .toInstant()
        .toEpochMilli()

    assertEquals(expectedFriday, nextMillis)
  }

  @Test
  fun backupJsonRoundTrip_restoresMedicationsWithPrnLimitsAndLogs() = runTest {
    val id =
      repository.saveMedication(
        MedicationEntity(
          name = "Paracetamol",
          dosage = "500 mg",
          frequencyType = FrequencyType.AS_NEEDED,
          remainingPillCount = 28,
          minIntervalHours = 4.0f,
          maxDailyDoses = 4,
          trackStock = false,
        ),
      )
    repository.logAsNeededDoseTaken(id, nowMillis = 1_700_000_000_000L)
    val json = repository.exportBackupJson()

    // Guarantee stable serialized JSON field keys for cross-version backup compatibility
    assertTrue(json.contains("\"schemaVersion\""))
    assertTrue(json.contains("\"appName\""))
    assertTrue(json.contains("\"exportedAtEpochMillis\""))
    assertTrue(json.contains("\"exportedAtIso\""))
    assertTrue(json.contains("\"medications\""))
    assertTrue(json.contains("\"doseLogs\""))
    assertTrue(json.contains("\"frequencyType\": \"AS_NEEDED\""))
    assertTrue(json.contains("\"unitsPerDose\""))
    assertTrue(json.contains("\"trackStock\": false"))
    assertTrue(json.contains("\"status\": \"TAKEN\""))

    val summary = repository.importBackupJson(json, ImportMode.REPLACE_ALL)
    assertEquals(1, summary.medicationsImported)
    assertEquals(1, summary.doseLogsImported)
    assertFalse(repository.getMedicationById(repository.observeAllMedications().first().single().id)!!.trackStock)
  }

  @Test
  fun typography_appliesGoogleSansFlexToAllFifteenMaterial3Tokens() {
    val allTokens =
      listOf(
        Typography.displayLarge,
        Typography.displayMedium,
        Typography.displaySmall,
        Typography.headlineLarge,
        Typography.headlineMedium,
        Typography.headlineSmall,
        Typography.titleLarge,
        Typography.titleMedium,
        Typography.titleSmall,
        Typography.bodyLarge,
        Typography.bodyMedium,
        Typography.bodySmall,
        Typography.labelLarge,
        Typography.labelMedium,
        Typography.labelSmall,
      )
    assertEquals(15, allTokens.size)
    allTokens.forEach { style ->
      assertEquals(GoogleSansFlexFamily, style.fontFamily)
    }
  }

  @Test
  fun themePreferencesDataStore_persistsModeAndPureBlackOledDefaultingToTrue() = runTest {
    val tempDir = Files.createTempDirectory("medtracker_prefs_test").toFile()
    try {
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = backgroundScope,
          produceFile = { File(tempDir, "theme_test.preferences_pb") },
        )
      val repo = ThemePreferencesRepository(dataStore)

      val initial = repo.themePreferencesFlow.first()
      assertEquals(AppThemeMode.SYSTEM, initial.themeMode)
      assertTrue(initial.pureBlackOled)

      repo.setThemeMode(AppThemeMode.DARK)
      repo.setPureBlackOled(false)

      val updated = repo.themePreferencesFlow.first()
      assertEquals(AppThemeMode.DARK, updated.themeMode)
      assertFalse(updated.pureBlackOled)

      repo.setThemeMode(AppThemeMode.LIGHT)
      repo.setPureBlackOled(true)

      val lightState = repo.themePreferencesFlow.first()
      assertEquals(AppThemeMode.LIGHT, lightState.themeMode)
      assertTrue(lightState.pureBlackOled)
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun pureOledBlackScheme_andFloatingToolbarDestinations_matchExpressiveSpec() {
    val oledScheme = darkColorScheme().withPureOledBlack()
    assertEquals(Color.Black, oledScheme.background)
    assertEquals(Color.Black, oledScheme.surface)

    assertEquals(
      listOf(
        MedTrackerDestination.TODAY,
        MedTrackerDestination.CALENDAR,
        MedTrackerDestination.MEDICATIONS,
      ),
      MedTrackerDestination.entries,
    )
    assertEquals(Icons.Rounded.Today, MedTrackerDestination.TODAY.selectedIcon)
    assertEquals(Icons.Outlined.Today, MedTrackerDestination.TODAY.unselectedIcon)
    assertEquals(Icons.Rounded.CalendarMonth, MedTrackerDestination.CALENDAR.selectedIcon)
    assertEquals(Icons.Outlined.CalendarMonth, MedTrackerDestination.CALENDAR.unselectedIcon)
    assertEquals(Icons.Rounded.Medication, MedTrackerDestination.MEDICATIONS.selectedIcon)
    assertEquals(Icons.Outlined.Medication, MedTrackerDestination.MEDICATIONS.unselectedIcon)
  }

  @Test
  fun todayDashboardGrouping_sortsChronologically_andBatchTakeAllUpdatesStockAlertsLiveUpdatesAndWidget() =
    runTest {
      val today = LocalDate.of(2026, 11, 18)
      val medAId =
        repository.saveMedication(
          MedicationEntity(
            name = "Amlodipine",
            dosage = "5 mg",
            frequencyType = FrequencyType.TWICE_DAILY,
            scheduledTimesCsv = "20:00,08:00",
            remainingPillCount = 6,
            lowStockThreshold = 5,
          ),
        )
      val medBId =
        repository.saveMedication(
          MedicationEntity(
            name = "Metformin",
            dosage = "500 mg",
            frequencyType = FrequencyType.THREE_TIMES_DAILY,
            scheduledTimesCsv = "08:00,12:00,20:00",
            remainingPillCount = 30,
            lowStockThreshold = 5,
          ),
        )
      repository.saveMedication(
        MedicationEntity(
          name = "Ibuprofen",
          dosage = "200 mg",
          frequencyType = FrequencyType.AS_NEEDED,
          remainingPillCount = 20,
        ),
      )

      val dashboard = repository.observeTodayDashboard(date = today).first()
      assertEquals(1, dashboard.asNeededMedications.size)
      assertEquals("Ibuprofen", dashboard.asNeededMedications.single().name)

      val grouped = dashboard.groupedScheduledDoses
      assertEquals(listOf("08:00", "12:00", "20:00"), grouped.keys.toList())
      assertEquals(2, grouped.getValue("08:00").size)
      assertEquals(1, grouped.getValue("12:00").size)
      assertEquals(2, grouped.getValue("20:00").size)

      val refreshesBeforeBatch = widgetRefreshCount
      fakeLiveUpdates.isLiveDoseVisible = true

      val loggedCount =
        repository.markTimeSlotDosesTaken(
          doses = grouped.getValue("08:00"),
          nowMillis = 1_763_452_800_000L,
        )

      assertEquals(2, loggedCount)
      assertEquals(5, repository.getMedicationById(medAId)?.stockCount)
      assertEquals(29, repository.getMedicationById(medBId)?.stockCount)
      assertEquals(1, fakeRefillAlerts.firedAlerts.size)
      assertEquals("Amlodipine", fakeRefillAlerts.firedAlerts.single().name)
      assertTrue(fakeLiveUpdates.dismissLiveDoseCallCount > 0)
      assertTrue(widgetRefreshCount > refreshesBeforeBatch)

      val afterDashboard = repository.observeTodayDashboard(date = today).first()
      assertTrue(afterDashboard.groupedScheduledDoses.getValue("08:00").all { it.isTaken })
      assertTrue(afterDashboard.groupedScheduledDoses.getValue("12:00").none { it.isTaken })
    }

  @Test
  fun exportMedicationsCsv_exportsActiveMedicationsAndOmitsInactiveOnes() = runTest {
    repository.saveMedication(
      MedicationEntity(
        name = "Atorvastatin",
        dosage = "20 mg",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "21:00",
        remainingPillCount = 28,
        lowStockThreshold = 5,
        isActive = true,
      ),
    )
    repository.saveMedication(
      MedicationEntity(
        name = "PausedVitamin",
        dosage = "1000 IU",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "09:00",
        remainingPillCount = 60,
        lowStockThreshold = 10,
        isActive = false,
      ),
    )

    val exportedCsv = repository.exportMedicationsCsv()
    val parsedBack = MedicationCsvManager.parseMedicationsCsv(exportedCsv)
    assertEquals(1, parsedBack.validMedications.size)
    assertEquals("Atorvastatin", parsedBack.validMedications.single().name)
    assertFalse(exportedCsv.contains("PausedVitamin"))
  }

  @Test
  fun overdueChoice_recordsOnTimeVsNow_hidesTakenSlotsFromToday_andSupportsUndo() = runTest {
    val zone = ZoneId.of("UTC")
    val today = LocalDate.of(2026, 11, 18)
    val eightAmMillis =
      ZonedDateTime.of(today, LocalTime.of(8, 0), zone).toInstant().toEpochMilli()
    val nineFortyTwoMillis =
      ZonedDateTime.of(today, LocalTime.of(9, 42), zone).toInstant().toEpochMilli()

    assertFalse(
      AdherenceCalendarCalculator.isDoseOverdueOrRetroactive(
        scheduledEpochMillis = eightAmMillis,
        scheduledDate = "2026-11-18",
        nowMillis = eightAmMillis + 15L * 60_000L,
        zoneId = zone,
      ),
    )
    assertTrue(
      AdherenceCalendarCalculator.isDoseOverdueOrRetroactive(
        scheduledEpochMillis = eightAmMillis,
        scheduledDate = "2026-11-18",
        nowMillis = eightAmMillis + 15L * 60_000L + 1_000L,
        zoneId = zone,
      ),
    )

    val medId =
      repository.saveMedication(
        MedicationEntity(
          name = "Lisinopril",
          dosage = "10 mg",
          frequencyType = FrequencyType.TWICE_DAILY,
          scheduledTimesCsv = "08:00,20:00",
          remainingPillCount = 10,
          lowStockThreshold = 5,
          createdAtMillis = eightAmMillis - 86_400_000L,
        ),
      )

    // Log 08:00 as TAKEN_ON_TIME even though current time is 09:42
    repository.markDoseTaken(
      medicationId = medId,
      scheduledDate = "2026-11-18",
      scheduledTime = "08:00",
      nowMillis = nineFortyTwoMillis,
      intakeChoice = DoseIntakeTimeChoice.TAKEN_ON_TIME,
      zoneId = zone,
    )

    val morningLog = repository.getLogForDose(medId, "2026-11-18", "08:00")!!
    assertEquals(eightAmMillis, morningLog.actionAtEpochMillis)

    // Verify 08:00 vanishes from Today's pendingGroupedScheduledDoses while 20:00 remains
    val midDayDashboard = repository.observeTodayDashboard(date = today, zoneId = zone).first()
    assertEquals(listOf("20:00"), midDayDashboard.pendingGroupedScheduledDoses.keys.toList())
    assertFalse(midDayDashboard.allScheduledCompletedForToday)

    // Log 20:00 as TAKEN_NOW at 21:15
    val nineFifteenPmMillis =
      ZonedDateTime.of(today, LocalTime.of(21, 15), zone).toInstant().toEpochMilli()
    repository.markDoseTaken(
      medicationId = medId,
      scheduledDate = "2026-11-18",
      scheduledTime = "20:00",
      nowMillis = nineFifteenPmMillis,
      intakeChoice = DoseIntakeTimeChoice.TAKEN_NOW,
      zoneId = zone,
    )

    val eveningLog = repository.getLogForDose(medId, "2026-11-18", "20:00")!!
    assertEquals(nineFifteenPmMillis, eveningLog.actionAtEpochMillis)

    val completedDashboard = repository.observeTodayDashboard(date = today, zoneId = zone).first()
    assertTrue(completedDashboard.pendingGroupedScheduledDoses.isEmpty())
    assertTrue(completedDashboard.allScheduledCompletedForToday)

    // Verify Undo restores dose to pending and restores stockCount
    repository.undoMultipleDosesTaken(
      listOf(UndoDoseTarget(medId, "2026-11-18", "20:00")),
    )
    assertEquals(9, repository.getMedicationById(medId)?.stockCount)
    val restoredDashboard = repository.observeTodayDashboard(date = today, zoneId = zone).first()
    assertEquals(listOf("20:00"), restoredDashboard.pendingGroupedScheduledDoses.keys.toList())
  }

  @Test
  fun adherenceCalendar_respectsCreatedAtMillis_computesDailyDots_andFormatsTakenSummaries() =
    runTest {
      val zone = ZoneId.of("UTC")
      val createdDate = LocalDate.of(2026, 11, 15)
      val createdMillis =
        ZonedDateTime.of(createdDate, LocalTime.of(10, 0), zone).toInstant().toEpochMilli()
      val nowMillis =
        ZonedDateTime.of(LocalDate.of(2026, 11, 18), LocalTime.of(12, 0), zone)
          .toInstant()
          .toEpochMilli()

      val medId =
        repository.saveMedication(
          MedicationEntity(
            name = "Ramipril",
            dosage = "5 mg",
            frequencyType = FrequencyType.ONCE_DAILY,
            scheduledTimesCsv = "08:00",
            remainingPillCount = 30,
            createdAtMillis = createdMillis,
          ),
        )

      // Nov 15: taken on time
      repository.markDoseTaken(
        medicationId = medId,
        scheduledDate = "2026-11-15",
        scheduledTime = "08:00",
        nowMillis = createdMillis,
        intakeChoice = DoseIntakeTimeChoice.TAKEN_ON_TIME,
        zoneId = zone,
      )
      // Nov 16: unlogged -> Missed
      // Nov 17: taken late at 09:42
      val nov17LateMillis =
        ZonedDateTime.of(LocalDate.of(2026, 11, 17), LocalTime.of(9, 42), zone)
          .toInstant()
          .toEpochMilli()
      repository.markDoseTaken(
        medicationId = medId,
        scheduledDate = "2026-11-17",
        scheduledTime = "08:00",
        nowMillis = nov17LateMillis,
        intakeChoice = DoseIntakeTimeChoice.TAKEN_NOW,
        zoneId = zone,
      )

      val meds = medicationDao.getAllMedicationsOnce()
      val logs = doseLogDao.getAllLogsOnce()
      val monthReports =
        AdherenceCalendarCalculator.evaluateMonth(
          yearMonth = YearMonth.of(2026, 11),
          medications = meds,
          logsInMonth = logs,
          nowMillis = nowMillis,
          zoneId = zone,
        )

      // Nov 14 (before medication was created): must NOT falsely report missed doses!
      val nov14 = monthReports.getValue(LocalDate.of(2026, 11, 14))
      assertEquals(DayAdherenceStatus.NONE, nov14.status)
      assertTrue(nov14.missedDoses.isEmpty())

      // Nov 15: all taken -> ALL_TAKEN + "Scheduled 08:00 • Taken on time"
      val nov15 = monthReports.getValue(LocalDate.of(2026, 11, 15))
      assertEquals(DayAdherenceStatus.ALL_TAKEN, nov15.status)
      assertEquals(
        "Scheduled 08:00 • Taken on time",
        nov15.takenDoses.single().intakeSummary(zone),
      )

      // Nov 16: unlogged past day -> HAS_MISSED_OR_SKIPPED
      val nov16 = monthReports.getValue(LocalDate.of(2026, 11, 16))
      assertEquals(DayAdherenceStatus.HAS_MISSED_OR_SKIPPED, nov16.status)
      assertEquals(1, nov16.missedDoses.size)

      // Nov 17: taken late -> ALL_TAKEN + "Scheduled 08:00 • Taken at 09:42"
      val nov17 = monthReports.getValue(LocalDate.of(2026, 11, 17))
      assertEquals(DayAdherenceStatus.ALL_TAKEN, nov17.status)
      assertEquals(
        "Scheduled 08:00 • Taken at 09:42",
        nov17.takenDoses.single().intakeSummary(zone),
      )

      // Future date Nov 25: NONE
      val nov25 = monthReports.getValue(LocalDate.of(2026, 11, 25))
      assertEquals(DayAdherenceStatus.NONE, nov25.status)

      // Monday-first UK calendar grid for Nov 2026 (Nov 1 2026 is Sunday -> 6 leading blanks)
      val grid = AdherenceCalendarCalculator.buildMondayFirstMonthGrid(YearMonth.of(2026, 11))
      assertEquals(0, grid.size % 7)
      assertEquals(LocalDate.of(2026, 11, 1), grid[6])
    }

  @Test
  fun medicationIconType_defaultsToTablet_roundTripsCsvAndJson_andMapsVectorsAndDrawables() =
    runTest {
      // Default on MedicationEntity and fallback parsing
      val defaultMed =
        MedicationEntity(
          name = "Metformin",
          dosage = "500 mg",
          remainingPillCount = 28,
        )
      assertEquals(MedicationIconType.TABLET.name, defaultMed.iconType)
      assertEquals(MedicationIconType.TABLET, defaultMed.resolvedIconType)
      assertEquals(MedicationIconType.TABLET, MedicationIconType.fromRawOrDefault(null))
      assertEquals(MedicationIconType.TABLET, MedicationIconType.fromRawOrDefault(""))
      assertEquals(MedicationIconType.TABLET, MedicationIconType.fromRawOrDefault("UNKNOWN_SHAPE"))
      assertEquals(MedicationIconType.ROUND_PILL, MedicationIconType.fromRawOrDefault("round pill"))
      assertEquals(MedicationIconType.CAPSULE, MedicationIconType.fromRawOrDefault("capsule"))
      assertEquals(MedicationIconType.INHALER, MedicationIconType.fromRawOrDefault("inhaler"))

      // Distinct ImageVector names and drawable resources across all medication & supplement forms
      assertEquals(
        MedicationIconType.entries.size,
        MedicationIconType.entries.map { MedicationTypeIcons.imageVectorFor(it).name }.distinct().size,
      )
      assertEquals(R.drawable.ic_med_round_pill, MedicationTypeIcons.drawableResFor(MedicationIconType.ROUND_PILL))
      assertEquals(R.drawable.ic_med_capsule, MedicationTypeIcons.drawableResFor(MedicationIconType.CAPSULE))
      assertEquals(R.drawable.ic_med_tablet, MedicationTypeIcons.drawableResFor(MedicationIconType.TABLET))
      assertEquals(R.drawable.ic_med_inhaler, MedicationTypeIcons.drawableResFor(MedicationIconType.INHALER))
      assertEquals(R.drawable.ic_med_softgel, MedicationTypeIcons.drawableResFor(MedicationIconType.SOFTGEL))
      assertEquals(R.drawable.ic_med_powder_scoop, MedicationTypeIcons.drawableResFor(MedicationIconType.POWDER_SCOOP))
      assertEquals(R.drawable.ic_med_gummy, MedicationTypeIcons.drawableResFor(MedicationIconType.GUMMY))
      assertEquals(R.drawable.ic_med_liquid_drops, MedicationTypeIcons.drawableResFor(MedicationIconType.LIQUID_DROPS))

      // CSV export + import round-trip + unrecognized/omitted fallback to TABLET
      repository.saveMedication(
        MedicationEntity(
          name = "Bisoprolol",
          dosage = "2.5 mg",
          scheduledTimesCsv = "08:00",
          remainingPillCount = 28,
          iconType = MedicationIconType.ROUND_PILL.name,
        ),
      )
      repository.saveMedication(
        MedicationEntity(
          name = "Omeprazole",
          dosage = "20 mg",
          scheduledTimesCsv = "08:00",
          remainingPillCount = 28,
          iconType = MedicationIconType.CAPSULE.name,
        ),
      )

      val exportedCsv = repository.exportMedicationsCsv()
      assertTrue(exportedCsv.contains("ROUND_PILL"))
      assertTrue(exportedCsv.contains("CAPSULE"))

      val mixedCsv =
        """
        name,dosage,instructions,scheduleTimes,stockCount,refillThreshold,isAsNeeded,minIntervalHours,maxDailyDoses,iconType
        Aspirin,75 mg,,08:00,28,5,false,0,0,ROUND_PILL
        Amoxicillin,500 mg,,08:00;14:00;20:00,21,5,false,0,0,CAPSULE
        Simvastatin,40 mg,,21:00,28,5,false,0,0,MysteryShape
        Amlodipine,5 mg,,08:00,28,5,false,0,0,
        """.trimIndent()
      val parsedMixed = MedicationCsvManager.parseMedicationsCsv(mixedCsv).validMedications
      assertEquals(
        listOf(
          MedicationIconType.ROUND_PILL,
          MedicationIconType.CAPSULE,
          MedicationIconType.TABLET,
          MedicationIconType.TABLET,
        ),
        parsedMixed.map { it.resolvedIconType },
      )

      // JSON backup round-trip preserves iconType
      val backupJson = repository.exportBackupJson()
      repository.importBackupJson(backupJson, ImportMode.REPLACE_ALL)
      val restoredByName =
        medicationDao.getAllMedicationsOnce().associate { it.name to it.resolvedIconType }
      assertEquals(
        if (BuildConfig.IS_SUPPLEMENT_FLAVOR) MedicationIconType.TABLET else MedicationIconType.ROUND_PILL,
        restoredByName["Bisoprolol"],
      )
      assertEquals(MedicationIconType.CAPSULE, restoredByName["Omeprazole"])
    }

  @Test
  fun widgetNextDueTimeSlotGroup_returnsOverdueOrUpcomingSlot_advancesOnBatchTake_andLooksAheadToTomorrow() =
    runTest {
      val zone = ZoneId.of("UTC")
      val today = LocalDate.of(2026, 11, 18)
      val nineFifteenAmMillis =
        ZonedDateTime.of(today, LocalTime.of(9, 15), zone).toInstant().toEpochMilli()

      val med1Id =
        repository.saveMedication(
          MedicationEntity(
            name = "Amlodipine",
            dosage = "5 mg",
            frequencyType = FrequencyType.TWICE_DAILY,
            scheduledTimesCsv = "08:00,20:00",
            remainingPillCount = 6,
            lowStockThreshold = 5,
            iconType = MedicationIconType.ROUND_PILL.name,
          ),
        )
      repository.saveMedication(
        MedicationEntity(
          name = "Omeprazole",
          dosage = "20 mg",
          frequencyType = FrequencyType.ONCE_DAILY,
          scheduledTimesCsv = "08:00",
          remainingPillCount = 28,
          iconType = MedicationIconType.CAPSULE.name,
        ),
      )
      repository.saveMedication(
        MedicationEntity(
          name = "Metformin",
          dosage = "500 mg",
          frequencyType = FrequencyType.TWICE_DAILY,
          scheduledTimesCsv = "08:00,20:00",
          remainingPillCount = 30,
          iconType = MedicationIconType.TABLET.name,
        ),
      )

      val eightAmMillis =
        ZonedDateTime.of(today, LocalTime.of(8, 0), zone).toInstant().toEpochMilli()
      val within15MinMillis = eightAmMillis + 15L * 60_000L

      // 0. Within 15 minutes of 08:00 (08:15:00 exact): NOT overdue -> direct background ActionCallback path
      val withinGraceGroup =
        repository.getNextDueTimeSlotGroup(
          today = today,
          nowMillis = within15MinMillis,
          zoneId = zone,
        )!!
      assertFalse(withinGraceGroup.isOverdue)
      assertEquals("Next Reminder • 08:00", withinGraceGroup.headerLabel)
      assertEquals(eightAmMillis, withinGraceGroup.scheduledTimeMillis)

      // 1. At 09:15 AM (> 08:00 + 15m), 08:00 has 3 pending tablets and is flagged Overdue -> OverdueDosePromptActivity path
      val morningGroup =
        repository.getNextDueTimeSlotGroup(
          today = today,
          nowMillis = nineFifteenAmMillis,
          zoneId = zone,
        )!!
      assertEquals("2026-11-18", morningGroup.scheduledDate)
      assertEquals("08:00", morningGroup.scheduledTime)
      assertEquals(eightAmMillis, morningGroup.scheduledTimeMillis)
      assertEquals("Overdue • 08:00", morningGroup.headerLabel)
      assertTrue(morningGroup.isOverdue)
      assertFalse(morningGroup.isTomorrow)
      assertFalse(morningGroup.isAllDoneToday)
      assertEquals(3, morningGroup.medications.size)

      // 2. Selecting "Taken On Time (08:00)" from OverdueDosePromptActivity logs all 3 with actionTime = scheduledTimeMillis
      val refreshesBeforeTakeAll = widgetRefreshCount
      fakeLiveUpdates.isLiveDoseVisible = true
      val loggedMorning =
        repository.markTimeSlotTakenByDateAndTime(
          scheduledDate = "2026-11-18",
          scheduledTime = "08:00",
          nowMillis = nineFifteenAmMillis,
          intakeChoice = DoseIntakeTimeChoice.TAKEN_ON_TIME,
          zoneId = zone,
        )
      assertEquals(3, loggedMorning.size)
      assertEquals(5, repository.getMedicationById(med1Id)?.stockCount)
      assertEquals(
        eightAmMillis,
        repository.getLogForDose(med1Id, "2026-11-18", "08:00")?.actionAtEpochMillis,
      )
      assertEquals(1, fakeRefillAlerts.firedAlerts.size)
      assertTrue(widgetRefreshCount > refreshesBeforeTakeAll)

      val eveningGroup =
        repository.getNextDueTimeSlotGroup(
          today = today,
          nowMillis = nineFifteenAmMillis,
          zoneId = zone,
        )!!
      assertEquals("20:00", eveningGroup.scheduledTime)
      assertEquals("Next Reminder • 20:00", eveningGroup.headerLabel)
      assertFalse(eveningGroup.isOverdue)
      assertFalse(eveningGroup.isTomorrow)
      assertEquals(2, eveningGroup.medications.size)

      // 3. Completing 20:00 marks today All Done Today and looks ahead to Tomorrow • 08:00
      repository.markTimeSlotTakenByDateAndTime(
        scheduledDate = "2026-11-18",
        scheduledTime = "20:00",
        nowMillis = nineFifteenAmMillis,
        zoneId = zone,
      )

      val tomorrowPreview =
        repository.getNextDueTimeSlotGroup(
          today = today,
          nowMillis = nineFifteenAmMillis,
          zoneId = zone,
        )!!
      assertEquals("2026-11-19", tomorrowPreview.scheduledDate)
      assertEquals("08:00", tomorrowPreview.scheduledTime)
      assertEquals("Tomorrow • 08:00", tomorrowPreview.headerLabel)
      assertTrue(tomorrowPreview.isTomorrow)
      assertTrue(tomorrowPreview.isAllDoneToday)
      assertFalse(tomorrowPreview.isOverdue)
      assertEquals(3, tomorrowPreview.medications.size)
    }

  @Test
  fun materialShapesWidgetCatalog_providesInscribedSafePadding_upNextState_sizeTiers_andPersistsInDataStore() =
    runTest {
      assertEquals(12, WidgetShapePreset.entries.size)
      WidgetShapePreset.entries.forEach { preset ->
        assertTrue("$preset must lock 1:1 aspect ratio", preset.locksSquareAspectRatio)
        val bounds = PolygonBitmapRenderer.computeNormalizedBounds(preset.polygon)
        assertEquals(4, bounds.size)
        assertTrue("Polygon width for $preset must be positive", bounds[2] > bounds[0])
        assertTrue("Polygon height for $preset must be positive", bounds[3] > bounds[1])
      }

      // 1. Inscribed 1:1 square safe-zone padding percentages & minimum 12.dp floor
      val (squareMinH, squareMinV) =
        com.coutts.medtracker.widget.computeSquareSafeContentPadding(
          WidgetShapePreset.SQUARE,
          squareSideDp = 80.dp,
        )
      assertEquals(12f, squareMinH.value, 0.01f)
      assertEquals(12f, squareMinV.value, 0.01f)

      val (squareH, squareV) =
        com.coutts.medtracker.widget.computeSquareSafeContentPadding(
          WidgetShapePreset.SQUARE,
          squareSideDp = 200.dp,
        )
      assertEquals(24f, squareH.value, 0.01f) // 12%
      assertEquals(24f, squareV.value, 0.01f) // 12%

      val (pillH, pillV) =
        com.coutts.medtracker.widget.computeSquareSafeContentPadding(
          WidgetShapePreset.PILL,
          squareSideDp = 200.dp,
        )
      assertEquals(32f, pillH.value, 0.01f) // 16%
      assertEquals(28f, pillV.value, 0.01f) // 14%

      val (circleSquareH, circleSquareV) =
        computeSafeContentPadding(WidgetShapePreset.CIRCLE, width = 200.dp, height = 200.dp)
      assertEquals(40f, circleSquareH.value, 0.01f) // 20% of 2x2 square
      assertEquals(40f, circleSquareV.value, 0.01f) // 20% of 2x2 square

      val (circleWideH, circleWideV) =
        computeSafeContentPadding(WidgetShapePreset.CIRCLE, width = 200.dp, height = 150.dp)
      assertEquals(55f, circleWideH.value, 0.01f) // 25dp centered letterbox + 20% of 150dp
      assertEquals(30f, circleWideV.value, 0.01f) // 20% of 150dp

      val (cloverSquareH, cloverSquareV) =
        computeSafeContentPadding(WidgetShapePreset.CLOVER_4, width = 200.dp, height = 200.dp)
      assertEquals(48f, cloverSquareH.value, 0.01f) // 24% of 2x2 square
      assertEquals(48f, cloverSquareV.value, 0.01f) // 24% of 2x2 square

      // Verify WidgetColorResolver maps SYSTEM / LIGHT / DARK & OVERDUE to XML @ColorRes tokens
      val systemDynamic =
        com.coutts.medtracker.widget.WidgetColorResolver.resolveResourcePalette(
          appThemeMode = AppThemeMode.SYSTEM,
          bgStyle = WidgetBackgroundStyle.DYNAMIC_SURFACE,
          isOverdue = false,
        )
      assertEquals(R.color.widget_bg_dynamic_surface, systemDynamic.containerRes)
      assertEquals(R.color.widget_on_dynamic_surface, systemDynamic.onContainerRes)
      assertEquals(R.color.widget_accent_dynamic_surface, systemDynamic.accentRes)
      assertEquals(R.color.widget_chip_bg, systemDynamic.chipBgRes)
      assertEquals(R.color.widget_chip_on_bg, systemDynamic.chipOnBgRes)

      val forcedDarkDynamic =
        com.coutts.medtracker.widget.WidgetColorResolver.resolveResourcePalette(
          appThemeMode = AppThemeMode.DARK,
          bgStyle = WidgetBackgroundStyle.DYNAMIC_SURFACE,
          isOverdue = false,
        )
      assertEquals(R.color.widget_bg_dynamic_dark, forcedDarkDynamic.containerRes)
      assertEquals(R.color.widget_on_dynamic_dark, forcedDarkDynamic.onContainerRes)

      val overdueSystem =
        com.coutts.medtracker.widget.WidgetColorResolver.resolveResourcePalette(
          appThemeMode = AppThemeMode.SYSTEM,
          bgStyle = WidgetBackgroundStyle.DYNAMIC_SURFACE,
          isOverdue = true,
        )
      assertEquals(R.color.widget_bg_overdue, overdueSystem.containerRes)
      assertEquals(R.color.widget_on_overdue, overdueSystem.onContainerRes)

      val oledSystem =
        com.coutts.medtracker.widget.WidgetColorResolver.resolveResourcePalette(
          appThemeMode = AppThemeMode.SYSTEM,
          bgStyle = WidgetBackgroundStyle.PURE_BLACK_OLED,
          isOverdue = false,
        )
      assertEquals(R.color.widget_bg_oled, oledSystem.containerRes)
      assertEquals(R.color.widget_on_oled, oledSystem.onContainerRes)
      assertEquals(512, PolygonBitmapRenderer.MAX_SQUARE_WIDGET_PX)

      // Verify stateDefinition uses PreferencesGlanceStateDefinition so style updates recompose
      assertEquals(
        androidx.glance.state.PreferencesGlanceStateDefinition,
        com.coutts.medtracker.widget.MedTrackerWidget().stateDefinition,
      )

      // 2. Shape-inscribed usable ratios (safeBoxDp) & decluttered Pixel-style size tiers
      assertEquals(0.80f, WidgetShapePreset.SQUARE.inscribedUsableRatio, 0.001f)
      assertEquals(0.74f, WidgetShapePreset.PILL.inscribedUsableRatio, 0.001f)
      assertEquals(0.74f, WidgetShapePreset.ARCH.inscribedUsableRatio, 0.001f)
      assertEquals(0.68f, WidgetShapePreset.CIRCLE.inscribedUsableRatio, 0.001f)
      assertEquals(0.68f, WidgetShapePreset.COOKIE_4.inscribedUsableRatio, 0.001f)
      assertEquals(0.68f, WidgetShapePreset.COOKIE_9.inscribedUsableRatio, 0.001f)
      assertEquals(0.68f, WidgetShapePreset.PUFFY.inscribedUsableRatio, 0.001f)
      assertEquals(0.58f, WidgetShapePreset.PUFFY_DIAMOND.inscribedUsableRatio, 0.001f)
      assertEquals(0.58f, WidgetShapePreset.CLOVER_4.inscribedUsableRatio, 0.001f)
      assertEquals(0.58f, WidgetShapePreset.SUNNY.inscribedUsableRatio, 0.001f)
      assertEquals(0.58f, WidgetShapePreset.SOFT_BURST.inscribedUsableRatio, 0.001f)
      assertEquals(0.58f, WidgetShapePreset.FLOWER.inscribedUsableRatio, 0.001f)

      assertEquals(
        104.4f,
        com.coutts.medtracker.widget.computeSafeBoxDp(WidgetShapePreset.PUFFY_DIAMOND, 180.dp).value,
        0.05f,
      )
      assertEquals(WidgetSizeTier.COMPACT, resolveWidgetSizeTier(safeBoxDp = 94.dp))
      assertEquals(WidgetSizeTier.MEDIUM, resolveWidgetSizeTier(safeBoxDp = 95.dp))
      assertEquals(WidgetSizeTier.MEDIUM, resolveWidgetSizeTier(safeBoxDp = 154.dp))
      assertEquals(WidgetSizeTier.EXPANDED, resolveWidgetSizeTier(safeBoxDp = 155.dp))
      assertEquals(WidgetSizeTier.COMPACT, resolveWidgetSizeTier(width = 160.dp, height = 110.dp))
      assertEquals(WidgetSizeTier.MEDIUM, resolveWidgetSizeTier(width = 160.dp, height = 160.dp))
      assertEquals(WidgetSizeTier.EXPANDED, resolveWidgetSizeTier(width = 210.dp, height = 200.dp))

      // 3. UpNextWidgetState mapping across empty, single, overdue multi-med, and tomorrow
      val emptyState = UpNextWidgetState.fromTimeSlotGroup(null)
      assertEquals("UP NEXT", emptyState.headerLabel)
      assertEquals("Done", emptyState.timeText)
      assertEquals("All done", emptyState.microSummaryText)
      assertEquals("All caught up", emptyState.standardTileSubtitle)
      assertEquals(R.drawable.ic_widget_check, emptyState.leadIconRes)
      assertFalse(emptyState.isDueToday)

      assertEquals(
        "Atorvastati…",
        UpNextWidgetState.truncateMedicationName("Atorvastatin Calcium", maxChars = 12),
      )

      val zone = ZoneId.of("Europe/London")
      val date = LocalDate.of(2026, 11, 18)
      val medA =
        MedicationEntity(
          id = 1L,
          name = "Paracetamol",
          dosage = "500 mg",
          frequencyType = FrequencyType.ONCE_DAILY,
          scheduledTimesCsv = "08:00",
          remainingPillCount = 28,
          iconType = MedicationIconType.CAPSULE.name,
        )
      val medB =
        MedicationEntity(
          id = 2L,
          name = "Ibuprofen",
          dosage = "200 mg",
          frequencyType = FrequencyType.ONCE_DAILY,
          scheduledTimesCsv = "08:00",
          remainingPillCount = 16,
          iconType = MedicationIconType.TABLET.name,
        )
      val medC =
        MedicationEntity(
          id = 3L,
          name = "Omeprazole",
          dosage = "20 mg",
          frequencyType = FrequencyType.ONCE_DAILY,
          scheduledTimesCsv = "08:00",
          remainingPillCount = 14,
          iconType = MedicationIconType.ROUND_PILL.name,
        )

      val singleUpcomingSlot =
        MedicationRepository.computeNextDueTimeSlotGroup(
          activeMedications = listOf(medA),
          logsToday = emptyList(),
          logsTomorrow = emptyList(),
          today = date,
          nowMillis = ZonedDateTime.of(date, LocalTime.of(7, 45), zone).toInstant().toEpochMilli(),
          zoneId = zone,
        )
      val singleUpNext = UpNextWidgetState.fromTimeSlotGroup(singleUpcomingSlot)
      assertEquals("UP NEXT", singleUpNext.headerLabel)
      assertEquals("08:00", singleUpNext.timeText)
      assertEquals("Paracetamol", singleUpNext.primaryMedText)
      assertEquals("Paracetamol", singleUpNext.standardTileSubtitle)
      assertEquals("Paracetamol • 500 mg", singleUpNext.expandedSummaryText)
      assertEquals("500 mg", singleUpNext.subtitleText)
      assertEquals("Mark Taken", singleUpNext.actionButtonLabel)
      assertTrue(singleUpNext.isDueToday)
      assertFalse(singleUpNext.isOverdue)

      val overdueMultiSlot =
        MedicationRepository.computeNextDueTimeSlotGroup(
          activeMedications = listOf(medA, medB, medC),
          logsToday = emptyList(),
          logsTomorrow = emptyList(),
          today = date,
          nowMillis = ZonedDateTime.of(date, LocalTime.of(8, 30), zone).toInstant().toEpochMilli(),
          zoneId = zone,
        )
      val multiOverdueUpNext = UpNextWidgetState.fromTimeSlotGroup(overdueMultiSlot)
      val expectedMultiWidgetLabel = if (BuildConfig.IS_SUPPLEMENT_FLAVOR) "3 items" else "3 meds"
      assertEquals("OVERDUE", multiOverdueUpNext.headerLabel)
      assertEquals("08:00", multiOverdueUpNext.timeText)
      assertEquals("Overdue", multiOverdueUpNext.microSummaryText)
      assertEquals(expectedMultiWidgetLabel, multiOverdueUpNext.standardTileSubtitle)
      assertEquals(expectedMultiWidgetLabel, multiOverdueUpNext.compactSummaryText)
      assertEquals("Ibuprofen +2 more", multiOverdueUpNext.expandedSummaryText)
      assertEquals("Take All", multiOverdueUpNext.actionButtonLabel)
      assertTrue(multiOverdueUpNext.isOverdue)
      assertTrue(multiOverdueUpNext.isDueToday)

      // 4. Verify DataStore persistence of WidgetStyleConfig
      val tempDir = Files.createTempDirectory("medtracker_widget_style_test").toFile()
      try {
        val dataStore =
          PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempDir, "widget_style.preferences_pb") },
          )
        val prefsRepo = ThemePreferencesRepository(dataStore)
        val initialStyle = prefsRepo.widgetStyleFlow.first()
        assertEquals(WidgetShapePreset.SQUARE, initialStyle.shapePreset)
        assertEquals(WidgetBackgroundStyle.DYNAMIC_SURFACE, initialStyle.backgroundStyle)

        val customStyle =
          WidgetStyleConfig(
            shapePreset = WidgetShapePreset.COOKIE_9,
            backgroundStyle = WidgetBackgroundStyle.PURE_BLACK_OLED,
          )
        prefsRepo.updateWidgetStyle(customStyle)

        val savedStyle = prefsRepo.widgetStyleFlow.first()
        assertEquals(customStyle, savedStyle)
      } finally {
        tempDir.deleteRecursively()
      }
    }

  @Test
  fun adaptiveSpec_switchesToRailOnMediumAndExpanded_enforcesHingeGutter_andCapsTabletWidgetBitmapAt1024() {
    assertEquals(
      com.coutts.medtracker.ui.navigation.AdaptiveWidthLayout.COMPACT,
      com.coutts.medtracker.ui.navigation.AdaptiveWidthLayout.fromWidthDp(411),
    )
    assertEquals(
      com.coutts.medtracker.ui.navigation.AdaptiveWidthLayout.MEDIUM,
      com.coutts.medtracker.ui.navigation.AdaptiveWidthLayout.fromWidthDp(673),
    )
    assertEquals(
      com.coutts.medtracker.ui.navigation.AdaptiveWidthLayout.EXPANDED,
      com.coutts.medtracker.ui.navigation.AdaptiveWidthLayout.fromWidthDp(960),
    )

    val compactSpec =
      com.coutts.medtracker.ui.navigation.MedTrackerAdaptiveSpec(
        widthLayout = com.coutts.medtracker.ui.navigation.AdaptiveWidthLayout.COMPACT,
      )
    assertFalse(compactSpec.useSideFloatingToolbar)
    assertFalse(compactSpec.usesNavigationRail)
    assertFalse(compactSpec.usesTwoPaneLayout)
    assertEquals(0f, compactSpec.sideToolbarClearance.value, 0.01f)
    assertEquals(96f, compactSpec.bottomToolbarClearance.value, 0.01f)

    val landscapeCompactSpec = compactSpec.copy(isLandscape = true)
    assertTrue(landscapeCompactSpec.useSideFloatingToolbar)
    assertEquals(96f, landscapeCompactSpec.sideToolbarClearance.value, 0.01f)
    assertEquals(16f, landscapeCompactSpec.bottomToolbarClearance.value, 0.01f)

    val foldableSpec =
      com.coutts.medtracker.ui.navigation.MedTrackerAdaptiveSpec(
        widthLayout = com.coutts.medtracker.ui.navigation.AdaptiveWidthLayout.MEDIUM,
        verticalHinge =
          com.coutts.medtracker.ui.navigation.VerticalHingeBounds(
            windowLeftDp = 380.dp,
            windowRightDp = 388.dp,
            widthDp = 8.dp,
            isSeparating = true,
          ),
      )
    assertTrue(foldableSpec.useSideFloatingToolbar)
    assertTrue(foldableSpec.usesNavigationRail)
    assertTrue(foldableSpec.usesTwoPaneLayout)
    assertEquals(96f, foldableSpec.sideToolbarClearance.value, 0.01f)
    assertEquals(16f, foldableSpec.bottomToolbarClearance.value, 0.01f)
    assertEquals(24f, foldableSpec.paneGutterWidth.value, 0.01f)

    val wideHingeSpec =
      foldableSpec.copy(
        verticalHinge =
          com.coutts.medtracker.ui.navigation.VerticalHingeBounds(
            windowLeftDp = 380.dp,
            windowRightDp = 412.dp,
            widthDp = 32.dp,
            isSeparating = true,
          ),
      )
    assertEquals(32f, wideHingeSpec.paneGutterWidth.value, 0.01f)

    val hiddenChromeCompactSpec = compactSpec.copy(navigationChromeHidden = true)
    assertEquals(0f, hiddenChromeCompactSpec.sideToolbarClearance.value, 0.01f)
    assertEquals(16f, hiddenChromeCompactSpec.bottomToolbarClearance.value, 0.01f)

    val hiddenChromeFoldableSpec = foldableSpec.copy(navigationChromeHidden = true)
    assertEquals(0f, hiddenChromeFoldableSpec.sideToolbarClearance.value, 0.01f)
    assertEquals(16f, hiddenChromeFoldableSpec.bottomToolbarClearance.value, 0.01f)

    assertEquals(1024, PolygonBitmapRenderer.MAX_BITMAP_EDGE_PX)
    assertEquals(128, PolygonBitmapRenderer.MIN_SQUARE_WIDGET_PX)
    assertEquals(512, PolygonBitmapRenderer.MAX_SQUARE_WIDGET_PX)
    assertEquals(4, PolygonBitmapRenderer.MAX_CACHE_ENTRIES)
    assertEquals("2.1.0", BuildConfig.VERSION_NAME)
    assertEquals(210, BuildConfig.VERSION_CODE)
  }

  @Test
  fun notificationSnooze30m_dismissesNotificationSchedulesExactAlarm_andAutoCancelsWhenTaken() =
    runTest {
      val medId =
        repository.saveMedication(
          MedicationEntity(
            name = "Pregabalin",
            dosage = "75mg",
            frequencyType = FrequencyType.TWICE_DAILY,
            scheduledTimesCsv = "08:00,20:00",
            remainingPillCount = 14,
            lowStockThreshold = 7,
          ),
        )
      fakeLiveUpdates.isLiveDoseVisible = true
      val nowMillis = 1_800_000_000_000L

      repository.snoozeDose(
        medicationId = medId,
        scheduledDate = "2026-11-20",
        scheduledTime = "08:00",
        snoozeMinutes = com.coutts.medtracker.alarm.NotificationActionReceiver.SNOOZE_30_MINUTES,
        nowMillis = nowMillis,
        dismissCurrentNotification = true,
      )

      assertFalse(fakeLiveUpdates.isLiveDoseVisible)
      assertEquals(nowMillis + 30L * 60_000L, fakeScheduler.lastSnoozeTriggerMillis)

      // Marking the dose taken beforehand must auto-cancel the scheduled snooze alarm
      repository.markDoseTaken(
        medicationId = medId,
        scheduledDate = "2026-11-20",
        scheduledTime = "08:00",
        nowMillis = nowMillis + 10L * 60_000L,
      )
      assertNull(fakeScheduler.lastSnoozeTriggerMillis)
    }

  @Test
  fun repeatPrescriptionFormatter_computesDaysLeftBannerCopy_andPlainTextClipboardList() {
    val pregabalin =
      MedicationEntity(
        id = 1L,
        name = "Pregabalin",
        dosage = "75mg",
        frequencyType = FrequencyType.TWICE_DAILY,
        scheduledTimesCsv = "08:00,20:00",
        remainingPillCount = 6,
        lowStockThreshold = 10,
      )
    val propranolol =
      MedicationEntity(
        id = 2L,
        name = "Propranolol",
        dosage = "40mg",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "09:00",
        remainingPillCount = 4,
        lowStockThreshold = 7,
      )

    assertEquals(
      "2 medications due for repeat order",
      com.coutts.medtracker.ui.medications.RepeatPrescriptionFormatter.bannerTitle(2),
    )
    assertEquals(
      "1 medication due for repeat order",
      com.coutts.medtracker.ui.medications.RepeatPrescriptionFormatter.bannerTitle(1),
    )
    assertEquals(
      3,
      com.coutts.medtracker.ui.medications.RepeatPrescriptionFormatter.estimateDaysLeft(pregabalin),
    )
    assertEquals(
      "6 left • ~3 days left",
      com.coutts.medtracker.ui.medications.RepeatPrescriptionFormatter.formatStockAndDaysLeft(
        pregabalin,
      ),
    )
    assertEquals(
      "Repeat Prescription Request:\n- Pregabalin 75mg\n- Propranolol 40mg",
      com.coutts.medtracker.ui.medications.RepeatPrescriptionFormatter.formatClipboardRequest(
        listOf(pregabalin, propranolol),
      ),
    )
    assertEquals(
      listOf(28, 56, 84),
      com.coutts.medtracker.ui.medications.RepeatPrescriptionFormatter.UK_RESTOCK_PACK_SIZES,
    )
  }

  @Test
  fun quickSettingsTilePresentation_formatsPendingOverdueTomorrowAndAllDoneStates() {
    val zone = ZoneId.of("Europe/London")
    val date = LocalDate.of(2026, 11, 20)
    val medA =
      MedicationEntity(
        id = 1L,
        name = "Paracetamol",
        dosage = "500 mg",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "08:00",
        remainingPillCount = 28,
      )
    val medB =
      MedicationEntity(
        id = 2L,
        name = "Ibuprofen",
        dosage = "200 mg",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "08:00",
        remainingPillCount = 16,
      )
    val medC =
      MedicationEntity(
        id = 3L,
        name = "Omeprazole",
        dosage = "20 mg",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "08:00",
        remainingPillCount = 14,
      )

    // 1. Pending Today (single med)
    val pendingSingleSlot =
      MedicationRepository.computeNextDueTimeSlotGroup(
        activeMedications = listOf(medA),
        logsToday = emptyList(),
        logsTomorrow = emptyList(),
        today = date,
        nowMillis = ZonedDateTime.of(date, LocalTime.of(7, 45), zone).toInstant().toEpochMilli(),
        zoneId = zone,
      )
    val pendingSingleTile =
      com.coutts.medtracker.tile.QuickSettingsTilePresentation.fromSlotGroup(pendingSingleSlot)
    assertEquals(android.service.quicksettings.Tile.STATE_ACTIVE, pendingSingleTile.tileState)
    assertEquals("Next • 08:00", pendingSingleTile.label)
    assertEquals("Paracetamol", pendingSingleTile.subtitle)

    // 2. Overdue Today (multi-med)
    val overdueMultiSlot =
      MedicationRepository.computeNextDueTimeSlotGroup(
        activeMedications = listOf(medA, medB, medC),
        logsToday = emptyList(),
        logsTomorrow = emptyList(),
        today = date,
        nowMillis = ZonedDateTime.of(date, LocalTime.of(8, 30), zone).toInstant().toEpochMilli(),
        zoneId = zone,
      )
    val expectedMultiTileSub = if (BuildConfig.IS_SUPPLEMENT_FLAVOR) "3 items" else "3 meds"
    val expectedDoneTileLabel = if (BuildConfig.IS_SUPPLEMENT_FLAVOR) "Stack Done" else "Meds Done"
    val overdueMultiTile =
      com.coutts.medtracker.tile.QuickSettingsTilePresentation.fromSlotGroup(overdueMultiSlot)
    assertEquals(android.service.quicksettings.Tile.STATE_ACTIVE, overdueMultiTile.tileState)
    assertEquals("Overdue • 08:00", overdueMultiTile.label)
    assertEquals(expectedMultiTileSub, overdueMultiTile.subtitle)

    // 3. All Done Today with Tomorrow preview
    val takenLogToday =
      DoseLogEntity(
        id = 10L,
        medicationId = 1L,
        scheduledDate = date.toString(),
        scheduledTime = "08:00",
        scheduledEpochMillis =
          ZonedDateTime.of(date, LocalTime.of(8, 0), zone).toInstant().toEpochMilli(),
        status = DoseStatus.TAKEN,
        actionAtEpochMillis =
          ZonedDateTime.of(date, LocalTime.of(8, 2), zone).toInstant().toEpochMilli(),
      )
    val tomorrowPreviewSlot =
      MedicationRepository.computeNextDueTimeSlotGroup(
        activeMedications = listOf(medA),
        logsToday = listOf(takenLogToday),
        logsTomorrow = emptyList(),
        today = date,
        nowMillis = ZonedDateTime.of(date, LocalTime.of(9, 0), zone).toInstant().toEpochMilli(),
        zoneId = zone,
      )
    val tomorrowTile =
      com.coutts.medtracker.tile.QuickSettingsTilePresentation.fromSlotGroup(tomorrowPreviewSlot)
    assertEquals(android.service.quicksettings.Tile.STATE_INACTIVE, tomorrowTile.tileState)
    assertEquals(expectedDoneTileLabel, tomorrowTile.label)
    assertEquals("Tomorrow • 08:00", tomorrowTile.subtitle)

    // 4. All Done Today with no scheduled doses at all
    val emptyTile =
      com.coutts.medtracker.tile.QuickSettingsTilePresentation.fromSlotGroup(null)
    assertEquals(android.service.quicksettings.Tile.STATE_INACTIVE, emptyTile.tileState)
    assertEquals(expectedDoneTileLabel, emptyTile.label)
    assertEquals("All taken today", emptyTile.subtitle)
  }

  @Test
  fun saveMedication_deduplicatesAlarmRescheduling_whenScheduleUnchanged() = runTest {
    val medId =
      repository.saveMedication(
        MedicationEntity(
          name = "Metformin",
          dosage = "500 mg",
          frequencyType = FrequencyType.TWICE_DAILY,
          scheduledTimesCsv = "08:00,20:00",
          remainingPillCount = 60,
        ),
      )
    assertEquals(1, fakeScheduler.scheduleMedicationAlarmsCallCount)

    // Editing non-schedule fields (instructions / pill count) must NOT re-schedule alarms
    val existing = repository.getMedicationById(medId)!!
    repository.saveMedication(
      existing.copy(
        remainingPillCount = 90,
        instructions = "Take with evening meal",
      ),
    )
    assertEquals(1, fakeScheduler.scheduleMedicationAlarmsCallCount)

    // Editing scheduledTimesCsv MUST update alarms cleanly
    val updated = repository.getMedicationById(medId)!!
    repository.saveMedication(
      updated.copy(
        scheduledTimesCsv = "09:00,21:00",
      ),
    )
    assertEquals(2, fakeScheduler.scheduleMedicationAlarmsCallCount)
  }

  @Test
  fun pillColorAndInstructionNote_supportsQuickSuggestionsSummaryAndCsvJsonRoundTrip() {
    // 1. All 7 harmonized pill/device presets + safe fallback to DEFAULT
    assertEquals(
      listOf(
        com.coutts.medtracker.data.model.PillColorPreset.DEFAULT,
        com.coutts.medtracker.data.model.PillColorPreset.CLASSIC_WHITE,
        com.coutts.medtracker.data.model.PillColorPreset.SKY_BLUE,
        com.coutts.medtracker.data.model.PillColorPreset.CORAL_RED,
        com.coutts.medtracker.data.model.PillColorPreset.AMBER_YELLOW,
        com.coutts.medtracker.data.model.PillColorPreset.SAGE_GREEN,
        com.coutts.medtracker.data.model.PillColorPreset.LILAC_PURPLE,
      ),
      com.coutts.medtracker.data.model.PillColorPreset.entries,
    )
    assertEquals(
      com.coutts.medtracker.data.model.PillColorPreset.DEFAULT,
      com.coutts.medtracker.data.model.PillColorPreset.fromRawOrDefault(null),
    )
    assertEquals(
      com.coutts.medtracker.data.model.PillColorPreset.DEFAULT,
      com.coutts.medtracker.data.model.PillColorPreset.fromRawOrDefault("unknown_shade"),
    )
    assertEquals(
      com.coutts.medtracker.data.model.PillColorPreset.SKY_BLUE,
      com.coutts.medtracker.data.model.PillColorPreset.fromRawOrDefault("Sky Blue"),
    )

    // 2. Quick instruction chip toggling & single-line dosage summary
    val step1 =
      com.coutts.medtracker.ui.addedit.toggleInstructionSuggestion("", "With food")
    assertEquals("With food", step1)
    val step2 =
      com.coutts.medtracker.ui.addedit.toggleInstructionSuggestion(step1, "Plenty of water")
    assertEquals("With food, Plenty of water", step2)
    val step3 =
      com.coutts.medtracker.ui.addedit.toggleInstructionSuggestion(step2, "With food")
    assertEquals("Plenty of water", step3)

    val medWithNote =
      MedicationEntity(
        name = "Sertraline",
        dosage = "50mg",
        remainingPillCount = 28,
        pillColorName = com.coutts.medtracker.data.model.PillColorPreset.SKY_BLUE.name,
        instructionNote = "With food",
      )
    assertEquals("50mg • With food", medWithNote.dosageWithInstructionSummary())

    val medBlankNote = medWithNote.copy(instructionNote = "", instructions = "")
    assertEquals("50mg", medBlankNote.dosageWithInstructionSummary())

    // 3. CSV round-trip + legacy 7-column CSV safe defaults
    val csv = MedicationCsvManager.exportMedicationsToCsv(listOf(medWithNote))
    val parsedCsv = MedicationCsvManager.parseMedicationsCsv(csv)
    assertEquals(1, parsedCsv.validMedications.size)
    assertEquals("SKY_BLUE", parsedCsv.validMedications.single().pillColorName)
    assertEquals("With food", parsedCsv.validMedications.single().instructionNote)

    val legacyCsv =
      "name,dosage,instructions,scheduleTimes,stockCount,refillThreshold,isAsNeeded\n" +
        "Amlodipine,5mg,,08:00,28,7,false\n"
    val parsedLegacyCsv = MedicationCsvManager.parseMedicationsCsv(legacyCsv)
    assertEquals(1, parsedLegacyCsv.validMedications.size)
    assertEquals("DEFAULT", parsedLegacyCsv.validMedications.single().pillColorName)
    assertEquals("", parsedLegacyCsv.validMedications.single().instructionNote)

    // 4. JSON backup round-trip + legacy JSON safe defaults when fields omitted
    val encodedJson =
      com.coutts.medtracker.data.backup.MedTrackerBackupSerializer.encodeBackup(
        medications = listOf(medWithNote),
        doseLogs = emptyList(),
        exportedAtEpochMillis = 1_750_000_000_000L,
      )
    val decodedMed =
      com.coutts.medtracker.data.backup.MedTrackerBackupSerializer.decodeBackup(encodedJson)
        .getOrThrow()
        .medications
        .single()
    assertEquals("SKY_BLUE", decodedMed.pillColorName)
    assertEquals("With food", decodedMed.instructionNote)

    val legacyJson =
      """
      {
        "schemaVersion": 1,
        "appName": "MedTracker",
        "exportedAtEpochMillis": 1750000000000,
        "exportedAtIso": "2025-06-15T14:13:20Z",
        "medications": [
          {
            "id": 1,
            "name": "Ramipril",
            "dosage": "10mg",
            "remainingPillCount": 28
          }
        ],
        "doseLogs": []
      }
      """.trimIndent()
    val decodedLegacyMed =
      com.coutts.medtracker.data.backup.MedTrackerBackupSerializer.decodeBackup(legacyJson)
        .getOrThrow()
        .medications
        .single()
    assertEquals("DEFAULT", decodedLegacyMed.pillColorName)
    assertEquals("", decodedLegacyMed.instructionNote)
  }

  @Test
  fun pixelHapticsAndBiometricLockHelper_dispatchesExpectedConstantsAndTimeoutRules() {
    val dispatchedConstants = mutableListOf<Int>()
    val haptics =
      com.coutts.medtracker.ui.util.PixelHaptics { constant ->
        dispatchedConstants.add(constant)
      }

    haptics.confirmDoseTaken()
    haptics.rejectCooldownWarning()
    haptics.clockTick()

    assertEquals(
      listOf(
        android.view.HapticFeedbackConstants.CONFIRM,
        android.view.HapticFeedbackConstants.REJECT,
        android.view.HapticFeedbackConstants.CLOCK_TICK,
      ),
      dispatchedConstants,
    )

    assertFalse(com.coutts.medtracker.ui.settings.ThemePreferences().requireBiometricUnlock)
    assertEquals(
      120_000L,
      com.coutts.medtracker.ui.security.BiometricLockHelper.BACKGROUND_RELOCK_TIMEOUT_MS,
    )
    assertFalse(
      com.coutts.medtracker.ui.security.BiometricLockHelper.shouldLockOnColdStart(false),
    )
    assertTrue(
      com.coutts.medtracker.ui.security.BiometricLockHelper.shouldLockOnColdStart(true),
    )

    // Disabled toggle never re-locks even after 10 minutes
    assertFalse(
      com.coutts.medtracker.ui.security.BiometricLockHelper.shouldRelockAfterBackground(
        requireBiometricUnlock = false,
        backgroundedAtElapsedMs = 10_000L,
        nowElapsedMs = 610_000L,
      ),
    )
    // Enabled toggle stays unlocked within <= 2 minutes (120_000 ms)
    assertFalse(
      com.coutts.medtracker.ui.security.BiometricLockHelper.shouldRelockAfterBackground(
        requireBiometricUnlock = true,
        backgroundedAtElapsedMs = 10_000L,
        nowElapsedMs = 130_000L,
      ),
    )
    // Enabled toggle re-locks after > 2 minutes (> 120_000 ms)
    assertTrue(
      com.coutts.medtracker.ui.security.BiometricLockHelper.shouldRelockAfterBackground(
        requireBiometricUnlock = true,
        backgroundedAtElapsedMs = 10_000L,
        nowElapsedMs = 130_001L,
      ),
    )
  }

  @Test
  fun externalLinkOpener_formatsCreatorCreditWithDynamicCalendarYearAndUrl() {
    assertEquals(
      "https://buymeacoffee.com/mlcoutts81",
      com.coutts.medtracker.ui.util.ExternalLinkOpener.BUY_ME_A_COFFEE_URL,
    )
    assertEquals(
      "@bionicmutant81",
      com.coutts.medtracker.ui.util.ExternalLinkOpener.CREATOR_HANDLE,
    )

    val clock2026 =
      java.time.Clock.fixed(
        java.time.Instant.parse("2026-11-20T11:25:15Z"),
        java.time.ZoneOffset.UTC,
      )
    val clock2027 =
      java.time.Clock.fixed(
        java.time.Instant.parse("2027-01-01T00:00:01Z"),
        java.time.ZoneOffset.UTC,
      )
    assertEquals(2026, com.coutts.medtracker.ui.util.ExternalLinkOpener.currentCalendarYear(clock2026))
    assertEquals(2027, com.coutts.medtracker.ui.util.ExternalLinkOpener.currentCalendarYear(clock2027))
    assertEquals(
      "Created by @bionicmutant81 • © 2026",
      com.coutts.medtracker.ui.util.ExternalLinkOpener.formatCreatorCreditFooter(2026),
    )

    var recordedFeedback = -1
    val haptics = com.coutts.medtracker.ui.util.PixelHaptics { recordedFeedback = it }
    haptics.contextClick()
    assertEquals(android.view.HapticFeedbackConstants.CONTEXT_CLICK, recordedFeedback)

    // Repeat Prescription Website URL normalization & validation
    assertEquals("", com.coutts.medtracker.ui.util.ExternalLinkOpener.normalizeRepeatPrescriptionUrl("   "))
    assertEquals(
      "https://nhsapp.service.nhs.uk",
      com.coutts.medtracker.ui.util.ExternalLinkOpener.normalizeRepeatPrescriptionUrl("nhsapp.service.nhs.uk"),
    )
    assertEquals(
      "https://patientaccess.com/login",
      com.coutts.medtracker.ui.util.ExternalLinkOpener.normalizeRepeatPrescriptionUrl("HTTPS://patientaccess.com/login"),
    )
    assertEquals(
      "http://local.pharmacy.co.uk",
      com.coutts.medtracker.ui.util.ExternalLinkOpener.normalizeRepeatPrescriptionUrl("http://local.pharmacy.co.uk"),
    )
    assertTrue(com.coutts.medtracker.ui.util.ExternalLinkOpener.isValidWebUrl("nhsapp.service.nhs.uk"))
    assertFalse(com.coutts.medtracker.ui.util.ExternalLinkOpener.isValidWebUrl("not a url"))
    assertEquals(
      "patientaccess.com",
      com.coutts.medtracker.ui.util.ExternalLinkOpener.extractDisplayHost("https://www.patientaccess.com/login"),
    )
  }

  @Test
  fun timeSlotGroupedNotifications_formatsSingleAndBatchSlots_andBatchTakeAllUpdatesStockAndCancelsSlotSnooze() =
    runTest {
      val medAId =
        repository.saveMedication(
          MedicationEntity(
            name = "Ramipril",
            dosage = "10mg",
            frequencyType = FrequencyType.ONCE_DAILY,
            scheduledTimesCsv = "08:00",
            remainingPillCount = 6,
            lowStockThreshold = 5,
          ),
        )
      val medBId =
        repository.saveMedication(
          MedicationEntity(
            name = "Metformin",
            dosage = "500mg",
            frequencyType = FrequencyType.TWICE_DAILY,
            scheduledTimesCsv = "08:00,20:00",
            remainingPillCount = 20,
            lowStockThreshold = 5,
            instructionNote = "With food",
          ),
        )

      val pending0800 =
        repository.getPendingMedicationsForTimeSlot(
          scheduledDate = "2026-11-21",
          scheduledTime = "08:00",
        )
      assertEquals(2, pending0800.size)

      // 1. Single-med notification content
      val singleContent =
        com.coutts.medtracker.alarm.NotificationHelper.buildTimeSlotNotificationContent(
          pendingMedications = listOf(pending0800.first { it.name == "Metformin" }),
          scheduledDate = "2026-11-21",
          scheduledTime = "08:00",
        )
      assertFalse(singleContent.isGroupedSlot)
      assertEquals("Metformin (500mg)", singleContent.title)
      assertEquals("08:00 • With food", singleContent.collapsedText)
      assertEquals(
        if (BuildConfig.IS_SUPPLEMENT_FLAVOR) "Log Serving" else "Mark Taken",
        singleContent.primaryActionLabel,
      )
      assertTrue(singleContent.wearablePerTabletMedications.isEmpty())

      // 2. Grouped 2-med HH:mm notification content + Pixel Watch per-tablet actions
      val groupedContent =
        com.coutts.medtracker.alarm.NotificationHelper.buildTimeSlotNotificationContent(
          pendingMedications = pending0800,
          scheduledDate = "2026-11-21",
          scheduledTime = "08:00",
        )
      assertTrue(groupedContent.isGroupedSlot)
      assertEquals(
        if (BuildConfig.IS_SUPPLEMENT_FLAVOR) "08:00 Supplements (2 due)" else "08:00 Medications (2 due)",
        groupedContent.title,
      )
      assertEquals("Metformin, Ramipril", groupedContent.collapsedText)
      assertEquals(
        listOf("• Metformin 500mg • With food", "• Ramipril 10mg"),
        groupedContent.inboxLines,
      )
      assertEquals("Take All (2)", groupedContent.primaryActionLabel)
      assertEquals(2, groupedContent.wearablePerTabletMedications.size)
      assertEquals(singleContent.notificationId, groupedContent.notificationId)

      // 3. Slot Snooze 30m -> schedules exact slot RTC_WAKEUP alarm, then Take All marks all TAKEN,
      // decrements stock, fires low-stock alert for Ramipril (6 -> 5 <= 5), and cancels slot snooze!
      val nowMillis = 1_800_100_000_000L
      val snoozedCount =
        repository.snoozeTimeSlot(
          scheduledDate = "2026-11-21",
          scheduledTime = "08:00",
          snoozeMinutes = 30,
          nowMillis = nowMillis,
        )
      assertEquals(2, snoozedCount)
      assertEquals(nowMillis + 30L * 60_000L, fakeScheduler.lastSlotSnoozeTriggerMillis)

      val markedItems =
        repository.markTimeSlotTakenByDateAndTime(
          scheduledDate = "2026-11-21",
          scheduledTime = "08:00",
          nowMillis = nowMillis + 5L * 60_000L,
        )
      assertEquals(2, markedItems.size)
      assertNull(fakeScheduler.lastSlotSnoozeTriggerMillis)
      assertEquals(5, repository.getMedicationById(medAId)?.stockCount)
      assertEquals(19, repository.getMedicationById(medBId)?.stockCount)
      assertEquals(1, fakeRefillAlerts.firedAlerts.size)
      assertEquals("Ramipril", fakeRefillAlerts.firedAlerts.single().name)
      assertTrue(
        repository.getPendingMedicationsForTimeSlot("2026-11-21", "08:00").isEmpty(),
      )
    }

  @Test
  fun releaseChangelog_gatesOnLoadedFromDiskAndVersionCode_andSeparatesFirstInstallFromUpdate() {
    // Never flash before DataStore finishes initial read
    assertFalse(
      com.coutts.medtracker.ui.components.ReleaseChangelog.shouldShowReleaseSheet(
        loadedFromDisk = false,
        lastSeenVersionCode = 0,
        currentVersionCode = 29,
      ),
    )

    // First install (lastSeenVersionCode == 0) once loadedFromDisk == true
    val firstInstallState =
      com.coutts.medtracker.ui.MedTrackerUiState(
        isLoading = false,
        themePreferences =
          com.coutts.medtracker.ui.settings.ThemePreferences(
            lastSeenVersionCode = 0,
            loadedFromDisk = true,
          ),
      )
    assertTrue(firstInstallState.shouldShowReleaseSheet)
    assertTrue(firstInstallState.isFirstInstall)

    // App update from v1.29 (29) -> v1.30 (30)
    val updateState =
      com.coutts.medtracker.ui.MedTrackerUiState(
        isLoading = false,
        themePreferences =
          com.coutts.medtracker.ui.settings.ThemePreferences(
            lastSeenVersionCode = 29,
            loadedFromDisk = true,
          ),
      )
    assertTrue(updateState.shouldShowReleaseSheet)
    assertFalse(updateState.isFirstInstall)

    // Already seen current BuildConfig.VERSION_CODE -> suppressed
    val alreadySeenState =
      com.coutts.medtracker.ui.MedTrackerUiState(
        isLoading = false,
        themePreferences =
          com.coutts.medtracker.ui.settings.ThemePreferences(
            lastSeenVersionCode = BuildConfig.VERSION_CODE,
            loadedFromDisk = true,
          ),
      )
    assertFalse(alreadySeenState.shouldShowReleaseSheet)

    // Verify active flavor v2.1.0 default + v2.0.0..v1.29 MedTracker changelog items & first-install combined highlights
    val activeFlavorEntry =
      com.coutts.medtracker.ui.components.ReleaseChangelog.entryForVersion()
    assertEquals("2.1.0", activeFlavorEntry.versionName)
    assertEquals(210, activeFlavorEntry.versionCode)
    assertEquals(
      if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
        "Compact Scannable Wellness Settings"
      } else {
        "F-Droid & IzzyOnDroid Privacy Hardening"
      },
      activeFlavorEntry.highlights.first().title,
    )

    val playV2Entry =
      com.coutts.medtracker.ui.components.ReleaseChangelog.entryForVersion(
        versionName = "2.0.0",
        versionCode = 200,
        isSupplementFlavor = true,
      )
    assertEquals("Material 3 Expressive 1.5.0 Wellness UI", playV2Entry.highlights[0].title)
    assertEquals("Sub-2s Widget Logging & Regional 12h/24h Clock", playV2Entry.highlights[1].title)
    assertEquals("Portable Offline JSON & CSV Routine Backups", playV2Entry.highlights[2].title)

    val fullV2Entry =
      com.coutts.medtracker.ui.components.ReleaseChangelog.entryForVersion(
        versionName = "2.0.0",
        versionCode = 200,
        isSupplementFlavor = false,
      )
    assertEquals("Material 3 Expressive 1.5.0 UI", fullV2Entry.highlights[0].title)
    assertEquals("Automatic Regional 12h/24h & Date Formatting", fullV2Entry.highlights[1].title)
    assertEquals("Rock-Solid Universal JSON & CSV Backups", fullV2Entry.highlights[2].title)

    val entryV138 =
      com.coutts.medtracker.ui.components.ReleaseChangelog.entryForVersion(
        versionName = "1.38",
        versionCode = 38,
        isSupplementFlavor = false,
      )
    assertEquals("Streamlined Medication Setup", entryV138.highlights.first().title)

    val entryV137 =
      com.coutts.medtracker.ui.components.ReleaseChangelog.entryForVersion(
        versionName = "1.37",
        versionCode = 37,
        isSupplementFlavor = false,
      )
    assertEquals("Instant Home Screen Quick-Logging", entryV137.highlights.first().title)

    val entryV136 =
      com.coutts.medtracker.ui.components.ReleaseChangelog.entryForVersion(
        versionName = "1.36",
        versionCode = 36,
        isSupplementFlavor = false,
      )
    assertEquals("Play Store Readiness & Privacy Sheet", entryV136.highlights.first().title)

    val entryV135 =
      com.coutts.medtracker.ui.components.ReleaseChangelog.entryForVersion(
        versionName = "1.35",
        versionCode = 35,
        isSupplementFlavor = false,
      )
    assertEquals("Material 3 Expressive Motion & Polish", entryV135.highlights.first().title)

    val entryV134 =
      com.coutts.medtracker.ui.components.ReleaseChangelog.entryForVersion(
        versionName = "1.34",
        versionCode = 34,
        isSupplementFlavor = false,
      )
    assertEquals("Fixed Home Screen Widget Loading Bug", entryV134.highlights.first().title)
    assertEquals("Asthma & Inhaler Support", entryV134.highlights[1].title)

    val entryV133 =
      com.coutts.medtracker.ui.components.ReleaseChangelog.entryForVersion(
        versionName = "1.33",
        versionCode = 33,
        isSupplementFlavor = false,
      )
    assertEquals("Asthma & Inhaler Support", entryV133.highlights.first().title)
    assertEquals("UK / US / EU Regional Modes", entryV133.highlights[1].title)

    val entryV132 =
      com.coutts.medtracker.ui.components.ReleaseChangelog.entryForVersion(
        versionName = "1.32",
        versionCode = 32,
        isSupplementFlavor = false,
      )
    assertEquals("Refreshed First-Party App Icon", entryV132.highlights.first().title)

    val entryV131 =
      com.coutts.medtracker.ui.components.ReleaseChangelog.entryForVersion(
        versionName = "1.31",
        versionCode = 31,
        isSupplementFlavor = false,
      )
    assertEquals("Offline Prescription & Box Scanner", entryV131.highlights.first().title)

    val entryV130 =
      com.coutts.medtracker.ui.components.ReleaseChangelog.entryForVersion(
        versionName = "1.30",
        versionCode = 30,
        isSupplementFlavor = false,
      )
    assertEquals("Fixed Reminder Permission Card Crash", entryV130.highlights.first().title)

    val entryV129 = com.coutts.medtracker.ui.components.ReleaseChangelog.v1_29
    assertEquals(
      listOf(
        "Grouped Time-Slot Alerts",
        "Pixel Watch Wrist Logging",
        "Repeat Prescription Quick-Link",
      ),
      entryV129.highlights.map { it.title },
    )
    val welcomeItems =
      com.coutts.medtracker.ui.components.ReleaseChangelog.highlightsForPresentation(
        isFirstInstall = true,
        entry = entryV133,
        isSupplementFlavor = false,
      )
    assertEquals(6, welcomeItems.size)
    assertEquals("100% On-Device & Private", welcomeItems.first().title)
    assertEquals("Repeat Prescription Quick-Link", welcomeItems.last().title)
  }

  @Test
  fun prescriptionOcrParser_extractsMultiItemRepeatSlip_prnSafetyLimits_andNightFrequencies() {
    val ukRepeatSlip =
      """
      Boots UK Pharmacy, 14 High Street, London SW1A 1AA
      Mr John Smith  DOB 12/04/1981
      Dispensed 21/11/2026
      Keep out of the sight and reach of children

      1. Omeprazole 20mg gastro-resistant capsules - 28 capsules
      Take ONE daily in the morning before food

      2. Atorvastatin 40mg film-coated tablets
      Take ONE tablet at bedtime - Qty 56

      3. Metformin 500mg tablets - 84 tabs
      Take ONE tablet BD with food

      4. Co-codamol 8/500mg tablets - 100 tablets
      Take TWO tablets every 4 to 6 hours when required for pain. Do not take more than 8 tablets in 24 hours. May cause drowsiness.
      """.trimIndent()

    val parsed = com.coutts.medtracker.domain.ocr.PrescriptionOcrParser.parseRawText(ukRepeatSlip)
    assertEquals(4, parsed.medications.size)

    // 1. Omeprazole 20mg capsule — morning 08:00, Empty stomach, 28 pack
    val omeprazole = parsed.medications[0]
    assertEquals("Omeprazole", omeprazole.name)
    assertEquals("20mg", omeprazole.dosage)
    assertEquals(com.coutts.medtracker.data.model.MedicationIconType.CAPSULE, omeprazole.iconType)
    assertEquals(28, omeprazole.stockCount)
    assertFalse(omeprazole.isPrn)
    assertEquals(listOf("08:00"), omeprazole.scheduleTimes)
    assertEquals("Empty stomach", omeprazole.instructionNote)

    // 2. Atorvastatin 40mg tablet — bedtime 21:00, Qty 56
    val atorvastatin = parsed.medications[1]
    assertEquals("Atorvastatin", atorvastatin.name)
    assertEquals("40mg", atorvastatin.dosage)
    assertEquals(com.coutts.medtracker.data.model.MedicationIconType.TABLET, atorvastatin.iconType)
    assertEquals(56, atorvastatin.stockCount)
    assertFalse(atorvastatin.isPrn)
    assertEquals(listOf("21:00"), atorvastatin.scheduleTimes)

    // 3. Metformin 500mg tablet — BD -> 08:00, 20:00, With food, 84 pack
    val metformin = parsed.medications[2]
    assertEquals("Metformin", metformin.name)
    assertEquals("500mg", metformin.dosage)
    assertEquals(84, metformin.stockCount)
    assertEquals(listOf("08:00", "20:00"), metformin.scheduleTimes)
    assertEquals("With food", metformin.instructionNote)

    // 4. Co-codamol 8/500mg PRN — Take 2 tablets, every 4h, max 8 tablets / 2 = 4 doses in 24h
    val cocodamol = parsed.medications[3]
    assertEquals("Co-Codamol", cocodamol.name)
    assertEquals("8/500mg", cocodamol.dosage)
    assertTrue(cocodamol.isPrn)
    assertEquals(2, cocodamol.pillsPerDose)
    assertEquals(4f, cocodamol.minIntervalHours, 0.01f)
    assertEquals(4, cocodamol.maxDailyDoses)
    assertEquals(100, cocodamol.stockCount)
    assertEquals("Take 2 tablets, May cause drowsiness", cocodamol.instructionNote)

    // 5. TDS / QDS & 2-line standalone box front
    val tdsQdsBox =
      com.coutts.medtracker.domain.ocr.PrescriptionOcrParser.parseBlocks(
        listOf(
          com.coutts.medtracker.domain.ocr.OcrTextBlock(
            lines = listOf("AMOXICILLIN", "500mg hard capsules", "Take one TDS with plenty of water", "21 capsules"),
            topY = 10,
          ),
          com.coutts.medtracker.domain.ocr.OcrTextBlock(
            lines = listOf("Flucloxacillin 250mg capsules", "Take one four times a day on an empty stomach"),
            topY = 200,
          ),
        ),
      )
    assertEquals(2, tdsQdsBox.medications.size)
    assertEquals("Amoxicillin", tdsQdsBox.medications[0].name)
    assertEquals("500mg", tdsQdsBox.medications[0].dosage)
    assertEquals(listOf("08:00", "14:00", "20:00"), tdsQdsBox.medications[0].scheduleTimes)
    assertEquals("Plenty of water", tdsQdsBox.medications[0].instructionNote)
    assertEquals(21, tdsQdsBox.medications[0].stockCount)

    assertEquals(
      listOf("08:00", "12:00", "16:00", "20:00"),
      tdsQdsBox.medications[1].scheduleTimes,
    )
    assertEquals("Empty stomach", tdsQdsBox.medications[1].instructionNote)
  }

  @Test
  fun inhalerSupportAndRegionalModes_deductsMultiPuffStock_adaptsTerminology_andParsesUkUsEuLabels() =
    runTest {
      val uk = com.coutts.medtracker.domain.model.AppRegion.UK
      val us = com.coutts.medtracker.domain.model.AppRegion.US
      val eu = com.coutts.medtracker.domain.model.AppRegion.EU

      // 1. Smart country-code defaults & regional terminology engine
      assertEquals(uk, com.coutts.medtracker.domain.model.AppRegion.fromCountryCode("GB"))
      assertEquals(us, com.coutts.medtracker.domain.model.AppRegion.fromCountryCode("US"))
      assertEquals(eu, com.coutts.medtracker.domain.model.AppRegion.fromCountryCode("DE"))
      assertEquals(eu, com.coutts.medtracker.domain.model.AppRegion.fromCountryCode("FR"))
      assertEquals(uk, com.coutts.medtracker.domain.model.AppRegion.fromCountryCode("ZZ"))

      assertEquals("mcg", uk.microgramSymbol)
      assertEquals("mcg", us.microgramSymbol)
      assertEquals("µg", eu.microgramSymbol)
      assertEquals("mcg / inhalation", uk.inhalerStrengthSuffix)
      assertEquals("mcg / actuation", us.inhalerStrengthSuffix)
      assertEquals("µg / actuation", eu.inhalerStrengthSuffix)
      assertEquals("Repeat Prescription", uk.refillActionTitle)
      assertEquals("Rx Refill", us.refillActionTitle)
      assertEquals("Prescription Renewal", eu.refillActionTitle)
      assertEquals(listOf(28, 56, 84), uk.tabletRestockPresets)
      assertEquals(listOf(30, 60, 90), us.tabletRestockPresets)
      assertEquals(listOf(20, 30, 60, 100), eu.tabletRestockPresets)
      assertEquals(listOf(120, 200), uk.inhalerCanisterPresets)
      assertEquals(listOf(60, 120, 200), us.inhalerCanisterPresets)
      assertEquals(listOf(60, 120, 200), eu.inhalerCanisterPresets)

      // 2. Multi-puff stock deduction & undo restoration across scheduled, batch, shortcut, PRN & CSV/JSON
      val preventerId =
        repository.saveMedication(
          MedicationEntity(
            name = "Clenil Modulite",
            dosage = "100 mcg",
            frequencyType = FrequencyType.TWICE_DAILY,
            scheduledTimesCsv = "08:00,20:00",
            remainingPillCount = 200,
            lowStockThreshold = 20,
            iconType = com.coutts.medtracker.data.model.MedicationIconType.INHALER.name,
            pillColorName = com.coutts.medtracker.data.model.PillColorPreset.AMBER_YELLOW.name,
            instructionNote = "Rinse mouth after use",
            unitsPerDose = 2,
          ),
        )
      val savedPreventer = repository.getMedicationById(preventerId)!!
      assertEquals(2, savedPreventer.unitsPerDose)
      if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
        assertEquals(
          "100 mcg • Rinse mouth after use • Take 2 capsules",
          savedPreventer.formatScheduledCardSubtitle(uk),
        )
        assertEquals(
          "200 capsules remaining",
          savedPreventer.formatRemainingStockLabel(uk),
        )
      } else {
        assertEquals(
          "100 mcg/inhalation • 2 puffs • Rinse mouth after use",
          savedPreventer.formatScheduledCardSubtitle(uk),
        )
        assertEquals(
          "100 mcg/actuation • 2 puffs • Rinse mouth after use",
          savedPreventer.formatScheduledCardSubtitle(us),
        )
        assertEquals(
          "200 puffs left",
          savedPreventer.formatRemainingStockLabel(uk),
        )
      }

      // Widget shows ic_med_inhaler in MedTracker, or ic_med_capsule fallback in SuppleTrack
      val zone = ZoneId.of("Europe/London")
      val slotGroup =
        MedicationRepository.computeNextDueTimeSlotGroup(
          activeMedications = listOf(savedPreventer),
          logsToday = emptyList(),
          logsTomorrow = emptyList(),
          today = LocalDate.of(2026, 11, 22),
          nowMillis =
            ZonedDateTime.of(LocalDate.of(2026, 11, 22), LocalTime.of(7, 30), zone)
              .toInstant()
              .toEpochMilli(),
          zoneId = zone,
        )
      val widgetState = com.coutts.medtracker.widget.UpNextWidgetState.fromTimeSlotGroup(slotGroup)
      assertEquals(
        if (BuildConfig.IS_SUPPLEMENT_FLAVOR) R.drawable.ic_med_capsule else R.drawable.ic_med_inhaler,
        widgetState.leadIconRes,
      )

      // Mark 08:00 dose taken -> deducts 2 puffs (200 -> 198)
      repository.markDoseTaken(
        medicationId = preventerId,
        scheduledDate = "2026-11-22",
        scheduledTime = "08:00",
      )
      assertEquals(198, repository.getMedicationById(preventerId)?.stockCount)

      // Undo 08:00 dose -> restores +2 puffs (198 -> 200)
      repository.undoDoseTaken(
        medicationId = preventerId,
        scheduledDate = "2026-11-22",
        scheduledTime = "08:00",
      )
      assertEquals(200, repository.getMedicationById(preventerId)?.stockCount)

      // Voice/Specific shortcut logging also deducts unitsPerDose (200 -> 198)
      repository.logSpecificMedicationDose(medicationId = preventerId)
      assertEquals(198, repository.getMedicationById(preventerId)?.stockCount)

      // CSV & JSON round-trip preserves unitsPerDose = 2 and raw iconType = INHALER
      val exportedCsv = MedicationCsvManager.exportMedicationsToCsv(listOf(savedPreventer))
      val parsedCsvMed = MedicationCsvManager.parseMedicationsCsv(exportedCsv).validMedications.single()
      assertEquals(2, parsedCsvMed.unitsPerDose)
      val expectedResolvedIcon =
        if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
          com.coutts.medtracker.data.model.MedicationIconType.CAPSULE
        } else {
          com.coutts.medtracker.data.model.MedicationIconType.INHALER
        }
      assertEquals(
        expectedResolvedIcon,
        parsedCsvMed.resolvedIconType,
      )

      val exportedJson =
        com.coutts.medtracker.data.backup.MedTrackerBackupSerializer.encodeBackup(
          medications = listOf(savedPreventer),
          doseLogs = emptyList(),
          exportedAtEpochMillis = 1_800_000_000_000L,
        )
      val decodedJsonMed =
        com.coutts.medtracker.data.backup.MedTrackerBackupSerializer.decodeBackup(exportedJson)
          .getOrThrow()
          .medications
          .single()
      assertEquals(2, decodedJsonMed.unitsPerDose)
      assertEquals(
        expectedResolvedIcon,
        decodedJsonMed.resolvedIconType,
      )

      // 3. Regional & Inhaler OCR Parsing: UK, US (with NDC scrubbing), and EU (with 1-0-1 & comma decimal)
      val ukInhalerSlip =
        """
        Ventolin Evohaler 100 micrograms - 200 dose
        Inhale 1 to 2 puffs when required for breathlessness. Shake well before use.
        """.trimIndent()
      val ukParsed =
        com.coutts.medtracker.domain.ocr.PrescriptionOcrParser.parseRawText(ukInhalerSlip, region = uk)
      assertEquals(1, ukParsed.medications.size)
      val ventolin = ukParsed.medications.single()
      assertEquals("Ventolin Evohaler", ventolin.name)
      assertEquals("100mcg", ventolin.dosage)
      assertEquals(com.coutts.medtracker.data.model.MedicationIconType.INHALER, ventolin.iconType)
      assertEquals(2, ventolin.unitsPerDose)
      assertEquals(200, ventolin.stockCount)
      assertEquals(20, ventolin.lowStockThreshold)
      assertTrue(ventolin.isPrn)
      assertEquals("Shake well before use", ventolin.instructionNote)

      val usPharmacyLabels =
        """
        WALGREENS #04192
        Rx# 8492011  NDC 0173-0682-20
        ALBUTEROL SULFATE HFA 90 MCG/ACTUATION INHALER
        INHALE 2 PUFFS EVERY 4 TO 6 HOURS AS NEEDED FOR WHEEZING
        Qty: 200  Refills: 3

        NDC 0093-7146-56
        LISINOPRIL 10 MG TABLETS
        TAKE 1 TABLET BY MOUTH BID
        Qty: 60  Refills: 2
        """.trimIndent()
      val usParsed =
        com.coutts.medtracker.domain.ocr.PrescriptionOcrParser.parseRawText(usPharmacyLabels, region = us)
      assertEquals(2, usParsed.medications.size)
      val albuterol = usParsed.medications[0]
      assertEquals("Albuterol Sulfate HFA", albuterol.name)
      assertEquals("90mcg", albuterol.dosage)
      assertEquals(com.coutts.medtracker.data.model.MedicationIconType.INHALER, albuterol.iconType)
      assertEquals(2, albuterol.unitsPerDose)
      assertEquals(200, albuterol.stockCount)
      assertTrue(albuterol.isPrn)
      assertEquals(4f, albuterol.minIntervalHours, 0.01f)

      val lisinopril = usParsed.medications[1]
      assertEquals("Lisinopril", lisinopril.name)
      assertEquals("10mg", lisinopril.dosage)
      assertEquals(60, lisinopril.stockCount)
      assertFalse(lisinopril.isPrn)
      assertEquals(listOf("08:00", "20:00"), lisinopril.scheduleTimes)

      val euSlip =
        """
        Symbicort Turbohaler 200 µg/dosis
        1-0-1  120 dosis
        Rinse mouth after use

        Bisoprolol 2,5 mg Filmtabletten - 100 Stück
        0-0-1
        """.trimIndent()
      val euParsed =
        com.coutts.medtracker.domain.ocr.PrescriptionOcrParser.parseRawText(euSlip, region = eu)
      assertEquals(2, euParsed.medications.size)
      val symbicort = euParsed.medications[0]
      assertEquals("Symbicort Turbohaler", symbicort.name)
      assertEquals("200µg", symbicort.dosage)
      assertEquals(com.coutts.medtracker.data.model.MedicationIconType.INHALER, symbicort.iconType)
      assertEquals(1, symbicort.unitsPerDose)
      assertEquals(120, symbicort.stockCount)
      assertEquals(listOf("08:00", "20:00"), symbicort.scheduleTimes)
      assertEquals("Rinse mouth after use", symbicort.instructionNote)

      val bisoprolol = euParsed.medications[1]
      assertEquals("Bisoprolol", bisoprolol.name)
      assertEquals("2,5mg", bisoprolol.dosage)
      assertEquals(100, bisoprolol.stockCount)
      assertEquals(listOf("21:00"), bisoprolol.scheduleTimes)
    }

  @Test
  fun widgetDimensionAndBitmapClamping_handlesZeroUnspecifiedAndAndroid17GridBoundsSafely() {
    // 0.dp, negative, and Dp.Unspecified fall back safely to 156.dp
    assertEquals(
      156f,
      com.coutts.medtracker.widget.MedTrackerWidget.clampWidgetDimensionDp(0.dp).value,
      0.01f,
    )
    assertEquals(
      156f,
      com.coutts.medtracker.widget.MedTrackerWidget.clampWidgetDimensionDp((-24).dp).value,
      0.01f,
    )
    assertEquals(
      156f,
      com.coutts.medtracker.widget.MedTrackerWidget.clampWidgetDimensionDp(
        androidx.compose.ui.unit.Dp.Unspecified,
      ).value,
      0.01f,
    )

    // Extreme small/large bounds clamp strictly into 96.dp..420.dp
    assertEquals(
      96f,
      com.coutts.medtracker.widget.MedTrackerWidget.clampWidgetDimensionDp(64.dp).value,
      0.01f,
    )
    assertEquals(
      145f,
      com.coutts.medtracker.widget.MedTrackerWidget.clampWidgetDimensionDp(145.dp).value,
      0.01f,
    )
    assertEquals(
      195f,
      com.coutts.medtracker.widget.MedTrackerWidget.clampWidgetDimensionDp(195.dp).value,
      0.01f,
    )
    assertEquals(
      420f,
      com.coutts.medtracker.widget.MedTrackerWidget.clampWidgetDimensionDp(640.dp).value,
      0.01f,
    )

    // Pixel side clamps strictly into 128..512
    assertEquals(128, PolygonBitmapRenderer.clampSquareSidePx(-10))
    assertEquals(128, PolygonBitmapRenderer.clampSquareSidePx(0))
    assertEquals(128, PolygonBitmapRenderer.clampSquareSidePx(64))
    assertEquals(256, PolygonBitmapRenderer.clampSquareSidePx(256))
    assertEquals(512, PolygonBitmapRenderer.clampSquareSidePx(1200))

    // Empty fallback state never throws and produces clean "Done" / "All caught up" copy
    val emptyFallback = com.coutts.medtracker.widget.UpNextWidgetState.fromTimeSlotGroup(null)
    assertEquals("Done", emptyFallback.timeText)
    assertEquals("All caught up", emptyFallback.standardTileSubtitle)
    assertFalse(emptyFallback.isDueToday)
  }

  @Test
  fun expressiveMotionAndProgressDefaults_respectsReducedMotionCalmCompletionAndCornerMorphing() {
    val defaultWavelength = 24.dp

    // Active progress with animations enabled -> lively wave speed & full amplitude
    assertEquals(
      24f,
      com.coutts.medtracker.ui.components.ExpressiveMotionDefaults.resolveWaveSpeed(
        defaultWavelength = defaultWavelength,
        progress = 0.5f,
        animatorDurationScale = 1f,
      ).value,
      0.01f,
    )
    assertEquals(
      1f,
      com.coutts.medtracker.ui.components.ExpressiveMotionDefaults.resolveWaveAmplitude(
        progress = 0.5f,
        animatorDurationScale = 1f,
      ),
      0.01f,
    )

    // Reduced motion (ANIMATOR_DURATION_SCALE == 0f) -> flat & calm (0.dp / 0f)
    assertEquals(
      0f,
      com.coutts.medtracker.ui.components.ExpressiveMotionDefaults.resolveWaveSpeed(
        defaultWavelength = defaultWavelength,
        progress = 0.5f,
        animatorDurationScale = 0f,
      ).value,
      0.01f,
    )
    assertEquals(
      0f,
      com.coutts.medtracker.ui.components.ExpressiveMotionDefaults.resolveWaveAmplitude(
        progress = 0.5f,
        animatorDurationScale = 0f,
      ),
      0.01f,
    )

    // Completed schedule (progress >= 1.0f) -> rests calmly at 0.dp / 0f
    assertEquals(
      0f,
      com.coutts.medtracker.ui.components.ExpressiveMotionDefaults.resolveWaveSpeed(
        defaultWavelength = defaultWavelength,
        progress = 1.0f,
        animatorDurationScale = 1f,
      ).value,
      0.01f,
    )
    assertEquals(
      0f,
      com.coutts.medtracker.ui.components.ExpressiveMotionDefaults.resolveWaveAmplitude(
        progress = 1.0f,
        animatorDurationScale = 1f,
      ),
      0.01f,
    )

    // Interactive button corner radius morphing (28.dp pill <-> 15.dp/16.dp squircle)
    assertEquals(
      28f,
      com.coutts.medtracker.ui.components.ExpressiveMotionDefaults.resolveInteractiveCornerRadius(
        isPressed = false,
        isToggled = false,
      ).value,
      0.01f,
    )
    assertEquals(
      15f,
      com.coutts.medtracker.ui.components.ExpressiveMotionDefaults.resolveInteractiveCornerRadius(
        isPressed = true,
        isToggled = false,
      ).value,
      0.01f,
    )
    assertEquals(
      16f,
      com.coutts.medtracker.ui.components.ExpressiveMotionDefaults.resolveInteractiveCornerRadius(
        isPressed = false,
        isToggled = true,
      ).value,
      0.01f,
    )

    // Stock progress fraction & M3 Expressive container shape hierarchy
    assertEquals(
      0.5f,
      com.coutts.medtracker.ui.components.ExpressiveMotionDefaults.computeStockProgressFraction(
        stockCount = 14,
        refillThreshold = 5,
        isInhaler = false,
      ),
      0.01f,
    )
    assertEquals(
      0.5f,
      com.coutts.medtracker.ui.components.ExpressiveMotionDefaults.computeStockProgressFraction(
        stockCount = 100,
        refillThreshold = 20,
        isInhaler = true,
      ),
      0.01f,
    )
    assertEquals(200L, com.coutts.medtracker.ui.components.ExpressiveMotionDefaults.LOADING_DEBOUNCE_MS)
    assertEquals(28f, com.coutts.medtracker.ui.theme.ExpressiveShapeTokens.OuterGroupedCardRadius.value, 0.01f)
    assertEquals(20f, com.coutts.medtracker.ui.theme.ExpressiveShapeTokens.NestedCardRadius.value, 0.01f)
    assertEquals(16f, com.coutts.medtracker.ui.theme.ExpressiveShapeTokens.NestedInnerItemRadius.value, 0.01f)
  }

  @Test
  fun playStoreReadiness_verifiesPrivacyUrlMedicalDisclaimerAndExactAlarmBroadcasts() {
    assertEquals(
      if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
        "https://mlcoutts81.github.io/suppletrack/"
      } else {
        "https://mlcoutts81.github.io/medtracker-beta/privacy.html"
      },
      AppConstants.PRIVACY_POLICY_URL,
    )
    assertEquals(
      AppConstants.PRIVACY_POLICY_URL,
      com.coutts.medtracker.ui.util.ExternalLinkOpener.PRIVACY_POLICY_URL,
    )
    assertTrue(
      com.coutts.medtracker.ui.util.ExternalLinkOpener.isValidWebUrl(
        AppConstants.PRIVACY_POLICY_URL,
      ),
    )
    if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
      assertTrue(AppConstants.MEDICAL_DISCLAIMER_TEXT.contains("not a medical device"))
      assertTrue(AppConstants.FIRST_INSTALL_DISCLAIMER_SUMMARY.contains("not a medical or clinical tool"))
    } else {
      assertTrue(AppConstants.MEDICAL_DISCLAIMER_TEXT.contains("not a certified medical device"))
      assertTrue(AppConstants.FIRST_INSTALL_DISCLAIMER_SUMMARY.contains("not a certified medical device"))
    }

    assertTrue(
      com.coutts.medtracker.alarm.BootAndTimeChangeReceiver.isSupportedSystemAction(
        android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
      ),
    )
    assertTrue(
      com.coutts.medtracker.alarm.BootAndTimeChangeReceiver.isSupportedSystemAction(
        android.content.Intent.ACTION_BOOT_COMPLETED,
      ),
    )
    assertFalse(
      com.coutts.medtracker.alarm.BootAndTimeChangeReceiver.isSupportedSystemAction(
        "com.example.UNRELATED_ACTION",
      ),
    )
  }

  @Test
  fun v137QuickLogging_verifiesUndoCodec_inhalerFirstPrnShortcuts_privacyMasking_andDueNowHeroWindow() =
    runTest {
      // 1. WidgetQuickLogUndoCodec round-trip & 5.5-second expiry window
      assertEquals(
        5_500L,
        com.coutts.medtracker.widget.WidgetQuickLogUndoCodec.UNDO_WINDOW_MILLIS,
      )
      val targets =
        listOf(
          com.coutts.medtracker.data.UndoDoseTarget(1L, "2026-11-24", "08:00"),
          com.coutts.medtracker.data.UndoDoseTarget(2L, "2026-11-24", "08:00"),
        )
      val encoded = com.coutts.medtracker.widget.WidgetQuickLogUndoCodec.encodeTargets(targets)
      assertEquals(
        targets,
        com.coutts.medtracker.widget.WidgetQuickLogUndoCodec.decodeTargets(encoded),
      )
      assertTrue(
        com.coutts.medtracker.widget.WidgetQuickLogUndoCodec.isUndoWindowActive(
          expiresAtMillis = 10_500L,
          nowMillis = 10_000L,
        ),
      )
      assertFalse(
        com.coutts.medtracker.widget.WidgetQuickLogUndoCodec.isUndoWindowActive(
          expiresAtMillis = 10_500L,
          nowMillis = 10_500L,
        ),
      )

      // 2. Atomic multi-puff inhaler + tablet slot quick-log & multi-target Undo stock restoration
      val preventerInhalerId =
        repository.saveMedication(
          MedicationEntity(
            name = "Clenil Modulite",
            dosage = "100 mcg",
            frequencyType = FrequencyType.TWICE_DAILY,
            scheduledTimesCsv = "08:00,20:00",
            remainingPillCount = 200,
            lowStockThreshold = 20,
            iconType = MedicationIconType.INHALER.name,
            unitsPerDose = 2,
          ),
        )
      val oralTabletId =
        repository.saveMedication(
          MedicationEntity(
            name = "Ramipril",
            dosage = "10 mg",
            frequencyType = FrequencyType.ONCE_DAILY,
            scheduledTimesCsv = "08:00",
            remainingPillCount = 28,
            lowStockThreshold = 5,
            iconType = MedicationIconType.CAPSULE.name,
            unitsPerDose = 1,
          ),
        )

      val loggedSlot =
        repository.markTimeSlotTakenByDateAndTime(
          scheduledDate = "2026-11-24",
          scheduledTime = "08:00",
          nowMillis = 1_795_507_200_000L,
        )
      assertEquals(2, loggedSlot.size)
      assertEquals(198, repository.getMedicationById(preventerInhalerId)?.remainingPillCount)
      assertEquals(27, repository.getMedicationById(oralTabletId)?.remainingPillCount)

      repository.undoMultipleDosesTaken(
        loggedSlot.map {
          com.coutts.medtracker.data.UndoDoseTarget(
            medicationId = it.medication.id,
            scheduledDate = it.scheduledDate,
            scheduledTime = it.scheduledTime,
          )
        },
      )
      assertEquals(200, repository.getMedicationById(preventerInhalerId)?.remainingPillCount)
      assertEquals(28, repository.getMedicationById(oralTabletId)?.remainingPillCount)

      // 3. QuickShortcutPublisher prioritizes active INHALER relievers first among PRN meds
      val prnCandidates =
        listOf(
          MedicationEntity(
            id = 10L,
            name = "Paracetamol",
            dosage = "500 mg",
            frequencyType = FrequencyType.AS_NEEDED,
            remainingPillCount = 24,
            iconType = MedicationIconType.TABLET.name,
          ),
          MedicationEntity(
            id = 11L,
            name = "Ventolin Evohaler",
            dosage = "100 mcg",
            frequencyType = FrequencyType.AS_NEEDED,
            remainingPillCount = 180,
            iconType = MedicationIconType.INHALER.name,
            unitsPerDose = 2,
          ),
          MedicationEntity(
            id = 12L,
            name = "Ibuprofen",
            dosage = "200 mg",
            frequencyType = FrequencyType.AS_NEEDED,
            remainingPillCount = 16,
            iconType = MedicationIconType.CAPSULE.name,
          ),
          MedicationEntity(
            id = 13L,
            name = "Atorvastatin",
            dosage = "20 mg",
            frequencyType = FrequencyType.ONCE_DAILY,
            scheduledTimesCsv = "21:00",
            remainingPillCount = 28,
          ),
        )
      val selectedPrn =
        com.coutts.medtracker.ui.shortcuts.QuickShortcutPublisher
          .selectPrnMedicationsForQuickShortcuts(prnCandidates, maxPrnSlots = 2)
      if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
        assertEquals(listOf("Ibuprofen", "Paracetamol"), selectedPrn.map { it.name })
        assertEquals(
          "Log Ibuprofen (200 mg)",
          com.coutts.medtracker.ui.shortcuts.QuickShortcutPublisher.formatPrnShortcutLongLabel(
            selectedPrn.first(),
          ),
        )
      } else {
        assertEquals(listOf("Ventolin Evohaler", "Ibuprofen"), selectedPrn.map { it.name })
        assertEquals(
          "Log Ventolin Evohaler (2 puffs)",
          com.coutts.medtracker.ui.shortcuts.QuickShortcutPublisher.formatPrnShortcutLongLabel(
            selectedPrn.first(),
          ),
        )
      }
      assertTrue(
        com.coutts.medtracker.ui.shortcuts.QuickShortcutTrampolineActivity.isSupportedAction(
          com.coutts.medtracker.ui.shortcuts.QuickShortcutTrampolineActivity.ACTION_QUICK_LOG_NEXT_DUE,
        ),
      )
      assertTrue(
        com.coutts.medtracker.ui.shortcuts.QuickShortcutTrampolineActivity.isSupportedAction(
          com.coutts.medtracker.ui.shortcuts.QuickShortcutTrampolineActivity.ACTION_QUICK_LOG_PRN_MED,
        ),
      )

      // 4. Privacy name masking on UpNextWidgetState, QuickSettingsTilePresentation & DataStore
      val singleMedSlot =
        MedicationRepository.computeNextDueTimeSlotGroup(
          activeMedications =
            listOf(
              MedicationEntity(
                id = 21L,
                name = "Sertraline",
                dosage = "50 mg",
                frequencyType = FrequencyType.ONCE_DAILY,
                scheduledTimesCsv = "09:00",
                remainingPillCount = 28,
              ),
            ),
          logsToday = emptyList(),
          logsTomorrow = emptyList(),
          today = LocalDate.of(2026, 11, 24),
          nowMillis =
            ZonedDateTime.of(LocalDate.of(2026, 11, 24), LocalTime.of(8, 30), ZoneId.of("UTC"))
              .toInstant()
              .toEpochMilli(),
          zoneId = ZoneId.of("UTC"),
        )
      val visibleState = UpNextWidgetState.fromTimeSlotGroup(singleMedSlot, hideMedicationNames = false)
      assertEquals("Sertraline", visibleState.standardTileSubtitle)
      assertEquals("✓ Take", visibleState.quickLogPillLabel)

      val expectedMaskedShort = if (BuildConfig.IS_SUPPLEMENT_FLAVOR) "1 item" else "1 med"
      val expectedMaskedExpanded =
        if (BuildConfig.IS_SUPPLEMENT_FLAVOR) "1 scheduled supplement" else "1 scheduled medication"
      val maskedState = UpNextWidgetState.fromTimeSlotGroup(singleMedSlot, hideMedicationNames = true)
      assertEquals(expectedMaskedShort, maskedState.standardTileSubtitle)
      assertEquals(expectedMaskedShort, maskedState.primaryMedText)
      assertEquals(expectedMaskedExpanded, maskedState.expandedSummaryText)

      val maskedTile =
        com.coutts.medtracker.tile.QuickSettingsTilePresentation.fromSlotGroup(
          slotGroup = singleMedSlot,
          hideMedicationNames = true,
        )
      assertEquals(expectedMaskedShort, maskedTile.subtitle)

      val tempDir = Files.createTempDirectory("medtracker_privacy_mask_test").toFile()
      try {
        val dataStore =
          PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempDir, "privacy_mask.preferences_pb") },
          )
        val prefsRepo = ThemePreferencesRepository(dataStore)
        assertFalse(prefsRepo.themePreferencesFlow.first().hideMedicationNamesOnExternalSurfaces)
        prefsRepo.setHideMedicationNamesOnExternalSurfaces(true)
        assertTrue(prefsRepo.themePreferencesFlow.first().hideMedicationNamesOnExternalSurfaces)
      } finally {
        tempDir.deleteRecursively()
      }

      // 5. DueNowHeroSlot 60-minute lead window & overdue resolution
      val dueEpoch =
        ZonedDateTime.of(LocalDate.of(2026, 11, 24), LocalTime.of(8, 0), ZoneId.systemDefault())
          .toInstant()
          .toEpochMilli()
      val groupedMap =
        linkedMapOf(
          "08:00" to
            listOf(
              com.coutts.medtracker.data.model.TodayDoseItem(
                medication = prnCandidates.last(),
                scheduledDate = "2026-11-24",
                scheduledTime = "08:00",
                scheduledEpochMillis = dueEpoch,
                log = null,
              ),
            ),
        )
      assertNull(
        com.coutts.medtracker.ui.screens.resolveDueNowHeroSlot(
          pendingGroupedScheduledDoses = groupedMap,
          nowMillis = dueEpoch - 90L * 60_000L,
        ),
      )
      val dueSoonHero =
        com.coutts.medtracker.ui.screens.resolveDueNowHeroSlot(
          pendingGroupedScheduledDoses = groupedMap,
          nowMillis = dueEpoch - 30L * 60_000L,
        )
      org.junit.Assert.assertNotNull(dueSoonHero)
      assertFalse(dueSoonHero!!.isOverdue)
      val overdueHero =
        com.coutts.medtracker.ui.screens.resolveDueNowHeroSlot(
          pendingGroupedScheduledDoses = groupedMap,
          nowMillis = dueEpoch + 20L * 60_000L,
        )
      org.junit.Assert.assertNotNull(overdueHero)
      assertTrue(overdueHero!!.isOverdue)
    }

  @Test
  fun v138CalmProgressiveSetup_verifiesOptInTrackStock_smartInhalerInference_andCsvJsonBackup() =
    runTest {
      // 1. Smart inhaler inference & AddEditSmartDefaults helpers
      listOf(
        "Ventolin",
        "Salbutamol 100mcg",
        "Albuterol HFA",
        "Fostair 100/6",
        "Symbicort",
        "Blue reliever",
        "Brown preventer",
        "Clenil inhaler",
      ).forEach { keywordName ->
        if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
          assertFalse(
            "Inhaler auto-inference must stay disabled in supplement flavor for '$keywordName'",
            com.coutts.medtracker.ui.addedit.AddEditSmartDefaults.shouldAutoInferInhaler(keywordName),
          )
        } else {
          assertTrue(
            "Expected inhaler auto-inference for '$keywordName'",
            com.coutts.medtracker.ui.addedit.AddEditSmartDefaults.shouldAutoInferInhaler(keywordName),
          )
        }
      }
      assertFalse(
        com.coutts.medtracker.ui.addedit.AddEditSmartDefaults.shouldAutoInferInhaler("Amoxicillin"),
      )
      assertEquals(
        "Sky Inhaler",
        com.coutts.medtracker.ui.addedit.AddEditSmartDefaults.formatFormAndColorSummary(
          MedicationIconType.INHALER,
          com.coutts.medtracker.data.model.PillColorPreset.SKY_BLUE,
        ),
      )
      assertEquals(
        "500 mg",
        com.coutts.medtracker.ui.addedit.AddEditSmartDefaults.applyStrengthUnitHelper("500", "mg"),
      )

      // 2. Opt-in trackStock = false never decrements stockCount, never flags lowStock, never fires RefillAlert
      val quietScheduledId =
        repository.saveMedication(
          MedicationEntity(
            name = "Vitamin D3",
            dosage = "",
            frequencyType = FrequencyType.ONCE_DAILY,
            scheduledTimesCsv = "08:00",
            remainingPillCount = 0,
            lowStockThreshold = 5,
            trackStock = false,
          ),
        )
      val quietPrnId =
        repository.saveMedication(
          MedicationEntity(
            name = "Salbutamol",
            dosage = "100 mcg",
            frequencyType = FrequencyType.AS_NEEDED,
            remainingPillCount = 0,
            lowStockThreshold = 20,
            iconType = MedicationIconType.INHALER.name,
            unitsPerDose = 2,
            trackStock = false,
          ),
        )

      val quietScheduledMed = repository.getMedicationById(quietScheduledId)!!
      assertFalse(quietScheduledMed.isLowStock)
      assertFalse(quietScheduledMed.shouldShowLowStockWarning())
      assertEquals(
        if (BuildConfig.IS_SUPPLEMENT_FLAVOR) "Take 1 tablet" else "Take 1 pill",
        quietScheduledMed.formatScheduledCardSubtitle(),
      )

      val alertsBefore = fakeRefillAlerts.firedAlerts.size
      repository.markTimeSlotTakenByDateAndTime(
        scheduledDate = "2026-11-24",
        scheduledTime = "08:00",
        nowMillis = 1_795_507_200_000L,
      )
      repository.logAsNeededDoseTaken(quietPrnId, nowMillis = 1_795_507_200_000L)
      assertEquals(0, repository.getMedicationById(quietScheduledId)?.remainingPillCount)
      assertEquals(0, repository.getMedicationById(quietPrnId)?.remainingPillCount)
      assertEquals(alertsBefore, fakeRefillAlerts.firedAlerts.size)

      val dashboard = repository.observeTodayDashboard(LocalDate.of(2026, 11, 24)).first()
      assertTrue(dashboard.lowStockMedications.isEmpty())

      // 3. OCR sets trackStock = true ONLY when explicit pack/canister count > 0 is extracted
      val withPackScan =
        com.coutts.medtracker.domain.ocr.PrescriptionOcrParser.parseRawText(
          "Ramipril 10mg capsules - 28 capsules\nTake ONE daily",
        )
      assertTrue(withPackScan.medications.single().trackStock)
      assertTrue(withPackScan.medications.single().toMedicationEntity().trackStock)

      val withoutPackScan =
        com.coutts.medtracker.domain.ocr.PrescriptionOcrParser.parseRawText(
          "Salbutamol 100mcg inhaler\nInhale TWO puffs when required",
        )
      assertFalse(withoutPackScan.medications.single().trackStock)
      assertFalse(withoutPackScan.medications.single().toMedicationEntity().trackStock)

      // 4. CSV & JSON backup round-trip preserves trackStock = false & true, and legacy JSON defaults to true
      val csvExported = repository.exportMedicationsCsv()
      assertTrue(csvExported.contains("trackStock"))
      val reparsedCsv = MedicationCsvManager.parseMedicationsCsv(csvExported).validMedications
      assertEquals(2, reparsedCsv.size)
      assertTrue(reparsedCsv.all { !it.trackStock })

      val jsonBackup = repository.exportBackupJson()
      repository.importBackupJson(jsonBackup, ImportMode.REPLACE_ALL)
      assertTrue(medicationDao.getAllMedicationsOnce().all { !it.trackStock })
    }

  @Test
  fun productFlavors_enforcesSuppleTrackNonClinicalGuardrails_forms_csv_ocr_andPrivacyUrls() {
    val medForms = MedicationIconType.availableForms(isSupplementFlavor = false)
    assertEquals(
      listOf(
        MedicationIconType.TABLET,
        MedicationIconType.CAPSULE,
        MedicationIconType.ROUND_PILL,
        MedicationIconType.INHALER,
      ),
      medForms,
    )

    val supplementForms = MedicationIconType.availableForms(isSupplementFlavor = true)
    assertEquals(
      listOf(
        MedicationIconType.CAPSULE,
        MedicationIconType.TABLET,
        MedicationIconType.SOFTGEL,
        MedicationIconType.POWDER_SCOOP,
        MedicationIconType.GUMMY,
        MedicationIconType.LIQUID_DROPS,
      ),
      supplementForms,
    )
    assertFalse(MedicationIconType.INHALER in supplementForms)

    assertEquals(
      "https://mlcoutts81.github.io/medtracker-beta/privacy.html",
      AppConstants.resolvePrivacyPolicyUrl(isSupplementFlavor = false),
    )
    assertEquals(
      "https://mlcoutts81.github.io/suppletrack/",
      AppConstants.resolvePrivacyPolicyUrl(isSupplementFlavor = true),
    )

    val supplementDisclaimer = AppConstants.resolveDisclaimerText(isSupplementFlavor = true)
    assertTrue(supplementDisclaimer.contains("SuppleTrack"))
    assertFalse(supplementDisclaimer.lowercase().contains("pharmacist"))
    assertFalse(supplementDisclaimer.lowercase().contains("prescription"))

    val presetLabels = com.coutts.medtracker.domain.model.AppFlavorConfig.supplementQuickPresets.map { it.chipLabel }
    assertTrue(presetLabels.contains("Vitamin D3 1000 IU"))
    assertTrue(presetLabels.contains("Omega-3 Softgel"))
    assertTrue(presetLabels.contains("Magnesium Glycinate"))
    assertTrue(presetLabels.contains("Creatine Monohydrate (1 scoop)"))
    assertTrue(presetLabels.contains("Electrolytes"))

    val supplementCsv = MedicationCsvManager.generateSampleTemplateCsv(isSupplementFlavor = true)
    assertTrue(supplementCsv.contains("Vitamin D3"))
    assertTrue(supplementCsv.contains("Creatine Monohydrate"))
    assertTrue(supplementCsv.contains("POWDER_SCOOP"))
    assertFalse(supplementCsv.contains("Lisinopril"))
    assertFalse(supplementCsv.contains("Ibuprofen"))
    assertFalse(supplementCsv.contains("Salbutamol"))

    val softgelScan =
      com.coutts.medtracker.domain.ocr.PrescriptionOcrParser.parseRawText(
        rawText = "Omega-3 Fish Oil 1000 mg\n60 Softgels\nTake 1 softgel daily",
        isSupplementFlavor = true,
      )
    assertEquals(MedicationIconType.SOFTGEL, softgelScan.medications.single().iconType)

    val neverInhalerScan =
      com.coutts.medtracker.domain.ocr.PrescriptionOcrParser.parseRawText(
        rawText = "Creatine Powder 5 g\n60 scoops",
        isSupplementFlavor = true,
      )
    assertNotEquals(MedicationIconType.INHALER, neverInhalerScan.medications.single().iconType)
  }

  @Test
  fun crossAppJsonBackup_importsMedTrackerAndSuppleTrackSchemas_andNormalizesClinicalEnums() =
    runTest {
      // 1. MedTracker (full/foss) JSON imported into SuppleTrack (play: isSupplementFlavor = true)
      val medTrackerJson =
        """
        {
          "schemaVersion": 1,
          "appName": "MedTracker",
          "packageName": "com.coutts.medtracker",
          "exportedAtEpochMillis": 1760000000000,
          "exportedAtIso": "2025-10-09T08:53:20Z",
          "medications": [
            {
              "id": 101,
              "name": "Clenil Modulite",
              "dosage": "100 mcg",
              "pillsPerDose": 2,
              "unitsPerDose": 2,
              "frequencyType": "TWICE_DAILY",
              "scheduledTimesCsv": "08:00,20:00",
              "remainingPillCount": 180,
              "lowStockThreshold": 20,
              "iconType": "INHALER",
              "pillColorName": "AMBER_YELLOW",
              "instructionNote": "With water",
              "trackStock": true
            },
            {
              "id": 102,
              "name": "Electrolyte Rescue",
              "dosage": "500 mg",
              "frequencyType": "AS_NEEDED",
              "scheduledTimesCsv": "",
              "remainingPillCount": 24,
              "minIntervalHours": 6.0,
              "maxDailyDoses": 4,
              "iconType": "ROUND_PILL"
            },
            {
              "id": 103,
              "name": "Vitamin B12 Drops",
              "dosage": "1000 mcg",
              "frequencyType": "ONCE_DAILY",
              "scheduledTimesCsv": "08:00",
              "remainingPillCount": 60,
              "iconType": "ORAL_SOLUTION"
            },
            {
              "id": 104,
              "name": "Legacy Clinical Entry",
              "dosage": "10 mg",
              "frequencyType": "UNKNOWN_FUTURE_FREQ",
              "scheduledTimesCsv": "09:00",
              "remainingPillCount": 30,
              "iconType": "INJECTION"
            }
          ],
          "doseLogs": [
            {
              "id": 5001,
              "medicationId": 101,
              "scheduledDate": "2026-11-29",
              "scheduledTime": "08:00",
              "scheduledEpochMillis": 1764403200000,
              "status": "TAKEN",
              "actionAtEpochMillis": 1764403260000
            }
          ]
        }
        """.trimIndent()

      val playDecoded =
        com.coutts.medtracker.data.backup.MedTrackerBackupSerializer
          .decodeBackup(rawJson = medTrackerJson, isSupplementFlavor = true)
          .getOrThrow()

      assertEquals(4, playDecoded.medications.size)
      assertEquals(1, playDecoded.doseLogs.size)
      // INHALER -> CAPSULE, ROUND_PILL -> TABLET, ORAL_SOLUTION -> LIQUID_DROPS, INJECTION -> TABLET
      assertEquals(MedicationIconType.CAPSULE.name, playDecoded.medications[0].iconType)
      assertEquals(2, playDecoded.medications[0].unitsPerDose)
      assertEquals(MedicationIconType.TABLET.name, playDecoded.medications[1].iconType)
      // Spacing interval preserved, 24h clinical safety cap stripped in SuppleTrack
      assertEquals(6.0f, playDecoded.medications[1].minIntervalHours, 0.001f)
      assertEquals(0, playDecoded.medications[1].maxDailyDoses)
      assertEquals(MedicationIconType.LIQUID_DROPS.name, playDecoded.medications[2].iconType)
      assertEquals(MedicationIconType.TABLET.name, playDecoded.medications[3].iconType)
      assertEquals(FrequencyType.ONCE_DAILY, playDecoded.medications[3].frequencyType)

      // 2. Alternative v2 "supplements" + "servingLogs" JSON routine file imported into repository
      val supplementsRoutineJson =
        """
        {
          "schemaVersion": 2,
          "appName": "SuppleTrack",
          "packageName": "com.coutts.suppletrack",
          "supplements": [
            {
              "id": 77,
              "supplementName": "Omega-3 Fish Oil",
              "servingSize": "1000 mg",
              "unitsPerServing": 2,
              "frequencyType": "ONCE_DAILY",
              "scheduleTimes": ["08:30"],
              "supplyCount": 90,
              "restockThreshold": 14,
              "formType": "SOFTGEL",
              "trackStock": true
            }
          ],
          "servingLogs": [
            {
              "supplementId": 77,
              "scheduledDate": "2026-11-30",
              "scheduledTime": "08:30",
              "scheduledEpochMillis": 1764491400000,
              "status": "LOGGED",
              "actionAtEpochMillis": 1764491450000
            }
          ]
        }
        """.trimIndent()

      val importSummary = repository.importBackupJson(supplementsRoutineJson, ImportMode.REPLACE_ALL)
      assertEquals(1, importSummary.medicationsImported)
      assertEquals(1, importSummary.doseLogsImported)
      val restoredOmega = repository.observeAllMedications().first().single()
      assertEquals("Omega-3 Fish Oil", restoredOmega.name)
      assertEquals("1000 mg", restoredOmega.dosage)
      assertEquals(2, restoredOmega.unitsPerDose)
      assertEquals(90, restoredOmega.remainingPillCount)
      assertEquals(14, restoredOmega.lowStockThreshold)
      assertEquals(MedicationIconType.SOFTGEL, restoredOmega.resolvedIconType)

      // 3. Export from SuppleTrack keeps canonical "medications" & "doseLogs" keys for reverse import
      val suppleTrackExport =
        com.coutts.medtracker.data.backup.MedTrackerBackupSerializer.encodeBackup(
          medications = listOf(restoredOmega),
          doseLogs = emptyList(),
          exportedAtEpochMillis = 1_765_000_000_000L,
          isSupplementFlavor = true,
        )
      assertTrue(suppleTrackExport.contains("\"appName\": \"SuppleTrack\""))
      assertTrue(suppleTrackExport.contains("\"medications\""))
      assertTrue(suppleTrackExport.contains("\"doseLogs\""))
      val reverseDecoded =
        com.coutts.medtracker.data.backup.MedTrackerBackupSerializer
          .decodeBackup(suppleTrackExport, isSupplementFlavor = false)
          .getOrThrow()
      assertEquals("Omega-3 Fish Oil", reverseDecoded.medications.single().name)

      // 4. Play flavor ImportMode descriptions and validation errors omit "MedTracker" & "medication"
      ImportMode.entries.forEach { mode ->
        val desc = mode.descriptionForFlavor(isSupplementFlavor = true).lowercase()
        assertFalse(desc.contains("medication"))
        assertFalse(desc.contains("medtracker"))
      }
      val missingNameFailure =
        com.coutts.medtracker.data.backup.MedTrackerBackupSerializer.decodeBackup(
          rawJson = """{"schemaVersion":1,"supplements":[{"name":"   "}]}""",
          isSupplementFlavor = true,
        )
      assertTrue(missingNameFailure.isFailure)
      val errMsg = missingNameFailure.exceptionOrNull()?.message.orEmpty().lowercase()
      assertFalse(errMsg.contains("medication"))
      assertFalse(errMsg.contains("medtracker"))
    }

  @Test
  fun m3Expressive150_wholeScaleTypography_flavorSeedPalettes_andOledContrastDelineation() {
    val defaultType = com.coutts.medtracker.ui.theme.buildMedTrackerTypography(GoogleSansFlexFamily)
    val dyslexicType =
      com.coutts.medtracker.ui.theme.buildMedTrackerTypography(
        fontFamily = com.coutts.medtracker.ui.theme.OpenDyslexicFontFamily,
        dyslexiaFriendlyMetrics = true,
      )

    fun extractAllThirtyTokens(t: androidx.compose.material3.Typography) =
      listOf(
        t.displayLarge,
        t.displayMedium,
        t.displaySmall,
        t.headlineLarge,
        t.headlineMedium,
        t.headlineSmall,
        t.titleLarge,
        t.titleMedium,
        t.titleSmall,
        t.bodyLarge,
        t.bodyMedium,
        t.bodySmall,
        t.labelLarge,
        t.labelMedium,
        t.labelSmall,
        t.displayLargeEmphasized,
        t.displayMediumEmphasized,
        t.displaySmallEmphasized,
        t.headlineLargeEmphasized,
        t.headlineMediumEmphasized,
        t.headlineSmallEmphasized,
        t.titleLargeEmphasized,
        t.titleMediumEmphasized,
        t.titleSmallEmphasized,
        t.bodyLargeEmphasized,
        t.bodyMediumEmphasized,
        t.bodySmallEmphasized,
        t.labelLargeEmphasized,
        t.labelMediumEmphasized,
        t.labelSmallEmphasized,
      )

    val allDefault = extractAllThirtyTokens(defaultType)
    val allDyslexic = extractAllThirtyTokens(dyslexicType)
    assertEquals(30, allDefault.size)
    assertEquals(30, allDyslexic.size)
    allDefault.forEach { assertEquals(GoogleSansFlexFamily, it.fontFamily) }
    allDyslexic.forEach {
      assertEquals(com.coutts.medtracker.ui.theme.OpenDyslexicFontFamily, it.fontFamily)
    }
    assertTrue(dyslexicType.bodyLarge.letterSpacing.value > defaultType.bodyLarge.letterSpacing.value)
    assertTrue(dyslexicType.bodyLarge.lineHeight.value > defaultType.bodyLarge.lineHeight.value)

    val medLight =
      com.coutts.medtracker.ui.theme.defaultFlavorColorScheme(
        darkTheme = false,
        isSupplementFlavor = false,
      )
    val suppleLight =
      com.coutts.medtracker.ui.theme.defaultFlavorColorScheme(
        darkTheme = false,
        isSupplementFlavor = true,
      )
    assertEquals(com.coutts.medtracker.ui.theme.ClinicalBluePrimaryLight, medLight.primary)
    assertEquals(com.coutts.medtracker.ui.theme.WellnessEmeraldPrimaryLight, suppleLight.primary)
    assertTrue(medLight.primary != suppleLight.primary)

    val oled =
      com.coutts.medtracker.ui.theme
        .defaultFlavorColorScheme(darkTheme = true, isSupplementFlavor = false)
        .withPureOledBlack()
    assertEquals(Color.Black, oled.background)
    assertEquals(Color.Black, oled.surface)
    assertEquals(Color.Black, oled.surfaceContainerLowest)
    assertTrue(oled.surfaceContainerLow != Color.Black)
    assertTrue(oled.surfaceContainer != oled.surfaceContainerLow)
    assertTrue(oled.surfaceContainerHigh != oled.surfaceContainer)
    assertTrue(oled.surfaceContainerHighest != oled.surfaceContainerHigh)
  }

  @Test
  fun m3Expressive150_preferencesPersistDynamicColorAndDyslexicFont_andSplitButtonSnoozeDurations() =
    runTest {
      val tempDir = Files.createTempDirectory("medtracker_m3_150_prefs").toFile()
      try {
        val dataStore =
          PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempDir, "m3_150.preferences_pb") },
          )
        val prefsRepo = ThemePreferencesRepository(dataStore)
        val initial = prefsRepo.themePreferencesFlow.first()
        assertTrue(initial.useDynamicColor)
        assertFalse(initial.useDyslexicFont)

        prefsRepo.setUseDynamicColor(false)
        prefsRepo.setUseDyslexicFont(true)

        val updated = prefsRepo.themePreferencesFlow.first()
        assertFalse(updated.useDynamicColor)
        assertTrue(updated.useDyslexicFont)
      } finally {
        tempDir.deleteRecursively()
      }

      val medId =
        repository.saveMedication(
          MedicationEntity(
            name = "Vitamin D3",
            dosage = "2000 IU",
            frequencyType = FrequencyType.ONCE_DAILY,
            scheduledTimesCsv = "08:00",
            remainingPillCount = 30,
          ),
        )
      val baseNow = 1_765_000_000_000L
      listOf(15, 30, 60, 120).forEach { minutes ->
        repository.snoozeDose(
          medicationId = medId,
          scheduledDate = "2026-12-01",
          scheduledTime = "08:00",
          snoozeMinutes = minutes,
          nowMillis = baseNow,
        )
        val expectedMillis = baseNow + minutes * 60_000L
        assertEquals(expectedMillis, fakeScheduler.lastSnoozeTriggerMillis)
        assertEquals(
          expectedMillis,
          repository.getLogForDose(medId, "2026-12-01", "08:00")?.snoozedUntilEpochMillis,
        )
      }
    }

  @Test
  fun v2_0_0_exportAndRoundTripImport_preservesRealisticDatasetAcrossMedTrackerAndSuppleTrack() =
    runTest {
      val exportedAt = 1_796_205_600_000L // 2026-12-02T10:00:00Z

      // 1. Scheduled tablet with stock tracking & custom notes
      val tabletId =
        repository.saveMedication(
          MedicationEntity(
            name = "Atorvastatin",
            dosage = "20 mg",
            pillsPerDose = 1,
            unitsPerDose = 1,
            frequencyType = FrequencyType.TWICE_DAILY,
            scheduledTimesCsv = "08:00,20:00",
            remainingPillCount = 56,
            lowStockThreshold = 7,
            instructions = "Swallow whole",
            instructionNote = "With evening meal",
            iconType = MedicationIconType.TABLET.name,
            pillColorName = "OCEAN_BLUE",
            trackStock = true,
          ),
        )

      // 2. Multi-puff inhaler (2 puffs per dose)
      val inhalerId =
        repository.saveMedication(
          MedicationEntity(
            name = "Clenil Modulite",
            dosage = "100 mcg",
            pillsPerDose = 2,
            unitsPerDose = 2,
            frequencyType = FrequencyType.ONCE_DAILY,
            scheduledTimesCsv = "08:30",
            remainingPillCount = 180,
            lowStockThreshold = 20,
            instructionNote = "Rinse mouth after use",
            iconType = MedicationIconType.INHALER.name,
            trackStock = true,
          ),
        )

      // 3. PRN item WITH cooldown & 24h cap, stock tracking disabled (trackStock = false)
      val prnWithCapId =
        repository.saveMedication(
          MedicationEntity(
            name = "Paracetamol",
            dosage = "500 mg",
            pillsPerDose = 2,
            unitsPerDose = 2,
            frequencyType = FrequencyType.AS_NEEDED,
            scheduledTimesCsv = "",
            remainingPillCount = 0,
            lowStockThreshold = 0,
            instructions = "",
            instructionNote = "",
            minIntervalHours = 4.0f,
            maxDailyDoses = 4,
            iconType = MedicationIconType.ROUND_PILL.name,
            trackStock = false,
          ),
        )

      // 4. Anytime / PRN item with zero optional caps & empty notes
      val anytimeId =
        repository.saveMedication(
          MedicationEntity(
            name = "Electrolyte Powder",
            dosage = "1 scoop",
            pillsPerDose = 1,
            unitsPerDose = 1,
            frequencyType = FrequencyType.AS_NEEDED,
            scheduledTimesCsv = "",
            remainingPillCount = 30,
            lowStockThreshold = 5,
            instructions = "",
            instructionNote = "",
            minIntervalHours = 0f,
            maxDailyDoses = 0,
            iconType = MedicationIconType.POWDER_SCOOP.name,
            trackStock = true,
          ),
        )

      // Historical dose logs covering TAKEN (snoozedUntil = null), SNOOZED (snoozedUntil != null),
      // SKIPPED, and AS_NEEDED entries
      doseLogDao.upsertDoseLog(
        DoseLogEntity(
          medicationId = tabletId,
          scheduledDate = "2026-12-01",
          scheduledTime = "08:00",
          scheduledEpochMillis = exportedAt - 86_400_000L,
          status = DoseStatus.TAKEN,
          actionAtEpochMillis = exportedAt - 86_300_000L,
          snoozedUntilEpochMillis = null,
        ),
      )
      doseLogDao.upsertDoseLog(
        DoseLogEntity(
          medicationId = tabletId,
          scheduledDate = "2026-12-02",
          scheduledTime = "20:00",
          scheduledEpochMillis = exportedAt - 1_800_000L,
          status = DoseStatus.SNOOZED,
          actionAtEpochMillis = exportedAt - 1_800_000L,
          snoozedUntilEpochMillis = exportedAt + 1_800_000L,
        ),
      )
      doseLogDao.upsertDoseLog(
        DoseLogEntity(
          medicationId = inhalerId,
          scheduledDate = "2026-12-01",
          scheduledTime = "08:30",
          scheduledEpochMillis = exportedAt - 80_000_000L,
          status = DoseStatus.SKIPPED,
          actionAtEpochMillis = exportedAt - 79_900_000L,
          snoozedUntilEpochMillis = null,
        ),
      )
      doseLogDao.upsertDoseLog(
        DoseLogEntity(
          medicationId = prnWithCapId,
          scheduledDate = "2026-12-02",
          scheduledTime = "AS_NEEDED",
          scheduledEpochMillis = exportedAt - 3_600_000L,
          status = DoseStatus.TAKEN,
          actionAtEpochMillis = exportedAt - 3_600_000L,
          snoozedUntilEpochMillis = null,
        ),
      )
      doseLogDao.upsertDoseLog(
        DoseLogEntity(
          medicationId = anytimeId,
          scheduledDate = "2026-12-02",
          scheduledTime = "AS_NEEDED",
          scheduledEpochMillis = exportedAt - 7_200_000L,
          status = DoseStatus.TAKEN,
          actionAtEpochMillis = exportedAt - 7_200_000L,
          snoozedUntilEpochMillis = null,
        ),
      )

      // Run exact production repository export
      val exportedJson = repository.exportBackupJson(nowMillis = exportedAt)
      assertTrue(exportedJson.isNotBlank())
      assertTrue(exportedJson.contains("\"schemaVersion\": 1"))
      assertTrue(exportedJson.contains("\"appVersion\": \"${BuildConfig.VERSION_NAME}\""))

      // Verify decode into MedTracker (isSupplementFlavor = false): 100% fidelity including INHALER & maxDailyDoses
      val medTrackerDecoded =
        com.coutts.medtracker.data.backup.MedTrackerBackupSerializer
          .decodeBackup(exportedJson, isSupplementFlavor = false)
          .getOrThrow()
      assertEquals(1, medTrackerDecoded.schemaVersion)
      assertEquals(BuildConfig.VERSION_NAME, medTrackerDecoded.appVersion)
      assertEquals(4, medTrackerDecoded.medications.size)
      assertEquals(5, medTrackerDecoded.doseLogs.size)

      val decodedInhalerMed = medTrackerDecoded.medications.first { it.name == "Clenil Modulite" }
      assertEquals(MedicationIconType.INHALER.name, decodedInhalerMed.iconType)
      assertEquals(2, decodedInhalerMed.unitsPerDose)
      assertTrue(decodedInhalerMed.trackStock)

      val decodedPrnMed = medTrackerDecoded.medications.first { it.name == "Paracetamol" }
      assertFalse(decodedPrnMed.trackStock)
      assertEquals(4.0f, decodedPrnMed.minIntervalHours, 0.001f)
      assertEquals(4, decodedPrnMed.maxDailyDoses)

      // Verify decode into SuppleTrack (isSupplementFlavor = true): clinical forms & 24h caps sanitized cleanly
      val suppleTrackDecoded =
        com.coutts.medtracker.data.backup.MedTrackerBackupSerializer
          .decodeBackup(exportedJson, isSupplementFlavor = true)
          .getOrThrow()
      assertEquals(1, suppleTrackDecoded.schemaVersion)
      assertEquals(BuildConfig.VERSION_NAME, suppleTrackDecoded.appVersion)
      assertEquals(4, suppleTrackDecoded.medications.size)
      assertEquals(5, suppleTrackDecoded.doseLogs.size)

      val sanitizedInhaler = suppleTrackDecoded.medications.first { it.name == "Clenil Modulite" }
      assertEquals(MedicationIconType.CAPSULE.name, sanitizedInhaler.iconType)
      assertEquals(2, sanitizedInhaler.unitsPerDose)

      val sanitizedPrn = suppleTrackDecoded.medications.first { it.name == "Paracetamol" }
      assertEquals(MedicationIconType.TABLET.name, sanitizedPrn.iconType)
      assertEquals(0, sanitizedPrn.maxDailyDoses)
      assertFalse(sanitizedPrn.trackStock)

      // Full Repository REPLACE_ALL round-trip into a fresh database
      val targetMedDao = InMemoryMedicationDao()
      val targetLogDao = InMemoryDoseLogDao()
      val targetRepo =
        MedicationRepository(
          medicationDao = targetMedDao,
          doseLogDao = targetLogDao,
          alarmScheduler = FakeReminderScheduler(),
          liveUpdateController = FakeLiveUpdateController(),
          refillAlertController = FakeRefillAlertController(),
          widgetRefresher = WidgetRefresherContract {},
          shortcutSyncer = ShortcutSyncContract {},
          transactionRunner = { block -> block() },
        )

      val importSummary = targetRepo.importBackupJson(exportedJson, ImportMode.REPLACE_ALL)
      assertEquals(4, importSummary.medicationsImported)
      assertEquals(5, importSummary.doseLogsImported)

      val restoredMeds = targetMedDao.getAllMedicationsOnce()
      val restoredLogs = targetLogDao.getAllLogsOnce()
      assertEquals(4, restoredMeds.size)
      assertEquals(5, restoredLogs.size)

      val snoozedLog = restoredLogs.first { it.status == DoseStatus.SNOOZED }
      assertEquals(exportedAt + 1_800_000L, snoozedLog.snoozedUntilEpochMillis)
      assertEquals(exportedAt - 1_800_000L, snoozedLog.scheduledEpochMillis)

      val takenTabletLog =
        restoredLogs.first { it.scheduledDate == "2026-12-01" && it.scheduledTime == "08:00" }
      assertNull(takenTabletLog.snoozedUntilEpochMillis)
      assertEquals(exportedAt - 86_400_000L, takenTabletLog.scheduledEpochMillis)
      assertEquals(exportedAt - 86_300_000L, takenTabletLog.actionAtEpochMillis)
    }

  @Test
  fun v2_0_0_exportEmptyDatabase_producesValidSchemaAndReImportsCleanly() =
    runTest {
      // Confirm database starts completely empty (0 items, 0 logs)
      assertEquals(0, medicationDao.getAllMedicationsOnce().size)
      assertEquals(0, doseLogDao.getAllLogsOnce().size)

      val emptyBackupJson = repository.exportBackupJson(nowMillis = 1_796_205_600_000L)
      assertTrue(emptyBackupJson.isNotBlank())
      assertTrue(emptyBackupJson.contains("\"schemaVersion\": 1"))
      assertTrue(emptyBackupJson.contains("\"appVersion\": \"${BuildConfig.VERSION_NAME}\""))

      val decodedFull =
        com.coutts.medtracker.data.backup.MedTrackerBackupSerializer
          .decodeBackup(emptyBackupJson, isSupplementFlavor = false)
          .getOrThrow()
      assertTrue(decodedFull.medications.isEmpty())
      assertTrue(decodedFull.doseLogs.isEmpty())

      val decodedPlay =
        com.coutts.medtracker.data.backup.MedTrackerBackupSerializer
          .decodeBackup(emptyBackupJson, isSupplementFlavor = true)
          .getOrThrow()
      assertTrue(decodedPlay.medications.isEmpty())
      assertTrue(decodedPlay.doseLogs.isEmpty())

      // Seed one item then REPLACE_ALL with the empty backup -> clears cleanly with zero crash
      repository.saveMedication(
        MedicationEntity(
          name = "Temporary Seed",
          dosage = "10 mg",
          remainingPillCount = 10,
        ),
      )
      assertEquals(1, medicationDao.getAllMedicationsOnce().size)

      val summary = repository.importBackupJson(emptyBackupJson, ImportMode.REPLACE_ALL)
      assertEquals(0, summary.medicationsImported)
      assertEquals(0, summary.doseLogsImported)
      assertEquals(0, medicationDao.getAllMedicationsOnce().size)
      assertEquals(0, doseLogDao.getAllLogsOnce().size)
    }

  @Test
  fun v2_0_0_backupFilenamesAreCanonicalIso_andSafOutputStreamHandlesUnsupportedWtModeAndTruncates() {
    val sampleDate = LocalDate.of(2026, 12, 2)
    val originalLocale = java.util.Locale.getDefault()
    try {
      listOf(
        java.util.Locale.UK,
        java.util.Locale.US,
        java.util.Locale.forLanguageTag("ar-SA"),
      ).forEach { locale ->
        java.util.Locale.setDefault(locale)
        val medFileName =
          com.coutts.medtracker.data.backup.MedTrackerBackupSerializer.suggestedBackupFileName(
            date = sampleDate,
            isSupplementFlavor = false,
          )
        val suppleFileName =
          com.coutts.medtracker.data.backup.MedTrackerBackupSerializer.suggestedBackupFileName(
            date = sampleDate,
            isSupplementFlavor = true,
          )
        val csvMedName =
          MedicationCsvManager.suggestedExportFileName(
            date = sampleDate,
            isSupplementFlavor = false,
          )
        val csvSuppleName =
          MedicationCsvManager.suggestedExportFileName(
            date = sampleDate,
            isSupplementFlavor = true,
          )

        assertEquals("medtracker_backup_2026-12-02.json", medFileName)
        assertEquals("suppletrack_backup_2026-12-02.json", suppleFileName)
        assertEquals("medtracker_medications_2026-12-02.csv", csvMedName)
        assertEquals("suppletrack_stack_2026-12-02.csv", csvSuppleName)
        assertFalse(medFileName.contains(":"))
        assertFalse(medFileName.contains("/"))
        assertFalse(suppleFileName.contains(":"))
        assertFalse(suppleFileName.contains("/"))
      }
    } finally {
      java.util.Locale.setDefault(originalLocale)
    }

    // Verify SAF stream mode fallback ("wt" throws FileNotFoundException -> "w" throws IllegalArgumentException -> default succeeds & truncates!)
    val tempDir = Files.createTempDirectory("medtracker_saf_stream_test").toFile()
    try {
      val targetFile = File(tempDir, "existing_longer_backup.json")
      targetFile.writeText("X".repeat(2_048), Charsets.UTF_8)
      val requestedModes = mutableListOf<String?>()

      com.coutts.medtracker.data.backup.MedTrackerBackupSerializer.openTruncatedOutputStream { mode ->
        requestedModes += mode
        when (mode) {
          "wt" -> throw java.io.FileNotFoundException("Unsupported mode: wt")
          "w" -> throw IllegalArgumentException("Unsupported mode: w")
          else -> java.io.FileOutputStream(targetFile)
        }
      }.use { stream ->
        stream.bufferedWriter(Charsets.UTF_8).apply {
          write("{\"schemaVersion\":1}")
          flush()
        }
      }

      assertEquals(listOf("wt", "w", null), requestedModes)
      assertEquals("{\"schemaVersion\":1}", targetFile.readText(Charsets.UTF_8))
    } finally {
      tempDir.deleteRecursively()
    }

    assertEquals(
      "patient-services.co.uk",
      com.coutts.medtracker.ui.settings.extractCleanDomainOrFallback(
        "https://www.patient-services.co.uk/repeat/order?id=42",
      ),
    )
    assertEquals(
      "nhs.uk",
      com.coutts.medtracker.ui.settings.extractCleanDomainOrFallback("www.nhs.uk/app"),
    )
    assertEquals(
      "Not set",
      com.coutts.medtracker.ui.settings.extractCleanDomainOrFallback("   "),
    )
  }

  @Test
  fun v2_1_0_importDeduplication_transactionalSafety_jsonArrayList_andBroadcastReceiverAudit() =
    runTest {
      // 1. Importing the exact same JSON backup twice in MERGE mode must NOT create duplicate medications
      val medId =
        repository.saveMedication(
          MedicationEntity(
            name = "Ramipril",
            dosage = "5 mg",
            frequencyType = FrequencyType.ONCE_DAILY,
            scheduledTimesCsv = "08:00",
            remainingPillCount = 28,
            lowStockThreshold = 7,
          ),
        )
      doseLogDao.upsertDoseLog(
        DoseLogEntity(
          medicationId = medId,
          scheduledDate = "2026-12-05",
          scheduledTime = "08:00",
          scheduledEpochMillis = 1_796_457_600_000L,
          status = DoseStatus.TAKEN,
          actionAtEpochMillis = 1_796_457_660_000L,
        ),
      )

      val backupJson = repository.exportBackupJson(nowMillis = 1_796_460_000_000L)
      val widgetBefore = widgetRefreshCount
      val shortcutBefore = shortcutSyncCount

      val firstMerge = repository.importBackupJson(backupJson, ImportMode.MERGE)
      val secondMerge = repository.importBackupJson(backupJson, ImportMode.MERGE)

      // Zero duplicate medications created on repeated MERGE imports; logs upserted cleanly
      assertEquals(0, firstMerge.medicationsImported)
      assertEquals(0, secondMerge.medicationsImported)
      assertEquals(1, medicationDao.getAllMedicationsOnce().size)
      assertEquals(1, doseLogDao.getAllLogsOnce().size)
      assertTrue(widgetRefreshCount >= widgetBefore + 2)
      assertTrue(shortcutSyncCount >= shortcutBefore + 2)
      assertTrue(fakeScheduler.scheduledMedicationIds.contains(medId))

      // 2. Importing the exact same CSV twice must NOT duplicate existing medications
      val exportedCsv = repository.exportMedicationsCsv()
      val repeatCsvSummary = repository.importMedicationsFromCsv(exportedCsv)
      assertEquals(0, repeatCsvSummary.importedCount)
      assertEquals(1, medicationDao.getAllMedicationsOnce().size)

      // 3. Standalone top-level JSON medication-list array (without wrapper object or explicit IDs)
      val standaloneJsonList =
        """
        [
          { "name": "Magnesium Glycinate", "dosage": "200 mg", "frequencyType": "ONCE_DAILY", "scheduledTimesCsv": "21:30", "remainingPillCount": 60 },
          { "name": "Vitamin B12", "dosage": "1000 mcg", "frequencyType": "ONCE_DAILY", "scheduledTimesCsv": "08:00", "remainingPillCount": 90 }
        ]
        """.trimIndent()
      val listImportSummary = repository.importBackupJson(standaloneJsonList, ImportMode.MERGE)
      assertEquals(2, listImportSummary.medicationsImported)
      assertEquals(3, medicationDao.getAllMedicationsOnce().size)

      // 4. Malformed record mid-file aborts BEFORE touching existing medications or alarms in REPLACE_ALL
      val malformedMidArrayJson =
        """
        {
          "schemaVersion": 1,
          "medications": [
            { "id": 1, "name": "Valid First Item", "dosage": "10 mg", "remainingPillCount": 30 },
            { "id": 2, "name": "   ", "dosage": "20 mg", "remainingPillCount": 30 }
          ],
          "doseLogs": []
        }
        """.trimIndent()
      val failedRestore =
        runCatching { repository.importBackupJson(malformedMidArrayJson, ImportMode.REPLACE_ALL) }
      assertTrue(failedRestore.isFailure)
      assertEquals(3, medicationDao.getAllMedicationsOnce().size)
      assertTrue(fakeScheduler.scheduledMedicationIds.isNotEmpty())

      // 5. Boot, Package-Replaced, Time/Timezone/Locale, and Exact-Alarm permission broadcasts
      val supportedActions =
        listOf(
          android.content.Intent.ACTION_LOCKED_BOOT_COMPLETED,
          android.content.Intent.ACTION_BOOT_COMPLETED,
          android.content.Intent.ACTION_MY_PACKAGE_REPLACED,
          android.content.Intent.ACTION_DATE_CHANGED,
          android.content.Intent.ACTION_TIME_CHANGED,
          android.content.Intent.ACTION_TIMEZONE_CHANGED,
          android.content.Intent.ACTION_LOCALE_CHANGED,
          android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
      supportedActions.forEach { action ->
        assertTrue(
          "Expected BootAndTimeChangeReceiver to support $action",
          com.coutts.medtracker.alarm.BootAndTimeChangeReceiver.isSupportedSystemAction(action),
        )
      }
      assertFalse(
        com.coutts.medtracker.alarm.BootAndTimeChangeReceiver.isSupportedSystemAction(
          "android.intent.action.AIRPLANE_MODE",
        ),
      )
    }
}

private class FakeRefillAlertController : RefillAlertControllerContract {
  val firedAlerts = mutableListOf<Medication>()
  val dismissedMedicationIds = mutableSetOf<Long>()

  override fun evaluateAndNotifyIfNeeded(
    updatedMedication: Medication,
    previousStock: Int,
  ) {
    if (
      RefillAlertManager.shouldFireRefillAlert(
        previousStock = previousStock,
        newStock = updatedMedication.stockCount,
        refillThreshold = updatedMedication.refillThreshold,
      )
    ) {
      firedAlerts.add(updatedMedication)
    }
  }

  override fun dismissRefillAlert(medicationId: Long) {
    dismissedMedicationIds.add(medicationId)
  }
}

private class FakeLiveUpdateController : LiveUpdateControllerContract {
  var isLiveDoseVisible = false
  var dismissLiveDoseCallCount = 0

  override fun dismissLiveDose() {
    isLiveDoseVisible = false
    dismissLiveDoseCallCount++
  }

  override fun dismissLiveUpdate(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  ) {
    isLiveDoseVisible = false
  }

  override fun dismissAllForMedication(
    medication: Medication,
    dateString: String,
  ) {
    isLiveDoseVisible = false
  }

  override fun promoteOrRefreshLiveUpdate(
    medication: Medication,
    scheduledDate: String,
    scheduledTime: String,
    scheduledTimeMillis: Long,
    nowMillis: Long,
    forcePromote: Boolean,
  ) {
    isLiveDoseVisible = true
  }
}

private class FakeReminderScheduler : ReminderSchedulerContract {
  val scheduledMedicationIds = mutableSetOf<Long>()
  var scheduleMedicationAlarmsCallCount = 0
  var lastSnoozeTriggerMillis: Long? = null
  var lastSlotSnoozeTriggerMillis: Long? = null

  override fun canScheduleExactAlarms(): Boolean = true

  override fun scheduleMedicationAlarms(medication: MedicationEntity) {
    scheduleMedicationAlarmsCallCount++
    scheduledMedicationIds.add(medication.id)
  }

  override fun scheduleSingleSlotNextAlarm(
    medication: MedicationEntity,
    timeSlotIndex: Int,
    scheduledTime: String,
  ) {
    scheduledMedicationIds.add(medication.id)
  }

  override fun cancelMedicationAlarms(medication: MedicationEntity) {
    scheduledMedicationIds.remove(medication.id)
  }

  override fun scheduleSnoozeAlarm(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    triggerAtMillis: Long,
  ) {
    lastSnoozeTriggerMillis = triggerAtMillis
  }

  override fun scheduleSlotSnoozeAlarm(
    scheduledDate: String,
    scheduledTime: String,
    triggerAtMillis: Long,
  ) {
    lastSlotSnoozeTriggerMillis = triggerAtMillis
  }

  override fun cancelSlotSnoozeAlarm(
    scheduledDate: String,
    scheduledTime: String,
  ) {
    lastSlotSnoozeTriggerMillis = null
  }

  override fun cancelSnoozeAlarm(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  ) {
    lastSnoozeTriggerMillis = null
  }

  override fun scheduleImmediateTestAlarm(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    delayMillis: Long,
  ) = Unit
}

private class InMemoryMedicationDao : MedicationDao {
  private var autoId = 1L
  private val state = MutableStateFlow<List<MedicationEntity>>(emptyList())

  override fun observeAllMedications(): Flow<List<MedicationEntity>> =
    state.map { list -> list.sortedWith(compareByDescending<MedicationEntity> { it.isActive }.thenBy { it.name }) }

  override fun observeActiveMedications(): Flow<List<MedicationEntity>> =
    state.map { list -> list.filter { it.isActive } }

  override suspend fun getAllMedicationsOnce(): List<MedicationEntity> = state.value

  override suspend fun getActiveMedicationsOnce(): List<MedicationEntity> =
    state.value.filter { it.isActive }

  override suspend fun getMedicationById(id: Long): MedicationEntity? =
    state.value.firstOrNull { it.id == id }

  override suspend fun insertMedication(medication: MedicationEntity): Long {
    val assignedId = if (medication.id > 0L) medication.id else autoId++
    val entity = medication.copy(id = assignedId)
    state.value = state.value.filterNot { it.id == assignedId } + entity
    return assignedId
  }

  override suspend fun insertMedications(medications: List<MedicationEntity>): List<Long> =
    medications.map { insertMedication(it) }

  override suspend fun updateMedication(medication: MedicationEntity) {
    state.value = state.value.map { if (it.id == medication.id) medication else it }
  }

  override suspend fun updateRemainingPills(id: Long, newCount: Int) {
    state.value =
      state.value.map { if (it.id == id) it.copy(remainingPillCount = newCount) else it }
  }

  override suspend fun deleteMedicationById(id: Long) {
    state.value = state.value.filterNot { it.id == id }
  }

  override suspend fun deleteAllMedications() {
    state.value = emptyList()
  }
}

private class InMemoryDoseLogDao : DoseLogDao {
  private var autoId = 1L
  private val state = MutableStateFlow<List<DoseLogEntity>>(emptyList())

  override fun observeLogsForDate(scheduledDate: String): Flow<List<DoseLogEntity>> =
    state.map { list -> list.filter { it.scheduledDate == scheduledDate } }

  override fun observeLogsForDateRange(
    startDateInclusive: String,
    endDateInclusive: String,
  ): Flow<List<DoseLogEntity>> =
    state.map { list ->
      list
        .filter { it.scheduledDate >= startDateInclusive && it.scheduledDate <= endDateInclusive }
        .sortedWith(compareBy<DoseLogEntity> { it.scheduledDate }.thenBy { it.scheduledTime })
    }

  override suspend fun getLogsForDateOnce(scheduledDate: String): List<DoseLogEntity> =
    state.value.filter { it.scheduledDate == scheduledDate }.sortedBy { it.scheduledTime }

  override fun observeTakenLogsSince(cutoffEpochMillis: Long): Flow<List<DoseLogEntity>> =
    state.map { list ->
      list
        .filter { it.status == DoseStatus.TAKEN && it.actionAtEpochMillis >= cutoffEpochMillis }
        .sortedByDescending { it.actionAtEpochMillis }
    }

  override suspend fun getTakenLogsForMedSince(
    medicationId: Long,
    cutoffEpochMillis: Long,
  ): List<DoseLogEntity> =
    state.value
      .filter {
        it.medicationId == medicationId &&
          it.status == DoseStatus.TAKEN &&
          it.actionAtEpochMillis >= cutoffEpochMillis
      }
      .sortedByDescending { it.actionAtEpochMillis }

  override suspend fun getAllLogsOnce(): List<DoseLogEntity> = state.value

  override suspend fun getLogForDose(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  ): DoseLogEntity? =
    state.value.firstOrNull {
      it.medicationId == medicationId &&
        it.scheduledDate == scheduledDate &&
        it.scheduledTime == scheduledTime
    }

  override suspend fun upsertDoseLog(log: DoseLogEntity): Long {
    val assignedId = if (log.id > 0L) log.id else autoId++
    val updated = log.copy(id = assignedId)
    state.value =
      state.value.filterNot {
        it.id == assignedId ||
          (it.medicationId == log.medicationId &&
            it.scheduledDate == log.scheduledDate &&
            it.scheduledTime == log.scheduledTime)
      } + updated
    return assignedId
  }

  override suspend fun insertLogs(logs: List<DoseLogEntity>) {
    logs.forEach { upsertDoseLog(it) }
  }

  override suspend fun deleteLogForDose(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  ) {
    state.value =
      state.value.filterNot {
        it.medicationId == medicationId &&
          it.scheduledDate == scheduledDate &&
          it.scheduledTime == scheduledTime
      }
  }

  override suspend fun deleteAllLogs() {
    state.value = emptyList()
  }
}
