package com.coutts.medtracker.domain.ocr

import androidx.annotation.Keep
import com.coutts.medtracker.data.model.ALL_DAYS_MASK
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.data.model.PillColorPreset
import com.coutts.medtracker.domain.model.AppRegion
import java.util.Locale
import kotlinx.serialization.Serializable

data class OcrTextBlock(
  val lines: List<String>,
  val topY: Int = 0,
)

@Keep
@Serializable
data class ScannedMedicationDraft(
  val id: String,
  val name: String,
  val dosage: String,
  val pillsPerDose: Int = 1,
  val iconType: MedicationIconType = MedicationIconType.TABLET,
  val stockCount: Int = DEFAULT_PACK_STOCK,
  val lowStockThreshold: Int =
    if (iconType == MedicationIconType.INHALER) {
      DEFAULT_INHALER_LOW_STOCK_THRESHOLD
    } else {
      DEFAULT_LOW_STOCK_THRESHOLD
    },
  val isPrn: Boolean = false,
  val scheduleTimes: List<String> = listOf("08:00"),
  val minIntervalHours: Float = 0f,
  val maxDailyDoses: Int = 0,
  val instructionNote: String = "",
  val sourceSnippet: String = "",
  val unitsPerDose: Int = pillsPerDose,
  val trackStock: Boolean = true,
) {
  val effectiveUnitsPerDose: Int
    get() =
      when {
        unitsPerDose > 1 -> unitsPerDose
        pillsPerDose > 1 -> pillsPerDose
        else -> unitsPerDose.coerceAtLeast(1)
      }

  fun toMedicationEntity(
    lowStockThresholdOverride: Int? = null,
    nowMillis: Long = System.currentTimeMillis(),
  ): MedicationEntity {
    val resolvedFrequency =
      if (isPrn) {
        FrequencyType.AS_NEEDED
      } else {
        when (scheduleTimes.size) {
          1 -> FrequencyType.ONCE_DAILY
          2 -> FrequencyType.TWICE_DAILY
          else -> FrequencyType.THREE_TIMES_DAILY
        }
      }
    val timesCsv =
      if (isPrn) {
        ""
      } else {
        scheduleTimes
          .ifEmpty { listOf("08:00") }
          .distinct()
          .sorted()
          .joinToString(",")
      }
    val cleanedNote = instructionNote.trim()
    val syncedUnits = effectiveUnitsPerDose
    val resolvedThreshold = (lowStockThresholdOverride ?: lowStockThreshold).coerceAtLeast(0)
    return MedicationEntity(
      name = name.trim(),
      dosage = dosage.trim(),
      pillsPerDose = syncedUnits,
      unitsPerDose = syncedUnits,
      frequencyType = resolvedFrequency,
      scheduledTimesCsv = timesCsv,
      daysOfWeekMask = ALL_DAYS_MASK,
      remainingPillCount = stockCount.coerceAtLeast(0),
      lowStockThreshold = resolvedThreshold,
      instructions = cleanedNote,
      isActive = true,
      createdAtEpochMillis = nowMillis,
      createdAtMillis = nowMillis,
      minIntervalHours = if (isPrn) minIntervalHours.coerceAtLeast(0f) else 0f,
      maxDailyDoses = if (isPrn) maxDailyDoses.coerceAtLeast(0) else 0,
      iconType = iconType.name,
      pillColorName = PillColorPreset.DEFAULT.name,
      instructionNote = cleanedNote,
      trackStock = trackStock,
    )
  }

  companion object {
    const val DEFAULT_PACK_STOCK = 28
    const val DEFAULT_INHALER_CANISTER_STOCK = 200
    const val DEFAULT_LOW_STOCK_THRESHOLD = 7
    const val DEFAULT_INHALER_LOW_STOCK_THRESHOLD = 20
  }
}

@Keep
@Serializable
data class PrescriptionScanParseResult(
  val medications: List<ScannedMedicationDraft>,
  val rawCandidateLines: List<String>,
)

/**
 * Pure Kotlin UK / US / EU & Asthma Inhaler prescription slip and pharmacy box label heuristic parser.
 * Operates 100% offline on spatial text blocks extracted by bundled Google ML Kit.
 */
object PrescriptionOcrParser {

  private val NDC_CODE_REGEX =
    Regex(
      """\b(?:ndc\s*#?\s*:?\s*)?\d{4,5}-\d{3,4}-\d{1,2}\b""",
      RegexOption.IGNORE_CASE,
    )

  private val RX_NUMBER_METADATA_REGEX =
    Regex(
      """\b(?:rx\s*#\s*:?\s*\d[\d-]*|no\.?\s*refills?|refills?\s*:?\s*\d+(?:\s+before\s+\S+)?)\b""",
      RegexOption.IGNORE_CASE,
    )

  private val STRENGTH_REGEX =
    Regex(
      pattern =
        """(?<![-\d])(\d+(?:[.,]\d+)?(?:\s*/\s*\d+(?:[.,]\d+)?)?)\s*(mg/ml|mcg/ml|[µμ]g/ml|mcg/actuation|mcg/inhalation|mcg/inh|[µμ]g/actuation|[µμ]g/inhalation|[µμ]g/dosis|mcg/dosis|micrograms?|[µμ]g|mcg|mg|ml|iu|g|%)(?![a-z])""",
      option = RegexOption.IGNORE_CASE,
    )

