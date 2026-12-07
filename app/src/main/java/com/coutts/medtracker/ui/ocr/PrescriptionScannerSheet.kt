package com.coutts.medtracker.ui.ocr

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.data.schedule.ScheduleCalculator
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.domain.model.LocalAppRegion
import com.coutts.medtracker.domain.ocr.PrescriptionScanParseResult
import com.coutts.medtracker.domain.ocr.ScannedMedicationDraft
import com.coutts.medtracker.ui.components.ExpressiveMorphTonalButton
import com.coutts.medtracker.ui.components.MedTrackerContainedLoadingIndicator
import com.coutts.medtracker.ui.components.MedicationIconBadge
import com.coutts.medtracker.ui.theme.ExpressiveShapeTokens
import com.coutts.medtracker.ui.theme.GoogleSansFlexFamily
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter
import com.coutts.medtracker.ui.util.rememberPixelHaptics
import java.io.File
import kotlinx.coroutines.launch

@Stable
class PrescriptionScanController(
  val isProcessing: Boolean,
  val launchTakePhoto: () -> Unit,
  val launchChooseImage: () -> Unit,
)

@Composable
fun rememberPrescriptionScanController(
  onScanResult: (PrescriptionScanParseResult) -> Unit,
): PrescriptionScanController {
  val context = LocalContext.current
  val appContext = remember(context) { context.applicationContext }
  val scope = rememberCoroutineScope()
  val latestOnScanResult by rememberUpdatedState(onScanResult)

  var isProcessing by rememberSaveable { mutableStateOf(false) }
  var pendingTempFilePath by rememberSaveable { mutableStateOf<String?>(null) }
  var pendingTempUriString by rememberSaveable { mutableStateOf<String?>(null) }

  val takePictureLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.TakePicture(),
    ) { saved ->
      val tempFile = pendingTempFilePath?.let { File(it) }
      val contentUri = pendingTempUriString?.let { Uri.parse(it) }
      pendingTempFilePath = null
      pendingTempUriString = null

      if (!saved || contentUri == null) {
        OcrScannerEngine.deleteTempCaptureSafe(tempFile)
        OcrScannerEngine.sweepOcrCacheDirectory(appContext)
        return@rememberLauncherForActivityResult
      }

      isProcessing = true
      scope.launch {
        val result =
          OcrScannerEngine.processImageUriAndCleanup(
            context = appContext,
            imageUri = contentUri,
            tempCaptureFileToDelete = tempFile,
          )
        isProcessing = false
        result
          .onSuccess { parsed -> latestOnScanResult(parsed) }
          .onFailure {
            Toast.makeText(
              appContext,
              "Unable to read text from photo. Try clearer lighting.",
              Toast.LENGTH_SHORT,
            ).show()
          }
      }
    }

  val pickVisualMediaLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
    ) { selectedUri: Uri? ->
      if (selectedUri == null) return@rememberLauncherForActivityResult
      isProcessing = true
      scope.launch {
        val result =
          OcrScannerEngine.processImageUriAndCleanup(
            context = appContext,
            imageUri = selectedUri,
            tempCaptureFileToDelete = null,
          )
        isProcessing = false
        result
          .onSuccess { parsed -> latestOnScanResult(parsed) }
          .onFailure {
            Toast.makeText(
              appContext,
              "Unable to read text from selected image.",
              Toast.LENGTH_SHORT,
            ).show()
          }
      }
    }

  val launchTakePhotoAction = {
    runCatching {
      val target = OcrScannerEngine.createTempCameraCaptureTarget(context)
      pendingTempFilePath = target.file.absolutePath
      pendingTempUriString = target.contentUri.toString()
      takePictureLauncher.launch(target.contentUri)
    }.onFailure {
      pendingTempFilePath?.let { OcrScannerEngine.deleteTempCaptureSafe(File(it)) }
      pendingTempFilePath = null
      pendingTempUriString = null
      Toast.makeText(
        context,
        "Camera app unavailable on this device.",
        Toast.LENGTH_SHORT,
      ).show()
    }
    Unit
  }

  val launchChooseImageAction = {
    runCatching {
      pickVisualMediaLauncher.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
      )
    }.onFailure {
      Toast.makeText(
        context,
        "Photo picker unavailable on this device.",
        Toast.LENGTH_SHORT,
      ).show()
    }
    Unit
  }

  return remember(isProcessing) {
    PrescriptionScanController(
      isProcessing = isProcessing,
      launchTakePhoto = launchTakePhotoAction,
      launchChooseImage = launchChooseImageAction,
    )
  }
}

