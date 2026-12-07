package com.coutts.medtracker.ui.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.data.backup.ImportMode
import com.coutts.medtracker.data.backup.MedTrackerBackupSerializer
import com.coutts.medtracker.data.csv.MedicationCsvManager
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.domain.model.AppRegion
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.ui.PermissionStatus
import com.coutts.medtracker.ui.components.AboutAppSheet
import com.coutts.medtracker.ui.components.BuyMeACoffeeSupportSection
import com.coutts.medtracker.ui.components.CreatorCreditFooterRow
import com.coutts.medtracker.ui.components.MedTrackerBrandIconBadge
import com.coutts.medtracker.ui.components.MedTrackerContainedLoadingIndicator
import com.coutts.medtracker.ui.components.PrivacyAndDisclaimerSheet
import com.coutts.medtracker.ui.components.WhatsNewSheet
import com.coutts.medtracker.ui.components.expressiveConnectedToggleShapes
import com.coutts.medtracker.ui.components.rememberDebouncedLoadingVisibility
import com.coutts.medtracker.ui.navigation.LocalMedTrackerAdaptiveSpec
import com.coutts.medtracker.ui.theme.ExpressiveShapeTokens
import com.coutts.medtracker.ui.util.ExternalLinkOpener
import com.coutts.medtracker.ui.util.PermissionHelper
import com.coutts.medtracker.ui.util.rememberPixelHaptics
import com.coutts.medtracker.widget.WidgetStyleConfig
import java.net.URI

private val GroupedSectionShape = ExpressiveShapeTokens.OuterGroupedCardShape

