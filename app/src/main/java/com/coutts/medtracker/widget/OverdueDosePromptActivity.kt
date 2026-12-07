package com.coutts.medtracker.widget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.coutts.medtracker.MedTrackerApplication
import com.coutts.medtracker.data.schedule.ScheduleCalculator
import com.coutts.medtracker.domain.AdherenceCalendarCalculator
import com.coutts.medtracker.domain.DoseIntakeTimeChoice
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.ui.settings.ThemePreferences
import com.coutts.medtracker.ui.theme.GoogleSansFlexFamily
import com.coutts.medtracker.ui.theme.MedTrackerTheme
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

/**
 * Translucent no-title-bar home-screen dialog activity launched from [MedTrackerWidget] whenever
 * an overdue individual tablet or overdue batch "Take All" button is tapped (>15m past due).
 */
class OverdueDosePromptActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val app = application as? MedTrackerApplication
    if (app == null) {
      finishImmediately()
      return
    }

    val medId = extractLongExtra(EXTRA_MED_ID, defaultValue = -1L)
    val rawScheduleTimeStr = intent?.getStringExtra(EXTRA_SCHEDULE_TIME_STR)?.trim().orEmpty()
    val rawScheduledMillis = extractLongExtra(EXTRA_SCHEDULED_MILLIS, defaultValue = 0L)
    val zoneId = ZoneId.systemDefault()

    val resolvedScheduledDate =
      intent?.getStringExtra(EXTRA_SCHEDULED_DATE)?.takeIf { it.isNotBlank() }
        ?: if (rawScheduledMillis > 0L) {
          Instant.ofEpochMilli(rawScheduledMillis).atZone(zoneId).toLocalDate().toString()
        } else {
          LocalDate.now(zoneId).toString()
        }

    val resolvedScheduleTimeStr =
      if (rawScheduleTimeStr.isNotBlank()) {
        rawScheduleTimeStr
      } else if (rawScheduledMillis > 0L) {
        AdherenceCalendarCalculator.formatClock24h(rawScheduledMillis, zoneId)
      } else {
        ""
      }

    if (medId <= 0L && resolvedScheduleTimeStr.isBlank()) {
      finishImmediately()
      return
    }

    val resolvedScheduledMillis =
      if (rawScheduledMillis > 0L) {
        rawScheduledMillis
      } else {
        ScheduleCalculator.scheduledEpochForDateAndTime(
          dateString = resolvedScheduledDate,
          time24h = resolvedScheduleTimeStr.ifBlank { "08:00" },
          zoneId = zoneId,
        )
      }

    setContent {
      val themePrefs by
        app.container.themePreferencesRepository.themePreferencesFlow.collectAsStateWithLifecycle(
          initialValue = ThemePreferences(),
        )
      var loadedMedHeader by remember { mutableStateOf<String?>(null) }
      var effectiveTimeStr by remember {
        mutableStateOf(resolvedScheduleTimeStr.ifBlank { "08:00" })
      }
      var isSubmitting by remember { mutableStateOf(false) }

      LaunchedEffect(medId, resolvedScheduleTimeStr) {
        if (medId > 0L) {
          val med = app.container.repository.getMedicationById(medId)
          if (med != null) {
            val slot =
              resolvedScheduleTimeStr.ifBlank {
                med.scheduledTimes.firstOrNull().orEmpty().ifBlank { "08:00" }
              }
            effectiveTimeStr = slot
            loadedMedHeader =
              if (med.dosage.isNotBlank()) {
                "${med.name} (${med.dosage})"
              } else {
                med.name
              }
          }
        }
      }

      MedTrackerTheme(
        themeMode = themePrefs.themeMode,
        pureBlackOled = themePrefs.pureBlackOled,
        dynamicColor = themePrefs.useDynamicColor,
        useDyslexicFont = themePrefs.useDyslexicFont,
      ) {
        val systemFormatter = LocalSystemDateTimeFormatter.current
        val displaySlotTime = systemFormatter.formatTime(effectiveTimeStr)
        val subtitle =
          when {
            loadedMedHeader != null -> "$loadedMedHeader • Scheduled for $displaySlotTime"
            medId > 0L -> "Scheduled for $displaySlotTime"
            else -> "All pending ${AppFlavorConfig.itemPlural} scheduled for $displaySlotTime"
          }
        OverdueDoseChoiceAlertDialog(
          subjectSummary = subtitle,
          scheduledTime24h = effectiveTimeStr,
          enabled = !isSubmitting,
          onSelectChoice = { choice ->
            if (isSubmitting) return@OverdueDoseChoiceAlertDialog
            isSubmitting = true
            commitChoiceAndFinish(
              app = app,
              medId = medId,
              scheduledDate = resolvedScheduledDate,
              scheduledTime = effectiveTimeStr,
              scheduledTimeMillis = resolvedScheduledMillis,
              choice = choice,
            )
          },
          onCancel = { finishImmediately() },
        )
      }
    }
  }

  private fun commitChoiceAndFinish(
    app: MedTrackerApplication,
    medId: Long,
    scheduledDate: String,
    scheduledTime: String,
    scheduledTimeMillis: Long,
    choice: DoseIntakeTimeChoice,
  ) {
    lifecycleScope.launch {
      try {
        val nowMillis = System.currentTimeMillis()
        LiveDoseNotificationManager.dismissLiveDose(applicationContext)

        if (medId > 0L) {
          // Ensure exact scheduledTimeMillis is honored when Taken On Time is chosen
          app.container.repository.markDoseTakenWithExplicitScheduleMillis(
            medicationId = medId,
            scheduledDate = scheduledDate,
            scheduledTime = scheduledTime,
            scheduledEpochMillis = scheduledTimeMillis,
            nowMillis = nowMillis,
            intakeChoice = choice,
          )
          app.container.notificationHelper.cancelDoseNotification(
            medicationId = medId,
            scheduledDate = scheduledDate,
            scheduledTime = scheduledTime,
          )
        } else {
          val loggedItems =
            app.container.repository.markTimeSlotTakenByDateAndTime(
              scheduledDate = scheduledDate,
              scheduledTime = scheduledTime,
              nowMillis = nowMillis,
              intakeChoice = choice,
            )
          loggedItems.forEach { item ->
            app.container.notificationHelper.cancelDoseNotification(
              medicationId = item.medication.id,
              scheduledDate = item.scheduledDate,
              scheduledTime = item.scheduledTime,
            )
          }
        }

      } finally {
        finishImmediately()
      }
    }
  }

  private fun extractLongExtra(key: String, defaultValue: Long): Long {
    val currentIntent = intent ?: return defaultValue
    if (!currentIntent.hasExtra(key)) return defaultValue
    val longVal = currentIntent.getLongExtra(key, Long.MIN_VALUE)
    if (longVal != Long.MIN_VALUE) return longVal
    val intVal = currentIntent.getIntExtra(key, Int.MIN_VALUE)
    if (intVal != Int.MIN_VALUE) return intVal.toLong()
    return currentIntent.getStringExtra(key)?.toLongOrNull() ?: defaultValue
  }

  private fun finishImmediately() {
    finish()
    overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
  }

  companion object {
    const val EXTRA_MED_ID = "EXTRA_MED_ID"
    const val EXTRA_SCHEDULE_TIME_STR = "EXTRA_SCHEDULE_TIME_STR"
    const val EXTRA_SCHEDULED_MILLIS = "EXTRA_SCHEDULED_MILLIS"
    const val EXTRA_SCHEDULED_DATE = "EXTRA_SCHEDULED_DATE"
  }
}

