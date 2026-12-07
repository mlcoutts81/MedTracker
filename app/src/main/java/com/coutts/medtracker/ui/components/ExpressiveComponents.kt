package com.coutts.medtracker.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimeInputDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.VibrantTimePickerDialog
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.coutts.medtracker.ui.theme.ExpressiveShapeTokens
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import kotlin.math.max
import kotlinx.coroutines.delay

/**
 * Official Material 3 Expressive motion, progress, loading, and shape-morphing helpers.
 */
object ExpressiveMotionDefaults {
  /** M3 Expressive < 200ms instant threshold: suppress loading indicators on fast local reads. */
  const val LOADING_DEBOUNCE_MS: Long = 200L

  /** Standard 4.dp active-to-track gap and 4.dp stop indicator dot for M3 3:1 contrast compliance. */
  val LinearTrackGapSize: Dp = 4.dp
  val LinearStopIndicatorSize: Dp = 4.dp

  /**
   * Resolves wave speed for [LinearWavyProgressIndicator]:
   * - `0.dp` when system `ANIMATOR_DURATION_SCALE == 0f` (Reduced Motion accessibility)
   * - `0.dp` when [progress] reaches `>= 1.0f` or `<= 0f` so completed schedules rest calmly
   * - [defaultWavelength] (1 wavelength/sec) while actively in progress (`0f < progress < 1f`).
   */
  fun resolveWaveSpeed(
    defaultWavelength: Dp,
    progress: Float,
    animatorDurationScale: Float,
  ): Dp {
    if (!animatorDurationScale.isFinite() || animatorDurationScale <= 0f) return 0.dp
    if (!progress.isFinite() || progress <= 0f || progress >= 1.0f) return 0.dp
    return defaultWavelength
  }

  /**
   * Resolves wave amplitude (`0f..1f`) for [LinearWavyProgressIndicator]:
   * - `0f` when `ANIMATOR_DURATION_SCALE == 0f`
   * - Smoothly dampens to `0f` at `progress == 0f` and `progress >= 1.0f` so completed daily
   *   schedules settle calmly into a crisp flat line.
   */
  fun resolveWaveAmplitude(
    progress: Float,
    animatorDurationScale: Float,
  ): Float {
    if (!animatorDurationScale.isFinite() || animatorDurationScale <= 0f) return 0f
    if (!progress.isFinite() || progress <= 0.02f || progress >= 1.0f) return 0f
    return when {
      progress < 0.10f -> ((progress - 0.02f) / 0.08f).coerceIn(0f, 1f)
      progress > 0.92f -> ((1.0f - progress) / 0.08f).coerceIn(0f, 1f)
      else -> 1f
    }
  }

  /**
   * Computes normalized stock bar fraction (`0f..1f`) for a medication profile card.
   */
  fun computeStockProgressFraction(
    stockCount: Int,
    refillThreshold: Int,
    isInhaler: Boolean,
  ): Float {
    if (stockCount <= 0) return 0f
    val baselineCapacity = if (isInhaler) 200 else 28
    val thresholdScaledCapacity = (refillThreshold.coerceAtLeast(1) * 4)
    val referenceMax = max(stockCount, max(baselineCapacity, thresholdScaledCapacity)).coerceAtLeast(1)
    return (stockCount.toFloat() / referenceMax.toFloat()).coerceIn(0f, 1f)
  }

  /**
   * Resolves interactive corner radius (`28.dp` full pill <-> `15.dp`/`16.dp` expressive squircle)
   * when pressed or toggled.
   */
  fun resolveInteractiveCornerRadius(
    isPressed: Boolean,
    isToggled: Boolean = false,
    restRadius: Dp = ExpressiveShapeTokens.PillRestCornerRadius,
    pressedRadius: Dp = ExpressiveShapeTokens.PressedSquircleCornerRadius,
    toggledRadius: Dp = ExpressiveShapeTokens.ToggledSquircleCornerRadius,
  ): Dp =
    when {
      isPressed -> pressedRadius
      isToggled -> toggledRadius
      else -> restRadius
    }

  fun readSystemAnimatorDurationScale(context: Context): Float =
    runCatching {
      Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
      )
    }.getOrDefault(1f)
}

