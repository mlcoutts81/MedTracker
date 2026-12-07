package com.coutts.medtracker.data.csv

import android.content.ContentResolver
import android.net.Uri
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.data.model.ALL_DAYS_MASK
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.data.model.PillColorPreset
import java.io.FileOutputStream
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CsvParseResult(
  val validMedications: List<MedicationEntity>,
  val skippedRowsCount: Int,
)

data class CsvImportSummary(
  val importedCount: Int,
  val skippedCount: Int,
) {
  fun formatMessage(isSupplementFlavor: Boolean = BuildConfig.IS_SUPPLEMENT_FLAVOR): String {
    val medWord =
      if (isSupplementFlavor) {
        if (importedCount == 1) "supplement" else "supplements"
      } else {
        if (importedCount == 1) "medication" else "medications"
      }
    return if (skippedCount > 0) {
      val rowWord = if (skippedCount == 1) "row" else "rows"
      "Imported $importedCount $medWord, skipped $skippedCount invalid $rowWord"
    } else {
      "Imported $importedCount $medWord"
    }
  }
}

/**
 * Dependency-free RFC-4180 CSV parser and sample template generator for MedTracker.
 * Standard columns:
 * name,dosage,instructions,scheduleTimes,stockCount,refillThreshold,isAsNeeded[,minIntervalHours,maxDailyDoses,iconType,pillColorName,instructionNote,unitsPerDose]
 */
object MedicationCsvManager {

  val CSV_OPEN_DOCUMENT_MIME_TYPES: Array<String> =
    arrayOf(
      "text/csv",
      "text/comma-separated-values",
      "application/csv",
      "text/plain",
    )

  const val CSV_HEADER =
    "name,dosage,instructions,scheduleTimes,stockCount,refillThreshold,isAsNeeded,minIntervalHours,maxDailyDoses,iconType,pillColorName,instructionNote,unitsPerDose,trackStock"

  fun generateSampleTemplateCsv(
    isSupplementFlavor: Boolean = BuildConfig.IS_SUPPLEMENT_FLAVOR,
  ): String {
    val rows =
      if (isSupplementFlavor) {
        listOf(
          listOf(
            "Vitamin D3",
            "1000 IU",
            "With breakfast",
            "08:00",
            "60",
            "10",
            "false",
            "0",
            "0",
            MedicationIconType.CAPSULE.name,
            PillColorPreset.AMBER_YELLOW.name,
            "With breakfast",
            "1",
            "true",
          ),
          listOf(
            "Creatine Monohydrate",
            "5 g",
            "Post-workout with water",
            "",
            "60",
            "7",
            "true",
            "0",
            "0",
            MedicationIconType.POWDER_SCOOP.name,
            PillColorPreset.CLASSIC_WHITE.name,
            "Post-workout with water",
            "1",
            "true",
          ),
        )
      } else {
        listOf(
          listOf(
            "Lisinopril",
            "10 mg",
            "Plenty of water",
            "08:00;20:00",
            "30",
            "5",
            "false",
            "0",
            "0",
            MedicationIconType.ROUND_PILL.name,
            PillColorPreset.SKY_BLUE.name,
            "Plenty of water",
            "1",
            "true",
          ),
          listOf(
            "Ibuprofen",
            "200 mg",
            "With food",
            "",
            "24",
            "6",
            "true",
            "6",
            "4",
            MedicationIconType.CAPSULE.name,
            PillColorPreset.CORAL_RED.name,
            "With food",
            "1",
            "true",
          ),
        )
      }
    return buildString {
      appendLine(CSV_HEADER)
      rows.forEach { fields ->
        appendLine(fields.joinToString(",") { escapeCsvField(it) })
      }
    }
  }

  fun exportMedicationsToCsv(medications: List<MedicationEntity>): String {
    return buildString {
      appendLine(CSV_HEADER)
      medications.forEach { med ->
        val isAsNeeded = med.frequencyType == FrequencyType.AS_NEEDED
        val scheduleTimes = if (isAsNeeded) "" else med.scheduledTimes.joinToString(";")
        val minIntervalFormatted =
          if (med.minIntervalHours % 1f == 0f) {
            med.minIntervalHours.toInt().toString()
          } else {
            med.minIntervalHours.toString()
          }
        val note = med.effectiveInstructionNote
        val fields =
          listOf(
            med.name,
            med.dosage,
            note,
            scheduleTimes,
            med.stockCount.toString(),
            med.refillThreshold.toString(),
            isAsNeeded.toString(),
            minIntervalFormatted,
            med.maxDailyDoses.toString(),
            med.resolvedIconType.name,
            med.resolvedPillColor.name,
            note,
            med.effectiveUnitsPerDose.toString(),
            med.trackStock.toString(),
          )
        appendLine(fields.joinToString(",") { escapeCsvField(it) })
      }
    }
  }

