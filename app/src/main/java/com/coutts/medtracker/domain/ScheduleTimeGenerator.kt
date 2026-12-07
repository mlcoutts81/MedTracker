package com.coutts.medtracker.domain

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Generates and resizes daily medication reminder time lists ("HH:mm") for any count N in 1..12.
 */
object ScheduleTimeGenerator {
  const val MIN_TIMES_DAILY = 1
  const val MAX_TIMES_DAILY = 12

  private const val WAKING_START_MINUTES = 8 * 60 // 08:00
  private const val WAKING_END_MINUTES = 22 * 60 // 22:00
  private const val ROUNDING_STEP_MINUTES = 15

  fun clampTimesDaily(count: Int): Int = count.coerceIn(MIN_TIMES_DAILY, MAX_TIMES_DAILY)

  /**
   * Returns clean waking-hour defaults for [count] reminders per day:
   * - 1x: 08:00
   * - 2x: 08:00, 20:00
   * - 3x: 08:00, 14:00, 20:00
   * - 4x: 08:00, 12:00, 16:00, 20:00
   * - 5x+: Evenly spaced across 08:00..22:00 rounded to the nearest 15 minutes.
   */
  fun defaultTimesForCount(count: Int): List<String> {
    val n = clampTimesDaily(count)
    return when (n) {
      1 -> listOf("08:00")
      2 -> listOf("08:00", "20:00")
      3 -> listOf("08:00", "14:00", "20:00")
      4 -> listOf("08:00", "12:00", "16:00", "20:00")
      else -> generateEvenlySpacedWakingTimes(n)
    }
  }

  /**
   * Dynamically resizes [currentTimes] to match [targetCount] (clamped to 1..12):
   * - Decreasing N: trims from the end so earlier customized times are preserved.
   * - Increasing N when [currentTimes] matches untouched defaults (or is empty): populates the
   *   clean waking-hour defaults for [targetCount].
   * - Increasing N after user customization: preserves all existing customized times and appends
   *   non-duplicate waking-hour slots until size == [targetCount].
   */
  fun resizeScheduleTimes(
    currentTimes: List<String>,
    targetCount: Int,
  ): List<String> {
    val n = clampTimesDaily(targetCount)
    if (currentTimes.isEmpty()) {
      return defaultTimesForCount(n)
    }
    if (n == currentTimes.size) {
      return currentTimes
    }
    if (n < currentTimes.size) {
      return currentTimes.take(n)
    }

    // Increasing N: if the user hasn't customized away from the standard preset for current size,
    // switch cleanly to the standard waking-hour distribution for N.
    if (currentTimes == defaultTimesForCount(currentTimes.size)) {
      return defaultTimesForCount(n)
    }

    // Preserve customized times and fill additional slots from waking-hour defaults
    val result = currentTimes.toMutableList()
    val candidateDefaults = defaultTimesForCount(n)
    for (candidate in candidateDefaults) {
      if (result.size >= n) break
      if (candidate !in result) {
        result.add(candidate)
      }
    }

    // Fallback: step by 15-minute increments starting from 08:00 if any slot collided
    var fallbackMinute = WAKING_START_MINUTES
    while (result.size < n && fallbackMinute <= 23 * 60 + 45) {
      val formatted = minutesToTime24h(fallbackMinute)
      if (formatted !in result) {
        result.add(formatted)
      }
      fallbackMinute += ROUNDING_STEP_MINUTES
    }

    return result.take(n)
  }

  private fun generateEvenlySpacedWakingTimes(count: Int): List<String> {
    val spanMinutes = (WAKING_END_MINUTES - WAKING_START_MINUTES).toDouble()
    val usedMinutes = mutableSetOf<Int>()
    val result = mutableListOf<String>()

    for (index in 0 until count) {
      val rawMinutes = WAKING_START_MINUTES + (spanMinutes * index) / (count - 1)
      var rounded =
        ((rawMinutes / ROUNDING_STEP_MINUTES).roundToInt() * ROUNDING_STEP_MINUTES)
          .coerceIn(0, 23 * 60 + 45)
      while (rounded in usedMinutes && rounded + ROUNDING_STEP_MINUTES <= 23 * 60 + 45) {
        rounded += ROUNDING_STEP_MINUTES
      }
      usedMinutes.add(rounded)
      result.add(minutesToTime24h(rounded))
    }

    return result.sorted()
  }

  private fun minutesToTime24h(totalMinutes: Int): String {
    val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
    val hour = clamped / 60
    val minute = clamped % 60
    return String.format(Locale.US, "%02d:%02d", hour, minute)
  }
}
