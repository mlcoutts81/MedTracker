package com.coutts.medtracker.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.coutts.medtracker.tile.MedTrackerTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MedTrackerWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = MedTrackerWidget()

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    super.onUpdate(context, appWidgetManager, appWidgetIds)
    val idsSnapshot = appWidgetIds.clone()
    launchImmediateWidgetRefresh(context, idsSnapshot)
  }

  override fun onAppWidgetOptionsChanged(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    newOptions: Bundle,
  ) {
    super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
    launchImmediateWidgetRefresh(context, intArrayOf(appWidgetId))
  }

  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == WidgetQuickLogUndoCodec.ACTION_CLEAR_WIDGET_UNDO) {
      val appCtx = context.applicationContext ?: context
      val pendingResult: PendingResult? = runCatching { goAsync() }.getOrNull()
      CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
          clearExpiredWidgetUndoState(appCtx)
        } finally {
          runCatching { pendingResult?.finish() }
        }
      }
      return
    }
    super.onReceive(context, intent)
    val action = intent.action ?: return
    if (
      action == Intent.ACTION_MY_PACKAGE_REPLACED ||
      action == Intent.ACTION_DATE_CHANGED ||
      action == Intent.ACTION_TIME_CHANGED ||
      action == Intent.ACTION_TIMEZONE_CHANGED ||
      action == Intent.ACTION_LOCALE_CHANGED ||
      action == Intent.ACTION_BOOT_COMPLETED
    ) {
      val bumpNonce =
        action == Intent.ACTION_MY_PACKAGE_REPLACED ||
          action == Intent.ACTION_TIME_CHANGED ||
          action == Intent.ACTION_TIMEZONE_CHANGED ||
          action == Intent.ACTION_LOCALE_CHANGED
      launchImmediateWidgetRefresh(context, forceNonceBump = bumpNonce)
    }
  }

  private fun launchImmediateWidgetRefresh(
    context: Context,
    targetAppWidgetIds: IntArray = IntArray(0),
    forceNonceBump: Boolean = false,
  ) {
    val appCtx = context.applicationContext ?: context
    // super.onUpdate / super.onAppWidgetOptionsChanged may already hold goAsync(); capture safely
    val pendingResult: PendingResult? = runCatching { goAsync() }.getOrNull()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        runCatching { MedTrackerTileService.requestTileSync(appCtx) }
        val widget = MedTrackerWidget()
        if (forceNonceBump) {
          val nonce = System.currentTimeMillis()
          val allIds =
            runCatching {
              GlanceAppWidgetManager(appCtx).getGlanceIds(MedTrackerWidget::class.java)
            }.getOrDefault(emptyList())
          for (glanceId in allIds) {
            runCatching {
              updateAppWidgetState(appCtx, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                  this[GlanceRefreshNonceKey] = nonce
                }
              }
            }
          }
        }
        if (targetAppWidgetIds.isNotEmpty()) {
          val manager = runCatching { GlanceAppWidgetManager(appCtx) }.getOrNull()
          if (manager != null) {
            for (appWidgetId in targetAppWidgetIds) {
              if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                runCatching {
                  val glanceId = manager.getGlanceIdBy(appWidgetId)
                  widget.update(appCtx, glanceId)
                }
              }
            }
          }
        }
        runCatching { widget.updateAll(appCtx) }
      } finally {
        runCatching { pendingResult?.finish() }
      }
    }
  }
}
