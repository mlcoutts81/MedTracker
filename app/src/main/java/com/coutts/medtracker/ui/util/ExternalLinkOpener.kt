package com.coutts.medtracker.ui.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.coutts.medtracker.AppConstants
import java.net.URI
import java.time.Clock
import java.time.Year
import java.util.Locale

/**
 * Strictly permission-free external browser launcher, URL normalizer, and dynamic attribution helper.
 * Delegates URL opening to the user's installed browser via [Intent.ACTION_VIEW] with zero
 * network permissions (`android.permission.INTERNET` remains omitted).
 */
object ExternalLinkOpener {
  const val BUY_ME_A_COFFEE_URL: String = "https://buymeacoffee.com/mlcoutts81"
  val PRIVACY_POLICY_URL: String
    get() = AppConstants.PRIVACY_POLICY_URL
  const val CREATOR_HANDLE: String = "@bionicmutant81"

  fun currentCalendarYear(clock: Clock = Clock.systemDefaultZone()): Int = Year.now(clock).value

  fun formatCreatorCreditFooter(year: Int = currentCalendarYear()): String =
    "Created by $CREATOR_HANDLE • © $year"

  /**
   * Normalizes user-entered repeat prescription URLs safely:
   * - Blank strings stay `""`.
   * - Domains entered without `http://` or `https://` automatically receive `https://`.
   */
  fun normalizeRepeatPrescriptionUrl(rawInput: String): String {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return ""
    val lower = trimmed.lowercase(Locale.ROOT)
    return when {
      lower.startsWith("https://") -> "https://" + trimmed.substring("https://".length)
      lower.startsWith("http://") -> "http://" + trimmed.substring("http://".length)
      else -> "https://$trimmed"
    }
  }

  fun isValidWebUrl(rawOrNormalizedUrl: String): Boolean {
    val normalized = normalizeRepeatPrescriptionUrl(rawOrNormalizedUrl)
    if (normalized.isEmpty() || normalized.any { it.isWhitespace() }) return false
    return runCatching {
      val parsed = URI(normalized)
      val scheme = parsed.scheme?.lowercase(Locale.ROOT)
      val host = parsed.host
      (scheme == "https" || scheme == "http") &&
        !host.isNullOrBlank() &&
        host.contains('.')
    }.getOrDefault(false)
  }

  fun extractDisplayHost(rawOrNormalizedUrl: String): String {
    val normalized = normalizeRepeatPrescriptionUrl(rawOrNormalizedUrl)
    if (normalized.isEmpty()) return ""
    return runCatching {
      val parsed = URI(normalized)
      parsed.host?.removePrefix("www.") ?: normalized
    }.getOrDefault(normalized)
  }

  fun openRepeatPrescriptionWebsite(
    context: Context,
    rawOrNormalizedUrl: String,
    haptics: PixelHaptics? = null,
  ) {
    haptics?.contextClick()
    val normalized = normalizeRepeatPrescriptionUrl(rawOrNormalizedUrl)
    if (!isValidWebUrl(normalized)) {
      Toast.makeText(
        context,
        "Invalid prescription website link. Please check Settings.",
        Toast.LENGTH_SHORT,
      ).show()
      return
    }
    val viewIntent =
      Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    runCatching {
      context.startActivity(viewIntent)
    }.onFailure {
      val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
      clipboard?.setPrimaryClip(ClipData.newPlainText("Repeat Prescription Website", normalized))
      Toast.makeText(
        context,
        "No browser found — copied link: $normalized",
        Toast.LENGTH_SHORT,
      ).show()
    }
  }

  fun openBuyMeACoffee(
    context: Context,
    haptics: PixelHaptics? = null,
  ) {
    openExternalUrlSafe(
      context = context,
      url = BUY_ME_A_COFFEE_URL,
      clipboardLabel = "Buy Me a Coffee",
      haptics = haptics,
    )
  }

  fun openPrivacyPolicy(
    context: Context,
    haptics: PixelHaptics? = null,
  ) {
    openExternalUrlSafe(
      context = context,
      url = PRIVACY_POLICY_URL,
      clipboardLabel = "MedTracker Privacy Policy",
      haptics = haptics,
    )
  }

  fun openExternalUrlSafe(
    context: Context,
    url: String,
    clipboardLabel: String = "External Link",
    haptics: PixelHaptics? = null,
  ) {
    openExternalUrl(
      context = context,
      url = url,
      clipboardLabel = clipboardLabel,
      haptics = haptics,
    )
  }

  fun openExternalUrl(
    context: Context,
    url: String,
    clipboardLabel: String = "External Link",
    haptics: PixelHaptics? = null,
  ) {
    haptics?.contextClick()
    val viewIntent =
      Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    runCatching {
      context.startActivity(viewIntent)
    }.onFailure {
      val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
      clipboard?.setPrimaryClip(ClipData.newPlainText(clipboardLabel, url))
      Toast.makeText(context, "Copied link: $url", Toast.LENGTH_SHORT).show()
    }
  }
}
