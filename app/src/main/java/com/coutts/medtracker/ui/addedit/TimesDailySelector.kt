package com.coutts.medtracker.ui.addedit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.domain.ScheduleTimeGenerator
import com.coutts.medtracker.ui.icons.AppIcons
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter
import com.coutts.medtracker.ui.util.rememberPixelHaptics

private val QUICK_DAILY_PRESETS = listOf(1, 2, 3, 4)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimesDailyScheduleSection(
  timesDaily: Int,
  scheduleTimes: List<String>,
  onTimesDailyChanged: (Int) -> Unit,
  onReminderSlotClick: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = rememberPixelHaptics()
  val systemFormatter = LocalSystemDateTimeFormatter.current
  var numericFieldText by rememberSaveable { mutableStateOf(timesDaily.toString()) }

  LaunchedEffect(timesDaily) {
    val currentParsed = numericFieldText.toIntOrNull()
    if (currentParsed != timesDaily) {
      numericFieldText = timesDaily.toString()
    }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
      shape = MaterialTheme.shapes.medium,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "[ $timesDaily ] times daily",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.semantics { heading() },
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedButton(
            onClick = {
              if (timesDaily > ScheduleTimeGenerator.MIN_TIMES_DAILY) {
                haptics.clockTick()
                val updated = timesDaily - 1
                numericFieldText = updated.toString()
                onTimesDailyChanged(updated)
              }
            },
            enabled = timesDaily > ScheduleTimeGenerator.MIN_TIMES_DAILY,
            modifier =
              Modifier
                .heightIn(min = 56.dp)
                .defaultMinSize(minWidth = 56.dp, minHeight = 56.dp)
                .semantics { contentDescription = "Decrease times daily" },
          ) {
            Icon(imageVector = AppIcons.Remove, contentDescription = null)
          }

          OutlinedTextField(
            value = numericFieldText,
            onValueChange = { raw ->
              val digitsOnly = raw.filter(Char::isDigit).take(2)
              numericFieldText = digitsOnly
              val parsed = digitsOnly.toIntOrNull()
              if (parsed != null) {
                val clamped = ScheduleTimeGenerator.clampTimesDaily(parsed)
                if (clamped != parsed) {
                  numericFieldText = clamped.toString()
                }
                onTimesDailyChanged(clamped)
              }
            },
            label = { Text("Times daily (1–12)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            textStyle =
              LocalTextStyle.current.copy(
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
              ),
            modifier =
              Modifier
                .weight(1f)
                .semantics { contentDescription = "Times per day input" },
          )

          OutlinedButton(
            onClick = {
              if (timesDaily < ScheduleTimeGenerator.MAX_TIMES_DAILY) {
                haptics.clockTick()
                val updated = timesDaily + 1
                numericFieldText = updated.toString()
                onTimesDailyChanged(updated)
              }
            },
            enabled = timesDaily < ScheduleTimeGenerator.MAX_TIMES_DAILY,
            modifier =
              Modifier
                .heightIn(min = 56.dp)
                .defaultMinSize(minWidth = 56.dp, minHeight = 56.dp)
                .semantics { contentDescription = "Increase times daily" },
          ) {
            Icon(imageVector = AppIcons.Add, contentDescription = null)
          }
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          QUICK_DAILY_PRESETS.forEach { preset ->
            val chipText = "${preset}x daily"
            FilterChip(
              selected = timesDaily == preset,
              onClick = {
                if (timesDaily != preset) {
                  haptics.clockTick()
                }
                numericFieldText = preset.toString()
                onTimesDailyChanged(preset)
              },
              label = { Text(chipText) },
              modifier =
                Modifier
                  .heightIn(min = 48.dp)
                  .semantics {
                    contentDescription =
                      if (preset == 1) "1 time daily preset" else "$preset times daily preset"
                  },
            )
          }
        }
      }
    }

    Text(
      text = "Daily Reminder Slots",
      style = MaterialTheme.typography.titleMedium,
      modifier = Modifier.semantics { heading() },
    )

    scheduleTimes.forEachIndexed { index, time24h ->
      val reminderNumber = index + 1
      val displayTime = systemFormatter.formatTime(time24h)
      Card(
        colors =
          CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
          ),
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(
              role = Role.Button,
              onClickLabel = "Edit Reminder $reminderNumber time",
              onClick = { onReminderSlotClick(index) },
            )
            .semantics {
              contentDescription =
                "Reminder $reminderNumber: $displayTime, tap to change reminder time"
            },
      ) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 56.dp)
              .padding(horizontal = 16.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = AppIcons.Snooze,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = "Reminder $reminderNumber: $displayTime",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
          }
          FilledTonalButton(
            onClick = { onReminderSlotClick(index) },
            modifier =
              Modifier
                .heightIn(min = 48.dp)
                .semantics {
                  contentDescription = "Change Reminder $reminderNumber, currently $displayTime"
                },
          ) {
            Icon(imageVector = AppIcons.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Edit")
          }
        }
      }
    }
  }
}
