package com.coutts.medtracker.ui.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.coutts.medtracker.ui.components.FloatingPillToolbar
import com.coutts.medtracker.ui.components.FloatingToolbarOrientation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

enum class AdaptiveWidthLayout {
  COMPACT,
  MEDIUM,
  EXPANDED,
  ;

  val isMediumOrExpanded: Boolean
    get() = this != COMPACT

  companion object {
    fun fromWidthDp(widthDp: Int): AdaptiveWidthLayout =
      when {
        widthDp >= 840 -> EXPANDED
        widthDp >= 600 -> MEDIUM
        else -> COMPACT
      }

    fun fromMaterialWindowWidthSizeClass(sizeClass: WindowWidthSizeClass): AdaptiveWidthLayout =
      when (sizeClass) {
        WindowWidthSizeClass.Expanded -> EXPANDED
        WindowWidthSizeClass.Medium -> MEDIUM
        else -> COMPACT
      }
  }
}

/**
 * Physical vertical hinge/crease bounds in window coordinates (`Dp`) when running on an unfolded
 * foldable display such as Pixel Fold / Pixel Pro Fold.
 */
data class VerticalHingeBounds(
  val windowLeftDp: Dp,
  val windowRightDp: Dp,
  val widthDp: Dp,
  val isSeparating: Boolean,
) {
  val windowCenterDp: Dp
    get() = (windowLeftDp + windowRightDp) * 0.5f
}

data class MedTrackerAdaptiveSpec(
  val widthLayout: AdaptiveWidthLayout = AdaptiveWidthLayout.COMPACT,
  val windowWidthSizeClass: WindowWidthSizeClass =
    when (widthLayout) {
      AdaptiveWidthLayout.EXPANDED -> WindowWidthSizeClass.Expanded
      AdaptiveWidthLayout.MEDIUM -> WindowWidthSizeClass.Medium
      AdaptiveWidthLayout.COMPACT -> WindowWidthSizeClass.Compact
    },
  val isLandscape: Boolean = false,
  val verticalHinge: VerticalHingeBounds? = null,
  val navigationChromeHidden: Boolean = false,
) {
  val isWideScreen: Boolean
    get() = windowWidthSizeClass != WindowWidthSizeClass.Compact || widthLayout.isMediumOrExpanded

  val useSideFloatingToolbar: Boolean
    get() = isWideScreen || isLandscape

  val usesNavigationRail: Boolean
    get() = useSideFloatingToolbar

  val usesTwoPaneLayout: Boolean
    get() = widthLayout.isMediumOrExpanded

  /** Natural 24.dp minimum gutter over a foldable crease or between side-by-side panes. */
  val paneGutterWidth: Dp
    get() = verticalHinge?.widthDp?.coerceAtLeast(24.dp) ?: 24.dp

  /** Start clearance reserved for the left-side vertical floating pill capsule when visible. */
  val sideToolbarClearance: Dp
    get() = if (useSideFloatingToolbar && !navigationChromeHidden) 96.dp else 0.dp

  /**
   * Bottom list clearance: 96.dp when the bottom floating pill toolbar is visible, or 16.dp when
   * the toolbar pivots to the left side or is hidden so landscape screens use full vertical height.
   */
  val bottomToolbarClearance: Dp
    get() = if (useSideFloatingToolbar || navigationChromeHidden) 16.dp else 96.dp
}

val LocalMedTrackerAdaptiveSpec = staticCompositionLocalOf { MedTrackerAdaptiveSpec() }

private tailrec fun Context.findActivityOrNull(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
  }

/**
 * Computes [MedTrackerAdaptiveSpec] using `currentWindowAdaptiveInfo()`, optional
 * `calculateWindowSizeClass(activity)` [windowWidthSizeClass], `LocalConfiguration` orientation,
 * and `WindowInfoTracker` vertical [FoldingFeature] hinge detection.
 */
