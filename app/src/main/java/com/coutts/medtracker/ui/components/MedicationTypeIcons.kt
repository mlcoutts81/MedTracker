package com.coutts.medtracker.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.R
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.data.model.PillColorPreset

object MedicationTypeIcons {

  /**
   * Round Pill (`ROUND_PILL`): Clean circle with a subtle horizontal centre score line.
   */
  val RoundPill: ImageVector by lazy {
    ImageVector.Builder(
      name = "MedicationRoundPill",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.1f,
      ) {
        moveTo(21f, 12f)
        arcTo(9f, 9f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3f, 12f)
        arcTo(9f, 9f, 0f, isMoreThanHalf = false, isPositiveArc = true, 21f, 12f)
        close()
      }
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
      ) {
        moveTo(5.4f, 12f)
        lineTo(18.6f, 12f)
      }
    }.build()
  }

  /**
   * Capsule (`CAPSULE`): Classic angled two-half capsule silhouette (one half solid filled, one half outlined).
   */
  val Capsule: ImageVector by lazy {
    ImageVector.Builder(
      name = "MedicationCapsule",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      // Solid-filled lower-left half
      path(fill = SolidColor(Color.Black)) {
        moveTo(9f, 9f)
        lineTo(6f, 12f)
        arcTo(4.2426f, 4.2426f, 0f, isMoreThanHalf = false, isPositiveArc = false, 12f, 18f)
        lineTo(15f, 15f)
        close()
      }
      // Full angled capsule outline + seam
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.0f,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(6f, 12f)
        lineTo(12f, 6f)
        arcTo(4.2426f, 4.2426f, 0f, isMoreThanHalf = false, isPositiveArc = true, 18f, 12f)
        lineTo(12f, 18f)
        arcTo(4.2426f, 4.2426f, 0f, isMoreThanHalf = false, isPositiveArc = true, 6f, 12f)
        close()
        moveTo(9f, 9f)
        lineTo(15f, 15f)
      }
    }.build()
  }

  /**
   * Tablet (`TABLET`): Horizontal rounded-rectangle / oval caplet shape with a vertical centre score line.
   */
  val Tablet: ImageVector by lazy {
    ImageVector.Builder(
      name = "MedicationTablet",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.1f,
      ) {
        moveTo(8f, 6.5f)
        lineTo(16f, 6.5f)
        arcTo(5.5f, 5.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 16f, 17.5f)
        lineTo(8f, 17.5f)
        arcTo(5.5f, 5.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 8f, 6.5f)
        close()
      }
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
      ) {
        moveTo(12f, 7.2f)
        lineTo(12f, 16.8f)
      }
    }.build()
  }

  /**
   * Inhaler (`INHALER`): Crisp 24dp L-shaped metered-dose asthma inhaler with pressurized canister cap.
   */
  val Inhaler: ImageVector by lazy {
    ImageVector.Builder(
      name = "MedicationInhaler",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      // Pressurized canister plunger top
      path(fill = SolidColor(Color.Black)) {
        moveTo(9f, 3.5f)
        curveTo(9f, 2.67f, 9.67f, 2f, 10.5f, 2f)
        lineTo(12.5f, 2f)
        curveTo(13.33f, 2f, 14f, 2.67f, 14f, 3.5f)
        lineTo(14f, 6.5f)
        lineTo(9f, 6.5f)
        close()
      }
      // L-shaped actuator boot & mouthpiece
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.0f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(7.5f, 6.5f)
        lineTo(15.5f, 6.5f)
        lineTo(15.5f, 14f)
        lineTo(19.5f, 14f)
        curveTo(20.33f, 14f, 21f, 14.67f, 21f, 15.5f)
        lineTo(21f, 19f)
        curveTo(21f, 19.83f, 20.33f, 20.5f, 19.5f, 20.5f)
        lineTo(9.5f, 20.5f)
        curveTo(8.4f, 20.5f, 7.5f, 19.6f, 7.5f, 18.5f)
        close()
        moveTo(15.5f, 14f)
        lineTo(15.5f, 20.5f)
      }
    }.build()
  }

  /**
   * Softgel (`SOFTGEL`): Smooth glossy oval softgel silhouette.
   */
  val Softgel: ImageVector by lazy {
    ImageVector.Builder(
      name = "SupplementSoftgel",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.0f,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(12f, 4f)
        curveTo(16.2f, 4f, 19f, 7.5f, 19f, 12f)
        curveTo(19f, 16.5f, 16.2f, 20f, 12f, 20f)
        curveTo(7.8f, 20f, 5f, 16.5f, 5f, 12f)
        curveTo(5f, 7.5f, 7.8f, 4f, 12f, 4f)
        close()
      }
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
      ) {
        moveTo(9.2f, 7.8f)
        curveTo(8.1f, 9.0f, 7.6f, 10.5f, 7.6f, 12.2f)
      }
    }.build()
  }

  /**
   * Powder Scoop (`POWDER_SCOOP`): Measuring scoop cup with angled handle.
   */
  val PowderScoop: ImageVector by lazy {
    ImageVector.Builder(
      name = "SupplementPowderScoop",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.0f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(4f, 10f)
        lineTo(14f, 10f)
        lineTo(13f, 16.5f)
        curveTo(12.8f, 17.9f, 11.6f, 19f, 10.2f, 19f)
        lineTo(7.8f, 19f)
        curveTo(6.4f, 19f, 5.2f, 17.9f, 5f, 16.5f)
        close()
        moveTo(14f, 11.5f)
        lineTo(20.5f, 8.5f)
      }
    }.build()
  }

  /**
   * Gummy (`GUMMY`): Rounded dome gummy chew silhouette.
   */
  val Gummy: ImageVector by lazy {
    ImageVector.Builder(
      name = "SupplementGummy",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.0f,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(5f, 15f)
        curveTo(5f, 9.5f, 8f, 6f, 12f, 6f)
        curveTo(16f, 6f, 19f, 9.5f, 19f, 15f)
        curveTo(19f, 17.2f, 17.4f, 18.5f, 15.2f, 18.5f)
        lineTo(8.8f, 18.5f)
        curveTo(6.6f, 18.5f, 5f, 17.2f, 5f, 15f)
        close()
      }
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
      ) {
        moveTo(9.5f, 10f)
        curveTo(10.4f, 9.2f, 11.5f, 8.9f, 12.6f, 9.1f)
      }
    }.build()
  }

  /**
   * Liquid / Drops (`LIQUID_DROPS`): Clean botanical/vitamin liquid droplet silhouette.
   */
  val LiquidDrops: ImageVector by lazy {
    ImageVector.Builder(
      name = "SupplementLiquidDrops",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.0f,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(12f, 3.5f)
        curveTo(12f, 3.5f, 6f, 10.2f, 6f, 14.5f)
        curveTo(6f, 17.8f, 8.7f, 20.5f, 12f, 20.5f)
        curveTo(15.3f, 20.5f, 18f, 17.8f, 18f, 14.5f)
        curveTo(18f, 10.2f, 12f, 3.5f, 12f, 3.5f)
        close()
      }
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
      ) {
        moveTo(9.5f, 14.5f)
        curveTo(9.5f, 16.1f, 10.6f, 17.3f, 12f, 17.5f)
      }
    }.build()
  }

  fun imageVectorFor(type: MedicationIconType): ImageVector =
    when (type) {
      MedicationIconType.ROUND_PILL -> RoundPill
      MedicationIconType.CAPSULE -> Capsule
      MedicationIconType.TABLET -> Tablet
      MedicationIconType.INHALER -> Inhaler
      MedicationIconType.SOFTGEL -> Softgel
      MedicationIconType.POWDER_SCOOP -> PowderScoop
      MedicationIconType.GUMMY -> Gummy
      MedicationIconType.LIQUID_DROPS -> LiquidDrops
    }

  @DrawableRes
  fun drawableResFor(type: MedicationIconType): Int =
    when (type) {
      MedicationIconType.ROUND_PILL -> R.drawable.ic_med_round_pill
      MedicationIconType.CAPSULE -> R.drawable.ic_med_capsule
      MedicationIconType.TABLET -> R.drawable.ic_med_tablet
      MedicationIconType.INHALER -> R.drawable.ic_med_inhaler
      MedicationIconType.SOFTGEL -> R.drawable.ic_med_softgel
      MedicationIconType.POWDER_SCOOP -> R.drawable.ic_med_powder_scoop
      MedicationIconType.GUMMY -> R.drawable.ic_med_gummy
      MedicationIconType.LIQUID_DROPS -> R.drawable.ic_med_liquid_drops
    }
}

