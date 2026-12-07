package com.coutts.medtracker.ui.addedit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.data.model.PillColorPreset
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.components.MedicationTypeIcons
import com.coutts.medtracker.ui.components.resolvePillBadgeColors
import com.coutts.medtracker.ui.theme.GoogleSansFlexFamily

@Composable
fun MedicationShapeSelector(
  selectedIconType: MedicationIconType,
  onSelectIconType: (MedicationIconType) -> Unit,
  selectedPillColor: PillColorPreset = PillColorPreset.DEFAULT,
  modifier: Modifier = Modifier,
) {
  val selectedBadgeColors = resolvePillBadgeColors(selectedPillColor)
  val availableForms = MedicationIconType.availableForms()
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = if (AppFlavorConfig.isSupplementFlavor) "Supplement Form" else "Medication Form",
      style = MaterialTheme.typography.titleMedium,
      fontFamily = GoogleSansFlexFamily,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.semantics { heading() },
    )

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .selectableGroup(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      availableForms.forEach { option ->
        val isSelected = selectedIconType == option
        val cardShape = RoundedCornerShape(18.dp)
        val containerColor =
          if (isSelected) {
            selectedBadgeColors.containerColor
          } else {
            MaterialTheme.colorScheme.surfaceContainerLow
          }
        val contentColor =
          if (isSelected) {
            selectedBadgeColors.contentColor
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          }
        val borderStroke =
          if (isSelected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
          } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
          }

        Surface(
          shape = cardShape,
          color = containerColor,
          contentColor = contentColor,
          border = borderStroke,
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 76.dp)
              .clip(cardShape)
              .selectable(
                selected = isSelected,
                onClick = { onSelectIconType(option) },
                role = Role.RadioButton,
              )
              .semantics {
                contentDescription = "Medication Shape: ${option.label}"
                stateDescription = if (isSelected) "Selected" else "Not selected"
              },
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
          ) {
            Icon(
              imageVector = MedicationTypeIcons.imageVectorFor(option),
              contentDescription = null,
              tint = contentColor,
              modifier = Modifier.size(26.dp),
            )
            Text(
              text = option.shortLabel,
              style = MaterialTheme.typography.labelLarge,
              fontFamily = GoogleSansFlexFamily,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              color = contentColor,
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}
