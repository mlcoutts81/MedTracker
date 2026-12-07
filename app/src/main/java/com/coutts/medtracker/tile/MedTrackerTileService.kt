package com.coutts.medtracker.tile

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.coutts.medtracker.MainActivity
import com.coutts.medtracker.MedTrackerApplication
import com.coutts.medtracker.R
import com.coutts.medtracker.data.MedicationRepository
import com.coutts.medtracker.data.NextDueTimeSlotGroup
import com.coutts.medtracker.data.local.MedTrackerDatabase
import com.coutts.medtracker.domain.AdherenceCalendarCalculator
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.ui.settings.ThemePreferencesRepository
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import com.coutts.medtracker.widget.OverdueDosePromptActivity
import com.coutts.medtracker.widget.updatePlacedMedTrackerWidgetsIfAny
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Pure presentation state for [MedTrackerTileService] derived from [NextDueTimeSlotGroup].
 */
data class QuickSettingsTilePresentation(
  val tileState: Int,
  val label: String,
  val subtitle: String,
  val contentDescription: String,
) {
  companion object {
    fun fromSlotGroup(
      slotGroup: NextDueTimeSlotGroup?,
      hideMedicationNames: Boolean = false,
      isSupplementFlavor: Boolean = AppFlavorConfig.isSupplementFlavor,
      formatter: SystemDateTimeFormatter = SystemDateTimeFormatter(Locale.UK, is24Hour = true),
    ): QuickSettingsTilePresentation {
      val shortSingular = if (isSupplementFlavor) "item" else "med"
      val shortPlural = if (isSupplementFlavor) "items" else "meds"
      val appTitle = if (isSupplementFlavor) "SuppleTrack" else "MedTracker"
      if (slotGroup != null && !slotGroup.isTomorrow && slotGroup.doses.isNotEmpty()) {
        val timeStr = formatter.formatTime(slotGroup.scheduledTime)
        val meds = slotGroup.medications
        val label = if (slotGroup.isOverdue) "Overdue • $timeStr" else "Next • $timeStr"
        val subtitle =
          when {
            hideMedicationNames ->
              if (meds.size == 1) "1 $shortSingular" else "${meds.size} $shortPlural"
            meds.size == 1 -> meds.first().name
            else -> "${meds.size} $shortPlural"
          }
        return QuickSettingsTilePresentation(
          tileState = Tile.STATE_ACTIVE,
          label = label,
          subtitle = subtitle,
          contentDescription = "$label, $subtitle. Tap to log.",
        )
      }

      val tomorrowPreviewStr =
        slotGroup
          ?.takeIf { it.isTomorrow && it.doses.isNotEmpty() }
          ?.let { "Tomorrow • ${formatter.formatTime(it.scheduledTime)}" }
      val label = if (isSupplementFlavor) "Stack Done" else "Meds Done"
      val subtitle = tomorrowPreviewStr ?: "All taken today"
      return QuickSettingsTilePresentation(
        tileState = Tile.STATE_INACTIVE,
        label = label,
        subtitle = subtitle,
        contentDescription = "$label, $subtitle. Tap to open $appTitle.",
      )
    }
  }
}

/**
 * Native Android Quick Settings Tile (`Next Med`) allowing users to inspect their next scheduled
 * medication slot and log it directly from the Pixel Quick Settings shade with zero network usage.
 */
