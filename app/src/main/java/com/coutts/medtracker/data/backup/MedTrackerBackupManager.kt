package com.coutts.medtracker.data.backup

import android.content.ContentResolver
import android.net.Uri
import androidx.annotation.Keep
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.data.model.ALL_DAYS_MASK
import com.coutts.medtracker.data.model.DoseLogEntity
import com.coutts.medtracker.data.model.DoseStatus
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.data.model.PillColorPreset
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

@Keep
@Serializable
data class MedTrackerBackupPayload(
  val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
  val appName: String = if (BuildConfig.IS_SUPPLEMENT_FLAVOR) "SuppleTrack" else "MedTracker",
  val appVersion: String = BuildConfig.VERSION_NAME,
  val exportedAtEpochMillis: Long = 0L,
  val exportedAtIso: String = "",
  val medications: List<MedicationEntity> = emptyList(),
  val doseLogs: List<DoseLogEntity> = emptyList(),
) {
  companion object {
    const val CURRENT_SCHEMA_VERSION = 1
  }
}

@Keep
enum class ImportMode(val label: String, val description: String) {
  REPLACE_ALL(
    label = "Replace current data",
    description = "Clears current entries and logs before restoring the backup file.",
  ),
  MERGE(
    label = "Merge with existing data",
    description = "Keeps existing entries and adds all items from the backup file.",
  ),
  ;

  fun descriptionForFlavor(isSupplementFlavor: Boolean = BuildConfig.IS_SUPPLEMENT_FLAVOR): String {
    val noun = if (isSupplementFlavor) "supplements" else "medications"
    return when (this) {
      REPLACE_ALL -> "Clears current $noun and logs before restoring the backup file."
      MERGE -> "Keeps existing $noun and adds all entries from the backup file."
    }
  }
}

@Keep
data class ImportSummary(
  val medicationsImported: Int,
  val doseLogsImported: Int,
  val mode: ImportMode,
)

object MedTrackerBackupSerializer {
  val json: Json =
    Json {
      prettyPrint = true
      ignoreUnknownKeys = true
      encodeDefaults = true
    }

  fun suggestedBackupFileName(
    date: LocalDate = LocalDate.now(),
    isSupplementFlavor: Boolean = BuildConfig.IS_SUPPLEMENT_FLAVOR,
  ): String {
    val prefix = if (isSupplementFlavor) "suppletrack" else "medtracker"
    val canonicalIsoDate = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
    return "${prefix}_backup_${canonicalIsoDate}.json"
  }

  fun encodeBackup(
    medications: List<MedicationEntity>,
    doseLogs: List<DoseLogEntity>,
    exportedAtEpochMillis: Long = System.currentTimeMillis(),
    isSupplementFlavor: Boolean = BuildConfig.IS_SUPPLEMENT_FLAVOR,
    appVersion: String = BuildConfig.VERSION_NAME,
  ): String {
    val payload =
      MedTrackerBackupPayload(
        appName = if (isSupplementFlavor) "SuppleTrack" else "MedTracker",
        appVersion = appVersion,
        exportedAtEpochMillis = exportedAtEpochMillis,
        exportedAtIso = Instant.ofEpochMilli(exportedAtEpochMillis).toString(),
        medications = medications,
        doseLogs = doseLogs,
      )
    return json.encodeToString(MedTrackerBackupPayload.serializer(), payload)
  }

