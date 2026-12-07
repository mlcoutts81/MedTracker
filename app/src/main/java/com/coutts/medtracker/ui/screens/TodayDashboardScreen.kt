@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package com.coutts.medtracker.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.coutts.medtracker.data.TodayDashboardData
import com.coutts.medtracker.data.model.MedicationEntity
import com.coutts.medtracker.data.model.ScheduledDoseItem
import com.coutts.medtracker.data.model.TodayDoseItem
import com.coutts.medtracker.domain.AdherenceCalendarCalculator
import com.coutts.medtracker.domain.DoseIntakeTimeChoice
import com.coutts.medtracker.domain.PrnSafetyEvaluator
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.PermissionStatus
import com.coutts.medtracker.ui.components.ExpressiveDailyWavyProgressBar
import com.coutts.medtracker.ui.components.ExpressiveMorphButton
import com.coutts.medtracker.ui.components.ExpressiveMorphTonalButton
import com.coutts.medtracker.ui.components.ExpressivePolygonIconBadge
import com.coutts.medtracker.ui.icons.AppIcons
import com.coutts.medtracker.ui.inventory.QuickRestockDialog
import com.coutts.medtracker.ui.medications.RepeatPrescriptionCompactIndicator
import com.coutts.medtracker.ui.medications.RepeatPrescriptionSheet
import com.coutts.medtracker.ui.navigation.HingeAwareTwoPaneLayout
import com.coutts.medtracker.ui.navigation.LocalMedTrackerAdaptiveSpec
import com.coutts.medtracker.ui.navigation.MedTrackerScreenTopHeader
import com.coutts.medtracker.ui.theme.ExpressiveShapeTokens
import com.coutts.medtracker.ui.today.PrnQuickLogCard
import com.coutts.medtracker.ui.today.PrnSafetyOverrideDialog
import com.coutts.medtracker.ui.today.TakenTimestampChoiceSheet
import com.coutts.medtracker.ui.today.TimeSlotDoseGroupCard
import com.coutts.medtracker.ui.today.TimeSlotStickyHeader
import com.coutts.medtracker.ui.today.rememberLiveMinuteClockMillis
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter
import com.coutts.medtracker.ui.util.SystemDateTimeFormatter
import com.coutts.medtracker.ui.util.rememberPixelHaptics

data class DueNowHeroSlot(
  val scheduledTime: String,
  val doses: List<ScheduledDoseItem>,
  val isOverdue: Boolean,
)

const val DUE_NOW_HERO_LEAD_WINDOW_MILLIS: Long = 60L * 60_000L

/**
 * Resolves the earliest pending scheduled time slot that is either overdue or due within the next
 * [leadWindowMillis] (default 60 minutes) so it can be pinned at the very top of TodayDashboardScreen.
 */
fun resolveDueNowHeroSlot(
  pendingGroupedScheduledDoses: Map<String, List<ScheduledDoseItem>>,
  nowMillis: Long,
  leadWindowMillis: Long = DUE_NOW_HERO_LEAD_WINDOW_MILLIS,
): DueNowHeroSlot? {
  for ((scheduledTime, slotDoses) in pendingGroupedScheduledDoses) {
    val pending = slotDoses.filter { !it.isCompletedOrSkipped }
    if (pending.isEmpty()) continue
    val earliestEffectiveDueMillis =
      pending.minOf { item -> item.log?.snoozedUntilEpochMillis ?: item.scheduledEpochMillis }
    if (earliestEffectiveDueMillis <= nowMillis + leadWindowMillis) {
      val anyOverdue =
        pending.any { item ->
          val effectiveMillis = item.log?.snoozedUntilEpochMillis ?: item.scheduledEpochMillis
          AdherenceCalendarCalculator.isDoseOverdueOrRetroactive(
            scheduledEpochMillis = effectiveMillis,
            scheduledDate = item.scheduledDate,
            nowMillis = nowMillis,
          )
        }
      return DueNowHeroSlot(
        scheduledTime = scheduledTime,
        doses = pending,
        isOverdue = anyOverdue,
      )
    }
  }
  return null
}

private sealed interface PendingOverdueIntakePrompt {
  val scheduledTime24h: String

  fun subjectSummary(formatter: SystemDateTimeFormatter): String