  private val LEADING_ITEM_PREFIX_REGEX =
    Regex("""^(?:rx\s*[:.-]?\s*|\d+\s*[.):-]\s*|[-•*]\s*)+""", RegexOption.IGNORE_CASE)

  private val TRAILING_FORM_WORDS_REGEX =
    Regex(
      """\b(?:gastro-resistant|film-coated|sugar-coated|orodispersible|dispersible|effervescent|prolonged-release|modified-release|sustained-release|extended-release|delayed-release|pressurised|pressurized|metered-dose|metered\s+dose|hard|soft|oral|inhalation)?\s*(?:tablets?|tabs?|filmtabletten|tabletten|comprim[ée]s?|comprimidos?|compresse|capsules?|caps?|hartkapseln|kapseln|g[ée]lules?|c[áa]psulas?|caplets?|pills?|inhalers?|aerosol|powder|solution|suspension)\b.*$""",
      RegexOption.IGNORE_CASE,
    )

  private val INHALER_KEYWORD_REGEX =
    Regex(
      """\b(?:inhalers?|evohaler|accuhaler|turbohaler|turbuhaler|ellipta|nexthaler|easyhaler|autohaler|handihaler|breezhaler|hfa|respimat|puffs?|actuations?|inhalations?|inhales?|inhale|metered[\s-]dose|dosis|spr[üu]hst[öo][ßs]e?|bouff[ée]es?|salbutamol|albuterol|beclometasone|beclomethasone|fluticasone|budesonide|formoterol|salmeterol|tiotropium|ipratropium|vilanterol|umeclidinium|symbicort|seretide|advair|fostair|ventolin|proair|proventil|spiriva|clenil|qvar|relvar|breo|trelegy|trimbow)\b""",
      RegexOption.IGNORE_CASE,
    )

  private val SINGLE_PUFF_DPI_REGEX =
    Regex("""\b(?:ellipta|handihaler|breezhaler|spiriva|relvar|breo|trelegy)\b""", RegexOption.IGNORE_CASE)

  private val UK_POSTCODE_REGEX =
    Regex("""\b[A-Z]{1,2}\d[A-Z\d]?\s*\d[A-Z]{2}\b""", RegexOption.IGNORE_CASE)

  private val DATE_STAMP_REGEX =
    Regex("""\b\d{1,2}[/.-]\d{1,2}[/.-]\d{2,4}\b""")

  private val PHONE_NUMBER_REGEX =
    Regex(
      """\b(?:tel|telephone|phone|01\d{2,3}|02\d|0800|03\d{2}|\(\d{3}\)\s*\d{3}-\d{4}|\d{3}-\d{3}-\d{4})[\s:\d-]{3,}\b""",
      RegexOption.IGNORE_CASE,
    )

  private val NOISE_LINE_FRAGMENTS =
    listOf(
      "keep out of the sight and reach",
      "keep out of reach of children",
      "sight and reach of children",
      "for oral use",
      "for external use",
      "for inhalation use",
      "store below",
      "protect from moisture",
      "read the package leaflet",
      "dispensed by",
      "checked by",
      "date dispensed",
      "repeat prescription",
      "nhsfoundation",
      "nhs number",
      "medical centre",
      "health centre",
      "group practice",
      "family practice",
      "dispensing chemist",
      "boots uk",
      "lloydspharmacy",
      "well pharmacy",
      "walgreens",
      "cvs pharmacy",
      "rite aid",
      "federal law prohibits",
      "caution: federal law",
      "batch no",
      "expiry date",
      "discard after",
    )

  private val INSTRUCTION_STARTER_PREFIXES =
    listOf(
      "take ",
      "inhale ",
      "puff ",
      "spray ",
      "instill ",
      "swallow ",
      "dissolve ",
      "einnehmen",
      "inhalieren",
      "prendre ",
      "inhaler ",
      "one to be taken",
      "two to be taken",
      "1 to be taken",
      "2 to be taken",
      "one puff",
      "two puffs",
      "1 puff",
      "2 puffs",
      "do not take",
      "do not exceed",
      "up to ",
      "max ",
      "maximum ",
      "warning:",
      "caution:",
      "sig:",
      "sig ",
    )

  private val EXPLICIT_QTY_REGEX =
    Regex(
      """(?:\b(?:qty|quantity|supply(?:\s+of)?|pack(?:\s+of)?|total|count)\s*[:.#-]?\s*(\d{1,4})\b|(?<!rx\s)(?<!ndc\s)#\s*(\d{2,4})\b)""",
      RegexOption.IGNORE_CASE,
    )

  private val INHALER_CANISTER_COUNT_REGEX =
    Regex(
      """(?<!inhale\s)(?<!take\s)(?<!than\s)(?<!exceed\s)(?<!max\s)\b(\d{2,3})\s*(?:metered\s+)?(?:actuations?|doses?|inhales?|inhalations?|puffs?|blisters?|sprays?|hub|h[üu]be|dosis)\b""",
      RegexOption.IGNORE_CASE,
    )

