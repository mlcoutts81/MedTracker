package com.coutts.medtracker.ui.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.coutts.medtracker.domain.model.AppRegion
import com.coutts.medtracker.ui.util.ExternalLinkOpener
import com.coutts.medtracker.widget.WidgetBackgroundStyle
import com.coutts.medtracker.widget.WidgetShapePreset
import com.coutts.medtracker.widget.WidgetStyleConfig
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.themePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "medtracker_theme_preferences",
)

enum class AppThemeMode(val label: String) {
  SYSTEM("System"),
  LIGHT("Light"),
  DARK("Dark"),
  ;

  companion object {
    fun fromPersistedValue(raw: String?): AppThemeMode =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
  }
}

data class ThemePreferences(
  val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  val pureBlackOled: Boolean = true,
  val useDynamicColor: Boolean = true,
  val useDyslexicFont: Boolean = false,
  val widgetStyle: WidgetStyleConfig = WidgetStyleConfig(),
  val lowStockAlertsEnabled: Boolean = true,
  val requireBiometricUnlock: Boolean = false,
  val hideMedicationNamesOnExternalSurfaces: Boolean = false,
  val repeatPrescriptionUrl: String = "",
  val appRegion: AppRegion = AppRegion.defaultFromLocale(),
  val lastSeenVersionCode: Int = 0,
  val loadedFromDisk: Boolean = false,
)

interface ThemePreferencesStore {
  val themePreferencesFlow: Flow<ThemePreferences>
  val widgetStyleFlow: Flow<WidgetStyleConfig>
  suspend fun setThemeMode(mode: AppThemeMode)
  suspend fun setPureBlackOled(enabled: Boolean)
  suspend fun setUseDynamicColor(enabled: Boolean) {}
  suspend fun setUseDyslexicFont(enabled: Boolean) {}
  suspend fun updateWidgetStyle(config: WidgetStyleConfig)
  suspend fun setLowStockAlertsEnabled(enabled: Boolean) {}
  suspend fun setRequireBiometricUnlock(enabled: Boolean) {}
  suspend fun setHideMedicationNamesOnExternalSurfaces(enabled: Boolean) {}
  suspend fun setRepeatPrescriptionUrl(url: String) {}
  suspend fun setAppRegion(region: AppRegion) {}
  suspend fun setLastSeenVersionCode(versionCode: Int) {}
}

