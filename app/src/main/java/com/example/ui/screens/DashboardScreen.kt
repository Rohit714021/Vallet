package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.CategoryType
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.domain.AdviceEngine
import com.example.domain.AdviceLevel
import com.example.domain.BudgetAlertLevel
import com.example.domain.BudgetEngine
import com.example.ui.components.BannerTone
import com.example.ui.components.BudgetProgressBar
import com.example.ui.components.CategoryBarItem
import com.example.ui.components.CategoryBreakdownBarChart
import com.example.ui.components.CategoryBreakdownLineChart
import com.example.ui.components.CategoryPieWithLegend
import com.example.ui.components.DonutSliceItem
import com.example.ui.components.KpiTile
import com.example.ui.components.TrackerBanner
import com.example.ui.components.TrackerCard
import com.example.ui.components.TrackerWantNeedPercentChart
import com.example.ui.components.toBannerTone
import com.example.ui.theme.ChartSlicePalette
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.InvestmentYellow
import com.example.ui.theme.LoanBlue
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.categoryTypeColor
import com.example.ui.viewmodel.TrackerUiState
import com.example.ui.viewmodel.TrackerViewModel
import com.example.ui.viewmodel.defaultMonthEndMillis
import com.example.ui.viewmodel.defaultMonthStartMillis
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private enum class BreakdownVisual(val label: String, val key: String) {
  PIE("Pie chart", "pie"),
  BAR("Bar graph", "bar"),
  LINE("Line graph", "line"),
  TABLE("Table", "table"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
  state: TrackerUiState,
  vm: TrackerViewModel,
  modifier: Modifier = Modifier,
) {
  val snapshot = state.snapshot
  val currency = state.settings.currency
  val zone = remember { ZoneId.systemDefault() }
  val fromMillis = state.dashboardFromMillis
  val toMillis = state.dashboardToMillis

  val report = remember(snapshot, fromMillis, toMillis, state.settings) {
    BudgetEngine.rangeReport(snapshot, fromMillis, toMillis, state.settings, zone)
  }
  val warnings = remember(report.categoryRows) {
    BudgetEngine.warnings(report.categoryRows)
  }
  val adviceList = remember(snapshot, state.dashboardMonth, state.settings) {
    AdviceEngine.generate(snapshot, state.dashboardMonth, state.settings, currency)
  }
  var incomeVisual by remember { mutableStateOf<BreakdownVisual?>(null) }
  var expenseVisual by remember { mutableStateOf<BreakdownVisual?>(null) }
  val incomeLinePoints = remember(snapshot, fromMillis, toMillis, report.expectedIncomeTotalPaise) {
    BudgetEngine.breakdownTimeSeries(
      snapshot = snapshot,
      fromMillis = fromMillis,
      toMillis = toMillis,
      type = CategoryType.INCOME,
      rangeTargetPaise = report.expectedIncomeTotalPaise,
      zone = zone,
    )
  }
  val expenseAllocatedSum = remember(report.expenseTable) {
    report.expenseTable.sumOf { it.allocatedPaise }
  }
  val expenseTargetTotal = remember(expenseAllocatedSum, report.plannedBudgetPaise) {
    if (expenseAllocatedSum > 0L) expenseAllocatedSum else report.plannedBudgetPaise
  }
  val expenseLinePoints = remember(snapshot, fromMillis, toMillis, expenseTargetTotal) {
    BudgetEngine.breakdownTimeSeries(
      snapshot = snapshot,
      fromMillis = fromMillis,
      toMillis = toMillis,
      type = CategoryType.EXPENSE,
      rangeTargetPaise = expenseTargetTotal,
      zone = zone,
    )
  }

  var matrixYear by remember { mutableIntStateOf(LocalDate.now(zone).year) }
  val monthlyMatrix = remember(snapshot, matrixYear) {
    BudgetEngine.monthlyCategoryMatrix(snapshot, matrixYear, zone)
  }
  val yearlyMatrix = remember(snapshot) {
    BudgetEngine.yearlyCategoryMatrix(snapshot, zone)
  }

  var pickFromDate by remember { mutableStateOf(false) }
  var pickFromTime by remember { mutableStateOf(false) }
  var pickToDate by remember { mutableStateOf(false) }
  var pickToTime by remember { mutableStateOf(false) }

  val dateTimeFmt = remember { SimpleDateFormat("dd MMM yy HH:mm", Locale.getDefault()) }

  val budgetBase = report.plannedBudgetPaise
  fun pctOfBudget(value: Long): String = when {
    budgetBase > 0L -> "${((value * 100.0) / budgetBase).roundToLong()}% of Budget"
    report.incomeActualPaise > 0L -> "${((value * 100.0) / report.incomeActualPaise).roundToLong()}% of income"
    else -> "Set Budget entry"
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 96.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Main Section: Dynamic Time Range Selector
      item {
        val thisYm = remember { YearMonth.now() }
        TrackerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Time range",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = "Budget base: ${CurrencyFormatter.formatPaise(budgetBase, currency)}",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = if (budgetBase > 0L) ElectricMint else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.height(8.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            DateTimeChipBox(
              label = "From",
              display = dateTimeFmt.format(Date(fromMillis)),
              onPickDate = { pickFromDate = true },
              onPickTime = { pickFromTime = true },
              tagPrefix = "dash_from",
              modifier = Modifier.weight(1f),
            )
            DateTimeChipBox(
              label = "To",
              display = dateTimeFmt.format(Date(toMillis)),
              onPickDate = { pickToDate = true },
              onPickTime = { pickToTime = true },
              tagPrefix = "dash_to",
              modifier = Modifier.weight(1f),
            )
          }

          Spacer(Modifier.height(8.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            FilterChip(
              selected = false,
              onClick = { vm.selectDashboardMonthPreset(thisYm) },
              label = { Text("This Month") },
              modifier = Modifier.testTag("dash_preset_this_month"),
            )
            FilterChip(
              selected = false,
              onClick = { vm.selectDashboardMonthPreset(thisYm.minusMonths(1)) },
              label = { Text("Last Month") },
              modifier = Modifier.testTag("dash_preset_last_month"),
            )
            FilterChip(
              selected = false,
              onClick = {
                val start = defaultMonthStartMillis(thisYm.minusMonths(2), zone)
                val end = defaultMonthEndMillis(thisYm, zone)
                vm.setDashboardRange(start, end)
              },
              label = { Text("3M") },
              modifier = Modifier.testTag("dash_preset_3m"),
            )
            FilterChip(
              selected = false,
              onClick = {
                val start = LocalDate.of(thisYm.year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
                val end = LocalDate.of(thisYm.year, 12, 31).atTime(23, 59, 59).atZone(zone).toInstant().toEpochMilli()
                vm.setDashboardRange(start, end)
              },
              label = { Text("This Year") },
              modifier = Modifier.testTag("dash_preset_year"),
            )
            FilterChip(
              selected = false,
              onClick = {
                val minTs = snapshot.transactions.minOfOrNull { it.timestamp }
                val startDate = if (minTs != null) Instant.ofEpochMilli(minTs).atZone(zone).toLocalDate() else LocalDate.now(zone).withDayOfYear(1)
                val maxTs = maxOf(snapshot.transactions.maxOfOrNull { it.timestamp } ?: System.currentTimeMillis(), System.currentTimeMillis())
                val endDate = Instant.ofEpochMilli(maxTs).atZone(zone).toLocalDate()
                vm.setDashboardRange(
                  startDate.atStartOfDay(zone).toInstant().toEpochMilli(),
                  endDate.atTime(23, 59, 59).atZone(zone).toInstant().toEpochMilli(),
                )
              },
              label = { Text("All") },
              modifier = Modifier.testTag("dash_preset_all"),
            )
          }
        }
      }

      // Main Section KPIs: Income, Expense, Investment, Loan
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiTile(
              label = "Income",
              value = CurrencyFormatter.formatPaise(report.incomeActualPaise, currency),
              subtitle = if (report.expectedIncomeTotalPaise > 0L) {
                val pctExp = ((report.incomeActualPaise * 100.0) / report.expectedIncomeTotalPaise).roundToLong()
                "$pctExp% of expected ${CurrencyFormatter.formatCompactPaise(report.expectedIncomeTotalPaise, currency)}"
              } else "Expected income not set",
              valueColor = IncomeGreen,
              accentColor = IncomeGreen,
              modifier = Modifier.weight(1f),
            )
            KpiTile(
              label = "Expense",
              value = CurrencyFormatter.formatPaise(report.expenseActualPaise, currency),
              subtitle = pctOfBudget(report.expenseActualPaise),
              valueColor = ExpenseRed,
              accentColor = ExpenseRed,
              modifier = Modifier.weight(1f),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiTile(
              label = "Investment",
              value = CurrencyFormatter.formatPaise(report.investActualPaise, currency),
              subtitle = pctOfBudget(report.investActualPaise),
              valueColor = InvestmentYellow,
              accentColor = InvestmentYellow,
              modifier = Modifier.weight(1f),
            )
            KpiTile(
              label = "Loan",
              value = CurrencyFormatter.formatPaise(report.loanActualPaise, currency),
              subtitle = pctOfBudget(report.loanActualPaise),
              valueColor = LoanBlue,
              accentColor = LoanBlue,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // Sub-section in Main Section: Target Planned vs Actual Saved
      item {
        val plannedSave = report.plannedToSavePaise
        val actualSave = report.actualSavedPaise
        val metTarget = plannedSave > 0L && actualSave >= plannedSave
        val progress = if (plannedSave > 0L) (actualSave.toFloat() / plannedSave.toFloat()) else 0f
        val alertLvl = when {
          actualSave < 0L -> BudgetAlertLevel.OVER
          plannedSave > 0L && actualSave < plannedSave -> BudgetAlertLevel.NEAR
          else -> BudgetAlertLevel.NONE
        }
        TrackerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Savings target (${state.settings.savingsTargetPct}%)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              )
              Text(
                text = if (budgetBase > 0L) "Based on 'Budget' sub-category (${CurrencyFormatter.formatCompactPaise(budgetBase, currency)})" else "Based on expected income",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              text = if (plannedSave > 0L) "${((actualSave * 100.0) / plannedSave).roundToLong()}% met" else "—",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = if (metTarget) ElectricMint else if (actualSave < 0L) CoralCrimson else MaterialTheme.colorScheme.onSurface,
            )
          }
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column {
              Text("Planned to save", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(
                text = CurrencyFormatter.formatPaise(plannedSave, currency),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              )
            }
            Column(horizontalAlignment = Alignment.End) {
              Text("Actually saved (Income − Expense)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(
                text = CurrencyFormatter.formatPaise(actualSave, currency),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (actualSave >= 0L) ElectricMint else CoralCrimson,
              )
            }
          }
          if (plannedSave > 0L) {
            Spacer(Modifier.height(6.dp))
            BudgetProgressBar(progress = progress, alertLevel = alertLvl)
          }
        }
      }

      if (warnings.isNotEmpty()) {
        item {
          TrackerBanner(
            tone = BannerTone.BAD,
            title = "⚠ Overspent",
            body = warnings.joinToString("\n") {
              "${it.name}: over by ${CurrencyFormatter.formatPaise(it.overPaise, currency)}"
            },
          )
        }
      }

      // Section 1: Want vs Need grouped bar graph (% separated by Expense, Income, Investment, Loan)
      item {
        TrackerCard {
          Text(
            text = "Section 1 · Want vs Need",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          )
          Text(
            text = "% of Need & Want in selected range across Expense, Income, Investment & Loan",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          TrackerWantNeedPercentChart(
            rows = report.wantNeedByType,
            currency = currency,
          )
        }
      }

      // Section 2: Income breakdown (Target reach + dynamic chart/table selector)
      item {
        val actual = report.incomeActualPaise
        val expected = report.expectedIncomeTotalPaise
        val diff = actual - expected
        val pct = if (expected > 0L) ((actual * 100.0) / expected).roundToLong() else 0L
        val gapPct = if (expected > 0L) ((abs(diff) * 100.0) / expected).roundToLong() else 0L
        val targetColor = when {
          expected <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant
          diff >= 0L -> ElectricMint
          else -> WarmAmber
        }
        val targetSummary = when {
          expected <= 0L ->
            "Received ${CurrencyFormatter.formatPaise(actual, currency)} · Set expected income in Setup to track target %"
          diff >= 0L ->
            "Reached ${CurrencyFormatter.formatPaise(expected, currency)} target · $pct% (+${CurrencyFormatter.formatPaise(diff, currency)} / +$gapPct% above expected)"
          else ->
            "Short of ${CurrencyFormatter.formatPaise(expected, currency)} target by ${CurrencyFormatter.formatPaise(-diff, currency)} ($pct% met · $gapPct% left)"
        }

        TrackerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Section 2 · Income breakdown",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            if (expected > 0L) {
              Text(
                text = "$pct% of target",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = targetColor,
              )
            }
          }
          Spacer(Modifier.height(6.dp))
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, targetColor.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("income_target_summary"),
          ) {
            Text(
              text = targetSummary,
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
              color = if (expected > 0L) targetColor else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
          }

          Spacer(Modifier.height(8.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            BreakdownVisual.entries.forEach { option ->
              FilterChip(
                selected = incomeVisual == option,
                onClick = { incomeVisual = if (incomeVisual == option) null else option },
                label = { Text(option.label) },
                modifier = Modifier.testTag("income_visual_${option.key}"),
              )
            }
          }

          if (incomeVisual != null) {
            Spacer(Modifier.height(10.dp))
            when (incomeVisual) {
              BreakdownVisual.PIE -> {
                val pieItems = report.incomeTable.mapIndexed { idx, r ->
                  DonutSliceItem(
                    name = "${r.category.icon} ${r.category.name}",
                    valuePaise = r.receivedPaise,
                    color = ChartSlicePalette[idx % ChartSlicePalette.size],
                  )
                }
                CategoryPieWithLegend(
                  items = pieItems,
                  currency = currency,
                  emptyLabel = "No income entries recorded for this range.",
                )
              }
              BreakdownVisual.BAR -> {
                if (report.incomeTable.isEmpty()) {
                  Text(
                    text = "No income entries or expected income configured for this range.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  CategoryBreakdownBarChart(
                    items = report.incomeTable.mapIndexed { idx, r ->
                      CategoryBarItem(
                        label = r.category.name,
                        actualPaise = r.receivedPaise,
                        targetPaise = r.expectedPaise,
                        color = ChartSlicePalette[idx % ChartSlicePalette.size],
                      )
                    },
                    actualLabel = "Received",
                    targetLabel = "Expected",
                    currency = currency,
                  )
                }
              }
              BreakdownVisual.LINE -> {
                CategoryBreakdownLineChart(
                  points = incomeLinePoints,
                  actualLabel = "Received",
                  targetLabel = "Expected target",
                  actualColor = IncomeGreen,
                  currency = currency,
                )
              }
              BreakdownVisual.TABLE -> {
                if (report.incomeTable.isEmpty()) {
                  Text(
                    text = "No income entries or expected income configured for this range.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  Column(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  ) {
                    Row(modifier = Modifier.padding(vertical = 4.dp)) {
                      TableHeaderCell("Category", 104.dp)
                      TableHeaderCell("Received", 76.dp, TextAlign.End)
                      TableHeaderCell("% Recv", 54.dp, TextAlign.End)
                      TableHeaderCell("Expected", 76.dp, TextAlign.End)
                      TableHeaderCell("% Exp", 54.dp, TextAlign.End)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    report.incomeTable.forEachIndexed { idx, r ->
                      val color = ChartSlicePalette[idx % ChartSlicePalette.size]
                      Row(
                        modifier = Modifier.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Row(modifier = Modifier.width(104.dp), verticalAlignment = Alignment.CenterVertically) {
                          Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
                          Spacer(Modifier.width(4.dp))
                          Text(
                            text = "${r.category.icon} ${r.category.name}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        TableValueCell(CurrencyFormatter.formatCompactPaise(r.receivedPaise, currency), 76.dp, TextAlign.End)
                        TableValueCell("${r.receivedPct.roundToLong()}%", 54.dp, TextAlign.End)
                        TableValueCell(if (r.expectedPaise > 0L) CurrencyFormatter.formatCompactPaise(r.expectedPaise, currency) else "—", 76.dp, TextAlign.End)
                        TableValueCell(if (r.expectedPaise > 0L) "${r.expectedPct.roundToLong()}%" else "—", 54.dp, TextAlign.End)
                      }
                      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    }
                  }
                }
              }
              null -> Unit
            }
          }
        }
      }

      // Section 3: Expense breakdown (Target reach + dynamic chart/table selector)
      item {
        val actual = report.expenseActualPaise
        val target = expenseTargetTotal
        val diff = target - actual
        val pct = if (target > 0L) ((actual * 100.0) / target).roundToLong() else 0L
        val diffPct = if (target > 0L) ((abs(diff) * 100.0) / target).roundToLong() else 0L
        val targetColor = when {
          target <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant
          actual <= target -> ElectricMint
          else -> CoralCrimson
        }
        val targetSummary = when {
          target <= 0L ->
            "Spent ${CurrencyFormatter.formatPaise(actual, currency)} · Set category budget or 'Budget' entry to track target %"
          actual <= target ->
            "Within ${CurrencyFormatter.formatPaise(target, currency)} expected budget · $pct% used (${CurrencyFormatter.formatPaise(diff, currency)} / $diffPct% remaining)"
          else ->
            "Exceeded ${CurrencyFormatter.formatPaise(target, currency)} expected budget by ${CurrencyFormatter.formatPaise(-diff, currency)} ($pct% used · +$diffPct% over)"
        }

        TrackerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Section 3 · Expense breakdown",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            if (target > 0L) {
              Text(
                text = "$pct% used",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = targetColor,
              )
            }
          }
          Spacer(Modifier.height(6.dp))
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, targetColor.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("expense_target_summary"),
          ) {
            Text(
              text = targetSummary,
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
              color = if (target > 0L) targetColor else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
          }

          Spacer(Modifier.height(8.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            BreakdownVisual.entries.forEach { option ->
              FilterChip(
                selected = expenseVisual == option,
                onClick = { expenseVisual = if (expenseVisual == option) null else option },
                label = { Text(option.label) },
                modifier = Modifier.testTag("expense_visual_${option.key}"),
              )
            }
          }

          if (expenseVisual != null) {
            Spacer(Modifier.height(10.dp))
            when (expenseVisual) {
              BreakdownVisual.PIE -> {
                val pieItems = report.expenseTable.mapIndexed { idx, r ->
                  DonutSliceItem(
                    name = "${r.category.icon} ${r.category.name}",
                    valuePaise = r.spentPaise,
                    color = ChartSlicePalette[idx % ChartSlicePalette.size],
                  )
                }
                CategoryPieWithLegend(
                  items = pieItems,
                  currency = currency,
                  emptyLabel = "No expense entries recorded for this range.",
                )
              }
              BreakdownVisual.BAR -> {
                if (report.expenseTable.isEmpty()) {
                  Text(
                    text = "No expense entries or category budgets configured for this range.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  CategoryBreakdownBarChart(
                    items = report.expenseTable.mapIndexed { idx, r ->
                      CategoryBarItem(
                        label = r.category.name,
                        actualPaise = r.spentPaise,
                        targetPaise = r.allocatedPaise,
                        color = ChartSlicePalette[idx % ChartSlicePalette.size],
                      )
                    },
                    actualLabel = "Spent",
                    targetLabel = "Budget",
                    currency = currency,
                  )
                }
              }
              BreakdownVisual.LINE -> {
                CategoryBreakdownLineChart(
                  points = expenseLinePoints,
                  actualLabel = "Spent",
                  targetLabel = "Budget target",
                  actualColor = ExpenseRed,
                  currency = currency,
                )
              }
              BreakdownVisual.TABLE -> {
                if (report.expenseTable.isEmpty()) {
                  Text(
                    text = "No expense entries or category budgets configured for this range.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  Column(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  ) {
                    Row(modifier = Modifier.padding(vertical = 4.dp)) {
                      TableHeaderCell("Category", 104.dp)
                      TableHeaderCell("Spent", 76.dp, TextAlign.End)
                      TableHeaderCell("% Spent", 56.dp, TextAlign.End)
                      TableHeaderCell("Budget", 76.dp, TextAlign.End)
                      TableHeaderCell("% Bud", 54.dp, TextAlign.End)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    report.expenseTable.forEachIndexed { idx, r ->
                      val color = ChartSlicePalette[idx % ChartSlicePalette.size]
                      val over = r.allocatedPaise > 0L && r.spentPaise > r.allocatedPaise
                      Row(
                        modifier = Modifier.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Row(modifier = Modifier.width(104.dp), verticalAlignment = Alignment.CenterVertically) {
                          Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
                          Spacer(Modifier.width(4.dp))
                          Text(
                            text = "${r.category.icon} ${r.category.name}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        TableValueCell(CurrencyFormatter.formatCompactPaise(r.spentPaise, currency), 76.dp, TextAlign.End)
                        TableValueCell("${r.spentPct.roundToLong()}%", 56.dp, TextAlign.End)
                        TableValueCell(if (r.allocatedPaise > 0L) CurrencyFormatter.formatCompactPaise(r.allocatedPaise, currency) else "—", 76.dp, TextAlign.End)
                        TableValueCell(
                          text = if (r.allocatedPaise > 0L) "${r.allocatedPct.roundToLong()}%" else "—",
                          width = 54.dp,
                          align = TextAlign.End,
                          color = if (over) CoralCrimson else MaterialTheme.colorScheme.onSurface,
                        )
                      }
                      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    }
                  }
                }
              }
              null -> Unit
            }
          }
        }
      }

      // Section 4: All Monthly-wise Table of All Categories (Jan - Dec)
      item {
        val monthNames = remember { listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec") }
        TrackerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Section 4 · Monthly categories ($matrixYear)",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = { matrixYear -= 1 },
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("monthly_matrix_prev_year"),
              ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous year")
              }
              Text(
                text = matrixYear.toString(),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              )
              IconButton(
                onClick = { matrixYear += 1 },
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("monthly_matrix_next_year"),
              ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next year")
              }
            }
          }
          Spacer(Modifier.height(6.dp))
          Column(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Row(modifier = Modifier.padding(vertical = 4.dp)) {
              TableHeaderCell("Category", 122.dp)
              monthNames.forEach { m -> TableHeaderCell(m, 64.dp, TextAlign.End) }
              TableHeaderCell("Total", 72.dp, TextAlign.End)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            monthlyMatrix.rows.forEach { row ->
              val catColor = categoryTypeColor(row.category.type) ?: MaterialTheme.colorScheme.onSurface
              Row(modifier = Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                TableValueCell("${row.category.icon} ${row.category.name}", 122.dp, color = catColor, bold = true)
                row.monthlyPaise.forEach { v ->
                  TableValueCell(
                    text = if (v == 0L) "—" else CurrencyFormatter.formatCompactPaise(v, currency),
                    width = 64.dp,
                    align = TextAlign.End,
                    color = if (v == 0L) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                  )
                }
                TableValueCell(
                  text = if (row.totalPaise == 0L) "—" else CurrencyFormatter.formatCompactPaise(row.totalPaise, currency),
                  width = 72.dp,
                  align = TextAlign.End,
                  bold = true,
                )
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            }
            Row(
              modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant).padding(vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              TableValueCell("Total saved", 122.dp, color = ElectricMint, bold = true)
              monthlyMatrix.savedByMonthPaise.forEach { saved ->
                TableValueCell(
                  text = CurrencyFormatter.formatCompactPaise(saved, currency),
                  width = 64.dp,
                  align = TextAlign.End,
                  color = if (saved >= 0L) ElectricMint else CoralCrimson,
                  bold = true,
                )
              }
              val yrSaved = monthlyMatrix.savedByMonthPaise.sum()
              TableValueCell(
                text = CurrencyFormatter.formatCompactPaise(yrSaved, currency),
                width = 72.dp,
                align = TextAlign.End,
                color = if (yrSaved >= 0L) ElectricMint else CoralCrimson,
                bold = true,
              )
            }
          }
        }
      }

      // Section 5: All Year-wise Table of All Categories + Total saved bottom row
      item {
        TrackerCard {
          Text(
            text = "Section 5 · Year-wise categories",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          )
          Spacer(Modifier.height(8.dp))
          Column(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Row(modifier = Modifier.padding(vertical = 4.dp)) {
              TableHeaderCell("Category", 122.dp)
              yearlyMatrix.years.forEach { yr -> TableHeaderCell(yr.toString(), 78.dp, TextAlign.End) }
              TableHeaderCell("Total", 82.dp, TextAlign.End)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            yearlyMatrix.rows.forEach { row ->
              val catColor = categoryTypeColor(row.category.type) ?: MaterialTheme.colorScheme.onSurface
              Row(modifier = Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                TableValueCell("${row.category.icon} ${row.category.name}", 122.dp, color = catColor, bold = true)
                yearlyMatrix.years.forEach { yr ->
                  val v = row.paiseByYear[yr] ?: 0L
                  TableValueCell(
                    text = if (v == 0L) "—" else CurrencyFormatter.formatCompactPaise(v, currency),
                    width = 78.dp,
                    align = TextAlign.End,
                    color = if (v == 0L) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                  )
                }
                TableValueCell(
                  text = if (row.totalPaise == 0L) "—" else CurrencyFormatter.formatCompactPaise(row.totalPaise, currency),
                  width = 82.dp,
                  align = TextAlign.End,
                  bold = true,
                )
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            }
            Row(
              modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(vertical = 7.dp)
                .testTag("yearly_total_saved_row"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              TableValueCell("Total saved", 122.dp, color = ElectricMint, bold = true)
              yearlyMatrix.years.forEach { yr ->
                val saved = yearlyMatrix.savedByYearPaise[yr] ?: 0L
                TableValueCell(
                  text = CurrencyFormatter.formatCompactPaise(saved, currency),
                  width = 78.dp,
                  align = TextAlign.End,
                  color = if (saved >= 0L) ElectricMint else CoralCrimson,
                  bold = true,
                )
              }
              val grandSaved = yearlyMatrix.savedByYearPaise.values.sum()
              TableValueCell(
                text = CurrencyFormatter.formatCompactPaise(grandSaved, currency),
                width = 82.dp,
                align = TextAlign.End,
                color = if (grandSaved >= 0L) ElectricMint else CoralCrimson,
                bold = true,
              )
            }
          }
        }
      }

      // Suggestions to grow net worth
      item {
        TrackerCard {
          Text("Suggestions to grow net worth", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
          Spacer(Modifier.height(8.dp))
          if (adviceList.isEmpty()) {
            Text("Nothing to flag.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              adviceList.forEach { item ->
                val prefix = when (item.level) {
                  AdviceLevel.BAD -> "⚠"
                  AdviceLevel.WARN -> "!"
                  AdviceLevel.GOOD -> "✓"
                  AdviceLevel.INFO -> "i"
                }
                TrackerBanner(
                  tone = item.level.toBannerTone(),
                  title = "$prefix ${item.title}",
                  body = item.text,
                )
              }
            }
          }
          Spacer(Modifier.height(6.dp))
          Text(
            text = "Simple rules applied to your own numbers, not professional financial advice. Targets can be changed in Setup.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }

  // Date/Time Pickers for Main Section dynamic From/To range
  if (pickFromDate) {
    val dp = rememberDatePickerState(initialSelectedDateMillis = fromMillis)
    DatePickerDialog(
      onDismissRequest = { pickFromDate = false },
      confirmButton = {
        TextButton(onClick = {
          dp.selectedDateMillis?.let { ms ->
            val oldTime = Instant.ofEpochMilli(fromMillis).atZone(zone).toLocalTime()
            val newDate = Instant.ofEpochMilli(ms).atZone(ZoneId.of("UTC")).toLocalDate()
            vm.setDashboardRange(LocalDateTime.of(newDate, oldTime).atZone(zone).toInstant().toEpochMilli(), toMillis)
          }
          pickFromDate = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { pickFromDate = false }) { Text("Cancel") } },
    ) { DatePicker(state = dp) }
  }
  if (pickFromTime) {
    val t = Instant.ofEpochMilli(fromMillis).atZone(zone).toLocalTime()
    val tp = rememberTimePickerState(initialHour = t.hour, initialMinute = t.minute)
    AlertDialog(
      onDismissRequest = { pickFromTime = false },
      title = { Text("From time") },
      text = { TimePicker(state = tp) },
      confirmButton = {
        TextButton(onClick = {
          val d = Instant.ofEpochMilli(fromMillis).atZone(zone).toLocalDate()
          vm.setDashboardRange(LocalDateTime.of(d, LocalTime.of(tp.hour, tp.minute)).atZone(zone).toInstant().toEpochMilli(), toMillis)
          pickFromTime = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { pickFromTime = false }) { Text("Cancel") } },
    )
  }
  if (pickToDate) {
    val dp = rememberDatePickerState(initialSelectedDateMillis = toMillis)
    DatePickerDialog(
      onDismissRequest = { pickToDate = false },
      confirmButton = {
        TextButton(onClick = {
          dp.selectedDateMillis?.let { ms ->
            val oldTime = Instant.ofEpochMilli(toMillis).atZone(zone).toLocalTime()
            val newDate = Instant.ofEpochMilli(ms).atZone(ZoneId.of("UTC")).toLocalDate()
            vm.setDashboardRange(fromMillis, LocalDateTime.of(newDate, oldTime).atZone(zone).toInstant().toEpochMilli())
          }
          pickToDate = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { pickToDate = false }) { Text("Cancel") } },
    ) { DatePicker(state = dp) }
  }
  if (pickToTime) {
    val t = Instant.ofEpochMilli(toMillis).atZone(zone).toLocalTime()
    val tp = rememberTimePickerState(initialHour = t.hour, initialMinute = t.minute)
    AlertDialog(
      onDismissRequest = { pickToTime = false },
      title = { Text("To time") },
      text = { TimePicker(state = tp) },
      confirmButton = {
        TextButton(onClick = {
          val d = Instant.ofEpochMilli(toMillis).atZone(zone).toLocalDate()
          vm.setDashboardRange(fromMillis, LocalDateTime.of(d, LocalTime.of(tp.hour, tp.minute, 59)).atZone(zone).toInstant().toEpochMilli())
          pickToTime = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { pickToTime = false }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun DateTimeChipBox(
  label: String,
  display: String,
  onPickDate: () -> Unit,
  onPickTime: () -> Unit,
  tagPrefix: String,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(MaterialTheme.colorScheme.surfaceVariant)
      .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
      .clickable { onPickDate() }
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
          imageVector = Icons.Default.CalendarMonth,
          contentDescription = "Pick date for $label",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(16.dp).clickable { onPickDate() }.testTag("${tagPrefix}_date"),
        )
        Icon(
          imageVector = Icons.Default.Schedule,
          contentDescription = "Pick time for $label",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(16.dp).clickable { onPickTime() }.testTag("${tagPrefix}_time"),
        )
      }
    }
    Text(
      text = display,
      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun TableHeaderCell(
  text: String,
  width: Dp,
  align: TextAlign = TextAlign.Start,
) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = align,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.width(width).padding(horizontal = 3.dp),
  )
}

@Composable
private fun TableValueCell(
  text: String,
  width: Dp,
  align: TextAlign = TextAlign.Start,
  color: Color = MaterialTheme.colorScheme.onSurface,
  bold: Boolean = false,
) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelSmall.copy(
      fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    ),
    color = color,
    textAlign = align,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.width(width).padding(horizontal = 3.dp),
  )
}
