package com.coutts.medtracker.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.MedTrackerApplication
import com.coutts.medtracker.data.model.DoseStatus
import com.coutts.medtracker.data.schedule.ScheduleCalculator
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.widget.updatePlacedMedTrackerWidgetsIfAny
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MedicationAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    if (
      action != ACTION_PRE_DOSE_LIVE_UPDATE &&
        action != ACTION_MEDICATION_REMINDER &&
        action != ACTION_SNOOZE_REMINDER &&
        action != ACTION_SLOT_SNOOZE_REMINDER &&
        action != ACTION_TEST_REMINDER &&
        action != ACTION_OVERDUE_WIDGET_REFRESH
    ) {
      return
    }

    val app = context.applicationContext as? MedTrackerApplication ?: return
    val container = app.container

    if (action == ACTION_OVERDUE_WIDGET_REFRESH) {
      val pendingResult = goAsync()
      CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
          container.repository.syncActiveLiveUpdates()
          updatePlacedMedTrackerWidgetsIfAny(context.applicationContext)
        } finally {
          pendingResult.finish()
        }
      }
      return
    }

    val medicationId = intent.getLongExtra(EXTRA_MEDICATION_ID, -1L)
    val scheduledTime = intent.getStringExtra(EXTRA_SCHEDULED_TIME).orEmpty().ifBlank { "08:00" }
    val scheduledDate =
      intent.getStringExtra(EXTRA_SCHEDULED_DATE)
        ?.takeIf { it.isNotBlank() }
        ?: LocalDate.now().toString()
    val timeSlotIndex = intent.getIntExtra(EXTRA_TIME_SLOT_INDEX, 0)
    val explicitScheduledEpoch = intent.getLongExtra(EXTRA_SCHEDULED_EPOCH_MILLIS, 0L)

    if (action != ACTION_SLOT_SNOOZE_REMINDER && medicationId <= 0L) {
      return
    }

    val pendingResult = goAsync()

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val effectiveScheduledMillis =
          if (explicitScheduledEpoch > 0L) {
            explicitScheduledEpoch
          } else {
            ScheduleCalculator.scheduledEpochForDateAndTime(
              dateString = scheduledDate,
              time24h = scheduledTime,
              zoneId = ZoneId.systemDefault(),
            )
          }

        if (action == ACTION_SLOT_SNOOZE_REMINDER) {
          val pendingSlotMeds =
            container.repository.getPendingMedicationsForTimeSlot(
              scheduledDate = scheduledDate,
              scheduledTime = scheduledTime,
            )
          if (pendingSlotMeds.isEmpty()) {
            container.notificationHelper.cancelSlotNotification(scheduledDate, scheduledTime)
            LiveDoseNotificationManager.dismissLiveDose(context)
            updatePlacedMedTrackerWidgetsIfAny(context.applicationContext)
            return@launch
          }
          container.notificationHelper.showTimeSlotReminderNotification(
            pendingMedications = pendingSlotMeds,
            scheduledDate = scheduledDate,
            scheduledTime = scheduledTime,
            scheduledEpochMillis = effectiveScheduledMillis,
            isSnoozedReminder = true,
          )
          LiveDoseNotificationManager.showOrUpdateLiveDose(
            context = context,
            medication = pendingSlotMeds.first(),
            scheduledTimeMillis = effectiveScheduledMillis,
            scheduledDate = scheduledDate,
            scheduledTime = scheduledTime,
            nowMillis = System.currentTimeMillis(),
          )
          updatePlacedMedTrackerWidgetsIfAny(context.applicationContext)
          return@launch
        }

        val medication = container.repository.getMedicationById(medicationId) ?: return@launch
        if (!medication.isActive && action != ACTION_TEST_REMINDER) return@launch

        if (action == ACTION_MEDICATION_REMINDER) {
          container.alarmScheduler.scheduleSingleSlotNextAlarm(
            medication = medication,
            timeSlotIndex = timeSlotIndex,
            scheduledTime = scheduledTime,
          )
        }

        if (action == ACTION_PRE_DOSE_LIVE_UPDATE) {
          val existingLog =
            container.repository.getLogForDose(
              medicationId = medicationId,
              scheduledDate = scheduledDate,
              scheduledTime = scheduledTime,
            )
          if (existingLog?.status == DoseStatus.TAKEN || existingLog?.status == DoseStatus.SKIPPED) {
            LiveDoseNotificationManager.dismissLiveDose(context)
            updatePlacedMedTrackerWidgetsIfAny(context.applicationContext)
            return@launch
          }
          LiveDoseNotificationManager.showOrUpdateLiveDose(
            context = context,
            medication = medication,
            scheduledTimeMillis = effectiveScheduledMillis,
            scheduledDate = scheduledDate,
            scheduledTime = scheduledTime,
            nowMillis = System.currentTimeMillis(),
          )
          updatePlacedMedTrackerWidgetsIfAny(context.applicationContext)
          return@launch
        }

        // Exact due time, per-med snooze, or Settings Test (3s): group all pending tablets at HH:mm
        val pendingSlotMeds =
          container.repository
            .getPendingMedicationsForTimeSlot(
              scheduledDate = scheduledDate,
              scheduledTime = scheduledTime,
            )
            .let { dueMeds ->
              if (dueMeds.isEmpty() && action == ACTION_TEST_REMINDER) {
                listOf(medication)
              } else {
                dueMeds
              }
            }

        if (pendingSlotMeds.isEmpty()) {
          container.notificationHelper.cancelSlotNotification(scheduledDate, scheduledTime)
          LiveDoseNotificationManager.dismissLiveDose(context)
          updatePlacedMedTrackerWidgetsIfAny(context.applicationContext)
          return@launch
        }

        container.notificationHelper.showTimeSlotReminderNotification(
          pendingMedications = pendingSlotMeds,
          scheduledDate = scheduledDate,
          scheduledTime = scheduledTime,
          scheduledEpochMillis = effectiveScheduledMillis,
          isSnoozedReminder = action == ACTION_SNOOZE_REMINDER,
        )

        LiveDoseNotificationManager.showOrUpdateLiveDose(
          context = context,
          medication = pendingSlotMeds.first(),
          scheduledTimeMillis = effectiveScheduledMillis,
          scheduledDate = scheduledDate,
          scheduledTime = scheduledTime,
          nowMillis = System.currentTimeMillis(),
        )
        updatePlacedMedTrackerWidgetsIfAny(context.applicationContext)
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    val ACTION_PRE_DOSE_LIVE_UPDATE: String = "${BuildConfig.APPLICATION_ID}.action.PRE_DOSE_LIVE_UPDATE"
    val ACTION_MEDICATION_REMINDER: String = "${BuildConfig.APPLICATION_ID}.action.MEDICATION_REMINDER"
    val ACTION_SNOOZE_REMINDER: String = "${BuildConfig.APPLICATION_ID}.action.SNOOZE_REMINDER"
    val ACTION_SLOT_SNOOZE_REMINDER: String = "${BuildConfig.APPLICATION_ID}.action.SLOT_SNOOZE_REMINDER"
    val ACTION_TEST_REMINDER: String = "${BuildConfig.APPLICATION_ID}.action.TEST_REMINDER"
    val ACTION_OVERDUE_WIDGET_REFRESH: String = "${BuildConfig.APPLICATION_ID}.action.OVERDUE_WIDGET_REFRESH"

    const val EXTRA_MEDICATION_ID = "extra_medication_id"
    const val EXTRA_TIME_SLOT_INDEX = "extra_time_slot_index"
    const val EXTRA_SCHEDULED_DATE = "extra_scheduled_date"
    const val EXTRA_SCHEDULED_TIME = "extra_scheduled_time"
    const val EXTRA_SCHEDULED_EPOCH_MILLIS = "extra_scheduled_epoch_millis"
  }
}
