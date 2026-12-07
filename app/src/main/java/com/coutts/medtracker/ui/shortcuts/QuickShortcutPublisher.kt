package com.coutts.medtracker.ui.shortcuts

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.coutts.medtracker.MainActivity
import com.coutts.medtracker.R
import com.coutts.medtracker.data.model.FrequencyType
import com.coutts.medtracker.data.model.Medication
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.components.MedicationTypeIcons
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Publishes up to 4 Pixel Launcher shortcuts (`1` static `log_next_dose` in `res/xml/shortcuts.xml`
 * + up to `3` dynamic shortcuts: up to `2` PRN / reliever inhaler 1-tap quick-log shortcuts +
 * `1` `Scan Prescription` OCR shortcut).
 *
 * Uses adaptive bitmap icons on a crisp `#FFFFFF` canvas so dragging any PRN or inhaler shortcut
 * onto the Pixel home screen creates a clean first-party 1x1 icon.
 */
object QuickShortcutPublisher {
  const val SHORTCUT_ID_LOG_NEXT_DUE = "log_next_dose"
  const val SHORTCUT_ID_SCAN_PRESCRIPTION = "scan_prescription"
  const val SHORTCUT_ID_PRN_PREFIX = "prn_med_"

  const val CAPABILITY_CREATE_THING = "actions.intent.CREATE_THING"
  const val PARAM_THING_NAME = "thing.name"

  private const val ADAPTIVE_ICON_PX = 192
  private const val MAX_PRN_SHORTCUT_SLOTS = 2

  /**
   * Pure prioritization helper for dynamic PRN quick-log shortcuts:
   * - Filters active PRN (`FrequencyType.AS_NEEDED`) medications with valid IDs and names
   * - Prioritizes `MedicationIconType.INHALER` relievers ahead of oral PRN tablets/capsules
   * - Breaks ties alphabetically by medication name
   */
  fun selectPrnMedicationsForQuickShortcuts(
    medications: List<Medication>,
    maxPrnSlots: Int = MAX_PRN_SHORTCUT_SLOTS,
  ): List<Medication> {
    val limit = maxPrnSlots.coerceAtLeast(0)
    if (limit == 0) return emptyList()

    return medications
      .filter {
        it.isActive &&
          it.id > 0L &&
          it.name.isNotBlank() &&
          it.frequencyType == FrequencyType.AS_NEEDED
      }
      .sortedWith(
        compareBy<Medication> { it.resolvedIconType != MedicationIconType.INHALER }
          .thenBy { it.name.lowercase(Locale.ROOT) }
          .thenBy { it.id },
      )
      .take(limit)
  }

  fun formatPrnShortcutShortLabel(medication: Medication): String {
    return "Log ${medication.name.trim()}"
  }

  fun formatPrnShortcutLongLabel(medication: Medication): String {
    val cleanName = medication.name.trim()
    return if (medication.isInhaler) {
      val puffs = medication.effectiveUnitsPerDose
      val puffNoun = if (puffs == 1) "puff" else "puffs"
      "Log $cleanName ($puffs $puffNoun)"
    } else {
      val cleanDosage = medication.dosage.trim()
      if (cleanDosage.isNotEmpty()) {
        "Log $cleanName ($cleanDosage)"
      } else {
        "Log $cleanName"
      }
    }
  }