@DrawableRes
fun MedicationIconType.glanceDrawableResId(): Int =
  MedicationTypeIcons.drawableResFor(this)

data class PillBadgeColors(
  val containerColor: Color,
  val contentColor: Color,
  val swatchFill: Color,
  val borderStroke: BorderStroke? = null,
)

/**
 * Resolves Material 3 harmonized pill/device colours with automatic contrast adaptation across Light,
 * Dark, and Pure Black OLED themes.
 */
@Composable
fun resolvePillBadgeColors(preset: PillColorPreset): PillBadgeColors {
  val scheme = MaterialTheme.colorScheme
  val isDark = scheme.background.luminance() < 0.5f
  val isPureBlackOled = scheme.background == Color.Black

  return when (preset) {
    PillColorPreset.DEFAULT ->
      PillBadgeColors(
        containerColor = scheme.secondaryContainer,
        contentColor = scheme.onSecondaryContainer,
        swatchFill = scheme.primaryContainer,
        borderStroke =
          if (isPureBlackOled) BorderStroke(1.dp, scheme.outlineVariant) else null,
      )
    PillColorPreset.CLASSIC_WHITE ->
      if (isDark) {
        PillBadgeColors(
          containerColor = if (isPureBlackOled) Color(0xFF1F2329) else Color(0xFF2B3038),
          contentColor = Color(0xFFF4F6FA),
          swatchFill = Color(0xFFF2F4F8),
          borderStroke = BorderStroke(1.dp, Color(0xFF555D69)),
        )
      } else {
        PillBadgeColors(
          containerColor = Color(0xFFF6F7FA),
          contentColor = Color(0xFF293038),
          swatchFill = Color(0xFFF7F8FB),
          borderStroke = BorderStroke(1.dp, scheme.outlineVariant),
        )
      }
    PillColorPreset.SKY_BLUE ->
      if (isDark) {
        PillBadgeColors(
          containerColor = Color(0xFF103658),
          contentColor = Color(0xFFA2CEFF),
          swatchFill = Color(0xFF5CAEFF),
          borderStroke = if (isPureBlackOled) BorderStroke(1.dp, Color(0xFF23527C)) else null,
        )
      } else {
        PillBadgeColors(
          containerColor = Color(0xFFD6EAFF),
          contentColor = Color(0xFF004880),
          swatchFill = Color(0xFF2B84D8),
        )
      }
    PillColorPreset.CORAL_RED ->
      if (isDark) {
        PillBadgeColors(
          containerColor = Color(0xFF561F1B),
          contentColor = Color(0xFFFFB4AB),
          swatchFill = Color(0xFFFF8074),
          borderStroke = if (isPureBlackOled) BorderStroke(1.dp, Color(0xFF7D332D)) else null,
        )
      } else {
        PillBadgeColors(
          containerColor = Color(0xFFFFDAD6),
          contentColor = Color(0xFF8C1D18),
          swatchFill = Color(0xFFE0534B),
        )
      }
    PillColorPreset.AMBER_YELLOW ->
      if (isDark) {
        PillBadgeColors(
          containerColor = Color(0xFF4B3500),
          contentColor = Color(0xFFFFDF92),
          swatchFill = Color(0xFFF7BC38),
          borderStroke = if (isPureBlackOled) BorderStroke(1.dp, Color(0xFF735307)) else null,
        )
      } else {
        PillBadgeColors(
          containerColor = Color(0xFFFFE7AD),
          contentColor = Color(0xFF684700),
          swatchFill = Color(0xFFE09B10),
        )
      }
    PillColorPreset.SAGE_GREEN ->
      if (isDark) {
        PillBadgeColors(
          containerColor = Color(0xFF163F26),
          contentColor = Color(0xFFA2DCB3),
          swatchFill = Color(0xFF69C589),
          borderStroke = if (isPureBlackOled) BorderStroke(1.dp, Color(0xFF2A6340)) else null,
        )
      } else {
        PillBadgeColors(
          containerColor = Color(0xFFD4EEDB),
          contentColor = Color(0xFF14522C),
          swatchFill = Color(0xFF3A9860),
        )
      }
    PillColorPreset.LILAC_PURPLE ->
      if (isDark) {
        PillBadgeColors(
          containerColor = Color(0xFF3F235B),
          contentColor = Color(0xFFE4B7FF),
          swatchFill = Color(0xFFC282F7),
          borderStroke = if (isPureBlackOled) BorderStroke(1.dp, Color(0xFF663C8F)) else null,
        )
      } else {
        PillBadgeColors(
          containerColor = Color(0xFFF2DFFF),
          contentColor = Color(0xFF561E7E),
          swatchFill = Color(0xFF8E49C7),
        )
      }
  }
}

/**
 * Rounded 44.dp tonal container rendered at the leading edge of medication cards and rows across
 * Today, Medications, and Calendar, harmonized to [pillColor].
 */
@Composable
fun MedicationIconBadge(
  iconType: MedicationIconType,
  modifier: Modifier = Modifier,
  pillColor: PillColorPreset = PillColorPreset.DEFAULT,
  containerColor: Color? = null,
  contentColor: Color? = null,
) {
  val resolved = resolvePillBadgeColors(pillColor)
  val effectiveContainer = containerColor ?: resolved.containerColor
  val effectiveContent = contentColor ?: resolved.contentColor

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = effectiveContainer,
    contentColor = effectiveContent,
    border = if (containerColor == null) resolved.borderStroke else null,
    modifier = modifier.size(44.dp),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = MedicationTypeIcons.imageVectorFor(iconType),
        contentDescription = null,
        tint = effectiveContent,
        modifier = Modifier.size(24.dp),
      )
    }
  }
}
