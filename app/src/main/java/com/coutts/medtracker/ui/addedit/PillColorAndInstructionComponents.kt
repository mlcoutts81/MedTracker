package com.coutts.medtracker.ui.addedit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.data.model.PillColorPreset
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.components.resolvePillBadgeColors
import com.coutts.medtracker.ui.theme.GoogleSansFlexFamily

val QUICK_INSTRUCTION_SUGGESTIONS: List<String> =
  listOf(
    "With food",
    "After meals",
    "Empty stomach",
    "Plenty of water",
    "May cause drowsiness",
  )

val SUPPLEMENT_INSTRUCTION_SUGGESTIONS: List<String> =
  listOf(
    "With meal",
    "Post-workout",
    "Morning routine",
    "Mix with water",
    "Evening wind-down",
  )

val INHALER_INSTRUCTION_SUGGESTIONS: List<String> =
  listOf(
    "Shake well before use",
    "Rinse mouth after use",
    "Use with spacer",
    "Breathe in slowly & hold",
  )

/**
 * Pure helper that toggles [suggestion] inside [currentNote] cleanly (populating when blank,
 * appending `, <suggestion>` when absent, or removing it when tapped again).
 */
fun toggleInstructionSuggestion(currentNote: String, suggestion: String): String {
  val existingTokens =
    currentNote
      .split(",")
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .toMutableList()

  val existingIdx = existingTokens.indexOfFirst { it.equals(suggestion, ignoreCase = true) }
  if (existingIdx >= 0) {
    existingTokens.removeAt(existingIdx)
  } else {
    existingTokens.add(suggestion)
  }
  return existingTokens.joinToString(", ")
}

fun isInstructionSuggestionSelected(currentNote: String, suggestion: String): Boolean {
  return currentNote
    .split(",")
    .map { it.trim() }
    .any { it.equals(suggestion, ignoreCase = true) }
}

/**
 * Compact FlowRow of accessible circular colour swatches right under the Medication Form
 * selector so users can optionally match their physical tablet, capsule, or inhaler colour
 * (e.g. Sky Blue reliever, Coral/Amber/Lilac Purple preventer).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PillColorSelector(
  selectedPillColor: PillColorPreset,
  onSelectPillColor: (PillColorPreset) -> Unit,
  isInhaler: Boolean = false,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text =
          when {
            AppFlavorConfig.isSupplementFlavor -> "Badge Colour (Optional)"
            isInhaler -> "Inhaler Colour (Optional)"
            else -> "Pill Colour (Optional)"
          },
        style = MaterialTheme.typography.titleMedium,
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.semantics { heading() },
      )
      Text(
        text = selectedPillColor.label,
        style = MaterialTheme.typography.labelLarge,
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.primary,
      )
    }

    FlowRow(
      modifier =
        Modifier
          .fillMaxWidth()
          .selectableGroup(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PillColorPreset.entries.forEach { preset ->
        val isSelected = selectedPillColor == preset
        val resolved = resolvePillBadgeColors(preset)
        val checkTint =
          if (resolved.swatchFill.luminance() > 0.55f) {
            Color(0xFF1B1F24)
          } else {
            Color.White
          }
        val borderStroke =
          if (isSelected) {
            BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
          } else {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
          }

        Surface(
          shape = CircleShape,
          color = resolved.swatchFill,
          border = borderStroke,
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .size(44.dp)
              .clip(CircleShape)
              .selectable(
                selected = isSelected,
                onClick = { onSelectPillColor(preset) },
                role = Role.RadioButton,
              )
              .semantics {
                contentDescription = "Pill Colour: ${preset.label}"
                stateDescription = if (isSelected) "Selected" else "Not selected"
              },
        ) {
          Box(contentAlignment = Alignment.Center) {
            if (isSelected) {
              Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = checkTint,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstructionNotesSection(
  instructionNote: String,
  onInstructionNoteChange: (String) -> Unit,
  isInhaler: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val activeSuggestions =
    when {
      AppFlavorConfig.isSupplementFlavor -> SUPPLEMENT_INSTRUCTION_SUGGESTIONS
      isInhaler -> INHALER_INSTRUCTION_SUGGESTIONS
      else -> QUICK_INSTRUCTION_SUGGESTIONS
    }
  val placeholderText =
    when {
      AppFlavorConfig.isSupplementFlavor -> "e.g., With breakfast, Post-workout with water"
      isInhaler -> "e.g., Shake well before use, Rinse mouth after use"
      else -> "e.g., With food, Plenty of water"
    }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = "Instructions (Optional)",
      style = MaterialTheme.typography.titleMedium,
      fontFamily = GoogleSansFlexFamily,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.semantics { heading() },
    )

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      activeSuggestions.forEach { suggestion ->
        val isSelected = isInstructionSuggestionSelected(instructionNote, suggestion)
        FilterChip(
          selected = isSelected,
          onClick = {
            onInstructionNoteChange(toggleInstructionSuggestion(instructionNote, suggestion))
          },
          label = { Text(suggestion) },
          leadingIcon =
            if (isSelected) {
              {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              }
            } else {
              null
            },
          modifier =
            Modifier
              .heightIn(min = 44.dp)
              .semantics {
                contentDescription = "Instruction suggestion: $suggestion"
              },
        )
      }
    }

    OutlinedTextField(
      value = instructionNote,
      onValueChange = onInstructionNoteChange,
      label = { Text("Instructions") },
      placeholder = { Text(placeholderText) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}
