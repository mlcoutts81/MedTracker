package com.coutts.medtracker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val GoogleSansFlexDeviceName = DeviceFontFamilyName("google-sans-flex")
private val GoogleSansFallbackDeviceName = DeviceFontFamilyName("google-sans")

private val OpenDyslexicPrimaryDeviceName = DeviceFontFamilyName("opendyslexic")
private val OpenDyslexicHyphenatedDeviceName = DeviceFontFamilyName("open-dyslexic")
private val AccessibleReadableFallbackName = DeviceFontFamilyName("sans-serif")

val GoogleSansFlexFamily: FontFamily =
  FontFamily(
    Font(familyName = GoogleSansFlexDeviceName, weight = FontWeight.Normal),
    Font(familyName = GoogleSansFlexDeviceName, weight = FontWeight.Medium),
    Font(familyName = GoogleSansFlexDeviceName, weight = FontWeight.SemiBold),
    Font(familyName = GoogleSansFlexDeviceName, weight = FontWeight.Bold),
    Font(familyName = GoogleSansFlexDeviceName, weight = FontWeight.ExtraBold),
    Font(familyName = GoogleSansFallbackDeviceName, weight = FontWeight.Normal),
    Font(familyName = GoogleSansFallbackDeviceName, weight = FontWeight.Medium),
    Font(familyName = GoogleSansFallbackDeviceName, weight = FontWeight.SemiBold),
    Font(familyName = GoogleSansFallbackDeviceName, weight = FontWeight.Bold),
    Font(familyName = GoogleSansFallbackDeviceName, weight = FontWeight.ExtraBold),
  )

/**
 * 100% offline OpenDyslexic & high-legibility accessibility font family.
 * Resolves system/OEM `opendyslexic` typeface when present and pairs with expanded
 * letter tracking and line-height breathing room via [buildMedTrackerTypography].
 */
val OpenDyslexicFontFamily: FontFamily =
  FontFamily(
    Font(familyName = OpenDyslexicPrimaryDeviceName, weight = FontWeight.Normal),
    Font(familyName = OpenDyslexicPrimaryDeviceName, weight = FontWeight.Medium),
    Font(familyName = OpenDyslexicPrimaryDeviceName, weight = FontWeight.SemiBold),
    Font(familyName = OpenDyslexicPrimaryDeviceName, weight = FontWeight.Bold),
    Font(familyName = OpenDyslexicPrimaryDeviceName, weight = FontWeight.ExtraBold),
    Font(familyName = OpenDyslexicHyphenatedDeviceName, weight = FontWeight.Normal),
    Font(familyName = OpenDyslexicHyphenatedDeviceName, weight = FontWeight.Medium),
    Font(familyName = OpenDyslexicHyphenatedDeviceName, weight = FontWeight.SemiBold),
    Font(familyName = OpenDyslexicHyphenatedDeviceName, weight = FontWeight.Bold),
    Font(familyName = OpenDyslexicHyphenatedDeviceName, weight = FontWeight.ExtraBold),
    Font(familyName = AccessibleReadableFallbackName, weight = FontWeight.Normal),
    Font(familyName = AccessibleReadableFallbackName, weight = FontWeight.Medium),
    Font(familyName = AccessibleReadableFallbackName, weight = FontWeight.SemiBold),
    Font(familyName = AccessibleReadableFallbackName, weight = FontWeight.Bold),
    Font(familyName = AccessibleReadableFallbackName, weight = FontWeight.ExtraBold),
  )

/**
 * Constructs the whole-scale Material 3 1.5.0 [Typography] (all 15 baseline tokens +
 * all 15 expressive `*Emphasized` tokens) from a single active [fontFamily] parameter.
 */