@Composable
fun rememberMedTrackerAdaptiveSpec(
  windowWidthSizeClass: WindowWidthSizeClass? = null,
): MedTrackerAdaptiveSpec {
  val configuration = LocalConfiguration.current
  val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

  val adaptiveInfo = currentWindowAdaptiveInfoV2()
  val adaptiveWidthFromWindowCore =
    when {
      adaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
        androidx.window.core.layout.WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND,
      ) -> AdaptiveWidthLayout.EXPANDED
      adaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
        androidx.window.core.layout.WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
      ) -> AdaptiveWidthLayout.MEDIUM
      else -> AdaptiveWidthLayout.COMPACT
    }

  val resolvedWidthLayout =
    windowWidthSizeClass?.let { AdaptiveWidthLayout.fromMaterialWindowWidthSizeClass(it) }
      ?: adaptiveWidthFromWindowCore

  val resolvedMaterialSizeClass =
    windowWidthSizeClass
      ?: when (resolvedWidthLayout) {
        AdaptiveWidthLayout.EXPANDED -> WindowWidthSizeClass.Expanded
        AdaptiveWidthLayout.MEDIUM -> WindowWidthSizeClass.Medium
        AdaptiveWidthLayout.COMPACT -> WindowWidthSizeClass.Compact
      }

  val context = LocalContext.current
  val activity = remember(context) { context.findActivityOrNull() }
  val lifecycleOwner = LocalLifecycleOwner.current
  val layoutInfoFlow =
    remember(context, activity, lifecycleOwner) {
      if (activity != null) {
        WindowInfoTracker.getOrCreate(context)
          .windowLayoutInfo(activity)
          .stateIn(
            scope = lifecycleOwner.lifecycleScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = null,
          )
      } else {
        MutableStateFlow(null)
      }
    }
  val windowLayoutInfo by layoutInfoFlow.collectAsStateWithLifecycle()
  val density = LocalDensity.current

  val verticalHinge =
    remember(windowLayoutInfo, density) {
      val verticalFold =
        windowLayoutInfo
          ?.displayFeatures
          ?.filterIsInstance<FoldingFeature>()
          ?.firstOrNull { it.orientation == FoldingFeature.Orientation.VERTICAL }
      verticalFold?.let { feature ->
        with(density) {
          VerticalHingeBounds(
            windowLeftDp = feature.bounds.left.toDp(),
            windowRightDp = feature.bounds.right.toDp(),
            widthDp = feature.bounds.width().toDp(),
            isSeparating =
              feature.isSeparating || feature.state == FoldingFeature.State.HALF_OPENED,
          )
        }
      }
    }

  return MedTrackerAdaptiveSpec(
    widthLayout = resolvedWidthLayout,
    windowWidthSizeClass = resolvedMaterialSizeClass,
    isLandscape = isLandscape,
    verticalHinge = verticalHinge,
  )
}

/**
 * Standardized Material 3 top header across Today, Calendar, and Medications featuring
 * Google Sans Flex headline typography on the start edge and a persistent accessible `48.dp`
 * tonal circular Settings button on the trailing edge.
 */
@Composable
fun MedTrackerScreenTopHeader(
  title: String,
  subtitle: String,
  onOpenSettingsClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(
      modifier = Modifier.weight(1f).padding(end = 12.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.headlineMediumEmphasized,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }

    TopBarSettingsButton(onClick = onOpenSettingsClick)
  }
}

@Composable
fun TopBarSettingsButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .size(48.dp)
        .semantics { contentDescription = "Open Settings" },
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = Icons.Outlined.Settings,
        contentDescription = null,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

/**
 * Unified adaptive navigation shell for MedTracker:
 * - Portrait phone (`useSideFloatingToolbar == false`): Material 3 Expressive horizontal
 *   [FloatingPillToolbar] anchored at the bottom center with `96.dp` bottom list clearance.
 * - Landscape phone, unfolded foldable, or tablet (`useSideFloatingToolbar == true`): Pivots the
 *   exact same [FloatingPillToolbar] into a vertically-centered floating stadium capsule on the
 *   start edge with `96.dp` start content safe padding and full vertical list height.
 * - Hides both toolbar orientations completely when [hideNavigationChrome] is `true` (standalone
 *   `SETTINGS` or `ADD_EDIT_MEDICATION`).
 */
