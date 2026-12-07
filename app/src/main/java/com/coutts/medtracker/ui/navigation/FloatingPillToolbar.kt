package com.coutts.medtracker.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Today
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.R
import com.coutts.medtracker.ui.components.FloatingToolbarOrientation

enum class MedTrackerDestination(
  @param:StringRes @get:StringRes val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val accessibilityDescription: String,
) {
  TODAY(
    labelRes = R.string.tab_today,
    selectedIcon = Icons.Rounded.Today,
    unselectedIcon = Icons.Outlined.Today,
    accessibilityDescription = "Today dashboard tab",
  ),
  CALENDAR(
    labelRes = R.string.tab_calendar,
    selectedIcon = Icons.Rounded.CalendarMonth,
    unselectedIcon = Icons.Outlined.CalendarMonth,
    accessibilityDescription = "Adherence calendar and missed dose history tab",
  ),
  MEDICATIONS(
    labelRes = R.string.tab_medications,
    selectedIcon = Icons.Rounded.Medication,
    unselectedIcon = Icons.Outlined.Medication,
    accessibilityDescription = "Medications inventory tab",
  ),
}

@Composable
fun FloatingPillToolbar(
  selectedDestination: MedTrackerDestination,
  onSelectDestination: (MedTrackerDestination) -> Unit,
  showAddFab: Boolean,
  onAddMedicationClick: () -> Unit,
  orientation: FloatingToolbarOrientation = FloatingToolbarOrientation.HORIZONTAL,
  scrollBehavior: androidx.compose.material3.FloatingToolbarScrollBehavior? = null,
  modifier: Modifier = Modifier,
) {
  com.coutts.medtracker.ui.components.FloatingPillToolbar(
    selectedDestination = selectedDestination,
    onSelectDestination = onSelectDestination,
    showAddFab = showAddFab,
    onAddMedicationClick = onAddMedicationClick,
    orientation = orientation,
    scrollBehavior = scrollBehavior,
    modifier =
      if (orientation == FloatingToolbarOrientation.HORIZONTAL) {
        modifier
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 12.dp)
      } else {
        modifier
      },
  )
}
