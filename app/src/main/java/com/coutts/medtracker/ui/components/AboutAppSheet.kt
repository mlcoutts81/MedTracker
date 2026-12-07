package com.coutts.medtracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.BuildConfig
import com.coutts.medtracker.R
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.theme.GoogleSansFlexFamily
import com.coutts.medtracker.ui.util.ExternalLinkOpener
import com.coutts.medtracker.ui.util.rememberPixelHaptics

/**
 * First-party white-canvas MedTracker brand icon card rendering the multi-colour
 * Google Blue / Sky Tint / Green geometric capsule vector on a rounded 16.dp pure white Surface
 * with a subtle outlineVariant border so it stays crisp in Light, Dark, and Pure Black OLED modes.
 */
@Composable
fun MedTrackerBrandIconBadge(
  badgeSize: Dp,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color.White,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.size(badgeSize),
  ) {
    Box(
      modifier = Modifier.fillMaxSize().clipToBounds(),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        painter = painterResource(id = R.drawable.ic_launcher_foreground),
        contentDescription = null,
        tint = Color.Unspecified,
        modifier = Modifier.requiredSize(badgeSize * 1.42f),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutAppSheet(
  onDismiss: () -> Unit,
  onOpenWhatsNewClick: (() -> Unit)? = null,
  onOpenPrivacyDisclaimerClick: (() -> Unit)? = null,
) {
  val context = LocalContext.current
  val haptics = rememberPixelHaptics()
  val currentYear = remember { ExternalLinkOpener.currentCalendarYear() }
  var showStandaloneWhatsNew by rememberSaveable { mutableStateOf(false) }
  var showStandalonePrivacySheet by rememberSaveable { mutableStateOf(false) }

  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    sheetMaxWidth = 640.dp,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Header: White-canvas Google-style capsule-and-checkmark icon badge, bold app title, and dynamic version pill
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        MedTrackerBrandIconBadge(badgeSize = 60.dp)

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = AppFlavorConfig.appName,
            style = MaterialTheme.typography.headlineSmall,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
          )

          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          ) {
            Text(
              text = "Version ${BuildConfig.VERSION_NAME} • Build ${BuildConfig.VERSION_CODE}",
              style = MaterialTheme.typography.labelMedium,
              fontFamily = GoogleSansFlexFamily,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(2.dp))

      // Concise offline privacy & architecture summary cards
      AboutHighlightCard(
        icon = Icons.Rounded.Shield,
        title = "100% On-Device & Offline",
        description =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Zero network permissions are requested. All SQLite Room supplement stacks, tub counts, and serving logs remain strictly on your device."
          } else {
            "Zero network permissions are requested. All SQLite Room medication schedules, stock counts, and dose logs remain strictly on your device."
          },
      )

      AboutHighlightCard(
        icon = Icons.Rounded.AutoAwesome,
        title = "Material 3 Expressive UI",
        description =
          "Crafted with Google Sans Flex typography, adaptive phone, foldable, and tablet layouts, and custom MaterialShapes Glance widgets.",
      )

      AboutHighlightCard(
        icon = Icons.Rounded.Verified,
        title = "Recent Milestones (v${BuildConfig.VERSION_NAME})",
        description =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Material 3 Expressive 1.5.0 wellness UI, sub-2s widget logging with 5s Undo, automatic regional 12h/24h time & date formatting, and portable offline JSON & CSV routine backups."
          } else if (AppFlavorConfig.hasOcrScanner) {
            "Material 3 Expressive 1.5.0 UI with SegmentedListItem & SplitButton snooze, automatic regional 12h/24h time & date formatting, inline OCR scanning, and universal offline JSON & CSV backups."
          } else {
            "Pure open-source FOSS edition with Material 3 Expressive 1.5.0 UI, automatic regional 12h/24h time & date formatting, sub-2s widget quick-logging, and universal offline JSON & CSV backups."
          },
      )

      FilledTonalButton(
        onClick = {
          haptics.contextClick()
          if (onOpenPrivacyDisclaimerClick != null) {
            onOpenPrivacyDisclaimerClick()
          } else {
            showStandalonePrivacySheet = true
          }
        },
        shape = CircleShape,
        colors =
          ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          ),
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics {
              contentDescription = AppFlavorConfig.privacyAndDisclaimerTitle
            },
      ) {
        Icon(
          imageVector = Icons.Rounded.Shield,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = AppFlavorConfig.privacyAndDisclaimerTitle,
          style = MaterialTheme.typography.labelLarge,
          fontFamily = GoogleSansFlexFamily,
          fontWeight = FontWeight.Bold,
        )
      }

      FilledTonalButton(
        onClick = {
          haptics.contextClick()
          if (onOpenWhatsNewClick != null) {
            onOpenWhatsNewClick()
          } else {
            showStandaloneWhatsNew = true
          }
        },
        shape = CircleShape,
        colors =
          ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          ),
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics {
              contentDescription = "What's New in v${BuildConfig.VERSION_NAME}"
            },
      ) {
        Icon(
          imageVector = Icons.Rounded.AutoAwesome,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "What's New in v${BuildConfig.VERSION_NAME}",
          style = MaterialTheme.typography.labelLarge,
          fontFamily = GoogleSansFlexFamily,
          fontWeight = FontWeight.Bold,
        )
      }

      BuyMeACoffeeSupportSection(
        onBuyMeACoffeeClick = {
          ExternalLinkOpener.openBuyMeACoffee(context = context, haptics = haptics)
        },
      )

      CreatorCreditFooterRow(currentYear = currentYear)

      OutlinedButton(
        onClick = onDismiss,
        shape = CircleShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .semantics { contentDescription = "Close About ${AppFlavorConfig.appName} sheet" },
      ) {
        Text(
          text = "Close",
          style = MaterialTheme.typography.labelLarge,
          fontFamily = GoogleSansFlexFamily,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }

  if (showStandaloneWhatsNew) {
    WhatsNewSheet(
      isFirstInstall = false,
      onDismissAndMarkSeen = { showStandaloneWhatsNew = false },
    )
  }

  if (showStandalonePrivacySheet) {
    PrivacyAndDisclaimerSheet(
      onDismiss = { showStandalonePrivacySheet = false },
    )
  }
}

