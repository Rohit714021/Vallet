package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.domain.AdviceEngine
import com.example.domain.AdviceLevel
import com.example.domain.BudgetEngine
import com.example.ui.components.BannerTone
import com.example.ui.components.BudgetVsActualColumnChart
import com.example.ui.components.CategoryBarItem
import com.example.ui.components.CategoryBreakdownBarChart
import com.example.ui.components.CategoryBreakdownLineChart
import com.example.ui.components.CategoryPieWithLegend
import com.example.ui.components.DashboardTopOverviewWidget
import com.example.ui.components.DonutSliceItem
import com.example.ui.components.TrackerBanner
import com.example.ui.components.TrackerCard
import com.example.ui.components.toBannerTone
import com.example.ui.theme.ChartSlicePalette
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.categoryTypeColor
import com.example.ui.viewmodel.TrackerUiState
import com.example.ui.viewmodel.TrackerViewModel
import com.example.ui.viewmodel.defaultMonthEndMillis
import com.example.ui.viewmodel.defaultMonthStartMillis
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private enum class BreakdownVisual(val label: String, val key: String) {
  PIE("Pie chart", "pie"),
  BAR("Bar graph", "bar"),
  LINE("Line graph", "line"),
  TABLE("Table", "table"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
  state: TrackerUiState,
  vm: TrackerViewModel,
  modifier: Modifier = Modifier,
) {
  val snapshot = state.snapshot
  val currency = state.settings.currency
  val zone = remember { ZoneId.systemDefault() }
  val activeMonth = state.dashboardMonth
  val fromMillis = remember(activeMonth, zone) { defaultMonthStartMillis(activeMonth, zone) }
  val toMillis = remember(activeMonth, zone) { defaultMonthEndMillis(activeMonth, zone) }
  val monthTitleFmt = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()) }

  val report = remember(snapshot, fromMillis, toMillis, state.settings) {
    BudgetEngine.rangeReport(snapshot, fromMillis, toMillis, state.settings, zone)
  }
  val bvaSummary = remember(report.categoryRows) {
    BudgetEngine.budgetVsActualSummary(report.categoryRows)
  }
  val warnings = remember(report.categoryRows) {
    BudgetEngine.warnings(report.categoryRows)
  }
  val adviceList = remember(snapshot, activeMonth, state.settings) {
    AdviceEngine.generate(snapshot, activeMonth, state.settings, currency)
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
  var monthlyExpanded by remember { mutableStateOf(true) }
  var yearlyExpanded by remember { mutableStateOf(true) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 96.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Top Widget 1: < Month Year > + 4-type KPIs + Want Vs Need grouped bar widget
      item {
        DashboardTopOverviewWidget(
          monthLabel = activeMonth.format(monthTitleFmt),
          onPrevMonth = { vm.shiftDashboardMonth(-1) },
          onNextMonth = { vm.shiftDashboardMonth(1) },
          incomeActualPaise = report.incomeActualPaise,
          expenseActualPaise = report.expenseActualPaise,
          investActualPaise = report.investActualPaise,
          loanActualPaise = report.loanActualPaise,
          plannedBudgetPaise = report.plannedBudgetPaise,
          wantNeedByType = report.wantNeedByType,
          currency = currency,
        )
      }

      // Top Widget 2: Budget Vs Actual stacked column variance chart
      item {
        BudgetVsActualColumnChart(
          summary = bvaSummary,
          currency = currency,
        )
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

      // Income breakdown (Target reach + dynamic chart/table selector)
      item {
        val actual = report.incomeActualPaise
        val expected = report.expectedIncomeTotalPaise
        val diff = actual - expected
        val pctVal = if (expected > 0L) (actual * 100.0) / expected else 0.0
        val gapPctVal = if (expected > 0L) (abs(diff) * 100.0) / expected else 0.0
        val pctStr = CurrencyFormatter.formatPercent(pctVal)
        val gapPctPlusStr = CurrencyFormatter.formatPercent(gapPctVal, showPlus = true)
        val gapPctStr = CurrencyFormatter.formatPercent(gapPctVal)
        val targetColor = when {
          expected <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant
          diff >= 0L -> ElectricMint
          else -> WarmAmber
        }
        val targetSummary = when {
          expected <= 0L ->
            "Received ${CurrencyFormatter.formatPaise(actual, currency)} · Set expected income in Setup to track target %"
          diff >= 0L ->
            "Reached ${CurrencyFormatter.formatPaise(expected, currency)} target · $pctStr (+${CurrencyFormatter.formatPaise(diff, currency)} / $gapPctPlusStr above expected)"
          else ->
            "Short of ${CurrencyFormatter.formatPaise(expected, currency)} target by ${CurrencyFormatter.formatPaise(-diff, currency)} ($pctStr met · $gapPctStr left)"
        }

        TrackerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Income breakdown",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            if (expected > 0L) {
              Text(
                text = "$pctStr of target",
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
                  emptyLabel = "No income entries recorded for this month.",
                )
              }
              BreakdownVisual.BAR -> {
                if (report.incomeTable.isEmpty()) {
                  Text(
                    text = "No income entries or expected income configured for this month.",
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
                    text = "No income entries or expected income configured for this month.",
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
                        TableValueCell(CurrencyFormatter.formatPercent(r.receivedPct), 54.dp, TextAlign.End)
                        TableValueCell(if (r.expectedPaise > 0L) CurrencyFormatter.formatCompactPaise(r.expectedPaise, currency) else "—", 76.dp, TextAlign.End)
                        TableValueCell(if (r.expectedPaise > 0L) CurrencyFormatter.formatPercent(r.expectedPct) else "—", 54.dp, TextAlign.End)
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

      // Expense breakdown (Target reach + dynamic chart/table selector)
      item {
        val actual = report.expenseActualPaise
        val target = expenseTargetTotal
        val diff = target - actual
        val pctVal = if (target > 0L) (actual * 100.0) / target else 0.0
        val diffPctVal = if (target > 0L) (abs(diff) * 100.0) / target else 0.0
        val pctStr = CurrencyFormatter.formatPercent(pctVal)
        val diffPctStr = CurrencyFormatter.formatPercent(diffPctVal)
        val diffPctPlusStr = CurrencyFormatter.formatPercent(diffPctVal, showPlus = true)
        val targetColor = when {
          target <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant
          actual <= target -> ElectricMint
          else -> CoralCrimson
        }
        val targetSummary = when {
          target <= 0L ->
            "Spent ${CurrencyFormatter.formatPaise(actual, currency)} · Set category budget or 'Budget' entry to track target %"
          actual <= target ->
            "Within ${CurrencyFormatter.formatPaise(target, currency)} expected budget · $pctStr used (${CurrencyFormatter.formatPaise(diff, currency)} / $diffPctStr remaining)"
          else ->
            "Exceeded ${CurrencyFormatter.formatPaise(target, currency)} expected budget by ${CurrencyFormatter.formatPaise(-diff, currency)} ($pctStr used · $diffPctPlusStr over)"
        }

        TrackerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Expense breakdown",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            if (target > 0L) {
              Text(
                text = "$pctStr used",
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
                  emptyLabel = "No expense entries recorded for this month.",
                )
              }
              BreakdownVisual.BAR -> {
                if (report.expenseTable.isEmpty()) {
                  Text(
                    text = "No expense entries or category budgets configured for this month.",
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
                    text = "No expense entries or category budgets configured for this month.",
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
                        TableValueCell(CurrencyFormatter.formatPercent(r.spentPct), 56.dp, TextAlign.End)
                        TableValueCell(if (r.allocatedPaise > 0L) CurrencyFormatter.formatCompactPaise(r.allocatedPaise, currency) else "—", 76.dp, TextAlign.End)
                        TableValueCell(
                          text = if (r.allocatedPaise > 0L) CurrencyFormatter.formatPercent(r.allocatedPct) else "—",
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

      // Collapsible All Monthly-wise Categories Matrix (Total = 2nd sticky col, Total saved = 2nd row)
      item {
        val monthNames = remember { listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec") }
        val yrSaved = remember(monthlyMatrix) { monthlyMatrix.savedByMonthPaise.sum() }
        TrackerCard {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { monthlyExpanded = !monthlyExpanded }
              .testTag("toggle_monthly_matrix"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "All monthly-wise categories ($matrixYear)",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (monthlyExpanded) {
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
              Icon(
                imageVector = if (monthlyExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (monthlyExpanded) "Collapse monthly table" else "Expand monthly table",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          AnimatedVisibility(visible = monthlyExpanded) {
            Column(modifier = Modifier.padding(top = 6.dp)) {
              StickyCategoryTotalMatrix(
                columnHeaders = monthNames,
                colWidth = 62.dp,
                totalSavedSummaryPaise = yrSaved,
                savedColumnsPaise = monthlyMatrix.savedByMonthPaise,
                rows = monthlyMatrix.rows.map { row ->
                  MatrixDisplayRow(
                    label = "${row.category.icon} ${row.category.name}",
                    color = categoryTypeColor(row.category.type) ?: MaterialTheme.colorScheme.onSurface,
                    totalPaise = row.totalPaise,
                    valuesPaise = row.monthlyPaise,
                  )
                },
                currency = currency,
                savedRowTestTag = "monthly_total_saved_row",
              )
            }
          }
        }
      }

      // Collapsible All Year-wise Categories Matrix (Total = 2nd sticky col, Total saved = 2nd row)
      item {
        val grandSaved = remember(yearlyMatrix) { yearlyMatrix.savedByYearPaise.values.sum() }
        TrackerCard {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { yearlyExpanded = !yearlyExpanded }
              .padding(vertical = 4.dp)
              .testTag("toggle_yearly_matrix"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "All year-wise categories",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            Icon(
              imageVector = if (yearlyExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
              contentDescription = if (yearlyExpanded) "Collapse yearly table" else "Expand yearly table",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          AnimatedVisibility(visible = yearlyExpanded) {
            Column(modifier = Modifier.padding(top = 6.dp)) {
              StickyCategoryTotalMatrix(
                columnHeaders = yearlyMatrix.years.map { it.toString() },
                colWidth = 74.dp,
                totalSavedSummaryPaise = grandSaved,
                savedColumnsPaise = yearlyMatrix.years.map { yearlyMatrix.savedByYearPaise[it] ?: 0L },
                rows = yearlyMatrix.rows.map { row ->
                  MatrixDisplayRow(
                    label = "${row.category.icon} ${row.category.name}",
                    color = categoryTypeColor(row.category.type) ?: MaterialTheme.colorScheme.onSurface,
                    totalPaise = row.totalPaise,
                    valuesPaise = yearlyMatrix.years.map { row.paiseByYear[it] ?: 0L },
                  )
                },
                currency = currency,
                savedRowTestTag = "yearly_total_saved_row",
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
}

private data class MatrixDisplayRow(
  val label: String,
  val color: Color,
  val totalPaise: Long,
  val valuesPaise: List<Long>,
)

@Composable
private fun StickyCategoryTotalMatrix(
  columnHeaders: List<String>,
  colWidth: Dp,
  totalSavedSummaryPaise: Long,
  savedColumnsPaise: List<Long>,
  rows: List<MatrixDisplayRow>,
  currency: com.example.data.prefs.VaultCurrency,
  savedRowTestTag: String,
) {
  val catColW = 108.dp
  val totalColW = 66.dp
  val rowH = 36.dp
  val headerH = 32.dp
  val dividerColor = MaterialTheme.colorScheme.outline
  val rowDividerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
  val savedRowBg = MaterialTheme.colorScheme.surfaceVariant

  Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
    // Sticky 2-column Left Pane: Category (col 1) + Total (col 2), Row 2 = Total saved
    Column(modifier = Modifier.width(catColW + totalColW)) {
      Row(
        modifier = Modifier.height(headerH),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TableHeaderCell("Category", catColW)
        TableHeaderCell("Total", totalColW, TextAlign.End)
      }
      HorizontalDivider(color = dividerColor)

      // Row 2: Total saved
      Row(
        modifier = Modifier
          .height(rowH)
          .background(savedRowBg)
          .testTag(savedRowTestTag),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TableValueCell("Total saved", catColW, color = ElectricMint, bold = true)
        TableValueCell(
          text = CurrencyFormatter.formatCompactPaise(totalSavedSummaryPaise, currency),
          width = totalColW,
          align = TextAlign.End,
          color = if (totalSavedSummaryPaise >= 0L) ElectricMint else CoralCrimson,
          bold = true,
        )
      }
      HorizontalDivider(color = dividerColor)

      rows.forEach { row ->
        Row(
          modifier = Modifier.height(rowH),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TableValueCell(row.label, catColW, color = row.color, bold = true)
          TableValueCell(
            text = if (row.totalPaise == 0L) "—" else CurrencyFormatter.formatCompactPaise(row.totalPaise, currency),
            width = totalColW,
            align = TextAlign.End,
            bold = true,
          )
        }
        HorizontalDivider(color = rowDividerColor)
      }
    }

    // Sticky vertical separator between Total column and scrollable Month/Year columns
    Box(
      modifier = Modifier
        .width(1.dp)
        .fillMaxHeight()
        .background(dividerColor),
    )

    // Horizontally scrollable Right Pane (Jan..Dec or Years)
    Column(
      modifier = Modifier
        .weight(1f)
        .horizontalScroll(rememberScrollState()),
    ) {
      Row(
        modifier = Modifier.height(headerH),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        columnHeaders.forEach { hdr ->
          TableHeaderCell(hdr, colWidth, TextAlign.End)
        }
      }
      HorizontalDivider(color = dividerColor)

      // Row 2: Total saved values across columns
      Row(
        modifier = Modifier.height(rowH).background(savedRowBg),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        savedColumnsPaise.forEach { saved ->
          TableValueCell(
            text = CurrencyFormatter.formatCompactPaise(saved, currency),
            width = colWidth,
            align = TextAlign.End,
            color = if (saved >= 0L) ElectricMint else CoralCrimson,
            bold = true,
          )
        }
      }
      HorizontalDivider(color = dividerColor)

      rows.forEach { row ->
        Row(
          modifier = Modifier.height(rowH),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          row.valuesPaise.forEach { v ->
            TableValueCell(
              text = if (v == 0L) "—" else CurrencyFormatter.formatCompactPaise(v, currency),
              width = colWidth,
              align = TextAlign.End,
              color = if (v == 0L) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
          }
        }
        HorizontalDivider(color = rowDividerColor)
      }
    }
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
    modifier = Modifier.width(width).padding(horizontal = 4.dp),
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
    modifier = Modifier.width(width).padding(horizontal = 4.dp),
  )
}
