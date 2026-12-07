package com.coutts.medtracker.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.coutts.medtracker.MedTrackerApplication
import com.coutts.medtracker.ui.settings.ThemePreferences
import com.coutts.medtracker.ui.settings.ThemePreferencesRepository
import com.coutts.medtracker.ui.settings.WidgetCustomizationScreen
import com.coutts.medtracker.ui.theme.MedTrackerTheme
import kotlinx.coroutines.launch

/**
 * Android Launcher Widget Configuration & Reconfiguration Activity (`android:configure`)
 * invoked when placing or long-press reconfiguring [MedTrackerWidget] on the Pixel home screen.
 */
class MedTrackerWidgetConfigActivity : ComponentActivity() {

  private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    appWidgetId =
      intent?.getIntExtra(
        AppWidgetManager.EXTRA_APPWIDGET_ID,
        AppWidgetManager.INVALID_APPWIDGET_ID,
      ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

    // Default result is CANCELED if the user backs out without saving
    val canceledIntent =
      Intent().apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
      }
    setResult(Activity.RESULT_CANCELED, canceledIntent)

    val prefsStore =
      (application as? MedTrackerApplication)?.container?.themePreferencesRepository
        ?: ThemePreferencesRepository(applicationContext)

    enableEdgeToEdge()
    setContent {
      val themePrefs by
        prefsStore.themePreferencesFlow.collectAsStateWithLifecycle(
          initialValue = ThemePreferences(),
        )

      MedTrackerTheme(
        themeMode = themePrefs.themeMode,
        pureBlackOled = themePrefs.pureBlackOled,
      ) {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          WidgetCustomizationScreen(
            initialConfig = themePrefs.widgetStyle,
            appThemeMode = themePrefs.themeMode,
            targetAppWidgetId = appWidgetId,
            onSave = { updatedConfig ->
              lifecycleScope.launch {
                applyWidgetStyleToAllInstances(
                  context = applicationContext,
                  preset = updatedConfig.shapePreset,
                  bgStyle = updatedConfig.backgroundStyle,
                  extraAppWidgetId = appWidgetId,
                )
                val resultIntent =
                  Intent().apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                  }
                setResult(Activity.RESULT_OK, resultIntent)
                finish()
              }
            },
            onCancel = { finish() },
          )
        }
      }
    }
  }
}
