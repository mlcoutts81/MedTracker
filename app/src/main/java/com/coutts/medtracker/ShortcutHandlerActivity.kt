package com.coutts.medtracker

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.Medication
import com.coutts.medtracker.domain.PrnSafetyEvaluator
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.widget.updatePlacedMedTrackerWidgetsIfAny
import kotlinx.coroutines.launch

class ShortcutHandlerActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val action = intent?.action
    val app = application as? MedTrackerApplication
    if (app == null || (action != ACTION_LOG_NEXT_DOSE && action != ACTION_LOG_SPECIFIC_MED)) {
      finishSilently()
      return
    }

    lifecycleScope.launch {
      try {
        when (action) {
          ACTION_LOG_SPECIFIC_MED -> handleSpecificMedicationShortcut(app)
          ACTION_LOG_NEXT_DOSE -> handleNextDoseOrSpokenShortcut(app)
        }
      } finally {
        finishSilently()
      }
    }
  }

  private suspend fun handleSpecificMedicationShortcut(app: MedTrackerApplication) {
    val medId = extractMedicationId()
    if (medId <= 0L) return

    val targetMed = app.container.repository.getMedicationById(medId)
    if (targetMed == null) {
      Toast.makeText(
        applicationContext,
        "${AppFlavorConfig.itemSingularTitle} not found",
        Toast.LENGTH_SHORT,
      ).show()
      return
    }

    if (!checkPrnSafetyOrLaunchWarningDialog(app, targetMed)) {
      return
    }

    val logged = app.container.repository.logSpecificMedicationDose(medId)
    if (logged != null) {
      LiveDoseNotificationManager.dismissLiveDose(applicationContext)
      app.container.notificationHelper.cancelDoseNotification(
        medicationId = logged.medication.id,
        scheduledDate = logged.scheduledDate,
        scheduledTime = logged.scheduledTime,
      )
      triggerBriefConfirmationVibration()
      Toast.makeText(
        applicationContext,
        "Logged ${logged.medication.name} (${logged.medication.dosage})",
        Toast.LENGTH_SHORT,
      ).show()
    }
  }

  private suspend fun handleNextDoseOrSpokenShortcut(app: MedTrackerApplication) {
    val spokenThingName = intent?.getStringExtra(EXTRA_THING_NAME)?.trim().orEmpty()
    val matchedSpecificId =
      if (spokenThingName.isNotEmpty()) {
        app.container.repository.findMedicationIdByName(spokenThingName)
      } else {
        null
      }

    if (matchedSpecificId != null) {
      val targetMed = app.container.repository.getMedicationById(matchedSpecificId)
      if (targetMed != null && !checkPrnSafetyOrLaunchWarningDialog(app, targetMed)) {
        return
      }

      val logged = app.container.repository.logSpecificMedicationDose(matchedSpecificId)
      if (logged != null) {
        LiveDoseNotificationManager.dismissLiveDose(applicationContext)
        app.container.notificationHelper.cancelDoseNotification(
          medicationId = logged.medication.id,
          scheduledDate = logged.scheduledDate,
          scheduledTime = logged.scheduledTime,
        )
        triggerBriefConfirmationVibration()
        Toast.makeText(
          applicationContext,
          "Logged ${logged.medication.name} (${logged.medication.dosage})",
          Toast.LENGTH_SHORT,
        ).show()
        return
      }
    }

    val loggedDose = app.container.repository.logNextDueDose()
    if (loggedDose != null) {
      LiveDoseNotificationManager.dismissLiveDose(applicationContext)
      app.container.notificationHelper.cancelDoseNotification(
        medicationId = loggedDose.medication.id,
        scheduledDate = loggedDose.scheduledDate,
        scheduledTime = loggedDose.scheduledTime,
      )
      triggerBriefConfirmationVibration()
      Toast.makeText(
        applicationContext,
        "Logged ${loggedDose.medication.name} (${loggedDose.medication.dosage})",
        Toast.LENGTH_SHORT,
      ).show()
    } else {
      LiveDoseNotificationManager.dismissLiveDose(applicationContext)
      updatePlacedMedTrackerWidgetsIfAny(applicationContext)
      Toast.makeText(
        applicationContext,
        "All scheduled ${AppFlavorConfig.dosePlural} for today are already taken",
        Toast.LENGTH_SHORT,
      ).show()
    }
  }

  /**
   * Evaluates PRN minimum safe interval and 24-hour maximum dose cap before logging.
   * Returns true if safe to proceed, or false after showing a Toast warning and routing to
   * MainActivity with EXTRA_PRN_WARNING_MED_ID for explicit user override confirmation.
   */
  private suspend fun checkPrnSafetyOrLaunchWarningDialog(
    app: MedTrackerApplication,
    medication: Medication,
  ): Boolean {
    if (medication.frequencyType != FrequencyType.AS_NEEDED) return true

    val nowMillis = System.currentTimeMillis()
    val safetyStatus = app.container.repository.evaluatePrnSafety(medication, nowMillis)
    if (safetyStatus.isSafeToTake) return true

    val remainingMillis =
      if (safetyStatus.remainingCooldownMillis > 0L) {
        safetyStatus.remainingCooldownMillis
      } else {
        ((safetyStatus.dailyLimitResetMillis ?: nowMillis) - nowMillis).coerceAtLeast(60_000L)
      }
    val formattedRemaining = PrnSafetyEvaluator.formatDurationHoursMinutes(remainingMillis)
    val toastMessage =
      if (AppFlavorConfig.isSupplementFlavor) {
        "${medication.name}: spacing interval remaining ($formattedRemaining)"
      } else {
        "Warning: ${medication.name} safe in $formattedRemaining"
      }

    Toast.makeText(
      applicationContext,
      toastMessage,
      Toast.LENGTH_LONG,
    ).show()

    val warningIntent =
      Intent(applicationContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_PRN_WARNING_MED_ID, medication.id)
      }
    startActivity(warningIntent)
    return false
  }

  private fun extractMedicationId(): Long {
    val currentIntent = intent ?: return -1L
    val longValue = currentIntent.getLongExtra(EXTRA_MED_ID, -1L)
    if (longValue > 0L) return longValue
    val intValue = currentIntent.getIntExtra(EXTRA_MED_ID, -1)
    if (intValue > 0) return intValue.toLong()
    return currentIntent.getStringExtra(EXTRA_MED_ID)?.toLongOrNull() ?: -1L
  }

  private fun triggerBriefConfirmationVibration() {
    runCatching {
      val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          (getSystemService(VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
          @Suppress("DEPRECATION")
          getSystemService(VIBRATOR_SERVICE) as? Vibrator
        }
      if (vibrator?.hasVibrator() == true) {
        vibrator.vibrate(VibrationEffect.createOneShot(40L, VibrationEffect.DEFAULT_AMPLITUDE))
      }
    }
  }

  private fun finishSilently() {
    finish()
    overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
  }

  companion object {
    val ACTION_LOG_NEXT_DOSE: String = "${BuildConfig.APPLICATION_ID}.ACTION_LOG_NEXT_DOSE"
    val ACTION_LOG_SPECIFIC_MED: String = "${BuildConfig.APPLICATION_ID}.ACTION_LOG_SPECIFIC_MED"
    const val EXTRA_MED_ID = "EXTRA_MED_ID"
    const val EXTRA_THING_NAME = "thingName"
  }
}