  data class SingleDose(val item: TodayDoseItem) : PendingOverdueIntakePrompt {
    override val scheduledTime24h: String
      get() = item.scheduledTime

    override fun subjectSummary(formatter: SystemDateTimeFormatter): String =
      "${item.medication.name} (${item.medication.dosage}) • Scheduled for ${formatter.formatTime(item.scheduledTime)}"
  }

  data class BatchSlot(
    override val scheduledTime24h: String,
    val doses: List<ScheduledDoseItem>,
  ) : PendingOverdueIntakePrompt {
    override fun subjectSummary(formatter: SystemDateTimeFormatter): String =
      "${AppFlavorConfig.formatItemCountFull(doses.size)} • Scheduled for ${formatter.formatTime(scheduledTime24h)}"
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TodayDashboardScreen(
  dashboard: TodayDashboardData,
  permissions: PermissionStatus,
  onTakeDose: (TodayDoseItem) -> Unit,
  onSnoozeDose: (TodayDoseItem) -> Unit,
  onUndoTakeDose: (TodayDoseItem) -> Unit,
  onLogPrnDose: (MedicationEntity) -> Unit,
  onRefillMedication: (MedicationEntity, Int) -> Unit,
  onAddMedicationClick: () -> Unit,
  @Suppress("UNUSED_PARAMETER") onOpenMedicationsTab: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onOpenExactAlarmSettings: () -> Unit,
  onSkipDose: (TodayDoseItem) -> Unit = {},
  onSnoozeDoseWithMinutes: (TodayDoseItem, Int) -> Unit = { item, _ -> onSnoozeDose(item) },
  onTakeDoseWithChoice: ((TodayDoseItem, DoseIntakeTimeChoice) -> Unit)? = null,
  onTakeAllInTimeSlot: (String, List<ScheduledDoseItem>) -> Unit = { _, _ -> },
  onTakeAllInTimeSlotWithChoice: ((String, List<ScheduledDoseItem>, DoseIntakeTimeChoice) -> Unit)? =
    null,
  onSnoozeTimeSlot: ((String, String) -> Unit)? = null,
  onOpenSettingsClick: () -> Unit = {},
  onRefreshPermissions: () -> Unit = {},
  initialPrnWarningMedicationId: Long? = null,
  onInitialPrnWarningConsumed: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val adaptiveSpec = LocalMedTrackerAdaptiveSpec.current
  val haptics = rememberPixelHaptics()
  val lifecycleOwner = LocalLifecycleOwner.current
  val latestOnRefreshPermissions by rememberUpdatedState(onRefreshPermissions)

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        latestOnRefreshPermissions()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }
  val systemFormatter = LocalSystemDateTimeFormatter.current
  val dateHeading = systemFormatter.formatHeaderDate(dashboard.date)
  val pendingGroupedScheduledDoses = dashboard.pendingGroupedScheduledDoses

  // Saveable primitive keys so folding/unfolding a Pixel Fold or rotating a tablet preserves open dialogs
  var medicationPendingRestockId by rememberSaveable { mutableStateOf<Long?>(null) }
  var prnWarningMedicationId by rememberSaveable { mutableStateOf<Long?>(null) }
  var overdueSinglePromptKey by rememberSaveable { mutableStateOf<String?>(null) }
  var overdueBatchSlotTime by rememberSaveable { mutableStateOf<String?>(null) }
  var showRepeatPrescriptionSheet by rememberSaveable { mutableStateOf(false) }

  val needsLiveMinuteTicker =
    pendingGroupedScheduledDoses.isNotEmpty() ||
      dashboard.asNeededMedications.isNotEmpty() ||
      overdueSinglePromptKey != null ||
      overdueBatchSlotTime != null
  val liveNowMillis = rememberLiveMinuteClockMillis(enabled = needsLiveMinuteTicker)
  val dueNowHeroSlot =
    resolveDueNowHeroSlot(
      pendingGroupedScheduledDoses = pendingGroupedScheduledDoses,
      nowMillis = liveNowMillis,
    )

  val commitSingleTake: (TodayDoseItem, DoseIntakeTimeChoice) -> Unit = { item, choice ->
    haptics.confirmDoseTaken()
    if (onTakeDoseWithChoice != null) {
      onTakeDoseWithChoice(item, choice)
    } else {
      onTakeDose(item)
    }
  }

  val commitBatchTake: (String, List<ScheduledDoseItem>, DoseIntakeTimeChoice) -> Unit =
    { slotTime, doses, choice ->
      haptics.confirmDoseTaken()
      if (onTakeAllInTimeSlotWithChoice != null) {
        onTakeAllInTimeSlotWithChoice(slotTime, doses, choice)
      } else {
        onTakeAllInTimeSlot(slotTime, doses)
      }
    }

  val commitHeroLater30m: (DueNowHeroSlot) -> Unit = { slot ->
    haptics.clockTick()
    val dateStr = slot.doses.firstOrNull()?.scheduledDate ?: dashboard.date.toString()
    if (onSnoozeTimeSlot != null) {
      onSnoozeTimeSlot(dateStr, slot.scheduledTime)
    } else {
      slot.doses.forEach { onSnoozeDose(it) }
    }
  }

  val commitPrnTake: (MedicationEntity) -> Unit = { med ->
    haptics.confirmDoseTaken()
    onLogPrnDose(med)
  }

  val handleTakeDoseRequested: (TodayDoseItem) -> Unit = { item ->
    val now = System.currentTimeMillis()
    val effectiveDueMillis = item.log?.snoozedUntilEpochMillis ?: item.scheduledEpochMillis
    val isOverdue =
      AdherenceCalendarCalculator.isDoseOverdueOrRetroactive(
        scheduledEpochMillis = effectiveDueMillis,
        scheduledDate = item.scheduledDate,
        nowMillis = now,
      )
    if (isOverdue) {
      overdueBatchSlotTime = null
      overdueSinglePromptKey = "${item.medication.id}|${item.scheduledDate}|${item.scheduledTime}"
    } else {
      commitSingleTake(item, DoseIntakeTimeChoice.TAKEN_NOW)
    }
  }

  val handleBatchTakeAllRequested: (String, List<ScheduledDoseItem>) -> Unit = { slotTime, doses ->
    val pendingInSlot = doses.filter { !it.isCompletedOrSkipped }
    val now = System.currentTimeMillis()
    val anyOverdue =
      pendingInSlot.any { item ->
        val effectiveDueMillis = item.log?.snoozedUntilEpochMillis ?: item.scheduledEpochMillis
        AdherenceCalendarCalculator.isDoseOverdueOrRetroactive(
          scheduledEpochMillis = effectiveDueMillis,
          scheduledDate = item.scheduledDate,
          nowMillis = now,
        )
      }
    if (anyOverdue) {
      overdueSinglePromptKey = null
      overdueBatchSlotTime = slotTime
    } else {
      commitBatchTake(slotTime, pendingInSlot, DoseIntakeTimeChoice.TAKEN_NOW)
    }
  }

  LaunchedEffect(initialPrnWarningMedicationId, dashboard.asNeededMedications) {
    val targetId = initialPrnWarningMedicationId ?: return@LaunchedEffect
    if (dashboard.asNeededMedications.any { it.id == targetId }) {
      prnWarningMedicationId = targetId
      onInitialPrnWarningConsumed()
    }
  }

  val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val bottomContentPadding = navBottomInset + adaptiveSpec.bottomToolbarClearance

  Column(modifier = modifier.fillMaxSize()) {
    MedTrackerScreenTopHeader(
      title = "Today",
      subtitle = dateHeading,
      onOpenSettingsClick = onOpenSettingsClick,
    )

    if (adaptiveSpec.usesTwoPaneLayout && dashboard.asNeededMedications.isNotEmpty()) {
      // MEDIUM / EXPANDED with PRN medications: Hinge-aware 60% Primary (Scheduled) / 40% Secondary (PRN + Summary)
      HingeAwareTwoPaneLayout(
        primaryFraction = 0.60f,
        adaptiveSpec = adaptiveSpec,
        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
        primaryPane = {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            dueNowHeroSlot?.let { heroSlot ->
              item(key = "due_now_hero_${heroSlot.scheduledTime}") {
                DueNowHeroCard(
                  heroSlot = heroSlot,
                  onQuickTakeAll = {
                    commitBatchTake(
                      heroSlot.scheduledTime,
                      heroSlot.doses,
                      DoseIntakeTimeChoice.TAKEN_NOW,
                    )
                  },
                  onLaterSnoozeSlot = { commitHeroLater30m(heroSlot) },
                )
              }
            }

            todayPermissionsItems(
              permissions = permissions,
              onRequestNotificationPermission = onRequestNotificationPermission,
              onOpenExactAlarmSettings = onOpenExactAlarmSettings,
            )

            scheduledSectionItems(
              dashboard = dashboard,
              pendingGroupedScheduledDoses = pendingGroupedScheduledDoses,
              onAddMedicationClick = onAddMedicationClick,
              onTakeAllInSlot = handleBatchTakeAllRequested,
              onTakeDose = handleTakeDoseRequested,
              onSnoozeDose = onSnoozeDose,
              onSnoozeDoseWithMinutes = onSnoozeDoseWithMinutes,
              onSkipDose = onSkipDose,
              onUndoTakeDose = onUndoTakeDose,
              onRestockClick = { med -> medicationPendingRestockId = med.id },
            )
          }
        },
        secondaryPane = {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            if (dashboard.totalScheduledCount > 0) {
              item(key = "progress_summary") {
                DailyProgressCard(
                  takenCount = dashboard.takenScheduledCount,
                  totalCount = dashboard.totalScheduledCount,
                )
              }
            }

            if (AppFlavorConfig.showPharmacyRepeatPortal && dashboard.lowStockMedications.isNotEmpty()) {
              item(key = "low_stock_alert") {
                RepeatPrescriptionCompactIndicator(
                  lowStockCount = dashboard.lowStockMedications.size,
                  onClick = { showRepeatPrescriptionSheet = true },
                )
              }
            }

            prnSectionItems(
              dashboard = dashboard,
              liveNowMillis = liveNowMillis,
              onLogPrnDose = commitPrnTake,
              onOpenSafetyWarning = { medId -> prnWarningMedicationId = medId },
              onRestockClick = { med -> medicationPendingRestockId = med.id },
            )
          }
        },
      )
    } else {
      // COMPACT single-column OR MEDIUM/EXPANDED centered max-width 840.dp when no PRN meds exist
      Box(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier =
            if (adaptiveSpec.usesTwoPaneLayout) {
              Modifier.widthIn(max = 840.dp).fillMaxSize()
            } else {
              Modifier.fillMaxSize()
            },
          contentPadding =
            PaddingValues(
              start = 16.dp,
              end = 16.dp,
              top = 8.dp,
              bottom = bottomContentPadding,
            ),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          dueNowHeroSlot?.let { heroSlot ->
            item(key = "due_now_hero_${heroSlot.scheduledTime}") {
              DueNowHeroCard(
                heroSlot = heroSlot,
                onQuickTakeAll = {
                  commitBatchTake(
                    heroSlot.scheduledTime,
                    heroSlot.doses,
                    DoseIntakeTimeChoice.TAKEN_NOW,
                  )
                },
                onLaterSnoozeSlot = { commitHeroLater30m(heroSlot) },
              )
            }
          }

          todayPermissionsItems(
            permissions = permissions,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onOpenExactAlarmSettings = onOpenExactAlarmSettings,
          )

          if (dashboard.totalScheduledCount > 0) {
            item(key = "progress_summary") {
              DailyProgressCard(
                takenCount = dashboard.takenScheduledCount,
                totalCount = dashboard.totalScheduledCount,
              )
            }
          }

          if (AppFlavorConfig.showPharmacyRepeatPortal && dashboard.lowStockMedications.isNotEmpty()) {
            item(key = "low_stock_alert") {
              RepeatPrescriptionCompactIndicator(
                lowStockCount = dashboard.lowStockMedications.size,
                onClick = { showRepeatPrescriptionSheet = true },
              )
            }
          }

          prnSectionItems(
            dashboard = dashboard,
            liveNowMillis = liveNowMillis,
            onLogPrnDose = commitPrnTake,
            onOpenSafetyWarning = { medId -> prnWarningMedicationId = medId },
            onRestockClick = { med -> medicationPendingRestockId = med.id },
          )

          scheduledSectionItems(
            dashboard = dashboard,
            pendingGroupedScheduledDoses = pendingGroupedScheduledDoses,
            onAddMedicationClick = onAddMedicationClick,
            onTakeAllInSlot = handleBatchTakeAllRequested,
            onTakeDose = handleTakeDoseRequested,
            onSnoozeDose = onSnoozeDose,
            onSnoozeDoseWithMinutes = onSnoozeDoseWithMinutes,
            onSkipDose = onSkipDose,
            onUndoTakeDose = onUndoTakeDose,
            onRestockClick = { med -> medicationPendingRestockId = med.id },
          )
        }
      }
    }
  }

  val resolvedOverduePrompt: PendingOverdueIntakePrompt? =
    when {
      overdueSinglePromptKey != null -> {
        val parts = overdueSinglePromptKey.orEmpty().split("|")
        val medId = parts.getOrNull(0)?.toLongOrNull()
        val schedDate = parts.getOrNull(1)
        val schedTime = parts.getOrNull(2)
        dashboard.scheduledDoses
          .firstOrNull {
            it.medication.id == medId &&
              it.scheduledDate == schedDate &&
              it.scheduledTime == schedTime &&
              !it.isCompletedOrSkipped
          }
          ?.let { PendingOverdueIntakePrompt.SingleDose(it) }
      }
      overdueBatchSlotTime != null -> {
        val slotTime = overdueBatchSlotTime.orEmpty()
        val slotDoses =
          pendingGroupedScheduledDoses[slotTime]?.filter { !it.isCompletedOrSkipped }.orEmpty()
        if (slotDoses.isNotEmpty()) {
          PendingOverdueIntakePrompt.BatchSlot(slotTime, slotDoses)
        } else {
          null
        }
      }
      else -> null
    }

  resolvedOverduePrompt?.let { prompt ->
    TakenTimestampChoiceSheet(
      subjectSummary = prompt.subjectSummary(systemFormatter),
      scheduledTime24h = prompt.scheduledTime24h,
      defaultToOnTime = false,
      nowMillis = liveNowMillis,
      onSelectChoice = { choice ->
        when (prompt) {
          is PendingOverdueIntakePrompt.SingleDose -> {
            commitSingleTake(prompt.item, choice)
          }
          is PendingOverdueIntakePrompt.BatchSlot -> {
            commitBatchTake(prompt.scheduledTime24h, prompt.doses, choice)
          }
        }
        overdueSinglePromptKey = null
        overdueBatchSlotTime = null
      },
      onDismiss = {
        overdueSinglePromptKey = null
        overdueBatchSlotTime = null
      },
    )
  }

  if (showRepeatPrescriptionSheet) {
    RepeatPrescriptionSheet(
      lowStockMedications = dashboard.lowStockMedications,
      onRefillMedication = onRefillMedication,
      onDismiss = { showRepeatPrescriptionSheet = false },
    )
  }

  val allKnownMedications =
    dashboard.asNeededMedications +
      dashboard.scheduledDoses.map { it.medication } +
      dashboard.lowStockMedications
  val medicationPendingRestock =
    medicationPendingRestockId?.let { targetId ->
      allKnownMedications.firstOrNull { it.id == targetId }
    }

  medicationPendingRestock?.let { target ->
    QuickRestockDialog(
      medication = target,
      onDismiss = { medicationPendingRestockId = null },
      onConfirmRestock = { addedCount ->
        onRefillMedication(target, addedCount)
        medicationPendingRestockId = null
      },
    )
  }

  val activePrnWarningMed =
    prnWarningMedicationId?.let { targetId ->
      dashboard.asNeededMedications.firstOrNull { it.id == targetId }
    }
  if (activePrnWarningMed != null) {
    val safetyStatus =
      PrnSafetyEvaluator.evaluateFromLogs(
        medication = activePrnWarningMed,
        takenLogsNewestFirst = dashboard.recentTakenLogs,
        nowMillis = liveNowMillis,
      )
    PrnSafetyOverrideDialog(
      medication = activePrnWarningMed,
      safetyStatus = safetyStatus,
      nowMillis = liveNowMillis,
      onCancel = { prnWarningMedicationId = null },
      onLogAnyway = {
        commitPrnTake(activePrnWarningMed)
        prnWarningMedicationId = null
      },
    )
  }
}

