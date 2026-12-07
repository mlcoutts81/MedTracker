package com.coutts.medtracker.ui.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.domain.PrnSafetyEvaluator
import com.coutts.medtracker.domain.PrnSafetyStatus
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.domain.model.LocalAppRegion
import com.coutts.medtracker.ui.components.ExpressiveGappedLinearProgressBar
import com.coutts.medtracker.ui.components.ExpressiveMorphButton
import com.coutts.medtracker.ui.components.MedicationIconBadge
import com.coutts.medtracker.ui.icons.AppIcons
import com.coutts.medtracker.ui.inventory.LowStockBadge
import com.coutts.medtracker.ui.inventory.ProminentRestockButton
import com.coutts.medtracker.ui.inventory.shouldShowLowStockWarning
import com.coutts.medtracker.ui.theme.ExpressiveShapeTokens
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter
import com.coutts.medtracker.ui.util.rememberPixelHaptics
import kotlinx.coroutines.delay

/**
 * Emits the current epoch millis and ticks strictly on clock-minute boundaries
 * (`60_000L - (System.currentTimeMillis() % 60_000L)`) ONLY while the host lifecycle is
 * [Lifecycle.State.RESUMED] and [enabled] is `true`.
 */
@Composable
fun rememberLiveMinuteClockMillis(enabled: Boolean = true): Long {
  val lifecycleOwner = LocalLifecycleOwner.current
  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(lifecycleOwner, enabled) {
    if (!enabled) return@LaunchedEffect
    lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      nowMillis = System.currentTimeMillis()
      while (true) {
        val delayToNextMinute =
          (60_000L - (System.currentTimeMillis() % 60_000L)).coerceAtLeast(1L)
        delay(delayToNextMinute)
        nowMillis = System.currentTimeMillis()
      }
    }
  }
  return nowMillis
}

@Composable
fun PrnStatusBadge(
  status: PrnSafetyStatus,
  modifier: Modifier = Modifier,
) {
  val (targetContainer, targetContent, label) =
    when {
      status.isSafeToTake ->
        Triple(
          MaterialTheme.colorScheme.secondaryContainer,
          MaterialTheme.colorScheme.onSecondaryContainer,
          if (AppFlavorConfig.isSupplementFlavor) "Ready" else "Ready to take",
        )
      status.isDailyLimitReached && !AppFlavorConfig.isSupplementFlavor ->
        Triple(
          MaterialTheme.colorScheme.errorContainer,
          MaterialTheme.colorScheme.onErrorContainer,
          "24h limit reached",
        )
      else ->
        Triple(
          MaterialTheme.colorScheme.tertiaryContainer,
          MaterialTheme.colorScheme.onTertiaryContainer,
          if (AppFlavorConfig.isSupplementFlavor) "Spacing timer" else "Cooldown active",
        )
    }

  val containerColor by animateColorAsState(
    targetValue = targetContainer,
    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
    label = "PrnBadgeBg",
  )
  val contentColor by animateColorAsState(
    targetValue = targetContent,
    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
    label = "PrnBadgeFg",
  )

  Surface(
    color = containerColor,
    contentColor = contentColor,
    shape = MaterialTheme.shapes.small,
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = if (status.isSafeToTake) AppIcons.Check else AppIcons.Warning,
        contentDescription = null,
        tint = contentColor,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        color = contentColor,
      )
    }
  }
}

