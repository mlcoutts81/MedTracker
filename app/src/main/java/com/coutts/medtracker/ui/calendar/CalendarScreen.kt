@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.coutts.medtracker.ui.calendar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.data.model.PillColorPreset
import com.coutts.medtracker.domain.AdherenceCalendarCalculator
import com.coutts.medtracker.domain.CalendarMissedDoseItem
import com.coutts.medtracker.domain.CalendarTakenDoseItem
import com.coutts.medtracker.domain.DayAdherenceReport
import com.coutts.medtracker.domain.DayAdherenceStatus
import com.coutts.medtracker.domain.DoseIntakeTimeChoice
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.components.ExpressiveMorphButton
import com.coutts.medtracker.ui.components.ExpressivePolygonIconBadge
import com.coutts.medtracker.ui.components.MedicationIconBadge
import com.coutts.medtracker.ui.navigation.HingeAwareTwoPaneLayout
import com.coutts.medtracker.ui.navigation.LocalMedTrackerAdaptiveSpec
import com.coutts.medtracker.ui.navigation.MedTrackerScreenTopHeader
import com.coutts.medtracker.ui.theme.ExpressiveShapeTokens
import com.coutts.medtracker.ui.today.TakenTimestampChoiceSheet
import com.coutts.medtracker.ui.today.rememberLiveMinuteClockMillis
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter
import com.coutts.medtracker.ui.util.rememberPixelHaptics
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun CalendarScreen(
  displayedMonth: YearMonth,
  monthReports: Map<LocalDate, DayAdherenceReport>,
  onPreviousMonth: () -> Unit,
  onNextMonth: () -> Unit,
  onMarkMissedDoseTaken: (CalendarMissedDoseItem, DoseIntakeTimeChoice) -> Unit,
  onOpenSettingsClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val adaptiveSpec = LocalMedTrackerAdaptiveSpec.current
  val systemFormatter = LocalSystemDateTimeFormatter.current
  val haptics = rememberPixelHaptics()
  val today = LocalDate.now()

  var selectedDateIso by rememberSaveable { mutableStateOf(today.toString()) }
  val selectedDate =
    runCatching { LocalDate.parse(selectedDateIso) }.getOrElse { today }

  // Keep selected date aligned with the displayed month when navigating months
  LaunchedEffect(displayedMonth) {
    if (YearMonth.from(selectedDate) != displayedMonth) {
      val fallbackDay =
        if (displayedMonth == YearMonth.from(today)) today else displayedMonth.atDay(1)
      selectedDateIso = fallbackDay.toString()
    }
  }

  // Saveable key ("medId|scheduledDate|scheduledTime") so folding/rotating preserves open sheet
  var pendingRetroactiveDoseKey by rememberSaveable { mutableStateOf<String?>(null) }
  val liveNowMillis = rememberLiveMinuteClockMillis(enabled = pendingRetroactiveDoseKey != null)

  val selectedReport =
    monthReports[selectedDate]
      ?: DayAdherenceReport(
        date = selectedDate,
        status = DayAdherenceStatus.NONE,
        totalScheduledCount = 0,
        takenScheduledCount = 0,
        missedOrSkippedCount = 0,
        missedDoses = emptyList(),
        takenDoses = emptyList(),
      )

  val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val bottomContentPadding = navBottomInset + adaptiveSpec.bottomToolbarClearance

  Column(modifier = modifier.fillMaxSize()) {
    MedTrackerScreenTopHeader(
      title = if (AppFlavorConfig.isSupplementFlavor) "Routine Calendar" else "Adherence Calendar",
      subtitle =
        if (AppFlavorConfig.isSupplementFlavor) {
          "Inspect logged and missed servings by date, or log missed servings retroactively."
        } else {
          "Inspect taken and missed doses by date, or log missed doses retroactively."
        },
      onOpenSettingsClick = onOpenSettingsClick,
    )

    if (adaptiveSpec.usesTwoPaneLayout) {
      // MEDIUM / EXPANDED: True side-by-side 2-pane layout (Calendar fixed left, Dose breakdown right)
      HingeAwareTwoPaneLayout(
        primaryFraction = 0.46f,
        adaptiveSpec = adaptiveSpec,
        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
        primaryPane = {
          Column(
            modifier =
              Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            MonthlyCalendarCard(
              displayedMonth = displayedMonth,
              selectedDate = selectedDate,
              today = today,
              monthReports = monthReports,
              onPreviousMonth = onPreviousMonth,
              onNextMonth = onNextMonth,
              onSelectDate = { date -> selectedDateIso = date.toString() },
            )
          }
        },
        secondaryPane = {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            selectedDateBreakdownItems(
              selectedDate = selectedDate,
              today = today,
              selectedReport = selectedReport,
              onMarkTakenClick = { missedItem ->
                pendingRetroactiveDoseKey =
                  "${missedItem.medication.id}|${missedItem.scheduledDate}|${missedItem.scheduledTime}"
              },
            )
          }
        },
      )
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding =
          PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomContentPadding,
          ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        item(key = "monthly_calendar_card") {
          MonthlyCalendarCard(
            displayedMonth = displayedMonth,
            selectedDate = selectedDate,
            today = today,
            monthReports = monthReports,
            onPreviousMonth = onPreviousMonth,
            onNextMonth = onNextMonth,
            onSelectDate = { date -> selectedDateIso = date.toString() },
          )
        }

        selectedDateBreakdownItems(
          selectedDate = selectedDate,
          today = today,
          selectedReport = selectedReport,
          onMarkTakenClick = { missedItem ->
            pendingRetroactiveDoseKey =
              "${missedItem.medication.id}|${missedItem.scheduledDate}|${missedItem.scheduledTime}"
          },
        )
      }
    }
  }

  val pendingRetroactiveDose =
    pendingRetroactiveDoseKey?.let { key ->
      val parts = key.split("|")
      val medId = parts.getOrNull(0)?.toLongOrNull()
      val schedDate = parts.getOrNull(1)
      val schedTime = parts.getOrNull(2)
      selectedReport.missedDoses.firstOrNull {
        it.medication.id == medId &&
          it.scheduledDate == schedDate &&
          it.scheduledTime == schedTime
      }
    }

  pendingRetroactiveDose?.let { missedTarget ->
    val isPastDate = selectedDate.isBefore(today)
    val displayMissedTime = systemFormatter.formatTime(missedTarget.scheduledTime)
    val displayMissedDate =
      runCatching { LocalDate.parse(missedTarget.scheduledDate) }
        .getOrNull()
        ?.let { systemFormatter.formatHeaderDate(it) }
        ?: missedTarget.scheduledDate
    TakenTimestampChoiceSheet(
      subjectSummary =
        "${missedTarget.medication.name} (${missedTarget.medication.dosage}) • Scheduled $displayMissedTime on $displayMissedDate",
      scheduledTime24h = missedTarget.scheduledTime,
      defaultToOnTime = isPastDate || true,
      nowMillis = liveNowMillis,
      onSelectChoice = { choice ->
        haptics.confirmDoseTaken()
        onMarkMissedDoseTaken(missedTarget, choice)
        pendingRetroactiveDoseKey = null
      },
      onDismiss = { pendingRetroactiveDoseKey = null },
    )
  }
}