  private val PACK_COUNT_WITH_FORM_REGEX =
    Regex(
      """(?<!take\s)(?<!than\s)(?<!exceed\s)(?<!max\s)(?<!maximum\s)(?<!to\s)\b(\d{1,4})\s*(?:film-coated\s+|dispersible\s+|orodispersible\s+|gastro-resistant\s+|modified-release\s+|extended-release\s+|hard\s+|soft\s+)?(?:tablets?|tabs?|filmtabletten|tabletten|comprim[ée]s?|comprimidos?|compresse|capsules?|caps?|hartkapseln|kapseln|g[ée]lules?|c[áa]psulas?|caplets?|pills?|st[üu]ck|stk\.?|count|ct)\b(?!\s*(?:daily|a\s+day|per\s+day|twice|three|four|every|in\s+24|at\s+night|by\s+mouth|po\b))""",
      RegexOption.IGNORE_CASE,
    )

  private val INHALER_PUFFS_DOSE_REGEX =
    Regex(
      """\b(?:inhale\s+|take\s+)?(one|two|three|four|1|2|3|4)(?:\s*(?:to|or|-|–)\s*(one|two|three|four|1|2|3|4))?\s*(?:puffs?|actuations?|inhalations?|sprays?|blisters?|spr[üu]hst[öo][ßs]e?|bouff[ée]es?)\b""",
      RegexOption.IGNORE_CASE,
    )

  private val TAKE_DOSE_COUNT_REGEX =
    Regex(
      """\b(?:take\s+)?(one|two|three|four|1|2|3|4)(?:\s+(?:to|or)\s+(one|two|three|four|1|2|3|4))?\s*(?:tablets?|tabs?|capsules?|caps?|pills?)?\s*(?:by\s+mouth|p\.?o\.?|to\s+be\s+taken|every|daily|once|twice|three|four|at\s+night|at\s+bedtime|in\s+the\s+morning|when\s+required|as\s+required|as\s+needed)\b|\btake\s+(one|two|three|four|1|2|3|4)\s*(?:tablets?|tabs?|capsules?|caps?|pills?)\b""",
      RegexOption.IGNORE_CASE,
    )

  private val PRN_KEYWORD_REGEX =
    Regex(
      """\b(?:when\s+required|as\s+required|as\s+needed|when\s+needed|p\.?r\.?n\.?|for\s+pain|for\s+relief|for\s+wheezing|for\s+shortness\s+of\s+breath|for\s+breathlessness|for\s+bronchospasm|bei\s+bedarf|si\s+besoin|seg[úu]n\s+necesidad|al\s+bisogno)\b""",
      RegexOption.IGNORE_CASE,
    )

  private val INTERVAL_RANGE_HOURS_REGEX =
    Regex(
      """\bevery\s+(\d{1,2})\s*(?:to|-|–)\s*(\d{1,2})\s*(?:hours?|hrs?|h)\b|\bq\s*(\d{1,2})\s*-\s*(\d{1,2})\s*h\b""",
      RegexOption.IGNORE_CASE,
    )

  private val SINGLE_INTERVAL_HOURS_REGEX =
    Regex(
      """\b(?:every|at\s+least|leave\s+at\s+least)\s+(\d{1,2})\s*(?:hours?|hrs?|h)\b|\bq\s*(\d{1,2})\s*h\b""",
      RegexOption.IGNORE_CASE,
    )

  private val MAX_DOSES_24H_REGEX =
    Regex(
      """\b(?:up\s+to|max(?:imum)?(?:\s+of)?|no\s+more\s+than|do\s+not\s+exceed|not\s+more\s+than)\s+(one|two|three|four|five|six|eight|twelve|\d{1,2})\s*(?:doses?|times?)\s*(?:in\s*(?:any\s*)?24\s*(?:hours?|hrs?)|a\s*day|per\s*day|daily)\b""",
      RegexOption.IGNORE_CASE,
    )

  private val MAX_UNITS_24H_REGEX =
    Regex(
      """\b(?:do\s+not\s+(?:take|inhale|use)\s+more\s+than|no\s+more\s+than|not\s+more\s+than|max(?:imum)?(?:\s+of)?|do\s+not\s+exceed)\s+(one|two|three|four|six|eight|ten|twelve|\d{1,2})\s*(?:tablets?|tabs?|capsules?|caps?|pills?|puffs?|inhalations?|actuations?)?\s*(?:in\s*(?:any\s*)?24\s*(?:hours?|hrs?)|per\s+day|a\s+day)\b""",
      RegexOption.IGNORE_CASE,
    )

  private val EU_DASH_SCHEDULE_REGEX =
    Regex("""(?<![/\d.])\b([0-4])\s*-\s*([0-4])\s*-\s*([0-4])(?:\s*-\s*([0-4]))?\b(?![/\d.])""")

  private val FOUR_TIMES_DAILY_REGEX =
    Regex(
      """\b(?:four\s+times|4\s+times|4\s*x\s*(?:daily|a\s+day|t[äa]glich)?|q\.?d\.?s\.?|q\.?i\.?d\.?)\b""",
      RegexOption.IGNORE_CASE,
    )

