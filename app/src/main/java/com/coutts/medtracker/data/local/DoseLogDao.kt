package com.coutts.medtracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.coutts.medtracker.data.model.DoseLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DoseLogDao {
  @Query("SELECT * FROM dose_logs WHERE scheduledDate = :scheduledDate ORDER BY scheduledTime ASC")
  fun observeLogsForDate(scheduledDate: String): Flow<List<DoseLogEntity>>

  @Query(
    """
    SELECT * FROM dose_logs
    WHERE scheduledDate >= :startDateInclusive
      AND scheduledDate <= :endDateInclusive
    ORDER BY scheduledDate ASC, scheduledTime ASC
    """,
  )
  fun observeLogsForDateRange(
    startDateInclusive: String,
    endDateInclusive: String,
  ): Flow<List<DoseLogEntity>>

  @Query("SELECT * FROM dose_logs WHERE scheduledDate = :scheduledDate ORDER BY scheduledTime ASC")
  suspend fun getLogsForDateOnce(scheduledDate: String): List<DoseLogEntity>

  @Query(
    """
    SELECT * FROM dose_logs
    WHERE status = 'TAKEN'
      AND actionAtEpochMillis >= :cutoffEpochMillis
    ORDER BY actionAtEpochMillis DESC
    """,
  )
  fun observeTakenLogsSince(cutoffEpochMillis: Long): Flow<List<DoseLogEntity>>

  @Query(
    """
    SELECT * FROM dose_logs
    WHERE medicationId = :medicationId
      AND status = 'TAKEN'
      AND actionAtEpochMillis >= :cutoffEpochMillis
    ORDER BY actionAtEpochMillis DESC
    """,
  )
  suspend fun getTakenLogsForMedSince(
    medicationId: Long,
    cutoffEpochMillis: Long,
  ): List<DoseLogEntity>

  @Query("SELECT * FROM dose_logs ORDER BY id ASC")
  suspend fun getAllLogsOnce(): List<DoseLogEntity>

  @Query(
    """
    SELECT * FROM dose_logs
    WHERE medicationId = :medicationId
      AND scheduledDate = :scheduledDate
      AND scheduledTime = :scheduledTime
    LIMIT 1
    """,
  )
  suspend fun getLogForDose(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  ): DoseLogEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDoseLog(log: DoseLogEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLogs(logs: List<DoseLogEntity>)

  @Query(
    """
    DELETE FROM dose_logs
    WHERE medicationId = :medicationId
      AND scheduledDate = :scheduledDate
      AND scheduledTime = :scheduledTime
    """,
  )
  suspend fun deleteLogForDose(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  )

  @Query("DELETE FROM dose_logs")
  suspend fun deleteAllLogs()
}
