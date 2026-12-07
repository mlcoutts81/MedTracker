package com.coutts.medtracker.alarm

import com.coutts.medtracker.data.model.MedicationEntity

interface ReminderSchedulerContract {
  fun canScheduleExactAlarms(): Boolean

  fun scheduleMedicationAlarms(medication: MedicationEntity)

  fun scheduleSingleSlotNextAlarm(
    medication: MedicationEntity,
    timeSlotIndex: Int,
    scheduledTime: String,
  )

  fun cancelMedicationAlarms(medication: MedicationEntity)

  fun scheduleSnoozeAlarm(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    triggerAtMillis: Long,
  )

  fun cancelSnoozeAlarm(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
  )

  fun scheduleSlotSnoozeAlarm(
    scheduledDate: String,
    scheduledTime: String,
    triggerAtMillis: Long,
  ) {}

  fun cancelSlotSnoozeAlarm(
    scheduledDate: String,
    scheduledTime: String,
  ) {}

  fun scheduleImmediateTestAlarm(
    medicationId: Long,
    scheduledDate: String,
    scheduledTime: String,
    delayMillis: Long = 3_000L,
  )
}