  private val THREE_TIMES_DAILY_REGEX =
    Regex(
      """\b(?:three\s+times|3\s+times|3\s*x\s*(?:daily|a\s+day|t[äa]glich)?|t\.?d\.?s\.?|t\.?i\.?d\.?)\b""",
      RegexOption.IGNORE_CASE,
    )

  private val TWICE_DAILY_REGEX =
    Regex(
      """\b(?:twice|two\s+times|2\s+times|2\s*x\s*(?:daily|a\s+day|t[äa]glich|par\s+jour|al\s+d[íi]a)?|b\.?d\.?|b\.?i\.?d\.?)\b""",
      RegexOption.IGNORE_CASE,
    )

  private val NIGHT_BEDTIME_REGEX =
    Regex(
      """\b(?:at\s+night|each\s+night|every\s+night|at\s+bedtime|before\s+bed|bedtime|in\s+the\s+evening|evening|nocte|o\.?n\.?|q\.?h\.?s\.?|abends|le\s+soir|por\s+la\s+noche)\b""",
      RegexOption.IGNORE_CASE,
    )

  fun parseRawText(
    rawText: String,
    region: AppRegion = AppRegion.UK,
    isSupplementFlavor: Boolean = false,
  ): PrescriptionScanParseResult {
    if (rawText.isBlank()) {
      return PrescriptionScanParseResult(emptyList(), emptyList())
    }
    val blocks =
      rawText
        .trim()
        .split(Regex("""\n\s*\n"""))
        .mapIndexedNotNull { idx, chunk ->
          val lines = chunk.lines().map { it.trim() }.filter { it.isNotEmpty() }
          if (lines.isEmpty()) null else OcrTextBlock(lines = lines, topY = idx * 100)
        }
    return parseBlocks(
      blocks = blocks,
      region = region,
      isSupplementFlavor = isSupplementFlavor,
    )
  }

  fun parseBlocks(
    blocks: List<OcrTextBlock>,
    region: AppRegion = AppRegion.UK,
    isSupplementFlavor: Boolean = false,
  ): PrescriptionScanParseResult {
    val allCleanedLines =
      blocks
        .flatMap { it.lines }
        .map { normalizeWhitespace(it) }
        .filter { it.length >= 3 }

    val candidateFallbackLines =
      allCleanedLines
        .filterNot { isObviousNoiseLine(it) }
        .distinct()
        .take(12)

    val segments = mutableListOf<MedicationSegment>()

    for (block in blocks) {
      val cleanLines = block.lines.map { normalizeWhitespace(it) }.filter { it.isNotEmpty() }
      var currentSegment: MedicationSegment? = null
      var previousUnclaimedDrugTitle: String? = null

      for (rawLine in cleanLines) {
        if (isObviousNoiseLine(rawLine)) {
          continue
        }
        val lineWithoutMetadata = scrubPharmacyMetadataCodes(rawLine)
        if (lineWithoutMetadata.isBlank()) {
          continue
        }

        val anchor =
          tryExtractDrugStrengthAnchor(
            line = lineWithoutMetadata,
            previousHeading = previousUnclaimedDrugTitle,
            region = region,
          )
        if (anchor != null) {
          currentSegment?.let { segments.add(it) }
          currentSegment =
            MedicationSegment(
              drugName = anchor.name,
              dosage = anchor.dosage,
              lines = mutableListOf(lineWithoutMetadata),
            )
          previousUnclaimedDrugTitle = null
        } else if (currentSegment != null) {
          currentSegment.lines.add(lineWithoutMetadata)
        } else if (looksLikeStandaloneBrandOrDrugHeading(lineWithoutMetadata)) {
          previousUnclaimedDrugTitle = lineWithoutMetadata
        }
      }

      currentSegment?.let { segments.add(it) }
    }

    val drafts =
      segments.mapIndexed { index, segment ->
        buildDraftFromSegment(
          index = index,
          segment = segment,
          region = region,
          isSupplementFlavor = isSupplementFlavor,
        )
      }
        .distinctBy { "${it.name.lowercase(Locale.ROOT)}|${it.dosage.lowercase(Locale.ROOT)}" }

    return PrescriptionScanParseResult(
      medications = drafts,
      rawCandidateLines = candidateFallbackLines,
    )
  }

  /**
   * Splits a raw fallback chip line into `(name, dosage)` when the user taps a raw OCR chip.
   */
  fun parseFallbackLineForEditor(
    rawLine: String,
    region: AppRegion = AppRegion.UK,
  ): Pair<String, String> {
    val cleaned =
      scrubPharmacyMetadataCodes(normalizeWhitespace(rawLine))
        .replace(LEADING_ITEM_PREFIX_REGEX, "")
        .trim()
    val match = STRENGTH_REGEX.find(cleaned)
    return if (match != null) {
      val dosage = normalizeDosageToken(match.groupValues[1], match.groupValues[2], region)
      val before = cleaned.substring(0, match.range.first).trim(' ', '-', ',', '•', ':')
      val namePart =
        if (before.length >= 2) {
          formatMedicationTitle(before)
        } else {
          cleaned.replaceRange(match.range, "").replace(TRAILING_FORM_WORDS_REGEX, "").trim()
            .let { formatMedicationTitle(it) }
        }
      namePart.ifBlank { cleaned } to dosage
    } else {
      formatMedicationTitle(cleaned.replace(TRAILING_FORM_WORDS_REGEX, "").trim()).ifBlank {
        cleaned
      } to ""
    }
  }