@Composable
fun ScanBoxOrPrescriptionBanner(
  isProcessing: Boolean,
  onTakePhotoClick: () -> Unit,
  onChooseImageClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = ExpressiveShapeTokens.OuterGroupedCardShape,
    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (isProcessing) {
          MedTrackerContainedLoadingIndicator(
            accessibilityLabel = "Scanning prescription offline",
          )
        } else {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(48.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.DocumentScanner,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = AppFlavorConfig.scanPrimaryButtonLabel,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.semantics { heading() },
          )
          Text(
            text =
              if (isProcessing) {
                "Reading label text 100% on-device…"
              } else if (AppFlavorConfig.isSupplementFlavor) {
                "Auto-fill supplement name, serving size, tub count & routine — 100% offline"
              } else {
                "Auto-fill name, dosage, pack count & times — 100% offline"
              },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onTakePhotoClick,
          enabled = !isProcessing,
          shape = CircleShape,
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .semantics {
                contentDescription = "Scan Box or Prescription: Take Photo"
              },
        ) {
          Icon(
            imageVector = Icons.Rounded.PhotoCamera,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Take Photo", style = MaterialTheme.typography.labelLarge)
        }

        OutlinedButton(
          onClick = onChooseImageClick,
          enabled = !isProcessing,
          shape = CircleShape,
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .semantics {
                contentDescription = "Scan Box or Prescription: Choose Image"
              },
        ) {
          Icon(
            imageVector = Icons.Rounded.PhotoLibrary,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Choose Image", style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}

@Composable
fun PrefilledFromScanBanner(
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.primaryContainer,
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = "Pre-filled from scan — please verify details before saving",
        style = MaterialTheme.typography.bodyMedium,
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerSourcePickerSheet(
  onTakePhoto: () -> Unit,
  onChooseImage: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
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
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = AppFlavorConfig.scanSheetTitle,
        style = MaterialTheme.typography.headlineSmall,
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
      )
      Text(
        text =
          "Processed 100% offline on this device. Camera photos are deleted immediately after reading text.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Button(
        onClick = {
          onDismiss()
          onTakePhoto()
        },
        shape = CircleShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .semantics {
              contentDescription =
                if (AppFlavorConfig.isSupplementFlavor) {
                  "Take Photo of supplement tub or bottle label"
                } else {
                  "Take Photo of prescription or medication box"
                }
            },
      ) {
        Icon(imageVector = Icons.Rounded.PhotoCamera, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Take Photo", style = MaterialTheme.typography.labelLarge)
      }

      FilledTonalButton(
        onClick = {
          onDismiss()
          onChooseImage()
        },
        shape = CircleShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .semantics { contentDescription = "Choose Image from photo library" },
      ) {
        Icon(imageVector = Icons.Rounded.PhotoLibrary, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Choose Image", style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrescriptionScanReviewSheet(
  scanResult: PrescriptionScanParseResult,
  onConfirmAddSelected: (List<MedicationEntity>) -> Unit,
  onTapFallbackRawLine: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    sheetMaxWidth = 640.dp,
  ) {
    PrescriptionScanReviewSheetContent(
      scanResult = scanResult,
      onConfirmAddSelected = onConfirmAddSelected,
      onTapFallbackRawLine = onTapFallbackRawLine,
      onDismiss = onDismiss,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrescriptionScanReviewSheetContent(
  scanResult: PrescriptionScanParseResult,
  onConfirmAddSelected: (List<MedicationEntity>) -> Unit,
  onTapFallbackRawLine: (String) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = rememberPixelHaptics()
  var editableDrafts by remember(scanResult) { mutableStateOf(scanResult.medications) }
  val checkedStateMap = remember(scanResult) {
    mutableStateMapOf<String, Boolean>().apply {
      scanResult.medications.forEach { put(it.id, true) }
    }
  }
  var expandedDraftId by rememberSaveable { mutableStateOf<String?>(null) }
  var editingTimePickerTarget by remember { mutableStateOf<Pair<String, Int>?>(null) }

  val selectedDrafts =
    editableDrafts.filter { draft ->
      checkedStateMap[draft.id] == true &&
        draft.name.isNotBlank() &&
        draft.dosage.isNotBlank()
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.size(44.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.DocumentScanner,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text =
            if (editableDrafts.isNotEmpty()) {
              if (AppFlavorConfig.isSupplementFlavor) {
                "Review Scanned Supplements"
              } else {
                "Review Scanned Medications"
              }
            } else {
              "Select Text from Scan"
            },
          style = MaterialTheme.typography.headlineSmall,
          fontFamily = GoogleSansFlexFamily,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.semantics { heading() },
        )
        Text(
          text =
            if (editableDrafts.isNotEmpty()) {
              if (AppFlavorConfig.isSupplementFlavor) {
                "Verify supplement names, serving sizes, and routine times before saving."
              } else {
                "Verify names, dosages, and reminder times before saving to your device."
              }
            } else {
              if (AppFlavorConfig.isSupplementFlavor) {
                "No serving unit was automatically matched. Tap any line below to pre-fill New Supplement."
              } else {
                "No strength unit was automatically matched. Tap any line below to pre-fill New Medication."
              }
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (editableDrafts.isEmpty()) {
      if (scanResult.rawCandidateLines.isEmpty()) {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "No readable text was detected in that image. Please try closer framing in bright light.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp),
          )
        }
      } else {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          scanResult.rawCandidateLines.forEach { line ->
            SuggestionChip(
              onClick = {
                haptics.confirmDoseTaken()
                onTapFallbackRawLine(line)
              },
              label = {
                Text(
                  text = line,
                  style = MaterialTheme.typography.bodyMedium,
                  fontFamily = GoogleSansFlexFamily,
                )
              },
              icon = {
                Icon(
                  imageVector = Icons.Rounded.AutoAwesome,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
              modifier =
                Modifier
                  .heightIn(min = 44.dp)
                  .semantics {
                    contentDescription = "Use scanned line: $line"
                  },
            )
          }
        }
      }

      OutlinedButton(
        onClick = onDismiss,
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
      ) {
        Text("Close", style = MaterialTheme.typography.labelLarge)
      }
    } else {
      editableDrafts.forEach { draft ->
        val isChecked = checkedStateMap[draft.id] == true
        val isExpanded = expandedDraftId == draft.id

        ScannedDraftReviewCard(
          draft = draft,
          isChecked = isChecked,
          isExpanded = isExpanded,
          onCheckedChange = { checked -> checkedStateMap[draft.id] = checked },
          onToggleExpand = {
            expandedDraftId = if (isExpanded) null else draft.id
          },
          onDraftUpdated = { updated ->
            editableDrafts = editableDrafts.map { if (it.id == updated.id) updated else it }
          },
          onEditTimeSlotClick = { slotIndex ->
            editingTimePickerTarget = draft.id to slotIndex
          },
        )
      }

      Button(
        onClick = {
          haptics.confirmDoseTaken()
          onConfirmAddSelected(selectedDrafts.map { it.toMedicationEntity() })
        },
        enabled = selectedDrafts.isNotEmpty(),
        shape = CircleShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .semantics {
              contentDescription = "Add Selected (${selectedDrafts.size})"
            },
      ) {
        Text(
          text = "Add Selected (${selectedDrafts.size})",
          style = MaterialTheme.typography.labelLarge,
          fontFamily = GoogleSansFlexFamily,
          fontWeight = FontWeight.Bold,
        )
      }

      TextButton(
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
      ) {
        Text("Cancel", style = MaterialTheme.typography.labelLarge)
      }
    }
  }

  editingTimePickerTarget?.let { (draftId, slotIndex) ->
    val targetDraft = editableDrafts.firstOrNull { it.id == draftId }
    if (targetDraft != null && slotIndex in targetDraft.scheduleTimes.indices) {
      val existing =
        ScheduleCalculator.parseTimeOrNull(targetDraft.scheduleTimes[slotIndex])
      com.coutts.medtracker.ui.components.MedTrackerVibrantTimePickerDialog(
        title = "Edit ${targetDraft.name} Slot ${slotIndex + 1}",
        confirmLabel = "Save Time",
        initialHour = existing?.hour ?: 8,
        initialMinute = existing?.minute ?: 0,
        onConfirm = { hour, minute ->
          val formatted = ScheduleCalculator.formatLocalTime24h(hour, minute)
          val updatedTimes =
            targetDraft.scheduleTimes.toMutableList().apply {
              set(slotIndex, formatted)
            }
          editableDrafts =
            editableDrafts.map {
              if (it.id == draftId) it.copy(scheduleTimes = updatedTimes) else it
            }
          editingTimePickerTarget = null
        },
        onDismiss = { editingTimePickerTarget = null },
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScannedDraftReviewCard(
  draft: ScannedMedicationDraft,
  isChecked: Boolean,
  isExpanded: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  onToggleExpand: () -> Unit,
  onDraftUpdated: (ScannedMedicationDraft) -> Unit,
  onEditTimeSlotClick: (Int) -> Unit,
) {
  val systemFormatter = LocalSystemDateTimeFormatter.current
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border =
      BorderStroke(
        width = if (isChecked) 1.5.dp else 1.dp,
        color =
          if (isChecked) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
          } else {
            MaterialTheme.colorScheme.outlineVariant
          },
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Checkbox) { onCheckedChange(!isChecked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Checkbox(
          checked = isChecked,
          onCheckedChange = null,
        )
        MedicationIconBadge(iconType = draft.iconType)
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${draft.name} (${draft.dosage})",
            style = MaterialTheme.typography.titleMedium,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
          )
          val region = LocalAppRegion.current
          val isInhaler =
            !AppFlavorConfig.isSupplementFlavor && draft.iconType == MedicationIconType.INHALER
          val scheduleSummary =
            if (draft.isPrn) {
              if (AppFlavorConfig.isSupplementFlavor) {
                buildString {
                  append("Anytime / Post-Workout")
                  if (draft.minIntervalHours > 0f) {
                    append(" • ${draft.minIntervalHours.toInt()}h spacing")
                  }
                }
              } else {
                buildString {
                  append("As-needed (PRN)")
                  if (draft.minIntervalHours > 0f) append(" • Every ${draft.minIntervalHours.toInt()}h")
                  if (draft.maxDailyDoses > 0) append(" • Max ${draft.maxDailyDoses}/24h")
                }
              }
            } else {
              draft.scheduleTimes.joinToString(", ") { systemFormatter.formatTime(it) }
            }
          val detailLine =
            buildString {
              append(scheduleSummary)
              if (isInhaler) {
                val puffs = draft.effectiveUnitsPerDose
                append(" • $puffs ${region.inhalerDoseUnit(puffs)}")
                append(" • ${draft.stockCount} ${region.inhalerShortStockUnit(draft.stockCount)}")
              } else if (AppFlavorConfig.isSupplementFlavor) {
                append(" • ${draft.stockCount} servings")
              } else {
                append(" • ${draft.stockCount} pack")
              }
              if (draft.instructionNote.isNotBlank()) {
                append(" • ${draft.instructionNote}")
              }
            }
          Text(
            text = detailLine,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        ExpressiveMorphTonalButton(
          onClick = onToggleExpand,
          isToggled = isExpanded,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier =
            Modifier
              .heightIn(min = 40.dp)
              .semantics {
                contentDescription = "Edit scanned details for ${draft.name}"
              },
        ) {
          Icon(
            imageVector = Icons.Rounded.Edit,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(if (isExpanded) "Done" else "Edit", style = MaterialTheme.typography.labelMedium)
        }
      }

      AnimatedVisibility(
        visible = isExpanded,
        enter =
          expandVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()) +
            fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit =
          shrinkVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()) +
            fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedTextField(
              value = draft.name,
              onValueChange = { onDraftUpdated(draft.copy(name = it)) },
              label = { Text("Name") },
              singleLine = true,
              modifier = Modifier.weight(1.2f),
            )
            OutlinedTextField(
              value = draft.dosage,
              onValueChange = { onDraftUpdated(draft.copy(dosage = it)) },
              label = { Text(if (AppFlavorConfig.isSupplementFlavor) "Serving" else "Dosage") },
              singleLine = true,
              modifier = Modifier.weight(0.8f),
            )
          }

          OutlinedTextField(
            value = draft.stockCount.toString(),
            onValueChange = { raw ->
              val digits = raw.filter(Char::isDigit).take(4).toIntOrNull() ?: 0
              onDraftUpdated(draft.copy(stockCount = digits))
            },
            label = {
              Text(
                when {
                  AppFlavorConfig.isSupplementFlavor -> "Servings in Tub / Bottle"
                  draft.iconType == MedicationIconType.INHALER -> "Canister Actuations / Puffs"
                  else -> "Pack Quantity"
                },
              )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          if (!draft.isPrn && draft.scheduleTimes.isNotEmpty()) {
            Text(
              text = "Tap a slot to adjust reminder time:",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              draft.scheduleTimes.forEachIndexed { idx, timeStr ->
                val displaySlotTime = systemFormatter.formatTime(timeStr)
                AssistChip(
                  onClick = { onEditTimeSlotClick(idx) },
                  label = { Text(displaySlotTime) },
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Rounded.Schedule,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  modifier = Modifier.heightIn(min = 44.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
