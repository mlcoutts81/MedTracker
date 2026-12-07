package com.coutts.medtracker.data.model

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.domain.model.AppRegion
import java.time.DayOfWeek
import java.util.Locale
import kotlinx.serialization.Serializable

const val ALL_DAYS_MASK: Int = 0b1111111 // Bit 0 = Monday .. Bit 6 = Sunday

typealias Medication = MedicationEntity

@Keep
@Serializable
enum class FrequencyType(
  val label: String,
  val defaultTimes: List<String>,
) {
  ONCE_DAILY("Once daily", listOf("08:00")),
  TWICE_DAILY("Twice daily", listOf("08:00", "20:00")),
  THREE_TIMES_DAILY("3 times daily", listOf("08:00", "14:00", "20:00")),
  SPECIFIC_DAYS("Specific days", listOf("08:00")),
  AS_NEEDED("As needed (PRN)", emptyList()),
}

@Keep
@Serializable
enum class DoseStatus {
  PENDING,
  TAKEN,
  SNOOZED,
  SKIPPED,
}

@Keep
@Serializable
enum class MedicationIconType(
  val label: String,
  val shortLabel: String = label,
) {
  ROUND_PILL(label = "Round Pill", shortLabel = "Pill"),
  CAPSULE(label = "Capsule", shortLabel = "Capsule"),
  TABLET(label = "Tablet", shortLabel = "Tablet"),
  INHALER(label = "Inhaler", shortLabel = "Inhaler"),
  SOFTGEL(label = "Softgel", shortLabel = "Softgel"),
  POWDER_SCOOP(label = "Powder Scoop", shortLabel = "Scoop"),
  GUMMY(label = "Gummy", shortLabel = "Gummy"),
  LIQUID_DROPS(label = "Liquid / Drops", shortLabel = "Drops"),
  ;

  fun supplementServingUnit(count: Int): String =
    when (this) {
      CAPSULE -> if (count == 1) "capsule" else "capsules"
      TABLET, ROUND_PILL -> if (count == 1) "tablet" else "tablets"
      SOFTGEL -> if (count == 1) "softgel" else "softgels"
      POWDER_SCOOP -> if (count == 1) "scoop" else "scoops"
      GUMMY -> if (count == 1) "gummy" else "gummies"
      LIQUID_DROPS -> if (count == 1) "drop" else "drops"
      INHALER -> if (count == 1) "serving" else "servings"
    }

  companion object {
    fun availableForms(
      isSupplementFlavor: Boolean = BuildConfig.IS_SUPPLEMENT_FLAVOR,
    ): List<MedicationIconType> =
      if (isSupplementFlavor) {
        listOf(CAPSULE, TABLET, SOFTGEL, POWDER_SCOOP, GUMMY, LIQUID_DROPS)
      } else {
        listOf(TABLET, CAPSULE, ROUND_PILL, INHALER)
      }

    fun fromRawOrDefault(raw: String?): MedicationIconType {
      if (raw.isNullOrBlank()) return TABLET
      val normalized =
        raw.trim()
          .uppercase(Locale.ROOT)
          .replace('-', '_')
          .replace(' ', '_')
      return when (normalized) {
        "ROUND_PILL", "ROUND", "PILL" -> ROUND_PILL
        "CAPSULE", "CAP" -> CAPSULE
        "TABLET", "CAPLET", "OVAL" -> TABLET
        "INHALER", "MDI", "DPI", "EVOHALER", "ACCUHALER", "TURBOHALER", "PUFFER" -> INHALER
        "SOFTGEL", "SOFTGELS", "GELCAP" -> SOFTGEL
        "POWDER_SCOOP", "POWDER", "SCOOP", "SCOOPS" -> POWDER_SCOOP
        "GUMMY", "GUMMIES", "CHEWABLE" -> GUMMY
        "LIQUID_DROPS", "LIQUID", "DROPS", "DROP", "TINCTURE" -> LIQUID_DROPS
        else -> entries.firstOrNull { it.name == normalized } ?: TABLET
      }
    }
  }
}

@Keep
@Serializable
enum class PillColorPreset(val label: String) {
  DEFAULT("Default Theme"),
  CLASSIC_WHITE("Classic White"),
  SKY_BLUE("Sky Blue"),
  CORAL_RED("Coral Red"),
  AMBER_YELLOW("Amber Yellow"),
  SAGE_GREEN("Sage Green"),
  LILAC_PURPLE("Lilac Purple"),
  ;

