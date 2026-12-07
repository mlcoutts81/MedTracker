package com.coutts.medtracker.domain.model

import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.data.model.MedicationIconType

data class SupplementQuickPreset(
  val chipLabel: String,
  val name: String,
  val dosage: String,
  val iconType: MedicationIconType,
  val unitsPerServing: Int = 1,
)

/**
 * Central flavor configuration adapting UI copy, form options, quick-add examples, and feature
 * flags across `full` (MedTracker), `foss` (MedTracker FOSS), and `play` (SuppleTrack — strictly
 * non-clinical Vitamin, Supplement & Wellness Routine tracker).
 */
object AppFlavorConfig {
  val isSupplementFlavor: Boolean
    get() = BuildConfig.IS_SUPPLEMENT_FLAVOR

  val hasOcrScanner: Boolean
    get() = BuildConfig.HAS_OCR_SCANNER

  val isFossFlavor: Boolean
    get() = !isSupplementFlavor && !hasOcrScanner

  val showPharmacyRepeatPortal: Boolean
    get() = !isSupplementFlavor

  val appName: String
    get() = if (isSupplementFlavor) "SuppleTrack" else "MedTracker"

  val itemSingular: String
    get() = if (isSupplementFlavor) "supplement" else "medication"

  val itemSingularTitle: String
    get() = if (isSupplementFlavor) "Supplement" else "Medication"

  val itemPlural: String
    get() = if (isSupplementFlavor) "supplements" else "medications"

  val itemShortSingular: String
    get() = if (isSupplementFlavor) "item" else "med"

  val itemShortPlural: String
    get() = if (isSupplementFlavor) "items" else "meds"

  val stackScreenTitle: String
    get() = if (isSupplementFlavor) "Supplement Stack" else "Medications"

  val doseSingular: String
    get() = if (isSupplementFlavor) "serving" else "dose"

  val doseSingularTitle: String
    get() = if (isSupplementFlavor) "Serving" else "Dose"

  val dosePlural: String
    get() = if (isSupplementFlavor) "servings" else "doses"

  val scheduledSectionTitle: String
    get() = if (isSupplementFlavor) "Daily Routine" else "Scheduled Doses"

  val asNeededSectionTitle: String
    get() = if (isSupplementFlavor) "Anytime / Post-Workout" else "As-Needed (PRN)"

  val asNeededShortLabel: String
    get() = if (isSupplementFlavor) "Anytime / Post-Workout" else "As needed"

  val scanPrimaryButtonLabel: String
    get() =
      if (isSupplementFlavor) {
        "Scan Supplement Tub / Bottle Label"
      } else {
        "Scan Prescription Slip or Box"
      }

  val scanSheetTitle: String
    get() =
      if (isSupplementFlavor) {
        "Scan Supplement Tub / Bottle Label"
      } else {
        "Scan Box or Prescription Slip"
      }

  val disclaimerTitle: String
    get() =
      if (isSupplementFlavor) {
        "Wellness & Nutrition Disclaimer"
      } else {
        "Medical Disclaimer"
      }

  val privacyAndDisclaimerTitle: String
    get() =
      if (isSupplementFlavor) {
        "Privacy Policy & Wellness Disclaimer"
      } else {
        "Privacy Policy & Medical Disclaimer"
      }

  val compactPrivacyRowTitle: String
    get() =
      if (isSupplementFlavor) {
        "Privacy & Wellness Notice"
      } else {
        "Privacy & Disclaimer"
      }

  val supplementQuickPresets: List<SupplementQuickPreset> =
    listOf(
      SupplementQuickPreset(
        chipLabel = "Vitamin D3 1000 IU",
        name = "Vitamin D3",
        dosage = "1000 IU",
        iconType = MedicationIconType.CAPSULE,
      ),
      SupplementQuickPreset(
        chipLabel = "Omega-3 Softgel",
        name = "Omega-3",
        dosage = "1000 mg",
        iconType = MedicationIconType.SOFTGEL,
      ),
      SupplementQuickPreset(
        chipLabel = "Magnesium Glycinate",
        name = "Magnesium Glycinate",
        dosage = "400 mg",
        iconType = MedicationIconType.CAPSULE,
      ),
      SupplementQuickPreset(
        chipLabel = "Creatine Monohydrate (1 scoop)",
        name = "Creatine Monohydrate",
        dosage = "5 g",
        iconType = MedicationIconType.POWDER_SCOOP,
      ),
      SupplementQuickPreset(
        chipLabel = "Electrolytes",
        name = "Electrolytes",
        dosage = "1 scoop",
        iconType = MedicationIconType.POWDER_SCOOP,
      ),
    )

  fun formatItemCountShort(count: Int): String =
    if (count == 1) "1 $itemShortSingular" else "$count $itemShortPlural"

  fun formatItemCountFull(count: Int): String =
    if (count == 1) "1 $itemSingular" else "$count $itemPlural"

  fun formatDoseCount(count: Int): String =
    if (count == 1) "1 $doseSingular" else "$count $dosePlural"
}