  fun parseMedicationsCsv(
    rawCsv: String,
    nowMillis: Long = System.currentTimeMillis(),
  ): CsvParseResult {
    val cleaned = rawCsv.removePrefix("\uFEFF").trim()
    if (cleaned.isEmpty()) {
      return CsvParseResult(validMedications = emptyList(), skippedRowsCount = 0)
    }

    val allRows = parseRfc4180Rows(cleaned).filter { row -> row.any { it.isNotBlank() } }
    if (allRows.isEmpty()) {
      return CsvParseResult(validMedications = emptyList(), skippedRowsCount = 0)
    }

    val firstRowNormalized = allRows.first().map { it.trim().lowercase(Locale.ROOT) }
    val hasHeader =
      firstRowNormalized.contains("name") && firstRowNormalized.contains("dosage")

    val columnIndexMap: Map<String, Int> =
      if (hasHeader) {
        firstRowNormalized.withIndex().associate { (idx, col) -> col to idx }
      } else {
        mapOf(
          "name" to 0,
          "dosage" to 1,
          "instructions" to 2,
          "scheduletimes" to 3,
          "stockcount" to 4,
          "refillthreshold" to 5,
          "isasneeded" to 6,
          "minintervalhours" to 7,
          "maxdailydoses" to 8,
          "icontype" to 9,
          "pillcolorname" to 10,
          "instructionnote" to 11,
          "unitsperdose" to 12,
          "trackstock" to 13,
        )
      }

    val dataRows = if (hasHeader) allRows.drop(1) else allRows
    val validMedications = mutableListOf<MedicationEntity>()
    var skippedCount = 0

    for (row in dataRows) {
      val parsed = parseSingleRow(row, columnIndexMap, nowMillis)
      if (parsed != null) {
        validMedications.add(parsed)
      } else {
        skippedCount++
      }
    }

    return CsvParseResult(
      validMedications = validMedications,
      skippedRowsCount = skippedCount,
    )
  }