  companion object {
    fun fromRawOrDefault(raw: String?): PillColorPreset {
      if (raw.isNullOrBlank()) return DEFAULT
      val normalized =
        raw.trim()
          .uppercase(Locale.ROOT)
          .replace('-', '_')
          .replace(' ', '_')
      return when (normalized) {
        "DEFAULT", "DEFAULT_THEME", "THEME" -> DEFAULT
        "CLASSIC_WHITE", "WHITE" -> CLASSIC_WHITE
        "SKY_BLUE", "BLUE" -> SKY_BLUE
        "CORAL_RED", "RED", "CORAL" -> CORAL_RED
        "AMBER_YELLOW", "YELLOW", "AMBER", "BROWN", "ORANGE" -> AMBER_YELLOW
        "SAGE_GREEN", "GREEN", "SAGE" -> SAGE_GREEN
        "LILAC_PURPLE", "PURPLE", "LILAC", "VIOLET" -> LILAC_PURPLE
        else -> entries.firstOrNull { it.name == normalized } ?: DEFAULT
      }
    }
  }
}

@Keep
@Serializable
@Entity(tableName = "medications")
data class MedicationEntity(
  @PrimaryKey(autoGenerate = true)
  val id: Long = 0L,
  val name: String,
  val dosage: String,
  val pillsPerDose: Int = 1,
  val frequencyType: FrequencyType = FrequencyType.ONCE_DAILY,
  val scheduledTimesCsv: String = "08:00",
  val daysOfWeekMask: Int = ALL_DAYS_MASK,
  val remainingPillCount: Int,
  val lowStockThreshold: Int = 5,
  val instructions: String = "",
  val isActive: Boolean = true,
  val createdAtEpochMillis: Long = 0L,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val minIntervalHours: Float = 0f,
  val maxDailyDoses: Int = 0,
  val iconType: String = MedicationIconType.TABLET.name,
  val pillColorName: String = PillColorPreset.DEFAULT.name,
  val instructionNote: String = "",
  val unitsPerDose: Int = pillsPerDose,
  val trackStock: Boolean = true,
) {
  val resolvedIconType: MedicationIconType
    get() {
      val parsed = MedicationIconType.fromRawOrDefault(iconType)
      return if (BuildConfig.IS_SUPPLEMENT_FLAVOR && parsed == MedicationIconType.INHALER) {
        MedicationIconType.CAPSULE
      } else {
        parsed
      }
    }

  val isInhaler: Boolean
    get() = !BuildConfig.IS_SUPPLEMENT_FLAVOR && resolvedIconType == MedicationIconType.INHALER

  val effectiveUnitsPerDose: Int
    get() =
      when {
        unitsPerDose > 1 -> unitsPerDose
        pillsPerDose > 1 -> pillsPerDose
        else -> unitsPerDose.coerceAtLeast(1)
      }

  val resolvedPillColor: PillColorPreset
    get() = PillColorPreset.fromRawOrDefault(pillColorName)

  val effectiveInstructionNote: String
    get() = instructionNote.trim().ifEmpty { instructions.trim() }

  /**
   * Formats inhaler strength cleanly per [region] without duplicating `/inhalation` or `/actuation`
   * if already entered in [dosage] (e.g., `"100 mcg"` -> `"100 mcg/inhalation"` in UK).
   */
  fun formatInhalerStrengthDisplay(region: AppRegion = AppRegion.UK): String {
    val trimmed = dosage.trim()
    if (trimmed.isEmpty()) return ""
    if (!isInhaler) return trimmed

    val lower = trimmed.lowercase(Locale.ROOT)
    val alreadyHasDeliveryDenominator =
      lower.contains("/inhal") ||
        lower.contains("/actuat") ||
        lower.contains("/puff") ||
        lower.contains("/dos") ||
        lower.contains("per inhal") ||
        lower.contains("per actuat")
    if (alreadyHasDeliveryDenominator) return trimmed

    val denominator = if (region == AppRegion.UK) "inhalation" else "actuation"
    return "$trimmed/$denominator"
  }

  fun dosageWithInstructionSummary(): String {
    val trimmedDosage = dosage.trim()
    val note = effectiveInstructionNote
    return when {
      trimmedDosage.isNotEmpty() && note.isNotEmpty() -> "$trimmedDosage • $note"
      note.isNotEmpty() -> note
      else -> trimmedDosage
    }
  }

  fun formatScheduledCardSubtitle(region: AppRegion = AppRegion.UK): String {
    val count = effectiveUnitsPerDose
    if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
      val unitNoun = resolvedIconType.supplementServingUnit(count)
      val doseSummary = dosageWithInstructionSummary()
      return if (doseSummary.isNotEmpty()) {
        "$doseSummary • Take $count $unitNoun"
      } else {
        "Take $count $unitNoun"
      }
    }
    if (isInhaler) {
      val strength = formatInhalerStrengthDisplay(region)
      val puffs = "$count ${region.inhalerDoseUnit(count)}"
      val note = effectiveInstructionNote
      return listOf(strength, puffs, note).filter { it.isNotEmpty() }.joinToString(" • ")
    }
    val pillNoun =
      when (resolvedIconType) {
        MedicationIconType.SOFTGEL,
        MedicationIconType.POWDER_SCOOP,
        MedicationIconType.GUMMY,
        MedicationIconType.LIQUID_DROPS -> resolvedIconType.supplementServingUnit(count)
        else -> if (count == 1) "pill" else "pills"
      }
    val doseSummary = dosageWithInstructionSummary()
    return if (doseSummary.isNotEmpty()) {
      "$doseSummary • Take $count $pillNoun"
    } else {
      "Take $count $pillNoun"
    }
  }

  fun formatPrnCardSubtitle(region: AppRegion = AppRegion.UK): String {
    val count = effectiveUnitsPerDose
    if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
      val unitNoun = resolvedIconType.supplementServingUnit(count)
      val doseSummary = dosageWithInstructionSummary()
      return if (doseSummary.isNotEmpty()) {
        "$doseSummary • $count $unitNoun anytime"
      } else {
        "$count $unitNoun anytime"
      }
    }
    if (isInhaler) {
      val strength = formatInhalerStrengthDisplay(region)
      val puffs = "$count ${region.inhalerDoseUnit(count)} as needed"
      val note = effectiveInstructionNote
      return listOf(strength, puffs, note).filter { it.isNotEmpty() }.joinToString(" • ")
    }
    val pillNoun =
      when (resolvedIconType) {
        MedicationIconType.SOFTGEL,
        MedicationIconType.POWDER_SCOOP,
        MedicationIconType.GUMMY,
        MedicationIconType.LIQUID_DROPS -> resolvedIconType.supplementServingUnit(count)
        else -> if (count == 1) "pill" else "pills"
      }
    val doseSummary = dosageWithInstructionSummary()
    return if (doseSummary.isNotEmpty()) {
      "$doseSummary • $count $pillNoun as needed"
    } else {
      "$count $pillNoun as needed"
    }
  }

  fun formatInventoryDoseSubtitle(region: AppRegion = AppRegion.UK): String {
    val count = effectiveUnitsPerDose
    if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
      val unitNoun = resolvedIconType.supplementServingUnit(count)
      val doseSummary = dosageWithInstructionSummary()
      return if (doseSummary.isNotEmpty()) {
        "$doseSummary • $count $unitNoun per serving"
      } else {
        "$count $unitNoun per serving"
      }
    }
    if (isInhaler) {
      val strength = formatInhalerStrengthDisplay(region)
      val puffs = "$count ${region.inhalerDoseUnit(count)}"
      val note = effectiveInstructionNote
      return listOf(strength, puffs, note).filter { it.isNotEmpty() }.joinToString(" • ")
    }
    val pillNoun =
      when (resolvedIconType) {
        MedicationIconType.SOFTGEL,
        MedicationIconType.POWDER_SCOOP,
        MedicationIconType.GUMMY,
        MedicationIconType.LIQUID_DROPS -> resolvedIconType.supplementServingUnit(count)
        else -> if (count == 1) "pill" else "pills"
      }
    val doseSummary = dosageWithInstructionSummary()
    return if (doseSummary.isNotEmpty()) {
      "$doseSummary • $count $pillNoun per dose"
    } else {
      "$count $pillNoun per dose"
    }
  }

  fun formatRemainingStockLabel(region: AppRegion = AppRegion.UK): String {
    if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
      val unitNoun = resolvedIconType.supplementServingUnit(stockCount)
      return "$stockCount $unitNoun remaining"
    }
    return if (isInhaler) {
      "$stockCount ${region.inhalerShortStockUnit(stockCount)} left"
    } else {
      "$stockCount pills remaining"
    }
  }

  fun formatInventoryStockBadgeLabel(region: AppRegion = AppRegion.UK): String {
    return if (isInhaler) {
      "$stockCount ${region.inhalerShortStockUnit(stockCount)} left"
    } else {
      "$stockCount in stock"
    }
  }

  fun formatInventoryStockDetailLine(region: AppRegion = AppRegion.UK): String {
    if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
      return "Supply: $stockCount • Restock alert: $refillThreshold"
    }
    return if (isInhaler) {
      "Stock: $stockCount ${region.inhalerStockSubtitleUnit} • Refill threshold: $refillThreshold"
    } else {
      "Stock: $stockCount • Refill threshold: $refillThreshold"
    }
  }

  fun effectiveCreatedAtMillis(): Long =
    when {
      createdAtMillis > 0L -> createdAtMillis
      createdAtEpochMillis > 0L -> createdAtEpochMillis
      else -> 0L
    }

  val stockCount: Int
    get() = remainingPillCount

  val refillThreshold: Int
    get() = lowStockThreshold

  val scheduledTimes: List<String>
    get() =
      if (frequencyType == FrequencyType.AS_NEEDED || scheduledTimesCsv.isBlank()) {
        emptyList()
      } else {
        scheduledTimesCsv
          .split(",")
          .map { it.trim() }
          .filter { it.matches(TIME_REGEX) }
          .distinct()
          .sorted()
      }

  val scheduleTimes: List<String>
    get() = scheduledTimes

  val isLowStock: Boolean
    get() = isActive && trackStock && refillThreshold > 0 && stockCount <= refillThreshold

  fun isScheduledForDay(dayOfWeek: DayOfWeek): Boolean {
    if (!isActive || frequencyType == FrequencyType.AS_NEEDED) return false
    if (frequencyType != FrequencyType.SPECIFIC_DAYS) return true
    val bitIndex = dayOfWeek.value - 1
    return (daysOfWeekMask and (1 shl bitIndex)) != 0
  }

  /**
   * Formats natural prescription schedule copy:
   * - 1 scheduled slot -> "Once daily"
   * - N scheduled slots -> "${N} times daily"
   * - PRN -> "As needed" (plus optional safety gap/cap)
   */
  fun frequencySummary(): String {
    if (frequencyType == FrequencyType.AS_NEEDED) {
      if (BuildConfig.IS_SUPPLEMENT_FLAVOR) {
        val parts = mutableListOf("Anytime / Post-Workout")
        if (minIntervalHours > 0f) {
          val formattedInterval =
            if (minIntervalHours % 1f == 0f) {
              "${minIntervalHours.toInt()}h spacing"
            } else {
              "${minIntervalHours}h spacing"
            }
          parts.add(formattedInterval)
        }
        return parts.joinToString(" • ")
      }
      val parts = mutableListOf("As needed")
      if (minIntervalHours > 0f) {
        val formattedInterval =
          if (minIntervalHours % 1f == 0f) {
            "${minIntervalHours.toInt()}h min gap"
          } else {
            "${minIntervalHours}h min gap"
          }
        parts.add(formattedInterval)
      }
      if (maxDailyDoses > 0) {
        parts.add("max $maxDailyDoses/24h")
      }
      return parts.joinToString(" • ")
    }

    val dailyLabel =
      when (val count = scheduleTimes.size) {
        0 -> "No reminders set"
        1 -> "Once daily"
        else -> "$count times daily"
      }

    if (frequencyType == FrequencyType.SPECIFIC_DAYS && daysOfWeekMask != ALL_DAYS_MASK) {
      val dayNames =
        DayOfWeek.entries
          .filter { day -> (daysOfWeekMask and (1 shl (day.value - 1))) != 0 }
          .joinToString(", ") { it.name.take(3).lowercase().replaceFirstChar(Char::uppercase) }
      return if (dayNames.isEmpty()) dailyLabel else "$dailyLabel ($dayNames)"
    }

    return dailyLabel
  }

  companion object {
    private val TIME_REGEX = Regex("""^\d{2}:\d{2}$""")

    fun dayBit(dayOfWeek: DayOfWeek): Int = 1 shl (dayOfWeek.value - 1)
  }
}

