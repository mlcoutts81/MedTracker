package com.coutts.medtracker.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager
import com.coutts.medtracker.MedTrackerApplication
import com.coutts.medtracker.widget.updatePlacedMedTrackerWidgetsIfAny
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BootAndTimeChangeReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    if (!isSupportedSystemAction(action)) {
      return
    }

    // Guard credential-protected Room DB during Direct Boot before first user PIN/biometric unlock;
    // ACTION_BOOT_COMPLETED fires immediately after unlock to complete rescheduling.
    val isUnlocked =
      runCatching {
        context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true
      }.getOrDefault(true)
    if (!isUnlocked) {
      return
    }

    val app = context.applicationContext as? MedTrackerApplication ?: return
    val pendingResult: PendingResult? = runCatching { goAsync() }.getOrNull()

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        when (action) {
          AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
            // Reschedule whether granted (upgrades to exact) or revoked (falls back to inexact)
            app.container.repository.rescheduleAllActiveAlarms()
          }
          Intent.ACTION_LOCALE_CHANGED -> {
            app.container.repository.syncDynamicShortcuts()
          }
          else -> {
            app.container.repository.rescheduleAllActiveAlarms()
            app.container.repository.syncDynamicShortcuts()
          }
        }
        app.container.repository.syncActiveLiveUpdates()
        updatePlacedMedTrackerWidgetsIfAny(context.applicationContext)
      } finally {
        runCatching { pendingResult?.finish() }
      }
    }
  }

  companion object {
    fun isSupportedSystemAction(action: String?): Boolean =
      action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
        action == Intent.ACTION_BOOT_COMPLETED ||
        action == Intent.ACTION_MY_PACKAGE_REPLACED ||
        action == Intent.ACTION_DATE_CHANGED ||
        action == Intent.ACTION_TIME_CHANGED ||
        action == Intent.ACTION_TIMEZONE_CHANGED ||
        action == Intent.ACTION_LOCALE_CHANGED ||
        action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
  }
}