@Composable
fun rememberSystemAnimatorDurationScale(): Float {
  val context = LocalContext.current
  var scale by remember {
    mutableFloatStateOf(ExpressiveMotionDefaults.readSystemAnimatorDurationScale(context))
  }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    scale = ExpressiveMotionDefaults.readSystemAnimatorDurationScale(context)
  }
  return scale
}

/**
 * Debounces transient `< 200ms` loading flags so fast local Room / DataStore reads never flash
 * a loading indicator, while waits `>= 200ms` smoothly reveal M3 Expressive's morphing indicator.
 */
@Composable
fun rememberDebouncedLoadingVisibility(
  isLoading: Boolean,
  debounceMs: Long = ExpressiveMotionDefaults.LOADING_DEBOUNCE_MS,
): Boolean {
  var showIndicator by remember { mutableStateOf(false) }
  LaunchedEffect(isLoading, debounceMs) {
    if (isLoading) {
      if (debounceMs > 0L) {
        delay(debounceMs)
      }
      showIndicator = true
    } else {
      showIndicator = false
    }
  }
  return isLoading && showIndicator
}

/**
 * M3 Expressive Contained Loading Indicator with `48.dp` touch/margin bounds and a `38.dp`
 * `primaryContainer` circle housing an `onPrimaryContainer` shape-morphing polygon sequence.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MedTrackerContainedLoadingIndicator(
  accessibilityLabel: String,
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
  indicatorColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      modifier
        .size(48.dp)
        .padding(5.dp)
        .semantics { contentDescription = accessibilityLabel },
  ) {
    ContainedLoadingIndicator(
      containerColor = containerColor,
      indicatorColor = indicatorColor,
      containerShape = CircleShape,
      modifier = Modifier.size(38.dp),
    )
  }
}

/**
 * M3 Expressive inline shape-morphing [LoadingIndicator] for compact button/row loading states.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MedTrackerInlineLoadingIndicator(
  modifier: Modifier = Modifier,
  size: Dp = 20.dp,
  color: Color = MaterialTheme.colorScheme.primary,
) {
  LoadingIndicator(
    color = color,
    modifier = modifier.size(size),
  )
}

/**
 * Determinate M3 Expressive [LinearWavyProgressIndicator] with smooth progress animation,
 * `ANIMATOR_DURATION_SCALE` reduced-motion support, and calm wave flattening at `100%` completion.
 */
@Composable
fun ExpressiveDailyWavyProgressBar(
  targetProgress: Float,
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.primary,
  trackColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
) {
  val coercedTarget = targetProgress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
  val animatorScale = rememberSystemAnimatorDurationScale()
  val animatedProgress by animateFloatAsState(
    targetValue = coercedTarget,
    animationSpec = WavyProgressIndicatorDefaults.ProgressAnimationSpec,
    label = "DailyAdherenceWavyProgress",
  )
  val wavelength = WavyProgressIndicatorDefaults.LinearDeterminateWavelength
  val waveSpeed =
    ExpressiveMotionDefaults.resolveWaveSpeed(
      defaultWavelength = wavelength,
      progress = coercedTarget,
      animatorDurationScale = animatorScale,
    )

  LinearWavyProgressIndicator(
    progress = { animatedProgress },
    color = color,
    trackColor = trackColor,
    gapSize = ExpressiveMotionDefaults.LinearTrackGapSize,
    stopSize = ExpressiveMotionDefaults.LinearStopIndicatorSize,
    amplitude = { current ->
      ExpressiveMotionDefaults.resolveWaveAmplitude(
        progress = current,
        animatorDurationScale = animatorScale,
      )
    },
    wavelength = wavelength,
    waveSpeed = waveSpeed,
    modifier =
      modifier
        .fillMaxWidth()
        .clearAndSetSemantics {},
  )
}

/**
 * M3 Expressive rounded [LinearProgressIndicator] featuring `StrokeCap.Round`, explicit `4.dp`
 * track gap (`gapSize`), and visible `4.dp` end stop indicator dot (`drawStopIndicator`) for
 * medication stock levels and PRN rolling 24h cooldown / dose-cap tracking.
 */