@Composable
fun BuyMeACoffeeSupportSection(
  onBuyMeACoffeeClick: () -> Unit,
  showCaption: Boolean = true,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (showCaption) {
      Text(
        text = "Enjoying the beta? Support independent development",
        style = MaterialTheme.typography.bodyMedium,
        fontFamily = GoogleSansFlexFamily,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
      )
    }

    FilledTonalButton(
      onClick = onBuyMeACoffeeClick,
      shape = CircleShape,
      colors =
        ButtonDefaults.filledTonalButtonColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp)
          .semantics {
            contentDescription =
              "Buy Me a Coffee — opens ${ExternalLinkOpener.BUY_ME_A_COFFEE_URL} in default browser"
          },
    ) {
      Icon(
        imageVector = Icons.Rounded.LocalCafe,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = "Buy Me a Coffee",
        style = MaterialTheme.typography.labelLarge,
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
fun CreatorCreditFooterRow(
  currentYear: Int,
  modifier: Modifier = Modifier,
) {
  Text(
    text = ExternalLinkOpener.formatCreatorCreditFooter(currentYear),
    style = MaterialTheme.typography.labelLarge,
    fontFamily = GoogleSansFlexFamily,
    fontWeight = FontWeight.Medium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
    modifier =
      modifier
        .fillMaxWidth()
        .padding(top = 2.dp),
  )
}

@Composable
private fun AboutHighlightCard(
  icon: ImageVector,
  title: String,
  description: String,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.size(40.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontFamily = GoogleSansFlexFamily,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
