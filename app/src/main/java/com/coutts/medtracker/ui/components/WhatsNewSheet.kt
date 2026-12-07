@file:OptIn(ExperimentalMaterial3Api::class)

package com.coutts.medtracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.AppConstants
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.theme.ExpressiveShapeTokens
import com.coutts.medtracker.ui.theme.GoogleSansFlexFamily
import com.coutts.medtracker.ui.util.rememberPixelHaptics

/**
 * First-party Pixel-style Material 3 Expressive "What's New / Welcome" ModalBottomSheet.
 */
@Composable
fun WhatsNewSheet(
  isFirstInstall: Boolean,
  onDismissAndMarkSeen: () -> Unit,
  onSetRepeatPrescriptionUrlClick: (() -> Unit)? = null,
  releaseEntry: ReleaseNoteEntry =
    ReleaseChangelog.entryForVersion(
      versionName = BuildConfig.VERSION_NAME,
      versionCode = BuildConfig.VERSION_CODE,
    ),
) {
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

  ModalBottomSheet(
    onDismissRequest = onDismissAndMarkSeen,
    sheetState = sheetState,
    shape = ExpressiveShapeTokens.ModalSheetTopShape,
    sheetMaxWidth = 640.dp,
  ) {
    WhatsNewSheetContent(
      isFirstInstall = isFirstInstall,
      releaseEntry = releaseEntry,
      onDismissAndMarkSeen = onDismissAndMarkSeen,
      onSetRepeatPrescriptionUrlClick = onSetRepeatPrescriptionUrlClick,
    )
  }
}

@Composable
fun WhatsNewSheetContent(
  isFirstInstall: Boolean,
  onDismissAndMarkSeen: () -> Unit,
  onSetRepeatPrescriptionUrlClick: (() -> Unit)? = null,
  releaseEntry: ReleaseNoteEntry =
    ReleaseChangelog.entryForVersion(
      versionName = BuildConfig.VERSION_NAME,
      versionCode = BuildConfig.VERSION_CODE,
    ),
  modifier: Modifier = Modifier,
) {
  val haptics = rememberPixelHaptics()
  val isPureBlackOled = MaterialTheme.colorScheme.background == Color.Black
  val items =
    ReleaseChangelog.highlightsForPresentation(
      isFirstInstall = isFirstInstall,
      entry = releaseEntry,
    )

  val badgeLabel =
    if (isFirstInstall) {
      "WELCOME • v${releaseEntry.versionName}"
    } else {
      "NEW IN v${releaseEntry.versionName}"
    }
  val headlineText =
    if (isFirstInstall) {
      "Welcome to ${AppFlavorConfig.appName}"
    } else {
      "What's new in ${AppFlavorConfig.appName}"
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 22.dp)
        .padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border =
          if (isPureBlackOled) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
          } else {
            null
          },
      ) {
        Text(
          text = badgeLabel,
          style = MaterialTheme.typography.labelMedium,
          fontFamily = GoogleSansFlexFamily,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
      }

      Text(
        text = headlineText,
        style = MaterialTheme.typography.headlineSmall,
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { heading() },
      )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      items.forEachIndexed { index, item ->
        WhatsNewFeatureRow(
          item = item,
          rowIndex = index,
          isPureBlackOled = isPureBlackOled,
            onQuickActionClick =
              if (
                AppFlavorConfig.showPharmacyRepeatPortal &&
                  item.quickAction == ChangelogQuickAction.SET_REPEAT_PRESCRIPTION_URL &&
                  onSetRepeatPrescriptionUrlClick != null
              ) {
              {
                haptics.contextClick()
                onSetRepeatPrescriptionUrlClick()
              }
            } else {
              null
            },
        )
      }
    }

    if (isFirstInstall) {
      Surface(
        shape = ExpressiveShapeTokens.NestedInnerItemShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border =
          BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
          ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Rounded.HealthAndSafety,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.padding(top = 2.dp).size(20.dp),
          )
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = AppFlavorConfig.disclaimerTitle,
              style = MaterialTheme.typography.labelLarge,
              fontFamily = GoogleSansFlexFamily,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = AppConstants.FIRST_INSTALL_DISCLAIMER_SUMMARY,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(4.dp))

    ExpressiveMorphButton(
      onClick = {
        haptics.confirmDoseTaken()
        onDismissAndMarkSeen()
      },
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp)
          .semantics {
            contentDescription = "Got it — dismiss What's New in v${releaseEntry.versionName}"
          },
    ) {
      Text(
        text = "Got it",
        style = MaterialTheme.typography.labelLarge,
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun WhatsNewFeatureRow(
  item: ChangelogItem,
  rowIndex: Int,
  isPureBlackOled: Boolean,
  onQuickActionClick: (() -> Unit)?,
) {
  Surface(
    shape = ExpressiveShapeTokens.NestedCardShape,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          MaterialTheme.colorScheme.outlineVariant.copy(
            alpha = if (isPureBlackOled) 0.75f else 0.45f,
          ),
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.Top,
    ) {
      ExpressivePolygonIconBadge(
        icon = item.icon,
        polygon = ExpressivePolygonCatalog.polygonForIndex(rowIndex),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        badgeSize = 46.dp,
        iconSize = 22.dp,
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleMedium,
          fontFamily = GoogleSansFlexFamily,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = item.description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (onQuickActionClick != null) {
          ExpressiveMorphTonalButton(
            onClick = onQuickActionClick,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
              ),
            modifier =
              Modifier
                .padding(top = 2.dp)
                .heightIn(min = 40.dp)
                .semantics {
                  contentDescription = "Set repeat prescription URL"
                },
          ) {
            Text(
              text = "Set repeat prescription URL",
              style = MaterialTheme.typography.labelLarge,
              fontFamily = GoogleSansFlexFamily,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }
  }
}