@Composable
fun ExpressiveGappedLinearProgressBar(
  targetProgress: Float,
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.primary,
  trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
  barHeight: Dp = 8.dp,
) {
  val coercedTarget = targetProgress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
  val animatedProgress by animateFloatAsState(
    targetValue = coercedTarget,
    animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
    label = "ExpressiveGappedProgress",
  )
  val animatedActiveColor by animateColorAsState(
    targetValue = color,
    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
    label = "ExpressiveProgressColor",
  )

  LinearProgressIndicator(
    progress = { animatedProgress },
    color = animatedActiveColor,
    trackColor = trackColor,
    strokeCap = StrokeCap.Round,
    gapSize = ExpressiveMotionDefaults.LinearTrackGapSize,
    drawStopIndicator = {
      ProgressIndicatorDefaults.drawStopIndicator(
        drawScope = this,
        stopSize = ExpressiveMotionDefaults.LinearStopIndicatorSize,
        color = animatedActiveColor,
        strokeCap = StrokeCap.Round,
      )
    },
    modifier =
      modifier
        .fillMaxWidth()
        .height(barHeight)
        .clearAndSetSemantics {},
  )
}

/**
 * Tactile M3 Expressive primary [Button] whose corner radius morphs smoothly between a full pill
 * (`28.dp`) and an expressive squircle (`15.dp`/`16.dp`) using `fastSpatialSpec()`, paired with
 * subtle press scale feedback.
 */
@Composable
fun ExpressiveMorphButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isToggled: Boolean = false,
  colors: ButtonColors = ButtonDefaults.buttonColors(),
  contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
  content: @Composable RowScope.() -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val cornerRadius by animateDpAsState(
    targetValue = ExpressiveMotionDefaults.resolveInteractiveCornerRadius(isPressed, isToggled),
    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    label = "MorphButtonCorner",
  )
  val pressScale by animateFloatAsState(
    targetValue = if (isPressed && enabled) 0.97f else 1f,
    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    label = "MorphButtonScale",
  )

  Button(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(cornerRadius),
    colors = colors,
    contentPadding = contentPadding,
    interactionSource = interactionSource,
    modifier =
      modifier.graphicsLayer {
        scaleX = pressScale
        scaleY = pressScale
      },
    content = content,
  )
}

/**
 * Tactile M3 Expressive [FilledTonalButton] with `fastSpatialSpec()` pill-to-squircle corner morphing.
 */
@Composable
fun ExpressiveMorphTonalButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isToggled: Boolean = false,
  colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
  contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
  content: @Composable RowScope.() -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val cornerRadius by animateDpAsState(
    targetValue = ExpressiveMotionDefaults.resolveInteractiveCornerRadius(isPressed, isToggled),
    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    label = "MorphTonalButtonCorner",
  )
  val pressScale by animateFloatAsState(
    targetValue = if (isPressed && enabled) 0.97f else 1f,
    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    label = "MorphTonalButtonScale",
  )

  FilledTonalButton(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(cornerRadius),
    colors = colors,
    contentPadding = contentPadding,
    interactionSource = interactionSource,
    modifier =
      modifier.graphicsLayer {
        scaleX = pressScale
        scaleY = pressScale
      },
    content = content,
  )
}

/**
 * Tactile M3 Expressive [OutlinedButton] with `fastSpatialSpec()` pill-to-squircle corner morphing.
 */
@Composable
fun ExpressiveMorphOutlinedButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isToggled: Boolean = false,
  border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
  contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
  content: @Composable RowScope.() -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val cornerRadius by animateDpAsState(
    targetValue = ExpressiveMotionDefaults.resolveInteractiveCornerRadius(isPressed, isToggled),
    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    label = "MorphOutlinedButtonCorner",
  )
  val pressScale by animateFloatAsState(
    targetValue = if (isPressed && enabled) 0.97f else 1f,
    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    label = "MorphOutlinedButtonScale",
  )

  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(cornerRadius),
    border = border,
    contentPadding = contentPadding,
    interactionSource = interactionSource,
    modifier =
      modifier.graphicsLayer {
        scaleX = pressScale
        scaleY = pressScale
      },
    content = content,
  )
}