  private fun parseSingleRow(
    row: List<String>,
    columnIndexMap: Map<String, Int>,
    nowMillis: Long,
  ): MedicationEntity? {
    fun field(key: String): String {
      val idx = columnIndexMap[key] ?: return ""
      return row.getOrElse(idx) { "" }.trim()
    }

    val name = field("name")
    val dosage = field("dosage")
    if (name.isEmpty()) return null

    val rawInstructions = field("instructions")
    val rawInstructionNote = field("instructionnote")
    val resolvedNote = rawInstructionNote.ifEmpty { rawInstructions }
    val rawScheduleTimes = field("scheduletimes")
    val rawStockCount = field("stockcount")
    val rawRefillThreshold = field("refillthreshold")
    val rawIsAsNeeded = field("isasneeded")
    val rawMinIntervalHours = field("minintervalhours")
    val rawMaxDailyDoses = field("maxdailydoses")
    val rawUnitsPerDose = field("unitsperdose").ifEmpty { field("pillsperdose") }
    val rawTrackStock = field("trackstock")
    val resolvedIconType = MedicationIconType.fromRawOrDefault(field("icontype"))
    val resolvedPillColor = PillColorPreset.fromRawOrDefault(field("pillcolorname"))

    val stockCount =
      if (rawStockCount.isEmpty()) {
        0
      } else {
        rawStockCount.toIntOrNull()?.takeIf { it >= 0 } ?: return null
      }

    val trackStock: Boolean =
      when (rawTrackStock.lowercase(Locale.ROOT)) {
        "true", "1", "yes", "y" -> true
        "false", "0", "no", "n" -> false
        "" -> rawStockCount.isNotEmpty()
        else -> return null
      }

    val refillThreshold =
      if (rawRefillThreshold.isEmpty()) {
        if (resolvedIconType == MedicationIconType.INHALER) 20 else 5
      } else {
        rawRefillThreshold.toIntOrNull()?.takeIf { it >= 0 } ?: return null
      }

    val unitsPerDose =
      if (rawUnitsPerDose.isEmpty()) {
        1
      } else {
        rawUnitsPerDose.toIntOrNull()?.takeIf { it >= 1 } ?: return null
      }

    val isAsNeeded: Boolean =
      when (rawIsAsNeeded.lowercase(Locale.ROOT)) {
        "", "false", "0", "no", "n" -> false
        "true", "1", "yes", "y" -> true
        else -> return null
      }

    val minIntervalHours =
      if (rawMinIntervalHours.isEmpty()) {
        0f
      } else {
        rawMinIntervalHours.toFloatOrNull()?.takeIf { it >= 0f && it.isFinite() } ?: return null
      }

    val maxDailyDoses =
      if (rawMaxDailyDoses.isEmpty()) {
        0
      } else {
        rawMaxDailyDoses.toIntOrNull()?.takeIf { it >= 0 } ?: return null
      }

    if (isAsNeeded) {
      return MedicationEntity(
        name = name,
        dosage = dosage,
        pillsPerDose = unitsPerDose,
        unitsPerDose = unitsPerDose,
        frequencyType = FrequencyType.AS_NEEDED,
        scheduledTimesCsv = "",
        daysOfWeekMask = ALL_DAYS_MASK,
        remainingPillCount = stockCount,
        lowStockThreshold = refillThreshold,
        instructions = resolvedNote,
        isActive = true,
        createdAtEpochMillis = nowMillis,
        createdAtMillis = nowMillis,
        minIntervalHours = minIntervalHours,
        maxDailyDoses = maxDailyDoses,
        iconType = resolvedIconType.name,
        pillColorName = resolvedPillColor.name,
        instructionNote = resolvedNote,
        trackStock = trackStock,
      )
    }

    val normalizedTimes =
      if (rawScheduleTimes.isEmpty()) {
        return null
      } else {
        val tokens =
          rawScheduleTimes
            .split(";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null

        val parsedTokens = mutableListOf<String>()
        for (token in tokens) {
          val normalized = normalizeTimeToken(token) ?: return null
          parsedTokens.add(normalized)
        }
        parsedTokens.distinct().sorted()
      }

    val frequencyType =
      when (normalizedTimes.size) {
        1 -> FrequencyType.ONCE_DAILY
        2 -> FrequencyType.TWICE_DAILY
        else -> FrequencyType.THREE_TIMES_DAILY
      }

    return MedicationEntity(
      name = name,
      dosage = dosage,
      pillsPerDose = unitsPerDose,
      unitsPerDose = unitsPerDose,
      frequencyType = frequencyType,
      scheduledTimesCsv = normalizedTimes.joinToString(","),
      daysOfWeekMask = ALL_DAYS_MASK,
      remainingPillCount = stockCount,
      lowStockThreshold = refillThreshold,
      instructions = resolvedNote,
      isActive = true,
      createdAtEpochMillis = nowMillis,
      createdAtMillis = nowMillis,
      minIntervalHours = minIntervalHours,
      maxDailyDoses = maxDailyDoses,
      iconType = resolvedIconType.name,
      pillColorName = resolvedPillColor.name,
      instructionNote = resolvedNote,
      trackStock = trackStock,
    )
  }

  private fun normalizeTimeToken(token: String): String? {
    val parts = token.split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return String.format(Locale.US, "%02d:%02d", hour, minute)
  }

  fun escapeCsvField(value: String): String {
    val needsQuotes =
      value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
    if (!needsQuotes) return value
    val escaped = value.replace("\"", "\"\"")
    return "\"$escaped\""
  }

  fun parseRfc4180Rows(content: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var currentRow = mutableListOf<String>()
    val currentField = StringBuilder()
    var inQuotes = false
    var i = 0

    while (i < content.length) {
      val ch = content[i]
      if (inQuotes) {
        if (ch == '"') {
          if (i + 1 < content.length && content[i + 1] == '"') {
            currentField.append('"')
            i += 2
            continue
          } else {
            inQuotes = false
          }
        } else {
          currentField.append(ch)
        }
      } else {
        when (ch) {
          '"' -> inQuotes = true
          ',' -> {
            currentRow.add(currentField.toString())
            currentField.setLength(0)
          }
          '\r' -> {
            currentRow.add(currentField.toString())
            currentField.setLength(0)
            rows.add(currentRow)
            currentRow = mutableListOf()
            if (i + 1 < content.length && content[i + 1] == '\n') {
              i++
            }
          }
          '\n' -> {
            currentRow.add(currentField.toString())
            currentField.setLength(0)
            rows.add(currentRow)
            currentRow = mutableListOf()
          }
          else -> currentField.append(ch)
        }
      }
      i++
    }

    if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
      currentRow.add(currentField.toString())
      rows.add(currentRow)
    }

    return rows
  }

  fun suggestedExportFileName(
    date: LocalDate = LocalDate.now(),
    isSupplementFlavor: Boolean = BuildConfig.IS_SUPPLEMENT_FLAVOR,
  ): String {
    val canonicalIsoDate = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val base = if (isSupplementFlavor) "suppletrack_stack" else "medtracker_medications"
    return "${base}_${canonicalIsoDate}.csv"
  }

  fun suggestedTemplateFileName(
    isSupplementFlavor: Boolean = BuildConfig.IS_SUPPLEMENT_FLAVOR,
  ): String {
    val prefix = if (isSupplementFlavor) "suppletrack" else "medtracker"
    return "${prefix}_template.csv"
  }

  fun writeCsvToUri(
    contentResolver: ContentResolver,
    uri: Uri,
    csvContent: String,
  ) {
    val outputStream =
      runCatching { contentResolver.openOutputStream(uri, "wt") }.getOrNull()
        ?: runCatching { contentResolver.openOutputStream(uri, "w") }.getOrNull()
        ?: contentResolver.openOutputStream(uri)
        ?: throw IOException("Unable to open selected CSV destination file for writing.")
    outputStream.use { rawStream ->
      runCatching { (rawStream as? FileOutputStream)?.channel?.truncate(0L) }
      rawStream.bufferedWriter(Charsets.UTF_8).apply {
        write(csvContent)
        flush()
      }
    }
  }

  fun readCsvFromUri(
    contentResolver: ContentResolver,
    uri: Uri,
  ): String {
    val inputStream =
      contentResolver.openInputStream(uri)
        ?: throw IOException("Unable to open selected CSV file for reading.")
    return inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
      reader.readText()
    }
  }
}
