package com.coutts.medtracker.widget

import androidx.annotation.DrawableRes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.R
import com.coutts.medtracker.data.NextDueTimeSlotGroup
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.components.glanceDrawableResId
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import java.util.Locale

enum class WidgetSizeTier {
  /** Tier 1 — Micro (`safeBoxDp < 95.dp`, e.g., 1x1 or tight 2x1). */
  COMPACT,

  /** Tier 2 — Standard 2x2 Tile (`95.dp <= safeBoxDp < 155.dp` across all presets). */
  MEDIUM,

  /** Tier 3 — Large Expanded Widget (`safeBoxDp >= 155.dp`, e.g., 3x3 or 4x3). */
  EXPANDED,
}

/**
 * Resolves the decluttered Pixel-style widget size tier strictly from the shape-inscribed
 * [safeBoxDp] (`squareSideDp * preset.inscribedUsableRatio`):
 * - [WidgetSizeTier.COMPACT]: `safeBoxDp < 95.dp`
 * - [WidgetSizeTier.MEDIUM]: `95.dp <= safeBoxDp < 155.dp`
 * - [WidgetSizeTier.EXPANDED]: `safeBoxDp >= 155.dp`
 */
fun resolveWidgetSizeTier(safeBoxDp: Dp): WidgetSizeTier =
  when {
    safeBoxDp >= 155.dp -> WidgetSizeTier.EXPANDED
    safeBoxDp >= 95.dp -> WidgetSizeTier.MEDIUM
    else -> WidgetSizeTier.COMPACT
  }

fun resolveWidgetSizeTier(
  width: Dp,
  height: Dp,
  preset: WidgetShapePreset = WidgetShapePreset.SQUARE,
): WidgetSizeTier {
  val squareSideDp = minOf(width, height)
  return resolveWidgetSizeTier(computeSafeBoxDp(preset, squareSideDp))
}

/**
 * Single-focus, decluttered "Up Next" state derived from `MedicationRepository.getNextDueTimeSlotGroup()`.
 */
data class UpNextWidgetState(
  val headerLabel: String,
  val timeText: String,
  val primaryMedText: String,
  val subtitleText: String?,
  val microSummaryText: String,
  val standardTileSubtitle: String,
  val compactSummaryText: String,
  val expandedSummaryText: String,
  @param:DrawableRes val leadIconRes: Int,
  val leadIconType: MedicationIconType?,
  val medicationCount: Int,
  val singleMedicationId: Long?,
  val scheduledDate: String?,
  val scheduledTime: String?,
  val scheduledTimeMillis: Long,
  val isOverdue: Boolean,
  val isTomorrow: Boolean,
  val isDueToday: Boolean,
) {
  val mediumSummaryText: String
    get() = standardTileSubtitle

  val actionButtonLabel: String
    get() = if (medicationCount > 1) "Take All" else "Mark Taken"

  val quickLogPillLabel: String
    get() = if (medicationCount > 1) "✓ Take All" else "✓ Take"

  companion object {
    const val MAX_TILE_SINGLE_MED_CHARS = 12

    fun truncateMedicationName(name: String, maxChars: Int = MAX_TILE_SINGLE_MED_CHARS): String {
      val trimmed = name.trim()
      if (trimmed.length <= maxChars) return trimmed
      return trimmed.take((maxChars - 1).coerceAtLeast(1)).trimEnd() + "…"
    }

    fun fromTimeSlotGroup(
      slotGroup: NextDueTimeSlotGroup?,
      hideMedicationNames: Boolean = false,
      isSupplementFlavor: Boolean = AppFlavorConfig.isSupplementFlavor,
      formatter: SystemDateTimeFormatter = SystemDateTimeFormatter(Locale.UK, is24Hour = true),
    ): UpNextWidgetState {
      if (slotGroup == null || slotGroup.doses.isEmpty()) {
        return UpNextWidgetState(
          headerLabel = "UP NEXT",
          timeText = "Done",
          primaryMedText = "All caught up",
          subtitleText = null,
          microSummaryText = "All done",
          standardTileSubtitle = "All caught up",
          compactSummaryText = "All caught up",
          expandedSummaryText = "Nothing scheduled",
          leadIconRes = R.drawable.ic_widget_check,
          leadIconType = null,
          medicationCount = 0,
          singleMedicationId = null,
          scheduledDate = null,
          scheduledTime = null,
          scheduledTimeMillis = 0L,
          isOverdue = false,
          isTomorrow = false,
          isDueToday = false,
        )
      }

      val count = slotGroup.doses.size
      val firstDose = slotGroup.doses.first()
      val firstMed = firstDose.medication
      val iconType = firstMed.resolvedIconType

      val header =
        when {
          slotGroup.isOverdue -> "OVERDUE"
          slotGroup.isTomorrow -> "TOMORROW"
          else -> "UP NEXT"
        }

      val shortSingular = if (isSupplementFlavor) "item" else "med"
      val shortPlural = if (isSupplementFlavor) "items" else "meds"
      val fullSingular = if (isSupplementFlavor) "supplement" else "medication"
      val fullPlural = if (isSupplementFlavor) "supplements" else "medications"
      val countLabel = if (count == 1) "1 $shortSingular" else "$count $shortPlural"

      val primaryText =
        when {
          hideMedicationNames -> countLabel
          count == 1 -> firstMed.name
          else -> "${firstMed.name} +${count - 1}"
        }

      val subtitle =
        if (!hideMedicationNames && count == 1) {
          firstMed.dosage.trim().takeIf { it.isNotEmpty() }
        } else {
          null
        }

      val microText =
        when {
          slotGroup.isOverdue -> "Overdue"
          hideMedicationNames -> countLabel
          count == 1 -> truncateMedicationName(firstMed.name, maxChars = 10)
          else -> countLabel
        }

      val tileSubtitle =
        when {
          slotGroup.isTomorrow -> "Tomorrow • $countLabel"
          hideMedicationNames -> countLabel
          count == 1 -> truncateMedicationName(firstMed.name, MAX_TILE_SINGLE_MED_CHARS)
          else -> countLabel
        }

      val compactText =
        if (hideMedicationNames) {
          countLabel
        } else if (count == 1) {
          truncateMedicationName(firstMed.name, MAX_TILE_SINGLE_MED_CHARS)
        } else {
          countLabel
        }

      val expandedText =
        when {
          hideMedicationNames ->
            if (count == 1) "1 scheduled $fullSingular" else "$count scheduled $fullPlural"
          count == 1 ->
            if (!subtitle.isNullOrBlank()) "${firstMed.name} • $subtitle" else firstMed.name
          else -> "${firstMed.name} +${count - 1} more"
        }

      val formattedSlotTime = formatter.formatTime(slotGroup.scheduledTime)

      return UpNextWidgetState(
        headerLabel = header,
        timeText = formattedSlotTime,
        primaryMedText = primaryText,
        subtitleText = subtitle,
        microSummaryText = microText,
        standardTileSubtitle = tileSubtitle,
        compactSummaryText = compactText,
        expandedSummaryText = expandedText,
        leadIconRes = iconType.glanceDrawableResId(),
        leadIconType = iconType,
        medicationCount = count,
        singleMedicationId = if (count == 1) firstMed.id else null,
        scheduledDate = slotGroup.scheduledDate,
        scheduledTime = slotGroup.scheduledTime,
        scheduledTimeMillis = slotGroup.scheduledTimeMillis,
        isOverdue = slotGroup.isOverdue,
        isTomorrow = slotGroup.isTomorrow,
        isDueToday = !slotGroup.isTomorrow,
      )
    }
  }
}
