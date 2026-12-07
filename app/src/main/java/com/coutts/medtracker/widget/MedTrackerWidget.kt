package com.coutts.medtracker.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProviders
import androidx.glance.color.DynamicThemeColorProviders
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.coutts.medtracker.MainActivity
import com.coutts.medtracker.MedTrackerApplication
import com.coutts.medtracker.R
import com.coutts.medtracker.data.MedicationRepository
import com.coutts.medtracker.data.NextDueTimeSlotGroup
import com.coutts.medtracker.data.local.MedTrackerDatabase
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.notifications.LiveDoseNotificationManager
import com.coutts.medtracker.tile.MedTrackerTileService
import com.coutts.medtracker.ui.settings.ThemePreferences
import com.coutts.medtracker.ui.settings.ThemePreferencesRepository
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException

// Material 3 dynamic Glance colour scheme backed by Android 12+ system tonal resources
val Material3DynamicGlanceColorScheme: ColorProviders = DynamicThemeColorProviders

// ActionParameters keys matching OverdueDosePromptActivity intent extras & background ActionCallbacks
val MedIdKey = ActionParameters.Key<Long>(OverdueDosePromptActivity.EXTRA_MED_ID)
val ScheduledDateKey = ActionParameters.Key<String>(OverdueDosePromptActivity.EXTRA_SCHEDULED_DATE)
val ScheduledTimeKey = ActionParameters.Key<String>(OverdueDosePromptActivity.EXTRA_SCHEDULE_TIME_STR)
val ScheduledMillisKey = ActionParameters.Key<Long>(OverdueDosePromptActivity.EXTRA_SCHEDULED_MILLIS)

// Glance per-widget state keys for forcing immediate RemoteViews recomposition
val GlanceShapePresetKey = stringPreferencesKey("widget_shape_preset")
val GlanceBgStyleKey = stringPreferencesKey("widget_bg_style")
val GlanceThemeModeKey = stringPreferencesKey("widget_theme_mode")
val GlanceRefreshNonceKey = longPreferencesKey("refresh_nonce")

/**
 * Saves [preset] and [bgStyle] to app DataStore, writes them plus a fresh `refresh_nonce`
 * into every active widget's [PreferencesGlanceStateDefinition], and immediately calls
 * `MedTrackerWidget().update(context, glanceId)` so Glance never serves stale cached RemoteViews.
 */
suspend fun applyWidgetStyleToAllInstances(
  context: Context,
  preset: WidgetShapePreset,
  bgStyle: WidgetBackgroundStyle,
  extraAppWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
) {
  val appCtx = context.applicationContext
  val updatedConfig = WidgetStyleConfig(shapePreset = preset, backgroundStyle = bgStyle)

  val prefsStore =
    (appCtx as? MedTrackerApplication)?.container?.themePreferencesRepository
      ?: ThemePreferencesRepository(appCtx)
  prefsStore.updateWidgetStyle(updatedConfig)

  val latestPrefs =
    runCatching { ThemePreferencesRepository.readCurrentPreferences(appCtx) }
      .getOrElse { ThemePreferences(widgetStyle = updatedConfig) }

  val manager = GlanceAppWidgetManager(appCtx)
  val glanceIds = LinkedHashSet<GlanceId>()
  runCatching { glanceIds.addAll(manager.getGlanceIds(MedTrackerWidget::class.java)) }
  if (extraAppWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
    runCatching { glanceIds.add(manager.getGlanceIdBy(extraAppWidgetId)) }
  }

  val nonce = System.currentTimeMillis()
  val widget = MedTrackerWidget()
  for (glanceId in glanceIds) {
    runCatching {
      updateAppWidgetState(appCtx, PreferencesGlanceStateDefinition, glanceId) { prefs ->
        prefs.toMutablePreferences().apply {
          this[GlanceShapePresetKey] = preset.name
          this[GlanceBgStyleKey] = bgStyle.name
          this[GlanceThemeModeKey] = latestPrefs.themeMode.name
          this[GlanceRefreshNonceKey] = nonce
        }
      }
      widget.update(appCtx, glanceId)
    }
  }
}

