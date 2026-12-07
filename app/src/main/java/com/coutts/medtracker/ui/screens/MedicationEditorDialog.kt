package com.coutts.medtracker.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.domain.model.AppRegion
import com.coutts.medtracker.domain.model.LocalAppRegion

@Composable
fun MedicationEditorDialog(
  initialMedication: MedicationEntity?,
  onDismiss: () -> Unit,
  onSave: (MedicationEntity) -> Unit,
  prefilledName: String = "",
  prefilledDosage: String = "",
  region: AppRegion = LocalAppRegion.current,
  onSaveMultiple: ((List<MedicationEntity>) -> Unit)? = null,
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties =
      DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = true,
      ),
  ) {
    com.coutts.medtracker.ui.addedit.AddEditMedicationScreen(
      initialMedication = initialMedication,
      onDismiss = onDismiss,
      onSave = onSave,
      prefilledName = prefilledName,
      prefilledDosage = prefilledDosage,
      region = region,
      onSaveMultiple = onSaveMultiple,
    )
  }
}

@Composable
fun AddEditMedicationScreen(
  initialMedication: MedicationEntity?,
  onDismiss: () -> Unit,
  onSave: (MedicationEntity) -> Unit,
  prefilledName: String = "",
  prefilledDosage: String = "",
  region: AppRegion = LocalAppRegion.current,
  onSaveMultiple: ((List<MedicationEntity>) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  com.coutts.medtracker.ui.addedit.AddEditMedicationScreen(
    initialMedication = initialMedication,
    onDismiss = onDismiss,
    onSave = onSave,
    prefilledName = prefilledName,
    prefilledDosage = prefilledDosage,
    region = region,
    onSaveMultiple = onSaveMultiple,
    modifier = modifier,
  )
}
