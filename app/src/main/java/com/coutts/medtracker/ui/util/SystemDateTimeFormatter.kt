package com.coutts.medtracker.ui.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.os.ConfigurationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.coutts.medtracker.data.schedule.ScheduleCalculator
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Single source-of-truth user-facing date & time formatter driven by the Android device's
 * active System [Locale] and System 12-hour / 24-hour clock setting (`DateFormat.is24HourFormat`).
 *
 * Canonical persistence (Room `HH:mm` & `yyyy-MM-dd`, epoch millis, alarm/widget action keys,
 * and JSON/CSV backups) must NEVER pass through this display formatter when writing data.
 */
@Immutable
data class SystemDateTimeFormatter(
    val locale: Locale = Locale.getDefault(),
    val is24Hour: Boolean = true
) {
    private val timeFormatter: DateTimeFormatter by lazy(LazyThreadSafetyMode.NONE) {
        val skeleton = if (is24Hour) "HHmm" else "hm"
        val icuPattern = bestIcuPatternOrNull(locale, skeleton)?.let { raw ->
            if (is24Hour) ensureTwoDigit24Hour(raw) else raw
        }
        val fallbackPattern = if (is24Hour) "HH:mm" else "h:mm a"
        formatterFromPatternOrFallback(icuPattern, fallbackPattern, locale)
    }

    private val headerDateFormatter: DateTimeFormatter by lazy(LazyThreadSafetyMode.NONE) {
        val icuPattern = bestIcuPatternOrNull(locale, "EEEEMMMMd")
        val fallbackPattern = buildHeaderDateFallbackPattern(locale)
        formatterFromPatternOrFallback(icuPattern, fallbackPattern, locale)
    }

    private val fullDateFormatter: DateTimeFormatter by lazy(LazyThreadSafetyMode.NONE) {
        val icuPattern = bestIcuPatternOrNull(locale, "EEEEMMMMdyyyy")
        val fallbackPattern = buildFullDateFallbackPattern(locale)
        formatterFromPatternOrFallback(icuPattern, fallbackPattern, locale)
    }

    private val monthYearFormatter: DateTimeFormatter by lazy(LazyThreadSafetyMode.NONE) {
        val icuPattern = bestIcuPatternOrNull(locale, "MMMMyyyy")
            ?.let(::replaceStandaloneMonthInPattern)
        val fallbackPattern = "MMMM yyyy"
        formatterFromPatternOrFallback(icuPattern, fallbackPattern, locale)
    }

    /**
     * Localized first day of the week (`DayOfWeek.MONDAY` in UK/Europe, `DayOfWeek.SUNDAY` in US/Canada, etc.).
     */
    val firstDayOfWeek: DayOfWeek
        get() = WeekFields.of(locale).firstDayOfWeek

    /**
     * Formats a [LocalTime] according to [is24Hour] and [locale]
     * (e.g., `"16:00"` / `"08:00"` in 24h; `"4:00 PM"` / `"4:00 pm"` in 12h).
     */
    fun formatTime(localTime: LocalTime): String {
        return normalizeSpaces(localTime.format(timeFormatter))
    }

    /**
     * Formats a canonical 24-hour `"HH:mm"` string (e.g. `"16:00"`) for display.
     * Returns [canonicalTime24h] trimmed if it cannot be parsed as `HH:mm`.
     */
    fun formatTime(canonicalTime24h: String): String {
        val parsed = ScheduleCalculator.parseTimeOrNull(canonicalTime24h)
            ?: return canonicalTime24h.trim()
        return formatTime(parsed)
    }

    /**
     * Formats an epoch-millisecond timestamp's wall-clock time in [zoneId].
     */
    fun formatEpochTime(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val localTime = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime()
        return formatTime(localTime)
    }

    /**
     * Formats a screen header date without year using skeleton `"EEEEMMMMd"`
     * (e.g., `"Wednesday, 2 December"` in `en-GB` vs `"Wednesday, December 2"` in `en-US`).
     */
    fun formatHeaderDate(date: LocalDate): String {
        return normalizeSpaces(date.format(headerDateFormatter))
    }

    /**
     * Formats a full date with year using skeleton `"EEEEMMMMdyyyy"`
     * (e.g., `"Wednesday, 2 December 2026"` in `en-GB` vs `"Wednesday, December 2, 2026"` in `en-US`).
     */
    fun formatFullDate(date: LocalDate): String {
        return normalizeSpaces(date.format(fullDateFormatter))
    }

    /**
     * Formats a calendar month & year heading using skeleton `"MMMMyyyy"`
     * (e.g., `"December 2026"`).
     */
    fun formatMonthYear(yearMonth: YearMonth): String {
        return normalizeSpaces(yearMonth.atDay(1).format(monthYearFormatter))
    }

    /**
     * Returns the 7 days of the week ordered starting from [firstDayOfWeek].
     */
    fun orderedDaysOfWeek(): List<DayOfWeek> {
        val start = firstDayOfWeek
        return (0L..6L).map { offset -> start.plus(offset) }
    }

    /**
     * Returns localized short weekday column labels aligned with [orderedDaysOfWeek]
     * (e.g., `["Mon", "Tue", ..., "Sun"]` in `Locale.UK` and `["Sun", "Mon", ..., "Sat"]` in `Locale.US`).
     */
    fun weekdayShortHeaders(): List<String> {
        return orderedDaysOfWeek().map { day ->
            normalizeSpaces(day.getDisplayName(TextStyle.SHORT, locale)).trimEnd('.')
        }
    }

    companion object {
        fun resolveSystemLocale(context: Context): Locale {
            val locales = ConfigurationCompat.getLocales(context.resources.configuration)
            return locales[0] ?: Locale.getDefault()
        }

        fun is24HourFormat(context: Context): Boolean {
            return runCatching { DateFormat.is24HourFormat(context) }.getOrDefault(true)
        }

        fun fromContext(context: Context): SystemDateTimeFormatter {
            return SystemDateTimeFormatter(
                locale = resolveSystemLocale(context),
                is24Hour = is24HourFormat(context)
            )
        }

        internal fun normalizeSpaces(value: String): String {
            return value
                .replace('\u202F', ' ')
                .replace('\u00A0', ' ')
                .trim()
        }

        private fun bestIcuPatternOrNull(locale: Locale, skeleton: String): String? {
            return runCatching { DateFormat.getBestDateTimePattern(locale, skeleton) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
        }

        private fun formatterFromPatternOrFallback(
            candidatePattern: String?,
            fallbackPattern: String,
            locale: Locale
        ): DateTimeFormatter {
            if (!candidatePattern.isNullOrBlank()) {
                val compiled = runCatching {
                    DateTimeFormatter.ofPattern(candidatePattern, locale)
                }.getOrNull()
                if (compiled != null) return compiled
            }
            return DateTimeFormatter.ofPattern(fallbackPattern, locale)
        }

        private fun ensureTwoDigit24Hour(pattern: String): String {
            return transformOutsideQuotes(pattern) { chunk ->
                chunk.replace(Regex("(?<!H)H(?!H)"), "HH")
            }
        }

        private fun replaceStandaloneMonthInPattern(pattern: String): String {
            return transformOutsideQuotes(pattern) { chunk ->
                chunk.replace('L', 'M')
            }
        }

        private fun buildFullDateFallbackPattern(locale: Locale): String {
            val cldrFull = runCatching {
                DateTimeFormatterBuilder.getLocalizedDateTimePattern(
                    FormatStyle.FULL,
                    null,
                    IsoChronology.INSTANCE,
                    locale
                )
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: return "EEEE, d MMMM yyyy"

            return transformOutsideQuotes(cldrFull) { chunk ->
                chunk.replace(Regex("(?<![yu])[yu]+(?![yu])"), "yyyy")
            }
        }

        private fun buildHeaderDateFallbackPattern(locale: Locale): String {
            val cldrFull = runCatching {
                DateTimeFormatterBuilder.getLocalizedDateTimePattern(
                    FormatStyle.FULL,
                    null,
                    IsoChronology.INSTANCE,
                    locale
                )
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: return "EEEE, d MMMM"

            val stripped = stripYearFromPattern(cldrFull)
            return stripped.ifBlank { "EEEE, d MMMM" }
        }

        private fun stripYearFromPattern(pattern: String): String {
            // Remove Romance-language connectors immediately preceding a year token (e.g. " 'de' y")
            val withoutYearConnector = pattern.replace(
                Regex("\\s*'(?:de|del|d\\u2019)'\\s*[yu]+\\.?"),
                ""
            )
            val withoutYear = transformOutsideQuotes(withoutYearConnector) { chunk ->
                chunk
                    .replace(Regex("[yu]+年\\s*"), "")
                    .replace(Regex(",?\\s*[yu]+\\.?"), "")
                    .replace(Regex("^[yu]+\\.?,?\\s*"), "")
            }
            return withoutYear
                .trim()
                .trim(',', ' ')
        }

        private fun transformOutsideQuotes(
            pattern: String,
            transform: (String) -> String
        ): String {
            val out = StringBuilder()
            val unquoted = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < pattern.length) {
                val ch = pattern[i]
                if (ch == '\'') {
                    if (!inQuotes) {
                        if (unquoted.isNotEmpty()) {
                            out.append(transform(unquoted.toString()))
                            unquoted.clear()
                        }
                        inQuotes = true
                        out.append(ch)
                    } else if (i + 1 < pattern.length && pattern[i + 1] == '\'') {
                        // Escaped single quote inside quoted literal
                        out.append("''")
                        i++
                    } else {
                        inQuotes = false
                        out.append(ch)
                    }
                } else if (inQuotes) {
                    out.append(ch)
                } else {
                    unquoted.append(ch)
                }
                i++
            }
            if (unquoted.isNotEmpty()) {
                out.append(transform(unquoted.toString()))
            }
            return out.toString()
        }
    }
}

val LocalSystemDateTimeFormatter = compositionLocalOf {
    SystemDateTimeFormatter()
}

/**
 * Reactive `@Composable` helper that reads `LocalContext.current` and `LocalConfiguration.current`,
 * and also listens for `ACTION_TIME_CHANGED`, `ACTION_TIMEZONE_CHANGED`, `ACTION_LOCALE_CHANGED`,
 * and `ON_RESUME` so Compose UI recomposes immediately when the user toggles 12h/24h clock format
 * or changes language/region in Android Settings.
 */
@Composable
fun rememberSystemDateTimeFormatter(): SystemDateTimeFormatter {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val locale = ConfigurationCompat.getLocales(configuration)[0] ?: Locale.getDefault()

    var is24Hour by remember(context, configuration) {
        mutableStateOf(SystemDateTimeFormatter.is24HourFormat(context))
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        is24Hour = SystemDateTimeFormatter.is24HourFormat(context)
    }

    DisposableEffect(context) {
        val appContext = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                is24Hour = SystemDateTimeFormatter.is24HourFormat(context)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }

    return remember(locale, is24Hour) {
        SystemDateTimeFormatter(locale = locale, is24Hour = is24Hour)
    }
}