  suspend fun publishQuickShortcuts(
    context: Context,
    medications: List<Medication>,
  ) = withContext(Dispatchers.Default) {
    val appCtx = context.applicationContext
    val maxTotal =
      runCatching { ShortcutManagerCompat.getMaxShortcutCountPerActivity(appCtx) }
        .getOrDefault(4)
        .coerceAtLeast(4)

    // Static `log_next_dose` occupies 1 slot in res/xml/shortcuts.xml; reserve 1 slot for OCR scan when enabled
    val availableDynamicSlots = (maxTotal - 1).coerceAtLeast(0)
    val includeScanShortcut = AppFlavorConfig.hasOcrScanner && availableDynamicSlots >= 1
    val maxPrnDynamic =
      if (includeScanShortcut) {
        minOf(MAX_PRN_SHORTCUT_SLOTS, (availableDynamicSlots - 1).coerceAtLeast(0))
      } else {
        minOf(MAX_PRN_SHORTCUT_SLOTS, availableDynamicSlots)
      }

    val prioritizedPrnMeds =
      selectPrnMedicationsForQuickShortcuts(
        medications = medications,
        maxPrnSlots = maxPrnDynamic,
      )

    val dynamicShortcuts = ArrayList<ShortcutInfoCompat>(prioritizedPrnMeds.size + 1)

    prioritizedPrnMeds.forEachIndexed { index, med ->
      dynamicShortcuts.add(
        buildPrnMedicationShortcutInfo(
          context = appCtx,
          medication = med,
          rank = index,
        ),
      )
    }

    if (includeScanShortcut) {
      dynamicShortcuts.add(
        buildScanPrescriptionShortcutInfo(
          context = appCtx,
          rank = dynamicShortcuts.size,
        ),
      )
    }

    runCatching {
      ShortcutManagerCompat.setDynamicShortcuts(appCtx, dynamicShortcuts)
    }

    syncExistingPinnedPrnShortcuts(appCtx, medications)
  }

  private fun buildPrnMedicationShortcutInfo(
    context: Context,
    medication: Medication,
    rank: Int,
  ): ShortcutInfoCompat {
    val shortcutId = "$SHORTCUT_ID_PRN_PREFIX${medication.id}"
    val trampolineIntent =
      Intent(context, QuickShortcutTrampolineActivity::class.java).apply {
        action = QuickShortcutTrampolineActivity.ACTION_QUICK_LOG_PRN_MED
        putExtra(QuickShortcutTrampolineActivity.EXTRA_MED_ID, medication.id)
      }

    val iconTintArgb =
      when (medication.resolvedIconType) {
        MedicationIconType.INHALER -> 0xFF0B57D0.toInt() // Google Blue reliever accent
        MedicationIconType.CAPSULE,
        MedicationIconType.SOFTGEL,
        MedicationIconType.GUMMY -> 0xFF188038.toInt() // Google Green capsule/wellness accent
        MedicationIconType.ROUND_PILL,
        MedicationIconType.POWDER_SCOOP,
        MedicationIconType.LIQUID_DROPS -> 0xFF1A73E8.toInt()
        MedicationIconType.TABLET -> 0xFF1967D2.toInt()
      }
    val badgeBgArgb =
      when (medication.resolvedIconType) {
        MedicationIconType.INHALER -> 0xFFE8F0FE.toInt()
        MedicationIconType.CAPSULE,
        MedicationIconType.SOFTGEL,
        MedicationIconType.GUMMY -> 0xFFE6F4EA.toInt()
        MedicationIconType.ROUND_PILL,
        MedicationIconType.POWDER_SCOOP,
        MedicationIconType.LIQUID_DROPS,
        MedicationIconType.TABLET -> 0xFFE8F0FE.toInt()
      }

    val adaptiveIcon =
      createAdaptiveShortcutIcon(
        context = context,
        drawableRes = MedicationTypeIcons.drawableResFor(medication.resolvedIconType),
        glyphTintArgb = iconTintArgb,
        innerDiscArgb = badgeBgArgb,
      )

    return ShortcutInfoCompat.Builder(context, shortcutId)
      .setShortLabel(formatPrnShortcutShortLabel(medication))
      .setLongLabel(formatPrnShortcutLongLabel(medication))
      .setIcon(adaptiveIcon)
      .setIntent(trampolineIntent)
      .setRank(rank)
      .addCapabilityBinding(
        CAPABILITY_CREATE_THING,
        PARAM_THING_NAME,
        listOf(medication.name),
      )
      .build()
  }

