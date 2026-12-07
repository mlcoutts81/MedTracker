package com.coutts.medtracker.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import com.coutts.medtracker.BuildConfig

enum class ChangelogQuickAction {
  SET_REPEAT_PRESCRIPTION_URL,
}

@Immutable
data class ChangelogItem(
  val icon: ImageVector,
  val title: String,
  val description: String,
  val quickAction: ChangelogQuickAction? = null,
)

@Immutable
data class ReleaseNoteEntry(
  val versionName: String,
  val versionCode: Int,
  val highlights: List<ChangelogItem>,
)

/**
 * Local 100% offline changelog and first-install welcome registry.
 */
object ReleaseChangelog {

  val v1_29: ReleaseNoteEntry =
    ReleaseNoteEntry(
      versionName = "1.29",
      versionCode = 29,
      highlights =
        listOf(
          ChangelogItem(
            icon = Icons.Rounded.NotificationsActive,
            title = "Grouped Time-Slot Alerts",
            description =
              "Multiple tablets due at the same time now combine into one clean alert with a single 'Take All' action and 30m Snooze.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.Watch,
            title = "Pixel Watch Wrist Logging",
            description =
              "Mark entire time slots or individual tablets as taken straight from your Pixel Watch notifications.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.LocalPharmacy,
            title = "Repeat Prescription Quick-Link",
            description =
              "Save your GP or pharmacy portal URL in Settings to jump straight to online refills when stock runs low.",
            quickAction = ChangelogQuickAction.SET_REPEAT_PRESCRIPTION_URL,
          ),
        ),
    )

  val v1_30: ReleaseNoteEntry =
    ReleaseNoteEntry(
      versionName = "1.30",
      versionCode = 30,
      highlights =
        listOf(
          ChangelogItem(
            icon = Icons.Rounded.VerifiedUser,
            title = "Fixed Reminder Permission Card Crash",
            description =
              "Resolved an issue where tapping Enable Reminder Permissions could crash instead of opening system notification or exact alarm settings.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.NotificationsActive,
            title = "Grouped Time-Slot & Pixel Watch Alerts",
            description =
              "Doses due at the same HH:mm slot combine into one alert with Take All and native Pixel Watch wrist actions.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.LocalPharmacy,
            title = "Repeat Prescription Quick-Link",
            description =
              "Save your GP or pharmacy portal URL in Settings to jump straight to online refills when stock runs low.",
            quickAction = ChangelogQuickAction.SET_REPEAT_PRESCRIPTION_URL,
          ),
        ),
    )

  val v1_31: ReleaseNoteEntry =
    ReleaseNoteEntry(
      versionName = "1.31",
      versionCode = 31,
      highlights =
        listOf(
          ChangelogItem(
            icon = Icons.Rounded.DocumentScanner,
            title = "Offline Prescription & Box Scanner",
            description =
              "Snap a photo of a repeat prescription slip or tablet box to auto-fill medication names, dosages, instructions, and daily reminder times—processed 100% on-device.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.NotificationsActive,
            title = "Grouped Time-Slot & Pixel Watch Alerts",
            description =
              "Doses due at the same HH:mm slot combine into one alert with Take All and native Pixel Watch wrist actions.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.LocalPharmacy,
            title = "Repeat Prescription Quick-Link",
            description =
              "Save your GP or pharmacy portal URL in Settings to jump straight to online refills when stock runs low.",
            quickAction = ChangelogQuickAction.SET_REPEAT_PRESCRIPTION_URL,
          ),
        ),
    )

  val v1_32: ReleaseNoteEntry =
    ReleaseNoteEntry(
      versionName = "1.32",
      versionCode = 32,
      highlights =
        listOf(
          ChangelogItem(
            icon = Icons.Rounded.AutoAwesome,
            title = "Refreshed First-Party App Icon",
            description =
              "Clean Google-style geometric capsule icon on a crisp white canvas with full Pixel Launcher Themed Icon support.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.DocumentScanner,
            title = "Offline Prescription & Box Scanner",
            description =
              "Snap a photo of a repeat prescription slip or tablet box to auto-fill medication names, dosages, instructions, and daily reminder times—processed 100% on-device.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.LocalPharmacy,
            title = "Repeat Prescription Quick-Link",
            description =
              "Save your GP or pharmacy portal URL in Settings to jump straight to online refills when stock runs low.",
            quickAction = ChangelogQuickAction.SET_REPEAT_PRESCRIPTION_URL,
          ),
        ),
    )

