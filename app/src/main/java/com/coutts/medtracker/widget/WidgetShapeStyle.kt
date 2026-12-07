@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.coutts.medtracker.widget

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon

/**
 * Curated Material 3 Expressive shape presets backed directly by [MaterialShapes] [RoundedPolygon]s.
 *
 * Every preset locks strictly to a 1:1 square aspect ratio ([locksSquareAspectRatio] = `true`)
 * and defines an [inscribedUsableRatio] representing the true safe inner square (`safeBoxDp`)
 * where widget content never collides with tapered corners, inward notches, or bottom vertices.
 */
enum class WidgetShapePreset(
  val label: String,
  val inscribedUsableRatio: Float,
  val horizontalSafeFraction: Float,
  val verticalSafeFraction: Float,
  val isRadial: Boolean = true,
  val locksSquareAspectRatio: Boolean = true,
) {
  SQUARE(
    label = "Rounded Square",
    inscribedUsableRatio = 0.80f,
    horizontalSafeFraction = 0.12f,
    verticalSafeFraction = 0.12f,
  ),
  PILL(
    label = "Pill",
    inscribedUsableRatio = 0.74f,
    horizontalSafeFraction = 0.16f,
    verticalSafeFraction = 0.14f,
  ),
  CIRCLE(
    label = "Circle",
    inscribedUsableRatio = 0.68f,
    horizontalSafeFraction = 0.20f,
    verticalSafeFraction = 0.20f,
  ),
  ARCH(
    label = "Arch",
    inscribedUsableRatio = 0.74f,
    horizontalSafeFraction = 0.16f,
    verticalSafeFraction = 0.14f,
  ),
  COOKIE_4(
    label = "4-Sided Cookie",
    inscribedUsableRatio = 0.68f,
    horizontalSafeFraction = 0.20f,
    verticalSafeFraction = 0.20f,
  ),
  COOKIE_9(
    label = "9-Sided Cookie",
    inscribedUsableRatio = 0.68f,
    horizontalSafeFraction = 0.20f,
    verticalSafeFraction = 0.20f,
  ),
  CLOVER_4(
    label = "4-Leaf Clover",
    inscribedUsableRatio = 0.58f,
    horizontalSafeFraction = 0.24f,
    verticalSafeFraction = 0.24f,
  ),
  SUNNY(
    label = "Sunny",
    inscribedUsableRatio = 0.58f,
    horizontalSafeFraction = 0.24f,
    verticalSafeFraction = 0.24f,
  ),
  SOFT_BURST(
    label = "Soft Burst",
    inscribedUsableRatio = 0.58f,
    horizontalSafeFraction = 0.24f,
    verticalSafeFraction = 0.24f,
  ),
  PUFFY(
    label = "Puffy",
    inscribedUsableRatio = 0.68f,
    horizontalSafeFraction = 0.20f,
    verticalSafeFraction = 0.20f,
  ),
  PUFFY_DIAMOND(
    label = "Puffy Diamond",
    inscribedUsableRatio = 0.58f,
    horizontalSafeFraction = 0.24f,
    verticalSafeFraction = 0.24f,
  ),
  FLOWER(
    label = "Flower",
    inscribedUsableRatio = 0.58f,
    horizontalSafeFraction = 0.24f,
    verticalSafeFraction = 0.24f,
  ),
  ;

  val polygon: RoundedPolygon
    get() =
      when (this) {
        SQUARE -> MaterialShapes.Square
        PILL -> MaterialShapes.Pill
        CIRCLE -> MaterialShapes.Circle
        ARCH -> MaterialShapes.Arch
        COOKIE_4 -> MaterialShapes.Cookie4Sided
        COOKIE_9 -> MaterialShapes.Cookie9Sided
        CLOVER_4 -> MaterialShapes.Clover4Leaf
        SUNNY -> MaterialShapes.Sunny
        SOFT_BURST -> MaterialShapes.SoftBurst
        PUFFY -> MaterialShapes.Puffy
        PUFFY_DIAMOND -> MaterialShapes.PuffyDiamond
        FLOWER -> MaterialShapes.Flower
      }

  companion object {
    fun fromPersistedValue(raw: String?): WidgetShapePreset =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SQUARE
  }
}

/**
 * Computes the strict inscribed safe inner square (`safeBoxDp = squareSideDp * preset.inscribedUsableRatio`)
 * inside a `squareSideDp x squareSideDp` 1:1 polygon container so bottom clipping is impossible.
 */
fun computeSafeBoxDp(
  preset: WidgetShapePreset,
  squareSideDp: Dp,
): Dp = squareSideDp * preset.inscribedUsableRatio

/**
 * Computes inscribed safe-zone padding inside a `squareSideDp x squareSideDp` 1:1 polygon box.
 */
fun computeSquareSafeContentPadding(
  preset: WidgetShapePreset,
  squareSideDp: Dp,
): Pair<Dp, Dp> {
  val horizontal = (squareSideDp * preset.horizontalSafeFraction).coerceAtLeast(12.dp)
  val vertical = (squareSideDp * preset.verticalSafeFraction).coerceAtLeast(12.dp)
  return horizontal to vertical
}

/**
 * Computes horizontal and vertical safe-zone padding for [preset] at `(width, height)` dimensions.
 */
fun computeSafeContentPadding(
  preset: WidgetShapePreset,
  width: Dp,
  height: Dp,
): Pair<Dp, Dp> {
  if (preset.locksSquareAspectRatio) {
    val fittedSide = minOf(width, height)
    val extraHorizontal = ((width - fittedSide) * 0.5f).coerceAtLeast(0.dp)
    val extraVertical = ((height - fittedSide) * 0.5f).coerceAtLeast(0.dp)
    val horizontal = (extraHorizontal + fittedSide * preset.horizontalSafeFraction).coerceAtLeast(12.dp)
    val vertical = (extraVertical + fittedSide * preset.verticalSafeFraction).coerceAtLeast(12.dp)
    return horizontal to vertical
  }
  val horizontal = (width * preset.horizontalSafeFraction).coerceAtLeast(12.dp)
  val vertical = (height * preset.verticalSafeFraction).coerceAtLeast(12.dp)
  return horizontal to vertical
}

enum class WidgetBackgroundStyle(
  val label: String,
) {
  DYNAMIC_SURFACE(label = "Dynamic"),
  TINTED_PRIMARY(label = "Tinted"),
  PURE_BLACK_OLED(label = "OLED Black"),
  ;

  companion object {
    fun fromPersistedValue(raw: String?): WidgetBackgroundStyle =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DYNAMIC_SURFACE
  }
}

data class WidgetStyleConfig(
  val shapePreset: WidgetShapePreset = WidgetShapePreset.SQUARE,
  val backgroundStyle: WidgetBackgroundStyle = WidgetBackgroundStyle.DYNAMIC_SURFACE,
)
