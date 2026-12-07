# MedTracker

**100% offline pill, supplement & asthma inhaler tracker for Android.**

MedTracker helps you stay on top of daily tablets, capsules, vitamins, multi-puff asthma inhalers, and as-needed (PRN) medications without ever connecting to the internet or creating an account.

## Highlights

- **100% Offline & Private:** Zero `INTERNET`, `ACCESS_NETWORK_STATE`, `CAMERA`, or advertising ID permissions in the merged manifest. Every schedule, stock count, and adherence log stays in a local Room SQLite database on your device.
- **Sub-2-Second Home Screen Quick-Logging:** Log due time slots directly from the Material 3 Glance home-screen widget with a 5-second inline **Undo**, or pin 1x1 PRN & reliever inhaler shortcuts to your launcher.
- **Asthma Inhaler & PRN Safety Support:** Multi-puff canister stock deduction (`mcg` / `µg` per inhalation or actuation), opt-in supply tracking, and live hourly / 24-hour PRN safety cooldown timers.
- **Material 3 Expressive & Accessible UI:** Dynamic Color, Pure Black (`#000000`) OLED dark mode, Dyslexia-Friendly Font option, automatic regional 12h/24h time & week-start formatting, and Android 16 Live Updates.
- **Portable Local Backups:** Export and restore full JSON backups or CSV spreadsheets via the Android Storage Access Framework (SAF).

## Product Flavors

| Flavor | Application ID | Target Distribution | Notes |
| :--- | :--- | :--- | :--- |
| `foss` | `com.coutts.medtracker` | **F-Droid** | 100% pure open-source Kotlin/DEX build with zero proprietary libraries, zero native `.so` binaries, and `DependencyInfoBlock` disabled. |
| `full` | `com.coutts.medtracker` | **GitHub Releases & IzzyOnDroid** | Full MedTracker feature set plus bundled on-device OCR label scanning (zero network). |
| `play` | `com.coutts.suppletrack` | **Google Play (`SuppleTrack`)** | Non-clinical vitamin, supplement, and daily wellness routine edition. |

## Building from Source

Requires JDK 17+ and the Android SDK (`compileSdk 37.1`, `targetSdk 36`, `minSdk 34`).

```bash
# Pure FOSS release APK (no keystore required — outputs unsigned APK when keystore.properties is absent)
./gradlew assembleFossRelease

# Full GitHub / IzzyOnDroid release APK
./gradlew assembleFullRelease

# Run unit tests across flavors
./gradlew testFullReleaseUnitTest testFossReleaseUnitTest testPlayReleaseUnitTest
```

## License

Licensed under **GPL-3.0-or-later**. See [LICENSE](LICENSE) for details.