  private data class DrugAnchor(
    val name: String,
    val dosage: String,
  )

  private data class MedicationSegment(
    val drugName: String,
    val dosage: String,
    val lines: MutableList<String>,
  )

  private data class EuDashSchedule(
    val times: List<String>,
    val maxSlotUnits: Int,
  )

  private fun scrubPharmacyMetadataCodes(line: String): String {
    return line
      .replace(NDC_CODE_REGEX, " ")
      .replace(RX_NUMBER_METADATA_REGEX, " ")
      .replace(Regex("""\s+"""), " ")
      .trim()
  }

  private fun tryExtractDrugStrengthAnchor(
    line: String,
    previousHeading: String?,
    region: AppRegion,
  ): DrugAnchor? {
    val lower = line.lowercase(Locale.ROOT)
    if (INSTRUCTION_STARTER_PREFIXES.any { lower.startsWith(it) }) {
      return null
    }
    if (
      lower.contains("more than") ||
        lower.contains("do not ") ||
        lower.startsWith("each ") ||
        lower.startsWith("contains ")
    ) {
      return null
    }

    val stripped = line.replace(LEADING_ITEM_PREFIX_REGEX, "").trim()
    val match = STRENGTH_REGEX.find(stripped) ?: return null
    val rawAmount = match.groupValues[1]
    val rawUnit = match.groupValues[2]
    val dosage = normalizeDosageToken(rawAmount, rawUnit, region)

    val beforeStrength =
      stripped
        .substring(0, match.range.first)
        .replace(TRAILING_FORM_WORDS_REGEX, "")
        .trim(' ', '-', ',', ':', '(', ')', '•')

    val candidateName =
      when {
        isValidDrugNameCandidate(beforeStrength) -> formatMedicationTitle(beforeStrength)
        previousHeading != null && isValidDrugNameCandidate(previousHeading) ->
          formatMedicationTitle(previousHeading)
        else -> null
      } ?: return null

    return DrugAnchor(name = candidateName, dosage = dosage)
  }

  private fun buildDraftFromSegment(
    index: Int,
    segment: MedicationSegment,
    region: AppRegion,
    isSupplementFlavor: Boolean = false,
  ): ScannedMedicationDraft {
    val combinedText = segment.lines.joinToString(" ")
    val textWithoutDates = combinedText.replace(DATE_STAMP_REGEX, " ")
    val iconType = inferIconType(combinedText, isSupplementFlavor = isSupplementFlavor)
    val isInhaler = !isSupplementFlavor && iconType == MedicationIconType.INHALER

    val defaultStock =
      if (isInhaler) {
        ScannedMedicationDraft.DEFAULT_INHALER_CANISTER_STOCK
      } else if (isSupplementFlavor) {
        region.supplementContainerPresets.firstOrNull() ?: 60
      } else {
        region.tabletRestockPresets.firstOrNull() ?: ScannedMedicationDraft.DEFAULT_PACK_STOCK
      }
    val lowStockThreshold =
      if (isInhaler) {
        ScannedMedicationDraft.DEFAULT_INHALER_LOW_STOCK_THRESHOLD
      } else {
        ScannedMedicationDraft.DEFAULT_LOW_STOCK_THRESHOLD
      }

    val extractedPackOrCanisterQty = extractPackOrCanisterQuantity(textWithoutDates, isInhaler)
    val hasExplicitExtractedStock = extractedPackOrCanisterQty != null && extractedPackOrCanisterQty > 0
    val stockCount = extractedPackOrCanisterQty ?: defaultStock
    val euDashSchedule = parseEuDashSchedule(textWithoutDates)
    val unitsPerDose =
      extractUnitsPerDose(
        text = textWithoutDates,
        isInhaler = isInhaler,
        euDashFallbackUnits = euDashSchedule?.maxSlotUnits,
      )
    val isPrn = PRN_KEYWORD_REGEX.containsMatchIn(combinedText)

    val intervalRangeMatch = INTERVAL_RANGE_HOURS_REGEX.find(combinedText)
    val singleIntervalMatch = SINGLE_INTERVAL_HOURS_REGEX.find(combinedText)
    val parsedIntervalHours =
      when {
        intervalRangeMatch != null -> {
          intervalRangeMatch.groupValues[1].toIntOrNull()
            ?: intervalRangeMatch.groupValues[3].toIntOrNull()
            ?: 0
        }
        singleIntervalMatch != null -> {
          singleIntervalMatch.groupValues[1].toIntOrNull()
            ?: singleIntervalMatch.groupValues[2].toIntOrNull()
            ?: 0
        }
        else -> 0
      }

    val minIntervalHours = if (isPrn) parsedIntervalHours.toFloat() else 0f
    val maxDailyDoses =
      if (isPrn && !isSupplementFlavor) {
        extractMaxDailyDoses(combinedText = combinedText, unitsPerDose = unitsPerDose)
      } else {
        0
      }

    val scheduleTimes =
      if (isPrn) {
        emptyList()
      } else {
        euDashSchedule?.times
          ?: inferDailyScheduleTimes(
            combinedText = combinedText,
            intervalHours = parsedIntervalHours,
          )
      }

    val instructionNote =
      extractInstructionNotes(
        combinedText = combinedText,
        unitsPerDose = unitsPerDose,
        iconType = iconType,
      )

    return ScannedMedicationDraft(
      id = "scan_${index}_${segment.drugName.lowercase(Locale.ROOT)}",
      name = segment.drugName,
      dosage = segment.dosage,
      pillsPerDose = unitsPerDose,
      unitsPerDose = unitsPerDose,
      iconType = iconType,
      stockCount = stockCount,
      lowStockThreshold = lowStockThreshold,
      isPrn = isPrn,
      scheduleTimes = scheduleTimes,
      minIntervalHours = minIntervalHours,
      maxDailyDoses = maxDailyDoses,
      instructionNote = instructionNote,
      sourceSnippet = combinedText,
      trackStock = hasExplicitExtractedStock,
    )
  }

