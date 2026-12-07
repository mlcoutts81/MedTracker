package com.coutts.medtracker.alarm

import android.Manifest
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
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.schedule.ScheduleCalculator
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.domain.model.AppRegion
import com.coutts.medtracker.ui.settings.ThemePreferencesRepository
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import java.time.ZoneId
import java.util.Locale

data class TimeSlotNotificationContent(
  val notificationId: Int,
  val isGroupedSlot: Boolean,
  val title: String,
  val collapsedText: String,
  val inboxLines: List<String>,
  val primaryActionLabel: String,
  val wearablePerTabletMedications: List<MedicationEntity>,
)

class NotificationHelper(
  private val context: Context,
) {
  fun ensureNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          context.getString(R.string.notification_channel_name),
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = context.getString(R.string.notification_channel_description)
          enableVibration(true)
          lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
      manager.createNotificationChannel(channel)
    }
  }

  fun hasNotificationPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
  }

  fun showDoseReminderNotification(
    medication: MedicationEntity,
    scheduledDate: String,
    scheduledTime: String,
    isSnoozedReminder: Boolean = false,
  ) {
    val scheduledMillis =
      ScheduleCalculator.scheduledEpochForDateAndTime(
        dateString = scheduledDate,
        time24h = scheduledTime,
        zoneId = ZoneId.systemDefault(),
      )
    showTimeSlotReminderNotification(
      pendingMedications = listOf(medication),
      scheduledDate = scheduledDate,
      scheduledTime = scheduledTime,
      scheduledEpochMillis = scheduledMillis,
      isSnoozedReminder = isSnoozedReminder,
    )
  }

  /**
   * Posts a single unified `HH:mm` time-slot reminder notification with explicit Wear OS /
   * Pixel Watch bridging (`setLocalOnly(false)` + [NotificationCompat.WearableExtender]).
   */
  fun showTimeSlotReminderNotification(
    pendingMedications: List<MedicationEntity>,
    scheduledDate: String,
    scheduledTime: String,
    scheduledEpochMillis: Long,
    isSnoozedReminder: Boolean = false,
    silentUpdate: Boolean = false,
  ) {
    if (pendingMedications.isEmpty()) {
      cancelSlotNotification(scheduledDate, scheduledTime)
      return
    }
    ensureNotificationChannel()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()) {
      return
    }

    val region = ThemePreferencesRepository.peekOrReadAppRegion(context)
    val systemFormatter = SystemDateTimeFormatter.fromContext(context)
    val displayTime = systemFormatter.formatTime(scheduledTime)
    val content =
      buildTimeSlotNotificationContent(
        pendingMedications = pendingMedications,
        scheduledDate = scheduledDate,
        scheduledTime = scheduledTime,
        region = region,
        formatter = systemFormatter,
      )
    val notificationId = content.notificationId

    val openAppIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val contentPendingIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val primaryPendingIntent =
      if (content.isGroupedSlot) {
        buildSlotActionPendingIntent(
          action = NotificationActionReceiver.ACTION_MARK_SLOT_TAKEN,
          scheduledDate = scheduledDate,
          scheduledTime = scheduledTime,
          scheduledMillis = scheduledEpochMillis,
          notificationId = notificationId,
        )
      } else {
        val singleMed = pendingMedications.single()
        buildSingleMedActionPendingIntent(
          action = NotificationActionReceiver.ACTION_MARK_TAKEN,
          medicationId = singleMed.id,
          scheduledDate = scheduledDate,
          scheduledTime = scheduledTime,
          notificationId = notificationId,
        )
      }

    val snoozeSlotPendingIntent =
      buildSlotActionPendingIntent(
        action = NotificationActionReceiver.ACTION_SNOOZE_SLOT,
        scheduledDate = scheduledDate,
        scheduledTime = scheduledTime,
        scheduledMillis = scheduledEpochMillis,
        notificationId = notificationId,
        snoozeMinutes = NotificationActionReceiver.SNOOZE_30_MINUTES,
      )

    val primaryPhoneAction =
      NotificationCompat.Action.Builder(
        R.drawable.ic_wear_check,
        content.primaryActionLabel,
        primaryPendingIntent,
      ).build()

    val snoozePhoneAction =
      NotificationCompat.Action.Builder(
        R.drawable.ic_wear_snooze,
        context.getString(R.string.action_snooze_30m),
        snoozeSlotPendingIntent,
      ).build()

    val wearableExtender =
      NotificationCompat.WearableExtender().apply {
        addAction(
          NotificationCompat.Action.Builder(
            R.drawable.ic_wear_check,
            content.primaryActionLabel,
            primaryPendingIntent,
          ).build(),
        )
        content.wearablePerTabletMedications.forEach { med ->
          val perMedPendingIntent =
            buildSingleMedActionPendingIntent(
              action = NotificationActionReceiver.ACTION_MARK_TAKEN,
              medicationId = med.id,
              scheduledDate = scheduledDate,
              scheduledTime = scheduledTime,
              notificationId = notificationId,
            )
          addAction(
            NotificationCompat.Action.Builder(
              R.drawable.ic_wear_check,
              "Take ${med.name}",
              perMedPendingIntent,
            ).build(),
          )
        }
        addAction(
          NotificationCompat.Action.Builder(
            R.drawable.ic_wear_snooze,
            context.getString(R.string.action_snooze_30m),
            snoozeSlotPendingIntent,
          ).build(),
        )
      }

    val hideMedNames = ThemePreferencesRepository.peekOrReadHideMedicationNames(context)
    val builder =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification_pill)
        .setContentTitle(content.title)
        .setContentText(content.collapsedText)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setVisibility(
          if (hideMedNames) {
            NotificationCompat.VISIBILITY_PRIVATE
          } else {
            NotificationCompat.VISIBILITY_PUBLIC
          },
        )
        .setLocalOnly(false) // Explicit false so Wear OS mirrors reminder & wrist actions to Pixel Watch
        .setOnlyAlertOnce(true)
        .setSilent(silentUpdate)
        .setAutoCancel(true)
        .setContentIntent(contentPendingIntent)
        .addAction(primaryPhoneAction)
        .addAction(snoozePhoneAction)
        .extend(wearableExtender)

    if (hideMedNames) {
      val countNoun =
        if (pendingMedications.size == 1) {
          "1 scheduled ${AppFlavorConfig.doseSingular} due"
        } else {
          "${pendingMedications.size} scheduled ${AppFlavorConfig.dosePlural} due"
        }
      val publicNotification =
        NotificationCompat.Builder(context, CHANNEL_ID)
          .setSmallIcon(R.drawable.ic_notification_pill)
          .setContentTitle("${AppFlavorConfig.itemSingularTitle} Reminder • $displayTime")
          .setContentText(countNoun)
          .setCategory(NotificationCompat.CATEGORY_REMINDER)
          .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
          .build()
      builder.setPublicVersion(publicNotification)
    }

    if (isSnoozedReminder) {
      builder.setSubText("Snoozed")
    }

    if (content.isGroupedSlot) {
      val inboxStyle =
        NotificationCompat.InboxStyle()
          .setBigContentTitle(content.title)
      content.inboxLines.forEach { line -> inboxStyle.addLine(line) }
      builder.setStyle(inboxStyle)
    } else {
      builder.setStyle(
        NotificationCompat.BigTextStyle()
          .bigText(content.inboxLines.firstOrNull() ?: content.collapsedText),
      )
    }

    try {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    } catch (_: SecurityException) {
      // Ignored if notification permission was revoked
    }
  }

  fun cancelNotification(notificationId: Int) {
    NotificationManagerCompat.from(context).cancel(notificationId)
  }

  fun cancelSlotNotification(
    scheduledDate: String,
    scheduledTime: String,
  ) {
    cancelNotification(slotNotificationIdFor(scheduledDate, scheduledTime))
  }

  fun cancelDoseNotification(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  ) {
    cancelNotification(notificationIdFor(medicationId, scheduledDate, scheduledTime))
  }

  private fun buildSingleMedActionPendingIntent(
    action: String,
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    notificationId: Int,
    snoozeMinutes: Int? = null,
  ): PendingIntent {
    val intent =
      Intent(context, NotificationActionReceiver::class.java).apply {
        this.action = action
        data =
          Uri.parse(
            "medtracker://notification_action/$action/$medicationId/$scheduledDate/$scheduledTime",
          )
        putExtra(NotificationActionReceiver.EXTRA_MEDICATION_ID, medicationId)
        putExtra(NotificationActionReceiver.EXTRA_SCHEDULED_DATE, scheduledDate)
        putExtra(NotificationActionReceiver.EXTRA_SCHEDULED_TIME, scheduledTime)
        putExtra(NotificationActionReceiver.EXTRA_SCHEDULE_TIME_STR, scheduledTime)
        putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        if (snoozeMinutes != null) {
          putExtra(NotificationActionReceiver.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
        }
      }
    val requestCode = "$action:$medicationId:$scheduledDate:$scheduledTime".hashCode()
    return PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun buildSlotActionPendingIntent(
    action: String,
    scheduledDate: String,
    scheduledTime: String,
    scheduledMillis: Long,
    notificationId: Int,
    snoozeMinutes: Int? = null,
  ): PendingIntent {
    val intent =
      Intent(context, NotificationActionReceiver::class.java).apply {
        this.action = action
        data = Uri.parse("medtracker://slot_action/$action/$scheduledDate/$scheduledTime")
        putExtra(NotificationActionReceiver.EXTRA_SCHEDULED_DATE, scheduledDate)
        putExtra(NotificationActionReceiver.EXTRA_SCHEDULED_TIME, scheduledTime)
        putExtra(NotificationActionReceiver.EXTRA_SCHEDULE_TIME_STR, scheduledTime)
        putExtra(NotificationActionReceiver.EXTRA_SCHEDULED_MILLIS, scheduledMillis)
        putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        if (snoozeMinutes != null) {
          putExtra(NotificationActionReceiver.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
        }
      }
    val requestCode = "$action:slot:$scheduledDate:$scheduledTime".hashCode()
    return PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  companion object {
    const val CHANNEL_ID = "medtracker_exact_reminders"

    fun slotNotificationIdFor(
      scheduledDate: String,
      scheduledTime: String,
    ): Int {
      return "slot_notif:$scheduledDate:$scheduledTime".hashCode()
    }

    fun notificationIdFor(
      medicationId: Long,
      scheduledDate: String,
      scheduledTime: String,
    ): Int {
      return "notif:$medicationId:$scheduledDate:$scheduledTime".hashCode()
    }

    fun buildTimeSlotNotificationContent(
      pendingMedications: List<MedicationEntity>,
      scheduledDate: String,
      scheduledTime: String,
      region: AppRegion = AppRegion.UK,
      formatter: SystemDateTimeFormatter = SystemDateTimeFormatter(Locale.UK, is24Hour = true),
    ): TimeSlotNotificationContent {
      require(pendingMedications.isNotEmpty()) { "pendingMedications must not be empty" }
      val slotId = slotNotificationIdFor(scheduledDate, scheduledTime)
      val displayTime = formatter.formatTime(scheduledTime)

      if (pendingMedications.size == 1) {
        val med = pendingMedications.single()
        val note = med.effectiveInstructionNote
        val doseCount = med.effectiveUnitsPerDose
        if (med.isInhaler) {
          val strength = med.formatInhalerStrengthDisplay(region)
          val puffLabel = "$doseCount ${region.inhalerDoseUnit(doseCount)}"
          val collapsed =
            listOf(displayTime, strength, puffLabel, note)
              .filter { it.isNotEmpty() }
              .joinToString(" • ")
          val expanded =
            listOf(
              displayTime,
              strength,
              puffLabel,
              "${med.remainingPillCount} ${region.inhalerShortStockUnit(med.remainingPillCount)} left",
              note,
            ).filter { it.isNotEmpty() }.joinToString(" • ")
          return TimeSlotNotificationContent(
            notificationId = slotId,
            isGroupedSlot = false,
            title = "${med.name} (${med.dosage})",
            collapsedText = collapsed,
            inboxLines = listOf(expanded),
            primaryActionLabel = "Mark Taken",
            wearablePerTabletMedications = emptyList(),
          )
        }

        val pillNoun =
          if (AppFlavorConfig.isSupplementFlavor) {
            med.resolvedIconType.supplementServingUnit(doseCount)
          } else if (doseCount == 1) {
            "pill"
          } else {
            "pills"
          }
        val collapsed = if (note.isNotEmpty()) "$displayTime • $note" else displayTime
        val expanded =
          buildString {
            append("$displayTime • Take $doseCount $pillNoun • ${med.remainingPillCount} left")
            if (note.isNotEmpty()) {
              append(" • $note")
            }
          }
        return TimeSlotNotificationContent(
          notificationId = slotId,
          isGroupedSlot = false,
          title = "${med.name} (${med.dosage})",
          collapsedText = collapsed,
          inboxLines = listOf(expanded),
          primaryActionLabel = if (AppFlavorConfig.isSupplementFlavor) "Log Serving" else "Mark Taken",
          wearablePerTabletMedications = emptyList(),
        )
      }

      val inboxLines =
        pendingMedications.map { med ->
          val note = med.effectiveInstructionNote
          if (med.isInhaler) {
            val strength = med.formatInhalerStrengthDisplay(region)
            val puffs = "${med.effectiveUnitsPerDose} ${region.inhalerDoseUnit(med.effectiveUnitsPerDose)}"
            listOf("• ${med.name} $strength", puffs, note)
              .filter { it.isNotEmpty() }
              .joinToString(" • ")
          } else if (note.isNotEmpty()) {
            "• ${med.name} ${med.dosage} • $note"
          } else {
            "• ${med.name} ${med.dosage}"
          }
        }
      val wearableIndividualMeds =
        if (pendingMedications.size in 2..3) pendingMedications else emptyList()

      val groupedTitleNoun =
        if (AppFlavorConfig.isSupplementFlavor) "Supplements" else "Medications"
      return TimeSlotNotificationContent(
        notificationId = slotId,
        isGroupedSlot = true,
        title = "$displayTime $groupedTitleNoun (${pendingMedications.size} due)",
        collapsedText = pendingMedications.joinToString(", ") { it.name },
        inboxLines = inboxLines,
        primaryActionLabel = "Take All (${pendingMedications.size})",
        wearablePerTabletMedications = wearableIndividualMeds,
      )
    }
  }
}
