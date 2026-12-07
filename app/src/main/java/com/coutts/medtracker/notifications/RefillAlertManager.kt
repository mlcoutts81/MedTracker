package com.coutts.medtracker.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.coutts.medtracker.MainActivity
import com.coutts.medtracker.R
import com.coutts.medtracker.data.model.Medication
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.settings.ThemePreferencesRepository
import com.coutts.medtracker.ui.util.ExternalLinkOpener

interface RefillAlertControllerContract {
  fun evaluateAndNotifyIfNeeded(
    updatedMedication: Medication,
    previousStock: Int,
  )

  fun dismissRefillAlert(medicationId: Long)
}

class RefillAlertManager(
  private val context: Context,
) : RefillAlertControllerContract {

  fun ensureRefillAlertChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          CHANNEL_NAME,
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = context.getString(R.string.refill_alert_channel_description)
          enableVibration(true)
          lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
      manager.createNotificationChannel(channel)
    }
  }

  private fun hasPostNotificationsPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
  }

  override fun evaluateAndNotifyIfNeeded(
    updatedMedication: Medication,
    previousStock: Int,
  ) {
    if (!updatedMedication.trackStock) return
    if (!ThemePreferencesRepository.peekOrReadLowStockAlertsEnabled(context)) return
    if (
      !shouldFireRefillAlert(
        previousStock = previousStock,
        newStock = updatedMedication.stockCount,
        refillThreshold = updatedMedication.refillThreshold,
      )
    ) {
      return
    }
    val configuredPortalUrl = ThemePreferencesRepository.peekOrReadRepeatPrescriptionUrl(context)
    showRefillAlertNotification(
      medication = updatedMedication,
      repeatPrescriptionUrl = configuredPortalUrl,
    )
  }

  @SuppressLint("MissingPermission")
  fun showRefillAlertNotification(
    medication: Medication,
    repeatPrescriptionUrl: String = "",
  ) {
    ensureRefillAlertChannel()
    if (!hasPostNotificationsPermission()) return

    val region = ThemePreferencesRepository.peekOrReadAppRegion(context)
    val notificationId = notificationIdForMedication(medication.id)
    val title = "Refill Needed: ${medication.name}"
    val body =
      if (medication.isInhaler) {
        "Only ${medication.stockCount} ${region.inhalerShortStockUnit(medication.stockCount)} remaining (threshold: ${medication.refillThreshold}). Tap to update stock."
      } else {
        "Only ${medication.stockCount} remaining (threshold: ${medication.refillThreshold}). Tap to update stock."
      }
    val quickRestockAmount =
      if (medication.isInhaler) {
        region.inhalerCanisterPresets.lastOrNull() ?: 200
      } else {
        DEFAULT_QUICK_RESTOCK_COUNT
      }
    val quickRestockActionLabel =
      if (medication.isInhaler) {
        "Restock +$quickRestockAmount"
      } else {
        context.getString(R.string.action_restock_30)
      }

    val openInventoryIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        data = Uri.parse("medtracker://open_restock/${medication.id}")
        putExtra(MainActivity.EXTRA_OPEN_RESTOCK_MED_ID, medication.id)
      }
    val contentPendingIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        openInventoryIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val restockIntent =
      Intent(context, RefillActionReceiver::class.java).apply {
        action = RefillActionReceiver.ACTION_RESTOCK_MEDICATION
        data = Uri.parse("medtracker://restock_action/${medication.id}")
        putExtra(RefillActionReceiver.EXTRA_MEDICATION_ID, medication.id)
        putExtra(RefillActionReceiver.EXTRA_RESTOCK_AMOUNT, quickRestockAmount)
        putExtra(RefillActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
      }
    val restockPendingIntent =
      PendingIntent.getBroadcast(
        context,
        "restock:${medication.id}".hashCode(),
        restockIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val restockAction =
      NotificationCompat.Action.Builder(
        R.drawable.ic_wear_check,
        quickRestockActionLabel,
        restockPendingIntent,
      ).build()

    val wearableExtender =
      NotificationCompat.WearableExtender().addAction(
        NotificationCompat.Action.Builder(
          R.drawable.ic_wear_check,
          quickRestockActionLabel,
          restockPendingIntent,
        ).build(),
      )

    val builder =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification_pill)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setLocalOnly(false)
        .setAutoCancel(true)
        .setContentIntent(contentPendingIntent)
        .addAction(restockAction)
        .extend(wearableExtender)

    val normalizedUrl = ExternalLinkOpener.normalizeRepeatPrescriptionUrl(repeatPrescriptionUrl)
    if (AppFlavorConfig.showPharmacyRepeatPortal && ExternalLinkOpener.isValidWebUrl(normalizedUrl)) {
      val openPortalIntent =
        Intent(Intent.ACTION_VIEW, Uri.parse(normalizedUrl)).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      val openPortalPendingIntent =
        PendingIntent.getActivity(
          context,
          "refill_online:${medication.id}".hashCode(),
          openPortalIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      builder.addAction(
        R.drawable.ic_notification_pill,
        context.getString(R.string.action_refill_online),
        openPortalPendingIntent,
      )
    }

    runCatching {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }
  }

  override fun dismissRefillAlert(medicationId: Long) {
    NotificationManagerCompat.from(context).cancel(notificationIdForMedication(medicationId))
  }

  fun cancelByNotificationId(notificationId: Int) {
    NotificationManagerCompat.from(context).cancel(notificationId)
  }

  companion object {
    const val CHANNEL_ID = "refill_alerts"
    const val CHANNEL_NAME = "Refill & Low Stock Reminders"
    const val DEFAULT_QUICK_RESTOCK_COUNT = 30

    fun notificationIdForMedication(medicationId: Long): Int =
      "refill_alert:$medicationId".hashCode()

    /**
     * Fires when logging a dose causes stockCount to drop to or below refillThreshold
     * (when transitioning from above threshold -> <= threshold, OR when dropping to 0).
     */
    fun shouldFireRefillAlert(
      previousStock: Int,
      newStock: Int,
      refillThreshold: Int,
    ): Boolean {
      if (refillThreshold <= 0) return false
      if (newStock >= previousStock) return false
      if (newStock > refillThreshold) return false
      val crossedThreshold = previousStock > refillThreshold && newStock <= refillThreshold
      val hitZero = previousStock > 0 && newStock == 0
      return crossedThreshold || hitZero
    }
  }
}
