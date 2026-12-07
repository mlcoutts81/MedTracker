package com.coutts.medtracker.ui.medications

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.data.model.ALL_DAYS_MASK
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.domain.model.AppRegion
import com.coutts.medtracker.domain.model.LocalAppRegion
import com.coutts.medtracker.ui.components.ExpressiveMorphTonalButton
import com.coutts.medtracker.ui.components.MedicationIconBadge
import com.coutts.medtracker.ui.inventory.QuickRestockDialog
import com.coutts.medtracker.ui.theme.GoogleSansFlexFamily
import kotlin.math.floor

object RepeatPrescriptionFormatter {
  val UK_RESTOCK_PACK_SIZES = listOf(28, 56, 84)

  fun restockPresetsFor(
    medication: MedicationEntity,
    region: AppRegion = AppRegion.UK,
  ): List<Int> =
    if (medication.isInhaler) {
      region.inhalerCanisterPresets
    } else {
      region.tabletRestockPresets
    }

  fun bannerTitle(
    lowCount: Int,
    region: AppRegion = AppRegion.UK,
  ): String {
    val noun = if (lowCount == 1) "medication" else "medications"
    val suffix =
      when (region) {
        AppRegion.UK -> "due for repeat order"
        AppRegion.US -> "due for Rx refill"
        AppRegion.EU -> "due for prescription renewal"
      }
    return "$lowCount $noun $suffix"
  }

  /**
   * Estimates whole days of medication stock remaining based on `scheduleTimes.size` and
   * `effectiveUnitsPerDose`. Returns `null` for `AS_NEEDED` (PRN) medications.
   */
  fun estimateDaysLeft(medication: MedicationEntity): Int? {
    if (medication.frequencyType == FrequencyType.AS_NEEDED || medication.scheduleTimes.isEmpty()) {
      return null
    }
    if (medication.stockCount <= 0) return 0

    val unitsPerScheduledSlot = medication.effectiveUnitsPerDose
    val slotsPerScheduledDay = medication.scheduleTimes.size.coerceAtLeast(1)
    val unitsOnActiveDay = slotsPerScheduledDay * unitsPerScheduledSlot

    if (medication.frequencyType == FrequencyType.SPECIFIC_DAYS) {
      val activeDaysPerWeek =
        Integer.bitCount(medication.daysOfWeekMask and ALL_DAYS_MASK).coerceIn(1, 7)
      val avgUnitsPerDay = unitsOnActiveDay * (activeDaysPerWeek / 7.0)
      return floor(medication.stockCount / avgUnitsPerDay).toInt()
    }

    return medication.stockCount / unitsOnActiveDay
  }

  fun formatStockAndDaysLeft(
    medication: MedicationEntity,
    region: AppRegion = AppRegion.UK,
  ): String {
    val stockPrefix =
      if (medication.isInhaler) {
        "${medication.stockCount} ${region.inhalerShortStockUnit(medication.stockCount)} left"
      } else {
        "${medication.stockCount} left"
      }
    if (medication.stockCount <= 0) {
      return "$stockPrefix • Out of stock"
    }
    val daysLeft = estimateDaysLeft(medication)
    return when {
      daysLeft == null -> "$stockPrefix • As needed (PRN)"
      daysLeft == 0 -> "$stockPrefix • <1 day left"
      daysLeft == 1 -> "$stockPrefix • ~1 day left"
      else -> "$stockPrefix • ~$daysLeft days left"
    }
  }

  /**
   * Formats clean plain-text prescription request copy for Android's local [ClipboardManager].
   */
  fun formatClipboardRequest(
    medications: List<MedicationEntity>,
    region: AppRegion = AppRegion.UK,
  ): String {
    return buildString {
      append("${region.refillActionTitle} Request:")
      medications.forEach { med ->
        val trimmedDosage = med.dosage.trim()
        val dosagePart = if (trimmedDosage.isNotEmpty()) " $trimmedDosage" else ""
        append("\n- ${med.name.trim()}$dosagePart")
      }
    }
  }

  fun copyToClipboard(
    context: Context,
    medications: List<MedicationEntity>,
    region: AppRegion = AppRegion.UK,
  ): String {
    val text = formatClipboardRequest(medications, region)
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("${region.refillActionTitle} Request", text))
    return text
  }
}

/**
 * Subtle, dismissible Material 3 tonal banner shown at the top of `MedicationsScreen` whenever one
 * or more active medications have `stockCount <= refillThreshold`.
 */