  /**
   * Decodes v1+ JSON backups exported by either MedTracker (`full` / `foss`) or SuppleTrack (`play`).
   *
   * - Accepts any `appName` / `packageName` header metadata and `schemaVersion >= 1`.
   * - Transparently accepts `"medications"`, `"supplements"`, `"items"`, or `"routines"` item arrays,
   *   and `"doseLogs"`, `"servingLogs"`, `"routineLogs"`, or `"logs"` log arrays.
   * - Maps clinical-only forms (`INHALER`, `ROUND_PILL`, injections, topicals) and 24h clinical PRN
   *   caps into safe non-clinical supplement values when [isSupplementFlavor] is `true`.
   */
  fun decodeBackup(
    rawJson: String,
    isSupplementFlavor: Boolean = BuildConfig.IS_SUPPLEMENT_FLAVOR,
  ): Result<MedTrackerBackupPayload> {
    return runCatching {
      val trimmed = rawJson.trim().removePrefix("\uFEFF")
      require(trimmed.isNotBlank()) { "Backup file is empty." }
      val rootElement = json.parseToJsonElement(trimmed)

      if (rootElement is JsonArray) {
        val listMedications =
          rootElement.mapIndexed { index, element ->
            val obj =
              element as? JsonObject
                ?: throw IllegalArgumentException("Invalid item entry at index $index.")
            val parsed = parseMedicationEntry(obj = obj, isSupplementFlavor = isSupplementFlavor)
            if (parsed.id == 0L) parsed.copy(id = -1_000_000L - index) else parsed
          }
        return@runCatching MedTrackerBackupPayload(
          schemaVersion = MedTrackerBackupPayload.CURRENT_SCHEMA_VERSION,
          appName = if (isSupplementFlavor) "SuppleTrack" else "MedTracker",
          appVersion = BuildConfig.VERSION_NAME,
          exportedAtEpochMillis = 0L,
          exportedAtIso = "",
          medications = listMedications,
          doseLogs = emptyList(),
        )
      }

      val rootObj =
        rootElement as? JsonObject
          ?: throw IllegalArgumentException("Unrecognized JSON backup structure.")

      val hasRecognizedKey =
        ITEM_ARRAY_KEYS.any { it in rootObj } ||
          LOG_ARRAY_KEYS.any { it in rootObj } ||
          "schemaVersion" in rootObj
      require(hasRecognizedKey) { "Unrecognized JSON backup structure." }

      val schemaVersion = rootObj.intField("schemaVersion") ?: MedTrackerBackupPayload.CURRENT_SCHEMA_VERSION
      require(schemaVersion >= 1) { "Unsupported backup schema version: $schemaVersion" }

      val appName =
        rootObj.stringField("appName")
          ?: if (isSupplementFlavor) "SuppleTrack" else "MedTracker"
      val appVersion =
        rootObj.stringField("appVersion")?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
      val exportedAtMillis = rootObj.longField("exportedAtEpochMillis") ?: 0L
      val exportedAtIso =
        rootObj.stringField("exportedAtIso")
          ?: if (exportedAtMillis > 0L) Instant.ofEpochMilli(exportedAtMillis).toString() else ""

      val rawItemsArray =
        ITEM_ARRAY_KEYS.firstNotNullOfOrNull { key -> rootObj[key] as? JsonArray } ?: JsonArray(emptyList())
      val rawLogsArray =
        LOG_ARRAY_KEYS.firstNotNullOfOrNull { key -> rootObj[key] as? JsonArray } ?: JsonArray(emptyList())

      val sanitizedMedications =
        rawItemsArray.mapIndexed { index, element ->
          val itemObj =
            element as? JsonObject
              ?: throw IllegalArgumentException("Invalid backup item at index $index.")
          val parsed =
            parseMedicationEntry(
              obj = itemObj,
              isSupplementFlavor = isSupplementFlavor,
            )
          if (parsed.id == 0L && index > 0) {
            parsed.copy(id = -1_000_000L - index)
          } else {
            parsed
          }
        }

      val sanitizedLogs =
        rawLogsArray.mapNotNull { element ->
          val logObj = element as? JsonObject ?: return@mapNotNull null
          parseDoseLogEntry(logObj)
        }

      MedTrackerBackupPayload(
        schemaVersion = schemaVersion,
        appName = appName,
        appVersion = appVersion,
        exportedAtEpochMillis = exportedAtMillis,
        exportedAtIso = exportedAtIso,
        medications = sanitizedMedications,
        doseLogs = sanitizedLogs,
      )
    }
  }

  private val ITEM_ARRAY_KEYS = listOf("medications", "supplements", "items", "routines")
  private val LOG_ARRAY_KEYS = listOf("doseLogs", "servingLogs", "routineLogs", "logs")