private fun LazyListScope.todayPermissionsItems(
  permissions: PermissionStatus,
  onRequestNotificationPermission: () -> Unit,
  onOpenExactAlarmSettings: () -> Unit,
) {
  if (!permissions.hasNotificationPermission) {
    item(key = "notif_permission_banner") {
      PermissionBannerCard(
        title = "Enable Reminder Notifications",
        body =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Allow notifications so SuppleTrack can remind you at exact routine times and when supplement supply runs low."
          } else {
            "Allow notifications so MedTracker can alert you at exact dose times and when pill stock runs low."
          },
        buttonLabel = "Allow Notifications",
        buttonContentDescription =
          "Allow Notifications for ${AppFlavorConfig.itemSingular} reminders",
        onActionClick = onRequestNotificationPermission,
      )
    }
  }

  if (!permissions.canScheduleExactAlarms) {
    item(key = "exact_alarm_banner") {
      PermissionBannerCard(
        title = "Allow Exact-Time Alarms",
        body =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Grant Alarms & Reminders access so scheduled servings notify you at the exact minute."
          } else {
            "Grant Alarms & Reminders access so scheduled doses notify you at the exact minute."
          },
        buttonLabel = "Allow Exact Alarms",
        buttonContentDescription = "Allow Exact Alarms in system settings",
        onActionClick = onOpenExactAlarmSettings,
      )
    }
  }
}