class ThemePreferencesRepository(
  private val dataStore: DataStore<Preferences>,
) : ThemePreferencesStore {

  constructor(context: Context) : this(context.applicationContext.themePreferencesDataStore)

  override val themePreferencesFlow: Flow<ThemePreferences> =
    dataStore.data
      .catch { exception ->
        if (exception is IOException) {
          emit(emptyPreferences())
        } else {
          throw exception
        }
      }
      .map { prefs ->
        val normalizedUrl =
          ExternalLinkOpener.normalizeRepeatPrescriptionUrl(
            prefs[KEY_REPEAT_PRESCRIPTION_URL].orEmpty(),
          )
        val resolvedRegion = AppRegion.fromPersistedOrDefault(prefs[APP_REGION])
        val hideMedNames = prefs[KEY_HIDE_MED_NAMES_EXTERNAL] ?: false
        val lowStockAlerts = prefs[KEY_LOW_STOCK_ALERTS_ENABLED] ?: true
        cachedRepeatPrescriptionUrl = normalizedUrl
        hasInitializedUrlCache = true
        cachedAppRegion = resolvedRegion
        hasInitializedRegionCache = true
        cachedHideMedicationNames = hideMedNames
        hasInitializedHideMedNamesCache = true
        cachedLowStockAlertsEnabled = lowStockAlerts
        hasInitializedLowStockAlertsCache = true
        ThemePreferences(
          themeMode = AppThemeMode.fromPersistedValue(prefs[KEY_THEME_MODE]),
          pureBlackOled = prefs[KEY_PURE_BLACK_OLED] ?: true,
          useDynamicColor = prefs[KEY_USE_DYNAMIC_COLOR] ?: true,
          useDyslexicFont = prefs[KEY_USE_DYSLEXIC_FONT] ?: false,
          widgetStyle =
            WidgetStyleConfig(
              shapePreset = WidgetShapePreset.fromPersistedValue(prefs[KEY_WIDGET_SHAPE_PRESET]),
              backgroundStyle =
                WidgetBackgroundStyle.fromPersistedValue(prefs[KEY_WIDGET_BACKGROUND_STYLE]),
            ),
          lowStockAlertsEnabled = lowStockAlerts,
          requireBiometricUnlock = prefs[KEY_REQUIRE_BIOMETRIC_UNLOCK] ?: false,
          hideMedicationNamesOnExternalSurfaces = hideMedNames,
          repeatPrescriptionUrl = normalizedUrl,
          appRegion = resolvedRegion,
          lastSeenVersionCode = prefs[LAST_SEEN_VERSION_CODE] ?: 0,
          loadedFromDisk = true,
        )
      }

  override val widgetStyleFlow: Flow<WidgetStyleConfig> =
    themePreferencesFlow.map { it.widgetStyle }.distinctUntilChanged()

  override suspend fun setThemeMode(mode: AppThemeMode) {
    dataStore.edit { prefs ->
      prefs[KEY_THEME_MODE] = mode.name
    }
  }

  override suspend fun setPureBlackOled(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_PURE_BLACK_OLED] = enabled
    }
  }

  override suspend fun setUseDynamicColor(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_USE_DYNAMIC_COLOR] = enabled
    }
  }

  override suspend fun setUseDyslexicFont(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_USE_DYSLEXIC_FONT] = enabled
    }
  }

  override suspend fun updateWidgetStyle(config: WidgetStyleConfig) {
    dataStore.edit { prefs ->
      prefs[KEY_WIDGET_SHAPE_PRESET] = config.shapePreset.name
      prefs[KEY_WIDGET_BACKGROUND_STYLE] = config.backgroundStyle.name
    }
  }

  override suspend fun setLowStockAlertsEnabled(enabled: Boolean) {
    cachedLowStockAlertsEnabled = enabled
    hasInitializedLowStockAlertsCache = true
    dataStore.edit { prefs ->
      prefs[KEY_LOW_STOCK_ALERTS_ENABLED] = enabled
    }
  }

  override suspend fun setRequireBiometricUnlock(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_REQUIRE_BIOMETRIC_UNLOCK] = enabled
    }
  }

  override suspend fun setHideMedicationNamesOnExternalSurfaces(enabled: Boolean) {
    cachedHideMedicationNames = enabled
    hasInitializedHideMedNamesCache = true
    dataStore.edit { prefs ->
      prefs[KEY_HIDE_MED_NAMES_EXTERNAL] = enabled
    }
  }

  override suspend fun setRepeatPrescriptionUrl(url: String) {
    val normalized = ExternalLinkOpener.normalizeRepeatPrescriptionUrl(url)
    cachedRepeatPrescriptionUrl = normalized
    hasInitializedUrlCache = true
    dataStore.edit { prefs ->
      prefs[KEY_REPEAT_PRESCRIPTION_URL] = normalized
    }
  }

  override suspend fun setAppRegion(region: AppRegion) {
    cachedAppRegion = region
    hasInitializedRegionCache = true
    dataStore.edit { prefs ->
      prefs[APP_REGION] = region.name
    }
  }

  override suspend fun setLastSeenVersionCode(versionCode: Int) {
    dataStore.edit { prefs ->
      prefs[LAST_SEEN_VERSION_CODE] = versionCode
    }
  }

  companion object {
    val KEY_THEME_MODE = stringPreferencesKey("app_theme_mode")
    val KEY_PURE_BLACK_OLED = booleanPreferencesKey("pure_black_oled")
    val KEY_USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
    val KEY_USE_DYSLEXIC_FONT = booleanPreferencesKey("use_dyslexic_font")
    val KEY_WIDGET_SHAPE_PRESET = stringPreferencesKey("widget_shape_preset")
    val KEY_WIDGET_BACKGROUND_STYLE = stringPreferencesKey("widget_background_style")
    val KEY_LOW_STOCK_ALERTS_ENABLED = booleanPreferencesKey("low_stock_alerts_enabled")
    val KEY_REQUIRE_BIOMETRIC_UNLOCK = booleanPreferencesKey("require_biometric_unlock")
    val KEY_HIDE_MED_NAMES_EXTERNAL =
      booleanPreferencesKey("hide_medication_names_on_external_surfaces")
    val KEY_REPEAT_PRESCRIPTION_URL = stringPreferencesKey("repeat_prescription_url")
    val APP_REGION = stringPreferencesKey("APP_REGION")
    val LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")

    @Volatile
    private var cachedRepeatPrescriptionUrl: String = ""

    @Volatile
    private var hasInitializedUrlCache: Boolean = false

    @Volatile
    private var cachedAppRegion: AppRegion = AppRegion.defaultFromLocale()

    @Volatile
    private var hasInitializedRegionCache: Boolean = false

    @Volatile
    private var cachedHideMedicationNames: Boolean = false

    @Volatile
    private var hasInitializedHideMedNamesCache: Boolean = false

    @Volatile
    private var cachedLowStockAlertsEnabled: Boolean = true

    @Volatile
    private var hasInitializedLowStockAlertsCache: Boolean = false

    suspend fun readCurrentPreferences(context: Context): ThemePreferences =
      ThemePreferencesRepository(context).themePreferencesFlow.first()

    fun peekOrReadLowStockAlertsEnabled(context: Context): Boolean {
      if (hasInitializedLowStockAlertsCache) return cachedLowStockAlertsEnabled
      return runCatching {
        runBlocking(Dispatchers.IO) {
          readCurrentPreferences(context.applicationContext).lowStockAlertsEnabled
        }
      }.getOrDefault(true)
    }

    fun peekOrReadHideMedicationNames(context: Context): Boolean {
      if (hasInitializedHideMedNamesCache) return cachedHideMedicationNames
      return runCatching {
        runBlocking(Dispatchers.IO) {
          readCurrentPreferences(context.applicationContext).hideMedicationNamesOnExternalSurfaces
        }
      }.getOrDefault(false)
    }

    fun peekOrReadRepeatPrescriptionUrl(context: Context): String {
      if (hasInitializedUrlCache) return cachedRepeatPrescriptionUrl
      return runCatching {
        runBlocking(Dispatchers.IO) {
          readCurrentPreferences(context.applicationContext).repeatPrescriptionUrl
        }
      }.getOrDefault("")
    }

    fun peekOrReadAppRegion(context: Context): AppRegion {
      if (hasInitializedRegionCache) return cachedAppRegion
      return runCatching {
        runBlocking(Dispatchers.IO) {
          readCurrentPreferences(context.applicationContext).appRegion
        }
      }.getOrDefault(AppRegion.defaultFromLocale())
    }
  }
}
