package com.coutts.medtracker.shortcuts

import android.content.Context
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.Medication
import com.coutts.medtracker.ui.shortcuts.QuickShortcutPublisher
import java.util.Locale

fun interface ShortcutSyncContract {
  suspend fun syncShortcuts(medications: List<Medication>)
}

object DynamicShortcutHelper {
  const val CAPABILITY_CREATE_THING = "actions.intent.CREATE_THING"
  const val PARAM_THING_NAME = "thing.name"
  const val SHORTCUT_ID_PREFIX = "med_"

  /**
   * Publishes up to 4 Pixel Launcher shortcuts via [QuickShortcutPublisher]:
   * 1) Static `Log Next Due`
   * 2 & 3) Up to 2 active PRN / reliever inhaler 1-tap quick-log shortcuts
   * 4) `Scan Prescription` ML Kit OCR shortcut
   */
  suspend fun syncMedicationShortcuts(
    context: Context,
    medications: List<Medication>,
  ) {
    QuickShortcutPublisher.publishQuickShortcuts(
      context = context,
      medications = medications,
    )
  }

  /**
   * Pure prioritization helper: takes up to `maxCount - 1` active medications
   * (reserving 1 slot for the static `log_next_dose` shortcut), ordering scheduled
   * medications before PRN (`AS_NEEDED`) medications.
   */
  fun selectMedicationsForShortcuts(
    medications: List<Medication>,
    maxShortcutCountPerActivity: Int,
  ): List<Medication> {
    val allowedDynamicCount = (maxShortcutCountPerActivity - 1).coerceAtLeast(0)
    if (allowedDynamicCount == 0) return emptyList()

    return medications
      .filter { it.isActive && it.id > 0L && it.name.isNotBlank() }
      .sortedWith(
        compareBy<Medication> { it.frequencyType == FrequencyType.AS_NEEDED }
          .thenBy { it.scheduledTimes.firstOrNull() ?: "99:99" }
          .thenBy { it.name.lowercase(Locale.ROOT) },
      )
      .take(allowedDynamicCount)
  }
}