  val v1_33: ReleaseNoteEntry =
    ReleaseNoteEntry(
      versionName = "1.33",
      versionCode = 33,
      highlights =
        listOf(
          ChangelogItem(
            icon = Icons.Rounded.Air,
            title = "Asthma & Inhaler Support",
            description =
              "Track preventer and reliever inhalers with mcg/µg strength per inhalation, automatic multi-puff canister stock deduction, and inhaler guidance chips.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.Public,
            title = "UK / US / EU Regional Modes",
            description =
              "Tailors prescription terminology, canister/pack restock sizes, and on-device OCR scanning for UK, US, and EU pharmacy labels.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.LocalPharmacy,
            title = "Repeat Prescription Quick-Link",
            description =
              "Save your GP or pharmacy portal URL in Settings to jump straight to online refills when stock runs low.",
            quickAction = ChangelogQuickAction.SET_REPEAT_PRESCRIPTION_URL,
          ),
        ),
    )

  val v1_34: ReleaseNoteEntry =
    ReleaseNoteEntry(
      versionName = "1.34",
      versionCode = 34,
      highlights =
        listOf(
          ChangelogItem(
            icon = Icons.Rounded.Widgets,
            title = "Fixed Home Screen Widget Loading Bug",
            description =
              "Resolved an issue on Android 17 QPR2 and release builds where the Next Medication widget could get stuck on a loading spinner when placed or resized.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.Air,
            title = "Asthma & Inhaler Support",
            description =
              "Track preventer and reliever inhalers with mcg/µg strength per inhalation, automatic multi-puff canister stock deduction, and inhaler guidance chips.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.LocalPharmacy,
            title = "Repeat Prescription Quick-Link",
            description =
              "Save your GP or pharmacy portal URL in Settings to jump straight to online refills when stock runs low.",
            quickAction = ChangelogQuickAction.SET_REPEAT_PRESCRIPTION_URL,
          ),
        ),
    )

  val v1_35: ReleaseNoteEntry =
    ReleaseNoteEntry(
      versionName = "1.35",
      versionCode = 35,
      highlights =
        listOf(
          ChangelogItem(
            icon = Icons.Rounded.AutoAwesome,
            title = "Material 3 Expressive Motion & Polish",
            description =
              "Upgraded throughout with spring-physics page transitions, shape-morphing polygon loading indicators, wavy daily adherence progress, and tactile button shape morphing.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.Widgets,
            title = "Fixed Home Screen Widget Loading Bug",
            description =
              "Resolved an issue on Android 17 QPR2 and release builds where the Next Medication widget could get stuck on a loading spinner when placed or resized.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.LocalPharmacy,
            title = "Repeat Prescription Quick-Link",
            description =
              "Save your GP or pharmacy portal URL in Settings to jump straight to online refills when stock runs low.",
            quickAction = ChangelogQuickAction.SET_REPEAT_PRESCRIPTION_URL,
          ),
        ),
    )

  val v1_36: ReleaseNoteEntry =
    ReleaseNoteEntry(
      versionName = "1.36",
      versionCode = 36,
      highlights =
        listOf(
          ChangelogItem(
            icon = Icons.Rounded.Shield,
            title = "Play Store Readiness & Privacy Sheet",
            description =
              "Added an in-app 100% On-Device Privacy Policy & Medical Disclaimer sheet, exact-alarm permission auto-rescheduling, and 16 KB memory page-size optimization.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.AutoAwesome,
            title = "Material 3 Expressive Motion & Polish",
            description =
              "Upgraded throughout with spring-physics page transitions, shape-morphing polygon loading indicators, wavy daily adherence progress, and tactile button shape morphing.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.LocalPharmacy,
            title = "Repeat Prescription Quick-Link",
            description =
              "Save your GP or pharmacy portal URL in Settings to jump straight to online refills when stock runs low.",
            quickAction = ChangelogQuickAction.SET_REPEAT_PRESCRIPTION_URL,
          ),
        ),
    )

  val v1_37: ReleaseNoteEntry =
    ReleaseNoteEntry(
      versionName = "1.37",
      versionCode = 37,
      highlights =
        listOf(
          ChangelogItem(
            icon = Icons.Rounded.Bolt,
            title = "Instant Home Screen Quick-Logging",
            description =
              "Log due medications directly from the widget with a 5-second inline Undo, or long-press the app icon to pin 1-tap PRN & inhaler shortcuts straight to your home screen.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.Shield,
            title = "Play Store Readiness & Privacy Sheet",
            description =
              "Added an in-app 100% On-Device Privacy Policy & Medical Disclaimer sheet, widget/lock-screen name masking, and 16 KB memory page-size optimization.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.LocalPharmacy,
            title = "Repeat Prescription Quick-Link",
            description =
              "Save your GP or pharmacy portal URL in Settings to jump straight to online refills when stock runs low.",
            quickAction = ChangelogQuickAction.SET_REPEAT_PRESCRIPTION_URL,
          ),
        ),
    )