/**
 * Updates active [MedTrackerWidget] instances ONLY if at least one widget is actually placed on
 * the home screen (`GlanceAppWidgetManager(appCtx).getGlanceIds(...).isNotEmpty()`).
 * Never writes `refresh_nonce` on routine dose or date refreshes so cached polygon alpha-mask
 * bitmaps are reused with zero DataStore churn.
 */
suspend fun updatePlacedMedTrackerWidgetsIfAny(context: Context): Boolean {
  val appCtx = context.applicationContext
  MedTrackerTileService.requestTileSync(appCtx)
  val hasPlacedWidgets =
    runCatching {
      GlanceAppWidgetManager(appCtx)
        .getGlanceIds(MedTrackerWidget::class.java)
        .isNotEmpty()
    }.getOrDefault(false)
  if (hasPlacedWidgets) {
    MedTrackerWidget().updateAll(appCtx)
  }
  return hasPlacedWidgets
}

suspend fun refreshAllMedTrackerWidgets(context: Context) {
  updatePlacedMedTrackerWidgetsIfAny(context)
}

class MedTrackerWidget : GlanceAppWidget() {

  override val stateDefinition: GlanceStateDefinition<Preferences> = PreferencesGlanceStateDefinition

  override val sizeMode: SizeMode = SizeMode.Exact

