package com.coutts.medtracker.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.MedTrackerApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles the 'Restock +30' action button on low-stock refill notifications from the background,
 * incrementing stockCount in Room and dismissing the refill alert.
 */
class RefillActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    if (intent?.action != ACTION_RESTOCK_MEDICATION) return

    val medicationId = intent.getLongExtra(EXTRA_MEDICATION_ID, -1L)
    if (medicationId <= 0L) return

    val restockAmount =
      intent.getIntExtra(
        EXTRA_RESTOCK_AMOUNT,
        RefillAlertManager.DEFAULT_QUICK_RESTOCK_COUNT,
      ).coerceAtLeast(1)

    val notificationId =
      intent.getIntExtra(
        EXTRA_NOTIFICATION_ID,
        RefillAlertManager.notificationIdForMedication(medicationId),
      )

    val app = context.applicationContext as? MedTrackerApplication ?: return
    val container = app.container
    val pendingResult = goAsync()

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        container.repository.refillMedication(
          medicationId = medicationId,
          addedPills = restockAmount,
        )
        container.refillAlertManager.cancelByNotificationId(notificationId)
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    val ACTION_RESTOCK_MEDICATION: String = "${BuildConfig.APPLICATION_ID}.action.RESTOCK_MEDICATION"
    const val EXTRA_MEDICATION_ID = "extra_medication_id"
    const val EXTRA_RESTOCK_AMOUNT = "extra_restock_amount"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
  }
}
