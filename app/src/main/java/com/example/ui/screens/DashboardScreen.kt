package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CategoryType
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.domain.AdviceEngine
import com.example.domain.AdviceLevel
import com.example.domain.BudgetAlertLevel
import com.example.domain.BudgetEngine
import com.example.domain.CategoryBudgetRow
import com.example.domain.DashboardTrendRange
import com.example.domain.TypeBudgetSummary
import com.example.ui.components.BannerTone
import com.example.ui.components.BarSeries
import com.example.ui.components.BudgetProgressBar
import com.example.ui.components.DonutSliceItem
import com.example.ui.components.KpiTile
import com.example.ui.components.TrackerBanner
import com.example.ui.components.TrackerCard
import com.example.ui.components.TrackerDonutChart
import com.example.ui.components.TrackerGroupedBarChart
import com.example.ui.components.TrackerSpendingTrendLineChart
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
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun DashboardScreen(
  state: TrackerUiState,
  vm: TrackerViewModel,
  modifier: Modifier = Modifier,
) {
  val snapshot = state.snapshot
  val ym = state.dashboardMonth
  val currency = state.settings.currency
  val rows = remember(snapshot, ym) { BudgetEngine.monthRows(snapshot, ym) }
  val totals = remember(rows) { BudgetEngine.totals(rows) }
  val warnings = remember(rows) { BudgetEngine.warnings(rows) }
  val avgShare = remember(snapshot) { BudgetEngine.averageShare(snapshot) }
  val adviceList = remember(snapshot, ym, state.settings) {
    AdviceEngine.generate(snapshot, ym, state.settings, currency)
  }

  val incomeSum = totals[CategoryType.INCOME] ?: TypeBudgetSummary(0L, 0L)
  val expenseSum = totals[CategoryType.EXPENSE] ?: TypeBudgetSummary(0L, 0L)
  val investSum = totals[CategoryType.INVESTMENT] ?: TypeBudgetSummary(0L, 0L)
  val loanSum = totals[CategoryType.LOAN] ?: TypeBudgetSummary(0L, 0L)

  val incomeActual = incomeSum.actualPaise
  val baseIncome = if (incomeActual > 0L) incomeActual else incomeSum.budgetPaise
  val left = incomeActual - expenseSum.actualPaise - investSum.actualPaise - loanSum.actualPaise

  val outflowRows = remember(rows) {
    rows.filter { it.category.type != CategoryType.TRANSFER && it.category.type != CategoryType.INCOME }
  }
  val incomeRows = remember(rows) {
    rows.filter { it.category.type == CategoryType.INCOME }
  }

  val expSubs = remember(rows) {
    rows.filter { it.category.type == CategoryType.EXPENSE }
      .flatMap { r -> r.subs.map { r.category.name to it } }
  }
  val needWant = remember(rows) { BudgetEngine.needWantBreakdown(rows) }

  val sixMonths = remember(ym) { (5 downTo 0).map { ym.minusMonths(it.toLong()) } }
  val sixMonthTotals = remember(snapshot, sixMonths) {
    sixMonths.map { m -> BudgetEngine.totals(BudgetEngine.monthRows(snapshot, m)) }
  }
  val trendPoints = remember(snapshot, ym, state.trendRange) {
    BudgetEngine.spendingTrend(snapshot, ym, state.trendRange)
  }

  val monthTitleFmt = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()) }
  val shortMonthFmt = remember { DateTimeFormatter.ofPattern("MMM", Locale.getDefault()) }

  var expandedCats by remember { mutableStateOf(setOf<Long>()) }

  fun pct(part: Long, whole: Long): String =
    if (whole > 0L) "${((part * 100.0) / whole).roundToLong()}%" else "—"

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 96.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Month Navigator
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.clickable { vm.shiftDashboardMonth(-1) },
          ) {
            Icon(
              Icons.AutoMirrored.Filled.KeyboardArrowLeft,
              contentDescription = "Previous month",
              modifier = Modifier.padding(10.dp),
            )
          }
          Text(ym.format(monthTitleFmt), style = MaterialTheme.typography.titleMedium)
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.clickable { vm.shiftDashboardMonth(1) },
          ) {
            Icon(
              Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = "Next month",
              modifier = Modifier.padding(10.dp),
            )
          }
        }
      }

      // 4 KPI Tiles
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiTile(
              label = "Income",
              value = CurrencyFormatter.formatPaise(incomeActual, currency),
              subtitle = if (incomeSum.budgetPaise > 0L) "expected ${CurrencyFormatter.formatPaise(incomeSum.budgetPaise, currency)}" else "",
              valueColor = IncomeGreen,
              accentColor = IncomeGreen,
              modifier = Modifier.weight(1f),
            )
            KpiTile(
              label = "Expense",
              value = CurrencyFormatter.formatPaise(expenseSum.actualPaise, currency),
              subtitle = "${pct(expenseSum.actualPaise, incomeActual)} of income",
              valueColor = ExpenseRed,
              accentColor = ExpenseRed,
              modifier = Modifier.weight(1f),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiTile(
              label = "Invested",
              value = CurrencyFormatter.formatPaise(investSum.actualPaise, currency),
              subtitle = "${pct(investSum.actualPaise, incomeActual)} of income",
              valueColor = InvestmentYellow,
              accentColor = InvestmentYellow,
              modifier = Modifier.weight(1f),
            )
            KpiTile(
              label = "Loan paid / given",
              value = CurrencyFormatter.formatPaise(loanSum.actualPaise, currency),
              subtitle = "${pct(loanSum.actualPaise, incomeActual)} of income",
              valueColor = LoanBlue,
              accentColor = LoanBlue,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      item {
        TrackerBanner(
          tone = if (left < 0L) BannerTone.BAD else BannerTone.INFO,
          body = "Income minus outflows: ${CurrencyFormatter.formatPaise(left, currency)}",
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

      // Donut 1: Expense distribution by category
      item {
        val activeExpCats = rows.filter { it.category.type == CategoryType.EXPENSE && it.actualPaise > 0L }
        val dailyAvgPaise = if (ym.lengthOfMonth() > 0) expenseSum.actualPaise / ym.lengthOfMonth() else 0L
        TrackerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Expense distribution by category",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            if (activeExpCats.isNotEmpty()) {
              Text(
                text = "${activeExpCats.size} categories",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          if (expenseSum.actualPaise > 0L) {
            Text(
              text = "Avg ${CurrencyFormatter.formatPaise(dailyAvgPaise, currency)}/day · tap any slice to inspect",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.height(10.dp))
          TrackerDonutChart(
            items = rows.filter { it.category.type == CategoryType.EXPENSE }
              .map { DonutSliceItem("${it.category.icon} ${it.category.name}", it.actualPaise) },
            currency = currency,
            centerLabel = "Expense",
          )
        }
      }

      // Donut 2: Top sub categories
      item {
        TrackerCard {
          Text("Top sub categories", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
          Spacer(Modifier.height(10.dp))
          TrackerDonutChart(
            items = expSubs.map { (catName, subRow) ->
              DonutSliceItem("$catName › ${subRow.sub.icon} ${subRow.sub.name}", subRow.actualPaise)
            },
            currency = currency,
            centerLabel = "Sub cats",
          )
        }
      }

      // Donut 3: Need vs want spending breakdown
      item {
        TrackerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Need vs want spending",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            if (needWant.totalExpensePaise > 0L) {
              Text(
                text = "${needWant.needPctOfExpense.roundToLong()}% / ${needWant.wantPctOfExpense.roundToLong()}%",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Spacer(Modifier.height(10.dp))
          TrackerDonutChart(
            items = listOf(
              DonutSliceItem("Need", needWant.needActualPaise, ElectricMint),
              DonutSliceItem("Want", needWant.wantActualPaise, WarmAmber),
            ),
            currency = currency,
            centerLabel = "Need/Want",
          )

          if (needWant.totalExpensePaise > 0L) {
            Spacer(Modifier.height(12.dp))
            val needRatio = (needWant.needActualPaise.toFloat() / needWant.totalExpensePaise.toFloat()).coerceIn(0f, 1f)
            val wantRatio = (1f - needRatio).coerceIn(0f, 1f)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
              if (needRatio > 0f) {
                Box(
                  modifier = Modifier
                    .weight(needRatio)
                    .height(8.dp)
                    .background(ElectricMint),
                )
              }
              if (wantRatio > 0f) {
                Box(
                  modifier = Modifier
                    .weight(wantRatio)
                    .height(8.dp)
                    .background(WarmAmber),
                )
              }
            }

            Spacer(Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              NeedWantBreakdownTile(
                title = "Need",
                amountPaise = needWant.needActualPaise,
                budgetPaise = needWant.needBudgetPaise,
                sharePct = needWant.needPctOfExpense,
                drivers = needWant.topNeeds.map { "${it.subRow.sub.name} (${CurrencyFormatter.formatCompactPaise(it.subRow.actualPaise, currency)})" },
                accent = ElectricMint,
                currency = currency,
                modifier = Modifier.weight(1f),
              )
              NeedWantBreakdownTile(
                title = "Want",
                amountPaise = needWant.wantActualPaise,
                budgetPaise = needWant.wantBudgetPaise,
                sharePct = needWant.wantPctOfExpense,
                drivers = needWant.topWants.map { "${it.subRow.sub.name} (${CurrencyFormatter.formatCompactPaise(it.subRow.actualPaise, currency)})" },
                accent = WarmAmber,
                currency = currency,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }

      // Budget vs spending trend line chart with dynamic range selection
      item {
        val firstSpent = trendPoints.firstOrNull()?.spentPaise ?: 0L
        val lastSpent = trendPoints.lastOrNull()?.spentPaise ?: 0L
        val deltaBadge = if (firstSpent > 0L && trendPoints.size >= 2) {
          val deltaPct = (((lastSpent - firstSpent) * 100.0) / firstSpent).roundToLong()
          if (deltaPct > 0L) "+$deltaPct%" else "$deltaPct%"
        } else null

        TrackerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Budget spending trend",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              )
              if (deltaBadge != null) {
                val up = lastSpent > firstSpent
                Text(
                  text = "Spending $deltaBadge over ${state.trendRange.label}",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (up) CoralCrimson else ElectricMint,
                )
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              DashboardTrendRange.entries.forEach { range ->
                val selected = state.trendRange == range
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                  border = BorderStroke(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                  ),
                  modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { vm.setTrendRange(range) }
                    .testTag("trend_range_${range.label.lowercase()}"),
                ) {
                  Text(
                    text = range.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (selected) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                  )
                }
              }
            }
          }
          Spacer(Modifier.height(8.dp))
          TrackerSpendingTrendLineChart(
            points = trendPoints,
            currency = currency,
          )
        }
      }

      // Budget vs actual breakdown
      item {
        val totalPlan = outflowRows.sumOf { it.budgetPaise }
        val totalActual = outflowRows.sumOf { it.actualPaise }
        val visibleOutflows = outflowRows.filter { it.actualPaise > 0L || it.budgetPaise > 0L }

        TrackerCard {
          Text("Budget vs actual", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
          Text(
            text = "Percentages are of ${if (incomeActual > 0L) "this month's income" else "expected income"}. Tap a category for sub categories.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))

          // Overall outflows bar
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("All outflows", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Text(
              text = CurrencyFormatter.formatPaise(totalActual, currency) +
                if (totalPlan > 0L) " / ${CurrencyFormatter.formatPaise(totalPlan, currency)}" else "",
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            )
          }
          if (totalPlan > 0L) {
            Spacer(Modifier.height(4.dp))
            BudgetProgressBar(
              progress = totalActual.toFloat() / totalPlan.toFloat(),
              alertLevel = BudgetEngine.level(CategoryType.EXPENSE, totalPlan, totalActual),
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
              text = budgetStatusText(CategoryType.EXPENSE, totalPlan, totalActual, currency),
              style = MaterialTheme.typography.labelSmall,
              color = if (totalPlan > 0L && totalActual > totalPlan) CoralCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "Plan ${pct(totalPlan, baseIncome)} · Actual ${pct(totalActual, baseIncome)}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          if (visibleOutflows.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("No entries or budgets yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          } else {
            visibleOutflows.forEach { row ->
              HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline)
              CategoryBudgetAccordionRow(
                row = row,
                baseIncome = baseIncome,
                incomeActual = incomeActual,
                avgCatSum = avgShare.first[row.category.id] ?: 0L,
                avgTotal = avgShare.second,
                currency = currency,
                expanded = expandedCats.contains(row.category.id),
                onToggle = {
                  expandedCats = if (expandedCats.contains(row.category.id)) {
                    expandedCats - row.category.id
                  } else {
                    expandedCats + row.category.id
                  }
                },
              )
            }
          }
        }
      }

      // Income breakdown
      item {
        val visibleIncomes = incomeRows.filter { it.actualPaise > 0L || it.budgetPaise > 0L }
        TrackerCard {
          Text("Income", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
          Spacer(Modifier.height(6.dp))
          if (visibleIncomes.isEmpty()) {
            Text("No entries or budgets yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          } else {
            visibleIncomes.forEachIndexed { idx, row ->
              if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline)
              CategoryBudgetAccordionRow(
                row = row,
                baseIncome = baseIncome,
                incomeActual = incomeActual,
                avgCatSum = 0L,
                avgTotal = 0L,
                currency = currency,
                expanded = expandedCats.contains(row.category.id),
                onToggle = {
                  expandedCats = if (expandedCats.contains(row.category.id)) {
                    expandedCats - row.category.id
                  } else {
                    expandedCats + row.category.id
                  }
                },
              )
            }
          }
        }
      }

      // Last 6 months bar chart
      item {
        TrackerCard {
          Text("Last 6 months", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
          Spacer(Modifier.height(8.dp))
          TrackerGroupedBarChart(
            labels = sixMonths.map { it.format(shortMonthFmt) },
            series = listOf(
              BarSeries(
                name = "Income",
                color = IncomeGreen,
                valuesPaise = sixMonthTotals.map { it[CategoryType.INCOME]?.actualPaise ?: 0L },
              ),
              BarSeries(
                name = "Expense",
                color = ExpenseRed,
                valuesPaise = sixMonthTotals.map { it[CategoryType.EXPENSE]?.actualPaise ?: 0L },
              ),
              BarSeries(
                name = "Invested",
                color = InvestmentYellow,
                valuesPaise = sixMonthTotals.map { it[CategoryType.INVESTMENT]?.actualPaise ?: 0L },
              ),
              BarSeries(
                name = "Loan",
                color = LoanBlue,
                valuesPaise = sixMonthTotals.map { it[CategoryType.LOAN]?.actualPaise ?: 0L },
              ),
            ),
            currency = currency,
          )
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

@Composable
private fun CategoryBudgetAccordionRow(
  row: CategoryBudgetRow,
  baseIncome: Long,
  incomeActual: Long,
  avgCatSum: Long,
  avgTotal: Long,
  currency: VaultCurrency,
  expanded: Boolean,
  onToggle: () -> Unit,
) {
  fun pct(part: Long, whole: Long): String =
    if (whole > 0L) "${((part * 100.0) / whole).roundToLong()}%" else "—"

  val type = row.category.type
  val typeColor = categoryTypeColor(type) ?: MaterialTheme.colorScheme.onSurface
  Column(modifier = Modifier.fillMaxWidth().clickable { onToggle() }) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(
        text = "${row.category.icon} ${row.category.name}",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = CurrencyFormatter.formatPaise(row.actualPaise, currency) +
          if (row.budgetPaise > 0L) " / ${CurrencyFormatter.formatPaise(row.budgetPaise, currency)}" else "",
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
        color = typeColor,
      )
    }
    if (row.budgetPaise > 0L) {
      Spacer(Modifier.height(4.dp))
      BudgetProgressBar(
        progress = row.actualPaise.toFloat() / row.budgetPaise.toFloat(),
        alertLevel = BudgetEngine.level(type, row.budgetPaise, row.actualPaise),
      )
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(
        text = budgetStatusText(type, row.budgetPaise, row.actualPaise, currency),
        style = MaterialTheme.typography.labelSmall,
        color = if (BudgetEngine.level(type, row.budgetPaise, row.actualPaise) == BudgetAlertLevel.OVER) {
          CoralCrimson
        } else MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = if (type == CategoryType.INCOME) {
          "${pct(row.actualPaise, incomeActual)} of income"
        } else {
          "Plan ${pct(row.budgetPaise, baseIncome)} · Actual ${pct(row.actualPaise, baseIncome)} · Avg ${pct(avgCatSum, avgTotal)}"
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    AnimatedVisibility(visible = expanded) {
      Column(
        modifier = Modifier.padding(start = 14.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        row.subs.filter { it.actualPaise > 0L || it.budgetPaise > 0L }.forEach { subRow ->
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(
                text = "${subRow.sub.icon} ${subRow.sub.name} (${subRow.sub.needWant.label.lowercase()})",
                style = MaterialTheme.typography.bodySmall,
              )
              Text(
                text = CurrencyFormatter.formatPaise(subRow.actualPaise, currency) +
                  if (subRow.budgetPaise > 0L) " / ${CurrencyFormatter.formatPaise(subRow.budgetPaise, currency)}" else "",
                style = MaterialTheme.typography.bodySmall,
              )
            }
            if (subRow.budgetPaise > 0L) {
              Spacer(Modifier.height(3.dp))
              BudgetProgressBar(
                progress = subRow.actualPaise.toFloat() / subRow.budgetPaise.toFloat(),
                alertLevel = BudgetEngine.level(type, subRow.budgetPaise, subRow.actualPaise),
              )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(
                text = budgetStatusText(type, subRow.budgetPaise, subRow.actualPaise, currency),
                style = MaterialTheme.typography.labelSmall,
                color = if (BudgetEngine.level(type, subRow.budgetPaise, subRow.actualPaise) == BudgetAlertLevel.OVER) {
                  CoralCrimson
                } else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "${pct(subRow.actualPaise, row.actualPaise)} of ${row.category.name}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

private fun budgetStatusText(
  type: CategoryType,
  budgetPaise: Long,
  actualPaise: Long,
  currency: VaultCurrency,
): String {
  if (budgetPaise <= 0L) return "No budget"
  val diff = budgetPaise - actualPaise
  return if (type == CategoryType.EXPENSE || type == CategoryType.LOAN) {
    if (diff < 0L) "⚠ ${CurrencyFormatter.formatPaise(-diff, currency)} over"
    else "${CurrencyFormatter.formatPaise(diff, currency)} left"
  } else {
    if (diff > 0L) "${CurrencyFormatter.formatPaise(diff, currency)} to go"
    else "Target met"
  }
}

@Composable
private fun NeedWantBreakdownTile(
  title: String,
  amountPaise: Long,
  budgetPaise: Long,
  sharePct: Double,
  drivers: List<String>,
  accent: androidx.compose.ui.graphics.Color,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = accent,
        )
        Text(
          text = "${sharePct.roundToLong()}%",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = CurrencyFormatter.formatPaise(amountPaise, currency),
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
      )
      if (budgetPaise > 0L) {
        Text(
          text = "Plan ${CurrencyFormatter.formatCompactPaise(budgetPaise, currency)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (drivers.isNotEmpty()) {
        Text(
          text = drivers.joinToString(", "),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
        )
      }
    }
  }
}
