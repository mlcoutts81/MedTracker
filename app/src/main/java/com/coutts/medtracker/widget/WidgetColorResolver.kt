package com.coutts.medtracker.widget

import androidx.annotation.ColorRes
import androidx.glance.unit.ColorProvider
import com.coutts.medtracker.R
import com.coutts.medtracker.ui.settings.AppThemeMode

/**
 * Resource-backed `@ColorRes` widget palette tokens mapped directly to Android's
 * `@android:color/system_*` tonal palettes in `res/values/colors_widget.xml` and
 * `res/values-night/colors_widget.xml`.
 *
 * Passing [ColorProvider] (`@ColorRes`) to Jetpack Glance lets Pixel Launcher resolve live
 * wallpaper Material You colours and Light/Dark switches natively at render time without baking
 * ARGB values into [PolygonBitmapRenderer] bitmaps.
 */
data class WidgetResourcePalette(
  @param:ColorRes val containerRes: Int,
  @param:ColorRes val onContainerRes: Int,
  @param:ColorRes val accentRes: Int,
  @param:ColorRes val chipBgRes: Int,
  @param:ColorRes val chipOnBgRes: Int,
) {
  val containerColorProvider: ColorProvider
    get() = ColorProvider(containerRes)

  val onContainerColorProvider: ColorProvider
    get() = ColorProvider(onContainerRes)

  val accentColorProvider: ColorProvider
    get() = ColorProvider(accentRes)

  val chipBgColorProvider: ColorProvider
    get() = ColorProvider(chipBgRes)

  val chipOnBgColorProvider: ColorProvider
    get() = ColorProvider(chipOnBgRes)
}

object WidgetColorResolver {

  fun resolveResourcePalette(
    appThemeMode: AppThemeMode,
    bgStyle: WidgetBackgroundStyle,
    isOverdue: Boolean,
  ): WidgetResourcePalette {
    if (isOverdue) {
      return when (appThemeMode) {
        AppThemeMode.SYSTEM ->
          WidgetResourcePalette(
            containerRes = R.color.widget_bg_overdue,
            onContainerRes = R.color.widget_on_overdue,
            accentRes = R.color.widget_on_overdue,
            chipBgRes = R.color.widget_chip_overdue_bg,
            chipOnBgRes = R.color.widget_chip_overdue_on_bg,
          )
        AppThemeMode.LIGHT ->
          WidgetResourcePalette(
            containerRes = R.color.widget_bg_overdue_light,
            onContainerRes = R.color.widget_on_overdue_light,
            accentRes = R.color.widget_on_overdue_light,
            chipBgRes = R.color.widget_chip_overdue_bg_light,
            chipOnBgRes = R.color.widget_chip_overdue_on_bg_light,
          )
        AppThemeMode.DARK ->
          WidgetResourcePalette(
            containerRes = R.color.widget_bg_overdue_dark,
            onContainerRes = R.color.widget_on_overdue_dark,
            accentRes = R.color.widget_on_overdue_dark,
            chipBgRes = R.color.widget_chip_overdue_bg_dark,
            chipOnBgRes = R.color.widget_chip_overdue_on_bg_dark,
          )
      }
    }

    return when (bgStyle) {
      WidgetBackgroundStyle.DYNAMIC_SURFACE ->
        when (appThemeMode) {
          AppThemeMode.SYSTEM ->
            WidgetResourcePalette(
              containerRes = R.color.widget_bg_dynamic_surface,
              onContainerRes = R.color.widget_on_dynamic_surface,
              accentRes = R.color.widget_accent_dynamic_surface,
              chipBgRes = R.color.widget_chip_bg,
              chipOnBgRes = R.color.widget_chip_on_bg,
            )
          AppThemeMode.LIGHT ->
            WidgetResourcePalette(
              containerRes = R.color.widget_bg_dynamic_light,
              onContainerRes = R.color.widget_on_dynamic_light,
              accentRes = R.color.widget_accent_dynamic_light,
              chipBgRes = R.color.widget_chip_bg_light,
              chipOnBgRes = R.color.widget_chip_on_bg_light,
            )
          AppThemeMode.DARK ->
            WidgetResourcePalette(
              containerRes = R.color.widget_bg_dynamic_dark,
              onContainerRes = R.color.widget_on_dynamic_dark,
              accentRes = R.color.widget_accent_dynamic_dark,
              chipBgRes = R.color.widget_chip_bg_dark,
              chipOnBgRes = R.color.widget_chip_on_bg_dark,
            )
        }

      WidgetBackgroundStyle.TINTED_PRIMARY ->
        when (appThemeMode) {
          AppThemeMode.SYSTEM ->
            WidgetResourcePalette(
              containerRes = R.color.widget_bg_tinted_primary,
              onContainerRes = R.color.widget_on_tinted_primary,
              accentRes = R.color.widget_accent_tinted_primary,
              chipBgRes = R.color.widget_chip_bg,
              chipOnBgRes = R.color.widget_chip_on_bg,
            )
          AppThemeMode.LIGHT ->
            WidgetResourcePalette(
              containerRes = R.color.widget_bg_tinted_light,
              onContainerRes = R.color.widget_on_tinted_light,
              accentRes = R.color.widget_accent_tinted_light,
              chipBgRes = R.color.widget_chip_bg_light,
              chipOnBgRes = R.color.widget_chip_on_bg_light,
            )
          AppThemeMode.DARK ->
            WidgetResourcePalette(
              containerRes = R.color.widget_bg_tinted_dark,
              onContainerRes = R.color.widget_on_tinted_dark,
              accentRes = R.color.widget_accent_tinted_dark,
              chipBgRes = R.color.widget_chip_bg_dark,
              chipOnBgRes = R.color.widget_chip_on_bg_dark,
            )
        }

      WidgetBackgroundStyle.PURE_BLACK_OLED ->
        when (appThemeMode) {
          AppThemeMode.SYSTEM ->
            WidgetResourcePalette(
              containerRes = R.color.widget_bg_oled,
              onContainerRes = R.color.widget_on_oled,
              accentRes = R.color.widget_accent_oled,
              chipBgRes = R.color.widget_chip_bg_dark,
              chipOnBgRes = R.color.widget_chip_on_bg_dark,
            )
          AppThemeMode.LIGHT ->
            WidgetResourcePalette(
              containerRes = R.color.widget_bg_oled,
              onContainerRes = R.color.widget_on_oled_light,
              accentRes = R.color.widget_on_oled_light,
              chipBgRes = R.color.widget_chip_bg_dark,
              chipOnBgRes = R.color.widget_chip_on_bg_dark,
            )
          AppThemeMode.DARK ->
            WidgetResourcePalette(
              containerRes = R.color.widget_bg_oled,
              onContainerRes = R.color.widget_on_oled_dark,
              accentRes = R.color.widget_on_oled_dark,
              chipBgRes = R.color.widget_chip_bg_dark,
              chipOnBgRes = R.color.widget_chip_on_bg_dark,
            )
        }
    }
  }
}
