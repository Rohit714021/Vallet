package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.domain.BudgetAlertLevel
import com.example.domain.EntryBudgetLiveMetrics
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.CoralCrimsonDark
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmAmberDark
import java.util.Locale

@Composable
fun EntryBudgetPanel(
  metrics: EntryBudgetLiveMetrics,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
) {
  val isAnyOver = metrics.subAlert == BudgetAlertLevel.OVER || metrics.monthlyAlert == BudgetAlertLevel.OVER
  val isAnyNear = !isAnyOver && (metrics.subAlert == BudgetAlertLevel.NEAR || metrics.monthlyAlert == BudgetAlertLevel.NEAR)

  val borderColor = when {
    isAnyOver -> CoralCrimson
    isAnyNear -> WarmAmber
    else -> MaterialTheme.colorScheme.outline
  }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.background)
      .padding(horizontal = 12.dp, vertical = 6.dp)
      .testTag("entry_budget_quarter_panel"),
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      // Row 1: Monthly Budget & Daily Budget
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Monthly budget",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = if (metrics.monthlyBudgetPaise > 0L) {
              CurrencyFormatter.formatPaise(metrics.monthlyBudgetPaise, currency)
            } else "Not set",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (metrics.monthlyBudgetPaise > 0L) {
            val spentTotal = metrics.monthlySpentBeforePaise + metrics.txCountedPaise
            Text(
              text = "This tx: +${fmtPct(metrics.txMonthlyPct)} · Total ${fmtPct(metrics.projectedMonthlyPct)} (${CurrencyFormatter.formatCompactPaise(spentTotal, currency)})",
              style = MaterialTheme.typography.labelSmall,
              color = alertTextColor(metrics.monthlyAlert),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Column(modifier = Modifier.weight(0.75f), horizontalAlignment = Alignment.End) {
          Text(
            text = "Budget / day",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = if (metrics.monthlyBudgetPaise > 0L) {
              CurrencyFormatter.formatPaise(metrics.dailyBudgetPaise, currency)
            } else "—",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
          )
          if (metrics.monthlyBudgetPaise > 0L) {
            val remaining = metrics.monthlyBudgetPaise - (metrics.monthlySpentBeforePaise + metrics.txCountedPaise)
            Text(
              text = if (remaining >= 0L) "${CurrencyFormatter.formatCompactPaise(remaining, currency)} left" else "Over ${CurrencyFormatter.formatCompactPaise(-remaining, currency)}",
              style = MaterialTheme.typography.labelSmall,
              color = if (remaining < 0L) CoralCrimson else ElectricMint,
              maxLines = 1,
            )
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      // Row 2: Selected Sub-Category Budget Progress Bar
      if (metrics.selectedSubName != null) {
        if (metrics.subPlannedPaise > 0L) {
          val subAfter = metrics.subSpentBeforePaise + metrics.txCountedPaise
          BudgetProgressBar(
            label = "${metrics.selectedSubName} (${metrics.selectedCategoryName ?: ""})",
            spentPaise = subAfter,
            budgetPaise = metrics.subPlannedPaise,
            currency = currency,
            modifier = Modifier.padding(vertical = 2.dp),
          )
        } else {
          Text(
            text = "${metrics.selectedSubName} (${metrics.selectedCategoryName ?: ""}) - No monthly plan set",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        Text(
          text = "Select a sub-category below to see its planned monthly budget and % impact.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      // Row 3: Compact overspending / near-budget warning pill inside 1/4 HUD
      if (isAnyOver || isAnyNear) {
        val warnMsg = buildString {
          if (metrics.subAlert == BudgetAlertLevel.OVER) {
            append("⚠ Over ${metrics.selectedSubName ?: "sub-category"} budget by ${CurrencyFormatter.formatPaise(metrics.subOverPaise, currency)}")
          } else if (metrics.monthlyAlert == BudgetAlertLevel.OVER) {
            append("⚠ Over monthly budget by ${CurrencyFormatter.formatPaise(metrics.monthlyOverPaise, currency)}")
          } else if (metrics.subAlert == BudgetAlertLevel.NEAR) {
            append("◔ ${metrics.selectedSubName ?: "Sub-category"} at ${fmtPct(metrics.projectedSubPct)} of plan")
          } else {
            append("◔ Monthly spending at ${fmtPct(metrics.projectedMonthlyPct)} of budget")
          }
        }
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .background(
              color = if (isAnyOver) CoralCrimsonDark else WarmAmberDark,
              shape = RoundedCornerShape(6.dp),
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
          Text(
            text = warnMsg,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (isAnyOver) CoralCrimson else WarmAmber,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

private fun fmtPct(pct: Double): String {
  return if (pct > 0.0 && pct < 1.0) String.format(Locale.US, "%.1f%%", pct)
  else "${kotlin.math.round(pct).toLong()}%"
}

@Composable
private fun alertTextColor(level: BudgetAlertLevel) = when (level) {
  BudgetAlertLevel.OVER -> CoralCrimson
  BudgetAlertLevel.NEAR -> WarmAmber
  BudgetAlertLevel.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
}
