package com.coutts.medtracker.ui.security

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.theme.GoogleSansFlexFamily

object BiometricLockHelper {
  /** Re-lock threshold after leaving MedTracker in the background (2 minutes). */
  const val BACKGROUND_RELOCK_TIMEOUT_MS: Long = 2 * 60_000L

  const val ALLOWED_AUTHENTICATORS: Int =
    BiometricManager.Authenticators.BIOMETRIC_STRONG or
      BiometricManager.Authenticators.DEVICE_CREDENTIAL

  fun shouldLockOnColdStart(requireBiometricUnlock: Boolean): Boolean = requireBiometricUnlock

  fun shouldRelockAfterBackground(
    requireBiometricUnlock: Boolean,
    backgroundedAtElapsedMs: Long?,
    nowElapsedMs: Long,
    timeoutMs: Long = BACKGROUND_RELOCK_TIMEOUT_MS,
  ): Boolean {
    if (!requireBiometricUnlock || backgroundedAtElapsedMs == null || backgroundedAtElapsedMs < 0L) {
      return false
    }
    val elapsedInBackground = nowElapsedMs - backgroundedAtElapsedMs
    return elapsedInBackground > timeoutMs
  }

  fun canAuthenticate(context: Context): Boolean {
    return BiometricManager.from(context).canAuthenticate(ALLOWED_AUTHENTICATORS) ==
      BiometricManager.BIOMETRIC_SUCCESS
  }

  fun launchBiometricPrompt(
    activity: FragmentActivity,
    onUnlockSuccess: () -> Unit,
    onErrorOrCancel: (String?) -> Unit = {},
  ) {
    val executor = ContextCompat.getMainExecutor(activity)
    val biometricPrompt =
      BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
          override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            super.onAuthenticationSucceeded(result)
            activity.window?.decorView?.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            onUnlockSuccess()
          }

          override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            super.onAuthenticationError(errorCode, errString)
            val isUserDismissal =
              errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                errorCode == BiometricPrompt.ERROR_CANCELED
            onErrorOrCancel(if (isUserDismissal) null else errString.toString())
          }
        },
      )

    // Note: Do NOT set negativeButtonText when DEVICE_CREDENTIAL is included in allowedAuthenticators.
    val promptInfo =
      BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock ${AppFlavorConfig.appName}")
        .setSubtitle("Verify with Face Unlock, Fingerprint, or screen lock")
        .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
        .setConfirmationRequired(false)
        .build()

    runCatching {
      biometricPrompt.authenticate(promptInfo)
    }.onFailure { error ->
      onErrorOrCancel(error.localizedMessage ?: "Unable to open biometric prompt.")
    }
  }
}

@Composable
fun BiometricLockShield(
  canAuthenticateWithDevice: Boolean,
  errorMessage: String?,
  onUnlockClick: () -> Unit,
  onOpenSecuritySettingsClick: () -> Unit,
  onBypassWhenNoDeviceCredential: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .systemBarsPadding()
        .padding(horizontal = 24.dp, vertical = 16.dp),
    contentAlignment = Alignment.Center,
  ) {
    ElevatedCard(
      shape = RoundedCornerShape(28.dp),
      colors =
        CardDefaults.elevatedCardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
      modifier =
        Modifier
          .widthIn(max = 440.dp)
          .fillMaxWidth(),
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.size(72.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Lock,
              contentDescription = null,
              modifier = Modifier.size(34.dp),
            )
          }
        }

        Text(
          text = "${AppFlavorConfig.appName} Locked",
          style = MaterialTheme.typography.headlineSmall,
          fontFamily = GoogleSansFlexFamily,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Center,
          modifier = Modifier.semantics { heading() },
        )

        Text(
          text =
            if (canAuthenticateWithDevice) {
              "Verify with Face Unlock, Fingerprint, or your device PIN to view your ${AppFlavorConfig.itemSingular} schedule and ${AppFlavorConfig.doseSingular} history."
            } else {
              "No screen lock or biometric is currently set up on this phone. Add a device screen lock in Settings to keep ${AppFlavorConfig.appName} protected."
            },
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        if (!errorMessage.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = errorMessage,
              style = MaterialTheme.typography.bodyMedium,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
          }
        }

        Spacer(modifier = Modifier.height(4.dp))

        if (canAuthenticateWithDevice) {
          Button(
            onClick = onUnlockClick,
            shape = CircleShape,
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .semantics {
                  contentDescription = "Unlock ${AppFlavorConfig.appName} with biometric or screen lock"
                },
          ) {
            Icon(
              imageVector = Icons.Rounded.Fingerprint,
              contentDescription = null,
              modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Unlock ${AppFlavorConfig.appName}",
              style = MaterialTheme.typography.labelLarge,
              fontFamily = GoogleSansFlexFamily,
              fontWeight = FontWeight.Bold,
            )
          }
        } else {
          OutlinedButton(
            onClick = onOpenSecuritySettingsClick,
            shape = CircleShape,
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .semantics { contentDescription = "Open Android Security Settings" },
          ) {
            Text("Open Security Settings", style = MaterialTheme.typography.labelLarge)
          }

          Button(
            onClick = onBypassWhenNoDeviceCredential,
            shape = CircleShape,
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .semantics { contentDescription = "Continue to ${AppFlavorConfig.appName}" },
          ) {
            Text("Continue to ${AppFlavorConfig.appName}", style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }
  }
}

fun openDeviceSecuritySettings(context: Context) {
  val isActivity = com.coutts.medtracker.ui.util.PermissionHelper.findActivity(context) != null
  val enrollIntent =
    Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
      putExtra(
        Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
        BiometricLockHelper.ALLOWED_AUTHENTICATORS,
      )
      if (!isActivity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  com.coutts.medtracker.ui.util.PermissionHelper.startActivitySafe(context, enrollIntent).onFailure {
    val securityIntent =
      Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
        if (!isActivity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    com.coutts.medtracker.ui.util.PermissionHelper.startActivitySafe(context, securityIntent).onFailure {
      com.coutts.medtracker.ui.util.PermissionHelper.startActivitySafe(
        context,
        com.coutts.medtracker.ui.util.PermissionHelper.buildGeneralSettingsIntent(isActivity),
      )
    }
  }
}
