package com.coutts.medtracker

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.VectorDrawable
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.coutts.medtracker.data.TodayDashboardData
import com.coutts.medtracker.data.model.DoseLogEntity
import com.coutts.medtracker.data.model.DoseStatus
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.data.model.PillColorPreset
import com.coutts.medtracker.data.model.TodayDoseItem
import com.coutts.medtracker.ui.PermissionStatus
import com.coutts.medtracker.ui.screens.MedicationEditorDialog
import com.coutts.medtracker.ui.screens.TodayDashboardScreen
import com.coutts.medtracker.ui.settings.WidgetCustomizationScreen
import com.coutts.medtracker.ui.theme.MedTrackerTheme
import com.coutts.medtracker.widget.WidgetBackgroundStyle
import com.coutts.medtracker.widget.WidgetShapePreset
import com.coutts.medtracker.widget.WidgetStyleConfig
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MedTrackerUiAndPrivacyTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Test
  fun manifest_doesNotRequestInternetPermission() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val packageInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS,
      )
    val requestedPermissions = packageInfo.requestedPermissions?.toList().orEmpty()
    assertFalse(
      "INTERNET permission must NOT be present in MedTracker",
      requestedPermissions.contains(Manifest.permission.INTERNET),
    )
    assertTrue(
      "ACCESS_NETWORK_STATE must remain present for WorkManager / Glance SessionWorker",
      requestedPermissions.contains(Manifest.permission.ACCESS_NETWORK_STATE),
    )
    assertFalse(
      "CAMERA permission must NOT be requested (zero-permission system contracts only)",
      requestedPermissions.contains(Manifest.permission.CAMERA),
    )
    assertTrue(
      "POST_NOTIFICATIONS must be declared in AndroidManifest.xml",
      requestedPermissions.contains(Manifest.permission.POST_NOTIFICATIONS),
    )
    assertTrue(
      "SCHEDULE_EXACT_ALARM must be declared in AndroidManifest.xml",
      requestedPermissions.contains(Manifest.permission.SCHEDULE_EXACT_ALARM),
    )
    assertFalse(
      "USE_EXACT_ALARM must NOT conflict with SCHEDULE_EXACT_ALARM",
      requestedPermissions.contains(Manifest.permission.USE_EXACT_ALARM),
    )

    // Verify custom initialLayout & previewLayout inflate cleanly and replace glance_default_loading_layout
    val inflater = android.view.LayoutInflater.from(context)
    val initialLoadingView = inflater.inflate(R.layout.widget_initial_loading, null)
    org.junit.Assert.assertNotNull(initialLoadingView)
    val previewView = inflater.inflate(R.layout.widget_preview, null)
    org.junit.Assert.assertNotNull(previewView)
    val appWidgetInfo =
      android.appwidget.AppWidgetManager.getInstance(context)
        .getInstalledProvidersForPackage(context.packageName, null)
        .firstOrNull()
    org.junit.Assert.assertNotNull(appWidgetInfo)
    assertEquals(R.layout.widget_initial_loading, appWidgetInfo?.initialLayout)
    assertEquals(R.layout.widget_preview, appWidgetInfo?.previewLayout)

    // Verify SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED is handled by BootAndTimeChangeReceiver
    val exactAlarmReceivers =
      context.packageManager.queryBroadcastReceivers(
        android.content.Intent(
          android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        ).setPackage(context.packageName),
        0,
      )
    assertTrue(
      "BootAndTimeChangeReceiver must listen for SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
      exactAlarmReceivers.any {
        it.activityInfo.name == com.coutts.medtracker.alarm.BootAndTimeChangeReceiver::class.java.name
      },
    )

    // Verify QuickShortcutTrampolineActivity resolves both scheduled and PRN quick-log actions
    val nextDueShortcutActivities =
      context.packageManager.queryIntentActivities(
        android.content.Intent(
          com.coutts.medtracker.ui.shortcuts.QuickShortcutTrampolineActivity.ACTION_QUICK_LOG_NEXT_DUE,
        ).setPackage(context.packageName),
        0,
      )
    assertTrue(
      nextDueShortcutActivities.any {
        it.activityInfo.name ==
          com.coutts.medtracker.ui.shortcuts.QuickShortcutTrampolineActivity::class.java.name
      },
    )
  }

  @Test
  fun todayDashboard_displaysLowStockBadge_quickRestock_andTakeSnoozeButtons() {
    val lowStockMed =
      MedicationEntity(
        id = 1L,
        name = "Lisinopril",
        dosage = "10 mg",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "08:00",
        remainingPillCount = 4,
        lowStockThreshold = 5,
      )
    val doseItem =
      TodayDoseItem(
        medication = lowStockMed,
        scheduledDate = "2026-11-18",
        scheduledTime = "08:00",
        scheduledEpochMillis = 1_700_000_000_000L,
        log = null,
      )

    composeTestRule.setContent {
      MedTrackerTheme {
        TodayDashboardScreen(
          dashboard =
            TodayDashboardData(
              date = LocalDate.of(2026, 11, 18),
              scheduledDoses = listOf(doseItem),
              asNeededMedications = emptyList(),
              asNeededTakenCountToday = emptyMap(),
              lowStockMedications = listOf(lowStockMed),
              totalMedicationsCount = 1,
            ),
          permissions = PermissionStatus(),
          onTakeDose = {},
          onSnoozeDose = {},
          onUndoTakeDose = {},
          onLogPrnDose = {},
          onRefillMedication = { _, _ -> },
          onAddMedicationClick = {},
          onOpenMedicationsTab = {},
          onRequestNotificationPermission = {},
          onOpenExactAlarmSettings = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Lisinopril").assertIsDisplayed()
    composeTestRule.onNodeWithText("Low Stock: 4 left").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("+ Refill / Add Stock").performScrollTo().assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Take Lisinopril, 10 mg, scheduled for 8:00 AM")
      .performScrollTo()
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Snooze Lisinopril, 10 mg, for 15 minutes from now")
      .performScrollTo()
      .assertIsDisplayed()
  }

  @Test
  fun todayDashboard_groupsMultipleMedsUnderSingleTimeHeader_andExposesBatchTakeAll() {
    val med1 =
      MedicationEntity(
        id = 1L,
        name = "Amlodipine",
        dosage = "5 mg",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "08:00",
        remainingPillCount = 28,
      )
    val med2 =
      MedicationEntity(
        id = 2L,
        name = "Ramipril",
        dosage = "10 mg",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "08:00",
        remainingPillCount = 28,
      )
    val doses =
      listOf(
        TodayDoseItem(
          medication = med1,
          scheduledDate = "2026-11-18",
          scheduledTime = "08:00",
          scheduledEpochMillis = 1_700_000_000_000L,
          log = null,
        ),
        TodayDoseItem(
          medication = med2,
          scheduledDate = "2026-11-18",
          scheduledTime = "08:00",
          scheduledEpochMillis = 1_700_000_000_000L,
          log = null,
        ),
      )

    composeTestRule.setContent {
      MedTrackerTheme {
        TodayDashboardScreen(
          dashboard =
            TodayDashboardData(
              date = LocalDate.of(2026, 11, 18),
              scheduledDoses = doses,
              asNeededMedications = emptyList(),
              asNeededTakenCountToday = emptyMap(),
              lowStockMedications = emptyList(),
              totalMedicationsCount = 2,
            ),
          permissions = PermissionStatus(),
          onTakeDose = {},
          onSnoozeDose = {},
          onUndoTakeDose = {},
          onLogPrnDose = {},
          onRefillMedication = { _, _ -> },
          onAddMedicationClick = {},
          onOpenMedicationsTab = {},
          onRequestNotificationPermission = {},
          onOpenExactAlarmSettings = {},
        )
      }
    }

    composeTestRule.onNodeWithText("08:00").assertIsDisplayed()
    composeTestRule.onNodeWithText("2 meds").assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Mark all 08:00 medications taken")
      .assertIsDisplayed()
  }

  @Test
  fun todayDashboard_hidesTakenScheduledMeds_andShowsCompletionCardWhileKeepingPrnVisible() {
    val scheduledMed =
      MedicationEntity(
        id = 1L,
        name = "Amlodipine",
        dosage = "5 mg",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "08:00",
        remainingPillCount = 27,
      )
    val prnMed =
      MedicationEntity(
        id = 2L,
        name = "Paracetamol",
        dosage = "500 mg",
        frequencyType = FrequencyType.AS_NEEDED,
        remainingPillCount = 16,
      )
    val takenDose =
      TodayDoseItem(
        medication = scheduledMed,
        scheduledDate = "2026-11-18",
        scheduledTime = "08:00",
        scheduledEpochMillis = 1_700_000_000_000L,
        log =
          DoseLogEntity(
            id = 10L,
            medicationId = 1L,
            scheduledDate = "2026-11-18",
            scheduledTime = "08:00",
            scheduledEpochMillis = 1_700_000_000_000L,
            status = DoseStatus.TAKEN,
            actionAtEpochMillis = 1_700_000_000_000L,
          ),
      )

    composeTestRule.setContent {
      MedTrackerTheme {
        TodayDashboardScreen(
          dashboard =
            TodayDashboardData(
              date = LocalDate.of(2026, 11, 18),
              scheduledDoses = listOf(takenDose),
              asNeededMedications = listOf(prnMed),
              asNeededTakenCountToday = emptyMap(),
              lowStockMedications = emptyList(),
              totalMedicationsCount = 2,
            ),
          permissions = PermissionStatus(),
          onTakeDose = {},
          onSnoozeDose = {},
          onUndoTakeDose = {},
          onLogPrnDose = {},
          onRefillMedication = { _, _ -> },
          onAddMedicationClick = {},
          onOpenMedicationsTab = {},
          onRequestNotificationPermission = {},
          onOpenExactAlarmSettings = {},
        )
      }
    }

    composeTestRule
      .onNodeWithText("All scheduled medications taken for today")
      .assertIsDisplayed()
    composeTestRule.onNodeWithText("Paracetamol").assertIsDisplayed()
  }

  @Test
  fun medicationEditor_defaultsToTablet_andAllowsSelectingRoundPillOrCapsule() {
    var savedMed: MedicationEntity? = null
    composeTestRule.setContent {
      MedTrackerTheme {
        MedicationEditorDialog(
          initialMedication = null,
          onDismiss = {},
          onSave = { savedMed = it },
        )
      }
    }

    // Progressive disclosure: Form & colour and Instructions start collapsed above the fold
    composeTestRule
      .onAllNodesWithContentDescription("Medication Shape: Tablet")
      .assertCountEquals(0)

    // Tap the 48.dp Live Preview Avatar (or Form & colour row) to expand Form & colour inline
    composeTestRule
      .onNodeWithContentDescription("Live preview: Tablet. Tap to toggle Form & colour")
      .assertIsDisplayed()
      .performClick()

    composeTestRule
      .onNodeWithContentDescription("Medication Shape: Tablet")
      .assertIsDisplayed()
      .assertIsSelected()

    composeTestRule
      .onNodeWithContentDescription("Medication Shape: Capsule")
      .performClick()
    composeTestRule
      .onNodeWithContentDescription("Medication Shape: Capsule")
      .assertIsSelected()

    composeTestRule
      .onNodeWithContentDescription("Medication Shape: ${MedicationIconType.ROUND_PILL.label}")
      .performClick()
    composeTestRule
      .onNodeWithContentDescription("Medication Shape: Round Pill")
      .assertIsSelected()

    composeTestRule
      .onNodeWithContentDescription("Pill Colour: ${PillColorPreset.DEFAULT.label}")
      .assertIsDisplayed()
      .assertIsSelected()

    composeTestRule
      .onNodeWithContentDescription("Pill Colour: ${PillColorPreset.SKY_BLUE.label}")
      .performClick()
    composeTestRule
      .onNodeWithContentDescription("Pill Colour: Sky Blue")
      .assertIsSelected()

    // Expand Instructions row inline and select "With food"
    composeTestRule
      .onNodeWithContentDescription("Instructions: Optional")
      .performScrollTo()
      .performClick()

    composeTestRule
      .onNodeWithContentDescription("Instruction suggestion: With food")
      .performScrollTo()
      .performClick()
    composeTestRule
      .onNodeWithContentDescription("Instruction suggestion: With food")
      .assertIsSelected()

    // Enter name only (Strength optional, Track supply off by default) and tap sticky Save Medication
    composeTestRule
      .onNodeWithContentDescription("Medication name")
      .performScrollTo()
      .performTextInput("Cetirizine")
    composeTestRule
      .onNodeWithContentDescription("Save Medication")
      .performClick()

    org.junit.Assert.assertNotNull(savedMed)
    assertFalse(savedMed!!.trackStock)
    assertEquals("", savedMed!!.dosage)
  }

  @Test
  fun widgetCustomizationScreen_displaysUpNextPreview_andAllowsSelectingShapeAndSaving() {
    var savedConfig: WidgetStyleConfig? = null
    composeTestRule.setContent {
      MedTrackerTheme {
        WidgetCustomizationScreen(
          initialConfig = WidgetStyleConfig(),
          onSave = { savedConfig = it },
          onCancel = {},
        )
      }
    }

    composeTestRule.onNodeWithText("20:00").assertIsDisplayed()
    composeTestRule.onNodeWithText("3 meds").assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Mark taken preview badge").assertIsDisplayed()

    composeTestRule
      .onNodeWithContentDescription("Widget background: OLED Black")
      .performClick()
    composeTestRule
      .onNodeWithContentDescription("Widget shape preset: 4-Leaf Clover")
      .performClick()
    composeTestRule
      .onNodeWithContentDescription("Save Widget Style and update home screen widget")
      .performClick()

    assertEquals(
      WidgetStyleConfig(
        shapePreset = WidgetShapePreset.CLOVER_4,
        backgroundStyle = WidgetBackgroundStyle.PURE_BLACK_OLED,
      ),
      savedConfig,
    )
  }

  @Test
  fun adaptiveLauncherIcon_hasTransparentVectorMonochromeLayer() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val launcherDrawable = context.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable
    val roundLauncherDrawable = context.getDrawable(R.mipmap.ic_launcher_round) as AdaptiveIconDrawable

    assertTrue(launcherDrawable.background is VectorDrawable)
    assertTrue(launcherDrawable.foreground is VectorDrawable)
    assertTrue(launcherDrawable.monochrome is VectorDrawable)
    assertTrue(roundLauncherDrawable.background is VectorDrawable)
    assertTrue(roundLauncherDrawable.foreground is VectorDrawable)
    assertTrue(roundLauncherDrawable.monochrome is VectorDrawable)
    assertEquals(Color.WHITE, context.getColor(R.color.ic_launcher_background))

    val bgBitmap = Bitmap.createBitmap(108, 108, Bitmap.Config.ARGB_8888)
    val bgCanvas = Canvas(bgBitmap)
    val bgDrawable = context.getDrawable(R.drawable.ic_launcher_background)!!
    bgDrawable.setBounds(0, 0, 108, 108)
    bgDrawable.draw(bgCanvas)
    assertEquals(Color.WHITE, bgBitmap.getPixel(54, 54))

    val bitmap = Bitmap.createBitmap(108, 108, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val monoDrawable = context.getDrawable(R.drawable.ic_launcher_monochrome)!!
    monoDrawable.setBounds(0, 0, 108, 108)
    monoDrawable.draw(canvas)

    // Outer background outside the 26..82 optical safe zone must be 100% transparent
    assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0))
    assertEquals(Color.TRANSPARENT, bitmap.getPixel(107, 107))
    assertEquals(Color.TRANSPARENT, bitmap.getPixel(24, 24))
    assertEquals(Color.TRANSPARENT, bitmap.getPixel(83, 83))
  }

  @Test
  fun polygonBitmapRenderer_rendersPureWhiteAlphaMasks_andResolvesSystemTonalXmlColors() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val resolvedDynamicPalette =
      com.coutts.medtracker.widget.WidgetColorResolver.resolveResourcePalette(
        appThemeMode = com.coutts.medtracker.ui.settings.AppThemeMode.DARK,
        bgStyle = WidgetBackgroundStyle.DYNAMIC_SURFACE,
        isOverdue = false,
      )
    val dynamicDarkColor = context.getColor(resolvedDynamicPalette.containerRes)
    val expectedSystemAccent2Dark = context.getColor(android.R.color.system_accent2_800)
    assertEquals(expectedSystemAccent2Dark, dynamicDarkColor)
    assertFalse(dynamicDarkColor == Color.BLACK)

    com.coutts.medtracker.widget.PolygonBitmapRenderer.clearCache()
    val whiteMaskBitmap =
      com.coutts.medtracker.widget.PolygonBitmapRenderer.renderSquareShapeMask(
        preset = WidgetShapePreset.CLOVER_4,
        squareSidePx = 1200, // Should cap cleanly at MAX_SQUARE_WIDGET_PX (512px)
      )
    val cachedSecondCall =
      com.coutts.medtracker.widget.PolygonBitmapRenderer.renderSquareShapeMask(
        preset = WidgetShapePreset.CLOVER_4,
        squareSidePx = 512,
      )
    assertSame(whiteMaskBitmap, cachedSecondCall)

    assertEquals(512, whiteMaskBitmap.width)
    assertEquals(512, whiteMaskBitmap.height)
    assertEquals(Color.TRANSPARENT, whiteMaskBitmap.getPixel(0, 0))
    assertEquals(Color.TRANSPARENT, whiteMaskBitmap.getPixel(511, 511))
    assertEquals(Color.WHITE, whiteMaskBitmap.getPixel(256, 256))

    // Verify <= 0 px clamps strictly to 128px via renderSquareShapeMaskOrNull
    val clampedMinBitmap =
      com.coutts.medtracker.widget.PolygonBitmapRenderer.renderSquareShapeMaskOrNull(
        preset = WidgetShapePreset.SQUARE,
        squareSidePx = 0,
      )
    org.junit.Assert.assertNotNull(clampedMinBitmap)
    assertEquals(128, clampedMinBitmap?.width)
    assertEquals(128, clampedMinBitmap?.height)
    assertEquals(expectedSystemAccent2Dark, context.getColor(R.color.widget_bg_dynamic_dark))

    // Verify LruCache is strictly capped at 4 entries
    com.coutts.medtracker.widget.PolygonBitmapRenderer.renderSquareShapeMask(WidgetShapePreset.PILL, 256)
    com.coutts.medtracker.widget.PolygonBitmapRenderer.renderSquareShapeMask(WidgetShapePreset.CIRCLE, 256)
    com.coutts.medtracker.widget.PolygonBitmapRenderer.renderSquareShapeMask(WidgetShapePreset.COOKIE_4, 256)
    com.coutts.medtracker.widget.PolygonBitmapRenderer.renderSquareShapeMask(WidgetShapePreset.PUFFY, 256)
    assertEquals(4, com.coutts.medtracker.widget.PolygonBitmapRenderer.cacheSize())

    // Verify ACTION_CONFIGURATION_CHANGED is NOT registered on any manifest receiver in MedTracker
    val configChangeReceivers =
      context.packageManager.queryBroadcastReceivers(
        android.content.Intent(android.content.Intent.ACTION_CONFIGURATION_CHANGED).setPackage(context.packageName),
        0,
      )
    assertTrue(configChangeReceivers.isEmpty())
  }

  @Test
  fun mainActivity_isUnlockedOrientation_andAdaptiveScaffoldRendersNavigationRailAndTwoPaneToday() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val activityInfo =
      context.packageManager.getActivityInfo(
        android.content.ComponentName(context, MainActivity::class.java),
        0,
      )
    assertEquals(
      android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
      activityInfo.screenOrientation,
    )

    val prnMed =
      MedicationEntity(
        id = 10L,
        name = "Ibuprofen",
        dosage = "200 mg",
        frequencyType = FrequencyType.AS_NEEDED,
        remainingPillCount = 24,
      )
    val scheduledMed =
      MedicationEntity(
        id = 11L,
        name = "Amlodipine",
        dosage = "5 mg",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "08:00",
        remainingPillCount = 28,
      )
    val scheduledItem =
      TodayDoseItem(
        medication = scheduledMed,
        scheduledDate = "2026-11-18",
        scheduledTime = "08:00",
        scheduledEpochMillis = 1_800_000_000_000L,
        log = null,
      )

    var selectedDest = com.coutts.medtracker.ui.navigation.MedTrackerDestination.TODAY
    composeTestRule.setContent {
      MedTrackerTheme {
        com.coutts.medtracker.ui.navigation.AdaptiveMedTrackerScaffold(
          adaptiveSpec =
            com.coutts.medtracker.ui.navigation.MedTrackerAdaptiveSpec(
              widthLayout = com.coutts.medtracker.ui.navigation.AdaptiveWidthLayout.EXPANDED,
              windowWidthSizeClass =
                androidx.compose.material3.windowsizeclass.WindowWidthSizeClass.Expanded,
            ),
          selectedDestination = selectedDest,
          onSelectDestination = { selectedDest = it },
          showBottomAddFabOnCompact = true,
          onAddMedicationClick = {},
          snackbarHostState = androidx.compose.material3.SnackbarHostState(),
        ) {
          TodayDashboardScreen(
            dashboard =
              TodayDashboardData(
                date = LocalDate.of(2026, 11, 18),
                scheduledDoses = listOf(scheduledItem),
                asNeededMedications = listOf(prnMed),
                asNeededTakenCountToday = emptyMap(),
                lowStockMedications = emptyList(),
                totalMedicationsCount = 2,
              ),
            permissions = PermissionStatus(),
            onTakeDose = {},
            onSnoozeDose = {},
            onUndoTakeDose = {},
            onLogPrnDose = {},
            onRefillMedication = { _, _ -> },
            onAddMedicationClick = {},
            onOpenMedicationsTab = {},
            onRequestNotificationPermission = {},
            onOpenExactAlarmSettings = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithContentDescription("Add Medication").assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Today, Today dashboard tab")
      .assertIsDisplayed()
      .assertIsSelected()
    composeTestRule
      .onNodeWithContentDescription("Calendar, Adherence calendar and missed dose history tab")
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Medications, Medications inventory tab")
      .assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Open Settings").assertIsDisplayed()
    composeTestRule.onNodeWithText("Amlodipine").assertIsDisplayed()
    composeTestRule.onNodeWithText("Ibuprofen").assertIsDisplayed()
  }

  @Test
  fun settingsScreen_displaysBackButtonAndDynamicVersionPill_andOpensAboutAppSheet() {
    var backClicked = false
    composeTestRule.setContent {
      MedTrackerTheme {
        com.coutts.medtracker.ui.settings.SettingsScreen(
          medicationsCount = 3,
          permissions = PermissionStatus(),
          themePreferences = com.coutts.medtracker.ui.settings.ThemePreferences(),
          onThemeModeChange = {},
          onPureBlackOledChange = {},
          onImportCsvUriSelected = {},
          onExportMedicationsCsvUriSelected = {},
          onExportSampleCsvUriSelected = {},
          onExportUriSelected = {},
          onImportUriSelected = { _, _ -> },
          onTriggerTestAlarm = {},
          onNavigateBack = { backClicked = true },
        )
      }
    }

    composeTestRule.onAllNodesWithContentDescription("Open Settings").assertCountEquals(0)
    composeTestRule.onNodeWithContentDescription("Back").assertIsDisplayed().performClick()
    assertTrue(backClicked)

    composeTestRule
      .onNodeWithContentDescription("App version ${BuildConfig.VERSION_NAME}, tap for about info")
      .assertIsDisplayed()
      .performClick()

    composeTestRule
      .onNodeWithText("Version ${BuildConfig.VERSION_NAME} • Build ${BuildConfig.VERSION_CODE}")
      .assertIsDisplayed()
    composeTestRule.onNodeWithText("100% On-Device & Offline").assertIsDisplayed()
  }

  @Test
  fun quickSettingsTileService_isRegisteredWithPermissionLabelAndVectorIcon() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val serviceInfo =
      context.packageManager.getServiceInfo(
        android.content.ComponentName(
          context,
          com.coutts.medtracker.tile.MedTrackerTileService::class.java,
        ),
        0,
      )

    assertTrue(serviceInfo.exported)
    assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", serviceInfo.permission)
    assertEquals("Next Med", serviceInfo.loadLabel(context.packageManager).toString())
    val tileDrawable = context.getDrawable(R.drawable.ic_qs_med_tile)
    assertTrue(tileDrawable is VectorDrawable)
  }

  @Test
  fun medicationsScreen_displaysRepeatPrescriptionBanner_copiesClipboardList_andQuickRestocks() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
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

    var lastRefillPair: Pair<Long, Int>? = null
    composeTestRule.setContent {
      MedTrackerTheme {
        com.coutts.medtracker.ui.screens.MedicationsScreen(
          medications = listOf(pregabalin, propranolol),
          initialRestockMedicationId = null,
          onInitialRestockConsumed = {},
          onAddMedicationClick = {},
          onEditMedication = {},
          onDeleteMedication = {},
          onRefillMedication = { med, count -> lastRefillPair = med.id to count },
        )
      }
    }

    composeTestRule
      .onNodeWithText("2 medications due for repeat order")
      .assertIsDisplayed()
      .performClick()

    composeTestRule.onNodeWithText("Repeat Prescription Checklist").assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Copy List for GP / Pharmacy")
      .assertIsDisplayed()
      .performClick()

    val clipboard =
      context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
        as android.content.ClipboardManager
    val copiedText = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
    assertEquals(
      "Repeat Prescription Request:\n- Pregabalin 75mg\n- Propranolol 40mg",
      copiedText,
    )

    composeTestRule
      .onNodeWithContentDescription("Restock +56 for Pregabalin")
      .assertIsDisplayed()
      .performClick()
    assertEquals(1L to 56, lastRefillPair)
  }

  @Test
  fun biometricLockShield_rendersLockedStateAndTriggersUnlockAction() {
    var unlockClicked = false
    composeTestRule.setContent {
      MedTrackerTheme {
        com.coutts.medtracker.ui.security.BiometricLockShield(
          canAuthenticateWithDevice = true,
          errorMessage = null,
          onUnlockClick = { unlockClicked = true },
          onOpenSecuritySettingsClick = {},
          onBypassWhenNoDeviceCredential = {},
        )
      }
    }

    composeTestRule.onNodeWithText("MedTracker Locked").assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Unlock MedTracker with biometric or screen lock")
      .assertIsDisplayed()
      .performClick()
    assertTrue(unlockClicked)
  }

  @Test
  fun aboutSupportAndCreatorCredit_rendersBuyMeACoffeeButtonAndDynamicYear() {
    var supportClicked = false
    val expectedYear = com.coutts.medtracker.ui.util.ExternalLinkOpener.currentCalendarYear()

    composeTestRule.setContent {
      MedTrackerTheme {
        androidx.compose.foundation.layout.Column {
          com.coutts.medtracker.ui.components.BuyMeACoffeeSupportSection(
            onBuyMeACoffeeClick = { supportClicked = true },
          )
          com.coutts.medtracker.ui.components.CreatorCreditFooterRow(
            currentYear = expectedYear,
          )
        }
      }
    }

    composeTestRule
      .onNodeWithText("Enjoying the beta? Support independent development")
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription(
        "Buy Me a Coffee — opens https://buymeacoffee.com/mlcoutts81 in default browser",
      )
      .assertIsDisplayed()
      .performClick()
    assertTrue(supportClicked)

    composeTestRule
      .onNodeWithText("Created by @bionicmutant81 • © $expectedYear")
      .assertIsDisplayed()
  }

  @Test
  fun medicationsScreen_showsSetLinkHelperWhenBlank_andRefillPortalBannerAndCardActionWhenConfigured() {
    val lowStockMed =
      MedicationEntity(
        id = 1L,
        name = "Pregabalin",
        dosage = "75mg",
        frequencyType = FrequencyType.TWICE_DAILY,
        scheduledTimesCsv = "08:00,20:00",
        remainingPillCount = 4,
        lowStockThreshold = 10,
      )
    var openedSettings = false
    val configuredUrlState = androidx.compose.runtime.mutableStateOf("")

    composeTestRule.setContent {
      MedTrackerTheme {
        com.coutts.medtracker.ui.screens.MedicationsScreen(
          medications = listOf(lowStockMed),
          repeatPrescriptionUrl = configuredUrlState.value,
          initialRestockMedicationId = null,
          onInitialRestockConsumed = {},
          onAddMedicationClick = {},
          onEditMedication = {},
          onDeleteMedication = {},
          onRefillMedication = { _, _ -> },
          onOpenSettingsClick = { openedSettings = true },
        )
      }
    }

    composeTestRule
      .onNodeWithContentDescription("Set repeat prescription link in Settings")
      .assertIsDisplayed()
      .performClick()
    assertTrue(openedSettings)

    configuredUrlState.value = "nhsapp.service.nhs.uk"
    composeTestRule.waitForIdle()

    composeTestRule
      .onNodeWithText("1 med low on stock • Refill Prescription")
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Refill Online for Pregabalin")
      .assertIsDisplayed()
  }

  @Test
  fun whatsNewSheetContent_rendersWelcomeAndUpdateModes_quickActionAndGotItDismissal() {
    var dismissedCount = 0
    var quickActionClicked = false
    val firstInstallMode = androidx.compose.runtime.mutableStateOf(true)

    composeTestRule.setContent {
      MedTrackerTheme {
        com.coutts.medtracker.ui.components.WhatsNewSheetContent(
          isFirstInstall = firstInstallMode.value,
          onDismissAndMarkSeen = { dismissedCount++ },
          onSetRepeatPrescriptionUrlClick = { quickActionClicked = true },
        )
      }
    }

    composeTestRule
      .onNodeWithText("WELCOME • v${BuildConfig.VERSION_NAME}")
      .assertIsDisplayed()
    composeTestRule.onNodeWithText("Welcome to MedTracker").assertIsDisplayed()
    composeTestRule.onNodeWithText("100% On-Device & Private").assertIsDisplayed()
    composeTestRule
      .onNodeWithText("Medical Disclaimer")
      .performScrollTo()
      .assertIsDisplayed()

    firstInstallMode.value = false
    composeTestRule.waitForIdle()

    composeTestRule
      .onNodeWithText("NEW IN v${BuildConfig.VERSION_NAME}")
      .assertIsDisplayed()
    composeTestRule.onNodeWithText("What's new in MedTracker").assertIsDisplayed()
    composeTestRule.onNodeWithText("Streamlined Medication Setup").assertIsDisplayed()
    composeTestRule.onNodeWithText("Instant Home Screen Quick-Logging").assertIsDisplayed()

    composeTestRule
      .onNodeWithContentDescription("Set repeat prescription URL")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertTrue(quickActionClicked)

    composeTestRule
      .onNodeWithContentDescription("Got it — dismiss What's New in v${BuildConfig.VERSION_NAME}")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertEquals(1, dismissedCount)
  }

  @Test
  fun permissionHelper_buildsSafeNotificationAndAlarmSettingsIntents_andAutoHidesBannersOnGrant() {
    val pkg = BuildConfig.APPLICATION_ID

    // ACTION_APP_NOTIFICATION_SETTINGS must NEVER set data URI (prevents ActivityNotFoundException)
    val notifActivityIntent =
      com.coutts.medtracker.ui.util.PermissionHelper.buildNotificationSettingsIntent(
        packageName = pkg,
        isActivityContext = true,
      )
    assertEquals(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS, notifActivityIntent.action)
    org.junit.Assert.assertNull(notifActivityIntent.data)
    assertEquals(
      pkg,
      notifActivityIntent.getStringExtra(android.provider.Settings.EXTRA_APP_PACKAGE),
    )
    assertEquals(0, notifActivityIntent.flags and android.content.Intent.FLAG_ACTIVITY_NEW_TASK)

    // Non-Activity context automatically attaches FLAG_ACTIVITY_NEW_TASK (prevents AndroidRuntimeException)
    val notifBgIntent =
      com.coutts.medtracker.ui.util.PermissionHelper.buildNotificationSettingsIntent(
        packageName = pkg,
        isActivityContext = false,
      )
    assertTrue(
      (notifBgIntent.flags and android.content.Intent.FLAG_ACTIVITY_NEW_TASK) != 0,
    )

    val alarmWithUriIntent =
      com.coutts.medtracker.ui.util.PermissionHelper.buildExactAlarmSettingsIntent(
        packageName = pkg,
        includePackageUri = true,
        isActivityContext = true,
      )
    assertEquals(
      android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
      alarmWithUriIntent.action,
    )
    assertEquals("package:$pkg", alarmWithUriIntent.data?.toString())

    // Verify TodayDashboardScreen permission banners invoke callbacks cleanly and auto-hide when granted
    val permissionState =
      androidx.compose.runtime.mutableStateOf(
        PermissionStatus(
          hasNotificationPermission = false,
          canScheduleExactAlarms = false,
        ),
      )
    var notifClicked = false
    var alarmClicked = false

    composeTestRule.setContent {
      MedTrackerTheme {
        TodayDashboardScreen(
          dashboard =
            TodayDashboardData(
              date = LocalDate.of(2026, 11, 21),
              scheduledDoses = emptyList(),
              asNeededMedications = emptyList(),
              asNeededTakenCountToday = emptyMap(),
              lowStockMedications = emptyList(),
              totalMedicationsCount = 0,
            ),
          permissions = permissionState.value,
          onTakeDose = {},
          onSnoozeDose = {},
          onUndoTakeDose = {},
          onLogPrnDose = {},
          onRefillMedication = { _, _ -> },
          onAddMedicationClick = {},
          onOpenMedicationsTab = {},
          onRequestNotificationPermission = { notifClicked = true },
          onOpenExactAlarmSettings = { alarmClicked = true },
        )
      }
    }

    composeTestRule.onNodeWithText("Enable Reminder Notifications").assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Allow Notifications for medication reminders")
      .performClick()
    assertTrue(notifClicked)

    composeTestRule.onNodeWithText("Allow Exact-Time Alarms").assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Allow Exact Alarms in system settings")
      .performClick()
    assertTrue(alarmClicked)

    permissionState.value =
      PermissionStatus(
        hasNotificationPermission = true,
        canScheduleExactAlarms = true,
      )
    composeTestRule.waitForIdle()

    composeTestRule
      .onAllNodesWithContentDescription("Allow Notifications for medication reminders")
      .assertCountEquals(0)
    composeTestRule
      .onAllNodesWithContentDescription("Allow Exact Alarms in system settings")
      .assertCountEquals(0)
  }

  @Test
  fun prescriptionScanReviewSheet_rendersMultiItemSelectionAndFallbackRawChips() {
    val parsedSlip =
      com.coutts.medtracker.domain.ocr.PrescriptionOcrParser.parseRawText(
        "Ramipril 10mg capsules - 28 capsules\nTake ONE daily\n\nAtorvastatin 20mg tablets - 28 tablets\nTake ONE at night",
      )
    var importedEntities: List<MedicationEntity>? = null
    var tappedFallbackLine: String? = null
    val activeResultState = androidx.compose.runtime.mutableStateOf(parsedSlip)

    composeTestRule.setContent {
      MedTrackerTheme {
        com.coutts.medtracker.ui.ocr.PrescriptionScanReviewSheetContent(
          scanResult = activeResultState.value,
          onConfirmAddSelected = { importedEntities = it },
          onTapFallbackRawLine = { tappedFallbackLine = it },
          onDismiss = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Review Scanned Medications").assertIsDisplayed()
    composeTestRule.onNodeWithText("Ramipril (10mg)").assertIsDisplayed()
    composeTestRule.onNodeWithText("Atorvastatin (20mg)").assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Add Selected (2)")
      .performScrollTo()
      .performClick()
    assertEquals(2, importedEntities?.size)

    // Switch to 0-matched fallback lines mode
    activeResultState.value =
      com.coutts.medtracker.domain.ocr.PrescriptionScanParseResult(
        medications = emptyList(),
        rawCandidateLines = listOf("Levothyroxine Sodium", "Dispense 28"),
      )
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Select Text from Scan").assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Use scanned line: Levothyroxine Sodium")
      .performClick()
    assertEquals("Levothyroxine Sodium", tappedFallbackLine)
  }

  @Test
  fun medicationEditorDialog_adaptsForInhalerFormAndRegionalMicrograms() {
    var savedEntity: MedicationEntity? = null
    composeTestRule.setContent {
      MedTrackerTheme {
        com.coutts.medtracker.ui.screens.MedicationEditorDialog(
          initialMedication = null,
          region = com.coutts.medtracker.domain.model.AppRegion.EU,
          onDismiss = {},
          onSave = { savedEntity = it },
        )
      }
    }

    // Typing an inhaler keyword auto-switches form to Inhaler and defaults dose stepper to 2 puffs
    composeTestRule
      .onNodeWithContentDescription("Medication name")
      .performTextInput("Ventolin")
    composeTestRule
      .onNodeWithContentDescription("2 puffs per dose")
      .assertIsDisplayed()

    // Strength helper chips appear via AnimatedVisibility only while Strength is focused
    composeTestRule
      .onAllNodesWithContentDescription("Inhaler strength preset: 100 µg")
      .assertCountEquals(0)
    composeTestRule
      .onNodeWithContentDescription("Strength (optional)")
      .performClick()
    composeTestRule
      .onNodeWithContentDescription("Inhaler strength preset: 100 µg")
      .assertIsDisplayed()
      .performClick()

    // Expand Instructions row inline and select inhaler guidance chip
    composeTestRule
      .onNodeWithContentDescription("Instructions: Optional")
      .performScrollTo()
      .performClick()
    composeTestRule
      .onNodeWithContentDescription("Instruction suggestion: Shake well before use")
      .performScrollTo()
      .performClick()

    composeTestRule
      .onNodeWithContentDescription("Save Medication")
      .performClick()
    org.junit.Assert.assertNotNull(savedEntity)
    assertEquals(MedicationIconType.INHALER, savedEntity?.resolvedIconType)
    assertEquals(2, savedEntity?.effectiveUnitsPerDose)
    assertEquals("100 µg", savedEntity?.dosage)
  }

  @Test
  fun privacyAndDisclaimerSheet_rendersOnDeviceSummaryMedicalDisclaimerAndOnlineLink() {
    var onlinePolicyClicked = false
    var dismissed = false

    composeTestRule.setContent {
      MedTrackerTheme {
        com.coutts.medtracker.ui.components.PrivacyAndDisclaimerSheetContent(
          onViewOnlinePrivacyPolicyClick = { onlinePolicyClicked = true },
          onDismiss = { dismissed = true },
        )
      }
    }

    composeTestRule.onNodeWithText("100% On-Device Privacy Summary").assertIsDisplayed()
    composeTestRule.onNodeWithText("Medical Disclaimer").assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription(
        "View Online Privacy Policy — opens ${AppConstants.PRIVACY_POLICY_URL} in default browser",
      )
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertTrue(onlinePolicyClicked)

    composeTestRule
      .onNodeWithContentDescription("Close Privacy Policy and Medical Disclaimer")
      .performScrollTo()
      .performClick()
    assertTrue(dismissed)
  }

  @Test
  fun dueNowHeroCard_pinsAtTopWhenSlotDueWithin60Minutes_andLogsBatchInOneTap() {
    val nowMillis = System.currentTimeMillis()
    val med1 =
      MedicationEntity(
        id = 1L,
        name = "Amlodipine",
        dosage = "5 mg",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "08:00",
        remainingPillCount = 28,
      )
    val med2 =
      MedicationEntity(
        id = 2L,
        name = "Ramipril",
        dosage = "10 mg",
        frequencyType = FrequencyType.ONCE_DAILY,
        scheduledTimesCsv = "08:00",
        remainingPillCount = 28,
      )
    var quickLoggedSlotTime: String? = null
    var quickLoggedCount = 0
    var delayedSlotTime: String? = null

    composeTestRule.setContent {
      MedTrackerTheme {
        TodayDashboardScreen(
          dashboard =
            TodayDashboardData(
              date = LocalDate.now(),
              scheduledDoses =
                listOf(
                  TodayDoseItem(
                    medication = med1.copy(trackStock = false, remainingPillCount = 0),
                    scheduledDate = LocalDate.now().toString(),
                    scheduledTime = "08:00",
                    scheduledEpochMillis = nowMillis + 20L * 60_000L,
                    log = null,
                  ),
                  TodayDoseItem(
                    medication = med2.copy(trackStock = false, remainingPillCount = 0),
                    scheduledDate = LocalDate.now().toString(),
                    scheduledTime = "08:00",
                    scheduledEpochMillis = nowMillis + 20L * 60_000L,
                    log = null,
                  ),
                ),
              asNeededMedications = emptyList(),
              asNeededTakenCountToday = emptyMap(),
              lowStockMedications = emptyList(),
              totalMedicationsCount = 2,
            ),
          permissions = PermissionStatus(),
          onTakeDose = {},
          onSnoozeDose = {},
          onUndoTakeDose = {},
          onLogPrnDose = {},
          onRefillMedication = { _, _ -> },
          onAddMedicationClick = {},
          onOpenMedicationsTab = {},
          onRequestNotificationPermission = {},
          onOpenExactAlarmSettings = {},
          onTakeAllInTimeSlot = { slotTime, doses ->
            quickLoggedSlotTime = slotTime
            quickLoggedCount = doses.size
          },
          onSnoozeTimeSlot = { _, slotTime ->
            delayedSlotTime = slotTime
          },
        )
      }
    }

    composeTestRule.onNodeWithText("Due Now • 08:00").assertIsDisplayed()
    // Whisper-quiet check: trackStock = false hides all stock/low-stock clutter even at 0 count
    composeTestRule.onAllNodesWithContentDescription("Low Stock", substring = true).assertCountEquals(0)
    composeTestRule
      .onNodeWithContentDescription("Delay due 08:00 time slot: Later (+30m)")
      .assertIsDisplayed()
      .performClick()
    assertEquals("08:00", delayedSlotTime)

    composeTestRule
      .onNodeWithContentDescription("Quick-log due 08:00 time slot: Take All (2)")
      .assertIsDisplayed()
      .performClick()
    assertEquals("08:00", quickLoggedSlotTime)
    assertEquals(2, quickLoggedCount)
  }
}