  private data class WidgetPreloadSnapshot(
    val upNextState: UpNextWidgetState,
    val fallbackThemePreferences: ThemePreferences,
    val density: Float,
    val renderNowMillis: Long,
  )

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val fallbackEmptyWidgetState = UpNextWidgetState.fromTimeSlotGroup(null)
    val nowAtProvide = System.currentTimeMillis()
    val preload =
      runCatching {
        val appCtx = context.applicationContext ?: context
        val prefs =
          runCatching { ThemePreferencesRepository.readCurrentPreferences(appCtx) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrElse { ThemePreferences() }
        val slotGroup =
          runCatching { queryNextDueTimeSlotGroup(appCtx) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull()
        val systemFormatter = SystemDateTimeFormatter.fromContext(appCtx)
        val computedState =
          runCatching {
            UpNextWidgetState.fromTimeSlotGroup(
              slotGroup = slotGroup,
              hideMedicationNames = prefs.hideMedicationNamesOnExternalSurfaces,
              formatter = systemFormatter,
            )
          }.getOrElse { fallbackEmptyWidgetState }
        val resolvedDensity =
          runCatching { appCtx.resources.displayMetrics.density }
            .getOrDefault(1f)
            .let { if (it.isFinite() && it >= 1f) it else 1f }
        WidgetPreloadSnapshot(
          upNextState = computedState,
          fallbackThemePreferences = prefs,
          density = resolvedDensity,
          renderNowMillis = System.currentTimeMillis(),
        )
      }.onFailure {
        if (it is CancellationException) throw it
      }.getOrElse {
        WidgetPreloadSnapshot(
          upNextState = fallbackEmptyWidgetState,
          fallbackThemePreferences = ThemePreferences(),
          density = 1f,
          renderNowMillis = nowAtProvide,
        )
      }

    val upNextState = preload.upNextState
    val fallbackThemePreferences = preload.fallbackThemePreferences
    val density = preload.density

    provideContent {
      val prefs = currentState<Preferences>()
      val activePreset =
        prefs[GlanceShapePresetKey]?.let { WidgetShapePreset.fromPersistedValue(it) }
          ?: fallbackThemePreferences.widgetStyle.shapePreset
      val activeBgStyle =
        prefs[GlanceBgStyleKey]?.let { WidgetBackgroundStyle.fromPersistedValue(it) }
          ?: fallbackThemePreferences.widgetStyle.backgroundStyle
      val activeThemeMode =
        prefs[GlanceThemeModeKey]?.let { raw ->
          com.coutts.medtracker.ui.settings.AppThemeMode.entries.firstOrNull {
            it.name.equals(raw, ignoreCase = true)
          }
        } ?: fallbackThemePreferences.themeMode
      // Read refreshNonce inside provideContent so explicit style & undo changes trigger recomposition
      @Suppress("UNUSED_VARIABLE")
      val refreshNonce = prefs[GlanceRefreshNonceKey] ?: 0L

      val activeUndoSnapshot =
        WidgetQuickLogUndoCodec.readActiveSnapshotOrNull(
          prefs = prefs,
          nowMillis = System.currentTimeMillis().coerceAtLeast(preload.renderNowMillis),
        )

      val resourcePalette =
        WidgetColorResolver.resolveResourcePalette(
          appThemeMode = activeThemeMode,
          bgStyle = activeBgStyle,
          isOverdue = activeUndoSnapshot == null && upNextState.isOverdue,
        )

      GlanceTheme(colors = Material3DynamicGlanceColorScheme) {
        val rawSize = LocalSize.current
        val clampedWidth: Dp = clampWidgetDimensionDp(rawSize.width)
        val clampedHeight: Dp = clampWidgetDimensionDp(rawSize.height)

        // Strict 1:1 square aspect-ratio lock across all grid resize dimensions (2x2, 4x2, 2x4, 5x5)
        val squareSideDp: Dp = minOf(clampedWidth, clampedHeight)
        val safeBoxDp: Dp = computeSafeBoxDp(activePreset, squareSideDp)
        val squareSidePx: Int =
          PolygonBitmapRenderer.clampSquareSidePx((squareSideDp.value * density).roundToInt())

        val tier = resolveWidgetSizeTier(safeBoxDp)

        // Pure #FFFFFFFF alpha-mask Bitmap — cached in LruCache(4) by "${preset.name}_${squareSidePx}"
        val whiteMaskBitmap =
          PolygonBitmapRenderer.renderSquareShapeMaskOrNull(
            preset = activePreset,
            squareSidePx = squareSidePx,
            density = density,
          )

        val quickLogAction: Action = buildQuickLogCallbackAction(upNextState)
        val undoLogAction: Action = actionRunCallback<WidgetUndoLogAction>()
        val openAppAction: Action = actionStartActivity<MainActivity>()

        val surfaceA11yLabel =
          when {
            activeUndoSnapshot != null ->
              "Logged ${activeUndoSnapshot.slotTimeLabel} ${AppFlavorConfig.itemPlural}. Tap Undo pill to revert, or tap card to open ${AppFlavorConfig.appName}."
            upNextState.isDueToday ->
              "${upNextState.headerLabel} ${upNextState.timeText}, ${upNextState.standardTileSubtitle}. Tap card to open ${AppFlavorConfig.appName}, or tap ${upNextState.quickLogPillLabel} button to log."
            upNextState.isTomorrow ->
              "${upNextState.standardTileSubtitle} at ${upNextState.timeText}. Tap to open ${AppFlavorConfig.appName}."
            else ->
              "${upNextState.headerLabel} ${upNextState.timeText}: ${upNextState.primaryMedText}"
          }

        // Outer root Box: transparent full-size frame absorbing non-square launcher grid cells
        Box(
          modifier = GlanceModifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          // Inner 1:1 Square Container Box: Top/outer zone ALWAYS opens MainActivity
          Box(
            modifier =
              GlanceModifier
                .size(squareSideDp)
                .clickable(openAppAction)
                .semantics { contentDescription = surfaceA11yLabel },
            contentAlignment = Alignment.Center,
          ) {
            if (whiteMaskBitmap != null) {
              // 1a) Pure #FFFFFFFF polygon alpha-mask tinted natively via @ColorRes ColorProvider
              Image(
                provider = ImageProvider(whiteMaskBitmap),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(resourcePalette.containerColorProvider),
                modifier = GlanceModifier.size(squareSideDp),
              )
            } else {
              // 1b) Zero-bitmap native rounded surface fallback if bitmap allocation fails
              Box(
                modifier =
                  GlanceModifier
                    .size(squareSideDp)
                    .cornerRadius(28.dp)
                    .background(ColorProvider(R.color.widget_bg_surface)),
              ) {}
            }

            // 2) Shape-inscribed safeBoxDp Column: makes bottom clipping mathematically impossible
            Column(
              modifier = GlanceModifier.size(safeBoxDp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              when {
                activeUndoSnapshot != null ->
                  InlineUndoConfirmationContent(
                    snapshot = activeUndoSnapshot,
                    tier = tier,
                    safeBoxDp = safeBoxDp,
                    palette = resourcePalette,
                    undoAction = undoLogAction,
                  )
                tier == WidgetSizeTier.COMPACT ->
                  MicroUpNextContent(
                    state = upNextState,
                    palette = resourcePalette,
                    quickLogAction = quickLogAction,
                  )
                tier == WidgetSizeTier.MEDIUM ->
                  StandardTileUpNextContent(
                    state = upNextState,
                    palette = resourcePalette,
                    safeBoxDp = safeBoxDp,
                    quickLogAction = quickLogAction,
                  )
                else ->
                  ExpandedUpNextContent(
                    state = upNextState,
                    palette = resourcePalette,
                    quickLogAction = quickLogAction,
                  )
              }
            }
          }
        }
      }
    }
  }

  companion object {
    val MIN_WIDGET_DIMENSION_DP: Dp = 96.dp
    val MAX_WIDGET_DIMENSION_DP: Dp = 420.dp
    val DEFAULT_WIDGET_DIMENSION_DP: Dp = 156.dp

    /**
     * Sanitizes `LocalSize.current` width/height on Android 17 QPR2 (including 5x5 grids and
     * initial 0dp / Dp.Unspecified states) and clamps strictly into `96.dp..420.dp`.
     */
    fun clampWidgetDimensionDp(
      raw: Dp,
      fallback: Dp = DEFAULT_WIDGET_DIMENSION_DP,
    ): Dp {
      if (!raw.value.isFinite() || raw.value <= 0f) {
        return fallback.coerceIn(MIN_WIDGET_DIMENSION_DP, MAX_WIDGET_DIMENSION_DP)
      }
      return raw.coerceIn(MIN_WIDGET_DIMENSION_DP, MAX_WIDGET_DIMENSION_DP)
    }

    suspend fun queryNextDueTimeSlotGroup(context: Context): NextDueTimeSlotGroup? {
      val app = context.applicationContext as? MedTrackerApplication
      if (app != null) {
        return app.container.repository.getNextDueTimeSlotGroup()
      }
      val db = MedTrackerDatabase.getInstance(context)
      val zoneId = ZoneId.systemDefault()
      val today = LocalDate.now(zoneId)
      val tomorrow = today.plusDays(1)
      val activeMeds = db.medicationDao().getActiveMedicationsOnce()
      val logsToday = db.doseLogDao().getLogsForDateOnce(today.toString())
      val logsTomorrow = db.doseLogDao().getLogsForDateOnce(tomorrow.toString())
      return MedicationRepository.computeNextDueTimeSlotGroup(
        activeMedications = activeMeds,
        logsToday = logsToday,
        logsTomorrow = logsTomorrow,
        today = today,
        nowMillis = System.currentTimeMillis(),
        zoneId = zoneId,
      )
    }

    private fun buildQuickLogCallbackAction(state: UpNextWidgetState): Action {
      if (!state.isDueToday || state.scheduledDate == null || state.scheduledTime == null) {
        return actionStartActivity<MainActivity>()
      }

      val medIdParam = state.singleMedicationId ?: -1L
      val params =
        actionParametersOf(
          MedIdKey to medIdParam,
          ScheduledDateKey to state.scheduledDate,
          ScheduledTimeKey to state.scheduledTime,
          ScheduledMillisKey to state.scheduledTimeMillis,
        )

      return actionRunCallback<WidgetQuickLogAction>(params)
    }
  }
}

/**
 * Transient 5.5-second inline confirmation state rendered immediately after [WidgetQuickLogAction]
 * logs a due slot: shows `"✓ Logged!"` + a tappable `40.dp` `"Undo"` pill button.
 */
@Composable
private fun InlineUndoConfirmationContent(
  snapshot: WidgetUndoSnapshot,
  tier: WidgetSizeTier,
  safeBoxDp: Dp,
  palette: WidgetResourcePalette,
  undoAction: Action,
) {
  val countNoun = AppFlavorConfig.formatDoseCount(snapshot.loggedCount)
  val subtitleText =
    if (snapshot.slotTimeLabel.isNotBlank()) {
      "${snapshot.slotTimeLabel} • $countNoun"
    } else {
      countNoun
    }
  val pillHeight = if (tier == WidgetSizeTier.COMPACT) 32.dp else 40.dp

  Column(
    modifier = GlanceModifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "✓ Logged!",
      style =
        TextStyle(
          fontSize =
            when (tier) {
              WidgetSizeTier.COMPACT -> 15.sp
              WidgetSizeTier.MEDIUM -> if (safeBoxDp < 108.dp) 18.sp else 20.sp
              WidgetSizeTier.EXPANDED -> 26.sp
            },
          fontWeight = FontWeight.Bold,
          color = palette.onContainerColorProvider,
          textAlign = TextAlign.Center,
        ),
      maxLines = 1,
    )

    if (tier != WidgetSizeTier.COMPACT) {
      Text(
        text = subtitleText,
        style =
          TextStyle(
            fontSize = if (tier == WidgetSizeTier.EXPANDED) 13.sp else 11.sp,
            fontWeight = FontWeight.Medium,
            color = palette.onContainerColorProvider,
            textAlign = TextAlign.Center,
          ),
        maxLines = 1,
      )
    }

    Spacer(modifier = GlanceModifier.height(if (tier == WidgetSizeTier.EXPANDED) 8.dp else 4.dp))

    Box(
      modifier =
        GlanceModifier
          .height(pillHeight)
          .cornerRadius(999.dp)
          .background(palette.chipBgColorProvider)
          .clickable(undoAction)
          .padding(horizontal = if (tier == WidgetSizeTier.COMPACT) 12.dp else 18.dp)
          .semantics {
            contentDescription = "Undo logging $subtitleText"
          },
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "Undo",
        style =
          TextStyle(
            fontSize = if (tier == WidgetSizeTier.COMPACT) 12.sp else 13.sp,
            fontWeight = FontWeight.Bold,
            color = palette.chipOnBgColorProvider,
            textAlign = TextAlign.Center,
          ),
        maxLines = 1,
      )
    }
  }
}