@Composable
private fun OverdueDoseChoiceAlertDialog(
  subjectSummary: String,
  scheduledTime24h: String,
  enabled: Boolean,
  onSelectChoice: (DoseIntakeTimeChoice) -> Unit,
  onCancel: () -> Unit,
) {
  val systemFormatter = LocalSystemDateTimeFormatter.current
  val displayScheduledTime = systemFormatter.formatTime(scheduledTime24h)
  val displayCurrentTime = systemFormatter.formatEpochTime(System.currentTimeMillis())

  AlertDialog(
    onDismissRequest = onCancel,
    shape = RoundedCornerShape(28.dp),
    icon = {
      Icon(
        imageVector = Icons.Rounded.AccessTime,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(30.dp),
      )
    },
    title = {
      Text(
        text =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Serving logged now or on time?"
          } else {
            "Medication taken now or on time?"
          },
        style = MaterialTheme.typography.headlineSmall,
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = subjectSummary,
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
          onClick = { onSelectChoice(DoseIntakeTimeChoice.TAKEN_ON_TIME) },
          enabled = enabled,
          shape = CircleShape,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 56.dp)
              .semantics {
                contentDescription =
                  "Taken On Time ($displayScheduledTime): log dose at scheduled time $displayScheduledTime"
              },
        ) {
          Icon(
            imageVector = Icons.Rounded.EventAvailable,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Taken On Time ($displayScheduledTime)",
            style = MaterialTheme.typography.labelLarge,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
          )
        }

        FilledTonalButton(
          onClick = { onSelectChoice(DoseIntakeTimeChoice.TAKEN_NOW) },
          enabled = enabled,
          shape = CircleShape,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 56.dp)
              .semantics {
                contentDescription =
                  "Taken Now ($displayCurrentTime): log dose at current time $displayCurrentTime"
              },
        ) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Taken Now ($displayCurrentTime)",
            style = MaterialTheme.typography.labelLarge,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
          )
        }

        OutlinedButton(
          onClick = onCancel,
          enabled = enabled,
          shape = CircleShape,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .semantics { contentDescription = "Cancel overdue dose prompt" },
        ) {
          Text(
            text = "Cancel",
            style = MaterialTheme.typography.labelLarge,
            fontFamily = GoogleSansFlexFamily,
          )
        }
      }
    },
    confirmButton = {},
    dismissButton = {},
  )
}
