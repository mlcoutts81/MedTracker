package com.coutts.medtracker.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.domain.model.AppRegion
import com.coutts.medtracker.domain.model.LocalAppRegion
import com.coutts.medtracker.ui.icons.AppIcons

val QUICK_RESTOCK_PRESETS = listOf(28, 56, 84, 30)

fun MedicationEntity.shouldShowLowStockWarning(): Boolean =
  trackStock && refillThreshold > 0 && stockCount <= refillThreshold

@Composable
fun LowStockBadge(
  medication: MedicationEntity,
  region: AppRegion = LocalAppRegion.current,
  modifier: Modifier = Modifier,
) {
  if (!medication.shouldShowLowStockWarning()) return

  val isDepleted = medication.stockCount == 0
  val containerColor =
    if (isDepleted) {
      MaterialTheme.colorScheme.errorContainer
    } else {
      MaterialTheme.colorScheme.tertiaryContainer
    }
  val contentColor =
    if (isDepleted) {
      MaterialTheme.colorScheme.onErrorContainer
    } else {
      MaterialTheme.colorScheme.onTertiaryContainer
    }

  val badgeText =
    if (medication.isInhaler) {
      "Low Stock: ${medication.stockCount} ${region.inhalerShortStockUnit(medication.stockCount)} left"
    } else {
      "Low Stock: ${medication.stockCount} left"
    }
  val a11yLabel =
    "Low Stock warning for ${medication.name}: ${medication.stockCount} left, refill threshold ${medication.refillThreshold}"

  Surface(
    color = containerColor,
    contentColor = contentColor,
    shape = MaterialTheme.shapes.small,
    modifier =
      modifier.semantics(mergeDescendants = true) {
        contentDescription = a11yLabel
      },
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = AppIcons.Warning,
        contentDescription = null,
        tint = contentColor,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = badgeText,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        color = contentColor,
      )
    }
  }
}

@Composable
fun ProminentRestockButton(
  medication: MedicationEntity,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val label = "+ Refill / Add Stock"
  val a11yDescription =
    "Refill or Add Stock for ${medication.name}, currently ${medication.stockCount} remaining"

  if (medication.shouldShowLowStockWarning()) {
    FilledTonalButton(
      onClick = onClick,
      modifier =
        modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp)
          .semantics { contentDescription = a11yDescription },
    ) {
      Icon(imageVector = AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text(label, style = MaterialTheme.typography.labelLarge)
    }
  } else {
    OutlinedButton(
      onClick = onClick,
      modifier =
        modifier
          .heightIn(min = 52.dp)
          .semantics { contentDescription = a11yDescription },
    ) {
      Icon(imageVector = AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text(label, style = MaterialTheme.typography.labelLarge)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickRestockDialog(
  medication: MedicationEntity,
  onDismiss: () -> Unit,
  onConfirmRestock: (Int) -> Unit,
  region: AppRegion = LocalAppRegion.current,
) {
  val presets =
    when {
      AppFlavorConfig.isSupplementFlavor -> region.supplementContainerPresets
      medication.isInhaler -> region.inhalerCanisterPresets
      region == AppRegion.UK -> QUICK_RESTOCK_PRESETS
      else -> region.tabletRestockPresets
    }
  val defaultAmount =
    when {
      AppFlavorConfig.isSupplementFlavor ->
        (region.supplementContainerPresets.getOrNull(1) ?: 60).toString()
      medication.isInhaler ->
        (region.inhalerCanisterPresets.lastOrNull() ?: 200).toString()
      else ->
        (region.tabletRestockPresets.firstOrNull() ?: 28).toString()
    }
  var pillInput by rememberSaveable(medication.id, region.name) { mutableStateOf(defaultAmount) }
  val parsedCount = pillInput.toIntOrNull() ?: 0
  val unitNoun =
    when {
      AppFlavorConfig.isSupplementFlavor -> "servings"
      medication.isInhaler -> "puffs"
      else -> "tablets"
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Restock ${medication.name}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text =
            if (medication.isInhaler) {
              "Current canister stock: ${medication.stockCount} ${region.inhalerShortStockUnit(medication.stockCount)} remaining (threshold: ${medication.refillThreshold})."
            } else {
              "Current stock: ${medication.stockCount} remaining (threshold: ${medication.refillThreshold})."
            },
          style = MaterialTheme.typography.bodyLarge,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          presets.forEach { preset ->
            FilterChip(
              selected = pillInput == preset.toString(),
              onClick = { pillInput = preset.toString() },
              label = { Text("+$preset") },
              modifier =
                Modifier
                  .heightIn(min = 48.dp)
                  .semantics { contentDescription = "Preset add $preset $unitNoun" },
            )
          }
        }
        OutlinedTextField(
          value = pillInput,
          onValueChange = { value -> pillInput = value.filter(Char::isDigit).take(4) },
          label = { Text("Custom amount to add") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { if (parsedCount > 0) onConfirmRestock(parsedCount) },
        enabled = parsedCount > 0,
        modifier =
          Modifier
            .heightIn(min = 48.dp)
            .semantics { contentDescription = "Add $parsedCount $unitNoun to ${medication.name}" },
      ) {
        Text("Add +$parsedCount")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Cancel")
      }
    },
  )
}
