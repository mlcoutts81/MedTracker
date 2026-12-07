package com.coutts.medtracker.domain.model

import androidx.compose.runtime.compositionLocalOf
import java.util.Locale

/**
 * Local 100% offline regional mode adapting prescription terminology, microgram symbols,
 * tablet/canister restock presets, portal URL placeholders, and on-device ML Kit OCR heuristics.
 */
enum class AppRegion(val label: String) {
  UK("UK"),
  US("US"),
  EU("EU"),
  ;

  val microgramSymbol: String
    get() =
      when (this) {
        UK, US -> "mcg"
        EU -> "µg"
      }

  val inhalerStrengthSuffix: String
    get() =
      when (this) {
        UK -> "mcg / inhalation"
        US -> "mcg / actuation"
        EU -> "µg / actuation"
      }

  val inhalerCompactStrengthSuffix: String
    get() =
      when (this) {
        UK -> "mcg/inhalation"
        US -> "mcg/actuation"
        EU -> "µg/actuation"
      }

  val inhalerDoseUnitSingular: String
    get() =
      when (this) {
        UK, US -> "puff"
        EU -> "actuation (puff)"
      }

  val inhalerDoseUnitPlural: String
    get() =
      when (this) {
        UK, US -> "puffs"
        EU -> "actuations (puffs)"
      }

  val inhalerStockSubtitleUnit: String
    get() =
      when (this) {
        UK -> "actuations"
        US -> "puffs"
        EU -> "actuations (puffs)"
      }

  val refillActionTitle: String
    get() =
      when (this) {
        UK -> "Repeat Prescription"
        US -> "Rx Refill"
        EU -> "Prescription Renewal"
      }

  val refillUrlPlaceholder: String
    get() =
      when (this) {
        UK -> "e.g. nhsapp.service.nhs.uk or patientaccess.com"
        US -> "e.g. cvs.com, walgreens.com, or mychart.org"
        EU -> "e.g. doctolib.fr or pharmacy portal URL"
      }

  val tabletRestockPresets: List<Int>
    get() =
      when (this) {
        UK -> listOf(28, 56, 84)
        US -> listOf(30, 60, 90)
        EU -> listOf(20, 30, 60, 100)
      }

  val inhalerCanisterPresets: List<Int>
    get() =
      when (this) {
        UK -> listOf(120, 200)
        US -> listOf(60, 120, 200)
        EU -> listOf(60, 120, 200)
      }

  val settingsSummarySubtitle: String
    get() =
      when (this) {
        UK -> "UK • Repeat prescriptions, mcg, 28/56 packs & NHS labels"
        US -> "US • Rx refills, mcg, 30/60/90 fills & US pharmacy labels"
        EU -> "EU • Prescription renewals, µg, 20/30/60/100 packs & EU labels"
      }

  fun formatSettingsSubtitle(
    isSupplementFlavor: Boolean,
    hasOcrScanner: Boolean,
  ): String {
    if (isSupplementFlavor) {
      return when (this) {
        UK -> "UK • mcg units, 30/60/90 tub sizes & UK nutrition labels"
        US -> "US • mcg units, 30/60/90 bottle sizes & Supplement Facts labels"
        EU -> "EU • µg units, 30/60/90/100 container sizes & EU nutrition labels"
      }
    }
    if (!hasOcrScanner) {
      return when (this) {
        UK -> "UK • Repeat prescriptions, mcg & 28/56/84 pack sizes"
        US -> "US • Rx refills, mcg & 30/60/90 fill sizes"
        EU -> "EU • Prescription renewals, µg & 20/30/60/100 pack sizes"
      }
    }
    return settingsSummarySubtitle
  }

  val supplementContainerPresets: List<Int>
    get() =
      when (this) {
        UK -> listOf(30, 60, 90, 120)
        US -> listOf(30, 60, 90, 120)
        EU -> listOf(30, 60, 90, 100)
      }

  fun inhalerDoseUnit(count: Int): String =
    if (count == 1) inhalerDoseUnitSingular else inhalerDoseUnitPlural

  fun inhalerShortStockUnit(count: Int): String =
    when (this) {
      UK, US -> if (count == 1) "puff" else "puffs"
      EU -> if (count == 1) "actuation (puff)" else "actuations (puffs)"
    }

  companion object {
    private val EU_EEA_CH_COUNTRY_CODES: Set<String> =
      setOf(
        "AT", "BE", "BG", "HR", "CY", "CZ", "DK", "EE", "FI", "FR",
        "DE", "GR", "HU", "IE", "IT", "LV", "LT", "LU", "MT", "NL",
        "PL", "PT", "RO", "SK", "SI", "ES", "SE", "IS", "LI", "NO", "CH",
      )

    fun fromCountryCode(countryCode: String?): AppRegion {
      val upper = countryCode?.trim()?.uppercase(Locale.ROOT).orEmpty()
      return when {
        upper == "US" -> US
        upper in setOf("GB", "UK", "IM", "JE", "GG") -> UK
        upper in EU_EEA_CH_COUNTRY_CODES -> EU
        else -> UK
      }
    }

    fun defaultFromLocale(locale: Locale = Locale.getDefault()): AppRegion =
      fromCountryCode(locale.country)

    fun fromPersistedOrDefault(
      raw: String?,
      fallbackLocale: Locale = Locale.getDefault(),
    ): AppRegion {
      if (!raw.isNullOrBlank()) {
        entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }?.let { return it }
      }
      return defaultFromLocale(fallbackLocale)
    }
  }
}

val LocalAppRegion = compositionLocalOf { AppRegion.UK }
