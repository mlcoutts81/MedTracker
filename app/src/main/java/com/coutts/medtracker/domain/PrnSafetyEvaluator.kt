package com.coutts.medtracker.domain

import com.coutts.medtracker.data.local.DoseLogDao
import com.coutts.medtracker.data.model.DoseLogEntity
import com.coutts.medtracker.data.model.DoseStatus
import com.coutts.medtracker.data.model.Medication
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class PrnSafetyStatus(
  val isSafeToTake: Boolean,
  val lastTakenMillis: Long?,
  val nextSafeTimeMillis: Long?,
  val remainingCooldownMillis: Long,
  val dosesTakenLast24h: Int,
  val isDailyLimitReached: Boolean,
  val dailyLimitResetMillis: Long? = null,
) {
  val isCooldownActive: Boolean
    get() = remainingCooldownMillis > 0L

  /**
   * Returns the earliest epoch millis when BOTH minimum interval cooldown and any 24h rolling
   * cap will be cleared, or null if already safe to take.
   */
  val effectiveReadyTimeMillis: Long?
    get() {
      val candidates =
        listOfNotNull(
          nextSafeTimeMillis?.takeIf { isCooldownActive },
          dailyLimitResetMillis?.takeIf { isDailyLimitReached },
        )
      return candidates.maxOrNull()
    }
}

object PrnSafetyEvaluator {
  const val TWENTY_FOUR_HOURS_MILLIS: Long = 24L * 3_600_000L
  private val HH_MM_24H_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", Locale.US)

  /**
   * Queries DoseLog for all TAKEN records for [medication] within the past 24 hours
   * (or longer if minIntervalHours > 24h), ordered newest first, and computes [PrnSafetyStatus].
   */
  suspend fun evaluate(
    doseLogDao: DoseLogDao,
    medication: Medication,
    nowMillis: Long = System.currentTimeMillis(),
  ): PrnSafetyStatus {
    val intervalMillis = (medication.minIntervalHours.coerceAtLeast(0f) * 3_600_000f).toLong()
    val lookbackWindow = maxOf(TWENTY_FOUR_HOURS_MILLIS, intervalMillis)
    val cutoffMillis = nowMillis - lookbackWindow
    val takenLogsNewestFirst =
      doseLogDao.getTakenLogsForMedSince(
        medicationId = medication.id,
        cutoffEpochMillis = cutoffMillis,
      )
    return evaluateFromLogs(
      medication = medication,
      takenLogsNewestFirst = takenLogsNewestFirst,
      nowMillis = nowMillis,
    )
  }

  /**
   * Pure evaluator operating on pre-fetched logs (ordered newest first or arbitrary order).
   */
  fun evaluateFromLogs(
    medication: Medication,
    takenLogsNewestFirst: List<DoseLogEntity>,
    nowMillis: Long = System.currentTimeMillis(),
  ): PrnSafetyStatus {
    val sortedTaken =
      takenLogsNewestFirst
        .filter { it.medicationId == medication.id && it.status == DoseStatus.TAKEN }
        .sortedByDescending { it.actionAtEpochMillis }

    val rolling24hCutoff = nowMillis - TWENTY_FOUR_HOURS_MILLIS
    val logsWithin24h = sortedTaken.filter { it.actionAtEpochMillis > rolling24hCutoff }
    val dosesTakenLast24h = logsWithin24h.size

    val lastTakenMillis = sortedTaken.firstOrNull()?.actionAtEpochMillis
    val intervalMillis = (medication.minIntervalHours.coerceAtLeast(0f) * 3_600_000L).toLong()

    val nextSafeTimeMillis =
      if (lastTakenMillis != null && medication.minIntervalHours > 0f) {
        lastTakenMillis + intervalMillis
      } else {
        null
      }

    val remainingCooldownMillis =
      if (nextSafeTimeMillis != null) {
        (nextSafeTimeMillis - nowMillis).coerceAtLeast(0L)
      } else {
        0L
      }

    val isDailyLimitReached =
      medication.maxDailyDoses > 0 && dosesTakenLast24h >= medication.maxDailyDoses

    val dailyLimitResetMillis =
      if (isDailyLimitReached && logsWithin24h.size >= medication.maxDailyDoses) {
        // The oldest dose among the most recent `maxDailyDoses` doses ages out 24h after it was taken
        val blockingOldestDose = logsWithin24h[medication.maxDailyDoses - 1]
        blockingOldestDose.actionAtEpochMillis + TWENTY_FOUR_HOURS_MILLIS
      } else {
        null
      }

    val isSafeToTake = (remainingCooldownMillis == 0L) && !isDailyLimitReached

    return PrnSafetyStatus(
      isSafeToTake = isSafeToTake,
      lastTakenMillis = lastTakenMillis,
      nextSafeTimeMillis = nextSafeTimeMillis,
      remainingCooldownMillis = remainingCooldownMillis,
      dosesTakenLast24h = dosesTakenLast24h,
      isDailyLimitReached = isDailyLimitReached,
      dailyLimitResetMillis = dailyLimitResetMillis,
    )
  }

  fun formatDurationHoursMinutes(durationMillis: Long): String {
    val totalMinutes = ((durationMillis.coerceAtLeast(0L) + 59_999L) / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
      hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
      hours > 0L -> "${hours}h"
      else -> "${minutes}m"
    }
  }

  fun formatElapsedAgo(
    lastTakenMillis: Long,
    nowMillis: Long,
  ): String {
    val elapsedMillis = (nowMillis - lastTakenMillis).coerceAtLeast(0L)
    val totalMinutes = elapsedMillis / 60_000L
    if (totalMinutes < 1L) return "just now"
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
      hours > 0L && minutes > 0L -> "${hours}h ${minutes}m ago"
      hours > 0L -> "${hours}h ago"
      else -> "${minutes}m ago"
    }
  }

  fun formatClockTime24h(
    epochMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): String {
    return Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(HH_MM_24H_FORMATTER)
  }

  fun formatHoursClean(hours: Float): String {
    return if (hours % 1f == 0f) {
      "${hours.toInt()}h"
    } else {
      "${hours}h"
    }
  }
}
