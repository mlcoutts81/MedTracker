package com.coutts.medtracker.ui.shortcuts

import android.content.Intent
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.MedTrackerApplication
import com.coutts.medtracker.ShortcutHandlerActivity
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.Medication
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.tile.MedTrackerTileService
import com.coutts.medtracker.ui.settings.ThemePreferencesRepository
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import com.coutts.medtracker.widget.updatePlacedMedTrackerWidgetsIfAny
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Zero-UI, translucent trampoline activity (`@style/Theme.MedTracker.Transparent`,
 * `excludeFromRecents="true"`, `noHistory="true"`) that executes home-screen quick-log shortcuts
 * on [Dispatchers.IO] without launching [com.coutts.medtracker.MainActivity] or triggering the
 * full-app Biometric lock prompt.
 */
class QuickShortcutTrampolineActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
    overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
    super.onCreate(savedInstanceState)

    val incomingIntent = intent
    val action = incomingIntent?.action
    val app = application as? MedTrackerApplication
    if (app == null || !isSupportedAction(action)) {
      finishWithoutAnimation()
      return
    }

    lifecycleScope.launch {
      try {
        val outcome =
          withContext(Dispatchers.IO) {
            executeQuickLogAction(app, action.orEmpty(), incomingIntent)
          }
        if (outcome.triggerHapticConfirmation) {
          triggerCrispHapticPulse()
        }
        if (!outcome.toastMessage.isNullOrBlank()) {
          Toast.makeText(
            applicationContext,
            outcome.toastMessage,
            if (outcome.longToast) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
          ).show()
        }
      } finally {
        finishWithoutAnimation()
      }
    }
  }

  private data class QuickLogOutcome(
    val toastMessage: String?,
    val triggerHapticConfirmation: Boolean = false,
    val longToast: Boolean = false,
  )

  private suspend fun executeQuickLogAction(
    app: MedTrackerApplication,
    action: String,
    incomingIntent: Intent?,
  ): QuickLogOutcome {
    val appCtx = app.applicationContext
    val hideMedNames = ThemePreferencesRepository.peekOrReadHideMedicationNames(appCtx)

    return when (action) {
      ACTION_QUICK_LOG_PRN_MED,
      ShortcutHandlerActivity.ACTION_LOG_SPECIFIC_MED -> {
        val medId = extractMedicationId(incomingIntent)
        if (medId <= 0L) {
          return QuickLogOutcome(toastMessage = null)
        }
        val medication = app.container.repository.getMedicationById(medId)
          ?: return QuickLogOutcome(
            toastMessage = "${AppFlavorConfig.itemSingularTitle} not found",
          )
        logSpecificOrPrnMedication(app, medication, hideMedNames)
      }
      ACTION_QUICK_LOG_NEXT_DUE,
      ShortcutHandlerActivity.ACTION_LOG_NEXT_DOSE -> {
        val spokenName =
          incomingIntent?.getStringExtra(ShortcutHandlerActivity.EXTRA_THING_NAME)?.trim().orEmpty()
        if (spokenName.isNotEmpty()) {
          val matchedId = app.container.repository.findMedicationIdByName(spokenName)
          val matchedMed = matchedId?.let { app.container.repository.getMedicationById(it) }
          if (matchedMed != null) {
            return logSpecificOrPrnMedication(app, matchedMed, hideMedNames)
          }
        }
        logEarliestDueSlotToday(app, hideMedNames)
      }
      else -> QuickLogOutcome(toastMessage = null)
    }
  }

  private suspend fun logSpecificOrPrnMedication(
    app: MedTrackerApplication,
    medication: Medication,
    hideMedNames: Boolean,
  ): QuickLogOutcome {
    val appCtx = app.applicationContext
    val nowMillis = System.currentTimeMillis()

    if (medication.frequencyType == FrequencyType.AS_NEEDED) {
      val safetyStatus = app.container.repository.evaluatePrnSafety(medication, nowMillis)
      if (!safetyStatus.isSafeToTake) {
        val readyMillis =
          safetyStatus.effectiveReadyTimeMillis
            ?: safetyStatus.nextSafeTimeMillis
            ?: safetyStatus.dailyLimitResetMillis
            ?: (nowMillis + 60_000L)
        val nextSafeTimeText =
          SystemDateTimeFormatter.fromContext(appCtx).formatEpochTime(readyMillis)
        return QuickLogOutcome(
          toastMessage =
            if (AppFlavorConfig.isSupplementFlavor) {
              "Spacing timer: next serving at $nextSafeTimeText"
            } else {
              "Cooldown active: next safe dose at $nextSafeTimeText"
            },
          triggerHapticConfirmation = false,
          longToast = true,
        )
      }

      app.container.repository.logAsNeededDoseTaken(
        medicationId = medication.id,
        nowMillis = nowMillis,
      )
      MedTrackerTileService.requestTileSync(appCtx)
      updatePlacedMedTrackerWidgetsIfAny(appCtx)

      val refreshedMed = app.container.repository.getMedicationById(medication.id)
      val toast =
        if (!medication.trackStock) {
          if (hideMedNames) {
            "Logged ${AppFlavorConfig.doseSingular} ✓"
          } else {
            "Logged: ${medication.name} ✓"
          }
        } else {
          val remaining =
            refreshedMed?.remainingPillCount
              ?: (medication.remainingPillCount - medication.effectiveUnitsPerDose).coerceAtLeast(0)
          val remainingLabel =
            if (medication.isInhaler) {
              val puffNoun = if (remaining == 1) "puff" else "puffs"
              "$remaining $puffNoun left"
            } else {
              "$remaining left"
            }
          if (hideMedNames) {
            "Logged ${AppFlavorConfig.doseSingular} ✓ • $remainingLabel"
          } else {
            "Logged: ${medication.name} • $remainingLabel"
          }
        }
      return QuickLogOutcome(
        toastMessage = toast,
        triggerHapticConfirmation = true,
      )
    }

    // Scheduled medication fallback
    val logged = app.container.repository.logSpecificMedicationDose(medication.id)
      ?: return QuickLogOutcome(toastMessage = "No pending dose found today")

    LiveDoseNotificationManager.dismissLiveDose(appCtx)
    app.container.notificationHelper.cancelDoseNotification(
      medicationId = logged.medication.id,
      scheduledDate = logged.scheduledDate,
      scheduledTime = logged.scheduledTime,
    )
    MedTrackerTileService.requestTileSync(appCtx)
    updatePlacedMedTrackerWidgetsIfAny(appCtx)

    val toast =
      if (hideMedNames) {
        "Logged scheduled dose ✓"
      } else {
        "Logged: ${logged.medication.name} ✓"
      }
    return QuickLogOutcome(
      toastMessage = toast,
      triggerHapticConfirmation = true,
    )
  }

  private suspend fun logEarliestDueSlotToday(
    app: MedTrackerApplication,
    hideMedNames: Boolean,
  ): QuickLogOutcome {
    val appCtx = app.applicationContext
    val nowMillis = System.currentTimeMillis()
    val nextSlot = app.container.repository.getNextDueTimeSlotGroup(nowMillis = nowMillis)

    if (nextSlot == null || nextSlot.isTomorrow || nextSlot.doses.isEmpty()) {
      LiveDoseNotificationManager.dismissLiveDose(appCtx)
      updatePlacedMedTrackerWidgetsIfAny(appCtx)
      return QuickLogOutcome(
        toastMessage = "All scheduled doses for today are already taken",
        triggerHapticConfirmation = false,
      )
    }

    LiveDoseNotificationManager.dismissLiveDose(appCtx)
    val loggedItems =
      app.container.repository.markTimeSlotTakenByDateAndTime(
        scheduledDate = nextSlot.scheduledDate,
        scheduledTime = nextSlot.scheduledTime,
        nowMillis = nowMillis,
      )
    if (loggedItems.isEmpty()) {
      updatePlacedMedTrackerWidgetsIfAny(appCtx)
      return QuickLogOutcome(
        toastMessage = "All scheduled doses for today are already taken",
        triggerHapticConfirmation = false,
      )
    }

    app.container.notificationHelper.cancelSlotNotification(
      scheduledDate = nextSlot.scheduledDate,
      scheduledTime = nextSlot.scheduledTime,
    )
    loggedItems.forEach { item ->
      app.container.notificationHelper.cancelDoseNotification(
        medicationId = item.medication.id,
        scheduledDate = item.scheduledDate,
        scheduledTime = item.scheduledTime,
      )
    }
    MedTrackerTileService.requestTileSync(appCtx)
    updatePlacedMedTrackerWidgetsIfAny(appCtx)

    val displaySlotTime =
      SystemDateTimeFormatter.fromContext(appCtx).formatTime(nextSlot.scheduledTime)
    val toast =
      when {
        hideMedNames || loggedItems.size > 1 ->
          "Logged $displaySlotTime ${AppFlavorConfig.itemShortPlural} ✓"
        else -> "Logged $displaySlotTime • ${loggedItems.first().medication.name} ✓"
      }
    return QuickLogOutcome(
      toastMessage = toast,
      triggerHapticConfirmation = true,
    )
  }

  private fun extractMedicationId(incomingIntent: Intent?): Long {
    if (incomingIntent == null) return -1L
    val longValue = incomingIntent.getLongExtra(EXTRA_MED_ID, -1L)
    if (longValue > 0L) return longValue
    val intValue = incomingIntent.getIntExtra(EXTRA_MED_ID, -1)
    if (intValue > 0) return intValue.toLong()
    return incomingIntent.getStringExtra(EXTRA_MED_ID)?.toLongOrNull() ?: -1L
  }

  private fun triggerCrispHapticPulse() {
    runCatching {
      val vibratorManager = getSystemService(VibratorManager::class.java)
      val vibrator: Vibrator? = vibratorManager?.defaultVibrator
      vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
    }
  }

  private fun finishWithoutAnimation() {
    finish()
    overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
  }

  companion object {
    val ACTION_QUICK_LOG_NEXT_DUE: String =
      "${BuildConfig.APPLICATION_ID}.ACTION_QUICK_LOG_NEXT_DUE"
    val ACTION_QUICK_LOG_PRN_MED: String =
      "${BuildConfig.APPLICATION_ID}.ACTION_QUICK_LOG_PRN_MED"
    const val EXTRA_MED_ID = "med_id"

    private val HH_MM_FORMATTER: DateTimeFormatter =
      DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    fun isSupportedAction(action: String?): Boolean {
      return action == ACTION_QUICK_LOG_NEXT_DUE ||
        action == ACTION_QUICK_LOG_PRN_MED ||
        action == ShortcutHandlerActivity.ACTION_LOG_NEXT_DOSE ||
        action == ShortcutHandlerActivity.ACTION_LOG_SPECIFIC_MED
    }

    fun formatTime24h(
      epochMillis: Long,
      zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
      return Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(HH_MM_FORMATTER)
    }
  }
}