  val v1_38: ReleaseNoteEntry =
    ReleaseNoteEntry(
      versionName = "1.38",
      versionCode = 38,
      highlights =
        listOf(
          ChangelogItem(
            icon = Icons.Rounded.AutoAwesome,
            title = "Streamlined Medication Setup",
            description =
              "Redesigned Add Medication screen with smart defaults, inline label scanning, and optional supply tracking for a calmer, faster workflow.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.Bolt,
            title = "Instant Home Screen Quick-Logging",
            description =
              "Log due medications directly from the widget with a 5-second inline Undo, delay Today slots with 1-tap Later (+30m), or pin PRN & inhaler shortcuts to your home screen.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.LocalPharmacy,
            title = "Repeat Prescription Quick-Link",
            description =
              "Save your GP or pharmacy portal URL in Settings to jump straight to online refills when stock runs low.",
            quickAction = ChangelogQuickAction.SET_REPEAT_PRESCRIPTION_URL,
          ),
        ),
    )

  val v2_0_0: ReleaseNoteEntry =
    ReleaseNoteEntry(
      versionName = "2.0.0",
      versionCode = 200,
      highlights =
        listOf(
          ChangelogItem(
            icon = Icons.Rounded.AutoAwesome,
            title = "Material 3 Expressive 1.5.0 UI",
            description =
              "Refreshed Settings with SegmentedListItem cards, tactile SplitButton snooze and backup actions, and spring-physics floating navigation toolbars.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.Schedule,
            title = "Automatic Regional 12h/24h & Date Formatting",
            description =
              "Time slots, home screen widgets, notifications, and adherence calendar week-start days now follow your Android system locale and 12h/24h clock setting.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.Shield,
            title = "Rock-Solid Universal JSON & CSV Backups",
            description =
              "Hardened 100% offline JSON and CSV export across all Android storage providers with seamless cross-edition backup portability.",
          ),
        ),
    )

  val v2_0_1: ReleaseNoteEntry =
    v2_0_0.copy(
      versionName = "2.0.1",
      versionCode = 201,
    )

  val v2_1_0: ReleaseNoteEntry =
    ReleaseNoteEntry(
      versionName = "2.1.0",
      versionCode = 210,
      highlights =
        listOf(
          ChangelogItem(
            icon = Icons.Rounded.VerifiedUser,
            title = "F-Droid & IzzyOnDroid Privacy Hardening",
            description =
              "Stripped all transitive network-state and legacy storage permissions with reproducible FOSS builds and zero Google dependency metadata.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.Shield,
            title = "Duplicate-Safe Transactional Backups",
            description =
              "JSON and CSV imports now run inside atomic SQLite transactions with natural-key deduplication and instant post-import alarm & widget sync.",
          ),
          ChangelogItem(
            icon = Icons.Rounded.AutoAwesome,
            title = "Compact Scannable Settings & Upgrade Sync",
            description =
              "Decluttered single-line Settings layout plus automatic alarm and Glance widget rescheduling across app updates, reboots, and time changes.",
          ),
        ),
    )

  val firstInstallCoreHighlights: List<ChangelogItem> =
    listOf(
      ChangelogItem(
        icon = Icons.Rounded.Shield,
        title = "100% On-Device & Private",
        description =
          "Zero network permissions. All medication schedules, stock counts, and dose logs stay strictly on your device.",
      ),
      ChangelogItem(
        icon = Icons.Rounded.Bolt,
        title = "Sub-2-Second Widget & Launcher Quick-Log",
        description =
          "Log due slots from the home widget with 5-second Undo, or pin 1-tap PRN & reliever inhaler shortcuts to your Pixel home screen.",
      ),
      ChangelogItem(
        icon = Icons.Rounded.Schedule,
        title = "Smart Time Slots & PRN Cooldowns",
        description =
          "Automatic waking-hour schedules, live safety cooldown timers for as-needed medications, and repeat prescription checklists.",
      ),
    )

  private val entriesByVersionCode: Map<Int, ReleaseNoteEntry> =
    mapOf(
      v1_29.versionCode to v1_29,
      v1_30.versionCode to v1_30,
      v1_31.versionCode to v1_31,
      v1_32.versionCode to v1_32,
      v1_33.versionCode to v1_33,
      v1_34.versionCode to v1_34,
      v1_35.versionCode to v1_35,
      v1_36.versionCode to v1_36,
      v1_37.versionCode to v1_37,
      v1_38.versionCode to v1_38,
      v2_0_0.versionCode to v2_0_0,
      v2_0_1.versionCode to v2_0_1,
      v2_1_0.versionCode to v2_1_0,
    )

