package com.coutts.medtracker.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.MedTrackerApplication
import com.coutts.medtracker.data.UndoDoseTarget
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.tile.MedTrackerTileService
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val GlanceUndoTargetsKey = stringPreferencesKey("widget_undo_targets")
val GlanceUndoExpiresAtKey = longPreferencesKey("widget_undo_expires_at")
val GlanceUndoCountKey = intPreferencesKey("widget_undo_count")
val GlanceUndoSlotLabelKey = stringPreferencesKey("widget_undo_slot_label")

data class WidgetUndoSnapshot(
  val targets: List<UndoDoseTarget>,
  val expiresAtMillis: Long,
  val loggedCount: Int,
  val slotTimeLabel: String,
)

object WidgetQuickLogUndoCodec {
  const val UNDO_WINDOW_MILLIS: Long = 5_500L
  val ACTION_CLEAR_WIDGET_UNDO: String = "${BuildConfig.APPLICATION_ID}.ACTION_CLEAR_WIDGET_UNDO"

  private const val ENTRY_DELIMITER = ";"
  private const val FIELD_DELIMITER = "|"

  fun encodeTargets(targets: List<UndoDoseTarget>): String {
    if (targets.isEmpty()) return ""
    return targets.joinToString(ENTRY_DELIMITER) { target ->
      "${target.medicationId}$FIELD_DELIMITER${target.scheduledDate}$FIELD_DELIMITER${target.scheduledTime}"
    }
  }

  fun decodeTargets(encoded: String?): List<UndoDoseTarget> {
    if (encoded.isNullOrBlank()) return emptyList()
    return encoded
      .split(ENTRY_DELIMITER)
      .mapNotNull { entry ->
        val parts = entry.split(FIELD_DELIMITER)
        if (parts.size < 3) return@mapNotNull null
        val medId = parts[0].toLongOrNull()?.takeIf { it > 0L } ?: return@mapNotNull null
        val dateStr = parts[1].trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val timeStr = parts[2].trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        UndoDoseTarget(
          medicationId = medId,
          scheduledDate = dateStr,
          scheduledTime = timeStr,
        )
      }
  }

  fun isUndoWindowActive(expiresAtMillis: Long, nowMillis: Long): Boolean {
    return expiresAtMillis > 0L && nowMillis in 1L until expiresAtMillis
  }

  fun readActiveSnapshotOrNull(
    prefs: Preferences,
    nowMillis: Long = System.currentTimeMillis(),
  ): WidgetUndoSnapshot? {
    val expiresAt = prefs[GlanceUndoExpiresAtKey] ?: 0L
    if (!isUndoWindowActive(expiresAtMillis = expiresAt, nowMillis = nowMillis)) {
      return null
    }
    val targets = decodeTargets(prefs[GlanceUndoTargetsKey])
    if (targets.isEmpty()) return null
    val count = (prefs[GlanceUndoCountKey] ?: targets.size).coerceAtLeast(1)
    val slotLabel = prefs[GlanceUndoSlotLabelKey].orEmpty()
    return WidgetUndoSnapshot(
      targets = targets,
      expiresAtMillis = expiresAt,
      loggedCount = count,
      slotTimeLabel = slotLabel,
    )
  }
}

private object WidgetUndoTimerCoordinator {
  private const val REQUEST_CODE_CLEAR_UNDO = 9751
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @Volatile
  private var inProcessClearJob: Job? = null

  @Volatile
  var latestTargetsFallback: List<UndoDoseTarget> = emptyList()

  fun scheduleExpiryClear(appContext: Context, expectedExpiresAt: Long) {
    inProcessClearJob?.cancel()
    inProcessClearJob =
      scope.launch {
        val delayMs = (expectedExpiresAt - System.currentTimeMillis()).coerceAtLeast(100L)
        delay(delayMs)
        clearExpiredWidgetUndoState(appContext)
      }

    // Zero-permission ELAPSED_REALTIME backup trigger if process freezes during the 5.5s window
    runCatching {
      val alarmManager = appContext.getSystemService(AlarmManager::class.java)
      val pendingIntent = buildClearUndoPendingIntent(appContext)
      alarmManager?.setWindow(
        AlarmManager.ELAPSED_REALTIME,
        SystemClock.elapsedRealtime() + WidgetQuickLogUndoCodec.UNDO_WINDOW_MILLIS,
        1_500L,
        pendingIntent,
      )
    }
  }

