package com.coutts.medtracker.ui.icons

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.ui.graphics.vector.ImageVector

object AppIcons {
  val Today: ImageVector
    get() = Icons.Rounded.Today

  val Pill: ImageVector
    get() = Icons.Rounded.Medication

  val Backup: ImageVector
    get() = Icons.Rounded.Download

  val Add: ImageVector
    get() = Icons.Rounded.Add

  val Remove: ImageVector
    get() = Icons.Rounded.Remove

  val Check: ImageVector
    get() = Icons.Rounded.Check

  val Snooze: ImageVector
    get() = Icons.Rounded.Schedule

  val Edit: ImageVector
    get() = Icons.Rounded.Edit

  val Delete: ImageVector
    get() = Icons.Rounded.DeleteOutline

  val ShieldPrivacy: ImageVector
    get() = Icons.Rounded.VerifiedUser

  val Warning: ImageVector
    get() = Icons.Rounded.WarningAmber

  val Notifications: ImageVector
    get() = Icons.Rounded.NotificationsActive
}