@Keep
@Serializable
@Entity(
  tableName = "dose_logs",
  foreignKeys = [
    ForeignKey(
      entity = MedicationEntity::class,
      parentColumns = ["id"],
      childColumns = ["medicationId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["medicationId"]),
    Index(value = ["medicationId", "scheduledDate", "scheduledTime"], unique = true),
  ],
)
data class DoseLogEntity(
  @PrimaryKey(autoGenerate = true)
  val id: Long = 0L,
  val medicationId: Long,
  val scheduledDate: String,
  val scheduledTime: String,
  val scheduledEpochMillis: Long,
  val status: DoseStatus,
  val actionAtEpochMillis: Long,
  val snoozedUntilEpochMillis: Long? = null,
)

data class TodayDoseItem(
  val medication: MedicationEntity,
  val scheduledDate: String,
  val scheduledTime: String,
  val scheduledEpochMillis: Long,
  val log: DoseLogEntity?,
) {
  val status: DoseStatus
    get() = log?.status ?: DoseStatus.PENDING

  val isTaken: Boolean
    get() = status == DoseStatus.TAKEN

  val isSkipped: Boolean
    get() = status == DoseStatus.SKIPPED

  val isCompletedOrSkipped: Boolean
    get() = isTaken || isSkipped

  val isSnoozed: Boolean
    get() = status == DoseStatus.SNOOZED
}

typealias ScheduledDoseItem = TodayDoseItem