  fun cancelPendingClear(appContext: Context) {
    inProcessClearJob?.cancel()
    inProcessClearJob = null
    runCatching {
      val alarmManager = appContext.getSystemService(AlarmManager::class.java)
      alarmManager?.cancel(buildClearUndoPendingIntent(appContext))
    }
  }

  private fun buildClearUndoPendingIntent(appContext: Context): PendingIntent {
    val clearIntent =
      Intent(appContext, MedTrackerWidgetReceiver::class.java).apply {
        action = WidgetQuickLogUndoCodec.ACTION_CLEAR_WIDGET_UNDO
      }
    return PendingIntent.getBroadcast(
      appContext,
      REQUEST_CODE_CLEAR_UNDO,
      clearIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}

/**
 * Headless Glance [ActionCallback] triggered by the widget's bottom pill CTA (`✓ Take` / `✓ Take All`).
 * Logs the due time slot in Room with zero Activity launch and zero Biometric wall, deducts
 * `effectiveUnitsPerDose` (including multi-puff inhalers), transitions the widget into a 5.5-second
 * inline `"✓ Logged!"` + `"[ Undo ]"` confirmation state, and auto-advances once the window expires.
 */
class WidgetQuickLogAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    val appCtx = context.applicationContext
    val app = appCtx as? MedTrackerApplication
    if (app == null) {
      updatePlacedMedTrackerWidgetsIfAny(appCtx)
      return
    }

    val scheduledTime =
      parameters[ScheduledTimeKey]
        ?: app.container.repository.getNextDueTimeSlotGroup()
          ?.takeIf { !it.isTomorrow }
          ?.scheduledTime
        ?: return
    val scheduledDate = parameters[ScheduledDateKey] ?: LocalDate.now().toString()
    val nowMillis = System.currentTimeMillis()

    LiveDoseNotificationManager.dismissLiveDose(appCtx)

    val loggedItems =
      app.container.repository.markTimeSlotTakenByDateAndTime(
        scheduledDate = scheduledDate,
        scheduledTime = scheduledTime,
        nowMillis = nowMillis,
      )

    if (loggedItems.isEmpty()) {
      updatePlacedMedTrackerWidgetsIfAny(appCtx)
      return
    }

    app.container.notificationHelper.cancelSlotNotification(scheduledDate, scheduledTime)
    loggedItems.forEach { item ->
      app.container.notificationHelper.cancelDoseNotification(
        medicationId = item.medication.id,
        scheduledDate = item.scheduledDate,
        scheduledTime = item.scheduledTime,
      )
    }
    MedTrackerTileService.requestTileSync(appCtx)

    val undoTargets =
      loggedItems.map { item ->
        UndoDoseTarget(
          medicationId = item.medication.id,
          scheduledDate = item.scheduledDate,
          scheduledTime = item.scheduledTime,
        )
      }
    val encodedTargets = WidgetQuickLogUndoCodec.encodeTargets(undoTargets)
    val expiresAtMillis = nowMillis + WidgetQuickLogUndoCodec.UNDO_WINDOW_MILLIS

    WidgetUndoTimerCoordinator.latestTargetsFallback = undoTargets

    val manager = GlanceAppWidgetManager(appCtx)
    val glanceIds = LinkedHashSet<GlanceId>()
    glanceIds.add(glanceId)
    runCatching { glanceIds.addAll(manager.getGlanceIds(MedTrackerWidget::class.java)) }

    val displaySlotLabel = SystemDateTimeFormatter.fromContext(appCtx).formatTime(scheduledTime)
    val widget = MedTrackerWidget()
    for (targetGlanceId in glanceIds) {
      runCatching {
        updateAppWidgetState(appCtx, PreferencesGlanceStateDefinition, targetGlanceId) { prefs ->
          prefs.toMutablePreferences().apply {
            this[GlanceUndoTargetsKey] = encodedTargets
            this[GlanceUndoExpiresAtKey] = expiresAtMillis
            this[GlanceUndoCountKey] = undoTargets.size
            this[GlanceUndoSlotLabelKey] = displaySlotLabel
            this[GlanceRefreshNonceKey] = nowMillis
          }
        }
        widget.update(appCtx, targetGlanceId)
      }
    }

    WidgetUndoTimerCoordinator.scheduleExpiryClear(
      appContext = appCtx,
      expectedExpiresAt = expiresAtMillis,
    )
  }
}

