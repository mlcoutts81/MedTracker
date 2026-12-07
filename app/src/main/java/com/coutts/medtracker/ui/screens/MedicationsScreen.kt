@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.coutts.medtracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.data.model.DoseLogEntity
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.domain.PrnSafetyEvaluator
import com.coutts.medtracker.domain.PrnSafetyStatus
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.domain.model.AppRegion
import com.coutts.medtracker.domain.model.LocalAppRegion
import com.coutts.medtracker.domain.ocr.PrescriptionOcrParser
import com.coutts.medtracker.domain.ocr.PrescriptionScanParseResult
import com.coutts.medtracker.ui.components.ExpressiveGappedLinearProgressBar
import com.coutts.medtracker.ui.components.ExpressiveMorphButton
import com.coutts.medtracker.ui.components.ExpressiveMotionDefaults
import com.coutts.medtracker.ui.components.ExpressivePolygonIconBadge
import com.coutts.medtracker.ui.components.MedTrackerContainedLoadingIndicator
import com.coutts.medtracker.ui.components.MedTrackerInlineLoadingIndicator
import com.coutts.medtracker.ui.components.MedicationIconBadge
import com.coutts.medtracker.ui.components.rememberDebouncedLoadingVisibility
import com.coutts.medtracker.ui.icons.AppIcons
import com.coutts.medtracker.ui.inventory.LowStockBadge
import com.coutts.medtracker.ui.inventory.ProminentRestockButton
import com.coutts.medtracker.ui.inventory.QuickRestockDialog
import com.coutts.medtracker.ui.inventory.shouldShowLowStockWarning
import com.coutts.medtracker.ui.medications.RepeatPrescriptionBanner
import com.coutts.medtracker.ui.medications.RepeatPrescriptionSheet
import com.coutts.medtracker.ui.navigation.LocalMedTrackerAdaptiveSpec
import com.coutts.medtracker.ui.navigation.MedTrackerScreenTopHeader
import com.coutts.medtracker.ui.ocr.PrescriptionScanReviewSheet
import com.coutts.medtracker.ui.ocr.ScannerSourcePickerSheet
import com.coutts.medtracker.ui.ocr.rememberPrescriptionScanController
import com.coutts.medtracker.ui.theme.ExpressiveShapeTokens
import com.coutts.medtracker.ui.today.PrnStatusBadge
import com.coutts.medtracker.ui.today.rememberLiveMinuteClockMillis
import com.coutts.medtracker.ui.util.ExternalLinkOpener
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter
import com.coutts.medtracker.ui.util.rememberPixelHaptics

