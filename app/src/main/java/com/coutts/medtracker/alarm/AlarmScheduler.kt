package com.coutts.medtracker.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.schedule.ScheduleCalculator
import com.coutts.medtracker.domain.AdherenceCalendarCalculator
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.widget.MedTrackerWidgetReceiver
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmScheduler(
  private val context: Context,
) : ReminderSchedulerContract {

  private val alarmManager: AlarmManager? =
    context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

  override fun canScheduleExactAlarms(): Boolean {
    val manager = alarmManager ?: return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      manager.canScheduleExactAlarms()
    } else {
      true
    }
  }

  private fun hasAnyPlacedWidget(): Boolean {
    return runCatching {
      AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, MedTrackerWidgetReceiver::class.java))
        .isNotEmpty()
    }.getOrDefault(false)
  }

  override fun scheduleMedicationAlarms(medication: MedicationEntity) {
    if (!medication.isActive || medication.frequencyType == FrequencyType.AS_NEEDED) {
      cancelMedicationAlarms(medication)
      return
    }

    val activeSlots = medication.scheduledTimes
    // Update active slots in place via PendingIntent.FLAG_UPDATE_CURRENT (1 RTC_WAKEUP per slot)
    activeSlots.forEachIndexed { index, scheduledTime ->
      scheduleSingleSlotNextAlarm(
        medication = medication,
        timeSlotIndex = index,
        scheduledTime = scheduledTime,
      )
    }

    // Cancel only trailing stale slot IDs (e.g., if daily doses decreased from 3 -> 1)
    cancelSlotRange(
      medicationId = medication.id,
      fromSlotInclusive = activeSlots.size,
      untilSlotExclusive = MAX_SUPPORTED_DAILY_SLOTS,
    )
  }

  override fun scheduleSingleSlotNextAlarm(
    medication: MedicationEntity,
    timeSlotIndex: Int,
    scheduledTime: String,
  ) {
    if (!medication.isActive || medication.frequencyType == FrequencyType.AS_NEEDED) return
    val nowZoned = ZonedDateTime.now()
    val nowMillis = nowZoned.toInstant().toEpochMilli()
    val nextTriggerMillis =
      ScheduleCalculator.computeNextTriggerMillis(
        medication = medication,
        time24h = scheduledTime,
        now = nowZoned,
      ) ?: return

    val targetDateString =
      Instant.ofEpochMilli(nextTriggerMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .toString()

    // 1) Schedule exact RTC_WAKEUP ONLY for the actual upcoming dose reminder time (1 per slot)
    val duePendingIntent =
      buildRegularAlarmPendingIntent(
        medicationId = medication.id,
        timeSlotIndex = timeSlotIndex,
        scheduledDate = targetDateString,
        scheduledTime = scheduledTime,
        scheduledEpochMillis = nextTriggerMillis,
      )
    setExactWakeupAlarm(triggerAtMillis = nextTriggerMillis, pendingIntent = duePendingIntent)

    // 2) Pre-dose silent Live Update chip: non-waking AlarmManager.RTC (never wakes Doze early)
    val preDoseTriggerMillis = nextTriggerMillis - LiveDoseNotificationManager.LEAD_TIME_MILLIS
    if (preDoseTriggerMillis > nowMillis) {
      val preDosePendingIntent =
        buildPreDoseLiveUpdatePendingIntent(
          medicationId = medication.id,
          timeSlotIndex = timeSlotIndex,
          scheduledDate = targetDateString,
          scheduledTime = scheduledTime,
          scheduledEpochMillis = nextTriggerMillis,
        )
      setNonWakingRtcAlarm(
        triggerAtMillis = preDoseTriggerMillis,
        pendingIntent = preDosePendingIntent,
      )
    } else {
      LiveDoseNotificationManager.showOrUpdateLiveDose(
        context = context,
        medication = medication,
        scheduledTimeMillis = nextTriggerMillis,
        scheduledDate = targetDateString,
        scheduledTime = scheduledTime,
        nowMillis = nowMillis,
      )
    }

    // 3) +15m "UP NEXT -> OVERDUE" widget label rollover: scheduled ONLY if at least one widget
    // is placed on the home screen, using non-waking AlarmManager.RTC (NEVER RTC_WAKEUP) so a
    // sleeping phone in a pocket never wakes out of Doze and updates upon screen wake.
    if (hasAnyPlacedWidget()) {
      val overdueRolloverMillis =
        nextTriggerMillis + AdherenceCalendarCalculator.OVERDUE_GRACE_MILLIS + 1_000L
      val overdueRolloverPendingIntent =
        buildOverdueRolloverPendingIntent(
          medicationId = medication.id,
          timeSlotIndex = timeSlotIndex,
          scheduledDate = targetDateString,
          scheduledTime = scheduledTime,
          scheduledEpochMillis = nextTriggerMillis,
        )
      setNonWakingRtcAlarm(
        triggerAtMillis = overdueRolloverMillis,
        pendingIntent = overdueRolloverPendingIntent,
      )
    } else {
      cancelOverdueRolloverForSlot(medicationId = medication.id, slotIndex = timeSlotIndex)
    }
  }

  override fun cancelMedicationAlarms(medication: MedicationEntity) {
    val maxSlots = maxOf(medication.scheduledTimes.size, MAX_SUPPORTED_DAILY_SLOTS)
    cancelSlotRange(
      medicationId = medication.id,
      fromSlotInclusive = 0,
      untilSlotExclusive = maxSlots,
    )
  }

  private fun cancelSlotRange(
    medicationId: Long,
    fromSlotInclusive: Int,
    untilSlotExclusive: Int,
  ) {
    val manager = alarmManager ?: return
    for (slotIndex in fromSlotInclusive until untilSlotExclusive) {
      val duePendingIntent =
        buildRegularAlarmPendingIntent(
          medicationId = medicationId,
          timeSlotIndex = slotIndex,
          scheduledDate = "",
          scheduledTime = "",
          scheduledEpochMillis = 0L,
          flagNoCreate = true,
        )
      if (duePendingIntent != null) {
        manager.cancel(duePendingIntent)
        duePendingIntent.cancel()
      }

      val preDosePendingIntent =
        buildPreDoseLiveUpdatePendingIntent(
          medicationId = medicationId,
          timeSlotIndex = slotIndex,
          scheduledDate = "",
          scheduledTime = "",
          scheduledEpochMillis = 0L,
          flagNoCreate = true,
        )
      if (preDosePendingIntent != null) {
        manager.cancel(preDosePendingIntent)
        preDosePendingIntent.cancel()
      }

      cancelOverdueRolloverForSlot(medicationId = medicationId, slotIndex = slotIndex)
    }
  }

  private fun cancelOverdueRolloverForSlot(
    medicationId: Long,
    slotIndex: Int,
  ) {
    val manager = alarmManager ?: return
    val overdueRolloverPendingIntent =
      buildOverdueRolloverPendingIntent(
        medicationId = medicationId,
        timeSlotIndex = slotIndex,
        scheduledDate = "",
        scheduledTime = "",
        scheduledEpochMillis = 0L,
        flagNoCreate = true,
      )
    if (overdueRolloverPendingIntent != null) {
      manager.cancel(overdueRolloverPendingIntent)
      overdueRolloverPendingIntent.cancel()
    }
  }

  override fun scheduleSnoozeAlarm(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    triggerAtMillis: Long,
  ) {
    val pendingIntent =
      buildSnoozePendingIntent(
        medicationId = medicationId,
        scheduledDate = scheduledDate,
        scheduledTime = scheduledTime,
        triggerAtMillis = triggerAtMillis,
      )
    setExactWakeupAlarm(triggerAtMillis = triggerAtMillis, pendingIntent = pendingIntent)
  }

  override fun cancelSnoozeAlarm(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  ) {
    val manager = alarmManager ?: return
    val pendingIntent =
      buildSnoozePendingIntent(
        medicationId = medicationId,
        scheduledDate = scheduledDate,
        scheduledTime = scheduledTime,
        triggerAtMillis = 0L,
        flagNoCreate = true,
      )
    if (pendingIntent != null) {
      manager.cancel(pendingIntent)
      pendingIntent.cancel()
    }
  }

  override fun scheduleSlotSnoozeAlarm(
    scheduledDate: String,
    scheduledTime: String,
    triggerAtMillis: Long,
  ) {
    val pendingIntent =
      buildSlotSnoozePendingIntent(
        scheduledDate = scheduledDate,
        scheduledTime = scheduledTime,
        triggerAtMillis = triggerAtMillis,
      )
    setExactWakeupAlarm(triggerAtMillis = triggerAtMillis, pendingIntent = pendingIntent)
  }

  override fun cancelSlotSnoozeAlarm(
    scheduledDate: String,
    scheduledTime: String,
  ) {
    val manager = alarmManager ?: return
    val pendingIntent =
      buildSlotSnoozePendingIntent(
        scheduledDate = scheduledDate,
        scheduledTime = scheduledTime,
        triggerAtMillis = 0L,
        flagNoCreate = true,
      )
    if (pendingIntent != null) {
      manager.cancel(pendingIntent)
      pendingIntent.cancel()
    }
  }

  override fun scheduleImmediateTestAlarm(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    delayMillis: Long,
  ) {
    val triggerAt = System.currentTimeMillis() + delayMillis.coerceAtLeast(1_000L)
    val intent =
      Intent(context, MedicationAlarmReceiver::class.java).apply {
        action = MedicationAlarmReceiver.ACTION_TEST_REMINDER
        data = Uri.parse("medtracker://test/$medicationId/$scheduledDate/$scheduledTime")
        putExtra(MedicationAlarmReceiver.EXTRA_MEDICATION_ID, medicationId)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_DATE, scheduledDate)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_TIME, scheduledTime)
        putExtra(
          MedicationAlarmReceiver.EXTRA_SCHEDULED_EPOCH_MILLIS,
          triggerAt + 10L * 60_000L,
        )
      }
    val pendingIntent =
      PendingIntent.getBroadcast(
        context,
        intent.data.hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    setExactWakeupAlarm(triggerAtMillis = triggerAt, pendingIntent = pendingIntent)
  }

  private fun setExactWakeupAlarm(
    triggerAtMillis: Long,
    pendingIntent: PendingIntent?,
  ) {
    val manager = alarmManager ?: return
    val targetIntent = pendingIntent ?: return

    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) {
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, targetIntent)
      } else {
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, targetIntent)
      }
    } catch (_: SecurityException) {
      manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, targetIntent)
    }
  }

  /**
   * Schedules a strictly non-waking wall-clock alarm ([AlarmManager.RTC] — NEVER `RTC_WAKEUP`)
   * so sleeping devices remain in deep Doze and process the broadcast only when the screen wakes.
   */
  private fun setNonWakingRtcAlarm(
    triggerAtMillis: Long,
    pendingIntent: PendingIntent?,
  ) {
    val manager = alarmManager ?: return
    val targetIntent = pendingIntent ?: return

    try {
      if (canScheduleExactAlarms()) {
        manager.setExact(AlarmManager.RTC, triggerAtMillis, targetIntent)
      } else {
        manager.set(AlarmManager.RTC, triggerAtMillis, targetIntent)
      }
    } catch (_: SecurityException) {
      manager.set(AlarmManager.RTC, triggerAtMillis, targetIntent)
    }
  }

  private fun buildRegularAlarmPendingIntent(
    medicationId: Long,
    timeSlotIndex: Int,
    scheduledDate: String,
    scheduledTime: String,
    scheduledEpochMillis: Long,
    flagNoCreate: Boolean = false,
  ): PendingIntent? {
    val intent =
      Intent(context, MedicationAlarmReceiver::class.java).apply {
        action = MedicationAlarmReceiver.ACTION_MEDICATION_REMINDER
        data = Uri.parse("medtracker://alarm/$medicationId/$timeSlotIndex")
        putExtra(MedicationAlarmReceiver.EXTRA_MEDICATION_ID, medicationId)
        putExtra(MedicationAlarmReceiver.EXTRA_TIME_SLOT_INDEX, timeSlotIndex)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_DATE, scheduledDate)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_TIME, scheduledTime)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_EPOCH_MILLIS, scheduledEpochMillis)
      }
    val baseFlags =
      if (flagNoCreate) {
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
      } else {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      }
    val requestCode = "alarm:$medicationId:$timeSlotIndex".hashCode()
    return PendingIntent.getBroadcast(context, requestCode, intent, baseFlags)
  }

  private fun buildPreDoseLiveUpdatePendingIntent(
    medicationId: Long,
    timeSlotIndex: Int,
    scheduledDate: String,
    scheduledTime: String,
    scheduledEpochMillis: Long,
    flagNoCreate: Boolean = false,
  ): PendingIntent? {
    val intent =
      Intent(context, MedicationAlarmReceiver::class.java).apply {
        action = MedicationAlarmReceiver.ACTION_PRE_DOSE_LIVE_UPDATE
        data = Uri.parse("medtracker://predose/$medicationId/$timeSlotIndex")
        putExtra(MedicationAlarmReceiver.EXTRA_MEDICATION_ID, medicationId)
        putExtra(MedicationAlarmReceiver.EXTRA_TIME_SLOT_INDEX, timeSlotIndex)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_DATE, scheduledDate)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_TIME, scheduledTime)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_EPOCH_MILLIS, scheduledEpochMillis)
      }
    val baseFlags =
      if (flagNoCreate) {
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
      } else {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      }
    val requestCode = "predose:$medicationId:$timeSlotIndex".hashCode()
    return PendingIntent.getBroadcast(context, requestCode, intent, baseFlags)
  }

  private fun buildOverdueRolloverPendingIntent(
    medicationId: Long,
    timeSlotIndex: Int,
    scheduledDate: String,
    scheduledTime: String,
    scheduledEpochMillis: Long,
    flagNoCreate: Boolean = false,
  ): PendingIntent? {
    val intent =
      Intent(context, MedicationAlarmReceiver::class.java).apply {
        action = MedicationAlarmReceiver.ACTION_OVERDUE_WIDGET_REFRESH
        data = Uri.parse("medtracker://overdue/$medicationId/$timeSlotIndex")
        putExtra(MedicationAlarmReceiver.EXTRA_MEDICATION_ID, medicationId)
        putExtra(MedicationAlarmReceiver.EXTRA_TIME_SLOT_INDEX, timeSlotIndex)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_DATE, scheduledDate)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_TIME, scheduledTime)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_EPOCH_MILLIS, scheduledEpochMillis)
      }
    val baseFlags =
      if (flagNoCreate) {
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
      } else {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      }
    val requestCode = "overdue:$medicationId:$timeSlotIndex".hashCode()
    return PendingIntent.getBroadcast(context, requestCode, intent, baseFlags)
  }

  private fun buildSnoozePendingIntent(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    triggerAtMillis: Long,
    flagNoCreate: Boolean = false,
  ): PendingIntent? {
    val intent =
      Intent(context, MedicationAlarmReceiver::class.java).apply {
        action = MedicationAlarmReceiver.ACTION_SNOOZE_REMINDER
        data = Uri.parse("medtracker://snooze/$medicationId/$scheduledDate/$scheduledTime")
        putExtra(MedicationAlarmReceiver.EXTRA_MEDICATION_ID, medicationId)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_DATE, scheduledDate)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_TIME, scheduledTime)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_EPOCH_MILLIS, triggerAtMillis)
      }
    val baseFlags =
      if (flagNoCreate) {
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
      } else {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      }
    val requestCode = "snooze:$medicationId:$scheduledDate:$scheduledTime".hashCode()
    return PendingIntent.getBroadcast(context, requestCode, intent, baseFlags)
  }

  private fun buildSlotSnoozePendingIntent(
    scheduledDate: String,
    scheduledTime: String,
    triggerAtMillis: Long,
    flagNoCreate: Boolean = false,
  ): PendingIntent? {
    val intent =
      Intent(context, MedicationAlarmReceiver::class.java).apply {
        action = MedicationAlarmReceiver.ACTION_SLOT_SNOOZE_REMINDER
        data = Uri.parse("medtracker://slot_snooze/$scheduledDate/$scheduledTime")
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_DATE, scheduledDate)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_TIME, scheduledTime)
        putExtra(MedicationAlarmReceiver.EXTRA_SCHEDULED_EPOCH_MILLIS, triggerAtMillis)
      }
    val baseFlags =
      if (flagNoCreate) {
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
      } else {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      }
    val requestCode = "slot_snooze:$scheduledDate:$scheduledTime".hashCode()
    return PendingIntent.getBroadcast(context, requestCode, intent, baseFlags)
  }

  companion object {
    private const val MAX_SUPPORTED_DAILY_SLOTS = 12
  }
}