class MedTrackerTileService : TileService() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var listeningRefreshJob: Job? = null

  @Volatile
  private var cachedSlotGroup: NextDueTimeSlotGroup? = null

  @Volatile
  private var hasLoadedInitialState: Boolean = false

  override fun onStartListening() {
    super.onStartListening()
    listeningRefreshJob?.cancel()
    listeningRefreshJob =
      serviceScope.launch {
        refreshTileStateFromRepository()
      }
  }

  override fun onStopListening() {
    listeningRefreshJob?.cancel()
    listeningRefreshJob = null
    super.onStopListening()
  }

  override fun onDestroy() {
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onClick() {
    super.onClick()
    if (hasLoadedInitialState) {
      handleTileClickForSlot(cachedSlotGroup)
    } else {
      serviceScope.launch {
        val freshSlot =
          withContext(Dispatchers.IO) {
            queryNextDueTimeSlotGroup(applicationContext)
          }
        val hideMedNames =
          ThemePreferencesRepository.peekOrReadHideMedicationNames(applicationContext)
        val formatter = SystemDateTimeFormatter.fromContext(applicationContext)
        cachedSlotGroup = freshSlot
        hasLoadedInitialState = true
        applyPresentationToQsTile(
          QuickSettingsTilePresentation.fromSlotGroup(
            slotGroup = freshSlot,
            hideMedicationNames = hideMedNames,
            formatter = formatter,
          ),
        )
        handleTileClickForSlot(freshSlot)
      }
    }
  }

  private fun handleTileClickForSlot(slotGroup: NextDueTimeSlotGroup?) {
    // 1. No doses remaining today -> launch MainActivity and collapse Quick Settings shade
    if (slotGroup == null || slotGroup.isTomorrow || slotGroup.doses.isEmpty()) {
      startActivityAndCollapse(buildOpenMainActivityPendingIntent(this))
      return
    }

    val nowMillis = System.currentTimeMillis()
    val isCurrentlyOverdue =
      slotGroup.isOverdue ||
        slotGroup.doses.any { item ->
          val effectiveDueMillis = item.log?.snoozedUntilEpochMillis ?: item.scheduledEpochMillis
          nowMillis > effectiveDueMillis + AdherenceCalendarCalculator.OVERDUE_GRACE_MILLIS
        }

    // 2. Overdue (>15m past due) -> collapse shade into floating Taken Now vs. Taken On Time prompt
    if (isCurrentlyOverdue) {
      startActivityAndCollapse(buildOverduePromptPendingIntent(this, slotGroup))
      return
    }

    // 3. On time -> log pending slot immediately in Room, refresh widget & tile, show Toast
    serviceScope.launch {
      val appCtx = applicationContext
      val confirmationMessage =
        withContext(Dispatchers.IO) {
          logPendingSlotOnTime(appCtx, slotGroup, nowMillis)
        }
      refreshTileStateFromRepository()
      if (confirmationMessage != null) {
        Toast.makeText(appCtx, confirmationMessage, Toast.LENGTH_SHORT).show()
      }
    }
  }

  private suspend fun refreshTileStateFromRepository() {
    val (slotGroup, hideMedNames) =
      withContext(Dispatchers.IO) {
        queryNextDueTimeSlotGroup(applicationContext) to
          ThemePreferencesRepository.peekOrReadHideMedicationNames(applicationContext)
      }
    val formatter = SystemDateTimeFormatter.fromContext(applicationContext)
    cachedSlotGroup = slotGroup
    hasLoadedInitialState = true
    applyPresentationToQsTile(
      QuickSettingsTilePresentation.fromSlotGroup(
        slotGroup = slotGroup,
        hideMedicationNames = hideMedNames,
        formatter = formatter,
      ),
    )
  }

  private fun applyPresentationToQsTile(presentation: QuickSettingsTilePresentation) {
    val tile = qsTile ?: return
    tile.state = presentation.tileState
    tile.label = presentation.label
    tile.subtitle = presentation.subtitle
    tile.contentDescription = presentation.contentDescription
    tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_med_tile)
    tile.updateTile()
  }

  private suspend fun logPendingSlotOnTime(
    appCtx: Context,
    slotGroup: NextDueTimeSlotGroup,
    nowMillis: Long,
  ): String? {
    val app = appCtx as? MedTrackerApplication ?: return null
    LiveDoseNotificationManager.dismissLiveDose(appCtx)

    val loggedItems =
      app.container.repository.markTimeSlotTakenByDateAndTime(
        scheduledDate = slotGroup.scheduledDate,
        scheduledTime = slotGroup.scheduledTime,
        nowMillis = nowMillis,
      )
    if (loggedItems.isEmpty()) return null

    app.container.notificationHelper.cancelSlotNotification(
      scheduledDate = slotGroup.scheduledDate,
      scheduledTime = slotGroup.scheduledTime,
    )
    loggedItems.forEach { item ->
      app.container.notificationHelper.cancelDoseNotification(
        medicationId = item.medication.id,
        scheduledDate = item.scheduledDate,
        scheduledTime = item.scheduledTime,
      )
    }
    updatePlacedMedTrackerWidgetsIfAny(appCtx)

    val hideMedNames = ThemePreferencesRepository.peekOrReadHideMedicationNames(appCtx)
    val displayTime = SystemDateTimeFormatter.fromContext(appCtx).formatTime(slotGroup.scheduledTime)
    return when {
      hideMedNames -> "Logged $displayTime ${AppFlavorConfig.itemShortPlural} ✓"
      loggedItems.size == 1 -> {
        val med = loggedItems.first().medication
        "Logged ${med.name} (${med.dosage})"
      }
      else -> "Logged ${loggedItems.size} ${AppFlavorConfig.itemPlural} ($displayTime)"
    }
  }

  companion object {
    /**
     * Notifies SystemUI that [MedTrackerTileService] state should refresh whenever doses or
     * schedules are updated in-app, via widget, or via notification actions.
     */
    fun requestTileSync(context: Context) {
      val appCtx = context.applicationContext
      runCatching {
        requestListeningState(appCtx, ComponentName(appCtx, MedTrackerTileService::class.java))
      }
    }

    private suspend fun queryNextDueTimeSlotGroup(context: Context): NextDueTimeSlotGroup? {
      val app = context.applicationContext as? MedTrackerApplication
      if (app != null) {
        return app.container.repository.getNextDueTimeSlotGroup()
      }
      val db = MedTrackerDatabase.getInstance(context)
      val zoneId = ZoneId.systemDefault()
      val today = LocalDate.now(zoneId)
      val tomorrow = today.plusDays(1)
      val activeMeds = db.medicationDao().getActiveMedicationsOnce()
      val logsToday = db.doseLogDao().getLogsForDateOnce(today.toString())
      val logsTomorrow = db.doseLogDao().getLogsForDateOnce(tomorrow.toString())
      return MedicationRepository.computeNextDueTimeSlotGroup(
        activeMedications = activeMeds,
        logsToday = logsToday,
        logsTomorrow = logsTomorrow,
        today = today,
        nowMillis = System.currentTimeMillis(),
        zoneId = zoneId,
      )
    }

    private fun buildOpenMainActivityPendingIntent(context: Context): PendingIntent {
      val intent =
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
          data = Uri.parse("medtracker://qs_open_main")
        }
      return PendingIntent.getActivity(
        context,
        "qs_open_main".hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    }

    private fun buildOverduePromptPendingIntent(
      context: Context,
      slotGroup: NextDueTimeSlotGroup,
    ): PendingIntent {
      val singleMedId =
        if (slotGroup.doses.size == 1) slotGroup.doses.first().medication.id else -1L
      val intent =
        Intent(context, OverdueDosePromptActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
          data =
            Uri.parse(
              "medtracker://qs_overdue/${slotGroup.scheduledDate}/${slotGroup.scheduledTime}",
            )
          putExtra(OverdueDosePromptActivity.EXTRA_MED_ID, singleMedId)
          putExtra(OverdueDosePromptActivity.EXTRA_SCHEDULED_DATE, slotGroup.scheduledDate)
          putExtra(OverdueDosePromptActivity.EXTRA_SCHEDULE_TIME_STR, slotGroup.scheduledTime)
          putExtra(OverdueDosePromptActivity.EXTRA_SCHEDULED_MILLIS, slotGroup.scheduledTimeMillis)
        }
      val requestCode = "qs_overdue:${slotGroup.scheduledDate}:${slotGroup.scheduledTime}".hashCode()
      return PendingIntent.getActivity(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    }
  }
}