  private fun parseMedicationEntry(
    obj: JsonObject,
    isSupplementFlavor: Boolean,
  ): MedicationEntity {
    val name =
      (obj.stringField("name")
          ?: obj.stringField("supplementName")
          ?: obj.stringField("medicationName"))
        ?.trim()
        .orEmpty()
    require(name.isNotBlank()) { "Backup entry is missing a name." }

    val id = obj.longField("id") ?: 0L
    val dosage =
      (obj.stringField("dosage")
          ?: obj.stringField("strength")
          ?: obj.stringField("servingSize"))
        ?.trim()
        .orEmpty()

    val pillsPerDoseRaw =
      obj.intField("pillsPerDose")
        ?: obj.intField("unitsPerServing")
        ?: 1
    val unitsPerDoseRaw =
      obj.intField("unitsPerDose")
        ?: obj.intField("unitsPerServing")
        ?: pillsPerDoseRaw
    val syncedUnits =
      when {
        unitsPerDoseRaw > 1 -> unitsPerDoseRaw
        pillsPerDoseRaw > 1 -> pillsPerDoseRaw
        else -> unitsPerDoseRaw.coerceAtLeast(1)
      }

    val scheduledTimesCsv = resolveScheduledTimesCsv(obj)
    val frequencyType =
      resolveFrequencyType(
        raw = obj.stringField("frequencyType"),
        scheduledTimesCsv = scheduledTimesCsv,
      )

    val remainingCount =
      (obj.intField("remainingPillCount")
          ?: obj.intField("stockCount")
          ?: obj.intField("supplyCount")
          ?: 0)
        .coerceAtLeast(0)

    val threshold =
      (obj.intField("lowStockThreshold")
          ?: obj.intField("refillThreshold")
          ?: obj.intField("restockThreshold")
          ?: 5)
        .coerceAtLeast(0)

    val rawInstructions = obj.stringField("instructions")?.trim().orEmpty()
    val rawInstructionNote = obj.stringField("instructionNote")?.trim().orEmpty()
    val syncedNote = rawInstructionNote.ifEmpty { rawInstructions }

    val rawIcon = obj.stringField("iconType") ?: obj.stringField("formType")
    val normalizedIconType = normalizeIconTypeForFlavor(rawIcon, isSupplementFlavor)
    val normalizedColor = PillColorPreset.fromRawOrDefault(obj.stringField("pillColorName")).name

    val minIntervalHours = (obj.floatField("minIntervalHours") ?: 0f).coerceAtLeast(0f)
    val rawMaxDailyDoses = (obj.intField("maxDailyDoses") ?: 0).coerceAtLeast(0)
    // Strip clinical 24-hour overdose caps when importing into non-medical SuppleTrack flavor
    val maxDailyDoses = if (isSupplementFlavor) 0 else rawMaxDailyDoses

    val createdAtEpochMillis = obj.longField("createdAtEpochMillis") ?: 0L
    val createdAtMillis = obj.longField("createdAtMillis") ?: System.currentTimeMillis()

    return MedicationEntity(
      id = id,
      name = name,
      dosage = dosage,
      pillsPerDose = syncedUnits,
      frequencyType = frequencyType,
      scheduledTimesCsv = if (frequencyType == FrequencyType.AS_NEEDED) "" else scheduledTimesCsv,
      daysOfWeekMask = obj.intField("daysOfWeekMask") ?: ALL_DAYS_MASK,
      remainingPillCount = remainingCount,
      lowStockThreshold = threshold,
      instructions = syncedNote,
      isActive = obj.booleanField("isActive") ?: true,
      createdAtEpochMillis = createdAtEpochMillis,
      createdAtMillis = createdAtMillis,
      minIntervalHours = minIntervalHours,
      maxDailyDoses = maxDailyDoses,
      iconType = normalizedIconType.name,
      pillColorName = normalizedColor,
      instructionNote = syncedNote,
      unitsPerDose = syncedUnits,
      trackStock = obj.booleanField("trackStock") ?: true,
    )
  }

  private fun resolveScheduledTimesCsv(obj: JsonObject): String {
    obj.stringField("scheduledTimesCsv")?.let { return it.trim() }
    val scheduleElem = obj["scheduleTimes"]
    if (scheduleElem is JsonPrimitive && scheduleElem.isString) {
      return scheduleElem.content.replace(';', ',').trim()
    }
    if (scheduleElem is JsonArray) {
      return scheduleElem
        .mapNotNull { (it as? JsonPrimitive)?.content?.trim()?.takeIf(String::isNotEmpty) }
        .joinToString(",")
    }
    return "08:00"
  }

  private fun resolveFrequencyType(
    raw: String?,
    scheduledTimesCsv: String,
  ): FrequencyType {
    val normalized =
      raw?.trim()
        ?.uppercase(Locale.ROOT)
        ?.replace('-', '_')
        ?.replace(' ', '_')
        .orEmpty()
    return when (normalized) {
      "ONCE_DAILY", "DAILY" -> FrequencyType.ONCE_DAILY
      "TWICE_DAILY", "BID" -> FrequencyType.TWICE_DAILY
      "THREE_TIMES_DAILY", "TID", "MULTIPLE_DAILY" -> FrequencyType.THREE_TIMES_DAILY
      "SPECIFIC_DAYS", "CUSTOM_DAYS", "WEEKLY" -> FrequencyType.SPECIFIC_DAYS
      "AS_NEEDED", "PRN", "ANYTIME", "ANYTIME_POST_WORKOUT", "POST_WORKOUT" -> FrequencyType.AS_NEEDED
      else -> {
        val slots = scheduledTimesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        when {
          slots.isEmpty() -> FrequencyType.AS_NEEDED
          slots.size == 1 -> FrequencyType.ONCE_DAILY
          slots.size == 2 -> FrequencyType.TWICE_DAILY
          else -> FrequencyType.THREE_TIMES_DAILY
        }
      }
    }
  }

