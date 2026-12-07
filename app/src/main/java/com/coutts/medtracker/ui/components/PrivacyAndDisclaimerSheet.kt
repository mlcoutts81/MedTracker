@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.coutts.medtracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.AppConstants
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.theme.ExpressiveShapeTokens
import com.coutts.medtracker.ui.theme.GoogleSansFlexFamily
import com.coutts.medtracker.ui.util.ExternalLinkOpener
import com.coutts.medtracker.ui.util.rememberPixelHaptics

/**
 * Material 3 Expressive Privacy Policy & Medical Disclaimer ModalBottomSheet compliant with
 * Google Play Health Apps & Data Safety requirements while remaining 100% offline.
 */
@Composable
fun PrivacyAndDisclaimerSheet(
  onDismiss: () -> Unit,
  onViewOnlinePrivacyPolicyClick: (() -> Unit)? = null,
) {
  val context = LocalContext.current
  val haptics = rememberPixelHaptics()
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = ExpressiveShapeTokens.ModalSheetTopShape,
    sheetMaxWidth = 640.dp,
  ) {
    PrivacyAndDisclaimerSheetContent(
      onViewOnlinePrivacyPolicyClick = {
        if (onViewOnlinePrivacyPolicyClick != null) {
          onViewOnlinePrivacyPolicyClick()
        } else {
          ExternalLinkOpener.openExternalUrlSafe(
            context = context,
            url = AppConstants.PRIVACY_POLICY_URL,
            clipboardLabel = "${AppFlavorConfig.appName} Privacy Policy",
            haptics = haptics,
          )
        }
      },
      onDismiss = onDismiss,
    )
  }
}

@Composable
fun PrivacyAndDisclaimerSheetContent(
  onViewOnlinePrivacyPolicyClick: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      ExpressivePolygonIconBadge(
        icon = Icons.Rounded.Shield,
        polygon = MaterialShapes.Sunny,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        badgeSize = 52.dp,
        iconSize = 26.dp,
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = AppFlavorConfig.privacyAndDisclaimerTitle,
          style = MaterialTheme.typography.headlineSmall,
          fontFamily = GoogleSansFlexFamily,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.semantics { heading() },
        )
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
          Text(
            text = "ZERO NETWORK PERMISSIONS • 100% LOCAL",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }
    }

    // Section 1 — 100% On-Device Privacy Summary
    Surface(
      shape = ExpressiveShapeTokens.NestedCardShape,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Text(
            text = "100% On-Device Privacy Summary",
            style = MaterialTheme.typography.titleMedium,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
          )
        }

        Text(
          text =
            if (AppFlavorConfig.isSupplementFlavor) {
              "SuppleTrack strictly omits android.permission.INTERNET and android.permission.CAMERA. " +
                "All supplement routines, container supply counts, and serving logs are stored exclusively in " +
                "a local SQLite database on your device."
            } else {
              "MedTracker strictly omits android.permission.INTERNET and android.permission.CAMERA. " +
                "All medication schedules, stock counts, and adherence logs are stored exclusively in " +
                "a local SQLite database on your device."
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text(
          text =
            when {
              AppFlavorConfig.isSupplementFlavor ->
                "Supplement tub and bottle label scans run 100% locally via bundled on-device Google ML Kit " +
                  "Text Recognition, and temporary capture files are deleted immediately after parsing. " +
                  "Zero personal or routine data is ever transmitted to or shared with the developer or third parties."
              AppFlavorConfig.hasOcrScanner ->
                "Prescription slip and box label scans run 100% locally via bundled on-device Google ML Kit " +
                  "Text Recognition, and temporary capture files are deleted immediately after parsing. " +
                  "Zero personal or health data is ever transmitted to or shared with the developer or third parties."
              else ->
                "This pure open-source FOSS build contains zero proprietary libraries and zero native binary blobs. " +
                  "Zero personal or health data is ever transmitted to or shared with the developer or third parties."
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        ExpressiveMorphOutlinedButton(
          onClick = onViewOnlinePrivacyPolicyClick,
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(top = 4.dp)
              .heightIn(min = 48.dp)
              .semantics {
                contentDescription =
                  "View Online Privacy Policy — opens ${AppConstants.PRIVACY_POLICY_URL} in default browser"
              },
        ) {
          Text(
            text = "View Online Privacy Policy",
            style = MaterialTheme.typography.labelLarge,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    // Section 2 — Medical Disclaimer
    Surface(
      shape = ExpressiveShapeTokens.NestedCardShape,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.HealthAndSafety,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(22.dp),
          )
          Text(
            text = AppFlavorConfig.disclaimerTitle,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
          )
        }

        Text(
          text = AppConstants.MEDICAL_DISCLAIMER_TEXT,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(modifier = Modifier.height(2.dp))

    ExpressiveMorphButton(
      onClick = onDismiss,
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp)
          .semantics { contentDescription = "Close ${AppFlavorConfig.privacyAndDisclaimerTitle}" },
    ) {
      Text(
        text = "Done",
        style = MaterialTheme.typography.labelLarge,
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}
