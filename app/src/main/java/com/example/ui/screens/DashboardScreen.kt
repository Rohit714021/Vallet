package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.sp
import com.example.data.local.CategoryType
import com.example.data.prefs.CurrencyFormatter
import com.example.domain.AdviceEngine
import com.example.domain.AdviceLevel
import com.example.domain.BudgetEngine
import com.example.ui.components.BannerTone
import com.example.ui.components.BudgetVsActualColumnChart
import com.example.ui.components.CategoryPieWithLegend
import com.example.ui.components.DashboardTopOverviewWidget
import com.example.ui.components.DonutSliceItem
import com.example.ui.components.TrackerBanner
import com.example.ui.components.TrackerCard
import com.example.ui.components.toBannerTone
import com.example.ui.theme.ChartSlicePalette
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.categoryTypeColor
import com.example.ui.viewmodel.TrackerUiState
import com.example.ui.viewmodel.TrackerViewModel
import com.example.ui.viewmodel.defaultMonthEndMillis
import com.example.ui.viewmodel.defaultMonthStartMillis
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private enum class BreakdownVisual {
  PIE,
  TABLE,
}

private enum class CategoryMatrixMode {
  MONTHLY,
  YEARLY,
}

private val DashSectionGreen = Color(0xFF00E676)
private val DashSectionRed = Color(0xFFFF3B30)
private val DashSectionCyan = Color(0xFF00E5FF)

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
  val monthOnlyFmt = remember { DateTimeFormatter.ofPattern("MMMM", Locale.getDefault()) }
  val monthShortFmt = remember { DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault()) }

  val report = remember(snapshot, fromMillis, toMillis, state.settings) {
    BudgetEngine.rangeReport(snapshot, fromMillis, toMillis, state.settings, zone)
  }
  val prevReport = remember(snapshot, activeMonth, state.settings) {
    BudgetEngine.previousMonthReport(snapshot, activeMonth, state.settings, zone)
  }
  val prevMonthLabel = remember(activeMonth) { activeMonth.minusMonths(1).format(monthShortFmt) }
  val currentMonthShortLabel = remember(activeMonth) { activeMonth.format(monthShortFmt) }
  val dashboardWantNeed = remember(report.wantNeedByType, prevReport.wantNeedByType) {
    report.wantNeedByType.map { row ->
      if (row.type == CategoryType.INCOME) {
        prevReport.wantNeedByType.firstOrNull { it.type == CategoryType.INCOME } ?: row
      } else {
        row
      }
    }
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
  var matrixMode by remember { mutableStateOf<CategoryMatrixMode?>(null) }
  var showTargetsDialog by remember { mutableStateOf(false) }

  val expenseAllocatedSum = remember(report.expenseTable) {
    report.expenseTable.sumOf { it.allocatedPaise }
  }
  val expenseTargetTotal = remember(expenseAllocatedSum, report.plannedBudgetPaise) {
    if (expenseAllocatedSum > 0L) expenseAllocatedSum else report.plannedBudgetPaise
  }

  var matrixYear by remember { mutableIntStateOf(activeMonth.year) }
  LaunchedEffect(activeMonth.year) {
    matrixYear = activeMonth.year
  }
  val monthlyMatrix = remember(snapshot, matrixYear) {
    BudgetEngine.monthlyCategoryMatrix(snapshot, matrixYear, zone)
  }
  val yearlyMatrix = remember(snapshot) {
    BudgetEngine.yearlyCategoryMatrix(snapshot, zone)
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 96.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Top Overview Card: < Month > | < Year >, 4-col horizontal KPIs, Want Vs Need
      item {
        DashboardTopOverviewWidget(
          monthLabel = activeMonth.format(monthOnlyFmt),
          yearLabel = activeMonth.year.toString(),
          onPrevMonth = { vm.shiftDashboardMonth(-1) },
          onNextMonth = { vm.shiftDashboardMonth(1) },
          onPrevYear = { vm.shiftDashboardYear(-1) },
          onNextYear = { vm.shiftDashboardYear(1) },
          incomeActualPaise = prevReport.incomeActualPaise,
          expenseActualPaise = report.expenseActualPaise,
          investActualPaise = report.investActualPaise,
          loanActualPaise = report.loanActualPaise,
          plannedBudgetPaise = report.plannedBudgetPaise,
          wantNeedByType = dashboardWantNeed,
          currency = currency,
          incomeSubtitle = "from $prevMonthLabel",
        )
      }

      // Budget Vs Actual Card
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

      // Income (PrevMon YYYY) pill bar with [Chart] [Table] toggles
      item {
        val actual = prevReport.incomeActualPaise
        val expected = prevReport.expectedIncomeTotalPaise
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
            "Received ${CurrencyFormatter.formatPaise(actual, currency)} in $prevMonthLabel · Set expected income in Setup to track target %"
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
              text = "Income ($prevMonthLabel)",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = DashSectionGreen,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              SectionPillButton(
                label = "Chart",
                selected = incomeVisual == BreakdownVisual.PIE,
                onClick = {
                  incomeVisual = if (incomeVisual == BreakdownVisual.PIE) null else BreakdownVisual.PIE
                },
                modifier = Modifier.testTag("income_visual_pie"),
              )
              SectionPillButton(
                label = "Table",
                selected = incomeVisual == BreakdownVisual.TABLE,
                onClick = {
                  incomeVisual = if (incomeVisual == BreakdownVisual.TABLE) null else BreakdownVisual.TABLE
                },
                modifier = Modifier.testTag("income_visual_table"),
              )
            }
          }

          if (expected > 0L || incomeVisual != null) {
            Spacer(Modifier.height(6.dp))
            Text(
              text = targetSummary,
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
              color = targetColor,
              modifier = Modifier.fillMaxWidth().testTag("income_target_summary"),
            )
          }

          if (incomeVisual != null) {
            Spacer(Modifier.height(10.dp))
            when (incomeVisual) {
              BreakdownVisual.PIE -> {
                val pieItems = prevReport.incomeTable.mapIndexed { idx, r ->
                  DonutSliceItem(
                    name = "${r.category.icon} ${r.category.name}",
                    valuePaise = r.receivedPaise,
                    color = ChartSlicePalette[idx % ChartSlicePalette.size],
                  )
                }
                CategoryPieWithLegend(
                  items = pieItems,
                  currency = currency,
                  emptyLabel = "No income entries recorded for $prevMonthLabel.",
                )
              }
              BreakdownVisual.TABLE -> {
                if (prevReport.incomeTable.isEmpty()) {
                  Text(
                    text = "No income entries or expected income configured for $prevMonthLabel.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  Column(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  ) {
                    Row(modifier = Modifier.padding(vertical = 4.dp)) {
                      TableHeaderCell("Category", 108.dp)
                      TableHeaderCell("Received", 96.dp, TextAlign.End)
                      TableHeaderCell("% Recv", 54.dp, TextAlign.End)
                      TableHeaderCell("Expected", 96.dp, TextAlign.End)
                      TableHeaderCell("% Exp", 54.dp, TextAlign.End)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    prevReport.incomeTable.forEachIndexed { idx, r ->
                      val color = ChartSlicePalette[idx % ChartSlicePalette.size]
                      Row(
                        modifier = Modifier.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Row(modifier = Modifier.width(108.dp), verticalAlignment = Alignment.CenterVertically) {
                          Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
                          Spacer(Modifier.width(4.dp))
                          Text(
                            text = "${r.category.icon} ${r.category.name}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        TableValueCell(CurrencyFormatter.formatPaise(r.receivedPaise, currency), 96.dp, TextAlign.End)
                        TableValueCell(CurrencyFormatter.formatPercent(r.receivedPct), 54.dp, TextAlign.End)
                        TableValueCell(if (r.expectedPaise > 0L) CurrencyFormatter.formatPaise(r.expectedPaise, currency) else "—", 96.dp, TextAlign.End)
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

      // Expense (Mon YYYY) pill bar with [Chart] [Table] toggles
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
              text = "Expense ($currentMonthShortLabel)",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = DashSectionRed,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              SectionPillButton(
                label = "Chart",
                selected = expenseVisual == BreakdownVisual.PIE,
                onClick = {
                  expenseVisual = if (expenseVisual == BreakdownVisual.PIE) null else BreakdownVisual.PIE
                },
                modifier = Modifier.testTag("expense_visual_pie"),
              )
              SectionPillButton(
                label = "Table",
                selected = expenseVisual == BreakdownVisual.TABLE,
                onClick = {
                  expenseVisual = if (expenseVisual == BreakdownVisual.TABLE) null else BreakdownVisual.TABLE
                },
                modifier = Modifier.testTag("expense_visual_table"),
              )
            }
          }

          if (target > 0L || expenseVisual != null) {
            Spacer(Modifier.height(6.dp))
            Text(
              text = targetSummary,
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
              color = targetColor,
              modifier = Modifier.fillMaxWidth().testTag("expense_target_summary"),
            )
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
                      TableHeaderCell("Category", 108.dp)
                      TableHeaderCell("Spent", 96.dp, TextAlign.End)
                      TableHeaderCell("% Spent", 56.dp, TextAlign.End)
                      TableHeaderCell("Budget", 96.dp, TextAlign.End)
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
                        Row(modifier = Modifier.width(108.dp), verticalAlignment = Alignment.CenterVertically) {
                          Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
                          Spacer(Modifier.width(4.dp))
                          Text(
                            text = "${r.category.icon} ${r.category.name}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        TableValueCell(CurrencyFormatter.formatPaise(r.spentPaise, currency), 96.dp, TextAlign.End)
                        TableValueCell(CurrencyFormatter.formatPercent(r.spentPct), 56.dp, TextAlign.End)
                        TableValueCell(if (r.allocatedPaise > 0L) CurrencyFormatter.formatPaise(r.allocatedPaise, currency) else "—", 96.dp, TextAlign.End)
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

      // Categories (YYYY) pill bar with [Monthly] [Yearly] toggles (collapsed by default)
      item {
        TrackerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Categories ($matrixYear)",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = DashSectionCyan,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              SectionPillButton(
                label = "Monthly",
                selected = matrixMode == CategoryMatrixMode.MONTHLY,
                onClick = {
                  matrixMode = if (matrixMode == CategoryMatrixMode.MONTHLY) null else CategoryMatrixMode.MONTHLY
                },
                modifier = Modifier.testTag("toggle_monthly_matrix"),
              )
              SectionPillButton(
                label = "Yearly",
                selected = matrixMode == CategoryMatrixMode.YEARLY,
                onClick = {
                  matrixMode = if (matrixMode == CategoryMatrixMode.YEARLY) null else CategoryMatrixMode.YEARLY
                },
                modifier = Modifier.testTag("toggle_yearly_matrix"),
              )
            }
          }

          AnimatedVisibility(visible = matrixMode != null) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
              when (matrixMode) {
                CategoryMatrixMode.MONTHLY -> {
                  val monthNames = remember { listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec") }
                  val yrSaved = remember(monthlyMatrix) { monthlyMatrix.savedByMonthPaise.sum() }
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "All monthly-wise ($matrixYear)",
                      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      IconButton(
                        onClick = { matrixYear -= 1 },
                        modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp).testTag("monthly_matrix_prev_year"),
                      ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous year")
                      }
                      Text(matrixYear.toString(), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                      IconButton(
                        onClick = { matrixYear += 1 },
                        modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp).testTag("monthly_matrix_next_year"),
                      ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next year")
                      }
                    }
                  }
                  Spacer(Modifier.height(4.dp))
                  StickyCategoryTotalMatrix(
                    columnHeaders = monthNames,
                    colWidth = 94.dp,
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
                CategoryMatrixMode.YEARLY -> {
                  val grandSaved = remember(yearlyMatrix) { yearlyMatrix.savedByYearPaise.values.sum() }
                  Text(
                    text = "All year-wise categories",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  )
                  Spacer(Modifier.height(6.dp))
                  StickyCategoryTotalMatrix(
                    columnHeaders = yearlyMatrix.years.map { it.toString() },
                    colWidth = 98.dp,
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
                null -> Unit
              }
            }
          }
        }
      }

      // Suggestions card with [Set Target] button on top right
      item {
        TrackerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Suggestions",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = DashSectionCyan,
            )
            SectionPillButton(
              label = "Set Target",
              selected = false,
              onClick = { showTargetsDialog = true },
              modifier = Modifier.testTag("dashboard_set_target_button"),
            )
          }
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
            text = "Simple rules applied to your own numbers, not professional financial advice.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }

  if (showTargetsDialog) {
    TargetsEditorDialog(
      initialSavings = state.settings.savingsTargetPct,
      initialWants = state.settings.wantsLimitPct,
      initialEmergencyMonths = state.settings.emergencyMonths,
      onDismiss = { showTargetsDialog = false },
      onSave = { s, w, e ->
        vm.setTargets(s, w, e)
        showTargetsDialog = false
      },
    )
  }
}

@Composable
private fun SectionPillButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
    border = BorderStroke(
      width = 1.dp,
      color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
    ),
    modifier = modifier
      .sizeIn(minWidth = 56.dp, minHeight = 32.dp)
      .clip(RoundedCornerShape(6.dp))
      .clickable(onClick = onClick),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
        ),
        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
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
  val catColW = 104.dp
  val totalColW = 94.dp
  val rowH = 36.dp
  val headerH = 32.dp
  val dividerColor = MaterialTheme.colorScheme.outline
  val rowDividerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
  val savedRowBg = MaterialTheme.colorScheme.surfaceVariant

  Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
    Column(modifier = Modifier.width(catColW + totalColW)) {
      Row(
        modifier = Modifier.height(headerH),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TableHeaderCell("Category", catColW)
        TableHeaderCell("Total", totalColW, TextAlign.End)
      }
      HorizontalDivider(color = dividerColor)

      Row(
        modifier = Modifier
          .height(rowH)
          .background(savedRowBg)
          .testTag(savedRowTestTag),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TableValueCell("Total saved", catColW, color = ElectricMint, bold = true)
        TableValueCell(
          text = CurrencyFormatter.formatPaise(totalSavedSummaryPaise, currency),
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
            text = if (row.totalPaise == 0L) "—" else CurrencyFormatter.formatPaise(row.totalPaise, currency),
            width = totalColW,
            align = TextAlign.End,
            bold = true,
          )
        }
        HorizontalDivider(color = rowDividerColor)
      }
    }

    Box(
      modifier = Modifier
        .width(1.dp)
        .fillMaxHeight()
        .background(dividerColor),
    )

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

      Row(
        modifier = Modifier.height(rowH).background(savedRowBg),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        savedColumnsPaise.forEach { saved ->
          TableValueCell(
            text = CurrencyFormatter.formatPaise(saved, currency),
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
              text = if (v == 0L) "—" else CurrencyFormatter.formatPaise(v, currency),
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