  private val suppleTrackHighlightsV1_38: List<ChangelogItem> =
    listOf(
      ChangelogItem(
        icon = Icons.Rounded.AutoAwesome,
        title = "Streamlined Supplement Stack Setup",
        description =
          "Add vitamins, softgels, powders, gummies, and drops in seconds with smart defaults, inline tub label scanning, and opt-in supply tracking.",
      ),
      ChangelogItem(
        icon = Icons.Rounded.Bolt,
        title = "Sub-2-Second Widget & Post-Workout Quick-Log",
        description =
          "Log daily routine servings from the home screen widget with a 5-second Undo, or pin 1-tap Anytime / Post-Workout shortcuts to your launcher.",
      ),
      ChangelogItem(
        icon = Icons.Rounded.Shield,
        title = "100% On-Device & Zero Network",
        description =
          "Zero internet or camera permissions. Your supplement routines, tub counts, and consistency calendar remain strictly on your device.",
      ),
    )

  private val suppleTrackHighlightsV2_0_0: List<ChangelogItem> =
    listOf(
      ChangelogItem(
        icon = Icons.Rounded.AutoAwesome,
        title = "Material 3 Expressive 1.5.0 Wellness UI",
        description =
          "Refreshed segmented routine settings, floating navigation toolbars, and custom MaterialShapes home screen widgets crafted for daily wellness tracking.",
      ),
      ChangelogItem(
        icon = Icons.Rounded.Bolt,
        title = "Sub-2s Widget Logging & Regional 12h/24h Clock",
        description =
          "Log daily supplement servings from your home screen with a 5-second Undo, now with automatic system 12h/24h clock and regional week-start support.",
      ),
      ChangelogItem(
        icon = Icons.Rounded.Shield,
        title = "Portable Offline JSON & CSV Routine Backups",
        description =
          "Export and restore your complete supplement stack and consistency history locally with zero internet or camera permissions.",
      ),
    )

  private val suppleTrackHighlights: List<ChangelogItem> =
    listOf(
      ChangelogItem(
        icon = Icons.Rounded.AutoAwesome,
        title = "Compact Scannable Wellness Settings",
        description =
          "Streamlined single-line Material 3 Expressive settings with Pure Black OLED, Dyslexia-Friendly Font, and custom widget shape controls.",
      ),
      ChangelogItem(
        icon = Icons.Rounded.Shield,
        title = "Duplicate-Safe Transactional Routine Backups",
        description =
          "Import and export your complete supplement stack and consistency history locally with automatic duplicate protection and zero network permissions.",
      ),
      ChangelogItem(
        icon = Icons.Rounded.Bolt,
        title = "Seamless Upgrade & Reboot Reminder Sync",
        description =
          "Daily routine reminders and Glance home screen widgets automatically stay in sync across app updates, reboots, and time-zone shifts.",
      ),
    )

  fun entryForVersion(
    versionName: String = BuildConfig.VERSION_NAME,
    versionCode: Int = BuildConfig.VERSION_CODE,
    isSupplementFlavor: Boolean = BuildConfig.IS_SUPPLEMENT_FLAVOR,
  ): ReleaseNoteEntry {
    if (isSupplementFlavor) {
      val items =
        when {
          versionCode <= 38 -> suppleTrackHighlightsV1_38
          versionCode < 210 -> suppleTrackHighlightsV2_0_0
          else -> suppleTrackHighlights
        }
      return ReleaseNoteEntry(
        versionName = versionName,
        versionCode = versionCode,
        highlights = items,
      )
    }
    val registered = entriesByVersionCode[versionCode]
    return if (registered != null) {
      registered.copy(versionName = versionName)
    } else {
      v2_1_0.copy(versionName = versionName, versionCode = versionCode)
    }
  }

  fun highlightsForPresentation(
    isFirstInstall: Boolean,
    entry: ReleaseNoteEntry = entryForVersion(),
    isSupplementFlavor: Boolean = BuildConfig.IS_SUPPLEMENT_FLAVOR,
  ): List<ChangelogItem> {
    if (isSupplementFlavor) {
      return suppleTrackHighlights
    }
    return if (isFirstInstall) {
      firstInstallCoreHighlights + v1_33.highlights
    } else {
      entry.highlights
    }
  }

  fun shouldShowReleaseSheet(
    loadedFromDisk: Boolean,
    lastSeenVersionCode: Int,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
  ): Boolean {
    return loadedFromDisk && lastSeenVersionCode < currentVersionCode
  }
}
