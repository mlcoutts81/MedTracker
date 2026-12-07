package com.coutts.medtracker.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.util.LruCache
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Renders normalized [RoundedPolygon] instances into pure `#FFFFFFFF` white alpha-mask [Bitmap]s
 * on a [Color.TRANSPARENT] `ARGB_8888` canvas so Jetpack Glance can tint the mask natively via
 * `ColorFilter.tint(ColorProvider(R.color.widget_*))` at Launcher render time without baking
 * theme colours into bitmap pixels.
 *
 * Uses an in-memory [LruCache] capped at [MAX_CACHE_ENTRIES] (`4` entries) keyed by
 * `"${preset.name}_${squareSidePx}"` with a maximum side of [MAX_SQUARE_WIDGET_PX] (`512px`),
 * cutting pixel fill & Binder IPC payload by ~60% while reusing cached masks on routine updates.
 */
object PolygonBitmapRenderer {

  const val MAX_BITMAP_EDGE_PX = 1024
  const val MIN_SQUARE_WIDGET_PX = 128
  const val MAX_SQUARE_WIDGET_PX = 512
  const val MAX_CACHE_ENTRIES = 4
  private const val OUTER_SAFETY_MARGIN_DP = 2f

  private val maskBitmapCache =
    object : LruCache<String, Bitmap>(MAX_CACHE_ENTRIES) {}

  fun clearCache() {
    synchronized(maskBitmapCache) {
      maskBitmapCache.evictAll()
    }
  }

  fun cacheSize(): Int =
    synchronized(maskBitmapCache) {
      maskBitmapCache.size()
    }

  /**
   * Strictly clamps any requested pixel edge into `[MIN_SQUARE_WIDGET_PX, MAX_SQUARE_WIDGET_PX]`
   * (`128..512`) so `Bitmap.createBitmap` never receives `<= 0` or exceeds RemoteViews Binder limits.
   */
  fun clampSquareSidePx(sidePx: Int): Int =
    sidePx.coerceIn(MIN_SQUARE_WIDGET_PX, MAX_SQUARE_WIDGET_PX)

  /**
   * Computes exact normalized `[left, top, right, bottom]` cubic bounds using `graphics-shapes`.
   */
  fun computeNormalizedBounds(polygon: RoundedPolygon): FloatArray {
    return polygon.calculateBounds(FloatArray(4), approximate = false)
  }

  /**
   * Crash-proof wrapper around [renderSquareShapeMask] returning `null` if bitmap allocation or
   * path transformation ever fails on an OEM or beta build, allowing Glance to fall back to a
   * native rounded `Box(GlanceModifier.cornerRadius(28.dp).background(ColorProvider(R.color.widget_bg_surface)))`.
   */
  fun renderSquareShapeMaskOrNull(
    preset: WidgetShapePreset,
    squareSidePx: Int,
    density: Float = 1f,
  ): Bitmap? =
    runCatching {
      renderSquareShapeMask(
        preset = preset,
        squareSidePx = squareSidePx,
        density = density,
      )
    }.getOrNull()

  /**
   * Preset-keyed overload caching alpha-mask bitmaps strictly under `"${preset.name}_${targetSidePx}"`.
   */
  fun renderSquareShapeMask(
    preset: WidgetShapePreset,
    squareSidePx: Int,
    density: Float = 1f,
  ): Bitmap {
    return renderSquareShapeMask(
      polygon = preset.polygon,
      squareSidePx = squareSidePx,
      density = density,
      cacheKeyPrefix = preset.name,
    )
  }

  /**
   * Draws [polygon] as an anti-aliased solid pure white (`#FFFFFFFF`) silhouette on a
   * [Color.TRANSPARENT] (`PorterDuff.Mode.CLEAR`) `ARGB_8888` `1:1` square [Bitmap]
   * (`targetSidePx x targetSidePx`, strictly clamped to `128..512px`).
   */
  fun renderSquareShapeMask(
    polygon: RoundedPolygon,
    squareSidePx: Int,
    density: Float = 1f,
    cacheKeyPrefix: String? = null,
  ): Bitmap {
    val rawSide = squareSidePx.coerceAtLeast(MIN_SQUARE_WIDGET_PX)
    val downscale =
      if (rawSide > MAX_SQUARE_WIDGET_PX) {
        MAX_SQUARE_WIDGET_PX.toFloat() / rawSide.toFloat()
      } else {
        1f
      }
    val targetSidePx =
      clampSquareSidePx((rawSide * downscale).roundToInt())
    val safeDensity = if (density.isFinite() && density >= 1f) density else 1f
    val effectiveDensity = safeDensity * downscale
    val outerMarginPx = OUTER_SAFETY_MARGIN_DP * effectiveDensity

    val cacheKey = cacheKeyPrefix?.let { "${it}_$targetSidePx" }
    if (cacheKey != null) {
      synchronized(maskBitmapCache) {
        maskBitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }
      }
    }

    val bounds = computeNormalizedBounds(polygon)
    val polyWidth = (bounds[2] - bounds[0]).takeIf { it > 0.0001f } ?: 2f
    val polyHeight = (bounds[3] - bounds[1]).takeIf { it > 0.0001f } ?: 2f
    val boundsCenterX = (bounds[0] + bounds[2]) * 0.5f
    val boundsCenterY = (bounds[1] + bounds[3]) * 0.5f

    val availSide = (targetSidePx - outerMarginPx * 2f).coerceAtLeast(8f)
    val uniformScale = min(availSide / polyWidth, availSide / polyHeight)
    val canvasCenter = targetSidePx * 0.5f

    val androidPath = polygon.toPath()
    val matrix =
      Matrix().apply {
        postTranslate(-boundsCenterX, -boundsCenterY)
        postScale(uniformScale, uniformScale)
        postTranslate(canvasCenter, canvasCenter)
      }
    androidPath.transform(matrix)

    val bitmap = Bitmap.createBitmap(targetSidePx, targetSidePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

    val whiteMaskPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
        isDither = false
      }
    canvas.drawPath(androidPath, whiteMaskPaint)

    if (cacheKey != null) {
      synchronized(maskBitmapCache) {
        maskBitmapCache.put(cacheKey, bitmap)
      }
    }

    return bitmap
  }

  /**
   * Compatibility overload delegating to [renderSquareShapeMask] for pure `#FFFFFFFF` 1:1 masks.
   */
  fun renderSquareShapeBitmap(
    polygon: RoundedPolygon,
    squareSidePx: Int,
    @Suppress("UNUSED_PARAMETER") fillColorArgb: Int = Color.WHITE,
    @Suppress("UNUSED_PARAMETER") strokeColorArgb: Int? = null,
    @Suppress("UNUSED_PARAMETER") strokeWidthPx: Float = 0f,
    density: Float = 1f,
    cacheKeyPrefix: String? = null,
  ): Bitmap =
    renderSquareShapeMask(
      polygon = polygon,
      squareSidePx = squareSidePx,
      density = density,
      cacheKeyPrefix = cacheKeyPrefix,
    )
}