/**
 * Tier 1 — Micro (`safeBoxDp < 95.dp`, e.g., 1x1 or tight 2x1):
 * Top zone shows Hero Time; bottom pill logs directly when due today.
 */
@Composable
private fun MicroUpNextContent(
  state: UpNextWidgetState,
  palette: WidgetResourcePalette,
  quickLogAction: Action,
) {
  Column(
    modifier = GlanceModifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = state.timeText,
      style =
        TextStyle(
          fontSize = if (state.isDueToday) 16.sp else 18.sp,
          fontWeight = FontWeight.Bold,
          color = palette.onContainerColorProvider,
          textAlign = TextAlign.Center,
        ),
      maxLines = 1,
    )
    if (state.isDueToday) {
      Spacer(modifier = GlanceModifier.height(3.dp))
      Box(
        modifier =
          GlanceModifier
            .height(32.dp)
            .cornerRadius(999.dp)
            .background(palette.chipBgColorProvider)
            .clickable(quickLogAction)
            .padding(horizontal = 10.dp)
            .semantics {
              contentDescription =
                "${state.quickLogPillLabel}: ${state.timeText} ${AppFlavorConfig.itemPlural}"
            },
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = state.quickLogPillLabel,
          style =
            TextStyle(
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = palette.chipOnBgColorProvider,
              textAlign = TextAlign.Center,
            ),
          maxLines = 1,
        )
      }
    } else {
      Text(
        text = state.microSummaryText,
        style =
          TextStyle(
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color =
              if (state.isOverdue) {
                palette.accentColorProvider
              } else {
                palette.onContainerColorProvider
              },
            textAlign = TextAlign.Center,
          ),
        maxLines = 1,
      )
    }
  }
}