  private fun inferIconType(
    text: String,
    isSupplementFlavor: Boolean = false,
  ): MedicationIconType {
    val lower = text.lowercase(Locale.ROOT)
    if (isSupplementFlavor) {
      return when {
        Regex("""\b(?:softgels?|gelcaps?|omega)\b""").containsMatchIn(lower) ->
          MedicationIconType.SOFTGEL
        Regex("""\b(?:scoops?|powder|creatine|electrolytes?|whey|collagen)\b""").containsMatchIn(lower) ->
          MedicationIconType.POWDER_SCOOP
        Regex("""\b(?:gummy|gummies|chewables?)\b""").containsMatchIn(lower) ->
          MedicationIconType.GUMMY
        Regex("""\b(?:drops?|tincture|liquid|sublingual)\b""").containsMatchIn(lower) ->
          MedicationIconType.LIQUID_DROPS
        Regex(
          """\b(?:tablets?|tabs?|caplets?|filmtabletten|tabletten|comprim[ée]s?|comprimidos?|compresse)\b""",
        ).containsMatchIn(lower) -> MedicationIconType.TABLET
        else -> MedicationIconType.CAPSULE
      }
    }
    return when {
      INHALER_KEYWORD_REGEX.containsMatchIn(lower) -> MedicationIconType.INHALER
      Regex("""\b(?:capsules?|caps?|hartkapseln|kapseln|g[ée]lules?|c[áa]psulas?)\b""")
        .containsMatchIn(lower) -> MedicationIconType.CAPSULE
      Regex(
        """\b(?:tablets?|tabs?|dispersible|orodispersible|caplets?|filmtabletten|tabletten|comprim[ée]s?|comprimidos?|compresse)\b""",
      ).containsMatchIn(lower) -> MedicationIconType.TABLET
      else -> MedicationIconType.ROUND_PILL
    }
  }

  private fun extractPackOrCanisterQuantity(
    text: String,
    isInhaler: Boolean,
  ): Int? {
    if (isInhaler) {
      val canisterMatches =
        INHALER_CANISTER_COUNT_REGEX.findAll(text)
          .mapNotNull { it.groupValues[1].toIntOrNull() }
          .filter { it in 28..400 }
          .toList()
      if (canisterMatches.isNotEmpty()) {
        return canisterMatches.last()
      }
    }

    EXPLICIT_QTY_REGEX.findAll(text).forEach { match ->
      val qtyStr = match.groupValues[1].ifEmpty { match.groupValues[2] }
      val qty = qtyStr.toIntOrNull()
      if (qty != null && qty in 1..1000) {
        // On US inhaler boxes "Qty: 1" means 1 inhaler canister (200 actuations), whereas >= 14 is pill/puff count
        if (!isInhaler || qty >= 28) {
          return qty
        }
      }
    }

    val candidates =
      PACK_COUNT_WITH_FORM_REGEX.findAll(text)
        .mapNotNull { it.groupValues[1].toIntOrNull() }
        .filter { it in 7..1000 }
        .toList()
    return candidates.lastOrNull()
  }

  private fun extractUnitsPerDose(
    text: String,
    isInhaler: Boolean,
    euDashFallbackUnits: Int?,
  ): Int {
    if (isInhaler) {
      INHALER_PUFFS_DOSE_REGEX.find(text)?.let { match ->
        val upperOrSingleToken = match.groupValues[2].ifEmpty { match.groupValues[1] }
        wordOrDigitsToInt(upperOrSingleToken)?.let { return it.coerceIn(1, 6) }
      }
      if (euDashFallbackUnits != null && euDashFallbackUnits in 1..6) {
        return euDashFallbackUnits
      }
      return if (SINGLE_PUFF_DPI_REGEX.containsMatchIn(text)) 1 else 2
    }

    val match = TAKE_DOSE_COUNT_REGEX.find(text)
    if (match != null) {
      val token =
        match.groupValues[2].ifEmpty {
          match.groupValues[1].ifEmpty { match.groupValues[3] }
        }
      wordOrDigitsToInt(token)?.let { return it.coerceIn(1, 6) }
    }
    if (euDashFallbackUnits != null && euDashFallbackUnits in 1..6) {
      return euDashFallbackUnits
    }
    return 1
  }