private fun LazyListScope.selectedDateBreakdownItems(
  selectedDate: LocalDate,
  today: LocalDate,
  selectedReport: DayAdherenceReport,
  onMarkTakenClick: (CalendarMissedDoseItem) -> Unit,
) {
  item(key = "selected_date_heading") {
    val systemFormatter = LocalSystemDateTimeFormatter.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = systemFormatter.formatFullDate(selectedDate),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
      )
      val summarySubtitle =
        when {
          selectedDate.isAfter(today) ->
            if (AppFlavorConfig.isSupplementFlavor) {
              "Future date — no routine history yet."
            } else {
              "Future date — no adherence history yet."
            }
          selectedReport.totalScheduledCount == 0 && selectedReport.takenDoses.isEmpty() ->
            if (AppFlavorConfig.isSupplementFlavor) {
              "No active routine supplements or logged servings for this date."
            } else {
              "No active scheduled medications or logged doses for this date."
            }
          selectedReport.missedOrSkippedCount > 0 ->
            "${selectedReport.takenScheduledCount} of ${selectedReport.totalScheduledCount} scheduled logged • ${selectedReport.missedOrSkippedCount} missed"
          else ->
            "All ${selectedReport.totalScheduledCount} scheduled ${AppFlavorConfig.dosePlural} taken"
        }
      Text(
        text = summarySubtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }

  if (
    !selectedDate.isAfter(today) &&
      selectedReport.totalScheduledCount > 0 &&
      selectedReport.missedOrSkippedCount == 0
  ) {
    item(key = "adherence_milestone_badge") {
      Card(
        shape = ExpressiveShapeTokens.OuterGroupedCardShape,
        colors =
          CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(18.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ExpressivePolygonIconBadge(
            icon = Icons.Rounded.AutoAwesome,
            polygon = MaterialShapes.Sunny,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            badgeSize = 48.dp,
            iconSize = 24.dp,
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                if (AppFlavorConfig.isSupplementFlavor) {
                  "100% Daily Consistency"
                } else {
                  "100% Daily Adherence"
                },
              style = MaterialTheme.typography.titleMediumEmphasized,
            )
            Text(
              text =
                if (AppFlavorConfig.isSupplementFlavor) {
                  "Every scheduled supplement for this day was logged."
                } else {
                  "Every scheduled medication for this day was logged."
                },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
            )
          }
        }
      }
    }
  }

  if (selectedReport.missedDoses.isNotEmpty()) {
    item(key = "missed_doses_heading") {
      Text(
        text =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Missed Servings (${selectedReport.missedDoses.size})"
          } else {
            "Missed Doses (${selectedReport.missedDoses.size})"
          },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.error,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
      )
    }

    items(
      items = selectedReport.missedDoses,
      key = { "missed_${it.medication.id}_${it.scheduledDate}_${it.scheduledTime}" },
    ) { missedItem ->
      MissedDoseRetroactiveCard(
        item = missedItem,
        onMarkTakenClick = { onMarkTakenClick(missedItem) },
        modifier =
          Modifier.animateItem(
            fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
            placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
            fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
          ),
      )
    }
  }

  if (selectedReport.takenDoses.isNotEmpty()) {
    item(key = "taken_doses_heading") {
      Text(
        text =
          if (AppFlavorConfig.isSupplementFlavor) {
            "Logged Servings (${selectedReport.takenDoses.size})"
          } else {
            "Taken Doses (${selectedReport.takenDoses.size})"
          },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
      )
    }

    itemsIndexed(
      items = selectedReport.takenDoses,
      key = { index, item ->
        "taken_${index}_${item.medication?.id ?: 0L}_${item.scheduledDate}_${item.scheduledTime}_${item.actionAtEpochMillis}"
      },
    ) { _, takenItem ->
      TakenDoseHistoryCard(
        item = takenItem,
        modifier =
          Modifier.animateItem(
            fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
            placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
            fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
          ),
      )
    }
  }

  if (selectedReport.missedDoses.isEmpty() && selectedReport.takenDoses.isEmpty()) {
    item(key = "selected_day_empty") {
      Card(
        shape = ExpressiveShapeTokens.OuterGroupedCardShape,
        modifier = Modifier.fillMaxWidth(),
        colors =
          CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          ),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(20.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ExpressivePolygonIconBadge(
            icon = Icons.Rounded.CalendarMonth,
            polygon = MaterialShapes.SoftBurst,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            badgeSize = 48.dp,
            iconSize = 22.dp,
          )
          Text(
            text =
              if (selectedDate.isAfter(today)) {
                "Upcoming future date. Scheduled doses will appear once due."
              } else {
                "No scheduled or PRN doses recorded for this date."
              },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun MonthlyCalendarCard(
  displayedMonth: YearMonth,
  selectedDate: LocalDate,
  today: LocalDate,
  monthReports: Map<LocalDate, DayAdherenceReport>,
  onPreviousMonth: () -> Unit,
  onNextMonth: () -> Unit,
  onSelectDate: (LocalDate) -> Unit,
) {
  val haptics = rememberPixelHaptics()
  val systemFormatter = LocalSystemDateTimeFormatter.current
  val firstDayOfWeek = systemFormatter.firstDayOfWeek
  val weekdayHeaders =
    remember(systemFormatter) {
      systemFormatter.weekdayShortHeaders()
    }
  val cells =
    remember(displayedMonth, firstDayOfWeek) {
      AdherenceCalendarCalculator.buildMonthGrid(displayedMonth, firstDayOfWeek)
    }

  ElevatedCard(
    shape = ExpressiveShapeTokens.OuterGroupedCardShape,
    colors =
      CardDefaults.elevatedCardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Month Navigation Bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = {
            haptics.clockTick()
            onPreviousMonth()
          },
          modifier =
            Modifier
              .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
              .semantics { contentDescription = "Previous month" },
        ) {
          Icon(
            imageVector = Icons.Rounded.ChevronLeft,
            contentDescription = null,
            modifier = Modifier.size(26.dp),
          )
        }

        Text(
          text = systemFormatter.formatMonthYear(displayedMonth),
          style = MaterialTheme.typography.titleLargeEmphasized,
          textAlign = TextAlign.Center,
          modifier = Modifier.semantics { heading() },
        )

        IconButton(
          onClick = {
            haptics.clockTick()
            onNextMonth()
          },
          modifier =
            Modifier
              .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
              .semantics { contentDescription = "Next month" },
        ) {
          Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(26.dp),
          )
        }
      }

      // Localized Weekday Header (Monday-first in UK/Europe, Sunday-first in US/Canada, etc.)
      Row(modifier = Modifier.fillMaxWidth()) {
        weekdayHeaders.forEach { dayLabel ->
          Text(
            text = dayLabel,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Calendar Weeks Grid
      cells.chunked(7).forEach { week ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          week.forEach { cellDate ->
            if (cellDate == null) {
              Spacer(modifier = Modifier.weight(1f).height(48.dp))
            } else {
              val report = monthReports[cellDate]
              val status = report?.status ?: DayAdherenceStatus.NONE
              val isSelected = cellDate == selectedDate
              val isToday = cellDate == today

              CalendarDayCell(
                date = cellDate,
                status = status,
                report = report,
                isSelected = isSelected,
                isToday = isToday,
                onClick = { onSelectDate(cellDate) },
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }

      // Compact Legend
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        LegendItem(
          dotColor = MaterialTheme.colorScheme.primary,
          ringOnly = false,
          label = "All taken",
        )
        LegendItem(
          dotColor = MaterialTheme.colorScheme.error,
          ringOnly = true,
          label = "Missed / skipped",
        )
      }
    }
  }
}

@Composable
private fun CalendarDayCell(
  date: LocalDate,
  status: DayAdherenceStatus,
  report: DayAdherenceReport?,
  isSelected: Boolean,
  isToday: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusA11yText =
    when (status) {
      DayAdherenceStatus.ALL_TAKEN -> "All scheduled doses taken"
      DayAdherenceStatus.HAS_MISSED_OR_SKIPPED -> {
        val count = report?.missedOrSkippedCount ?: 1
        if (count == 1) "1 missed dose" else "$count missed doses"
      }
      DayAdherenceStatus.NONE -> "No missed doses"
    }
  val systemFormatter = LocalSystemDateTimeFormatter.current
  val selectedSuffix = if (isSelected) ", selected" else ""
  val todayPrefix = if (isToday) "Today, " else ""
  val fullLabel = "$todayPrefix${systemFormatter.formatFullDate(date)}, $statusA11yText$selectedSuffix"

  val containerColor by animateColorAsState(
    targetValue =
      if (isSelected) {
        MaterialTheme.colorScheme.secondaryContainer
      } else {
        Color.Transparent
      },
    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
    label = "CalendarCellContainerColor",
  )
  val textColor by animateColorAsState(
    targetValue =
      when {
        isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
        isToday -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
      },
    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
    label = "CalendarCellTextColor",
  )
  val cellCornerRadius by animateDpAsState(
    targetValue = if (isSelected) 24.dp else 14.dp,
    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    label = "CalendarCellCornerMorph",
  )
  val cellShape = RoundedCornerShape(cellCornerRadius)

  Box(
    contentAlignment = Alignment.Center,
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .clip(cellShape)
        .background(containerColor, cellShape)
        .then(
          if (isToday && !isSelected) {
            Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, cellShape)
          } else {
            Modifier
          },
        )
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = fullLabel }
        .padding(vertical = 4.dp),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Text(
        text = date.dayOfMonth.toString(),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
        color = textColor,
      )

      when (status) {
        DayAdherenceStatus.ALL_TAKEN -> {
          Box(
            modifier =
              Modifier
                .size(7.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
          )
        }
        DayAdherenceStatus.HAS_MISSED_OR_SKIPPED -> {
          Box(
            modifier =
              Modifier
                .size(8.dp)
                .border(2.dp, MaterialTheme.colorScheme.error, CircleShape)
                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.35f), CircleShape),
          )
        }
        DayAdherenceStatus.NONE -> {
          Spacer(modifier = Modifier.size(7.dp))
        }
      }
    }
  }
}

@Composable
private fun LegendItem(
  dotColor: Color,
  ringOnly: Boolean,
  label: String,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (ringOnly) {
      Box(
        modifier =
          Modifier
            .size(9.dp)
            .border(2.dp, dotColor, CircleShape)
            .background(dotColor.copy(alpha = 0.3f), CircleShape),
      )
    } else {
      Box(
        modifier =
          Modifier
            .size(8.dp)
            .background(dotColor, CircleShape),
      )
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun MissedDoseRetroactiveCard(
  item: CalendarMissedDoseItem,
  onMarkTakenClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val med = item.medication
  val displayScheduledTime = LocalSystemDateTimeFormatter.current.formatTime(item.scheduledTime)
  Card(
    shape = ExpressiveShapeTokens.NestedCardShape,
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
      ),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      MedicationIconBadge(
        iconType = med.resolvedIconType,
        pillColor = med.resolvedPillColor,
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = med.name,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text =
            if (item.isSkipped) {
              "${med.dosageWithInstructionSummary()} • Scheduled $displayScheduledTime (Skipped)"
            } else {
              "${med.dosageWithInstructionSummary()} • Scheduled $displayScheduledTime"
            },
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      ExpressiveMorphButton(
        onClick = onMarkTakenClick,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          ),
        modifier =
          Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .heightIn(min = 48.dp)
            .semantics {
              contentDescription =
                "Mark Taken for ${med.name} ${med.dosage} scheduled at $displayScheduledTime"
            },
      ) {
        Icon(
          imageVector = Icons.Rounded.Check,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Mark Taken", style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
private fun TakenDoseHistoryCard(
  item: CalendarTakenDoseItem,
  modifier: Modifier = Modifier,
) {
  val systemFormatter = LocalSystemDateTimeFormatter.current
  ElevatedCard(
    shape = ExpressiveShapeTokens.NestedCardShape,
    colors =
      CardDefaults.elevatedCardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      ),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      MedicationIconBadge(
        iconType = item.medication?.resolvedIconType ?: MedicationIconType.TABLET,
        pillColor = item.medication?.resolvedPillColor ?: PillColorPreset.DEFAULT,
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        val dosageLabel =
          item.medication?.dosageWithInstructionSummary()?.ifBlank { item.dosage } ?: item.dosage
        val title =
          if (dosageLabel.isNotBlank()) {
            "${item.medicationName} • $dosageLabel"
          } else {
            item.medicationName
          }
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = item.intakeSummary(formatter = systemFormatter),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
