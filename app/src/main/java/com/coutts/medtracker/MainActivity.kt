package com.coutts.medtracker

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.coutts.medtracker.ui.MedTrackerApp
import com.coutts.medtracker.ui.MedTrackerViewModel
import com.coutts.medtracker.ui.components.MedTrackerContainedLoadingIndicator
import com.coutts.medtracker.ui.components.rememberDebouncedLoadingVisibility
import com.coutts.medtracker.ui.security.BiometricLockHelper
import com.coutts.medtracker.ui.security.BiometricLockShield
import com.coutts.medtracker.ui.security.openDeviceSecuritySettings
import com.coutts.medtracker.ui.theme.MedTrackerTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
class MainActivity : FragmentActivity() {
  private val pendingRestockMedicationId = mutableStateOf<Long?>(null)
  private val pendingPrnWarningMedicationId = mutableStateOf<Long?>(null)
  private val pendingOpenOcrScanner = mutableStateOf(false)

  private val hasResolvedInitialLockPref = mutableStateOf(false)
  private val isUnlockedInSession = mutableStateOf(false)
  private val promptRequestToken = mutableIntStateOf(0)
  private val biometricErrorMessage = mutableStateOf<String?>(null)
  private var lastBackgroundedElapsedMs: Long = NO_TIMESTAMP
  private var latestRequireBiometricUnlock: Boolean = false
  private var isSystemPickerInFlight: Boolean = false

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (savedInstanceState != null) {
      hasResolvedInitialLockPref.value =
        savedInstanceState.getBoolean(KEY_HAS_RESOLVED_INITIAL_LOCK, false)
      isUnlockedInSession.value =
        savedInstanceState.getBoolean(KEY_IS_UNLOCKED_IN_SESSION, false)
      lastBackgroundedElapsedMs =
        savedInstanceState.getLong(KEY_LAST_BACKGROUNDED_ELAPSED_MS, NO_TIMESTAMP)
      isSystemPickerInFlight =
        savedInstanceState.getBoolean(KEY_IS_SYSTEM_PICKER_IN_FLIGHT, false)
    }

    consumeDeepLinkExtras(intent)

    val appContainer = (application as MedTrackerApplication).container
    lifecycleScope.launch {
      appContainer.repository.syncDynamicShortcuts()
      appContainer.repository.syncActiveLiveUpdates()
    }

    lifecycleScope.launch {
      appContainer.themePreferencesRepository.themePreferencesFlow.collect { prefs ->
        latestRequireBiometricUnlock = prefs.requireBiometricUnlock
        if (!hasResolvedInitialLockPref.value) {
          hasResolvedInitialLockPref.value = true
          if (
            BiometricLockHelper.shouldLockOnColdStart(prefs.requireBiometricUnlock) &&
              BiometricLockHelper.canAuthenticate(this@MainActivity)
          ) {
            isUnlockedInSession.value = false
            promptRequestToken.intValue += 1
          } else {
            isUnlockedInSession.value = true
          }
        } else if (!prefs.requireBiometricUnlock) {
          isUnlockedInSession.value = true
          biometricErrorMessage.value = null
        }
      }
    }