  private fun parseEuDashSchedule(textWithoutDates: String): EuDashSchedule? {
    val match = EU_DASH_SCHEDULE_REGEX.find(textWithoutDates) ?: return null
    val morning = match.groupValues[1].toIntOrNull() ?: 0
    val noon = match.groupValues[2].toIntOrNull() ?: 0
    val evening = match.groupValues[3].toIntOrNull() ?: 0
    val nightOpt = match.groupValues.getOrNull(4)?.takeIf { it.isNotEmpty() }?.toIntOrNull()
    val slots =
      if (nightOpt != null) {
        listOf(
          morning to "08:00",
          noon to "12:00",
          evening to "16:00",
          nightOpt to "21:00",
        )
      } else {
        // Classic 3-part M-N-E: if only the 3rd slot is active ("0-0-1"), schedule at bedtime 21:00
        if (morning == 0 && noon == 0 && evening > 0) {
          listOf(evening to "21:00")
        } else {
          listOf(
            morning to "08:00",
            noon to "14:00",
            evening to "20:00",
          )
        }
      }

    val activeSlots = slots.filter { it.first > 0 }
    if (activeSlots.isEmpty()) return null
    val maxUnits = activeSlots.maxOf { it.first }
    return EuDashSchedule(
      times = activeSlots.map { it.second },
      maxSlotUnits = maxUnits,
    )
  }

  private fun extractMaxDailyDoses(
    combinedText: String,
    unitsPerDose: Int,
  ): Int {
    MAX_DOSES_24H_REGEX.find(combinedText)?.let { match ->
      val doses = wordOrDigitsToInt(match.groupValues[1])
      if (doses != null && doses in 1..12) {
        return doses
      }
    }

    MAX_UNITS_24H_REGEX.find(combinedText)?.let { match ->
      val maxUnits = wordOrDigitsToInt(match.groupValues[1])
      if (maxUnits != null && maxUnits >= 1) {
        return (maxUnits / unitsPerDose.coerceAtLeast(1)).coerceIn(1, 12)
      }
    }

    return 0
  }

  private fun inferDailyScheduleTimes(
    combinedText: String,
    intervalHours: Int,
  ): List<String> {
    return when {
      FOUR_TIMES_DAILY_REGEX.containsMatchIn(combinedText) || intervalHours == 6 ->
        listOf("08:00", "12:00", "16:00", "20:00")
      THREE_TIMES_DAILY_REGEX.containsMatchIn(combinedText) || intervalHours == 8 ->
        listOf("08:00", "14:00", "20:00")
      TWICE_DAILY_REGEX.containsMatchIn(combinedText) || intervalHours == 12 ->
        listOf("08:00", "20:00")
      NIGHT_BEDTIME_REGEX.containsMatchIn(combinedText) ->
        listOf("21:00")
      else ->
        listOf("08:00")
    }
  }

  private fun extractInstructionNotes(
    combinedText: String,
    unitsPerDose: Int,
    iconType: MedicationIconType,
  ): String {
    val lower = combinedText.lowercase(Locale.ROOT)
    val notes = mutableListOf<String>()

    if (iconType == MedicationIconType.INHALER) {
      if (lower.contains("shake well") || lower.contains("shake before")) {
        notes.add("Shake well before use")
      }
      if (
        lower.contains("rinse mouth") ||
          lower.contains("rinse your mouth") ||
          lower.contains("rinse out mouth") ||
          lower.contains("rinse with water")
      ) {
        notes.add("Rinse mouth after use")
      }
      if (lower.contains("spacer") || lower.contains("aerochamber")) {
        notes.add("Use with spacer")
      }
      if (
        lower.contains("breathe in slowly") ||
          lower.contains("inhale slowly") ||
          lower.contains("hold breath") ||
          lower.contains("hold your breath")
      ) {
        notes.add("Breathe in slowly & hold")
      }
      return notes.distinct().joinToString(", ")
    }

    if (unitsPerDose >= 2) {
      val unitNoun = if (iconType == MedicationIconType.CAPSULE) "capsules" else "tablets"
      notes.add("Take $unitsPerDose $unitNoun")
    }

    when {
      lower.contains("with or after food") ||
        lower.contains("with food") ||
        lower.contains("with meals") ||
        lower.contains("with a meal") -> notes.add("With food")
      lower.contains("after meals") ||
        lower.contains("after food") ||
        lower.contains("after a meal") -> notes.add("After meals")
    }

    if (
      lower.contains("empty stomach") ||
        lower.contains("before food") ||
        lower.contains("before meals")
    ) {
      notes.add("Empty stomach")
    }

    if (lower.contains("plenty of water") || lower.contains("glass of water")) {
      notes.add("Plenty of water")
    }

    if (
      lower.contains("drowsiness") ||
        lower.contains("sleepy") ||
        lower.contains("drowsy")
    ) {
      notes.add("May cause drowsiness")
    }

    return notes.distinct().joinToString(", ")
  }