@Composable
fun AdaptiveMedTrackerScaffold(
  adaptiveSpec: MedTrackerAdaptiveSpec,
  selectedDestination: MedTrackerDestination,
  onSelectDestination: (MedTrackerDestination) -> Unit,
  showBottomAddFabOnCompact: Boolean,
  onAddMedicationClick: () -> Unit,
  snackbarHostState: SnackbarHostState,
  hideNavigationChrome: Boolean = false,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val configuration = LocalConfiguration.current
  val isLandscape =
    adaptiveSpec.isLandscape || configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
  val windowWidthSizeClass = adaptiveSpec.windowWidthSizeClass
  val isWideScreen =
    windowWidthSizeClass != WindowWidthSizeClass.Compact ||
      adaptiveSpec.widthLayout.isMediumOrExpanded
  val useSideFloatingToolbar = isWideScreen || isLandscape

  val effectiveSpec =
    adaptiveSpec.copy(
      isLandscape = isLandscape,
      navigationChromeHidden = hideNavigationChrome,
    )

  val safeTopAndHorizontalInsets =
    WindowInsets.systemBars
      .union(WindowInsets.displayCutout)
      .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

  val horizontalToolbarScrollBehavior =
    FloatingToolbarDefaults.exitAlwaysScrollBehavior(
      exitDirection = FloatingToolbarExitDirection.Bottom,
    )

  LaunchedEffect(selectedDestination, hideNavigationChrome, useSideFloatingToolbar) {
    horizontalToolbarScrollBehavior.state.offset = 0f
  }

  val attachBottomScrollBehavior = !useSideFloatingToolbar && !hideNavigationChrome

  CompositionLocalProvider(LocalMedTrackerAdaptiveSpec provides effectiveSpec) {
    Box(
      modifier =
        modifier
          .fillMaxSize()
          .background(MaterialTheme.colorScheme.background),
    ) {
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .then(
              if (attachBottomScrollBehavior) {
                Modifier.nestedScroll(horizontalToolbarScrollBehavior)
              } else {
                Modifier
              },
            )
            .windowInsetsPadding(safeTopAndHorizontalInsets)
            .padding(start = effectiveSpec.sideToolbarClearance),
      ) {
        content()
      }

      if (!useSideFloatingToolbar && !hideNavigationChrome) {
        val bgColor = MaterialTheme.colorScheme.background
        Box(
          modifier =
            Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .height(104.dp)
              .background(
                Brush.verticalGradient(
                  0.0f to Color.Transparent,
                  0.58f to bgColor.copy(alpha = 0.68f),
                  1.0f to bgColor.copy(alpha = 0.94f),
                ),
              ),
        )
      }

      SnackbarHost(
        hostState = snackbarHostState,
        modifier =
          Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(
              start = if (useSideFloatingToolbar && !hideNavigationChrome) 112.dp else 16.dp,
              end = 16.dp,
              top = 16.dp,
              bottom = if (useSideFloatingToolbar || hideNavigationChrome) 16.dp else 92.dp,
            )
            .widthIn(max = 560.dp),
      )

      val navSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
      val navEffectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

      if (useSideFloatingToolbar) {
        AnimatedVisibility(
          visible = !hideNavigationChrome,
          enter = slideInHorizontally(animationSpec = navSpatialSpec) { -it } + fadeIn(animationSpec = navEffectsSpec),
          exit = slideOutHorizontally(animationSpec = navSpatialSpec) { -it } + fadeOut(animationSpec = navEffectsSpec),
          modifier =
            Modifier
              .align(Alignment.CenterStart)
              .systemBarsPadding()
              .displayCutoutPadding()
              .padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
        ) {
          FloatingPillToolbar(
            selectedDestination = selectedDestination,
            onSelectDestination = onSelectDestination,
            showAddFab = showBottomAddFabOnCompact,
            onAddMedicationClick = onAddMedicationClick,
            orientation = FloatingToolbarOrientation.VERTICAL,
          )
        }
      } else {
        AnimatedVisibility(
          visible = !hideNavigationChrome,
          enter = slideInVertically(animationSpec = navSpatialSpec) { it } + fadeIn(animationSpec = navEffectsSpec),
          exit = slideOutVertically(animationSpec = navSpatialSpec) { it } + fadeOut(animationSpec = navEffectsSpec),
          modifier = Modifier.align(Alignment.BottomCenter),
        ) {
          FloatingPillToolbar(
            selectedDestination = selectedDestination,
            onSelectDestination = onSelectDestination,
            showAddFab = showBottomAddFabOnCompact,
            onAddMedicationClick = onAddMedicationClick,
            orientation = FloatingToolbarOrientation.HORIZONTAL,
            scrollBehavior = horizontalToolbarScrollBehavior,
            modifier =
              Modifier
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
          )
        }
      }
    }
  }
}

/**
 * Hinge-aware two-pane split container for unfolded foldables and tablets:
 * - Places a natural `24.dp` (or wider physical hinge width) gutter over any detected vertical
 *   [FoldingFeature] crease when the crease falls inside `[25%..75%]` of the content area.
 * - Falls back cleanly to proportional [primaryFraction] / `(1 - primaryFraction)` panes with a
 *   `24.dp` gutter on tablets and desktop windows.
 */
@Composable
fun HingeAwareTwoPaneLayout(
  primaryFraction: Float,
  modifier: Modifier = Modifier,
  adaptiveSpec: MedTrackerAdaptiveSpec = LocalMedTrackerAdaptiveSpec.current,
  primaryPane: @Composable () -> Unit,
  secondaryPane: @Composable () -> Unit,
) {
  val density = LocalDensity.current
  var containerWindowLeftPx by remember { mutableFloatStateOf(0f) }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .onGloballyPositioned { coords ->
          containerWindowLeftPx = coords.positionInWindow().x
        },
  ) {
    val totalWidth = maxWidth
    val gutterWidth = adaptiveSpec.paneGutterWidth
    val containerWindowLeftDp = with(density) { containerWindowLeftPx.toDp() }
    val localHingeCenterDp =
      adaptiveSpec.verticalHinge?.let { it.windowCenterDp - containerWindowLeftDp }

    if (
      localHingeCenterDp != null &&
        localHingeCenterDp >= totalWidth * 0.25f &&
        localHingeCenterDp <= totalWidth * 0.75f
    ) {
      val leftPaneWidth = (localHingeCenterDp - gutterWidth * 0.5f).coerceAtLeast(200.dp)
      Row(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.width(leftPaneWidth).fillMaxHeight()) {
          primaryPane()
        }
        Spacer(modifier = Modifier.width(gutterWidth))
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          secondaryPane()
        }
      }
    } else {
      val clampedPrimary = primaryFraction.coerceIn(0.30f, 0.70f)
      Row(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(clampedPrimary).fillMaxHeight()) {
          primaryPane()
        }
        Spacer(modifier = Modifier.width(gutterWidth))
        Box(modifier = Modifier.weight(1f - clampedPrimary).fillMaxHeight()) {
          secondaryPane()
        }
      }
    }
  }
}
