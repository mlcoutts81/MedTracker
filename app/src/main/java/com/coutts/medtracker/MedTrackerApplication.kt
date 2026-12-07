package com.coutts.medtracker

import android.app.Application
import android.content.Context
import androidx.room.withTransaction
import com.coutts.medtracker.alarm.AlarmScheduler
import com.coutts.medtracker.alarm.NotificationHelper
import com.coutts.medtracker.data.MedicationRepository
import com.coutts.medtracker.data.local.MedTrackerDatabase
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.notifications.RefillAlertManager
import com.coutts.medtracker.shortcuts.DynamicShortcutHelper
import com.coutts.medtracker.shortcuts.ShortcutSyncContract
import com.coutts.medtracker.tile.MedTrackerTileService
import com.coutts.medtracker.ui.settings.ThemePreferencesRepository
import com.coutts.medtracker.ui.settings.ThemePreferencesStore
import com.coutts.medtracker.widget.WidgetRefresherContract
import com.coutts.medtracker.widget.updatePlacedMedTrackerWidgetsIfAny

class AppContainer(context: Context) {
  val appContext: Context = context.applicationContext

  val database: MedTrackerDatabase by lazy {
    MedTrackerDatabase.getInstance(appContext)
  }

  val themePreferencesRepository: ThemePreferencesStore by lazy {
    ThemePreferencesRepository(appContext)
  }

  val alarmScheduler: AlarmScheduler by lazy {
    AlarmScheduler(appContext)
  }

  val notificationHelper: NotificationHelper by lazy {
    NotificationHelper(appContext).also { it.ensureNotificationChannel() }
  }

  val liveDoseNotificationManager: LiveDoseNotificationManager by lazy {
    LiveDoseNotificationManager(appContext).also { it.ensureLiveUpdateChannel() }
  }

  val refillAlertManager: RefillAlertManager by lazy {
    RefillAlertManager(appContext).also { it.ensureRefillAlertChannel() }
  }

  val widgetRefresher: WidgetRefresherContract by lazy {
    WidgetRefresherContract {
      runCatching {
        MedTrackerTileService.requestTileSync(appContext)
        updatePlacedMedTrackerWidgetsIfAny(appContext)
      }
    }
  }

  val shortcutSyncer: ShortcutSyncContract by lazy {
    ShortcutSyncContract { medications ->
      runCatching {
        DynamicShortcutHelper.syncMedicationShortcuts(appContext, medications)
      }
    }
  }

  val repository: MedicationRepository by lazy {
    MedicationRepository(
      medicationDao = database.medicationDao(),
      doseLogDao = database.doseLogDao(),
      alarmScheduler = alarmScheduler,
      liveUpdateController = liveDoseNotificationManager,
      refillAlertController = refillAlertManager,
      widgetRefresher = widgetRefresher,
      shortcutSyncer = shortcutSyncer,
      transactionRunner = { block -> database.withTransaction { block() } },
    )
  }
}

class MedTrackerApplication : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    container.notificationHelper.ensureNotificationChannel()
    container.liveDoseNotificationManager.ensureLiveUpdateChannel()
    container.refillAlertManager.ensureRefillAlertChannel()
  }
}