/**
 * Decorative M3 Expressive [MaterialShapes] (`RoundedPolygon`) icon container for empty states,
 * adherence celebration milestones, and `WhatsNewSheet` feature highlights.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressivePolygonIconBadge(
  icon: ImageVector,
  polygon: RoundedPolygon = MaterialShapes.Sunny,
  containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
  contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
  badgeSize: Dp = 52.dp,
  iconSize: Dp = 24.dp,
  modifier: Modifier = Modifier,
) {
  val polygonShape = polygon.toShape()
  Surface(
    shape = polygonShape,
    color = containerColor,
    contentColor = contentColor,
    modifier = modifier.size(badgeSize),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(iconSize),
      )
    }
  }
}

/**
 * Returns a curated sequence of M3 Expressive [RoundedPolygon]s (`Sunny`, `Cookie9Sided`,
 * `Clover4Leaf`, `SoftBurst`) for feature highlight rows.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object ExpressivePolygonCatalog {
  val highlightPolygons: List<RoundedPolygon>
    get() =
      listOf(
        MaterialShapes.Sunny,
        MaterialShapes.Cookie9Sided,
        MaterialShapes.Clover4Leaf,
        MaterialShapes.SoftBurst,
      )

  fun polygonForIndex(index: Int): RoundedPolygon {
    val list = highlightPolygons
    return list[(index.mod(list.size))]
  }
}

/**
 * Returns connected Material 3 1.5.0 [ToggleButtonShapes] (`connectedLeadingButtonShapes`,
 * `connectedMiddleButtonShapes`, `connectedTrailingButtonShapes`) for single-select morphing rows.
 */
@Composable
fun expressiveConnectedToggleShapes(
  index: Int,
  count: Int,
): ToggleButtonShapes =
  when {
    count <= 1 -> ButtonGroupDefaults.connectedMiddleButtonShapes()
    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
    index == count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
  }

/**
 * Official Material 3 1.5.0 [VibrantTimePickerDialog] with `TimePickerDefaults.vibrantColors()`,
 * `TimeInputDefaults.vibrantColors()`, saveable dial <-> keyboard input toggle, and state
 * restoration across rotation and foldable posture changes.
 */
@Composable
fun MedTrackerVibrantTimePickerDialog(
  title: String,
  confirmLabel: String,
  initialHour: Int,
  initialMinute: Int,
  onConfirm: (hour: Int, minute: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  // Subscribe to reactive LocalSystemDateTimeFormatter while explicitly checking DateFormat.is24HourFormat(context)
  val observedFormatter = LocalSystemDateTimeFormatter.current
  val is24Hour =
    remember(context, observedFormatter.is24Hour) {
      SystemDateTimeFormatter.is24HourFormat(context)
    }
  val pickerState =
    key(is24Hour) {
      rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = is24Hour,
      )
    }
  var showDialMode by rememberSaveable { mutableStateOf(true) }

  VibrantTimePickerDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      Button(
        onClick = { onConfirm(pickerState.hour, pickerState.minute) },
        modifier = Modifier.height(48.dp),
      ) {
        Text(confirmLabel)
      }
    },
    modeToggleButton = {
      IconButton(
        onClick = { showDialMode = !showDialMode },
        modifier =
          Modifier.semantics {
            contentDescription =
              if (showDialMode) {
                "Switch to keyboard time input"
              } else {
                "Switch to clock dial time picker"
              }
          },
      ) {
        Icon(
          imageVector = if (showDialMode) Icons.Rounded.Keyboard else Icons.Rounded.Schedule,
          contentDescription = null,
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.height(48.dp),
      ) {
        Text("Cancel")
      }
    },
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelLargeEmphasized,
      modifier = Modifier.padding(bottom = 16.dp),
    )
    if (showDialMode) {
      TimePicker(
        state = pickerState,
        colors = TimePickerDefaults.vibrantColors(),
      )
    } else {
      TimeInput(
        state = pickerState,
        colors = TimeInputDefaults.vibrantColors(),
      )
    }
  }
}