    enableEdgeToEdge()
    setContent {
      val windowSizeClass = calculateWindowSizeClass(this@MainActivity)
      val medTrackerViewModel: MedTrackerViewModel =
        viewModel(factory = MedTrackerViewModel.factory(appContainer))
      val uiState by medTrackerViewModel.uiState.collectAsStateWithLifecycle()

      val triggerUnlockPrompt = {
        biometricErrorMessage.value = null
        BiometricLockHelper.launchBiometricPrompt(
          activity = this@MainActivity,
          onUnlockSuccess = {
            biometricErrorMessage.value = null
            isUnlockedInSession.value = true
          },
          onErrorOrCancel = { message ->
            biometricErrorMessage.value = message
          },
        )
      }

      MedTrackerTheme(
        themeMode = uiState.themePreferences.themeMode,
        pureBlackOled = uiState.themePreferences.pureBlackOled,
        dynamicColor = uiState.themePreferences.useDynamicColor,
        useDyslexicFont = uiState.themePreferences.useDyslexicFont,
      ) {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          when {
            !hasResolvedInitialLockPref.value -> {
              val showGateLoader =
                rememberDebouncedLoadingVisibility(!hasResolvedInitialLockPref.value)
              Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
              ) {
                if (showGateLoader) {
                  MedTrackerContainedLoadingIndicator(
                    accessibilityLabel = "Preparing MedTracker",
                  )
                }
              }
            }
            uiState.themePreferences.requireBiometricUnlock && !isUnlockedInSession.value -> {
              val canAuth = BiometricLockHelper.canAuthenticate(this@MainActivity)
              LaunchedEffect(promptRequestToken.intValue) {
                if (promptRequestToken.intValue > 0 && canAuth) {
                  triggerUnlockPrompt()
                }
              }
              BiometricLockShield(
                canAuthenticateWithDevice = canAuth,
                errorMessage = biometricErrorMessage.value,
                onUnlockClick = triggerUnlockPrompt,
                onOpenSecuritySettingsClick = {
                  openDeviceSecuritySettings(this@MainActivity)
                },
                onBypassWhenNoDeviceCredential = {
                  isUnlockedInSession.value = true
                },
              )
            }
            else -> {
              MedTrackerApp(
                viewModel = medTrackerViewModel,
                windowWidthSizeClass = windowSizeClass.widthSizeClass,
                pendingRestockMedicationId = pendingRestockMedicationId.value,
                onPendingRestockHandled = { pendingRestockMedicationId.value = null },
                pendingPrnWarningMedicationId = pendingPrnWarningMedicationId.value,
                onPendingPrnWarningHandled = { pendingPrnWarningMedicationId.value = null },
                pendingOpenOcrScanner = pendingOpenOcrScanner.value,
                onPendingOpenOcrScannerHandled = { pendingOpenOcrScanner.value = false },
                onSystemPickerActiveChange = { active -> isSystemPickerInFlight = active },
              )
            }
          }
        }
      }
    }
  }

  override fun onStart() {
    super.onStart()
    if (isSystemPickerInFlight) {
      isSystemPickerInFlight = false
      lastBackgroundedElapsedMs = NO_TIMESTAMP
      return
    }
    if (hasResolvedInitialLockPref.value && lastBackgroundedElapsedMs != NO_TIMESTAMP) {
      val nowElapsed = SystemClock.elapsedRealtime()
      val shouldRelock =
        BiometricLockHelper.shouldRelockAfterBackground(
          requireBiometricUnlock = latestRequireBiometricUnlock,
          backgroundedAtElapsedMs = lastBackgroundedElapsedMs,
          nowElapsedMs = nowElapsed,
        )
      lastBackgroundedElapsedMs = NO_TIMESTAMP
      if (shouldRelock && BiometricLockHelper.canAuthenticate(this)) {
        biometricErrorMessage.value = null
        isUnlockedInSession.value = false
        promptRequestToken.intValue += 1
      }
    }
  }

  override fun onStop() {
    super.onStop()
    if (!isChangingConfigurations) {
      lastBackgroundedElapsedMs = SystemClock.elapsedRealtime()
    }
  }

  override fun onSaveInstanceState(outState: Bundle) {
    super.onSaveInstanceState(outState)
    outState.putBoolean(KEY_HAS_RESOLVED_INITIAL_LOCK, hasResolvedInitialLockPref.value)
    outState.putBoolean(KEY_IS_UNLOCKED_IN_SESSION, isUnlockedInSession.value)
    outState.putLong(KEY_LAST_BACKGROUNDED_ELAPSED_MS, lastBackgroundedElapsedMs)
    outState.putBoolean(KEY_IS_SYSTEM_PICKER_IN_FLIGHT, isSystemPickerInFlight)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    consumeDeepLinkExtras(intent)
  }

  private fun consumeDeepLinkExtras(incoming: Intent?) {
    if (incoming == null) return
    val restockMedId = incoming.getLongExtra(EXTRA_OPEN_RESTOCK_MED_ID, -1L)
    if (restockMedId > 0L) {
      pendingRestockMedicationId.value = restockMedId
      incoming.removeExtra(EXTRA_OPEN_RESTOCK_MED_ID)
    }

    val prnWarningMedId = incoming.getLongExtra(EXTRA_PRN_WARNING_MED_ID, -1L)
    if (prnWarningMedId > 0L) {
      pendingPrnWarningMedicationId.value = prnWarningMedId
      incoming.removeExtra(EXTRA_PRN_WARNING_MED_ID)
    }

    val openScanner =
      incoming.action == ACTION_OPEN_OCR_SCANNER ||
        incoming.getBooleanExtra(EXTRA_OPEN_OCR_SCANNER, false)
    if (openScanner) {
      pendingOpenOcrScanner.value = true
      incoming.removeExtra(EXTRA_OPEN_OCR_SCANNER)
      if (incoming.action == ACTION_OPEN_OCR_SCANNER) {
        incoming.action = Intent.ACTION_MAIN
      }
    }
  }

  companion object {
    val ACTION_OPEN_OCR_SCANNER: String = "${BuildConfig.APPLICATION_ID}.ACTION_OPEN_OCR_SCANNER"
    const val EXTRA_OPEN_RESTOCK_MED_ID = "EXTRA_OPEN_RESTOCK_MED_ID"
    const val EXTRA_PRN_WARNING_MED_ID = "EXTRA_PRN_WARNING_MED_ID"
    const val EXTRA_OPEN_OCR_SCANNER = "EXTRA_OPEN_OCR_SCANNER"

    private const val NO_TIMESTAMP = -1L
    private const val KEY_HAS_RESOLVED_INITIAL_LOCK = "has_resolved_initial_lock"
    private const val KEY_IS_UNLOCKED_IN_SESSION = "is_unlocked_in_session"
    private const val KEY_LAST_BACKGROUNDED_ELAPSED_MS = "last_backgrounded_elapsed_ms"
    private const val KEY_IS_SYSTEM_PICKER_IN_FLIGHT = "is_system_picker_in_flight"
  }
}