  private fun isObviousNoiseLine(line: String): Boolean {
    val lower = line.lowercase(Locale.ROOT)
    if (NOISE_LINE_FRAGMENTS.any { lower.contains(it) }) return true
    if (UK_POSTCODE_REGEX.containsMatchIn(line)) return true
    if (
      NDC_CODE_REGEX.matches(line.trim()) ||
        (lower.startsWith("ndc") && !STRENGTH_REGEX.containsMatchIn(scrubPharmacyMetadataCodes(line)))
    ) {
      return true
    }
    if (
      (lower.startsWith("rx#") || lower.startsWith("rx #") || lower.startsWith("refills:")) &&
        !STRENGTH_REGEX.containsMatchIn(scrubPharmacyMetadataCodes(line))
    ) {
      return true
    }
    if (DATE_STAMP_REGEX.containsMatchIn(line) && !STRENGTH_REGEX.containsMatchIn(line)) return true
    if (PHONE_NUMBER_REGEX.containsMatchIn(line)) return true
    if (
      Regex("""^(?:mr|mrs|miss|ms|dr)\s+[a-z]""", RegexOption.IGNORE_CASE).containsMatchIn(line) &&
        !STRENGTH_REGEX.containsMatchIn(line)
    ) {
      return true
    }
    if (
      Regex("""\b(?:high\s+street|high\s+st|station\s+road|church\s+street|london\s+road|main\s+st)\b""", RegexOption.IGNORE_CASE)
        .containsMatchIn(line)
    ) {
      return true
    }
    return false
  }

  private fun looksLikeStandaloneBrandOrDrugHeading(line: String): Boolean {
    if (line.length !in 3..42) return false
    val lower = line.lowercase(Locale.ROOT)
    if (INSTRUCTION_STARTER_PREFIXES.any { lower.startsWith(it) }) return false
    if (line.any { it.isDigit() }) return false
    val lettersCount = line.count { it.isLetter() }
    return lettersCount >= 3 && lettersCount >= (line.length * 0.7f)
  }

  private fun isValidDrugNameCandidate(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.length !in 3..60) return false
    val letterCount = trimmed.count { it.isLetter() }
    if (letterCount < 3) return false
    val lower = trimmed.lowercase(Locale.ROOT)
    if (INSTRUCTION_STARTER_PREFIXES.any { lower.startsWith(it) }) return false
    if (
      lower in setOf(
        "tablet", "tablets", "capsule", "capsules", "inhaler", "inhalers", "oral", "dose", "pack",
      )
    ) {
      return false
    }
    return true
  }

  private fun normalizeDosageToken(
    amount: String,
    unit: String,
    region: AppRegion,
  ): String {
    val cleanAmount =
      if (region == AppRegion.EU) {
        amount.replace(" ", "")
      } else {
        amount.replace(" ", "").replace(',', '.')
      }
    val lowerUnit = unit.lowercase(Locale.ROOT).replace('μ', 'µ')
    val normalizedUnit =
      when {
        lowerUnit == "microgram" ||
          lowerUnit == "micrograms" ||
          lowerUnit == "mcg" ||
          lowerUnit == "µg" ||
          lowerUnit.startsWith("mcg/") ||
          lowerUnit.startsWith("µg/") -> {
          if (lowerUnit.endsWith("/ml")) {
            "${region.microgramSymbol}/ml"
          } else {
            region.microgramSymbol
          }
        }
        lowerUnit == "iu" -> "IU"
        else -> lowerUnit
      }
    return "$cleanAmount$normalizedUnit"
  }

  private fun formatMedicationTitle(raw: String): String {
    val cleaned =
      raw
        .replace(LEADING_ITEM_PREFIX_REGEX, "")
        .replace(TRAILING_FORM_WORDS_REGEX, "")
        .trim(' ', '-', ',', ':', '.', '(', ')')
    if (cleaned.isEmpty()) return ""
    return cleaned
      .split(Regex("""\s+"""))
      .joinToString(" ") { word ->
        val upperWord = word.uppercase(Locale.ROOT)
        if (upperWord == "HFA") {
          "HFA"
        } else {
          word.split("-").joinToString("-") { part ->
            if (part.length <= 1) {
              part.uppercase(Locale.ROOT)
            } else {
              part.lowercase(Locale.ROOT).replaceFirstChar { ch ->
                ch.titlecase(Locale.ROOT)
              }
            }
          }
        }
      }
  }

  private fun wordOrDigitsToInt(token: String): Int? {
    val normalized = token.trim().lowercase(Locale.ROOT)
    normalized.toIntOrNull()?.let { return it }
    return when (normalized) {
      "one" -> 1
      "two" -> 2
      "three" -> 3
      "four" -> 4
      "five" -> 5
      "six" -> 6
      "eight" -> 8
      "ten" -> 10
      "twelve" -> 12
      else -> null
    }
  }

  private fun normalizeWhitespace(input: String): String =
    input.replace(Regex("""\s+"""), " ").trim()
}
