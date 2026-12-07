package com.coutts.medtracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.coutts.medtracker.data.model.MedicationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicationDao {
  @Query("SELECT * FROM medications ORDER BY isActive DESC, name COLLATE NOCASE ASC")
  fun observeAllMedications(): Flow<List<MedicationEntity>>

  @Query("SELECT * FROM medications WHERE isActive = 1 ORDER BY name COLLATE NOCASE ASC")
  fun observeActiveMedications(): Flow<List<MedicationEntity>>

  @Query("SELECT * FROM medications ORDER BY id ASC")
  suspend fun getAllMedicationsOnce(): List<MedicationEntity>

  @Query("SELECT * FROM medications WHERE isActive = 1 ORDER BY id ASC")
  suspend fun getActiveMedicationsOnce(): List<MedicationEntity>

  @Query("SELECT * FROM medications WHERE id = :id LIMIT 1")
  suspend fun getMedicationById(id: Long): MedicationEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertMedication(medication: MedicationEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertMedications(medications: List<MedicationEntity>): List<Long>

  @Update
  suspend fun updateMedication(medication: MedicationEntity)

  @Query("UPDATE medications SET remainingPillCount = :newCount WHERE id = :id")
  suspend fun updateRemainingPills(id: Long, newCount: Int)

  @Query("DELETE FROM medications WHERE id = :id")
  suspend fun deleteMedicationById(id: Long)

  @Query("DELETE FROM medications")
  suspend fun deleteAllMedications()
}