  private fun buildScanPrescriptionShortcutInfo(
    context: Context,
    rank: Int,
  ): ShortcutInfoCompat {
    val scanIntent =
      Intent(context, MainActivity::class.java).apply {
        action = MainActivity.ACTION_OPEN_OCR_SCANNER
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_OPEN_OCR_SCANNER, true)
      }

    val adaptiveIcon =
      createAdaptiveShortcutIcon(
        context = context,
        drawableRes = R.drawable.ic_shortcut_scan_rx,
        glyphTintArgb = 0xFF1A73E8.toInt(),
        innerDiscArgb = 0xFFE8F0FE.toInt(),
      )

    return ShortcutInfoCompat.Builder(context, SHORTCUT_ID_SCAN_PRESCRIPTION)
      .setShortLabel(if (AppFlavorConfig.isSupplementFlavor) "Scan Label" else "Scan Prescription")
      .setLongLabel(AppFlavorConfig.scanPrimaryButtonLabel)
      .setIcon(adaptiveIcon)
      .setIntent(scanIntent)
      .setRank(rank)
      .build()
  }

  private fun syncExistingPinnedPrnShortcuts(
    context: Context,
    medications: List<Medication>,
  ) {
    runCatching {
      val pinned =
        ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)
      if (pinned.isEmpty()) return

      val activePrnById =
        medications
          .filter { it.isActive && it.frequencyType == FrequencyType.AS_NEEDED }
          .associateBy { "$SHORTCUT_ID_PRN_PREFIX${it.id}" }

      val updatedPinned = ArrayList<ShortcutInfoCompat>()
      val stalePinnedIds = ArrayList<String>()

      for (pinnedInfo in pinned) {
        val id = pinnedInfo.id
        if (!id.startsWith(SHORTCUT_ID_PRN_PREFIX)) continue
        val matchingMed = activePrnById[id]
        if (matchingMed != null) {
          updatedPinned.add(
            buildPrnMedicationShortcutInfo(
              context = context,
              medication = matchingMed,
              rank = pinnedInfo.rank,
            ),
          )
        } else {
          stalePinnedIds.add(id)
        }
      }

      if (updatedPinned.isNotEmpty()) {
        ShortcutManagerCompat.updateShortcuts(context, updatedPinned)
      }
      if (stalePinnedIds.isNotEmpty()) {
        ShortcutManagerCompat.disableShortcuts(
          context,
          stalePinnedIds,
          if (AppFlavorConfig.isSupplementFlavor) {
            "This supplement is no longer an active anytime shortcut."
          } else {
            "This medication is no longer an active as-needed (PRN) medication."
          },
        )
      }
    }
  }

  private fun createAdaptiveShortcutIcon(
    context: Context,
    @DrawableRes drawableRes: Int,
    glyphTintArgb: Int,
    innerDiscArgb: Int,
  ): IconCompat {
    return runCatching {
      val bitmap = Bitmap.createBitmap(ADAPTIVE_ICON_PX, ADAPTIVE_ICON_PX, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.drawColor(0xFFFFFFFF.toInt())

      val center = ADAPTIVE_ICON_PX / 2f
      val discPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.FILL
          color = innerDiscArgb
        }
      // Safe adaptive zone is inner 66% (radius ~ 54px inside 192px)
      canvas.drawCircle(center, center, ADAPTIVE_ICON_PX * 0.27f, discPaint)

      val drawable = ContextCompat.getDrawable(context, drawableRes)?.mutate()
      if (drawable != null) {
        drawable.setTint(glyphTintArgb)
        val halfGlyph = (ADAPTIVE_ICON_PX * 0.17f).toInt()
        val cx = ADAPTIVE_ICON_PX / 2
        drawable.setBounds(
          cx - halfGlyph,
          cx - halfGlyph,
          cx + halfGlyph,
          cx + halfGlyph,
        )
        drawable.draw(canvas)
      }
      IconCompat.createWithAdaptiveBitmap(bitmap)
    }.getOrElse {
      IconCompat.createWithResource(context, drawableRes)
    }
  }
}