private fun LazyListScope.prnSectionItems(
  dashboard: TodayDashboardData,
  liveNowMillis: Long,
  onLogPrnDose: (MedicationEntity) -> Unit,
  onOpenSafetyWarning: (Long) -> Unit,
  onRestockClick: (MedicationEntity) -> Unit,
) {
  if (dashboard.asNeededMedications.isNotEmpty()) {
    item(key = "prn_heading") {
      Text(
        text = AppFlavorConfig.asNeededSectionTitle,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 4.dp).semantics { heading() },
      )
    }

    items(
      items = dashboard.asNeededMedications,
      key = { "prn_${it.id}" },
    ) { med ->
      val safetyStatus =
        PrnSafetyEvaluator.evaluateFromLogs(
          medication = med,
          takenLogsNewestFirst = dashboard.recentTakenLogs,
          nowMillis = liveNowMillis,
        )
      PrnQuickLogCard(
        medication = med,
        safetyStatus = safetyStatus,
        nowMillis = liveNowMillis,
        onLogSafeDose = { onLogPrnDose(med) },
        onOpenSafetyWarning = { onOpenSafetyWarning(med.id) },
        onRestockClick = { onRestockClick(med) },
        modifier =
          Modifier.animateItem(
            fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
            placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
            fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
          ),
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.scheduledSectionItems(
  dashboard: TodayDashboardData,
  pendingGroupedScheduledDoses: Map<String, List<ScheduledDoseItem>>,
  onAddMedicationClick: () -> Unit,
  onTakeAllInSlot: (String, List<ScheduledDoseItem>) -> Unit,
  onTakeDose: (TodayDoseItem) -> Unit,
  onSnoozeDose: (TodayDoseItem) -> Unit,
  onSnoozeDoseWithMinutes: (TodayDoseItem, Int) -> Unit,
  onSkipDose: (TodayDoseItem) -> Unit,
  onUndoTakeDose: (TodayDoseItem) -> Unit,
  onRestockClick: (MedicationEntity) -> Unit,
) {
  if (dashboard.totalMedicationsCount == 0) {
    item(key = "empty_state") {
      EmptyTodayCard(onAddMedicationClick = onAddMedicationClick)
    }
  } else if (dashboard.allScheduledCompletedForToday) {
    item(key = "all_scheduled_completed") {
      AllScheduledCompletedCard(
        takenCount = dashboard.takenScheduledCount,
        totalCount = dashboard.totalScheduledCount,
      )
    }
  } else if (dashboard.totalScheduledCount == 0 && dashboard.asNeededMedications.isEmpty()) {
    item(key = "no_doses_today") {
      Card(
        shape = ExpressiveShapeTokens.OuterGroupedCardShape,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
      ) {
        Row(
          modifier = Modifier.padding(22.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ExpressivePolygonIconBadge(
            icon = AppIcons.Pill,
            polygon = MaterialShapes.SoftBurst,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text =
                if (AppFlavorConfig.isSupplementFlavor) {
                  "No Routine Servings Today"
                } else {
                  "No Scheduled Doses Today"
                },
              style = MaterialTheme.typography.titleLarge,
              modifier = Modifier.semantics { heading() },
            )
            Text(
              text =
                if (AppFlavorConfig.isSupplementFlavor) {
                  "None of your active supplements have servings scheduled for today."
                } else {
                  "None of your active medications have doses scheduled for today."
                },
              style = MaterialTheme.typography.bodyLarge,
            )
          }
        }
      }
    }
  }

  if (pendingGroupedScheduledDoses.isNotEmpty()) {
    item(key = "scheduled_heading") {
      Text(
        text = AppFlavorConfig.scheduledSectionTitle,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 4.dp).semantics { heading() },
      )
    }

    pendingGroupedScheduledDoses.forEach { (scheduledTime, slotDoses) ->
      stickyHeader(key = "time_slot_header_$scheduledTime") {
        TimeSlotStickyHeader(
          scheduledTime = scheduledTime,
          doses = slotDoses,
          onTakeAll = { onTakeAllInSlot(scheduledTime, slotDoses) },
        )
      }

      item(key = "time_slot_group_$scheduledTime") {
        TimeSlotDoseGroupCard(
          doses = slotDoses,
          onTakeDose = onTakeDose,
          onSnoozeDose = onSnoozeDose,
          onSnoozeDoseWithMinutes = onSnoozeDoseWithMinutes,
          onSkipDose = onSkipDose,
          onUndoDose = onUndoTakeDose,
          onRestockClick = { doseItem -> onRestockClick(doseItem.medication) },
          modifier =
            Modifier.animateItem(
              fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
              placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
              fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            ),
        )
      }
    }
  }
}

@Composable
private fun AllScheduledCompletedCard(
  takenCount: Int,
  totalCount: Int,
) {
  ElevatedCard(
    shape = ExpressiveShapeTokens.OuterGroupedCardShape,
    colors =
      CardDefaults.elevatedCardColors(
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(22.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      ExpressivePolygonIconBadge(
        icon = Icons.Rounded.CheckCircle,
        polygon = MaterialShapes.Sunny,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        badgeSize = 54.dp,
        iconSize = 28.dp,
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text =
            if (AppFlavorConfig.isSupplementFlavor) {
              "All daily routine servings logged for today"
            } else {
              "All scheduled medications taken for today"
            },
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.semantics { heading() },
        )
        Text(
          text =
            if (AppFlavorConfig.isSupplementFlavor) {
              if (takenCount == totalCount) {
                "Completed all $totalCount routine servings today. View your consistency streak anytime in Calendar."
              } else {
                "$takenCount of $totalCount routine servings logged today."
              }
            } else if (takenCount == totalCount) {
              "Completed all $totalCount scheduled doses today. View your adherence history anytime in Calendar."
            } else {
              "$takenCount of $totalCount scheduled doses taken today."
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
        )
      }
    }
  }
}

@Composable
private fun DailyProgressCard(
  takenCount: Int,
  totalCount: Int,
) {
  val fraction = if (totalCount > 0) takenCount.toFloat() / totalCount.toFloat() else 0f
  val summaryDescription =
    if (takenCount == totalCount) {
      "All $totalCount scheduled doses taken today."
    } else {
      "$takenCount of $totalCount scheduled doses taken today."
    }

  Card(
    shape = ExpressiveShapeTokens.OuterGroupedCardShape,
    modifier =
      Modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {
          stateDescription = summaryDescription
          liveRegion = LiveRegionMode.Polite
        },
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
      ),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Daily Progress",
          style = MaterialTheme.typography.titleMedium,
        )
        Text(
          text = "$takenCount / $totalCount taken",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      }
      ExpressiveDailyWavyProgressBar(
        targetProgress = fraction,
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
      )
    }
  }
}