fun buildMedTrackerTypography(
  fontFamily: FontFamily = GoogleSansFlexFamily,
  dyslexiaFriendlyMetrics: Boolean = fontFamily == OpenDyslexicFontFamily,
): Typography {
  val trackingBoost = if (dyslexiaFriendlyMetrics) 0.55f else 0f
  val lineHeightBoost = if (dyslexiaFriendlyMetrics) 3f else 0f

  return Typography(
    fontFamily = fontFamily,
    displayLarge =
      TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 57.sp,
        lineHeight = (64f + lineHeightBoost).sp,
        letterSpacing = (-0.25f + trackingBoost).sp,
      ),
    displayMedium =
      TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 45.sp,
        lineHeight = (52f + lineHeightBoost).sp,
        letterSpacing = (0f + trackingBoost).sp,
      ),
    displaySmall =
      TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = (44f + lineHeightBoost).sp,
        letterSpacing = (0f + trackingBoost).sp,
      ),
    headlineLarge =
      TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = (40f + lineHeightBoost).sp,
        letterSpacing = (0f + trackingBoost).sp,
      ),
    headlineMedium =
      TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = (36f + lineHeightBoost).sp,
        letterSpacing = (0f + trackingBoost).sp,
      ),
    headlineSmall =
      TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = (32f + lineHeightBoost).sp,
        letterSpacing = (0f + trackingBoost).sp,
      ),
    titleLarge =
      TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = (28f + lineHeightBoost).sp,
        letterSpacing = (0f + trackingBoost).sp,
      ),
    titleMedium =
      TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = (24f + lineHeightBoost).sp,
        letterSpacing = (0.15f + trackingBoost).sp,
      ),
    titleSmall =
      TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = (20f + lineHeightBoost).sp,
        letterSpacing = (0.1f + trackingBoost).sp,
      ),
    bodyLarge =
      TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = (24f + lineHeightBoost).sp,
        letterSpacing = (0.25f + trackingBoost).sp,
      ),
    bodyMedium =
      TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = (20f + lineHeightBoost).sp,
        letterSpacing = (0.2f + trackingBoost).sp,
      ),
    bodySmall =
      TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = (16f + lineHeightBoost).sp,
        letterSpacing = (0.3f + trackingBoost).sp,
      ),
    labelLarge =
      TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = (20f + lineHeightBoost).sp,
        letterSpacing = (0.1f + trackingBoost).sp,
      ),
    labelMedium =
      TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = (16f + lineHeightBoost).sp,
        letterSpacing = (0.4f + trackingBoost).sp,
      ),
    labelSmall =
      TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = (16f + lineHeightBoost).sp,
        letterSpacing = (0.4f + trackingBoost).sp,
      ),
    displayLargeEmphasized =
      TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 57.sp,
        lineHeight = (64f + lineHeightBoost).sp,
        letterSpacing = (-0.25f + trackingBoost).sp,
      ),
    displayMediumEmphasized =
      TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 45.sp,
        lineHeight = (52f + lineHeightBoost).sp,
        letterSpacing = (0f + trackingBoost).sp,
      ),
    displaySmallEmphasized =
      TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = (44f + lineHeightBoost).sp,
        letterSpacing = (0f + trackingBoost).sp,
      ),
    headlineLargeEmphasized =
      TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp,
        lineHeight = (40f + lineHeightBoost).sp,
        letterSpacing = (-0.15f + trackingBoost).sp,
      ),
    headlineMediumEmphasized =
      TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 29.sp,
        lineHeight = (36f + lineHeightBoost).sp,
        letterSpacing = (-0.15f + trackingBoost).sp,
      ),
    headlineSmallEmphasized =
      TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = (32f + lineHeightBoost).sp,
        letterSpacing = (0f + trackingBoost).sp,
      ),
    titleLargeEmphasized =
      TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = (28f + lineHeightBoost).sp,
        letterSpacing = (0f + trackingBoost).sp,
      ),
    titleMediumEmphasized =
      TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = (24f + lineHeightBoost).sp,
        letterSpacing = (0.1f + trackingBoost).sp,
      ),
    titleSmallEmphasized =
      TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = (20f + lineHeightBoost).sp,
        letterSpacing = (0.1f + trackingBoost).sp,
      ),
    bodyLargeEmphasized =
      TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = (24f + lineHeightBoost).sp,
        letterSpacing = (0.25f + trackingBoost).sp,
      ),
    bodyMediumEmphasized =
      TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = (20f + lineHeightBoost).sp,
        letterSpacing = (0.2f + trackingBoost).sp,
      ),
    bodySmallEmphasized =
      TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = (16f + lineHeightBoost).sp,
        letterSpacing = (0.3f + trackingBoost).sp,
      ),
    labelLargeEmphasized =
      TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = (20f + lineHeightBoost).sp,
        letterSpacing = (0.1f + trackingBoost).sp,
      ),
    labelMediumEmphasized =
      TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = (16f + lineHeightBoost).sp,
        letterSpacing = (0.4f + trackingBoost).sp,
      ),
    labelSmallEmphasized =
      TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = (16f + lineHeightBoost).sp,
        letterSpacing = (0.4f + trackingBoost).sp,
      ),
  )
}

val Typography: Typography = buildMedTrackerTypography(GoogleSansFlexFamily)
