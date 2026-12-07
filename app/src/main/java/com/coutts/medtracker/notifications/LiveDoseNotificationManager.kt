package com.coutts.medtracker.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.coutts.medtracker.MainActivity
import com.coutts.medtracker.R
import com.coutts.medtracker.alarm.NotificationActionReceiver
import com.coutts.medtracker.data.model.Medication
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.settings.ThemePreferencesRepository
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

interface LiveUpdateControllerContract {
  fun dismissLiveDose()

  fun dismissLiveUpdate(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  )

  fun dismissAllForMedication(
    medication: Medication,
    dateString: String,
  )

  fun promoteOrRefreshLiveUpdate(
    medication: Medication,
    scheduledDate: String,
    scheduledTime: String,
    scheduledTimeMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
    forcePromote: Boolean = false,
  )
}

class LiveDoseNotificationManager(
  private val context: Context,
) : LiveUpdateControllerContract {

  fun ensureLiveUpdateChannel() {
    ensureChannel(context)
  }

  fun canPostPromotedNotifications(): Boolean = canPromoteLiveUpdates(context)

  override fun promoteOrRefreshLiveUpdate(
    medication: Medication,
    scheduledDate: String,
    scheduledTime: String,
    scheduledTimeMillis: Long,
    nowMillis: Long,
    forcePromote: Boolean,
  ) {
    if (!forcePromote && !isWithinLiveUpdateWindow(scheduledTimeMillis, nowMillis)) return
    showOrUpdateLiveDose(
      context = context,
      medication = medication,
      scheduledTimeMillis = scheduledTimeMillis,
      scheduledDate = scheduledDate,
      scheduledTime = scheduledTime,
      nowMillis = nowMillis,
    )
  }

  override fun dismissLiveDose() {
    dismissLiveDose(context)
  }

  override fun dismissLiveUpdate(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  ) {
    dismissLiveDose(context)
  }

  override fun dismissAllForMedication(
    medication: Medication,
    dateString: String,
  ) {
    dismissLiveDose(context)
  }

  fun cancelByNotificationId(notificationId: Int) {
    NotificationManagerCompat.from(context).cancel(notificationId)
    dismissLiveDose(context)
  }

  companion object {
    const val LIVE_DOSE_CHANNEL_ID = "live_dose_updates"
    const val LIVE_DOSE_CHANNEL_NAME = "Live Dose Countdown"
    const val LIVE_DOSE_NOTIFICATION_ID = 7001
    const val LEAD_TIME_MILLIS: Long = 30L * 60_000L // 30 minutes prior to due time
    const val SNOOZE_MINUTES: Int = 15

    private val HH_MM_FORMATTER: DateTimeFormatter =
      DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    fun ensureChannel(context: Context) {
      val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      val channel =
        NotificationChannel(
          LIVE_DOSE_CHANNEL_ID,
          LIVE_DOSE_CHANNEL_NAME,
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = context.getString(R.string.live_update_channel_description)
          setSound(null, null)
          enableVibration(false)
          lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
      manager.createNotificationChannel(channel)
    }

    fun canPromoteLiveUpdates(context: Context): Boolean {
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.canPostPromotedNotifications() == true
      } else {
        false
      }
    }

    fun dismissLiveDose(context: Context) {
      NotificationManagerCompat.from(context).cancel(LIVE_DOSE_NOTIFICATION_ID)
    }

    /**
     * Posts or updates the quiet promoted Live Update notification on [LIVE_DOSE_NOTIFICATION_ID].
     * Never sets setColorized(true) or custom RemoteViews so Android 16/17 promotes it to a status
     * chip and lock-screen card.
     */
    @SuppressLint("MissingPermission")
    fun showOrUpdateLiveDose(
      context: Context,
      medication: Medication,
      scheduledTimeMillis: Long,
      scheduledDate: String? = null,
      scheduledTime: String? = null,
      nowMillis: Long = System.currentTimeMillis(),
    ) {
      ensureChannel(context)
      if (!hasPostNotificationsPermission(context)) return

      val zonedTarget = Instant.ofEpochMilli(scheduledTimeMillis).atZone(ZoneId.systemDefault())
      val resolvedDate = scheduledDate?.takeIf { it.isNotBlank() } ?: zonedTarget.toLocalDate().toString()
      val resolvedSlotTime =
        scheduledTime?.takeIf { it.isNotBlank() }
          ?: medication.scheduledTimes.firstOrNull()
          ?: zonedTarget.format(HH_MM_FORMATTER)

      val hideMedNames = ThemePreferencesRepository.peekOrReadHideMedicationNames(context)
      val displayMedication =
        if (hideMedNames) {
          medication.copy(
            name = "Scheduled ${AppFlavorConfig.doseSingularTitle}",
            dosage = "",
          )
        } else {
          medication
        }

      val notification: Notification =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
          buildAndroid16ProgressStyleNotification(
            context = context,
            medication = displayMedication,
            scheduledDate = resolvedDate,
            scheduledTime = resolvedSlotTime,
            scheduledTimeMillis = scheduledTimeMillis,
            nowMillis = nowMillis,
          )
        } else {
          buildLegacyCountdownNotification(
            context = context,
            medication = displayMedication,
            scheduledDate = resolvedDate,
            scheduledTime = resolvedSlotTime,
            scheduledTimeMillis = scheduledTimeMillis,
          )
        }

      runCatching {
        NotificationManagerCompat.from(context).notify(LIVE_DOSE_NOTIFICATION_ID, notification)
      }
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun buildAndroid16ProgressStyleNotification(
      context: Context,
      medication: Medication,
      scheduledDate: String,
      scheduledTime: String,
      scheduledTimeMillis: Long,
      nowMillis: Long,
    ): Notification {
      val systemFormatter = SystemDateTimeFormatter.fromContext(context)
      val scheduledMetricValue =
        formatScheduledMetricValue(
          scheduledTimeMillis = scheduledTimeMillis,
          nowMillis = nowMillis,
          formatter = systemFormatter,
        )
      val progressPermille = computeWindowProgressPermille(scheduledTimeMillis, nowMillis)

      val progressStyle =
        Notification.ProgressStyle()
          .addProgressSegment(Notification.ProgressStyle.Segment(1000))
          .setProgress(progressPermille)
          .setStyledByProgress(true)

      val pillIcon = Icon.createWithResource(context, R.drawable.ic_notification_pill)

      val markTakenAction =
        Notification.Action.Builder(
          pillIcon,
          context.getString(R.string.action_mark_taken),
          buildMarkTakenPendingIntent(
            context = context,
            medicationId = medication.id,
            scheduledDate = scheduledDate,
            scheduledTime = scheduledTime,
          ),
        ).build()

      val snooze30mAction =
        Notification.Action.Builder(
          pillIcon,
          context.getString(R.string.action_snooze_30m),
          buildSnooze30mDismissPendingIntent(
            context = context,
            medicationId = medication.id,
            scheduledDate = scheduledDate,
            scheduledTime = scheduledTime,
          ),
        ).build()

      val snooze15mAction =
        Notification.Action.Builder(
          pillIcon,
          context.getString(R.string.action_snooze_15m),
          buildSnoozeInPlacePendingIntent(
            context = context,
            medicationId = medication.id,
            scheduledDate = scheduledDate,
            scheduledTime = scheduledTime,
            currentScheduledMillis = scheduledTimeMillis,
          ),
        ).build()

      val bodyText =
        medication.effectiveInstructionNote.let { note ->
          if (note.isNotEmpty()) {
            "Scheduled: $scheduledMetricValue • $note"
          } else {
            "Scheduled: $scheduledMetricValue"
          }
        }

      return Notification.Builder(context, LIVE_DOSE_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification_pill)
        .setOngoing(true)
        .setContentTitle("${medication.name} (${medication.dosage})")
        .setSubText(AppFlavorConfig.appName)
        .setContentText(bodyText)
        .setStyle(progressStyle)
        .setWhen(scheduledTimeMillis)
        .setShowWhen(true)
        .setUsesChronometer(true)
        .setChronometerCountDown(true)
        .setRequestPromotedOngoing(true)
        .setShortCriticalText(medication.name)
        .setCategory(Notification.CATEGORY_REMINDER)
        .setVisibility(Notification.VISIBILITY_PUBLIC)
        .setContentIntent(buildOpenAppPendingIntent(context))
        .addAction(markTakenAction)
        .addAction(snooze30mAction)
        .addAction(snooze15mAction)
        .build()
    }

    private fun buildLegacyCountdownNotification(
      context: Context,
      medication: Medication,
      scheduledDate: String,
      scheduledTime: String,
      scheduledTimeMillis: Long,
    ): Notification {
      val note = medication.effectiveInstructionNote
      return NotificationCompat.Builder(context, LIVE_DOSE_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification_pill)
        .setOngoing(true)
        .setContentTitle("${medication.name} (${medication.dosage})")
        .setSubText(AppFlavorConfig.appName)
        .apply {
          if (note.isNotEmpty()) {
            setContentText(note)
          }
        }
        .setWhen(scheduledTimeMillis)
        .setShowWhen(true)
        .setUsesChronometer(true)
        .setChronometerCountDown(true)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setContentIntent(buildOpenAppPendingIntent(context))
        .addAction(
          R.drawable.ic_notification_pill,
          context.getString(R.string.action_mark_taken),
          buildMarkTakenPendingIntent(
            context = context,
            medicationId = medication.id,
            scheduledDate = scheduledDate,
            scheduledTime = scheduledTime,
          ),
        )
        .addAction(
          R.drawable.ic_notification_pill,
          context.getString(R.string.action_snooze_30m),
          buildSnooze30mDismissPendingIntent(
            context = context,
            medicationId = medication.id,
            scheduledDate = scheduledDate,
            scheduledTime = scheduledTime,
          ),
        )
        .addAction(
          R.drawable.ic_notification_pill,
          context.getString(R.string.action_snooze_15m),
          buildSnoozeInPlacePendingIntent(
            context = context,
            medicationId = medication.id,
            scheduledDate = scheduledDate,
            scheduledTime = scheduledTime,
            currentScheduledMillis = scheduledTimeMillis,
          ),
        )
        .build()
    }

    private fun buildOpenAppPendingIntent(context: Context): PendingIntent {
      val openAppIntent =
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
      return PendingIntent.getActivity(
        context,
        LIVE_DOSE_NOTIFICATION_ID,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    }

    private fun buildMarkTakenPendingIntent(
      context: Context,
      medicationId: Long,
      scheduledDate: String,
      scheduledTime: String,
    ): PendingIntent {
      val intent =
        Intent(context, NotificationActionReceiver::class.java).apply {
          action = NotificationActionReceiver.ACTION_MARK_TAKEN
          data = Uri.parse("medtracker://live_mark_taken/$medicationId/$scheduledDate/$scheduledTime")
          putExtra(NotificationActionReceiver.EXTRA_MEDICATION_ID, medicationId)
          putExtra(NotificationActionReceiver.EXTRA_SCHEDULED_DATE, scheduledDate)
          putExtra(NotificationActionReceiver.EXTRA_SCHEDULED_TIME, scheduledTime)
          putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, LIVE_DOSE_NOTIFICATION_ID)
        }
      return PendingIntent.getBroadcast(
        context,
        "live_mark_taken:$medicationId:$scheduledDate:$scheduledTime".hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    }

    private fun buildSnooze30mDismissPendingIntent(
      context: Context,
      medicationId: Long,
      scheduledDate: String,
      scheduledTime: String,
    ): PendingIntent {
      val intent =
        Intent(context, NotificationActionReceiver::class.java).apply {
          action = NotificationActionReceiver.ACTION_SNOOZE_30M
          data = Uri.parse("medtracker://snooze_30m/$medicationId/$scheduledDate/$scheduledTime")
          putExtra(NotificationActionReceiver.EXTRA_MEDICATION_ID, medicationId)
          putExtra(NotificationActionReceiver.EXTRA_SCHEDULED_DATE, scheduledDate)
          putExtra(NotificationActionReceiver.EXTRA_SCHEDULED_TIME, scheduledTime)
          putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, LIVE_DOSE_NOTIFICATION_ID)
          putExtra(
            NotificationActionReceiver.EXTRA_SNOOZE_MINUTES,
            NotificationActionReceiver.SNOOZE_30_MINUTES,
          )
        }
      return PendingIntent.getBroadcast(
        context,
        "snooze_30m:$medicationId:$scheduledDate:$scheduledTime".hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    }

    private fun buildSnoozeInPlacePendingIntent(
      context: Context,
      medicationId: Long,
      scheduledDate: String,
      scheduledTime: String,
      currentScheduledMillis: Long,
    ): PendingIntent {
      val intent =
        Intent(context, NotificationActionReceiver::class.java).apply {
          action = NotificationActionReceiver.ACTION_SNOOZE_DOSE
          data = Uri.parse("medtracker://live_snooze/$medicationId/$scheduledDate/$scheduledTime")
          putExtra(NotificationActionReceiver.EXTRA_MEDICATION_ID, medicationId)
          putExtra(NotificationActionReceiver.EXTRA_SCHEDULED_DATE, scheduledDate)
          putExtra(NotificationActionReceiver.EXTRA_SCHEDULED_TIME, scheduledTime)
          putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, LIVE_DOSE_NOTIFICATION_ID)
          putExtra(NotificationActionReceiver.EXTRA_SNOOZE_MINUTES, SNOOZE_MINUTES)
          putExtra(NotificationActionReceiver.EXTRA_IS_LIVE_UPDATE_SNOOZE, true)
          putExtra(NotificationActionReceiver.EXTRA_CURRENT_SCHEDULED_MILLIS, currentScheduledMillis)
        }
      return PendingIntent.getBroadcast(
        context,
        "live_snooze:$medicationId:$scheduledDate:$scheduledTime".hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    }

    private fun hasPostNotificationsPermission(context: Context): Boolean {
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
      } else {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
      }
    }

    fun isWithinLiveUpdateWindow(
      scheduledTimeMillis: Long,
      nowMillis: Long,
    ): Boolean {
      return nowMillis >= (scheduledTimeMillis - LEAD_TIME_MILLIS)
    }

    /**
     * Returns formatted due time (in [zoneId], respecting [formatter]) when
     * [nowMillis] <= [scheduledTimeMillis], or "OVERDUE" once past [scheduledTimeMillis].
     */
    fun formatScheduledMetricValue(
      scheduledTimeMillis: Long,
      nowMillis: Long,
      zoneId: ZoneId = ZoneId.systemDefault(),
      formatter: SystemDateTimeFormatter = SystemDateTimeFormatter(Locale.UK, is24Hour = true),
    ): String {
      if (nowMillis > scheduledTimeMillis) {
        return "OVERDUE"
      }
      return formatter.formatEpochTime(scheduledTimeMillis, zoneId)
    }

    fun computeShiftedSnoozeMillis(
      currentScheduledMillis: Long,
      snoozeMinutes: Int = SNOOZE_MINUTES,
    ): Long {
      return currentScheduledMillis + snoozeMinutes.coerceAtLeast(1) * 60_000L
    }

    fun computeWindowProgressPermille(
      scheduledTimeMillis: Long,
      nowMillis: Long,
    ): Int {
      val windowStart = scheduledTimeMillis - LEAD_TIME_MILLIS
      if (nowMillis >= scheduledTimeMillis) return 1000
      if (nowMillis <= windowStart) return 0
      return (((nowMillis - windowStart) * 1000L) / LEAD_TIME_MILLIS).toInt().coerceIn(0, 1000)
    }
  }
}
