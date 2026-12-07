@file:OptIn(ExperimentalLayoutApi::class)

package com.coutts.medtracker.ui.addedit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.data.model.ALL_DAYS_MASK
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.data.model.PillColorPreset
import com.coutts.medtracker.data.schedule.ScheduleCalculator
import com.coutts.medtracker.domain.ScheduleTimeGenerator
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.domain.model.AppRegion
import com.coutts.medtracker.domain.model.LocalAppRegion
import com.coutts.medtracker.domain.ocr.PrescriptionOcrParser
import com.coutts.medtracker.domain.ocr.PrescriptionScanParseResult
import com.coutts.medtracker.domain.ocr.ScannedMedicationDraft
import kotlinx.serialization.json.Json
import com.coutts.medtracker.ui.components.ExpressiveMorphButton
import com.coutts.medtracker.ui.components.MedTrackerInlineLoadingIndicator
import com.coutts.medtracker.ui.components.MedTrackerVibrantTimePickerDialog
import com.coutts.medtracker.ui.components.MedicationTypeIcons
import com.coutts.medtracker.ui.components.expressiveConnectedToggleShapes
import com.coutts.medtracker.ui.components.resolvePillBadgeColors
import com.coutts.medtracker.ui.ocr.PrescriptionScanReviewSheet
import com.coutts.medtracker.ui.ocr.ScannerSourcePickerSheet
import com.coutts.medtracker.ui.ocr.rememberPrescriptionScanController
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter
import com.coutts.medtracker.ui.util.rememberPixelHaptics
import java.util.Locale
import kotlin.math.roundToInt

private val CalmCardShape = RoundedCornerShape(28.dp)
private val SoftFieldShape = RoundedCornerShape(16.dp)
private val AvatarSquircleShape = RoundedCornerShape(14.dp)

private val FREQUENCY_CHIPS =
  listOf(
    1 to "Once",
    2 to "Twice",
    3 to "3×",
    4 to "4×",
  )

object AddEditSmartDefaults {
  private val INHALER_NAME_KEYWORD_REGEX =
    Regex(
      """\b(?:inhaler|inhalers|ventolin|salbutamol|albuterol|fostair|symbicort|reliever|preventer|evohaler|accuhaler|turbohaler|turbuhaler|seretide|clenil|spiriva|qvar|proair)\b""",
      RegexOption.IGNORE_CASE,
    )

  fun shouldAutoInferInhaler(typedName: String): Boolean {
    if (AppFlavorConfig.isSupplementFlavor) return false
    if (typedName.isBlank()) return false
    return INHALER_NAME_KEYWORD_REGEX.containsMatchIn(typedName)
  }

  fun autoInferSupplementForm(typedName: String): MedicationIconType? {
    if (typedName.isBlank()) return null
    val lower = typedName.lowercase(Locale.ROOT)
    return when {
      Regex("""\b(?:softgel|softgels|omega|fish\s*oil|krill|coq10)\b""").containsMatchIn(lower) ->
        MedicationIconType.SOFTGEL
      Regex("""\b(?:creatine|powder|scoop|electrolyte|electrolytes|whey|collagen|greens)\b""")
        .containsMatchIn(lower) -> MedicationIconType.POWDER_SCOOP
      Regex("""\b(?:gummy|gummies|chew)\b""").containsMatchIn(lower) ->
        MedicationIconType.GUMMY
      Regex("""\b(?:drop|drops|liquid|tincture|sublingual)\b""").containsMatchIn(lower) ->
        MedicationIconType.LIQUID_DROPS
      else -> null
    }
  }

  fun formatDoseUnitLabel(
    iconType: MedicationIconType,
    unitsPerDose: Int,
  ): String {
    val count = unitsPerDose.coerceAtLeast(1)
    val singularPlural =
      when (iconType) {
        MedicationIconType.INHALER ->
          if (AppFlavorConfig.isSupplementFlavor) {
            if (count == 1) "serving" else "servings"
          } else {
            if (count == 1) "puff" else "puffs"
          }
        MedicationIconType.CAPSULE -> if (count == 1) "capsule" else "capsules"
        MedicationIconType.ROUND_PILL ->
          if (AppFlavorConfig.isSupplementFlavor) {
            if (count == 1) "tablet" else "tablets"
          } else {
            if (count == 1) "pill" else "pills"
          }
        MedicationIconType.TABLET -> if (count == 1) "tablet" else "tablets"
        MedicationIconType.SOFTGEL -> if (count == 1) "softgel" else "softgels"
        MedicationIconType.POWDER_SCOOP -> if (count == 1) "scoop" else "scoops"
        MedicationIconType.GUMMY -> if (count == 1) "gummy" else "gummies"
        MedicationIconType.LIQUID_DROPS -> if (count == 1) "drop" else "drops"
      }
    return "$count $singularPlural"
  }

  fun formatFormAndColorSummary(
    iconType: MedicationIconType,
    pillColor: PillColorPreset,
  ): String {
    val shortColor =
      when (pillColor) {
        PillColorPreset.DEFAULT -> ""
        PillColorPreset.CLASSIC_WHITE -> "White"
        PillColorPreset.SKY_BLUE -> "Sky"
        PillColorPreset.CORAL_RED -> "Coral"
        PillColorPreset.AMBER_YELLOW -> "Amber"
        PillColorPreset.SAGE_GREEN -> "Sage"
        PillColorPreset.LILAC_PURPLE -> "Lilac"
      }
    return if (shortColor.isEmpty()) {
      iconType.shortLabel
    } else {
      "$shortColor ${iconType.shortLabel}"
    }
  }

  fun applyStrengthUnitHelper(
    currentStrength: String,
    unitSuffix: String,
  ): String {
    val trimmed = currentStrength.trim()
    val leadingAmount =
      Regex("""^\s*(\d+(?:[.,/]\d+)?)""")
        .find(trimmed)
        ?.groupValues
        ?.getOrNull(1)
    return if (!leadingAmount.isNullOrBlank()) {
      "$leadingAmount $unitSuffix"
    } else {
      unitSuffix
    }
  }
}

private val ScanStateJson =
  Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

private val PrescriptionScanParseResultSaver: Saver<PrescriptionScanParseResult?, String> =
  Saver(
    save = { value ->
      value?.let { ScanStateJson.encodeToString(PrescriptionScanParseResult.serializer(), it) } ?: ""
    },
    restore = { raw ->
      if (raw.isBlank()) {
        null
      } else {
        runCatching { ScanStateJson.decodeFromString(PrescriptionScanParseResult.serializer(), raw) }
          .getOrNull()
      }
    },
  )

