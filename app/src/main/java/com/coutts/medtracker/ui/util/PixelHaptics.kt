package com.coutts.medtracker.ui.util

import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Lightweight first-party Pixel tactile haptics helper backed by [android.view.View.performHapticFeedback].
 *
 * - [confirmDoseTaken]: crisp [HapticFeedbackConstants.CONFIRM] tick when a single dose or
 *   "Take All" time-slot batch is marked Taken.
 * - [rejectCooldownWarning]: distinct [HapticFeedbackConstants.REJECT] buzz when tapping a PRN
 *   medication during an active safety cooldown or 24h limit warning.
 * - [clockTick]: subtle [HapticFeedbackConstants.CLOCK_TICK] detent when stepping the
 *   `[ N ] times daily` counter or switching calendar months.
 */
@Immutable
class PixelHaptics(
  private val performFeedback: (Int) -> Unit,
) {
  fun confirmDoseTaken() {
    performFeedback(HapticFeedbackConstants.CONFIRM)
  }

  fun rejectCooldownWarning() {
    performFeedback(HapticFeedbackConstants.REJECT)
  }

  fun clockTick() {
    performFeedback(HapticFeedbackConstants.CLOCK_TICK)
  }

  fun contextClick() {
    performFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
  }
}

@Composable
fun rememberPixelHaptics(): PixelHaptics {
  val view = LocalView.current
  return remember(view) {
    PixelHaptics { feedbackConstant ->
      view.performHapticFeedback(feedbackConstant)
    }
  }
}