@Composable
fun MedicationsScreen(
  medications: List<MedicationEntity>,
  recentTakenLogs: List<DoseLogEntity> = emptyList(),
  repeatPrescriptionUrl: String = "",
  initialRestockMedicationId: Long?,
  onInitialRestockConsumed: () -> Unit,
  onAddMedicationClick: () -> Unit,
  onEditMedication: (MedicationEntity) -> Unit,
  onDeleteMedication: (MedicationEntity) -> Unit,
  onRefillMedication: (MedicationEntity, Int) -> Unit,
  initialOpenOcrScanner: Boolean = false,
  onInitialOpenOcrScannerConsumed: () -> Unit = {},
  onAddScannedMedications: (List<MedicationEntity>) -> Unit = {},
  onOpenAddWithScannedLine: (String, String) -> Unit = { _, _ -> },
  onOpenSettingsClick: () -> Unit = {},
  region: AppRegion = LocalAppRegion.current,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val haptics = rememberPixelHaptics()
  val adaptiveSpec = LocalMedTrackerAdaptiveSpec.current
  val hasPrnMedications = medications.any { it.frequencyType == FrequencyType.AS_NEEDED }
  val liveNowMillis = rememberLiveMinuteClockMillis(enabled = hasPrnMedications)

  // Saveable IDs so folding/unfolding or rotating preserves open restock/delete dialogs
  var medicationPendingRefillId by rememberSaveable { mutableStateOf<Long?>(null) }
  var medicationPendingDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }
  var showRepeatPrescriptionSheet by rememberSaveable { mutableStateOf(false) }
  var showScannerSourcePicker by rememberSaveable { mutableStateOf(false) }
  var activeScanReviewResult by remember { mutableStateOf<PrescriptionScanParseResult?>(null) }
  var dismissedLowStockSignature by rememberSaveable { mutableStateOf("") }

  val scanController =
    rememberPrescriptionScanController { parseResult ->
      activeScanReviewResult = parseResult
    }

  val lowStockMedications = medications.filter { it.isLowStock }
  val currentLowStockSignature =
    lowStockMedications.map { it.id }.sorted().joinToString(",")
  val normalizedPortalUrl = ExternalLinkOpener.normalizeRepeatPrescriptionUrl(repeatPrescriptionUrl)
  val hasRepeatPortalUrl = normalizedPortalUrl.isNotBlank()

  val launchRepeatPortal = {
    ExternalLinkOpener.openRepeatPrescriptionWebsite(
      context = context,
      rawOrNormalizedUrl = normalizedPortalUrl,
      haptics = haptics,
    )
  }

  LaunchedEffect(initialRestockMedicationId, medications) {
    val targetId = initialRestockMedicationId ?: return@LaunchedEffect
    if (medications.any { it.id == targetId }) {
      medicationPendingRefillId = targetId
      onInitialRestockConsumed()
    }
  }

  LaunchedEffect(initialOpenOcrScanner) {
    if (initialOpenOcrScanner && AppFlavorConfig.hasOcrScanner) {
      showScannerSourcePicker = true
      onInitialOpenOcrScannerConsumed()
    } else if (initialOpenOcrScanner) {
      onInitialOpenOcrScannerConsumed()
    }
  }

  val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val bottomContentPadding = navBottomInset + adaptiveSpec.bottomToolbarClearance

  Column(modifier = modifier.fillMaxSize()) {
    MedTrackerScreenTopHeader(
      title = AppFlavorConfig.stackScreenTitle,
      subtitle =
        "${AppFlavorConfig.formatItemCountFull(medications.size)} stored on device",
      onOpenSettingsClick = onOpenSettingsClick,
    )

    LazyVerticalGrid(
      columns = GridCells.Adaptive(minSize = 320.dp),
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding =
        PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 8.dp,
          bottom = bottomContentPadding,
        ),
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      if (AppFlavorConfig.hasOcrScanner) {
        item(
          key = "scan_prescription_quick_action",
          span = { GridItemSpan(maxLineSpan) },
        ) {
          val showScanContainedOverlay =
            rememberDebouncedLoadingVisibility(scanController.isProcessing)
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(
              onClick = { showScannerSourcePicker = true },
              enabled = !scanController.isProcessing,
              shape = CircleShape,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .semantics {
                    contentDescription =
                      if (AppFlavorConfig.isSupplementFlavor) {
                        "Scan Supplement Tub / Bottle Label"
                      } else {
                        "Scan Prescription Slip or Medication Box"
                      }
                  },
            ) {
              if (scanController.isProcessing) {
                MedTrackerInlineLoadingIndicator(
                  size = 18.dp,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.DocumentScanner,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text =
                  if (scanController.isProcessing) {
                    if (AppFlavorConfig.isSupplementFlavor) {
                      "Scanning label offline…"
                    } else {
                      "Scanning prescription offline…"
                    }
                  } else {
                    AppFlavorConfig.scanPrimaryButtonLabel
                  },
                style = MaterialTheme.typography.labelLargeEmphasized,
              )
            }

            if (showScanContainedOverlay) {
              Surface(
                shape = ExpressiveShapeTokens.NestedCardShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier =
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                  MedTrackerContainedLoadingIndicator(
                    accessibilityLabel = "Processing label offline",
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "Reading label on-device",
                      style = MaterialTheme.typography.titleSmallEmphasized,
                    )
                    Text(
                      text = "ML Kit OCR runs 100% offline with zero network access.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }

      if (AppFlavorConfig.showPharmacyRepeatPortal) {
        if (hasRepeatPortalUrl) {
          item(
            key = "repeat_prescription_portal_header",
            span = { GridItemSpan(maxLineSpan) },
          ) {
            RefillPrescriptionPortalHeader(
              portalUrl = normalizedPortalUrl,
              lowStockCount = lowStockMedications.size,
              region = region,
              onRefillPrescriptionClick = launchRepeatPortal,
            )
          }
        } else if (lowStockMedications.isNotEmpty()) {
          val setPortalHelperLabel =
            when (region) {
              AppRegion.UK -> "Set repeat prescription link in Settings"
              AppRegion.US -> "Set Rx refill link in Settings"
              AppRegion.EU -> "Set prescription renewal link in Settings"
            }
          item(
            key = "set_repeat_prescription_link_helper",
            span = { GridItemSpan(maxLineSpan) },
          ) {
            AssistChip(
              onClick = onOpenSettingsClick,
              label = {
                Text(
                  text = setPortalHelperLabel,
                  style = MaterialTheme.typography.labelLarge,
                )
              },
              leadingIcon = {
                Icon(
                  imageVector = Icons.Rounded.LocalPharmacy,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
              },
              shape = CircleShape,
              modifier =
                Modifier
                  .heightIn(min = 48.dp)
                  .semantics {
                    contentDescription = setPortalHelperLabel
                  },
            )
          }
        }

        if (
          lowStockMedications.isNotEmpty() &&
            currentLowStockSignature != dismissedLowStockSignature
        ) {
          item(
            key = "repeat_prescription_banner",
            span = { GridItemSpan(maxLineSpan) },
          ) {
            RepeatPrescriptionBanner(
              lowStockCount = lowStockMedications.size,
              onOpenChecklist = { showRepeatPrescriptionSheet = true },
              onDismiss = { dismissedLowStockSignature = currentLowStockSignature },
            )
          }
        }
      }

      if (medications.isEmpty()) {
        val emptyHeading =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Your Supplement Stack Is Empty"
          } else {
            "No Medication Profiles Yet"
          }
        val emptyBody =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Tap Add Supplement to set up a vitamin, softgel, powder, or wellness routine reminder."
          } else {
            "Tap Add Medication to create a medication profile, stock count, and reminder schedule."
          }
        val addBtnText = "Add ${AppFlavorConfig.itemSingularTitle}"
        item(
          key = "meds_empty",
          span = { GridItemSpan(maxLineSpan) },
        ) {
          Card(
            shape = ExpressiveShapeTokens.OuterGroupedCardShape,
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          ) {
            Column(
              modifier = Modifier.padding(24.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              ExpressivePolygonIconBadge(
                icon = AppIcons.Pill,
                polygon = MaterialShapes.Cookie9Sided,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                badgeSize = 54.dp,
                iconSize = 26.dp,
              )
              Text(
                text = emptyHeading,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
              )
              Text(
                text = emptyBody,
                style = MaterialTheme.typography.bodyLarge,
              )
              ExpressiveMorphButton(
                onClick = onAddMedicationClick,
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = "$addBtnText profile" },
              ) {
                Icon(imageVector = AppIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(addBtnText, style = MaterialTheme.typography.labelLarge)
              }
            }
          }
        }
      } else {
        items(
          items = medications,
          key = { it.id },
        ) { medication ->
          val prnSafetyStatus =
            if (medication.frequencyType == FrequencyType.AS_NEEDED) {
              PrnSafetyEvaluator.evaluateFromLogs(
                medication = medication,
                takenLogsNewestFirst = recentTakenLogs,
                nowMillis = liveNowMillis,
              )
            } else {
              null
            }

          MedicationProfileCard(
            medication = medication,
            prnSafetyStatus = prnSafetyStatus,
            nowMillis = liveNowMillis,
            region = region,
            showRefillOnlineButton =
              AppFlavorConfig.showPharmacyRepeatPortal &&
                hasRepeatPortalUrl &&
                medication.stockCount <= medication.refillThreshold,
            onRefillOnlineClick = launchRepeatPortal,
            onRefillClick = { medicationPendingRefillId = medication.id },
            onEditClick = { onEditMedication(medication) },
            onDeleteClick = { medicationPendingDeleteId = medication.id },
            modifier =
              Modifier.animateItem(
                fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
              ),
          )
        }
      }
    }
  }

  if (showRepeatPrescriptionSheet) {
    RepeatPrescriptionSheet(
      lowStockMedications = lowStockMedications,
      onRefillMedication = onRefillMedication,
      onDismiss = { showRepeatPrescriptionSheet = false },
    )
  }

  if (showScannerSourcePicker) {
    ScannerSourcePickerSheet(
      onTakePhoto = scanController.launchTakePhoto,
      onChooseImage = scanController.launchChooseImage,
      onDismiss = { showScannerSourcePicker = false },
    )
  }

  activeScanReviewResult?.let { scanResult ->
    PrescriptionScanReviewSheet(
      scanResult = scanResult,
      onConfirmAddSelected = { selectedEntities ->
        activeScanReviewResult = null
        onAddScannedMedications(selectedEntities)
      },
      onTapFallbackRawLine = { rawLine ->
        val (fallbackName, fallbackDosage) =
          PrescriptionOcrParser.parseFallbackLineForEditor(rawLine, region = region)
        activeScanReviewResult = null
        onOpenAddWithScannedLine(fallbackName, fallbackDosage)
      },
      onDismiss = { activeScanReviewResult = null },
    )
  }

  val medicationPendingRefill =
    medicationPendingRefillId?.let { id -> medications.firstOrNull { it.id == id } }
  medicationPendingRefill?.let { target ->
    QuickRestockDialog(
      medication = target,
      onDismiss = { medicationPendingRefillId = null },
      onConfirmRestock = { count ->
        onRefillMedication(target, count)
        medicationPendingRefillId = null
      },
    )
  }

  val medicationPendingDelete =
    medicationPendingDeleteId?.let { id -> medications.firstOrNull { it.id == id } }
  medicationPendingDelete?.let { target ->
    AlertDialog(
      onDismissRequest = { medicationPendingDeleteId = null },
      title = { Text("Delete ${target.name}?") },
      text = {
        Text(
          "This will remove ${target.name} (${target.dosage}), cancel its scheduled alarms, and remove its dose history from this device.",
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onDeleteMedication(target)
            medicationPendingDeleteId = null
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { medicationPendingDeleteId = null },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun RefillPrescriptionPortalHeader(
  portalUrl: String,
  lowStockCount: Int,
  region: AppRegion,
  onRefillPrescriptionClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val displayHost = ExternalLinkOpener.extractDisplayHost(portalUrl)
  val portalActionLabel =
    if (region == AppRegion.UK) "Refill Prescription" else region.refillActionTitle
  if (lowStockCount > 0) {
    val medWord = if (lowStockCount == 1) "med" else "meds"
    Surface(
      shape = ExpressiveShapeTokens.OuterGroupedCardShape,
      color = MaterialTheme.colorScheme.primaryContainer,
      contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
      modifier = modifier.fillMaxWidth(),
    ) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.LocalPharmacy,
          contentDescription = null,
          modifier = Modifier.size(24.dp),
        )
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = "$lowStockCount $medWord low on stock • $portalActionLabel",
            style = MaterialTheme.typography.titleMediumEmphasized,
          )
          Text(
            text = displayHost,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Button(
          onClick = onRefillPrescriptionClick,
          shape = CircleShape,
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .semantics {
                contentDescription = "$portalActionLabel on $displayHost"
              },
        ) {
          Text(
            text = portalActionLabel,
            style = MaterialTheme.typography.labelLargeEmphasized,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  } else {
    FilledTonalButton(
      onClick = onRefillPrescriptionClick,
      shape = CircleShape,
      modifier =
        modifier
          .fillMaxWidth()
          .heightIn(min = 50.dp)
          .semantics {
            contentDescription = "$portalActionLabel on $displayHost"
          },
    ) {
      Icon(
        imageVector = Icons.Rounded.LocalPharmacy,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = "$portalActionLabel ($displayHost)",
        style = MaterialTheme.typography.labelLargeEmphasized,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.width(6.dp))
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun MedicationProfileCard(
  medication: MedicationEntity,
  prnSafetyStatus: PrnSafetyStatus?,
  nowMillis: Long,
  region: AppRegion,
  showRefillOnlineButton: Boolean,
  onRefillOnlineClick: () -> Unit,
  onRefillClick: () -> Unit,
  onEditClick: () -> Unit,
  onDeleteClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val systemFormatter = LocalSystemDateTimeFormatter.current
  val timesText =
    if (medication.scheduledTimes.isEmpty()) {
      if (AppFlavorConfig.isSupplementFlavor) {
        "Flexible quick logging"
      } else {
        "As-needed quick logging"
      }
    } else {
      medication.scheduleTimes.joinToString(", ") { systemFormatter.formatTime(it) }
    }
  val isLowStock = medication.shouldShowLowStockWarning()
  val stockProgress =
    ExpressiveMotionDefaults.computeStockProgressFraction(
      stockCount = medication.stockCount,
      refillThreshold = medication.refillThreshold,
      isInhaler = medication.isInhaler,
    )
  val stockBarColor =
    when {
      medication.stockCount == 0 -> MaterialTheme.colorScheme.error
      isLowStock -> MaterialTheme.colorScheme.tertiary
      else -> MaterialTheme.colorScheme.primary
    }

  ElevatedCard(
    shape = ExpressiveShapeTokens.OuterGroupedCardShape,
    colors =
      CardDefaults.elevatedCardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      ),
    modifier =
      modifier
        .fillMaxWidth()
        .semantics {
          customActions =
            buildList {
              if (medication.trackStock) {
                add(
                  CustomAccessibilityAction("Refill or Add Stock for ${medication.name}") {
                    onRefillClick()
                    true
                  },
                )
              }
              if (showRefillOnlineButton) {
                add(
                  CustomAccessibilityAction("Refill Online for ${medication.name}") {
                    onRefillOnlineClick()
                    true
                  },
                )
              }
              add(
                CustomAccessibilityAction("Edit ${medication.name}") {
                  onEditClick()
                  true
                },
              )
              add(
                CustomAccessibilityAction("Delete ${medication.name}") {
                  onDeleteClick()
                  true
                },
              )
            }
        },
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        MedicationIconBadge(
          iconType = medication.resolvedIconType,
          pillColor = medication.resolvedPillColor,
        )
        Text(
          text = medication.name,
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.weight(1f),
        )

        if (!medication.isActive) {
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.small,
          ) {
            Text(
              text = "Paused",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        } else if (medication.trackStock) {
          if (isLowStock) {
            LowStockBadge(medication = medication, region = region)
          } else {
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer,
              shape = MaterialTheme.shapes.small,
            ) {
              Text(
                text = medication.formatInventoryStockBadgeLabel(region),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }
        }
      }

      if (medication.isActive && prnSafetyStatus != null) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PrnStatusBadge(status = prnSafetyStatus)
          val prnDetail =
            if (!prnSafetyStatus.isSafeToTake) {
              val readyAt =
                prnSafetyStatus.effectiveReadyTimeMillis?.let {
                  systemFormatter.formatEpochTime(it)
                }
              val rem =
                if (prnSafetyStatus.isCooldownActive) {
                  PrnSafetyEvaluator.formatDurationHoursMinutes(prnSafetyStatus.remainingCooldownMillis)
                } else {
                  val resetRem =
                    ((prnSafetyStatus.dailyLimitResetMillis ?: nowMillis) - nowMillis).coerceAtLeast(60_000L)
                  PrnSafetyEvaluator.formatDurationHoursMinutes(resetRem)
                }
              if (readyAt != null) "Safe in $rem • Ready at $readyAt" else "Safe in $rem"
            } else if (medication.maxDailyDoses > 0) {
              "${prnSafetyStatus.dosesTakenLast24h} / ${medication.maxDailyDoses} in 24h"
            } else {
              "${prnSafetyStatus.dosesTakenLast24h} taken in 24h"
            }
          Text(
            text = prnDetail,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = medication.formatInventoryDoseSubtitle(region),
          style = MaterialTheme.typography.bodyLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${medication.frequencySummary()} • $timesText",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (medication.trackStock) {
          Text(
            text = medication.formatInventoryStockDetailLine(region),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          ExpressiveGappedLinearProgressBar(
            targetProgress = stockProgress,
            color = stockBarColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.padding(top = 4.dp),
          )
        }
      }

      if (medication.trackStock) {
        ProminentRestockButton(
          medication = medication,
          onClick = onRefillClick,
          modifier = Modifier.fillMaxWidth(),
        )
      }

      if (showRefillOnlineButton) {
        FilledTonalButton(
          onClick = onRefillOnlineClick,
          shape = CircleShape,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 50.dp)
              .semantics {
                contentDescription = "Refill Online for ${medication.name}"
              },
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Refill Online",
            style = MaterialTheme.typography.labelLargeEmphasized,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onEditClick,
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 52.dp)
              .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
              .semantics { contentDescription = "Edit ${medication.name} profile" },
        ) {
          Icon(imageVector = AppIcons.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Edit", style = MaterialTheme.typography.labelLarge)
        }

        OutlinedButton(
          onClick = onDeleteClick,
          modifier =
            Modifier
              .heightIn(min = 52.dp)
              .defaultMinSize(minWidth = 52.dp, minHeight = 52.dp)
              .semantics { contentDescription = "Delete ${medication.name} profile" },
        ) {
          Icon(
            imageVector = AppIcons.Delete,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}