internal fun extractCleanDomainOrFallback(
  rawUrl: String,
  fallback: String = "Not set",
): String {
  val trimmed = rawUrl.trim()
  if (trimmed.isEmpty()) return fallback
  val candidate =
    if (trimmed.contains("://")) trimmed else "https://$trimmed"
  val host =
    runCatching { URI(candidate).host }
      .getOrNull()
      ?.removePrefix("www.")
      ?.takeIf { it.isNotBlank() }
  if (host != null) return host
  return trimmed
    .removePrefix("https://")
    .removePrefix("http://")
    .removePrefix("www.")
    .substringBefore('/')
    .substringBefore('?')
    .ifBlank { fallback }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  medicationsCount: Int,
  permissions: PermissionStatus,
  themePreferences: ThemePreferences,
  onThemeModeChange: (AppThemeMode) -> Unit,
  onPureBlackOledChange: (Boolean) -> Unit,
  onImportCsvUriSelected: (Uri) -> Unit,
  onExportMedicationsCsvUriSelected: (Uri) -> Unit,
  onExportSampleCsvUriSelected: (Uri) -> Unit,
  onExportUriSelected: (Uri) -> Unit,
  onImportUriSelected: (Uri, ImportMode) -> Unit,
  onTriggerTestAlarm: () -> Unit,
  isDataTransferInProgress: Boolean = false,
  onUseDynamicColorChange: (Boolean) -> Unit = {},
  onUseDyslexicFontChange: (Boolean) -> Unit = {},
  onLowStockAlertsChange: (Boolean) -> Unit = {},
  onRequireBiometricUnlockChange: (Boolean) -> Unit = {},
  onHideMedicationNamesChange: (Boolean) -> Unit = {},
  onRepeatPrescriptionUrlChange: (String) -> Unit = {},
  onAppRegionChange: (AppRegion) -> Unit = {},
  onWidgetStyleChange: (WidgetStyleConfig) -> Unit = {},
  onRequestNotificationPermission: (() -> Unit)? = null,
  onOpenExactAlarmSettings: (() -> Unit)? = null,
  onRefreshPermissions: () -> Unit = {},
  onNavigateBack: () -> Unit = {},
  onLaunchImportCsv: (() -> Unit)? = null,
  onLaunchImportJson: ((ImportMode) -> Unit)? = null,
  onLaunchExportJson: ((String) -> Unit)? = null,
  onLaunchExportMedicationsCsv: ((String) -> Unit)? = null,
  onLaunchExportSampleCsv: ((String) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val haptics = rememberPixelHaptics()
  val lifecycleOwner = LocalLifecycleOwner.current
  val latestOnRefreshPermissions by rememberUpdatedState(onRefreshPermissions)

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        latestOnRefreshPermissions()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  val currentYear = remember { ExternalLinkOpener.currentCalendarYear() }
  val adaptiveSpec = LocalMedTrackerAdaptiveSpec.current
  val canPromote =
    permissions.canPromoteLiveUpdates || LiveDoseNotificationManager.canPromoteLiveUpdates(context)

  var showAboutSheet by rememberSaveable { mutableStateOf(false) }
  var showWhatsNewSheet by rememberSaveable { mutableStateOf(false) }
  var showPrivacyDisclaimerSheet by rememberSaveable { mutableStateOf(false) }
  var showWidgetCustomizer by rememberSaveable { mutableStateOf(false) }
  var showPrescriptionUrlDialog by rememberSaveable { mutableStateOf(false) }
  var draftPrescriptionUrl by rememberSaveable(themePreferences.repeatPrescriptionUrl) {
    mutableStateOf(themePreferences.repeatPrescriptionUrl)
  }
  var showImportFormatSheet by rememberSaveable { mutableStateOf(false) }
  var showExportFormatSheet by rememberSaveable { mutableStateOf(false) }
  var selectedImportMode by rememberSaveable { mutableStateOf(ImportMode.REPLACE_ALL) }
  var pendingReplaceImportUriString by rememberSaveable { mutableStateOf<String?>(null) }

  BackHandler(
    enabled =
      !showAboutSheet &&
        !showWhatsNewSheet &&
        !showPrivacyDisclaimerSheet &&
        !showWidgetCustomizer &&
        !showPrescriptionUrlDialog &&
        !showImportFormatSheet &&
        !showExportFormatSheet &&
        pendingReplaceImportUriString == null,
  ) {
    onNavigateBack()
  }

  val fallbackImportCsvLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
      if (uri != null) {
        onImportCsvUriSelected(uri)
      }
    }

  val fallbackRestoreJsonLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
      if (uri != null) {
        if (selectedImportMode == ImportMode.REPLACE_ALL && medicationsCount > 0) {
          pendingReplaceImportUriString = uri.toString()
        } else {
          onImportUriSelected(uri, selectedImportMode)
        }
      }
    }

  val fallbackExportJsonLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
      if (uri != null) {
        onExportUriSelected(uri)
      }
    }

  val fallbackExportMedicationsCsvLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri: Uri? ->
      if (uri != null) {
        onExportMedicationsCsvUriSelected(uri)
      }
    }

  val fallbackExportCsvTemplateLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri: Uri? ->
      if (uri != null) {
        onExportSampleCsvUriSelected(uri)
      }
    }

  val triggerImportCsv: () -> Unit = {
    if (onLaunchImportCsv != null) {
      onLaunchImportCsv()
    } else {
      runCatching {
        fallbackImportCsvLauncher.launch(MedicationCsvManager.CSV_OPEN_DOCUMENT_MIME_TYPES)
      }.onFailure { error ->
        Toast.makeText(
          context.applicationContext,
          "Unable to open system file picker: ${error.localizedMessage ?: "No document provider"}",
          Toast.LENGTH_SHORT,
        ).show()
      }
    }
  }

  val triggerImportJson: (ImportMode) -> Unit = { mode ->
    if (onLaunchImportJson != null) {
      onLaunchImportJson(mode)
    } else {
      runCatching {
        fallbackRestoreJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
      }.onFailure { error ->
        Toast.makeText(
          context.applicationContext,
          "Unable to open system file picker: ${error.localizedMessage ?: "No document provider"}",
          Toast.LENGTH_SHORT,
        ).show()
      }
    }
  }

  val triggerExportJson: () -> Unit = {
    val suggestedName = MedTrackerBackupSerializer.suggestedBackupFileName()
    if (onLaunchExportJson != null) {
      onLaunchExportJson(suggestedName)
    } else {
      runCatching {
        fallbackExportJsonLauncher.launch(suggestedName)
      }.onFailure { error ->
        Toast.makeText(
          context.applicationContext,
          "Unable to open system file picker: ${error.localizedMessage ?: "No document provider"}",
          Toast.LENGTH_SHORT,
        ).show()
      }
    }
  }

  val triggerExportMedicationsCsv: () -> Unit = {
    val suggestedName = MedicationCsvManager.suggestedExportFileName()
    if (onLaunchExportMedicationsCsv != null) {
      onLaunchExportMedicationsCsv(suggestedName)
    } else {
      runCatching {
        fallbackExportMedicationsCsvLauncher.launch(suggestedName)
      }.onFailure { error ->
        Toast.makeText(
          context.applicationContext,
          "Unable to open system file picker: ${error.localizedMessage ?: "No document provider"}",
          Toast.LENGTH_SHORT,
        ).show()
      }
    }
  }

  // Keep reference to sample CSV launcher so standalone callers remain binary-compatible
  @Suppress("UnusedPrivateProperty")
  val triggerExportSampleCsv: () -> Unit = {
    val suggestedName = MedicationCsvManager.suggestedTemplateFileName()
    if (onLaunchExportSampleCsv != null) {
      onLaunchExportSampleCsv(suggestedName)
    } else {
      runCatching {
        fallbackExportCsvTemplateLauncher.launch(suggestedName)
      }.onFailure { error ->
        Toast.makeText(
          context.applicationContext,
          "Unable to open system file picker: ${error.localizedMessage ?: "No document provider"}",
          Toast.LENGTH_SHORT,
        ).show()
      }
    }
  }

  val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val bottomContentPadding = navBottomInset + adaptiveSpec.bottomToolbarClearance

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier =
        Modifier
          .widthIn(max = 680.dp)
          .fillMaxSize(),
      contentPadding =
        PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 16.dp,
          bottom = bottomContentPadding,
        ),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Top Bar Header
      item(key = "settings_header") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              onClick = onNavigateBack,
              shape = CircleShape,
              color = MaterialTheme.colorScheme.secondaryContainer,
              contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier =
                Modifier
                  .minimumInteractiveComponentSize()
                  .size(48.dp)
                  .semantics { contentDescription = "Back" },
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                  contentDescription = null,
                  modifier = Modifier.size(22.dp),
                )
              }
            }

            Text(
              text = "Settings",
              style = MaterialTheme.typography.headlineMediumEmphasized,
              color = MaterialTheme.colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.semantics { heading() },
            )
          }

          Surface(
            onClick = { showAboutSheet = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .semantics {
                  contentDescription = "App version ${BuildConfig.VERSION_NAME}, tap for about info"
                },
          ) {
            Text(
              text = "v${BuildConfig.VERSION_NAME}",
              style = MaterialTheme.typography.labelLargeEmphasized,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            )
          }
        }
      }

      // 1. Appearance
      item(key = "appearance_section") {
        val segmentedColors =
          ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
          )
        val showPureBlackToggle =
          themePreferences.themeMode == AppThemeMode.DARK ||
            themePreferences.themeMode == AppThemeMode.SYSTEM
        val appearanceCount = if (showPureBlackToggle) 4 else 3

        ElevatedCard(
          shape = GroupedSectionShape,
          colors =
            CardDefaults.elevatedCardColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Appearance",
              style = MaterialTheme.typography.titleLargeEmphasized,
              maxLines = 1,
              modifier = Modifier.semantics { heading() },
            )

            val modes = AppThemeMode.entries
            Row(
              modifier = Modifier.fillMaxWidth().selectableGroup(),
              horizontalArrangement =
                Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
              modes.forEachIndexed { index, mode ->
                val isSelected = themePreferences.themeMode == mode
                val modeIcon =
                  when (mode) {
                    AppThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                    AppThemeMode.LIGHT -> Icons.Rounded.LightMode
                    AppThemeMode.DARK -> Icons.Rounded.DarkMode
                  }
                ToggleButton(
                  checked = isSelected,
                  onCheckedChange = {
                    haptics.clockTick()
                    onThemeModeChange(mode)
                  },
                  shapes = expressiveConnectedToggleShapes(index = index, count = modes.size),
                  modifier =
                    Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                      .semantics {
                        role = Role.RadioButton
                        contentDescription = "${mode.label} theme mode"
                      },
                ) {
                  Icon(
                    imageVector = modeIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = mode.label,
                    style =
                      if (isSelected) {
                        MaterialTheme.typography.labelLargeEmphasized
                      } else {
                        MaterialTheme.typography.labelLarge
                      },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }

            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
              SegmentedListItem(
                checked = themePreferences.useDynamicColor,
                onCheckedChange = {
                  haptics.clockTick()
                  onUseDynamicColorChange(it)
                },
                shapes = ListItemDefaults.segmentedShapes(index = 0, count = appearanceCount),
                colors = segmentedColors,
                leadingContent = { SectionIconBadge(icon = Icons.Rounded.Palette) },
                trailingContent = {
                  Switch(
                    checked = themePreferences.useDynamicColor,
                    onCheckedChange = null,
                  )
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = "Dynamic Color" },
              ) {
                Text(
                  text = "Dynamic Color",
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              AnimatedVisibility(
                visible = showPureBlackToggle,
                enter =
                  expandVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()) +
                    fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit =
                  shrinkVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()) +
                    fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()),
              ) {
                SegmentedListItem(
                  checked = themePreferences.pureBlackOled,
                  onCheckedChange = {
                    haptics.clockTick()
                    onPureBlackOledChange(it)
                  },
                  shapes = ListItemDefaults.segmentedShapes(index = 1, count = appearanceCount),
                  colors = segmentedColors,
                  leadingContent = { SectionIconBadge(icon = Icons.Rounded.DarkMode) },
                  trailingContent = {
                    Switch(
                      checked = themePreferences.pureBlackOled,
                      onCheckedChange = null,
                    )
                  },
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .heightIn(min = 56.dp)
                      .semantics { contentDescription = "Pure Black (OLED)" },
                ) {
                  Text(
                    text = "Pure Black (OLED)",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }

              val dyslexicIndex = if (showPureBlackToggle) 2 else 1
              SegmentedListItem(
                checked = themePreferences.useDyslexicFont,
                onCheckedChange = {
                  haptics.clockTick()
                  onUseDyslexicFontChange(it)
                },
                shapes =
                  ListItemDefaults.segmentedShapes(
                    index = dyslexicIndex,
                    count = appearanceCount,
                  ),
                colors = segmentedColors,
                leadingContent = { SectionIconBadge(icon = Icons.Rounded.TextFields) },
                trailingContent = {
                  Switch(
                    checked = themePreferences.useDyslexicFont,
                    onCheckedChange = null,
                  )
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = "Dyslexia-Friendly Font" },
              ) {
                Text(
                  text = "Dyslexia-Friendly Font",
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              val widgetRowIndex = appearanceCount - 1
              SegmentedListItem(
                onClick = { showWidgetCustomizer = true },
                shapes =
                  ListItemDefaults.segmentedShapes(
                    index = widgetRowIndex,
                    count = appearanceCount,
                  ),
                colors = segmentedColors,
                leadingContent = { SectionIconBadge(icon = Icons.Rounded.Widgets) },
                supportingContent = {
                  Text(
                    text = themePreferences.widgetStyle.shapePreset.label,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                trailingContent = {
                  Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                  )
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics {
                      contentDescription =
                        "Widget Shape: ${themePreferences.widgetStyle.shapePreset.label}"
                    },
              ) {
                Text(
                  text = "Widget Shape",
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      // 2. Notifications
      item(key = "notifications_section") {
        val segmentedColors =
          ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
          )
        val liveStatusSubtitle =
          when {
            !permissions.hasNotificationPermission -> "Notifications off • Tap to enable"
            !permissions.canScheduleExactAlarms -> "Exact alarms off • Tap to enable"
            canPromote -> "Active • 30m window"
            else -> "Standard • Tap for Live Updates"
          }
        val onLiveUpdatesRowClick: () -> Unit = {
          when {
            !permissions.hasNotificationPermission -> {
              if (onRequestNotificationPermission != null) {
                onRequestNotificationPermission()
              } else {
                PermissionHelper.openNotificationSettingsSafe(context)
              }
            }
            !permissions.canScheduleExactAlarms -> {
              if (onOpenExactAlarmSettings != null) {
                onOpenExactAlarmSettings()
              } else {
                PermissionHelper.openExactAlarmSettingsSafe(context)
              }
            }
            else -> {
              PermissionHelper.openLiveUpdatePromotionSettingsSafe(context)
            }
          }
        }

        ElevatedCard(
          shape = GroupedSectionShape,
          colors =
            CardDefaults.elevatedCardColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Notifications",
              style = MaterialTheme.typography.titleLargeEmphasized,
              maxLines = 1,
              modifier = Modifier.semantics { heading() },
            )

            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
              SegmentedListItem(
                onClick = onLiveUpdatesRowClick,
                shapes = ListItemDefaults.segmentedShapes(index = 0, count = 4),
                colors = segmentedColors,
                leadingContent = { SectionIconBadge(icon = Icons.Rounded.NotificationsActive) },
                supportingContent = {
                  Text(
                    text = liveStatusSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                      if (permissions.hasNotificationPermission && permissions.canScheduleExactAlarms) {
                        MaterialTheme.colorScheme.primary
                      } else {
                        MaterialTheme.colorScheme.error
                      },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                trailingContent = {
                  FilledTonalButton(
                    onClick = onTriggerTestAlarm,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier =
                      Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 40.dp)
                        .semantics {
                          contentDescription = "Send test Live Update reminder in 3 seconds"
                        },
                  ) {
                    Text(
                      text = "Test",
                      style = MaterialTheme.typography.labelLargeEmphasized,
                      maxLines = 1,
                    )
                  }
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics {
                      contentDescription = "Live Updates: $liveStatusSubtitle"
                    },
              ) {
                Text(
                  text = "Live Updates",
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              SegmentedListItem(
                checked = themePreferences.lowStockAlertsEnabled,
                onCheckedChange = {
                  haptics.clockTick()
                  onLowStockAlertsChange(it)
                },
                shapes = ListItemDefaults.segmentedShapes(index = 1, count = 4),
                colors = segmentedColors,
                leadingContent = { SectionIconBadge(icon = Icons.Rounded.Inventory2) },
                trailingContent = {
                  Switch(
                    checked = themePreferences.lowStockAlertsEnabled,
                    onCheckedChange = null,
                  )
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = "Low-Stock Alerts" },
              ) {
                Text(
                  text = "Low-Stock Alerts",
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              SegmentedListItem(
                checked = themePreferences.requireBiometricUnlock,
                onCheckedChange = {
                  haptics.clockTick()
                  onRequireBiometricUnlockChange(it)
                },
                shapes = ListItemDefaults.segmentedShapes(index = 2, count = 4),
                colors = segmentedColors,
                leadingContent = { SectionIconBadge(icon = Icons.Rounded.Fingerprint) },
                trailingContent = {
                  Switch(
                    checked = themePreferences.requireBiometricUnlock,
                    onCheckedChange = null,
                  )
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = "Biometric Lock" },
              ) {
                Text(
                  text = "Biometric Lock",
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              SegmentedListItem(
                checked = themePreferences.hideMedicationNamesOnExternalSurfaces,
                onCheckedChange = {
                  haptics.clockTick()
                  onHideMedicationNamesChange(it)
                },
                shapes = ListItemDefaults.segmentedShapes(index = 3, count = 4),
                colors = segmentedColors,
                leadingContent = { SectionIconBadge(icon = Icons.Rounded.VisibilityOff) },
                trailingContent = {
                  Switch(
                    checked = themePreferences.hideMedicationNamesOnExternalSurfaces,
                    onCheckedChange = null,
                  )
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = "Hide Names on Lock Screen" },
              ) {
                Text(
                  text = "Hide Names on Lock Screen",
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      // 3. Region (`full` & `foss` only — omitted in `play`)
      if (!AppFlavorConfig.isSupplementFlavor) {
        item(key = "region_section") {
          val activeRegion = themePreferences.appRegion
          val domainSubtitle =
            extractCleanDomainOrFallback(themePreferences.repeatPrescriptionUrl)
          val segmentedColors =
            ListItemDefaults.segmentedColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainer,
            )

          ElevatedCard(
            shape = GroupedSectionShape,
            colors =
              CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
              ),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(20.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = "Region",
                style = MaterialTheme.typography.titleLargeEmphasized,
                maxLines = 1,
                modifier = Modifier.semantics { heading() },
              )

              val regions = AppRegion.entries
              Row(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement =
                  Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
              ) {
                regions.forEachIndexed { index, regionOption ->
                  val isSelected = activeRegion == regionOption
                  ToggleButton(
                    checked = isSelected,
                    onCheckedChange = {
                      haptics.clockTick()
                      onAppRegionChange(regionOption)
                    },
                    shapes = expressiveConnectedToggleShapes(index = index, count = regions.size),
                    modifier =
                      Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics {
                          role = Role.RadioButton
                          contentDescription = "Region mode: ${regionOption.label}"
                        },
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Public,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = regionOption.label,
                      style =
                        if (isSelected) {
                          MaterialTheme.typography.labelLargeEmphasized
                        } else {
                          MaterialTheme.typography.labelLarge
                        },
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }

              if (AppFlavorConfig.showPharmacyRepeatPortal) {
                SegmentedListItem(
                  onClick = {
                    draftPrescriptionUrl = themePreferences.repeatPrescriptionUrl
                    showPrescriptionUrlDialog = true
                  },
                  shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                  colors = segmentedColors,
                  leadingContent = { SectionIconBadge(icon = Icons.Rounded.LocalPharmacy) },
                  supportingContent = {
                    Text(
                      text = domainSubtitle,
                      style = MaterialTheme.typography.bodyMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                  trailingContent = {
                    Icon(
                      imageVector = Icons.Rounded.ChevronRight,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(22.dp),
                    )
                  },
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .heightIn(min = 56.dp)
                      .semantics {
                        contentDescription = "Repeat Prescription Link: $domainSubtitle"
                      },
                ) {
                  Text(
                    text = "Repeat Prescription Link",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }

      // 4. Data & Backup
      item(key = "data_backup_section") {
        val segmentedColors =
          ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
          )
        val importSubtitle =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Restore .json routine file"
          } else {
            "JSON or CSV"
          }

        ElevatedCard(
          shape = GroupedSectionShape,
          colors =
            CardDefaults.elevatedCardColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Data & Backup",
              style = MaterialTheme.typography.titleLargeEmphasized,
              maxLines = 1,
              modifier = Modifier.semantics { heading() },
            )

            val showTransferLoader = rememberDebouncedLoadingVisibility(isDataTransferInProgress)
            AnimatedVisibility(
              visible = showTransferLoader,
              enter =
                expandVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()) +
                  fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
              exit =
                shrinkVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()) +
                  fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()),
            ) {
              Surface(
                shape = ExpressiveShapeTokens.NestedInnerItemShape,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  MedTrackerContainedLoadingIndicator(
                    accessibilityLabel = "Processing local file",
                  )
                  Text(
                    text = "Processing file…",
                    style = MaterialTheme.typography.bodyMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }

            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
              SegmentedListItem(
                onClick = { showImportFormatSheet = true },
                shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
                colors = segmentedColors,
                leadingContent = { SectionIconBadge(icon = Icons.Rounded.UploadFile) },
                supportingContent = {
                  Text(
                    text = importSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                trailingContent = {
                  Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                  )
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = "Import Backup: $importSubtitle" },
              ) {
                Text(
                  text = "Import Backup",
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              SegmentedListItem(
                onClick = { showExportFormatSheet = true },
                shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
                colors = segmentedColors,
                leadingContent = { SectionIconBadge(icon = Icons.Rounded.Download) },
                supportingContent = {
                  Text(
                    text = "JSON or CSV",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                trailingContent = {
                  Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                  )
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = "Export Backup: JSON or CSV" },
              ) {
                Text(
                  text = "Export Backup",
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      // 5. About
      item(key = "about_section") {
        val segmentedColors =
          ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
          )
        val versionSummary =
          "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Offline"

        ElevatedCard(
          shape = GroupedSectionShape,
          colors =
            CardDefaults.elevatedCardColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Text(
              text = "About",
              style = MaterialTheme.typography.titleLargeEmphasized,
              maxLines = 1,
              modifier = Modifier.semantics { heading() },
            )

            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
              SegmentedListItem(
                onClick = { showAboutSheet = true },
                shapes = ListItemDefaults.segmentedShapes(index = 0, count = 3),
                colors = segmentedColors,
                leadingContent = { MedTrackerBrandIconBadge(badgeSize = 44.dp) },
                supportingContent = {
                  Text(
                    text = versionSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                trailingContent = {
                  Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                  )
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics {
                      contentDescription =
                        "${AppFlavorConfig.appName} $versionSummary, tap for About details"
                    },
              ) {
                Text(
                  text = AppFlavorConfig.appName,
                  style = MaterialTheme.typography.titleMediumEmphasized,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              SegmentedListItem(
                onClick = { showPrivacyDisclaimerSheet = true },
                shapes = ListItemDefaults.segmentedShapes(index = 1, count = 3),
                colors = segmentedColors,
                leadingContent = { SectionIconBadge(icon = Icons.Rounded.Shield) },
                trailingContent = {
                  Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                  )
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = AppFlavorConfig.compactPrivacyRowTitle },
              ) {
                Text(
                  text = AppFlavorConfig.compactPrivacyRowTitle,
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              SegmentedListItem(
                onClick = { showWhatsNewSheet = true },
                shapes = ListItemDefaults.segmentedShapes(index = 2, count = 3),
                colors = segmentedColors,
                leadingContent = { SectionIconBadge(icon = Icons.Rounded.AutoAwesome) },
                trailingContent = {
                  Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                  )
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = "What's New" },
              ) {
                Text(
                  text = "What's New",
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            if (!AppFlavorConfig.isFossFlavor) {
              BuyMeACoffeeSupportSection(
                onBuyMeACoffeeClick = {
                  ExternalLinkOpener.openBuyMeACoffee(context = context, haptics = haptics)
                },
                showCaption = false,
              )
            }

            CreatorCreditFooterRow(currentYear = currentYear)
          }
        }
      }
    }
  }

  if (showAboutSheet) {
    AboutAppSheet(
      onDismiss = { showAboutSheet = false },
      onOpenWhatsNewClick = {
        showAboutSheet = false
        showWhatsNewSheet = true
      },
      onOpenPrivacyDisclaimerClick = {
        showAboutSheet = false
        showPrivacyDisclaimerSheet = true
      },
    )
  }

  if (showPrivacyDisclaimerSheet) {
    PrivacyAndDisclaimerSheet(
      onDismiss = { showPrivacyDisclaimerSheet = false },
    )
  }

  if (showWhatsNewSheet) {
    WhatsNewSheet(
      isFirstInstall = false,
      onDismissAndMarkSeen = { showWhatsNewSheet = false },
      onSetRepeatPrescriptionUrlClick = {
        showWhatsNewSheet = false
        draftPrescriptionUrl = themePreferences.repeatPrescriptionUrl
        showPrescriptionUrlDialog = true
      },
    )
  }

  if (showPrescriptionUrlDialog && AppFlavorConfig.showPharmacyRepeatPortal) {
    val activeRegion = themePreferences.appRegion
    AlertDialog(
      onDismissRequest = { showPrescriptionUrlDialog = false },
      icon = {
        Icon(
          imageVector = Icons.Rounded.LocalPharmacy,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
      },
      title = { Text("Repeat Prescription Link") },
      text = {
        OutlinedTextField(
          value = draftPrescriptionUrl,
          onValueChange = { draftPrescriptionUrl = it },
          label = { Text("Website URL") },
          placeholder = { Text(activeRegion.refillUrlPlaceholder) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
          modifier =
            Modifier
              .fillMaxWidth()
              .semantics {
                contentDescription = "Repeat Prescription Website URL input"
              },
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val normalized = ExternalLinkOpener.normalizeRepeatPrescriptionUrl(draftPrescriptionUrl)
            onRepeatPrescriptionUrlChange(normalized)
            showPrescriptionUrlDialog = false
          },
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .semantics { contentDescription = "Save Repeat Prescription Website" },
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (themePreferences.repeatPrescriptionUrl.isNotBlank() || draftPrescriptionUrl.isNotBlank()) {
            OutlinedButton(
              onClick = {
                draftPrescriptionUrl = ""
                onRepeatPrescriptionUrlChange("")
                showPrescriptionUrlDialog = false
              },
              modifier =
                Modifier
                  .heightIn(min = 48.dp)
                  .semantics { contentDescription = "Clear Repeat Prescription Website" },
            ) {
              Text("Clear")
            }
          }
          TextButton(
            onClick = { showPrescriptionUrlDialog = false },
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Cancel")
          }
        }
      },
    )
  }

  if (showWidgetCustomizer) {
    WidgetCustomizationDialog(
      initialConfig = themePreferences.widgetStyle,
      appThemeMode = themePreferences.themeMode,
      onSave = { updatedConfig ->
        onWidgetStyleChange(updatedConfig)
        showWidgetCustomizer = false
      },
      onDismiss = { showWidgetCustomizer = false },
    )
  }

  if (showImportFormatSheet) {
    val importSheetState =
      rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
      )
    ModalBottomSheet(
      onDismissRequest = { showImportFormatSheet = false },
      sheetState = importSheetState,
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
      sheetMaxWidth = 640.dp,
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "Import Backup",
          style = MaterialTheme.typography.headlineSmall,
          modifier = Modifier.semantics { heading() },
        )

        val jsonImportTitle =
          if (AppFlavorConfig.isSupplementFlavor) {
            "JSON Routine Backup (.json)"
          } else {
            "JSON Backup (.json)"
          }
        FormatSelectionCard(
          icon = Icons.Rounded.Restore,
          title = jsonImportTitle,
          subtitle = selectedImportMode.label,
          contentDescription = "$jsonImportTitle (${selectedImportMode.label})",
          onClick = {
            showImportFormatSheet = false
            triggerImportJson(selectedImportMode)
          },
        )

        FormatSelectionCard(
          icon = Icons.Rounded.TableChart,
          title = "CSV Spreadsheet (.csv)",
          subtitle = "Bulk import ${AppFlavorConfig.itemPlural}",
          contentDescription = "Import CSV Spreadsheet (.csv)",
          onClick = {
            showImportFormatSheet = false
            triggerImportCsv()
          },
        )

        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Mode:",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          ImportMode.entries.forEach { mode ->
            FilterChip(
              selected = selectedImportMode == mode,
              onClick = { selectedImportMode = mode },
              label = { Text(mode.label, maxLines = 1) },
              modifier =
                Modifier
                  .heightIn(min = 48.dp)
                  .semantics { contentDescription = "Backup restore mode: ${mode.label}" },
            )
          }
        }
      }
    }
  }

  if (showExportFormatSheet) {
    val exportSheetState =
      rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
      )
    ModalBottomSheet(
      onDismissRequest = { showExportFormatSheet = false },
      sheetState = exportSheetState,
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
      sheetMaxWidth = 640.dp,
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "Export Backup",
          style = MaterialTheme.typography.headlineSmall,
          modifier = Modifier.semantics { heading() },
        )

        FormatSelectionCard(
          icon = Icons.Rounded.DataObject,
          title = "JSON Backup",
          subtitle = "${AppFlavorConfig.itemPlural.replaceFirstChar { it.uppercase() }} & ${AppFlavorConfig.doseSingular} logs (.json)",
          contentDescription = "Export JSON Backup",
          onClick = {
            showExportFormatSheet = false
            triggerExportJson()
          },
        )

        FormatSelectionCard(
          icon = Icons.Rounded.TableChart,
          title = "CSV Spreadsheet",
          subtitle = "${AppFlavorConfig.itemPlural.replaceFirstChar { it.uppercase() }} list (.csv)",
          contentDescription = "Export CSV Spreadsheet",
          onClick = {
            showExportFormatSheet = false
            triggerExportMedicationsCsv()
          },
        )
      }
    }
  }

  val pendingReplaceImportUri =
    pendingReplaceImportUriString?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
  pendingReplaceImportUri?.let { targetUri ->
    AlertDialog(
      onDismissRequest = { pendingReplaceImportUriString = null },
      title = { Text("Replace Existing Data?") },
      text = {
        Text(
          "Replace your current $medicationsCount ${AppFlavorConfig.itemPlural} with the selected backup?",
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onImportUriSelected(targetUri, ImportMode.REPLACE_ALL)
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

@Composable
private fun SectionIconBadge(icon: ImageVector) {
  Surface(
    shape = CircleShape,
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    modifier = Modifier.size(40.dp),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@Composable
private fun FormatSelectionCard(
  icon: ImageVector,
  title: String,
  subtitle: String,
  contentDescription: String,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(20.dp))
        .heightIn(min = 60.dp)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { this.contentDescription = contentDescription },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      SectionIconBadge(icon = icon)
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Icon(
        imageVector = Icons.Rounded.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}
