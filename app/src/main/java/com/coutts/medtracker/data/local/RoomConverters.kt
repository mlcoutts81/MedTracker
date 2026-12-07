package com.coutts.medtracker.data.local

import androidx.room.TypeConverter
import com.coutts.medtracker.data.model.DoseStatus
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.MedicationIconType

class RoomConverters {
  @TypeConverter
  fun fromFrequencyType(value: FrequencyType): String = value.name

  @TypeConverter
  fun toFrequencyType(value: String): FrequencyType =
    runCatching { FrequencyType.valueOf(value) }.getOrDefault(FrequencyType.ONCE_DAILY)

  @TypeConverter
  fun fromDoseStatus(value: DoseStatus): String = value.name

  @TypeConverter
  fun toDoseStatus(value: String): DoseStatus =
    runCatching { DoseStatus.valueOf(value) }.getOrDefault(DoseStatus.PENDING)

  @TypeConverter
  fun fromMedicationIconType(value: MedicationIconType): String = value.name

  @TypeConverter
  fun toMedicationIconType(value: String): MedicationIconType =
    MedicationIconType.fromRawOrDefault(value)
}
