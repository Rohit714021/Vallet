package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CategoryType
import com.example.data.local.NeedWantType
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.domain.AdviceEngine
import com.example.domain.AdviceLevel
import com.example.domain.BudgetAlertLevel
import com.example.domain.BudgetEngine
import com.example.domain.CategoryBudgetRow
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
import com.example.ui.components.toBannerTone
import com.example.ui.theme.ChartSlicePalette
import com.example.ui.theme.CoralCrimson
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

  val sixMonths = remember(ym) { (5 downTo 0).map { ym.minusMonths(it.toLong()) } }
  val sixMonthTotals = remember(snapshot, sixMonths) {
    sixMonths.map { m -> BudgetEngine.totals(BudgetEngine.monthRows(snapshot, m)) }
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
              modifier = Modifier.weight(1f),
            )
            KpiTile(
              label = "Expense",
              value = CurrencyFormatter.formatPaise(expenseSum.actualPaise, currency),
              subtitle = "${pct(expenseSum.actualPaise, incomeActual)} of income",
              modifier = Modifier.weight(1f),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiTile(
              label = "Invested",
              value = CurrencyFormatter.formatPaise(investSum.actualPaise, currency),
              subtitle = "${pct(investSum.actualPaise, incomeActual)} of income",
              modifier = Modifier.weight(1f),
            )
            KpiTile(
              label = "Loan paid / given",
              value = CurrencyFormatter.formatPaise(loanSum.actualPaise, currency),
              subtitle = "${pct(loanSum.actualPaise, incomeActual)} of income",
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

      // Donut 1: Spending by category
      item {
        TrackerCard {
          Text("Spending by category", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
          Spacer(Modifier.height(10.dp))
          TrackerDonutChart(
            items = rows.filter { it.category.type == CategoryType.EXPENSE }
              .map { DonutSliceItem("${it.category.icon} ${it.category.name}", it.actualPaise) },
            currency = currency,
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
          )
        }
      }

      // Donut 3: Need vs want
      item {
        TrackerCard {
          Text("Need vs want", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
          Spacer(Modifier.height(10.dp))
          TrackerDonutChart(
            items = listOf(
              DonutSliceItem(
                "Need",
                expSubs.filter { it.second.sub.needWant == NeedWantType.NEED }.sumOf { it.second.actualPaise },
              ),
              DonutSliceItem(
                "Want",
                expSubs.filter { it.second.sub.needWant == NeedWantType.WANT }.sumOf { it.second.actualPaise },
              ),
            ),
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
                color = ChartSlicePalette[0],
                valuesPaise = sixMonthTotals.map { it[CategoryType.INCOME]?.actualPaise ?: 0L },
              ),
              BarSeries(
                name = "Expense",
                color = ChartSlicePalette[1],
                valuesPaise = sixMonthTotals.map { it[CategoryType.EXPENSE]?.actualPaise ?: 0L },
              ),
              BarSeries(
                name = "Invested",
                color = ChartSlicePalette[2],
                valuesPaise = sixMonthTotals.map { it[CategoryType.INVESTMENT]?.actualPaise ?: 0L },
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
  Column(modifier = Modifier.fillMaxWidth().clickable { onToggle() }) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text("${row.category.icon} ${row.category.name}", style = MaterialTheme.typography.titleSmall)
      Text(
        text = CurrencyFormatter.formatPaise(row.actualPaise, currency) +
          if (row.budgetPaise > 0L) " / ${CurrencyFormatter.formatPaise(row.budgetPaise, currency)}" else "",
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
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
