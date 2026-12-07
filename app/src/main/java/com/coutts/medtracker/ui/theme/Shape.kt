package com.coutts.medtracker.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Official Material 3 Expressive corner shape scale for MedTracker:
 * - Outer grouped cards & hero containers: `28.dp` (`extraLarge`)
 * - Major standalone cards: `24.dp` (`large`)
 * - Nested slot / item cards: `20.dp` / `16.dp` (`medium`)
 * - Compact tags & chips: `8.dp` (`small`) / `4.dp` (`extraSmall`)
 * - Interactive primary action pills: `CircleShape` (`28.dp` radius), morphing to `15.dp` squircle on press/toggle.
 */
val MedTrackerShapes =
  Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

object ExpressiveShapeTokens {
  val OuterGroupedCardRadius: Dp = 28.dp
  val NestedCardRadius: Dp = 20.dp
  val NestedInnerItemRadius: Dp = 16.dp
  val PillRestCornerRadius: Dp = 28.dp
  val PressedSquircleCornerRadius: Dp = 15.dp
  val ToggledSquircleCornerRadius: Dp = 16.dp

  val OuterGroupedCardShape: Shape = RoundedCornerShape(OuterGroupedCardRadius)
  val NestedCardShape: Shape = RoundedCornerShape(NestedCardRadius)
  val NestedInnerItemShape: Shape = RoundedCornerShape(NestedInnerItemRadius)
  val ModalSheetTopShape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
  val ActionPillShape: Shape = CircleShape
}
