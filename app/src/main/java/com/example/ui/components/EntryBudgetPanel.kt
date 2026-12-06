package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.domain.BudgetAlertLevel
import com.example.domain.EntryBudgetLiveMetrics
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.CoralCrimsonDark
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmAmberDark

private val HudLimeYellow = Color(0xFFD9F94D)
private val HudPerDayBlue = Color(0xFF3987E5)
private val HudSubOrange = Color(0xFFFF9F0A)
private val HudCardCyan = Color(0xFF00E5FF)
private val HudEmiPurple = Color(0xFF9085E9)
private val HudSaveGold = Color(0xFFFACC15)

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

  val leftAmountColor = when {
    metrics.monthlyBudgetPaise <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant
    metrics.monthlyLeftPaise < 0L -> CoralCrimson
    else -> HudLimeYellow
  }

  val subBudgetLeftOrPlan = if (metrics.subPlannedPaise > 0L) {
    metrics.subPlannedPaise - (metrics.subSpentBeforePaise + metrics.txCountedPaise)
  } else {
    0L
  }
  val subOrangeColor = if (metrics.subPlannedPaise > 0L && subBudgetLeftOrPlan < 0L) CoralCrimson else HudSubOrange

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.background)
      .padding(horizontal = 10.dp, vertical = 6.dp)
      .testTag("entry_budget_quarter_panel"),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Left column: Monthly Budget Left + Already Spend %
        Column(
          modifier = Modifier.weight(1.05f),
          verticalArrangement = Arrangement.Center,
        ) {
          Text(
            text = "Monthly Budget Left",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(Modifier.height(2.dp))
          Text(
            text = if (metrics.monthlyBudgetPaise > 0L) {
              CurrencyFormatter.formatPaise(metrics.monthlyLeftPaise, currency)
            } else {
              CurrencyFormatter.formatPaise(0L, currency)
            },
            style = MaterialTheme.typography.titleLarge.copy(
              fontSize = 20.sp,
              fontWeight = FontWeight.ExtraBold,
            ),
            color = leftAmountColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(Modifier.height(2.dp))
          Text(
            text = "Already Spend ${CurrencyFormatter.formatPercent(metrics.alreadySpentPct)}",
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold,
            ),
            color = CoralCrimson,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        // Middle column: Per day + Budget for < Sub category >
        Column(
          modifier = Modifier.weight(0.95f),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Column {
            Text(
              text = "Per day",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
            )
            Text(
              text = CurrencyFormatter.formatPaise(metrics.dailyBudgetPaise, currency),
              style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
              ),
              color = HudPerDayBlue,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Column {
            Text(
              text = "Budget for",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
            )
            Text(
              text = metrics.selectedSubName ?: "< Sub category >",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = CurrencyFormatter.formatPaise(subBudgetLeftOrPlan, currency),
              style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
              ),
              color = subOrangeColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        // Vertical Divider
        Box(
          modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .padding(vertical = 2.dp)
            .background(MaterialTheme.colorScheme.outline),
        )

        // Right column: Fund (HDFC), Card due, EMI, Save vs Target
        Column(
          modifier = Modifier.weight(1.3f),
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Text(
            text = "🚨 Fund : ${CurrencyFormatter.formatPaise(metrics.hdfcEmergencyFundPaise, currency)} | ${CurrencyFormatter.formatPercent(metrics.hdfcEmergencyPct)}",
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
            ),
            color = CoralCrimson,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("hud_hdfc_fund"),
          )
          Text(
            text = "💳 Card : ${CurrencyFormatter.formatPaise(metrics.cardDuePaise, currency)} | ${CurrencyFormatter.formatPercent(metrics.cardDuePct)}",
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
            ),
            color = HudCardCyan,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("hud_card_due"),
          )
          Text(
            text = "📆 EMI : ${CurrencyFormatter.formatPaise(metrics.emiPaise, currency)} | ${CurrencyFormatter.formatPercent(metrics.emiPct)}",
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
            ),
            color = HudEmiPurple,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("hud_emi"),
          )
          Text(
            text = "💰 Save 🎯 : ${CurrencyFormatter.formatPercent(metrics.actualSavedPct)} | ⏱️ : ${CurrencyFormatter.formatPercent(metrics.targetSavePct)}",
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
            ),
            color = HudSaveGold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("hud_save_target"),
          )
        }
      }

      if (metrics.selectedSubName != null && metrics.subPlannedPaise > 0L) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val subAfter = metrics.subSpentBeforePaise + metrics.txCountedPaise
        BudgetProgressBar(
          label = "${metrics.selectedSubName} (${metrics.selectedCategoryName ?: ""})",
          spentPaise = subAfter,
          budgetPaise = metrics.subPlannedPaise,
          currency = currency,
        )
      }

      if (isAnyOver || isAnyNear) {
        val warnMsg = buildString {
          if (metrics.subAlert == BudgetAlertLevel.OVER) {
            append("⚠ Over ${metrics.selectedSubName ?: "sub-category"} budget by ${CurrencyFormatter.formatPaise(metrics.subOverPaise, currency)}")
          } else if (metrics.monthlyAlert == BudgetAlertLevel.OVER) {
            append("⚠ Over monthly budget by ${CurrencyFormatter.formatPaise(metrics.monthlyOverPaise, currency)}")
          } else if (metrics.subAlert == BudgetAlertLevel.NEAR) {
            append("◔ ${metrics.selectedSubName ?: "Sub-category"} at ${CurrencyFormatter.formatPercent(metrics.projectedSubPct)} of plan")
          } else {
            append("◔ Monthly spending at ${CurrencyFormatter.formatPercent(metrics.projectedMonthlyPct)} of budget")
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

@Composable
private fun alertTextColor(level: BudgetAlertLevel) = when (level) {
  BudgetAlertLevel.OVER -> CoralCrimson
  BudgetAlertLevel.NEAR -> WarmAmber
  BudgetAlertLevel.NONE -> ElectricMint
}