/**
 * Tier 2 — Standard 2x2 Split-Zone Tile (`95.dp <= safeBoxDp < 155.dp`):
 * - Top Zone: Medication glyph / OVERDUE label + Hero Due Time + 1-line med summary (opens MainActivity)
 * - Bottom Zone: High-contrast `40.dp` pill CTA (`✓ Take` / `✓ Take All`) running headless [WidgetQuickLogAction]
 */
@Composable
private fun StandardTileUpNextContent(
  state: UpNextWidgetState,
  palette: WidgetResourcePalette,
  safeBoxDp: Dp,
  quickLogAction: Action,
) {
  val isTightBox = safeBoxDp < 112.dp
  val showTopBadge = !state.isDueToday || !isTightBox
  val topIconSize = if (safeBoxDp < 122.dp) 16.dp else 18.dp
  val heroTimeSp =
    when {
      !state.isDueToday -> if (isTightBox) 26.sp else 28.sp
      isTightBox -> 21.sp
      safeBoxDp < 126.dp -> 23.sp
      else -> 25.sp
    }
  val subtitleSp = if (isTightBox) 11.sp else 12.sp

  Column(
    modifier = GlanceModifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (showTopBadge) {
      if (state.isOverdue) {
        Text(
          text = "OVERDUE",
          style =
            TextStyle(
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              color = palette.accentColorProvider,
              textAlign = TextAlign.Center,
            ),
          maxLines = 1,
        )
      } else {
        Image(
          provider = ImageProvider(state.leadIconRes),
          contentDescription = null,
          colorFilter = ColorFilter.tint(palette.accentColorProvider),
          modifier = GlanceModifier.size(topIconSize),
        )
      }
    }

    Text(
      text = state.timeText,
      style =
        TextStyle(
          fontSize = heroTimeSp,
          fontWeight = FontWeight.Bold,
          color = palette.onContainerColorProvider,
          textAlign = TextAlign.Center,
        ),
      maxLines = 1,
    )

    Text(
      text = state.standardTileSubtitle,
      style =
        TextStyle(
          fontSize = subtitleSp,
          fontWeight = FontWeight.Medium,
          color = palette.onContainerColorProvider,
          textAlign = TextAlign.Center,
        ),
      maxLines = 1,
    )

    if (state.isDueToday) {
      Spacer(modifier = GlanceModifier.height(if (isTightBox) 3.dp else 4.dp))
      Box(
        modifier =
          GlanceModifier
            .fillMaxWidth()
            .height(40.dp)
            .cornerRadius(999.dp)
            .background(palette.chipBgColorProvider)
            .clickable(quickLogAction)
            .padding(horizontal = 10.dp)
            .semantics {
              contentDescription =
                "${state.quickLogPillLabel}: ${state.timeText} ${AppFlavorConfig.itemPlural}"
            },
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = state.quickLogPillLabel,
          style =
            TextStyle(
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = palette.chipOnBgColorProvider,
              textAlign = TextAlign.Center,
            ),
          maxLines = 1,
        )
      }
    }
  }
}

