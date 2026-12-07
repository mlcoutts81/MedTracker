package com.coutts.medtracker.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.ui.settings.AppThemeMode
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter
import com.coutts.medtracker.ui.util.rememberSystemDateTimeFormatter

internal val MedTrackerLightColors =
  lightColorScheme(
    primary = ClinicalBluePrimaryLight,
    onPrimary = OnClinicalBluePrimaryLight,
    primaryContainer = ClinicalBluePrimaryContainerLight,
    onPrimaryContainer = OnClinicalBluePrimaryContainerLight,
    secondary = ClinicalSlateSecondaryLight,
    onSecondary = OnClinicalSlateSecondaryLight,
    secondaryContainer = ClinicalSlateSecondaryContainerLight,
    onSecondaryContainer = OnClinicalSlateSecondaryContainerLight,
    tertiary = ClinicalVioletTertiaryLight,
    onTertiary = OnClinicalVioletTertiaryLight,
    tertiaryContainer = ClinicalVioletTertiaryContainerLight,
    onTertiaryContainer = OnClinicalVioletTertiaryContainerLight,
    background = ClinicalBackgroundLight,
    onBackground = OnClinicalBackgroundLight,
    surface = ClinicalSurfaceLight,
    onSurface = OnClinicalSurfaceLight,
    surfaceVariant = ClinicalSurfaceVariantLight,
    onSurfaceVariant = OnClinicalSurfaceVariantLight,
  )

internal val MedTrackerDarkColors =
  darkColorScheme(
    primary = ClinicalBluePrimaryDark,
    onPrimary = OnClinicalBluePrimaryDark,
    primaryContainer = ClinicalBluePrimaryContainerDark,
    onPrimaryContainer = OnClinicalBluePrimaryContainerDark,
    secondary = ClinicalSlateSecondaryDark,
    onSecondary = OnClinicalSlateSecondaryDark,
    secondaryContainer = ClinicalSlateSecondaryContainerDark,
    onSecondaryContainer = OnClinicalSlateSecondaryContainerDark,
    tertiary = ClinicalVioletTertiaryDark,
    onTertiary = OnClinicalVioletTertiaryDark,
    tertiaryContainer = ClinicalVioletTertiaryContainerDark,
    onTertiaryContainer = OnClinicalVioletTertiaryContainerDark,
    background = ClinicalBackgroundDark,
    onBackground = OnClinicalBackgroundDark,
    surface = ClinicalSurfaceDark,
    onSurface = OnClinicalSurfaceDark,
    surfaceVariant = ClinicalSurfaceVariantDark,
    onSurfaceVariant = OnClinicalSurfaceVariantDark,
  )

internal val SuppleTrackLightColors =
  lightColorScheme(
    primary = WellnessEmeraldPrimaryLight,
    onPrimary = OnWellnessEmeraldPrimaryLight,
    primaryContainer = WellnessEmeraldPrimaryContainerLight,
    onPrimaryContainer = OnWellnessEmeraldPrimaryContainerLight,
    secondary = WellnessCitrusSecondaryLight,
    onSecondary = OnWellnessCitrusSecondaryLight,
    secondaryContainer = WellnessCitrusSecondaryContainerLight,
    onSecondaryContainer = OnWellnessCitrusSecondaryContainerLight,
    tertiary = WellnessTealTertiaryLight,
    onTertiary = OnWellnessTealTertiaryLight,
    tertiaryContainer = WellnessTealTertiaryContainerLight,
    onTertiaryContainer = OnWellnessTealTertiaryContainerLight,
    background = WellnessBackgroundLight,
    onBackground = OnWellnessBackgroundLight,
    surface = WellnessSurfaceLight,
    onSurface = OnWellnessSurfaceLight,
    surfaceVariant = WellnessSurfaceVariantLight,
    onSurfaceVariant = OnWellnessSurfaceVariantLight,
  )

internal val SuppleTrackDarkColors =
  darkColorScheme(
    primary = WellnessEmeraldPrimaryDark,
    onPrimary = OnWellnessEmeraldPrimaryDark,
    primaryContainer = WellnessEmeraldPrimaryContainerDark,
    onPrimaryContainer = OnWellnessEmeraldPrimaryContainerDark,
    secondary = WellnessCitrusSecondaryDark,
    onSecondary = OnWellnessCitrusSecondaryDark,
    secondaryContainer = WellnessCitrusSecondaryContainerDark,
    onSecondaryContainer = OnWellnessCitrusSecondaryContainerDark,
    tertiary = WellnessTealTertiaryDark,
    onTertiary = OnWellnessTealTertiaryDark,
    tertiaryContainer = WellnessTealTertiaryContainerDark,
    onTertiaryContainer = OnWellnessTealTertiaryContainerDark,
    background = WellnessBackgroundDark,
    onBackground = OnWellnessBackgroundDark,
    surface = WellnessSurfaceDark,
    onSurface = OnWellnessSurfaceDark,
    surfaceVariant = WellnessSurfaceVariantDark,
    onSurfaceVariant = OnWellnessSurfaceVariantDark,
  )

internal fun defaultFlavorColorScheme(
  darkTheme: Boolean,
  isSupplementFlavor: Boolean = BuildConfig.IS_SUPPLEMENT_FLAVOR,
): ColorScheme =
  when {
    isSupplementFlavor && darkTheme -> SuppleTrackDarkColors
    isSupplementFlavor && !darkTheme -> SuppleTrackLightColors
    darkTheme -> MedTrackerDarkColors
    else -> MedTrackerLightColors
  }

internal fun ColorScheme.withPureOledBlack(): ColorScheme =
  copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF10151A),
    surfaceContainer = Color(0xFF181F26),
    surfaceContainerHigh = Color(0xFF222B34),
    surfaceContainerHighest = Color(0xFF2D3843),
    outlineVariant = Color(0xFF3E4A56),
  )

@Composable
fun MedTrackerTheme(
  themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  pureBlackOled: Boolean = true,
  dynamicColor: Boolean = true,
  useDyslexicFont: Boolean = false,
  content: @Composable () -> Unit,
) {
  val context = LocalContext.current
  val systemDark = isSystemInDarkTheme()
  val useDarkTheme =
    when (themeMode) {
      AppThemeMode.SYSTEM -> systemDark
      AppThemeMode.LIGHT -> false
      AppThemeMode.DARK -> true
    }

  val baseColorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      else -> defaultFlavorColorScheme(darkTheme = useDarkTheme)
    }

  val colorScheme =
    if (useDarkTheme && pureBlackOled) {
      baseColorScheme.withPureOledBlack()
    } else {
      baseColorScheme
    }

  val activeTypography =
    remember(useDyslexicFont) {
      if (useDyslexicFont) {
        buildMedTrackerTypography(
          fontFamily = OpenDyslexicFontFamily,
          dyslexiaFriendlyMetrics = true,
        )
      } else {
        Typography
      }
    }

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      WindowCompat.getInsetsController(window, view).apply {
        isAppearanceLightStatusBars = !useDarkTheme
        isAppearanceLightNavigationBars = !useDarkTheme
      }
    }
  }

  val systemDateTimeFormatter = rememberSystemDateTimeFormatter()

  CompositionLocalProvider(LocalSystemDateTimeFormatter provides systemDateTimeFormatter) {
    MaterialExpressiveTheme(
      colorScheme = colorScheme,
      motionScheme = MotionScheme.expressive(),
      shapes = MedTrackerShapes,
      typography = activeTypography,
      content = content,
    )
  }
}