/**
 * Headless Glance [ActionCallback] triggered when the user taps `[ Undo ]` within the 5.5-second
 * confirmation window. Deletes the logged [UndoDoseTarget] entries, restores `+unitsPerDose` to
 * `stockCount`, re-evaluates exact alarms and Live Updates, and restores the due widget card.
 */
class WidgetUndoLogAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    val appCtx = context.applicationContext
    WidgetUndoTimerCoordinator.cancelPendingClear(appCtx)

    val statePrefs =
      runCatching {
        getAppWidgetState(appCtx, PreferencesGlanceStateDefinition, glanceId)
      }.getOrNull()
    val decodedFromPrefs =
      WidgetQuickLogUndoCodec.decodeTargets(statePrefs?.get(GlanceUndoTargetsKey))
    val undoTargets =
      decodedFromPrefs.ifEmpty { WidgetUndoTimerCoordinator.latestTargetsFallback }
    WidgetUndoTimerCoordinator.latestTargetsFallback = emptyList()

    clearAllWidgetUndoStateImmediate(appCtx)

    val app = appCtx as? MedTrackerApplication
    if (app != null && undoTargets.isNotEmpty()) {
      app.container.repository.undoMultipleDosesTaken(undoTargets)
      app.container.repository.rescheduleAllActiveAlarms()
      app.container.repository.syncActiveLiveUpdates()
    }
    MedTrackerTileService.requestTileSync(appCtx)
    updatePlacedMedTrackerWidgetsIfAny(appCtx)
  }
}

internal suspend fun clearExpiredWidgetUndoState(context: Context) {
  val appCtx = context.applicationContext
  val nowMillis = System.currentTimeMillis()
  val manager = GlanceAppWidgetManager(appCtx)
  val glanceIds =
    runCatching { manager.getGlanceIds(MedTrackerWidget::class.java) }.getOrDefault(emptyList())
  if (glanceIds.isEmpty()) return

  val widget = MedTrackerWidget()
  for (id in glanceIds) {
    runCatching {
      var changed = false
      updateAppWidgetState(appCtx, PreferencesGlanceStateDefinition, id) { prefs ->
        val expiresAt = prefs[GlanceUndoExpiresAtKey] ?: 0L
        val hasStoredTargets = !prefs[GlanceUndoTargetsKey].isNullOrEmpty()
        if ((expiresAt in 1L..nowMillis) || (expiresAt == 0L && hasStoredTargets)) {
          changed = true
          prefs.toMutablePreferences().apply {
            remove(GlanceUndoTargetsKey)
            remove(GlanceUndoExpiresAtKey)
            remove(GlanceUndoCountKey)
            remove(GlanceUndoSlotLabelKey)
            this[GlanceRefreshNonceKey] = nowMillis
          }
        } else {
          prefs
        }
      }
      if (changed) {
        WidgetUndoTimerCoordinator.latestTargetsFallback = emptyList()
        widget.update(appCtx, id)
      }
    }
  }
}

private suspend fun clearAllWidgetUndoStateImmediate(context: Context) {
  val appCtx = context.applicationContext
  val nowMillis = System.currentTimeMillis()
  val manager = GlanceAppWidgetManager(appCtx)
  val glanceIds =
    runCatching { manager.getGlanceIds(MedTrackerWidget::class.java) }.getOrDefault(emptyList())
  val widget = MedTrackerWidget()
  for (id in glanceIds) {
    runCatching {
      updateAppWidgetState(appCtx, PreferencesGlanceStateDefinition, id) { prefs ->
        prefs.toMutablePreferences().apply {
          remove(GlanceUndoTargetsKey)
          remove(GlanceUndoExpiresAtKey)
          remove(GlanceUndoCountKey)
          remove(GlanceUndoSlotLabelKey)
          this[GlanceRefreshNonceKey] = nowMillis
        }
      }
      widget.update(appCtx, id)
    }
  }
}