@Composable
fun RepeatPrescriptionBanner(
  lowStockCount: Int,
  onOpenChecklist: () -> Unit,
  onDismiss: () -> Unit,
  region: AppRegion = LocalAppRegion.current,
  modifier: Modifier = Modifier,
) {
  if (lowStockCount <= 0) return
  val title = RepeatPrescriptionFormatter.bannerTitle(lowStockCount, region)
  val packPreview =
    region.tabletRestockPresets.take(2).joinToString(" / ") { "+$it" }

  Surface(
    onClick = onOpenChecklist,
    shape = RoundedCornerShape(22.dp),
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    modifier =
      modifier
        .fillMaxWidth()
        .semantics {
          contentDescription = "$title, tap to open Repeat Prescription Checklist"
        },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.size(40.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Assignment,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontFamily = GoogleSansFlexFamily,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "Tap to copy pharmacy list or $packPreview restock",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      IconButton(
        onClick = onDismiss,
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .semantics { contentDescription = "Dismiss repeat order banner" },
      ) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

/**
 * Compact Material 3 tonal indicator shown on `TodayDashboardScreen` whenever one or more active
 * medications have `stockCount <= refillThreshold`.
 */
@Composable
fun RepeatPrescriptionCompactIndicator(
  lowStockCount: Int,
  onClick: () -> Unit,
  region: AppRegion = LocalAppRegion.current,
  modifier: Modifier = Modifier,
) {
  if (lowStockCount <= 0) return
  val title = RepeatPrescriptionFormatter.bannerTitle(lowStockCount, region)

  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    modifier =
      modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .semantics {
          contentDescription = "$title, tap to open Repeat Prescription Checklist"
        },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.Assignment,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Icon(
        imageVector = Icons.Rounded.ChevronRight,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RepeatPrescriptionSheet(
  lowStockMedications: List<MedicationEntity>,
  onRefillMedication: (MedicationEntity, Int) -> Unit,
  onDismiss: () -> Unit,
  region: AppRegion = LocalAppRegion.current,
) {
  val context = LocalContext.current
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

  var copiedConfirmation by rememberSaveable { mutableStateOf(false) }
  var customRestockMedId by rememberSaveable { mutableStateOf<Long?>(null) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    sheetMaxWidth = 640.dp,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .imePadding()
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "${region.refillActionTitle} Checklist",
          style = MaterialTheme.typography.headlineSmall,
          fontFamily = GoogleSansFlexFamily,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.semantics { heading() },
        )
        Text(
          text =
            if (lowStockMedications.isEmpty()) {
              "All prescriptions have been topped up above their refill thresholds."
            } else {
              "${RepeatPrescriptionFormatter.bannerTitle(lowStockMedications.size, region)} • One-tap restock once collected."
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (lowStockMedications.isNotEmpty()) {
        ExpressiveMorphTonalButton(
          onClick = {
            RepeatPrescriptionFormatter.copyToClipboard(context, lowStockMedications, region)
            copiedConfirmation = true
            Toast.makeText(
              context,
              "Copied prescription list to clipboard",
              Toast.LENGTH_SHORT,
            ).show()
          },
          isToggled = copiedConfirmation,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 52.dp)
              .semantics {
                contentDescription = "Copy List for GP / Pharmacy"
              },
        ) {
          Icon(
            imageVector = if (copiedConfirmation) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text =
              if (copiedConfirmation) {
                "Copied List for GP / Pharmacy"
              } else {
                "Copy List for GP / Pharmacy"
              },
            style = MaterialTheme.typography.labelLarge,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
          )
        }

        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
          contentPadding = PaddingValues(vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(
            items = lowStockMedications,
            key = { it.id },
          ) { medication ->
            RepeatPrescriptionItemCard(
              medication = medication,
              region = region,
              onQuickPackRestock = { addedCount -> onRefillMedication(medication, addedCount) },
              onCustomRestockClick = { customRestockMedId = medication.id },
            )
          }
        }
      } else {
        Spacer(modifier = Modifier.height(4.dp))
        FilledTonalButton(
          onClick = onDismiss,
          shape = CircleShape,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 52.dp),
        ) {
          Text(
            text = "Done",
            style = MaterialTheme.typography.labelLarge,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }

  val customRestockTarget =
    customRestockMedId?.let { targetId ->
      lowStockMedications.firstOrNull { it.id == targetId }
    }
  customRestockTarget?.let { target ->
    QuickRestockDialog(
      medication = target,
      region = region,
      onDismiss = { customRestockMedId = null },
      onConfirmRestock = { addedCount ->
        onRefillMedication(target, addedCount)
        customRestockMedId = null
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepeatPrescriptionItemCard(
  medication: MedicationEntity,
  region: AppRegion,
  onQuickPackRestock: (Int) -> Unit,
  onCustomRestockClick: () -> Unit,
) {
  val stockSummary = RepeatPrescriptionFormatter.formatStockAndDaysLeft(medication, region)
  val restockPresets = RepeatPrescriptionFormatter.restockPresetsFor(medication, region)

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        MedicationIconBadge(
          iconType = medication.resolvedIconType,
          pillColor = medication.resolvedPillColor,
        )

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text =
              if (medication.dosage.isNotBlank()) {
                "${medication.name} (${medication.dosage})"
              } else {
                medication.name
              },
            style = MaterialTheme.typography.titleMedium,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = stockSummary,
            style = MaterialTheme.typography.bodyMedium,
            color =
              if (medication.stockCount == 0) {
                MaterialTheme.colorScheme.error
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
          )
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        restockPresets.forEach { packSize ->
          AssistChip(
            onClick = { onQuickPackRestock(packSize) },
            label = {
              Text(
                text = "+$packSize",
                fontFamily = GoogleSansFlexFamily,
                fontWeight = FontWeight.Bold,
              )
            },
            shape = CircleShape,
            colors =
              AssistChipDefaults.assistChipColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
              ),
            border = null,
            modifier =
              Modifier
                .heightIn(min = 40.dp)
                .semantics {
                  contentDescription = "Restock +$packSize for ${medication.name}"
                },
          )
        }

        AssistChip(
          onClick = onCustomRestockClick,
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Edit,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
          label = {
            Text(
              text = "Custom",
              fontFamily = GoogleSansFlexFamily,
              fontWeight = FontWeight.Medium,
            )
          },
          shape = CircleShape,
          modifier =
            Modifier
              .heightIn(min = 40.dp)
              .semantics {
                contentDescription = "Custom restock amount for ${medication.name}"
              },
        )
      }
    }
  }
}
