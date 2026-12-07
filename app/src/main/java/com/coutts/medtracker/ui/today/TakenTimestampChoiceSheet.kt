package com.coutts.medtracker.ui.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.domain.DoseIntakeTimeChoice
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.theme.GoogleSansFlexFamily
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TakenTimestampChoiceSheet(
  subjectSummary: String,
  scheduledTime24h: String,
  defaultToOnTime: Boolean = true,
  nowMillis: Long = System.currentTimeMillis(),
  onSelectChoice: (DoseIntakeTimeChoice) -> Unit,
  onDismiss: () -> Unit,
) {
  val systemFormatter = LocalSystemDateTimeFormatter.current
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
  val displayScheduledTime = systemFormatter.formatTime(scheduledTime24h)
  val displayCurrentTime = systemFormatter.formatEpochTime(nowMillis)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    sheetMaxWidth = 640.dp,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.AccessTime,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(28.dp),
        )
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
      }

      Text(
        text = subjectSummary,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (defaultToOnTime) {
        Button(
          onClick = { onSelectChoice(DoseIntakeTimeChoice.TAKEN_ON_TIME) },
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
                  "Taken On Time ($displayScheduledTime): log at scheduled time $displayScheduledTime"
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
          shape = CircleShape,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 56.dp)
              .semantics {
                contentDescription =
                  "Taken Now ($displayCurrentTime): log with current time $displayCurrentTime"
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
      } else {
        Button(
          onClick = { onSelectChoice(DoseIntakeTimeChoice.TAKEN_NOW) },
          shape = CircleShape,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 56.dp)
              .semantics {
                contentDescription =
                  "Taken Now ($displayCurrentTime): log with current time $displayCurrentTime"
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

        FilledTonalButton(
          onClick = { onSelectChoice(DoseIntakeTimeChoice.TAKEN_ON_TIME) },
          shape = CircleShape,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 56.dp)
              .semantics {
                contentDescription =
                  "Taken On Time ($displayScheduledTime): log at scheduled time $displayScheduledTime"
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
      }

      OutlinedButton(
        onClick = onDismiss,
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { contentDescription = "Cancel dose logging" },
      ) {
        Text(
          text = "Cancel",
          style = MaterialTheme.typography.labelLarge,
          fontFamily = GoogleSansFlexFamily,
        )
      }
    }
  }
}