@Composable
fun AddEditMedicationScreen(
  initialMedication: MedicationEntity?,
  onDismiss: () -> Unit,
  onSave: (MedicationEntity) -> Unit,
  prefilledName: String = "",
  prefilledDosage: String = "",
  region: AppRegion = LocalAppRegion.current,
  onSaveMultiple: ((List<MedicationEntity>) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val isEditing = initialMedication != null
  val editorKey = initialMedication?.id ?: -1L
  val haptics = rememberPixelHaptics()
  val systemFormatter = LocalSystemDateTimeFormatter.current

  var name by rememberSaveable(editorKey, prefilledName) {
    mutableStateOf(initialMedication?.name ?: prefilledName)
  }
  var dosage by rememberSaveable(editorKey, prefilledDosage) {
    mutableStateOf(initialMedication?.dosage ?: prefilledDosage)
  }
  var isPrefilledFromScan by rememberSaveable(editorKey, prefilledName) {
    mutableStateOf(!isEditing && prefilledName.isNotBlank())
  }
  var showScannerSourcePicker by rememberSaveable(editorKey) { mutableStateOf(false) }
  var multiScanResultForReview by rememberSaveable(
    editorKey,
    stateSaver = PrescriptionScanParseResultSaver,
  ) {
    mutableStateOf<PrescriptionScanParseResult?>(null)
  }

  val initialInferredInhaler =
    !isEditing && AddEditSmartDefaults.shouldAutoInferInhaler(prefilledName)
  var hasUserManuallyChangedForm by rememberSaveable(editorKey) {
    mutableStateOf(isEditing)
  }
  var selectedIconTypeName by rememberSaveable(editorKey) {
    val defaultForm =
      if (AppFlavorConfig.isSupplementFlavor) {
        AddEditSmartDefaults.autoInferSupplementForm(prefilledName) ?: MedicationIconType.CAPSULE
      } else if (initialInferredInhaler) {
        MedicationIconType.INHALER
      } else {
        MedicationIconType.TABLET
      }
    mutableStateOf(initialMedication?.resolvedIconType?.name ?: defaultForm.name)
  }
  val selectedIconType =
    MedicationIconType.fromRawOrDefault(selectedIconTypeName).let { parsed ->
      if (AppFlavorConfig.isSupplementFlavor && parsed == MedicationIconType.INHALER) {
        MedicationIconType.CAPSULE
      } else {
        parsed
      }
    }
  val isInhalerSelected =
    !AppFlavorConfig.isSupplementFlavor && selectedIconType == MedicationIconType.INHALER

  var selectedPillColorName by rememberSaveable(editorKey) {
    mutableStateOf((initialMedication?.resolvedPillColor ?: PillColorPreset.DEFAULT).name)
  }
  val selectedPillColor = PillColorPreset.fromRawOrDefault(selectedPillColorName)

  var unitsPerDose by rememberSaveable(editorKey) {
    mutableIntStateOf(
      initialMedication?.effectiveUnitsPerDose ?: if (initialInferredInhaler) 2 else 1,
    )
  }

  // Opt-in inventory tracking: false for new manual meds, preserved for existing meds, true if OCR extracts pack count
  var trackStock by rememberSaveable(editorKey) {
    mutableStateOf(initialMedication?.trackStock ?: false)
  }
  val initialDefaultPackStock =
    if (AppFlavorConfig.isSupplementFlavor) {
      region.supplementContainerPresets.getOrNull(1) ?: 60
    } else if (initialInferredInhaler) {
      region.inhalerCanisterPresets.lastOrNull() ?: 200
    } else {
      region.tabletRestockPresets.firstOrNull() ?: 28
    }
  var remainingPillsText by rememberSaveable(editorKey) {
    mutableStateOf((initialMedication?.remainingPillCount ?: initialDefaultPackStock).toString())
  }
  var lowStockText by rememberSaveable(editorKey) {
    val defaultThreshold = if (initialInferredInhaler) 20 else 5
    mutableStateOf((initialMedication?.lowStockThreshold ?: defaultThreshold).toString())
  }

  var isAsNeeded by rememberSaveable(editorKey) {
    mutableStateOf(initialMedication?.frequencyType == FrequencyType.AS_NEEDED)
  }

  val initialScheduleList =
    initialMedication?.scheduleTimes?.takeIf { it.isNotEmpty() }
      ?: ScheduleTimeGenerator.defaultTimesForCount(1)

  var timesDaily by rememberSaveable(editorKey) {
    mutableIntStateOf(ScheduleTimeGenerator.clampTimesDaily(initialScheduleList.size))
  }
  var scheduledTimes by rememberSaveable(editorKey) {
    mutableStateOf(
      ScheduleTimeGenerator.resizeScheduleTimes(
        currentTimes = initialScheduleList,
        targetCount = ScheduleTimeGenerator.clampTimesDaily(initialScheduleList.size),
      ),
    )
  }

  var prnMinIntervalHours by rememberSaveable(editorKey) {
    val initialHours =
      initialMedication?.minIntervalHours
        ?: if (AppFlavorConfig.isSupplementFlavor) 0f else 4f
    mutableIntStateOf(initialHours.roundToInt().coerceIn(0, 24))
  }
  var prnMaxDailyDoses by rememberSaveable(editorKey) {
    val initialMax =
      if (AppFlavorConfig.isSupplementFlavor) {
        0
      } else if (initialMedication != null) {
        initialMedication.maxDailyDoses
      } else {
        4
      }
    mutableIntStateOf(initialMax.coerceIn(0, 12))
  }

  var instructionNote by rememberSaveable(editorKey) {
    mutableStateOf(initialMedication?.effectiveInstructionNote.orEmpty())
  }
  var isActive by rememberSaveable(editorKey) {
    mutableStateOf(initialMedication?.isActive ?: true)
  }

  // Progressive disclosure expansion states (all collapsed by default on new manual entry!)
  var isFormAndColorExpanded by rememberSaveable(editorKey) { mutableStateOf(false) }
  var isInstructionsExpanded by rememberSaveable(editorKey) { mutableStateOf(false) }
  var isStrengthFocused by remember { mutableStateOf(false) }
  var editingTimeSlotIndex by rememberSaveable(editorKey) { mutableIntStateOf(-1) }

  val applyFormSelection: (MedicationIconType, Boolean) -> Unit = { chosen, isManual ->
    val wasInhaler = selectedIconType == MedicationIconType.INHALER
    val willBeInhaler = chosen == MedicationIconType.INHALER
    if (isManual) {
      hasUserManuallyChangedForm = true
    }
    selectedIconTypeName = chosen.name
    if (!isEditing && !wasInhaler && willBeInhaler) {
      if (unitsPerDose == 1) unitsPerDose = 2
      if (remainingPillsText in setOf("20", "28", "30")) {
        remainingPillsText = (region.inhalerCanisterPresets.lastOrNull() ?: 200).toString()
      }
      if (lowStockText in setOf("5", "7")) {
        lowStockText = "20"
      }
    } else if (!isEditing && wasInhaler && !willBeInhaler) {
      if (unitsPerDose == 2) unitsPerDose = 1
      if (remainingPillsText in setOf("60", "120", "200")) {
        remainingPillsText = (region.tabletRestockPresets.firstOrNull() ?: 28).toString()
      }
      if (lowStockText == "20") {
        lowStockText = "5"
      }
    }
  }

  val applyScannedDraftToForm: (ScannedMedicationDraft) -> Unit = { draft ->
    name = draft.name
    dosage = draft.dosage
    hasUserManuallyChangedForm = true
    selectedIconTypeName = draft.iconType.name
    unitsPerDose = draft.effectiveUnitsPerDose.coerceIn(1, 20)
    trackStock = draft.trackStock
    remainingPillsText = draft.stockCount.coerceAtLeast(0).toString()
    lowStockText = draft.lowStockThreshold.coerceAtLeast(0).toString()
    isAsNeeded = draft.isPrn
    if (draft.isPrn) {
      prnMinIntervalHours = draft.minIntervalHours.roundToInt().coerceIn(0, 24)
      prnMaxDailyDoses = draft.maxDailyDoses.coerceIn(0, 12)
    } else {
      val resolvedTimes =
        draft.scheduleTimes.ifEmpty { ScheduleTimeGenerator.defaultTimesForCount(1) }
      val clampedCount = ScheduleTimeGenerator.clampTimesDaily(resolvedTimes.size)
      timesDaily = clampedCount
      scheduledTimes =
        ScheduleTimeGenerator.resizeScheduleTimes(
          currentTimes = resolvedTimes,
          targetCount = clampedCount,
        )
    }
    instructionNote = draft.instructionNote
    if (draft.iconType != MedicationIconType.TABLET) {
      isFormAndColorExpanded = true
    }
    if (draft.instructionNote.isNotBlank()) {
      isInstructionsExpanded = true
    }
    isPrefilledFromScan = true
  }

  val scanController =
    rememberPrescriptionScanController { parseResult ->
      if (parseResult.medications.size == 1) {
        haptics.confirmDoseTaken()
        applyScannedDraftToForm(parseResult.medications.single())
      } else {
        multiScanResultForReview = parseResult
      }
    }

  val commitSave = {
    if (name.isNotBlank()) {
      val resolvedFrequency =
        if (isAsNeeded) {
          FrequencyType.AS_NEEDED
        } else {
          when (timesDaily) {
            1 -> FrequencyType.ONCE_DAILY
            2 -> FrequencyType.TWICE_DAILY
            else -> FrequencyType.THREE_TIMES_DAILY
          }
        }
      val effectiveTimesCsv =
        if (isAsNeeded) {
          ""
        } else {
          ScheduleTimeGenerator.resizeScheduleTimes(scheduledTimes, timesDaily)
            .distinct()
            .sorted()
            .joinToString(",")
        }
      val cleanedInstructionNote = instructionNote.trim()
      val clampedUnits =
        if (isInhalerSelected) {
          unitsPerDose.coerceIn(1, 6)
        } else {
          unitsPerDose.coerceIn(1, 20)
        }
      val defaultThreshold = if (isInhalerSelected) 20 else 5
      val parsedStock =
        if (trackStock) {
          (remainingPillsText.toIntOrNull() ?: 0).coerceAtLeast(0)
        } else {
          initialMedication?.remainingPillCount ?: 0
        }
      val parsedThreshold =
        if (trackStock) {
          (lowStockText.toIntOrNull() ?: defaultThreshold).coerceAtLeast(0)
        } else {
          initialMedication?.lowStockThreshold ?: defaultThreshold
        }

      haptics.confirmDoseTaken()
      onSave(
        MedicationEntity(
          id = initialMedication?.id ?: 0L,
          name = name.trim(),
          dosage = dosage.trim(),
          pillsPerDose = clampedUnits,
          unitsPerDose = clampedUnits,
          frequencyType = resolvedFrequency,
          scheduledTimesCsv = effectiveTimesCsv,
          daysOfWeekMask = initialMedication?.daysOfWeekMask ?: ALL_DAYS_MASK,
          remainingPillCount = parsedStock,
          lowStockThreshold = parsedThreshold,
          instructions = cleanedInstructionNote,
          isActive = isActive,
          createdAtEpochMillis = initialMedication?.createdAtEpochMillis ?: 0L,
          createdAtMillis =
            initialMedication?.createdAtMillis?.takeIf { it > 0L }
              ?: System.currentTimeMillis(),
          minIntervalHours = if (isAsNeeded) prnMinIntervalHours.toFloat() else 0f,
          maxDailyDoses =
            if (isAsNeeded && !AppFlavorConfig.isSupplementFlavor) prnMaxDailyDoses else 0,
          iconType = selectedIconType.name,
          pillColorName = selectedPillColor.name,
          instructionNote = cleanedInstructionNote,
          trackStock = trackStock,
        ),
      )
    }
  }

  BackHandler(
    enabled =
      editingTimeSlotIndex !in scheduledTimes.indices &&
        multiScanResultForReview == null &&
        !showScannerSourcePicker,
  ) {
    onDismiss()
  }

  val spatialSizeSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
  val fastEffectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

  val itemTitle = AppFlavorConfig.itemSingularTitle
  val saveButtonLabel = "Save $itemTitle"

  Surface(modifier = modifier.fillMaxSize()) {
    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Text(
              text = if (isEditing) "Edit $itemTitle" else "New $itemTitle",
              style = MaterialTheme.typography.titleLargeEmphasized,
              modifier = Modifier.semantics { heading() },
            )
          },
          navigationIcon = {
            TextButton(
              onClick = onDismiss,
              modifier =
                Modifier
                  .heightIn(min = 48.dp)
                  .semantics {
                    contentDescription =
                      "Cancel and close ${AppFlavorConfig.itemSingular} editor"
                  },
            ) {
              Text("Cancel")
            }
          },
          actions = {
            if (!isEditing && AppFlavorConfig.hasOcrScanner) {
              AssistChip(
                onClick = {
                  haptics.clockTick()
                  showScannerSourcePicker = true
                },
                enabled = !scanController.isProcessing,
                leadingIcon = {
                  if (scanController.isProcessing) {
                    MedTrackerInlineLoadingIndicator(size = 18.dp)
                  } else {
                    Icon(
                      imageVector = Icons.Rounded.DocumentScanner,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                },
                label = {
                  Text(
                    text = if (scanController.isProcessing) "Scanning…" else "Scan",
                    fontWeight = FontWeight.SemiBold,
                  )
                },
                shape = CircleShape,
                modifier =
                  Modifier
                    .padding(end = 12.dp)
                    .heightIn(min = 40.dp)
                    .semantics {
                      contentDescription =
                        if (AppFlavorConfig.isSupplementFlavor) {
                          "Scan supplement tub or bottle label"
                        } else {
                          "Scan prescription or box label"
                        }
                    },
              )
            }
          },
        )
      },
      bottomBar = {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            ExpressiveMorphButton(
              onClick = commitSave,
              enabled = name.isNotBlank(),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
              modifier =
                Modifier
                  .widthIn(max = 680.dp)
                  .fillMaxWidth()
                  .height(56.dp)
                  .semantics { contentDescription = saveButtonLabel },
            ) {
              Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = saveButtonLabel,
                style = MaterialTheme.typography.titleMediumEmphasized,
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        Column(
          modifier =
            Modifier
              .widthIn(max = 680.dp)
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (isPrefilledFromScan) {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.CheckCircle,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "Pre-filled from scan — review & tap Save",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
          }

          // =========================================================================
          // CARD 1 — Medication Identity & Dose (RoundedCornerShape(28.dp))
          // =========================================================================
          Surface(
            shape = CalmCardShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              // Row 1: Tappable 48.dp Live Preview Squircle Avatar + Borderless Filled Name Field
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                val badgeColors = resolvePillBadgeColors(selectedPillColor)
                val avatarSummary =
                  AddEditSmartDefaults.formatFormAndColorSummary(
                    selectedIconType,
                    selectedPillColor,
                  )
                Surface(
                  shape = AvatarSquircleShape,
                  color = badgeColors.containerColor,
                  contentColor = badgeColors.contentColor,
                  border =
                    if (isFormAndColorExpanded) {
                      BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                    } else {
                      badgeColors.borderStroke
                        ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    },
                  modifier =
                    Modifier
                      .size(48.dp)
                      .clip(AvatarSquircleShape)
                      .clickable(role = Role.Button) {
                        haptics.clockTick()
                        isFormAndColorExpanded = !isFormAndColorExpanded
                      }
                      .semantics {
                        contentDescription =
                          "Live preview: $avatarSummary. Tap to toggle Form & colour"
                      },
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = MedicationTypeIcons.imageVectorFor(selectedIconType),
                      contentDescription = null,
                      tint = badgeColors.contentColor,
                      modifier = Modifier.size(26.dp),
                    )
                  }
                }

                TextField(
                  value = name,
                  onValueChange = { updatedName ->
                    name = updatedName
                    if (!isEditing && !hasUserManuallyChangedForm) {
                      if (AppFlavorConfig.isSupplementFlavor) {
                        AddEditSmartDefaults.autoInferSupplementForm(updatedName)?.let { inferred ->
                          if (selectedIconType != inferred) {
                            haptics.clockTick()
                            applyFormSelection(inferred, false)
                          }
                        }
                      } else if (
                        selectedIconType != MedicationIconType.INHALER &&
                          AddEditSmartDefaults.shouldAutoInferInhaler(updatedName)
                      ) {
                        haptics.clockTick()
                        applyFormSelection(MedicationIconType.INHALER, false)
                      }
                    }
                  },
                  placeholder = {
                    Text(
                      if (AppFlavorConfig.isSupplementFlavor) {
                        "Supplement name (e.g. Vitamin D3)"
                      } else {
                        "Medication name"
                      },
                    )
                  },
                  singleLine = true,
                  keyboardOptions =
                    KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                  trailingIcon =
                    if (name.isEmpty() && !isEditing && AppFlavorConfig.hasOcrScanner) {
                      {
                        IconButton(
                          onClick = {
                            haptics.clockTick()
                            showScannerSourcePicker = true
                          },
                          modifier =
                            Modifier.semantics {
                              contentDescription =
                                if (AppFlavorConfig.isSupplementFlavor) {
                                  "Scan tub or bottle label into supplement name"
                                } else {
                                  "Scan label into medication name"
                                }
                            },
                        ) {
                          Icon(
                            imageVector = Icons.Rounded.DocumentScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                          )
                        }
                      }
                    } else {
                      null
                    },
                  shape = SoftFieldShape,
                  colors = calmFilledTextFieldColors(),
                  modifier =
                    Modifier
                      .weight(1f)
                      .semantics {
                        contentDescription =
                          if (AppFlavorConfig.isSupplementFlavor) {
                            "Supplement name"
                          } else {
                            "Medication name"
                          }
                      },
                )
              }

              // Quick-add wellness examples in SuppleTrack when adding a fresh supplement
              if (AppFlavorConfig.isSupplementFlavor && !isEditing && name.isBlank()) {
                Row(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  AppFlavorConfig.supplementQuickPresets.forEach { preset ->
                    AssistChip(
                      onClick = {
                        haptics.clockTick()
                        name = preset.name
                        dosage = preset.dosage
                        applyFormSelection(preset.iconType, true)
                        unitsPerDose = preset.unitsPerServing
                      },
                      label = { Text(preset.chipLabel) },
                      shape = CircleShape,
                      modifier =
                        Modifier.semantics {
                          contentDescription = "Quick add supplement: ${preset.chipLabel}"
                        },
                    )
                  }
                }
              }

              // Row 2: Strength (optional) + Compact Inline Dose Pill Stepper
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                TextField(
                  value = dosage,
                  onValueChange = { dosage = it },
                  placeholder = {
                    Text(
                      text = "Strength (optional)",
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                  singleLine = true,
                  shape = SoftFieldShape,
                  colors = calmFilledTextFieldColors(),
                  modifier =
                    Modifier
                      .weight(1f)
                      .onFocusChanged { focusState ->
                        isStrengthFocused = focusState.isFocused
                      }
                      .semantics { contentDescription = "Strength (optional)" },
                )

                val maxDoseUnits = if (isInhalerSelected) 6 else 20
                val doseLabel =
                  AddEditSmartDefaults.formatDoseUnitLabel(selectedIconType, unitsPerDose)
                val decreaseA11y =
                  when {
                    AppFlavorConfig.isSupplementFlavor -> "Decrease servings"
                    isInhalerSelected -> "Decrease puffs per dose"
                    else -> "Decrease pills per dose"
                  }
                val increaseA11y =
                  when {
                    AppFlavorConfig.isSupplementFlavor -> "Increase servings"
                    isInhalerSelected -> "Increase puffs per dose"
                    else -> "Increase pills per dose"
                  }
                val valueA11y =
                  when {
                    AppFlavorConfig.isSupplementFlavor -> "$doseLabel per serving"
                    isInhalerSelected -> "$unitsPerDose puffs per dose"
                    else -> "$unitsPerDose pills per dose"
                  }

                Surface(
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                  ) {
                    IconButton(
                      onClick = {
                        if (unitsPerDose > 1) {
                          haptics.clockTick()
                          unitsPerDose--
                        }
                      },
                      enabled = unitsPerDose > 1,
                      modifier =
                        Modifier
                          .size(40.dp)
                          .semantics { contentDescription = decreaseA11y },
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                    Text(
                      text = doseLabel,
                      style = MaterialTheme.typography.labelLargeEmphasized,
                      maxLines = 1,
                      modifier =
                        Modifier
                          .padding(horizontal = 4.dp)
                          .semantics { contentDescription = valueA11y },
                    )
                    IconButton(
                      onClick = {
                        if (unitsPerDose < maxDoseUnits) {
                          haptics.clockTick()
                          unitsPerDose++
                        }
                      },
                      enabled = unitsPerDose < maxDoseUnits,
                      modifier =
                        Modifier
                          .size(40.dp)
                          .semantics { contentDescription = increaseA11y },
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                }
              }

              // Strength Unit Helper Chips — ONLY visible while Strength field is focused!
              AnimatedVisibility(
                visible = isStrengthFocused,
                enter =
                  expandVertically(animationSpec = spatialSizeSpec) +
                    fadeIn(animationSpec = fastEffectsSpec),
                exit =
                  shrinkVertically(animationSpec = spatialSizeSpec) +
                    fadeOut(animationSpec = fastEffectsSpec),
              ) {
                Row(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  if (isInhalerSelected) {
                    val chip100 = "100 ${region.microgramSymbol}"
                    val chip200 = "200 ${region.microgramSymbol}"
                    val suffixInh = "${region.microgramSymbol}/inhalation"
                    AssistChip(
                      onClick = {
                        haptics.clockTick()
                        dosage = chip100
                      },
                      label = { Text(chip100) },
                      shape = CircleShape,
                      modifier =
                        Modifier.semantics {
                          contentDescription = "Inhaler strength preset: $chip100"
                        },
                    )
                    AssistChip(
                      onClick = {
                        haptics.clockTick()
                        dosage = chip200
                      },
                      label = { Text(chip200) },
                      shape = CircleShape,
                      modifier =
                        Modifier.semantics {
                          contentDescription = "Inhaler strength preset: $chip200"
                        },
                    )
                    AssistChip(
                      onClick = {
                        haptics.clockTick()
                        dosage =
                          AddEditSmartDefaults.applyStrengthUnitHelper(
                            dosage,
                            region.microgramSymbol,
                          )
                      },
                      label = { Text(region.microgramSymbol) },
                      shape = CircleShape,
                      modifier =
                        Modifier.semantics {
                          contentDescription = "Strength unit: ${region.microgramSymbol}"
                        },
                    )
                    AssistChip(
                      onClick = {
                        haptics.clockTick()
                        dosage =
                          AddEditSmartDefaults.applyStrengthUnitHelper(
                            dosage,
                            region.inhalerCompactStrengthSuffix,
                          )
                      },
                      label = { Text(suffixInh) },
                      shape = CircleShape,
                      modifier =
                        Modifier.semantics {
                          contentDescription = "Inhaler strength unit: $suffixInh"
                        },
                    )
                  } else {
                    val unitHelpers =
                      listOf("mg", region.microgramSymbol, "ml", "g", "IU", "%")
                    unitHelpers.forEach { unit ->
                      AssistChip(
                        onClick = {
                          haptics.clockTick()
                          dosage = AddEditSmartDefaults.applyStrengthUnitHelper(dosage, unit)
                        },
                        label = { Text(unit) },
                        shape = CircleShape,
                        modifier =
                          Modifier.semantics {
                            contentDescription = "Strength unit: $unit"
                          },
                      )
                    }
                  }
                }
              }
            }
          }

          // =========================================================================
          // CARD 2 — Schedule ("When", RoundedCornerShape(28.dp))
          // =========================================================================
          Surface(
            shape = CalmCardShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = "When",
                style = MaterialTheme.typography.titleMediumEmphasized,
                modifier = Modifier.semantics { heading() },
              )

              val scheduleOptions =
                if (AppFlavorConfig.isSupplementFlavor) {
                  listOf(false to "Daily Routine", true to "Anytime / Post-Workout")
                } else {
                  listOf(false to "Scheduled", true to "As needed")
                }
              Row(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement =
                  Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
              ) {
                scheduleOptions.forEachIndexed { idx, (asNeededOption, label) ->
                  val selected = isAsNeeded == asNeededOption
                  ToggleButton(
                    checked = selected,
                    onCheckedChange = {
                      if (isAsNeeded != asNeededOption) {
                        haptics.clockTick()
                        isAsNeeded = asNeededOption
                        if (!asNeededOption && scheduledTimes.isEmpty()) {
                          timesDaily = 1
                          scheduledTimes = ScheduleTimeGenerator.defaultTimesForCount(1)
                        }
                      }
                    },
                    shapes =
                      expressiveConnectedToggleShapes(
                        index = idx,
                        count = scheduleOptions.size,
                      ),
                    modifier =
                      Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                        .semantics {
                          role = Role.RadioButton
                          contentDescription = "Schedule mode: $label"
                        },
                  ) {
                    Text(
                      text = label,
                      style =
                        if (selected) {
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

              val scheduleFadeSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
              AnimatedContent(
                targetState = isAsNeeded,
                transitionSpec = {
                  fadeIn(animationSpec = scheduleFadeSpec)
                    .togetherWith(fadeOut(animationSpec = scheduleFadeSpec))
                },
                label = "ScheduleModeContent",
              ) { asNeededMode ->
                if (!asNeededMode) {
                  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                      modifier = Modifier.fillMaxWidth().selectableGroup(),
                      horizontalArrangement =
                        Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                      FREQUENCY_CHIPS.forEachIndexed { idx, (countPreset, label) ->
                        val isSelected = timesDaily == countPreset
                        ToggleButton(
                          checked = isSelected,
                          onCheckedChange = {
                            if (timesDaily != countPreset) {
                              haptics.clockTick()
                            }
                            timesDaily = countPreset
                            scheduledTimes =
                              ScheduleTimeGenerator.resizeScheduleTimes(
                                currentTimes = scheduledTimes,
                                targetCount = countPreset,
                              )
                          },
                          shapes =
                            expressiveConnectedToggleShapes(
                              index = idx,
                              count = FREQUENCY_CHIPS.size,
                            ),
                          modifier =
                            Modifier
                              .weight(1f)
                              .heightIn(min = 42.dp)
                              .semantics {
                                role = Role.RadioButton
                                contentDescription =
                                  if (countPreset == 1) {
                                    "1 time daily preset"
                                  } else {
                                    "$countPreset times daily preset"
                                  }
                              },
                        ) {
                          Text(
                            text = label,
                            style =
                              if (isSelected) {
                                MaterialTheme.typography.labelLargeEmphasized
                              } else {
                                MaterialTheme.typography.labelLarge
                              },
                            maxLines = 1,
                          )
                        }
                      }
                    }

                    FlowRow(
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      scheduledTimes.forEachIndexed { slotIndex, time24h ->
                        val displaySlotTime = systemFormatter.formatTime(time24h)
                        Surface(
                          shape = CircleShape,
                          color = MaterialTheme.colorScheme.secondaryContainer,
                          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                          modifier =
                            Modifier
                              .heightIn(min = 42.dp)
                              .clip(CircleShape)
                              .clickable(role = Role.Button) {
                                haptics.clockTick()
                                editingTimeSlotIndex = slotIndex
                              }
                              .semantics {
                                contentDescription =
                                  "Reminder ${slotIndex + 1} time $displaySlotTime, tap to edit"
                              },
                        ) {
                          Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                          ) {
                            Icon(
                              imageVector = Icons.Rounded.Schedule,
                              contentDescription = null,
                              modifier = Modifier.size(16.dp),
                            )
                            Text(
                              text = displaySlotTime,
                              style = MaterialTheme.typography.labelLargeEmphasized,
                            )
                          }
                        }
                      }
                    }
                  }
                } else {
                  // Calm single-line PRN / Anytime steppers with zero paragraph bloat
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactPrnStepperRow(
                      label =
                        if (AppFlavorConfig.isSupplementFlavor) {
                          if (prnMinIntervalHours == 0) {
                            "Optional spacing: None"
                          } else {
                            "Optional spacing: ${prnMinIntervalHours}h"
                          }
                        } else {
                          if (prnMinIntervalHours == 0) {
                            "Minimum gap: None"
                          } else {
                            "Minimum gap: ${prnMinIntervalHours}h"
                          }
                        },
                      canDecrement = prnMinIntervalHours > 0,
                      canIncrement = prnMinIntervalHours < 24,
                      decreaseContentDescription =
                        if (AppFlavorConfig.isSupplementFlavor) {
                          "Decrease optional spacing hours"
                        } else {
                          "Decrease PRN minimum gap hours"
                        },
                      increaseContentDescription =
                        if (AppFlavorConfig.isSupplementFlavor) {
                          "Increase optional spacing hours"
                        } else {
                          "Increase PRN minimum gap hours"
                        },
                      onDecrement = {
                        haptics.clockTick()
                        prnMinIntervalHours = (prnMinIntervalHours - 1).coerceAtLeast(0)
                      },
                      onIncrement = {
                        haptics.clockTick()
                        prnMinIntervalHours = (prnMinIntervalHours + 1).coerceAtMost(24)
                      },
                    )

                    if (!AppFlavorConfig.isSupplementFlavor) {
                      CompactPrnStepperRow(
                        label =
                          when (prnMaxDailyDoses) {
                            0 -> "Max per 24h: No cap"
                            1 -> "Max per 24h: 1 dose"
                            else -> "Max per 24h: $prnMaxDailyDoses doses"
                          },
                        canDecrement = prnMaxDailyDoses > 0,
                        canIncrement = prnMaxDailyDoses < 12,
                        decreaseContentDescription = "Decrease max PRN doses per 24 hours",
                        increaseContentDescription = "Increase max PRN doses per 24 hours",
                        onDecrement = {
                          haptics.clockTick()
                          prnMaxDailyDoses = (prnMaxDailyDoses - 1).coerceAtLeast(0)
                        },
                        onIncrement = {
                          haptics.clockTick()
                          prnMaxDailyDoses = (prnMaxDailyDoses + 1).coerceAtMost(12)
                        },
                      )
                    }
                  }
                }
              }
            }
          }

          // =========================================================================
          // COLLAPSED OPTIONAL ROWS — "Details" (M3 1.5.0 SegmentedListItem Group)
          // =========================================================================
          val detailRowCount = if (isEditing) 4 else 3
          val detailItemColors =
            ListItemDefaults.segmentedColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            )

          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
          ) {
            // Row 0 — Form & colour
            val formAndColorSummary =
              AddEditSmartDefaults.formatFormAndColorSummary(
                selectedIconType,
                selectedPillColor,
              )
            val formChevronDegrees by animateFloatAsState(
              targetValue = if (isFormAndColorExpanded) 180f else 0f,
              animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
              label = "FormChevronRotation",
            )

            SegmentedListItem(
              onClick = {
                haptics.clockTick()
                isFormAndColorExpanded = !isFormAndColorExpanded
              },
              shapes = ListItemDefaults.segmentedShapes(index = 0, count = detailRowCount),
              colors = detailItemColors,
              trailingContent = {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = formAndColorSummary,
                    style = MaterialTheme.typography.bodyMediumEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp).rotate(formChevronDegrees),
                  )
                }
              },
              modifier =
                Modifier
                  .fillMaxWidth()
                  .semantics {
                    contentDescription = "Form & colour: $formAndColorSummary"
                  },
            ) {
              Text(
                text = "Form & colour",
                style = MaterialTheme.typography.bodyLargeEmphasized,
              )
            }

            AnimatedVisibility(
              visible = isFormAndColorExpanded,
              enter =
                expandVertically(animationSpec = spatialSizeSpec) +
                  fadeIn(animationSpec = fastEffectsSpec),
              exit =
                shrinkVertically(animationSpec = spatialSizeSpec) +
                  fadeOut(animationSpec = fastEffectsSpec),
            ) {
              Surface(
                shape = SoftFieldShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 18.dp, vertical = 14.dp),
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  FlowRow(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    MedicationIconType.availableForms().forEach { option ->
                      val isSelected = selectedIconType == option
                      FilterChip(
                        selected = isSelected,
                        onClick = {
                          haptics.clockTick()
                          applyFormSelection(option, true)
                        },
                        leadingIcon = {
                          Icon(
                            imageVector = MedicationTypeIcons.imageVectorFor(option),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                          )
                        },
                        label = { Text(option.shortLabel) },
                        shape = CircleShape,
                        modifier =
                          Modifier
                            .heightIn(min = 42.dp)
                            .semantics {
                              contentDescription =
                                if (AppFlavorConfig.isSupplementFlavor) {
                                  "Supplement Form: ${option.label}"
                                } else {
                                  "Medication Shape: ${option.label}"
                                }
                              stateDescription = if (isSelected) "Selected" else "Not selected"
                            },
                      )
                    }
                  }

                  FlowRow(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    PillColorPreset.entries.forEach { preset ->
                      val isSelected = selectedPillColor == preset
                      val resolved = resolvePillBadgeColors(preset)
                      val checkTint =
                        if (resolved.swatchFill.luminance() > 0.55f) {
                          Color(0xFF1B1F24)
                        } else {
                          Color.White
                        }
                      val borderStroke =
                        if (isSelected) {
                          BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
                        } else {
                          BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
                        }
                      Surface(
                        shape = CircleShape,
                        color = resolved.swatchFill,
                        border = borderStroke,
                        modifier =
                          Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clip(CircleShape)
                            .selectable(
                              selected = isSelected,
                              onClick = {
                                haptics.clockTick()
                                selectedPillColorName = preset.name
                              },
                              role = Role.RadioButton,
                            )
                            .semantics {
                              contentDescription = "Pill Colour: ${preset.label}"
                              stateDescription = if (isSelected) "Selected" else "Not selected"
                            },
                      ) {
                        Box(contentAlignment = Alignment.Center) {
                          if (isSelected) {
                            Icon(
                              imageVector = Icons.Rounded.Check,
                              contentDescription = null,
                              tint = checkTint,
                              modifier = Modifier.size(18.dp),
                            )
                          }
                        }
                      }
                    }
                  }
                }
              }
            }

            // Row 1 — Track supply (Opt-in Switch)
            SegmentedListItem(
              checked = trackStock,
              onCheckedChange = { enabled ->
                haptics.clockTick()
                trackStock = enabled
                if (enabled && (remainingPillsText.toIntOrNull() ?: 0) <= 0) {
                  val presetDefault =
                    if (isInhalerSelected) {
                      region.inhalerCanisterPresets.lastOrNull() ?: 200
                    } else {
                      region.tabletRestockPresets.firstOrNull() ?: 28
                    }
                  remainingPillsText = presetDefault.toString()
                }
              },
              shapes = ListItemDefaults.segmentedShapes(index = 1, count = detailRowCount),
              colors = detailItemColors,
              trailingContent = {
                Switch(
                  checked = trackStock,
                  onCheckedChange = null,
                )
              },
              modifier =
                Modifier
                  .fillMaxWidth()
                  .semantics {
                    contentDescription = "Track supply"
                  },
            ) {
              Text(
                text = "Track supply",
                style = MaterialTheme.typography.bodyLargeEmphasized,
              )
            }

            AnimatedVisibility(
              visible = trackStock,
              enter =
                expandVertically(animationSpec = spatialSizeSpec) +
                  fadeIn(animationSpec = fastEffectsSpec),
              exit =
                shrinkVertically(animationSpec = spatialSizeSpec) +
                  fadeOut(animationSpec = fastEffectsSpec),
            ) {
              val supplyPresets =
                when {
                  AppFlavorConfig.isSupplementFlavor -> region.supplementContainerPresets
                  isInhalerSelected -> region.inhalerCanisterPresets
                  else -> region.tabletRestockPresets
                }
              Surface(
                shape = SoftFieldShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 18.dp, vertical = 14.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    supplyPresets.forEach { presetCount ->
                      val chipLabel =
                        if (isInhalerSelected) "+$presetCount puffs" else "+$presetCount"
                      FilterChip(
                        selected = remainingPillsText == presetCount.toString(),
                        onClick = {
                          haptics.clockTick()
                          remainingPillsText = presetCount.toString()
                        },
                        label = { Text(chipLabel) },
                        shape = CircleShape,
                        modifier =
                          Modifier
                            .heightIn(min = 38.dp)
                            .semantics {
                              contentDescription = "Supply preset: $presetCount"
                            },
                      )
                    }
                  }

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    OutlinedTextField(
                      value = remainingPillsText,
                      onValueChange = { remainingPillsText = it.filter(Char::isDigit).take(4) },
                      label = {
                        Text(
                          when {
                            AppFlavorConfig.isSupplementFlavor -> "Servings in tub"
                            isInhalerSelected -> "Canister puffs"
                            else -> "Current stock"
                          },
                        )
                      },
                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                      singleLine = true,
                      modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                      value = lowStockText,
                      onValueChange = { lowStockText = it.filter(Char::isDigit).take(3) },
                      label = { Text("Low-stock alert") },
                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                      singleLine = true,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }
            }

            // Row 2 — Instructions
            val instructionsSummary =
              instructionNote.trim().ifEmpty { "Optional" }
            val instructionsChevronDegrees by animateFloatAsState(
              targetValue = if (isInstructionsExpanded) 180f else 0f,
              animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
              label = "InstructionsChevronRotation",
            )

            SegmentedListItem(
              onClick = {
                haptics.clockTick()
                isInstructionsExpanded = !isInstructionsExpanded
              },
              shapes = ListItemDefaults.segmentedShapes(index = 2, count = detailRowCount),
              colors = detailItemColors,
              trailingContent = {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  modifier = Modifier.widthIn(max = 180.dp),
                ) {
                  Text(
                    text = instructionsSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                      if (instructionNote.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                      } else {
                        MaterialTheme.colorScheme.primary
                      },
                    fontWeight =
                      if (instructionNote.isBlank()) FontWeight.Normal else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp).rotate(instructionsChevronDegrees),
                  )
                }
              },
              modifier =
                Modifier
                  .fillMaxWidth()
                  .semantics {
                    contentDescription = "Instructions: $instructionsSummary"
                  },
            ) {
              Text(
                text = "Instructions",
                style = MaterialTheme.typography.bodyLargeEmphasized,
              )
            }

            AnimatedVisibility(
              visible = isInstructionsExpanded,
              enter =
                expandVertically(animationSpec = spatialSizeSpec) +
                  fadeIn(animationSpec = fastEffectsSpec),
              exit =
                shrinkVertically(animationSpec = spatialSizeSpec) +
                  fadeOut(animationSpec = fastEffectsSpec),
            ) {
              val activeSuggestions =
                when {
                  AppFlavorConfig.isSupplementFlavor -> SUPPLEMENT_INSTRUCTION_SUGGESTIONS
                  isInhalerSelected -> INHALER_INSTRUCTION_SUGGESTIONS
                  else -> QUICK_INSTRUCTION_SUGGESTIONS
                }
              Surface(
                shape = SoftFieldShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 18.dp, vertical = 14.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    activeSuggestions.forEach { suggestion ->
                      val isSelected = isInstructionSuggestionSelected(instructionNote, suggestion)
                      FilterChip(
                        selected = isSelected,
                        onClick = {
                          haptics.clockTick()
                          instructionNote =
                            toggleInstructionSuggestion(instructionNote, suggestion)
                        },
                        label = { Text(suggestion) },
                        leadingIcon =
                          if (isSelected) {
                            {
                              Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                              )
                            }
                          } else {
                            null
                          },
                        shape = CircleShape,
                        modifier =
                          Modifier
                            .heightIn(min = 38.dp)
                            .semantics {
                              contentDescription = "Instruction suggestion: $suggestion"
                            },
                      )
                    }
                  }

                  OutlinedTextField(
                    value = instructionNote,
                    onValueChange = { instructionNote = it },
                    label = { Text("Custom note (optional)") },
                    placeholder = {
                      Text(
                        when {
                          AppFlavorConfig.isSupplementFlavor -> "e.g., With breakfast or post-workout"
                          isInhalerSelected -> "e.g., Shake well before use"
                          else -> "e.g., With food"
                        },
                      )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
              }
            }

            if (isEditing) {
              SegmentedListItem(
                checked = isActive,
                onCheckedChange = {
                  haptics.clockTick()
                  isActive = it
                },
                shapes = ListItemDefaults.segmentedShapes(index = 3, count = detailRowCount),
                colors = detailItemColors,
                trailingContent = {
                  Switch(
                    checked = isActive,
                    onCheckedChange = null,
                  )
                },
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Active reminders" },
              ) {
                Text(
                  text = "Active reminders",
                  style = MaterialTheme.typography.bodyLargeEmphasized,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
        }
      }
    }
  }

  if (showScannerSourcePicker) {
    ScannerSourcePickerSheet(
      onTakePhoto = scanController.launchTakePhoto,
      onChooseImage = scanController.launchChooseImage,
      onDismiss = { showScannerSourcePicker = false },
    )
  }

  if (editingTimeSlotIndex in scheduledTimes.indices) {
    val existingTime =
      scheduledTimes
        .getOrNull(editingTimeSlotIndex)
        ?.let { ScheduleCalculator.parseTimeOrNull(it) }
    MedTrackerVibrantTimePickerDialog(
      title = "Edit Reminder ${editingTimeSlotIndex + 1} Time",
      confirmLabel = "Confirm Time",
      initialHour = existingTime?.hour ?: 8,
      initialMinute = existingTime?.minute ?: 0,
      onConfirm = { hour, minute ->
        val formatted = ScheduleCalculator.formatLocalTime24h(hour, minute)
        val updated =
          scheduledTimes.toMutableList().apply {
            set(editingTimeSlotIndex, formatted)
          }
        scheduledTimes = updated
        editingTimeSlotIndex = -1
      },
      onDismiss = { editingTimeSlotIndex = -1 },
    )
  }

  multiScanResultForReview?.let { scanResult ->
    PrescriptionScanReviewSheet(
      scanResult = scanResult,
      onConfirmAddSelected = { selectedEntities ->
        multiScanResultForReview = null
        if (onSaveMultiple != null) {
          onSaveMultiple(selectedEntities)
        } else {
          selectedEntities.forEach(onSave)
        }
      },
      onTapFallbackRawLine = { rawLine ->
        val (fallbackName, fallbackDosage) =
          PrescriptionOcrParser.parseFallbackLineForEditor(rawLine, region = region)
        name = fallbackName
        if (fallbackDosage.isNotBlank()) {
          dosage = fallbackDosage
        }
        if (
          !isEditing &&
            !hasUserManuallyChangedForm &&
            AddEditSmartDefaults.shouldAutoInferInhaler(fallbackName)
        ) {
          applyFormSelection(MedicationIconType.INHALER, false)
        }
        isPrefilledFromScan = true
        multiScanResultForReview = null
      },
      onDismiss = { multiScanResultForReview = null },
    )
  }
}

@Composable
private fun CompactPrnStepperRow(
  label: String,
  canDecrement: Boolean,
  canIncrement: Boolean,
  decreaseContentDescription: String,
  increaseContentDescription: String,
  onDecrement: () -> Unit,
  onIncrement: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLargeEmphasized,
      modifier = Modifier.weight(1f),
    )

    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 2.dp),
      ) {
        IconButton(
          onClick = onDecrement,
          enabled = canDecrement,
          modifier =
            Modifier
              .size(40.dp)
              .semantics { contentDescription = decreaseContentDescription },
        ) {
          Icon(
            imageVector = Icons.Rounded.Remove,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
        IconButton(
          onClick = onIncrement,
          enabled = canIncrement,
          modifier =
            Modifier
              .size(40.dp)
              .semantics { contentDescription = increaseContentDescription },
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun Row(
  verticalAlignment: Alignment.Vertical,
  contentPadding: PaddingValues,
  content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
  Row(
    verticalAlignment = verticalAlignment,
    modifier = Modifier.padding(contentPadding),
    content = content,
  )
}

@Composable
private fun calmFilledTextFieldColors() =
  TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.4f),
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    errorIndicatorColor = Color.Transparent,
  )
