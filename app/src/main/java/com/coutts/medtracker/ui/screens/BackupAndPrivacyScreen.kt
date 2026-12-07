package com.coutts.medtracker.ui.screens

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.coutts.medtracker.data.backup.ImportMode
import com.coutts.medtracker.ui.PermissionStatus
import com.coutts.medtracker.ui.settings.AppThemeMode
import com.coutts.medtracker.ui.settings.SettingsScreen
import com.coutts.medtracker.ui.settings.ThemePreferences

@Composable
fun BackupAndPrivacyScreen(
  medicationsCount: Int,
  permissions: PermissionStatus,
  onImportCsvUriSelected: (Uri) -> Unit,
  onExportSampleCsvUriSelected: (Uri) -> Unit,
  onExportUriSelected: (Uri) -> Unit,
  onImportUriSelected: (Uri, ImportMode) -> Unit,
  onTriggerTestAlarm: () -> Unit,
  onExportMedicationsCsvUriSelected: (Uri) -> Unit = {},
  themePreferences: ThemePreferences = ThemePreferences(),
  onThemeModeChange: (AppThemeMode) -> Unit = {},
  onPureBlackOledChange: (Boolean) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  SettingsScreen(
    medicationsCount = medicationsCount,
    permissions = permissions,
    themePreferences = themePreferences,
    onThemeModeChange = onThemeModeChange,
    onPureBlackOledChange = onPureBlackOledChange,
    onImportCsvUriSelected = onImportCsvUriSelected,
    onExportMedicationsCsvUriSelected = onExportMedicationsCsvUriSelected,
    onExportSampleCsvUriSelected = onExportSampleCsvUriSelected,
    onExportUriSelected = onExportUriSelected,
    onImportUriSelected = onImportUriSelected,
    onTriggerTestAlarm = onTriggerTestAlarm,
    modifier = modifier,
  )
}
