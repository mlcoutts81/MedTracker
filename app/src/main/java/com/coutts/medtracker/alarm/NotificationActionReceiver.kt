package com.coutts.medtracker.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.MedTrackerApplication
import com.coutts.medtracker.data.schedule.ScheduleCalculator
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.widget.updatePlacedMedTrackerWidgetsIfAny
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles background phone & Pixel Watch notification actions without needing the phone unlocked:
 * - Batch time-slot 'Take All' ([ACTION_MARK_SLOT_TAKEN]) & 'Snooze 30m' ([ACTION_SNOOZE_SLOT])
 * - Single-medication 'Mark Taken' ([ACTION_MARK_TAKEN] / [ACTION_TAKE_DOSE]) & 'Snooze' ([ACTION_SNOOZE_30M] / [ACTION_SNOOZE_DOSE])
 */
class NotificationActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    if (
      action != ACTION_MARK_SLOT_TAKEN &&
        action != ACTION_SNOOZE_SLOT &&
        action != ACTION_MARK_TAKEN &&
        action != ACTION_TAKE_DOSE &&
        action != ACTION_SNOOZE_30M &&
        action != ACTION_SNOOZE_DOSE
    ) {
      return
    }

    val scheduledDate =
      intent.getStringExtra(EXTRA_SCHEDULED_DATE)
        ?.takeIf { it.isNotBlank() }
        ?: LocalDate.now().toString()
    val scheduledTime =
      intent.getStringExtra(EXTRA_SCHEDULE_TIME_STR)
        ?.takeIf { it.isNotBlank() }
        ?: intent.getStringExtra(EXTRA_SCHEDULED_TIME)
          ?.takeIf { it.isNotBlank() }
        ?: "08:00"
    val scheduledMillis =
      intent.getLongExtra(EXTRA_SCHEDULED_MILLIS, 0L)
        .takeIf { it > 0L }
        ?: intent.getLongExtra(EXTRA_CURRENT_SCHEDULED_MILLIS, 0L)

    val app = context.applicationContext as? MedTrackerApplication ?: return
    val container = app.container

    if (action == ACTION_MARK_SLOT_TAKEN || action == ACTION_SNOOZE_SLOT) {
      val slotNotificationId =
        intent.getIntExtra(
          EXTRA_NOTIFICATION_ID,
          NotificationHelper.slotNotificationIdFor(scheduledDate, scheduledTime),
        )
      val snoozeMinutes =
        intent.getIntExtra(EXTRA_SNOOZE_MINUTES, SNOOZE_30_MINUTES).coerceAtLeast(1)

      val pendingResult = goAsync()
      CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
          val nowMillis = System.currentTimeMillis()
          when (action) {
            ACTION_MARK_SLOT_TAKEN -> {
              val markedItems =
                container.repository.markTimeSlotTakenByDateAndTime(
                  scheduledDate = scheduledDate,
                  scheduledTime = scheduledTime,
                  nowMillis = nowMillis,
                )
              container.alarmScheduler.cancelSlotSnoozeAlarm(scheduledDate, scheduledTime)
              LiveDoseNotificationManager.dismissLiveDose(context)
              container.notificationHelper.cancelNotification(slotNotificationId)
              container.notificationHelper.cancelSlotNotification(scheduledDate, scheduledTime)
              markedItems.forEach { item ->
                container.notificationHelper.cancelDoseNotification(
                  medicationId = item.medication.id,
                  scheduledDate = item.scheduledDate,
                  scheduledTime = item.scheduledTime,
                )
              }
              updatePlacedMedTrackerWidgetsIfAny(context.applicationContext)
            }
            ACTION_SNOOZE_SLOT -> {
              container.repository.snoozeTimeSlot(
                scheduledDate = scheduledDate,
                scheduledTime = scheduledTime,
                snoozeMinutes = snoozeMinutes,
                nowMillis = nowMillis,
              )
              LiveDoseNotificationManager.dismissLiveDose(context)
              container.notificationHelper.cancelNotification(slotNotificationId)
              container.notificationHelper.cancelSlotNotification(scheduledDate, scheduledTime)
              updatePlacedMedTrackerWidgetsIfAny(context.applicationContext)
            }
          }
        } finally {
          pendingResult.finish()
        }
      }
      return
    }

    val medicationId = intent.getLongExtra(EXTRA_MEDICATION_ID, -1L)
    if (medicationId <= 0L) return

    val notificationId =
      intent.getIntExtra(
        EXTRA_NOTIFICATION_ID,
        NotificationHelper.slotNotificationIdFor(scheduledDate, scheduledTime),
      )
    val defaultMinutes =
      if (action == ACTION_SNOOZE_30M) SNOOZE_30_MINUTES else DEFAULT_SNOOZE_MINUTES
    val snoozeMinutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, defaultMinutes).coerceAtLeast(1)
    val isLiveUpdateSnooze =
      action == ACTION_SNOOZE_DOSE && intent.getBooleanExtra(EXTRA_IS_LIVE_UPDATE_SNOOZE, false)

    val pendingResult = goAsync()

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        when (action) {
          ACTION_MARK_TAKEN, ACTION_TAKE_DOSE -> {
            container.repository.markDoseTaken(
              medicationId = medicationId,
              scheduledDate = scheduledDate,
              scheduledTime = scheduledTime,
            )
            container.notificationHelper.cancelDoseNotification(
              medicationId = medicationId,
              scheduledDate = scheduledDate,
              scheduledTime = scheduledTime,
            )
            val remainingPendingInSlot =
              container.repository.getPendingMedicationsForTimeSlot(
                scheduledDate = scheduledDate,
                scheduledTime = scheduledTime,
              )
            if (remainingPendingInSlot.isEmpty()) {
              LiveDoseNotificationManager.dismissLiveDose(context)
              container.notificationHelper.cancelNotification(notificationId)
              container.notificationHelper.cancelSlotNotification(scheduledDate, scheduledTime)
            } else {
              val resolvedMillis =
                if (scheduledMillis > 0L) {
                  scheduledMillis
                } else {
                  ScheduleCalculator.scheduledEpochForDateAndTime(
                    dateString = scheduledDate,
                    time24h = scheduledTime,
                    zoneId = ZoneId.systemDefault(),
                  )
                }
              container.notificationHelper.showTimeSlotReminderNotification(
                pendingMedications = remainingPendingInSlot,
                scheduledDate = scheduledDate,
                scheduledTime = scheduledTime,
                scheduledEpochMillis = resolvedMillis,
                silentUpdate = true,
              )
            }
            updatePlacedMedTrackerWidgetsIfAny(context.applicationContext)
          }
          ACTION_SNOOZE_30M, ACTION_SNOOZE_DOSE -> {
            val nowMillis = System.currentTimeMillis()
            if (isLiveUpdateSnooze) {
              val baseMillis = maxOf(scheduledMillis, nowMillis)
              val shiftedMillis =
                LiveDoseNotificationManager.computeShiftedSnoozeMillis(
                  currentScheduledMillis = baseMillis,
                  snoozeMinutes = snoozeMinutes,
                )
              container.repository.snoozeDoseToTargetMillis(
                medicationId = medicationId,
                scheduledDate = scheduledDate,
                scheduledTime = scheduledTime,
                snoozeUntilMillis = shiftedMillis,
                nowMillis = nowMillis,
              )
              val medication = container.repository.getMedicationById(medicationId)
              if (medication != null) {
                LiveDoseNotificationManager.showOrUpdateLiveDose(
                  context = context,
                  medication = medication,
                  scheduledTimeMillis = shiftedMillis,
                  scheduledDate = scheduledDate,
                  scheduledTime = scheduledTime,
                  nowMillis = nowMillis,
                )
              }
            } else {
              container.repository.snoozeDose(
                medicationId = medicationId,
                scheduledDate = scheduledDate,
                scheduledTime = scheduledTime,
                snoozeMinutes = snoozeMinutes,
                nowMillis = nowMillis,
                dismissCurrentNotification = true,
              )
              LiveDoseNotificationManager.dismissLiveDose(context)
              container.notificationHelper.cancelNotification(notificationId)
              container.notificationHelper.cancelSlotNotification(scheduledDate, scheduledTime)
              container.notificationHelper.cancelDoseNotification(
                medicationId = medicationId,
                scheduledDate = scheduledDate,
                scheduledTime = scheduledTime,
              )
            }
            updatePlacedMedTrackerWidgetsIfAny(context.applicationContext)
          }
        }
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    val ACTION_MARK_SLOT_TAKEN: String = "${BuildConfig.APPLICATION_ID}.action.MARK_SLOT_TAKEN"
    val ACTION_SNOOZE_SLOT: String = "${BuildConfig.APPLICATION_ID}.action.SNOOZE_SLOT"
    val ACTION_MARK_TAKEN: String = "${BuildConfig.APPLICATION_ID}.action.MARK_TAKEN"
    val ACTION_TAKE_DOSE: String = "${BuildConfig.APPLICATION_ID}.action.TAKE_DOSE"
    val ACTION_SNOOZE_30M: String = "${BuildConfig.APPLICATION_ID}.action.SNOOZE_30M"
    val ACTION_SNOOZE_DOSE: String = "${BuildConfig.APPLICATION_ID}.action.SNOOZE_DOSE"

    const val EXTRA_MEDICATION_ID = "extra_medication_id"
    const val EXTRA_SCHEDULED_DATE = "extra_scheduled_date"
    const val EXTRA_SCHEDULED_TIME = "extra_scheduled_time"
    const val EXTRA_SCHEDULE_TIME_STR = "extra_schedule_time_str"
    const val EXTRA_SCHEDULED_MILLIS = "extra_scheduled_millis"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_IS_LIVE_UPDATE_SNOOZE = "extra_is_live_update_snooze"
    const val EXTRA_CURRENT_SCHEDULED_MILLIS = "extra_current_scheduled_millis"

    const val DEFAULT_SNOOZE_MINUTES = 15
    const val SNOOZE_30_MINUTES = 30
  }
}