@Composable
private fun PermissionBannerCard(
  title: String,
  body: String,
  buttonLabel: String,
  buttonContentDescription: String,
  onActionClick: () -> Unit,
) {
  Card(
    shape = ExpressiveShapeTokens.OuterGroupedCardShape,
    modifier = Modifier.fillMaxWidth(),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
      ),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = AppIcons.Notifications,
          contentDescription = null,
          modifier = Modifier.size(24.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
        )
      }
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
      )
      ExpressiveMorphButton(
        onClick = onActionClick,
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics { contentDescription = buttonContentDescription },
      ) {
        Text(text = buttonLabel, style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
private fun EmptyTodayCard(onAddMedicationClick: () -> Unit) {
  Card(
    shape = ExpressiveShapeTokens.OuterGroupedCardShape,
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      ExpressivePolygonIconBadge(
        icon = AppIcons.Pill,
        polygon = MaterialShapes.Clover4Leaf,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        badgeSize = 56.dp,
        iconSize = 28.dp,
      )
      Text(
        text = "Welcome to ${AppFlavorConfig.appName}",
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() },
      )
      Text(
        text =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Your supplement stack, serving history, and daily routine reminders stay 100% private on this device. Add your first supplement to get started."
          } else {
            "Your medications, dose history, and exact reminders stay 100% private on this device. Add your first medication profile to get started."
          },
        style = MaterialTheme.typography.bodyLarge,
      )
      val firstItemBtn = "Add First ${AppFlavorConfig.itemSingularTitle}"
      ExpressiveMorphButton(
        onClick = onAddMedicationClick,
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics { contentDescription = "$firstItemBtn profile" },
      ) {
        Icon(imageVector = AppIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(firstItemBtn, style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
private fun DueNowHeroCard(
  heroSlot: DueNowHeroSlot,
  onQuickTakeAll: () -> Unit,
  onLaterSnoozeSlot: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val systemFormatter = LocalSystemDateTimeFormatter.current
  val displaySlotTime = systemFormatter.formatTime(heroSlot.scheduledTime)
  val statusTitle =
    if (heroSlot.isOverdue) {
      "Overdue • $displaySlotTime"
    } else {
      "Due Now • $displaySlotTime"
    }
  val medPreview =
    heroSlot.doses.joinToString(", ") { item ->
      val cleanDosage = item.medication.dosage.trim()
      if (cleanDosage.isNotEmpty()) {
        "${item.medication.name} ($cleanDosage)"
      } else {
        item.medication.name
      }
    }
  val summaryLine =
    if (heroSlot.doses.size == 1) {
      "Ready to log • $medPreview"
    } else {
      "${heroSlot.doses.size} scheduled • $medPreview"
    }
  val ctaLabel =
    if (heroSlot.doses.size == 1) "Take" else "Take All (${heroSlot.doses.size})"

  ElevatedCard(
    shape = ExpressiveShapeTokens.OuterGroupedCardShape,
    colors =
      CardDefaults.elevatedCardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
      ),
    modifier =
      modifier
        .fillMaxWidth()
        .testTag("due_now_hero_card")
        .semantics {
          liveRegion = LiveRegionMode.Polite
        },
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        ExpressivePolygonIconBadge(
          icon = Icons.Rounded.Bolt,
          polygon = MaterialShapes.Sunny,
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          badgeSize = 42.dp,
          iconSize = 22.dp,
        )
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = statusTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.semantics { heading() },
          )
          Text(
            text = summaryLine,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ExpressiveMorphButton(
          onClick = onQuickTakeAll,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          modifier =
            Modifier
              .weight(1.25f)
              .height(52.dp)
              .semantics {
                contentDescription =
                  "Quick-log due $displaySlotTime time slot: $ctaLabel"
              },
        ) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = ctaLabel,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
        }

        ExpressiveMorphTonalButton(
          onClick = onLaterSnoozeSlot,
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              contentColor = MaterialTheme.colorScheme.onSurface,
            ),
          modifier =
            Modifier
              .weight(1f)
              .height(52.dp)
              .semantics {
                contentDescription =
                  "Delay due $displaySlotTime time slot: Later (+30m)"
              },
        ) {
          Icon(
            imageVector = Icons.Rounded.Schedule,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "Later (+30m)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
          )
        }
      }
    }
  }
}
