package com.coutts.medtracker.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarHorizontalFabPosition
import androidx.compose.material3.FloatingToolbarScrollBehavior
import androidx.compose.material3.FloatingToolbarVerticalFabPosition
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.VerticalFloatingToolbar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.navigation.MedTrackerDestination

enum class FloatingToolbarOrientation {
  HORIZONTAL,
  VERTICAL,
}

/**
 * Official Material 3 1.5.0 Expressive Floating Toolbar across every device posture:
 * - [FloatingToolbarOrientation.HORIZONTAL] (Compact portrait): [HorizontalFloatingToolbar] paired
 *   with [FloatingToolbarDefaults.VibrantFloatingActionButton] at the trailing edge and optional
 *   [FloatingToolbarScrollBehavior] collapse/expand on list scroll.
 * - [FloatingToolbarOrientation.VERTICAL] (Landscape, unfolded foldable, & tablet):
 *   [VerticalFloatingToolbar] paired with [FloatingToolbarDefaults.VibrantFloatingActionButton]
 *   anchored cleanly above the rail (`FloatingToolbarVerticalFabPosition.Top`).
 */
@Composable
fun FloatingPillToolbar(
  selectedDestination: MedTrackerDestination,
  onSelectDestination: (MedTrackerDestination) -> Unit,
  showAddFab: Boolean,
  onAddMedicationClick: () -> Unit,
  orientation: FloatingToolbarOrientation = FloatingToolbarOrientation.HORIZONTAL,
  expanded: Boolean = true,
  scrollBehavior: FloatingToolbarScrollBehavior? = null,
  modifier: Modifier = Modifier,
) {
  val toolbarColors =
    FloatingToolbarDefaults.standardFloatingToolbarColors(
      toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      toolbarContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )

  if (orientation == FloatingToolbarOrientation.VERTICAL) {
    if (showAddFab) {
      VerticalFloatingToolbar(
        expanded = expanded,
        floatingActionButton = {
          FloatingToolbarDefaults.VibrantFloatingActionButton(
            onClick = onAddMedicationClick,
            modifier =
              Modifier.semantics {
                contentDescription = "Add ${AppFlavorConfig.itemSingularTitle}"
              },
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = null,
              modifier = Modifier.size(26.dp),
            )
          }
        },
        modifier = modifier,
        colors = toolbarColors,
        floatingActionButtonPosition = FloatingToolbarVerticalFabPosition.Top,
      ) {
        MedTrackerDestination.entries.forEach { destination ->
          val isSelected = selectedDestination == destination
          val label = stringResource(destination.labelRes)
          FloatingToolbarVerticalDestinationItem(
            label = label,
            accessibilityDescription = destination.accessibilityDescription,
            selected = isSelected,
            icon = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
            onClick = { onSelectDestination(destination) },
          )
        }
      }
    } else {
      VerticalFloatingToolbar(
        expanded = expanded,
        modifier = modifier,
        colors = toolbarColors,
      ) {
        MedTrackerDestination.entries.forEach { destination ->
          val isSelected = selectedDestination == destination
          val label = stringResource(destination.labelRes)
          FloatingToolbarVerticalDestinationItem(
            label = label,
            accessibilityDescription = destination.accessibilityDescription,
            selected = isSelected,
            icon = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
            onClick = { onSelectDestination(destination) },
          )
        }
      }
    }
  } else {
    if (showAddFab) {
      HorizontalFloatingToolbar(
        expanded = expanded,
        floatingActionButton = {
          FloatingToolbarDefaults.VibrantFloatingActionButton(
            onClick = onAddMedicationClick,
            modifier =
              Modifier.semantics {
                contentDescription = "Add ${AppFlavorConfig.itemSingularTitle}"
              },
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = null,
              modifier = Modifier.size(26.dp),
            )
          }
        },
        modifier = modifier,
        colors = toolbarColors,
        scrollBehavior = scrollBehavior,
        floatingActionButtonPosition = FloatingToolbarHorizontalFabPosition.End,
      ) {
        MedTrackerDestination.entries.forEach { destination ->
          val isSelected = selectedDestination == destination
          val label = stringResource(destination.labelRes)
          FloatingToolbarHorizontalDestinationItem(
            label = label,
            accessibilityDescription = destination.accessibilityDescription,
            selected = isSelected,
            showExpandedLabel = expanded && isSelected,
            icon = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
            onClick = { onSelectDestination(destination) },
          )
        }
      }
    } else {
      HorizontalFloatingToolbar(
        expanded = expanded,
        modifier = modifier,
        colors = toolbarColors,
        scrollBehavior = scrollBehavior,
      ) {
        MedTrackerDestination.entries.forEach { destination ->
          val isSelected = selectedDestination == destination
          val label = stringResource(destination.labelRes)
          FloatingToolbarHorizontalDestinationItem(
            label = label,
            accessibilityDescription = destination.accessibilityDescription,
            selected = isSelected,
            showExpandedLabel = expanded && isSelected,
            icon = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
            onClick = { onSelectDestination(destination) },
          )
        }
      }
    }
  }
}

@Composable
private fun FloatingToolbarHorizontalDestinationItem(
  label: String,
  accessibilityDescription: String,
  selected: Boolean,
  showExpandedLabel: Boolean,
  icon: ImageVector,
  onClick: () -> Unit,
) {
  ToggleButton(
    checked = selected,
    onCheckedChange = { onClick() },
    colors =
      ToggleButtonDefaults.colors(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
      ),
    modifier =
      Modifier
        .animateContentSize(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec())
        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        .heightIn(min = 48.dp)
        .semantics {
          role = Role.Tab
          contentDescription = "$label, $accessibilityDescription"
        },
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(21.dp),
      )
      if (showExpandedLabel) {
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = label,
          style = MaterialTheme.typography.labelLargeEmphasized,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun FloatingToolbarVerticalDestinationItem(
  label: String,
  accessibilityDescription: String,
  selected: Boolean,
  icon: ImageVector,
  onClick: () -> Unit,
) {
  ToggleButton(
    checked = selected,
    onCheckedChange = { onClick() },
    colors =
      ToggleButtonDefaults.colors(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
      ),
    modifier =
      Modifier
        .animateContentSize(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec())
        .defaultMinSize(
          minWidth = 48.dp,
          minHeight = if (selected) 56.dp else 48.dp,
        )
        .semantics {
          role = Role.Tab
          contentDescription = "$label, $accessibilityDescription"
        },
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      modifier = Modifier.size(22.dp),
    )
  }
}