@Composable
fun PrnQuickLogCard(
  medication: MedicationEntity,
  safetyStatus: PrnSafetyStatus,
  nowMillis: Long,
  onLogSafeDose: () -> Unit,
  onOpenSafetyWarning: () -> Unit,
  onRestockClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = rememberPixelHaptics()
  val region = LocalAppRegion.current
  val systemFormatter = LocalSystemDateTimeFormatter.current
  val isLowStock = medication.shouldShowLowStockWarning()

  val lastTakenSummary =
    if (safetyStatus.lastTakenMillis != null &&
      (nowMillis - safetyStatus.lastTakenMillis) < PrnSafetyEvaluator.TWENTY_FOUR_HOURS_MILLIS
    ) {
      val verb = if (AppFlavorConfig.isSupplementFlavor) "Last logged" else "Last taken"
      "$verb: ${PrnSafetyEvaluator.formatElapsedAgo(safetyStatus.lastTakenMillis, nowMillis)}"
    } else {
      if (AppFlavorConfig.isSupplementFlavor) "Not logged today" else "Not taken in 24h"
    }

  val rolling24hSummary =
    if (!AppFlavorConfig.isSupplementFlavor && medication.maxDailyDoses > 0) {
      "${safetyStatus.dosesTakenLast24h} / ${medication.maxDailyDoses} in 24h"
    } else if (AppFlavorConfig.isSupplementFlavor) {
      "${safetyStatus.dosesTakenLast24h} logged in 24h"
    } else {
      "${safetyStatus.dosesTakenLast24h} taken in 24h"
    }

  val cooldownCountdownLine: String? =
    if (!safetyStatus.isSafeToTake) {
      val effectiveReadyAt = safetyStatus.effectiveReadyTimeMillis
      val remainingMillis =
        if (safetyStatus.isCooldownActive) {
          safetyStatus.remainingCooldownMillis
        } else {
          ((effectiveReadyAt ?: nowMillis) - nowMillis).coerceAtLeast(60_000L)
        }
      val safeInStr = PrnSafetyEvaluator.formatDurationHoursMinutes(remainingMillis)
      val readyAtStr = effectiveReadyAt?.let { systemFormatter.formatEpochTime(it) }
      val leadLabel = if (AppFlavorConfig.isSupplementFlavor) "Next spacing in" else "Safe in"
      buildString {
        append("$leadLabel $safeInStr")
        if (readyAtStr != null) {
          append(" • Ready at $readyAtStr")
        }
      }
    } else {
      null
    }

  val prnProgressFraction: Float? =
    when {
      safetyStatus.isCooldownActive && medication.minIntervalHours > 0f -> {
        val totalCooldownMs = (medication.minIntervalHours * 3_600_000f).coerceAtLeast(60_000f)
        val elapsedMs = (totalCooldownMs - safetyStatus.remainingCooldownMillis.toFloat()).coerceAtLeast(0f)
        (elapsedMs / totalCooldownMs).coerceIn(0f, 1f)
      }
      medication.maxDailyDoses > 0 -> {
        (safetyStatus.dosesTakenLast24h.toFloat() / medication.maxDailyDoses.toFloat())
          .coerceIn(0f, 1f)
      }
      else -> null
    }

  val borderStroke: BorderStroke =
    when {
      safetyStatus.isSafeToTake ->
        BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
      safetyStatus.isDailyLimitReached ->
        BorderStroke(2.dp, MaterialTheme.colorScheme.error)
      else ->
        BorderStroke(2.dp, MaterialTheme.colorScheme.tertiary)
    }

  val cardA11yState =
    if (safetyStatus.isSafeToTake) {
      "Ready to take, $lastTakenSummary, $rolling24hSummary"
    } else {
      "${cooldownCountdownLine.orEmpty()}, $rolling24hSummary"
    }

  val animatedCardColor by animateColorAsState(
    targetValue =
      when {
        safetyStatus.isSafeToTake -> MaterialTheme.colorScheme.surfaceContainerLow
        safetyStatus.isDailyLimitReached ->
          MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
        else ->
          MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.32f)
      },
    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
    label = "PrnCardColor",
  )

  Card(
    shape = ExpressiveShapeTokens.OuterGroupedCardShape,
    modifier =
      modifier
        .fillMaxWidth()
        .semantics {
          stateDescription = cardA11yState
          customActions =
            buildList {
              if (safetyStatus.isSafeToTake) {
                add(
                  CustomAccessibilityAction("Log Dose of ${medication.name}") {
                    onLogSafeDose()
                    true
                  },
                )
              } else {
                add(
                  CustomAccessibilityAction("Review Early or Limit Warning for ${medication.name}") {
                    haptics.rejectCooldownWarning()
                    onOpenSafetyWarning()
                    true
                  },
                )
              }
              if (isLowStock) {
                add(
                  CustomAccessibilityAction("Refill or Add Stock for ${medication.name}") {
                    onRestockClick()
                    true
                  },
                )
              }
            }
        },
    border = borderStroke,
    colors =
      CardDefaults.cardColors(
        containerColor = animatedCardColor,
      ),
  ) {
    Column(
      modifier =
        Modifier
          .padding(18.dp)
          .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        MedicationIconBadge(
          iconType = medication.resolvedIconType,
          pillColor = medication.resolvedPillColor,
        )
        Text(
          text = medication.name,
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.weight(1f),
        )
        PrnStatusBadge(status = safetyStatus)
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = medication.formatPrnCardSubtitle(region),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        if (cooldownCountdownLine != null) {
          Text(
            text = cooldownCountdownLine,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color =
              if (safetyStatus.isDailyLimitReached) {
                MaterialTheme.colorScheme.error
              } else {
                MaterialTheme.colorScheme.tertiary
              },
          )
        }

        Text(
          text = "$lastTakenSummary • $rolling24hSummary",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (prnProgressFraction != null) {
          val barColor =
            when {
              safetyStatus.isDailyLimitReached -> MaterialTheme.colorScheme.error
              safetyStatus.isCooldownActive -> MaterialTheme.colorScheme.tertiary
              else -> MaterialTheme.colorScheme.secondary
            }
          ExpressiveGappedLinearProgressBar(
            targetProgress = prnProgressFraction,
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          )
        }

        if (medication.trackStock) {
          if (isLowStock) {
            LowStockBadge(medication = medication)
          } else {
            Text(
              text = medication.formatRemainingStockLabel(region),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (safetyStatus.isSafeToTake) {
        val logLabel = "Log ${AppFlavorConfig.doseSingularTitle}"
        ExpressiveMorphButton(
          onClick = onLogSafeDose,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 56.dp)
              .defaultMinSize(minWidth = 48.dp, minHeight = 56.dp)
              .semantics {
                contentDescription =
                  "$logLabel of ${medication.name} ${medication.dosage}, ready"
              },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.secondary,
              contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
        ) {
          Icon(
            imageVector = AppIcons.Check,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(logLabel, style = MaterialTheme.typography.labelLarge)
        }
      } else {
        val warningBg =
          if (!AppFlavorConfig.isSupplementFlavor && safetyStatus.isDailyLimitReached) {
            MaterialTheme.colorScheme.errorContainer
          } else {
            MaterialTheme.colorScheme.tertiaryContainer
          }
        val warningFg =
          if (!AppFlavorConfig.isSupplementFlavor && safetyStatus.isDailyLimitReached) {
            MaterialTheme.colorScheme.onErrorContainer
          } else {
            MaterialTheme.colorScheme.onTertiaryContainer
          }
        val earlyBtnLabel =
          if (AppFlavorConfig.isSupplementFlavor) "Spacing Active" else "Early / Limit Warning"

        ExpressiveMorphButton(
          onClick = {
            haptics.rejectCooldownWarning()
            onOpenSafetyWarning()
          },
          isToggled = true,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 56.dp)
              .defaultMinSize(minWidth = 48.dp, minHeight = 56.dp)
              .semantics {
                contentDescription =
                  "$earlyBtnLabel for ${medication.name} ${medication.dosage}. ${cooldownCountdownLine.orEmpty()}"
              },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = warningBg,
              contentColor = warningFg,
            ),
        ) {
          Icon(
            imageVector = AppIcons.Warning,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(earlyBtnLabel, style = MaterialTheme.typography.labelLarge)
        }
      }

      if (isLowStock) {
        ProminentRestockButton(
          medication = medication,
          onClick = onRestockClick,
        )
      }
    }
  }
}

@Composable
fun PrnSafetyOverrideDialog(
  medication: MedicationEntity,
  safetyStatus: PrnSafetyStatus,
  nowMillis: Long,
  onCancel: () -> Unit,
  onLogAnyway: () -> Unit,
) {
  val systemFormatter = LocalSystemDateTimeFormatter.current
  val cancelFocusRequester = remember { FocusRequester() }
  LaunchedEffect(Unit) {
    runCatching { cancelFocusRequester.requestFocus() }
  }

  val riskReasons = buildList {
    if (safetyStatus.isCooldownActive && safetyStatus.lastTakenMillis != null && safetyStatus.nextSafeTimeMillis != null) {
      val elapsed = PrnSafetyEvaluator.formatElapsedAgo(safetyStatus.lastTakenMillis, nowMillis)
      val intervalLabel = PrnSafetyEvaluator.formatHoursClean(medication.minIntervalHours)
      val safeAt = systemFormatter.formatEpochTime(safetyStatus.nextSafeTimeMillis)
      if (AppFlavorConfig.isSupplementFlavor) {
        add(
          "You logged ${medication.name} $elapsed. Configured spacing interval is $intervalLabel (next target at $safeAt).",
        )
      } else {
        add(
          "You took ${medication.name} $elapsed. Minimum safe interval is $intervalLabel (safe at $safeAt).",
        )
      }
    }
    if (!AppFlavorConfig.isSupplementFlavor && safetyStatus.isDailyLimitReached) {
      val resetSuffix =
        safetyStatus.dailyLimitResetMillis?.let {
          " Next 24h slot opens at ${systemFormatter.formatEpochTime(it)}."
        }.orEmpty()
      add(
        "24h limit of ${medication.maxDailyDoses} doses reached (${safetyStatus.dosesTakenLast24h} taken in the past 24 hours).$resetSuffix",
      )
    }
  }

  val warningBody =
    if (riskReasons.isNotEmpty()) {
      riskReasons.joinToString("\n\n")
    } else if (AppFlavorConfig.isSupplementFlavor) {
      "This serving is within your configured spacing interval for ${medication.name}."
    } else {
      "This dose is within the configured safety window for ${medication.name}."
    }

  AlertDialog(
    onDismissRequest = onCancel,
    icon = {
      Icon(
        imageVector = AppIcons.Warning,
        contentDescription = null,
        tint =
          if (AppFlavorConfig.isSupplementFlavor) {
            MaterialTheme.colorScheme.tertiary
          } else {
            MaterialTheme.colorScheme.error
          },
        modifier = Modifier.size(32.dp),
      )
    },
    title = {
      Text(
        text =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Spacing Reminder: ${medication.name}"
          } else {
            "Dose Safety Warning: ${medication.name}"
          },
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Text(
        text = warningBody,
        style = MaterialTheme.typography.bodyLarge,
      )
    },
    confirmButton = {
      Button(
        onClick = onCancel,
        modifier =
          Modifier
            .heightIn(min = 52.dp)
            .focusRequester(cancelFocusRequester)
            .semantics {
              contentDescription = "Cancel and do not log early dose of ${medication.name}"
            },
      ) {
        Text("Cancel", style = MaterialTheme.typography.labelLarge)
      }
    },
    dismissButton = {
      OutlinedButton(
        onClick = onLogAnyway,
        modifier =
          Modifier
            .heightIn(min = 52.dp)
            .semantics {
              contentDescription = "Log Anyway: override safety warning and record ${medication.name}"
            },
      ) {
        Text(
          text = "Log Anyway",
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.labelLarge,
        )
      }
    },
  )
}