/**
 * Tier 3 — Large Expanded Split-Zone Widget (`safeBoxDp >= 155.dp`, e.g., 3x3 or 4x3):
 * Top 18.dp icon + "UP NEXT" / "OVERDUE" (11.sp Bold) -> 32.sp Hero Time -> 1-line subtitle ->
 * Spacer(8.dp) + high-contrast 42.dp "✓ Take" / "✓ Take All" pill button.
 */
@Composable
private fun ExpandedUpNextContent(
  state: UpNextWidgetState,
  palette: WidgetResourcePalette,
  quickLogAction: Action,
) {
  Column(
    modifier = GlanceModifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Image(
        provider = ImageProvider(state.leadIconRes),
        contentDescription = null,
        colorFilter = ColorFilter.tint(palette.accentColorProvider),
        modifier = GlanceModifier.size(18.dp),
      )
      Spacer(modifier = GlanceModifier.width(5.dp))
      Text(
        text = state.headerLabel,
        style =
          TextStyle(
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = palette.accentColorProvider,
            textAlign = TextAlign.Center,
          ),
        maxLines = 1,
      )
    }

    Text(
      text = state.timeText,
      style =
        TextStyle(
          fontSize = 32.sp,
          fontWeight = FontWeight.Bold,
          color = palette.onContainerColorProvider,
          textAlign = TextAlign.Center,
        ),
      maxLines = 1,
    )

    Text(
      text = state.expandedSummaryText,
      style =
        TextStyle(
          fontSize = 14.sp,
          fontWeight = FontWeight.Medium,
          color = palette.onContainerColorProvider,
          textAlign = TextAlign.Center,
        ),
      maxLines = 1,
    )

    if (state.isDueToday) {
      Spacer(modifier = GlanceModifier.height(8.dp))
      Box(
        modifier =
          GlanceModifier
            .height(42.dp)
            .cornerRadius(999.dp)
            .background(palette.chipBgColorProvider)
            .clickable(quickLogAction)
            .padding(horizontal = 20.dp)
            .semantics {
              contentDescription =
                "${state.quickLogPillLabel}: ${state.timeText} ${AppFlavorConfig.itemPlural}"
            },
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = state.quickLogPillLabel,
          style =
            TextStyle(
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              color = palette.chipOnBgColorProvider,
              textAlign = TextAlign.Center,
            ),
          maxLines = 1,
        )
      }
    }
  }
}

class MarkSingleTakenAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    val medId = parameters[MedIdKey]?.takeIf { it > 0L } ?: return
    val app = context.applicationContext as? MedTrackerApplication
    if (app != null) {
      val today = LocalDate.now().toString()
      val scheduledDate = parameters[ScheduledDateKey] ?: today
      val scheduledTime =
        parameters[ScheduledTimeKey]
          ?: app.container.repository.getNextDueDose()
            ?.takeIf { it.medication.id == medId }
            ?.scheduledTime
          ?: "08:00"

      LiveDoseNotificationManager.dismissLiveDose(context)
      app.container.repository.markDoseTaken(
        medicationId = medId,
        scheduledDate = scheduledDate,
        scheduledTime = scheduledTime,
      )
      app.container.notificationHelper.cancelDoseNotification(
        medicationId = medId,
        scheduledDate = scheduledDate,
        scheduledTime = scheduledTime,
      )
      if (
        app.container.repository
          .getPendingMedicationsForTimeSlot(scheduledDate, scheduledTime)
          .isEmpty()
      ) {
        app.container.notificationHelper.cancelSlotNotification(scheduledDate, scheduledTime)
      }
    } else {
      updatePlacedMedTrackerWidgetsIfAny(context)
    }
  }
}

class MarkTimeSlotTakenAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    val scheduledTime = parameters[ScheduledTimeKey] ?: return
    val scheduledDate = parameters[ScheduledDateKey] ?: LocalDate.now().toString()
    val app = context.applicationContext as? MedTrackerApplication
    if (app != null) {
      LiveDoseNotificationManager.dismissLiveDose(context)
      val loggedItems =
        app.container.repository.markTimeSlotTakenByDateAndTime(
          scheduledDate = scheduledDate,
          scheduledTime = scheduledTime,
        )
      app.container.notificationHelper.cancelSlotNotification(scheduledDate, scheduledTime)
      loggedItems.forEach { item ->
        app.container.notificationHelper.cancelDoseNotification(
          medicationId = item.medication.id,
          scheduledDate = item.scheduledDate,
          scheduledTime = item.scheduledTime,
        )
      }
    } else {
      updatePlacedMedTrackerWidgetsIfAny(context)
    }
  }
}

typealias MarkTakenAction = MarkSingleTakenAction
