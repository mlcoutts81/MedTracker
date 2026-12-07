package com.coutts.medtracker.ui.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.data.model.DoseStatus
import com.coutts.medtracker.data.model.ScheduledDoseItem
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.domain.model.LocalAppRegion
import com.coutts.medtracker.ui.components.ExpressiveMorphOutlinedButton
import com.coutts.medtracker.ui.components.ExpressiveMorphTonalButton
import com.coutts.medtracker.ui.components.ExpressiveMotionDefaults
import com.coutts.medtracker.ui.components.MedicationIconBadge
import com.coutts.medtracker.ui.inventory.LowStockBadge
import com.coutts.medtracker.ui.inventory.ProminentRestockButton
import com.coutts.medtracker.ui.inventory.shouldShowLowStockWarning
import com.coutts.medtracker.ui.theme.ExpressiveShapeTokens
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter

@Composable
fun TimeSlotStickyHeader(
  scheduledTime: String,
  doses: List<ScheduledDoseItem>,
  onTakeAll: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val systemFormatter = LocalSystemDateTimeFormatter.current
  val formattedSlotTime = systemFormatter.formatTime(scheduledTime)
  val totalMeds = doses.size
  val pendingCount = doses.count { !it.isCompletedOrSkipped }
  val countLabel = AppFlavorConfig.formatItemCountShort(totalMeds)

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.background)
        .padding(top = 8.dp, bottom = 6.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.weight(1f),
    ) {
      Icon(
        imageVector = Icons.Rounded.Schedule,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(22.dp),
      )
      Column {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = formattedSlotTime,
            style = MaterialTheme.typography.titleLargeEmphasized,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
          )
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ) {
            Text(
              text = countLabel,
              style = MaterialTheme.typography.labelMediumEmphasized,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
      }
    }

    if (pendingCount >= 2) {
      ExpressiveMorphTonalButton(
        onClick = onTakeAll,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        colors =
          ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          ),
        modifier =
          Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .heightIn(min = 48.dp)
            .semantics {
              contentDescription =
                "Mark all $formattedSlotTime ${AppFlavorConfig.itemPlural} taken"
            },
      ) {
        Icon(
          imageVector = Icons.Rounded.DoneAll,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "Take All",
          style = MaterialTheme.typography.labelLargeEmphasized,
        )
      }
    }
  }
}

@Composable
fun TimeSlotDoseGroupCard(
  doses: List<ScheduledDoseItem>,
  onTakeDose: (ScheduledDoseItem) -> Unit,
  onSnoozeDose: (ScheduledDoseItem) -> Unit,
  onSkipDose: (ScheduledDoseItem) -> Unit,
  onUndoDose: (ScheduledDoseItem) -> Unit,
  onRestockClick: (ScheduledDoseItem) -> Unit,
  onSnoozeDoseWithMinutes: (ScheduledDoseItem, Int) -> Unit = { item, _ -> onSnoozeDose(item) },
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    doses.forEachIndexed { index, item ->
      val itemShape = expressiveSegmentShape(index = index, count = doses.size)
      TimeSlotMedicationRowCard(
        item = item,
        shape = itemShape,
        onTake = { onTakeDose(item) },
        onSnooze = { onSnoozeDose(item) },
        onSnoozeMinutes = { minutes -> onSnoozeDoseWithMinutes(item, minutes) },
        onSkip = { onSkipDose(item) },
        onUndo = { onUndoDose(item) },
        onRestockClick = { onRestockClick(item) },
      )
    }
  }
}

private fun expressiveSegmentShape(index: Int, count: Int): Shape {
  val outerRadius = ExpressiveShapeTokens.OuterGroupedCardRadius
  val innerRadius = 10.dp
  return when {
    count <= 1 -> RoundedCornerShape(outerRadius)
    index == 0 ->
      RoundedCornerShape(
        topStart = outerRadius,
        topEnd = outerRadius,
        bottomStart = innerRadius,
        bottomEnd = innerRadius,
      )
    index == count - 1 ->
      RoundedCornerShape(
        topStart = innerRadius,
        topEnd = innerRadius,
        bottomStart = outerRadius,
        bottomEnd = outerRadius,
      )
    else -> RoundedCornerShape(innerRadius)
  }
}