  fun normalizeIconTypeForFlavor(
    rawIcon: String?,
    isSupplementFlavor: Boolean,
  ): MedicationIconType {
    val cleaned =
      rawIcon?.trim()
        ?.uppercase(Locale.ROOT)
        ?.replace('-', '_')
        ?.replace(' ', '_')
    val mapped =
      when (cleaned) {
        "ORAL_SOLUTION", "SYRUP", "ELIXIR", "SPRAY", "NASAL_SPRAY" -> MedicationIconType.LIQUID_DROPS
        "SACHET", "GRANULES", "EFFERVESCENT_POWDER" -> MedicationIconType.POWDER_SCOOP
        else -> MedicationIconType.fromRawOrDefault(rawIcon)
      }
    if (!isSupplementFlavor) {
      return mapped
    }
    return when (mapped) {
      MedicationIconType.INHALER -> MedicationIconType.CAPSULE
      MedicationIconType.ROUND_PILL -> MedicationIconType.TABLET
      else -> mapped
    }
  }

  private fun parseDoseLogEntry(obj: JsonObject): DoseLogEntity? {
    val medId =
      obj.longField("medicationId")
        ?: obj.longField("supplementId")
        ?: obj.longField("itemId")
        ?: return null
    val scheduledDate = obj.stringField("scheduledDate")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val scheduledTime = obj.stringField("scheduledTime")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val scheduledEpochMillis = obj.longField("scheduledEpochMillis") ?: 0L
    val actionAtEpochMillis = obj.longField("actionAtEpochMillis") ?: scheduledEpochMillis
    val status = resolveDoseStatus(obj.stringField("status")) ?: return null
    val snoozedUntil = obj.longField("snoozedUntilEpochMillis")

    return DoseLogEntity(
      id = obj.longField("id") ?: 0L,
      medicationId = medId,
      scheduledDate = scheduledDate,
      scheduledTime = scheduledTime,
      scheduledEpochMillis = scheduledEpochMillis,
      status = status,
      actionAtEpochMillis = actionAtEpochMillis,
      snoozedUntilEpochMillis = snoozedUntil,
    )
  }

  private fun resolveDoseStatus(raw: String?): DoseStatus? {
    val normalized = raw?.trim()?.uppercase(Locale.ROOT) ?: return DoseStatus.TAKEN
    return when (normalized) {
      "TAKEN", "LOGGED", "COMPLETED" -> DoseStatus.TAKEN
      "SKIPPED" -> DoseStatus.SKIPPED
      "SNOOZED" -> DoseStatus.SNOOZED
      "PENDING" -> DoseStatus.PENDING
      else -> null
    }
  }

  private fun JsonObject.primitiveOrNull(key: String): JsonPrimitive? {
    val elem: JsonElement = this[key] ?: return null
    val prim = elem as? JsonPrimitive ?: return null
    if (!prim.isString && prim.content == "null") return null
    return prim
  }

  private fun JsonObject.stringField(key: String): String? = primitiveOrNull(key)?.content

  private fun JsonObject.intField(key: String): Int? = primitiveOrNull(key)?.intOrNull

  private fun JsonObject.longField(key: String): Long? = primitiveOrNull(key)?.longOrNull

  private fun JsonObject.floatField(key: String): Float? = primitiveOrNull(key)?.floatOrNull

  private fun JsonObject.booleanField(key: String): Boolean? = primitiveOrNull(key)?.booleanOrNull

  internal fun openTruncatedOutputStream(
    openWithMode: (String?) -> OutputStream?,
  ): OutputStream {
    val stream =
      runCatching { openWithMode("wt") }.getOrNull()
        ?: runCatching { openWithMode("w") }.getOrNull()
        ?: openWithMode(null)
        ?: throw IOException("Unable to open selected destination file for writing.")
    runCatching { (stream as? FileOutputStream)?.channel?.truncate(0L) }
    return stream
  }

  fun writeJsonToUri(
    contentResolver: ContentResolver,
    uri: Uri,
    jsonContent: String,
  ) {
    openTruncatedOutputStream { mode ->
      if (mode != null) {
        contentResolver.openOutputStream(uri, mode)
      } else {
        contentResolver.openOutputStream(uri)
      }
    }.use { rawStream ->
      rawStream.bufferedWriter(Charsets.UTF_8).apply {
        write(jsonContent)
        flush()
      }
    }
  }

  fun readJsonFromUri(
    contentResolver: ContentResolver,
    uri: Uri,
  ): String {
    val inputStream =
      contentResolver.openInputStream(uri)
        ?: throw IOException("Unable to open selected backup file for reading.")
    return inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
      reader.readText()
    }
  }
}
