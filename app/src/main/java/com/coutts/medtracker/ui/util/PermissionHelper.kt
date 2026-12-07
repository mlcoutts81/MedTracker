package com.coutts.medtracker.ui.util

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Crash-proof runtime permission & Android system Settings Intent helper.
 *
 * Guarantees that tapping any Notification, Exact Alarm, or Live Update permission action
 * NEVER throws [android.content.ActivityNotFoundException], [SecurityException],
 * [IllegalArgumentException], [IllegalStateException], or [android.util.AndroidRuntimeException]
 * across stock Pixel Android 14–17+, sideloaded Restricted Settings APKs, and custom OEM ROMs.
 */
object PermissionHelper {

  const val MANUAL_PERMISSION_FALLBACK_TOAST =
    "Please enable Notifications and Alarms & reminders in App Info"

  fun findActivity(context: Context): Activity? {
    return generateSequence(context) { current ->
      (current as? ContextWrapper)?.baseContext
    }.filterIsInstance<Activity>().firstOrNull()
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }
        .getOrDefault(true)
    }
  }

  fun canScheduleExactAlarmsSafe(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
    return runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
  }

  fun shouldShowPostNotificationsRationale(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    val activity = findActivity(context) ?: return false
    return runCatching {
      ActivityCompat.shouldShowRequestPermissionRationale(
        activity,
        Manifest.permission.POST_NOTIFICATIONS,
      )
    }.getOrDefault(false)
  }

  /**
   * Builds [Settings.ACTION_APP_NOTIFICATION_SETTINGS] strictly using [Settings.EXTRA_APP_PACKAGE]
   * and NEVER setting `intent.data = Uri.parse("package:...")` (which causes
   * `ActivityNotFoundException` because `ACTION_APP_NOTIFICATION_SETTINGS` rejects `package:` URIs).
   */
  fun buildNotificationSettingsIntent(
    packageName: String,
    isActivityContext: Boolean,
  ): Intent {
    return Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
      putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
      if (!isActivityContext) {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }
  }

  fun buildLiveUpdatePromotionSettingsIntent(
    packageName: String,
    isActivityContext: Boolean,
  ): Intent {
    return Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
      putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
      if (!isActivityContext) {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }
  }

  fun buildExactAlarmSettingsIntent(
    packageName: String,
    includePackageUri: Boolean,
    isActivityContext: Boolean,
  ): Intent {
    return Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
      if (includePackageUri) {
        data = Uri.fromParts("package", packageName, null)
      }
      if (!isActivityContext) {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }
  }

  fun buildAppDetailsSettingsIntent(
    packageName: String,
    isActivityContext: Boolean,
  ): Intent {
    return Intent(
      Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
      Uri.fromParts("package", packageName, null),
    ).apply {
      if (!isActivityContext) {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }
  }

  fun buildGeneralSettingsIntent(isActivityContext: Boolean): Intent {
    return Intent(Settings.ACTION_SETTINGS).apply {
      if (!isActivityContext) {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }
  }

  fun startActivitySafe(
    context: Context,
    intent: Intent,
  ): Result<Unit> {
    val activity = findActivity(context)
    val targetContext: Context = activity ?: context
    val safeIntent =
      Intent(intent).apply {
        if (activity == null) {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      }
    return runCatching {
      targetContext.startActivity(safeIntent)
    }
  }

  fun openAppDetailsSettingsSafe(context: Context) {
    val isActivity = findActivity(context) != null
    val appDetailsIntent = buildAppDetailsSettingsIntent(context.packageName, isActivity)
    startActivitySafe(context, appDetailsIntent).onFailure {
      val rootSettingsIntent = buildGeneralSettingsIntent(isActivity)
      startActivitySafe(context, rootSettingsIntent)
      runCatching {
        Toast.makeText(
          context.applicationContext,
          MANUAL_PERMISSION_FALLBACK_TOAST,
          Toast.LENGTH_LONG,
        ).show()
      }
    }
  }

  fun openNotificationSettingsSafe(context: Context) {
    val isActivity = findActivity(context) != null
    val notifIntent = buildNotificationSettingsIntent(context.packageName, isActivity)
    startActivitySafe(context, notifIntent).onFailure {
      openAppDetailsSettingsSafe(context)
    }
  }

  fun openLiveUpdatePromotionSettingsSafe(context: Context) {
    val isActivity = findActivity(context) != null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
      val promotionIntent = buildLiveUpdatePromotionSettingsIntent(context.packageName, isActivity)
      startActivitySafe(context, promotionIntent).onFailure {
        openNotificationSettingsSafe(context)
      }
    } else {
      openNotificationSettingsSafe(context)
    }
  }

  fun openExactAlarmSettingsSafe(
    context: Context,
    onAlreadyGranted: (() -> Unit)? = null,
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || canScheduleExactAlarmsSafe(context)) {
      onAlreadyGranted?.invoke()
      return
    }
    val isActivity = findActivity(context) != null
    // 1) Try ACTION_REQUEST_SCHEDULE_EXACT_ALARM with package URI
    val withPackageUri =
      buildExactAlarmSettingsIntent(
        packageName = context.packageName,
        includePackageUri = true,
        isActivityContext = isActivity,
      )
    if (startActivitySafe(context, withPackageUri).isSuccess) return

    // 2) Fallback: Try ACTION_REQUEST_SCHEDULE_EXACT_ALARM without data URI
    val withoutUri =
      buildExactAlarmSettingsIntent(
        packageName = context.packageName,
        includePackageUri = false,
        isActivityContext = isActivity,
      )
    if (startActivitySafe(context, withoutUri).isSuccess) return

    // 3) Fallback: App Info details -> 4) General Settings + Toast
    openAppDetailsSettingsSafe(context)
  }
}