@Composable
private fun TimeSlotMedicationRowCard(
  item: ScheduledDoseItem,
  shape: Shape,
  onTake: () -> Unit,
  onSnooze: () -> Unit,
  onSnoozeMinutes: (Int) -> Unit,
  onSkip: () -> Unit,
  onUndo: () -> Unit,
  onRestockClick: () -> Unit,
) {
  val med = item.medication
  val region = LocalAppRegion.current
  val systemFormatter = LocalSystemDateTimeFormatter.current
  val displayTime = systemFormatter.formatTime(item.scheduledTime)
  val isLowStock = med.shouldShowLowStockWarning()

  val statusLabel =
    when (item.status) {
      DoseStatus.TAKEN -> {
        val takenAt =
          item.log?.actionAtEpochMillis?.let { systemFormatter.formatEpochTime(it) }
        if (takenAt != null) "Taken at $takenAt" else "Taken"
      }
      DoseStatus.SNOOZED -> {
        val until =
          item.log?.snoozedUntilEpochMillis?.let { systemFormatter.formatEpochTime(it) }
        if (until != null) "Snoozed until $until" else "Snoozed"
      }
      DoseStatus.SKIPPED -> "Skipped"
      DoseStatus.PENDING -> "Due"
    }

  val a11yStateDescription =
    if (item.status == DoseStatus.PENDING) {
      "Scheduled for $displayTime"
    } else {
      statusLabel
    }

  val customA11yActions =
    buildList {
      if (item.isCompletedOrSkipped) {
        add(
          CustomAccessibilityAction("Undo for ${med.name}") {
            onUndo()
            true
          },
        )
      } else {
        add(
          CustomAccessibilityAction("Take ${med.name}") {
            onTake()
            true
          },
        )
        add(
          CustomAccessibilityAction("Snooze ${med.name} 15 minutes") {
            onSnooze()
            true
          },
        )
        add(
          CustomAccessibilityAction("Skip ${med.name}") {
            onSkip()
            true
          },
        )
      }
      if (isLowStock) {
        add(
          CustomAccessibilityAction("Refill or Add Stock for ${med.name}") {
            onRestockClick()
            true
          },
        )
      }
    }

  val animatedCardColor by animateColorAsState(
    targetValue =
      if (item.isTaken) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
      } else {
        MaterialTheme.colorScheme.surfaceContainerLow
      },
    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
    label = "TimeSlotRowContainerColor",
  )

  ElevatedCard(
    shape = shape,
    modifier =
      Modifier
        .fillMaxWidth()
        .semantics {
          stateDescription = a11yStateDescription
          customActions = customA11yActions
        },
    colors =
      CardDefaults.elevatedCardColors(
        containerColor = animatedCardColor,
      ),
  ) {
    Column(
      modifier =
        Modifier
          .padding(18.dp)
          .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        MedicationIconBadge(
          iconType = med.resolvedIconType,
          pillColor = med.resolvedPillColor,
        )
        Text(
          text = med.name,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        DoseRowStatusBadge(status = item.status, statusLabel = statusLabel)
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = med.formatScheduledCardSubtitle(region),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (med.trackStock) {
          if (isLowStock) {
            LowStockBadge(medication = med)
          } else {
            Text(
              text = med.formatRemainingStockLabel(region),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (item.isCompletedOrSkipped) {
        val undoLabel = if (item.isSkipped) "Undo Skip" else "Undo Take"
        ExpressiveMorphOutlinedButton(
          onClick = onUndo,
          isToggled = true,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 52.dp)
              .semantics {
                contentDescription =
                  "$undoLabel for ${med.name} ${med.dosage} scheduled for $displayTime"
              },
        ) {
          Text(undoLabel, style = MaterialTheme.typography.labelLarge)
        }
      } else {
        ButtonGroup(
          overflowIndicator = {},
          modifier = Modifier.fillMaxWidth(),
          expandedRatio = 0.08f,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          customItem(
            buttonGroupContent = {
              val takeInteraction = remember { MutableInteractionSource() }
              val takePressed by takeInteraction.collectIsPressedAsState()
              val takeCorner by animateDpAsState(
                targetValue = ExpressiveMotionDefaults.resolveInteractiveCornerRadius(takePressed),
                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                label = "TakeMorphCorner",
              )
              Button(
                onClick = onTake,
                interactionSource = takeInteraction,
                shape = RoundedCornerShape(takeCorner),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                modifier =
                  Modifier
                    .weight(1f)
                    .animateWidth(takeInteraction)
                    .heightIn(min = 52.dp)
                    .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
                    .semantics {
                      contentDescription =
                        "Take ${med.name}, ${med.dosage}, scheduled for $displayTime"
                    },
              ) {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "Take",
                  style = MaterialTheme.typography.labelLargeEmphasized,
                  maxLines = 1,
                  softWrap = false,
                )
              }
            },
            menuContent = {},
          )

          customItem(
            buttonGroupContent = {
              SnoozeSplitButton(
                medicationName = med.name,
                dosage = med.dosage,
                isSnoozed = item.status == DoseStatus.SNOOZED,
                onDefaultSnooze = onSnooze,
                onSnoozeMinutes = onSnoozeMinutes,
              )
            },
            menuContent = {},
          )

          customItem(
            buttonGroupContent = {
              val skipInteraction = remember { MutableInteractionSource() }
              val skipPressed by skipInteraction.collectIsPressedAsState()
              val skipCorner by animateDpAsState(
                targetValue = ExpressiveMotionDefaults.resolveInteractiveCornerRadius(skipPressed),
                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                label = "SkipMorphCorner",
              )
              OutlinedButton(
                onClick = onSkip,
                interactionSource = skipInteraction,
                shape = RoundedCornerShape(skipCorner),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier =
                  Modifier
                    .animateWidth(skipInteraction)
                    .heightIn(min = 52.dp)
                    .defaultMinSize(minWidth = 56.dp, minHeight = 52.dp)
                    .semantics {
                      contentDescription =
                        "Skip ${med.name}, ${med.dosage}, scheduled for $displayTime"
                    },
              ) {
                Text(
                  text = "Skip",
                  style = MaterialTheme.typography.labelLarge,
                  maxLines = 1,
                  softWrap = false,
                )
              }
            },
            menuContent = {},
          )
        }
      }

      if (isLowStock) {
        ProminentRestockButton(
          medication = med,
          onClick = onRestockClick,
        )
      }
    }
  }
}

@Composable
private fun DoseRowStatusBadge(
  status: DoseStatus,
  statusLabel: String,
) {
  val (targetBg, targetFg) =
    when (status) {
      DoseStatus.TAKEN ->
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
      DoseStatus.SNOOZED ->
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
      else ->
        MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }

  val animatedBg by animateColorAsState(
    targetValue = targetBg,
    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
    label = "StatusBadgeBg",
  )
  val animatedFg by animateColorAsState(
    targetValue = targetFg,
    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
    label = "StatusBadgeFg",
  )

  Surface(
    color = animatedBg,
    shape = CircleShape,
  ) {
    Text(
      text = statusLabel,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = animatedFg,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun SnoozeSplitButton(
  medicationName: String,
  dosage: String,
  isSnoozed: Boolean,
  onDefaultSnooze: () -> Unit,
  onSnoozeMinutes: (Int) -> Unit,
) {
  var menuExpanded by rememberSaveable { mutableStateOf(false) }
  val snoozeOptions =
    remember {
      listOf(
        15 to "15 min",
        30 to "30 min",
        60 to "1 hour",
        120 to "2 hours",
      )
    }
  val containerColors =
    if (isSnoozed) {
      ButtonDefaults.filledTonalButtonColors(
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
      )
    } else {
      ButtonDefaults.filledTonalButtonColors()
    }

  Box {
    SplitButtonLayout(
      leadingButton = {
        SplitButtonDefaults.TonalLeadingButton(
          onClick = onDefaultSnooze,
          colors = containerColors,
          contentPadding = PaddingValues(start = 12.dp, top = 10.dp, end = 8.dp, bottom = 10.dp),
          modifier =
            Modifier
              .heightIn(min = 52.dp)
              .semantics {
                contentDescription =
                  "Snooze $medicationName, $dosage, for 15 minutes from now"
              },
        ) {
          Text(
            text = "Snooze",
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
          )
        }
      },
      trailingButton = {
        SplitButtonDefaults.TonalTrailingButton(
          checked = menuExpanded,
          onCheckedChange = { menuExpanded = it },
          colors = containerColors,
          modifier =
            Modifier
              .heightIn(min = 52.dp)
              .semantics {
                contentDescription = "More snooze durations for $medicationName"
              },
        ) {
          val chevronRotation by animateFloatAsState(
            targetValue = if (menuExpanded) 180f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "SnoozeChevronRotation",
          )
          Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            modifier =
              Modifier
                .size(SplitButtonDefaults.TrailingIconSize)
                .graphicsLayer { rotationZ = chevronRotation },
          )
        }
      },
    )

    DropdownMenuPopup(
      expanded = menuExpanded,
      onDismissRequest = { menuExpanded = false },
    ) {
      DropdownMenuGroup(
        shapes = MenuDefaults.groupShapes(),
        containerColor = MenuDefaults.groupVibrantContainerColor,
      ) {
        snoozeOptions.forEachIndexed { index, (minutes, label) ->
          SelectableDropdownMenuItem(
            selected = minutes == 15,
            onClick = {
              menuExpanded = false
              onSnoozeMinutes(minutes)
            },
            text = {
              Text(
                text = "Snooze $label",
                style = MaterialTheme.typography.labelLarge,
              )
            },
            shapes = MenuDefaults.itemShape(index, snoozeOptions.size),
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                modifier = Modifier.size(MenuDefaults.LeadingIconSize),
              )
            },
            colors = MenuDefaults.selectableItemVibrantColors(),
          )
        }
      }
    }
  }
}
